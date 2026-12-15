package com.editora.ui;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;

import com.editora.editops.LineEndings;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A project's worktree setup (H11 of docs/ade-harness-wants.md; docs/ade-worktrees.md, "Worktree setup"): the optional
 * committed {@value #FILE} that says what a fresh ADE worktree needs before its agent's first turn. It holds
 * {@code setup} and {@code teardown} commands (a string or a list; a {@code windows} object may hold the Windows
 * ones), {@code copy} globs of files the main checkout has and a worktree does not (git-ignored ones: {@code .env*}),
 * and a {@code ports} range from which each session gets a port of its own as {@code EDITORA_PORT}.
 *
 * <p>Nothing in the file is used until its folder is trusted and this very file (by {@link #fingerprint}) was approved
 * ({@link #gate}). Pure but for the file system ({@link #load}, {@link #copy}) and the port probe ({@link #portFree});
 * the leases ({@link Ports}) are thread-safe. {@link AdeWorktreeSetupFlow} runs it for the window.
 */
final class AdeWorktreeSetup {

    /** Where the file is, from the project's folder. */
    static final String FILE = ".editora/worktree.json";

    /** The variable a session's port is given as. */
    static final String PORT_VARIABLE = "EDITORA_PORT";

    /** A larger file is no setup file: refused unread. */
    static final long MAX_FILE_BYTES = 64 * 1024;

    /** At most this many files are copied for one worktree; the rest are counted as left out. */
    static final int MAX_COPIED = 10_000;

    /** How long a teardown may run before it is stopped. */
    static final Duration TEARDOWN_LIMIT = Duration.ofMinutes(2);

    /** How long a setup may run before it is stopped (it can be stopped sooner from the Run pane). */
    static final Duration SETUP_LIMIT = Duration.ofMinutes(30);

    private static final ObjectMapper JSON = new ObjectMapper();

    private AdeWorktreeSetup() {}

    /** A port range, both ends included. */
    record Range(int from, int to) {
        int size() {
            return to - from + 1;
        }

        @Override
        public String toString() {
            return from == to ? String.valueOf(from) : from + "–" + to;
        }
    }

    /**
     * What the file says: the commands for other systems and for Windows ({@code null}: the others' ones), the copy
     * globs, the port range (null: none), and the keys it has that mean nothing here ({@code ignored}, shown).
     */
    record Config(
            List<String> setup,
            List<String> teardown,
            @Nullable List<String> windowsSetup,
            @Nullable List<String> windowsTeardown,
            List<String> copy,
            @Nullable Range ports,
            List<String> ignored) {

        Config {
            setup = List.copyOf(setup);
            teardown = List.copyOf(teardown);
            windowsSetup = windowsSetup == null ? null : List.copyOf(windowsSetup);
            windowsTeardown = windowsTeardown == null ? null : List.copyOf(windowsTeardown);
            copy = List.copyOf(copy);
            ignored = List.copyOf(ignored);
        }

        /** The setup commands on this system ({@code windows}: Windows). */
        List<String> setup(boolean windows) {
            List<String> w = windowsSetup;
            return windows && w != null ? w : setup;
        }

        /** The teardown commands on this system. */
        List<String> teardown(boolean windows) {
            List<String> w = windowsTeardown;
            return windows && w != null ? w : teardown;
        }

        /** Whether the file asks for anything at all. */
        boolean empty() {
            return setup.isEmpty()
                    && teardown.isEmpty()
                    && (windowsSetup == null || windowsSetup.isEmpty())
                    && (windowsTeardown == null || windowsTeardown.isEmpty())
                    && copy.isEmpty()
                    && ports == null;
        }
    }

    /**
     * A project's file as read: no file ({@code config} and {@code error} null), one that did not read ({@code error}),
     * or its {@code config}; {@code fingerprint} is that of its text (blank with no file).
     */
    record Loaded(@Nullable Config config, @Nullable String error, String fingerprint) {
        static final Loaded NONE = new Loaded(null, null, "");

        boolean present() {
            return config != null || error != null;
        }
    }

    /** Reads {@code project}'s {@value #FILE}. Blocking. */
    static Loaded load(Path project) {
        Path file = project.resolve(FILE);
        try {
            if (!Files.isRegularFile(file)) {
                return Loaded.NONE;
            }
            if (Files.size(file) > MAX_FILE_BYTES) {
                return new Loaded(null, tr("ade.setup.tooLarge", MAX_FILE_BYTES / 1024), "");
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            String fp = fingerprint(text);
            try {
                return new Loaded(parse(text), null, fp);
            } catch (IllegalArgumentException e) {
                return new Loaded(null, e.getMessage(), fp);
            }
        } catch (IOException | RuntimeException e) {
            return new Loaded(null, String.valueOf(e.getMessage()), "");
        }
    }

    /**
     * The file's {@code text} as a {@link Config}. Unknown keys are kept in {@link Config#ignored}.
     *
     * @throws IllegalArgumentException with what is wrong, in words: not JSON, a key of the wrong kind, a glob that
     *     leaves the project, a range that is not one
     */
    static Config parse(String text) {
        JsonNode root;
        try {
            root = JSON.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(
                    tr("ade.setup.notJson", e.getOriginalMessage() == null ? "" : e.getOriginalMessage()), e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(tr("ade.setup.notObject"));
        }
        List<String> ignored = new ArrayList<>();
        List<String> setup = List.of();
        List<String> teardown = List.of();
        List<String> winSetup = null;
        List<String> winTeardown = null;
        List<String> copy = List.of();
        Range ports = null;
        for (Iterator<Map.Entry<String, JsonNode>> it = root.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> e = it.next();
            JsonNode v = e.getValue();
            switch (e.getKey()) {
                case "setup" -> setup = commands("setup", v);
                case "teardown" -> teardown = commands("teardown", v);
                case "copy" -> copy = globs(v);
                case "ports" -> ports = range(v);
                case "windows" -> {
                    if (!v.isObject()) {
                        throw new IllegalArgumentException(tr("ade.setup.badKey", "windows"));
                    }
                    for (Iterator<Map.Entry<String, JsonNode>> w = v.fields(); w.hasNext(); ) {
                        Map.Entry<String, JsonNode> we = w.next();
                        switch (we.getKey()) {
                            case "setup" -> winSetup = commands("windows.setup", we.getValue());
                            case "teardown" -> winTeardown = commands("windows.teardown", we.getValue());
                            default -> ignored.add("windows." + we.getKey());
                        }
                    }
                }
                default -> ignored.add(e.getKey());
            }
        }
        return new Config(setup, teardown, winSetup, winTeardown, copy, ports, ignored);
    }

    /** A command key's value: one string, or a list of strings; blank ones dropped. */
    private static List<String> commands(String key, JsonNode v) {
        List<String> out = new ArrayList<>();
        if (v.isTextual()) {
            if (!v.asText().isBlank()) {
                out.add(v.asText().strip());
            }
            return out;
        }
        if (!v.isArray()) {
            throw new IllegalArgumentException(tr("ade.setup.badKey", key));
        }
        for (JsonNode n : v) {
            if (!n.isTextual()) {
                throw new IllegalArgumentException(tr("ade.setup.badKey", key));
            }
            if (!n.asText().isBlank()) {
                out.add(n.asText().strip());
            }
        }
        return out;
    }

    /** The {@code copy} value: one glob or a list of them, each relative and inside the project. */
    private static List<String> globs(JsonNode v) {
        List<String> raw = commands("copy", v);
        List<String> out = new ArrayList<>();
        for (String g : raw) {
            String glob = g.replace('\\', '/');
            boolean absolute = glob.startsWith("/") || (glob.length() > 1 && glob.charAt(1) == ':');
            boolean up = false;
            for (String segment : glob.split("/")) {
                if (segment.equals("..")) {
                    up = true;
                }
            }
            if (absolute || up) {
                throw new IllegalArgumentException(tr("ade.setup.globOutside", g));
            }
            while (glob.startsWith("./")) {
                glob = glob.substring(2);
            }
            if (!glob.isEmpty()) {
                out.add(glob);
            }
        }
        return out;
    }

    /** The {@code ports} value: {@code "3000-3099"}, or one port as a number or a string. */
    private static Range range(JsonNode v) {
        String text = v.isNumber()
                ? String.valueOf(v.asInt())
                : v.isTextual() ? v.asText().strip() : null;
        if (text == null) {
            throw new IllegalArgumentException(tr("ade.setup.badPorts", v.toString()));
        }
        try {
            int dash = text.indexOf('-');
            int from = Integer.parseInt((dash < 0 ? text : text.substring(0, dash)).strip());
            int to = dash < 0 ? from : Integer.parseInt(text.substring(dash + 1).strip());
            if (from < 1 || to > 65_535 || from > to) {
                throw new IllegalArgumentException(tr("ade.setup.badPorts", text));
            }
            return new Range(from, to);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("ade.setup.badPorts", text), e);
        }
    }

    /**
     * The fingerprint an approval is kept by: the SHA-256 (hex) of the file's text, line ends made {@code \n} first,
     * so a checkout on Windows and one elsewhere agree.
     */
    static String fingerprint(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(LineEndings.toLf(text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e); // every JDK has it
        }
    }

    /** What may happen with a project's file. */
    enum Gate {
        /** Trusted, and this very file approved: it is used. */
        RUN,
        /** Trusted, but this file was never approved, or changed since: shown and asked about once. */
        ASK,
        /** The folder is not trusted: nothing in the file is used, and nothing is asked about it. */
        UNTRUSTED
    }

    /**
     * What may happen with a file of {@code fingerprint} in a folder that is {@code trusted}, {@code approved} the
     * fingerprint approved for it (null: none). Pure.
     */
    static Gate gate(boolean trusted, @Nullable String approved, String fingerprint) {
        if (!trusted) {
            return Gate.UNTRUSTED;
        }
        return fingerprint.equals(approved) ? Gate.RUN : Gate.ASK;
    }

    /**
     * The question before a file is used for the first time, or after it changed ({@code changed}): what it runs, what
     * it copies and which ports it hands out, in project {@code name}, for this system. Pure.
     */
    static Confirm.Question question(Config config, String name, boolean changed, boolean windows) {
        StringBuilder what = new StringBuilder();
        what.append(tr(changed ? "ade.setup.ask.changed" : "ade.setup.ask.new", name, FILE));
        List<String> setup = config.setup(windows);
        List<String> teardown = config.teardown(windows);
        if (!setup.isEmpty()) {
            what.append("\n\n").append(tr("ade.setup.ask.setup"));
            setup.forEach(c -> what.append("\n  ").append(c));
        }
        if (!teardown.isEmpty()) {
            what.append("\n\n").append(tr("ade.setup.ask.teardown"));
            teardown.forEach(c -> what.append("\n  ").append(c));
        }
        if (!config.copy().isEmpty()) {
            what.append("\n\n").append(tr("ade.setup.ask.copy")).append(' ').append(String.join(", ", config.copy()));
        }
        Range ports = config.ports();
        if (ports != null) {
            what.append("\n\n").append(tr("ade.setup.ask.ports", PORT_VARIABLE, ports.toString()));
        }
        what.append("\n\n").append(tr("ade.setup.ask.once"));
        return new Confirm.Question(tr("ade.setup.ask.title"), null, what.toString(), tr("ade.setup.ask.action"));
    }

    /**
     * {@code commands} as one script for the system's shell: on Windows joined with {@code &&} for {@code cmd}, else
     * one per line after {@code set -e}. Either way the first that fails ends it, with its exit code. Pure.
     */
    static String script(List<String> commands, boolean windows) {
        if (windows) {
            return String.join(" && ", commands);
        }
        return "set -e\n" + String.join("\n", commands);
    }

    /**
     * The argv that runs {@code script} through the system's shell: {@code cmd.exe /d /s /c} on Windows, else
     * {@code /bin/bash -c} where there is a bash, {@code /bin/sh -c} where not. Pure.
     */
    static List<String> shell(String script, boolean windows, boolean bash) {
        if (windows) {
            return List.of("cmd.exe", "/d", "/s", "/c", script);
        }
        return List.of(bash ? "/bin/bash" : "/bin/sh", "-c", script);
    }

    /** {@link #shell(String, boolean, boolean)} on this computer. */
    static List<String> shellHere(List<String> commands) {
        boolean windows = com.editora.base.Os.isWindows();
        return shell(script(commands, windows), windows, !windows && Files.isExecutable(Path.of("/bin/bash")));
    }

    /** What {@link #copy} did: how many files it copied (a few named), how many it left out over the cap, and failures. */
    record Copied(int files, List<String> named, int leftOut, List<String> failed) {
        static final Copied NONE = new Copied(0, List.of(), 0, List.of());

        Copied {
            named = List.copyOf(named);
            failed = List.copyOf(failed);
        }
    }

    /** At most this many copied files are named; the rest counted. */
    static final int NAMED = 5;

    /**
     * Copies into the worktree at {@code to} each file of the main checkout at {@code from} that one of {@code globs}
     * matches (by its path from {@code from}, with {@code /}) and the worktree does not have: tracked files are there
     * already, so what comes over is what git ignores ({@code .env}) or does not know. A glob that matches a folder
     * copies all of it. Never a file the worktree has (never overwritten), never a link (it could point anywhere),
     * never inside {@code .git}; at most {@link #MAX_COPIED} files. Blocking.
     */
    static Copied copy(Path from, Path to, List<String> globs) {
        if (globs.isEmpty()) {
            return Copied.NONE;
        }
        List<Pattern> patterns = new ArrayList<>();
        for (String g : globs) {
            patterns.add(globRegex(g));
        }
        Path root = from.toAbsolutePath().normalize();
        Path target = to.toAbsolutePath().normalize();
        CopyWalk walk = new CopyWalk(root, target, patterns);
        for (String g : globs) {
            Path base = root.resolve(literalBase(g));
            if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            int depth = g.contains("**") ? Integer.MAX_VALUE : Math.max(1, segments(g) - segments(literalBase(g)));
            try {
                Files.walkFileTree(base, EnumSet.noneOf(java.nio.file.FileVisitOption.class), depth, walk);
            } catch (IOException e) {
                walk.failed.add(base + ": " + e.getMessage());
            }
        }
        return new Copied(walk.copied, walk.named, walk.leftOut, walk.failed);
    }

    /** The walk {@link #copy} makes from each glob's literal start. */
    private static final class CopyWalk extends SimpleFileVisitor<Path> {
        private final Path root;
        private final Path target;
        private final List<Pattern> patterns;
        int copied;
        int leftOut;
        final List<String> named = new ArrayList<>();
        final List<String> failed = new ArrayList<>();

        CopyWalk(Path root, Path target, List<Pattern> patterns) {
            this.root = root;
            this.target = target;
            this.patterns = patterns;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            Path name = dir.getFileName();
            if (name != null && name.toString().equals(".git")) {
                return FileVisitResult.SKIP_SUBTREE;
            }
            if (attrs.isSymbolicLink()) {
                return FileVisitResult.SKIP_SUBTREE;
            }
            String rel = relative(dir);
            if (!rel.isEmpty() && matches(rel)) {
                copyTree(dir);
                return FileVisitResult.SKIP_SUBTREE;
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (attrs.isSymbolicLink() || !matches(relative(file))) {
                return FileVisitResult.CONTINUE;
            }
            Path name = file.getFileName();
            if (attrs.isDirectory()) { // a folder at the walk's last depth comes here, not to preVisitDirectory
                if (name == null || !name.toString().equals(".git")) {
                    copyTree(file);
                }
            } else if (attrs.isRegularFile()) {
                copyOne(file);
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException e) {
            return FileVisitResult.CONTINUE; // unreadable: left out, as git status would
        }

        private boolean matches(String rel) {
            for (Pattern p : patterns) {
                if (p.matcher(rel).matches()) {
                    return true;
                }
            }
            return false;
        }

        private String relative(Path p) {
            return root.relativize(p).toString().replace('\\', '/');
        }

        /** Copies every file under {@code dir} (no links, no {@code .git}). */
        private void copyTree(Path dir) {
            try {
                Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) {
                        Path name = d.getFileName();
                        boolean git = name != null && name.toString().equals(".git");
                        return git || attrs.isSymbolicLink() ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (attrs.isRegularFile() && !attrs.isSymbolicLink()) {
                            copyOne(file);
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) {
                failed.add(relative(dir) + ": " + e.getMessage());
            }
        }

        private void copyOne(Path file) {
            String rel = relative(file);
            Path dest = target.resolve(root.relativize(file)).normalize();
            if (!dest.startsWith(target) || Files.exists(dest, LinkOption.NOFOLLOW_LINKS)) {
                return; // the worktree has it (tracked, or copied by an earlier glob): never overwritten
            }
            if (copied >= MAX_COPIED) {
                leftOut++;
                return;
            }
            try {
                Path parent = dest.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.copy(file, dest, StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS);
                copied++;
                if (named.size() < NAMED) {
                    named.add(rel);
                }
            } catch (IOException | RuntimeException e) {
                failed.add(rel + ": " + e.getMessage());
            }
        }
    }

    /** The folders at the start of {@code glob} that have no wildcard in them ({@code config/*.yml} → {@code config}). */
    static String literalBase(String glob) {
        String[] parts = glob.split("/");
        StringBuilder base = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            if (hasWildcard(parts[i])) {
                break;
            }
            if (!base.isEmpty()) {
                base.append('/');
            }
            base.append(parts[i]);
        }
        return base.toString();
    }

    private static int segments(String path) {
        if (path.isEmpty()) {
            return 0;
        }
        return path.split("/").length;
    }

    private static boolean hasWildcard(String s) {
        return s.indexOf('*') >= 0 || s.indexOf('?') >= 0 || s.indexOf('[') >= 0 || s.indexOf('{') >= 0;
    }

    /**
     * {@code glob} as a regex over a path with {@code /}: {@code *} and {@code ?} stay inside a folder, {@code **}
     * crosses folders ({@code **}{@code /} also matches no folder), {@code {a,b}} is either, {@code [..]} a class. The
     * same on every system, unlike the platform's glob matcher. Pure.
     */
    static Pattern globRegex(String glob) {
        StringBuilder re = new StringBuilder();
        int braces = 0;
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                        boolean slash = i + 2 < glob.length() && glob.charAt(i + 2) == '/';
                        re.append(slash ? "(?:.*/)?" : ".*");
                        i += slash ? 2 : 1;
                    } else {
                        re.append("[^/]*");
                    }
                }
                case '?' -> re.append("[^/]");
                case '{' -> {
                    re.append("(?:");
                    braces++;
                }
                case '}' -> {
                    if (braces > 0) {
                        re.append(')');
                        braces--;
                    } else {
                        re.append("\\}");
                    }
                }
                case ',' -> re.append(braces > 0 ? "|" : ",");
                case '[' -> {
                    int close = glob.indexOf(']', i + 1);
                    if (close < 0) {
                        re.append("\\[");
                    } else {
                        String cls = glob.substring(i + 1, close).replace("\\", "\\\\");
                        re.append('[')
                                .append(cls.startsWith("!") ? "^" + cls.substring(1) : cls)
                                .append(']');
                        i = close;
                    }
                }
                default -> re.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(re.toString());
    }

    /**
     * The ports handed to live sessions, one per worktree folder, never the same twice while held: process-wide, so two
     * ADE windows never give one port twice. A session keeps its port until its worktree is removed (or Editora quits).
     * Thread-safe.
     */
    static final class Ports {
        private final Map<Path, Integer> leases = new HashMap<>();

        /**
         * The port {@code folder}'s session holds, leasing one from {@code range} when it holds none: the first that no
         * other session holds and {@code free} says nothing listens on, starting at a place picked from the folder's
         * path (so a session reopened after a restart usually gets its port back). Null when every port of the range
         * is taken.
         */
        synchronized @Nullable Integer lease(Path folder, Range range, IntPredicate free) {
            Path key = key(folder);
            Integer held = leases.get(key);
            if (held != null) {
                return held;
            }
            java.util.Set<Integer> taken = new java.util.HashSet<>(leases.values());
            int size = range.size();
            int start = Math.floorMod(key.toString().hashCode(), size);
            for (int i = 0; i < size; i++) {
                int port = range.from() + (start + i) % size;
                if (!taken.contains(port) && free.test(port)) {
                    leases.put(key, port);
                    return port;
                }
            }
            return null;
        }

        /** The port {@code folder}'s session holds, or null. */
        synchronized @Nullable Integer leased(Path folder) {
            return leases.get(key(folder));
        }

        /** {@code folder}'s session gives its port back (its worktree was removed). */
        synchronized void release(Path folder) {
            leases.remove(key(folder));
        }

        /** Every lease, by folder (tests). */
        synchronized Map<Path, Integer> all() {
            return new LinkedHashMap<>(leases);
        }

        private static Path key(Path folder) {
            return folder.toAbsolutePath().normalize();
        }
    }

    /** The leases of this Editora. */
    static final Ports PORTS = new Ports();

    /** The variables a session in {@code folder} holding {@code port} gets (none for a null port). Pure. */
    static Map<String, String> env(@Nullable Integer port) {
        return port == null ? Map.of() : Map.of(PORT_VARIABLE, String.valueOf(port));
    }

    /** Whether nothing on this computer listens on {@code port} of the loopback address now. Blocking, briefly. */
    static boolean portFree(int port) {
        try (ServerSocket s = new ServerSocket()) {
            s.setReuseAddress(false);
            s.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * The main checkout's folder that worktree folder {@code folder} was made from, the same subfolder of it, by the
     * {@code .git} file of the worktree ({@code gitdir: <repo>/.git/worktrees/<name>}); null when {@code folder} is no
     * linked worktree or its repository has no main checkout (a bare one). No process. Blocking (a few reads).
     */
    static @Nullable Path projectOf(Path folder) {
        Path at = folder.toAbsolutePath().normalize();
        for (Path top = at; top != null; top = top.getParent()) {
            Path dotGit = top.resolve(".git");
            if (Files.isDirectory(dotGit)) {
                return null; // a main checkout itself
            }
            if (!Files.isRegularFile(dotGit)) {
                continue;
            }
            try {
                String line = Files.readString(dotGit, StandardCharsets.UTF_8).strip();
                if (!line.startsWith("gitdir:")) {
                    return null;
                }
                Path gitdir =
                        top.resolve(line.substring("gitdir:".length()).strip()).normalize();
                Path worktrees = gitdir.getParent();
                Path common = worktrees == null ? null : worktrees.getParent();
                if (worktrees == null
                        || common == null
                        || worktrees.getFileName() == null
                        || !worktrees.getFileName().toString().equals("worktrees")
                        || common.getFileName() == null
                        || !common.getFileName().toString().equals(".git")) {
                    return null;
                }
                Path main = common.getParent();
                return main == null ? null : main.resolve(top.relativize(at)).normalize();
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * The variables an agent started in {@code folder} gets ({@link com.editora.agent.AgentProcessEnv}): its session's
     * port. A worktree folder that holds none yet (a session reopened after a restart, or made again from its
     * snapshot) gets one now, when its project is trusted, has a port range in its file, and that file is approved.
     * Blocking (reads the file once per folder that holds no port).
     */
    static Map<String, String> agentEnv(Path folder) {
        Integer port = PORTS.leased(folder);
        if (port != null) {
            return env(port);
        }
        Path project = projectOf(folder);
        if (project == null) {
            return Map.of();
        }
        Loaded loaded = load(project);
        Config config = loaded.config();
        Range range = config == null ? null : config.ports();
        if (range == null
                || gate(
                                com.editora.config.TrustStore.trustedNow(project),
                                com.editora.config.TrustStore.approvedWorktreeSetupNow(project),
                                loaded.fingerprint())
                        != Gate.RUN) {
            return Map.of();
        }
        return env(PORTS.lease(folder, range, AdeWorktreeSetup::portFree));
    }

    /** Runs commands to their end, blocking: the seam {@link #tearDown} runs teardown through. */
    @FunctionalInterface
    interface Runner {
        /** Runs {@code argv} in {@code dir} with {@code env} on top of the user's, for at most {@code limit}; its exit. */
        int run(List<String> argv, Path dir, Map<String, String> env, Duration limit) throws IOException;
    }

    /** What a teardown did. */
    enum TeardownResult {
        /** The project has no file, or no teardown in it: nothing ran. */
        NONE,
        /** The folder is not trusted, or the file was never approved: nothing ran. */
        NOT_ALLOWED,
        /** The file changed since it was approved: nothing ran (it is asked about at the next setup). */
        CHANGED,
        /** It ran and ended with 0. */
        DONE,
        /** It ran and failed (or could not start). */
        FAILED
    }

    /** A teardown's result, with its exit code when it ran ({@code -1}: did not start or was stopped). */
    record Teardown(TeardownResult result, int exit, String detail) {}

    /**
     * Runs {@code project}'s teardown in the worktree at {@code folder}, which is about to be removed: only when the
     * folder is {@code trusted} and the file is the one {@code approved} (its fingerprint); read from the project's
     * main checkout, never from the worktree, which the agent may have changed. The session's port goes back to
     * {@code ports} whatever happens. Never throws. Blocking.
     */
    static Teardown tearDown(
            Path project,
            Path folder,
            boolean trusted,
            @Nullable String approved,
            boolean windows,
            Ports ports,
            Runner runner) {
        try {
            Loaded loaded = load(project);
            Config config = loaded.config();
            if (config == null || config.teardown(windows).isEmpty()) {
                return new Teardown(TeardownResult.NONE, 0, "");
            }
            Gate gate = gate(trusted, approved, loaded.fingerprint());
            if (gate != Gate.RUN) {
                return new Teardown(
                        approved != null && gate == Gate.ASK ? TeardownResult.CHANGED : TeardownResult.NOT_ALLOWED,
                        0,
                        "");
            }
            Integer port = ports.leased(folder);
            Range range = config.ports();
            if (port == null && range != null) {
                port = ports.lease(folder, range, AdeWorktreeSetup::portFree);
            }
            List<String> commands = config.teardown(windows);
            List<String> argv = windows
                    ? shell(script(commands, true), true, false)
                    : shell(script(commands, false), false, Files.isExecutable(Path.of("/bin/bash")));
            int exit = runner.run(argv, folder, env(port), TEARDOWN_LIMIT);
            return new Teardown(exit == 0 ? TeardownResult.DONE : TeardownResult.FAILED, exit, "");
        } catch (IOException | RuntimeException e) {
            return new Teardown(TeardownResult.FAILED, -1, String.valueOf(e.getMessage()));
        } finally {
            ports.release(folder);
        }
    }
}
