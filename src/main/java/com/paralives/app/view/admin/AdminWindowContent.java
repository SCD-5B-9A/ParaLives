package com.paralives.app.view.admin;

import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.MenuBackdrop;
import com.paralives.db.service.AdminService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Everything inside the admin window: the two-worlds backdrop, a header with the signed-in
 * admin, tab buttons, and the Players, Leaderboard, Statistics and Achievements tabs.
 */
public final class AdminWindowContent extends JPanel {
    private static final String[] TABS = {"Players", "Leaderboard", "Statistics", "Achievements"};

    private final AdminService service;
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final List<JButton> tabButtons = new ArrayList<>();
    private final JLabel adminLabel = AdminUi.label(" ", 17f, false, KenneyUiTheme.TEXT_CREAM);
    private final PlayersView players;
    private final LeaderboardView leaderboard;
    private final StatisticsView statistics;
    private final AchievementsView achievements;
    private final long startNanos = System.nanoTime();

    public AdminWindowContent(AdminService service, Runnable onClose) {
        this.service = Objects.requireNonNull(service, "service");
        players = new PlayersView(service);
        leaderboard = new LeaderboardView(service);
        achievements = new AchievementsView();
        statistics = new StatisticsView(service, achievements::show, achievements::showError);

        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(18, 28, 24, 28));

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        JLabel title = KenneyUiTheme.createTitleBanner("Admin Panel", 0, 0, 0, 0, 30);
        title.setPreferredSize(new Dimension(420, 64));
        header.add(title, BorderLayout.WEST);
        JPanel headerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 10));
        headerRight.setOpaque(false);
        JButton refresh = AdminUi.button("Refresh", 150);
        refresh.addActionListener(event -> refreshAll());
        JButton close = AdminUi.button("Close", 130);
        close.addActionListener(event -> onClose.run());
        headerRight.add(adminLabel);
        headerRight.add(refresh);
        headerRight.add(close);
        header.add(headerRight, BorderLayout.EAST);

        JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        tabRow.setOpaque(false);
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            JButton tab = AdminUi.button(TABS[i], 200);
            tab.addActionListener(event -> showTab(index));
            tabButtons.add(tab);
            tabRow.add(tab);
        }

        JPanel top = new JPanel(new BorderLayout(0, 14));
        top.setOpaque(false);
        top.add(header, BorderLayout.NORTH);
        top.add(tabRow, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        cardPanel.setOpaque(false);
        cardPanel.add(players, TABS[0]);
        cardPanel.add(leaderboard, TABS[1]);
        cardPanel.add(statistics, TABS[2]);
        cardPanel.add(achievements, TABS[3]);

        JPanel frame = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        frame.setOpaque(false);
        frame.setLayout(new BorderLayout());
        frame.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        frame.add(cardPanel, BorderLayout.CENTER);
        add(frame, BorderLayout.CENTER);
        showTab(0);
    }

    /** Runs the admin sign-in (or first-admin setup) for {@code owner}. */
    public static void signIn(Window owner, AdminService service, Consumer<String> onSignedIn, Runnable onCancelled) {
        AdminSignIn.start(owner, service, onSignedIn, onCancelled);
    }

    public AdminService service() {
        return service;
    }

    public void setAdminName(String name) {
        adminLabel.setText("Signed in as " + name);
    }

    /** Reloads every tab from the database (in the background). */
    public void refreshAll() {
        players.refresh();
        leaderboard.refresh();
        statistics.refresh();
    }

    void showTab(int index) {
        cards.show(cardPanel, TABS[index]);
        for (int i = 0; i < tabButtons.size(); i++) {
            JButton tab = tabButtons.get(i);
            tab.setForeground(i == index ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_DARK);
            tab.setFont(KenneyUiTheme.font(Font.BOLD, i == index ? 18f : 16f));
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        double seconds = (System.nanoTime() - startNanos) / 1e9;
        MenuBackdrop.paint((Graphics2D) graphics, getWidth(), getHeight(), seconds, 0.6f);
    }
}
