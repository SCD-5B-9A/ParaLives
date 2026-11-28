package com.paralives.app.view.puzzles;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Puzzle2DialogTest {
    @Test
    void clueSetHasExactlyOneUniqueSolution() {
        assertEquals(List.of(Puzzle2Dialog.SECRET_CODE), Puzzle2Dialog.findAllMatchingCodes());
    }

    @Test
    void validatesThreeDigitCombination() {
        assertTrue(Puzzle2Dialog.isCorrectCombination("042"));
        assertTrue(Puzzle2Dialog.isCorrectCombination(" 042 "));
        assertFalse(Puzzle2Dialog.isCorrectCombination("420"));
        assertFalse(Puzzle2Dialog.isCorrectCombination("000"));
        assertFalse(Puzzle2Dialog.isCorrectCombination(null));
    }
}

