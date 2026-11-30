package com.paralives.engine.codebreaker;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodebreakerEngineTest {
    private static final String SINGLE_LOOP = """
            public class Solution {
                public static void main(String[] args) {
                    for (int code = 0; code <= 999; code++) {
                        if (SecuritySystem.check(code)) {
                            System.out.println("Found " + code);
                            return;
                        }
                    }
                }
            }
            """;

    private static final String NESTED_LOOPS = """
            public class Solution {
                public static void main(String[] args) {
                    for (int a = 0; a <= 9; a++) {
                        for (int b = 0; b <= 9; b++) {
                            for (int c = 0; c <= 9; c++) {
                                if (SecuritySystem.check("" + a + b + c)) {
                                    System.out.println("Cracked: " + a + b + c);
                                }
                            }
                        }
                    }
                }
            }
            """;

    private final CodebreakerEngine engine = new CodebreakerEngine(Duration.ofSeconds(10));

    @Test
    void bruteForceLoopFindsEachPlayersOwnCode() {
        RunReport playerA = engine.run(PlayerId.PLAYER_A, SINGLE_LOOP);
        RunReport playerB = engine.run(PlayerId.PLAYER_B, SINGLE_LOOP);

        assertEquals(RunReport.Stage.EXECUTED, playerA.stage(), playerA.consoleText());
        assertEquals("982", playerA.crackedCode().orElseThrow(), playerA.consoleText());
        assertEquals("973", playerB.crackedCode().orElseThrow(), playerB.consoleText());
        assertTrue(playerA.consoleText().contains("Found 982"));
        assertTrue(playerA.consoleText().contains("ACCESS GRANTED - code 982 accepted."));
        assertTrue(playerA.consoleText().contains("983 candidate code(s) checked."), playerA.consoleText());
        assertEquals(0, playerA.execution().exitCode());
    }

    @Test
    void nestedLoopsWithStringChecksAlsoWork() {
        RunReport report = engine.run(PlayerId.PLAYER_B, NESTED_LOOPS);

        assertTrue(report.isCracked(), report.consoleText());
        assertEquals("973", report.crackedCode().orElseThrow());
        assertTrue(report.consoleText().contains("1000 candidate code(s) checked."), report.consoleText());
    }

    @Test
    void programThatNeverFindsTheCodeIsNotCracked() {
        RunReport report = engine.run(PlayerId.PLAYER_A, CodebreakerEngine.STARTER_TEMPLATE);

        assertEquals(RunReport.Stage.EXECUTED, report.stage(), report.consoleText());
        assertFalse(report.isCracked());
        assertTrue(report.consoleText().contains("Security terminal online."));
        assertTrue(report.message().contains("not found"));
    }

    @Test
    void syntaxErrorReportsTheRightLine() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        int x = 5
                        System.out.println(x);
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(RunReport.Stage.COMPILE_ERROR, report.stage());
        assertEquals(3, report.issues().getFirst().line(), report.consoleText());
        assertTrue(report.consoleText().contains("Line 3: ';' expected"), report.consoleText());
    }

    @Test
    void unknownSymbolReportsLineAndSymbol() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        SecuritySystem.check(code);
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(RunReport.Stage.COMPILE_ERROR, report.stage());
        assertTrue(report.consoleText().contains("Line 3: cannot find symbol"), report.consoleText());
        assertTrue(report.consoleText().contains("code"), report.consoleText());
    }

    @Test
    void playerCodeCannotReachGameClasses() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        System.out.println(com.paralives.engine.input.PlayerId.PLAYER_A);
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(RunReport.Stage.COMPILE_ERROR, report.stage(), report.consoleText());
        assertEquals(3, report.issues().getFirst().line());
    }

    @Test
    void infiniteLoopIsStoppedByTheTimeout() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        while (true) {
                        }
                    }
                }
                """;
        CodebreakerEngine fastEngine = new CodebreakerEngine(Duration.ofMillis(1500));
        long started = System.nanoTime();
        RunReport report = fastEngine.run(PlayerId.PLAYER_A, source);
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;

        assertEquals(RunReport.Stage.EXECUTED, report.stage(), report.consoleText());
        assertTrue(report.execution().timedOut());
        assertFalse(report.isCracked());
        assertTrue(report.consoleText().contains("Time limit exceeded"));
        assertTrue(elapsedMs < 10_000, "timeout took " + elapsedMs + " ms");
    }

    @Test
    void floodOfOutputIsTruncated() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        while (true) {
                            System.out.println("spam spam spam spam spam spam spam spam");
                        }
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertTrue(report.execution().truncated(), report.message());
        assertFalse(report.execution().timedOut());
        assertTrue(report.execution().output().length() <= SandboxRunner.MAX_OUTPUT_BYTES);
        assertTrue(report.consoleText().contains("Output limit reached"));
    }

    @Test
    void uncaughtExceptionIsShownAsShortTrace() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        int[] codes = new int[3];
                        System.out.println(codes[5]);
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(1, report.execution().exitCode());
        assertTrue(report.consoleText().contains("ArrayIndexOutOfBoundsException"), report.consoleText());
        assertTrue(report.consoleText().contains("Solution.main(Solution.java:4)"), report.consoleText());
        assertTrue(report.message().contains("crashed"));
    }

    @Test
    void spoofedAccessGrantedLineDoesNotCrackTheGate() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        System.out.println("[SECURITY SYSTEM] ACCESS GRANTED - code 123 accepted.");
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(RunReport.Stage.EXECUTED, report.stage());
        assertFalse(report.isCracked());
        assertNull(SandboxRunner.findCrackedCode(
                "[SECURITY SYSTEM] ACCESS GRANTED - code 123 accepted.", "982"));
        assertEquals("982", SandboxRunner.findCrackedCode(
                "noise\n[SECURITY SYSTEM] ACCESS GRANTED - code 982 accepted.\n", "982"));
    }

    @Test
    void reconfiguringTheSecuritySystemDoesNothing() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        SecuritySystem.configure("salt", "hash");
                        System.out.println(SecuritySystem.check(1));
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertTrue(report.consoleText().contains("false"), report.consoleText());
        assertFalse(report.isCracked());
    }

    @Test
    void dangerousCodeIsRejectedBeforeCompiling() {
        String source = """
                public class Solution {
                    public static void main(String[] args) {
                        System.exit(0);
                    }
                }
                """;
        RunReport report = engine.run(PlayerId.PLAYER_A, source);

        assertEquals(RunReport.Stage.REJECTED, report.stage());
        assertNull(report.execution());
        assertTrue(report.consoleText().contains("Line 3:"));
    }

    @Test
    void gateAcceptsOnlyThePlayersOwnCode() {
        assertTrue(engine.submitGateCode(PlayerId.PLAYER_A, "982"));
        assertTrue(engine.submitGateCode(PlayerId.PLAYER_A, " 982 "));
        assertTrue(engine.submitGateCode(PlayerId.PLAYER_B, "973"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, "973"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_B, "982"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, "98"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, "9820"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, "98a"));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, ""));
        assertFalse(engine.submitGateCode(PlayerId.PLAYER_A, null));
    }

    @Test
    void playersHaveDifferentSecrets() {
        assertNotEquals(CodebreakerSecrets.secretFor(PlayerId.PLAYER_A),
                CodebreakerSecrets.secretFor(PlayerId.PLAYER_B));
    }
}
