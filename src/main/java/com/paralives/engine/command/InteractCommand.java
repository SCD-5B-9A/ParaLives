package com.paralives.engine.command;

import java.util.Objects;

/**
 * A player pressing a control on a puzzle, such as sending a Morse dot or clearing the
 * signal. It is defined by an action and its inverse.
 *
 * <p>The design plan names {@code InteractCommand} for "the player interacts with an object".
 * In this game every interaction happens on a puzzle's controls, so this class models exactly
 * that: the action and the code that undoes it. Actions whose effect is "put a value in a
 * place" are better expressed as a {@link MoveCommand}, which captures the old value itself.
 */
public final class InteractCommand implements Command {
    private final String description;
    private final Runnable action;
    private final Runnable inverse;

    public InteractCommand(String description, Runnable action, Runnable inverse) {
        this.description = Objects.requireNonNull(description, "description");
        this.action = Objects.requireNonNull(action, "action");
        this.inverse = Objects.requireNonNull(inverse, "inverse");
    }

    @Override
    public void execute() {
        action.run();
    }

    @Override
    public void undo() {
        inverse.run();
    }

    @Override
    public String description() {
        return description;
    }
}
