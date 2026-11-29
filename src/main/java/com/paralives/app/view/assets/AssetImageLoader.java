package com.paralives.app.view.assets;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Shared loader and scaler for background images and transparent sprites.
 */
public final class AssetImageLoader {
    private AssetImageLoader() {
    }

    public static BufferedImage loadRaw(Path path) {
        if (path == null || !Files.isRegularFile(path)) {
            return null;
        }
        try {
            return ImageIO.read(path.toFile());
        } catch (IOException exception) {
            return null;
        }
    }

    public static BufferedImage loadSpriteFitHeight(Path path, int targetHeight) {
        BufferedImage raw = loadRaw(path);
        if (raw == null) {
            return null;
        }
        BufferedImage clean = SpriteSheetSlicer.extractTransparentSprite(raw);
        double scaleFactor = (double) targetHeight / Math.max(1, clean.getHeight());
        return scaleByFactor(clean, scaleFactor);
    }

    public static BufferedImage loadSpriteFitWidth(Path path, int targetWidth) {
        BufferedImage raw = loadRaw(path);
        if (raw == null) {
            return null;
        }
        BufferedImage clean = SpriteSheetSlicer.extractTransparentSprite(raw);
        double scaleFactor = (double) targetWidth / Math.max(1, clean.getWidth());
        return scaleByFactor(clean, scaleFactor);
    }

    public static BufferedImage scaleByFactor(BufferedImage source, double scaleFactor) {
        int targetW = Math.max(1, (int) Math.round(source.getWidth() * scaleFactor));
        int targetH = Math.max(1, (int) Math.round(source.getHeight() * scaleFactor));
        return scale(source, targetW, targetH);
    }

    public static BufferedImage scale(BufferedImage source, int targetWidth, int targetHeight) {
        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = scaled.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        g2.dispose();
        return scaled;
    }
}

