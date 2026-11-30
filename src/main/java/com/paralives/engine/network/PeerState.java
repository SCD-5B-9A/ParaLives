package com.paralives.engine.network;

import com.paralives.engine.input.PlayerId;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

/**
 * What one player tells the other about their own world: where they are and how far they got.
 * Each laptop simulates its own realm locally; only this summary crosses the network.
 *
 * @param player          which king this is
 * @param realmName       e.g. "Realm 1"
 * @param sceneIndex      0 = first panorama, 1 = the area after the realm's last puzzle
 * @param worldX          horizontal position in 720p world pixels
 * @param progressPercent 0-100 progress through the current scene
 * @param puzzlesSolved   how many of this realm's puzzles are solved
 * @param puzzleCount     total puzzles in this realm
 * @param waitingAtGate   true while standing at the end-of-realm gate waiting for the partner
 */
public record PeerState(PlayerId player,
                        String realmName,
                        int sceneIndex,
                        double worldX,
                        int progressPercent,
                        int puzzlesSolved,
                        int puzzleCount,
                        boolean waitingAtGate) implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Normalises the state: a null realm name becomes empty and the progress is clamped to 0-100.
     * @throws NullPointerException if {@code player} is null
     */
    public PeerState {
        Objects.requireNonNull(player, "player");
        realmName = realmName == null ? "" : realmName;
        progressPercent = Math.max(0, Math.min(100, progressPercent));
    }

    /** True if anything a partner would notice changed (ignores sub-pixel movement). */
    public boolean differsVisiblyFrom(PeerState other) {
        return other == null
                || sceneIndex != other.sceneIndex
                || progressPercent != other.progressPercent
                || puzzlesSolved != other.puzzlesSolved
                || puzzleCount != other.puzzleCount
                || waitingAtGate != other.waitingAtGate
                || Math.abs(worldX - other.worldX) >= 1.0
                || !realmName.equals(other.realmName);
    }
}
