package com.paralives.app.presenter;

import com.paralives.app.navigation.ScreenNavigator;
import com.paralives.db.model.Player;
import com.paralives.db.service.AuthService;
import com.paralives.db.service.SessionContext;
import com.paralives.engine.network.NetworkRole;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JOptionPane;
import java.nio.file.Path;
import java.util.Optional;

public class AppPresenter {
    private final ScreenNavigator navigator;
    private final AppSettings settings;
    private final AuthService authService;
    private NetworkRole networkRole = NetworkRole.LOCAL;
    private int networkPort = 54545;
    private String networkHostAddress = "127.0.0.1";

    public AppPresenter(ScreenNavigator navigator) {
        this(navigator, new AppSettings());
    }

    public AppPresenter(ScreenNavigator navigator, AppSettings settings) {
        this.navigator = navigator;
        this.settings = settings;
        this.authService = new AuthService();
    }

    public AppSettings getSettings() {
        return settings;
    }

    public NetworkRole getNetworkRole() {
        return networkRole;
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
        openGame();
    }

    public void joinGame(String hostAddress, int port) {
        networkRole = NetworkRole.CLIENT;
        networkHostAddress = hostAddress.trim();
        networkPort = port;
        openGame();
    }

    public void useLocalGame() {
        networkRole = NetworkRole.LOCAL;
    }

    public void openIntro() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.INTRO);
    }

    public void finishIntro() {
        openMainMenu();
    }

    public void playAnimation(String animationFileName, Runnable onComplete) {
        navigator.showAnimation(animationFileName, onComplete);
    }

    public void playAnimation(Path videoPath, String promptText,
                              boolean allowImmediateAdvance, Runnable onComplete) {
        navigator.showAnimation(videoPath, promptText, allowImmediateAdvance, onComplete);
    }

    public void login(String email, String password) {
        // Validate input
        if (email == null || email.trim().isEmpty()) {
            JOptionPane.showMessageDialog(null, 
                "Please enter your email address.", 
                "Login Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        if (password == null || password.trim().isEmpty()) {
            JOptionPane.showMessageDialog(null, 
                "Please enter your password.", 
                "Login Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        // Attempt authentication
        Optional<Player> playerOpt = authService.login(email.trim(), password);
        
        if (playerOpt.isPresent()) {
            Player player = playerOpt.get();
            
            // Store authenticated player in session
            SessionContext.getInstance().setCurrentPlayer(player);
            
            // Navigate to main menu
            navigator.showScreen(com.paralives.app.view.ScreenNames.MAIN_MENU);
        } else {
            // Authentication failed
            JOptionPane.showMessageDialog(null, 
                "Invalid email or password. Please try again.", 
                "Login Failed", 
                JOptionPane.ERROR_MESSAGE);
        }
    }

    public void register() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.REGISTER);
    }

    public void completeRegistration(String username, String email, String password) {
        // Validate input
        if (username == null || username.trim().isEmpty()) {
            JOptionPane.showMessageDialog(null, 
                "Please enter a username.", 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        if (email == null || email.trim().isEmpty()) {
            JOptionPane.showMessageDialog(null, 
                "Please enter your email address.", 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        if (password == null || password.trim().isEmpty()) {
            JOptionPane.showMessageDialog(null, 
                "Please enter a password.", 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        // Check if email already exists
        if (authService.emailExists(email.trim())) {
            JOptionPane.showMessageDialog(null, 
                "An account with this email already exists.", 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        // Attempt registration
        try {
            Player player = authService.register(username.trim(), email.trim(), password);
            
            // Registration successful
            JOptionPane.showMessageDialog(null, 
                "Account created successfully! Please login.", 
                "Registration Successful", 
                JOptionPane.INFORMATION_MESSAGE);
            navigator.showScreen(com.paralives.app.view.ScreenNames.LOGIN);
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(null, 
                e.getMessage(), 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, 
                "Registration failed: " + e.getMessage(), 
                "Registration Failed", 
                JOptionPane.ERROR_MESSAGE);
        }
    }

    public void openMainMenu() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.MAIN_MENU);
    }

    public void openSaveSlots() {
        useLocalGame();
        navigator.showScreen(com.paralives.app.view.ScreenNames.SAVE_SLOTS);
    }

    public void openSettings() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.SETTINGS);
    }

    public void openGame() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.GAME);
    }

    public void openLeaderboard() {
        navigator.showScreen(com.paralives.app.view.ScreenNames.LEADERBOARD);
    }

    public void logout() {
        // Clear the current session
        SessionContext.getInstance().setCurrentPlayer(null);
        navigator.showScreen(com.paralives.app.view.ScreenNames.LOGIN);
    }
}
