package com.paralives.app.navigation;

import javax.swing.JPanel;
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

    default void showAnimation(Path videoPath, String promptText,
                               boolean allowImmediateAdvance, boolean autoContinueOnEnd,
                               Runnable onComplete) {
        showAnimation(videoPath, promptText, allowImmediateAdvance, onComplete);
    }

    default void showPuzzleScreen(JPanel screen) {
        showScreen(com.paralives.app.view.ScreenNames.GAME);
    }

    default void closePuzzleScreen(JPanel screen) {
        showScreen(com.paralives.app.view.ScreenNames.GAME);
    }
}
