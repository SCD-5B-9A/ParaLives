package com.paralives.app.view.puzzles;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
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

    private static final Color BG_DARK = new Color(11, 18, 32);
    private static final Color PANEL_BG = new Color(18, 30, 48);
    private static final Color FIELD_BG = new Color(9, 19, 33);
    private static final Color BORDER_LINE = new Color(42, 59, 82);
    private static final Color CYAN = new Color(101, 215, 232);
    private static final Color GOLD = new Color(244, 198, 106);
    private static final Color GREEN = new Color(139, 224, 176);
    private static final Color RED = new Color(255, 143, 154);
    private static final Color TEXT_LIGHT = new Color(237, 243, 251);
    private static final Color TEXT_MUTED = new Color(168, 183, 202);

    private final Runnable onSolved;
    private final SequenceTracker tracker = new SequenceTracker(EXPECTED_SEQUENCE);
    private final JLabel[] stepTiles = new JLabel[EXPECTED_SEQUENCE.size()];
    private final JLabel progressLabel;
    private final JLabel feedbackLabel;

    public Puzzle4Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 04 - The Twin Clockwork", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");

        setResizable(false);
        setSize(900, 600);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(16, 14));
        root.setBackground(BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JPanel header = new JPanel(new BorderLayout(4, 4));
        header.setOpaque(false);

        JLabel title = new JLabel("04 · The Twin Clockwork");
        title.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 24f));
        title.setForeground(CYAN);
        header.add(title, BorderLayout.NORTH);

        JLabel scenario = new JLabel(
                "<html>Coordinate the Sun and Moon clockwork mechanisms across a 10-step sequence. Take turns executing each action—if any step breaks the sequence, the mechanism resets to Step 1.</html>");
        scenario.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.PLAIN, 14f));
        scenario.setForeground(TEXT_MUTED);
        header.add(scenario, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 14));
        center.setOpaque(false);

        // Cooperative clue plaques
        JPanel cluesRow = new JPanel(new GridLayout(1, 2, 16, 0));
        cluesRow.setOpaque(false);

        JPanel sunClues = createCardPanel("King 1 — Sun Mechanism Plaque");
        sunClues.add(buildClueList(List.of(
                "Steps 1–2: Start with <b>Sun Gear</b>, then <b>Wait</b> one beat.",
                "Steps 5 & 9: <b>Wait</b> before every dual lock engagement.",
                "Steps 6–7: Strike <b>Sun Gear</b> twice right after Step 5."
        )), BorderLayout.CENTER);

        JPanel moonClues = createCardPanel("King 2 — Moon Mechanism Plaque");
        moonClues.add(buildClueList(List.of(
                "Steps 3–4: Engage <b>Moon Gear</b> alone, then <b>Press Together</b>.",
                "Step 8: Engage <b>Moon Gear</b> after the double Sun strike.",
                "Step 10: Seal the passage by <b>Pressing Together</b>."
        )), BorderLayout.CENTER);

        cluesRow.add(sunClues);
        cluesRow.add(moonClues);
        center.add(cluesRow, BorderLayout.NORTH);

        // 10-step sequence tracker + controls
        JPanel mechanismPanel = createCardPanel("Clockwork Sequence (Size 10)");
        JPanel trackerBody = new JPanel(new BorderLayout(10, 12));
        trackerBody.setOpaque(false);

        progressLabel = new JLabel("Current Step: 1 / 10", SwingConstants.CENTER);
        progressLabel.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 15f));
        progressLabel.setForeground(GOLD);
        trackerBody.add(progressLabel, BorderLayout.NORTH);

        JPanel stepsGrid = new JPanel(new GridLayout(1, EXPECTED_SEQUENCE.size(), 8, 0));
        stepsGrid.setOpaque(false);
        for (int i = 0; i < EXPECTED_SEQUENCE.size(); i++) {
            JLabel tile = new JLabel("Step " + (i + 1), SwingConstants.CENTER);
            tile.setOpaque(true);
            tile.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 12f));
            tile.setBorder(BorderFactory.createLineBorder(BORDER_LINE));
            stepTiles[i] = tile;
            stepsGrid.add(tile);
        }
        trackerBody.add(stepsGrid, BorderLayout.CENTER);

        JPanel controlsArea = new JPanel(new BorderLayout(8, 10));
        controlsArea.setOpaque(false);

        JPanel buttonsRow = new JPanel(new GridLayout(1, 4, 12, 0));
        buttonsRow.setOpaque(false);
        buttonsRow.add(createActionButton("Press Sun Gear", new Color(185, 130, 40),
                () -> handleAction(ClockworkAction.SUN)));
        buttonsRow.add(createActionButton("Press Moon Gear", new Color(86, 98, 176),
                () -> handleAction(ClockworkAction.MOON)));
        buttonsRow.add(createActionButton("Wait", new Color(56, 78, 102),
                () -> handleAction(ClockworkAction.WAIT)));
        buttonsRow.add(createActionButton("Press Together", new Color(40, 138, 148),
                () -> handleAction(ClockworkAction.TOGETHER)));
        controlsArea.add(buttonsRow, BorderLayout.NORTH);

        feedbackLabel = new JLabel("Follow the plaques from Step 1 to Step 10.", SwingConstants.CENTER);
        feedbackLabel.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 13f));
        feedbackLabel.setForeground(TEXT_MUTED);
        controlsArea.add(feedbackLabel, BorderLayout.SOUTH);

        trackerBody.add(controlsArea, BorderLayout.SOUTH);
        mechanismPanel.add(trackerBody, BorderLayout.CENTER);
        center.add(mechanismPanel, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton closeButton = createActionButton("Step Back", new Color(33, 54, 77), this::dispose);
        footer.add(closeButton);
        root.add(footer, BorderLayout.SOUTH);

        refreshTiles();
        setContentPane(root);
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
                        + ")! Sequence broken—restarting from Step 1.");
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
                ? "Sequence Complete: 10 / 10"
                : "Current Step: " + (current + 1) + " / " + EXPECTED_SEQUENCE.size());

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

    private JPanel buildClueList(List<String> lines) {
        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));

        for (String line : lines) {
            JLabel label = new JLabel("<html><div style='padding:5px 8px;'>" + line + "</div></html>");
            label.setOpaque(true);
            label.setBackground(FIELD_BG);
            label.setForeground(TEXT_LIGHT);
            label.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.PLAIN, 13f));
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEmptyBorder(0, 0, 6, 0),
                    BorderFactory.createLineBorder(BORDER_LINE)));
            list.add(label);
        }
        return list;
    }

    private JPanel createCardPanel(String heading) {
        JPanel card = new JPanel(new BorderLayout(10, 10));
        card.setBackground(PANEL_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LINE),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));

        JLabel title = new JLabel(heading);
        title.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 15f));
        title.setForeground(TEXT_LIGHT);
        card.add(title, BorderLayout.NORTH);
        return card;
    }

    private JButton createActionButton(String text, Color bgColor, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 13f));
        button.setBackground(bgColor);
        button.setForeground(TEXT_LIGHT);
        button.setFocusPainted(false);
        button.addActionListener(event -> action.run());
        return button;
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

