package com.paralives.engine.input;

import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import com.paralives.engine.settings.AppSettings;
import com.paralives.engine.network.PlayerInput;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Swing key listener that maps raw key events to per-player {@link GameCommand}s using the key
 * bindings in {@link AppSettings}.
 * Presses are queued per player for one-shot commands, while a {@link KeyboardState} tracks which keys
 * are held so movement can be sampled every tick.
 */
public class InputHandler implements KeyListener {
    private final Queue<GameCommand> playerACommands = new ConcurrentLinkedQueue<>();
    private final Queue<GameCommand> playerBCommands = new ConcurrentLinkedQueue<>();
    private final AppSettings settings;
    // Held-key state: movement is sampled from this every tick so several keys can be held at
    // once. Relying only on key-repeat (the old behaviour) let one held key block the others.
    private final KeyboardState keyboard = new KeyboardState();

    /** Creates a handler with default key bindings. */
    public InputHandler() {
        this(new AppSettings());
    }

    /** Creates a handler that reads its bindings from {@code settings}. */
    public InputHandler(AppSettings settings) {
        this.settings = settings;
    }

    /** Starts listening to key events on {@code component}. */
    public void attach(Component component) {
        component.addKeyListener(this);
    }

    /** Stops listening to key events on {@code component}. */
    public void detach(Component component) {
        component.removeKeyListener(this);
    }

    /** Live queue of Player A's pending commands (not a copy). */
    public Queue<GameCommand> playerACommands() {
        return playerACommands;
    }

    /** Live queue of Player B's pending commands (not a copy). */
    public Queue<GameCommand> playerBCommands() {
        return playerBCommands;
    }

    /** Removes and returns Player A's oldest pending command, or null if there is none. */
    public GameCommand pollPlayerA() {
        return playerACommands.poll();
    }

    /** Removes and returns Player B's oldest pending command, or null if there is none. */
    public GameCommand pollPlayerB() {
        return playerBCommands.poll();
    }

    /** Discards all pending commands and forgets every held key. */
    public void clear() {
        playerACommands.clear();
        playerBCommands.clear();
        keyboard.clear();
    }

    /** True while the given player's binding for {@code command} is physically held. */
    public boolean isHeld(PlayerId playerId, GameCommand command) {
        int keyCode = playerId == PlayerId.PLAYER_A
                ? settings.getPlayerAKey(command)
                : settings.getPlayerBKey(command);
        return keyboard.isDown(keyCode);
    }

    /**
     * Builds a {@link PlayerInput} for one player from the keys currently held plus any queued
     * commands, which are drained by the call.
     * Queued presses make a key count even if it was released again before this tick.
     */
    public PlayerInput pollPlayerInput(PlayerId playerId) {
        PlayerInput input = new PlayerInput();
        input.setUp(isHeld(playerId, GameCommand.MOVE_UP));
        input.setDown(isHeld(playerId, GameCommand.MOVE_DOWN));
        input.setLeft(isHeld(playerId, GameCommand.MOVE_LEFT));
        input.setRight(isHeld(playerId, GameCommand.MOVE_RIGHT));
        Queue<GameCommand> commands = playerId == PlayerId.PLAYER_A
                ? playerACommands
                : playerBCommands;

        GameCommand command;
        while ((command = commands.poll()) != null) {
            switch (command) {
                case MOVE_UP -> input.setUp(true);
                case MOVE_DOWN -> input.setDown(true);
                case MOVE_LEFT -> input.setLeft(true);
                case MOVE_RIGHT -> input.setRight(true);
                case INTERACT -> input.setInteract(true);
            }
        }
        return input;
    }

    @Override
    public void keyTyped(KeyEvent event) {
        // Movement commands are dispatched only by keyPressed.
    }

    @Override
    public void keyPressed(KeyEvent event) {
        if (event.isConsumed()) {
            return;
        }
        boolean repeat = keyboard.isDown(event.getKeyCode());
        keyboard.press(event.getKeyCode());
        if (repeat) {
            return; // OS key-repeat: the key is already tracked as held
        }

        GameCommand command = mapPlayerA(event);
        if (command != null) {
            playerACommands.offer(command);
            event.consume();
            return;
        }

        command = mapPlayerB(event);
        if (command != null) {
            playerBCommands.offer(command);
            event.consume();
        }
    }

    @Override
    public void keyReleased(KeyEvent event) {
        keyboard.release(event.getKeyCode());
    }

    private GameCommand mapPlayerA(KeyEvent event) {
        for (GameCommand command : GameCommand.values()) {
            if (settings.getPlayerAKey(command) == event.getKeyCode()) {
                return command;
            }
        }
        return null;
    }

    private GameCommand mapPlayerB(KeyEvent event) {
        for (GameCommand command : GameCommand.values()) {
            if (settings.getPlayerBKey(command) == event.getKeyCode()) {
                return command;
            }
        }
        return null;
    }

    /** Human-readable name of a key code; "Unbound" for 0. */
    public static String keyName(int keyCode) {
        if (keyCode == 0) {
            return "Unbound";
        }
        return KeyEvent.getKeyText(keyCode);
    }
}
