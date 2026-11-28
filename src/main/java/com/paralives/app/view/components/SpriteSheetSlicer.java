package com.paralives.app.view.components;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Slices grid sprite sheets and single sprites into trimmed transparent ARGB frames.
 */
public final class SpriteSheetSlicer {
    private static final int DEFAULT_BG_MIN_AVG = 38;
    private static final int DEFAULT_BG_MAX_AVG = 112;
    private static final int MAX_BG_SATURATION = 22;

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
                cells[row][col] = extractTransparentSprite(sub);
            }
        }
        return cells;
    }

    /**
     * Extracts a single sprite or UI graphic with checkerboard background removed and empty margins trimmed.
     */
    public static BufferedImage extractTransparentSprite(BufferedImage source) {
        Objects.requireNonNull(source, "source");
        BufferedImage transparent = removeCheckerboardBackground(source);
        return trimTransparentBounds(transparent);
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
        int[] avgRange = detectBorderBackgroundRange(pixels, width, height);
        int minAvg = avgRange[0];
        int maxAvg = avgRange[1];

        boolean[] bgMask = new boolean[pixels.length];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int x = 0; x < width; x++) {
            enqueueIfBackground(x, 0, width, pixels, bgMask, queue, minAvg, maxAvg);
            enqueueIfBackground(x, height - 1, width, pixels, bgMask, queue, minAvg, maxAvg);
        }
        for (int y = 0; y < height; y++) {
            enqueueIfBackground(0, y, width, pixels, bgMask, queue, minAvg, maxAvg);
            enqueueIfBackground(width - 1, y, width, pixels, bgMask, queue, minAvg, maxAvg);
        }

        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int x = idx % width;
            int y = idx / width;
            if (x > 0) {
                enqueueIfBackground(x - 1, y, width, pixels, bgMask, queue, minAvg, maxAvg);
            }
            if (x + 1 < width) {
                enqueueIfBackground(x + 1, y, width, pixels, bgMask, queue, minAvg, maxAvg);
            }
            if (y > 0) {
                enqueueIfBackground(x, y - 1, width, pixels, bgMask, queue, minAvg, maxAvg);
            }
            if (y + 1 < height) {
                enqueueIfBackground(x, y + 1, width, pixels, bgMask, queue, minAvg, maxAvg);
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
        featherBackgroundEdges(pixels, bgMask, width, height, minAvg, maxAvg);
        result.setRGB(0, 0, width, height, pixels, 0, width);
        return result;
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

    private static int[] detectBorderBackgroundRange(int[] pixels, int width, int height) {
        int minAvg = Integer.MAX_VALUE;
        int maxAvg = Integer.MIN_VALUE;

        for (int x = 0; x < width; x++) {
            int top = pixels[x];
            int bottom = pixels[(height - 1) * width + x];
            minAvg = updateMinNeutralAvg(top, minAvg);
            maxAvg = updateMaxNeutralAvg(top, maxAvg);
            minAvg = updateMinNeutralAvg(bottom, minAvg);
            maxAvg = updateMaxNeutralAvg(bottom, maxAvg);
        }
        for (int y = 0; y < height; y++) {
            int left = pixels[y * width];
            int right = pixels[y * width + (width - 1)];
            minAvg = updateMinNeutralAvg(left, minAvg);
            maxAvg = updateMaxNeutralAvg(left, maxAvg);
            minAvg = updateMinNeutralAvg(right, minAvg);
            maxAvg = updateMaxNeutralAvg(right, maxAvg);
        }

        if (minAvg == Integer.MAX_VALUE) {
            return new int[]{DEFAULT_BG_MIN_AVG, DEFAULT_BG_MAX_AVG};
        }
        return new int[]{Math.max(20, minAvg - 12), Math.min(230, maxAvg + 14)};
    }

    private static int updateMinNeutralAvg(int argb, int currentMin) {
        if (saturation(argb) <= MAX_BG_SATURATION) {
            return Math.min(currentMin, brightnessAvg(argb));
        }
        return currentMin;
    }

    private static int updateMaxNeutralAvg(int argb, int currentMax) {
        if (saturation(argb) <= MAX_BG_SATURATION) {
            return Math.max(currentMax, brightnessAvg(argb));
        }
        return currentMax;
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

    private static void enqueueIfBackground(int x, int y, int width,
                                              int[] pixels, boolean[] bgMask,
                                              ArrayDeque<Integer> queue,
                                              int minAvg, int maxAvg) {
        int idx = y * width + x;
        if (!bgMask[idx] && isNeutralBackground(pixels[idx], minAvg, maxAvg)) {
            bgMask[idx] = true;
            queue.add(idx);
        }
    }

    private static void featherBackgroundEdges(int[] pixels, boolean[] bgMask, int width, int height,
                                               int minAvg, int maxAvg) {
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
                int avg = brightnessAvg(rgb);
                if (saturation(rgb) <= MAX_BG_SATURATION && avg >= minAvg - 4 && avg <= maxAvg + 8) {
                    pixels[idx] = (0x66 << 24) | (rgb & 0x00FFFFFF);
                }
            }
        }
    }

    private static boolean isNeutralBackground(int argb, int minAvg, int maxAvg) {
        int sat = saturation(argb);
        int avg = brightnessAvg(argb);
        return sat <= MAX_BG_SATURATION && avg >= minAvg && avg <= maxAvg;
    }

    private static int saturation(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    private static int brightnessAvg(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (r + g + b) / 3;
    }
}
