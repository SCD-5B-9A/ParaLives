package com.paralives.app.view.components;

import com.paralives.engine.input.GameCommand;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Horizontal side-scrolling panel rendering the realm panorama, player1 walk cycle,
 * checkpoint guard NPC, speech cloud prompt, and Puzzle 1 checkpoint gate.
 */
public class RealmScrollPanel extends JPanel {
    public static final int TARGET_FPS = 60;
    private static final int TIMER_DELAY_MS = 1000 / TARGET_FPS;
    private static final double PLAYER_SPEED = 6.0;
    private static final int TARGET_PLAYER_HEIGHT = 180;
    private static final int TARGET_GUARD_HEIGHT = 192;
    private static final int FALLBACK_PLAYER_WIDTH = 96;
    private static final int PLAYER_BOTTOM_MARGIN = 90;
    private static final int WALK_FRAME_TICKS = 10;
    private static final double REFERENCE_VIEW_HEIGHT = 720.0;
    private static final double GUARD_WORLD_X_AT_720P = 1030.0;
    private static final double GUARD_PROXIMITY_AT_720P = 230.0;
    private static final int CLOUD_TARGET_WIDTH = 340;

    private static final Path DEFAULT_PANORAMA_IMAGE = Path.of("resources", "Assets", "background", "realm_1", "realm1.png");
    private static final Path DEFAULT_PLAYER_IMAGE = Path.of("resources", "Assets", "characters", "player1.jfif");
    private static final Path DEFAULT_GUARD_BLOCKING_IMAGE = Path.of("resources", "Assets", "characters", "guard1_a.jfif");
    private static final Path DEFAULT_GUARD_SOLVED_IMAGE = Path.of("resources", "Assets", "characters", "guard1_b.jfif");
    private static final Path DEFAULT_CLOUD_IMAGE = Path.of("resources", "Assets", "ui", "textCloud.jfif");

    private final AppSettings settings;
    private final Runnable onPauseRequested;
    private final Runnable onPuzzle1Requested;
    private final Timer gameLoop;
    private final BufferedImage[] rightFrames = new BufferedImage[2];
    private final BufferedImage[] leftFrames = new BufferedImage[2];
    private final BufferedImage rawPanorama;
    private final BufferedImage guardBlockingSprite;
    private final BufferedImage guardSolvedSprite;
    private final BufferedImage textCloudSprite;
    private BufferedImage scaledPanorama;

    private int cachedWidth = -1;
    private int cachedHeight = -1;
    private int playerFootprintWidth = FALLBACK_PLAYER_WIDTH;

    private double playerWorldX = 120;
    private double cameraX = 0;
    private boolean facingRight = true;
    private boolean movingLeft;
    private boolean movingRight;
    private int walkFrameIndex = 0;
    private int walkTickCounter = 0;
    private boolean puzzle1Solved = false;

    public RealmScrollPanel(AppSettings settings, Runnable onPauseRequested, Runnable onPuzzle1Requested) {
        this(DEFAULT_PANORAMA_IMAGE, DEFAULT_PLAYER_IMAGE,
                DEFAULT_GUARD_BLOCKING_IMAGE, DEFAULT_GUARD_SOLVED_IMAGE, DEFAULT_CLOUD_IMAGE,
                settings, onPauseRequested, onPuzzle1Requested);
    }

    public RealmScrollPanel(Path panoramaImagePath, Path playerImagePath,
                            Path guardBlockingPath, Path guardSolvedPath, Path cloudImagePath,
                            AppSettings settings, Runnable onPauseRequested,
                            Runnable onPuzzle1Requested) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.onPauseRequested = onPauseRequested;
        this.onPuzzle1Requested = onPuzzle1Requested;

        setBackground(Color.BLACK);
        setDoubleBuffered(true);
        setFocusable(true);

        this.rawPanorama = loadImage(panoramaImagePath);
        loadPlayerSprites(playerImagePath);
        this.guardBlockingSprite = loadScaledSprite(guardBlockingPath, TARGET_GUARD_HEIGHT);
        this.guardSolvedSprite = loadScaledSprite(guardSolvedPath, TARGET_GUARD_HEIGHT);
        this.textCloudSprite = loadScaledSpriteByWidth(cloudImagePath, CLOUD_TARGET_WIDTH);

        gameLoop = new Timer(TIMER_DELAY_MS, this::update);
        gameLoop.setCoalesce(true);

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                handleKey(event.getKeyCode(), true);
            }

            @Override
            public void keyReleased(KeyEvent event) {
                handleKey(event.getKeyCode(), false);
            }
        });

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                return;
            }
            if (isShowing()) {
                clearMovementKeys();
                start();
                requestFocusInWindow();
            } else {
                clearMovementKeys();
                stop();
            }
        });
    }

    static int panoramaScaledWidth(int rawWidth, int rawHeight, int viewWidth, int viewHeight) {
        if (rawWidth <= 0 || rawHeight <= 0 || viewHeight <= 0) {
            return Math.max(1, viewWidth);
        }
        int scaled = (int) Math.round(rawWidth * ((double) viewHeight / rawHeight));
        return Math.max(viewWidth, scaled);
    }

    static double clampCameraX(double playerWorldX, int playerWidth, int viewWidth, int worldWidth) {
        if (viewWidth <= 0 || worldWidth <= viewWidth) {
            return 0;
        }
        double targetCameraX = (playerWorldX + playerWidth / 2.0) - (viewWidth / 2.0);
        return Math.max(0, Math.min(worldWidth - viewWidth, targetCameraX));
    }

    static double clampPlayerBeforeGuard(double desiredX, double guardCenterX, int guardWidth,
                                         int playerWidth, boolean puzzleSolved) {
        if (puzzleSolved) {
            return desiredX;
        }
        double barrierX = guardCenterX - (guardWidth * 0.52) - (playerWidth * 0.72);
        return Math.min(desiredX, Math.max(0.0, barrierX));
    }

    static boolean isWithinProximity(double playerCenterX, double guardCenterX, double threshold) {
        return Math.abs(playerCenterX - guardCenterX) <= threshold;
    }

    private void loadPlayerSprites(Path playerImagePath) {
        BufferedImage sheet = loadImage(playerImagePath);
        if (sheet == null) {
            return;
        }
        BufferedImage[][] sliced = SpriteSheetSlicer.sliceGrid(sheet, 2, 2);
        int maxRawHeight = 1;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                maxRawHeight = Math.max(maxRawHeight, sliced[row][col].getHeight());
            }
        }
        double scale = (double) TARGET_PLAYER_HEIGHT / maxRawHeight;

        // Rightward walk: row 0 col 0 and row 1 col 0
        rightFrames[0] = scaleByFactor(sliced[0][0], scale);
        rightFrames[1] = scaleByFactor(sliced[1][0], scale);
        // Leftward walk: row 0 col 1 and row 1 col 1
        leftFrames[0] = scaleByFactor(sliced[0][1], scale);
        leftFrames[1] = scaleByFactor(sliced[1][1], scale);

        int maxWidth = 0;
        for (BufferedImage frame : rightFrames) {
            maxWidth = Math.max(maxWidth, frame.getWidth());
        }
        for (BufferedImage frame : leftFrames) {
            maxWidth = Math.max(maxWidth, frame.getWidth());
        }
        playerFootprintWidth = Math.max(FALLBACK_PLAYER_WIDTH, maxWidth);
    }

    private static BufferedImage loadScaledSprite(Path path, int targetHeight) {
        BufferedImage raw = loadImage(path);
        if (raw == null) {
            return null;
        }
        BufferedImage clean = SpriteSheetSlicer.extractTransparentSprite(raw);
        double scale = (double) targetHeight / Math.max(1, clean.getHeight());
        return scaleByFactor(clean, scale);
    }

    private static BufferedImage loadScaledSpriteByWidth(Path path, int targetWidth) {
        BufferedImage raw = loadImage(path);
        if (raw == null) {
            return null;
        }
        BufferedImage clean = SpriteSheetSlicer.extractTransparentSprite(raw);
        double scale = (double) targetWidth / Math.max(1, clean.getWidth());
        return scaleByFactor(clean, scale);
    }

    private static BufferedImage scaleByFactor(BufferedImage source, double scale) {
        int targetW = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(source.getHeight() * scale));
        return scaleImage(source, targetW, targetH);
    }

    private static BufferedImage loadImage(Path path) {
        if (path == null || !Files.isRegularFile(path)) {
            return null;
        }
        try {
            return ImageIO.read(path.toFile());
        } catch (IOException exception) {
            return null;
        }
    }

    private void handleKey(int keyCode, boolean pressed) {
        if (pressed && keyCode == KeyEvent.VK_ESCAPE) {
            clearMovementKeys();
            if (onPauseRequested != null) {
                onPauseRequested.run();
            }
            return;
        }
        if (pressed && isInteractKey(keyCode) && isNearGuard() && !puzzle1Solved) {
            clearMovementKeys();
            if (onPuzzle1Requested != null) {
                onPuzzle1Requested.run();
            }
            return;
        }
        if (isMoveLeftKey(keyCode)) {
            movingLeft = pressed;
        }
        if (isMoveRightKey(keyCode)) {
            movingRight = pressed;
        }
    }

    private boolean isInteractKey(int keyCode) {
        return keyCode == settings.getPlayerAKey(GameCommand.INTERACT)
                || keyCode == settings.getPlayerBKey(GameCommand.INTERACT)
                || keyCode == KeyEvent.VK_E
                || keyCode == KeyEvent.VK_ENTER;
    }

    private boolean isMoveLeftKey(int keyCode) {
        return keyCode == settings.getPlayerAKey(GameCommand.MOVE_LEFT)
                || keyCode == settings.getPlayerBKey(GameCommand.MOVE_LEFT)
                || keyCode == KeyEvent.VK_LEFT
                || keyCode == KeyEvent.VK_A;
    }

    private boolean isMoveRightKey(int keyCode) {
        return keyCode == settings.getPlayerAKey(GameCommand.MOVE_RIGHT)
                || keyCode == settings.getPlayerBKey(GameCommand.MOVE_RIGHT)
                || keyCode == KeyEvent.VK_RIGHT
                || keyCode == KeyEvent.VK_D;
    }

    private void clearMovementKeys() {
        movingLeft = false;
        movingRight = false;
        walkTickCounter = 0;
        walkFrameIndex = 0;
    }

    public void markPuzzle1Solved() {
        this.puzzle1Solved = true;
    }

    public boolean isPuzzle1Solved() {
        return puzzle1Solved;
    }

    public void start() {
        if (!gameLoop.isRunning()) {
            gameLoop.start();
        }
    }

    public void stop() {
        if (gameLoop.isRunning()) {
            gameLoop.stop();
        }
    }

    public void pause() {
        clearMovementKeys();
        stop();
    }

    public void resume() {
        clearMovementKeys();
        start();
        requestFocusInWindow();
    }

    private double guardCenterWorldX(int viewHeight) {
        double scale = Math.max(1, viewHeight) / REFERENCE_VIEW_HEIGHT;
        return GUARD_WORLD_X_AT_720P * scale;
    }

    private BufferedImage activeGuardSprite() {
        if (puzzle1Solved && guardSolvedSprite != null) {
            return guardSolvedSprite;
        }
        return guardBlockingSprite;
    }

    private int guardWidth() {
        BufferedImage guard = activeGuardSprite();
        return guard != null ? guard.getWidth() : FALLBACK_PLAYER_WIDTH;
    }

    private boolean isNearGuard() {
        int height = Math.max(1, getHeight() > 0 ? getHeight() : (int) REFERENCE_VIEW_HEIGHT);
        double proximity = GUARD_PROXIMITY_AT_720P * (height / REFERENCE_VIEW_HEIGHT);
        double playerCenterX = playerWorldX + playerFootprintWidth / 2.0;
        return isWithinProximity(playerCenterX, guardCenterWorldX(height), proximity);
    }

    private int computeWorldWidth(int viewWidth, int viewHeight) {
        if (rawPanorama == null) {
            return Math.max(1, viewWidth);
        }
        return panoramaScaledWidth(rawPanorama.getWidth(), rawPanorama.getHeight(), viewWidth, viewHeight);
    }

    private void update(ActionEvent event) {
        int viewWidth = Math.max(1, getWidth());
        int viewHeight = Math.max(1, getHeight());
        int worldWidth = computeWorldWidth(viewWidth, viewHeight);

        double dx = 0;
        if (movingLeft && !movingRight) {
            dx = -PLAYER_SPEED;
            if (facingRight) {
                walkFrameIndex = 1;
                walkTickCounter = 0;
            }
            facingRight = false;
        } else if (movingRight && !movingLeft) {
            dx = PLAYER_SPEED;
            if (!facingRight) {
                walkFrameIndex = 1;
                walkTickCounter = 0;
            }
            facingRight = true;
        }

        if (dx != 0) {
            double maxPlayerX = Math.max(0, worldWidth - playerFootprintWidth);
            double desiredX = Math.max(0, Math.min(maxPlayerX, playerWorldX + dx));
            playerWorldX = clampPlayerBeforeGuard(
                    desiredX, guardCenterWorldX(viewHeight), guardWidth(),
                    playerFootprintWidth, puzzle1Solved);

            walkTickCounter++;
            if (walkTickCounter >= WALK_FRAME_TICKS) {
                walkTickCounter = 0;
                walkFrameIndex = 1 - walkFrameIndex;
            }
        } else {
            walkTickCounter = 0;
            walkFrameIndex = 0;
        }

        cameraX = clampCameraX(playerWorldX, playerFootprintWidth, viewWidth, worldWidth);
        repaint();
    }

    private void ensureScaledBackground(int width, int height) {
        if (width <= 0 || height <= 0 || (width == cachedWidth && height == cachedHeight)) {
            return;
        }
        cachedWidth = width;
        cachedHeight = height;

        if (rawPanorama != null) {
            int targetWidth = panoramaScaledWidth(rawPanorama.getWidth(), rawPanorama.getHeight(), width, height);
            scaledPanorama = scaleImage(rawPanorama, targetWidth, height);
        }
    }

    private static BufferedImage scaleImage(BufferedImage source, int targetWidth, int targetHeight) {
        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = scaled.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        g2.dispose();
        return scaled;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        ensureScaledBackground(width, height);

        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        drawScrollingBackground(g2, width, height);
        drawGuard(g2, width, height);
        drawPlayer(g2, height);
        drawGuardSpeechCloud(g2, width, height);
        drawHud(g2, width, height);

        g2.dispose();
    }

    private void drawScrollingBackground(Graphics2D g2, int viewWidth, int viewHeight) {
        if (scaledPanorama == null) {
            g2.setColor(new Color(24, 28, 36));
            g2.fillRect(0, 0, viewWidth, viewHeight);
            return;
        }

        int maxSourceX = Math.max(0, scaledPanorama.getWidth() - viewWidth);
        int sx = Math.max(0, Math.min(maxSourceX, (int) Math.round(cameraX)));
        g2.drawImage(scaledPanorama,
                0, 0, viewWidth, viewHeight,
                sx, 0, sx + viewWidth, viewHeight,
                null);
    }

    private void drawGuard(Graphics2D g2, int viewWidth, int viewHeight) {
        int groundY = Math.max(60, viewHeight - PLAYER_BOTTOM_MARGIN);
        int centerX = (int) Math.round(guardCenterWorldX(viewHeight) - cameraX);
        if (centerX < -200 || centerX > viewWidth + 200) {
            return;
        }

        BufferedImage guard = activeGuardSprite();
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
            g2.fillRoundRect(centerX - 40, groundY - TARGET_GUARD_HEIGHT, 80, TARGET_GUARD_HEIGHT, 16, 16);
        }
    }

    private void drawGuardSpeechCloud(Graphics2D g2, int viewWidth, int viewHeight) {
        if (!isNearGuard()) {
            return;
        }
        int groundY = Math.max(60, viewHeight - PLAYER_BOTTOM_MARGIN);
        int guardCenterX = (int) Math.round(guardCenterWorldX(viewHeight) - cameraX);
        BufferedImage guard = activeGuardSprite();
        int guardTopY = groundY - (guard != null ? guard.getHeight() : TARGET_GUARD_HEIGHT);

        int cloudW = textCloudSprite != null ? textCloudSprite.getWidth() : CLOUD_TARGET_WIDTH;
        int cloudH = textCloudSprite != null ? textCloudSprite.getHeight() : 165;
        int cloudX = Math.max(16, Math.min(viewWidth - cloudW - 16, guardCenterX - cloudW / 2));
        int cloudY = Math.max(66, guardTopY - cloudH - 8);

        if (textCloudSprite != null) {
            g2.drawImage(textCloudSprite, cloudX, cloudY, null);
        } else {
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(cloudX, cloudY, cloudW, cloudH, 24, 24);
        }

        String interactKey = InputHandler.keyName(settings.getPlayerAKey(GameCommand.INTERACT));
        String line1 = puzzle1Solved ? "Keyword accepted!" : "Halt! Give the secret";
        String line2 = puzzle1Solved ? "You may pass ahead." : "keyword to pass Puzzle 1.";
        String line3 = puzzle1Solved ? "" : "(Press " + interactKey + " to answer)";

        g2.setColor(new Color(20, 26, 38));
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        FontMetrics fm = g2.getFontMetrics();
        int textCenterX = cloudX + cloudW / 2;
        int textBaseY = cloudY + (int) (cloudH * (puzzle1Solved ? 0.42 : 0.35));
        g2.drawString(line1, textCenterX - fm.stringWidth(line1) / 2, textBaseY);
        g2.drawString(line2, textCenterX - fm.stringWidth(line2) / 2, textBaseY + 24);
        if (!line3.isEmpty()) {
            g2.setColor(new Color(28, 92, 138));
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            fm = g2.getFontMetrics();
            g2.drawString(line3, textCenterX - fm.stringWidth(line3) / 2, textBaseY + 50);
        }
    }

    private void drawPlayer(Graphics2D g2, int viewHeight) {
        BufferedImage sprite = facingRight ? rightFrames[walkFrameIndex] : leftFrames[walkFrameIndex];
        int groundY = Math.max(60, viewHeight - PLAYER_BOTTOM_MARGIN);
        int centerX = (int) Math.round(playerWorldX - cameraX + playerFootprintWidth / 2.0);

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
            g2.fillRoundRect(centerX - 40, groundY - TARGET_PLAYER_HEIGHT, 80, TARGET_PLAYER_HEIGHT, 20, 20);
        }
    }

    private void drawHud(Graphics2D g2, int viewWidth, int viewHeight) {
        int worldWidth = computeWorldWidth(viewWidth, viewHeight);
        double maxPlayerX = Math.max(1.0, worldWidth - playerFootprintWidth);
        int percent = (int) Math.round((playerWorldX / maxPlayerX) * 100.0);
        String interactKey = InputHandler.keyName(settings.getPlayerAKey(GameCommand.INTERACT));
        String hint = isNearGuard() && !puzzle1Solved
                ? "Press " + interactKey + " to talk to Guard (Puzzle 1)"
                : "A / D or ← / → to move";
        String label = "Realm 1  •  " + Math.max(0, Math.min(100, percent)) + "%    (" + hint + ")";

        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        int textWidth = g2.getFontMetrics().stringWidth(label);

        g2.setColor(new Color(12, 16, 24, 175));
        g2.fillRoundRect(24, 20, textWidth + 32, 38, 18, 18);

        g2.setColor(Color.WHITE);
        g2.drawString(label, 40, 44);
    }
}
