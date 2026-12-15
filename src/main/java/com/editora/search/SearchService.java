package com.editora.search;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.process.ProcessRunner;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Runs a multi-file search off the JavaFX thread (the {@code GitService} idiom: a single daemon
 * executor + a generation guard so a superseded search is dropped). Walks a scope root (skipping
 * dot-dirs, oversized and binary files) and searches each file; <b>open buffers</b> are searched from
 * their in-memory text (passed in) so unsaved edits are respected, and open files outside the root are
 * included too. Results are capped and posted back via {@link Platform#runLater}.
 */
public final class SearchService {

    /** The result set, with caps so a huge tree can't freeze the UI. */
    public record Outcome(List<FileResult> files, int totalMatches, int fileCount, boolean truncated) {}

    private record DiskSearch(List<FileResult> files, boolean truncated) {}

    private static final int MAX_DEPTH = 25;
    private static final int MAX_FILES_SCANNED = 20_000;
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;
    private static final int MAX_MATCHES = 5_000;

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "search");
        t.setDaemon(true);
        return t;
    });
    /**
     * One consumer's line of searches: a newer search on a channel supersedes the older one on the
     * <em>same</em> channel and nothing else. The panel, the popup and the MCP bridge used to share one
     * counter, so whichever searched last silently dropped the others' — the popup stayed on "Searching…"
     * and an MCP call waited out its timeout for an answer that had been discarded.
     */
    public static final class Channel {
        private final AtomicLong gen = new AtomicLong();
        private final AtomicReference<@Nullable Pending> inFlight = new AtomicReference<>();
        private volatile @Nullable Future<?> current;

        private Channel() {}
    }

    /** The channel of the plain {@code search(...)} overloads (the Find-in-Files tool window). */
    private final Channel main = new Channel();

    private final List<Channel> channels = new CopyOnWriteArrayList<>(List.of(main));

    /** Every search still owed an answer, so {@link #shutdown} can tell each one it will not get a result. */
    private final Set<Pending> owed = ConcurrentHashMap.newKeySet();

    private volatile boolean closed;

    /** ripgrep timeout — generous so a big tree finishes, but bounded so a hung process can't pin the thread. */
    private static final Duration RG_TIMEOUT = Duration.ofSeconds(60);

    /** When true, on-disk search uses ripgrep (set from {@code MainController.applyRipgrepSupport}). */
    private volatile boolean useRipgrep = false;

    private volatile List<String> rgCommand = List.of(Ripgrep.DEFAULT_COMMAND);

    /**
     * The user's "use ripgrep" preference itself, whatever this machine has: a remote folder is searched by
     * its host's own {@code rg} when the host has one ({@link RemoteFiles#hasRipgrep}).
     */
    private volatile boolean ripgrepWanted = false;

    /** Exclude {@code .gitignore}d paths from search (ripgrep's default; the walker honors it via
     *  {@link GitignoreFilter}). Off ⇒ rg gets {@code --no-ignore} and the walker skips the filter. */
    private volatile boolean respectGitignore = true;

    /**
     * Selects the on-disk search backend: ripgrep when {@code useRipgrep} (and the root is local), else the
     * built-in Java walker. {@code respectGitignore} excludes {@code .gitignore}d files/folders on both
     * backends. The open-buffer overlay + caps are applied identically either way.
     */
    public void setBackend(boolean useRipgrep, List<String> rgCommand, boolean respectGitignore) {
        setBackend(useRipgrep, rgCommand, respectGitignore, useRipgrep);
    }

    /** As above, with the preference for ripgrep as the user set it ({@link #ripgrepWanted}). */
    public void setBackend(boolean useRipgrep, List<String> rgCommand, boolean respectGitignore, boolean wanted) {
        this.ripgrepWanted = wanted;
        this.useRipgrep = useRipgrep;
        this.respectGitignore = respectGitignore;
        this.rgCommand =
                (rgCommand == null || rgCommand.isEmpty()) ? List.of(Ripgrep.DEFAULT_COMMAND) : List.copyOf(rgCommand);
    }

    /**
     * Searches {@code scopeRoot} (may be null) plus all {@code openContents} (path → in-memory text)
     * and posts the {@link Outcome} on the FX thread, unless a newer search has since started.
     */
    public void search(SearchQuery query, Path scopeRoot, Map<Path, String> openContents, Consumer<Outcome> onResult) {
        search(query, scopeRoot, openContents, List.of(), List.of(), onResult);
    }

    /** As above, plus include/exclude globs (Find-in-Files panel) applied to both backends + open buffers. */
    public void search(
            SearchQuery query,
            Path scopeRoot,
            Map<Path, String> openContents,
            List<String> include,
            List<String> exclude,
            Consumer<Outcome> onResult) {
        search(query, scopeRoot, openContents, include, exclude, onResult, null);
    }

    /**
     * As above, plus {@code onSuperseded}: run instead of {@code onResult} — exactly one of the two, once —
     * when a newer search or {@link #shutdown} drops this one. A caller that opened something for the
     * duration of the search (a progress indicator) releases it there; the generation guard discards a
     * superseded result without ever calling {@code onResult}, so there is no other place to do it.
     */
    public void search(
            SearchQuery query,
            @Nullable Path scopeRoot,
            Map<Path, String> openContents,
            List<String> include,
            List<String> exclude,
            Consumer<Outcome> onResult,
            @Nullable Runnable onSuperseded) {
        search(main, query, scopeRoot, openContents, include, exclude, onResult, onSuperseded);
    }

    /**
     * Drops the search on {@code channel}, if one runs: it stops at its next check, nothing more of it arrives, and its
     * owner hears {@code onSuperseded}. For a consumer whose user moved on with no newer search to send (the ADE's
     * Jump To… closed, or its query cut below three characters).
     */
    public void cancel(Channel channel) {
        channel.gen.incrementAndGet();
        Future<?> active = channel.current;
        channel.current = null;
        if (active != null) {
            active.cancel(true);
        }
        drop(channel.inFlight.getAndSet(null));
    }

    /** A new, independent line of searches for one more consumer (see {@link Channel}). */
    public Channel newChannel() {
        Channel channel = new Channel();
        channels.add(channel);
        return channel;
    }

    /**
     * A search nothing supersedes and that supersedes nothing — for a caller that blocks on the answer (the
     * MCP {@code findInFiles} tool). Exactly one of {@code onResult} / {@code onAbandoned} runs, the latter
     * only when the service shuts down or the search itself fails.
     */
    public void searchDetached(
            SearchQuery query,
            @Nullable Path scopeRoot,
            Map<Path, String> openContents,
            Consumer<Outcome> onResult,
            Runnable onAbandoned) {
        search(new Channel(), query, scopeRoot, openContents, List.of(), List.of(), onResult, onAbandoned);
    }

    /** As the seven-argument {@code search}, on {@code channel} instead of the tool window's. */
    public void search(
            Channel channel,
            SearchQuery query,
            @Nullable Path scopeRoot,
            Map<Path, String> openContents,
            List<String> include,
            List<String> exclude,
            Consumer<Outcome> onResult,
            @Nullable Runnable onSuperseded) {
        long g = channel.gen.incrementAndGet();
        // A list, never a Path-keyed map: an immutable map's probe calls key.equals on whatever shares the
        // slot, and a remote (SFTP) path's equals throws ProviderMismatchException against a local one — so
        // with a remote tab among the open buffers the search threw before it was even submitted.
        List<Map.Entry<Path, String>> open = new ArrayList<>();
        if (openContents != null) {
            openContents.forEach((path, text) -> open.add(new AbstractMap.SimpleImmutableEntry<>(path, text)));
        }
        List<String> inc = include == null ? List.of() : List.copyOf(include);
        List<String> exc = exclude == null ? List.of() : List.copyOf(exclude);
        Future<?> previous = channel.current;
        if (previous != null) {
            previous.cancel(true);
        }
        Pending pending = new Pending(onSuperseded);
        owed.add(pending);
        drop(channel.inFlight.getAndSet(pending));
        try {
            channel.current = exec.submit(() -> {
                Outcome outcome;
                try {
                    outcome = run(query, scopeRoot, open, inc, exc, () -> cancelled(channel, g));
                } catch (RuntimeException failed) {
                    drop(pending); // never leave the caller waiting for a result that cannot come
                    return;
                }
                if (g == channel.gen.get() && !closed) {
                    Platform.runLater(() -> {
                        if (g == channel.gen.get() && !closed && pending.settle()) {
                            channel.inFlight.compareAndSet(pending, null);
                            owed.remove(pending);
                            onResult.accept(outcome);
                        }
                    });
                }
            });
        } catch (RejectedExecutionException shutDown) {
            drop(pending);
        }
    }

    /** The search whose result has not been delivered yet; settled exactly once, by delivery or by a drop. */
    private static final class Pending {
        private final @Nullable Runnable onSuperseded;
        private final AtomicBoolean settled = new AtomicBoolean();

        Pending(@Nullable Runnable onSuperseded) {
            this.onSuperseded = onSuperseded;
        }

        boolean settle() {
            return settled.compareAndSet(false, true);
        }
    }

    /** Tells a dropped search's owner, on the FX thread like every other callback of this service. */
    private void drop(@Nullable Pending pending) {
        if (pending == null || !pending.settle()) {
            return;
        }
        owed.remove(pending);
        if (pending.onSuperseded == null) {
            return;
        }
        if (Platform.isFxApplicationThread()) {
            pending.onSuperseded.run();
        } else {
            Platform.runLater(pending.onSuperseded);
        }
    }

    private Outcome run(
            SearchQuery query,
            @Nullable Path scopeRoot,
            List<Map.Entry<Path, String>> open,
            List<String> include,
            List<String> exclude,
            BooleanSupplier cancelled) {
        if (query == null || query.text() == null || query.text().isEmpty()) {
            return new Outcome(List.of(), 0, 0, false);
        }
        Path root = scopeRoot != null && Files.isDirectory(scopeRoot) ? scopeRoot : null; // null: no folder to walk
        Set<Path> openKeys = keysOn(open, scopeRoot);
        // On-disk results: ripgrep when enabled + local root, else the Java walker. rg falls back to the
        // walker on a pattern/IO error (exit 2) or if it failed to launch (null), so nothing regresses.
        List<FileResult> disk = null;
        boolean[] sourceTruncated = {false};
        if (root != null && Vfs.isLocal(root) && useRipgrep) {
            disk = ripgrepDisk(rgCommand, query, root, include, exclude, openKeys, cancelled, sourceTruncated);
        } else if (root != null && Vfs.isRemote(root) && ripgrepWanted && RemoteFiles.hasRipgrep(root)) {
            // On the host: one rg there instead of reading every file of the tree over SFTP.
            List<String> remoteRg = RemoteFiles.ripgrepCommand(root);
            disk = ripgrepDisk(remoteRg, query, root, include, exclude, openKeys, cancelled, sourceTruncated);
        }
        if (disk == null) {
            DiskSearch walked = root != null
                    ? walkDisk(query, root, include, exclude, openKeys, cancelled)
                    : new DiskSearch(new ArrayList<>(), false);
            disk = walked.files();
            sourceTruncated[0] |= walked.truncated();
        }
        return overlay(disk, query, open, scopeRoot, include, exclude, cancelled, sourceTruncated[0]);
    }

    /** On-disk search via ripgrep, paths resolved to absolute. Returns null to signal "fall back to the walker". */
    private @Nullable List<FileResult> ripgrepDisk(
            List<String> rgCommand,
            SearchQuery query,
            Path root,
            List<String> include,
            List<String> exclude,
            Set<Path> openKeys,
            BooleanSupplier cancelled,
            boolean[] truncated) {
        List<String> cmd = new ArrayList<>(rgCommand);
        cmd.addAll(RipgrepArgs.build(query, include, exclude, respectGitignore, MAX_FILE_BYTES)); // off ⇒ --no-ignore
        cmd.add(".");
        // Parsed as it arrives, so rg is stopped at the line that fills the match budget instead of searching
        // the rest of the tree for output nobody reads.
        RipgrepOutput.Collector collector = new RipgrepOutput.Collector(
                MAX_MATCHES + 1,
                // By its text: the parser's path is a local one, and a remote root cannot resolve another
                // filesystem's Path (it throws, and every match would be lost).
                path -> !openKeys.contains(
                        root.resolve(path.toString()).toAbsolutePath().normalize()));
        ProcessRunner.Result r;
        try {
            r = ProcessRunner.runLines(root, RG_TIMEOUT, cmd, collector::accept);
        } catch (RuntimeException e) {
            return null;
        }
        // rg: 0 = matches, 1 = no matches (both valid), 2 = an error, -1 = failed to launch. Exit 2 covers two
        // different things: a rejected pattern (nothing on stdout → fall back to the walker) and a "soft"
        // error such as one unreadable directory, where rg still searched everything else and closed its
        // output with the summary event. That result is kept and flagged partial; discarding it re-ran every
        // search in the walker for the sake of one locked folder.
        // A run stopped here on purpose (budget full, or output past the capture limit) was killed, so its
        // exit status says nothing; what it had produced until then is the result, as it always was.
        boolean stoppedEarly = collector.full() || r.outTruncated();
        boolean partial = r.exit() == 2 && collector.sawSummary();
        if (!stoppedEarly && r.exit() != 0 && r.exit() != 1 && !partial) {
            return null;
        }
        // A full budget means rg was stopped with more to report: there is more than Find in Files lists (E2).
        truncated[0] = r.outTruncated() || partial || collector.full();
        List<FileResult> out = new ArrayList<>();
        for (FileResult fr : collector.results()) {
            out.add(new FileResult(root.resolve(fr.file().toString()).normalize(), fr.matches()));
        }
        if (!sameInBothEngines(query)) {
            truncated[0] |= rematch(out, query, SearchService::readText, MAX_MATCHES + 1, cancelled);
        }
        return out;
    }

    /**
     * Whether ripgrep and the Java matcher are certain to report the same spans: only a case-sensitive
     * literal without whole-word. A regex is read by two dialects ({@code [[:digit:]]} is a POSIX class to
     * ripgrep and the character set {@code :digt} to {@code java.util.regex}; {@code \<} {@code \>} are word
     * anchors to one and literal brackets to the other), {@code -w} is not {@code \b…\b}, and the two fold
     * case differently.
     */
    static boolean sameInBothEngines(SearchQuery query) {
        return !query.regex() && !query.wholeWord() && query.caseSensitive();
    }

    /**
     * Turns ripgrep's hits into a file pre-filter: each listed file's matches are recomputed with the Java
     * matcher — the engine Replace All and open buffers use — and a file where it finds nothing is dropped.
     * One engine then decides both what the panel lists and what Replace All rewrites; before, Replace All
     * re-matched the listed files with {@code java.util.regex} and rewrote spans ripgrep never previewed.
     * A file the reader cannot return (null: not UTF-8, vanished) keeps ripgrep's matches — Replace All cannot
     * read it either, so it reports the file as failed instead of rewriting it.
     *
     * @return true when the {@code limit} cut the list short
     */
    static boolean rematch(
            List<FileResult> files,
            SearchQuery query,
            Function<Path, ? extends @Nullable String> reader,
            int limit,
            BooleanSupplier cancelled) {
        List<FileResult> rematched = new ArrayList<>();
        int total = 0;
        boolean truncated = false;
        for (FileResult fr : files) {
            if (cancelled.getAsBoolean()) {
                break;
            }
            if (total >= limit) {
                truncated = true;
                break;
            }
            String content = reader.apply(fr.file());
            List<LineMatch> ms = content == null
                    ? fr.matches()
                    : MultiFileSearch.matchesInText(content, query, limit - total, MultiFileSearch.UNICODE_CLASSES);
            if (!ms.isEmpty()) {
                rematched.add(new FileResult(fr.file(), ms));
                total += ms.size();
            }
        }
        files.clear();
        files.addAll(rematched);
        return truncated;
    }

    /** On-disk search via the built-in walker (dot-dir/oversize/binary skipping + include/exclude globs). */
    private DiskSearch walkDisk(
            SearchQuery query,
            Path root,
            List<String> include,
            List<String> exclude,
            Set<Path> openKeys,
            BooleanSupplier cancelled) {
        Set<Path> candidates = new LinkedHashSet<>();
        GitignoreFilter gitignore = walkerFilter(root, respectGitignore, include);
        boolean truncated = collect(root, candidates, gitignore, exclude, openKeys, cancelled);
        boolean filtering = !include.isEmpty() || !exclude.isEmpty();
        List<FileResult> out = new ArrayList<>();
        int total = 0;
        for (Path file : candidates) {
            if (cancelled.getAsBoolean()) {
                break;
            }
            if (total > MAX_MATCHES) {
                truncated = true;
                break;
            }
            if (openKeys.contains(file.toAbsolutePath().normalize())) {
                continue;
            }
            // acceptFile, not accept: collect() already pruned every excluded directory above this file.
            if (filtering && !Globs.acceptFile(relativize(root, file), include, exclude)) {
                continue;
            }
            String content = readText(file);
            if (content == null || content.indexOf('\0') >= 0) {
                continue; // unreadable or binary
            }
            List<LineMatch> ms = MultiFileSearch.matchesInText(
                    content, query, MAX_MATCHES + 1 - total, MultiFileSearch.UNICODE_CLASSES);
            if (!ms.isEmpty()) {
                out.add(new FileResult(file, ms));
                total += ms.size();
            }
        }
        return new DiskSearch(out, truncated);
    }

    /** Root-relative, '/'-separated path for glob matching; falls back to the file name if not under root. */
    private static String relativize(@Nullable Path root, Path file) {
        Path abs = file.toAbsolutePath().normalize();
        if (root != null) {
            try {
                return root.toAbsolutePath()
                        .normalize()
                        .relativize(abs)
                        .toString()
                        .replace('\\', '/');
            } catch (IllegalArgumentException ignored) {
                // different root — fall through
            }
        }
        return abs.getFileName().toString();
    }

    /** The open buffers' paths that are on {@code root}'s filesystem (all local ones when there is no root). */
    private static Set<Path> keysOn(List<Map.Entry<Path, String>> open, @Nullable Path root) {
        Set<Path> keys = new HashSet<>();
        for (Map.Entry<Path, String> e : open) {
            Path key = e.getKey();
            if (key != null && (root == null ? Vfs.isLocal(key) : key.getFileSystem() == root.getFileSystem())) {
                keys.add(e.getKey().toAbsolutePath().normalize());
            }
        }
        return keys;
    }

    /**
     * Overlay open buffers on the on-disk results (their in-memory text wins for any open path, and open
     * files outside the root are included), then sort by path and apply the match cap.
     */
    private Outcome overlay(
            List<FileResult> disk,
            SearchQuery query,
            List<Map.Entry<Path, String>> open,
            @Nullable Path root,
            List<String> include,
            List<String> exclude,
            BooleanSupplier cancelled,
            boolean sourceTruncated) {
        Set<Path> openKeys = keysOn(open, root);
        boolean filtering = !include.isEmpty() || !exclude.isEmpty();
        List<FileResult> all = new ArrayList<>();
        int collected = 0;
        for (FileResult fr : disk) {
            if (cancelled.getAsBoolean()) {
                return new Outcome(List.of(), 0, 0, false);
            }
            if (!openKeys.contains(fr.file().toAbsolutePath().normalize())) {
                all.add(fr); // a disk hit not shadowed by an open buffer (already glob-filtered)
                collected += fr.matches().size();
            }
        }
        for (Map.Entry<Path, String> e : open) {
            if (cancelled.getAsBoolean() || collected > MAX_MATCHES) {
                break;
            }
            if (filtering && !Globs.accept(relativize(root, e.getKey()), include, exclude)) {
                continue; // open buffer excluded by the include/exclude globs
            }
            String content = e.getValue();
            if (content == null || content.indexOf('\0') >= 0) {
                continue;
            }
            List<LineMatch> ms = MultiFileSearch.matchesInText(
                    content, query, MAX_MATCHES + 1 - collected, MultiFileSearch.UNICODE_CLASSES);
            if (!ms.isEmpty()) {
                all.add(new FileResult(e.getKey(), ms));
                collected += ms.size();
            }
        }
        all.sort((a, b) -> a.file().toString().compareToIgnoreCase(b.file().toString()));
        return cap(all, MAX_MATCHES, sourceTruncated);
    }

    /**
     * The first {@code max} matches of {@code sorted}, and whether any were left out. A match left out in a
     * later file counts as much as one cut from the current file: stopping when the budget filled exactly at a
     * file boundary used to drop the rest without saying so. Pure.
     */
    static Outcome cap(List<FileResult> sorted, int max, boolean sourceTruncated) {
        List<FileResult> results = new ArrayList<>();
        int total = 0;
        boolean truncated = sourceTruncated;
        for (int i = 0; i < sorted.size(); i++) {
            List<LineMatch> ms = sorted.get(i).matches();
            if (total >= max) {
                if (!ms.isEmpty()) {
                    truncated = true; // a whole file of matches beyond the budget
                    break;
                }
                continue;
            }
            if (total + ms.size() > max) {
                ms = ms.subList(0, Math.max(0, max - total));
                truncated = true;
            }
            if (!ms.isEmpty()) {
                results.add(new FileResult(sorted.get(i).file(), ms));
                total += ms.size();
            }
        }
        return new Outcome(results, total, results.size(), truncated);
    }

    /**
     * The built-in walker's ignore rules: the project's {@code .gitignore} files plus the built-in
     * {@code node_modules} rule while {@code respect} is on, minus that rule when an include glob names
     * {@code node_modules} (the user asked to look inside it). Matches {@link RipgrepArgs}.
     */
    static GitignoreFilter walkerFilter(Path root, boolean respect, List<String> include) {
        if (!respect) {
            return GitignoreFilter.NONE;
        }
        GitignoreFilter loaded = GitignoreFilter.load(root);
        return DependencyDirs.namedBy(include) ? loaded.withoutDependencyPruning() : loaded;
    }

    /**
     * Collects the on-disk candidates through the shared pruned walk; true when the tree was not fully covered
     * (the file cap, or a folder that could not be read). A file over {@link #MAX_FILE_BYTES} is skipped without
     * counting as a cut: ripgrep's {@code --max-filesize} skips it the same way, and a built {@code dist/*.min.js}
     * made every walker search in a JavaScript project end "(truncated)" with nothing left out.
     */
    static boolean collect(
            Path root,
            Set<Path> out,
            GitignoreFilter gitignore,
            List<String> exclude,
            Set<Path> openKeys,
            BooleanSupplier cancelled) {
        ProjectWalk.Outcome walked = ProjectWalk.walk(
                root,
                new ProjectWalk.Options(MAX_DEPTH, MAX_FILES_SCANNED, gitignore, cancelled),
                new ProjectWalk.Visitor() {
                    @Override
                    public boolean enter(Path dir, String rel) {
                        // An exclude of `target` or `node_modules` names the directory, as `rg -g '!target'`
                        // does: skip it whole instead of testing (and failing to match) each file below it.
                        return !Globs.excludesDirectory(rel, exclude);
                    }

                    @Override
                    public ProjectWalk.Verdict file(Path file, String rel, BasicFileAttributes attrs) {
                        if (!attrs.isRegularFile()
                                || openKeys.contains(file.toAbsolutePath().normalize())) {
                            return ProjectWalk.Verdict.SKIP; // in-memory content uses no disk budget
                        }
                        if (attrs.size() > MAX_FILE_BYTES) {
                            return ProjectWalk.Verdict.SKIP;
                        }
                        out.add(file);
                        return ProjectWalk.Verdict.ACCEPT;
                    }
                });
        return walked.truncated() || walked.unreadable() > 0;
    }

    private boolean cancelled(Channel channel, long generation) {
        return closed || Thread.currentThread().isInterrupted() || generation != channel.gen.get();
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

    /** Stops the background search thread (called when the owning window closes). */
    public void shutdown() {
        closed = true;
        for (Channel channel : channels) {
            channel.gen.incrementAndGet();
            Future<?> active = channel.current;
            channel.current = null;
            if (active != null) {
                active.cancel(true);
            }
            channel.inFlight.set(null);
        }
        for (Pending pending : List.copyOf(owed)) {
            drop(pending);
        }
        exec.shutdownNow();
    }
}
