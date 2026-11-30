package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

import java.util.Objects;

/**
 * An interactable object at {@code worldX} in {@code realm}. Using it fires {@code effect},
 * which always changes the <em>other</em> realm.
 */
public record Trigger(String id, PlayerId realm, TriggerKind kind, double worldX, CrossEffect effect) {
    /** How close (720p world pixels, from the king's centre) a king must be to use it. */
    public static final double REACH = 95.0;

    public Trigger {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(realm, "realm");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(effect, "effect");
        if (effect.targetRealm() == realm) {
            throw new IllegalArgumentException("A cross-dimension trigger must affect the other realm");
        }
    }

    /** True when a king whose sprite centre is at {@code playerCenterX} can use it. */
    public boolean inReach(double playerCenterX) {
        return Math.abs(playerCenterX - worldX) <= REACH;
    }
}
