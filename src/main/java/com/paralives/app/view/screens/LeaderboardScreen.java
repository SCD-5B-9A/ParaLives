package com.paralives.app.view.screens;

import com.paralives.app.presenter.AccountManager;
import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.Background;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.db.service.LeaderboardService;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.HierarchyEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Fastest solve time per player for each puzzle, read from the database. */
public class LeaderboardScreen extends BaseScreen {
    /** Puzzles in the order players meet them; numbers match the design document. */
    private static final int[] PUZZLE_NUMBERS = {1, 2, 4, 3};
    private static final String[] PUZZLE_NAMES = {
            "Silent Transmission", "Divided Combination", "Twin Clockwork", "The Codebreaker"};
    private static final int ROWS = 10;
    private static final int TABLE_X = 250;
    private static final int TABLE_WIDTH = 780;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM");

    private final LeaderboardService service = new LeaderboardService();
    private final List<JButton> tabs = new ArrayList<>();
    private final List<JLabel[]> rows = new ArrayList<>();
    private final JLabel message = new JLabel(" ", SwingConstants.CENTER);
    private int selected;
    private int requestId;

    public LeaderboardScreen(AppPresenter presenter) {
        addCenteredTitle("Leaderboard", 22, 44);

        int tabWidth = 182;
        for (int i = 0; i < PUZZLE_NAMES.length; i++) {
            int index = i;
            JButton tab = createButton(PUZZLE_NAMES[i], TABLE_X + i * (tabWidth + 17), 112, tabWidth, 48);
            tab.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
            tab.addActionListener(event -> select(index));
            tabs.add(tab);
            add(tab);
        }

        add(KenneyUiTheme.createPlaqueLabel(" ", TABLE_X, 178, TABLE_WIDTH, 40, 18));
        addHeader("#", TABLE_X + 20, 60);
        addHeader("Player", TABLE_X + 90, 360);
        addHeader("Best time", TABLE_X + 460, 160);
        addHeader("Date", TABLE_X + 640, 120);
        for (int i = 0; i < ROWS; i++) {
            int y = 226 + i * 32;
            rows.add(new JLabel[]{
                    addCell(TABLE_X + 20, y, 60), addCell(TABLE_X + 90, y, 360),
                    addCell(TABLE_X + 460, y, 160), addCell(TABLE_X + 640, y, 120)});
        }
        message.setFont(KenneyUiTheme.font(Font.BOLD, 20f));
        message.setForeground(KenneyUiTheme.TEXT_CREAM);
        message.setBounds(TABLE_X, 330, TABLE_WIDTH, 60);
        add(message);
        addCard(TABLE_X - 30, 168, TABLE_WIDTH + 60, 392);

        JButton backButton = createButton("Back", 515, 590, 250, 54);
        backButton.addActionListener(event -> presenter.openMainMenu());
        add(backButton);

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                select(selected);
            }
        });
    }

    private void addHeader(String text, int x, int width) {
        JLabel label = new JLabel(text);
        label.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        label.setBounds(x, 183, width, 30);
        add(label);
        setComponentZOrder(label, 0);
    }

    private JLabel addCell(int x, int y, int width) {
        JLabel label = new JLabel(" ");
        label.setFont(KenneyUiTheme.font(Font.PLAIN, 19f));
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        label.setBounds(x, y, width, 30);
        add(label);
        return label;
    }

    private void select(int index) {
        selected = index;
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).setForeground(i == index ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_DARK);
            tabs.get(i).setText(i == index ? "> " + PUZZLE_NAMES[i] + " <" : PUZZLE_NAMES[i]);
        }
        clearRows();
        message.setText("Loading...");
        int request = ++requestId;
        int puzzle = PUZZLE_NUMBERS[index];
        Background.run(() -> load(puzzle), result -> {
            if (request == requestId) {
                show(result);
            }
        });
    }

    private record Loaded(List<LeaderboardService.Entry> entries, String error) {
    }

    private Loaded load(int puzzleNumber) {
        try {
            return new Loaded(service.getTopTenWithNames(puzzleNumber), null);
        } catch (Throwable error) {
            return new Loaded(List.of(), "Can't load the leaderboard. " + AccountManager.DATABASE_HINT);
        }
    }

    private void show(Loaded loaded) {
        clearRows();
        if (loaded.error() != null) {
            message.setText("<html><center>" + loaded.error() + "</center></html>");
            return;
        }
        if (loaded.entries().isEmpty()) {
            message.setText("No times yet. Solve this puzzle to set the first record!");
            return;
        }
        message.setText(" ");
        for (int i = 0; i < loaded.entries().size() && i < ROWS; i++) {
            LeaderboardService.Entry entry = loaded.entries().get(i);
            JLabel[] cells = rows.get(i);
            Color color = i == 0 ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_CREAM;
            cells[0].setText(String.valueOf(i + 1));
            cells[1].setText(entry.playerName());
            cells[2].setText(formatTime(entry.solveTimeMs()));
            cells[3].setText(entry.completedAt() == null ? "" : DATE.format(entry.completedAt()));
            for (JLabel cell : cells) {
                cell.setForeground(color);
            }
        }
    }

    private void clearRows() {
        for (JLabel[] cells : rows) {
            for (JLabel cell : cells) {
                cell.setText(" ");
            }
        }
    }

    /** 83_450 ms -> "1:23.4" */
    static String formatTime(long millis) {
        long tenths = Math.max(0, millis) / 100;
        long minutes = tenths / 600;
        long seconds = (tenths / 10) % 60;
        return minutes + ":" + String.format("%02d", seconds) + "." + (tenths % 10);
    }
}
