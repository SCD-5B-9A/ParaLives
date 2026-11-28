package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.overlay.PauseOverlay;
import com.paralives.app.view.realm.RealmCatalog;
import com.paralives.app.view.realm.RealmScrollPanel;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.nio.file.Files;
import java.nio.file.Path;

public class GameScreen extends BaseScreen {
    private final AppPresenter presenter;
    private final InputHandler inputHandler;
    private final RealmScrollPanel realmScrollPanel;

    public GameScreen(AppPresenter presenter, JFrame owner, AppSettings settings) {
        this.presenter = presenter;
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

    public InputHandler getInputHandler() {
        return inputHandler;
    }
}
