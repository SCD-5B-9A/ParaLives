package com.paralives.app.view.puzzles;

import com.paralives.engine.input.PlayerId;

/**
 * Which king(s) a co-op puzzle window is for. On a LAN game each laptop shows one king's
 * view; in split-screen a single window shows both kings' controls side by side.
 */
public enum CoopViewRole {
    KING_1(PlayerId.PLAYER_A),
    KING_2(PlayerId.PLAYER_B),
    BOTH(null);

    private final PlayerId player;

    CoopViewRole(PlayerId player) {
        this.player = player;
    }

    public static CoopViewRole of(PlayerId player) {
        return player == PlayerId.PLAYER_B ? KING_2 : KING_1;
    }

    /** True if this window shows {@code player}'s controls. */
    public boolean shows(PlayerId target) {
        return player == null || player == target;
    }

    /** The single king of this view, or null for {@link #BOTH}. */
    public PlayerId player() {
        return player;
    }

    /** The other king, for "Waiting for King 2..." messages; null for {@link #BOTH}. */
    public PlayerId partner() {
        if (player == null) {
            return null;
        }
        return player == PlayerId.PLAYER_A ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
    }
}
