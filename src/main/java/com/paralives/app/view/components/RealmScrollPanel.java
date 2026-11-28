package com.paralives.app.view.components;

import com.paralives.engine.input.GameCommand;
import com.paralives.engine.settings.AppSettings;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Font;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Horizontal side-scrolling panel that renders ordered realm backgrounds and sliced player1 walk frames.
 */
public class RealmScrollPanel extends JPanel {
    public static final int TARGET_FPS = 60;
    private static final int TIMER_DELAY_MS = 1000 / TARGET_FPS;
    private static final double PLAYER_SPEED = 6.0;
    private static final int TARGET_PLAYER_HEIGHT = 180;
    private static final int FALLBACK_PLAYER_WIDTH = 96;
    private static final int PLAYER_BOTTOM_MARGIN = 105;
    private static final int WALK_FRAME_TICKS = 10;
    private static final Path DEFAULT_REALM_DIR = Path.of("resources", "Assets", "background", "realm_1");
    private static final Path DEFAULT_PLAYER_IMAGE = Path.of("resources", "Assets", "characters", "player1.jfif");

    private final AppSettings settings;
    private final Runnable onPauseRequested;
    private final Timer gameLoop;
    private final List<BufferedImage> rawBackgrounds = new ArrayList<>();
    private final List<BufferedImage> scaledBackgrounds = new ArrayList<>();
    private final BufferedImage[] rightFrames = new BufferedImage[2];
    private final BufferedImage[] leftFrames = new BufferedImage[2];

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

    public RealmScrollPanel(AppSettings settings, Runnable onPauseRequested) {
        this(DEFAULT_REALM_DIR, DEFAULT_PLAYER_IMAGE, settings, onPauseRequested);
    }

    public RealmScrollPanel(Path realmDir, Path playerImagePath,
                            AppSettings settings, Runnable onPauseRequested) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.onPauseRequested = onPauseRequested;

        setBackground(Color.BLACK);
        setDoubleBuffered(true);
        setFocusable(true);

        loadBackgrounds(realmDir);
        loadPlayerSprites(playerImagePath);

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

    /**
     * Lists image files in {@code directory} sorted naturally by numeric filename (1, 2, ..., 10).
     */
    public static List<Path> listOrderedBackgrounds(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(RealmScrollPanel::isImageFile)
                    .sorted(Comparator.comparingInt(RealmScrollPanel::numericOrderKey)
                            .thenComparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (IOException exception) {
            return List.of();
        }
    }

    static double clampCameraX(double playerWorldX, int playerWidth, int viewWidth, int worldWidth) {
        if (viewWidth <= 0 || worldWidth <= viewWidth) {
            return 0;
        }
        double targetCameraX = (playerWorldX + playerWidth / 2.0) - (viewWidth / 2.0);
        return Math.max(0, Math.min(worldWidth - viewWidth, targetCameraX));
    }

    static int currentSceneIndex(double playerCenterX, int segmentWidth, int sceneCount) {
        if (sceneCount <= 0 || segmentWidth <= 0) {
            return 0;
        }
        int index = (int) (playerCenterX / segmentWidth);
        return Math.max(0, Math.min(sceneCount - 1, index));
    }

    private static boolean isImageFile(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        return name.endsWith(".jfif")
                || name.endsWith(".jpg")
                || name.endsWith(".jpeg")
                || name.endsWith(".png");
    }

    private static int numericOrderKey(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        try {
            return Integer.parseInt(stem);
        } catch (NumberFormatException exception) {
            return Integer.MAX_VALUE;
        }
    }

    private void loadBackgrounds(Path realmDir) {
        for (Path path : listOrderedBackgrounds(realmDir)) {
            BufferedImage image = loadImage(path);
            if (image != null) {
                rawBackgrounds.add(image);
            }
        }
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
        if (isMoveLeftKey(keyCode)) {
            movingLeft = pressed;
        }
        if (isMoveRightKey(keyCode)) {
            movingRight = pressed;
        }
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

    private void update(ActionEvent event) {
        int viewWidth = Math.max(1, getWidth());
        int sceneCount = Math.max(1, rawBackgrounds.size());
        int worldWidth = sceneCount * viewWidth;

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
            playerWorldX = Math.max(0, Math.min(maxPlayerX, playerWorldX + dx));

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

    private void ensureScaledBackgrounds(int width, int height) {
        if (width <= 0 || height <= 0 || (width == cachedWidth && height == cachedHeight)) {
            return;
        }
        cachedWidth = width;
        cachedHeight = height;

        scaledBackgrounds.clear();
        for (BufferedImage raw : rawBackgrounds) {
            scaledBackgrounds.add(scaleImage(raw, width, height));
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

        ensureScaledBackgrounds(width, height);

        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        drawScrollingBackgrounds(g2, width, height);
        drawPlayer(g2, height);
        drawHud(g2, width);

        g2.dispose();
    }

    private void drawScrollingBackgrounds(Graphics2D g2, int viewWidth, int viewHeight) {
        if (scaledBackgrounds.isEmpty()) {
            g2.setColor(new Color(24, 28, 36));
            g2.fillRect(0, 0, viewWidth, viewHeight);
            return;
        }

        int firstIndex = Math.max(0, (int) (cameraX / viewWidth));
        int lastIndex = Math.min(scaledBackgrounds.size() - 1,
                (int) ((cameraX + viewWidth - 1) / viewWidth));

        for (int i = firstIndex; i <= lastIndex; i++) {
            int drawX = (int) Math.round((i * (double) viewWidth) - cameraX);
            g2.drawImage(scaledBackgrounds.get(i), drawX, 0, null);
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

    private void drawHud(Graphics2D g2, int viewWidth) {
        int sceneCount = Math.max(1, scaledBackgrounds.size());
        int sceneNumber = currentSceneIndex(playerWorldX + playerFootprintWidth / 2.0, viewWidth, sceneCount) + 1;

        String label = "Realm 1  •  Scene " + sceneNumber + " / " + sceneCount
                + "    (A / D or ← / → to move)";
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        int textWidth = g2.getFontMetrics().stringWidth(label);

        g2.setColor(new Color(12, 16, 24, 175));
        g2.fillRoundRect(24, 20, textWidth + 32, 38, 18, 18);

        g2.setColor(Color.WHITE);
        g2.drawString(label, 40, 44);
    }
}
