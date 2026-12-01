package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.SpriteSheetSlicer;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Procedural art and sprite helpers for the Paradox Engine and victory screens. */
final class FinaleArt {
    static final Path CHARACTERS = Path.of("resources", "Assets", "characters");
    static final Color CYAN = new Color(101, 215, 232);
    static final Color VIOLET = new Color(185, 160, 255);
    static final Color GOLD = new Color(244, 198, 106);

    private static final Map<String, BufferedImage> FRAMES = new ConcurrentHashMap<>();

    private FinaleArt() {
    }

    static Color energyColor(Energy energy) {
        return switch (energy) {
            case SOLAR -> new Color(255, 206, 84);
            case VOID -> new Color(156, 92, 255);
            case FROST -> new Color(150, 220, 255);
            case FLAME -> new Color(255, 112, 64);
            case STAR -> new Color(80, 240, 200);
            case LUNAR -> new Color(195, 190, 255);
        };
    }

    /**
     * One frame of a 2 x 2 character sheet (row 0 col 0 faces right, col 1 faces left),
     * scaled to {@code height}. Cached.
     */
    static BufferedImage characterFrame(String sheetName, boolean facingRight, int height) {
        String key = sheetName + facingRight + height;
        return FRAMES.computeIfAbsent(key, ignored -> {
            BufferedImage sheet = AssetImageLoader.loadRaw(CHARACTERS.resolve(sheetName));
            if (sheet == null) {
                return null;
            }
            BufferedImage frame = SpriteSheetSlicer.sliceGrid(sheet, 2, 2)[0][facingRight ? 0 : 1];
            return AssetImageLoader.scaleByFactor(frame, height / (double) Math.max(1, frame.getHeight()));
        });
    }

    static void drawSprite(Graphics2D g2, BufferedImage sprite, int centerX, int groundY) {
        if (sprite == null) {
            return;
        }
        g2.setColor(new Color(0, 0, 0, 90));
        g2.fillOval(centerX - sprite.getWidth() / 3, groundY - 8, sprite.getWidth() * 2 / 3, 14);
        g2.drawImage(sprite, centerX - sprite.getWidth() / 2, groundY - sprite.getHeight(), null);
    }

    /** Draws a symbol centred at (cx, cy), {@code size} pixels across. */
    static void drawGlyph(Graphics2D g2, Glyph glyph, int cx, int cy, int size, Color color) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(color);
        g.setStroke(new BasicStroke(Math.max(2f, size / 14f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int r = size / 2;
        switch (glyph) {
            case CROWN -> {
                Polygon crown = new Polygon();
                crown.addPoint(cx - r, cy + r / 2);
                crown.addPoint(cx - r, cy - r / 2);
                crown.addPoint(cx - r / 2, cy);
                crown.addPoint(cx, cy - r);
                crown.addPoint(cx + r / 2, cy);
                crown.addPoint(cx + r, cy - r / 2);
                crown.addPoint(cx + r, cy + r / 2);
                g.fill(crown);
            }
            case MOON -> {
                Area moon = new Area(new Ellipse2D.Double(cx - r, cy - r, size, size));
                moon.subtract(new Area(new Ellipse2D.Double(cx - r * 0.35, cy - r * 1.1, size * 0.95, size * 0.95)));
                g.fill(moon);
            }
            case STAR -> {
                GeneralPath star = new GeneralPath();
                for (int i = 0; i < 10; i++) {
                    double angle = Math.PI / 2 + i * Math.PI / 5;
                    double radius = i % 2 == 0 ? r : r * 0.42;
                    double x = cx + Math.cos(angle) * radius;
                    double y = cy - Math.sin(angle) * radius;
                    if (i == 0) {
                        star.moveTo(x, y);
                    } else {
                        star.lineTo(x, y);
                    }
                }
                star.closePath();
                g.fill(star);
            }
            case SUN -> {
                g.fillOval(cx - r / 2, cy - r / 2, r, r);
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI / 4;
                    g.drawLine((int) (cx + Math.cos(angle) * r * 0.68), (int) (cy + Math.sin(angle) * r * 0.68),
                            (int) (cx + Math.cos(angle) * r), (int) (cy + Math.sin(angle) * r));
                }
            }
            case GEAR -> drawGear(g, cx, cy, r);
            case PEARL -> {
                g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - r * 0.2f, cy - r * 0.25f),
                        r * 1.2f, new float[]{0f, 0.65f, 1f},
                        new Color[]{Color.WHITE, color, new Color(color.getRed(), color.getGreen(),
                                color.getBlue(), 80)}));
                g.fillOval(cx - r, cy - r, size, size);
            }
        }
        g.dispose();
    }

    private static void drawGear(Graphics2D g, int cx, int cy, int radius) {
        int teeth = 12;
        Polygon gear = new Polygon();
        for (int i = 0; i < teeth * 2; i++) {
            double angle = i * Math.PI / teeth;
            double toothRadius = i % 2 == 0 ? radius : radius * 0.78;
            gear.addPoint((int) (cx + Math.cos(angle) * toothRadius),
                    (int) (cy + Math.sin(angle) * toothRadius));
        }
        g.fill(gear);
        g.setColor(new Color(7, 15, 23));
        int innerRadius = radius / 3;
        g.fillOval(cx - innerRadius, cy - innerRadius, innerRadius * 2, innerRadius * 2);
    }

    /** A glowing orb in the energy's colour. */
    static void drawEnergy(Graphics2D g2, Energy energy, int cx, int cy, int size) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color color = energyColor(energy);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), size / 2f, new float[]{0f, 0.55f, 1f},
                new Color[]{Color.WHITE, color, new Color(color.getRed(), color.getGreen(), color.getBlue(), 0)}));
        g.fillOval(cx - size / 2, cy - size / 2, size, size);
        g.dispose();
    }

    static void drawShield(Graphics2D g2, int cx, int cy, int radius, int hits, int hitsToWin, float pulse) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float strength = 1f - hits / (float) Math.max(1, hitsToWin);
        int alpha = (int) (60 + 50 * pulse * strength);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), radius, new float[]{0.55f, 0.92f, 1f},
                new Color[]{new Color(101, 215, 232, 0), new Color(101, 215, 232, alpha),
                        new Color(200, 250, 255, Math.min(255, alpha + 80))}));
        g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
        g.setStroke(new BasicStroke(2.5f));
        g.setColor(new Color(220, 255, 255, 200));
        // Cracks: a few jagged lines per hit, at fixed angles so they stay put between frames.
        for (int crack = 0; crack < hits * 3; crack++) {
            double angle = crack * 2.399; // golden angle spreads them evenly
            double x = cx + Math.cos(angle) * radius * 0.98;
            double y = cy + Math.sin(angle) * radius * 0.98;
            GeneralPath path = new GeneralPath();
            path.moveTo(x, y);
            for (int step = 1; step <= 4; step++) {
                double inward = radius * (0.98 - step * 0.12);
                double jitter = (step % 2 == 0 ? 0.09 : -0.09);
                path.lineTo(cx + Math.cos(angle + jitter) * inward, cy + Math.sin(angle + jitter) * inward);
            }
            g.draw(path);
        }
        g.dispose();
    }

}
