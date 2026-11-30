package com.paralives.app.events;

import com.paralives.db.service.LeaderboardService;
import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.events.PuzzleNumbers;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Observer that saves solve times to the leaderboard for the signed-in player.
 *
 * <ul>
 *   <li>Puzzles 1-4: from {@link GameEvent.PuzzleSolved}, once per puzzle per session, only if
 *       the puzzle was timed on this machine.</li>
 *   <li>5 (Paradox Engine) and 6 (full run): from {@link GameEvent.FinaleCompleted}.</li>
 * </ul>
 * Offline guests have no player id, so nothing is saved. Saving runs in the background; the
 * database is optional and failures are ignored.
 */
public final class LeaderboardRecorder {
    /** Leaderboard boards beyond the four realm puzzles. */
    public static final int PARADOX_ENGINE_BOARD = 5;
    public static final int FULL_RUN_BOARD = 6;

    /** Where scores go (the database by default). */
    @FunctionalInterface
    public interface ScoreSink {
        void submit(long playerId, int board, long solveTimeMs);
    }

    private final Supplier<Optional<Long>> playerId;
    private final ScoreSink sink;
    private final Executor executor;
    private final Set<Integer> recorded = new HashSet<>();

    public LeaderboardRecorder(Supplier<Optional<Long>> playerId) {
        this(playerId, (id, board, ms) -> new LeaderboardService().submitScore(id, board, ms),
                task -> Thread.ofVirtual().name("leaderboard-submit").start(task));
    }

    public LeaderboardRecorder(Supplier<Optional<Long>> playerId, ScoreSink sink, Executor executor) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public List<GameEventBus.Subscription> subscribe(GameEventBus bus) {
        return List.of(
                bus.subscribe(GameEvent.PuzzleSolved.class, this::onPuzzleSolved),
                bus.subscribe(GameEvent.FinaleCompleted.class, this::onFinaleCompleted));
    }

    private void onPuzzleSolved(GameEvent.PuzzleSolved event) {
        int puzzle = event.puzzleNumber();
        if (puzzle < 1 || puzzle >= PuzzleNumbers.PARADOX_ENGINE || event.solveTimeMs() <= 0
                || !recorded.add(puzzle)) {
            return; // the finale is recorded from FinaleCompleted; untimed solves are skipped
        }
        save(puzzle, event.solveTimeMs());
    }

    private void onFinaleCompleted(GameEvent.FinaleCompleted event) {
        if (event.paradoxEngineMs() > 0 && recorded.add(PARADOX_ENGINE_BOARD)) {
            save(PARADOX_ENGINE_BOARD, event.paradoxEngineMs());
        }
        if (event.totalRunMs() > 0 && recorded.add(FULL_RUN_BOARD)) {
            save(FULL_RUN_BOARD, event.totalRunMs());
        }
    }

    private void save(int board, long millis) {
        Optional<Long> id = playerId.get();
        if (id.isEmpty()) {
            return; // offline guest
        }
        long player = id.get();
        executor.execute(() -> {
            try {
                sink.submit(player, board, millis);
            } catch (Throwable ignored) {
                // The database is optional; the game carries on without saving the time.
            }
        });
    }
}
