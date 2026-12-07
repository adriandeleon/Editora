package com.editora.lsp;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

import com.editora.io.WatchServices;
import com.editora.perf.BlockingSites;
import com.editora.search.DependencyDirs;
import com.editora.search.GitignoreFilter;
import org.jspecify.annotations.Nullable;

/**
 * Watches a language server's workspace folder when nothing else does — a window with no project, or a server
 * rooted outside the project — and reports what changed on disk as {@code workspace/didChangeWatchedFiles}
 * events. Without it a module created, deleted or edited by git, a terminal or another
 * window stayed unknown to the server until a restart: the Project panel's watcher was the only source.
 *
 * <p>Folders a server never analyses are skipped — hidden ones ({@code .git}, {@code .venv}), {@code
 * node_modules}, {@code __pycache__}, any virtual environment, and those the project's {@code .gitignore} files
 * leave out ({@code target/}, {@code dist/}, …) — and at most {@link #MAX_DIRS} folders are
 * watched, so a server rooted at a huge tree costs a bounded number of watches. Events are coalesced for
 * {@link #COALESCE_MS} and merged per path ({@link LspManager#mergeWatched}). One virtual thread per watcher.
 */
final class RootWatcher implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(RootWatcher.class.getName());

    /** The most folders one watcher registers. */
    static final int MAX_DIRS = 2000;

    /** The most folders a polling fallback watches: each is listed every couple of seconds. */
    static final int MAX_POLLED_DIRS = 300;

    /** How long a burst of events is gathered before it is reported. */
    static final long COALESCE_MS = 300;

    private final Path root;
    private final WatchService ws;
    private final Map<WatchKey, Path> dirs = new HashMap<>();
    private final Consumer<List<LspManager.WatchedFile>> sink;
    private final Predicate<Path> reported;
    private final boolean skipOutputs;
    /** Only the root folder itself is watched, not the folders in it: a library folder. */
    private boolean shallow;
    /** The root's {@code .gitignore} rules: a folder they leave out is not watched. */
    private final GitignoreFilter ignore;

    private volatile boolean closed;

    private RootWatcher(
            Path root,
            WatchService ws,
            Consumer<List<LspManager.WatchedFile>> sink,
            Predicate<Path> reported,
            boolean skipOutputs) {
        this.root = root;
        this.ws = ws;
        this.sink = sink;
        this.reported = reported;
        this.skipOutputs = skipOutputs;
        this.ignore = GitignoreFilter.load(root);
    }

    /** Starts watching {@code root}; {@code sink} gets each coalesced batch on the watcher's thread. Null on failure. */
    static @Nullable RootWatcher start(Path root, Consumer<List<LspManager.WatchedFile>> sink) {
        return start(root, sink, path -> true, false);
    }

    /**
     * As above, reporting only the paths {@code reported} accepts (a grammar watcher's {@code *.xsd}, …), and not
     * watching a build's output folders, which hold no build files and used up the folder cap.
     */
    static @Nullable RootWatcher start(
            Path root, Consumer<List<LspManager.WatchedFile>> sink, Predicate<Path> reported) {
        return start(root, sink, reported, true);
    }

    private static @Nullable RootWatcher start(
            Path root, Consumer<List<LspManager.WatchedFile>> sink, Predicate<Path> reported, boolean skipOutputs) {
        BlockingSites.enter("RootWatcher.start");
        try {
            if (!Files.isDirectory(root) || root.getFileSystem() != FileSystems.getDefault()) {
                return null;
            }
            RootWatcher w = new RootWatcher(root, WatchServices.open(), sink, reported, skipOutputs);
            try {
                w.registerTree(root);
            } catch (RuntimeException e) {
                w.ws.close(); // a watcher that is not returned is never closed: it held an inotify instance
                throw e;
            }
            Thread.ofVirtual().name("lsp-root-watcher").start(w::loop);
            return w;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "cannot watch " + root, e);
            return null;
        }
    }

    /**
     * Watches {@code dir} alone — what is created in it or removed from it, not what changes inside its folders: a
     * virtual environment's {@code site-packages}, where {@code pip install} adds a package folder (Python review 2,
     * B102). Null on failure.
     */
    static @Nullable RootWatcher startShallow(Path dir, Consumer<List<LspManager.WatchedFile>> sink) {
        try {
            if (!Files.isDirectory(dir) || dir.getFileSystem() != FileSystems.getDefault()) {
                return null;
            }
            RootWatcher w = new RootWatcher(dir, WatchServices.open(), sink, path -> true, false);
            w.shallow = true;
            try {
                w.registerTree(dir);
            } catch (RuntimeException e) {
                w.ws.close();
                throw e;
            }
            Thread.ofVirtual().name("lsp-library-watcher").start(w::loop);
            return w;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "cannot watch " + dir, e);
            return null;
        }
    }

    Path root() {
        return root;
    }

    /** How many folders are watched (tests). */
    int watchedDirs() {
        synchronized (dirs) {
            return dirs.size();
        }
    }

    /**
     * Whether {@code dir} itself is watched: a tree past {@link #MAX_DIRS} folders is watched only in part, so a file
     * under the root is not reported for that alone.
     */
    boolean watches(Path dir) {
        synchronized (dirs) {
            return dirs.containsValue(dir);
        }
    }

    /** Whether {@code dir} is a build's output folder: {@code target}, {@code build}, {@code out} or {@code bin} beside a build file. */
    static boolean buildOutput(Path dir) {
        Path name = dir.getFileName();
        Path parent = dir.getParent();
        return name != null
                && parent != null
                && Set.of("target", "build", "out", "bin").contains(name.toString())
                && Stream.of("pom.xml", "build.gradle", "build.gradle.kts")
                        .anyMatch(f -> Files.isRegularFile(parent.resolve(f)));
    }

    /**
     * Whether a folder is one a language server never analyses: hidden, packages, caches, environments. Pure.
     * Eclipse's {@code .settings} is watched: a formatter profile kept there and edited outside Editora was never
     * re-read.
     */
    static boolean skipped(Path dir) {
        Path name = dir.getFileName();
        String n = name == null ? "" : name.toString();
        return (n.startsWith(".") && !n.equals(".settings"))
                || DependencyDirs.NAMES.contains(n)
                || n.equals("__pycache__")
                || Files.isRegularFile(dir.resolve("pyvenv.cfg"));
    }

    /** The root-relative, {@code /}-separated path of {@code dir} ("" for the root). */
    private String relative(Path dir) {
        return root.relativize(dir).toString().replace('\\', '/');
    }

    /**
     * The {@code .gitignore} rules for {@code dir} at or below the root: the root's, plus each one from the root down
     * to {@code dir}, its own included. A folder created after the start was registered with the root's rules alone,
     * so a nested {@code .gitignore} above it no longer counted (LSP/DAP review 2026-12-06, L11).
     */
    private GitignoreFilter rulesFor(Path dir) {
        GitignoreFilter rules = ignore;
        if (dir.equals(root) || !dir.startsWith(root)) {
            return rules;
        }
        Path at = root;
        for (Path part : root.relativize(dir)) {
            at = at.resolve(part);
            rules = rules.nested(at, relative(at));
        }
        return rules;
    }

    /**
     * Registers {@code start}'s folders level by level: build files and sources sit near the top, so past
     * {@link #MAX_DIRS} folders a module's pom.xml is watched before a deep asset tree is (fourteenth check CJ6).
     * Skips hidden, dependency and (for a build-file watcher) build-output folders, and every folder a
     * {@code .gitignore} on the way down leaves out.
     */
    private void registerTree(Path start) {
        // each folder's rules: its parent's, plus a .gitignore of its own (a monorepo keeps them per package)
        Map<Path, GitignoreFilter> rules = new HashMap<>();
        Path above = start.getParent();
        if (!start.equals(root) && above != null) {
            rules.put(above, rulesFor(above)); // a folder made later: its ancestors' own .gitignore files too (L11)
        }
        ArrayDeque<Path> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            Path dir = queue.poll();
            if (!dir.equals(root)) {
                if (skipped(dir) || (skipOutputs && buildOutput(dir))) {
                    continue;
                }
                String rel = relative(dir);
                var parent = rules.getOrDefault(dir.getParent(), ignore);
                if (parent.ignored(rel, true)) {
                    continue;
                }
                rules.put(dir, parent.nested(dir, rel));
            }
            synchronized (dirs) {
                if (dirs.size() >= (WatchServices.isPolling(ws) ? MAX_POLLED_DIRS : MAX_DIRS)) {
                    LOG.fine(() -> "watching only part of " + root + ": " + dirs.size() + " folders");
                    return;
                }
                try {
                    dirs.put(
                            WatchServices.register(
                                    dir,
                                    ws,
                                    StandardWatchEventKinds.ENTRY_CREATE,
                                    StandardWatchEventKinds.ENTRY_DELETE,
                                    StandardWatchEventKinds.ENTRY_MODIFY),
                            dir);
                } catch (IOException | RuntimeException e) {
                    continue;
                }
            }
            if (shallow) {
                return;
            }
            try (var children = Files.list(dir)) {
                children.filter(c -> Files.isDirectory(c, LinkOption.NOFOLLOW_LINKS))
                        .sorted()
                        .forEach(queue::add);
            } catch (IOException | RuntimeException e) {
                // unreadable: its folders are not watched
            }
        }
    }

    private void loop() {
        try {
            while (!closed) {
                WatchKey first = ws.take();
                overflowSeen = false;
                Map<Path, LspManager.WatchedKind> batch = new LinkedHashMap<>();
                drain(first, batch);
                long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(COALESCE_MS);
                long left;
                while ((left = until - System.nanoTime()) > 0) {
                    WatchKey more = ws.poll(left, TimeUnit.NANOSECONDS);
                    if (more == null) {
                        break;
                    }
                    drain(more, batch);
                }
                if (!batch.isEmpty() && !closed) {
                    List<LspManager.WatchedFile> out = new ArrayList<>();
                    batch.forEach((p, k) -> {
                        if (reported.test(p)) {
                            out.add(new LspManager.WatchedFile(p, k));
                        }
                    });
                    if (!out.isEmpty()) {
                        sink.accept(out);
                    }
                }
            }
        } catch (InterruptedException | ClosedWatchServiceException e) {
            // closed
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "root watcher stopped for " + root, e);
        }
    }

    /** Whether this batch has already answered an OVERFLOW (one is signalled on every key at once). */
    private boolean overflowSeen;

    /** Reads the events of {@code key} into {@code batch}. On the watcher's thread; package-private for tests. */
    void drain(WatchKey key, Map<Path, LspManager.WatchedKind> batch) {
        Path dir;
        synchronized (dirs) {
            dir = dirs.get(key);
        }
        for (WatchEvent<?> ev : key.pollEvents()) {
            if (ev.kind() == StandardWatchEventKinds.OVERFLOW) {
                if (!overflowSeen) {
                    overflowSeen = true;
                    overflowed(batch);
                }
                continue;
            }
            if (dir == null || !(ev.context() instanceof Path child)) {
                continue;
            }
            Path path = dir.resolve(child);
            LspManager.WatchedKind kind = ev.kind() == StandardWatchEventKinds.ENTRY_CREATE
                    ? LspManager.WatchedKind.CREATED
                    : ev.kind() == StandardWatchEventKinds.ENTRY_DELETE
                            ? LspManager.WatchedKind.DELETED
                            : LspManager.WatchedKind.CHANGED;
            if (kind == LspManager.WatchedKind.CREATED
                    && !shallow
                    && Files.isDirectory(path)
                    && !skipped(path)
                    && !(skipOutputs && buildOutput(path))) {
                try {
                    registerTree(path); // a new package folder: watch it (and say what is already in it)
                    try (var children = Files.list(path)) {
                        children.forEach(c -> batch.merge(c, LspManager.WatchedKind.CREATED, LspManager::mergeWatched));
                    }
                } catch (IOException | RuntimeException e) {
                    // vanished already
                }
            }
            LspManager.WatchedKind merged = LspManager.mergeWatched(batch.get(path), kind);
            if (merged == null) {
                batch.remove(path);
            } else {
                batch.put(path, merged);
            }
        }
        if (!key.reset()) {
            synchronized (dirs) {
                dirs.remove(key);
            }
        }
    }

    /**
     * Events were lost: what changed cannot be named. Reports the root's files as changed (a build file among them
     * makes the server look again) and watches the folders made meanwhile. Dropped silently, a module added during
     * the burst stayed unknown to the server until a restart (LSP/DAP review 2026-12-06, L11).
     */
    private void overflowed(Map<Path, LspManager.WatchedKind> batch) {
        LOG.info(() -> "Events were lost watching " + root + ": reporting its files as changed and looking again");
        try (var children = Files.list(root)) {
            children.filter(Files::isRegularFile)
                    .forEach(c -> batch.merge(c, LspManager.WatchedKind.CHANGED, LspManager::mergeWatched));
        } catch (IOException | RuntimeException e) {
            // unreadable now: nothing to report
        }
        if (!shallow) {
            registerTree(root); // a folder already watched keeps its key; one made during the burst is added
        }
    }

    @Override
    public void close() {
        closed = true;
        try {
            ws.close();
        } catch (IOException e) {
            // closing anyway
        }
    }
}
