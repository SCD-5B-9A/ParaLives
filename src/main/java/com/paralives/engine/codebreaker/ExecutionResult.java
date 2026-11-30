package com.paralives.engine.codebreaker;

import java.util.Objects;
import java.util.Optional;

/**
 * Outcome of running a compiled player program in the sandbox JVM.
 *
 * @param exitCode      process exit code (-1 when the process was killed)
 * @param output        merged stdout/stderr, capped at {@link SandboxRunner#MAX_OUTPUT_BYTES}
 * @param timedOut      true when the program was stopped because it exceeded the time limit
 * @param truncated     true when output hit the cap and the program was stopped
 * @param durationMs    wall-clock time including JVM start-up
 * @param crackedCode   the verified secret code when the program found it, else {@code null}
 */
public record ExecutionResult(int exitCode,
                              String output,
                              boolean timedOut,
                              boolean truncated,
                              long durationMs,
                              String crackedCode) {
    public ExecutionResult {
        output = Objects.requireNonNullElse(output, "");
    }

    public boolean isCracked() {
        return crackedCode != null;
    }

    public Optional<String> cracked() {
        return Optional.ofNullable(crackedCode);
    }
}
