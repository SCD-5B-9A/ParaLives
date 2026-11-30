package com.paralives.app.view.assets;

import javax.swing.BorderFactory;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.text.JTextComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

/**
 * Text inputs drawn to match the Kenney pixel theme: a dark inset well with cream text,
 * a gold caret and a gold outline while focused, plus optional placeholder text.
 */
public final class PixelFields {
    private static final Color WELL = new Color(14, 18, 28);
    private static final Color WELL_EDGE = new Color(70, 84, 108);
    private static final Color PLACEHOLDER = new Color(150, 160, 178);
    private static final String PLACEHOLDER_KEY = "pixel.placeholder";

    private PixelFields() {
    }

    public static JTextField textField(String placeholder) {
        JTextField field = new JTextField() {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintWell(this, graphics);
                super.paintComponent(graphics);
                paintPlaceholder(this, graphics, getText().isEmpty());
            }
        };
        return style(field, placeholder);
    }

    public static JPasswordField passwordField(String placeholder) {
        JPasswordField field = new JPasswordField() {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintWell(this, graphics);
                super.paintComponent(graphics);
                paintPlaceholder(this, graphics, getPassword().length == 0);
            }
        };
        field.setEchoChar('•');
        return style(field, placeholder);
    }

    private static <T extends JTextComponent> T style(T field, String placeholder) {
        field.putClientProperty(PLACEHOLDER_KEY, placeholder);
        field.setOpaque(false);
        field.setFont(KenneyUiTheme.font(Font.PLAIN, 21f));
        field.setForeground(KenneyUiTheme.TEXT_CREAM);
        field.setCaretColor(KenneyUiTheme.TEXT_GOLD);
        field.setSelectionColor(new Color(247, 211, 122, 110));
        field.setSelectedTextColor(Color.WHITE);
        field.setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                field.repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                field.repaint();
            }
        });
        return field;
    }

    private static void paintWell(JTextComponent field, Graphics graphics) {
        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = field.getWidth();
        int h = field.getHeight();
        g2.setColor(WELL);
        g2.fillRoundRect(0, 0, w, h, 10, 10);
        g2.setColor(new Color(0, 0, 0, 90)); // inner top shadow for an inset look
        g2.fillRoundRect(2, 2, w - 4, 5, 6, 6);
        g2.setStroke(new BasicStroke(field.isFocusOwner() ? 3f : 2f));
        g2.setColor(field.isFocusOwner() ? KenneyUiTheme.TEXT_GOLD : WELL_EDGE);
        g2.drawRoundRect(1, 1, w - 3, h - 3, 10, 10);
        g2.dispose();
    }

    private static void paintPlaceholder(JTextComponent field, Graphics graphics, boolean empty) {
        Object placeholder = field.getClientProperty(PLACEHOLDER_KEY);
        if (!empty || placeholder == null || field.isFocusOwner()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(field.getFont());
        g2.setColor(PLACEHOLDER);
        var insets = field.getInsets();
        var metrics = g2.getFontMetrics();
        int y = (field.getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
        g2.drawString(placeholder.toString(), insets.left, y);
        g2.dispose();
    }
}
