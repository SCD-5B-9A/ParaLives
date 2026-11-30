package com.paralives.engine.switching;

import java.util.Optional;

/** Switch kings at any moment. The most forgiving mode. */
public final class InstantSwitch implements SwitchStrategy {
    @Override
    public String name() {
        return "Instant";
    }

    @Override
    public String description() {
        return "Switch between the kings at any time.";
    }

    @Override
    public Optional<String> blockedReason(SwitchContext context) {
        return Optional.empty();
    }
}
