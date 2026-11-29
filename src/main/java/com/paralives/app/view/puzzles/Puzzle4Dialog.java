package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 4: "The Twin Clockwork" (10-step synchronized sequence).
 */
public class Puzzle4Dialog extends JDialog {
    public enum ClockworkAction {
        SUN("Sun Gear"),
        MOON("Moon Gear"),
        WAIT("Wait"),
        TOGETHER("Press Together");

        private final String label;

        ClockworkAction(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum StepOutcome {
        ADVANCED,
        COMPLETED,
        RESET
    }

    public static final List<ClockworkAction> EXPECTED_SEQUENCE = List.of(
            ClockworkAction.SUN,
            ClockworkAction.WAIT,
            ClockworkAction.MOON,
            ClockworkAction.TOGETHER,
            ClockworkAction.WAIT,
            ClockworkAction.SUN,
            ClockworkAction.SUN,
            ClockworkAction.MOON,
            ClockworkAction.WAIT,
            ClockworkAction.TOGETHER
    );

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

    private final Runnable onSolved;
    private final SequenceTracker tracker = new SequenceTracker(EXPECTED_SEQUENCE);
    private final JLabel[] stepTiles = new JLabel[EXPECTED_SEQUENCE.size()];
    private final BufferedImage roomBackground;
    private final JLayeredPane layeredPane;
    private final JPanel roomPanel;
    private final JPanel controlPanel;
    private final JLabel titleBanner;
    private final JLabel scenarioLabel;
    private final JLabel progressLabel;
    private final JPanel stepsGrid;
    private final JPanel buttonsRow;
    private final JButton stepBackButton;
    private final JLabel feedbackLabel;

    public Puzzle4Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 04 - The Twin Clockwork", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");
        this.roomBackground = AssetImageLoader.loadRaw(ROOM_BG_PATH);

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

        titleBanner = KenneyUiTheme.createTitleBanner(
                "04 - The Twin Clockwork", 0, 14, 540, 56, 20);
        roomPanel.add(titleBanner);

        scenarioLabel = KenneyUiTheme.createPlaqueLabel(
                "SYNC BOTH GEARS ACROSS TEN BEATS", 0, 0, 500, 34, 13);
        roomPanel.add(scenarioLabel);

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

        progressLabel = KenneyUiTheme.createPlaqueLabel(
                "CURRENT STEP: 1 / 10", 0, 0, 330, 32, 14);
        controlPanel.add(progressLabel);

        stepsGrid = new JPanel(new GridLayout(1, EXPECTED_SEQUENCE.size(), 8, 0));
        stepsGrid.setOpaque(false);
        for (int i = 0; i < EXPECTED_SEQUENCE.size(); i++) {
            JLabel tile = new JLabel("Step " + (i + 1), SwingConstants.CENTER);
            tile.setOpaque(true);
            tile.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
            tile.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDER_LINE, 2),
                    BorderFactory.createEmptyBorder(2, 2, 2, 2)));
            stepTiles[i] = tile;
            stepsGrid.add(tile);
        }
        controlPanel.add(stepsGrid);

        buttonsRow = new JPanel(new GridLayout(2, 2, 16, 10));
        buttonsRow.setOpaque(false);
        buttonsRow.add(createActionButton("Press Sun Gear", () -> handleAction(ClockworkAction.SUN)));
        buttonsRow.add(createActionButton("Press Moon Gear", () -> handleAction(ClockworkAction.MOON)));
        buttonsRow.add(createActionButton("Wait", () -> handleAction(ClockworkAction.WAIT)));
        buttonsRow.add(createActionButton("Press Together", () -> handleAction(ClockworkAction.TOGETHER)));
        controlPanel.add(buttonsRow);

        feedbackLabel = new JLabel("Enter the sequence to synchronize both gears.", SwingConstants.CENTER);
        feedbackLabel.setFont(KenneyUiTheme.font(Font.BOLD, 14f));
        feedbackLabel.setForeground(TEXT_LIGHT);
        feedbackLabel.setOpaque(true);
        feedbackLabel.setBackground(new Color(8, 18, 28));
        feedbackLabel.setBorder(BorderFactory.createLineBorder(BORDER_LINE));
        controlPanel.add(feedbackLabel);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutComponents();
            }
        });
        layoutComponents();
        refreshTiles();
    }

    private void handleAction(ClockworkAction action) {
        int attemptedStep = tracker.getCurrentStep() + 1;
        StepOutcome outcome = tracker.submit(action);
        refreshTiles();

        switch (outcome) {
            case ADVANCED -> {
                feedbackLabel.setForeground(CYAN);
                feedbackLabel.setText("Step " + attemptedStep + " locked (" + action.getLabel() + ").");
            }
            case RESET -> {
                feedbackLabel.setForeground(RED);
                feedbackLabel.setText("Wrong action at Step " + attemptedStep + " (" + action.getLabel()
                        + ")! Sequence broken - restarting from Step 1.");
            }
            case COMPLETED -> {
                feedbackLabel.setForeground(GREEN);
                feedbackLabel.setText("All 10 clockwork steps synchronized! Passage unlocked.");
                onSolved.run();
                dispose();
            }
        }
    }

    private void refreshTiles() {
        int current = tracker.getCurrentStep();
        progressLabel.setText(current >= EXPECTED_SEQUENCE.size()
                ? "SEQUENCE COMPLETE: 10 / 10"
                : "CURRENT STEP: " + (current + 1) + " / " + EXPECTED_SEQUENCE.size());

        for (int i = 0; i < stepTiles.length; i++) {
            JLabel tile = stepTiles[i];
            if (i < current) {
                tile.setBackground(new Color(28, 86, 70));
                tile.setForeground(GREEN);
                tile.setText("<html><center>" + (i + 1) + "<br>"
                        + EXPECTED_SEQUENCE.get(i).getLabel() + "</center></html>");
            } else if (i == current) {
                tile.setBackground(new Color(30, 58, 88));
                tile.setForeground(GOLD);
                tile.setText("<html><center>▶ " + (i + 1) + "<br>?</center></html>");
            } else {
                tile.setBackground(FIELD_BG);
                tile.setForeground(TEXT_MUTED);
                tile.setText("<html><center>" + (i + 1) + "<br>—</center></html>");
            }
        }
    }

    private JButton createActionButton(String text, Runnable action) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, 460, 50);
        button.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        button.addActionListener(event -> action.run());
        return button;
    }

    private void layoutComponents() {
        int width = getContentPane().getWidth() > 0 ? getContentPane().getWidth() : MIN_WIDTH;
        int height = getContentPane().getHeight() > 0 ? getContentPane().getHeight() : MIN_HEIGHT;

        roomPanel.setBounds(0, 0, width, height);
        titleBanner.setBounds((width - 540) / 2, 14, 540, 56);
        scenarioLabel.setBounds((width - 600) / 2, 80, 600, 34);
        stepBackButton.setBounds(width - 184, 18, 160, 44);

        int panelWidth = (int) Math.round(width * 0.84);
        int panelHeight = (int) Math.round(height * 0.35);
        int panelX = (width - panelWidth) / 2;
        int panelY = (int) Math.round(height * 0.57);
        controlPanel.setBounds(panelX, panelY, panelWidth, panelHeight);
        progressLabel.setBounds((panelWidth - 360) / 2, 12, 360, 32);
        stepsGrid.setBounds(24, 48, panelWidth - 48, 50);
        buttonsRow.setBounds(24, 108, panelWidth - 48, 108);
        feedbackLabel.setBounds(24, 222, panelWidth - 48, 26);
    }

    /**
     * Stateful 10-step sequence validator that resets to step 0 whenever an input breaks the sequence.
     */
    public static final class SequenceTracker {
        private final List<ClockworkAction> expected;
        private int currentStep;

        public SequenceTracker(List<ClockworkAction> expected) {
            this.expected = List.copyOf(Objects.requireNonNull(expected, "expected"));
        }

        public int getCurrentStep() {
            return currentStep;
        }

        public boolean isComplete() {
            return currentStep >= expected.size();
        }

        public StepOutcome submit(ClockworkAction action) {
            if (isComplete()) {
                return StepOutcome.COMPLETED;
            }
            if (expected.get(currentStep) == action) {
                currentStep++;
                return isComplete() ? StepOutcome.COMPLETED : StepOutcome.ADVANCED;
            }
            currentStep = 0;
            return StepOutcome.RESET;
        }
    }
}

