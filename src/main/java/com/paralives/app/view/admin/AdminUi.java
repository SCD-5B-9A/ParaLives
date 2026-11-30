package com.paralives.app.view.admin;

import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Shared look and formatting for the admin panel: pixel-themed tables, labels and buttons. */
final class AdminUi {
    static final Color WELL = new Color(14, 18, 28);
    static final Color GRID = new Color(46, 58, 80);
    static final Color SELECTION = new Color(247, 211, 122, 90);
    static final Color ERROR = new Color(255, 143, 154);
    static final Color OK = new Color(139, 224, 176);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm");
    private static final String[] PUZZLE_NAMES = {
            "", "Silent Transmission", "Divided Combination", "The Codebreaker",
            "Twin Clockwork", "Paradox Engine", "Full Run"};

    private AdminUi() {
    }

    static String puzzleName(int puzzleNumber) {
        return puzzleNumber >= 1 && puzzleNumber < PUZZLE_NAMES.length ? PUZZLE_NAMES[puzzleNumber] : "Puzzle " + puzzleNumber;
    }

    /** 83_450 ms -> "1:23.4"; null -> "-". */
    static String time(Number millis) {
        if (millis == null) {
            return "-";
        }
        long tenths = Math.max(0, millis.longValue()) / 100;
        return tenths / 600 + ":" + String.format("%02d", (tenths / 10) % 60) + "." + tenths % 10;
    }

    static String date(LocalDateTime when) {
        return when == null ? "" : DATE.format(when);
    }

    /** A read-only, single-selection table styled like the rest of the game. */
    static JTable table(String... columns) {
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFont(KenneyUiTheme.font(Font.PLAIN, 17f));
        table.setRowHeight(32);
        table.setBackground(WELL);
        table.setForeground(KenneyUiTheme.TEXT_CREAM);
        table.setGridColor(GRID);
        table.setSelectionBackground(SELECTION);
        table.setSelectionForeground(Color.WHITE);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setAutoCreateRowSorter(false);

        DefaultTableCellRenderer cells = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                           boolean focused, int row, int column) {
                Component c = super.getTableCellRendererComponent(t, value, selected, false, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                if (!selected) {
                    c.setBackground(row % 2 == 0 ? WELL : new Color(20, 26, 38));
                    c.setForeground(KenneyUiTheme.TEXT_CREAM);
                }
                return c;
            }
        };
        table.setDefaultRenderer(Object.class, cells);

        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 36));
        DefaultTableCellRenderer headerCells = new DefaultTableCellRenderer();
        headerCells.setBackground(new Color(36, 46, 66));
        headerCells.setForeground(KenneyUiTheme.TEXT_GOLD);
        headerCells.setFont(KenneyUiTheme.font(Font.BOLD, 17f));
        headerCells.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        headerCells.setHorizontalAlignment(SwingConstants.LEFT);
        header.setDefaultRenderer((t, value, selected, focused, row, column) -> {
            headerCells.setText(value == null ? "" : value.toString());
            return headerCells;
        });
        return table;
    }

    static JScrollPane scroll(JTable table) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(GRID, 2));
        scroll.getViewport().setBackground(WELL);
        return scroll;
    }

    static void setColumnWidths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    static DefaultTableModel model(JTable table) {
        return (DefaultTableModel) table.getModel();
    }

    static JButton button(String text, int width) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, width, 46);
        button.setPreferredSize(new Dimension(width, 46));
        button.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        return button;
    }

    static JLabel label(String text, float size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(KenneyUiTheme.font(bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    /** Short text for a database failure. */
    static String databaseError(Throwable error) {
        return "Can't reach the database. Is it running? (docker compose up -d)";
    }
}
