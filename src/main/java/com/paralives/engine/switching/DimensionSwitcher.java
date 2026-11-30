package com.paralives.engine.switching;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.input.PlayerId;

import java.util.Objects;
import java.util.Optional;

/**
 * Single-player control: one player drives one king at a time and switches to the other king
 * (the other realm) when the chosen {@link SwitchStrategy} allows it. Publishes
 * {@link GameEvent.DimensionSwitched} on the event bus after every switch.
 */
public final class DimensionSwitcher {
    /** Outcome of a switch request; {@code message} explains a refusal. */
    public record Result(boolean switched, PlayerId activeKing, String message) {
    }

    private final SwitchStrategy strategy;
    private final GameEventBus events;
    private PlayerId active = PlayerId.PLAYER_A;

    /**
     * Creates a switcher that starts on Player A's king.
     * @param events bus to publish switch events on; may be null to publish nothing
     */
    public DimensionSwitcher(SwitchStrategy strategy, GameEventBus events) {
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.events = events;
    }

    /** The rule deciding when switching is allowed. */
    public SwitchStrategy strategy() {
        return strategy;
    }

    /** The king the player controls right now. */
    public PlayerId activeKing() {
        return active;
    }

    /** The king that is waiting in the other realm. */
    public PlayerId inactiveKing() {
        return other(active);
    }

    /** Puts control on {@code king} without a switch (when continuing a saved game). */
    public void restoreActiveKing(PlayerId king) {
        this.active = Objects.requireNonNull(king, "king");
    }

    /**
     * Tries to switch to the other king.
     *
     * @param worldX     the active king's current position
     * @param sceneIndex the active realm's current scene
     */
    public Result trySwitch(long nowMs, double worldX, int sceneIndex) {
        SwitchContext context = new SwitchContext(nowMs, active, worldX, sceneIndex);
        Optional<String> blocked = strategy.blockedReason(context);
        if (blocked.isPresent()) {
            return new Result(false, active, blocked.get());
        }
        PlayerId from = active;
        active = other(active);
        strategy.onSwitched(context);
        if (events != null) {
            events.publish(new GameEvent.DimensionSwitched(from, active, strategy.name()));
        }
        return new Result(true, active, "");
    }

    /** HUD text for the current state of the switch rule. */
    public String status(long nowMs, double worldX, int sceneIndex) {
        return strategy.status(new SwitchContext(nowMs, active, worldX, sceneIndex));
    }

    private static PlayerId other(PlayerId king) {
        return king == PlayerId.PLAYER_A ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
    }
}
