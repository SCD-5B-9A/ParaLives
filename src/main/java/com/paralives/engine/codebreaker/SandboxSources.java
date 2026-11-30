package com.paralives.engine.codebreaker;

/**
 * Java sources compiled next to the player's {@code Solution.java}. They live in the
 * default package so that player code can call {@code SecuritySystem.check(...)} without imports.
 *
 * <p>{@code SecuritySystem} never sees the secret itself: the launcher reads a random salt and
 * {@code SHA-256(salt + ":" + code)} from stdin before the player's program starts, and each
 * guess is hashed and compared.</p>
 */
final class SandboxSources {
    static final String SOLUTION_CLASS = "Solution";
    static final String SECURITY_SYSTEM_CLASS = "SecuritySystem";
    static final String LAUNCHER_CLASS = "ParalivesSandboxLauncher";

    /** Exact prefix of the line printed when a guess is correct; the game parses it. */
    static final String ACCESS_GRANTED_PREFIX = "[SECURITY SYSTEM] ACCESS GRANTED - code ";

    static final String SECURITY_SYSTEM_SOURCE = """
            import java.nio.charset.StandardCharsets;
            import java.security.MessageDigest;
            import java.util.HexFormat;

            /** Alien security terminal. Call SecuritySystem.check(code) to test a 3-digit code. */
            public final class SecuritySystem {
                private static String salt;
                private static String expectedHash;
                private static boolean configured;
                private static long attempts;

                private SecuritySystem() {
                }

                static void configure(String saltValue, String hashValue) {
                    if (configured) {
                        return;
                    }
                    salt = saltValue;
                    expectedHash = hashValue;
                    configured = true;
                }

                static long attempts() {
                    return attempts;
                }

                /** Returns true only when code is the terminal's secret 3-digit code (0 to 999). */
                public static boolean check(int code) {
                    attempts++;
                    if (!configured || code < 0 || code > 999) {
                        return false;
                    }
                    String candidate = String.format("%03d", code);
                    if (sha256(salt + ":" + candidate).equals(expectedHash)) {
                        System.out.println("[SECURITY SYSTEM] ACCESS GRANTED - code " + candidate + " accepted.");
                        System.out.flush();
                        return true;
                    }
                    return false;
                }

                /** Same as check(int), for codes written as text such as "042". */
                public static boolean check(String code) {
                    if (code == null || !code.trim().matches("\\\\d{1,3}")) {
                        attempts++;
                        return false;
                    }
                    return check(Integer.parseInt(code.trim()));
                }

                private static String sha256(String value) {
                    try {
                        MessageDigest digest = MessageDigest.getInstance("SHA-256");
                        return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
                    } catch (Exception exception) {
                        throw new IllegalStateException("Security terminal failure", exception);
                    }
                }
            }
            """;

    static final String LAUNCHER_SOURCE = """
            import java.io.BufferedReader;
            import java.io.InputStreamReader;
            import java.nio.charset.StandardCharsets;

            public final class ParalivesSandboxLauncher {
                private static final int MAX_TRACE_FRAMES = 8;

                private ParalivesSandboxLauncher() {
                }

                public static void main(String[] args) throws Exception {
                    BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
                    String salt = in.readLine();
                    String hash = in.readLine();
                    SecuritySystem.configure(salt, hash);

                    int exitCode = 0;
                    try {
                        Solution.main(new String[0]);
                    } catch (Throwable throwable) {
                        exitCode = 1;
                        System.out.flush();
                        System.out.println("Exception in Solution: " + throwable);
                        StackTraceElement[] frames = throwable.getStackTrace();
                        int shown = 0;
                        for (StackTraceElement frame : frames) {
                            if (frame.getClassName().startsWith("ParalivesSandboxLauncher")) {
                                break;
                            }
                            if (shown++ >= MAX_TRACE_FRAMES) {
                                System.out.println("    ...");
                                break;
                            }
                            System.out.println("    at " + frame);
                        }
                    }
                    System.out.flush();
                    System.out.println("[SECURITY SYSTEM] Session ended - "
                            + SecuritySystem.attempts() + " candidate code(s) checked.");
                    System.out.flush();
                    System.exit(exitCode);
                }
            }
            """;

    private SandboxSources() {
    }
}
