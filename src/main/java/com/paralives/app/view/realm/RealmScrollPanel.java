package com.paralives.app.view.realm;

import com.paralives.app.view.assets.AssetImageLoader;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.assets.RealmPlayerSprite;
import com.paralives.app.view.checkpoint.CheckpointRenderer;
import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.engine.crosseffect.Barrier;
import com.paralives.engine.crosseffect.CrossDimensionWorld;
import com.paralives.engine.crosseffect.Trigger;
import com.paralives.engine.input.PlayerControls;
import com.paralives.engine.input.PlayerId;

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
    private long lastTickNanos;
    private int sceneIndex;

    // Extra upward shift applied on top of PLAYER_BOTTOM_MARGIN (positive = higher on screen).
    private int playerGroundExtraOffset = 0;

    // Hard right-wall for the player in world-X pixels. Double.MAX_VALUE = no limit (default).
    private double playerMaxWorldX = Double.MAX_VALUE;

    // --- End-of-scene gate (optional) ---
    private double gateWorldX = Double.MAX_VALUE;
    private Runnable gateCallback;
    private boolean atGate;

    /** What the HUD shows about the partner king in a LAN game. */
    public record PartnerInfo(String name, String realmName, int progressPercent,
                              int puzzlesSolved, int puzzleCount, boolean waitingAtGate,
                              boolean throughGate) {
    }

    // --- Drawn over the realm ---
    private PartnerInfo partner;
    private String partnerNotice;
    private String[] overlayLines = new String[0];
    private final long createdNanos = System.nanoTime();
    // "Puzzle Solved!" celebration (see showCelebration).
    private static final long CELEBRATION_NANOS = 3_200_000_000L;
    private String celebrationTitle;
    private String celebrationSubtitle;
    private long celebrationStartNanos;
    // Single-player switching (drawn only when set).
    private double[] riftMarkers = new double[0];
    // Cross-dimension objects (levers, valves, blocked paths) in this realm; null = none.
    private CrossDimensionWorld crossWorld;
    private PlayerId crossRealm;
    private final java.util.Map<String, Long> crossChangedAtNanos = new java.util.HashMap<>();
    private String switchStatus;
    private boolean switchStatusWarning;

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
            lastTickNanos = 0;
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
        return findNearestCheckpoint(playerCenterX, VIRTUAL_HEIGHT, sceneCheckpoints());
    }

    /** Checkpoints standing in the scene the player is in now. */
    private List<GuardCheckpoint> sceneCheckpoints() {
        return checkpoints.stream().filter(checkpoint -> checkpoint.sceneIndex() == sceneIndex).toList();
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
            useCrossTriggerNearby();
        }

        boolean left = inputEnabled && controls.isLeftHeld();
        boolean right = inputEnabled && controls.isRightHeld();
        // Speed is per 1/60 s, scaled by the real time since the last tick, so walking speed
        // stays the same when rendering is slower (e.g. two realms in split screen).
        long now = System.nanoTime();
        double frames = lastTickNanos == 0 ? 1.0 : (now - lastTickNanos) / (1e9 / TARGET_FPS);
        lastTickNanos = now;
        double step = PLAYER_SPEED * Math.max(0.25, Math.min(3.0, frames));
        double dx = 0;
        if (left && !right) {
            dx = -step;
        } else if (right && !left) {
            dx = step;
        }

        if (dx != 0) {
            double wall = Math.min(playerMaxWorldX, atGate || gateCallback != null ? gateWorldX : Double.MAX_VALUE);
            double maxPlayerX = Math.min(wall, Math.max(0, worldWidth - playerWidth));
            double desiredX = Math.max(0, Math.min(maxPlayerX, playerWorldX + dx));
            double clamped = clampAgainstCheckpoints(desiredX, playerWidth, VIRTUAL_HEIGHT, sceneCheckpoints());
            playerWorldX = clampAgainstCrossBarriers(playerWorldX, clamped, playerWidth);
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

    /** Moves the king (e.g. when a saved game is continued); the camera follows on the next tick. */
    public void setPlayerWorldX(double worldX) {
        this.playerWorldX = Math.max(0, worldX);
        repaint();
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

    /** Partner panel contents (null hides it). */
    public void setPartner(PartnerInfo info) {
        this.partner = info;
    }

    /** Shows a large celebration banner (e.g. "Puzzle Solved!") that fades out after ~3 s. */
    public void showCelebration(String title, String subtitle) {
        celebrationTitle = title;
        celebrationSubtitle = subtitle;
        celebrationStartNanos = System.nanoTime();
        repaint();
    }

    /** Glowing rift positions (720p world pixels) to draw in the current scene. */
    public void setRiftMarkers(double[] worldXs) {
        this.riftMarkers = worldXs == null ? new double[0] : worldXs.clone();
    }

    /** Single-player switch line under the realm panel (null hides it); warning draws it red. */
    public void setSwitchStatus(String status, boolean warning) {
        this.switchStatus = status;
        this.switchStatusWarning = warning;
    }

    /** Centre of the king's sprite in 720p world pixels. */
    public double getPlayerCenterX() {
        return playerWorldX + playerSprite.getFootprintWidth() / 2.0;
    }

    /** Short line shown in the partner panel instead of stats, e.g. "connected". */
    public void setPartnerNotice(String notice) {
        this.partnerNotice = notice;
    }

    // -------------------------------------------------------------------------
    // Run timer and achievement toasts (fed by the game screen's event subscribers)
    // -------------------------------------------------------------------------

    private static final long TOAST_SLIDE_NANOS = 300_000_000L;
    private static final long TOAST_TOTAL_NANOS = 3_200_000_000L;
    private String runTimeText;
    private final java.util.ArrayDeque<String[]> toastQueue = new java.util.ArrayDeque<>();
    private String toastText;
    private String toastHeading = "ACHIEVEMENT UNLOCKED";
    private long toastShownAtNanos;

    /** Elapsed run time shown next to the realm name, e.g. "4:07" (null hides it). */
    public void setRunTime(String text) {
        this.runTimeText = text;
    }

    /**
     * Queues a short banner that slides in at the top centre for about 3 s. The clock starts
     * when the banner is first drawn, so a toast raised behind a puzzle window is still seen.
     */
    public void showToast(String text) {
        if (text != null && !text.isBlank()) {
            toastQueue.add(new String[]{"ACHIEVEMENT UNLOCKED", text});
            repaint();
        }
    }

    /** Toast with a custom heading, e.g. a cross-dimension effect ("THE OTHER REALM CHANGED"). */
    public void showToast(String heading, String text) {
        if (text != null && !text.isBlank()) {
            toastQueue.add(new String[]{heading == null ? "" : heading, text});
            repaint();
        }
    }

    private void drawToast(Graphics2D g2, int viewWidth) {
        long now = System.nanoTime();
        if (toastText != null && now - toastShownAtNanos > TOAST_TOTAL_NANOS) {
            toastText = null;
        }
        if (toastText == null) {
            String[] next = toastQueue.poll();
            toastText = next == null ? null : next[1];
            toastHeading = next == null ? "" : next[0];
            toastShownAtNanos = now;
            if (toastText == null) {
                return;
            }
        }
        long age = now - toastShownAtNanos;
        double slide = Math.min(1.0, Math.min(age, TOAST_TOTAL_NANOS - age) / (double) TOAST_SLIDE_NANOS);
        Font titleFont = KenneyUiTheme.font(Font.BOLD, 15f);
        Font bodyFont = KenneyUiTheme.font(Font.BOLD, 20f);
        int width = Math.max(g2.getFontMetrics(bodyFont).stringWidth(toastText),
                g2.getFontMetrics(titleFont).stringWidth(toastHeading)) + 70;
        int height = 70;
        int x = (viewWidth - width) / 2;
        // Sits below the realm and partner panels (which end around y = 180) and fades in.
        int y = (int) Math.round(196 - 30 * (1 - slide));
        Graphics2D toast = (Graphics2D) g2.create();
        toast.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0.0, slide)));
        KenneyUiTheme.drawPanel(toast, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, x, y, width, height);
        toast.setFont(titleFont);
        drawShadowed(toast, toastHeading, x + 35, y + 26, new Color(139, 224, 176));
        toast.setFont(bodyFont);
        drawShadowed(toast, toastText, x + 35, y + 54, KenneyUiTheme.TEXT_GOLD);
        toast.dispose();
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
        drawRifts(g2, height, groundY);
        drawCrossObjects(g2, groundY);
        for (GuardCheckpoint checkpoint : sceneCheckpoints()) {
            if (!checkpoint.isMarkerOnly()) {
                checkpointRenderer.renderGuard(g2, checkpoint, cameraX, width, height, groundY);
            }
        }
        playerSprite.render(g2, playerCenterX, groundY);
        if (nearby != null) {
            checkpointRenderer.renderSpeechCloud(g2, nearby, cameraX, width, height, groundY, interactKey);
        }
        drawHud(g2, nearby, interactKey);
        drawToast(g2, width);
        drawCelebration(g2, width, height);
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
        int viewWidth = viewWidth();
        drawStatusPanel(g2, 20, 16, realmTitle, runTimeText, progressPercent(),
                solvedPuzzleCount(), checkpoints.size(), sceneIndex > 0 ? "Past the gate" : null);
        if (partner != null || partnerNotice != null) {
            int panelWidth = 330;
            int x = viewWidth - panelWidth - 20;
            if (partner == null) {
                drawStatusPanel(g2, x, 76, "Partner", partnerNotice, -1, 0, 0, null);
            } else {
                String note = partner.throughGate() ? "Past the gate"
                        : partner.waitingAtGate() ? "Waiting at the gate" : null;
                drawStatusPanel(g2, x, 76, partner.name(), partner.realmName(), partner.progressPercent(),
                        partner.puzzlesSolved(), partner.puzzleCount(), note);
            }
        }

        String hint;
        boolean important = false;
        if (nearby != null && !nearby.isSolved()) {
            hint = "Press  " + interactKey + "  " + nearby.interactHint();
            important = true;
        } else if (atGate) {
            hint = "You reached the gate";
        } else if (crossHint(interactKey) != null) {
            hint = crossHint(interactKey);
            important = true;
        } else {
            hint = controls.movementHint() + "  to move";
        }
        drawHint(g2, hint, viewWidth, important);
        drawSwitchStatus(g2);
    }

    /** Framed panel: title, optional subtitle, journey bar and one gem per puzzle. */
    private void drawStatusPanel(Graphics2D g2, int x, int y, String title, String subtitle,
                                 int percent, int solved, int total, String note) {
        int width = 330;
        int height = percent < 0 ? 66 : 104;
        KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, x, y, width, height);

        Font titleFont = KenneyUiTheme.font(Font.BOLD, 21f);
        Font smallFont = KenneyUiTheme.font(Font.PLAIN, 16f);
        g2.setFont(titleFont);
        drawShadowed(g2, title, x + 18, y + 30, KenneyUiTheme.TEXT_GOLD);
        if (subtitle != null) {
            g2.setFont(smallFont);
            int titleWidth = g2.getFontMetrics(titleFont).stringWidth(title);
            drawShadowed(g2, subtitle, x + 30 + titleWidth, y + 30, KenneyUiTheme.TEXT_CREAM);
        }
        if (percent < 0) {
            return;
        }

        // Journey bar
        int barX = x + 18;
        int barY = y + 44;
        int barWidth = width - 36;
        g2.setColor(new Color(10, 13, 20, 220));
        g2.fillRoundRect(barX, barY, barWidth, 12, 8, 8);
        g2.setPaint(new java.awt.GradientPaint(barX, 0, new Color(101, 215, 232), barX + barWidth, 0,
                new Color(185, 160, 255)));
        g2.fillRoundRect(barX, barY, Math.max(8, barWidth * percent / 100), 12, 8, 8);

        // Puzzle gems
        int gemY = y + 76;
        for (int i = 0; i < total; i++) {
            int cx = barX + 10 + i * 26;
            java.awt.Polygon gem = new java.awt.Polygon(
                    new int[]{cx, cx + 9, cx, cx - 9}, new int[]{gemY - 11, gemY, gemY + 11, gemY}, 4);
            g2.setColor(i < solved ? KenneyUiTheme.TEXT_GOLD : new Color(10, 13, 20, 200));
            g2.fill(gem);
            g2.setColor(i < solved ? new Color(255, 245, 210) : new Color(120, 132, 156));
            g2.draw(gem);
        }
        g2.setFont(smallFont);
        String right = note != null ? note : percent + "%";
        int rightWidth = g2.getFontMetrics().stringWidth(right);
        drawShadowed(g2, right, x + width - 18 - rightWidth, gemY + 6,
                note != null ? new Color(139, 224, 176) : KenneyUiTheme.TEXT_CREAM);
    }

    /** Gold banner with sparkles; fades in quickly, holds, then fades out. */
    private void drawCelebration(Graphics2D g2, int viewWidth, int viewHeight) {
        if (celebrationTitle == null) {
            return;
        }
        long elapsed = System.nanoTime() - celebrationStartNanos;
        if (elapsed > CELEBRATION_NANOS) {
            celebrationTitle = null;
            return;
        }
        double t = elapsed / (double) CELEBRATION_NANOS;
        float alpha = (float) (t < 0.08 ? t / 0.08 : t > 0.75 ? (1 - t) / 0.25 : 1.0);
        double rise = Math.min(1.0, t / 0.08);

        Graphics2D g = (Graphics2D) g2.create();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        Font titleFont = KenneyUiTheme.font(Font.BOLD, 46f);
        Font subFont = KenneyUiTheme.font(Font.BOLD, 22f);
        FontMetrics titleMetrics = g.getFontMetrics(titleFont);
        FontMetrics subMetrics = g.getFontMetrics(subFont);
        String subtitle = celebrationSubtitle == null ? "" : celebrationSubtitle;
        int width = Math.max(titleMetrics.stringWidth(celebrationTitle), subMetrics.stringWidth(subtitle)) + 120;
        int height = 140;
        int x = (viewWidth - width) / 2;
        int y = (int) (viewHeight * 0.30 + (1 - rise) * 30);

        KenneyUiTheme.drawPanel(g, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, x, y, width, height);
        g.setColor(new Color(247, 211, 122, 90));
        g.fillRect(x + 14, y + 14, width - 28, 4);
        g.fillRect(x + 14, y + height - 18, width - 28, 4);

        g.setFont(titleFont);
        drawShadowed(g, celebrationTitle, (viewWidth - titleMetrics.stringWidth(celebrationTitle)) / 2,
                y + 26 + titleMetrics.getAscent(), KenneyUiTheme.TEXT_GOLD);
        g.setFont(subFont);
        drawShadowed(g, subtitle, (viewWidth - subMetrics.stringWidth(subtitle)) / 2,
                y + height - 24, KenneyUiTheme.TEXT_CREAM);

        // Sparkles drifting up around the banner.
        double seconds = elapsed / 1e9;
        for (int i = 0; i < 14; i++) {
            double angle = i * 2.399; // golden angle spreads them evenly
            int sx = (int) (viewWidth / 2.0 + Math.cos(angle) * (width / 2.0 + 30) * ((i % 3) * 0.25 + 0.75));
            int sy = (int) (y + height / 2.0 + Math.sin(angle) * (height / 2.0 + 24) - seconds * 40 * (1 + i % 2));
            int size = 4 + (i % 3) * 3;
            g.setColor(i % 2 == 0 ? KenneyUiTheme.TEXT_GOLD : new Color(255, 250, 230));
            g.fillRect(sx - size / 2, sy - 1, size, 2);
            g.fillRect(sx - 1, sy - size / 2, 2, size);
        }
        g.dispose();
    }

    /** Shimmering portal at each rift (single-player Rift switching). */
    private void drawRifts(Graphics2D g2, int viewHeight, int groundY) {
        if (riftMarkers.length == 0) {
            return;
        }
        double seconds = (System.nanoTime() - createdNanos) / 1e9;
        Graphics2D g = (Graphics2D) g2.create();
        for (double rift : riftMarkers) {
            int cx = (int) Math.round(rift - cameraX);
            if (cx < -120 || cx > viewWidth() + 120) {
                continue;
            }
            int height = 240;
            int top = groundY - height + 10;
            for (int ring = 6; ring >= 1; ring--) {
                float pulse = (float) (0.6 + 0.4 * Math.sin(seconds * 3 + ring + rift));
                int w = 34 + ring * 20;
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                        Math.min(1f, (0.42f - ring * 0.055f) * pulse)));
                g.setColor(ring % 2 == 0 ? new Color(101, 215, 232) : new Color(185, 160, 255));
                g.fillOval(cx - w / 2, top - ring * 8, w, height + ring * 16);
            }
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.9f));
            g.setColor(new Color(235, 250, 255));
            g.fillOval(cx - 9, top + 12, 18, height - 24);
        }
        g.dispose();
    }

    private void drawSwitchStatus(Graphics2D g2) {
        if (switchStatus == null || switchStatus.isBlank()) {
            return;
        }
        Font font = KenneyUiTheme.font(Font.BOLD, 17f);
        g2.setFont(font);
        FontMetrics metrics = g2.getFontMetrics();
        int width = metrics.stringWidth(switchStatus) + 40;
        int y = 128;
        KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, 20, y, width, 38);
        drawShadowed(g2, switchStatus, 40, y + (38 - metrics.getHeight()) / 2 + metrics.getAscent(),
                switchStatusWarning ? new Color(255, 143, 154) : new Color(139, 224, 176));
    }

    // -------------------------------------------------------------------------
    // Cross-dimension objects (levers, valves, blocked paths)
    // -------------------------------------------------------------------------

    /** Shows {@code world}'s objects that belong to {@code realm} in this panel. */
    public void setCrossDimensionWorld(CrossDimensionWorld world, PlayerId realm) {
        this.crossWorld = world;
        this.crossRealm = realm;
    }

    private boolean crossActive() {
        return crossWorld != null && crossRealm != null && sceneIndex == 0;
    }

    /** Uses a lever/valve/... within reach, if any (called when interact is pressed). */
    private void useCrossTriggerNearby() {
        if (!crossActive()) {
            return;
        }
        Trigger trigger = crossWorld.usableTriggerNear(crossRealm, getPlayerCenterX());
        if (trigger != null && crossWorld.interact(trigger.id(), crossRealm)) {
            playerSprite.resetAnimation();
        }
    }

    private double clampAgainstCrossBarriers(double currentX, double desiredX, int playerWidth) {
        return crossActive() ? crossWorld.clampMovement(crossRealm, currentX, desiredX, playerWidth) : desiredX;
    }

    /** Hint for a nearby lever, or for a closed path just ahead; null if neither. */
    private String crossHint(String interactKey) {
        if (!crossActive()) {
            return null;
        }
        Trigger trigger = crossWorld.usableTriggerNear(crossRealm, getPlayerCenterX());
        if (trigger != null) {
            return "Press  " + interactKey + "  to " + trigger.kind().verb();
        }
        Barrier blocked = crossWorld.closedBarrierAhead(crossRealm, playerWorldX, playerSprite.getFootprintWidth());
        if (blocked != null) {
            Trigger opener = crossWorld.triggerFor(blocked.id());
            String king = opener == null ? "your partner" : (opener.realm() == PlayerId.PLAYER_A ? "King 1" : "King 2");
            return "The path is blocked. " + king + " might find a way in their realm...";
        }
        return null;
    }

    /** 0 just after an object changed state, rising to 1 over {@code durationMs}. */
    private double crossProgress(String key, boolean changed, long durationMs) {
        if (!changed) {
            crossChangedAtNanos.remove(key);
            return 0;
        }
        long now = System.nanoTime();
        long since = now - crossChangedAtNanos.computeIfAbsent(key, k -> now);
        return Math.min(1.0, since / (durationMs * 1e6));
    }

    private void drawCrossObjects(Graphics2D g2, int groundY) {
        if (!crossActive()) {
            return;
        }
        Graphics2D g = (Graphics2D) g2.create();
        int viewWidth = viewWidth();
        for (Barrier barrier : crossWorld.barriersIn(crossRealm)) {
            int x = (int) Math.round(barrier.worldX() - cameraX);
            int w = (int) Math.round(barrier.width());
            if (x + w < -60 || x > viewWidth + 60) {
                continue;
            }
            boolean open = crossWorld.isOpen(barrier.id());
            double p = crossProgress("b:" + barrier.id(), open, 1100);
            switch (barrier.kind()) {
                case HIDDEN_PATH -> drawHiddenPath(g, x, w, groundY, open, p);
                case FLOOD -> drawFlood(g, x, w, groundY, open, p);
                case LIFT_PIT -> drawLiftPit(g, x, w, groundY, open, p);
                case DOOR -> drawPortcullis(g, x, w, groundY, open, p);
            }
            if (open && p < 1) {
                drawCrossFlash(g, x, w, groundY, p);
            }
        }
        double center = getPlayerCenterX();
        for (Trigger trigger : crossWorld.triggersIn(crossRealm)) {
            int x = (int) Math.round(trigger.worldX() - cameraX);
            if (x < -60 || x > viewWidth + 60) {
                continue;
            }
            boolean active = crossWorld.isActivated(trigger.id());
            double p = crossProgress("t:" + trigger.id(), active, 600);
            if (!active) {
                drawTriggerHalo(g, x, groundY);
            }
            Graphics2D big = (Graphics2D) g.create();
            big.translate(x, groundY);
            big.scale(TRIGGER_SCALE, TRIGGER_SCALE);
            big.translate(-x, -groundY);
            switch (trigger.kind()) {
                case LEVER -> drawLever(big, x, groundY, active, p);
                case VALVE -> drawValve(big, x, groundY, active, p);
                case CRANK -> drawCrank(big, x, groundY, active, p);
                case RUNE_SWITCH -> drawRuneSwitch(big, x, groundY, active, p);
            }
            big.dispose();
            if (!active && trigger.inReach(center) && inputEnabled) {
                drawUsableMarker(g, x, groundY - 215);
            }
        }
        g.dispose();
    }

    private double crossSeconds() {
        return (System.nanoTime() - createdNanos) / 1e9;
    }

    private static final Color CROSS_CYAN = new Color(101, 215, 232);
    private static final Color CROSS_VIOLET = new Color(185, 160, 255);
    private static final Color IRON = new Color(58, 62, 72);
    private static final Color IRON_LIGHT = new Color(120, 126, 140);
    private static final Color BRASS = new Color(196, 152, 72);
    private static final Color STONE = new Color(112, 108, 102);
    private static final Color STONE_DARK = new Color(70, 66, 62);
    private static final Color ACTIVE_GREEN = new Color(110, 210, 140);
    /** Levers, valves etc. are drawn this much larger than their base shapes. */
    private static final double TRIGGER_SCALE = 1.8;

    private void drawTriggerHalo(Graphics2D g, int x, int groundY) {
        float pulse = (float) (0.25 + 0.2 * Math.sin(crossSeconds() * 3));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pulse));
        g.setColor(KenneyUiTheme.TEXT_GOLD);
        g.fillOval(x - 70, groundY - 14, 140, 28);
        g.setComposite(AlphaComposite.SrcOver);
    }

    /** Faint red shimmer above a closed barrier, so it reads as "can't pass" from afar. */
    private void drawBlockedShimmer(Graphics2D g, int x, int w, int groundY) {
        double t = crossSeconds();
        for (int i = 0; i < 4; i++) {
            float alpha = (float) (0.10 + 0.06 * Math.sin(t * 2.5 + i));
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g.setColor(new Color(255, 120, 130));
            int inset = i * 10;
            g.fillRoundRect(x + inset, groundY - 190 + inset * 2, w - 2 * inset, 190 - inset * 2, 24, 24);
        }
        g.setComposite(AlphaComposite.SrcOver);
    }

    private void drawHiddenPath(Graphics2D g, int x, int w, int groundY, boolean open, double p) {
        // A chasm in the road...
        g.setColor(new Color(8, 6, 14));
        g.fillRect(x, groundY - 4, w, 90);
        g.setColor(STONE_DARK);
        for (int i = 0; i < 6; i++) {
            int jx = x + i * w / 6;
            g.fillPolygon(new int[]{jx, jx + w / 12, jx + w / 6}, new int[]{groundY - 4, groundY + 10, groundY - 4}, 3);
        }
        // Broken stone pillars mark the chasm's edges above the road.
        for (int edge = 0; edge < 2; edge++) {
            int px = edge == 0 ? x - 18 : x + w + 2;
            g.setColor(STONE);
            g.fillRect(px, groundY - 120, 16, 120);
            g.setColor(STONE_DARK);
            g.drawRect(px, groundY - 120, 16, 120);
            g.fillPolygon(new int[]{px, px + 16, px + 8}, new int[]{groundY - 120, groundY - 120, groundY - 138}, 3);
            g.setColor(open ? CROSS_CYAN : CROSS_VIOLET);
            g.fillRect(px + 5, groundY - 100, 6, 30);
        }
        int tiles = 6;
        int tileW = w / tiles;
        if (!open) {
            drawBlockedShimmer(g, x, w, groundY);
            // ...with only a ghostly outline of a path across it.
            float pulse = (float) (0.35 + 0.25 * Math.sin(crossSeconds() * 2.5));
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pulse));
            g.setColor(CROSS_CYAN);
            for (int i = 0; i < tiles; i++) {
                g.drawRect(x + i * tileW + 2, groundY - 6, tileW - 4, 12);
            }
            g.setComposite(AlphaComposite.SrcOver);
            return;
        }
        // Revealed: glowing rune tiles appear from left to right.
        int shown = (int) Math.ceil(tiles * p);
        for (int i = 0; i < shown; i++) {
            int tx = x + i * tileW;
            g.setColor(STONE);
            g.fillRect(tx + 1, groundY - 8, tileW - 2, 16);
            g.setColor(new Color(101, 215, 232, 200));
            g.fillRect(tx + tileW / 2 - 3, groundY - 4, 6, 8);
            g.setColor(STONE_DARK);
            g.drawRect(tx + 1, groundY - 8, tileW - 2, 16);
        }
    }

    private void drawFlood(Graphics2D g, int x, int w, int groundY, boolean open, double p) {
        double level = open ? 1.0 - p : 1.0;
        if (level <= 0.01) {
            // Drained: a damp, darker patch of road remains.
            g.setColor(new Color(40, 52, 60, 110));
            g.fillRect(x, groundY - 3, w, 10);
            return;
        }
        int top = (int) Math.round(groundY - 120 * level);
        double t = crossSeconds();
        java.awt.geom.Path2D wave = new java.awt.geom.Path2D.Double();
        wave.moveTo(x, groundY + 30);
        for (int i = 0; i <= w; i += 6) {
            wave.lineTo(x + i, top + 4 * Math.sin(t * 3 + i * 0.12));
        }
        wave.lineTo(x + w, groundY + 30);
        wave.closePath();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.72f));
        g.setColor(new Color(40, 110, 170));
        g.fill(wave);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f));
        g.setColor(new Color(170, 225, 250));
        for (int i = 6; i < w - 6; i += 22) {
            int sy = (int) Math.round(top + 4 * Math.sin(t * 3 + i * 0.12)) + 6;
            g.drawLine(x + i, sy, x + i + 9, sy);
        }
        g.setComposite(AlphaComposite.SrcOver);
    }

    private void drawLiftPit(Graphics2D g, int x, int w, int groundY, boolean open, double p) {
        g.setColor(new Color(10, 8, 16));
        g.fillRect(x, groundY - 4, w, 120);
        g.setColor(IRON);
        g.fillRect(x + 4, groundY - 4, 6, 120);
        g.fillRect(x + w - 10, groundY - 4, 6, 120);
        double rise = open ? p : 0;
        int platformY = (int) Math.round(groundY + 96 - 96 * rise) - 8;
        // Gantry with a pulley; the chain runs down to the platform.
        g.setColor(IRON);
        g.fillRect(x - 6, groundY - 170, 10, 170);
        g.fillRect(x + w - 4, groundY - 170, 10, 170);
        g.fillRect(x - 6, groundY - 176, w + 12, 12);
        int pulleyX = x + w / 2;
        g.setColor(open ? ACTIVE_GREEN : BRASS);
        g.fillOval(pulleyX - 14, groundY - 166, 28, 28);
        g.setColor(IRON_LIGHT);
        g.setStroke(new java.awt.BasicStroke(3));
        g.drawLine(pulleyX, groundY - 140, pulleyX, platformY);
        g.setStroke(new java.awt.BasicStroke(1));
        if (!open) {
            drawBlockedShimmer(g, x, w, groundY);
        }
        g.setColor(STONE);
        g.fillRect(x + 10, platformY, w - 20, 16);
        g.setColor(STONE_DARK);
        g.drawRect(x + 10, platformY, w - 20, 16);
        g.setColor(open ? ACTIVE_GREEN : new Color(150, 60, 60));
        g.fillOval(x + w / 2 - 5, platformY + 4, 10, 8);
        if (open) {
            g.setColor(new Color(101, 215, 232, 160));
            g.fillRect(x + 6, groundY - 4, 2, 120);
            g.fillRect(x + w - 8, groundY - 4, 2, 120);
        }
    }

    private void drawPortcullis(Graphics2D g, int x, int w, int groundY, boolean open, double p) {
        int height = 210;
        int top = groundY - height;
        g.setColor(STONE_DARK);
        g.fillRect(x - 14, top - 18, 16, height + 18);
        g.fillRect(x + w - 2, top - 18, 16, height + 18);
        g.fillRect(x - 14, top - 30, w + 28, 16);
        double lift = open ? p : 0;
        int offset = (int) Math.round((height - 20) * lift);
        Graphics2D bars = (Graphics2D) g.create();
        bars.clipRect(x + 2, top - 14, w - 4, height + 14);
        bars.setColor(IRON);
        int barCount = Math.max(3, w / 14);
        for (int i = 0; i < barCount; i++) {
            int bx = x + 4 + i * (w - 8) / Math.max(1, barCount - 1) - 3;
            bars.fillRect(bx, top - offset, 6, height);
            bars.fillPolygon(new int[]{bx - 1, bx + 3, bx + 7},
                    new int[]{groundY - offset, groundY + 10 - offset, groundY - offset}, 3);
        }
        bars.setColor(IRON_LIGHT);
        for (int row = 1; row <= 3; row++) {
            bars.fillRect(x + 2, top + row * height / 4 - offset, w - 4, 5);
        }
        bars.dispose();
    }

    private void drawCrossFlash(Graphics2D g, int x, int w, int groundY, double p) {
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (0.55 * (1 - p))));
        g.setColor(Color.WHITE);
        g.fillRoundRect(x - 20, groundY - 230, w + 40, 260, 30, 30);
        g.setComposite(AlphaComposite.SrcOver);
    }

    private void drawLever(Graphics2D g, int x, int groundY, boolean active, double p) {
        g.setColor(STONE_DARK);
        g.fillRect(x - 22, groundY - 16, 44, 16);
        g.setColor(STONE);
        g.fillRect(x - 18, groundY - 22, 36, 8);
        double angle = Math.toRadians(active ? -50 + 100 * p : -50);
        int length = 62;
        int py = groundY - 20;
        int hx = (int) Math.round(x + length * Math.sin(angle));
        int hy = (int) Math.round(py - length * Math.cos(angle));
        g.setStroke(new java.awt.BasicStroke(6, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.setColor(IRON_LIGHT);
        g.drawLine(x, py, hx, hy);
        g.setStroke(new java.awt.BasicStroke(1));
        g.setColor(active ? ACTIVE_GREEN : new Color(210, 70, 70));
        g.fillOval(hx - 9, hy - 9, 18, 18);
        g.setColor(new Color(20, 20, 24));
        g.drawOval(hx - 9, hy - 9, 18, 18);
    }

    private void drawValve(Graphics2D g, int x, int groundY, boolean active, double p) {
        g.setColor(IRON);
        g.fillRect(x - 8, groundY - 70, 16, 70);
        g.fillRect(x - 30, groundY - 18, 60, 12);
        int cy = groundY - 82;
        int r = 22;
        double spin = Math.toRadians(active ? 720 * p : 0);
        g.setStroke(new java.awt.BasicStroke(5));
        g.setColor(active ? ACTIVE_GREEN : BRASS);
        g.drawOval(x - r, cy - r, 2 * r, 2 * r);
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            g.drawLine(x, cy, (int) Math.round(x + r * Math.cos(a)), (int) Math.round(cy + r * Math.sin(a)));
        }
        g.setStroke(new java.awt.BasicStroke(1));
        g.setColor(IRON_LIGHT);
        g.fillOval(x - 5, cy - 5, 10, 10);
    }

    private void drawCrank(Graphics2D g, int x, int groundY, boolean active, double p) {
        g.setColor(STONE_DARK);
        g.fillRect(x - 26, groundY - 46, 52, 46);
        g.setColor(STONE);
        g.drawRect(x - 26, groundY - 46, 52, 46);
        int cy = groundY - 66;
        double spin = active ? p * Math.PI * 4 : 0;
        g.setColor(active ? ACTIVE_GREEN : BRASS);
        int teeth = 8;
        for (int i = 0; i < teeth; i++) {
            double a = spin + i * 2 * Math.PI / teeth;
            int tx = (int) Math.round(x + 20 * Math.cos(a));
            int ty = (int) Math.round(cy + 20 * Math.sin(a));
            g.fillRect(tx - 4, ty - 4, 8, 8);
        }
        g.fillOval(x - 16, cy - 16, 32, 32);
        g.setColor(IRON);
        int hx = (int) Math.round(x + 30 * Math.cos(spin + 0.6));
        int hy = (int) Math.round(cy + 30 * Math.sin(spin + 0.6));
        g.setStroke(new java.awt.BasicStroke(4));
        g.drawLine(x, cy, hx, hy);
        g.setStroke(new java.awt.BasicStroke(1));
        g.fillOval(hx - 5, hy - 5, 10, 10);
    }

    private void drawRuneSwitch(Graphics2D g, int x, int groundY, boolean active, double p) {
        g.setColor(STONE_DARK);
        g.fillRect(x - 16, groundY - 90, 32, 90);
        g.setColor(STONE);
        g.fillRect(x - 20, groundY - 96, 40, 10);
        float glow = active ? (float) (0.6 + 0.4 * p) : (float) (0.35 + 0.2 * Math.sin(crossSeconds() * 2));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, glow)));
        g.setColor(active ? CROSS_CYAN : CROSS_VIOLET);
        g.setStroke(new java.awt.BasicStroke(3));
        g.drawPolygon(new int[]{x, x + 9, x, x - 9}, new int[]{groundY - 74, groundY - 56, groundY - 38, groundY - 56}, 4);
        g.drawLine(x, groundY - 74, x, groundY - 38);
        g.setStroke(new java.awt.BasicStroke(1));
        g.setComposite(AlphaComposite.SrcOver);
    }

    private void drawUsableMarker(Graphics2D g, int x, int y) {
        int bob = (int) Math.round(5 * Math.sin(crossSeconds() * 5));
        int[] xs = {x - 10, x + 10, x};
        int[] ys = {y + bob, y + bob, y + 14 + bob};
        g.setColor(KenneyUiTheme.TEXT_GOLD);
        g.fillPolygon(xs, ys, 3);
        g.setColor(new Color(40, 30, 10));
        g.drawPolygon(xs, ys, 3);
    }

    private void drawHint(Graphics2D g2, String hint, int viewWidth, boolean important) {
        Font font = KenneyUiTheme.font(Font.BOLD, 22f);
        g2.setFont(font);
        FontMetrics metrics = g2.getFontMetrics();
        int width = metrics.stringWidth(hint) + 56;
        int height = 46;
        int x = (viewWidth - width) / 2;
        int y = VIRTUAL_HEIGHT - height - 16;
        KenneyUiTheme.drawPanel(g2, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, x, y, width, height);
        drawShadowed(g2, hint, x + 28, y + (height - metrics.getHeight()) / 2 + metrics.getAscent(),
                important ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_CREAM);
    }

    private static void drawShadowed(Graphics2D g2, String text, int x, int y, Color color) {
        g2.setColor(KenneyUiTheme.TEXT_SHADOW);
        g2.drawString(text, x + 2, y + 2);
        g2.setColor(color);
        g2.drawString(text, x, y);
    }

    private void drawOverlay(Graphics2D g2, int viewWidth, int viewHeight) {
        if (overlayLines.length == 0) {
            return;
        }
        // Animated dots replace a trailing "..." so waiting messages feel alive.
        int dots = (int) ((System.nanoTime() - createdNanos) / 400_000_000L % 4);
        String[] lines = overlayLines.clone();
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].endsWith("...")) {
                lines[i] = lines[i].substring(0, lines[i].length() - 3) + ".".repeat(dots) + " ".repeat(3 - dots);
            }
        }

        Font titleFont = KenneyUiTheme.font(Font.BOLD, 32f);
        Font bodyFont = KenneyUiTheme.font(Font.PLAIN, 22f);
        FontMetrics titleMetrics = g2.getFontMetrics(titleFont);
        FontMetrics bodyMetrics = g2.getFontMetrics(bodyFont);
        int boxWidth = 0;
        for (int i = 0; i < lines.length; i++) {
            boxWidth = Math.max(boxWidth, (i == 0 ? titleMetrics : bodyMetrics).stringWidth(lines[i]));
        }
        boxWidth = Math.min(viewWidth - 40, boxWidth + 100);
        int lineGap = 14;
        int boxHeight = 70 + titleMetrics.getHeight() + (lines.length - 1) * (bodyMetrics.getHeight() + lineGap);
        int boxX = (viewWidth - boxWidth) / 2;
        int boxY = (viewHeight - boxHeight) / 2;

        Graphics2D overlay = (Graphics2D) g2.create();
        overlay.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
        overlay.setColor(Color.BLACK);
        overlay.fillRect(0, 0, viewWidth, viewHeight);
        overlay.setComposite(AlphaComposite.SrcOver);
        KenneyUiTheme.drawPanel(overlay, KenneyUiTheme.PanelStyle.DARK_SLATE_RIVETS, boxX, boxY, boxWidth, boxHeight);

        int y = boxY + 36 + titleMetrics.getAscent();
        for (int i = 0; i < lines.length; i++) {
            FontMetrics metrics = i == 0 ? titleMetrics : bodyMetrics;
            overlay.setFont(i == 0 ? titleFont : bodyFont);
            String line = lines[i];
            drawShadowed(overlay, line, (viewWidth - metrics.stringWidth(line)) / 2, y,
                    i == 0 ? KenneyUiTheme.TEXT_GOLD : KenneyUiTheme.TEXT_CREAM);
            y += (i == 0 ? titleMetrics.getDescent() + lineGap + bodyMetrics.getAscent() : bodyMetrics.getHeight() + lineGap);
        }
        overlay.dispose();
    }
}
