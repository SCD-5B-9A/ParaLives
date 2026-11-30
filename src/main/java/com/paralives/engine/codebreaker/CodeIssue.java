package com.paralives.engine.codebreaker;

import java.util.Objects;

/**
 * A problem found in the player's source, either by static validation or by the Java compiler.
 * Line and column are 1-based positions in the player's own source; 0 means "not tied to a line".
 */
public record CodeIssue(long line, long column, String message) {
    /**
     * Clamps negative line and column numbers to 0.
     * @throws NullPointerException if {@code message} is null
     */
    public CodeIssue {
        Objects.requireNonNull(message, "message");
        line = Math.max(0, line);
        column = Math.max(0, column);
    }

    /** Formats the issue the way the terminal console shows it, for example {@code "Line 4: ';' expected"}. */
    public String format() {
        return line > 0 ? "Line " + line + ": " + message : message;
    }
}
