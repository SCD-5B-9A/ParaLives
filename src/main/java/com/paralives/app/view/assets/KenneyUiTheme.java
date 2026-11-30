package com.paralives.app.view.assets;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared Swing / Java2D theme backed by Kenney's "UI Pack - Pixel Adventure" tiles.
 * <p>
 * Draws pixel-crisp 9-slice panels/buttons and 3-slice ribbon banners using
 * nearest-neighbor scaling so corners and outlines remain sharp at any size.
 */
public final class KenneyUiTheme {
    public static final Color SCREEN_BG = new Color(24, 29, 41);
    public static final Color TEXT_CREAM = new Color(248, 241, 223);
    public static final Color TEXT_DARK = new Color(56, 38, 24);
    public static final Color TEXT_GOLD = new Color(247, 211, 122);
    public static final Color TEXT_SHADOW = new Color(18, 14, 12, 175);

    private static final Path LARGE_TILES_DIR = Path.of(
            "resources", "kenney_ui-pack-pixel-adventure", "Tiles", "Large tiles", "Thick outline");
    private static final Path KENNEY_FONT_PATH = Path.of(
            "resources", "kenney_ui-pack-pixel-adventure", "Kenney Future Narrow.ttf");
    private static final Font BASE_AWT_FONT = loadBaseAwtFont();

    // 32x32 Large tile indices from Tilesheets/Large tiles/Thick outline/tilemap.png
    private static final String TILE_CREAM_WOOD = "tile_0000.png";
    private static final String TILE_BROWN_WOOD = "tile_0001.png";
    private static final String TILE_LIGHT_SLATE = "tile_0002.png";
    private static final String TILE_DARK_SLATE = "tile_0003.png";
    private static final String TILE_ORNATE_BROWN = "tile_0004.png";
    private static final String TILE_ORNATE_CREAM = "tile_0006.png";
    private static final String TILE_SLATE_RIVETS = "tile_0015.png";
    private static final String TILE_DARK_SLATE_RIVETS = "tile_0016.png";

    // 3-slice curved red ribbon banner (row 3, cols 4-6)
    private static final String TILE_RIBBON_LEFT = "tile_0043.png";
    private static final String TILE_RIBBON_MID = "tile_0044.png";
    private static final String TILE_RIBBON_RIGHT = "tile_0045.png";

    // 3-slice flat slate-blue bar with coral/red trim (row 6, cols 4-6)
    private static final String TILE_BAR_LEFT = "tile_0082.png";
    private static final String TILE_BAR_MID = "tile_0083.png";
    private static final String TILE_BAR_RIGHT = "tile_0084.png";

    private static final int DEFAULT_TILE_BORDER = 7;
    private static final int PIXEL_SCALE = 2;

    private static final Map<String, BufferedImage> TILE_CACHE = new ConcurrentHashMap<>();

    public enum PanelStyle {
        DARK_SLATE(TILE_DARK_SLATE),
        LIGHT_SLATE(TILE_LIGHT_SLATE),
        SLATE_RIVETS(TILE_SLATE_RIVETS),
        DARK_SLATE_RIVETS(TILE_DARK_SLATE_RIVETS),
        BROWN_WOOD(TILE_BROWN_WOOD),
        CREAM_WOOD(TILE_CREAM_WOOD),
        ORNATE_BROWN(TILE_ORNATE_BROWN),
        ORNATE_CREAM(TILE_ORNATE_CREAM);

        private final String fileName;

        PanelStyle(String fileName) {
            this.fileName = fileName;
        }
    }

    private KenneyUiTheme() {
    }

    private static Font loadBaseAwtFont() {
        if (Files.isRegularFile(KENNEY_FONT_PATH)) {
            try (InputStream stream = Files.newInputStream(KENNEY_FONT_PATH)) {
                Font loaded = Font.createFont(Font.TRUETYPE_FONT, stream);
                GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(loaded);
                return loaded;
            } catch (FontFormatException | IOException ignored) {
                // Fall back to system sans-serif below.
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, 16);
    }

    private static final float FONT_SCALE = 0.84f;

    /**
     * Returns the Kenney Future Narrow font at the requested AWT style and size.
     */
    public static Font font(int style, float size) {
        return BASE_AWT_FONT.deriveFont(style, Math.max(10f, size * FONT_SCALE));
    }

    /**
     * Returns the Kenney Future Narrow font for JavaFX controls.
     */
    public static javafx.scene.text.Font fxFont(double size) {
        double scaledSize = Math.max(12.0, size * FONT_SCALE);
        if (Files.isRegularFile(KENNEY_FONT_PATH)) {
            try (InputStream stream = Files.newInputStream(KENNEY_FONT_PATH)) {
                javafx.scene.text.Font loaded = javafx.scene.text.Font.loadFont(stream, scaledSize);
                if (loaded != null) {
                    return loaded;
                }
            } catch (IOException ignored) {
                // Fall back below.
            }
        }
        return javafx.scene.text.Font.font("System", javafx.scene.text.FontWeight.BOLD, scaledSize);
    }

    public static BufferedImage loadTile(String fileName) {
        return TILE_CACHE.computeIfAbsent(fileName,
                name -> AssetImageLoader.loadRaw(LARGE_TILES_DIR.resolve(name)));
    }

    /**
     * Draws a 32x32 Kenney tile stretched cleanly via 9-slice scaling.
     */
    public static void drawNineSlice(Graphics2D g2, BufferedImage tile,
                                     int x, int y, int width, int height,
                                     int borderSrcPx, int scale) {
        if (tile == null || width <= 0 || height <= 0) {
            return;
        }
        int tw = tile.getWidth();
        int th = tile.getHeight();
        int bSrc = Math.min(borderSrcPx, Math.min(tw / 3, th / 3));
        int bDst = Math.min(bSrc * Math.max(1, scale), Math.min(width / 2, height / 2));

        Object prevInterp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int sx1 = bSrc;
        int sx2 = tw - bSrc;
        int sy1 = bSrc;
        int sy2 = th - bSrc;

        int dx1 = x + bDst;
        int dx2 = x + width - bDst;
        int dy1 = y + bDst;
        int dy2 = y + height - bDst;

        // Top row
        g2.drawImage(tile, x, y, dx1, dy1, 0, 0, sx1, sy1, null);
        g2.drawImage(tile, dx1, y, dx2, dy1, sx1, 0, sx2, sy1, null);
        g2.drawImage(tile, dx2, y, x + width, dy1, sx2, 0, tw, sy1, null);

        // Middle row
        g2.drawImage(tile, x, dy1, dx1, dy2, 0, sy1, sx1, sy2, null);
        g2.drawImage(tile, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, null);
        g2.drawImage(tile, dx2, dy1, x + width, dy2, sx2, sy1, tw, sy2, null);

        // Bottom row
        g2.drawImage(tile, x, dy2, dx1, y + height, 0, sy2, sx1, th, null);
        g2.drawImage(tile, dx1, dy2, dx2, y + height, sx1, sy2, sx2, th, null);
        g2.drawImage(tile, dx2, dy2, x + width, y + height, sx2, sy2, tw, th, null);

        if (prevInterp != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevInterp);
        }
    }

    /**
     * Draws a horizontal 3-slice banner (left cap, stretched middle, right cap).
     */
    public static void drawThreeSliceBanner(Graphics2D g2,
                                            BufferedImage left, BufferedImage mid, BufferedImage right,
                                            int x, int y, int width, int height) {
        if (left == null || mid == null || right == null || width <= 0 || height <= 0) {
            return;
        }
        Object prevInterp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        int capWidth = Math.min(width / 3, Math.max(height, left.getWidth()));
        int midStart = x + capWidth;
        int midEnd = x + width - capWidth;

        g2.drawImage(left, x, y, capWidth, height, null);
        if (midEnd > midStart) {
            g2.drawImage(mid, midStart, y, midEnd - midStart, height, null);
        }
        g2.drawImage(right, x + width - capWidth, y, capWidth, height, null);

        if (prevInterp != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevInterp);
        }
    }

    /**
     * Draws the in-game HUD label inside a Kenney dark-slate/ornate pixel-art banner.
     *
     * @return rendered width of the HUD banner
     */
    public static int drawHudBanner(Graphics2D g2, String label, int x, int y, int height) {
        Font font = font(Font.BOLD, 16f);
        g2.setFont(font);
        FontMetrics fm = g2.getFontMetrics();
        int padX = 22;
        int bannerWidth = fm.stringWidth(label) + padX * 2;

        BufferedImage bgTile = loadTile(TILE_DARK_SLATE_RIVETS);
        if (bgTile != null) {
            drawNineSlice(g2, bgTile, x, y, bannerWidth, height, DEFAULT_TILE_BORDER, PIXEL_SCALE);
        } else {
            g2.setColor(new Color(12, 16, 24, 195));
            g2.fillRoundRect(x, y, bannerWidth, height, 14, 14);
        }

        int textY = y + ((height - fm.getHeight()) / 2) + fm.getAscent();
        g2.setColor(TEXT_SHADOW);
        g2.drawString(label, x + padX + 1, textY + 1);
        g2.setColor(TEXT_CREAM);
        g2.drawString(label, x + padX, textY);
        return bannerWidth;
    }

    /** Paints a Kenney 9-slice panel of the given style (for custom-drawn HUDs and overlays). */
    public static void drawPanel(Graphics2D g2, PanelStyle style, int x, int y, int width, int height) {
        BufferedImage tile = loadTile(style.fileName);
        if (tile != null) {
            drawNineSlice(g2, tile, x, y, width, height, DEFAULT_TILE_BORDER, PIXEL_SCALE);
        } else {
            g2.setColor(new Color(16, 20, 30, 235));
            g2.fillRoundRect(x, y, width, height, 18, 18);
        }
    }

    /**
     * Creates a pixel-art styled JButton using Kenney 9-slice wood/ornate tiles.
     */
    public static JButton createPixelButton(String text, int x, int y, int width, int height) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

                boolean pressed = getModel().isPressed() && getModel().isArmed();
                boolean hover = getModel().isRollover();

                String tileName = pressed ? TILE_BROWN_WOOD
                        : (hover ? TILE_ORNATE_CREAM : TILE_CREAM_WOOD);
                BufferedImage tile = loadTile(tileName);
                int yOffset = pressed ? 2 : 0;

                if (tile != null) {
                    drawNineSlice(g2, tile, 0, yOffset, getWidth(), getHeight() - 2,
                            DEFAULT_TILE_BORDER, PIXEL_SCALE);
                } else {
                    g2.setColor(pressed ? new Color(138, 92, 52) : new Color(235, 220, 185));
                    g2.fillRoundRect(0, yOffset, getWidth(), getHeight() - 2, 10, 10);
                }

                setForeground(pressed ? TEXT_CREAM : TEXT_DARK);
                g2.translate(0, yOffset);
                super.paintComponent(g2);
                g2.dispose();
            }
        };
        button.setBounds(x, y, width, height);
        button.setFont(font(Font.BOLD, 17f));
        button.setForeground(TEXT_DARK);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(event -> com.paralives.engine.sound.SoundManager.getInstance()
                .playSFX(com.paralives.engine.sound.SoundPaths.UI_BUTTON_CLICK));
        return button;
    }

    /**
     * Creates a centered screen title rendered on a Kenney 3-slice red ribbon banner.
     */
    public static JLabel createTitleBanner(String text, int x, int y, int width, int height, int fontSize) {
        JLabel title = new JLabel(text, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                BufferedImage left = loadTile(TILE_RIBBON_LEFT);
                BufferedImage mid = loadTile(TILE_RIBBON_MID);
                BufferedImage right = loadTile(TILE_RIBBON_RIGHT);
                if (left != null && mid != null && right != null) {
                    drawThreeSliceBanner(g2, left, mid, right, 0, 0, getWidth(), getHeight());
                } else {
                    BufferedImage fallback = loadTile(TILE_ORNATE_BROWN);
                    drawNineSlice(g2, fallback, 0, 0, getWidth(), getHeight(), DEFAULT_TILE_BORDER, PIXEL_SCALE);
                }
                g2.dispose();
                Graphics2D textGraphics = (Graphics2D) graphics.create();
                textGraphics.translate(0, 3);
                super.paintComponent(textGraphics);
                textGraphics.dispose();
            }
        };
        title.setBounds(x, y, width, height);
        title.setFont(font(Font.BOLD, fontSize));
        title.setForeground(TEXT_CREAM);
        title.setOpaque(false);
        return title;
    }

    /**
     * Creates a framed plaque JLabel using the Kenney slate-blue 3-slice bar.
     */
    public static JLabel createPlaqueLabel(String text, int x, int y, int width, int height, int fontSize) {
        JLabel label = new JLabel(text, SwingConstants.CENTER) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                BufferedImage left = loadTile(TILE_BAR_LEFT);
                BufferedImage mid = loadTile(TILE_BAR_MID);
                BufferedImage right = loadTile(TILE_BAR_RIGHT);
                if (left != null && mid != null && right != null) {
                    drawThreeSliceBanner(g2, left, mid, right, 0, 0, getWidth(), getHeight());
                }
                g2.dispose();
                super.paintComponent(graphics);
            }
        };
        label.setBounds(x, y, width, height);
        label.setFont(font(Font.BOLD, fontSize));
        label.setForeground(TEXT_CREAM);
        label.setOpaque(false);
        return label;
    }

    /**
     * Creates a JPanel whose background is painted with a Kenney 9-slice tile.
     */
    public static JPanel createFramedPanel(PanelStyle style) {
        return new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                BufferedImage tile = loadTile(style.fileName);
                if (tile != null) {
                    drawNineSlice(g2, tile, 0, 0, getWidth(), getHeight(),
                            DEFAULT_TILE_BORDER, PIXEL_SCALE);
                }
                g2.dispose();
            }
        };
    }

    /**
     * Applies readable light-cream styling to a standard JLabel on dark screens.
     */
    public static JLabel styleFormLabel(JLabel label, int fontSize, boolean bold) {
        label.setFont(font(bold ? Font.BOLD : Font.PLAIN, fontSize));
        label.setForeground(TEXT_CREAM);
        return label;
    }
}

