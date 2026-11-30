package com.paralives.engine.input;

import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import com.paralives.engine.settings.AppSettings;
import com.paralives.engine.network.PlayerInput;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class InputHandler implements KeyListener {
    private final Queue<GameCommand> playerACommands = new ConcurrentLinkedQueue<>();
    private final Queue<GameCommand> playerBCommands = new ConcurrentLinkedQueue<>();
    private final AppSettings settings;
    // Held-key state: movement is sampled from this every tick so several keys can be held at
    // once. Relying only on key-repeat (the old behaviour) let one held key block the others.
    private final KeyboardState keyboard = new KeyboardState();

    public InputHandler() {
        this(new AppSettings());
    }

    public InputHandler(AppSettings settings) {
        this.settings = settings;
    }

    public void attach(Component component) {
        component.addKeyListener(this);
    }

    public void detach(Component component) {
        component.removeKeyListener(this);
    }

    public Queue<GameCommand> playerACommands() {
        return playerACommands;
    }

    public Queue<GameCommand> playerBCommands() {
        return playerBCommands;
    }

    public GameCommand pollPlayerA() {
        return playerACommands.poll();
    }

    public GameCommand pollPlayerB() {
        return playerBCommands.poll();
    }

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

    public static String keyName(int keyCode) {
        if (keyCode == 0) {
            return "Unbound";
        }
        return KeyEvent.getKeyText(keyCode);
    }
}
