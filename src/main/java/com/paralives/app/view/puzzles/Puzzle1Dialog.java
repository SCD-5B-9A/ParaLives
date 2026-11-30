package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.MorseCode;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.coop.TransmissionPuzzle;
import com.paralives.engine.input.PlayerId;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Puzzle 1: "The Silent Transmission", a co-op Morse code puzzle in the watchtower room.
 *
 * <p>King 2 (sender) sees the secret keyword and keys it with the Morse pad on the desk.
 * Every signal appears live on King 1's CRT (receiver), who decodes it with the scroll and
 * types the keyword. On a LAN game each laptop shows its king's half; in split-screen one
 * window shows both halves (King 2 reads the sealed order with a button).
 */
public class Puzzle1Dialog extends JDialog {
    public static final String SECRET_KEYWORD = TransmissionPuzzle.KEYWORD;

    private static final Path ROOM_BG_PATH = Path.of("resources", "Assets", "puzzles", "puzzle1_room.jpg");
    private static final int MIN_WIDTH = 1280;
    private static final int MIN_HEIGHT = 720;

    private static final Color CRT_GREEN = new Color(115, 245, 195);
    private static final Color CRT_CYAN = new Color(101, 215, 232);
    private static final Color CRT_GOLD = new Color(244, 198, 106);
    private static final Color CRT_RED = new Color(255, 130, 145);
    private static final Color CRT_FIELD_BG = new Color(8, 18, 30);

    private final TransmissionPuzzle puzzle;
    private final CoopViewRole role;
    private final BufferedImage roomBackground;
    private final CoopDialogSupport coop;
    private final javax.swing.JComponent commandBar;

    private final JLayeredPane layeredPane;
    private final JPanel roomPanel;
    private final JLabel titleBanner;
    private final JLabel roleLabel;
    private final JButton stepBackButton;

    private final JPanel crtOverlay;
    private final JLabel signalDisplay;
    private final JTextField keywordField;
    private final JButton checkButton;
    private final JLabel feedbackLabel;

    private final JPanel keyboardPad;
    private final List<JButton> padButtons = new ArrayList<>();
    private final JButton orderButton;
    private final JLabel orderLabel;
    private final JButton scrollHotspot;
    private final JPanel scrollModalBackdrop;
    private final JPanel scrollCard;

    /** Standalone window with both roles (kept for tools and older callers). */
    public Puzzle1Dialog(JFrame owner, Runnable onSolved) {
        this(owner, standalonePuzzle(onSolved), CoopViewRole.BOTH);
    }

    private static TransmissionPuzzle standalonePuzzle(Runnable onSolved) {
        TransmissionPuzzle puzzle = new TransmissionPuzzle(CoopPuzzles.TRANSMISSION, PuzzleChannel.splitScreen());
        puzzle.addSolvedListener(Objects.requireNonNull(onSolved, "onSolved"));
        return puzzle;
    }

    public Puzzle1Dialog(JFrame owner, TransmissionPuzzle puzzle, CoopViewRole role) {
        super(owner, "Puzzle 01 - The Silent Transmission", true);
        this.puzzle = Objects.requireNonNull(puzzle, "puzzle");
        this.role = Objects.requireNonNull(role, "role");
        this.roomBackground = AssetImageLoader.loadRaw(ROOM_BG_PATH);
        boolean receiver = role.shows(PlayerId.PLAYER_A);
        boolean sender = role.shows(PlayerId.PLAYER_B);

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

        roleLabel = KenneyUiTheme.createPlaqueLabel(switch (role) {
            case KING_1 -> "KING 1 - RECEIVER: DECODE THE SIGNAL";
            case KING_2 -> "KING 2 - SENDER: TRANSMIT THE KEYWORD";
            case BOTH -> "KING 2 SENDS ON THE PAD  -  KING 1 DECODES ON THE SCREEN";
        }, 0, 0, 620, 32, 13);
        roomPanel.add(roleLabel);

        stepBackButton = KenneyUiTheme.createPixelButton("Step Back", 0, 18, 160, 44);
        stepBackButton.addActionListener(event -> dispose());
        roomPanel.add(stepBackButton);

        // --- CRT monitor: the receiver's screen, or the sender's order ---
        crtOverlay = new JPanel(new BorderLayout(4, 4));
        crtOverlay.setOpaque(false);
        crtOverlay.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        JLabel crtHeader = new JLabel(receiver ? "INCOMING MORSE SIGNAL" : "SECRET ORDER: TRANSMIT",
                SwingConstants.CENTER);
        crtHeader.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
        crtHeader.setForeground(CRT_GOLD);
        crtOverlay.add(crtHeader, BorderLayout.NORTH);

        signalDisplay = new JLabel(" ", SwingConstants.CENTER);
        signalDisplay.setFont(KenneyUiTheme.font(Font.BOLD, 20f));
        signalDisplay.setForeground(CRT_CYAN);
        crtOverlay.add(signalDisplay, BorderLayout.CENTER);

        JPanel crtInputArea = new JPanel(new BorderLayout(6, 4));
        crtInputArea.setOpaque(false);

        keywordField = new JTextField();
        checkButton = KenneyUiTheme.createPixelButton("Check", 0, 0, 94, 36);
        if (receiver) {
            JLabel decodePrompt = new JLabel("DECODED KEYWORD:", SwingConstants.LEFT);
            decodePrompt.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
            decodePrompt.setForeground(CRT_GREEN);
            crtInputArea.add(decodePrompt, BorderLayout.NORTH);

            JPanel fieldRow = new JPanel(new BorderLayout(6, 0));
            fieldRow.setOpaque(false);
            keywordField.setBackground(CRT_FIELD_BG);
            keywordField.setForeground(CRT_GREEN);
            keywordField.setCaretColor(CRT_CYAN);
            keywordField.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
            keywordField.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(CRT_CYAN, 1),
                    BorderFactory.createEmptyBorder(4, 8, 4, 8)));
            keywordField.addActionListener(event -> submitKeyword());
            fieldRow.add(keywordField, BorderLayout.CENTER);

            checkButton.setPreferredSize(new Dimension(94, 36));
            checkButton.addActionListener(event -> submitKeyword());
            fieldRow.add(checkButton, BorderLayout.EAST);
            crtInputArea.add(fieldRow, BorderLayout.CENTER);
        }

        feedbackLabel = new JLabel(receiver ? "Decode the incoming signals." : "King 1 decodes what you send.",
                SwingConstants.CENTER);
        feedbackLabel.setFont(KenneyUiTheme.font(Font.PLAIN, 12f));
        feedbackLabel.setForeground(KenneyUiTheme.TEXT_CREAM);
        crtInputArea.add(feedbackLabel, BorderLayout.SOUTH);

        crtOverlay.add(crtInputArea, BorderLayout.SOUTH);
        roomPanel.add(crtOverlay);

        // --- Morse pad on the desk: the sender's transmitter ---
        keyboardPad = new JPanel(new GridLayout(1, 4, 6, 0));
        keyboardPad.setOpaque(false);
        keyboardPad.add(createKeyButton(". Dot", puzzle::sendDot));
        keyboardPad.add(createKeyButton("- Dash", puzzle::sendDash));
        keyboardPad.add(createKeyButton("/ Next", puzzle::sendLetterGap));
        keyboardPad.add(createKeyButton("Clear", puzzle::clearSignal));
        keyboardPad.setVisible(sender);
        roomPanel.add(keyboardPad);

        // --- Split-screen only: King 2 reads the sealed order on demand ---
        orderLabel = KenneyUiTheme.createPlaqueLabel("KING 2'S ORDER: " + SECRET_KEYWORD, 0, 0, 300, 34, 15);
        orderLabel.setVisible(false);
        roomPanel.add(orderLabel);
        orderButton = KenneyUiTheme.createPixelButton("King 2: Read Order", 0, 0, 220, 40);
        orderButton.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
        orderButton.addActionListener(event -> {
            orderLabel.setVisible(!orderLabel.isVisible());
            orderButton.setText(orderLabel.isVisible() ? "Hide Order" : "King 2: Read Order");
        });
        orderButton.setVisible(role == CoopViewRole.BOTH);
        roomPanel.add(orderButton);

        // --- Morse reference scroll (both kings have one) ---
        scrollHotspot = new JButton();
        scrollHotspot.setOpaque(false);
        scrollHotspot.setContentAreaFilled(false);
        scrollHotspot.setBorderPainted(false);
        scrollHotspot.setFocusPainted(false);
        scrollHotspot.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        scrollHotspot.setToolTipText("Click to unroll the Morse Code Key scroll");
        scrollHotspot.addActionListener(event -> setScrollVisible(true));
        roomPanel.add(scrollHotspot);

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

        coop = new CoopDialogSupport(this, layeredPane, puzzle, role,
                role == CoopViewRole.KING_1 ? "the transmitter" : "the receiver", this::refresh);
        // Undo (Ctrl+Z) takes back King 2's last signal; Restart Puzzle clears everything.
        commandBar = coop.createCommandBar();
        roomPanel.add(commandBar);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                layoutComponents();
            }
        });
        layoutComponents();
        refresh();
        keywordField.requestFocusInWindow();
    }

    private JPanel buildExpandedScrollCard() {
        JPanel card = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.ORNATE_CREAM);
        card.setOpaque(false);
        card.setLayout(new BorderLayout(12, 12));
        card.setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));

        JLabel header = KenneyUiTheme.createTitleBanner("Morse Code Key", 0, 0, 320, 48, 22);
        header.setPreferredSize(new Dimension(320, 48));
        card.add(header, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 3, 14, 8));
        grid.setOpaque(false);
        for (Map.Entry<Character, String> entry : MorseCode.alphabet().entrySet()) {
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
        roleLabel.setBounds((w - 620) / 2, 74, 620, 32);
        stepBackButton.setBounds(w - 184, 18, 160, 44);
        commandBar.setBounds(24, 20, 340, 44);

        // Aligns directly inside the CRT monitor screen in puzzle1_room.jpg
        crtOverlay.setBounds((int) Math.round(w * 0.278), (int) Math.round(h * 0.360),
                (int) Math.round(w * 0.228), (int) Math.round(h * 0.304));

        // Aligns over the telegraph pad directly below the monitor
        int padX = (int) Math.round(w * 0.205);
        int padY = (int) Math.round(h * 0.788);
        int padW = (int) Math.round(w * 0.355);
        int padH = (int) Math.round(h * 0.088);
        keyboardPad.setBounds(padX, padY, padW, padH);
        orderButton.setBounds(padX + (padW - 220) / 2, padY - 52, 220, 40);
        orderLabel.setBounds(padX + padW + 16, padY + (padH - 34) / 2, 300, 34);

        // Aligns over the rolled parchment scroll on the right side of the desk
        scrollHotspot.setBounds((int) Math.round(w * 0.675), (int) Math.round(h * 0.680),
                (int) Math.round(w * 0.250), (int) Math.round(h * 0.210));

        scrollModalBackdrop.setBounds(0, 0, w, h);
        scrollCard.setBounds((w - 620) / 2, (h - 490) / 2, 620, 490);
        coop.layout(w, h);
    }

    private void setScrollVisible(boolean visible) {
        scrollModalBackdrop.setVisible(visible);
        if (!visible) {
            keywordField.requestFocusInWindow();
        }
    }

    /** Redraws the CRT and enables controls from the shared puzzle state. */
    private void refresh() {
        boolean active = puzzle.bothPresent() && !puzzle.isSolved();
        String signal = puzzle.signal();
        if (role == CoopViewRole.KING_2) {
            signalDisplay.setText(html("<font color='#f4c66a'>" + spaced(SECRET_KEYWORD) + "</font><br>"
                    + "<font size='3'>Sent: " + (signal.isEmpty() ? "nothing yet" : signal) + "</font>"));
            feedbackLabel.setText(puzzle.wrongGuesses() == 0
                    ? "King 1 decodes what you send."
                    : "King 1 guessed wrong " + puzzle.wrongGuesses() + "x. Check your signal.");
        } else {
            signalDisplay.setText(html(signal.isEmpty() ? "Waiting for signal..." : signal));
        }
        keywordField.setEnabled(active);
        checkButton.setEnabled(active);
        for (JButton button : padButtons) {
            button.setEnabled(active);
        }
    }

    private static String spaced(String word) {
        return String.join(" ", word.split(""));
    }

    private static String html(String body) {
        return "<html><div style='text-align:center;'>" + body + "</div></html>";
    }

    public static String encodeToMorse(String word) {
        return MorseCode.encode(word);
    }

    public static boolean isCorrectKeyword(String attempt) {
        return TransmissionPuzzle.isCorrectKeyword(attempt);
    }

    private void submitKeyword() {
        int wrongBefore = puzzle.wrongGuesses();
        puzzle.guess(keywordField.getText());
        if (puzzle.isSolved()) {
            feedbackLabel.setForeground(CRT_GREEN);
            feedbackLabel.setText("Keyword accepted! Unlocking...");
        } else if (puzzle.wrongGuesses() > wrongBefore) {
            feedbackLabel.setForeground(CRT_RED);
            feedbackLabel.setText("Incorrect! Ask King 2 to resend.");
        }
    }

    private JButton createKeyButton(String text, Runnable action) {
        JButton button = KenneyUiTheme.createPixelButton(text, 0, 0, 80, 44);
        button.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
        button.addActionListener(event -> action.run());
        padButtons.add(button);
        return button;
    }
}
