package com.paralives.engine.codebreaker;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Static checks run on the player's source before it is compiled.
 *
 * <p>This is a prototype-level safety net, not a security boundary on its own: the program
 * also runs in a separate, memory-limited JVM with a timeout and no access to game classes.
 * The checks block the obvious ways to touch the file system, network, processes, threads,
 * reflection or the JVM itself.</p>
 */
public final class SourceValidator {
    /** Maximum accepted source length in characters. */
    public static final int MAX_SOURCE_LENGTH = 20_000;

    private record Rule(Pattern pattern, String label, String reason) {
    }

    private static final List<Rule> RULES = List.of(
            rule("System\\s*\\.\\s*exit\\b", "System.exit", "the terminal cannot be shut down"),
            rule("\\bRuntime\\b", "Runtime", "JVM and process control"),
            rule("\\bProcess(Builder|Handle)?\\b", "Process", "starting other programs"),
            rule("\\bjava\\s*\\.\\s*io\\b", "java.io", "file and stream access"),
            rule("\\bjava\\s*\\.\\s*nio\\b", "java.nio", "file access"),
            rule("\\bjava\\s*\\.\\s*net\\b", "java.net", "network access"),
            rule("\\bjava\\s*\\.\\s*lang\\s*\\.\\s*reflect\\b", "java.lang.reflect", "reflection"),
            rule("\\bjava\\s*\\.\\s*lang\\s*\\.\\s*invoke\\b", "java.lang.invoke", "reflection"),
            rule("\\bClass\\s*\\.\\s*forName\\b", "Class.forName", "reflection"),
            rule("\\bsetAccessible\\b", "setAccessible", "reflection"),
            rule("\\bgetDeclared\\w*", "getDeclared...", "reflection"),
            rule("ClassLoader", "ClassLoader", "loading classes"),
            rule("\\bThread\\w*", "Thread", "threads"),
            rule("\\b(Executor\\w*|ForkJoin\\w*|CompletableFuture)\\b", "concurrency API", "threads"),
            rule("System\\s*\\.\\s*getenv\\b", "System.getenv", "reading the environment"),
            rule("System\\s*\\.\\s*(getProperty|getProperties|setProperty|clearProperty)\\b",
                    "System properties", "reading JVM settings"),
            rule("System\\s*\\.\\s*(load|loadLibrary|setIn|setOut|setErr|console)\\b",
                    "System internals", "JVM internals"),
            rule("\\bnative\\b", "native", "native code"),
            rule("\\bUnsafe\\b", "Unsafe", "JVM internals"),
            rule("\\bModuleLayer\\b", "ModuleLayer", "JVM internals"));

    private static final Pattern PACKAGE_DECLARATION = Pattern.compile("(?m)^\\s*package\\s+[\\w.]+\\s*;");
    private static final Pattern SOLUTION_CLASS = Pattern.compile("\\bpublic\\s+(final\\s+)?class\\s+Solution\\b");
    private static final Pattern MAIN_METHOD = Pattern.compile("\\bstatic\\b[^;{}()]*\\bvoid\\s+main\\s*\\(");

    private SourceValidator() {
    }

    private static Rule rule(String regex, String label, String reason) {
        return new Rule(Pattern.compile(regex), label, reason);
    }

    /**
     * Validates the player's source and returns every problem found, in source order.
     * An empty list means the source may be compiled.
     */
    public static List<CodeIssue> validate(String source) {
        List<CodeIssue> issues = new ArrayList<>();
        if (source == null || source.isBlank()) {
            issues.add(new CodeIssue(0, 0, "The terminal is empty. Write a Solution class first."));
            return issues;
        }
        if (source.length() > MAX_SOURCE_LENGTH) {
            issues.add(new CodeIssue(0, 0, "Program is too long (" + source.length()
                    + " characters). The limit is " + MAX_SOURCE_LENGTH + "."));
            return issues;
        }

        String masked = maskCommentsAndLiterals(source);
        Set<String> seen = new LinkedHashSet<>();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(masked);
            while (matcher.find()) {
                long line = lineOf(masked, matcher.start());
                if (seen.add(rule.label() + "@" + line)) {
                    issues.add(new CodeIssue(line, columnOf(masked, matcher.start()),
                            "'" + rule.label() + "' is not allowed in the security terminal ("
                                    + rule.reason() + ")."));
                }
            }
        }

        Matcher packageMatcher = PACKAGE_DECLARATION.matcher(masked);
        if (packageMatcher.find()) {
            issues.add(new CodeIssue(lineOf(masked, packageMatcher.start()), 1,
                    "Remove the package declaration. The terminal runs Solution in the default package."));
        }
        if (!SOLUTION_CLASS.matcher(masked).find()) {
            issues.add(new CodeIssue(0, 0,
                    "Your program must declare 'public class Solution'."));
        } else if (!MAIN_METHOD.matcher(masked).find()) {
            issues.add(new CodeIssue(0, 0,
                    "Solution needs a 'public static void main(String[] args)' method."));
        }

        issues.sort((left, right) -> Long.compare(left.line(), right.line()));
        return issues;
    }

    /**
     * Replaces comments and the contents of string, text-block and char literals with spaces,
     * keeping newlines so that offsets still map to the same line and column.
     */
    static String maskCommentsAndLiterals(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int length = source.length();
        int i = 0;
        while (i < length) {
            char c = source.charAt(i);
            char next = i + 1 < length ? source.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                while (i < length && source.charAt(i) != '\n') {
                    out.append(' ');
                    i++;
                }
            } else if (c == '/' && next == '*') {
                out.append("  ");
                i += 2;
                while (i < length && !(source.charAt(i) == '*' && i + 1 < length && source.charAt(i + 1) == '/')) {
                    out.append(blank(source.charAt(i)));
                    i++;
                }
                if (i < length) {
                    out.append("  ");
                    i += 2;
                }
            } else if (source.startsWith("\"\"\"", i)) {
                out.append("\"\"\"");
                i += 3;
                while (i < length && !source.startsWith("\"\"\"", i)) {
                    if (source.charAt(i) == '\\' && i + 1 < length) {
                        out.append(' ').append(blank(source.charAt(i + 1)));
                        i += 2;
                    } else {
                        out.append(blank(source.charAt(i)));
                        i++;
                    }
                }
                if (i < length) {
                    out.append("\"\"\"");
                    i += 3;
                }
            } else if (c == '"' || c == '\'') {
                char quote = c;
                out.append(quote);
                i++;
                while (i < length && source.charAt(i) != quote && source.charAt(i) != '\n') {
                    if (source.charAt(i) == '\\' && i + 1 < length) {
                        out.append("  ");
                        i += 2;
                    } else {
                        out.append(' ');
                        i++;
                    }
                }
                if (i < length && source.charAt(i) == quote) {
                    out.append(quote);
                    i++;
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static char blank(char c) {
        return c == '\n' || c == '\r' ? c : ' ';
    }

    private static long lineOf(String text, int offset) {
        long line = 1;
        for (int i = 0; i < offset; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private static long columnOf(String text, int offset) {
        int lineStart = text.lastIndexOf('\n', offset - 1) + 1;
        return offset - lineStart + 1L;
    }
}
