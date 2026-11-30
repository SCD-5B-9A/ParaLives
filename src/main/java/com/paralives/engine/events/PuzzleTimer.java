package com.paralives.engine.events;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Pause-aware timing for one game session: the whole run, and each puzzle from the moment it
 * is first opened until it is solved. Time spent paused (pause menu, cutscenes, settings) is
 * not counted. Not thread-safe; use it from the Swing thread.
 */
public final class PuzzleTimer {
    private final LongSupplier clockMs;
    private final Map<Integer, Long> startedAt = new HashMap<>();
    private final Map<Integer, Long> pausedTotalAtStart = new HashMap<>();
    private final Map<Integer, Long> finished = new HashMap<>();
    private long runStartedAt = -1;
    private long pausedTotal;
    private long pausedSince = -1;

    public PuzzleTimer() {
        this(System::currentTimeMillis);
    }

    public PuzzleTimer(LongSupplier clockMs) {
        this.clockMs = Objects.requireNonNull(clockMs, "clockMs");
    }

    /** Starts (or restarts) the run clock and forgets all puzzle times. */
    public void startRun() {
        startedAt.clear();
        pausedTotalAtStart.clear();
        finished.clear();
        pausedTotal = 0;
        pausedSince = -1;
        runStartedAt = clockMs.getAsLong();
    }

    /**
     * Continues a saved game's run clock: the run counts as {@code alreadyElapsedMs} of play
     * from now on (call after {@link #startRun()}).
     */
    public void restoreRunElapsed(long alreadyElapsedMs) {
        runStartedAt = clockMs.getAsLong() - Math.max(0, alreadyElapsedMs) - currentPausedTotal();
    }

    /** Starts timing a puzzle the first time it is opened; later calls are ignored. */
    public void startPuzzle(int puzzle) {
        if (!startedAt.containsKey(puzzle) && !finished.containsKey(puzzle)) {
            startedAt.put(puzzle, clockMs.getAsLong());
            pausedTotalAtStart.put(puzzle, currentPausedTotal());
        }
    }

    public boolean isPuzzleRunning(int puzzle) {
        return startedAt.containsKey(puzzle) && !finished.containsKey(puzzle);
    }

    /**
     * Stops a puzzle's clock and returns its active (unpaused) time in ms, or -1 if it was never
     * started on this machine (e.g. the partner solved it). Repeated calls return the same value.
     */
    public long stopPuzzle(int puzzle) {
        if (finished.containsKey(puzzle)) {
            return finished.get(puzzle);
        }
        Long start = startedAt.get(puzzle);
        if (start == null) {
            return -1;
        }
        long elapsed = clockMs.getAsLong() - start - (currentPausedTotal() - pausedTotalAtStart.get(puzzle));
        long value = Math.max(0, elapsed);
        finished.put(puzzle, value);
        return value;
    }

    public void pause() {
        if (pausedSince < 0) {
            pausedSince = clockMs.getAsLong();
        }
    }

    public void resume() {
        if (pausedSince >= 0) {
            pausedTotal += clockMs.getAsLong() - pausedSince;
            pausedSince = -1;
        }
    }

    public boolean isPaused() {
        return pausedSince >= 0;
    }

    /** Active time since {@link #startRun()}, excluding pauses (0 before the run starts). */
    public long runElapsedMs() {
        if (runStartedAt < 0) {
            return 0;
        }
        return Math.max(0, clockMs.getAsLong() - runStartedAt - currentPausedTotal());
    }

    private long currentPausedTotal() {
        return pausedSince >= 0 ? pausedTotal + (clockMs.getAsLong() - pausedSince) : pausedTotal;
    }

    /** 83_400 ms -> "1:23"; an hour or more -> "1:02:03". */
    public static String formatClock(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds / 60) % 60;
        long secs = seconds % 60;
        return hours > 0
                ? String.format("%d:%02d:%02d", hours, minutes, secs)
                : String.format("%d:%02d", minutes, secs);
    }
}
