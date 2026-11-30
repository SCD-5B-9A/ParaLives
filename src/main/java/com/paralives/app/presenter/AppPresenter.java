package com.paralives.app.presenter;

import com.paralives.app.navigation.ScreenNavigator;
import com.paralives.engine.network.NetworkRole;
import com.paralives.engine.settings.AppSettings;

import java.nio.file.Path;

public class AppPresenter {
    /** Notified when the player leaves the game screen for the menus. */
    public interface GameSessionListener {
        void endGameSession();
    }

    private final ScreenNavigator navigator;
    private final AccountManager accounts = new AccountManager();
    private GameSessionListener gameSessionListener;
    private long gameSessionId;
    private final AppSettings settings;
    private NetworkRole networkRole = NetworkRole.LOCAL;
    private int networkPort = 54545;
    private String networkHostAddress = "127.0.0.1";

    public AppPresenter(ScreenNavigator navigator) {
        this(navigator, new AppSettings());
    }

    public AppPresenter(ScreenNavigator navigator, AppSettings settings) {
        this.navigator = navigator;
        this.settings = settings;
    }

    /** The signed-in player (account, database guest or offline guest). */
    public AccountManager getAccounts() {
        return accounts;
    }

    public AppSettings getSettings() {
        return settings;
    }

    public NetworkRole getNetworkRole() {
        return networkRole;
    }

    /** Changes every time a new game (local, hosted or joined) is started. */
    public long getGameSessionId() {
        return gameSessionId;
    }

    public void setGameSessionListener(GameSessionListener listener) {
        this.gameSessionListener = listener;
    }

    public int getNetworkPort() {
        return networkPort;
    }

    public String getNetworkHostAddress() {
        return networkHostAddress;
    }

    public void hostGame(int port) {
        networkRole = NetworkRole.HOST;
        networkPort = port;
        startNewGame();
    }

    public void joinGame(String hostAddress, int port) {
        networkRole = NetworkRole.CLIENT;
        networkHostAddress = hostAddress.trim();
        networkPort = port;
        startNewGame();
    }

    /** Starts a split-screen game for two players sharing this keyboard. */
    public void startLocalGame() {
        networkRole = NetworkRole.LOCAL;
        startNewGame();
    }

    private void startNewGame() {
        endGameSession();
        gameSessionId++;
        openGame();
    }

    private void endGameSession() {
        if (gameSessionListener != null) {
            gameSessionListener.endGameSession();
        }
    }

    public void useLocalGame() {
        networkRole = NetworkRole.LOCAL;
    }

    public void openIntro() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.INTRO);
    }

    /** After the intro: the main menu if someone is signed in, otherwise the login screen. */
    public void finishIntro() {
        if (accounts.isSignedIn()) {
            openMainMenu();
        } else {
            navigator.showScreen(com.paralives.app.view.ScreenNames.LOGIN);
        }
    }

    public void playAnimation(String animationFileName, Runnable onComplete) {
        navigator.showAnimation(animationFileName, onComplete);
    }

    public void playAnimation(Path videoPath, String promptText,
                              boolean allowImmediateAdvance, Runnable onComplete) {
        navigator.showAnimation(videoPath, promptText, allowImmediateAdvance, onComplete);
    }

    /** Called once a player has signed in (or chosen to play as a guest). */
    public void login() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.MAIN_MENU);
    }

    public void register() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.REGISTER);
    }

    /** A new account is signed in straight away. */
    public void completeRegistration() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.MAIN_MENU);
    }

    public void openMainMenu() {
        endGameSession();
        navigator.showScreen(com.paralives.app.view.ScreenNames.MAIN_MENU);
    }

    public void openSaveSlots() {
        useLocalGame();
        navigator.showScreen(com.paralives.app.view.ScreenNames.SAVE_SLOTS);
    }

    public void openSettings() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.SETTINGS);
    }

    /** Shows the game screen, continuing the current session (e.g. after a cutscene). */
    public void openGame() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.GAME);
    }

    public void openLeaderboard() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.LEADERBOARD);
    }

    public void logout() {
        endGameSession();
        accounts.logout();
        navigator.showScreen(com.paralives.app.view.ScreenNames.LOGIN);
    }
}
