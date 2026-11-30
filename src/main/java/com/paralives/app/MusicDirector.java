package com.paralives.app;

import com.paralives.app.view.ScreenNames;
import com.paralives.engine.sound.SoundManager;
import com.paralives.engine.sound.SoundPaths;

/**
 * Chooses the background music for whatever is on screen: the theme keeps playing across the
 * menus and the game (without restarting) and pauses while a cutscene plays its own audio.
 *
 * <p>Uses the gameplay theme everywhere for now; the menu theme file in the repo is only a
 * 0.1 s placeholder.
 */
public final class MusicDirector {
    private static String currentScreen = "";

    private MusicDirector() {
    }

    /** Call whenever the visible screen changes. */
    public static synchronized void onScreen(String screenName) {
        currentScreen = screenName == null ? "" : screenName;
        refresh();
    }

    /** Re-applies the music, e.g. after the player un-mutes in Settings. */
    public static synchronized void refresh() {
        SoundManager sound = SoundManager.getInstance();
        if (ScreenNames.INTRO.equals(currentScreen) || ScreenNames.ANIMATION.equals(currentScreen)) {
            sound.stopBGM();
        } else if (!sound.isMuted() && !sound.isBGMPlaying()) {
            sound.playBGM(SoundPaths.BGM_GAMEPLAY);
        }
    }
}
