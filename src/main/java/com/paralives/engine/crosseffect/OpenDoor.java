package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

/** Raises a {@link BarrierKind#DOOR} portcullis in the other realm. */
public final class OpenDoor extends BarrierEffect {
    public OpenDoor(String id, PlayerId targetRealm, String barrierId) {
        super(id, targetRealm, barrierId);
    }

    @Override
    public String name() {
        return "Open the portcullis";
    }

    @Override
    BarrierKind clears() {
        return BarrierKind.DOOR;
    }
}
