package com.paralives.app.view.puzzles;

import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.coop.TwinClockworkPuzzle;
import com.paralives.engine.coop.TwinClockworkPuzzle.Beat;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Puzzle4DialogTest {
    @Test
    void expectedSequenceHasExactLengthTenAndIncludesAllActions() {
        assertEquals(10, Puzzle4Dialog.EXPECTED_SEQUENCE.size());
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Beat.SUN));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Beat.MOON));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Beat.WAIT));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Beat.TOGETHER));
    }

    @Test
    void resetsToStageStartWhenSequenceIsBrokenAndCompletesOnFullTenSteps() {
        long[] clock = {0};
        TwinClockworkPuzzle puzzle = new CoopPuzzles(PuzzleChannel.splitScreen(), () -> clock[0]).clockwork();
        puzzle.viewOpened(PlayerId.PLAYER_A);
        puzzle.viewOpened(PlayerId.PLAYER_B);

        play(puzzle, 3);
        assertEquals(3, puzzle.step());

        // Break at beat 4 (a together beat) -> back to the start of stage 2, not beat 1
        puzzle.letBeatPass(PlayerId.PLAYER_A);
        assertEquals(3, puzzle.step());
        assertFalse(puzzle.isSolved());

        play(puzzle, 3, Puzzle4Dialog.EXPECTED_SEQUENCE.size());
        assertTrue(puzzle.isSolved());
    }

    private static void play(TwinClockworkPuzzle puzzle, int beats) {
        play(puzzle, 0, beats);
    }

    private static void play(TwinClockworkPuzzle puzzle, int from, int to) {
        for (int i = from; i < to; i++) {
            switch (Puzzle4Dialog.EXPECTED_SEQUENCE.get(i)) {
                case SUN -> puzzle.turnSunGear();
                case MOON -> puzzle.turnMoonGear();
                case WAIT -> puzzle.letBeatPass(PlayerId.PLAYER_A);
                case TOGETHER -> {
                    puzzle.turnSunGear();
                    puzzle.turnMoonGear();
                }
            }
        }
    }
}
