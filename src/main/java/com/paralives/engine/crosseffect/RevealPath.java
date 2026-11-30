package com.paralives.engine.crosseffect;

import com.paralives.engine.input.PlayerId;

/** Makes a {@link BarrierKind#HIDDEN_PATH} solid in the other realm. */
public final class RevealPath extends BarrierEffect {
    public RevealPath(String id, PlayerId targetRealm, String barrierId) {
        super(id, targetRealm, barrierId);
    }

    @Override
    public String name() {
        return "Reveal the hidden path";
    }

    @Override
    BarrierKind clears() {
        return BarrierKind.HIDDEN_PATH;
    }
}
