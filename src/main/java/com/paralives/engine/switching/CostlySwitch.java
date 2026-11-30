package com.paralives.engine.switching;

import java.util.Optional;

/** Each switch costs time: after switching, the spell needs to recharge before the next one. */
public final class CostlySwitch implements SwitchStrategy {
    /** Default recharge time between switches, in milliseconds. */
    public static final long DEFAULT_COOLDOWN_MS = 6_000;

    private final long cooldownMs;
    private long lastSwitchMs = Long.MIN_VALUE / 2;

    /**
     * Creates a switch with the {@linkplain #DEFAULT_COOLDOWN_MS default cooldown}. The first switch
     * is always allowed.
     */
    public CostlySwitch() {
        this(DEFAULT_COOLDOWN_MS);
    }

    /**
     * Creates a switch that must recharge for {@code cooldownMs} milliseconds after each use.
     * @throws IllegalArgumentException if {@code cooldownMs} is negative
     */
    public CostlySwitch(long cooldownMs) {
        if (cooldownMs < 0) {
            throw new IllegalArgumentException("cooldownMs must not be negative");
        }
        this.cooldownMs = cooldownMs;
    }

    @Override
    public String name() {
        return "Cooldown";
    }

    @Override
    public String description() {
        return "Switching drains the spell: wait " + cooldownMs / 1000 + " s before switching again.";
    }

    /** Milliseconds until the next switch is allowed (0 when ready). */
    public long remainingMs(long nowMs) {
        return Math.max(0, lastSwitchMs + cooldownMs - nowMs);
    }

    @Override
    public Optional<String> blockedReason(SwitchContext context) {
        long remaining = remainingMs(context.nowMs());
        if (remaining == 0) {
            return Optional.empty();
        }
        long seconds = (remaining + 999) / 1000;
        return Optional.of("Spell recharging: " + seconds + " s");
    }

    @Override
    public void onSwitched(SwitchContext context) {
        lastSwitchMs = context.nowMs();
    }
}
