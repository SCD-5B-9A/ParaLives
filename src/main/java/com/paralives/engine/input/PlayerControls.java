package com.paralives.engine.input;

import com.paralives.engine.settings.AppSettings;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Reads one player's movement and interact state from a shared {@link KeyboardState}.
 *
 * <p>On a shared keyboard each player uses only their own bindings (Player A: WASD + E,
 * Player B: arrows + Enter by default). On a LAN game each laptop has a single player, so
 * that player may use either binding set.
 */
public final class PlayerControls {
    private final KeyboardState keyboard;
    private final AppSettings settings;
    private final Set<PlayerId> bindingSets;
    private boolean interactWasDown;

    private PlayerControls(KeyboardState keyboard, AppSettings settings, Set<PlayerId> bindingSets) {
        this.keyboard = Objects.requireNonNull(keyboard, "keyboard");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.bindingSets = bindingSets;
    }

    /** Controls for one player sharing the keyboard with another player. */
    public static PlayerControls sharedKeyboard(KeyboardState keyboard, AppSettings settings, PlayerId player) {
        return new PlayerControls(keyboard, settings, EnumSet.of(player));
    }

    /** Controls for the only player on this machine: both binding sets move them. */
    public static PlayerControls soloKeyboard(KeyboardState keyboard, AppSettings settings) {
        return new PlayerControls(keyboard, settings, EnumSet.allOf(PlayerId.class));
    }

    /** True while any of this player's move-left keys is held. */
    public boolean isLeftHeld() {
        return isHeld(GameCommand.MOVE_LEFT);
    }

    /** True while any of this player's move-right keys is held. */
    public boolean isRightHeld() {
        return isHeld(GameCommand.MOVE_RIGHT);
    }

    /**
     * Returns true exactly once per press of the interact key (rising edge), so holding the
     * key does not reopen a puzzle every tick.
     */
    public boolean consumeInteractPress() {
        boolean down = isHeld(GameCommand.INTERACT);
        boolean pressed = down && !interactWasDown;
        interactWasDown = down;
        return pressed;
    }

    /** Forgets the interact edge, e.g. after a dialog closed while the key was held. */
    public void resetEdges() {
        interactWasDown = isHeld(GameCommand.INTERACT);
    }

    /** Display name of this player's primary interact key, for on-screen hints. */
    public String interactKeyName() {
        PlayerId primary = bindingSets.contains(PlayerId.PLAYER_A) ? PlayerId.PLAYER_A : PlayerId.PLAYER_B;
        return InputHandler.keyName(keyFor(primary, GameCommand.INTERACT));
    }

    /** Display hint for movement keys, e.g. "A / D" or "A / D or ← / →". */
    public String movementHint() {
        List<String> parts = new ArrayList<>();
        for (PlayerId player : bindingSets) {
            parts.add(InputHandler.keyName(keyFor(player, GameCommand.MOVE_LEFT))
                    + " / " + InputHandler.keyName(keyFor(player, GameCommand.MOVE_RIGHT)));
        }
        return String.join(" or ", parts);
    }

    private boolean isHeld(GameCommand command) {
        for (PlayerId player : bindingSets) {
            if (keyboard.isDown(keyFor(player, command))) {
                return true;
            }
        }
        return false;
    }

    private int keyFor(PlayerId player, GameCommand command) {
        return player == PlayerId.PLAYER_A
                ? settings.getPlayerAKey(command)
                : settings.getPlayerBKey(command);
    }
}
