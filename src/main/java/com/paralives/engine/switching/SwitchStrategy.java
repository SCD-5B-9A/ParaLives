package com.paralives.engine.switching;

import java.util.Optional;

/**
 * Strategy pattern: the rule that decides when a single player may switch between the two
 * kings (and so between the two realms). The game picks one implementation at the start of a
 * single-player run; {@link DimensionSwitcher} uses it without knowing which one it is.
 */
public interface SwitchStrategy {
    /** Short name shown in menus, e.g. "Instant". */
    String name();

    /** One-line explanation for the player. */
    String description();

    /** Why switching is not allowed right now, or empty if it is. */
    Optional<String> blockedReason(SwitchContext context);

    /** Called after a switch happened (e.g. to start a cooldown). */
    default void onSwitched(SwitchContext context) {
    }

    /** HUD text describing the current switch state, e.g. "Q: switch" or "Recharging 3s". */
    default String status(SwitchContext context) {
        return blockedReason(context).orElse("Q: switch king");
    }
}
