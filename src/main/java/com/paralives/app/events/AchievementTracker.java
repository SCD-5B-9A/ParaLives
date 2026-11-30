package com.paralives.app.events;

import com.paralives.db.service.AchievementService;
import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.events.PuzzleNumbers;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Observer that awards achievements from puzzle events and announces them by publishing
 * {@link GameEvent.AchievementUnlocked} (the HUD shows a toast, the sound system a chime).
 * Each achievement is announced at most once per session and saved for signed-in players.
 */
public final class AchievementTracker {
    public static final String FIRST_SOLVE = "FIRST_SOLVE";
    public static final String NO_UNDO = "NO_UNDO";
    public static final String SPEEDRUN = "SPEEDRUN";
    public static final String FINALE = "FINALE";
    public static final String TEAMWORK = "TEAMWORK";
    /** A puzzle solved faster than this counts as a speedrun. */
    public static final long SPEEDRUN_MS = 60_000;

    /** Display titles, in the order they are usually earned. */
    public static final Map<String, String> TITLES = new LinkedHashMap<>();

    static {
        TITLES.put(FIRST_SOLVE, "First Steps: solve your first puzzle");
        TITLES.put(NO_UNDO, "Clean Hands: solve a puzzle without undo");
        TITLES.put(SPEEDRUN, "Swift Kings: solve a puzzle in under a minute");
        TITLES.put(TEAMWORK, "Two as One: solve all four realm puzzles");
        TITLES.put(FINALE, "Paradox Broken: defeat the alien commander");
    }

    /** Where unlocked achievements are stored (the database by default). */
    @FunctionalInterface
    public interface AchievementSink {
        void unlock(long playerId, String code);
    }

    private final Supplier<Optional<Long>> playerId;
    private final AchievementSink sink;
    private final Executor executor;
    private final Set<String> announced = new HashSet<>();
    private final Set<Integer> solvedPuzzles = new HashSet<>();
    private GameEventBus bus;

    public AchievementTracker(Supplier<Optional<Long>> playerId) {
        this(playerId, (id, code) -> new AchievementService().unlock(id, code),
                task -> Thread.ofVirtual().name("achievement-save").start(task));
    }

    public AchievementTracker(Supplier<Optional<Long>> playerId, AchievementSink sink, Executor executor) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public List<GameEventBus.Subscription> subscribe(GameEventBus eventBus) {
        this.bus = eventBus;
        return List.of(
                eventBus.subscribe(GameEvent.PuzzleSolved.class, this::onPuzzleSolved),
                eventBus.subscribe(GameEvent.FinaleCompleted.class, event -> award(FINALE)));
    }

    private void onPuzzleSolved(GameEvent.PuzzleSolved event) {
        int puzzle = event.puzzleNumber();
        if (puzzle < 1 || !solvedPuzzles.add(puzzle)) {
            return;
        }
        award(FIRST_SOLVE);
        if (!event.usedUndo()) {
            award(NO_UNDO);
        }
        if (event.solveTimeMs() > 0 && event.solveTimeMs() < SPEEDRUN_MS) {
            award(SPEEDRUN);
        }
        boolean allRealmPuzzles = true;
        for (int realmPuzzle : PuzzleNumbers.REALM_PUZZLES) {
            allRealmPuzzles &= solvedPuzzles.contains(realmPuzzle);
        }
        if (allRealmPuzzles) {
            award(TEAMWORK);
        }
    }

    private void award(String code) {
        if (!announced.add(code)) {
            return;
        }
        playerId.get().ifPresent(id -> executor.execute(() -> {
            try {
                sink.unlock(id, code);
            } catch (Throwable ignored) {
                // The database is optional; the toast still shows.
            }
        }));
        if (bus != null) {
            bus.publish(new GameEvent.AchievementUnlocked(code, TITLES.getOrDefault(code, code)));
        }
    }
}
