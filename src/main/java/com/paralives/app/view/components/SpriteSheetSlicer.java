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
    private static final double CLUSTER_RADIUS_SQ = 18.0 * 18.0;
    private static final double SEAM_RADIUS_SQ = 12.0 * 12.0;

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
        BorderProfile profile = detectBorderProfile(pixels, width, height);

        boolean[] bgMask = new boolean[pixels.length];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        for (int x = 0; x < width; x++) {
            enqueueIfBackground(x, 0, width, pixels, bgMask, queue, profile);
            enqueueIfBackground(x, height - 1, width, pixels, bgMask, queue, profile);
        }
        for (int y = 0; y < height; y++) {
            enqueueIfBackground(0, y, width, pixels, bgMask, queue, profile);
            enqueueIfBackground(width - 1, y, width, pixels, bgMask, queue, profile);
        }

        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int x = idx % width;
            int y = idx / width;
            if (x > 0) {
                enqueueIfBackground(x - 1, y, width, pixels, bgMask, queue, profile);
            }
            if (x + 1 < width) {
                enqueueIfBackground(x + 1, y, width, pixels, bgMask, queue, profile);
            }
            if (y > 0) {
                enqueueIfBackground(x, y - 1, width, pixels, bgMask, queue, profile);
            }
            if (y + 1 < height) {
                enqueueIfBackground(x, y + 1, width, pixels, bgMask, queue, profile);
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
        featherBackgroundEdges(pixels, bgMask, width, height, profile);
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

    private static BorderProfile detectBorderProfile(int[] pixels, int width, int height) {
        int maxBorderSat = 0;
        double minAvg = Double.MAX_VALUE;
        double maxAvg = -Double.MAX_VALUE;

        for (int x = 0; x < width; x++) {
            int top = pixels[x];
            int bottom = pixels[(height - 1) * width + x];
            maxBorderSat = Math.max(maxBorderSat, Math.max(saturation(top), saturation(bottom)));
            double topAvg = brightnessAvg(top);
            double botAvg = brightnessAvg(bottom);
            minAvg = Math.min(minAvg, Math.min(topAvg, botAvg));
            maxAvg = Math.max(maxAvg, Math.max(topAvg, botAvg));
        }
        for (int y = 0; y < height; y++) {
            int left = pixels[y * width];
            int right = pixels[y * width + (width - 1)];
            maxBorderSat = Math.max(maxBorderSat, Math.max(saturation(left), saturation(right)));
            double leftAvg = brightnessAvg(left);
            double rightAvg = brightnessAvg(right);
            minAvg = Math.min(minAvg, Math.min(leftAvg, rightAvg));
            maxAvg = Math.max(maxAvg, Math.max(leftAvg, rightAvg));
        }

        double midpoint = (minAvg + maxAvg) / 2.0;
        double dSumR = 0, dSumG = 0, dSumB = 0;
        int dCount = 0;
        double lSumR = 0, lSumG = 0, lSumB = 0;
        int lCount = 0;

        for (int x = 0; x < width; x++) {
            for (int y : new int[]{0, height - 1}) {
                int argb = pixels[y * width + x];
                if (brightnessAvg(argb) < midpoint) {
                    dSumR += (argb >> 16) & 0xFF;
                    dSumG += (argb >> 8) & 0xFF;
                    dSumB += argb & 0xFF;
                    dCount++;
                } else {
                    lSumR += (argb >> 16) & 0xFF;
                    lSumG += (argb >> 8) & 0xFF;
                    lSumB += argb & 0xFF;
                    lCount++;
                }
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x : new int[]{0, width - 1}) {
                int argb = pixels[y * width + x];
                if (brightnessAvg(argb) < midpoint) {
                    dSumR += (argb >> 16) & 0xFF;
                    dSumG += (argb >> 8) & 0xFF;
                    dSumB += argb & 0xFF;
                    dCount++;
                } else {
                    lSumR += (argb >> 16) & 0xFF;
                    lSumG += (argb >> 8) & 0xFF;
                    lSumB += argb & 0xFF;
                    lCount++;
                }
            }
        }

        double lr = lCount > 0 ? lSumR / lCount : 90.0;
        double lg = lCount > 0 ? lSumG / lCount : 90.0;
        double lb = lCount > 0 ? lSumB / lCount : 90.0;
        double dr = dCount > 0 ? dSumR / dCount : lr;
        double dg = dCount > 0 ? dSumG / dCount : lg;
        double db = dCount > 0 ? dSumB / dCount : lb;
        int maxSat = Math.min(22, maxBorderSat + 4);

        return new BorderProfile(dr, dg, db, lr, lg, lb, maxSat);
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
                                              BorderProfile profile) {
        int idx = y * width + x;
        if (!bgMask[idx] && profile.matches(pixels[idx])) {
            bgMask[idx] = true;
            queue.add(idx);
        }
    }

    private static void featherBackgroundEdges(int[] pixels, boolean[] bgMask, int width, int height,
                                               BorderProfile profile) {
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
                if (saturation(rgb) <= profile.maxSat && profile.isNearCluster(rgb, 18.0)) {
                    pixels[idx] = (0x66 << 24) | (rgb & 0x00FFFFFF);
                }
            }
        }
    }

    private static int saturation(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    private static double brightnessAvg(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (r + g + b) / 3.0;
    }

    private record BorderProfile(double dr, double dg, double db,
                                 double lr, double lg, double lb,
                                 int maxSat) {
        boolean matches(int argb) {
            if (saturation(argb) > maxSat) {
                return false;
            }
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;

            double d1 = distSq(r, g, b, dr, dg, db);
            double d2 = distSq(r, g, b, lr, lg, lb);
            if (d1 <= CLUSTER_RADIUS_SQ || d2 <= CLUSTER_RADIUS_SQ) {
                return true;
            }

            double dx = lr - dr;
            double dy = lg - dg;
            double dz = lb - db;
            double lenSq = dx * dx + dy * dy + dz * dz;
            if (lenSq > 1.0) {
                double t = ((r - dr) * dx + (g - dg) * dy + (b - db) * dz) / lenSq;
                if (t >= 0.0 && t <= 1.0) {
                    return distSq(r, g, b, dr + t * dx, dg + t * dy, db + t * dz) <= SEAM_RADIUS_SQ;
                }
            }
            return false;
        }

        boolean isNearCluster(int argb, double radius) {
            int r = (argb >> 16) & 0xFF;
            int g = (argb >> 8) & 0xFF;
            int b = argb & 0xFF;
            double rSq = radius * radius;
            return distSq(r, g, b, dr, dg, db) <= rSq || distSq(r, g, b, lr, lg, lb) <= rSq;
        }

        private static double distSq(double r1, double g1, double b1, double r2, double g2, double b2) {
            double dr = r1 - r2;
            double dg = g1 - g2;
            double db = b1 - b2;
            return dr * dr + dg * dg + db * db;
        }
    }
}
