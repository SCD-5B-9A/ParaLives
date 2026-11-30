package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.coop.TwinClockworkPuzzle;
import com.paralives.engine.coop.TwinClockworkPuzzle.Beat;
import com.paralives.engine.input.PlayerId;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Puzzle 4: "The Twin Clockwork", a co-op ten-beat synchronization puzzle.
 *
 * <p>King 1 can only turn the Sun gear, King 2 only the Moon gear. Each king's indicator lists
 * only the beats on which their own gear turns, so the kings must talk to work out the shared
 * rhythm: beats on both lists need both gears within 1.2 seconds, beats on neither list need
 * Wait. The ten beats come in three stages (1-3, 4-6, 7-10); one wrong move jams the gears and
 * both kings start that stage again, not the whole sequence.
 * Keys: E turns the Sun gear, Enter the Moon gear, Space lets a beat pass.
 */
public class Puzzle4Dialog extends JDialog {
    /** The ten beats (kept here for older callers; the rules live in {@link TwinClockworkPuzzle}). */
    public static final List<Beat> EXPECTED_SEQUENCE = TwinClockworkPuzzle.SEQUENCE;

    private static final Path ROOM_BG_PATH = Path.of("resources", "Assets", "puzzles", "puzzle4_room.jpg");
    private static final int MIN_WIDTH = 1280;
    private static final int MIN_HEIGHT = 720;

    private static final Color GOLD = new Color(244, 198, 106);
    private static final Color GREEN = new Color(139, 224, 176);
    private static final Color RED = new Color(255, 92, 102);
    private static final Color CYAN = new Color(101, 215, 232);
    private static final Color FIELD_BG = new Color(9, 19, 33);
    private static final Color BORDER_LINE = new Color(102, 80, 52);
    private static final Color TEXT_LIGHT = new Color(237, 243, 251);
    private static final Color TEXT_MUTED = new Color(196, 205, 215);

    private final TwinClockworkPuzzle puzzle;
    private final CoopViewRole role;
    private final CoopDialogSupport coop;
    private final Timer windowTimer;
    private final JLabel[] stepTiles = new JLabel[EXPECTED_SEQUENCE.size()];
    private final List<JButton> actionButtons = new ArrayList<>();
    private final BufferedImage roomBackground;
    private final JLayeredPane layeredPane;
    private final JPanel roomPanel;
    private final JPanel controlPanel;
    private final JLabel titleBanner;
    private final JLabel scenarioLabel;
    private final JLabel sunIndicator;
    private final JLabel moonIndicator;
    private final JLabel progressLabel;
    private final JPanel stepsGrid;
    private final JPanel buttonsRow;
    private final JButton stepBackButton;
    private final JLabel feedbackLabel;

    /** Standalone window with both gears (kept for tools and older callers). */
    public Puzzle4Dialog(JFrame owner, Runnable onSolved) {
        this(owner, standalonePuzzle(onSolved), CoopViewRole.BOTH);
    }

    private static TwinClockworkPuzzle standalonePuzzle(Runnable onSolved) {
        TwinClockworkPuzzle puzzle = new TwinClockworkPuzzle(CoopPuzzles.CLOCKWORK, PuzzleChannel.splitScreen());
        puzzle.addSolvedListener(Objects.requireNonNull(onSolved, "onSolved"));
        return puzzle;
    }

    public Puzzle4Dialog(JFrame owner, TwinClockworkPuzzle puzzle, CoopViewRole role) {
        super(owner, "Puzzle 04 - The Twin Clockwork", true);
        this.puzzle = Objects.requireNonNull(puzzle, "puzzle");
        this.role = Objects.requireNonNull(role, "role");
        this.roomBackground = AssetImageLoader.loadRaw(ROOM_BG_PATH);
        boolean sun = role.shows(PlayerId.PLAYER_A);
        boolean moon = role.shows(PlayerId.PLAYER_B);

        setResizable(true);
        setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
        if (owner != null && owner.getWidth() >= MIN_WIDTH && owner.getHeight() >= MIN_HEIGHT) {
            setBounds(owner.getBounds());
        } else {
            setSize(MIN_WIDTH, MIN_HEIGHT);
            setLocationRelativeTo(owner);
        }
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        layeredPane = new JLayeredPane();
        layeredPane.setLayout(null);
        setContentPane(layeredPane);

        roomPanel = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                if (roomBackground != null) {
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    g2.drawImage(roomBackground, 0, 0, getWidth(), getHeight(), null);
                } else {
                    g2.setColor(KenneyUiTheme.SCREEN_BG);
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.dispose();
            }
        };
        layeredPane.add(roomPanel, JLayeredPane.DEFAULT_LAYER);

        titleBanner = KenneyUiTheme.createTitleBanner("04 - The Twin Clockwork", 0, 14, 540, 56, 20);
        roomPanel.add(titleBanner);

        scenarioLabel = KenneyUiTheme.createPlaqueLabel(switch (role) {
            case KING_1 -> "KING 1 - SUN GEAR: AGREE THE RHYTHM WITH KING 2";
            case KING_2 -> "KING 2 - MOON GEAR: AGREE THE RHYTHM WITH KING 1";
            case BOTH -> "KING 1 TURNS THE SUN GEAR  -  KING 2 TURNS THE MOON GEAR";
        }, 0, 0, 600, 34, 13);
        roomPanel.add(scenarioLabel);

        sunIndicator = KenneyUiTheme.createPlaqueLabel(
                "SUN GEAR TURNS ON BEATS " + beatList(TwinClockworkPuzzle.sunBeats()), 0, 0, 420, 32, 13);
        sunIndicator.setVisible(sun);
        roomPanel.add(sunIndicator);
        moonIndicator = KenneyUiTheme.createPlaqueLabel(
                "MOON GEAR TURNS ON BEATS " + beatList(TwinClockworkPuzzle.moonBeats()), 0, 0, 420, 32, 13);
        moonIndicator.setVisible(moon);
        roomPanel.add(moonIndicator);

        stepBackButton = KenneyUiTheme.createPixelButton("Step Back", 0, 18, 160, 44);
        stepBackButton.addActionListener(event -> dispose());
        roomPanel.add(stepBackButton);

        controlPanel = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(10, 18, 28, 220));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.setColor(new Color(190, 143, 67, 230));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.dispose();
            }
        };
        controlPanel.setOpaque(false);
        roomPanel.add(controlPanel);

        progressLabel = KenneyUiTheme.createPlaqueLabel("CURRENT BEAT: 1 / 10", 0, 0, 330, 32, 14);
        controlPanel.add(progressLabel);

        stepsGrid = new JPanel(new GridLayout(1, EXPECTED_SEQUENCE.size(), 8, 0));
        stepsGrid.setOpaque(false);
        for (int i = 0; i < EXPECTED_SEQUENCE.size(); i++) {
            JLabel tile = new JLabel("Beat " + (i + 1), SwingConstants.CENTER);
            tile.setOpaque(true);
            tile.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
            tile.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDER_LINE, 2),
                    BorderFactory.createEmptyBorder(2, 2, 2, 2)));
            stepTiles[i] = tile;
            stepsGrid.add(tile);
        }
        controlPanel.add(stepsGrid);

        buttonsRow = new JPanel(new GridLayout(1, 0, 16, 10));
        buttonsRow.setOpaque(false);
        PlayerId waiter = role.player() != null ? role.player() : PlayerId.PLAYER_A;
        if (sun) {
            buttonsRow.add(createActionButton(role == CoopViewRole.BOTH ? "King 1: Sun Gear (E)" : "Turn Sun Gear (E)",
                    puzzle::turnSunGear));
        }
        if (moon) {
            buttonsRow.add(createActionButton(role == CoopViewRole.BOTH ? "King 2: Moon Gear (Enter)"
                    : "Turn Moon Gear (Enter)", puzzle::turnMoonGear));
        }
        buttonsRow.add(createActionButton("Let the Beat Pass (Space)", () -> puzzle.letBeatPass(waiter)));
        controlPanel.add(buttonsRow);

        feedbackLabel = new JLabel("Agree the rhythm, then play the ten beats in three stages.",
                SwingConstants.CENTER);
        feedbackLabel.setFont(KenneyUiTheme.font(Font.BOLD, 14f));
        feedbackLabel.setForeground(TEXT_LIGHT);
        feedbackLabel.setOpaque(true);
        feedbackLabel.setBackground(new Color(8, 18, 28));
        feedbackLabel.setBorder(BorderFactory.createLineBorder(BORDER_LINE));
        controlPanel.add(feedbackLabel);

        if (sun) {
            bindKey("E", "sun", puzzle::turnSunGear);
        }
        if (moon) {
            bindKey("ENTER", "moon", puzzle::turnMoonGear);
        }
        bindKey("SPACE", "wait", () -> puzzle.letBeatPass(waiter));

        coop = new CoopDialogSupport(this, layeredPane, puzzle, role,
                role == CoopViewRole.KING_1 ? "the Moon mechanism" : "the Sun mechanism", this::refresh);

        // Expires a together beat whose second gear never came, even if nothing else happens.
        windowTimer = new Timer(100, event -> puzzle.tick());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                windowTimer.start();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                windowTimer.stop();
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutComponents();
            }
        });
        layoutComponents();
        refresh();
    }

    private static String beatList(List<Integer> beats) {
        return beats.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }

    private void bindKey(String keyStroke, String name, Runnable action) {
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(keyStroke), name);
        getRootPane().getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (puzzle.bothPresent() && !puzzle.isSolved()) {
                    action.run();
                }
            }
        });
    }

    /** Redraws the beat tiles and feedback from the shared puzzle state. */
    private void refresh() {
        boolean active = puzzle.bothPresent() && !puzzle.isSolved();
        for (JButton button : actionButtons) {
            button.setEnabled(active);
        }
        int current = puzzle.step();
        progressLabel.setText(current >= EXPECTED_SEQUENCE.size()
                ? "SEQUENCE COMPLETE: 10 / 10"
                : "STAGE " + TwinClockworkPuzzle.stageOf(current) + " / " + TwinClockworkPuzzle.STAGE_STARTS.size()
                + "  -  BEAT " + (current + 1) + " / " + EXPECTED_SEQUENCE.size());

        for (int i = 0; i < stepTiles.length; i++) {
            JLabel tile = stepTiles[i];
            if (i < current) {
                tile.setBackground(new Color(28, 86, 70));
                tile.setForeground(GREEN);
                tile.setText("<html><center>" + (i + 1) + "<br>" + EXPECTED_SEQUENCE.get(i).label() + "</center></html>");
            } else if (i == current) {
                tile.setBackground(new Color(30, 58, 88));
                tile.setForeground(GOLD);
                Beat pending = puzzle.pendingGear();
                tile.setText("<html><center>▶ " + (i + 1) + "<br>"
                        + (pending == null ? "?" : (pending == Beat.SUN ? "Sun ✓" : "Moon ✓")) + "</center></html>");
            } else {
                tile.setBackground(FIELD_BG);
                tile.setForeground(TEXT_MUTED);
                String stageMark = TwinClockworkPuzzle.STAGE_STARTS.contains(i) ? "S" + TwinClockworkPuzzle.stageOf(i) : "—";
                tile.setText("<html><center>" + (i + 1) + "<br>" + stageMark + "</center></html>");
            }
        }

        String detail = puzzle.lastDetail();
        if (!detail.isEmpty()) {
            feedbackLabel.setText(detail);
            feedbackLabel.setForeground(switch (puzzle.lastOutcome()) {
                case WRONG_ACTION, TOO_SLOW -> RED;
                case COMPLETED -> GREEN;
                case HALF_TOGETHER -> GOLD;
                default -> CYAN;
            });
        }
    }

    private JButton createActionButton(String text, Runnable action) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, 460, 50);
        button.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        button.setFocusable(false); // Space/Enter are game keys here, not "click the focused button"
        button.addActionListener(event -> action.run());
        actionButtons.add(button);
        return button;
    }

    private void layoutComponents() {
        int width = getContentPane().getWidth() > 0 ? getContentPane().getWidth() : MIN_WIDTH;
        int height = getContentPane().getHeight() > 0 ? getContentPane().getHeight() : MIN_HEIGHT;

        roomPanel.setBounds(0, 0, width, height);
        titleBanner.setBounds((width - 540) / 2, 14, 540, 56);
        scenarioLabel.setBounds((width - 600) / 2, 80, 600, 34);
        stepBackButton.setBounds(width - 184, 18, 160, 44);
        if (role == CoopViewRole.BOTH) {
            sunIndicator.setBounds(width / 2 - 430, 122, 420, 32);
            moonIndicator.setBounds(width / 2 + 10, 122, 420, 32);
        } else {
            sunIndicator.setBounds((width - 420) / 2, 122, 420, 32);
            moonIndicator.setBounds((width - 420) / 2, 122, 420, 32);
        }

        int panelWidth = (int) Math.round(width * 0.84);
        int panelHeight = (int) Math.round(height * 0.35);
        int panelX = (width - panelWidth) / 2;
        int panelY = (int) Math.round(height * 0.57);
        controlPanel.setBounds(panelX, panelY, panelWidth, panelHeight);
        progressLabel.setBounds((panelWidth - 360) / 2, 12, 360, 32);
        stepsGrid.setBounds(24, 48, panelWidth - 48, 50);
        buttonsRow.setBounds(24, 120, panelWidth - 48, 64);
        feedbackLabel.setBounds(24, 200, panelWidth - 48, 30);
        coop.layout(width, height);
    }
}
