package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

import java.util.Objects;

/**
 * A blocked stretch of one realm: {@code [worldX, worldX + width)} in 720p world pixels.
 * While closed, a king cannot walk <em>into</em> it from either side.
 */
public record Barrier(String id, PlayerId realm, BarrierKind kind, double worldX, double width) {
    public Barrier {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(realm, "realm");
        Objects.requireNonNull(kind, "kind");
        if (width <= 0) {
            throw new IllegalArgumentException("width must be positive");
        }
    }

    public double endX() {
        return worldX + width;
    }

    public double centerX() {
        return worldX + width / 2.0;
    }
}
