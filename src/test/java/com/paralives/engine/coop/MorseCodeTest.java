package com.paralives.engine.coop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MorseCodeTest {
    @Test
    void encodesTheKeyword() {
        assertEquals("-.-. / .-. / --- / .-- / -.", MorseCode.encode("CROWN"));
        assertEquals("-.-. / .-. / --- / .-- / -.", MorseCode.encode("  crown "));
    }

    @Test
    void everyLetterRoundTrips() {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        assertEquals(alphabet, MorseCode.decode(MorseCode.encode(alphabet)));
        assertEquals(TransmissionPuzzle.KEYWORD, MorseCode.decode(MorseCode.encode(TransmissionPuzzle.KEYWORD)));
    }

    @Test
    void unknownLettersDecodeAsQuestionMarks() {
        assertEquals("C?", MorseCode.decode("-.-. / ......."));
        assertEquals("", MorseCode.decode("  "));
    }

    @Test
    void referenceScrollIsInAlphabeticalOrder() {
        assertEquals('A', MorseCode.alphabet().keySet().iterator().next());
        assertEquals(26, MorseCode.alphabet().size());
    }
}
