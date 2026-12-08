package com.editora.todo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.search.GitignoreFilter;
import com.editora.search.ProjectWalk;
import org.jspecify.annotations.Nullable;

/**
 * Scans for TODO/highlight pattern matches off the JavaFX thread (the {@code SearchService} idiom: a
 * single daemon executor + a generation guard so a superseded scan is dropped). Walks a scope root
 * (skipping dot-dirs, {@code .gitignore}d paths when enabled, oversized and binary files) and scans
 * each file; <b>open buffers</b> are scanned
 * from their in-memory text (passed in) so unsaved edits count, and open files outside the root are
 * included too. Results are capped and posted back via {@link Platform#runLater}.
 *
 * <p>A project scan can be remembered ({@link #scanProject}) so that a later {@link #rescan} reads only the files
 * of the folders that changed and merges them into it (MAP-2): the Project Map asks again after every save, and a
 * whole walk of up to {@link #MAX_FILES_SCANNED} files for each one was a steady stream of disk reads.
 */
public final class TodoService {

    /** All matches in one file, in document order. */
    public record FileTodos(Path file, List<TodoMatch> matches) {}

    /** The result set, with caps so a huge tree can't freeze the UI. */
    public record Outcome(List<FileTodos> files, int totalMatches, int fileCount, boolean truncated) {}

    private static final int MAX_DEPTH = 25;
    private static final int MAX_FILES_SCANNED = 20_000;
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;
    private static final int MAX_MATCHES = 5_000;

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "todo-scan");
        t.setDaemon(true);
        return t;
    });
    private final AtomicLong gen = new AtomicLong();
    /** When true, the tree walk excludes {@code .gitignore}d files/folders (target/, node_modules/, …),
     *  mirroring Find in Files. Driven by {@code Settings.searchRespectGitignore}. */
    private volatile boolean respectGitignore = true;

    /** Sets whether the tree walk honors {@code .gitignore} (the shared "exclude .gitignore" setting). */
    public void setRespectGitignore(boolean respect) {
        this.respectGitignore = respect;
    }

    /**
     * Scans {@code scopeRoot} (may be null) plus all {@code openContents} (path → in-memory text) with
     * the compiled {@code patterns} and posts the {@link Outcome} on the FX thread, unless a newer scan
     * has since started.
     */
    public void scan(
            List<TodoPatterns.Compiled> patterns,
            @Nullable Path scopeRoot,
            Map<Path, String> openContents,
            Consumer<Outcome> onResult) {
        long g = gen.incrementAndGet();
        Map<Path, String> open = openContents == null ? Map.of() : Map.copyOf(openContents);
        exec.submit(() -> {
            Outcome outcome = run(patterns, scopeRoot, open, () -> g != gen.get());
            if (g == gen.get()) {
                Platform.runLater(() -> onResult.accept(outcome));
            }
        });
    }

    /**
     * {@link #scan}, remembered as the baseline a later {@link #rescan} of the same {@code root}, patterns and
     * {@code .gitignore} setting merges into.
     */
    public void scanProject(
            List<TodoPatterns.Compiled> patterns,
            Path root,
            Map<Path, String> openContents,
            Consumer<Outcome> onResult) {
        long g = gen.incrementAndGet();
        Map<Path, String> open = openContents == null ? Map.of() : Map.copyOf(openContents);
        exec.submit(() -> {
            Outcome outcome = runAndRemember(patterns, root, open, () -> g != gen.get());
            if (outcome != null && g == gen.get()) {
                Platform.runLater(() -> onResult.accept(outcome));
            }
        });
    }

    /**
     * The project's TODOs after files in {@code directories} changed: the remembered scan of {@code root} with only
     * those folders read again — their own files, and every folder below them that the remembered scan did not
     * know (one that came since) — and the files of theirs that are gone dropped. A whole scan when nothing of
     * {@code root} with these patterns and this {@code .gitignore} setting is remembered. It starts no new
     * generation, so a whole scan asked before it is not dropped for it: it runs first on the one worker and
     * becomes the baseline this merges into; one asked after it drops this one's answer.
     */
    public void rescan(
            List<TodoPatterns.Compiled> patterns,
            Path root,
            Set<Path> directories,
            Map<Path, String> openContents,
            Consumer<Outcome> onResult) {
        long g = gen.get();
        Map<Path, String> open = openContents == null ? Map.of() : Map.copyOf(openContents);
        Set<Path> dirs = Set.copyOf(directories);
        exec.submit(() -> {
            Outcome outcome = rescanNow(patterns, root, dirs, open, () -> g != gen.get());
            if (outcome != null && g == gen.get()) {
                Platform.runLater(() -> onResult.accept(outcome));
            }
        });
    }

    /** A remembered project scan: what {@link #rescan} merges into. Read and written on the worker only. */
    private record Baseline(Path root, List<String> patternsKey, boolean gitignore, Outcome outcome, Set<Path> dirs) {}

    private @Nullable Baseline baseline;

    /** The patterns as values: {@link java.util.regex.Pattern} has no {@code equals}. */
    private static List<String> keyOf(List<TodoPatterns.Compiled> patterns) {
        List<String> key = new ArrayList<>(patterns.size());
        for (TodoPatterns.Compiled c : patterns) {
            key.add(c.name()
                    + '\0'
                    + c.color()
                    + '\0'
                    + c.pattern().flags()
                    + '\0'
                    + c.pattern().pattern());
        }
        return key;
    }

    /** A whole scan of {@code root}, remembered as the baseline when it ran to its end; null when superseded. */
    @Nullable
    Outcome runAndRemember(
            List<TodoPatterns.Compiled> patterns, Path scopeRoot, Map<Path, String> open, BooleanSupplier superseded) {
        Path root = scopeRoot.toAbsolutePath().normalize();
        Set<Path> dirs = new HashSet<>();
        boolean gitignore = respectGitignore;
        Outcome outcome = runWalk(patterns, root, open, superseded, dirs, gitignore);
        if (outcome != null && patterns != null && !patterns.isEmpty()) {
            baseline = new Baseline(root, keyOf(patterns), gitignore, outcome, dirs);
        }
        return outcome;
    }

    /** {@link #rescan} on the worker: the merge, or a whole scan when there is nothing to merge into. */
    @Nullable
    Outcome rescanNow(
            List<TodoPatterns.Compiled> patterns,
            Path scopeRoot,
            Set<Path> directories,
            Map<Path, String> open,
            BooleanSupplier superseded) {
        Path root = scopeRoot.toAbsolutePath().normalize();
        Baseline base = baseline;
        boolean gitignore = respectGitignore;
        if (patterns == null || patterns.isEmpty()) {
            return new Outcome(List.of(), 0, 0, false);
        }
        if (base == null
                || !base.root().equals(root)
                || base.gitignore() != gitignore
                || !base.patternsKey().equals(keyOf(patterns))) {
            return runAndRemember(patterns, root, open, superseded);
        }
        Set<Path> changed = new HashSet<>();
        for (Path dir : directories) {
            Path d = dir.toAbsolutePath().normalize();
            if (d.startsWith(root)) {
                changed.add(d); // a folder outside the project has none of its TODOs
            }
        }
        if (changed.isEmpty()) {
            return base.outcome();
        }
        // The folders to walk through to reach the changed ones, the changed ones, and the new ones below them.
        Set<Path> passage = new HashSet<>();
        for (Path dir : changed) {
            for (Path up = dir.getParent(); up != null && up.startsWith(root); up = up.getParent()) {
                passage.add(up);
            }
        }
        Set<Path> known = new HashSet<>(base.dirs());
        Set<Path> fresh = new HashSet<>();
        Set<Path> files = new LinkedHashSet<>();
        GitignoreFilter filter = gitignore ? GitignoreFilter.load(root) : GitignoreFilter.NONE;
        ProjectWalk.Options options = new ProjectWalk.Options(MAX_DEPTH, MAX_FILES_SCANNED, filter, superseded);
        ProjectWalk.walk(root, options, new ProjectWalk.Visitor() {
            @Override
            public boolean enter(Path dir, String rel) {
                if (changed.contains(dir) || passage.contains(dir)) {
                    known.add(dir);
                    return true;
                }
                Path parent = dir.getParent();
                if (parent != null && (changed.contains(parent) || fresh.contains(parent)) && !known.contains(dir)) {
                    fresh.add(dir); // came since the remembered scan: read all of it
                    known.add(dir);
                    return true;
                }
                return false;
            }

            @Override
            public ProjectWalk.Verdict file(Path file, String rel, BasicFileAttributes attrs) {
                Path parent = file.getParent();
                boolean wanted = parent != null
                        && (changed.contains(parent) || fresh.contains(parent))
                        && attrs.isRegularFile()
                        && attrs.size() <= MAX_FILE_BYTES;
                if (!wanted) {
                    return ProjectWalk.Verdict.SKIP;
                }
                files.add(file);
                return ProjectWalk.Verdict.ACCEPT;
            }
        });
        if (superseded.getAsBoolean()) {
            return null;
        }
        // The remembered files, less those of the folders read again and those gone from under them.
        Map<Path, FileTodos> merged = new LinkedHashMap<>();
        for (FileTodos entry : base.outcome().files()) {
            Path file = entry.file();
            Path parent = file.getParent();
            if (parent != null && (changed.contains(parent) || fresh.contains(parent))) {
                continue;
            }
            if (underAny(file, changed) && !open.containsKey(file) && !Files.isRegularFile(file)) {
                continue; // deleted, or its folder was
            }
            merged.put(file, entry);
        }
        known.removeIf(dir -> underAny(dir, changed) && !Files.isDirectory(dir));
        for (Path file : open.keySet()) { // an open buffer counts as the whole scan counts it, even unsaved
            Path parent = file.getParent();
            if (parent != null && (changed.contains(parent) || fresh.contains(parent)) && !files.contains(file)) {
                files.add(file);
            }
        }
        for (Path file : files) {
            if (superseded.getAsBoolean()) {
                return null;
            }
            String content = open.get(file);
            if (content == null) {
                content = readText(file);
            }
            if (content == null || content.indexOf('\0') >= 0) {
                continue;
            }
            List<TodoMatch> ms = TodoScanner.scan(content, patterns);
            if (!ms.isEmpty()) {
                merged.put(file, new FileTodos(file, ms));
            }
        }
        List<FileTodos> results = new ArrayList<>(merged.values());
        results.sort((a, b) -> a.file().toString().compareToIgnoreCase(b.file().toString()));
        boolean truncated = base.outcome().truncated();
        int total = 0;
        List<FileTodos> capped = new ArrayList<>(results.size());
        for (FileTodos entry : results) {
            List<TodoMatch> ms = entry.matches();
            if (total + ms.size() > MAX_MATCHES) {
                ms = ms.subList(0, Math.max(0, MAX_MATCHES - total));
                truncated = true;
            }
            if (!ms.isEmpty()) {
                capped.add(ms == entry.matches() ? entry : new FileTodos(entry.file(), ms));
                total += ms.size();
            }
            if (total >= MAX_MATCHES && truncated) {
                break;
            }
        }
        Outcome outcome = new Outcome(capped, total, capped.size(), truncated);
        baseline = new Baseline(root, base.patternsKey(), gitignore, outcome, known);
        return outcome;
    }

    private static boolean underAny(Path path, Set<Path> dirs) {
        for (Path up = path.getParent(); up != null; up = up.getParent()) {
            if (dirs.contains(up)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code superseded} ends the scan early: a newer scan is queued behind this one on the single worker, and
     * walking and reading up to {@link #MAX_FILES_SCANNED} files for a result nobody will see only delays it.
     */
    Outcome run(
            List<TodoPatterns.Compiled> patterns,
            @Nullable Path scopeRoot,
            Map<Path, String> open,
            BooleanSupplier superseded) {
        Outcome outcome = runWalk(patterns, scopeRoot, open, superseded, new HashSet<>(), respectGitignore);
        return outcome == null ? new Outcome(List.of(), 0, 0, false) : outcome;
    }

    /** {@link #run}, adding the folders it walked to {@code dirs}; null when superseded. */
    private @Nullable Outcome runWalk(
            List<TodoPatterns.Compiled> patterns,
            @Nullable Path scopeRoot,
            Map<Path, String> open,
            BooleanSupplier superseded,
            Set<Path> dirs,
            boolean gitignoreOn) {
        if (superseded.getAsBoolean()) {
            return null;
        }
        if (patterns == null || patterns.isEmpty()) {
            return new Outcome(List.of(), 0, 0, false);
        }
        Set<Path> candidates = new LinkedHashSet<>();
        if (scopeRoot != null && Files.isDirectory(scopeRoot)) {
            GitignoreFilter gitignore = gitignoreOn ? GitignoreFilter.load(scopeRoot) : GitignoreFilter.NONE;
            collect(scopeRoot, candidates, gitignore, superseded, dirs);
        }
        candidates.addAll(open.keySet()); // open buffers, even outside the root

        List<FileTodos> results = new ArrayList<>();
        int total = 0;
        boolean truncated = false;
        for (Path file : candidates) {
            if (superseded.getAsBoolean()) {
                return null; // dropped by the caller's generation check
            }
            String content = open.get(file);
            if (content == null) {
                content = readText(file);
            }
            if (content == null || content.indexOf('\0') >= 0) {
                continue; // unreadable or binary
            }
            List<TodoMatch> ms = TodoScanner.scan(content, patterns);
            if (ms.isEmpty()) {
                continue;
            }
            if (total + ms.size() > MAX_MATCHES) {
                ms = ms.subList(0, Math.max(0, MAX_MATCHES - total));
                truncated = true;
            }
            if (!ms.isEmpty()) {
                results.add(new FileTodos(file, ms));
                total += ms.size();
            }
            if (truncated) {
                break;
            }
        }
        if (superseded.getAsBoolean()) {
            return null; // a walk cut short by a newer scan is no baseline
        }
        results.sort((a, b) -> a.file().toString().compareToIgnoreCase(b.file().toString()));
        return new Outcome(results, total, results.size(), truncated);
    }

    /**
     * Collects the scan candidates through the shared pruned walk (the same one Find in Files uses), and the
     * folders it entered into {@code dirs}.
     */
    private void collect(
            Path root, Set<Path> out, GitignoreFilter gitignore, BooleanSupplier superseded, Set<Path> dirs) {
        ProjectWalk.Options options = new ProjectWalk.Options(MAX_DEPTH, MAX_FILES_SCANNED, gitignore, superseded);
        ProjectWalk.walk(root, options, new ProjectWalk.Visitor() {
            @Override
            public boolean enter(Path dir, String rel) {
                dirs.add(dir);
                return true;
            }

            @Override
            public ProjectWalk.Verdict file(Path file, String rel, BasicFileAttributes attrs) {
                if (!attrs.isRegularFile() || attrs.size() > MAX_FILE_BYTES) {
                    return ProjectWalk.Verdict.SKIP;
                }
                out.add(file);
                return ProjectWalk.Verdict.ACCEPT;
            }
        });
    }

    private static @Nullable String readText(Path file) {
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                return null;
            }
            return Files.readString(file); // UTF-8; throws on invalid bytes → treated as binary
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Stops the background scan thread (called when the owning window closes). */
    public void shutdown() {
        exec.shutdownNow();
    }
}
