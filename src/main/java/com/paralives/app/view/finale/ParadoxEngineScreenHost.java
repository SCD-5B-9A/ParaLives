package com.paralives.app.view.finale;

import javax.swing.JPanel;
import java.nio.file.Path;

/** Host services for showing the Paradox Engine's Phase 3 in the main game window. */
public interface ParadoxEngineScreenHost {
    void playCutscene(Path videoPath, boolean autoContinueOnEnd, Runnable onComplete);

    void showPuzzleScreen(JPanel screen);

    void closePuzzleScreen(JPanel screen);
}
