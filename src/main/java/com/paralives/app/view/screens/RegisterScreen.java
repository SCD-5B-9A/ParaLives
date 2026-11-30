package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.Background;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.Font;
import java.util.Arrays;
import java.util.List;

public class RegisterScreen extends BaseScreen {
    private final AppPresenter presenter;
    private final JTextField nameField = PixelFields.textField("Shown on the leaderboard");
    private final JTextField emailField = PixelFields.textField("you@example.com");
    private final JPasswordField passwordField = PixelFields.passwordField("At least 8 characters");
    private final JPasswordField confirmField = PixelFields.passwordField("Type it again");
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);
    private final List<JButton> buttons;

    public RegisterScreen(AppPresenter presenter) {
        this.presenter = presenter;
        addCenteredTitle("Create Account", 40, 44);

        int cardX = 380;
        int innerX = cardX + 50;
        int innerWidth = 420;
        int y = 158;
        y = addField("Player name", nameField, innerX, y, innerWidth);
        y = addField("Email", emailField, innerX, y, innerWidth);
        y = addField("Password", passwordField, innerX, y, innerWidth);
        y = addField("Confirm password", confirmField, innerX, y, innerWidth);

        JButton createButton = createButton("Create Account", innerX, y + 10, 204, 54);
        createButton.addActionListener(event -> register());
        add(createButton);

        JButton backButton = createButton("Back", innerX + 216, y + 10, 204, 54);
        backButton.addActionListener(event -> presenter.logout());
        add(backButton);
        buttons = List.of(createButton, backButton);

        status.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        status.setBounds(cardX - 120, y + 96, 760, 30);
        add(status);

        addCard(cardX, 130, 520, y + 84 - 130);
        confirmField.addActionListener(event -> register());
    }

    private int addField(String label, JTextField field, int x, int y, int width) {
        add(createFormLabel(label, x, y, width, 26));
        field.setBounds(x, y + 28, width, 48);
        add(field);
        return y + 92;
    }

    private void register() {
        char[] password = passwordField.getPassword();
        char[] confirm = confirmField.getPassword();
        if (!Arrays.equals(password, confirm)) {
            status.setForeground(LoginScreen.ERROR);
            status.setText("The two passwords don't match.");
            return;
        }
        String name = nameField.getText();
        String email = emailField.getText();
        String secret = new String(password);
        buttons.forEach(button -> button.setEnabled(false));
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
        status.setText("Creating your account...");
        Background.run(() -> presenter.getAccounts().register(name, email, secret), result -> {
            buttons.forEach(button -> button.setEnabled(true));
            if (result.ok()) {
                status.setText(" ");
                passwordField.setText("");
                confirmField.setText("");
                presenter.completeRegistration();
            } else {
                com.paralives.engine.sound.SoundManager.getInstance()
                        .playSFX(com.paralives.engine.sound.SoundPaths.UI_ERROR);
                status.setForeground(LoginScreen.ERROR);
                status.setText(result.message());
            }
        });
    }
}
