package com.paralives.app.view.overlay;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Font;

/** Pause menu: Resume, Restart Puzzle, Settings, Quit to Main Menu. */
public class PauseOverlay extends JDialog {
    private Runnable resumeActionOrDefault = () -> {};

    public PauseOverlay(JFrame owner, AppPresenter presenter,
                        Runnable resumeAction, Runnable pauseAction) {
        this(owner, presenter, resumeAction, pauseAction, null, null);
    }

    /**
     * @param restartName   name of the puzzle "Restart Puzzle" would restart (shown under the
     *                      button), or null when there is nothing to restart
     * @param restartAction restarts that puzzle for both kings; null disables the button
     */
    public PauseOverlay(JFrame owner, AppPresenter presenter, Runnable resumeAction, Runnable pauseAction,
                        String restartName, Runnable restartAction) {
        this(owner, presenter, restartName, restartAction);
        resumeActionOrDefault = resumeAction != null ? resumeAction : () -> {};
    }

    public PauseOverlay(JFrame owner, AppPresenter presenter) {
        this(owner, presenter, (String) null, (Runnable) null);
    }

    private PauseOverlay(JFrame owner, AppPresenter presenter, String restartName, Runnable restartAction) {
        super(owner, "Game Paused", true);
        setResizable(false);
        setSize(420, 440);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE);
        panel.setBackground(KenneyUiTheme.SCREEN_BG);
        panel.setLayout(null);
        JLabel title = KenneyUiTheme.createTitleBanner("Paused", 70, 26, 280, 58, 28);
        panel.add(title);

        JButton resumeButton = createButton("Resume", 90, 108, 240, 50);
        resumeButton.addActionListener(event -> {
            dispose();
            resumeActionOrDefault.run();
        });
        panel.add(resumeButton);

        JButton restartButton = createButton("Restart Puzzle", 90, 168, 240, 50);
        restartButton.setEnabled(restartAction != null);
        restartButton.setToolTipText(restartAction != null
                ? "Start " + restartName + " again for both kings"
                : "Open a puzzle first (solved puzzles can't be restarted)");
        restartButton.addActionListener(event -> {
            if (restartAction == null) {
                return;
            }
            boolean confirmed = ThemedDialog.create(this, "Restart Puzzle")
                    .line("Start " + restartName + " again for both kings?")
                    .buttons("Restart", "Cancel").show().filter("Restart"::equals).isPresent();
            if (confirmed) {
                restartAction.run();
                dispose();
                resumeActionOrDefault.run();
            }
        });
        panel.add(restartButton);
        JLabel restartHint = new JLabel(restartAction != null ? restartName : "No puzzle to restart",
                javax.swing.SwingConstants.CENTER);
        restartHint.setFont(KenneyUiTheme.font(Font.PLAIN, 13f));
        restartHint.setForeground(KenneyUiTheme.TEXT_CREAM);
        restartHint.setBounds(60, 220, 300, 20);
        panel.add(restartHint);

        JButton settingsButton = createButton("Settings", 90, 246, 240, 50);
        settingsButton.addActionListener(event -> {
            dispose();
            presenter.openSettings();
        });
        panel.add(settingsButton);

        JButton quitButton = createButton("Quit to Main Menu", 90, 306, 240, 50);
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
