package com.paralives.app.view.overlay;

import com.paralives.app.view.admin.AdminWindowContent;
import com.paralives.db.service.AdminService;

import javax.swing.JFrame;
import java.awt.Dimension;

/**
 * The admin panel window, opened from the main menu. Showing it first asks for an admin
 * sign-in (or, on a fresh database, offers to create the first admin account); the window
 * itself only appears once signed in.
 */
public class AdminPanelFrame extends JFrame {
    private final AdminWindowContent content;
    private boolean signedIn;

    public AdminPanelFrame() {
        this(new AdminService());
    }

    public AdminPanelFrame(AdminService service) {
        super("ParaLives Admin Panel");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 720));
        setSize(1240, 760);
        setLocationRelativeTo(null);
        content = new AdminWindowContent(service, this::dispose);
        setContentPane(content);
    }

    /** Signs in first: the window appears only after a successful admin sign-in. */
    @Override
    public void setVisible(boolean visible) {
        if (visible && !signedIn) {
            AdminWindowContent.signIn(this, content.service(), adminName -> {
                signedIn = true;
                content.setAdminName(adminName);
                super.setVisible(true);
                content.refreshAll();
            }, this::dispose);
            return;
        }
        super.setVisible(visible);
    }
}
