package com.paralives.app.view.screens;

import com.paralives.app.presenter.AccountManager;
import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.Background;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.engine.sound.SoundManager;
import com.paralives.engine.sound.SoundPaths;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Font;
import java.util.List;

public class LoginScreen extends BaseScreen {
    static final Color ERROR = new Color(255, 143, 154);
    static final Color INFO = new Color(139, 224, 176);

    private final AppPresenter presenter;
    private final JTextField emailField = PixelFields.textField("you@example.com");
    private final JPasswordField passwordField = PixelFields.passwordField("Password");
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);
    private final List<JButton> buttons;

    public LoginScreen(AppPresenter presenter) {
        this.presenter = presenter;
        addCenteredTitle("ParaLives", 56, 54);
        addCenteredSubtitle("Two lives. Two worlds. One mission.", 150, 22f);

        int cardX = 400;
        int innerX = cardX + 50;
        int innerWidth = 380;

        add(createFormLabel("Email", innerX, 238, innerWidth, 26));
        emailField.setBounds(innerX, 266, innerWidth, 50);
        add(emailField);

        add(createFormLabel("Password", innerX, 330, innerWidth, 26));
        passwordField.setBounds(innerX, 358, innerWidth, 50);
        add(passwordField);

        JButton loginButton = createButton("Log In", innerX, 432, innerWidth, 56);
        loginButton.addActionListener(event -> login());
        add(loginButton);

        JButton registerButton = createButton("Create Account", innerX, 502, 184, 50);
        registerButton.addActionListener(event -> presenter.register());
        add(registerButton);

        JButton guestButton = createButton("Play as Guest", innerX + 196, 502, 184, 50);
        guestButton.addActionListener(event -> playAsGuest());
        add(guestButton);
        buttons = List.of(loginButton, registerButton, guestButton);
        registerButton.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
        guestButton.setFont(KenneyUiTheme.font(Font.BOLD, 15f));

        status.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        status.setBounds(cardX - 100, 600, 680, 30);
        add(status);

        addCard(cardX, 210, 480, 372);
        passwordField.addActionListener(event -> login());
        emailField.addActionListener(event -> passwordField.requestFocusInWindow());
    }

    private void login() {
        setBusy(true, "Signing in...");
        String email = emailField.getText();
        String password = new String(passwordField.getPassword());
        Background.run(() -> presenter.getAccounts().login(email, password), result -> {
            setBusy(false, " ");
            if (result.ok()) {
                passwordField.setText("");
                SoundManager.getInstance().playSFX(SoundPaths.UI_SUCCESS);
                presenter.login();
            } else {
                SoundManager.getInstance().playSFX(SoundPaths.UI_ERROR);
                showStatus(result.message(), ERROR);
            }
        });
    }

    private void playAsGuest() {
        ThemedDialog dialog = ThemedDialog.create(this, "Play as Guest")
                .line("Pick a name for the leaderboard. You can make an account later.")
                .field("Player name", "Guest")
                .buttons("Play", "Cancel");
        if (!dialog.show().filter("Play"::equals).isPresent()) {
            return;
        }
        String name = dialog.value("Player name");
        setBusy(true, "Getting ready...");
        Background.run(() -> presenter.getAccounts().playAsGuest(name), result -> {
            setBusy(false, " ");
            if (!result.message().isEmpty()) {
                ThemedDialog.message(this, "Offline Mode", result.message(), AccountManager.DATABASE_HINT);
            }
            presenter.login();
        });
    }

    private void setBusy(boolean busy, String message) {
        buttons.forEach(button -> button.setEnabled(!busy));
        emailField.setEnabled(!busy);
        passwordField.setEnabled(!busy);
        showStatus(message, KenneyUiTheme.TEXT_CREAM);
    }

    private void showStatus(String message, Color color) {
        status.setForeground(color);
        status.setText(message);
    }
}
