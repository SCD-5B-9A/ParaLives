package com.paralives.engine.finale;

import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.finale.CommanderBattle.Kind;
import com.paralives.engine.finale.LogicGrid.Energy;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static com.paralives.engine.input.PlayerId.PLAYER_A;
import static com.paralives.engine.input.PlayerId.PLAYER_B;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The plan's commander rules: 10 synchronized hits, a 5-minute clock, rising difficulty. */
class CommanderRulesTest {
    private static void hit(CommanderBattle battle, long now) {
        int answer = battle.current().answer();
        battle.submit(PLAYER_A, answer, now);
        battle.submit(PLAYER_B, answer, now + 1_000);
    }

    @Test
    void tenSynchronizedHitsAreNeeded() {
        CommanderBattle battle = new CommanderBattle();
        long now = 0;
        for (int i = 0; i < CommanderBattle.HITS_TO_WIN - 1; i++) {
            hit(battle, now);
            now += 3_000;
        }
        assertEquals(9, battle.hits());
        assertFalse(battle.isDefeated());
        hit(battle, now);
        assertEquals(10, battle.hits());
        assertTrue(battle.isDefeated());
    }

    @Test
    void patternsGetHarderWithEveryFewHits() {
        assertEquals(Kind.ARITHMETIC, CommanderBattle.kindFor(0));
        assertEquals(Kind.ARITHMETIC, CommanderBattle.kindFor(2));
        assertEquals(Kind.GEOMETRIC, CommanderBattle.kindFor(3));
        assertEquals(Kind.SQUARES, CommanderBattle.kindFor(6));
        assertEquals(Kind.ALTERNATING, CommanderBattle.kindFor(8));
        assertEquals(Kind.ALTERNATING, CommanderBattle.kindFor(9));

        CommanderBattle battle = new CommanderBattle();
        long now = 0;
        Set<Kind> seen = new HashSet<>();
        for (int i = 0; i < CommanderBattle.HITS_TO_WIN; i++) {
            seen.add(battle.current().kind());
            hit(battle, now);
            now += 3_000;
        }
        assertEquals(Set.of(Kind.values()), seen, "every kind of pattern appears in one fight");
    }

    @Test
    void generatedSequencesFollowTheirPattern() {
        for (int variant = 0; variant < 60; variant++) {
            CommanderBattle.Sequence arithmetic = CommanderBattle.generate(Kind.ARITHMETIC, variant);
            int[] a = numbers(arithmetic);
            assertEquals(a[3] + (a[1] - a[0]), arithmetic.answer());

            CommanderBattle.Sequence geometric = CommanderBattle.generate(Kind.GEOMETRIC, variant);
            int[] g = numbers(geometric);
            assertEquals(g[3] * (g[1] / g[0]), geometric.answer());

            CommanderBattle.Sequence squares = CommanderBattle.generate(Kind.SQUARES, variant);
            int[] s = numbers(squares);
            int root = (int) Math.round(Math.sqrt(s[3]));
            assertEquals((root + 1) * (root + 1), squares.answer());

            CommanderBattle.Sequence alternating = CommanderBattle.generate(Kind.ALTERNATING, variant);
            int[] t = numbers(alternating);
            int add = t[1] - t[0];
            assertEquals(t[1] * 2, t[2], "x2 after +add");
            assertEquals(t[4] + add, alternating.answer(), "then +add again");
        }
    }

    private static int[] numbers(CommanderBattle.Sequence sequence) {
        String[] parts = sequence.shown().replace("?", "").split(",");
        int count = 0;
        int[] values = new int[parts.length];
        for (String part : parts) {
            if (!part.isBlank()) {
                values[count++] = Integer.parseInt(part.trim());
            }
        }
        return java.util.Arrays.copyOf(values, count);
    }

    @Test
    void theShieldRegeneratesWhenFiveMinutesRunOut() {
        CommanderBattle battle = new CommanderBattle();
        battle.begin(0);
        hit(battle, 1_000);
        hit(battle, 10_000);
        assertEquals(2, battle.hits());
        int sequenceBefore = battle.sequenceIndex();

        assertFalse(battle.tick(CommanderBattle.TIME_LIMIT_MS - 1));
        assertEquals(1, battle.timeRemainingMs(CommanderBattle.TIME_LIMIT_MS - 1));
        assertTrue(battle.tick(CommanderBattle.TIME_LIMIT_MS));

        assertEquals(0, battle.hits(), "full shield again");
        assertEquals(CommanderBattle.Outcome.TIMEOUT, battle.lastOutcome());
        assertEquals(1, battle.regenerations());
        assertTrue(battle.sequenceIndex() > sequenceBefore, "fresh sequences");
        assertEquals(CommanderBattle.TIME_LIMIT_MS, battle.timeRemainingMs(CommanderBattle.TIME_LIMIT_MS),
                "the clock restarts");
    }

    @Test
    void anAnswerAfterTheDeadlineStartsTheNewShieldInstead() {
        CommanderBattle battle = new CommanderBattle();
        battle.begin(0);
        hit(battle, 1_000);
        battle.submit(PLAYER_A, battle.current().answer(), CommanderBattle.TIME_LIMIT_MS + 5);
        assertEquals(0, battle.hits());
        assertEquals(CommanderBattle.Outcome.TIMEOUT, battle.lastOutcome());
        assertFalse(battle.hasAnswered(PLAYER_A), "the late answer belonged to the old sequence");
    }

    @Test
    void timeRunningOutKeepsTheEarlierPhases() {
        AtomicLong now = new AtomicLong(1_000);
        ParadoxEngine engine = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get).paradoxEngine();
        engine.viewOpened(PLAYER_A);
        engine.viewOpened(PLAYER_B);
        ParadoxEngineTest.solveGrid(engine);
        engine.engage(PLAYER_A);
        ParadoxEngineTest.solveCalibration(engine);
        engine.channel(PLAYER_B);
        assertEquals(ParadoxEngine.Phase.COMMANDER, engine.phase());
        assertEquals(CommanderBattle.TIME_LIMIT_MS, engine.commanderTimeRemainingMs());

        int answer = engine.battle().current().answer();
        engine.answer(PLAYER_A, answer);
        engine.answer(PLAYER_B, answer);
        assertEquals(1, engine.battle().hits());

        now.addAndGet(CommanderBattle.TIME_LIMIT_MS);
        engine.tick();

        assertEquals(ParadoxEngine.Phase.COMMANDER, engine.phase(), "no going back to the grid");
        assertEquals(0, engine.battle().hits());
        assertEquals(32, engine.threshold(Energy.VOID), "calibration is kept");
        assertFalse(engine.supportsUndo(), "no undo during the fight");
    }
}
