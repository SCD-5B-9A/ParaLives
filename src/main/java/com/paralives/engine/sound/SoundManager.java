package com.paralives.engine.sound;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Singleton that plays sound effects and looping background music from classpath WAV resources (see
 * {@link SoundPaths}).
 * Clips are loaded lazily and cached. A missing or unplayable file is reported on stderr and silently
 * skipped, never thrown.
 */
public class SoundManager {
    private static SoundManager instance;
    private final Map<String, Clip> soundCache;
    private Clip currentBGM;
    private float volume;
    private boolean muted;

    private SoundManager() {
        soundCache = new HashMap<>();
        volume = 0.5f;
        muted = false;
    }

    /** The shared instance. */
    // Returns the singleton instance of SoundManager
    public static synchronized SoundManager getInstance() {
        if (instance == null) {
            instance = new SoundManager();
        }
        return instance;
    }

    // Loads a sound file from resources and caches it
    private Clip loadSound(String resourcePath) {
        if (soundCache.containsKey(resourcePath)) {
            return soundCache.get(resourcePath);
        }

        try {
            InputStream audioSrc = getClass().getResourceAsStream(resourcePath);
            if (audioSrc == null) {
                System.err.println("Sound file not found: " + resourcePath);
                return null;
            }

            InputStream bufferedIn = new BufferedInputStream(audioSrc);
            AudioInputStream audioStream = AudioSystem.getAudioInputStream(bufferedIn);
            Clip clip = AudioSystem.getClip();
            clip.open(audioStream);

            soundCache.put(resourcePath, clip);
            return clip;
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            System.err.println("Error loading sound: " + resourcePath + " - " + e.getMessage());
            return null;
        }
    }

    /**
     * Plays a sound effect once from the start, restarting it if already playing. Does nothing while
     * muted.
     */
    // Plays a sound effect once
    public void playSFX(String soundPath) {
        if (muted) return;

        Clip clip = loadSound(soundPath);
        if (clip == null) return;

        clip.setFramePosition(0);
        setClipVolume(clip, volume);
        clip.start();
    }

    /**
     * Stops any current music and loops {@code soundPath} until stopped, at 60% of the master volume.
     * Does nothing while muted.
     */
    // Plays background music on loop
    public void playBGM(String soundPath) {
        if (muted) return;

        stopBGM();
        currentBGM = loadSound(soundPath);
        if (currentBGM == null) return;

        currentBGM.setFramePosition(0);
        setClipVolume(currentBGM, volume * 0.6f);
        currentBGM.loop(Clip.LOOP_CONTINUOUSLY);
    }

    /** True while the given sound effect is playing; false if it was never loaded. */
    // Returns true while the given sound is playing (used for looping footsteps)
    public boolean isPlaying(String soundPath) {
        Clip clip = soundCache.get(soundPath);
        return clip != null && clip.isRunning();
    }

    /** Stops the sound effect if it is playing. */
    // Stops one sound effect if it is playing
    public void stopSFX(String soundPath) {
        Clip clip = soundCache.get(soundPath);
        if (clip != null && clip.isRunning()) {
            clip.stop();
        }
    }

    /** True while background music is playing. */
    // Returns true while background music is playing
    public boolean isBGMPlaying() {
        return currentBGM != null && currentBGM.isRunning();
    }

    /** Stops the background music, if any. */
    // Stops the currently playing background music
    public void stopBGM() {
        if (currentBGM != null && currentBGM.isRunning()) {
            currentBGM.stop();
        }
    }

    /** Sets the master volume (clamped to 0.0-1.0) and re-applies it to the current music. */
    // Sets the volume level (0.0 to 1.0)
    public void setVolume(float volume) {
        this.volume = Math.max(0.0f, Math.min(1.0f, volume));
        
        if (currentBGM != null) {
            setClipVolume(currentBGM, this.volume * 0.6f);
        }
    }

    // Sets volume for a specific clip
    private void setClipVolume(Clip clip, float volume) {
        if (clip == null) return;

        try {
            FloatControl gainControl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float dB = (float) (Math.log10(volume) * 20.0);
            dB = Math.max(gainControl.getMinimum(), Math.min(dB, gainControl.getMaximum()));
            gainControl.setValue(dB);
        } catch (IllegalArgumentException e) {
            System.err.println("Volume control not supported for this clip");
        }
    }

    /** Mutes or unmutes; muting also stops the background music, which is not resumed on unmute. */
    // Mutes or unmutes all sounds
    public void setMuted(boolean muted) {
        this.muted = muted;
        if (muted) {
            stopBGM();
        }
    }

    /** True if sound is muted. */
    // Returns current mute state
    public boolean isMuted() {
        return muted;
    }

    /** The master volume, 0.0-1.0. */
    // Returns current volume level
    public float getVolume() {
        return volume;
    }

    /** Stops the music and closes and forgets every cached clip. */
    // Cleans up all loaded sound resources
    public void dispose() {
        stopBGM();
        for (Clip clip : soundCache.values()) {
            if (clip != null) {
                clip.close();
            }
        }
        soundCache.clear();
    }
}
