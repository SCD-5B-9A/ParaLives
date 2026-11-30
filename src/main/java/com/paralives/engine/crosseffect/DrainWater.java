package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

/** Empties a {@link BarrierKind#FLOOD} in the other realm. */
public final class DrainWater extends BarrierEffect {
    public DrainWater(String id, PlayerId targetRealm, String barrierId) {
        super(id, targetRealm, barrierId);
    }

    @Override
    public String name() {
        return "Drain the flood";
    }

    @Override
    BarrierKind clears() {
        return BarrierKind.FLOOD;
    }
}
