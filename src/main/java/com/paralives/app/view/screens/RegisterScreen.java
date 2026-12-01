package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

public class RegisterScreen extends BaseScreen {
    private JTextField usernameField;
    private JTextField emailField;
    private JPasswordField passwordField;
    
    public RegisterScreen(AppPresenter presenter) {
        addCenteredTitle("Register", 80, 48);
        
        // Username field
        JLabel usernameLabel = createFormLabel("Username", 440, 220, 400, 25);
        add(usernameLabel);
        usernameField = new JTextField();
        usernameField.setBounds(440, 250, 400, 40);
        add(usernameField);
        
        // Email field
        JLabel emailLabel = createFormLabel("Email", 440, 300, 400, 25);
        add(emailLabel);
        emailField = new JTextField();
        emailField.setBounds(440, 330, 400, 40);
        add(emailField);

        // Password field
        JLabel passwordLabel = createFormLabel("Password", 440, 380, 400, 25);
        add(passwordLabel);
        passwordField = new JPasswordField();
        passwordField.setBounds(440, 410, 400, 40);
        add(passwordField);

        JButton registerButton = createButton("Create Account", 440, 480, 190, 50);
        registerButton.addActionListener(event -> {
            String username = usernameField.getText();
            String email = emailField.getText();
            String password = new String(passwordField.getPassword());
            presenter.completeRegistration(username, email, password);
        });
        add(registerButton);

        JButton backButton = createButton("Back", 650, 480, 190, 50);
        backButton.addActionListener(event -> presenter.logout());
        add(backButton);
    }
}
