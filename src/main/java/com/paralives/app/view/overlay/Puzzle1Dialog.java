package com.paralives.app.view.overlay;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 1: "The Silent Transmission" (Morse code encoding & decoding).
 */
public class Puzzle1Dialog extends JDialog {
    public static final String SECRET_KEYWORD = "CROWN";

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

    private static final Map<Character, String> MORSE_ALPHABET = createMorseAlphabet();

    private final Runnable onSolved;
    private final StringBuilder senderBuffer = new StringBuilder();
    private final JLabel signalDisplay;
    private final JTextField keywordField;
    private final JLabel feedbackLabel;

    public Puzzle1Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 01 - The Silent Transmission", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");

        setResizable(false);
        setSize(860, 560);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(16, 14));
        root.setBackground(BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        // Header
        JPanel header = new JPanel(new BorderLayout(4, 4));
        header.setOpaque(false);

        JLabel title = new JLabel("01 · The Silent Transmission");
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        title.setForeground(CYAN);
        header.add(title, BorderLayout.NORTH);

        JLabel scenario = new JLabel(
                "<html>The checkpoint guard demands the secret keyword. King 2 transmitted the Morse signal from the building—decode it with the reference chart and enter the keyword to pass.</html>");
        scenario.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        scenario.setForeground(TEXT_MUTED);
        header.add(scenario, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        // Two-column cooperative layout (Sender terminal + Receiver decoder)
        JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
        columns.setOpaque(false);

        // Left: King 2 Sender / Signal Stream
        JPanel senderPanel = createCardPanel("King 2 — Signal Terminal");
        JLabel incomingLabel = new JLabel("Intercepted Morse Transmission:");
        incomingLabel.setForeground(GOLD);
        incomingLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        senderPanel.add(incomingLabel, BorderLayout.NORTH);

        senderBuffer.append(encodeToMorse(SECRET_KEYWORD));
        signalDisplay = new JLabel(senderBuffer.toString(), SwingConstants.CENTER);
        signalDisplay.setOpaque(true);
        signalDisplay.setBackground(FIELD_BG);
        signalDisplay.setForeground(new Color(217, 244, 255));
        signalDisplay.setFont(new Font(Font.MONOSPACED, Font.BOLD, 18));
        signalDisplay.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LINE),
                BorderFactory.createEmptyBorder(16, 12, 16, 12)));
        senderPanel.add(signalDisplay, BorderLayout.CENTER);

        JPanel senderControls = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
        senderControls.setOpaque(false);
        senderControls.add(createActionButton("· Dot", () -> appendMorse(".")));
        senderControls.add(createActionButton("− Dash", () -> appendMorse("-")));
        senderControls.add(createActionButton("/ Next", () -> appendMorse(" / ")));
        senderControls.add(createActionButton("Clear", () -> {
            senderBuffer.setLength(0);
            refreshSignal();
        }));
        senderControls.add(createActionButton("Reset Signal", () -> {
            senderBuffer.setLength(0);
            senderBuffer.append(encodeToMorse(SECRET_KEYWORD));
            refreshSignal();
        }));
        senderPanel.add(senderControls, BorderLayout.SOUTH);

        // Right: King 1 Receiver / Morse Reference + Keyword Entry
        JPanel receiverPanel = createCardPanel("King 1 — Morse Reference & Guard Answer");
        JTextArea morseTable = new JTextArea(buildMorseReferenceText());
        morseTable.setEditable(false);
        morseTable.setFocusable(false);
        morseTable.setBackground(FIELD_BG);
        morseTable.setForeground(TEXT_LIGHT);
        morseTable.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        morseTable.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JScrollPane tableScroll = new JScrollPane(morseTable);
        tableScroll.setBorder(BorderFactory.createLineBorder(BORDER_LINE));
        tableScroll.setPreferredSize(new Dimension(360, 220));
        receiverPanel.add(tableScroll, BorderLayout.CENTER);

        JPanel answerBox = new JPanel(new BorderLayout(8, 8));
        answerBox.setOpaque(false);
        answerBox.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        JLabel promptLabel = new JLabel("Enter Decoded Keyword:");
        promptLabel.setForeground(TEXT_LIGHT);
        promptLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        answerBox.add(promptLabel, BorderLayout.NORTH);

        keywordField = new JTextField();
        keywordField.setBackground(FIELD_BG);
        keywordField.setForeground(TEXT_LIGHT);
        keywordField.setCaretColor(CYAN);
        keywordField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 18));
        keywordField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LINE),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        keywordField.addActionListener(event -> submitKeyword());
        answerBox.add(keywordField, BorderLayout.CENTER);

        JButton submitButton = new JButton("Submit to Guard");
        submitButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        submitButton.setBackground(CYAN);
        submitButton.setForeground(BG_DARK);
        submitButton.setFocusPainted(false);
        submitButton.addActionListener(event -> submitKeyword());
        answerBox.add(submitButton, BorderLayout.EAST);

        feedbackLabel = new JLabel(" ", SwingConstants.LEFT);
        feedbackLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        feedbackLabel.setForeground(TEXT_MUTED);
        answerBox.add(feedbackLabel, BorderLayout.SOUTH);

        receiverPanel.add(answerBox, BorderLayout.SOUTH);

        columns.add(senderPanel);
        columns.add(receiverPanel);
        root.add(columns, BorderLayout.CENTER);

        // Footer
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        JButton closeButton = createActionButton("Step Back", this::dispose);
        footer.add(closeButton);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        keywordField.requestFocusInWindow();
    }

    public static String encodeToMorse(String word) {
        Objects.requireNonNull(word, "word");
        String upper = word.trim().toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < upper.length(); i++) {
            String code = MORSE_ALPHABET.get(upper.charAt(i));
            if (code == null) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(" / ");
            }
            out.append(code);
        }
        return out.toString();
    }

    public static boolean isCorrectKeyword(String attempt) {
        return attempt != null && SECRET_KEYWORD.equalsIgnoreCase(attempt.trim());
    }

    private void appendMorse(String token) {
        senderBuffer.append(token);
        refreshSignal();
    }

    private void refreshSignal() {
        signalDisplay.setText(senderBuffer.isEmpty() ? " " : senderBuffer.toString());
    }

    private void submitKeyword() {
        String attempt = keywordField.getText();
        if (isCorrectKeyword(attempt)) {
            feedbackLabel.setForeground(GREEN);
            feedbackLabel.setText("Keyword accepted! Checkpoint unlocked.");
            onSolved.run();
            dispose();
        } else {
            feedbackLabel.setForeground(RED);
            feedbackLabel.setText("Incorrect keyword. Match each Morse group in the chart.");
        }
    }

    private JPanel createCardPanel(String heading) {
        JPanel card = new JPanel(new BorderLayout(10, 10));
        card.setBackground(PANEL_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LINE),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)));

        JLabel title = new JLabel(heading);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        title.setForeground(TEXT_LIGHT);

        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setOpaque(false);
        card.add(title, BorderLayout.NORTH);
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    private JButton createActionButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        button.setBackground(new Color(33, 54, 77));
        button.setForeground(TEXT_LIGHT);
        button.setFocusPainted(false);
        button.addActionListener(event -> action.run());
        return button;
    }

    private static String buildMorseReferenceText() {
        StringBuilder sb = new StringBuilder();
        int col = 0;
        for (Map.Entry<Character, String> entry : MORSE_ALPHABET.entrySet()) {
            sb.append(String.format("%c  %-5s", entry.getKey(), entry.getValue()));
            col++;
            if (col % 3 == 0) {
                sb.append('\n');
            } else {
                sb.append("   ");
            }
        }
        return sb.toString().trim();
    }

    private static Map<Character, String> createMorseAlphabet() {
        Map<Character, String> map = new LinkedHashMap<>();
        map.put('A', ".-");
        map.put('B', "-...");
        map.put('C', "-.-.");
        map.put('D', "-..");
        map.put('E', ".");
        map.put('F', "..-.");
        map.put('G', "--.");
        map.put('H', "....");
        map.put('I', "..");
        map.put('J', ".---");
        map.put('K', "-.-");
        map.put('L', ".-..");
        map.put('M', "--");
        map.put('N', "-.");
        map.put('O', "---");
        map.put('P', ".--.");
        map.put('Q', "--.-");
        map.put('R', ".-.");
        map.put('S', "...");
        map.put('T', "-");
        map.put('U', "..-");
        map.put('V', "...-");
        map.put('W', ".--");
        map.put('X', "-..-");
        map.put('Y', "-.--");
        map.put('Z', "--..");
        return Map.copyOf(map);
    }
}

