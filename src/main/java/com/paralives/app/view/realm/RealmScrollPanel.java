package com.paralives.app.view.realm;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.RealmPlayerSprite;
import com.paralives.app.view.checkpoint.CheckpointRenderer;
import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.engine.input.PlayerControls;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Horizontal side-scrolling view of one king's realm: a panoramic background, the player's
 * animated sprite and the checkpoint guards.
 *
 * <p>Everything is simulated and drawn in a <em>virtual</em> space that is always
 * {@value #VIRTUAL_HEIGHT} pixels tall; the result is scaled to the panel's real size. That
 * keeps sprites, guard positions and walking speed identical whether the realm fills the
 * window (LAN play) or half of it (split-screen on one keyboard).
 *
 * <p>Input comes from a {@link PlayerControls}, which samples the shared held-key state each
 * tick, so two panels can be driven from one keyboard at the same time.
 */
public class RealmScrollPanel extends JPanel {
    public static final int TARGET_FPS = 60;
    public static final int VIRTUAL_HEIGHT = (int) GuardCheckpoint.REFERENCE_VIEW_HEIGHT;
    private static final int TIMER_DELAY_MS = 1000 / TARGET_FPS;
    private static final double PLAYER_SPEED = 6.0;
    private static final int PLAYER_BOTTOM_MARGIN = 90;
    private static final double START_PLAYER_X = 120;

    private final String realmTitle;
    private final PlayerControls controls;
    private final Timer gameLoop;
    private BufferedImage rawPanorama;           // non-final: loadNewBackground() may replace it
    private final RealmPlayerSprite playerSprite;
    private final CheckpointRenderer checkpointRenderer;
    private final List<GuardCheckpoint> checkpoints;

    private BufferedImage scaledPanorama;
    private int cachedWidth = -1;
    private int cachedHeight = -1;

    private double playerWorldX = START_PLAYER_X;
    private double cameraX = 0;
    private boolean inputEnabled = true;
    private int sceneIndex;

    // Extra upward shift applied on top of PLAYER_BOTTOM_MARGIN (positive = higher on screen).
    private int playerGroundExtraOffset = 0;

    // Hard right-wall for the player in world-X pixels. Double.MAX_VALUE = no limit (default).
    private double playerMaxWorldX = Double.MAX_VALUE;

    // --- End-of-scene gate (optional) ---
    private double gateWorldX = Double.MAX_VALUE;
    private Runnable gateCallback;
    private boolean atGate;

    // --- Text drawn over the realm ---
    private String partnerStatus;
    private String[] overlayLines = new String[0];

    public RealmScrollPanel(String realmTitle,
                            Path panoramaImagePath,
                            Path playerSheetPath,
                            Path textCloudPath,
                            List<GuardCheckpoint> checkpoints,
                            PlayerControls controls) {
        this.realmTitle = Objects.requireNonNull(realmTitle, "realmTitle");
        this.controls = Objects.requireNonNull(controls, "controls");
        this.rawPanorama = AssetImageLoader.loadRaw(panoramaImagePath);
        this.playerSprite = new RealmPlayerSprite(playerSheetPath);
        this.checkpointRenderer = new CheckpointRenderer(textCloudPath);
        this.checkpoints = checkpoints != null ? List.copyOf(checkpoints) : List.of();

        setBackground(Color.BLACK);
        setDoubleBuffered(true);
        setFocusable(false); // keys are read from the shared KeyboardState, not from focus

        gameLoop = new Timer(TIMER_DELAY_MS, this::update);
        gameLoop.setCoalesce(true);

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                return;
            }
            if (isShowing()) {
                resume();
            } else {
                pause();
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

    /** Width of the virtual (720-pixel-tall) view for a real panel size. */
    static int virtualWidth(int realWidth, int realHeight) {
        if (realWidth <= 0 || realHeight <= 0) {
            return 1280;
        }
        return Math.max(1, (int) Math.round(realWidth * (double) VIRTUAL_HEIGHT / realHeight));
    }

    // -------------------------------------------------------------------------
    // Loop control
    // -------------------------------------------------------------------------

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
        playerSprite.resetAnimation();
        stop();
    }

    public void resume() {
        playerSprite.resetAnimation();
        controls.resetEdges(); // a key still held from a dialog must not re-trigger a guard
        if (isShowing()) {
            start();
        }
    }

    /** While disabled the realm keeps drawing (e.g. a "waiting" overlay) but ignores keys. */
    public void setInputEnabled(boolean enabled) {
        if (enabled && !inputEnabled) {
            controls.resetEdges();
        }
        inputEnabled = enabled;
    }

    // -------------------------------------------------------------------------
    // Simulation
    // -------------------------------------------------------------------------

    private int viewWidth() {
        return virtualWidth(getWidth(), getHeight());
    }

    private GuardCheckpoint nearestCheckpoint() {
        double playerCenterX = playerWorldX + playerSprite.getFootprintWidth() / 2.0;
        return findNearestCheckpoint(playerCenterX, VIRTUAL_HEIGHT, checkpoints);
    }

    private int computeWorldWidth(int viewWidth) {
        if (rawPanorama == null) {
            return Math.max(1, viewWidth);
        }
        return panoramaScaledWidth(rawPanorama.getWidth(), rawPanorama.getHeight(), viewWidth, VIRTUAL_HEIGHT);
    }

    private void update(ActionEvent event) {
        int viewWidth = viewWidth();
        int worldWidth = computeWorldWidth(viewWidth);
        int playerWidth = playerSprite.getFootprintWidth();

        if (inputEnabled && controls.consumeInteractPress()) {
            GuardCheckpoint nearby = nearestCheckpoint();
            if (nearby != null && !nearby.isSolved()) {
                playerSprite.resetAnimation();
                nearby.launchPuzzle();
                repaint();
                return;
            }
        }

        boolean left = inputEnabled && controls.isLeftHeld();
        boolean right = inputEnabled && controls.isRightHeld();
        double dx = 0;
        if (left && !right) {
            dx = -PLAYER_SPEED;
        } else if (right && !left) {
            dx = PLAYER_SPEED;
        }

        if (dx != 0) {
            double wall = Math.min(playerMaxWorldX, atGate || gateCallback != null ? gateWorldX : Double.MAX_VALUE);
            double maxPlayerX = Math.min(wall, Math.max(0, worldWidth - playerWidth));
            double desiredX = Math.max(0, Math.min(maxPlayerX, playerWorldX + dx));
            playerWorldX = clampAgainstCheckpoints(desiredX, playerWidth, VIRTUAL_HEIGHT, checkpoints);
        }

        playerSprite.updateAnimation(dx);
        cameraX = clampCameraX(playerWorldX, playerWidth, viewWidth, worldWidth);

        // Reaching the gate fires the callback once; the player is held at the gate until
        // loadNewBackground() moves the realm on (the screen may wait for the partner first).
        if (!atGate && gateCallback != null && playerWorldX >= gateWorldX) {
            atGate = true;
            gateCallback.run();
        }

        repaint();
    }

    // -------------------------------------------------------------------------
    // Public API: progress, gate and overlays
    // -------------------------------------------------------------------------

    public String getRealmTitle() {
        return realmTitle;
    }

    public List<GuardCheckpoint> getCheckpoints() {
        return checkpoints;
    }

    public double getPlayerWorldX() {
        return playerWorldX;
    }

    /** 0 for the realm's first panorama, then +1 for each {@link #loadNewBackground} call. */
    public int getSceneIndex() {
        return sceneIndex;
    }

    public int solvedPuzzleCount() {
        int solved = 0;
        for (GuardCheckpoint checkpoint : checkpoints) {
            if (checkpoint.isSolved()) {
                solved++;
            }
        }
        return solved;
    }

    /** Progress through the current scene, 0-100. */
    public int progressPercent() {
        int worldWidth = computeWorldWidth(viewWidth());
        double maxPlayerX = Math.max(1.0, Math.min(playerMaxWorldX, worldWidth - playerSprite.getFootprintWidth()));
        return (int) Math.max(0, Math.min(100, Math.round(playerWorldX / maxPlayerX * 100.0)));
    }

    public boolean isAtGate() {
        return atGate;
    }

    /**
     * Registers the end-of-scene gate at {@code worldX} (720p world pixels). When the player
     * reaches it, they stop there and {@code callback} runs once on the Swing thread.
     */
    public void setSceneTransitionTrigger(double worldX, Runnable callback) {
        this.gateWorldX = worldX;
        this.gateCallback = Objects.requireNonNull(callback, "callback");
        this.atGate = false;
    }

    /** One line about the partner's progress (null hides it). */
    public void setPartnerStatus(String status) {
        this.partnerStatus = status;
    }

    /** Centred message box drawn over the realm (no lines hides it). */
    public void setOverlayMessage(String... lines) {
        this.overlayLines = lines == null ? new String[0] : lines.clone();
        repaint();
    }

    /**
     * Replaces the background with a new panorama, moves the player to {@code startPlayerX}
     * and clears the gate, so the realm continues in the next area.
     *
     * @param groundExtraOffset extra pixels to raise the player (positive = higher on screen)
     * @param maxPlayerWorldX   hard right wall in world-X pixels; {@link Double#MAX_VALUE} for none
     */
    public void loadNewBackground(Path panoramaImagePath, double startPlayerX,
                                  int groundExtraOffset, double maxPlayerWorldX) {
        this.rawPanorama = AssetImageLoader.loadRaw(panoramaImagePath);
        this.scaledPanorama = null;      // force re-scale on next paint
        this.cachedWidth = -1;
        this.cachedHeight = -1;
        this.playerWorldX = startPlayerX;
        this.cameraX = 0;
        this.playerGroundExtraOffset = Math.max(0, groundExtraOffset);
        this.playerMaxWorldX = maxPlayerWorldX > 0 ? maxPlayerWorldX : Double.MAX_VALUE;
        this.gateWorldX = Double.MAX_VALUE;
        this.gateCallback = null;
        this.atGate = false;
        this.sceneIndex++;
        repaint();
    }

    // -------------------------------------------------------------------------
    // Rendering
    // -------------------------------------------------------------------------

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
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }

        int width = viewWidth();
        int height = VIRTUAL_HEIGHT;
        ensureScaledBackground(width, height);

        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double scale = getHeight() / (double) VIRTUAL_HEIGHT;
        g2.scale(scale, scale);

        int groundY = Math.max(60, height - PLAYER_BOTTOM_MARGIN - playerGroundExtraOffset);
        int playerCenterX = (int) Math.round(playerWorldX - cameraX + playerSprite.getFootprintWidth() / 2.0);
        String interactKey = controls.interactKeyName();
        GuardCheckpoint nearby = nearestCheckpoint();

        drawScrollingBackground(g2, width, height);
        if (sceneIndex == 0) {
            for (GuardCheckpoint checkpoint : checkpoints) {
                checkpointRenderer.renderGuard(g2, checkpoint, cameraX, width, height, groundY);
            }
        }
        playerSprite.render(g2, playerCenterX, groundY);
        if (nearby != null && sceneIndex == 0) {
            checkpointRenderer.renderSpeechCloud(g2, nearby, cameraX, width, height, groundY, interactKey);
        }
        drawHud(g2, sceneIndex == 0 ? nearby : null, interactKey);
        drawOverlay(g2, width, height);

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

    private void drawHud(Graphics2D g2, GuardCheckpoint nearby, String interactKey) {
        String hint;
        if (nearby != null && !nearby.isSolved()) {
            hint = "Press " + interactKey + " to talk to Guard (" + nearby.getPuzzleLabel() + ")";
        } else {
            hint = controls.movementHint() + " to move";
        }
        String label = realmTitle + "  •  " + progressPercent() + "%    (" + hint + ")";
        KenneyUiTheme.drawHudBanner(g2, label, 24, 18, 44);
        if (partnerStatus != null && !partnerStatus.isBlank()) {
            KenneyUiTheme.drawHudBanner(g2, partnerStatus, 24, 70, 38);
        }
    }

    private void drawOverlay(Graphics2D g2, int viewWidth, int viewHeight) {
        if (overlayLines.length == 0) {
            return;
        }
        Font titleFont = KenneyUiTheme.font(Font.BOLD, 30f);
        Font bodyFont = KenneyUiTheme.font(Font.PLAIN, 22f);
        FontMetrics titleMetrics = g2.getFontMetrics(titleFont);
        FontMetrics bodyMetrics = g2.getFontMetrics(bodyFont);

        int boxWidth = 0;
        for (int i = 0; i < overlayLines.length; i++) {
            FontMetrics metrics = i == 0 ? titleMetrics : bodyMetrics;
            boxWidth = Math.max(boxWidth, metrics.stringWidth(overlayLines[i]));
        }
        boxWidth = Math.min(viewWidth - 40, boxWidth + 80);
        int lineGap = 12;
        int boxHeight = 60 + titleMetrics.getHeight()
                + (overlayLines.length - 1) * (bodyMetrics.getHeight() + lineGap);
        int boxX = (viewWidth - boxWidth) / 2;
        int boxY = (viewHeight - boxHeight) / 2;

        Graphics2D overlay = (Graphics2D) g2.create();
        overlay.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
        overlay.setColor(Color.BLACK);
        overlay.fillRect(0, 0, viewWidth, viewHeight);
        overlay.setComposite(AlphaComposite.SrcOver);
        overlay.setColor(new Color(16, 20, 30, 235));
        overlay.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 26, 26);
        overlay.setColor(KenneyUiTheme.TEXT_GOLD);
        overlay.drawRoundRect(boxX, boxY, boxWidth, boxHeight, 26, 26);

        int y = boxY + 30 + titleMetrics.getAscent();
        for (int i = 0; i < overlayLines.length; i++) {
            FontMetrics metrics = i == 0 ? titleMetrics : bodyMetrics;
            overlay.setFont(i == 0 ? titleFont : bodyFont);
            overlay.setColor(i == 0 ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_CREAM);
            String line = overlayLines[i];
            overlay.drawString(line, (viewWidth - metrics.stringWidth(line)) / 2, y);
            y += (i == 0 ? titleMetrics.getHeight() - titleMetrics.getAscent() + bodyMetrics.getAscent()
                    : bodyMetrics.getHeight()) + lineGap;
        }
        overlay.dispose();
    }
}
