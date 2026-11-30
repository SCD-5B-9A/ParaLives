package com.paralives.app.view.realm;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.RealmPlayerSprite;
import com.paralives.app.view.checkpoint.CheckpointRenderer;
import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.engine.input.GameCommand;
import com.paralives.engine.input.InputHandler;
import com.paralives.engine.settings.AppSettings;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Generic horizontal side-scrolling panel rendering a panoramic realm background,
 * directional player animation, and any number of checkpoint guards.
 */
public class RealmScrollPanel extends JPanel {
    public static final int TARGET_FPS = 60;
    private static final int TIMER_DELAY_MS = 1000 / TARGET_FPS;
    private static final double PLAYER_SPEED = 6.0;
    private static final int PLAYER_BOTTOM_MARGIN = 90;
    private static final double REFERENCE_VIEW_HEIGHT = GuardCheckpoint.REFERENCE_VIEW_HEIGHT;

    private final String realmTitle;
    private final AppSettings settings;
    private final Runnable onPauseRequested;
    private final Timer gameLoop;
    private BufferedImage rawPanorama;           // non-final: loadNewBackground() may replace it
    private final RealmPlayerSprite playerSprite;
    private final CheckpointRenderer checkpointRenderer;
    private List<GuardCheckpoint> checkpoints;

    private BufferedImage scaledPanorama;
    private int cachedWidth = -1;
    private int cachedHeight = -1;

    private double playerWorldX = 120;
    private double cameraX = 0;
    private boolean movingLeft;
    private boolean movingRight;

    // Extra upward shift applied on top of PLAYER_BOTTOM_MARGIN (positive = higher on screen).
    // Reset to 0 on construction; loadNewBackground() may override this per-scene.
    private int playerGroundExtraOffset = 0;

    // Hard right-wall for the player in world-X pixels.  Double.MAX_VALUE = no limit (default).
    // loadNewBackground() may set this to a tighter value for scenes with an impassable gate.
    private double playerMaxWorldX = Double.MAX_VALUE;

    // --- World-X threshold trigger (optional) ---
    private double sceneThresholdWorldX = Double.MAX_VALUE;
    private Runnable sceneThresholdCallback;
    private boolean sceneThresholdFired;

    private Rectangle sceneClickBounds;
    private Runnable sceneClickCallback;

    public RealmScrollPanel(String realmTitle,
                            Path panoramaImagePath,
                            Path playerSheetPath,
                            Path textCloudPath,
                            List<GuardCheckpoint> checkpoints,
                            AppSettings settings,
                            Runnable onPauseRequested) {
        this.realmTitle = Objects.requireNonNull(realmTitle, "realmTitle");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.onPauseRequested = onPauseRequested;
        this.rawPanorama = AssetImageLoader.loadRaw(panoramaImagePath);
        this.playerSprite = new RealmPlayerSprite(playerSheetPath);
        this.checkpointRenderer = new CheckpointRenderer(textCloudPath);
        this.checkpoints = checkpoints != null ? List.copyOf(checkpoints) : List.of();

        setBackground(Color.BLACK);
        setDoubleBuffered(true);
        setFocusable(true);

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

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1
                        && sceneClickCallback != null
                        && isWithinSceneClickTarget(event.getPoint())) {
                    clearMovementKeys();
                    sceneClickCallback.run();
                }
            }

            @Override
            public void mouseExited(MouseEvent event) {
                setCursor(Cursor.getDefaultCursor());
            }
        });
        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                setCursor(isWithinSceneClickTarget(event.getPoint())
                        ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                        : Cursor.getDefaultCursor());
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

    static double clampAgainstCheckpoints(double desiredX, int playerWidth, int viewHeight,
                                          List<GuardCheckpoint> checkpoints) {
        double clamped = desiredX;
        for (GuardCheckpoint checkpoint : checkpoints) {
            clamped = checkpoint.clampPlayerX(clamped, playerWidth, viewHeight);
        }
        return clamped;
    }

    static GuardCheckpoint findNearestCheckpoint(double playerCenterX, int viewHeight,
                                                 List<GuardCheckpoint> checkpoints) {
        GuardCheckpoint nearest = null;
        double bestDistance = Double.MAX_VALUE;
        for (GuardCheckpoint checkpoint : checkpoints) {
            if (checkpoint.isPlayerNear(playerCenterX, viewHeight)) {
                double distance = Math.abs(playerCenterX - checkpoint.worldX(viewHeight));
                if (distance < bestDistance) {
                    bestDistance = distance;
                    nearest = checkpoint;
                }
            }
        }
        return nearest;
    }

    public List<GuardCheckpoint> getCheckpoints() {
        return checkpoints;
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

    private void handleKey(int keyCode, boolean pressed) {
        if (pressed && keyCode == KeyEvent.VK_ESCAPE) {
            clearMovementKeys();
            if (onPauseRequested != null) {
                onPauseRequested.run();
            }
            return;
        }
        if (pressed && isInteractKey(keyCode)) {
            GuardCheckpoint nearby = nearestCheckpoint(effectiveViewHeight());
            if (nearby != null && !nearby.isSolved()) {
                clearMovementKeys();
                nearby.launchPuzzle();
                return;
            }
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
        playerSprite.resetAnimation();
    }

    private int effectiveViewHeight() {
        return getHeight() > 0 ? getHeight() : (int) REFERENCE_VIEW_HEIGHT;
    }

    private GuardCheckpoint nearestCheckpoint(int viewHeight) {
        double playerCenterX = playerWorldX + playerSprite.getFootprintWidth() / 2.0;
        return findNearestCheckpoint(playerCenterX, viewHeight, checkpoints);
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
        int playerWidth = playerSprite.getFootprintWidth();

        double dx = 0;
        if (movingLeft && !movingRight) {
            dx = -PLAYER_SPEED;
        } else if (movingRight && !movingLeft) {
            dx = PLAYER_SPEED;
        }

        if (dx != 0) {
            double maxPlayerX = Math.min(playerMaxWorldX, Math.max(0, worldWidth - playerWidth));
            double desiredX = Math.max(0, Math.min(maxPlayerX, playerWorldX + dx));
            playerWorldX = clampAgainstCheckpoints(desiredX, playerWidth, viewHeight, checkpoints);
        }

        playerSprite.updateAnimation(dx);
        cameraX = clampCameraX(playerWorldX, playerWidth, viewWidth, worldWidth);

        // Fire scene-transition callback once when player crosses the configured threshold.
        if (!sceneThresholdFired
                && sceneThresholdCallback != null
                && playerWorldX >= sceneThresholdWorldX) {
            sceneThresholdFired = true;
            clearMovementKeys();
            stop();
            sceneThresholdCallback.run();
        }

        repaint();
    }

    // -------------------------------------------------------------------------
    // Public API: scene-transition support
    // -------------------------------------------------------------------------

    /**
     * Register a one-shot world-X threshold trigger.
     * When the player's world X reaches {@code worldX}, the game loop is paused
     * and {@code callback} is invoked on the Swing EDT.
     * Call this before the panel is shown; the trigger fires at most once.
     *
     * @param worldX   threshold in world pixels (at 720 p scale)
     * @param callback action to perform when the threshold is crossed
     */
    public void setSceneTransitionTrigger(double worldX, Runnable callback) {
        this.sceneThresholdWorldX = worldX;
        this.sceneThresholdCallback = Objects.requireNonNull(callback, "callback");
        this.sceneThresholdFired = false;
    }

    /**
     * Replace the scrolling background with a new panorama image, clear the
     * previous scene's checkpoints, and reset the player to {@code startPlayerX}.
     * Call this after a cutscene completes to seamlessly swap the realm
     * background without rebuilding the panel.
     *
     * @param panoramaImagePath  path to the new panorama image (JFIF/PNG/JPG)
     * @param startPlayerX       world-X coordinate at which the player restarts
     * @param groundExtraOffset  extra pixels to raise the player above the default
     *                           bottom margin (positive = higher on screen, 0 = default)
     * @param maxPlayerWorldX    hard right-wall in world-X pixels; pass
     *                           {@link Double#MAX_VALUE} for no limit
     */
    public void loadNewBackground(Path panoramaImagePath, double startPlayerX,
                                  int groundExtraOffset, double maxPlayerWorldX) {
        clearSceneClickTrigger();
        this.rawPanorama = AssetImageLoader.loadRaw(panoramaImagePath);
        this.scaledPanorama = null;      // force re-scale on next paint
        this.cachedWidth = -1;
        this.cachedHeight = -1;
        this.checkpoints = List.of();
        this.playerWorldX = startPlayerX;
        this.cameraX = 0;
        this.playerGroundExtraOffset = Math.max(0, groundExtraOffset);
        this.playerMaxWorldX = maxPlayerWorldX > 0 ? maxPlayerWorldX : Double.MAX_VALUE;
    }

    public void setSceneClickTrigger(Rectangle imageBounds, Runnable callback) {
        this.sceneClickBounds = new Rectangle(Objects.requireNonNull(imageBounds, "imageBounds"));
        this.sceneClickCallback = Objects.requireNonNull(callback, "callback");
        repaint();
    }

    public void clearSceneClickTrigger() {
        this.sceneClickBounds = null;
        this.sceneClickCallback = null;
        setCursor(Cursor.getDefaultCursor());
        repaint();
    }

    private boolean isWithinSceneClickTarget(Point point) {
        if (sceneClickBounds == null || scaledPanorama == null || rawPanorama == null) {
            return false;
        }

        double scaleX = (double) scaledPanorama.getWidth() / rawPanorama.getWidth();
        double scaleY = (double) scaledPanorama.getHeight() / rawPanorama.getHeight();
        int imageX = (int) Math.floor((cameraX + point.x) / scaleX);
        int imageY = (int) Math.floor(point.y / scaleY);
        return sceneClickBounds.contains(imageX, imageY);
    }

    private void ensureScaledBackground(int width, int height) {
        if (width <= 0 || height <= 0 || (width == cachedWidth && height == cachedHeight)) {
            return;
        }
        cachedWidth = width;
        cachedHeight = height;

        if (rawPanorama != null) {
            int targetWidth = panoramaScaledWidth(rawPanorama.getWidth(), rawPanorama.getHeight(), width, height);
            scaledPanorama = AssetImageLoader.scale(rawPanorama, targetWidth, height);
        }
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

        int groundY = Math.max(60, height - PLAYER_BOTTOM_MARGIN - playerGroundExtraOffset);
        int playerCenterX = (int) Math.round(playerWorldX - cameraX + playerSprite.getFootprintWidth() / 2.0);
        String interactKey = InputHandler.keyName(settings.getPlayerAKey(GameCommand.INTERACT));
        GuardCheckpoint nearby = nearestCheckpoint(height);

        drawScrollingBackground(g2, width, height);
        for (GuardCheckpoint checkpoint : checkpoints) {
            checkpointRenderer.renderGuard(g2, checkpoint, cameraX, width, height, groundY);
        }
        playerSprite.render(g2, playerCenterX, groundY);
        if (nearby != null) {
            checkpointRenderer.renderSpeechCloud(g2, nearby, cameraX, width, height, groundY, interactKey);
        }
        drawHud(g2, width, height, nearby, interactKey);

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

    private void drawHud(Graphics2D g2, int viewWidth, int viewHeight,
                         GuardCheckpoint nearby, String interactKey) {
        int worldWidth = computeWorldWidth(viewWidth, viewHeight);
        double maxPlayerX = Math.max(1.0, worldWidth - playerSprite.getFootprintWidth());
        int percent = (int) Math.round((playerWorldX / maxPlayerX) * 100.0);
        String hint = sceneClickCallback != null
                ? "Click the Paradox Engine to begin"
                : (nearby != null && !nearby.isSolved())
                        ? "Press " + interactKey + " to talk to Guard (" + nearby.getPuzzleLabel() + ")"
                        : "A / D or ← / → to move";
        String label = realmTitle + "  •  " + Math.max(0, Math.min(100, percent)) + "%    (" + hint + ")";

        com.paralives.app.view.assets.KenneyUiTheme.drawHudBanner(g2, label, 24, 18, 44);
    }
}

