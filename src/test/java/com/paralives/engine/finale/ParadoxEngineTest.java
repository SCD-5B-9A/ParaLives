package com.paralives.engine.finale;

import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.LoopbackPuzzleChannel;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.finale.LogicGrid.Energy;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static com.paralives.engine.input.PlayerId.PLAYER_A;
import static com.paralives.engine.input.PlayerId.PLAYER_B;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParadoxEngineTest {
    private final AtomicLong now = new AtomicLong(1_000);

    /** Sets the solved grid, using the right king for each row. */
    static void solveGrid(ParadoxEngine engine) {
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            engine.setGlyph(i, LogicGrid.SOLUTION_GLYPHS[i]);
            engine.setEnergy(i, LogicGrid.SOLUTION_ENERGIES[i]);
        }
    }

    static void solveCalibration(ParadoxEngine engine) {
        for (Energy energy : Energy.values()) {
            engine.setThreshold(energy, EnergyCalibration.SOLUTION[energy.ordinal()]);
        }
    }

    @Test
    void bothKingsPlayAllThreePhasesOnOneScreen() {
        CoopPuzzles puzzles = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get);
        ParadoxEngine engine = puzzles.paradoxEngine();
        AtomicInteger solvedCalls = new AtomicInteger();
        engine.addSolvedListener(solvedCalls::incrementAndGet);

        engine.viewOpened(PLAYER_A);
        engine.viewOpened(PLAYER_B);
        assertEquals(ParadoxEngine.Phase.GRID, engine.phase());

        // A wrong arrangement is rejected without revealing anything.
        engine.engage(PLAYER_A);
        assertEquals(1, engine.gridRejects());
        assertEquals(ParadoxEngine.Phase.GRID, engine.phase());

        solveGrid(engine);
        engine.engage(PLAYER_B);
        assertEquals(ParadoxEngine.Phase.CALIBRATION, engine.phase());

        engine.channel(PLAYER_A);
        assertEquals(1, engine.calibrationRejects());
        solveCalibration(engine);
        engine.channel(PLAYER_A);
        assertEquals(ParadoxEngine.Phase.COMMANDER, engine.phase());

        for (int hit = 0; hit < CommanderBattle.HITS_TO_WIN; hit++) {
            int answer = engine.battle().current().answer();
            engine.answer(PLAYER_A, answer);
            now.addAndGet(2_000);
            engine.answer(PLAYER_B, answer);
            now.addAndGet(1_000);
        }
        assertTrue(engine.isSolved());
        assertEquals(1, solvedCalls.get());
        // Victory lands on the last answer, before the loop's final +1 s step.
        assertEquals(CommanderBattle.HITS_TO_WIN * 3_000L - 1_000L, engine.solveDurationMs());
    }

    @Test
    void nothingHappensUntilBothKingsAreAtTheEngine() {
        ParadoxEngine engine = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get).paradoxEngine();
        engine.viewOpened(PLAYER_A);
        engine.setGlyph(0, LogicGrid.Glyph.MOON);
        assertNull(engine.glyphAt(0));
        assertEquals(-1, engine.solveDurationMs());
    }

    @Test
    void theAnswerWindowClosesThroughTheSharedTick() {
        CoopPuzzles puzzles = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get);
        ParadoxEngine engine = puzzles.paradoxEngine();
        engine.viewOpened(PLAYER_A);
        engine.viewOpened(PLAYER_B);
        solveGrid(engine);
        engine.engage(PLAYER_A);
        solveCalibration(engine);
        engine.channel(PLAYER_B);

        engine.answer(PLAYER_A, engine.battle().current().answer());
        now.addAndGet(CommanderBattle.SYNC_WINDOW_MS + 1);
        puzzles.tick();
        assertEquals(CommanderBattle.Outcome.LATE, engine.battle().lastOutcome());
        assertEquals(0, engine.battle().hits());
    }

    @Test
    void eachMachineOnlyControlsItsOwnKingsHalf() {
        LoopbackPuzzleChannel[] pair = LoopbackPuzzleChannel.pair();
        ParadoxEngine kingOne = new CoopPuzzles(pair[0], now::get).paradoxEngine();
        ParadoxEngine kingTwo = new CoopPuzzles(pair[1], now::get).paradoxEngine();
        kingOne.viewOpened(PLAYER_A);
        kingTwo.viewOpened(PLAYER_B);
        assertTrue(kingOne.bothPresent() && kingTwo.bothPresent());

        // King 1's laptop cannot set energies, King 2's cannot set symbols.
        kingOne.setEnergy(0, Energy.FLAME);
        kingTwo.setGlyph(0, LogicGrid.Glyph.MOON);
        assertNull(kingOne.energyAt(0));
        assertNull(kingTwo.glyphAt(0));

        // Each sets their own row; both laptops see the full arrangement.
        for (int i = 0; i < LogicGrid.POSITIONS; i++) {
            kingOne.setGlyph(i, LogicGrid.SOLUTION_GLYPHS[i]);
            kingTwo.setEnergy(i, LogicGrid.SOLUTION_ENERGIES[i]);
        }
        assertEquals(LogicGrid.Glyph.SUN, kingTwo.glyphAt(4));
        assertEquals(Energy.VOID, kingOne.energyAt(4));
        kingTwo.engage(PLAYER_B);
        assertEquals(ParadoxEngine.Phase.CALIBRATION, kingOne.phase());
        assertEquals(ParadoxEngine.Phase.CALIBRATION, kingTwo.phase());

        // Calibration: King 2's laptop cannot touch King 1's controls.
        kingTwo.setThreshold(Energy.SOLAR, 5);
        assertEquals(0, kingOne.threshold(Energy.SOLAR));
        solveCalibration(kingOne);
        solveCalibration(kingTwo);
        kingOne.channel(PLAYER_A);
        assertEquals(ParadoxEngine.Phase.COMMANDER, kingTwo.phase());

        // Commander: the second laptop sees the partner's answer arrive and the window open.
        int answer = kingOne.battle().current().answer();
        kingOne.answer(PLAYER_A, answer);
        assertTrue(kingTwo.battle().hasAnswered(PLAYER_A));
        assertTrue(kingTwo.battle().windowRemainingMs(now.get()) > 0);
        kingTwo.answer(PLAYER_B, answer);
        assertEquals(1, kingOne.battle().hits());
        assertEquals(1, kingTwo.battle().hits());
        assertFalse(kingTwo.isSolved());
    }

    @Test
    void progressSurvivesClosingAndReopeningTheWindow() {
        ParadoxEngine engine = new CoopPuzzles(PuzzleChannel.splitScreen(), now::get).paradoxEngine();
        engine.viewOpened(PLAYER_A);
        engine.viewOpened(PLAYER_B);
        solveGrid(engine);
        engine.engage(PLAYER_A);
        engine.viewClosed(PLAYER_A);
        engine.viewClosed(PLAYER_B);
        engine.viewOpened(PLAYER_A);
        engine.viewOpened(PLAYER_B);
        assertEquals(ParadoxEngine.Phase.CALIBRATION, engine.phase());
    }
}
