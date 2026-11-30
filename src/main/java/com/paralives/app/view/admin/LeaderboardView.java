package com.paralives.app.view.admin;

import com.paralives.app.view.Background;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.db.service.AdminService;
import com.paralives.db.service.AdminService.LeaderboardRow;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

/** Leaderboard tab: every entry of a puzzle's board, with delete-one and reset-board. */
final class LeaderboardView extends JPanel {
    private static final String[] SHORT_NAMES = {"", "Transmission", "Combination", "Codebreaker",
            "Clockwork", "Paradox", "Full Run"};

    private final AdminService service;
    private final List<JButton> puzzleButtons = new ArrayList<>();
    private final JTable table = AdminUi.table("#", "Player", "Time", "Date");
    private final JButton deleteButton = AdminUi.button("Delete Entry", 190);
    private final JButton resetButton = AdminUi.button("Reset This Board", 230);
    private final JLabel status = AdminUi.label(" ", 17f, false, KenneyUiTheme.TEXT_CREAM);
    private int puzzle = 1;
    private List<LeaderboardRow> rows = List.of();

    LeaderboardView(AdminService service) {
        this.service = service;
        setOpaque(false);
        setLayout(new BorderLayout(0, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        top.setOpaque(false);
        for (int number = 1; number <= AdminService.MAX_PUZZLE_NUMBER; number++) {
            int chosen = number;
            JButton button = AdminUi.button(SHORT_NAMES[number], 150);
            button.setFont(KenneyUiTheme.font(Font.BOLD, 14f));
            button.addActionListener(event -> select(chosen));
            puzzleButtons.add(button);
            top.add(button);
        }
        add(top, BorderLayout.NORTH);

        AdminUi.setColumnWidths(table, 60, 420, 160, 260);
        table.getSelectionModel().addListSelectionListener(event -> deleteButton.setEnabled(selected() != null));
        add(AdminUi.scroll(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        bottom.setOpaque(false);
        deleteButton.addActionListener(event -> deleteSelected());
        resetButton.addActionListener(event -> resetBoard());
        bottom.add(deleteButton);
        bottom.add(resetButton);
        bottom.add(status);
        add(bottom, BorderLayout.SOUTH);
        deleteButton.setEnabled(false);
        highlight();
    }

    private void select(int number) {
        puzzle = number;
        highlight();
        refresh();
    }

    private void highlight() {
        for (int i = 0; i < puzzleButtons.size(); i++) {
            puzzleButtons.get(i).setForeground(i + 1 == puzzle ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_DARK);
        }
    }

    private record Loaded(int puzzle, List<LeaderboardRow> rows, String error) {
    }

    void refresh() {
        int requested = puzzle;
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
        status.setText("Loading...");
        Background.run(() -> {
            try {
                return new Loaded(requested, service.listLeaderboard(requested), null);
            } catch (Throwable error) {
                return new Loaded(requested, List.of(), AdminUi.databaseError(error));
            }
        }, loaded -> {
            if (loaded.puzzle() == puzzle) {
                show(loaded);
            }
        });
    }

    private void show(Loaded loaded) {
        rows = loaded.rows();
        var model = AdminUi.model(table);
        model.setRowCount(0);
        for (int i = 0; i < rows.size(); i++) {
            LeaderboardRow row = rows.get(i);
            model.addRow(new Object[]{i + 1, row.playerName(), AdminUi.time(row.solveTimeMs()),
                    AdminUi.date(row.completedAt())});
        }
        deleteButton.setEnabled(false);
        resetButton.setEnabled(!rows.isEmpty());
        if (loaded.error() != null) {
            status.setForeground(AdminUi.ERROR);
            status.setText(loaded.error());
        } else {
            status.setForeground(KenneyUiTheme.TEXT_CREAM);
            status.setText(AdminUi.puzzleName(puzzle) + ": " + rows.size() + (rows.size() == 1 ? " entry" : " entries"));
        }
    }

    private LeaderboardRow selected() {
        int index = table.getSelectedRow();
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    private void deleteSelected() {
        LeaderboardRow row = selected();
        if (row == null) {
            return;
        }
        boolean confirmed = ThemedDialog.create(this, "Delete Entry")
                .line("Delete " + row.playerName() + "'s time of " + AdminUi.time(row.solveTimeMs())
                        + " on " + AdminUi.puzzleName(puzzle) + "?")
                .buttons("Delete", "Cancel").show().filter("Delete"::equals).isPresent();
        if (confirmed) {
            runAction(() -> service.deleteLeaderboardEntry(row.id()), "Entry deleted.");
        }
    }

    private void resetBoard() {
        boolean confirmed = ThemedDialog.create(this, "Reset Board")
                .line("Delete all " + rows.size() + " times on the " + AdminUi.puzzleName(puzzle) + " board?")
                .line("This can't be undone.")
                .buttons("Reset", "Cancel").show().filter("Reset"::equals).isPresent();
        if (confirmed) {
            int target = puzzle;
            runAction(() -> service.resetLeaderboard(target), AdminUi.puzzleName(target) + " board reset.");
        }
    }

    private void runAction(Runnable action, String doneMessage) {
        status.setText("Working...");
        Background.run(() -> {
            try {
                action.run();
                return null;
            } catch (Throwable error) {
                return AdminUi.databaseError(error);
            }
        }, error -> {
            if (error != null) {
                status.setForeground(AdminUi.ERROR);
                status.setText(error);
                return;
            }
            refresh();
            status.setForeground(AdminUi.OK);
            status.setText(doneMessage);
        });
    }
}
