package com.paralives.app.view.assets;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/**
 * The menus' animated "two worlds" backdrop: Realm 1 on the left, Realm 2 on the right,
 * divided by a glowing diagonal rift. Both halves drift slowly in opposite directions.
 *
 * <p>Images are loaded and scaled once and shared by every screen.
 */
public final class MenuBackdrop {
    private static final Path REALM_1_SCENE = Path.of("resources", "Assets", "background", "realm_1", "1.jfif");
    private static final Path REALM_2_SCENE = Path.of("resources", "Assets", "background", "realm_2", "1.jfif");
    private static final int SCALED_HEIGHT = 820; // a bit taller than the window, so drift never shows edges
    private static final Color RIFT_CYAN = new Color(101, 215, 232);
    private static final Color RIFT_VIOLET = new Color(185, 160, 255);

    private static BufferedImage realmOne;
    private static BufferedImage realmTwo;
    private static boolean loaded;

    private MenuBackdrop() {
    }

    private static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        realmOne = scaleToHeight(AssetImageLoader.loadRaw(REALM_1_SCENE));
        realmTwo = scaleToHeight(AssetImageLoader.loadRaw(REALM_2_SCENE));
    }

    private static BufferedImage scaleToHeight(BufferedImage raw) {
        if (raw == null) {
            return null;
        }
        int width = (int) Math.round(raw.getWidth() * (SCALED_HEIGHT / (double) raw.getHeight()));
        return AssetImageLoader.scale(raw, width, SCALED_HEIGHT);
    }

    /**
     * Paints the backdrop.
     *
     * @param timeSeconds animation clock; pass a steadily increasing value for drift and glow
     * @param dim         0 = full brightness, 1 = black; menus with forms use about 0.45
     */
    public static void paint(Graphics2D g2, int width, int height, double timeSeconds, float dim) {
        ensureLoaded();
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(KenneyUiTheme.SCREEN_BG);
        g.fillRect(0, 0, width, height);

        double drift = Math.sin(timeSeconds * 0.12) * 40.0;
        int topSplit = (int) (width * 0.56);
        int bottomSplit = (int) (width * 0.44);
        Polygon leftSide = new Polygon(new int[]{0, topSplit, bottomSplit, 0}, new int[]{0, 0, height, height}, 4);
        Polygon rightSide = new Polygon(new int[]{topSplit, width, width, bottomSplit},
                new int[]{0, 0, height, height}, 4);

        drawCover(g, realmOne, width, height, drift, leftSide);
        drawCover(g, realmTwo, width, height, -drift, rightSide);

        // Darken for readability, heavier at the edges (vignette).
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, dim))));
        g.setColor(new Color(8, 10, 18));
        g.fillRect(0, 0, width, height);
        g.setComposite(AlphaComposite.SrcOver);
        float radius = Math.max(width, height) * 0.75f;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(width / 2f, height / 2f), radius,
                new float[]{0.55f, 1f}, new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 170)}));
        g.fillRect(0, 0, width, height);

        drawRift(g, topSplit, bottomSplit, height, timeSeconds);
        g.dispose();
    }

    private static void drawCover(Graphics2D g, BufferedImage image, int width, int height,
                                  double drift, Shape clip) {
        if (image == null) {
            return;
        }
        Graphics2D side = (Graphics2D) g.create();
        side.clip(clip);
        double scale = Math.max(height / (double) image.getHeight(), width / (double) image.getWidth()) * 1.08;
        int drawWidth = (int) Math.round(image.getWidth() * scale);
        int drawHeight = (int) Math.round(image.getHeight() * scale);
        int x = (int) Math.round((width - drawWidth) / 2.0 + drift);
        int y = (height - drawHeight) / 2;
        side.drawImage(image, x, y, drawWidth, drawHeight, null);
        side.dispose();
    }

    private static void drawRift(Graphics2D g, int topX, int bottomX, int height, double timeSeconds) {
        float pulse = (float) (0.65 + 0.35 * Math.sin(timeSeconds * 2.2));
        Graphics2D rift = (Graphics2D) g.create();
        for (int glow = 26; glow >= 2; glow -= 6) {
            float alpha = 0.06f * pulse * (30 - glow) / 6f;
            rift.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
            rift.setStroke(new BasicStroke(glow, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            rift.setPaint(new GradientPaint(topX, 0, RIFT_CYAN, bottomX, height, RIFT_VIOLET));
            rift.drawLine(topX, 0, bottomX, height);
        }
        rift.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.9f));
        rift.setStroke(new BasicStroke(2f));
        rift.setPaint(new GradientPaint(topX, 0, Color.WHITE, bottomX, height, RIFT_CYAN));
        rift.drawLine(topX, 0, bottomX, height);
        rift.dispose();
    }
}
