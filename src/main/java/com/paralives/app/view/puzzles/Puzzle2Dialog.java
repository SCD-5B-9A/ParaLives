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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 2: "The Divided Combination" (3-digit logic deduction).
 */
public class Puzzle2Dialog extends JDialog {
    public static final String SECRET_CODE = "042";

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

    private static final List<Clue> ARCHIVE_CLUES = List.of(
            new Clue("682", 1, 0, "682 — Exactly 1 digit is correct and in the correct position."),
            new Clue("614", 0, 1, "614 — Exactly 1 digit is in the code, but in the wrong position."),
            new Clue("738", 0, 0, "738 — No digit is in the code.")
    );

    private static final List<Clue> KEYPAD_CLUES = List.of(
            new Clue("206", 0, 2, "206 — Exactly 2 digits are in the code, both in wrong positions."),
            new Clue("380", 0, 1, "380 — Exactly 1 digit is in the code, but in the wrong position.")
    );

    private final Runnable onSolved;
    private final int[] digits = {0, 0, 0};
    private final JLabel[] digitLabels = new JLabel[3];
    private final JLabel feedbackLabel;

    public Puzzle2Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 02 - The Divided Combination", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");

        setResizable(false);
        setSize(880, 560);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(16, 14));
        root.setBackground(BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JPanel header = new JPanel(new BorderLayout(4, 4));
        header.setOpaque(false);

        JLabel title = new JLabel("02 · The Divided Combination");
        title.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 24f));
        title.setForeground(CYAN);
        header.add(title, BorderLayout.NORTH);

        JLabel scenario = new JLabel(
                "<html>The checkpoint is sealed by a 3-digit lock (distinct digits 0–9, every clue exact). Combine King 1's Archive records with King 2's Control Room records to deduce the code.</html>");
        scenario.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.PLAIN, 14f));
        scenario.setForeground(TEXT_MUTED);
        header.add(scenario, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
        columns.setOpaque(false);

        // Left: King 1 Archive Clues
        JPanel archivePanel = createCardPanel("King 1 — Archive Records");
        archivePanel.add(buildClueList(ARCHIVE_CLUES), BorderLayout.CENTER);

        // Right: King 2 Control Room Clues + 3-digit Keypad
        JPanel keypadPanel = createCardPanel("King 2 — Control Room & Keypad");
        keypadPanel.add(buildClueList(KEYPAD_CLUES), BorderLayout.NORTH);

        JPanel keypadBody = new JPanel(new BorderLayout(10, 12));
        keypadBody.setOpaque(false);
        keypadBody.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));

        JLabel dialPrompt = new JLabel("Set 3-Digit Combination:", SwingConstants.CENTER);
        dialPrompt.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 14f));
        dialPrompt.setForeground(GOLD);
        keypadBody.add(dialPrompt, BorderLayout.NORTH);

        JPanel dialsRow = new JPanel(new GridLayout(1, 3, 14, 0));
        dialsRow.setOpaque(false);
        for (int i = 0; i < 3; i++) {
            dialsRow.add(createDigitDial(i));
        }
        keypadBody.add(dialsRow, BorderLayout.CENTER);

        JPanel submitArea = new JPanel(new BorderLayout(8, 8));
        submitArea.setOpaque(false);

        JButton submitButton = new JButton("Unlock Checkpoint");
        submitButton.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 15f));
        submitButton.setBackground(CYAN);
        submitButton.setForeground(BG_DARK);
        submitButton.setFocusPainted(false);
        submitButton.addActionListener(event -> submitCombination());
        submitArea.add(submitButton, BorderLayout.NORTH);

        feedbackLabel = new JLabel(" ", SwingConstants.CENTER);
        feedbackLabel.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 13f));
        feedbackLabel.setForeground(TEXT_MUTED);
        submitArea.add(feedbackLabel, BorderLayout.SOUTH);

        keypadBody.add(submitArea, BorderLayout.SOUTH);
        keypadPanel.add(keypadBody, BorderLayout.CENTER);

        columns.add(archivePanel);
        columns.add(keypadPanel);
        root.add(columns, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton closeButton = createStepButton("Step Back", this::dispose);
        footer.add(closeButton);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
    }

    public static boolean isCorrectCombination(String attempt) {
        return attempt != null && SECRET_CODE.equals(attempt.trim());
    }

    public static List<String> findAllMatchingCodes() {
        List<Clue> allClues = new ArrayList<>();
        allClues.addAll(ARCHIVE_CLUES);
        allClues.addAll(KEYPAD_CLUES);

        List<String> matches = new ArrayList<>();
        for (int n = 0; n < 1000; n++) {
            String candidate = String.format("%03d", n);
            if (!hasDistinctDigits(candidate)) {
                continue;
            }
            boolean valid = true;
            for (Clue clue : allClues) {
                if (!clue.matches(candidate)) {
                    valid = false;
                    break;
                }
            }
            if (valid) {
                matches.add(candidate);
            }
        }
        return matches;
    }

    private static boolean hasDistinctDigits(String code) {
        return code.charAt(0) != code.charAt(1)
                && code.charAt(1) != code.charAt(2)
                && code.charAt(0) != code.charAt(2);
    }

    private JPanel buildClueList(List<Clue> clues) {
        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));

        for (Clue clue : clues) {
            JLabel label = new JLabel("<html><div style='padding:6px 8px;'>" + clue.description() + "</div></html>");
            label.setOpaque(true);
            label.setBackground(FIELD_BG);
            label.setForeground(TEXT_LIGHT);
            label.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.PLAIN, 14f));
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEmptyBorder(0, 0, 8, 0),
                    BorderFactory.createLineBorder(BORDER_LINE)));
            list.add(label);
        }
        return list;
    }

    private JPanel createDigitDial(int index) {
        JPanel dial = new JPanel(new BorderLayout(4, 4));
        dial.setOpaque(false);

        JButton upButton = createStepButton("▲", () -> adjustDigit(index, 1));
        JButton downButton = createStepButton("▼", () -> adjustDigit(index, -1));

        JLabel valueLabel = new JLabel("0", SwingConstants.CENTER);
        valueLabel.setOpaque(true);
        valueLabel.setBackground(FIELD_BG);
        valueLabel.setForeground(CYAN);
        valueLabel.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 30f));
        valueLabel.setBorder(BorderFactory.createLineBorder(BORDER_LINE));
        digitLabels[index] = valueLabel;

        dial.add(upButton, BorderLayout.NORTH);
        dial.add(valueLabel, BorderLayout.CENTER);
        dial.add(downButton, BorderLayout.SOUTH);
        return dial;
    }

    private void adjustDigit(int index, int delta) {
        digits[index] = (digits[index] + delta + 10) % 10;
        digitLabels[index].setText(Integer.toString(digits[index]));
    }

    private void submitCombination() {
        String attempt = "" + digits[0] + digits[1] + digits[2];
        if (isCorrectCombination(attempt)) {
            feedbackLabel.setForeground(GREEN);
            feedbackLabel.setText("Combination accepted! Checkpoint unlocked.");
            onSolved.run();
            dispose();
        } else {
            feedbackLabel.setForeground(RED);
            feedbackLabel.setText("Incorrect code (" + attempt + "). Check all five records.");
        }
    }

    private JPanel createCardPanel(String heading) {
        JPanel card = new JPanel(new BorderLayout(10, 10));
        card.setBackground(PANEL_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)));

        JLabel title = new JLabel(heading);
        title.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 16f));
        title.setForeground(TEXT_LIGHT);
        card.add(title, BorderLayout.NORTH);
        return card;
    }

    private JButton createStepButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, 13f));
        button.setBackground(new Color(33, 54, 77));
        button.setForeground(TEXT_LIGHT);
        button.setFocusPainted(false);
        button.addActionListener(event -> action.run());
        return button;
    }

    private record Clue(String guess, int exactMatches, int wrongPositionMatches, String description) {
        boolean matches(String secret) {
            int exact = 0;
            int wrongPos = 0;
            for (int i = 0; i < 3; i++) {
                char ch = guess.charAt(i);
                if (secret.charAt(i) == ch) {
                    exact++;
                } else if (secret.indexOf(ch) >= 0) {
                    wrongPos++;
                }
            }
            return exact == exactMatches && wrongPos == wrongPositionMatches;
        }
    }
}

