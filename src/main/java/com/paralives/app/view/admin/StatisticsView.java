package com.paralives.app.view.admin;

import com.paralives.app.view.Background;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.db.service.AdminService;
import com.paralives.db.service.AdminService.Dashboard;
import com.paralives.db.service.AdminService.PuzzleStats;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Statistics tab: player counts, weekly activity and solve times per puzzle. */
final class StatisticsView extends JPanel {
    private final AdminService service;
    private final Consumer<Dashboard> onLoaded;
    private final Consumer<String> onError;
    private final List<JLabel> tileValues = new ArrayList<>();
    private final JTable table = AdminUi.table("Puzzle", "Players completed", "Average time", "Best time");
    private final JLabel hardest = AdminUi.label(" ", 18f, true, KenneyUiTheme.TEXT_GOLD);
    private final JLabel status = AdminUi.label(" ", 16f, false, KenneyUiTheme.TEXT_CREAM);

    StatisticsView(AdminService service, Consumer<Dashboard> onLoaded, Consumer<String> onError) {
        this.service = service;
        this.onLoaded = onLoaded;
        this.onError = onError;
        setOpaque(false);
        setLayout(new BorderLayout(0, 14));

        JPanel tiles = new JPanel(new GridLayout(1, 5, 12, 0));
        tiles.setOpaque(false);
        for (String caption : new String[]{"Players", "Registered", "Guests", "Blocked", "Active (7 days)"}) {
            tiles.add(tile(caption));
        }
        add(tiles, BorderLayout.NORTH);

        AdminUi.setColumnWidths(table, 300, 220, 200, 200);
        add(AdminUi.scroll(table), BorderLayout.CENTER);

        JPanel notes = new JPanel();
        notes.setOpaque(false);
        notes.setLayout(new BoxLayout(notes, BoxLayout.Y_AXIS));
        notes.add(hardest);
        notes.add(AdminUi.label("Failed attempts aren't recorded, so \"hardest\" is the puzzle the fewest players"
                + " have completed (ties: slowest average).", 15f, false, KenneyUiTheme.TEXT_CREAM));
        notes.add(AdminUi.label("Active = created an account, saved a game or set a leaderboard time in the last"
                + " 7 days.", 15f, false, KenneyUiTheme.TEXT_CREAM));
        notes.add(status);
        add(notes, BorderLayout.SOUTH);
    }

    private JPanel tile(String caption) {
        JPanel tile = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                KenneyUiTheme.drawPanel((java.awt.Graphics2D) graphics,
                        KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, 0, 0, getWidth(), getHeight());
            }
        };
        tile.setOpaque(false);
        tile.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel value = AdminUi.label("-", 34f, true, KenneyUiTheme.TEXT_GOLD);
        value.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel label = AdminUi.label(caption, 16f, false, KenneyUiTheme.TEXT_CREAM);
        label.setHorizontalAlignment(SwingConstants.CENTER);
        tile.add(value, BorderLayout.CENTER);
        tile.add(label, BorderLayout.SOUTH);
        tileValues.add(value);
        return tile;
    }

    private record Loaded(Dashboard dashboard, String error) {
    }

    void refresh() {
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
        status.setText("Loading...");
        Background.run(() -> {
            try {
                return new Loaded(service.dashboard(), null);
            } catch (Throwable error) {
                return new Loaded(null, AdminUi.databaseError(error));
            }
        }, this::show);
    }

    private void show(Loaded loaded) {
        if (loaded.error() != null) {
            status.setForeground(AdminUi.ERROR);
            status.setText(loaded.error());
            onError.accept(loaded.error());
            return;
        }
        Dashboard dashboard = loaded.dashboard();
        long[] values = {dashboard.totalPlayers(), dashboard.registeredPlayers(), dashboard.guestPlayers(),
                dashboard.blockedPlayers(), dashboard.activeLastWeek()};
        for (int i = 0; i < values.length; i++) {
            tileValues.get(i).setText(String.valueOf(values[i]));
        }
        var model = AdminUi.model(table);
        model.setRowCount(0);
        for (PuzzleStats stats : dashboard.puzzles()) {
            model.addRow(new Object[]{AdminUi.puzzleName(stats.puzzleNumber()), stats.completions(),
                    AdminUi.time(stats.averageMs()), AdminUi.time(stats.bestMs())});
        }
        hardest.setText(dashboard.hardestPuzzle()
                .map(stats -> "Hardest puzzle: " + AdminUi.puzzleName(stats.puzzleNumber()) + " ("
                        + stats.completions() + (stats.completions() == 1 ? " player" : " players") + " completed it)")
                .orElse("Hardest puzzle: not enough data yet (no puzzles solved)."));
        status.setForeground(new Color(168, 183, 202));
        status.setText("Updated just now.");
        onLoaded.accept(dashboard);
    }
}
