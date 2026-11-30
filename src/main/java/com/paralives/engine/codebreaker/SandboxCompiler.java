package com.paralives.engine.codebreaker;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Compiles the player's {@code Solution} together with the sandbox's {@code SecuritySystem}
 * and launcher, using the JDK's in-process compiler.
 *
 * <p>The compile classpath is set to the sandbox's own output folder, so player code cannot
 * reference game classes such as {@code com.paralives...}.</p>
 */
final class SandboxCompiler {
    /** Result of a compilation; {@code classesDir} is set only when it succeeded. */
    record Result(boolean success, List<CodeIssue> issues, Path classesDir) {
        Result {
            issues = List.copyOf(issues);
        }
    }

    Result compile(String playerSource, Path workDir) throws IOException {
        Objects.requireNonNull(playerSource, "playerSource");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return new Result(false, List.of(new CodeIssue(0, 0,
                    "The security terminal needs a full JDK to compile Java code, "
                            + "but the game is running on a JRE. Start the game with a JDK (Java 25).")), null);
        }

        Path sourceDir = Files.createDirectories(workDir.resolve("src"));
        Path classesDir = Files.createDirectories(workDir.resolve("classes"));
        Path solutionFile = write(sourceDir, SandboxSources.SOLUTION_CLASS, playerSource);
        Path securityFile = write(sourceDir, SandboxSources.SECURITY_SYSTEM_CLASS, SandboxSources.SECURITY_SYSTEM_SOURCE);
        Path launcherFile = write(sourceDir, SandboxSources.LAUNCHER_CLASS, SandboxSources.LAUNCHER_SOURCE);

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(diagnostics, Locale.ENGLISH, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units =
                    fileManager.getJavaFileObjects(solutionFile, securityFile, launcherFile);
            List<String> options = List.of(
                    "-d", classesDir.toString(),
                    "-classpath", classesDir.toString(),
                    "-sourcepath", sourceDir.toString(),
                    "-encoding", "UTF-8",
                    "-proc:none",
                    "-implicit:none",
                    "-Xlint:none",
                    "-nowarn");
            StringWriter compilerOutput = new StringWriter();
            boolean success = Boolean.TRUE.equals(
                    compiler.getTask(compilerOutput, fileManager, diagnostics, options, null, units).call());
            List<CodeIssue> issues = collectIssues(diagnostics, solutionFile);
            if (!success && issues.isEmpty()) {
                issues.add(new CodeIssue(0, 0, "Compilation failed. " + compilerOutput.toString().trim()));
            }
            return new Result(success, issues, success ? classesDir : null);
        }
    }

    private static Path write(Path dir, String className, String source) throws IOException {
        Path file = dir.resolve(className + ".java");
        Files.writeString(file, source, StandardCharsets.UTF_8);
        return file;
    }

    private static List<CodeIssue> collectIssues(DiagnosticCollector<JavaFileObject> diagnostics, Path solutionFile) {
        List<CodeIssue> issues = new ArrayList<>();
        boolean sandboxFileError = false;
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() != Diagnostic.Kind.ERROR) {
                continue;
            }
            if (isSolutionFile(diagnostic.getSource(), solutionFile)) {
                issues.add(new CodeIssue(
                        diagnostic.getLineNumber() == Diagnostic.NOPOS ? 0 : diagnostic.getLineNumber(),
                        diagnostic.getColumnNumber() == Diagnostic.NOPOS ? 0 : diagnostic.getColumnNumber(),
                        compactMessage(diagnostic.getMessage(Locale.ENGLISH))));
            } else {
                sandboxFileError = true;
            }
        }
        if (sandboxFileError && issues.isEmpty()) {
            // Only the generated launcher failed, which happens when Solution has no usable
            // static main(String[]) method or redefines SecuritySystem.
            issues.add(new CodeIssue(0, 0,
                    "Solution must declare 'public static void main(String[] args)' "
                            + "and must not define its own SecuritySystem class."));
        }
        return issues;
    }

    private static boolean isSolutionFile(JavaFileObject source, Path solutionFile) {
        if (source == null) {
            return false;
        }
        try {
            return Path.of(source.toUri()).normalize().equals(solutionFile.toAbsolutePath().normalize());
        } catch (RuntimeException exception) {
            return source.getName().endsWith(SandboxSources.SOLUTION_CLASS + ".java");
        }
    }

    /** Joins javac's multi-line message (for example "cannot find symbol / symbol: ...") into one line. */
    private static String compactMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Compilation error";
        }
        StringBuilder compact = new StringBuilder();
        for (String line : message.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("location:")) {
                continue;
            }
            if (!compact.isEmpty()) {
                compact.append(" (");
                compact.append(trimmed.replaceAll("\\s+", " "));
                compact.append(')');
            } else {
                compact.append(trimmed);
            }
        }
        return compact.toString();
    }
}
