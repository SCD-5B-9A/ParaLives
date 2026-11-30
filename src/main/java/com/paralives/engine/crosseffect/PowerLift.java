package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

/** Raises the platform of a {@link BarrierKind#LIFT_PIT} in the other realm to ground level. */
public final class PowerLift extends BarrierEffect {
    public PowerLift(String id, PlayerId targetRealm, String barrierId) {
        super(id, targetRealm, barrierId);
    }

    @Override
    public String name() {
        return "Power the lift";
    }

    @Override
    BarrierKind clears() {
        return BarrierKind.LIFT_PIT;
    }
}
