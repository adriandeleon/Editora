package com.editora.run;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Tells the Clojure CLI ({@code clojure -M -m …}, clojure.org's install, Homebrew's, Arch's) from a plain launcher
 * that only wraps {@code java -cp clojure.jar clojure.main} — Debian's and Ubuntu's {@code clojure} package
 * ({@code /usr/bin/clojure} → {@code clojure1.12}), Fedora's. A plain launcher has no {@code -M}, {@code -Sdeps}
 * or {@code deps.edn}: handed {@code -M} it tries to load a file of that name and fails with
 * "FileNotFoundException … -M (No such file or directory)".
 *
 * <p>Only a launcher positively known to be plain counts as one — a {@code #!} script that starts
 * {@code clojure.main} and never mentions the CLI's own options; anything else (the CLI's bash script, a native
 * {@code clojure.exe}, a PowerShell module's shim) is taken for the CLI, as before.
 *
 * <p>{@link #isPlain} and {@link #jarIn} are pure; {@link #inspect} reads the launcher.
 */
public final class ClojureLauncher {

    private ClojureLauncher() {}

    /**
     * A plain launcher at {@code path}, with the Clojure jar it runs ({@code /usr/share/java/clojure-1.12.jar}), or
     * null when none was found there.
     */
    public record Plain(String path, @Nullable String jar) {}

    /** Where a distribution's {@code clojure} package puts its jar when the launcher does not name it. */
    static final List<String> DISTRIBUTION_JARS = List.of("/usr/share/java/clojure.jar");

    /** What only the Clojure CLI's own launcher says: its options and the deps tooling it starts. */
    private static final List<String> CLI_MARKERS = List.of("-Sdeps", "-Sdescribe", "tools.deps", "deps.edn");

    /**
     * An absolute path to a jar whose name starts with {@code clojure}, as a launcher script names it:
     * {@code /usr/share/java/clojure-1.12.jar}, or with a drive and backslashes ({@code C:\…\clojure.jar}).
     */
    private static final Pattern JAR =
            Pattern.compile("((?:[A-Za-z]:)?[/\\\\][^\\s\"':=$]*[/\\\\]clojure[^\\s\"':=$/\\\\]*\\.jar)");

    /** Whether {@code script}, a launcher's text, is a plain {@code clojure.main} launcher. Pure. */
    public static boolean isPlain(@Nullable String script) {
        if (script == null || !script.startsWith("#!") || !script.contains("clojure.main")) {
            return false;
        }
        for (String marker : CLI_MARKERS) {
            if (script.contains(marker)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The Clojure jar a plain launcher's {@code script} runs: the first one it names that {@code exists}, else the
     * distribution's usual one; null when there is neither. Pure: the disk only through {@code exists}.
     */
    public static @Nullable String jarIn(String script, Predicate<String> exists) {
        Matcher m = JAR.matcher(script == null ? "" : script);
        while (m.find()) {
            if (exists.test(m.group(1))) {
                return m.group(1);
            }
        }
        for (String jar : DISTRIBUTION_JARS) {
            if (exists.test(jar)) {
                return jar;
            }
        }
        return null;
    }

    /**
     * The plain launcher {@code executable} is, or null when it is the Clojure CLI (or unreadable, or not a script).
     * Reads its first 64 KB, following a symbolic link ({@code /etc/alternatives}): off the FX thread.
     */
    public static @Nullable Plain inspect(@Nullable String executable) {
        if (executable == null || executable.isBlank()) {
            return null;
        }
        String script;
        try (InputStream in = Files.newInputStream(Path.of(executable))) {
            script = new String(in.readNBytes(64 * 1024), StandardCharsets.ISO_8859_1);
        } catch (IOException | RuntimeException e) {
            return null;
        }
        if (!isPlain(script)) {
            return null;
        }
        return new Plain(executable, jarIn(script, p -> Files.isRegularFile(Path.of(p))));
    }
}
