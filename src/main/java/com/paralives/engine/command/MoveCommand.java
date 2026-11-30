package com.paralives.engine.command;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Moves a value into a place: a symbol into a logic-grid slot, a digit onto a combination dial,
 * a threshold onto an energy control. On {@link #execute()} it remembers what was there, and
 * {@link #undo()} puts that value back.
 *
 * <p>The design plan names {@code MoveCommand} for player movement. Walking through a realm is
 * continuous and deliberately not undoable (undoing a few pixels of walking helps nobody), so
 * in this game "move" means moving a puzzle piece or setting into a position, which is where
 * undo is genuinely useful.
 *
 * @param <T> the kind of value being moved (an enum constant, an Integer, ...)
 */
public final class MoveCommand<T> implements Command {
    private final String description;
    private final Supplier<T> reader;
    private final Consumer<T> writer;
    private final T target;
    private T previous;
    private boolean executed;

    /**
     * @param reader reads the value currently in the place
     * @param writer writes a value into the place
     * @param target the value to move in
     */
    public MoveCommand(String description, Supplier<T> reader, Consumer<T> writer, T target) {
        this.description = Objects.requireNonNull(description, "description");
        this.reader = Objects.requireNonNull(reader, "reader");
        this.writer = Objects.requireNonNull(writer, "writer");
        this.target = target;
    }

    @Override
    public void execute() {
        previous = reader.get();
        writer.accept(target);
        executed = true;
    }

    @Override
    public void undo() {
        if (executed) {
            writer.accept(previous);
            executed = false;
        }
    }

    @Override
    public String description() {
        return description;
    }

    /** True if executing would change anything (the place does not already hold the target). */
    public boolean wouldChange() {
        return !Objects.equals(reader.get(), target);
    }
}
