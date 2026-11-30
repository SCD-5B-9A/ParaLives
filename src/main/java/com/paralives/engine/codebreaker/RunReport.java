package com.paralives.engine.codebreaker;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the terminal UI needs after the player presses Run.
 *
 * @param stage     how far the program got
 * @param issues    validation or compile problems (empty when it ran)
 * @param execution run outcome, present only when {@code stage == EXECUTED}
 * @param message   short status line for the UI
 */
public record RunReport(Stage stage, List<CodeIssue> issues, ExecutionResult execution, String message) {
    /** How far a run got through the validate, compile and execute pipeline. */
    public enum Stage {
        /** Static checks rejected the source; it was not compiled. */
        REJECTED,
        /** The Java compiler reported errors. */
        COMPILE_ERROR,
        /** The program compiled and ran (it may still have failed, timed out or not found the code). */
        EXECUTED,
        /** The terminal itself failed (for example, the sandbox JVM could not start). */
        ENGINE_ERROR
    }

    /**
     * Normalises null {@code issues} to an empty list (copied immutably) and a null {@code message} to
     * the empty string.
     * @throws NullPointerException if {@code stage} is null
     */
    public RunReport {
        Objects.requireNonNull(stage, "stage");
        issues = List.copyOf(Objects.requireNonNullElse(issues, List.of()));
        message = Objects.requireNonNullElse(message, "");
    }

    /** True if the program ran and found the secret code. */
    public boolean isCracked() {
        return execution != null && execution.isCracked();
    }

    /** The code the program found, or empty if it never ran or did not find it. */
    public Optional<String> crackedCode() {
        return execution == null ? Optional.empty() : execution.cracked();
    }

    /** Full text for the terminal's output console. */
    public String consoleText() {
        StringBuilder text = new StringBuilder();
        switch (stage) {
            case REJECTED -> {
                text.append("SECURITY TERMINAL REJECTED THE PROGRAM\n\n");
                issues.forEach(issue -> text.append(issue.format()).append('\n'));
            }
            case COMPILE_ERROR -> {
                text.append("COMPILATION FAILED\n\n");
                issues.forEach(issue -> text.append(issue.format()).append('\n'));
            }
            case ENGINE_ERROR -> text.append("TERMINAL ERROR\n\n").append(message).append('\n');
            case EXECUTED -> {
                text.append(execution.output());
                if (!execution.output().isEmpty() && !execution.output().endsWith("\n")) {
                    text.append('\n');
                }
                if (execution.truncated()) {
                    text.append("\n[TERMINAL] Output limit reached (")
                            .append(SandboxRunner.MAX_OUTPUT_BYTES / 1024)
                            .append(" KB). The program was stopped.\n");
                }
                if (execution.timedOut()) {
                    text.append("\n[TERMINAL] Time limit exceeded. The program was stopped "
                            + "(is there an infinite loop?).\n");
                }
                text.append("\n[TERMINAL] ").append(message).append('\n');
            }
        }
        return text.toString();
    }
}
