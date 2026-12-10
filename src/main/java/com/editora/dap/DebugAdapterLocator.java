package com.editora.dap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.config.PathDisplay;
import com.editora.perf.ProbeCache;
import org.jspecify.annotations.Nullable;

/**
 * Locates the Microsoft <b>java-debug</b> plugin jar ({@code com.microsoft.java.debug.plugin-*.jar}) that
 * teaches a running jdtls how to debug. It is <em>not</em> part of jdtls and can't be auto-installed, so
 * we either use a path the user configured (a jar, or a directory to scan) or auto-detect common install
 * locations — VS Code's Java extension, nvim <b>mason</b>, etc. When several versions are found the newest
 * is chosen.
 *
 * <p>The name match, version comparison, and candidate-directory construction are pure (unit-tested);
 * {@link #locate} touches the filesystem.
 */
public final class DebugAdapterLocator {

    /** A java-debug plugin jar is named {@code com.microsoft.java.debug.plugin-<version>.jar}. */
    private static final String PREFIX = "com.microsoft.java.debug.plugin-";

    private static final String SUFFIX = ".jar";

    private DebugAdapterLocator() {}

    /** True if {@code fileName} looks like a java-debug plugin jar. Pure. */
    public static boolean matches(String fileName) {
        return fileName != null
                && fileName.startsWith(PREFIX)
                && fileName.endsWith(SUFFIX)
                && fileName.length() > PREFIX.length() + SUFFIX.length();
    }

    /** The {@code <version>} part of a plugin jar file name (e.g. {@code 0.53.1}), or {@code ""}. Pure. */
    static String versionOf(String fileName) {
        if (!matches(fileName)) {
            return "";
        }
        return fileName.substring(PREFIX.length(), fileName.length() - SUFFIX.length());
    }

    /**
     * Picks the newest plugin jar from {@code candidates} (file names or paths), comparing the embedded
     * version numerically (dot-separated, numeric-aware; non-numeric segments compared lexically).
     * Non-matching entries are ignored. Returns the input string of the winner, or {@code null}. Pure.
     */
    public static @Nullable String selectNewest(List<String> candidates) {
        String best = null;
        String bestVer = null;
        for (String c : candidates == null ? List.<String>of() : candidates) {
            if (c == null) {
                continue;
            }
            String name = PathDisplay.fileName(Path.of(c));
            if (!matches(name)) {
                continue;
            }
            String ver = versionOf(name);
            if (bestVer == null || compareVersions(ver, bestVer) > 0) {
                best = c;
                bestVer = ver;
            }
        }
        return best;
    }

    /** Compares two dot-separated versions; numeric segments numerically, else lexically. Pure. */
    static int compareVersions(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            String sa = i < pa.length ? pa[i] : "";
            String sb = i < pb.length ? pb[i] : "";
            Integer ia = parseIntOrNull(sa);
            Integer ib = parseIntOrNull(sb);
            int cmp;
            if (ia != null && ib != null) {
                cmp = Integer.compare(ia, ib);
            } else {
                cmp = sa.compareTo(sb);
            }
            if (cmp != 0) {
                return cmp;
            }
        }
        return 0;
    }

    private static @Nullable Integer parseIntOrNull(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Resolves the plugin jar. If {@code configuredPath} is non-blank it wins: a {@code .jar} file is
     * used directly, a directory is scanned for the newest matching jar. Otherwise the common install
     * locations under {@code home} are scanned. Returns the jar path, or empty if none is found.
     */
    public static Optional<Path> locate(String configuredPath, Path home) {
        // Off the FX thread a fresh look, kept; on it what was last looked at (an install's step look, the launch's
        // warm-up), so Install's "is java-debug there" and Settings answer from memory (PERF-01, Pauta 6.2.0).
        LocateKey key = new LocateKey(configuredPath == null ? "" : configuredPath, home);
        return onFx() && LOCATED.knows(key) ? LOCATED.get(key) : LOCATED.prepare(key);
    }

    private static boolean onFx() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static Optional<Path> locateNow(String configuredPath, Path home) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            Path p = configuredPath(configuredPath);
            if (p == null) {
                return Optional.empty();
            }
            if (Files.isRegularFile(p)) {
                return Optional.of(p); // user pointed at a specific jar (trust it even if oddly named)
            }
            if (Files.isDirectory(p)) {
                return scanNewest(List.of(p));
            }
            return Optional.empty();
        }
        return scanNewest(candidateServerDirs(home));
    }

    /** What {@link #locateKept} is asked: the configured plugin path and the home folder. */
    private record LocateKey(String configuredPath, Path home) {}

    /**
     * {@link #locate} answers, kept: a window's set-up and every settings apply ask it on the FX thread, and it
     * lists the VS Code extension folders. The launch fills it off the FX thread ({@link #prepareLocate}); an
     * install {@linkplain #forgetLocated forgets} it.
     */
    private static final ProbeCache<LocateKey, Optional<Path>> LOCATED =
            new ProbeCache<>("java-debug-locate", key -> locateNow(key.configuredPath(), key.home()));

    /** {@link #locate}, from what is kept when it was looked up before in this run. */
    public static Optional<Path> locateKept(String configuredPath, Path home) {
        return LOCATED.get(new LocateKey(configuredPath == null ? "" : configuredPath, home));
    }

    /** Whether {@link #locateKept} has an answer kept for these (it then answers from memory). */
    public static boolean locatedKnown(String configuredPath, Path home) {
        return LOCATED.knows(new LocateKey(configuredPath == null ? "" : configuredPath, home));
    }

    /** Looks the plugin up now, on the calling thread, and keeps the answer: the launch's warm-up. */
    public static void prepareLocate(String configuredPath, Path home) {
        LOCATED.prepare(new LocateKey(configuredPath == null ? "" : configuredPath, home));
    }

    /** Looks every kept plugin lookup up again now, on this thread (off the FX thread): after an install. */
    public static void relocateKept() {
        LOCATED.reprobeKept();
    }

    /** Drops what {@link #locateKept} kept: an install changed what is on disk. */
    public static void forgetLocated() {
        LOCATED.forget();
    }

    /** This launch's config folder (set once at startup); null: only the default folders are searched. */
    private static volatile @Nullable Path editoraConfigDir;

    /** Tells the locator this launch's config folder, where the in-app installer puts the java-debug jar. */
    public static void setEditoraConfigDir(Path configDir) {
        editoraConfigDir = configDir;
    }

    /** This launch's config folder, or null before it is told. */
    static @Nullable Path editoraConfigDir() {
        return editoraConfigDir;
    }

    /**
     * A path typed in Settings as a {@link Path}: stripped, and without the quotes a path copied from Windows'
     * Explorer comes in ({@code "C:\Tools\x"}); null when it is no path on this system.
     */
    static @Nullable Path configuredPath(String configured) {
        String p = configured.strip();
        if (p.length() >= 2 && ((p.startsWith("\"") && p.endsWith("\"")) || (p.startsWith("'") && p.endsWith("'")))) {
            p = p.substring(1, p.length() - 1).strip();
        }
        if (p.isEmpty()) {
            return null;
        }
        try {
            return Path.of(p);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    /**
     * Where Editora's installer puts adapter {@code folder} ({@code python}, {@code javascript}, {@code rust}): under
     * {@code configDir} (this launch's config folder, which {@code --config-dir} or {@code EDITORA_CONFIG_DIR} moves)
     * first, then {@code ~/.editora} and {@code ~/.editora-dev}. Pure construction.
     */
    static List<Path> pluginRoots(Path home, @Nullable Path configDir, String folder) {
        List<Path> roots = new ArrayList<>();
        if (configDir != null) {
            roots.add(configDir.resolve("plugins").resolve("dap").resolve(folder));
        }
        for (Path root : List.of(
                home.resolve(".editora").resolve("plugins").resolve("dap").resolve(folder),
                home.resolve(".editora-dev").resolve("plugins").resolve("dap").resolve(folder))) {
            if (!roots.contains(root)) {
                roots.add(root);
            }
        }
        return roots;
    }

    /** Collects matching jars across {@code dirs} and returns the newest. */
    private static Optional<Path> scanNewest(List<Path> dirs) {
        List<String> jars = new ArrayList<>();
        for (Path dir : dirs) {
            if (dir == null || !Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(Files::isRegularFile)
                        .filter(f -> matches(f.getFileName().toString()))
                        .forEach(f -> jars.add(f.toString()));
            } catch (IOException | RuntimeException ignored) {
                // unreadable dir — skip
            }
        }
        String newest = selectNewest(jars);
        return newest == null ? Optional.empty() : Optional.of(Path.of(newest));
    }

    /**
     * Common directories that hold the java-debug plugin's {@code server/} folder, given a user home.
     * Existing-only filtering happens in {@link #scanNewest}; the VS Code extension dirs are globbed for
     * the {@code vscjava.vscode-java-debug-*} extension (which actually ships the plugin) — and, as a
     * fallback, {@code redhat.java-*}. Pure path construction (plus a directory listing for the glob).
     */
    static List<Path> candidateServerDirs(Path home) {
        List<Path> dirs = new ArrayList<>();
        // Where Install: Java Language Support puts the jar: this launch's config folder, which --config-dir or
        // EDITORA_CONFIG_DIR moves away from ~/.editora.
        Path configDir = editoraConfigDir;
        if (configDir != null) {
            dirs.add(configDir.resolve("plugins").resolve("dap").resolve("java"));
        }
        // VS Code (desktop / remote-server / OSS) — the plugin jar ships in the "Debugger for Java"
        // extension (vscjava.vscode-java-debug-<ver>/server/), NOT the redhat.java language-server one.
        for (Path ext : List.of(
                home.resolve(".vscode").resolve("extensions"),
                home.resolve(".vscode-server").resolve("extensions"),
                home.resolve(".vscode-oss").resolve("extensions"))) {
            addExtensionServers(dirs, ext, "vscjava.vscode-java-debug-");
            addExtensionServers(dirs, ext, "redhat.java-"); // fallback (some packs nest it here)
        }
        // nvim mason: java-debug-adapter/extension/server/
        dirs.add(home.resolve(".local")
                .resolve("share")
                .resolve("nvim")
                .resolve("mason")
                .resolve("packages")
                .resolve("java-debug-adapter")
                .resolve("extension")
                .resolve("server"));
        // Editora's own plugin dir, where scripts/install-java-debug.sh drops the jar (prod + --dev).
        dirs.add(home.resolve(".editora").resolve("plugins").resolve("dap").resolve("java"));
        dirs.add(home.resolve(".editora-dev").resolve("plugins").resolve("dap").resolve("java"));
        return dirs;
    }

    /** Adds the {@code server} dir of each installed extension under {@code extensionsDir} whose folder
     *  name starts with {@code prefix} (e.g. {@code vscjava.vscode-java-debug-}). */
    private static void addExtensionServers(List<Path> dirs, Path extensionsDir, String prefix) {
        if (!Files.isDirectory(extensionsDir)) {
            return;
        }
        try (Stream<Path> s = Files.list(extensionsDir)) {
            s.filter(Files::isDirectory)
                    .filter(d -> d.getFileName().toString().startsWith(prefix))
                    .map(d -> d.resolve("server"))
                    .forEach(dirs::add);
        } catch (IOException | RuntimeException ignored) {
            // unreadable — skip
        }
    }

    // --- CodeLLDB (Rust, and native code) ----------------------------------------------------------

    /** Where CodeLLDB's adapter sits in its extension: {@code extension/adapter/codelldb} in the .vsix. */
    private static final List<String> CODELLDB_IN_EXTENSION = List.of("adapter/codelldb", "extension/adapter/codelldb");

    /**
     * CodeLLDB's adapter program ({@code codelldb}). A non-blank {@code configured} wins: the program itself, or a
     * folder holding it ({@code <dir>/adapter/codelldb} or {@code <dir>/extension/adapter/codelldb}, an unpacked
     * {@code .vsix}). Otherwise: Editora's own install ({@code <config>/plugins/dap/rust}, then {@code ~/.editora} and
     * {@code ~/.editora-dev}), then VS Code's extension ({@code vadimcn.vscode-lldb-*}, the newest), then
     * {@code codelldb} on the PATH. Blocking: it lists folders.
     */
    public static Optional<Path> locateCodelldb(@Nullable String configured, Path home) {
        boolean windows = Os.isWindows();
        if (configured != null && !configured.isBlank()) {
            Path p = configuredPath(configured);
            if (p == null) {
                return Optional.empty();
            }
            if (Files.isRegularFile(p)) {
                return Optional.of(p);
            }
            return Files.isDirectory(p) ? codelldbIn(p, windows) : Optional.empty();
        }
        for (Path root : codelldbRoots(home)) {
            Optional<Path> found = codelldbIn(root, windows);
            if (found.isPresent()) {
                return found;
            }
        }
        List<String> extensions = new ArrayList<>();
        for (Path dir : List.of(
                home.resolve(".vscode").resolve("extensions"),
                home.resolve(".vscode-server").resolve("extensions"),
                home.resolve(".vscode-oss").resolve("extensions"),
                home.resolve(".cursor").resolve("extensions"))) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(d -> d.getFileName().toString().startsWith("vadimcn.vscode-lldb-"))
                        .filter(d -> codelldbIn(d, windows).isPresent())
                        .forEach(d -> extensions.add(d.toString()));
            } catch (IOException | RuntimeException ignored) {
                // unreadable — skip
            }
        }
        String newest = newestByPathVersion(extensions);
        if (newest != null) {
            return codelldbIn(Path.of(newest), windows);
        }
        return Optional.empty();
    }

    /** The folders Editora's installer puts CodeLLDB in: this launch's config folder first. Pure construction. */
    static List<Path> codelldbRoots(Path home) {
        return pluginRoots(home, editoraConfigDir, "rust");
    }

    /** {@code codelldb} (with {@code .exe} on Windows) in extension folder {@code dir}, if it is there. */
    static Optional<Path> codelldbIn(Path dir, boolean windows) {
        for (String rel : CODELLDB_IN_EXTENSION) {
            Path exe = dir.resolve(rel + (windows ? ".exe" : ""));
            if (Files.isRegularFile(exe)) {
                return Optional.of(exe);
            }
        }
        return Optional.empty();
    }

    /** The path whose embedded version ({@link #pathVersion}) is the highest; null for none. */
    static @Nullable String newestByPathVersion(List<String> paths) {
        String best = null;
        for (String p : paths) {
            if (best == null || compareVersions(pathVersion(p), pathVersion(best)) > 0) {
                best = p;
            }
        }
        return best;
    }

    // --- vscode-js-debug (Node) -----------------------------------------------------------------

    /** The DAP entry point of the vscode-js-debug bundle. */
    private static final String JS_DEBUG_ENTRY = "dapDebugServer.js";

    /**
     * Resolves the vscode-js-debug DAP entry point ({@code dapDebugServer.js}). If {@code configuredPath}
     * is non-blank it wins: a file named {@code dapDebugServer.js} is used directly, any other file or a
     * directory is searched (bounded depth) for that entry. Otherwise the common install roots under
     * {@code home} are searched — Editora's own {@code plugins/dap/javascript/} (where
     * {@code install-js-debug.sh} extracts the release → {@code js-debug/src/dapDebugServer.js}), nvim
     * and mason's {@code js-debug-adapter} (VS Code's copy has no DAP server entry). The newest
     * (by an embedded version in the path, else any) is returned. Filesystem-touching like {@link #locate}.
     */
    public static Optional<Path> locateJsDebugServer(String configuredPath, Path home) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            Path p = configuredPath(configuredPath);
            if (p == null) {
                return Optional.empty();
            }
            Path name = p.getFileName();
            if (Files.isRegularFile(p) && name != null && name.toString().equals(JS_DEBUG_ENTRY)) {
                return Optional.of(p);
            }
            Path root = Files.isDirectory(p) ? p : p.getParent();
            return findNewestEntry(root == null ? List.of() : List.of(root));
        }
        return findNewestEntry(jsDebugRoots(home));
    }

    /**
     * Common roots that contain a {@code dapDebugServer.js} somewhere beneath them: Editora's install (this launch's
     * config folder first), then nvim's mason. Pure construction.
     */
    static List<Path> jsDebugRoots(Path home) {
        List<Path> roots = new ArrayList<>(pluginRoots(home, editoraConfigDir, "javascript"));
        roots.add(home.resolve(".local")
                .resolve("share")
                .resolve("nvim")
                .resolve("mason")
                .resolve("packages")
                .resolve("js-debug-adapter"));
        // Not VS Code's extension folders: its js-debug (built in, or the marketplace copy) ships extension.js
        // and no dapDebugServer.js, so searching them never found anything.
        return roots;
    }

    /** Searches each root (bounded depth) for {@code dapDebugServer.js} and returns the preferred one (see
     *  {@link #selectPreferredEntry}). */
    private static Optional<Path> findNewestEntry(List<Path> roots) {
        List<Path> found = new ArrayList<>();
        for (Path root : roots) {
            if (root == null || !Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> s = Files.walk(root, 6)) {
                s.filter(Files::isRegularFile)
                        .filter(f -> f.getFileName().toString().equals(JS_DEBUG_ENTRY))
                        .forEach(found::add);
            } catch (IOException | RuntimeException ignored) {
                // unreadable — skip
            }
        }
        String best = selectPreferredEntry(found.stream().map(Path::toString).toList());
        return best == null ? Optional.empty() : Optional.of(Path.of(best));
    }

    /**
     * Picks the preferred {@code dapDebugServer.js} path. <b>Editora's own {@code plugins/dap/} install wins
     * unconditionally</b> — it is the copy Editora placed there at the user's request (the in-app installer /
     * {@code install-js-debug.sh}), and its path carries no version, so the old newest-by-{@link #pathVersion}
     * rule always lost it to any VS Code extension dir (even a much older one), making the installer's effect
     * invisible. {@link #pathVersion} now only breaks ties <em>within</em> a class (among Editora-owned
     * installs, or — when none is Editora-owned — among the external roots). Pure. (#474)
     */
    static @Nullable String selectPreferredEntry(List<String> paths) {
        String best = null;
        String bestVer = null;
        boolean bestOwned = false;
        for (String p : paths) {
            if (p == null) {
                continue;
            }
            boolean owned = isEditoraOwned(p);
            String ver = pathVersion(p);
            boolean take = bestVer == null
                    || (owned && !bestOwned) // an Editora-owned install beats any external copy
                    || (owned == bestOwned && compareVersions(ver, bestVer) > 0); // newer within the same class
            if (take) {
                best = p;
                bestVer = ver;
                bestOwned = owned;
            }
        }
        return best;
    }

    /** Whether {@code path} lives under an Editora-managed {@code plugins/dap/} install root. Pure. */
    static boolean isEditoraOwned(String path) {
        if (path == null) {
            return false;
        }
        String norm = path.replace('\\', '/');
        return norm.contains("/plugins/dap/") || norm.startsWith("plugins/dap/");
    }

    /** Extracts the first {@code vMAJOR.MINOR[.PATCH]} version found in a path, else {@code ""}. Pure. */
    static String pathVersion(String path) {
        if (path == null) {
            return "";
        }
        Matcher m = Pattern.compile("v?(\\d+\\.\\d+(?:\\.\\d+)?)").matcher(path);
        return m.find() ? m.group(1) : "";
    }

    // --- debugpy (Python) -----------------------------------------------------------------------

    /**
     * Resolves a directory to put on {@code PYTHONPATH} so {@code python -m debugpy.adapter} works, i.e. a
     * dir that contains a {@code debugpy/} package. If {@code configuredPath} is a dir containing
     * {@code debugpy/} it wins; otherwise Editora's {@code plugins/dap/python/} (where
     * {@code install-debugpy.sh} pip-installs {@code --target}) is checked, this launch's config folder first. Empty
     * when none found — the caller then relies on the configured/PATH {@code python} importing debugpy directly
     * (probed separately via {@code python -c "import debugpy"}). Filesystem-touching.
     */
    public static Optional<Path> locateDebugpy(String configuredPath, Path home) {
        return locateDebugpy(configuredPath, home, editoraConfigDir);
    }

    /** {@link #locateDebugpy(String, Path)} with {@code configDir} as the config folder Editora installs into. */
    public static Optional<Path> locateDebugpy(String configuredPath, Path home, @Nullable Path configDir) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            Path p = configuredPath(configuredPath);
            if (p != null && hasDebugpyPackage(p)) {
                return Optional.of(p);
            }
        }
        for (Path dir : pluginRoots(home, configDir, "python")) {
            if (hasDebugpyPackage(dir)) {
                return Optional.of(dir);
            }
        }
        return Optional.empty();
    }

    /** True if {@code dir} is a directory containing a {@code debugpy} package. Pure (one fs check). */
    static boolean hasDebugpyPackage(Path dir) {
        return dir != null && Files.isDirectory(dir) && Files.isDirectory(dir.resolve("debugpy"));
    }
}
