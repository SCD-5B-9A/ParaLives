package com.paralives.app.view.puzzles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Puzzle4DialogTest {
    @Test
    void expectedSequenceHasExactLengthTenAndIncludesAllActions() {
        assertEquals(10, Puzzle4Dialog.EXPECTED_SEQUENCE.size());
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Puzzle4Dialog.ClockworkAction.SUN));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Puzzle4Dialog.ClockworkAction.MOON));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Puzzle4Dialog.ClockworkAction.WAIT));
        assertTrue(Puzzle4Dialog.EXPECTED_SEQUENCE.contains(Puzzle4Dialog.ClockworkAction.TOGETHER));
    }

    @Test
    void resetsToStartWheneverSequenceIsBrokenAndCompletesOnFullTenSteps() {
        Puzzle4Dialog.SequenceTracker tracker = new Puzzle4Dialog.SequenceTracker(Puzzle4Dialog.EXPECTED_SEQUENCE);

        // Advance first 3 valid steps
        assertEquals(Puzzle4Dialog.StepOutcome.ADVANCED, tracker.submit(Puzzle4Dialog.EXPECTED_SEQUENCE.get(0)));
        assertEquals(Puzzle4Dialog.StepOutcome.ADVANCED, tracker.submit(Puzzle4Dialog.EXPECTED_SEQUENCE.get(1)));
        assertEquals(Puzzle4Dialog.StepOutcome.ADVANCED, tracker.submit(Puzzle4Dialog.EXPECTED_SEQUENCE.get(2)));
        assertEquals(3, tracker.getCurrentStep());

        // Break at step 4 -> must reset back to 0
        assertEquals(Puzzle4Dialog.StepOutcome.RESET, tracker.submit(Puzzle4Dialog.ClockworkAction.WAIT));
        assertEquals(0, tracker.getCurrentStep());
        assertFalse(tracker.isComplete());

        // Replay full 10-step sequence -> completes on step 10
        for (int i = 0; i < Puzzle4Dialog.EXPECTED_SEQUENCE.size() - 1; i++) {
            assertEquals(Puzzle4Dialog.StepOutcome.ADVANCED,
                    tracker.submit(Puzzle4Dialog.EXPECTED_SEQUENCE.get(i)));
        }
        assertEquals(Puzzle4Dialog.StepOutcome.COMPLETED,
                tracker.submit(Puzzle4Dialog.EXPECTED_SEQUENCE.get(9)));
        assertTrue(tracker.isComplete());
    }
}

