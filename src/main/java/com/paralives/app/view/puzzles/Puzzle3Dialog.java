package com.paralives.app.view.puzzles;

import com.paralives.app.view.assets.KenneyUiTheme;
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
import java.awt.BorderLayout;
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
        DENIED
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
        runButton = new JButton("Run  (Ctrl+Enter)");
        statusLabel = label("Write a program, then press Run.", 14, Font.PLAIN, TEXT_MUTED);
        gateField = new JTextField(4);
        gateFeedback = label(" ", 14, Font.BOLD, TEXT_MUTED);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        gateFeedback.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));

        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(BG);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        root.add(createHeader(), BorderLayout.NORTH);
        root.add(createWorkArea(), BorderLayout.CENTER);
        root.add(createControls(), BorderLayout.SOUTH);
        setContentPane(root);

        installShortcuts(root);
    }

    /** Human-readable player name shown in the terminal header. */
    static String playerLabel(PlayerId playerId) {
        return playerId == PlayerId.PLAYER_B ? "Player 2" : "Player 1";
    }

    /** Checks a code typed into the gate without touching any UI. */
    static GateResult checkGate(CodebreakerEngine engine, PlayerId playerId, String input) {
        if (!CodebreakerEngine.isWellFormedCode(input)) {
            return GateResult.MALFORMED;
        }
        return engine.submitGateCode(playerId, input) ? GateResult.SOLVED : GateResult.DENIED;
    }

    private JComponent createHeader() {
        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setOpaque(false);

        JLabel title = label("03 - The Codebreaker", 26, Font.BOLD, GOLD);
        JLabel subtitle = label("Alien security terminal  -  " + playerLabel(playerId)
                + "  -  The gate wants a 3-digit code. Write a Java program that finds it.", 15, Font.PLAIN, TEXT_LIGHT);
        JLabel api = label("Available: SecuritySystem.check(int code) returns true only for the right code. "
                + "Programs are stopped after " + CodebreakerEngine.DEFAULT_TIMEOUT.toSeconds() + " seconds.",
                13, Font.PLAIN, TEXT_MUTED);
        subtitle.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        api.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        header.add(title);
        header.add(Box.createVerticalStrut(4));
        header.add(subtitle);
        header.add(Box.createVerticalStrut(2));
        header.add(api);
        return header;
    }

    private JComponent createWorkArea() {
        RTextScrollPane editorScroll = new RTextScrollPane(editor);
        editorScroll.setLineNumbersEnabled(true);
        editorScroll.setBorder(BorderFactory.createLineBorder(new Color(42, 59, 82)));

        JScrollPane consoleScroll = new JScrollPane(console);
        consoleScroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(42, 59, 82)), "Output",
                0, 0, KenneyUiTheme.font(Font.BOLD, 13f), TEXT_MUTED));
        consoleScroll.getViewport().setBackground(CONSOLE_BG);
        consoleScroll.setBackground(BG);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorScroll, consoleScroll);
        split.setResizeWeight(0.62);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setBackground(BG);
        return split;
    }

    private JComponent createControls() {
        JPanel controls = new JPanel(new BorderLayout(12, 0));
        controls.setBackground(PANEL_BG);
        controls.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        runButton.addActionListener(event -> runProgram());
        JButton resetButton = new JButton("Reset Code");
        resetButton.addActionListener(event -> {
            editor.setText(CodebreakerEngine.STARTER_TEMPLATE);
            editor.setCaretPosition(0);
            editor.removeAllLineHighlights();
        });
        left.add(runButton);
        left.add(resetButton);
        left.add(statusLabel);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        gateField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 20));
        gateField.setHorizontalAlignment(JTextField.CENTER);
        gateField.addActionListener(event -> submitGate());
        JButton unlockButton = new JButton("Unlock Gate");
        unlockButton.addActionListener(event -> submitGate());
        right.add(gateFeedback);
        right.add(label("Gate code:", 15, Font.BOLD, TEXT_LIGHT));
        right.add(gateField);
        right.add(unlockButton);

        controls.add(left, BorderLayout.CENTER);
        controls.add(right, BorderLayout.EAST);
        return controls;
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
        }
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(KenneyUiTheme.font(style, size));
        label.setForeground(color);
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }
}
