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
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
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
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Interactive modal for Puzzle 1: "The Silent Transmission" (Morse code encoding & decoding).
 * Renders inside an atmospheric watchtower room with a live CRT monitor, a 5-key Morse
 * keyboard pad, and an interactive desk scroll that expands to reveal the Morse code key.
 */
public class Puzzle1Dialog extends JDialog {
    public static final String SECRET_KEYWORD = "CROWN";

    private static final Path ROOM_BG_PATH = Path.of("resources", "Assets", "puzzles", "puzzle1_room.jpg");
    private static final int MIN_WIDTH = 1280;
    private static final int MIN_HEIGHT = 720;

    private static final Color CRT_GREEN = new Color(115, 245, 195);
    private static final Color CRT_CYAN = new Color(101, 215, 232);
    private static final Color CRT_GOLD = new Color(244, 198, 106);
    private static final Color CRT_RED = new Color(255, 130, 145);
    private static final Color CRT_FIELD_BG = new Color(8, 18, 30);

    private static final Map<Character, String> MORSE_ALPHABET = createMorseAlphabet();

    private final Runnable onSolved;
    private final StringBuilder senderBuffer = new StringBuilder();
    private final BufferedImage roomBackground;

    private final JLayeredPane layeredPane;
    private final JPanel roomPanel;
    private final JLabel titleBanner;
    private final JButton stepBackButton;

    private final JPanel crtOverlay;
    private final JLabel signalDisplay;
    private final JTextField keywordField;
    private final JLabel feedbackLabel;

    private final JPanel keyboardPad;
    //private final JLabel scrollHintLabel;
    private final JButton scrollHotspot;
    private final JPanel scrollModalBackdrop;
    private final JPanel scrollCard;

    public Puzzle1Dialog(JFrame owner, Runnable onSolved) {
        super(owner, "Puzzle 01 - The Silent Transmission", true);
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
                            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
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
                "01 - The Silent Transmission", 0, 14, 520, 56, 22);
        roomPanel.add(titleBanner);

        stepBackButton = KenneyUiTheme.createPixelButton("Step Back", 0, 18, 160, 44);
        stepBackButton.addActionListener(event -> dispose());
        roomPanel.add(stepBackButton);

        // --- CRT Monitor Screen Overlay ---
        crtOverlay = new JPanel(new BorderLayout(4, 4));
        crtOverlay.setOpaque(false);
        crtOverlay.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        JLabel crtHeader = new JLabel("INCOMING MORSE SIGNAL", SwingConstants.CENTER);
        crtHeader.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
        crtHeader.setForeground(CRT_GOLD);
        crtOverlay.add(crtHeader, BorderLayout.NORTH);

        senderBuffer.append(encodeToMorse(SECRET_KEYWORD));
        signalDisplay = new JLabel(formatSignalHtml(), SwingConstants.CENTER);
        signalDisplay.setFont(KenneyUiTheme.font(Font.BOLD, 20f));
        signalDisplay.setForeground(CRT_CYAN);
        crtOverlay.add(signalDisplay, BorderLayout.CENTER);

        JPanel crtInputArea = new JPanel(new BorderLayout(6, 4));
        crtInputArea.setOpaque(false);

        JLabel decodePrompt = new JLabel("DECODED KEYWORD:", SwingConstants.LEFT);
        decodePrompt.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
        decodePrompt.setForeground(CRT_GREEN);
        crtInputArea.add(decodePrompt, BorderLayout.NORTH);

        JPanel fieldRow = new JPanel(new BorderLayout(6, 0));
        fieldRow.setOpaque(false);
        keywordField = new JTextField();
        keywordField.setBackground(CRT_FIELD_BG);
        keywordField.setForeground(CRT_GREEN);
        keywordField.setCaretColor(CRT_CYAN);
        keywordField.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        keywordField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CRT_CYAN, 1),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        keywordField.addActionListener(event -> submitKeyword());
        fieldRow.add(keywordField, BorderLayout.CENTER);

        JButton submitButton = KenneyUiTheme.createPixelButton("Check", 0, 0, 94, 36);
        submitButton.setPreferredSize(new Dimension(94, 36));
        submitButton.addActionListener(event -> submitKeyword());
        fieldRow.add(submitButton, BorderLayout.EAST);
        crtInputArea.add(fieldRow, BorderLayout.CENTER);

        feedbackLabel = new JLabel("Decode the comming signals.", SwingConstants.CENTER);
        feedbackLabel.setFont(KenneyUiTheme.font(Font.PLAIN, 12f));
        feedbackLabel.setForeground(KenneyUiTheme.TEXT_CREAM);
        crtInputArea.add(feedbackLabel, BorderLayout.SOUTH);

        crtOverlay.add(crtInputArea, BorderLayout.SOUTH);
        roomPanel.add(crtOverlay);

        // --- 5-Key Morse Keyboard Pad on the Desk ---
        keyboardPad = new JPanel(new GridLayout(1, 5, 6, 0));
        keyboardPad.setOpaque(false);
        keyboardPad.add(createKeyButton(". Dot", () -> appendMorse(".")));
        keyboardPad.add(createKeyButton("- Dash", () -> appendMorse("-")));
        keyboardPad.add(createKeyButton("/ Next", () -> appendMorse(" / ")));
        keyboardPad.add(createKeyButton("Clear", () -> {
            senderBuffer.setLength(0);
            refreshSignal();
        }));
        keyboardPad.add(createKeyButton("Reset", () -> {
            senderBuffer.setLength(0);
            senderBuffer.append(encodeToMorse(SECRET_KEYWORD));
            refreshSignal();
        }));
        roomPanel.add(keyboardPad);

        // --- Interactive Scroll Hotspot on the Right of the Desk ---
        scrollHotspot = new JButton();
        scrollHotspot.setOpaque(false);
        scrollHotspot.setContentAreaFilled(false);
        scrollHotspot.setBorderPainted(false);
        scrollHotspot.setFocusPainted(false);
        scrollHotspot.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        scrollHotspot.setToolTipText("Click to unroll the Morse Code Key scroll");
        scrollHotspot.addActionListener(event -> setScrollVisible(true));
        roomPanel.add(scrollHotspot);

        // --- Expanded Scroll Modal Overlay (hidden by default) ---
        scrollModalBackdrop = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setColor(new Color(10, 12, 20, 185));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        scrollModalBackdrop.setOpaque(false);
        scrollModalBackdrop.setVisible(false);

        scrollCard = buildExpandedScrollCard();
        scrollModalBackdrop.add(scrollCard);
        layeredPane.add(scrollModalBackdrop, JLayeredPane.MODAL_LAYER);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutComponents();
            }
        });
        layoutComponents();
        keywordField.requestFocusInWindow();
    }

    private JPanel buildExpandedScrollCard() {
        JPanel card = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.ORNATE_CREAM);
        card.setOpaque(false);
        card.setLayout(new BorderLayout(12, 12));
        card.setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));

        JLabel header = KenneyUiTheme.createTitleBanner(
                "Morse Code Key", 0, 0, 320, 48, 22);
        header.setPreferredSize(new Dimension(320, 48));
        card.add(header, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 3, 14, 8));
        grid.setOpaque(false);
        for (Map.Entry<Character, String> entry : MORSE_ALPHABET.entrySet()) {
            JLabel cell = new JLabel(entry.getKey() + "   " + entry.getValue(), SwingConstants.LEFT);
            cell.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
            cell.setForeground(KenneyUiTheme.TEXT_DARK);
            grid.add(cell);
        }
        card.add(grid, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        JButton closeScroll = KenneyUiTheme.createPixelButton("Fold Scroll", 0, 0, 180, 44);
        closeScroll.setPreferredSize(new Dimension(180, 44));
        closeScroll.addActionListener(event -> setScrollVisible(false));
        bottom.add(closeScroll);
        card.add(bottom, BorderLayout.SOUTH);

        return card;
    }

    private void layoutComponents() {
        int w = Math.max(MIN_WIDTH, getContentPane().getWidth() > 0 ? getContentPane().getWidth() : getWidth());
        int h = Math.max(MIN_HEIGHT, getContentPane().getHeight() > 0 ? getContentPane().getHeight() : getHeight());

        roomPanel.setBounds(0, 0, w, h);
        titleBanner.setBounds((w - 520) / 2, 14, 520, 54);
        stepBackButton.setBounds(w - 184, 18, 160, 44);

        // Aligns directly inside the CRT monitor screen in puzzle1_room.jpg
        int crtX = (int) Math.round(w * 0.278);
        int crtY = (int) Math.round(h * 0.360);
        int crtW = (int) Math.round(w * 0.228);
        int crtH = (int) Math.round(h * 0.304);
        crtOverlay.setBounds(crtX, crtY, crtW, crtH);

        // Aligns over the telegraph pad directly below the monitor
        int padX = (int) Math.round(w * 0.205);
        int padY = (int) Math.round(h * 0.788);
        int padW = (int) Math.round(w * 0.355);
        int padH = (int) Math.round(h * 0.088);
        keyboardPad.setBounds(padX, padY, padW, padH);

        // Aligns over the rolled parchment scroll on the right side of the desk
        int scrollX = (int) Math.round(w * 0.675);
        int scrollY = (int) Math.round(h * 0.680);
        int scrollW = (int) Math.round(w * 0.250);
        int scrollH = (int) Math.round(h * 0.210);
        scrollHotspot.setBounds(scrollX, scrollY, scrollW, scrollH);

        scrollModalBackdrop.setBounds(0, 0, w, h);
        int cardW = 620;
        int cardH = 490;
        scrollCard.setBounds((w - cardW) / 2, (h - cardH) / 2, cardW, cardH);
    }

    private void setScrollVisible(boolean visible) {
        scrollModalBackdrop.setVisible(visible);
        if (!visible) {
            keywordField.requestFocusInWindow();
        }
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
        signalDisplay.setText(formatSignalHtml());
    }

    private String formatSignalHtml() {
        String text = senderBuffer.isEmpty() ? " " : senderBuffer.toString();
        return "<html><div style='text-align:center;'>" + text + "</div></html>";
    }

    private void submitKeyword() {
        String attempt = keywordField.getText();
        if (isCorrectKeyword(attempt)) {
            feedbackLabel.setForeground(CRT_GREEN);
            feedbackLabel.setText("Keyword accepted! Unlocking...");
            onSolved.run();
            dispose();
        } else {
            feedbackLabel.setForeground(CRT_RED);
            feedbackLabel.setText("Incorrect! Try Again.");
        }
    }

    private JButton createKeyButton(String text, Runnable action) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, 80, 44);
        button.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
        button.addActionListener(event -> action.run());
        return button;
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
