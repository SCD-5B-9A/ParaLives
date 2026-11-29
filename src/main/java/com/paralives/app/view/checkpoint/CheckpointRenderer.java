package com.paralives.app.view.checkpoint;

import com.paralives.app.view.assets.AssetImageLoader;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/**
 * Renders checkpoint guard NPCs and floating proximity speech clouds.
 */
public class CheckpointRenderer {
    private static final int CLOUD_TARGET_WIDTH = 340;
    private static final int FALLBACK_CLOUD_HEIGHT = 165;
    private static final int FALLBACK_GUARD_WIDTH = 80;
    private static final int FALLBACK_GUARD_HEIGHT = 192;

    private final BufferedImage textCloudSprite;

    public CheckpointRenderer(Path textCloudPath) {
        this.textCloudSprite = AssetImageLoader.loadSpriteFitWidth(textCloudPath, CLOUD_TARGET_WIDTH);
    }

    public void renderGuard(Graphics2D g2, GuardCheckpoint checkpoint, double cameraX,
                            int viewWidth, int viewHeight, int groundY) {
        int centerX = (int) Math.round(checkpoint.worldX(viewHeight) - cameraX);
        if (centerX < -200 || centerX > viewWidth + 200) {
            return;
        }

        BufferedImage guard = checkpoint.activeSprite();
        if (guard != null) {
            int spriteWidth = guard.getWidth();
            int spriteHeight = guard.getHeight();
            int drawX = centerX - spriteWidth / 2;
            int drawY = groundY - spriteHeight;

            int shadowWidth = Math.max(56, (int) (spriteWidth * 0.7));
            g2.setColor(new Color(0, 0, 0, 95));
            g2.fillOval(centerX - shadowWidth / 2, groundY - 10, shadowWidth, 18);

            g2.drawImage(guard, drawX, drawY, null);
        } else {
            g2.setColor(new Color(180, 60, 60));
            g2.fillRoundRect(centerX - FALLBACK_GUARD_WIDTH / 2,
                    groundY - FALLBACK_GUARD_HEIGHT,
                    FALLBACK_GUARD_WIDTH, FALLBACK_GUARD_HEIGHT, 16, 16);
        }
    }

    public void renderSpeechCloud(Graphics2D g2, GuardCheckpoint checkpoint, double cameraX,
                                  int viewWidth, int viewHeight, int groundY, String interactKeyName) {
        int guardCenterX = (int) Math.round(checkpoint.worldX(viewHeight) - cameraX);
        BufferedImage guard = checkpoint.activeSprite();
        int guardHeight = guard != null ? guard.getHeight() : FALLBACK_GUARD_HEIGHT;
        int guardTopY = groundY - guardHeight;

        int cloudW = textCloudSprite != null ? textCloudSprite.getWidth() : CLOUD_TARGET_WIDTH;
        int cloudH = textCloudSprite != null ? textCloudSprite.getHeight() : FALLBACK_CLOUD_HEIGHT;
        int cloudX = Math.max(16, Math.min(viewWidth - cloudW - 16, guardCenterX - cloudW / 2));
        int cloudY = Math.max(66, guardTopY - cloudH - 8);

        if (textCloudSprite != null) {
            g2.drawImage(textCloudSprite, cloudX, cloudY, null);
        } else {
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(cloudX, cloudY, cloudW, cloudH, 24, 24);
        }

        String[] lines = checkpoint.activeSpeechLines(interactKeyName);
        if (lines.length == 0) {
            return;
        }

        int textCenterX = cloudX + cloudW / 2;
        int textBaseY = cloudY + (int) (cloudH * (lines.length <= 2 ? 0.42 : 0.35));

        for (int i = 0; i < lines.length; i++) {
            boolean isActionHint = !checkpoint.isSolved() && i == lines.length - 1 && lines.length > 1;
            g2.setColor(isActionHint ? new Color(28, 92, 138) : new Color(20, 26, 38));
            g2.setFont(com.paralives.app.view.assets.KenneyUiTheme.font(Font.BOLD, isActionHint ? 15f : 17f));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(lines[i], textCenterX - fm.stringWidth(lines[i]) / 2, textBaseY + i * 25);
        }
    }
}

