package com.paralives.app.view.finale;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.SpriteSheetSlicer;
import com.paralives.engine.finale.LogicGrid.Energy;
import com.paralives.engine.finale.LogicGrid.Glyph;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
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

    /**
     * The alien commander: a horned, caped silhouette with glowing eyes and a staff, behind a
     * shield that cracks with every hit. {@code pulse} animates the glow (0..1).
     */
    static void drawCommander(Graphics2D g2, int cx, int groundY, int height, int hits, int hitsToWin,
                              boolean defeated, float pulse) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int top = groundY - height;
        int w = (int) (height * 0.55);
        if (defeated) {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        }

        // Cape
        GeneralPath cape = new GeneralPath();
        cape.moveTo(cx - w * 0.28, top + height * 0.22);
        cape.lineTo(cx - w * 0.62, groundY);
        cape.lineTo(cx + w * 0.62, groundY);
        cape.lineTo(cx + w * 0.28, top + height * 0.22);
        cape.closePath();
        g.setPaint(new GradientPaint(cx, top, new Color(70, 20, 90), cx, groundY, new Color(20, 6, 30)));
        g.fill(cape);

        // Body and armour
        g.setColor(new Color(28, 30, 44));
        g.fillRoundRect((int) (cx - w * 0.3), (int) (top + height * 0.2), (int) (w * 0.6), (int) (height * 0.62), 24, 24);
        g.setColor(new Color(90, 220, 200, 160));
        g.setStroke(new BasicStroke(3f));
        g.drawLine(cx, (int) (top + height * 0.28), cx, (int) (top + height * 0.7));
        g.drawLine((int) (cx - w * 0.2), (int) (top + height * 0.42), (int) (cx + w * 0.2), (int) (top + height * 0.42));

        // Head and horns
        int headR = (int) (height * 0.1);
        int headY = (int) (top + height * 0.12);
        g.setColor(new Color(36, 38, 54));
        g.fillOval(cx - headR, headY - headR, headR * 2, headR * 2);
        Polygon leftHorn = new Polygon(new int[]{cx - headR, cx - headR * 2, cx - headR / 3},
                new int[]{headY - headR / 3, headY - headR * 2, headY - headR}, 3);
        Polygon rightHorn = new Polygon(new int[]{cx + headR, cx + headR * 2, cx + headR / 3},
                new int[]{headY - headR / 3, headY - headR * 2, headY - headR}, 3);
        g.fill(leftHorn);
        g.fill(rightHorn);
        Color eye = defeated ? new Color(120, 120, 120) : new Color(255, 60, 200);
        g.setColor(eye);
        g.fillOval(cx - headR / 2 - 4, headY - 3, 9, 6);
        g.fillOval(cx + headR / 2 - 5, headY - 3, 9, 6);

        // Staff with orb
        int staffX = (int) (cx + w * 0.42);
        g.setColor(new Color(60, 50, 70));
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(staffX, (int) (top + height * 0.1), staffX, groundY - 4);
        if (!defeated) {
            int orb = (int) (18 + 6 * pulse);
            g.setPaint(new RadialGradientPaint(new Point2D.Float(staffX, top + height * 0.08f), orb,
                    new float[]{0f, 1f}, new Color[]{Color.WHITE, new Color(255, 60, 200, 0)}));
            g.fillOval(staffX - orb, (int) (top + height * 0.08) - orb, orb * 2, orb * 2);
        }
        g.dispose();

        if (!defeated) {
            drawShield(g2, cx, groundY - height / 2, (int) (height * 0.62), hits, hitsToWin, pulse);
        }
    }

    private static void drawShield(Graphics2D g2, int cx, int cy, int radius, int hits, int hitsToWin, float pulse) {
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

    /** A cage of vertical bars drawn over {@code sprite}'s area. */
    static void drawCage(Graphics2D g2, int centerX, int groundY, int width, int height) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int left = centerX - width / 2;
        int top = groundY - height;
        g.setColor(new Color(150, 120, 255, 70));
        g.fillRoundRect(left, top, width, height, 14, 14);
        g.setColor(new Color(200, 180, 255, 220));
        g.setStroke(new BasicStroke(4f));
        g.drawRoundRect(left, top, width, height, 14, 14);
        for (int x = left + width / 6; x < left + width; x += width / 6) {
            g.drawLine(x, top, x, groundY);
        }
        g.dispose();
    }
}
