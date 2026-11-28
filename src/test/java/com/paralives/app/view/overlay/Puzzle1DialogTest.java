package com.paralives.app.view.overlay;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Puzzle1DialogTest {
    @Test
    void encodesSecretKeywordToMorseCode() {
        assertEquals("-.-. / .-. / --- / .-- / -.", Puzzle1Dialog.encodeToMorse("CROWN"));
    }

    @Test
    void validatesDecodedKeywordCaseInsensitively() {
        assertTrue(Puzzle1Dialog.isCorrectKeyword("CROWN"));
        assertTrue(Puzzle1Dialog.isCorrectKeyword("  crown  "));
        assertFalse(Puzzle1Dialog.isCorrectKeyword("KING"));
        assertFalse(Puzzle1Dialog.isCorrectKeyword(null));
    }
}

