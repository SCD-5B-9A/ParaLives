package com.paralives.app.view.assets;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/**
 * Slices, animates, and renders the 2x2 directional player walk sprite sheet.
 */
public class RealmPlayerSprite {
    private static final int TARGET_HEIGHT = 180;
    private static final int FALLBACK_WIDTH = 96;
    private static final int WALK_FRAME_TICKS = 10;

    private final BufferedImage[] rightFrames = new BufferedImage[2];
    private final BufferedImage[] leftFrames = new BufferedImage[2];
    private final int footprintWidth;

    private boolean facingRight = true;
    private int walkFrameIndex = 0;
    private int walkTickCounter = 0;

    public RealmPlayerSprite(Path spriteSheetPath) {
        BufferedImage sheet = AssetImageLoader.loadRaw(spriteSheetPath);
        if (sheet == null) {
            this.footprintWidth = FALLBACK_WIDTH;
            return;
        }

        BufferedImage[][] sliced = SpriteSheetSlicer.sliceGrid(sheet, 2, 2);
        int maxRawHeight = 1;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                maxRawHeight = Math.max(maxRawHeight, sliced[row][col].getHeight());
            }
        }
        double scale = (double) TARGET_HEIGHT / maxRawHeight;

        // Rightward walk: row 0 col 0 and row 1 col 0
        rightFrames[0] = AssetImageLoader.scaleByFactor(sliced[0][0], scale);
        rightFrames[1] = AssetImageLoader.scaleByFactor(sliced[1][0], scale);
        // Leftward walk: row 0 col 1 and row 1 col 1
        leftFrames[0] = AssetImageLoader.scaleByFactor(sliced[0][1], scale);
        leftFrames[1] = AssetImageLoader.scaleByFactor(sliced[1][1], scale);

        int maxWidth = 0;
        for (BufferedImage frame : rightFrames) {
            maxWidth = Math.max(maxWidth, frame.getWidth());
        }
        for (BufferedImage frame : leftFrames) {
            maxWidth = Math.max(maxWidth, frame.getWidth());
        }
        this.footprintWidth = Math.max(FALLBACK_WIDTH, maxWidth);
    }

    public int getFootprintWidth() {
        return footprintWidth;
    }

    public void updateAnimation(double dx) {
        if (dx < 0) {
            if (facingRight) {
                walkFrameIndex = 1;
                walkTickCounter = 0;
            }
            facingRight = false;
        } else if (dx > 0) {
            if (!facingRight) {
                walkFrameIndex = 1;
                walkTickCounter = 0;
            }
            facingRight = true;
        } else {
            resetAnimation();
            return;
        }

        walkTickCounter++;
        if (walkTickCounter >= WALK_FRAME_TICKS) {
            walkTickCounter = 0;
            walkFrameIndex = 1 - walkFrameIndex;
        }
    }

    public void resetAnimation() {
        walkTickCounter = 0;
        walkFrameIndex = 0;
    }

    public void render(Graphics2D g2, int centerX, int groundY) {
        BufferedImage sprite = facingRight ? rightFrames[walkFrameIndex] : leftFrames[walkFrameIndex];
        if (sprite != null) {
            int spriteWidth = sprite.getWidth();
            int spriteHeight = sprite.getHeight();
            int drawX = centerX - spriteWidth / 2;
            int drawY = groundY - spriteHeight;

            int shadowWidth = Math.max(52, (int) (spriteWidth * 0.65));
            g2.setColor(new Color(0, 0, 0, 95));
            g2.fillOval(centerX - shadowWidth / 2, groundY - 10, shadowWidth, 18);

            g2.drawImage(sprite, drawX, drawY, null);
        } else {
            g2.setColor(new Color(0, 0, 0, 95));
            g2.fillOval(centerX - 36, groundY - 10, 72, 18);
            g2.setColor(new Color(65, 145, 235));
            g2.fillRoundRect(centerX - 40, groundY - TARGET_HEIGHT, 80, TARGET_HEIGHT, 20, 20);
        }
    }
}

