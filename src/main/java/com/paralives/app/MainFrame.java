package com.paralives.app;

import com.paralives.app.navigation.ScreenNavigator;
import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.ScreenNames;
import com.paralives.app.view.media.AnimationScreen;
import com.paralives.app.view.screens.GameScreen;
import com.paralives.app.view.screens.LeaderboardScreen;
import com.paralives.app.view.screens.LoginScreen;
import com.paralives.app.view.screens.MainMenuScreen;
import com.paralives.app.view.screens.RegisterScreen;
import com.paralives.app.view.screens.SaveSlotScreen;
import com.paralives.app.view.screens.SettingsScreen;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JFrame;
import javax.swing.JPanel;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.nio.file.Path;

public class MainFrame extends JFrame implements ScreenNavigator {
    public static final int FRAME_WIDTH = 1280;
    public static final int FRAME_HEIGHT = 720;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel screenPanel = new JPanel(cardLayout);
    private final AppPresenter presenter;
    private final AppSettings settings;
    private AnimationScreen animationScreen;
    private JPanel puzzleScreen;

    public MainFrame() {
        super("ParaLives");
        settings = new AppSettings();
        presenter = new AppPresenter(this, settings);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(true);
        setMinimumSize(new Dimension(FRAME_WIDTH, FRAME_HEIGHT));
        setSize(new Dimension(FRAME_WIDTH, FRAME_HEIGHT));
        setLocationRelativeTo(null);

        registerScreens();
        add(screenPanel);
        if (!applyDevAutostart(System.getProperty("paralives.autostart"))) {
            showScreen(ScreenNames.INTRO);
        }
    }

    /**
     * Developer shortcut that skips the intro and menus, handy for testing LAN play with two
     * windows on one laptop. Pass one of:
     * {@code -Dparalives.autostart=local}, {@code solo:Rift}, {@code host:54545} or
     * {@code join:127.0.0.1:54545}.
     *
     * @return true if a game was started
     */
    private boolean applyDevAutostart(String spec) {
        if (spec == null || spec.isBlank()) {
            return false;
        }
        String[] parts = spec.trim().split(":");
        presenter.skipPrologue();
        try {
            switch (parts[0].toLowerCase()) {
                case "local" -> presenter.startLocalGame();
                case "solo" -> presenter.startSoloGame(parts.length > 1 ? parts[1] : "Instant");
                case "host" -> presenter.hostGame(parts.length > 1 ? Integer.parseInt(parts[1]) : 54545);
                case "join" -> presenter.joinGame(parts.length > 1 ? parts[1] : "127.0.0.1",
                        parts.length > 2 ? Integer.parseInt(parts[2]) : 54545);
                default -> {
                    return false;
                }
            }
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private void registerScreens() {
        animationScreen = new AnimationScreen(
                AnimationScreen.animationPath("intro.mp4"),
                settings,
                presenter::finishIntro);

        screenPanel.add(animationScreen, ScreenNames.INTRO);
        screenPanel.add(new LoginScreen(presenter), ScreenNames.LOGIN);
        screenPanel.add(new RegisterScreen(presenter), ScreenNames.REGISTER);
        screenPanel.add(new MainMenuScreen(presenter), ScreenNames.MAIN_MENU);
        screenPanel.add(new SaveSlotScreen(presenter), ScreenNames.SAVE_SLOTS);
        screenPanel.add(new SettingsScreen(presenter, settings), ScreenNames.SETTINGS);
        screenPanel.add(new GameScreen(presenter, this, settings), ScreenNames.GAME);
        screenPanel.add(new LeaderboardScreen(presenter), ScreenNames.LEADERBOARD);
    }

    @Override
    public void showScreen(String screenName) {
        if (ScreenNames.INTRO.equals(screenName)) {
            animationScreen.setVideo(AnimationScreen.animationPath("intro.mp4"), presenter::finishIntro);
        }
        cardLayout.show(screenPanel, screenName);
        MusicDirector.onScreen(screenName);
    }

    @Override
    public void showAnimation(String animationFileName, Runnable onComplete) {
        showAnimation(AnimationScreen.animationPath(animationFileName),
                AnimationScreen.DEFAULT_PROMPT, false, onComplete);
    }

    @Override
    public void showAnimation(Path videoPath, String promptText,
                              boolean allowImmediateAdvance, Runnable onComplete) {
        animationScreen.setVideo(videoPath, promptText, allowImmediateAdvance, onComplete);
        cardLayout.show(screenPanel, ScreenNames.INTRO);
        MusicDirector.onScreen(ScreenNames.INTRO);
    }

    @Override
    public void showAnimation(Path videoPath, String promptText,
                              boolean allowImmediateAdvance, boolean autoContinueOnEnd,
                              Runnable onComplete) {
        animationScreen.setVideo(videoPath, promptText, allowImmediateAdvance,
                autoContinueOnEnd, onComplete);
        cardLayout.show(screenPanel, ScreenNames.INTRO);
        MusicDirector.onScreen(ScreenNames.INTRO);
    }

    @Override
    public void showPuzzleScreen(JPanel screen) {
        if (puzzleScreen != null && puzzleScreen != screen) {
            screenPanel.remove(puzzleScreen);
        }
        puzzleScreen = screen;
        if (screen.getParent() != screenPanel) {
            screenPanel.add(screen, "PARADOX_ENGINE");
        }
        cardLayout.show(screenPanel, "PARADOX_ENGINE");
        MusicDirector.onScreen(ScreenNames.GAME);
    }

    @Override
    public void closePuzzleScreen(JPanel screen) {
        if (puzzleScreen == screen) {
            screenPanel.remove(screen);
            puzzleScreen = null;
        }
        cardLayout.show(screenPanel, ScreenNames.GAME);
        MusicDirector.onScreen(ScreenNames.GAME);
    }
}
