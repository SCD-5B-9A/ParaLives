package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;
import com.paralives.engine.codebreaker.CodeIssue;
import com.paralives.engine.codebreaker.CodebreakerEngine;
import com.paralives.engine.codebreaker.RunReport;
import com.paralives.engine.input.PlayerId;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.text.BadLocationException;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * Interactive modal for Puzzle 3: "The Codebreaker".
 *
 * <p>The player writes real Java in an alien security terminal. The program can call
 * {@code SecuritySystem.check(code)} to test candidate codes; once it finds the player's
 * 3-digit code, the player types it into the gate to pass. Compiling and running is done
 * by {@link CodebreakerEngine} in a separate JVM with a time limit.</p>
 */
public class Puzzle3Dialog extends JDialog {
    /** Outcome of typing a code into the gate. */
    public enum GateResult {
        SOLVED,
        MALFORMED,
        DENIED,
        /** A well-formed code the player's own program has not found yet (no hand guessing). */
        UNVERIFIED
    }

    /**
     * Codes each king's own program has cracked this game session, as "PLAYER_A:982". The gate
     * accepts only these, so players have to write a program instead of guessing by hand.
     */
    private static final java.util.Set<String> VERIFIED_CODES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Forgets cracked codes; called when a new game session starts. */
    public static void resetVerifiedCodes() {
        VERIFIED_CODES.clear();
    }

    static void markVerified(PlayerId playerId, String code) {
        if (code != null) {
            VERIFIED_CODES.add(playerId.name() + ":" + code.trim());
        }
    }

    static boolean isVerified(PlayerId playerId, String code) {
        return code != null && VERIFIED_CODES.contains(playerId.name() + ":" + code.trim());
    }

    private static final int MIN_WIDTH = 1100;
    private static final int MIN_HEIGHT = 700;
    private static final Color BG = new Color(13, 19, 31);
    private static final Color PANEL_BG = new Color(20, 30, 46);
    private static final Color CONSOLE_BG = new Color(7, 12, 20);
    private static final Color CONSOLE_TEXT = new Color(170, 240, 190);
    private static final Color TEXT_LIGHT = new Color(237, 243, 251);
    private static final Color TEXT_MUTED = new Color(168, 183, 202);
    private static final Color GREEN = new Color(139, 224, 176);
    private static final Color RED = new Color(255, 120, 130);
    private static final Color GOLD = new Color(244, 198, 106);
    private static final Color ERROR_LINE = new Color(160, 40, 50, 110);

    private final Runnable onSolved;
    private final PlayerId playerId;
    private final CodebreakerEngine engine;
    private final RSyntaxTextArea editor;
    private final JTextArea console;
    private final JButton runButton;
    private final JLabel statusLabel;
    private final JTextField gateField;
    private final JLabel gateFeedback;

    public Puzzle3Dialog(JFrame owner, Runnable onSolved) {
        this(owner, PlayerId.PLAYER_A, onSolved);
    }

    public Puzzle3Dialog(JFrame owner, PlayerId playerId, Runnable onSolved) {
        this(owner, playerId, new CodebreakerEngine(), onSolved);
    }

    Puzzle3Dialog(JFrame owner, PlayerId playerId, CodebreakerEngine engine, Runnable onSolved) {
        super(owner, "Puzzle 03 - The Codebreaker", true);
        this.onSolved = Objects.requireNonNull(onSolved, "onSolved");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.engine = Objects.requireNonNull(engine, "engine");

        setResizable(true);
        setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
        if (owner != null && owner.getWidth() >= MIN_WIDTH && owner.getHeight() >= MIN_HEIGHT) {
            setBounds(owner.getBounds());
        } else {
            setSize(MIN_WIDTH + 100, MIN_HEIGHT + 20);
            setLocationRelativeTo(owner);
        }
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        editor = createEditor();
        console = createConsole();
        runButton = KenneyUiTheme.createPixelButton("Run  (Ctrl+Enter)", 0, 0, 0, 0);
        statusLabel = label("Write a program, then press Run.", 17, Font.PLAIN, TEXT_LIGHT);
        gateField = PixelFields.textField("000");
        gateFeedback = label(" ", 17, Font.BOLD, TEXT_MUTED);

        JPanel root = new RoomPanel(roomBackground(playerId));
        root.setLayout(new BorderLayout(0, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 22, 18, 22));
        root.add(createHeader(), BorderLayout.NORTH);
        root.add(createWorkArea(), BorderLayout.CENTER);
        root.add(createControls(), BorderLayout.SOUTH);
        setContentPane(root);

        installShortcuts(root);
    }

    /** Human-readable player name shown in the terminal header. */
    static String playerLabel(PlayerId playerId) {
        return playerId == PlayerId.PLAYER_B ? "King 2" : "King 1";
    }

    /**
     * Checks a code typed into the gate without touching any UI. Only codes the player's own
     * program has cracked this session are accepted; anything else well-formed is UNVERIFIED.
     */
    static GateResult checkGate(CodebreakerEngine engine, PlayerId playerId, String input) {
        if (!CodebreakerEngine.isWellFormedCode(input)) {
            return GateResult.MALFORMED;
        }
        if (!isVerified(playerId, input)) {
            return GateResult.UNVERIFIED;
        }
        return engine.submitGateCode(playerId, input) ? GateResult.SOLVED : GateResult.DENIED;
    }

    private JComponent createHeader() {
        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);

        JLabel banner = KenneyUiTheme.createTitleBanner("03 - The Codebreaker", 0, 0, 0, 0, 26);
        banner.setPreferredSize(new Dimension(520, 60));
        JPanel bannerRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        bannerRow.setOpaque(false);
        bannerRow.add(banner);

        JButton stepBack = KenneyUiTheme.createPixelButton("Step Back", 0, 0, 0, 0);
        stepBack.setPreferredSize(new Dimension(150, 44));
        stepBack.addActionListener(event -> dispose());
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 8));
        backRow.setOpaque(false);
        backRow.add(stepBack);

        JPanel brief = new JPanel();
        brief.setLayout(new BoxLayout(brief, BoxLayout.Y_AXIS));
        brief.setOpaque(false);
        JLabel subtitle = label("Alien security terminal  -  " + playerLabel(playerId)
                + "  -  Write a Java program that finds the gate's 3-digit code", 19, Font.BOLD, GOLD);
        JLabel api = label("SecuritySystem.check(code) returns true only for the right code.  "
                + "Programs stop after " + CodebreakerEngine.DEFAULT_TIMEOUT.toSeconds() + " seconds.",
                16, Font.PLAIN, TEXT_LIGHT);
        subtitle.setAlignmentX(0.5f);
        api.setAlignmentX(0.5f);
        brief.add(Box.createVerticalStrut(8));
        brief.add(subtitle);
        brief.add(Box.createVerticalStrut(4));
        brief.add(api);

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        spacer.setPreferredSize(new Dimension(150, 44));
        header.add(spacer, BorderLayout.WEST);
        header.add(bannerRow, BorderLayout.CENTER);
        header.add(backRow, BorderLayout.EAST);
        header.add(brief, BorderLayout.SOUTH);
        return header;
    }

    private JComponent createWorkArea() {
        RTextScrollPane editorScroll = new RTextScrollPane(editor);
        editorScroll.setLineNumbersEnabled(true);
        editorScroll.setBorder(BorderFactory.createLineBorder(new Color(42, 59, 82)));

        JScrollPane consoleScroll = new JScrollPane(console);
        consoleScroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(42, 59, 82)), "Terminal output",
                0, 0, KenneyUiTheme.font(Font.BOLD, 15f), GOLD));
        consoleScroll.getViewport().setBackground(CONSOLE_BG);
        consoleScroll.setBackground(BG);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, framed(editorScroll), framed(consoleScroll));
        split.setResizeWeight(0.62);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setOpaque(false);
        split.setDividerSize(10);
        // Plain transparent gap instead of the look-and-feel's light divider bar.
        javax.swing.plaf.basic.BasicSplitPaneUI splitUi = new javax.swing.plaf.basic.BasicSplitPaneUI();
        split.setUI(splitUi);
        split.setBorder(null);
        splitUi.getDivider().setBorder(null);
        splitUi.getDivider().setBackground(new Color(0, 0, 0, 0));
        return split;
    }

    private JComponent createControls() {
        JPanel controls = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        controls.setLayout(new BorderLayout(12, 0));
        controls.setOpaque(false);
        controls.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        styleButton(runButton, 230);
        runButton.addActionListener(event -> runProgram());
        JButton resetButton = KenneyUiTheme.createPixelButton("Reset Code", 0, 0, 0, 0);
        styleButton(resetButton, 170);
        resetButton.addActionListener(event -> {
            editor.setText(CodebreakerEngine.STARTER_TEMPLATE);
            editor.setCaretPosition(0);
            editor.removeAllLineHighlights();
        });
        left.add(runButton);
        left.add(resetButton);
        left.add(statusLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);
        gateField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 24));
        gateField.setHorizontalAlignment(JTextField.CENTER);
        gateField.setPreferredSize(new Dimension(110, 50));
        gateField.addActionListener(event -> submitGate());
        JButton unlockButton = KenneyUiTheme.createPixelButton("Unlock Gate", 0, 0, 0, 0);
        styleButton(unlockButton, 180);
        unlockButton.addActionListener(event -> submitGate());
        right.add(gateFeedback);
        right.add(label("Gate code", 19, Font.BOLD, GOLD));
        right.add(gateField);
        right.add(unlockButton);

        controls.add(left, BorderLayout.CENTER);
        controls.add(right, BorderLayout.EAST);
        return controls;
    }

    private static void styleButton(JButton button, int width) {
        button.setPreferredSize(new Dimension(width, 50));
        button.setFont(KenneyUiTheme.font(Font.BOLD, 17f));
    }

    /** Wraps a component in a riveted Kenney frame. */
    private static JComponent framed(JComponent content) {
        JPanel frame = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        frame.setLayout(new BorderLayout());
        frame.setOpaque(false);
        frame.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        frame.add(content, BorderLayout.CENTER);
        return frame;
    }

    /** Each king works in their own realm's machine room. */
    static Path roomBackground(PlayerId playerId) {
        String realm = playerId == PlayerId.PLAYER_B ? "realm_2" : "realm_1";
        return Path.of("resources", "Assets", "background", realm, "6.jfif");
    }

    /** Paints the room art, darkened, with faint CRT scanlines. */
    private static final class RoomPanel extends JPanel {
        private final BufferedImage art;

        RoomPanel(Path artPath) {
            this.art = AssetImageLoader.loadRaw(artPath);
            setBackground(BG);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g2 = (Graphics2D) graphics.create();
            int w = getWidth();
            int h = getHeight();
            if (art != null) {
                double scale = Math.max(w / (double) art.getWidth(), h / (double) art.getHeight());
                int dw = (int) (art.getWidth() * scale);
                int dh = (int) (art.getHeight() * scale);
                g2.drawImage(art, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
            }
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
            g2.setColor(new Color(5, 8, 14));
            g2.fillRect(0, 0, w, h);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.12f));
            g2.setColor(Color.BLACK);
            for (int y = 0; y < h; y += 3) {
                g2.drawLine(0, y, w, y);
            }
            g2.dispose();
        }
    }

    private RSyntaxTextArea createEditor() {
        RSyntaxTextArea area = new RSyntaxTextArea(CodebreakerEngine.STARTER_TEMPLATE, 20, 80);
        area.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA);
        area.setCodeFoldingEnabled(true);
        area.setAntiAliasingEnabled(true);
        area.setTabSize(4);
        area.setTabsEmulated(true);
        try (InputStream themeXml = RSyntaxTextArea.class.getResourceAsStream(
                "/org/fife/ui/rsyntaxtextarea/themes/dark.xml")) {
            if (themeXml != null) {
                Theme.load(themeXml).apply(area);
            }
        } catch (IOException ignored) {
            // Fall back to the default light theme.
        }
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
        area.setCaretPosition(0);
        return area;
    }

    private static JTextArea createConsole() {
        JTextArea area = new JTextArea(8, 80);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(false);
        area.setBackground(CONSOLE_BG);
        area.setForeground(CONSOLE_TEXT);
        area.setCaretColor(CONSOLE_TEXT);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        area.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        area.setText("Security terminal ready. Press Run to compile and execute your program.\n");
        return area;
    }

    private void installShortcuts(JComponent root) {
        KeyStroke runKey = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK);
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(runKey, "run-program");
        editor.getInputMap().put(runKey, "run-program");
        AbstractAction runAction = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runProgram();
            }
        };
        root.getActionMap().put("run-program", runAction);
        editor.getActionMap().put("run-program", runAction);
    }

    private void runProgram() {
        if (!runButton.isEnabled()) {
            return;
        }
        String source = editor.getText();
        runButton.setEnabled(false);
        editor.removeAllLineHighlights();
        statusLabel.setForeground(GOLD);
        statusLabel.setText("Compiling and running...");
        console.setText("Compiling...\n");

        new SwingWorker<RunReport, Void>() {
            @Override
            protected RunReport doInBackground() {
                return engine.run(playerId, source);
            }

            @Override
            protected void done() {
                runButton.setEnabled(true);
                RunReport report;
                try {
                    report = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    statusLabel.setForeground(RED);
                    statusLabel.setText("Terminal error.");
                    console.setText("Terminal error: " + exception.getCause() + "\n");
                    return;
                }
                showReport(report);
            }
        }.execute();
    }

    private void showReport(RunReport report) {
        console.setText(report.consoleText());
        console.setCaretPosition(console.getDocument().getLength());
        for (CodeIssue issue : report.issues()) {
            highlightLine(issue.line());
        }
        boolean cracked = report.isCracked();
        report.crackedCode().ifPresent(code -> markVerified(playerId, code));
        statusLabel.setForeground(cracked ? GREEN : (report.stage() == RunReport.Stage.EXECUTED ? TEXT_LIGHT : RED));
        statusLabel.setText(report.message());
        if (cracked) {
            gateField.requestFocusInWindow();
        }
    }

    private void highlightLine(long line) {
        if (line <= 0 || line > editor.getLineCount()) {
            return;
        }
        try {
            editor.addLineHighlight((int) line - 1, ERROR_LINE);
        } catch (BadLocationException ignored) {
            // Line no longer exists; nothing to highlight.
        }
    }

    private void submitGate() {
        switch (checkGate(engine, playerId, gateField.getText())) {
            case SOLVED -> {
                onSolved.run();
                dispose();
            }
            case MALFORMED -> {
                gateFeedback.setForeground(GOLD);
                gateFeedback.setText("Enter exactly 3 digits.");
            }
            case DENIED -> {
                gateFeedback.setForeground(RED);
                gateFeedback.setText("ACCESS DENIED");
                gateField.selectAll();
            }
            case UNVERIFIED -> {
                gateFeedback.setForeground(GOLD);
                gateFeedback.setText("<html>Write a program that finds the code first:<br>"
                        + "the gate only accepts codes the terminal has verified.</html>");
                gateField.selectAll();
            }
        }
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(KenneyUiTheme.font(style, size));
        label.setForeground(color);
        return label;
    }
}
