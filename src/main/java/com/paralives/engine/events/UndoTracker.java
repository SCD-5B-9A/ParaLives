package com.paralives.engine.events;

import java.util.HashSet;
import java.util.Set;

/**
 * Remembers which puzzles had an action undone this session, so a solve can report
 * {@code usedUndo} (and the NO_UNDO achievement can be judged).
 *
 * <p>The command system does not need a reference to this class: publishing
 * {@link GameEvent.CommandUndone} on the session's bus marks the puzzle, because the game screen
 * subscribes the tracker with {@link #attach(GameEventBus)}. {@link #markUndo(int)} is the
 * direct alternative.
 */
public final class UndoTracker {
    private final Set<Integer> undone = new HashSet<>();

    /** Marks puzzles automatically whenever a {@link GameEvent.CommandUndone} is published. */
    public GameEventBus.Subscription attach(GameEventBus bus) {
        return bus.subscribe(GameEvent.CommandUndone.class, event -> markUndo(event.puzzleNumber()));
    }

    public synchronized void markUndo(int puzzleNumber) {
        undone.add(puzzleNumber);
    }

    public synchronized boolean usedUndo(int puzzleNumber) {
        return undone.contains(puzzleNumber);
    }

    public synchronized void reset() {
        undone.clear();
    }
}
