package com.paralives.engine.codebreaker;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs a compiled player program in a separate, memory-limited JVM with a time limit.
 *
 * <p>This is a prototype-level sandbox: isolation comes from the separate process, the
 * restricted classpath, the static {@link SourceValidator} checks, the memory cap, the
 * output cap and the timeout. It is not a hardened security boundary.</p>
 */
final class SandboxRunner {
    /** Output captured from the player's program is capped at 64 KB. */
    static final int MAX_OUTPUT_BYTES = 64 * 1024;

    private static final Pattern ACCESS_GRANTED = Pattern.compile(
            Pattern.quote(SandboxSources.ACCESS_GRANTED_PREFIX) + "(\\d{3}) accepted\\.");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Duration timeout;

    SandboxRunner(Duration timeout) {
        this.timeout = Objects.requireNonNull(timeout, "timeout");
    }

    ExecutionResult run(Path classesDir, String secretCode) throws IOException {
        String salt = HexFormat.of().formatHex(randomBytes(16));
        String hash = sha256(salt + ":" + secretCode);

        ProcessBuilder builder = new ProcessBuilder(List.of(
                javaExecutable(),
                "-Xmx64m",
                "-Xss1m",
                "-XX:+UseSerialGC",
                "-XX:TieredStopAtLevel=1",
                "-XX:-UsePerfData",
                "-XX:+DisableAttachMechanism",
                "-Djava.awt.headless=true",
                "-Dfile.encoding=UTF-8",
                "-Dstdout.encoding=UTF-8",
                "-cp", classesDir.toAbsolutePath().toString(),
                SandboxSources.LAUNCHER_CLASS));
        builder.directory(classesDir.toFile());
        builder.redirectErrorStream(true);

        long started = System.nanoTime();
        Process process = builder.start();
        CappedCollector collector = new CappedCollector(process.getInputStream(), process);
        Thread reader = Thread.ofPlatform().daemon().name("paralives-sandbox-output").start(collector);

        boolean timedOut = false;
        try (OutputStream stdin = process.getOutputStream()) {
            stdin.write((salt + "\n" + hash + "\n").getBytes(StandardCharsets.UTF_8));
            stdin.flush();
        } catch (IOException ignored) {
            // The program may already have exited; its output still tells the story.
        }

        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                timedOut = !collector.isTruncated();
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
            }
            reader.join(2_000);
        } catch (InterruptedException exception) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while running the program", exception);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        String output = collector.text();
        boolean truncated = collector.isTruncated();
        int exitCode = (timedOut || truncated) ? -1 : safeExitValue(process);
        return new ExecutionResult(exitCode, output, timedOut, truncated, durationMs,
                findCrackedCode(output, secretCode));
    }

    /**
     * Returns {@code secretCode} when the output contains an ACCESS GRANTED line for exactly
     * that code. Lines the player printed themselves with a different code are ignored, so
     * spoofing the message cannot unlock anything.
     */
    static String findCrackedCode(String output, String secretCode) {
        if (output == null || secretCode == null) {
            return null;
        }
        Matcher matcher = ACCESS_GRANTED.matcher(output);
        while (matcher.find()) {
            if (matcher.group(1).equals(secretCode)) {
                return secretCode;
            }
        }
        return null;
    }

    static String javaExecutable() {
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString();
    }

    private static int safeExitValue(Process process) {
        try {
            return process.exitValue();
        } catch (IllegalThreadStateException exception) {
            return -1;
        }
    }

    private static byte[] randomBytes(int count) {
        byte[] bytes = new byte[count];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    /** Drains the process output, keeping the first {@link #MAX_OUTPUT_BYTES} and stopping the process past that. */
    private static final class CappedCollector implements Runnable {
        private final InputStream input;
        private final Process process;
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private volatile boolean truncated;

        CappedCollector(InputStream input, Process process) {
            this.input = input;
            this.process = process;
        }

        @Override
        public void run() {
            byte[] chunk = new byte[8192];
            try (input) {
                int read;
                while ((read = input.read(chunk)) != -1) {
                    synchronized (buffer) {
                        int room = MAX_OUTPUT_BYTES - buffer.size();
                        if (read > room) {
                            buffer.write(chunk, 0, Math.max(0, room));
                            truncated = true;
                            process.destroyForcibly();
                            return;
                        }
                        buffer.write(chunk, 0, read);
                    }
                }
            } catch (IOException ignored) {
                // Stream closes when the process is killed.
            }
        }

        boolean isTruncated() {
            return truncated;
        }

        String text() {
            synchronized (buffer) {
                return buffer.toString(StandardCharsets.UTF_8);
            }
        }
    }
}
