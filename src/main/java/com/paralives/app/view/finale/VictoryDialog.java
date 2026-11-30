package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.engine.finale.FinaleResult;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** The rescue: the princess is free, the two kings are whole again, and the run time. */
public class VictoryDialog extends JDialog {
    private static final int STAGE_W = 1280;
    private static final int STAGE_H = 720;
    private final BufferedImage backdrop = AssetImageLoader.loadRaw(
            Path.of("resources", "Assets", "background", "realm_1", "7.jfif"));
    private final long openedAtNanos = System.nanoTime();

    /**
     * @param onMainMenu runs after the dialog closes when the player chooses to return to the menu
     */
    public VictoryDialog(JFrame owner, FinaleResult result, Runnable onMainMenu) {
        super(owner, "Victory", true);
        setMinimumSize(new Dimension(STAGE_W, STAGE_H));
        if (owner != null && owner.getWidth() >= STAGE_W && owner.getHeight() >= STAGE_H) {
            setBounds(owner.getBounds());
        } else {
            setSize(STAGE_W, STAGE_H);
            setLocationRelativeTo(owner);
        }
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel background = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintScene((Graphics2D) graphics, getWidth(), getHeight());
            }
        };
        setContentPane(background);
        JPanel stage = new JPanel(null);
        stage.setOpaque(false);
        background.add(stage);

        stage.add(KenneyUiTheme.createTitleBanner("Victory!", 440, 40, 400, 72, 36));
        stage.add(centered("The commander has fallen and the princess is free.", 72, 22f, KenneyUiTheme.TEXT_CREAM, 128));
        stage.add(centered("The kings are whole again.", 168, 28f, KenneyUiTheme.TEXT_GOLD, 44));

        JLabel total = centered("Total run:  " + formatTime(result.totalRunMs()), 520, 24f, KenneyUiTheme.TEXT_CREAM, 36);
        stage.add(total);
        if (result.paradoxEngineMs() >= 0) {
            stage.add(centered("Paradox Engine:  " + formatTime(result.paradoxEngineMs()), 558, 19f,
                    new Color(190, 198, 212), 30));
        }

        JButton menu = KenneyUiTheme.createPixelButton("Return to Main Menu", 490, 612, 300, 56);
        menu.addActionListener(event -> {
            dispose();
            if (onMainMenu != null) {
                onMainMenu.run();
            }
        });
        stage.add(menu);
        getRootPane().setDefaultButton(menu);

        background.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                stage.setBounds(Math.max(0, (background.getWidth() - STAGE_W) / 2),
                        Math.max(0, (background.getHeight() - STAGE_H) / 2), STAGE_W, STAGE_H);
            }
        });
        stage.setBounds(0, 0, STAGE_W, STAGE_H);

        Timer animation = new Timer(1000 / 30, event -> background.repaint());
        animation.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent event) {
                animation.stop();
            }
        });
    }

    private static JLabel centered(String text, int y, float size, Color color, int height) {
        JLabel label = new JLabel("<html><center>" + text + "</center></html>", SwingConstants.CENTER);
        label.setFont(KenneyUiTheme.font(Font.BOLD, size));
        label.setForeground(color);
        label.setBounds(140, y, 1000, height);
        return label;
    }

    private void paintScene(Graphics2D g2, int width, int height) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(KenneyUiTheme.SCREEN_BG);
        g2.fillRect(0, 0, width, height);
        if (backdrop != null) {
            double scale = Math.max(width / (double) backdrop.getWidth(), height / (double) backdrop.getHeight());
            int w = (int) (backdrop.getWidth() * scale);
            int h = (int) (backdrop.getHeight() * scale);
            g2.drawImage(backdrop, (width - w) / 2, (height - h) / 2, w, h, null);
        }
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
        g2.setColor(new Color(6, 8, 16));
        g2.fillRect(0, 0, width, height);
        g2.setComposite(AlphaComposite.SrcOver);

        int ox = Math.max(0, (width - STAGE_W) / 2);
        int oy = Math.max(0, (height - STAGE_H) / 2);
        int ground = oy + 500;
        float pulse = (float) (0.5 + 0.5 * Math.sin((System.nanoTime() - openedAtNanos) / 4e8));
        int cx = ox + STAGE_W / 2;
        g2.setPaint(new RadialGradientPaint(new Point2D.Float(cx, ground - 90), 260 + 30 * pulse,
                new float[]{0f, 1f}, new Color[]{new Color(255, 230, 160, 120), new Color(255, 230, 160, 0)}));
        g2.fillOval(cx - 300, ground - 390, 600, 600);

        FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player1.jfif", true, 170), cx - 170, ground);
        FinaleArt.drawSprite(g2, FinaleArt.characterFrame("princess.jfif", true, 160), cx, ground);
        FinaleArt.drawSprite(g2, FinaleArt.characterFrame("player2.jfif", false, 170), cx + 170, ground);
    }

    /** 83_450 ms -> "1:23.4"; unknown times show as "--". */
    static String formatTime(long millis) {
        if (millis < 0) {
            return "--";
        }
        long tenths = millis / 100;
        long minutes = tenths / 600;
        long seconds = (tenths / 10) % 60;
        return minutes + ":" + String.format("%02d", seconds) + "." + (tenths % 10);
    }
}
