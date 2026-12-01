package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.overlay.PauseOverlay;
import com.paralives.app.view.puzzles.Puzzle5Dialog;
import com.paralives.app.view.realm.RealmCatalog;
import com.paralives.app.view.realm.RealmScrollPanel;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Rectangle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

// Static asset references used by the post-realm-1 scene transition.
// puzzle5.mp4 is the cutscene that plays after all puzzles are solved;
// 7.jfif is the new panoramic background for the next area.

public class GameScreen extends BaseScreen {
    // Cutscene played after Puzzle 3 is solved and the player walks ahead.
    private static final Path SCENE_TRANSITION_VIDEO =
            Path.of("resources", "Media", "Puzzles", "puzzle5.mp4");
    private static final Path CHAMBER_OPENING_VIDEO =
            AnimationScreen.puzzleAnimationPath("chamberOpened.mp4");
    // New panoramic background for the area beyond Realm 1's final puzzle.
    private static final Path SCENE_7_BACKGROUND =
            Path.of("resources", "Assets", "background", "realm_1", "7.jfif");
    // Player's world-X where the scene-change cutscene triggers (a few steps past guard-4 at x=5030).
    private static final double POST_PUZZLE3_TRIGGER_X = 5080.0;
    // Player restart position in the new background scene.
    private static final double NEW_SCENE_PLAYER_START_X = 120.0;
    // Extra pixels to raise the player sprite above the default ground line in the new scene.
    // Increase this value to push the sprite further up; set to 0 for default placement.
    private static final int NEW_SCENE_GROUND_OFFSET = 55;
    // Hard right-wall in the new scene: player stops just before the gate.
    private static final double NEW_SCENE_RIGHT_WALL_X = 960.0;

    private final AppPresenter presenter;
    private final JFrame owner;
    private final InputHandler inputHandler;
    private final RealmScrollPanel realmScrollPanel;

    public GameScreen(AppPresenter presenter, JFrame owner, AppSettings settings) {
        this.presenter = presenter;
        this.owner = owner;
        setLayout(new BorderLayout());
        setFocusable(true);
        inputHandler = new InputHandler(settings);

        JLayeredPane layeredPane = new JLayeredPane();
        layeredPane.setLayout(null);
        add(layeredPane, BorderLayout.CENTER);

        Runnable openPauseOverlay = () -> openPauseMenu(owner, presenter);
        realmScrollPanel = RealmCatalog.createRealm1Panel(
                owner, settings, openPauseOverlay, this::launchPuzzleWithIntro);
        realmScrollPanel.setBounds(0, 0, 1280, 720);
        layeredPane.add(realmScrollPanel, JLayeredPane.DEFAULT_LAYER);

        // After the last puzzle is cleared and the player walks past the threshold,
        // play the closing cutscene then swap in the new background.
        realmScrollPanel.setSceneTransitionTrigger(POST_PUZZLE3_TRIGGER_X, this::triggerPostRealm1Transition);

        JButton pauseButton = createButton("Pause", 1100, 20, 145, 42);
        pauseButton.setFocusable(false);
        pauseButton.addActionListener(event -> openPauseOverlay.run());
        layeredPane.add(pauseButton, JLayeredPane.PALETTE_LAYER);

        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                int width = getWidth();
                int height = getHeight();
                realmScrollPanel.setBounds(0, 0, width, height);
                pauseButton.setBounds(Math.max(20, width - 170), 20, 145, 42);
            }
        });
    }

    private void launchPuzzleWithIntro(Path introAnimationPath, Runnable dialogLauncher) {
        if (introAnimationPath != null && Files.isRegularFile(introAnimationPath)) {
            presenter.playAnimation(
                    introAnimationPath,
                    AnimationScreen.PUZZLE_START_PROMPT,
                    false,
                    () -> {
                        presenter.openGame();
                        SwingUtilities.invokeLater(() -> runModalPuzzle(dialogLauncher));
                    });
            return;
        }
        runModalPuzzle(dialogLauncher);
    }

    private void runModalPuzzle(Runnable dialogLauncher) {
        realmScrollPanel.pause();
        dialogLauncher.run();
        realmScrollPanel.resume();
    }

    private void openPauseMenu(JFrame owner, AppPresenter presenter) {
        realmScrollPanel.pause();
        new PauseOverlay(
                owner,
                presenter,
                realmScrollPanel::resume,
                realmScrollPanel::pause).setVisible(true);
    }

    /**
     * Plays puzzle5.mp4 (with the "Press Enter to start" overlay appearing only
     * at the end of the video), then replaces the realm background with 7.jfif
     * and resets the player to the far-left starting position.
     */
    private void triggerPostRealm1Transition() {
        presenter.playAnimation(
                SCENE_TRANSITION_VIDEO,
                AnimationScreen.PUZZLE_START_PROMPT,
                false,            // overlay appears only after video ends (same as intro behaviour)
                () -> SwingUtilities.invokeLater(() -> {
                    presenter.openGame();
                    realmScrollPanel.loadNewBackground(
                            SCENE_7_BACKGROUND,
                            NEW_SCENE_PLAYER_START_X,
                            NEW_SCENE_GROUND_OFFSET,
                            NEW_SCENE_RIGHT_WALL_X);
                    realmScrollPanel.setSceneClickTrigger(
                            new Rectangle(560, 870, 760, 280),
                            () -> openParadoxEngine(owner));
                    realmScrollPanel.resume();
                }));
    }

    private void openParadoxEngine(JFrame owner) {
        realmScrollPanel.pause();
        AtomicBoolean puzzleSolved = new AtomicBoolean(false);
        try {
            new Puzzle5Dialog(owner, () -> {
                realmScrollPanel.clearSceneClickTrigger();
                puzzleSolved.set(true);
            }).setVisible(true);
        } finally {
            if (puzzleSolved.get()) {
                presenter.playAnimation(
                        CHAMBER_OPENING_VIDEO,
                        AnimationScreen.DEFAULT_PROMPT,
                        false,
                        () -> SwingUtilities.invokeLater(() -> {
                            presenter.openGame();
                            realmScrollPanel.resume();
                        }));
            } else {
                realmScrollPanel.resume();
            }
        }
    }

    public InputHandler getInputHandler() {
        return inputHandler;
    }
}
