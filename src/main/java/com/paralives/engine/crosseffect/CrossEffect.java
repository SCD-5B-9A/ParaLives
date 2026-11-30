package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

/**
 * Something done in one realm that changes the other realm: the heart of "two lives, two
 * worlds". Each effect clears one {@link Barrier} in the opposite realm.
 */
public interface CrossEffect {
    /** Stable id (used for networking and saving). */
    String id();

    /** Player-facing name, e.g. "Drain the flood". */
    String name();

    /** The realm the effect changes (the opposite of the trigger's realm). */
    PlayerId targetRealm();

    /** The barrier this effect clears. */
    String barrierId();

    /** Applies the effect to the world (idempotent: applying twice changes nothing). */
    void apply(CrossDimensionWorld world);
}
