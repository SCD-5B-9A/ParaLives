package com.paralives.engine.input;

import com.paralives.engine.settings.AppSettings;
import com.paralives.engine.settings.SettingsStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Canvas;
import java.awt.event.KeyEvent;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerControlsTest {
    @TempDir
    Path tempDir;

    private AppSettings settings() {
        return new AppSettings(new SettingsStore(tempDir.resolve("settings.properties")));
    }

    @Test
    void bothPlayersMoveAtTheSameTimeOnOneKeyboard() {
        KeyboardState keyboard = new KeyboardState();
        AppSettings settings = settings();
        PlayerControls kingOne = PlayerControls.sharedKeyboard(keyboard, settings, PlayerId.PLAYER_A);
        PlayerControls kingTwo = PlayerControls.sharedKeyboard(keyboard, settings, PlayerId.PLAYER_B);

        // King 1 holds D, then King 2 presses Left while D is still held.
        keyboard.handle(event(KeyEvent.KEY_PRESSED, KeyEvent.VK_D));
        keyboard.handle(event(KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT));

        assertTrue(kingOne.isRightHeld(), "King 1 must keep moving while King 2 presses a key");
        assertTrue(kingTwo.isLeftHeld());
        assertFalse(kingOne.isLeftHeld(), "arrow keys must not move King 1 on a shared keyboard");
        assertFalse(kingTwo.isRightHeld(), "WASD must not move King 2 on a shared keyboard");

        keyboard.handle(event(KeyEvent.KEY_RELEASED, KeyEvent.VK_D));
        assertFalse(kingOne.isRightHeld());
        assertTrue(kingTwo.isLeftHeld(), "releasing D must not stop King 2");
    }

    @Test
    void soloPlayerCanUseEitherBindingSet() {
        KeyboardState keyboard = new KeyboardState();
        PlayerControls solo = PlayerControls.soloKeyboard(keyboard, settings());

        keyboard.press(KeyEvent.VK_RIGHT);
        assertTrue(solo.isRightHeld());
        keyboard.clear();
        keyboard.press(KeyEvent.VK_A);
        assertTrue(solo.isLeftHeld());
    }

    @Test
    void interactFiresOncePerPress() {
        KeyboardState keyboard = new KeyboardState();
        PlayerControls kingOne = PlayerControls.sharedKeyboard(keyboard, settings(), PlayerId.PLAYER_A);

        keyboard.press(KeyEvent.VK_E);
        assertTrue(kingOne.consumeInteractPress());
        assertFalse(kingOne.consumeInteractPress(), "holding E must not re-trigger every tick");
        keyboard.release(KeyEvent.VK_E);
        assertFalse(kingOne.consumeInteractPress());
        keyboard.press(KeyEvent.VK_E);
        assertTrue(kingOne.consumeInteractPress());
    }

    @Test
    void resetEdgesIgnoresKeyHeldFromADialog() {
        KeyboardState keyboard = new KeyboardState();
        PlayerControls kingTwo = PlayerControls.sharedKeyboard(keyboard, settings(), PlayerId.PLAYER_B);

        keyboard.press(KeyEvent.VK_ENTER); // e.g. Enter used to close a puzzle dialog
        kingTwo.resetEdges();
        assertFalse(kingTwo.consumeInteractPress());
    }

    private static KeyEvent event(int id, int keyCode) {
        return new KeyEvent(new Canvas(), id, 0L, 0, keyCode, KeyEvent.CHAR_UNDEFINED);
    }
}
