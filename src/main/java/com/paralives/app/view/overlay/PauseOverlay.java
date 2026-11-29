package com.paralives.app.view.overlay;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;

public class PauseOverlay extends JDialog {
    public PauseOverlay(JFrame owner, AppPresenter presenter,
                        Runnable resumeAction, Runnable pauseAction) {
        this(owner, presenter);
        resumeActionOrDefault = resumeAction;
    }

    private Runnable resumeActionOrDefault = () -> {};

    public PauseOverlay(JFrame owner, AppPresenter presenter) {
        super(owner, "Game Paused", true);
        setResizable(false);
        setSize(420, 360);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE);
        panel.setBackground(KenneyUiTheme.SCREEN_BG);
        panel.setLayout(null);
        JLabel title = KenneyUiTheme.createTitleBanner("Paused", 70, 26, 280, 58, 28);
        panel.add(title);

        JButton resumeButton = createButton("Resume", 110, 108, 200, 50);
        resumeButton.addActionListener(event -> {
            dispose();
            resumeActionOrDefault.run();
        });
        panel.add(resumeButton);

        JButton settingsButton = createButton("Settings", 110, 168, 200, 50);
        settingsButton.addActionListener(event -> {
            dispose();
            presenter.openSettings();
        });
        panel.add(settingsButton);

        JButton quitButton = createButton("Quit to Main Menu", 110, 228, 200, 50);
        quitButton.addActionListener(event -> {
            dispose();
            presenter.openMainMenu();
        });
        panel.add(quitButton);

        setContentPane(panel);
    }

    private JButton createButton(String text, int x, int y, int width, int height) {
        return KenneyUiTheme.createPixelButton(text, x, y, width, height);
    }
}
