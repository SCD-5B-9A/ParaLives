package com.paralives.engine.codebreaker;

import com.paralives.engine.input.PlayerId;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Single source of truth for each player's Codebreaker gate code.
 * Change the values here to give the players different codes.
 *
 * <p>These values never leave the game process: player programs run in a separate JVM
 * whose classpath contains only the player's own compiled code, and they receive just
 * a salted hash of the code.</p>
 */
final class CodebreakerSecrets {
    private static final Map<PlayerId, Integer> SECRET_CODES = new EnumMap<>(PlayerId.class);

    static {
        SECRET_CODES.put(PlayerId.PLAYER_A, 982);
        SECRET_CODES.put(PlayerId.PLAYER_B, 973);
    }

    private CodebreakerSecrets() {
    }

    /** Returns the 3-digit secret for {@code playerId}, zero-padded (for example {@code "982"}). */
    static String secretFor(PlayerId playerId) {
        Integer code = SECRET_CODES.get(Objects.requireNonNull(playerId, "playerId"));
        if (code == null || code < 0 || code > 999) {
            throw new IllegalStateException("No valid Codebreaker code configured for " + playerId);
        }
        return String.format("%03d", code);
    }
}
