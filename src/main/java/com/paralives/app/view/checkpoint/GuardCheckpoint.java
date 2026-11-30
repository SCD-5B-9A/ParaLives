package com.paralives.app.view.checkpoint;

import com.paralives.app.view.assets.AssetImageLoader;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Generic checkpoint guard blocking passage until its associated puzzle is solved.
 */
public class GuardCheckpoint {
    public static final double REFERENCE_VIEW_HEIGHT = 720.0;
    public static final int DEFAULT_GUARD_HEIGHT = 192;
    public static final double DEFAULT_PROXIMITY_AT_720P = 230.0;
    private static final int FALLBACK_GUARD_WIDTH = 96;

    private final String id;
    private final String puzzleLabel;
    private final double worldXAt720p;
    private final double proximityAt720p;
    private final BufferedImage blockingSprite;
    private final BufferedImage solvedSprite;
    private final String[] blockedLines;
    private final String[] solvedLines;
    private final Consumer<Runnable> puzzleLauncher;

    private boolean solved;
    // Which scene of the realm this checkpoint stands in (0 = the first panorama).
    private int sceneIndex;
    // True for interactable spots that are part of the background art (no guard sprite drawn).
    private boolean markerOnly;
    private String interactHint = "to talk to the guard";
    // Optional dynamic lines shown instead of blockedLines, e.g. "Waiting for King 2...".
    private Supplier<String[]> statusLines = () -> null;
    private final java.util.List<Runnable> solvedListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public GuardCheckpoint(String id, String puzzleLabel,
                           double worldXAt720p, double proximityAt720p,
                           Path blockingSpritePath, Path solvedSpritePath,
                           String[] blockedLines, String[] solvedLines,
                           Consumer<Runnable> puzzleLauncher) {
        this(id, puzzleLabel, worldXAt720p, proximityAt720p,
                AssetImageLoader.loadSpriteFitHeight(blockingSpritePath, DEFAULT_GUARD_HEIGHT),
                AssetImageLoader.loadSpriteFitHeight(solvedSpritePath, DEFAULT_GUARD_HEIGHT),
                blockedLines, solvedLines, puzzleLauncher);
    }

    public GuardCheckpoint(String id, String puzzleLabel,
                           double worldXAt720p, double proximityAt720p,
                           BufferedImage blockingSprite, BufferedImage solvedSprite,
                           String[] blockedLines, String[] solvedLines,
                           Consumer<Runnable> puzzleLauncher) {
        this.id = Objects.requireNonNull(id, "id");
        this.puzzleLabel = Objects.requireNonNull(puzzleLabel, "puzzleLabel");
        this.worldXAt720p = worldXAt720p;
        this.proximityAt720p = proximityAt720p;
        this.blockingSprite = blockingSprite;
        this.solvedSprite = solvedSprite;
        this.blockedLines = blockedLines != null ? blockedLines.clone() : new String[0];
        this.solvedLines = solvedLines != null ? solvedLines.clone() : new String[0];
        this.puzzleLauncher = puzzleLauncher;
    }

    public String getId() {
        return id;
    }

    public String getPuzzleLabel() {
        return puzzleLabel;
    }

    public boolean isSolved() {
        return solved;
    }

    public void markSolved() {
        if (solved) {
            return;
        }
        this.solved = true;
        for (Runnable listener : solvedListeners) {
            listener.run();
        }
    }

    /** Runs once, when this checkpoint stops blocking the way (event producers hook in here). */
    public void addSolvedListener(Runnable listener) {
        solvedListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void launchPuzzle() {
        if (!solved && puzzleLauncher != null) {
            puzzleLauncher.accept(this::markSolved);
        }
    }

    public double worldX(int viewHeight) {
        double scale = Math.max(1, viewHeight) / REFERENCE_VIEW_HEIGHT;
        return worldXAt720p * scale;
    }

    public double proximityRadius(int viewHeight) {
        double scale = Math.max(1, viewHeight) / REFERENCE_VIEW_HEIGHT;
        return proximityAt720p * scale;
    }

    public boolean isPlayerNear(double playerCenterX, int viewHeight) {
        return Math.abs(playerCenterX - worldX(viewHeight)) <= proximityRadius(viewHeight);
    }

    public double clampPlayerX(double desiredX, int playerWidth, int viewHeight) {
        if (solved) {
            return desiredX;
        }
        double barrierX = worldX(viewHeight) - (guardWidth() * 0.52) - (playerWidth * 0.72);
        return Math.min(desiredX, Math.max(0.0, barrierX));
    }

    public BufferedImage activeSprite() {
        if (solved && solvedSprite != null) {
            return solvedSprite;
        }
        return blockingSprite;
    }

    public int guardWidth() {
        BufferedImage sprite = activeSprite();
        if (sprite == null && markerOnly) {
            return 0;
        }
        return sprite != null ? sprite.getWidth() : FALLBACK_GUARD_WIDTH;
    }

    public int sceneIndex() {
        return sceneIndex;
    }

    /** Places the checkpoint in a later scene, e.g. 1 for the area after the realm's gate. */
    public void setSceneIndex(int sceneIndex) {
        this.sceneIndex = Math.max(0, sceneIndex);
    }

    public boolean isMarkerOnly() {
        return markerOnly;
    }

    /** Marks this checkpoint as part of the background (e.g. a vault gate): no sprite is drawn. */
    public void setMarkerOnly(boolean markerOnly) {
        this.markerOnly = markerOnly;
    }

    /** HUD wording after "Press E ", e.g. "to talk to the guard". */
    public String interactHint() {
        return interactHint;
    }

    public void setInteractHint(String interactHint) {
        this.interactHint = interactHint == null || interactHint.isBlank() ? "to talk to the guard" : interactHint;
    }

    /**
     * Supplies lines that replace the blocked speech while the guard is still closed, for
     * example while a co-op puzzle waits for the partner. Return null or empty for the default.
     */
    public void setStatusLines(Supplier<String[]> statusLines) {
        this.statusLines = statusLines != null ? statusLines : () -> null;
    }

    public String[] activeSpeechLines(String interactKeyName) {
        String[] template = solved ? solvedLines : blockedLines;
        if (!solved) {
            String[] status = statusLines.get();
            if (status != null && status.length > 0) {
                template = status;
            }
        }
        String[] formatted = new String[template.length];
        for (int i = 0; i < template.length; i++) {
            formatted[i] = String.format(template[i], interactKeyName);
        }
        return formatted;
    }
}

