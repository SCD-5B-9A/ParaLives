package com.paralives.app.view.assets;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpriteSheetSlicerTest {
    @Test
    void slicesSyntheticCheckerboardSheetAndMakesBackgroundTransparent() {
        BufferedImage sheet = new BufferedImage(80, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = sheet.createGraphics();
        for (int y = 0; y < 80; y += 10) {
            for (int x = 0; x < 80; x += 10) {
                boolean light = ((x / 10) + (y / 10)) % 2 == 0;
                g2.setColor(light ? new Color(88, 93, 101) : new Color(48, 49, 53));
                g2.fillRect(x, y, 10, 10);
            }
        }
        g2.setColor(new Color(220, 40, 40));
        g2.fillRect(10, 10, 20, 20);
        g2.setColor(new Color(40, 200, 60));
        g2.fillRect(50, 10, 20, 20);
        g2.setColor(new Color(40, 80, 220));
        g2.fillRect(10, 50, 20, 20);
        g2.setColor(new Color(230, 190, 40));
        g2.fillRect(50, 50, 20, 20);
        g2.dispose();

        BufferedImage[][] frames = SpriteSheetSlicer.sliceGrid(sheet, 2, 2);
        assertEquals(2, frames.length);
        assertEquals(2, frames[0].length);

        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                BufferedImage frame = frames[row][col];
                assertEquals(BufferedImage.TYPE_INT_ARGB, frame.getType());
                assertEquals(20, frame.getWidth());
                assertEquals(20, frame.getHeight());
                int centerAlpha = (frame.getRGB(10, 10) >>> 24) & 0xFF;
                assertEquals(255, centerAlpha);
            }
        }
    }

    @Test
    void slicesPlayer1SpriteSheetWithTransparentCorners() throws IOException {
        Path playerSheetPath = Path.of("resources", "Assets", "characters", "player1.jfif");
        if (!Files.isRegularFile(playerSheetPath)) {
            return;
        }
        BufferedImage sheet = ImageIO.read(playerSheetPath.toFile());
        BufferedImage[][] frames = SpriteSheetSlicer.sliceGrid(sheet, 2, 2);

        int minHeight = Integer.MAX_VALUE;
        int maxHeight = Integer.MIN_VALUE;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                BufferedImage frame = frames[row][col];
                assertTrue(frame.getWidth() > 200, "Expected character width in cell " + row + "," + col);
                assertTrue(frame.getHeight() > 400, "Expected character height in cell " + row + "," + col);
                int topLeftAlpha = (frame.getRGB(0, 0) >>> 24) & 0xFF;
                assertEquals(0, topLeftAlpha);
                minHeight = Math.min(minHeight, frame.getHeight());
                maxHeight = Math.max(maxHeight, frame.getHeight());
            }
        }
        assertTrue(maxHeight - minHeight <= 10,
                "Expected consistent frame heights without stray pixels, got " + minHeight + ".." + maxHeight);
    }

    @Test
    void extractsTransparentGuardAndSpeechCloudSprites() throws IOException {
        Path guardPath = Path.of("resources", "Assets", "characters", "guard1_a.jfif");
        if (Files.isRegularFile(guardPath)) {
            BufferedImage guard = SpriteSheetSlicer.extractTransparentSprite(ImageIO.read(guardPath.toFile()));
            assertTrue(guard.getWidth() > 400 && guard.getHeight() > 600);
            assertEquals(0, (guard.getRGB(0, 0) >>> 24) & 0xFF);
            assertEquals(255, (guard.getRGB(guard.getWidth() / 2, guard.getHeight() / 2) >>> 24) & 0xFF);
            int gauntletAlpha = (guard.getRGB(60, guard.getHeight() / 3) >>> 24) & 0xFF;
            assertEquals(255, gauntletAlpha);
        }

        Path guardSolvedPath = Path.of("resources", "Assets", "characters", "guard1_b.jfif");
        if (Files.isRegularFile(guardSolvedPath)) {
            BufferedImage guardB = SpriteSheetSlicer.extractTransparentSprite(ImageIO.read(guardSolvedPath.toFile()));
            assertTrue(guardB.getWidth() > 400 && guardB.getHeight() > 600);
            assertEquals(0, (guardB.getRGB(0, 0) >>> 24) & 0xFF);
            assertEquals(255, (guardB.getRGB(guardB.getWidth() / 2, guardB.getHeight() / 2) >>> 24) & 0xFF);
        }

        for (String guardFile : new String[]{"guard2_a.jfif", "guard2_b.jfif", "guard3_a.jfif", "guard3_b.jfif", "guard4_a.jfif", "guard4_b.jfif"}) {
            Path guardExtraPath = Path.of("resources", "Assets", "characters", guardFile);
            if (Files.isRegularFile(guardExtraPath)) {
                BufferedImage extracted = SpriteSheetSlicer.extractTransparentSprite(ImageIO.read(guardExtraPath.toFile()));
                assertTrue(extracted.getWidth() > 400 && extracted.getHeight() > 600);
                assertEquals(0, (extracted.getRGB(0, 0) >>> 24) & 0xFF);
                assertEquals(255, (extracted.getRGB(extracted.getWidth() / 2, extracted.getHeight() / 2) >>> 24) & 0xFF);
            }
        }

        Path cloudPath = Path.of("resources", "Assets", "ui", "textCloud.jfif");
        if (Files.isRegularFile(cloudPath)) {
            BufferedImage cloud = SpriteSheetSlicer.extractTransparentSprite(ImageIO.read(cloudPath.toFile()));
            assertTrue(cloud.getWidth() > 1000 && cloud.getHeight() > 600);
            assertEquals(0, (cloud.getRGB(0, 0) >>> 24) & 0xFF);
            assertEquals(255, (cloud.getRGB(cloud.getWidth() / 2, cloud.getHeight() / 2) >>> 24) & 0xFF);
        }
    }
}

