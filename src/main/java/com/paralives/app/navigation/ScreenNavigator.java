package com.paralives.app.navigation;

import java.nio.file.Path;

public interface ScreenNavigator {
    void showScreen(String screenName);

    default void showAnimation(String animationFileName, Runnable onComplete) {
        if (onComplete != null) {
            onComplete.run();
        }
    }

    default void showAnimation(Path videoPath, String promptText,
                               boolean allowImmediateAdvance, Runnable onComplete) {
        if (onComplete != null) {
            onComplete.run();
        }
    }
}
