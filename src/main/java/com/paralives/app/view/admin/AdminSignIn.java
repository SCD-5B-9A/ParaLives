package com.paralives.app.view.admin;

import com.paralives.app.view.Background;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.db.service.AdminService;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Admin sign-in. If no admin account exists yet (a fresh database), it offers to create the
 * first one instead, so the panel can never be locked out.
 */
final class AdminSignIn {
    /** Username and password typed into the sign-in dialog. */
    record Credentials(String username, String password) {
    }

    private record Check(long admins, String error) {
    }

    private record Outcome(boolean ok, String message) {
    }

    private final Window owner;
    private final AdminService service;
    private final Consumer<String> onSignedIn;
    private final Runnable onCancelled;

    private AdminSignIn(Window owner, AdminService service, Consumer<String> onSignedIn, Runnable onCancelled) {
        this.owner = owner;
        this.service = service;
        this.onSignedIn = onSignedIn;
        this.onCancelled = onCancelled;
    }

    /** Starts the sign-in flow; exactly one of the callbacks runs on the Swing thread. */
    static void start(Window owner, AdminService service, Consumer<String> onSignedIn, Runnable onCancelled) {
        new AdminSignIn(owner, service, onSignedIn, onCancelled).checkAdmins();
    }

    private void checkAdmins() {
        Background.run(() -> {
            try {
                return new Check(service.countAdmins(), null);
            } catch (Throwable error) {
                return new Check(-1, AdminUi.databaseError(error));
            }
        }, check -> {
            if (check.error() != null) {
                ThemedDialog.message(owner, "Admin Panel", check.error(),
                        "The admin panel needs the database for player and score data.");
                onCancelled.run();
            } else if (check.admins() == 0) {
                createFirstAdmin(null);
            } else {
                signIn(null);
            }
        });
    }

    private void signIn(String error) {
        Optional<Credentials> credentials = ask("Admin Sign In", error != null,
                error != null ? error : "Sign in with an admin account.", false);
        if (credentials.isEmpty()) {
            onCancelled.run();
            return;
        }
        Credentials typed = credentials.get();
        Background.run(() -> {
            try {
                return service.loginAdmin(typed.username(), typed.password()).isPresent()
                        ? new Outcome(true, "") : new Outcome(false, "Wrong username or password.");
            } catch (Throwable failure) {
                return new Outcome(false, AdminUi.databaseError(failure));
            }
        }, outcome -> {
            if (outcome.ok()) {
                onSignedIn.accept(typed.username());
            } else {
                signIn(outcome.message());
            }
        });
    }

    private void createFirstAdmin(String error) {
        Optional<Credentials> credentials = ask("Create Admin Account", error != null,
                error != null ? error : "No admin account exists yet. Create the first one (password: 8+ characters).",
                true);
        if (credentials.isEmpty()) {
            onCancelled.run();
            return;
        }
        Credentials typed = credentials.get();
        Optional<String> invalid = validateNewAdmin(typed.username(), typed.password());
        if (invalid.isPresent()) {
            createFirstAdmin(invalid.get());
            return;
        }
        Background.run(() -> {
            try {
                if (service.adminExists(typed.username())) {
                    return new Outcome(false, "That username is taken.");
                }
                service.createAdmin(typed.username(), typed.password());
                return new Outcome(true, "");
            } catch (Throwable failure) {
                return new Outcome(false, AdminUi.databaseError(failure));
            }
        }, outcome -> {
            if (outcome.ok()) {
                onSignedIn.accept(typed.username());
            } else {
                createFirstAdmin(outcome.message());
            }
        });
    }

    /** Problems with a new admin's username or password, if any. */
    static Optional<String> validateNewAdmin(String username, String password) {
        if (username == null || username.isBlank()) {
            return Optional.of("Choose a username.");
        }
        if (username.trim().length() > 100) {
            return Optional.of("That username is too long (100 characters max).");
        }
        if (password == null || password.length() < 8) {
            return Optional.of("The password needs at least 8 characters.");
        }
        return Optional.empty();
    }

    /** Modal pixel-styled username/password prompt (with a confirm field when creating). */
    private Optional<Credentials> ask(String title, boolean isError, String message, boolean confirm) {
        JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        panel.setLayout(null);
        int width = 560;
        panel.add(KenneyUiTheme.createTitleBanner(title, 60, 24, width - 120, 58, 26));

        JLabel line = new JLabel("<html><div style='text-align:center;width:440px'>" + message + "</div></html>",
                SwingConstants.CENTER);
        line.setFont(KenneyUiTheme.font(Font.PLAIN, 18f));
        line.setForeground(isError ? AdminUi.ERROR : KenneyUiTheme.TEXT_CREAM);
        line.setBounds(36, 96, width - 72, 60);
        panel.add(line);

        JTextField username = PixelFields.textField("Username");
        JPasswordField password = PixelFields.passwordField("Password");
        JPasswordField repeat = PixelFields.passwordField("Repeat password");
        int y = 166;
        y = addField(panel, "Username", username, y);
        y = addField(panel, "Password", password, y);
        if (confirm) {
            y = addField(panel, "Repeat password", repeat, y);
        }

        Credentials[] result = new Credentials[1];
        JButton ok = KenneyUiTheme.createPixelButton(confirm ? "Create" : "Sign In", 90, y + 14, 180, 52);
        JButton cancel = KenneyUiTheme.createPixelButton("Cancel", 290, y + 14, 180, 52);
        ok.addActionListener(event -> {
            if (confirm && !Arrays.equals(password.getPassword(), repeat.getPassword())) {
                line.setForeground(AdminUi.ERROR);
                line.setText("<html><div style='text-align:center;width:440px'>The passwords don't match.</div></html>");
                return;
            }
            result[0] = new Credentials(username.getText().trim(), new String(password.getPassword()));
            dialog.dispose();
        });
        cancel.addActionListener(event -> dialog.dispose());
        panel.add(ok);
        panel.add(cancel);

        dialog.getRootPane().setDefaultButton(ok);
        panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "cancel");
        panel.getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dialog.dispose();
            }
        });
        dialog.setContentPane(panel);
        dialog.setSize(width, y + 96);
        dialog.setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(username::requestFocusInWindow);
        dialog.setVisible(true);
        return Optional.ofNullable(result[0]);
    }

    private static int addField(JPanel panel, String label, JTextField field, int y) {
        JLabel caption = new JLabel(label);
        caption.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        caption.setForeground(KenneyUiTheme.TEXT_GOLD);
        caption.setBounds(70, y, 420, 24);
        panel.add(caption);
        field.setBounds(70, y + 26, 420, 46);
        panel.add(field);
        return y + 84;
    }
}
