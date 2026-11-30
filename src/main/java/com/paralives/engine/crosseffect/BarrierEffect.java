package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

import java.util.Objects;

/** Shared base: an effect that opens one barrier of a specific kind in the target realm. */
abstract class BarrierEffect implements CrossEffect {
    private final String id;
    private final PlayerId targetRealm;
    private final String barrierId;

    BarrierEffect(String id, PlayerId targetRealm, String barrierId) {
        this.id = Objects.requireNonNull(id, "id");
        this.targetRealm = Objects.requireNonNull(targetRealm, "targetRealm");
        this.barrierId = Objects.requireNonNull(barrierId, "barrierId");
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final PlayerId targetRealm() {
        return targetRealm;
    }

    @Override
    public final String barrierId() {
        return barrierId;
    }

    /** The kind of barrier this effect knows how to clear. */
    abstract BarrierKind clears();

    @Override
    public final void apply(CrossDimensionWorld world) {
        Barrier barrier = world.barrier(barrierId);
        if (barrier == null || barrier.realm() != targetRealm || barrier.kind() != clears()) {
            throw new IllegalStateException(name() + " cannot clear barrier " + barrierId);
        }
        world.openBarrier(barrierId);
    }
}
