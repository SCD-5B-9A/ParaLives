package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.engine.coop.CoopPuzzles;
import com.paralives.engine.coop.DividedCombinationPuzzle;
import com.paralives.engine.coop.DividedCombinationPuzzle.Clue;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.input.PlayerId;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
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
import java.util.Objects;

/**
 * Puzzle 2: "The Divided Combination", a co-op 3-digit deduction in the vault/archive room.
 *
 * <p>The clues are split across the dimensions: King 1 reads the archive dossiers on the desk,
 * King 2 reads the vault's system logs and is the only one with the combination dials.
 * Neither half is enough on its own, so the kings must share what they read. On a LAN game
 * each laptop shows its king's half; in split-screen one window shows the whole room.
 */
public class Puzzle2Dialog extends JDialog {
    public static final String SECRET_CODE = DividedCombinationPuzzle.SECRET_CODE;

    private static final Path ROOM_BG_PATH = Path.of("resources", "Assets", "puzzles", "puzzle2_room.jpg");
    private static final int MIN_WIDTH  = 1280;
    private static final int MIN_HEIGHT = 720;

    private static final Color VAULT_GREEN  = new Color(139, 224, 176);
    private static final Color VAULT_RED    = new Color(255, 72, 88);
    private static final Color VAULT_AMBER  = new Color(255, 180, 60);
    private static final Color PANEL_BG     = new Color(16, 24, 38, 215);
    private static final Color DIAL_BG      = new Color(30, 20, 10, 230);

    private static final List<Clue> ARCHIVE_CLUES = DividedCombinationPuzzle.ARCHIVE_CLUES;
    private static final List<Clue> VAULT_ATTEMPT_LOGS = DividedCombinationPuzzle.VAULT_CLUES;

    private final DividedCombinationPuzzle puzzle;
    private final CoopViewRole role;
    private final CoopDialogSupport coop;
    private final javax.swing.JComponent commandBar;
    private final JLabel roleLabel;
    private final JPanel vaultFeedOverlay;
    private final JLabel vaultFeedLabel;
    private final List<JButton> vaultButtons = new ArrayList<>();
    private int shownFailedAttempts;
    private final BufferedImage roomBackground;
    private final JLabel[] digitLabels = new JLabel[3];

    private final JLayeredPane layeredPane;
    private final JPanel roomPanel;
    private final JLabel titleBanner;
    private final JButton stepBackButton;

    // Archive panel (left — over the desk)
    private final JPanel archiveOverlay;
    // Dossier expand modal
    private final JPanel dossierBackdrop;
    private final JPanel dossierCard;
    private final JButton archiveHotspot;

    // Vault door panel (right — over the combination lock)
    private final JPanel vaultOverlay;
    private final JLabel feedbackLabel;

    /** Standalone window with both roles (kept for tools and older callers). */
    public Puzzle2Dialog(JFrame owner, Runnable onSolved) {
        this(owner, standalonePuzzle(onSolved), CoopViewRole.BOTH);
    }

    private static DividedCombinationPuzzle standalonePuzzle(Runnable onSolved) {
        DividedCombinationPuzzle puzzle =
                new DividedCombinationPuzzle(CoopPuzzles.COMBINATION, PuzzleChannel.splitScreen());
        puzzle.addSolvedListener(Objects.requireNonNull(onSolved, "onSolved"));
        return puzzle;
    }

    public Puzzle2Dialog(JFrame owner, DividedCombinationPuzzle puzzle, CoopViewRole role) {
        super(owner, "Puzzle 02 - The Divided Combination", true);
        this.puzzle = Objects.requireNonNull(puzzle, "puzzle");
        this.role = Objects.requireNonNull(role, "role");
        this.shownFailedAttempts = puzzle.failedAttempts();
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

        // --- Background room ---
        roomPanel = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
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

        // Header
        titleBanner = KenneyUiTheme.createTitleBanner(
                "02 - The Divided Combination", 0, 14, 540, 56, 20);
        roomPanel.add(titleBanner);

        stepBackButton = KenneyUiTheme.createPixelButton("Step Back", 0, 18, 160, 44);
        stepBackButton.addActionListener(e -> dispose());
        roomPanel.add(stepBackButton);

        roleLabel = KenneyUiTheme.createPlaqueLabel(switch (role) {
            case KING_1 -> "KING 1 - ARCHIVE: SHARE YOUR DOSSIER CLUES WITH KING 2";
            case KING_2 -> "KING 2 - VAULT: COMBINE YOUR LOGS WITH KING 1'S CLUES";
            case BOTH -> "KING 1 READS THE ARCHIVE  -  KING 2 WORKS THE VAULT";
        }, 0, 0, 640, 32, 13);
        roomPanel.add(roleLabel);

        // --- Archive hotspot over left desk ---

        archiveHotspot = new JButton();
        archiveHotspot.setOpaque(false);
        archiveHotspot.setContentAreaFilled(false);
        archiveHotspot.setBorderPainted(false);
        archiveHotspot.setFocusPainted(false);
        archiveHotspot.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        archiveHotspot.setToolTipText("Click to read the archive dossiers (King 1 clues)");
        archiveHotspot.addActionListener(e -> setDossierVisible(true));
        archiveHotspot.setVisible(role.shows(PlayerId.PLAYER_A));
        roomPanel.add(archiveHotspot);

        // --- Vault door overlay (right side — combination dials + King 2 clues + submit) ---
        vaultOverlay = buildVaultOverlay();
        vaultOverlay.setVisible(role.shows(PlayerId.PLAYER_B));
        roomPanel.add(vaultOverlay);

        // King 1 has no keypad: show what King 2 is trying on the other side instead.
        vaultFeedOverlay = new JPanel(new BorderLayout(6, 6));
        vaultFeedOverlay.setOpaque(false);
        vaultFeedLabel = buildClueLabel("");
        vaultFeedLabel.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
        vaultFeedOverlay.add(vaultFeedLabel, BorderLayout.CENTER);
        vaultFeedOverlay.setVisible(role == CoopViewRole.KING_1);
        roomPanel.add(vaultFeedOverlay);

        // We hold feedbackLabel here but it's already inside vaultOverlay; grab ref after build
        feedbackLabel = findFeedbackLabel(vaultOverlay);

        // --- Dossier expand modal ---
        dossierBackdrop = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(new Color(10, 12, 20, 185));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        dossierBackdrop.setOpaque(false);
        dossierBackdrop.setVisible(false);

        dossierCard = buildDossierCard();
        dossierBackdrop.add(dossierCard);
        layeredPane.add(dossierBackdrop, JLayeredPane.MODAL_LAYER);

        // Dummy field — archive overlay panel (right side of left desk, control clues only)
        archiveOverlay = new JPanel(null);  // placeholder; kept for symmetry
        archiveOverlay.setOpaque(false);

        coop = new CoopDialogSupport(this, layeredPane, puzzle, role,
                role == CoopViewRole.KING_1 ? "the vault" : "the archive", this::refresh);
        // Undo (Ctrl+Z) reverts King 2's last dial turn; Restart Puzzle zeroes the dials.
        commandBar = coop.createCommandBar();
        roomPanel.add(commandBar);
        if (role == CoopViewRole.KING_1) {
            setDossierVisible(true); // reading the archive is King 1's whole job: open it right away
        }

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                layoutComponents();
            }
        });
        layoutComponents();
        refresh();
    }

    // -------------------------------------------------------------------------
    // Panel builders
    // -------------------------------------------------------------------------

    private JPanel buildVaultOverlay() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        // King 2 clues at top
        JPanel clueSection = new JPanel(new BorderLayout(4, 4));
        clueSection.setOpaque(false);

        JPanel logHeading = new JPanel(new GridLayout(1, 1));
        logHeading.setOpaque(false);

        JLabel clueHeader = new JLabel("KING 2'S SYSTEM LOGS", SwingConstants.CENTER);
        clueHeader.setFont(new Font(Font.MONOSPACED, Font.BOLD, 18));
        clueHeader.setForeground(VAULT_GREEN);
        logHeading.add(clueHeader);
        logHeading.setPreferredSize(new Dimension(440, 42));
        clueSection.add(logHeading, BorderLayout.NORTH);

        JPanel clueList = new JPanel(new GridLayout(VAULT_ATTEMPT_LOGS.size(), 1, 0, 4));
        clueList.setOpaque(false);
        for (int i = 0; i < VAULT_ATTEMPT_LOGS.size(); i++) {
            clueList.add(buildSystemLogLabel(VAULT_ATTEMPT_LOGS.get(i), i + 1));
        }
        clueSection.add(clueList, BorderLayout.CENTER);
        panel.add(clueSection, BorderLayout.NORTH);

        // Dial combo lock
        JPanel dialSection = new JPanel();
        dialSection.setOpaque(false);
        dialSection.setLayout(new BoxLayout(dialSection, BoxLayout.Y_AXIS));
        dialSection.setBorder(BorderFactory.createEmptyBorder(22, 0, 0, 0));

        JPanel dialsRow = new JPanel(new GridLayout(1, 3, 12, 0));
        dialsRow.setOpaque(false);
        for (int i = 0; i < 3; i++) {
            dialsRow.add(createDigitDial(i));
        }
        dialsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 112));
        dialSection.add(dialsRow);

        JPanel submitRow = new JPanel(new BorderLayout(6, 4));
        submitRow.setOpaque(false);
        submitRow.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

        JButton submitBtn = KenneyUiTheme.createPixelButton("Unlock Vault", 0, 0, 190, 48);
        submitBtn.setPreferredSize(new Dimension(190, 48));
        submitBtn.addActionListener(e -> submitCombination());
        vaultButtons.add(submitBtn);
        submitRow.add(submitBtn, BorderLayout.CENTER);

        JLabel fb = new JLabel("Use both kings' clues. Digits never repeat.", SwingConstants.CENTER);
        fb.setFont(KenneyUiTheme.font(Font.BOLD, 14f));
        fb.setForeground(KenneyUiTheme.TEXT_CREAM);
        fb.setBackground(new Color(8, 20, 25));
        fb.setOpaque(true);
        fb.setName("feedback");
        submitRow.add(fb, BorderLayout.SOUTH);
        submitRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));
        dialSection.add(submitRow);

        panel.add(dialSection, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildDossierCard() {
        JPanel card = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.ORNATE_CREAM);
        card.setOpaque(false);
        card.setLayout(new BorderLayout(12, 12));
        card.setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));

        JLabel header = KenneyUiTheme.createTitleBanner(
                "King 1's Archive Dossiers", 0, 0, 380, 48, 20);
        header.setPreferredSize(new Dimension(380, 48));
        card.add(header, BorderLayout.NORTH);

        JPanel list = new JPanel(new GridLayout(ARCHIVE_CLUES.size(), 1, 0, 10));
        list.setOpaque(false);
        for (Clue clue : ARCHIVE_CLUES) {
            list.add(buildClueLabel(clue.description()));
        }
        card.add(list, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        JButton close = KenneyUiTheme.createPixelButton("Close Dossier", 0, 0, 200, 44);
        close.setPreferredSize(new Dimension(200, 44));
        close.addActionListener(e -> setDossierVisible(false));
        bottom.add(close);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private JPanel createDigitDial(int index) {
        JPanel dial = new JPanel(new BorderLayout(2, 2)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(DIAL_BG);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(VAULT_AMBER.darker());
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        dial.setOpaque(false);
        dial.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        JButton up = KenneyUiTheme.createPixelButton("▲", 0, 0, 52, 26);
        up.setPreferredSize(new Dimension(52, 26));
        up.addActionListener(e -> adjustDigit(index, 1));
        vaultButtons.add(up);

        JButton down = KenneyUiTheme.createPixelButton("▼", 0, 0, 52, 26);
        down.setPreferredSize(new Dimension(52, 26));
        down.addActionListener(e -> adjustDigit(index, -1));
        vaultButtons.add(down);

        JLabel val = new JLabel("0", SwingConstants.CENTER);
        val.setFont(KenneyUiTheme.font(Font.BOLD, 30f));
        val.setForeground(VAULT_AMBER);
        val.setOpaque(false);
        digitLabels[index] = val;

        dial.add(up,   BorderLayout.NORTH);
        dial.add(val,  BorderLayout.CENTER);
        dial.add(down, BorderLayout.SOUTH);
        return dial;
    }

    private static JLabel buildClueLabel(String text) {
        JLabel label = new JLabel("<html><div style='padding:4px 8px;'>" + text + "</div></html>",
                SwingConstants.LEFT) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(PANEL_BG);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.setColor(new Color(60, 85, 115));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        label.setOpaque(false);
        label.setFont(KenneyUiTheme.font(Font.BOLD, 12f));
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        return label;
    }

    private static JLabel buildSystemLogLabel(Clue clue, int entryNumber) {
        String text = "<html><div style='padding:3px 8px; font-family:monospace;'>"
                + "<font color='#8be0b0'><b>LOG 0" + entryNumber + " &gt; ATTEMPT "
                + clue.guess() + " — DENIED</b></font><br>"
                + "<font color='#e8e3d1'>" + clue.description() + "</font></div></html>";
        JLabel label = new JLabel(text, SwingConstants.LEFT) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(new Color(8, 20, 25, 238));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(55, 119, 89));
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        label.setOpaque(false);
        label.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        label.setForeground(KenneyUiTheme.TEXT_CREAM);
        return label;
    }

    // -------------------------------------------------------------------------
    // Layout
    // -------------------------------------------------------------------------

    private void layoutComponents() {
        int w = Math.max(MIN_WIDTH,  getContentPane().getWidth()  > 0 ? getContentPane().getWidth()  : getWidth());
        int h = Math.max(MIN_HEIGHT, getContentPane().getHeight() > 0 ? getContentPane().getHeight() : getHeight());

        roomPanel.setBounds(0, 0, w, h);
        titleBanner.setBounds((w - 540) / 2, 14, 540, 54);
        roleLabel.setBounds((w - 640) / 2, 74, 640, 32);
        stepBackButton.setBounds(w - 184, 18, 160, 44);
        commandBar.setBounds(24, 20, 340, 44);

        // Keep the dossier interaction and hint on the illustrated desk.
        int archX = (int) Math.round(w * 0.080);
        int archY = (int) Math.round(h * 0.650);
        int archW = (int) Math.round(w * 0.300);
        int archH = (int) Math.round(h * 0.120);
        archiveHotspot.setBounds(archX, archY, archW, archH);

        // Align the access log and combination controls with the inset vault console.
        int vaultX = (int) Math.round(w * 0.550);
        int vaultY = (int) Math.round(h * 0.205);
        int vaultW = (int) Math.round(w * 0.360);
        int vaultH = (int) Math.round(h * 0.560);
        vaultOverlay.setBounds(vaultX, vaultY, vaultW, vaultH);
        vaultFeedOverlay.setBounds(vaultX, vaultY + vaultH / 3, vaultW, vaultH / 3);

        // Dossier modal
        dossierBackdrop.setBounds(0, 0, w, h);
        int cardW = 620;
        int cardH = 400;
        dossierCard.setBounds((w - cardW) / 2, (h - cardH) / 2, cardW, cardH);
        coop.layout(w, h);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void setDossierVisible(boolean visible) {
        dossierBackdrop.setVisible(visible);
    }

    /** Each dial turn is an undoable command in the shared model (King 1 sees it live). */
    private void adjustDigit(int index, int delta) {
        puzzle.turnDial(index, delta);
    }

    private void submitCombination() {
        puzzle.submitDials();
    }

    /** Updates feedback and enables controls from the shared puzzle state. */
    private void refresh() {
        boolean active = puzzle.bothPresent() && !puzzle.isSolved();
        for (JButton button : vaultButtons) {
            button.setEnabled(active);
        }
        for (int i = 0; i < digitLabels.length; i++) {
            if (digitLabels[i] != null) {
                digitLabels[i].setText(Integer.toString(puzzle.dial(i)));
            }
        }
        if (puzzle.isSolved()) {
            setFeedback("Vault unlocked! Checkpoint cleared.", VAULT_GREEN);
        } else if (puzzle.failedAttempts() > shownFailedAttempts) {
            setFeedback("Incorrect attempt (" + puzzle.lastAttempt() + ").", VAULT_RED);
        }
        shownFailedAttempts = puzzle.failedAttempts();
        vaultFeedLabel.setText("<html><div style='padding:8px 12px;'><b>KING 2'S VAULT</b><br>"
                + "Dials now: " + spaced(puzzle.dialCode()) + "<br>"
                + (puzzle.failedAttempts() == 0
                ? "King 2 hasn't tried a code yet. Read them your dossier clues."
                : "King 2 tried " + puzzle.lastAttempt() + ": DENIED (" + puzzle.failedAttempts()
                + " failed so far).")
                + "</div></html>");
    }

    private static String spaced(String code) {
        return String.join(" ", code.split(""));
    }

    private void setFeedback(String text, Color color) {
        JLabel fb = findFeedbackLabel(vaultOverlay);
        if (fb != null) {
            fb.setForeground(color);
            fb.setText(text);
        }
    }

    private static JLabel findFeedbackLabel(java.awt.Container container) {
        for (java.awt.Component c : container.getComponents()) {
            if (c instanceof JLabel lbl && "feedback".equals(lbl.getName())) {
                return lbl;
            }
            if (c instanceof java.awt.Container sub) {
                JLabel found = findFeedbackLabel(sub);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Static helpers / public API
    // -------------------------------------------------------------------------

    public static boolean isCorrectCombination(String attempt) {
        return DividedCombinationPuzzle.isCorrectCombination(attempt);
    }

    /** All codes consistent with both kings' clues combined (exactly one: the secret). */
    public static List<String> findAllMatchingCodes() {
        return DividedCombinationPuzzle.combinedSolutions();
    }
}
