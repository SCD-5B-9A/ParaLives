package com.paralives.engine.finale;

import org.junit.jupiter.api.Test;

import static com.paralives.engine.input.PlayerId.PLAYER_A;
import static com.paralives.engine.input.PlayerId.PLAYER_B;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommanderBattleTest {
    private static int answer(CommanderBattle battle) {
        return battle.current().answer();
    }

    @Test
    void bothRightWithinTheWindowCracksTheShield() {
        CommanderBattle battle = new CommanderBattle();
        int first = battle.sequenceIndex();
        assertTrue(battle.submit(PLAYER_A, answer(battle), 1_000));
        assertEquals(5_000, battle.windowRemainingMs(1_000));
        assertEquals(1_000, battle.windowRemainingMs(5_000));
        assertTrue(battle.submit(PLAYER_B, answer(battle), 5_900));

        assertEquals(1, battle.hits());
        assertEquals(CommanderBattle.Outcome.HIT, battle.lastOutcome());
        assertEquals(first + 1, battle.sequenceIndex(), "a new sequence appears");
        assertEquals(-1, battle.windowRemainingMs(6_000));
    }

    @Test
    void aSecondAnswerAfterFiveSecondsIsTooLateAndIsDiscarded() {
        CommanderBattle battle = new CommanderBattle();
        battle.submit(PLAYER_B, answer(battle), 0);
        assertTrue(battle.submit(PLAYER_A, 10, 5_001));

        assertEquals(0, battle.hits());
        assertEquals(CommanderBattle.Outcome.LATE, battle.lastOutcome());
        assertTrue(battle.lastDetail().contains("King 1"), battle.lastDetail());
        assertFalse(battle.hasAnswered(PLAYER_A), "the late answer was for the old sequence");
    }

    @Test
    void theWindowClosesOnTickEvenIfNobodyElseAnswers() {
        CommanderBattle battle = new CommanderBattle();
        battle.submit(PLAYER_A, answer(battle), 0);
        assertFalse(battle.tick(5_000), "still exactly on time");
        assertTrue(battle.tick(5_001));
        assertEquals(CommanderBattle.Outcome.LATE, battle.lastOutcome());
        assertTrue(battle.lastDetail().contains("King 2"), battle.lastDetail());
    }

    @Test
    void aWrongAnswerHoldsTheShieldButKeepsEarlierHits() {
        CommanderBattle battle = new CommanderBattle();
        battle.submit(PLAYER_A, answer(battle), 0);
        battle.submit(PLAYER_B, answer(battle), 100);
        int expected = answer(battle);
        battle.submit(PLAYER_A, expected, 200);
        battle.submit(PLAYER_B, expected + 1, 300);

        assertEquals(1, battle.hits(), "a mistake never undoes progress");
        assertEquals(CommanderBattle.Outcome.WRONG, battle.lastOutcome());
        assertTrue(battle.lastDetail().contains("King 2's answer was wrong"), battle.lastDetail());
        assertTrue(battle.lastDetail().contains(String.valueOf(expected)), "the answer is revealed");
    }

    @Test
    void eachKingAnswersOncePerSequence() {
        CommanderBattle battle = new CommanderBattle();
        assertTrue(battle.submit(PLAYER_A, 1, 0));
        assertFalse(battle.submit(PLAYER_A, 2, 10));
    }

    @Test
    void fourHitsDefeatTheCommander() {
        CommanderBattle battle = new CommanderBattle();
        long now = 0;
        for (int i = 0; i < CommanderBattle.HITS_TO_WIN; i++) {
            battle.submit(PLAYER_A, answer(battle), now);
            battle.submit(PLAYER_B, answer(battle), now + 500);
            now += 10_000;
        }
        assertTrue(battle.isDefeated());
        assertEquals("The shield shatters!", battle.lastDetail());
        assertFalse(battle.submit(PLAYER_A, 1, now), "no answers after defeat");
    }
}
