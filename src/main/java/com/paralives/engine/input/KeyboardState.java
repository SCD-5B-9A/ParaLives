package com.paralives.engine.input;

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which keys are currently held down.
 *
 * <p>Movement used to be driven by the operating system's key-repeat events, and key-repeat
 * only repeats the most recently pressed key. Holding W and then pressing an arrow key
 * therefore silenced W, which is why one player "locked" the other. Sampling the held-key set
 * once per game tick lets any number of keys (and so both players) move at the same time.
 *
 * <p>When installed for a window, key events are captured globally through the
 * {@link KeyboardFocusManager}, so it does not matter which component has focus.
 * Events from other windows (puzzle dialogs, the pause menu) are ignored, and the state is
 * cleared whenever the window loses focus so no key stays "stuck" down.
 */
public final class KeyboardState {
    private final Set<Integer> heldKeys = ConcurrentHashMap.newKeySet();
    private Window window;
    private KeyEventDispatcher dispatcher;
    private PropertyChangeListener focusListener;

    public void press(int keyCode) {
        if (keyCode != KeyEvent.VK_UNDEFINED) {
            heldKeys.add(keyCode);
        }
    }

    public void release(int keyCode) {
        heldKeys.remove(keyCode);
    }

    public boolean isDown(int keyCode) {
        return keyCode != KeyEvent.VK_UNDEFINED && heldKeys.contains(keyCode);
    }

    /** Returns true if any of the given key codes is held. */
    public boolean isAnyDown(int... keyCodes) {
        for (int keyCode : keyCodes) {
            if (isDown(keyCode)) {
                return true;
            }
        }
        return false;
    }

    public void clear() {
        heldKeys.clear();
    }

    /** Applies a raw key event; returns true if the event was a press or release. */
    public boolean handle(KeyEvent event) {
        if (event.getID() == KeyEvent.KEY_PRESSED) {
            press(event.getKeyCode());
            return true;
        }
        if (event.getID() == KeyEvent.KEY_RELEASED) {
            release(event.getKeyCode());
            return true;
        }
        return false;
    }

    /**
     * Starts capturing keys typed while {@code target} is the focused window.
     * Calling it again for another window moves the capture there.
     */
    public void install(Window target) {
        uninstall();
        this.window = target;
        KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        dispatcher = event -> {
            if (window != null && window.isFocused()) {
                handle(event);
            }
            return false; // never swallow the event; Swing components still receive it
        };
        focusListener = event -> clear();
        manager.addKeyEventDispatcher(dispatcher);
        manager.addPropertyChangeListener("focusedWindow", focusListener);
    }

    public void uninstall() {
        KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        if (dispatcher != null) {
            manager.removeKeyEventDispatcher(dispatcher);
            dispatcher = null;
        }
        if (focusListener != null) {
            manager.removePropertyChangeListener("focusedWindow", focusListener);
            focusListener = null;
        }
        window = null;
        clear();
    }
}
