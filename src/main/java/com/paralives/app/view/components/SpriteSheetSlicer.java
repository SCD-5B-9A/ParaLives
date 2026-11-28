package com.paralives.app.view.components;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Slices grid sprite sheets into trimmed transparent ARGB frames.
 */
public final class SpriteSheetSlicer {
    private static final int DARK_R = 48;
    private static final int DARK_G = 49;
    private static final int DARK_B = 53;
    private static final int LIGHT_R = 88;
    private static final int LIGHT_G = 93;
    private static final int LIGHT_B = 101;
    private static final double CHECKER_TOLERANCE_SQ = 18.0 * 18.0;
    private static final double SEAM_TOLERANCE_SQ = 10.0 * 10.0;

    private SpriteSheetSlicer() {
    }

    /**
     * Slices {@code sheet} into {@code rows x cols} cells, removes edge-connected
     * neutral/checkerboard background pixels, and trims transparent margins.
     */
    public static BufferedImage[][] sliceGrid(BufferedImage sheet, int rows, int cols) {
        Objects.requireNonNull(sheet, "sheet");
        if (rows <= 0 || cols <= 0) {
            throw new IllegalArgumentException("rows and cols must be positive");
        }

        int cellWidth = sheet.getWidth() / cols;
        int cellHeight = sheet.getHeight() / rows;
        BufferedImage[][] cells = new BufferedImage[rows][cols];

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                BufferedImage sub = sheet.getSubimage(
                        col * cellWidth, row * cellHeight, cellWidth, cellHeight);
                BufferedImage transparent = removeCheckerboardBackground(sub);
                cells[row][col] = trimTransparentBounds(transparent);
            }
        }
        return cells;
    }

    /**
     * Removes edge-connected checkerboard or uniform neutral background pixels by setting alpha to 0.
     */
    public static BufferedImage removeCheckerboardBackground(BufferedImage source) {
        Objects.requireNonNull(source, "source");
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        boolean[] bgMask = new boolean[pixels.length];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int x = 0; x < width; x++) {
            enqueueIfBackground(x, 0, width, pixels, bgMask, queue);
            enqueueIfBackground(x, height - 1, width, pixels, bgMask, queue);
        }
        for (int y = 0; y < height; y++) {
            enqueueIfBackground(0, y, width, pixels, bgMask, queue);
            enqueueIfBackground(width - 1, y, width, pixels, bgMask, queue);
        }

        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int x = idx % width;
            int y = idx / width;
            if (x > 0) {
                enqueueIfBackground(x - 1, y, width, pixels, bgMask, queue);
            }
            if (x + 1 < width) {
                enqueueIfBackground(x + 1, y, width, pixels, bgMask, queue);
            }
            if (y > 0) {
                enqueueIfBackground(x, y - 1, width, pixels, bgMask, queue);
            }
            if (y + 1 < height) {
                enqueueIfBackground(x, y + 1, width, pixels, bgMask, queue);
            }
        }

        for (int i = 0; i < pixels.length; i++) {
            if (bgMask[i]) {
                pixels[i] = 0x00000000;
            } else {
                pixels[i] = (0xFF << 24) | (pixels[i] & 0x00FFFFFF);
            }
        }

        removeSmallIslands(pixels, bgMask, width, height);
        featherBackgroundEdges(pixels, bgMask, width, height);
        result.setRGB(0, 0, width, height, pixels, 0, width);
        return result;
    }

    private static void removeSmallIslands(int[] pixels, boolean[] bgMask, int width, int height) {
        int minIslandPixels = Math.max(8, (width * height) / 4096);
        boolean[] seen = new boolean[pixels.length];
        int[] component = new int[pixels.length];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int start = 0; start < pixels.length; start++) {
            if (bgMask[start] || seen[start]) {
                continue;
            }
            int count = 0;
            seen[start] = true;
            queue.add(start);

            while (!queue.isEmpty()) {
                int idx = queue.poll();
                component[count++] = idx;
                int x = idx % width;
                int y = idx / width;

                if (x > 0) {
                    visitForeground(idx - 1, bgMask, seen, queue);
                }
                if (x + 1 < width) {
                    visitForeground(idx + 1, bgMask, seen, queue);
                }
                if (y > 0) {
                    visitForeground(idx - width, bgMask, seen, queue);
                }
                if (y + 1 < height) {
                    visitForeground(idx + width, bgMask, seen, queue);
                }
            }

            if (count < minIslandPixels) {
                for (int i = 0; i < count; i++) {
                    int idx = component[i];
                    bgMask[idx] = true;
                    pixels[idx] = 0x00000000;
                }
            }
        }
    }

    private static void visitForeground(int idx, boolean[] bgMask, boolean[] seen, ArrayDeque<Integer> queue) {
        if (!bgMask[idx] && !seen[idx]) {
            seen[idx] = true;
            queue.add(idx);
        }
    }

    /**
     * Trims transparent padding around non-transparent pixels.
     */
    public static BufferedImage trimTransparentBounds(BufferedImage image) {
        Objects.requireNonNull(image, "image");
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);

        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;

        for (int y = 0; y < height; y++) {
            int rowOffset = y * width;
            for (int x = 0; x < width; x++) {
                int alpha = (pixels[rowOffset + x] >>> 24) & 0xFF;
                if (alpha > 0) {
                    if (x < minX) {
                        minX = x;
                    }
                    if (x > maxX) {
                        maxX = x;
                    }
                    if (y < minY) {
                        minY = y;
                    }
                    if (y > maxY) {
                        maxY = y;
                    }
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        }

        int croppedWidth = maxX - minX + 1;
        int croppedHeight = maxY - minY + 1;
        BufferedImage cropped = new BufferedImage(croppedWidth, croppedHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = cropped.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(image, 0, 0, croppedWidth, croppedHeight,
                minX, minY, maxX + 1, maxY + 1, null);
        g2.dispose();
        return cropped;
    }

    private static void enqueueIfBackground(int x, int y, int width,
                                              int[] pixels, boolean[] bgMask,
                                              ArrayDeque<Integer> queue) {
        int idx = y * width + x;
        if (!bgMask[idx] && isCheckerBackground(pixels[idx])) {
            bgMask[idx] = true;
            queue.add(idx);
        }
    }

    private static void featherBackgroundEdges(int[] pixels, boolean[] bgMask, int width, int height) {
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                int idx = y * width + x;
                if (bgMask[idx]) {
                    continue;
                }
                boolean touchesBg = bgMask[idx - 1] || bgMask[idx + 1]
                        || bgMask[idx - width] || bgMask[idx + width];
                if (!touchesBg) {
                    continue;
                }
                int rgb = pixels[idx];
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int sat = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                int avg = (r + g + b) / 3;
                if (sat <= 20 && avg >= 38 && avg <= 115) {
                    pixels[idx] = (0x66 << 24) | (rgb & 0x00FFFFFF);
                }
            }
        }
    }

    static boolean isCheckerBackground(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        if (distanceSq(r, g, b, DARK_R, DARK_G, DARK_B) <= CHECKER_TOLERANCE_SQ
                || distanceSq(r, g, b, LIGHT_R, LIGHT_G, LIGHT_B) <= CHECKER_TOLERANCE_SQ) {
            return true;
        }

        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        double avg = (r + g + b) / 3.0;
        if (max - min <= 18 && avg >= 40.0 && avg <= 104.0) {
            double dx = LIGHT_R - DARK_R;
            double dy = LIGHT_G - DARK_G;
            double dz = LIGHT_B - DARK_B;
            double lenSq = dx * dx + dy * dy + dz * dz;
            double t = ((r - DARK_R) * dx + (g - DARK_G) * dy + (b - DARK_B) * dz) / lenSq;
            if (t >= 0.0 && t <= 1.0) {
                double pr = DARK_R + t * dx;
                double pg = DARK_G + t * dy;
                double pb = DARK_B + t * dz;
                double distSq = (r - pr) * (r - pr) + (g - pg) * (g - pg) + (b - pb) * (b - pb);
                return distSq <= SEAM_TOLERANCE_SQ;
            }
        }
        return false;
    }

    private static double distanceSq(int r1, int g1, int b1, int r2, int g2, int b2) {
        int dr = r1 - r2;
        int dg = g1 - g2;
        int db = b1 - b2;
        return dr * dr + dg * dg + db * db;
    }
}

