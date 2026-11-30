package com.paralives.app;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        // Start Hibernate while the intro plays, so the first login or leaderboard view is quick.
        // If the database is down this fails quietly; screens explain it when they need it.
        Thread.ofVirtual().name("database-warmup").start(() -> {
            try {
                com.paralives.db.HibernateUtil.getSessionFactory();
            } catch (Throwable ignored) {
                // optional
            }
        });
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Use the Swing look and feel supplied by the runtime.
            }

            new MainFrame().setVisible(true);
        });
    }
}
