package com.paralives.app.view.admin;

import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.db.service.AdminService.Dashboard;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** Achievements tab: how many players earned each achievement (filled from the dashboard). */
final class AchievementsView extends JPanel {
    /** The game's achievement codes and what earns them, in display order. */
    static final Map<String, String> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("FIRST_SOLVE", "Solved a first puzzle");
        KNOWN.put("NO_UNDO", "Solved a puzzle without using undo");
        KNOWN.put("SPEEDRUN", "Solved a puzzle in under 60 seconds");
        KNOWN.put("TEAMWORK", "Solved all four realm puzzles");
        KNOWN.put("FINALE", "Defeated the Paradox Engine");
    }

    private final JTable table = AdminUi.table("Achievement", "How it's earned", "Players");
    private final JLabel status = AdminUi.label("Loading...", 16f, false, KenneyUiTheme.TEXT_CREAM);

    AchievementsView() {
        setOpaque(false);
        setLayout(new BorderLayout(0, 12));
        AdminUi.setColumnWidths(table, 220, 520, 140);
        add(AdminUi.scroll(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    /** Rows for every known code (0 if nobody has it) plus any other codes found in the database. */
    static Map<String, Long> rowsFor(Map<String, Long> counts) {
        Map<String, Long> rows = new LinkedHashMap<>();
        for (String code : KNOWN.keySet()) {
            rows.put(code, counts.getOrDefault(code, 0L));
        }
        counts.forEach(rows::putIfAbsent);
        return rows;
    }

    void show(Dashboard dashboard) {
        var model = AdminUi.model(table);
        model.setRowCount(0);
        rowsFor(dashboard.achievementPlayers()).forEach((code, players) ->
                model.addRow(new Object[]{code, KNOWN.getOrDefault(code, ""), players}));
        status.setText("Counts are players who unlocked each achievement at least once.");
    }

    void showError(String error) {
        status.setForeground(AdminUi.ERROR);
        status.setText(error);
    }
}
