package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;

import com.editora.lsp.LspManager;
import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * What tells a Java project's import apart from its files' problems, read from text: jdtls's "non-project file"
 * warning, a build file that does not parse, and the line of a project diagnostic that says why an import failed.
 * {@link LspCoordinator}'s import verdict, apart for its size.
 */
final class JavaImportCheck {

    private JavaImportCheck() {}

    /** A project diagnostic's folder and the line that says why its import failed. */
    record Reason(Path folder, String line) {}

    /**
     * jdtls's warning that {@code diagnostics}' file is checked for syntax only because no project holds it: "is a
     * non-project file", or "is not on the classpath of project <folder>_<hash>", the invisible project jdtls makes
     * for a loose file opened first; null when it is not there.
     */
    static @Nullable String nonProjectMessage(List<LspDiagnostic> diagnostics) {
        for (LspDiagnostic d : diagnostics) {
            String m = d.message();
            if (m.contains("is a non-project file")
                    || m.matches("(?s).*is not on the classpath of project \\S+_[0-9a-f]{8}\\b.*")) {
                return m;
            }
        }
        return null;
    }

    /**
     * The first line of m2e's "Project build error" among a pom.xml's {@code diagnostics}, or null: Maven could not
     * build the project's model (a dependency without a version, a parent it cannot resolve), so m2e made no Java
     * project of it and its files are never checked (fourteenth check CJ2). A missing artifact
     * or a plugin without a version is no such error: those projects are checked.
     */
    static @Nullable String modelError(List<LspDiagnostic> diagnostics) {
        for (LspDiagnostic d : diagnostics) {
            if (d.severity() == LspDiagnostic.Severity.ERROR && d.message().startsWith("Project build error")) {
                String first = d.message().lines().findFirst().orElse("").strip();
                return first.isEmpty() ? null : first;
            }
        }
        return null;
    }

    /** Whether a pom.xml under {@code root} has m2e's "Project build error" in {@code problems}. */
    static boolean modelErrorUnder(Map<Path, List<LspDiagnostic>> problems, Path root) {
        Path r = root.toAbsolutePath().normalize();
        return problems.entrySet().stream()
                .anyMatch(e -> e.getKey().toAbsolutePath().normalize().startsWith(r)
                        && modelError(e.getKey(), e.getValue()) != null);
    }

    /** A Gradle import's error: Buildship's "Failed to configure project X", its synchronization, Gradle's own. */
    private static final Pattern GRADLE_ERROR =
            Pattern.compile("(?i)\\bFailed to configure project\\b|\\bgradle\\b|\\bbuildship\\b|\\bsynchroni[sz]e\\b");

    /**
     * m2e's error for a Maven model it could not build: an artifact descriptor, a parent pom or dependencies that
     * do not resolve, a build plan it could not work out, or one that names the pom or Maven itself.
     */
    private static final Pattern MAVEN_MODEL_ERROR = Pattern.compile("(?i)artifact descriptor|non-resolvable"
            + "|could not resolve dependencies|failed to collect dependencies|project build error"
            + "|could not calculate build plan|could not transfer artifact|failure to find|\\bpom\\.xml\\b"
            + "|\\bm2e\\b|\\bmaven\\b");

    /**
     * Whether a cleaned workspace is what imports {@code startupError}'s project again, rather than a plain restart.
     * It is only for a Maven import that threw on its model: m2e stored the project without a Java nature, and a
     * restart reused it (fourteenth check CJ7). Every other error gets a plain restart: a Gradle build's (Buildship's
     * "Failed to configure project", a failed synchronization, a plugin that does not resolve, a script that does not
     * compile) synchronizes again on a restart, and the error is often one nested build's (a sample's), so a clean
     * only threw away the whole repository's index — minutes of re-indexing on every Reload and every build file a
     * pull touched. An error this does not know is restarted too: a restart is cheap, a clean is not.
     */
    static boolean cleanReimports(@Nullable String startupError) {
        return startupError != null
                && !GRADLE_ERROR.matcher(startupError).find()
                && MAVEN_MODEL_ERROR.matcher(startupError).find();
    }

    /** As above for {@code diagnostics} of {@code file}, when it is a pom.xml: its folder and the error's line. */
    static @Nullable Reason modelError(Path file, List<LspDiagnostic> diagnostics) {
        Path at = file.toAbsolutePath().normalize();
        String error = at.getFileName() != null && at.getFileName().toString().equals("pom.xml")
                ? modelError(diagnostics)
                : null;
        return error == null || at.getParent() == null ? null : new Reason(at.getParent(), error);
    }

    /**
     * The folder of the pom.xml nearest above {@code file} (a Java file under {@code root}) when it is in that pom's
     * source folders and the pom says {@code <packaging>pom</packaging>}; else null (fourteenth check CJ3).
     */
    static @Nullable Path pomPackagingModule(Path root, @Nullable Path file) {
        if (file == null || !file.toString().endsWith(".java") || !file.startsWith(root)) {
            return null;
        }
        for (Path dir = file.getParent(); dir != null && dir.startsWith(root); dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("pom.xml"))) {
                return inSourceFolder(dir, file) && pomPackaging(dir) ? dir : null;
            }
        }
        return null;
    }

    /** {@code module}'s pom.xml relative to {@code root}, with forward slashes. */
    static String pomOf(Path root, Path module) {
        return root.relativize(module.resolve("pom.xml")).toString().replace('\\', '/');
    }

    /**
     * Whether {@code folder}'s pom.xml says {@code <packaging>pom</packaging>}: Maven compiles no sources there, so its
     * {@code src/main/java} files are never checked (fourteenth check CJ3).
     */
    static boolean pomPackaging(Path folder) {
        try {
            String pom = Files.readString(folder.resolve("pom.xml")).replaceAll("(?s)<!--.*?-->", "");
            return pom.replaceAll("(?s)<(parent|build|profiles|dependencies|dependencyManagement)>.*?</\\1>", "")
                    .matches("(?s).*<packaging>\\s*pom\\s*</packaging>.*");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Whether {@code file} is under a Maven or Gradle source folder of {@code root}. */
    static boolean inSourceFolder(Path root, Path file) {
        String rel = "/" + root.relativize(file).toString().replace('\\', '/');
        return rel.contains("/src/main/java/") || rel.contains("/src/test/java/");
    }

    /**
     * Why a pom.xml does not parse: the parser's {@code message} without its closing period, and where, 1-based, or -1
     * when the parser did not say.
     */
    record PomError(String message, int line, int column) {
        /** In English, for the Debug Log. */
        String describe() {
            return line < 1 ? message : message + " (line " + line + ", column " + column + ")";
        }
    }

    /**
     * Why the XML at {@code pom} does not parse, with its line and column, or null when it parses or is not there
     *. An empty file does not parse.
     */
    static @Nullable PomError unreadablePom(Path pom) {
        if (!Files.isRegularFile(pom)) {
            return null;
        }
        try {
            SAXParserFactory spf = SAXParserFactory.newInstance();
            spf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true); // Maven reads a DOCTYPE; no fetch
            spf.setFeature("http://xml.org/sax/features/external-general-entities", false);
            spf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            spf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            spf.newSAXParser().parse(pom.toFile(), new DefaultHandler());
            return null;
        } catch (SAXParseException e) {
            return new PomError(withoutPeriod(e.getMessage()), e.getLineNumber(), e.getColumnNumber());
        } catch (Exception e) {
            return new PomError(withoutPeriod(e.getMessage()), -1, -1);
        }
    }

    /** The module folders {@code root}'s pom.xml lists, outside comments and profiles; empty when none. */
    static List<Path> mavenModules(Path root) {
        List<Path> out = new ArrayList<>();
        try {
            String pom = Files.readString(root.resolve("pom.xml"))
                    .replaceAll("(?s)<!--.*?-->", "")
                    .replaceAll("(?s)<profiles>.*?</profiles>", "");
            Matcher m = Pattern.compile("<module>\\s*([^<]+?)\\s*</module>").matcher(pom);
            while (m.find()) {
                out.add(root.resolve(m.group(1)).normalize());
            }
        } catch (IOException | RuntimeException e) {
            // no pom, or not readable: no modules
        }
        return out;
    }

    /**
     * Why {@code root}'s import failed, in the project's own words, from an error jdtls put on {@code root} or a folder
     * under it (a Gradle build beside a Maven one): the line that names the cause, which beats the
     * generic wrapper its log says first. Null when there is none yet.
     */
    static @Nullable Reason projectReason(Map<Path, List<LspDiagnostic>> problems, @Nullable Path root) {
        if (root == null) {
            return null;
        }
        Path r = root.toAbsolutePath().normalize();
        for (Map.Entry<Path, List<LspDiagnostic>> e : problems.entrySet()) {
            Path p = e.getKey().toAbsolutePath().normalize();
            if (!LspManager.projectLevel(p) || !p.startsWith(r)) {
                continue;
            }
            for (LspDiagnostic d : e.getValue()) {
                if (d.severity() == LspDiagnostic.Severity.ERROR) {
                    String line = reasonLine(d.message());
                    if (line != null) {
                        return new Reason(LspManager.isFolder(p) ? p : p.getParent() == null ? p : p.getParent(), line);
                    }
                }
            }
        }
        return null;
    }

    private static String withoutPeriod(@Nullable String message) {
        return String.valueOf(message).strip().replaceFirst("\\.$", "");
    }

    /** What a script error says is wrong, the first of several: a parse error's place, an unknown name. */
    private static final Pattern SPECIFIC_CAUSE = Pattern.compile(
            "(?i)unexpected (input|character|token)|unresolved reference|expecting|@ line \\d+, column \\d+");

    /** A wrapper's or a lone cause's wording, the last of which is the nearest the cause. */
    private static final Pattern GENERAL_CAUSE = Pattern.compile("(?i)could not|cannot|not found");

    /** An absolute path in a message ({@code '/tmp/x/settings.gradle'}), whose file name is enough. */
    private static final Pattern ABSOLUTE_PATH =
            Pattern.compile("(?:[A-Za-z]:)?[\\\\/](?:[^'\"\\s\\\\/]+[\\\\/])+([^'\"\\s\\\\/]+)");

    /**
     * The line of a failed import's message that names the cause: Gradle ends a script that does not compile with
     * "1 error" under a caret line, so the line saying what is wrong ("Unexpected input", "Unresolved reference"),
     * with its "Line N:" when Kotlin gives one, beats the last line. The first such line, the
     * one Problems lists, and a script's path as its file name.
     */
    static @Nullable String reasonLine(String message) {
        List<String> lines = message.lines()
                .map(String::strip)
                .filter(l -> !l.isEmpty())
                .map(l -> ABSOLUTE_PATH.matcher(l).replaceAll("$1"))
                .toList();
        if (lines.isEmpty()) {
            return null;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (SPECIFIC_CAUSE.matcher(lines.get(i)).find()) {
                return withLine(lines, i);
            }
        }
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (GENERAL_CAUSE.matcher(lines.get(i)).find()) {
                return withLine(lines, i);
            }
        }
        for (int i = lines.size() - 1; i >= 0; i--) {
            String l = lines.get(i);
            if (!l.matches("\\d+ errors?|\\^.*|[-=*~]+")) {
                return l;
            }
        }
        return lines.get(lines.size() - 1);
    }

    /** Line {@code i} of {@code lines} without a caret, after the Kotlin "Line N:" of the line before it. */
    private static String withLine(List<String> lines, int i) {
        String text = lines.get(i).replaceFirst("^\\^\\s*", "");
        Matcher at = i > 0 ? Pattern.compile("^(Line \\d+):").matcher(lines.get(i - 1)) : null;
        return at != null && at.find() && !text.startsWith("Line ") ? at.group(1) + ": " + text : text;
    }
}
