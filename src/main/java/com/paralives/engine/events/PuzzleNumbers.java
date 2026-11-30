package com.paralives.engine.events;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps checkpoint ids and video names to design-document puzzle numbers:
 * 1 Transmission, 2 Combination, 3 Codebreaker, 4 Twin Clockwork, 5 Paradox Engine.
 */
public final class PuzzleNumbers {
    public static final int PARADOX_ENGINE = 5;
    /** The four puzzles of the realms (before the gate). */
    public static final int[] REALM_PUZZLES = {1, 2, 3, 4};

    private static final Pattern NUMBERED = Pattern.compile("puzzle-?(\\d)");

    private PuzzleNumbers() {
    }

    /** "PLAYER_A-puzzle-3" or "puzzle3.mp4" -> 3; "PLAYER_B-paradox-engine" -> 5; otherwise -1. */
    public static int of(String name) {
        if (name == null) {
            return -1;
        }
        if (name.contains("paradox-engine")) {
            return PARADOX_ENGINE;
        }
        Matcher matcher = NUMBERED.matcher(name);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }
}
