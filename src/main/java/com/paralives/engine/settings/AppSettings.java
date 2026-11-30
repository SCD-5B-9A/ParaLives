package com.paralives.engine.settings;

import com.paralives.engine.input.GameCommand;
import com.paralives.engine.sound.SoundManager;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/**
 * User preferences: master volume, mute, and each player's key bindings. Values are loaded from a
 * {@link SettingsStore} on construction (defaults where nothing is stored) and written back by {@link
 * #save()}.
 * Volume and mute changes are pushed to the {@link SoundManager} immediately, but are only persisted
 * on save. Key codes are {@link java.awt.event.KeyEvent} codes; defaults are WASD + E for Player A and
 * the arrow keys + Enter for Player B.
 */
public class AppSettings {
    private final SettingsStore store;
    private int masterVolume = 80;
    private boolean muted;
    private final Map<GameCommand, Integer> playerAKeyBindings = new EnumMap<>(GameCommand.class);
    private final Map<GameCommand, Integer> playerBKeyBindings = new EnumMap<>(GameCommand.class);

    /** Creates settings backed by the default store in the user's home directory. */
    public AppSettings() {
        this(SettingsStore.defaultStore());
    }

    /**
     * Creates settings backed by {@code store}, applying stored volume and mute to the {@link
     * SoundManager}.
     */
    public AppSettings(SettingsStore store) {
        this.store = store;
        loadDefaults();
        load();
    }

    private void loadDefaults() {
        playerAKeyBindings.put(GameCommand.MOVE_UP, 87);
        playerAKeyBindings.put(GameCommand.MOVE_DOWN, 83);
        playerAKeyBindings.put(GameCommand.MOVE_LEFT, 65);
        playerAKeyBindings.put(GameCommand.MOVE_RIGHT, 68);
        playerAKeyBindings.put(GameCommand.INTERACT, 69);

        playerBKeyBindings.put(GameCommand.MOVE_UP, 38);
        playerBKeyBindings.put(GameCommand.MOVE_DOWN, 40);
        playerBKeyBindings.put(GameCommand.MOVE_LEFT, 37);
        playerBKeyBindings.put(GameCommand.MOVE_RIGHT, 39);
        playerBKeyBindings.put(GameCommand.INTERACT, 10);
    }

    private void load() {
        masterVolume = store.getInt("master_volume", masterVolume);
        muted = store.getBoolean("muted", muted);
        for (GameCommand command : GameCommand.values()) {
            playerAKeyBindings.put(command, store.getInt(
                    "key.player_a." + command.name(),
                    playerAKeyBindings.get(command)));
            playerBKeyBindings.put(command, store.getInt(
                    "key.player_b." + command.name(),
                    playerBKeyBindings.get(command)));
        }
        applySoundSettings();
    }
    
    // Applies current settings to SoundManager
    private void applySoundSettings() {
        SoundManager soundManager = SoundManager.getInstance();
        soundManager.setVolume(masterVolume / 100.0f);
        soundManager.setMuted(muted);
    }

    /**
     * Writes the current settings to the store and flushes it to disk.
     * @throws IllegalStateException if the file cannot be written
     */
    public void save() {
        store.setInt("master_volume", masterVolume);
        store.setBoolean("muted", muted);
        for (GameCommand command : GameCommand.values()) {
            store.setInt("key.player_a." + command.name(), playerAKeyBindings.get(command));
            store.setInt("key.player_b." + command.name(), playerBKeyBindings.get(command));
        }
        store.save();
    }

    /** Master volume as a percentage, 0-100. */
    public int getMasterVolume() {
        return masterVolume;
    }

    /** Sets the master volume (clamped to 0-100) and applies it to the {@link SoundManager}. */
    public void setMasterVolume(int masterVolume) {
        this.masterVolume = Math.max(0, Math.min(100, masterVolume));
        SoundManager.getInstance().setVolume(this.masterVolume / 100.0f);
    }

    /** True if all sound is muted. */
    public boolean isMuted() {
        return muted;
    }

    /** Mutes or unmutes all sound, applying the change to the {@link SoundManager} immediately. */
    public void setMuted(boolean muted) {
        this.muted = muted;
        SoundManager.getInstance().setMuted(muted);
    }

    /** Key code currently bound to {@code command} for Player A. */
    public int getPlayerAKey(GameCommand command) {
        return playerAKeyBindings.get(command);
    }

    /** Key code currently bound to {@code command} for Player B. */
    public int getPlayerBKey(GameCommand command) {
        return playerBKeyBindings.get(command);
    }

    /**
     * Binds {@code command} to {@code keyCode} for Player A.
     * @return false (and changes nothing) if the key is already used by another Player A command or by
     *      any Player B command
     */
    public boolean rebindPlayerA(GameCommand command, int keyCode) {
        if (isKeyUsedByPlayerA(keyCode, command) || isKeyUsedByPlayerB(keyCode)) {
            return false;
        }
        playerAKeyBindings.put(command, keyCode);
        return true;
    }

    /**
     * Binds {@code command} to {@code keyCode} for Player B.
     * @return false (and changes nothing) if the key is already used by another Player B command or by
     *      any Player A command
     */
    public boolean rebindPlayerB(GameCommand command, int keyCode) {
        if (isKeyUsedByPlayerB(keyCode, command) || isKeyUsedByPlayerA(keyCode)) {
            return false;
        }
        playerBKeyBindings.put(command, keyCode);
        return true;
    }

    /** Restores the default key bindings for both players (volume and mute are untouched). */
    public void resetKeyBindings() {
        loadDefaults();
    }

    private boolean isKeyUsedByPlayerA(int keyCode) {
        return playerAKeyBindings.containsValue(keyCode);
    }

    private boolean isKeyUsedByPlayerA(int keyCode, GameCommand ignoredCommand) {
        return playerAKeyBindings.entrySet().stream()
                .anyMatch(entry -> entry.getKey() != ignoredCommand && entry.getValue() == keyCode);
    }

    private boolean isKeyUsedByPlayerB(int keyCode) {
        return playerBKeyBindings.containsValue(keyCode);
    }

    private boolean isKeyUsedByPlayerB(int keyCode, GameCommand ignoredCommand) {
        return playerBKeyBindings.entrySet().stream()
                .anyMatch(entry -> entry.getKey() != ignoredCommand && entry.getValue() == keyCode);
    }

    /** Location of the settings file. */
    public Path getConfigPath() {
        return store.getPath();
    }
}
