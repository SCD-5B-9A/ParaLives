package com.paralives.engine.save;

import com.paralives.engine.input.PlayerId;

import java.util.List;
import java.util.Objects;

/**
 * One king's realm in a save.
 *
 * @param king              whose realm this is
 * @param sceneIndex        0 = the realm's first area, 1 = the chamber past the gate
 * @param worldX            the king's position (720p world pixels)
 * @param solvedCheckpoints ids of the guards and gates already opened in this realm
 */
public record RealmSnapshot(PlayerId king, int sceneIndex, double worldX, List<String> solvedCheckpoints) {
    public RealmSnapshot {
        Objects.requireNonNull(king, "king");
        if (sceneIndex < 0 || sceneIndex > 1) {
            throw new IllegalArgumentException("sceneIndex must be 0 or 1");
        }
        if (!Double.isFinite(worldX) || worldX < 0) {
            throw new IllegalArgumentException("worldX must be a finite, non-negative number");
        }
        solvedCheckpoints = solvedCheckpoints == null ? List.of() : List.copyOf(solvedCheckpoints);
    }
}
