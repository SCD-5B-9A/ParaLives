package com.paralives.app.view.overlay;

import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.PixelFields;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Small modal pop-up in the game's pixel style, replacing Swing's grey JOptionPane.
 * Build it with a title, message lines, optional text fields and buttons; Enter presses the
 * first button and Escape cancels.
 */
public final class ThemedDialog {
    private static final int WIDTH = 560;
    private static final int PAD = 36;

    private final Window owner;
    private final String title;
    private final List<String> lines = new ArrayList<>();
    private final Map<String, JTextField> fields = new LinkedHashMap<>();
    private final List<String> buttons = new ArrayList<>();
    private String pressed;

    private ThemedDialog(Component parent, String title) {
        this.owner = parent instanceof Window window ? window : SwingUtilities.getWindowAncestor(parent);
        this.title = title;
    }

    public static ThemedDialog create(Component parent, String title) {
        return new ThemedDialog(parent, title);
    }

    public ThemedDialog line(String text) {
        lines.add(text);
        return this;
    }

    public ThemedDialog field(String label, String initialValue) {
        JTextField field = PixelFields.textField(label);
        field.setText(initialValue == null ? "" : initialValue);
        fields.put(label, field);
        return this;
    }

    public ThemedDialog buttons(String... labels) {
        buttons.addAll(List.of(labels));
        return this;
    }

    /** Shows the dialog and returns the pressed button's label, or empty if cancelled. */
    public Optional<String> show() {
        if (buttons.isEmpty()) {
            buttons.add("OK");
        }
        JDialog dialog = new JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);

        JPanel panel = KenneyUiTheme.createFramedPanel(KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS);
        panel.setLayout(null);
        panel.setBackground(KenneyUiTheme.SCREEN_BG);

        int y = 24;
        JLabel banner = KenneyUiTheme.createTitleBanner(title, 60, y, WIDTH - 120, 58, 26);
        panel.add(banner);
        y += 78;

        for (String text : lines) {
            Font messageFont = KenneyUiTheme.font(Font.PLAIN, 19f);
            FontMetrics metrics = panel.getFontMetrics(messageFont);
            List<String> wrappedLines = wrapText(text, metrics, WIDTH - 2 * PAD - 24);
            String html = wrappedLines.stream().map(ThemedDialog::escape)
                    .collect(java.util.stream.Collectors.joining("<br>"));
            JLabel label = new JLabel("<html><center>" + html + "</center></html>", SwingConstants.CENTER);
            label.setFont(messageFont);
            label.setForeground(KenneyUiTheme.TEXT_CREAM);
            int height = wrappedLines.size() * metrics.getHeight() + 8;
            label.setBounds(PAD, y, WIDTH - 2 * PAD, height);
            panel.add(label);
            y += height + 6;
        }

        for (Map.Entry<String, JTextField> entry : fields.entrySet()) {
            JLabel label = new JLabel(entry.getKey());
            label.setFont(KenneyUiTheme.font(Font.BOLD, 16f));
            label.setForeground(KenneyUiTheme.TEXT_GOLD);
            label.setBounds(PAD + 20, y + 6, WIDTH - 2 * PAD - 40, 24);
            panel.add(label);
            y += 32;
            entry.getValue().setBounds(PAD + 20, y, WIDTH - 2 * PAD - 40, 46);
            panel.add(entry.getValue());
            y += 56;
        }

        y += 14;
        int buttonWidth = Math.min(220, (WIDTH - 2 * PAD - (buttons.size() - 1) * 16) / buttons.size());
        int totalWidth = buttons.size() * buttonWidth + (buttons.size() - 1) * 16;
        int x = (WIDTH - totalWidth) / 2;
        JButton first = null;
        for (String text : buttons) {
            JButton button = KenneyUiTheme.createPixelButton(text, x, y, buttonWidth, 52);
            button.setFont(fittingButtonFont(button, text, buttonWidth));
            button.addActionListener(event -> {
                pressed = text;
                dialog.dispose();
            });
            panel.add(button);
            if (first == null) {
                first = button;
            }
            x += buttonWidth + 16;
        }
        y += 52 + 30;

        dialog.getRootPane().setDefaultButton(first);
        panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "cancel");
        panel.getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                pressed = null;
                dialog.dispose();
            }
        });

        dialog.setContentPane(panel);
        dialog.setSize(WIDTH, y);
        dialog.setBackground(new Color(0, 0, 0, 0));
        dialog.setLocationRelativeTo(owner);
        if (!fields.isEmpty()) {
            JTextField firstField = fields.values().iterator().next();
            SwingUtilities.invokeLater(() -> {
                firstField.requestFocusInWindow();
                firstField.selectAll();
            });
        }
        dialog.setVisible(true);
        return Optional.ofNullable(pressed);
    }

    static List<String> wrapText(String text, FontMetrics metrics, int maxWidth) {
        if (maxWidth <= 0) {
            throw new IllegalArgumentException("maxWidth must be positive");
        }
        List<String> wrapped = new ArrayList<>();
        String currentLine = "";
        for (String word : text.trim().split("\\s+")) {
            if (word.isEmpty()) {
                continue;
            }
            String candidate = currentLine.isEmpty() ? word : currentLine + " " + word;
            if (metrics.stringWidth(candidate) <= maxWidth) {
                currentLine = candidate;
                continue;
            }
            if (!currentLine.isEmpty()) {
                wrapped.add(currentLine);
                currentLine = "";
            }
            while (metrics.stringWidth(word) > maxWidth) {
                int splitAt = fittingPrefixLength(word, metrics, maxWidth);
                wrapped.add(word.substring(0, splitAt));
                word = word.substring(splitAt);
            }
            currentLine = word;
        }
        if (!currentLine.isEmpty()) {
            wrapped.add(currentLine);
        }
        return wrapped.isEmpty() ? List.of("") : wrapped;
    }

    static Font fittingButtonFont(JButton button, String text, int width) {
        Insets insets = button.getInsets();
        int textWidth = width - insets.left - insets.right - 4;
        for (int size = 17; size >= 10; size--) {
            Font font = KenneyUiTheme.font(Font.BOLD, size);
            if (button.getFontMetrics(font).stringWidth(text) <= textWidth) {
                return font;
            }
        }
        return KenneyUiTheme.font(Font.BOLD, 10f);
    }

    /** Text of a field after {@link #show()} returned. */
    public String value(String fieldLabel) {
        JTextField field = fields.get(fieldLabel);
        return field == null ? "" : field.getText().trim();
    }

    /** One-button message, e.g. an error. */
    public static void message(Component parent, String title, String... messageLines) {
        ThemedDialog dialog = create(parent, title);
        for (String line : messageLines) {
            dialog.line(line);
        }
        dialog.buttons("OK").show();
    }

    private static int fittingPrefixLength(String text, FontMetrics metrics, int maxWidth) {
        int length = 0;
        while (length < text.length()
                && metrics.stringWidth(text.substring(0, length + 1)) <= maxWidth) {
            length++;
        }
        return Math.max(1, length);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
