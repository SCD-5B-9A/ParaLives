package com.paralives.app.view.admin;

import com.paralives.app.view.Background;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.db.service.AdminService;
import com.paralives.db.service.AdminService.PlayerRow;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;

/** Players tab: search, block/unblock and delete accounts. */
final class PlayersView extends JPanel {
    private final AdminService service;
    private final JTextField search = PixelFields.textField("Search name or email");
    private final JTable table = AdminUi.table("Name", "Email", "Type", "Status", "Joined");
    private final JButton blockButton = AdminUi.button("Block", 170);
    private final JButton deleteButton = AdminUi.button("Delete Account", 210);
    private final JLabel status = AdminUi.label(" ", 17f, false, KenneyUiTheme.TEXT_CREAM);
    private List<PlayerRow> rows = List.of();

    PlayersView(AdminService service) {
        this.service = service;
        setOpaque(false);
        setLayout(new BorderLayout(0, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        top.setOpaque(false);
        search.setPreferredSize(new Dimension(420, 46));
        search.addActionListener(event -> refresh());
        JButton searchButton = AdminUi.button("Search", 150);
        searchButton.addActionListener(event -> refresh());
        top.add(search);
        top.add(searchButton);
        top.add(status);
        add(top, BorderLayout.NORTH);

        AdminUi.setColumnWidths(table, 220, 330, 120, 110, 200);
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());
        add(AdminUi.scroll(table), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        blockButton.addActionListener(event -> toggleBlock());
        deleteButton.addActionListener(event -> deleteSelected());
        bottom.add(blockButton);
        bottom.add(deleteButton);
        bottom.add(AdminUi.label("Deleting also removes the player's saves, achievements and leaderboard times.",
                15f, false, KenneyUiTheme.TEXT_CREAM));
        add(bottom, BorderLayout.SOUTH);
        updateButtons();
    }

    private record Loaded(List<PlayerRow> rows, String error) {
    }

    void refresh() {
        String query = search.getText();
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
        status.setText("Loading...");
        Background.run(() -> {
            try {
                return new Loaded(service.listPlayers(query), null);
            } catch (Throwable error) {
                return new Loaded(List.of(), AdminUi.databaseError(error));
            }
        }, this::show);
    }

    private void show(Loaded loaded) {
        rows = loaded.rows();
        var model = AdminUi.model(table);
        model.setRowCount(0);
        for (PlayerRow row : rows) {
            model.addRow(new Object[]{row.name(), row.email(), row.guest() ? "Guest" : "Registered",
                    row.blocked() ? "Blocked" : "Active", AdminUi.date(row.createdAt())});
        }
        if (loaded.error() != null) {
            status.setForeground(AdminUi.ERROR);
            status.setText(loaded.error());
        } else {
            status.setText(rows.size() + (rows.size() == 1 ? " player" : " players"));
        }
        updateButtons();
    }

    private PlayerRow selected() {
        int index = table.getSelectedRow();
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    private void updateButtons() {
        PlayerRow row = selected();
        blockButton.setEnabled(row != null);
        deleteButton.setEnabled(row != null);
        blockButton.setText(row != null && row.blocked() ? "Unblock" : "Block");
    }

    private void toggleBlock() {
        PlayerRow row = selected();
        if (row == null) {
            return;
        }
        boolean block = !row.blocked();
        runAction(() -> {
            if (block) {
                service.blockPlayer(row.id());
            } else {
                service.unblockPlayer(row.id());
            }
        }, (block ? "Blocked " : "Unblocked ") + row.name() + ".");
    }

    private void deleteSelected() {
        PlayerRow row = selected();
        if (row == null) {
            return;
        }
        boolean confirmed = ThemedDialog.create(this, "Delete Account")
                .line("Delete " + row.name() + " (" + row.email() + ")?")
                .line("Their save slots, achievements and leaderboard times are deleted too. This can't be undone.")
                .buttons("Delete", "Cancel")
                .show()
                .filter("Delete"::equals)
                .isPresent();
        if (confirmed) {
            runAction(() -> service.deletePlayer(row.id()), "Deleted " + row.name() + ".");
        }
    }

    private void runAction(Runnable action, String doneMessage) {
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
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
