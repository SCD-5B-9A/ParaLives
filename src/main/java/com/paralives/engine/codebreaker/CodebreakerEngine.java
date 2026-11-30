package com.paralives.engine.codebreaker;

import com.paralives.engine.input.PlayerId;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Entry point for Puzzle 3, "The Codebreaker".
 *
 * <p>The player writes a Java {@code Solution} class that brute-forces the gate's 3-digit code
 * through {@code SecuritySystem.check(code)}. {@link #run} validates, compiles and runs it in a
 * separate JVM; when the program finds the code, the player types it into the gate, which
 * {@link #submitGateCode} verifies. Each player has a different code (see {@code CodebreakerSecrets}).</p>
 *
 * <p>{@link #run} blocks while compiling and running, so call it off the Swing event thread.</p>
 */
public final class CodebreakerEngine {
    /** Wall-clock limit for one run of the player's program, including JVM start-up. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    /** Code shown in the terminal when it opens. It explains the API but does not solve the puzzle. */
    public static final String STARTER_TEMPLATE = """
            public class Solution {
                public static void main(String[] args) {
                    // The gate is locked by a secret 3-digit code (000 to 999).
                    //
                    // The terminal gives you one tool:
                    //     SecuritySystem.check(int code)
                    // It returns true only when 'code' is the secret code.
                    //
                    // Write a program that finds the code, then type it into the gate.
                    System.out.println("Security terminal online.");
                }
            }
            """;

    private final SandboxCompiler compiler = new SandboxCompiler();
    private final SandboxRunner runner;

    /** Creates an engine with the {@linkplain #DEFAULT_TIMEOUT default time limit}. */
    public CodebreakerEngine() {
        this(DEFAULT_TIMEOUT);
    }

    /**
     * Creates an engine whose runs are stopped after {@code timeout}.
     * @throws IllegalArgumentException if {@code timeout} is zero or negative
     */
    public CodebreakerEngine(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        this.runner = new SandboxRunner(timeout);
    }

    /** Validates, compiles and runs {@code source} against {@code playerId}'s security code. */
    public RunReport run(PlayerId playerId, String source) {
        Objects.requireNonNull(playerId, "playerId");
        List<CodeIssue> problems = SourceValidator.validate(source);
        if (!problems.isEmpty()) {
            return new RunReport(RunReport.Stage.REJECTED, problems, null,
                    problems.size() + " problem(s) found. Fix them and press Run again.");
        }

        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("paralives-codebreaker-");
            SandboxCompiler.Result compiled = compiler.compile(source, workDir);
            if (!compiled.success()) {
                return new RunReport(RunReport.Stage.COMPILE_ERROR, compiled.issues(), null,
                        compiled.issues().size() + " compile error(s).");
            }
            ExecutionResult result = runner.run(compiled.classesDir(), CodebreakerSecrets.secretFor(playerId));
            return new RunReport(RunReport.Stage.EXECUTED, List.of(), result, statusLine(result));
        } catch (IOException | RuntimeException exception) {
            return new RunReport(RunReport.Stage.ENGINE_ERROR, List.of(), null,
                    "Could not run the program: " + exception.getMessage());
        } finally {
            deleteQuietly(workDir);
        }
    }

    /** Returns true when {@code input} is exactly {@code playerId}'s 3-digit code (surrounding spaces allowed). */
    public boolean submitGateCode(PlayerId playerId, String input) {
        Objects.requireNonNull(playerId, "playerId");
        return isWellFormedCode(input) && input.trim().equals(CodebreakerSecrets.secretFor(playerId));
    }

    /** Returns true when {@code input} has the gate's format: exactly three digits. */
    public static boolean isWellFormedCode(String input) {
        return input != null && input.trim().matches("\\d{3}");
    }

    private static String statusLine(ExecutionResult result) {
        if (result.isCracked()) {
            return "Code found: " + result.crackedCode() + ". Enter it into the gate to pass.";
        }
        if (result.timedOut()) {
            return "Program stopped after the time limit (" + result.durationMs() + " ms).";
        }
        if (result.truncated()) {
            return "Program stopped: too much output.";
        }
        if (result.exitCode() != 0) {
            return "Program crashed (exit code " + result.exitCode() + ").";
        }
        return "Program finished in " + result.durationMs() + " ms, but the code was not found.";
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                    Files.deleteIfExists(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
            // Leftover temp files are harmless; the OS cleans its temp folder.
        }
    }
}
