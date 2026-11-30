package com.paralives.engine.command;

/**
 * Command pattern: one reversible player action.
 *
 * <p>{@link #execute()} applies the action and {@link #undo()} restores exactly the state
 * from before it. Commands are executed through a {@link CommandHistory}, which records them
 * so they can be undone in reverse order.
 */
public interface Command {
    /** Applies the action. */
    void execute();

    /** Reverts the action, restoring the state from just before {@link #execute()}. */
    void undo();

    /** Short human-readable label, e.g. "Send dot" or "Place Moon in slot 1". */
    String description();
}
