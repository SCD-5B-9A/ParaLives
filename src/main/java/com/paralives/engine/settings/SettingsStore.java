package com.paralives.engine.settings;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Key/value settings persisted as a Java properties file. Missing or malformed values fall back to the
 * caller's default.
 */
public class SettingsStore {
    private final Path path;
    private final Properties properties = new Properties();

    /**
     * Opens the store at {@code path}, loading it if the file exists.
     * @throws IllegalStateException if the existing file cannot be read
     */
    public SettingsStore(Path path) {
        this.path = path;
        load();
    }

    /** The store at {@code ~/.paralives/settings.properties}. */
    public static SettingsStore defaultStore() {
        return new SettingsStore(Paths.get(
                System.getProperty("user.home"),
                ".paralives",
                "settings.properties"));
    }

    private void load() {
        if (!Files.exists(path)) {
            return;
        }
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load settings: " + path, exception);
        }
    }

    /**
     * Writes all values to the file, creating its directory if needed.
     * @throws IllegalStateException if the file cannot be written
     */
    public void save() {
        try {
            Files.createDirectories(path.getParent());
            try (OutputStream output = Files.newOutputStream(path)) {
                properties.store(output, "ParaLives settings");
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to save settings: " + path, exception);
        }
    }

    /** The integer stored under {@code key}, or {@code defaultValue} if absent or not a number. */
    public int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(properties.getProperty(key, Integer.toString(defaultValue)));
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    /**
     * The boolean stored under {@code key}, or {@code defaultValue} if absent; anything other than
     * "true" reads as false.
     */
    public boolean getBoolean(String key, boolean defaultValue) {
        return Boolean.parseBoolean(properties.getProperty(key, Boolean.toString(defaultValue)));
    }

    /** Sets an integer value in memory; call {@link #save()} to persist it. */
    public void setInt(String key, int value) {
        properties.setProperty(key, Integer.toString(value));
    }

    /** Sets a boolean value in memory; call {@link #save()} to persist it. */
    public void setBoolean(String key, boolean value) {
        properties.setProperty(key, Boolean.toString(value));
    }

    /** Location of the backing file. */
    public Path getPath() {
        return path;
    }
}
