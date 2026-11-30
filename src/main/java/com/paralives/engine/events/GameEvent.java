package com.paralives.engine.events;

import com.paralives.engine.input.PlayerId;

/**
 * Something that happened in the game, published on the {@link GameEventBus}.
 *
 * <p>Producers (puzzles, realms, the switch system) publish events without knowing who listens;
 * consumers (sound, leaderboard, achievements, HUD) subscribe to the types they care about.
 * Puzzle numbers follow the design document: 1 Transmission, 2 Combination, 3 Codebreaker,
 * 4 Twin Clockwork, 5 Paradox Engine.
 */
public sealed interface GameEvent permits
        GameEvent.PuzzleStarted,
        GameEvent.PuzzleSolved,
        GameEvent.PuzzleReset,
        GameEvent.DoorOpened,
        GameEvent.GateReached,
        GameEvent.DimensionSwitched,
        GameEvent.TimerTick,
        GameEvent.GamePaused,
        GameEvent.CommandUndone,
        GameEvent.AchievementUnlocked,
        GameEvent.FinaleCompleted,
        GameEvent.CrossEffectFired {

    /** A king opened a puzzle for the first time this session. */
    record PuzzleStarted(int puzzleNumber, PlayerId player) implements GameEvent {
    }

    /** A puzzle was solved; {@code solveTimeMs} excludes time spent paused (-1 if unknown). */
    record PuzzleSolved(int puzzleNumber, PlayerId player, long solveTimeMs, boolean usedUndo)
            implements GameEvent {
    }

    /** A puzzle's progress was reset (Restart Puzzle, or a mistake that resets a stage). */
    record PuzzleReset(int puzzleNumber) implements GameEvent {
    }

    /** A guard or gate stopped blocking the way in {@code realmOwner}'s realm. */
    record DoorOpened(String checkpointId, PlayerId realmOwner) implements GameEvent {
    }

    /** A king reached the end-of-realm gate. */
    record GateReached(PlayerId player) implements GameEvent {
    }

    /** Single-player: control moved from one king (realm) to the other. */
    record DimensionSwitched(PlayerId from, PlayerId to, String strategyName) implements GameEvent {
    }

    /** Roughly once a second while playing (not while paused). */
    record TimerTick(long elapsedMs) implements GameEvent {
    }

    /** The game was paused or resumed. */
    record GamePaused(boolean paused) implements GameEvent {
    }

    /** A player undid an action with the command history. */
    record CommandUndone(int puzzleNumber, String description) implements GameEvent {
    }

    /** An achievement was earned (codes such as FIRST_SOLVE, NO_UNDO, SPEEDRUN). */
    record AchievementUnlocked(String code, String title) implements GameEvent {
    }

    /**
     * A king used an object in their realm that changed the other realm (e.g. a lever in
     * Realm 1 revealed a path in Realm 2). {@code remote} is true when it was triggered on the
     * partner's laptop.
     */
    record CrossEffectFired(String effectId, String effectName, PlayerId triggeredBy,
                            PlayerId targetRealm, boolean remote) implements GameEvent {
    }

    /** The Paradox Engine was beaten. */
    record FinaleCompleted(long paradoxEngineMs, long totalRunMs) implements GameEvent {
    }
}
