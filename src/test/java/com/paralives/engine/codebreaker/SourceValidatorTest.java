package com.paralives.engine.codebreaker;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceValidatorTest {
    private static String wrap(String body) {
        return """
                public class Solution {
                    public static void main(String[] args) {
                %s
                    }
                }
                """.formatted(body);
    }

    @Test
    void starterTemplateAndBruteForceArePermitted() {
        assertTrue(SourceValidator.validate(CodebreakerEngine.STARTER_TEMPLATE).isEmpty());
        assertTrue(SourceValidator.validate(wrap(
                "for (int i = 0; i < 1000; i++) { if (SecuritySystem.check(i)) System.out.println(i); }"))
                .isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "System.exit(0);",
            "Runtime.getRuntime().gc();",
            "new ProcessBuilder(\"ls\").start();",
            "java.io.File f = null;",
            "java.nio.file.Path p = null;",
            "java.net.Socket s = null;",
            "java.lang.reflect.Method m = null;",
            "Class.forName(\"Solution\");",
            "Object o = null; o.getClass().getDeclaredFields();",
            "Object o = null; o.getClass().getClassLoader();",
            "new Thread(() -> {}).start();",
            "System.getenv(\"HOME\");",
            "System.getProperty(\"user.home\");",
            "java.lang.invoke.MethodHandles.lookup();",
            "sun.misc.Unsafe u = null;"
    })
    void rejectsDangerousApisOnTheirLine(String dangerousLine) {
        List<CodeIssue> issues = SourceValidator.validate(wrap(dangerousLine));

        assertFalse(issues.isEmpty(), "expected rejection for: " + dangerousLine);
        assertEquals(3, issues.getFirst().line(), "dangerous code is on line 3");
        assertTrue(issues.getFirst().format().startsWith("Line 3: "));
    }

    @Test
    void rejectsNativeAndSetAccessibleOutsideMain() {
        String source = """
                public class Solution {
                    static native void hack();
                    public static void main(String[] args) {
                        Object field = null;
                        ((java.lang.reflect.Field) field).setAccessible(true);
                    }
                }
                """;
        List<CodeIssue> issues = SourceValidator.validate(source);

        assertTrue(issues.stream().anyMatch(issue -> issue.line() == 2 && issue.message().contains("native")));
        assertTrue(issues.stream().anyMatch(issue -> issue.line() == 5 && issue.message().contains("setAccessible")));
    }

    @Test
    void ignoresBannedWordsInsideCommentsAndStrings() {
        String source = wrap("""
                // Thread, System.exit and java.io are fine in a comment
                /* Runtime too */
                System.out.println("Thread java.net System.exit");
                char c = '"';
                """);

        assertTrue(SourceValidator.validate(source).isEmpty(), SourceValidator.validate(source).toString());
    }

    @Test
    void requiresSolutionClassAndMainMethod() {
        assertTrue(SourceValidator.validate("public class Answer { public static void main(String[] a) {} }")
                .stream().anyMatch(issue -> issue.message().contains("public class Solution")));
        assertTrue(SourceValidator.validate("public class Solution { void run() {} }")
                .stream().anyMatch(issue -> issue.message().contains("main")));
        assertTrue(SourceValidator.validate("package hack;\n" + wrap(""))
                .stream().anyMatch(issue -> issue.line() == 1 && issue.message().contains("package")));
    }

    @Test
    void rejectsEmptyAndOversizedSource() {
        assertFalse(SourceValidator.validate("   ").isEmpty());
        assertFalse(SourceValidator.validate(null).isEmpty());
        String huge = wrap("// " + "x".repeat(SourceValidator.MAX_SOURCE_LENGTH));
        assertTrue(SourceValidator.validate(huge).getFirst().message().contains("too long"));
    }

    @Test
    void maskingKeepsLineStructure() {
        String source = "a /* x\n y */ b // z\n\"s\\\"t\" c";
        String masked = SourceValidator.maskCommentsAndLiterals(source);

        assertEquals(source.length(), masked.length());
        assertEquals(source.chars().filter(ch -> ch == '\n').count(),
                masked.chars().filter(ch -> ch == '\n').count());
        assertFalse(masked.contains("x"));
        assertFalse(masked.contains("z"));
        assertTrue(masked.contains("b"));
        assertTrue(masked.endsWith(" c"));
    }
}
