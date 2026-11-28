package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.components.RealmScrollPanel;
import com.paralives.app.view.overlay.PauseOverlay;
import com.paralives.app.view.overlay.Puzzle1Dialog;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import java.awt.BorderLayout;

public class GameScreen extends BaseScreen {
    private final InputHandler inputHandler;
    private final RealmScrollPanel realmScrollPanel;

    public GameScreen(AppPresenter presenter, JFrame owner, AppSettings settings) {
        setLayout(new BorderLayout());
        setFocusable(true);
        inputHandler = new InputHandler(settings);

        JLayeredPane layeredPane = new JLayeredPane();
        layeredPane.setLayout(null);
        add(layeredPane, BorderLayout.CENTER);

        Runnable openPauseOverlay = () -> openPauseMenu(owner, presenter);
        Runnable openPuzzle1 = () -> openPuzzle1Dialog(owner);

        realmScrollPanel = new RealmScrollPanel(settings, openPauseOverlay, openPuzzle1);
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

    private void openPauseMenu(JFrame owner, AppPresenter presenter) {
        realmScrollPanel.pause();
        new PauseOverlay(
                owner,
                presenter,
                realmScrollPanel::resume,
                realmScrollPanel::pause).setVisible(true);
    }

    private void openPuzzle1Dialog(JFrame owner) {
        realmScrollPanel.pause();
        new Puzzle1Dialog(owner, realmScrollPanel::markPuzzle1Solved).setVisible(true);
        realmScrollPanel.resume();
    }

    public InputHandler getInputHandler() {
        return inputHandler;
    }
}
