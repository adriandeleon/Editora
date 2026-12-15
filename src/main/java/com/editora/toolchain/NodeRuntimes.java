package com.editora.toolchain;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.process.ProcessRunner;
import com.editora.process.ProgramArgs;
import org.jspecify.annotations.Nullable;

/**
 * Decides which Node.js runs a file, and from which folder — the one answer Run, run configurations, Debug, npm
 * scripts, the TypeScript language server, the HTTP Client and Doctor all use, so a script cannot run under one
 * Node and be debugged under another.
 *
 * <p>Order, first match wins:
 * <ol>
 *   <li>the run configuration's Interpreter field;</li>
 *   <li>the version a {@code .nvmrc} or {@code .node-version} names, from the file's folder up to the project
 *       root (with no project, the package root), when nvm has that version installed ({@code $NVM_DIR/versions/node/v<version>/bin/node}, nvm's
 *       folder being {@code $NVM_DIR}, else {@code $XDG_CONFIG_HOME/nvm} when that exists, else {@code ~/.nvm})
 *       — a project's own pin beats the global setting;</li>
 *   <li>the user's setting (Settings → Build Tools → Node.js);</li>
 *   <li>{@code node} on Editora's augmented PATH (the login shell's PATH, so nvm/fnm/volta defaults count).</li>
 * </ol>
 *
 * <p>A version file that names a version nvm does not have (or an alias such as {@code lts/*}) is skipped, and
 * the result says so ({@link NodeRuntime#unmetVersion}) so the caller can tell the user.
 *
 * <p>On a remote host, in WSL or in a container, {@link #resolveOnHost} keeps the same order with the host's
 * answers: its file system for the version file, its nvm for the version, its Node.js setting and PATH after.
 *
 * <p>Pure apart from the {@link Inputs#isFile}, {@link Inputs#readFile}, {@link Inputs#listDir} and
 * {@link Inputs#onPath} lookups the caller supplies, so a test (or a remote host) decides what exists. A command
 * may carry arguments ({@code node --no-warnings}); {@link NodeRuntime#command()} keeps them as separate tokens.
 */
public final class NodeRuntimes {

    private NodeRuntimes() {}

    /** Version files looked for, nearest first; the first one found names the version. */
    public static final List<String> VERSION_FILES = List.of(".nvmrc", ".node-version");

    /** With no project root, how many folders (the file's own included) are searched for a package root. */
    static final int NO_PROJECT_LEVELS = 6;

    /** Where a Node.js came from — shown beside it so the user knows why it was chosen. */
    public enum Source {
        CONFIGURATION,
        SETTING,
        VERSION_FILE,
        PATH
    }

    /**
     * A resolved Node.js.
     *
     * @param command the argv prefix (the executable, then any arguments given to it)
     * @param source why it was chosen
     * @param versionFile the version file's name ({@code .nvmrc}) when {@link Source#VERSION_FILE} chose it, or the
     *     file that named an {@link #unmetVersion}
     * @param unmetVersion what a version file asked for when nvm does not have it (so another Node runs), else null
     */
    public record NodeRuntime(
            List<String> command,
            Source source,
            @Nullable String versionFile,
            @Nullable String unmetVersion) {
        public NodeRuntime {
            command = List.copyOf(command);
            if (command.isEmpty()) {
                throw new IllegalArgumentException("empty node command");
            }
        }

        public NodeRuntime(List<String> command, Source source, @Nullable String versionFile) {
            this(command, source, versionFile, null);
        }

        public String executable() {
            return command.get(0);
        }

        /** The arguments after the executable (empty for a plain {@code node}). */
        public List<String> args() {
            return command.subList(1, command.size());
        }

        /** The command followed by {@code more}. */
        public List<String> argv(List<String> more) {
            List<String> out = new ArrayList<>(command);
            out.addAll(more);
            return out;
        }

        /** The folder holding the executable when it is an absolute path ({@code PATH} prepend for npm, tsls). */
        public Optional<Path> binDir() {
            try {
                Path exe = Path.of(executable());
                return exe.isAbsolute() && exe.getParent() != null ? Optional.of(exe.getParent()) : Optional.empty();
            } catch (InvalidPathException e) {
                return Optional.empty();
            }
        }
    }

    /**
     * What a resolution looks at.
     *
     * @param file the file being run or debugged (may be null for a project-wide question)
     * @param projectRoot the Editora project root, or null with no project
     * @param configured a run configuration's Interpreter field ("" when none)
     * @param setting the user's Node.js setting ("" when none)
     * @param home the user's home folder, where nvm keeps its versions (may be null)
     * @param isFile whether a path is an existing regular file
     * @param readFile a small file's text, or empty when unreadable
     * @param listDir a folder's entries, or an empty list
     * @param onPath the absolute path of a bare command name found on PATH, if any
     * @param nvmDir nvm's own folder ({@code $NVM_DIR}), or null for {@code <home>/.nvm}
     */
    public record Inputs(
            @Nullable Path file,
            @Nullable Path projectRoot,
            String configured,
            String setting,
            @Nullable Path home,
            Predicate<Path> isFile,
            Function<Path, Optional<String>> readFile,
            Function<Path, List<Path>> listDir,
            Function<String, Optional<String>> onPath,
            @Nullable Path nvmDir) {
        public Inputs {
            configured = configured == null ? "" : configured.strip();
            setting = setting == null ? "" : setting.strip();
        }

        /** Without an {@code $NVM_DIR}: nvm lives in {@code <home>/.nvm}. */
        public Inputs(
                @Nullable Path file,
                @Nullable Path projectRoot,
                String configured,
                String setting,
                @Nullable Path home,
                Predicate<Path> isFile,
                Function<Path, Optional<String>> readFile,
                Function<Path, List<Path>> listDir,
                Function<String, Optional<String>> onPath) {
            this(file, projectRoot, configured, setting, home, isFile, readFile, listDir, onPath, null);
        }

        /**
         * The folders holding nvm's {@code versions/node}, the one {@code $NVM_DIR} names first, then {@code
         * <home>/.nvm}: a machine whose {@code $NVM_DIR} points elsewhere (a CI image, a system-wide nvm) can still
         * have versions in the home folder.
         */
        List<Path> nvmRoots() {
            List<Path> roots = new ArrayList<>(2);
            if (nvmDir != null) {
                roots.add(nvmDir);
            }
            if (home != null && !home.resolve(".nvm").equals(nvmDir)) {
                roots.add(home.resolve(".nvm"));
            }
            return roots;
        }

        /** Local inputs: the real file system, the user's home and Editora's augmented PATH. */
        public static Inputs local(@Nullable Path file, @Nullable Path projectRoot, String configured, String setting) {
            String home = System.getProperty("user.home");
            return new Inputs(
                    file,
                    projectRoot,
                    configured,
                    setting,
                    home == null ? null : Path.of(home),
                    Files::isRegularFile,
                    NodeRuntimes::readSmall,
                    NodeRuntimes::list,
                    ProcessRunner::onAugmentedPath,
                    NodeRuntimes.nvmDir(
                            System.getenv("NVM_DIR"), System.getenv("XDG_CONFIG_HOME"), Files::isDirectory));
        }
    }

    /**
     * nvm's folder from the environment: {@code $NVM_DIR} when set, else {@code $XDG_CONFIG_HOME/nvm} when that
     * folder exists (nvm's installer uses it when {@code XDG_CONFIG_HOME} is set), else null ({@code ~/.nvm}).
     */
    public static @Nullable Path nvmDir(
            @Nullable String nvmDirVar, @Nullable String xdgConfigHome, Predicate<Path> isDirectory) {
        try {
            if (nvmDirVar != null && !nvmDirVar.isBlank()) {
                return Path.of(nvmDirVar.strip());
            }
            if (xdgConfigHome != null && !xdgConfigHome.isBlank()) {
                Path xdg = Path.of(xdgConfigHome.strip()).resolve("nvm");
                if (isDirectory.test(xdg)) {
                    return xdg;
                }
            }
        } catch (InvalidPathException e) {
            return null;
        }
        return null;
    }

    /** Resolves for a local file with the real file system and augmented PATH. Off the FX thread. */
    public static NodeRuntime resolveLocal(
            @Nullable Path file, @Nullable Path projectRoot, String configured, String setting) {
        return resolve(Inputs.local(file, projectRoot, configured, setting));
    }

    /** Resolves per the order in the class comment. Never null: the last resort is a bare {@code node}. */
    public static NodeRuntime resolve(Inputs in) {
        if (!in.configured().isEmpty()) {
            List<String> cmd = tokens(in.configured());
            if (!cmd.isEmpty()) {
                return new NodeRuntime(cmd, Source.CONFIGURATION, null);
            }
        }
        // A project's own pin beats the global setting (a run configuration's Interpreter beats both).
        Path file = in.file();
        Path home = in.home();
        String unmet = null;
        String unmetFile = null;
        if (file != null && home != null) {
            Optional<Path> versionFile = versionFile(in.isFile(), in.projectRoot(), file, home);
            if (versionFile.isPresent()) {
                String wanted = firstLine(in.readFile().apply(versionFile.get()).orElse(""));
                Optional<Path> node = nvmNode(in, wanted);
                String name = String.valueOf(versionFile.get().getFileName());
                if (node.isPresent()) {
                    return new NodeRuntime(List.of(node.get().toString()), Source.VERSION_FILE, name);
                }
                if (!wanted.isEmpty()) {
                    unmet = wanted;
                    unmetFile = name;
                }
            }
        }
        if (!in.setting().isEmpty()) {
            List<String> cmd = tokens(in.setting());
            if (!cmd.isEmpty()) {
                return new NodeRuntime(cmd, Source.SETTING, unmetFile, unmet);
            }
        }
        String node = in.onPath().apply("node").orElse("node");
        return new NodeRuntime(List.of(node), Source.PATH, unmetFile, unmet);
    }

    /**
     * A shell script (no input of the user's in it) that prints, one per line, every nvm-installed {@code node} on
     * a host: under nvm's folder there ({@code $NVM_DIR}, else {@code $XDG_CONFIG_HOME/nvm} when that exists),
     * then under {@code $HOME/.nvm} — the order {@link Inputs#nvmRoots} keeps here. Run in the host's login
     * environment, which carries the {@code NVM_DIR} its profile exports.
     */
    public static final String HOST_NVM_NODES_SCRIPT = "r=\"${NVM_DIR:-}\"; "
            + "if [ -z \"$r\" ] && [ -n \"${XDG_CONFIG_HOME:-}\" ] && [ -d \"$XDG_CONFIG_HOME/nvm\" ]; then"
            + " r=\"$XDG_CONFIG_HOME/nvm\"; fi; "
            + "for d in \"$r\" \"${HOME:-}/.nvm\"; do [ -n \"$d\" ] || continue; "
            + "for n in \"$d\"/versions/node/v*/bin/node; do [ -x \"$n\" ] && printf '%s\\n' \"$n\"; done; done; "
            + "exit 0";

    /** An nvm-installed {@code node} as a host names it: {@code <nvm>/versions/node/v<x.y.z>/bin/node}. */
    private static final Pattern HOST_NVM_NODE =
            Pattern.compile("(/.*)/versions/node/(v\\d{1,9}\\.\\d{1,9}\\.\\d{1,9})/bin/node");

    /**
     * Which Node.js runs {@code file} on a remote host, in WSL or in a container — the local order (class
     * comment), each step asked of the host: a run configuration's Interpreter; then the version a {@code .nvmrc}
     * or {@code .node-version} names, read through {@code file}'s own file system up to {@code projectRoot} (with
     * none, the package root), when the host's nvm has it ({@code nvmNodes}, the lines {@link
     * #HOST_NVM_NODES_SCRIPT} printed there, asked only when a version file names a version); then the host's own
     * Node.js setting ({@code hostTool}); then {@code node} on the host's PATH. A version that is not a number
     * ({@code lts/*}) or that the host's nvm lacks is skipped and reported ({@link NodeRuntime#unmetVersion}), as
     * here. The version file's text never reaches a shell: it is matched against what the host listed.
     */
    public static NodeRuntime resolveOnHost(
            Path file,
            @Nullable Path projectRoot,
            String configured,
            @Nullable String hostTool,
            Supplier<List<String>> nvmNodes) {
        if (configured != null && !configured.isBlank()) {
            List<String> cmd = ProgramArgs.tokenize(configured.strip());
            if (!cmd.isEmpty()) {
                return new NodeRuntime(cmd, Source.CONFIGURATION, null);
            }
        }
        String unmet = null;
        String unmetFile = null;
        Optional<Path> versionFile = versionFile(NodeRuntimes::isHostFile, projectRoot, file, null);
        if (versionFile.isPresent()) {
            String wanted = firstLine(readSmall(versionFile.get()).orElse(""));
            String name = String.valueOf(versionFile.get().getFileName());
            Optional<String> node = validVersion(wanted) ? pickHostNvmNode(wanted, nvmNodes.get()) : Optional.empty();
            if (node.isPresent()) {
                return new NodeRuntime(List.of(node.get()), Source.VERSION_FILE, name);
            }
            if (!wanted.isEmpty()) {
                unmet = wanted;
                unmetFile = name;
            }
        }
        List<String> tool = hostTool == null || hostTool.isBlank() ? List.of() : ProgramArgs.tokenize(hostTool.strip());
        if (!tool.isEmpty()) {
            return new NodeRuntime(tool, Source.SETTING, unmetFile, unmet);
        }
        return new NodeRuntime(List.of("node"), Source.PATH, unmetFile, unmet);
    }

    /**
     * The {@code node} among a host's nvm-installed ones ({@code nodePaths}, as {@link #HOST_NVM_NODES_SCRIPT}
     * lists them) that {@code wanted} picks: the newest whose version starts with it ({@code 20} → the newest
     * 20.x), from the first nvm folder that has one. Lines that are not an nvm node path are ignored. Pure.
     */
    public static Optional<String> pickHostNvmNode(String wanted, List<String> nodePaths) {
        if (!validVersion(wanted)) {
            return Optional.empty();
        }
        int[] want = parseVersion(wanted).orElseThrow();
        int parts = wanted.strip().replaceFirst("^v", "").split("\\.").length;
        Map<String, List<String>> byRoot = new LinkedHashMap<>();
        for (String line : nodePaths) {
            Matcher m = HOST_NVM_NODE.matcher(line.strip());
            if (m.matches()) {
                byRoot.computeIfAbsent(m.group(1), k -> new ArrayList<>()).add(line.strip());
            }
        }
        for (List<String> nodes : byRoot.values()) {
            Optional<String> best = nodes.stream()
                    .filter(n -> matches(versionOf(n), want, parts))
                    .max(Comparator.comparing(NodeRuntimes::versionOf, NodeRuntimes::compareVersions));
            if (best.isPresent()) {
                return best;
            }
        }
        return Optional.empty();
    }

    /** Whether a version file's {@code wanted} is a plain version ({@code 20}, {@code 20.11}, {@code v20.11.1}). */
    static boolean validVersion(String wanted) {
        return wanted != null && wanted.strip().matches("v?\\d{1,9}(\\.\\d{1,9}){0,2}");
    }

    private static int[] versionOf(String hostNvmNode) {
        Matcher m = HOST_NVM_NODE.matcher(hostNvmNode);
        return m.matches() ? parseVersion(m.group(2)).orElse(new int[3]) : new int[3];
    }

    private static boolean matches(int[] have, int[] want, int parts) {
        for (int i = 0; i < parts; i++) {
            if (have[i] != want[i]) {
                return false;
            }
        }
        return true;
    }

    /** {@link Files#isRegularFile} that a host's file system failing (a dropped connection) answers no to. */
    private static boolean isHostFile(Path p) {
        try {
            return Files.isRegularFile(p);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * A Node.js for one of Editora's own tools (the JavaScript debug adapter) that must not depend on what a user
     * picked for their programs: the newest nvm-installed Node of at least {@code minMajor}, else {@code node} on
     * PATH. Neither the setting nor a project's version file is consulted.
     */
    public static NodeRuntime resolveForTool(Inputs in, int minMajor) {
        for (Path nvm : in.nvmRoots()) {
            Optional<Path> newest = in.listDir().apply(nvm.resolve("versions").resolve("node")).stream()
                    .filter(d -> parseVersion(String.valueOf(d.getFileName()))
                            .map(v -> v[0] >= minMajor)
                            .orElse(false))
                    .sorted(Comparator.comparing(
                                    (Path d) -> parseVersion(String.valueOf(d.getFileName()))
                                            .orElseThrow(),
                                    NodeRuntimes::compareVersions)
                            .reversed())
                    .map(d -> d.resolve("bin").resolve("node"))
                    .filter(in.isFile())
                    .findFirst();
            if (newest.isPresent()) {
                return new NodeRuntime(List.of(newest.get().toString()), Source.PATH, null);
            }
        }
        return new NodeRuntime(List.of(in.onPath().apply("node").orElse("node")), Source.PATH, null);
    }

    /** {@link #resolveForTool(Inputs, int)} on this machine. Off the FX thread. */
    public static NodeRuntime resolveForTool(int minMajor) {
        return resolveForTool(Inputs.local(null, null, "", ""), minMajor);
    }

    /** A version file's first non-blank, non-comment line, stripped ("" when none). */
    static String firstLine(String text) {
        for (String line : text.split("\\R")) {
            String l = line.strip();
            if (!l.isEmpty() && !l.startsWith("#")) {
                return l;
            }
        }
        return "";
    }

    /**
     * The folder a Node file runs from: the nearest folder holding a {@code package.json}, looked for from the
     * file's folder upward. A file inside {@code node_modules} counts from the folder above the outermost
     * {@code node_modules}, so a dependency's own package never becomes the root. The walk stops at the project
     * root; with no project it goes at most {@link #NO_PROJECT_LEVELS} folders and never reaches the home folder
     * (a stray {@code ~/package.json} is not a package root). Empty when none is found — callers then use the
     * file's own folder.
     */
    public static Optional<Path> packageRoot(
            @Nullable Path file, @Nullable Path projectRoot, @Nullable Path home, Predicate<Path> isFile) {
        if (file == null) {
            return Optional.empty();
        }
        Path start = outsideNodeModules(file.toAbsolutePath().normalize());
        Path dir = start.equals(file.toAbsolutePath().normalize()) ? start.getParent() : start;
        Path stop = projectRoot == null ? null : projectRoot.toAbsolutePath().normalize();
        Path homeDir = home == null ? null : home.toAbsolutePath().normalize();
        int levels = 0;
        while (dir != null) {
            if (stop != null && !dir.startsWith(stop)) {
                break;
            }
            if (stop == null && (levels++ >= NO_PROJECT_LEVELS || dir.equals(homeDir))) {
                break;
            }
            if (isFile.test(dir.resolve("package.json"))) {
                return Optional.of(dir);
            }
            if (dir.equals(stop)) {
                break;
            }
            dir = dir.getParent();
        }
        return Optional.empty();
    }

    /** {@link #packageRoot} on the real file system. */
    public static Optional<Path> packageRoot(Path file, @Nullable Path projectRoot) {
        String home = System.getProperty("user.home");
        return packageRoot(file, projectRoot, home == null ? null : Path.of(home), Files::isRegularFile);
    }

    /** The working folder for a Node file: its package root, else its own folder. */
    public static Path workingDirectory(Path file, @Nullable Path projectRoot) {
        return packageRoot(file, projectRoot)
                .orElseGet(() -> file.toAbsolutePath().getParent());
    }

    /** Whether {@code path} has a {@code node_modules} segment. */
    public static boolean inNodeModules(Path path) {
        if (path == null) {
            return false;
        }
        for (Path part : path) {
            if ("node_modules".equals(part.toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code path} itself, or — when it lies inside {@code node_modules} — the folder that holds the outermost
     * {@code node_modules} ({@code /p/node_modules/a/node_modules/b/x.js} → {@code /p}).
     */
    public static Path outsideNodeModules(Path path) {
        Path root = path.getRoot();
        Path built = root;
        for (Path part : path) {
            if ("node_modules".equals(part.toString())) {
                return built == null ? path : built;
            }
            built = built == null ? part : built.resolve(part);
        }
        return path;
    }

    private static final Pattern VERSION = Pattern.compile("v?(\\d{1,9})(?:\\.(\\d{1,9}))?(?:\\.(\\d{1,9}))?");

    /** {@code [major, minor, patch]} from {@code "v24.18.1"}, {@code "Node.js 22.6"} or {@code "20"}; empty if none. */
    public static Optional<int[]> parseVersion(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = VERSION.matcher(text.strip());
        if (!m.find()) {
            return Optional.empty();
        }
        return Optional.of(new int[] {
            Integer.parseInt(m.group(1)),
            m.group(2) == null ? 0 : Integer.parseInt(m.group(2)),
            m.group(3) == null ? 0 : Integer.parseInt(m.group(3))
        });
    }

    /**
     * Whether a Node of {@code version} runs {@code .ts} files directly (type stripping on by default: 22.18+ on
     * the 22 line, 23.6+ and every later major). Unknown versions answer false.
     */
    public static boolean stripsTypes(String version) {
        Optional<int[]> v = parseVersion(version);
        if (v.isEmpty()) {
            return false;
        }
        int major = v.get()[0];
        int minor = v.get()[1];
        return major > 23 || (major == 23 && minor >= 6) || (major == 22 && minor >= 18);
    }

    /** Whether {@code version} is at least {@code major.minor}. Unknown versions answer false. */
    public static boolean atLeast(String version, int major, int minor) {
        Optional<int[]> v = parseVersion(version);
        return v.isPresent() && (v.get()[0] > major || (v.get()[0] == major && v.get()[1] >= minor));
    }

    // ------------------------------------------------------------------------------------------------- internals

    private static Optional<Path> versionFile(
            Predicate<Path> isFile, @Nullable Path projectRoot, Path file, @Nullable Path home) {
        // Up to the project root (a monorepo keeps its .nvmrc at the top, above each member's package.json);
        // with no project, up to the package root.
        Path stop = projectRoot != null
                ? projectRoot.toAbsolutePath().normalize()
                : packageRoot(file, null, home, isFile).orElse(null);
        Path dir = file.toAbsolutePath().normalize().getParent();
        int levels = 0;
        while (dir != null && levels++ < 32) {
            for (String name : VERSION_FILES) {
                Path candidate = dir.resolve(name);
                if (isFile.test(candidate)) {
                    return Optional.of(candidate);
                }
            }
            if (stop == null || dir.equals(stop) || !dir.startsWith(stop)) {
                break;
            }
            dir = dir.getParent();
        }
        return Optional.empty();
    }

    /**
     * The newest nvm-installed {@code node} matching {@code wanted} — {@code 20}, {@code 20.11}, {@code v20.11.1};
     * aliases such as {@code lts/*} or {@code node} are not resolved here (empty).
     */
    static Optional<Path> nvmNode(Inputs in, String wanted) {
        Optional<int[]> want = parseVersion(wanted);
        if (want.isEmpty() || !wanted.strip().matches("v?\\d+(\\.\\d+){0,2}")) {
            return Optional.empty();
        }
        int parts = wanted.strip().replaceFirst("^v", "").split("\\.").length;
        for (Path nvm : in.nvmRoots()) {
            Optional<Path> found = nvmNodeIn(in, nvm.resolve("versions").resolve("node"), want.get(), parts);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static Optional<Path> nvmNodeIn(Inputs in, Path versions, int[] want, int parts) {
        return in.listDir().apply(versions).stream()
                .filter(d -> {
                    Optional<int[]> have = parseVersion(d.getFileName().toString());
                    if (have.isEmpty()) {
                        return false;
                    }
                    for (int i = 0; i < parts; i++) {
                        if (have.get()[i] != want[i]) {
                            return false;
                        }
                    }
                    return true;
                })
                .sorted(Comparator.comparing(
                                (Path d) ->
                                        parseVersion(d.getFileName().toString()).orElseThrow(),
                                NodeRuntimes::compareVersions)
                        .reversed())
                .map(d -> d.resolve("bin").resolve("node"))
                .filter(in.isFile())
                .findFirst();
    }

    private static int compareVersions(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return Integer.compare(a[i], b[i]);
            }
        }
        return 0;
    }

    private static List<String> tokens(String text) {
        try {
            return ProgramArgs.commandLine(text);
        } catch (IllegalArgumentException e) {
            return List.of(text);
        }
    }

    private static Optional<String> readSmall(Path p) {
        try {
            return Files.size(p) > 4096 ? Optional.empty() : Optional.of(Files.readString(p));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static List<Path> list(Path dir) {
        try (var s = Files.list(dir)) {
            return s.toList();
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }
}
