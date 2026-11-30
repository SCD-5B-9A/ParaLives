package com.paralives.engine.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;

/**
 * Executes {@link Command}s and remembers them so they can be undone in reverse order
 * (the Command pattern's invoker and history).
 *
 * <p>Each command can be tagged with an <em>owner</em> (in this game, the king who performed
 * it). {@link #undo(Object)} reverts that owner's most recent command, so in a co-op puzzle
 * each king undoes only their own moves. The kings act on separate parts of every puzzle
 * (King 1 the symbols, King 2 the energies, and so on), so undoing one king's move never
 * disturbs the other's.
 *
 * <p>{@link #wasUndoUsed()} reports whether anything was ever undone or reset; it feeds the
 * "solved without undo" achievement. Not thread-safe.
 */
public final class CommandHistory {
    /** Oldest commands are forgotten beyond this many, so the history cannot grow forever. */
    public static final int MAX_SIZE = 500;

    private record Entry(Object owner, Command command) {
    }

    private final Deque<Entry> done = new ArrayDeque<>();
    private boolean undoUsed;

    /** Executes {@code command} with no owner and records it. */
    public void execute(Command command) {
        execute(null, command);
    }

    /** Executes {@code command} on behalf of {@code owner} and records it. */
    public void execute(Object owner, Command command) {
        Objects.requireNonNull(command, "command");
        command.execute();
        done.push(new Entry(owner, command));
        if (done.size() > MAX_SIZE) {
            done.removeLast();
        }
    }

    /** Undoes the most recent command of any owner. */
    public Optional<Command> undo() {
        Entry entry = done.poll();
        if (entry == null) {
            return Optional.empty();
        }
        entry.command().undo();
        undoUsed = true;
        return Optional.of(entry.command());
    }

    /** Undoes {@code owner}'s most recent command. */
    public Optional<Command> undo(Object owner) {
        Iterator<Entry> iterator = done.iterator(); // newest first
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (Objects.equals(entry.owner(), owner)) {
                iterator.remove();
                entry.command().undo();
                undoUsed = true;
                return Optional.of(entry.command());
            }
        }
        return Optional.empty();
    }

    /** Undoes every recorded command, newest first, returning to the initial state. */
    public int undoAll() {
        int count = 0;
        while (!done.isEmpty()) {
            done.pop().command().undo();
            count++;
        }
        if (count > 0) {
            undoUsed = true;
        }
        return count;
    }

    public boolean canUndo() {
        return !done.isEmpty();
    }

    public boolean canUndo(Object owner) {
        return countFor(owner) > 0;
    }

    /** Number of commands {@code owner} could undo. */
    public int countFor(Object owner) {
        int count = 0;
        for (Entry entry : done) {
            if (Objects.equals(entry.owner(), owner)) {
                count++;
            }
        }
        return count;
    }

    public int size() {
        return done.size();
    }

    /** True once anything was undone (or {@link #markUndoUsed()} was called). */
    public boolean wasUndoUsed() {
        return undoUsed;
    }

    /** Records that the player took a shortcut equivalent to undo, such as restarting. */
    public void markUndoUsed() {
        undoUsed = true;
    }

    /** Forgets every command without undoing it (e.g. when a puzzle moves to a new phase). */
    public void clear() {
        done.clear();
    }
}
