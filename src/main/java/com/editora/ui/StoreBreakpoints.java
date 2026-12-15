package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.config.Breakpoint;
import com.editora.config.BreakpointStore;
import com.editora.config.Project;
import com.editora.config.SharedConfig;
import com.editora.dap.DapModels;
import com.editora.editops.LineEndings;
import com.editora.io.PathContainment;
import com.editora.project.FolderBreakpoints;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * A folder's breakpoints in the app's one breakpoint store (docs/ade-debugger.md §2c), for the folder debugger of an
 * ADE chat. The bucket is the project's whose root holds the folder (decision 4: a worktree inside a project uses
 * that project's bucket; keys are absolute paths, so its files never mix with the main checkout's), else the
 * no-project bucket. Only the folder's own files are read and written.
 *
 * <p>A write goes through the store on the FX thread, then every IDE window is told ({@code
 * WindowManager.broadcastMarksChanged} with no origin), so a window with the file open shows it in its gutter and keeps
 * it on its next write. A change a window makes reaches {@link #watch} through the same broadcast.
 */
final class StoreBreakpoints implements FolderBreakpoints {

    private final Path root;
    private final SharedConfig shared;
    /** Tells every IDE window, and every folder's breakpoints, that a file's set changed (FX thread). */
    private final Consumer<MarkMerge.Change> broadcast;
    /** Adds a listener to the windows' broadcast; the handle removes it. */
    private final java.util.function.Function<Consumer<MarkMerge.Change>, Runnable> listen;

    private final List<Consumer<@Nullable Path>> watchers = new CopyOnWriteArrayList<>();
    private @Nullable Runnable unlisten;

    StoreBreakpoints(
            Path root,
            SharedConfig shared,
            Consumer<MarkMerge.Change> broadcast,
            java.util.function.Function<Consumer<MarkMerge.Change>, Runnable> listen) {
        this.root = root;
        this.shared = shared;
        this.broadcast = broadcast;
        this.listen = listen;
    }

    /** The store bucket of {@code folder}: the id of the project whose root is it or its longest parent, else "". */
    static String bucketKey(Path folder, List<Project> projects) {
        Project p = new AdeProjects.Matcher(projects).projectOf(folder.toString());
        return p == null ? "" : p.id();
    }

    /**
     * The bucket this folder writes to now: worked out at each use, not once, as the folder may become a project's (an
     * IDE window opened on it registers one) after its debugger was built, and its breakpoints are then that
     * project's, as that window reads them.
     */
    String bucketKey() {
        return bucketKey(root, shared.projects().list());
    }

    @Override
    public List<DapModels.FileBreakpoints> forAdapter() {
        Map<String, List<Breakpoint>> mine = onFx(() -> {
            Map<String, List<Breakpoint>> copy = new LinkedHashMap<>();
            bucket().forEach((key, list) -> {
                Path file = file(key);
                if (file != null && PathContainment.isWithin(root, file)) {
                    copy.put(key, List.copyOf(list));
                }
            });
            return copy;
        });
        return ClosedFileBreakpoints.of(
                mine, Set.of(), RemoteExec::runsFor, ClosedFileBreakpoints::readLinesOrNull, StoreBreakpoints::sent);
    }

    @Override
    public DapModels.FileBreakpoints of(Path file) {
        String key = DebugCoordinator.key(file);
        List<Breakpoint> stored = onFx(() -> List.copyOf(bucket().getOrDefault(key, List.of())));
        List<DapModels.FileBreakpoints> out = ClosedFileBreakpoints.of(
                Map.of(key, stored),
                Set.of(),
                RemoteExec::runsFor,
                ClosedFileBreakpoints::readLinesOrNull,
                StoreBreakpoints::sent);
        return out.isEmpty() ? new DapModels.FileBreakpoints(file, List.of()) : out.get(0);
    }

    /**
     * Which stored breakpoints a session is told: all but a triggered one, which waits for its trigger to be hit (the
     * IDE's Debug window tracks that; the ADE leaves them to it in v1).
     */
    private static boolean sent(Breakpoint bp) {
        return bp.triggeredBy().isEmpty();
    }

    @Override
    public List<Line> list(@Nullable Path file) {
        return onFx(() -> {
            List<Line> out = new ArrayList<>();
            bucket().forEach((key, bps) -> {
                Path f = file(key);
                if (f == null || !PathContainment.isWithin(root, f) || (file != null && !f.equals(file))) {
                    return;
                }
                for (Breakpoint bp : bps) {
                    out.add(new Line(f, bp.line() + 1, bp.enabled(), bp.condition()));
                }
            });
            out.sort(Comparator.comparing((Line l) -> l.file().toString()).thenComparingInt(Line::line));
            return out;
        });
    }

    @Override
    public @Nullable String set(Path file, int line) {
        Path f = file.toAbsolutePath().normalize();
        if (!PathContainment.isWithin(root, f)) {
            return "Refused: " + f + " is outside the session folder " + root + ".";
        }
        if (!Files.isRegularFile(f)) {
            return "No such file: " + f;
        }
        String text;
        try {
            text = LineEndings.toLf(Files.readString(f));
        } catch (IOException | UncheckedIOException e) {
            return "Could not read " + f.getFileName() + ".";
        }
        String[] lines = text.split("\n", -1);
        if (line < 1 || line > lines.length) {
            return "Line " + line + " is outside " + f.getFileName() + ".";
        }
        String lineText = lines[line - 1].strip();
        String key = DebugCoordinator.key(f);
        onFx(() -> {
            Map<String, List<Breakpoint>> map = bucket();
            List<Breakpoint> stored = map.getOrDefault(key, List.of());
            if (stored.stream().anyMatch(bp -> bp.line() == line - 1)) {
                return null;
            }
            List<Breakpoint> next = new ArrayList<>(stored);
            next.add(new Breakpoint(line - 1, "", "", true, lineText, "", false, List.of(), false));
            map.put(key, BreakpointStore.mergePreservingOrder(stored, next));
            stored(map, key);
            return null;
        });
        changed(f);
        return null;
    }

    @Override
    public boolean remove(Path file, int line) {
        Path f = file.toAbsolutePath().normalize();
        String key = DebugCoordinator.key(f);
        boolean removed = onFx(() -> {
            Map<String, List<Breakpoint>> map = bucket();
            List<Breakpoint> stored = map.get(key);
            if (stored == null || stored.stream().noneMatch(bp -> bp.line() == line - 1)) {
                return false;
            }
            List<Breakpoint> next = new ArrayList<>(stored);
            next.removeIf(bp -> bp.line() == line - 1);
            if (next.isEmpty()) {
                map.remove(key);
            } else {
                map.put(key, next);
            }
            stored(map, key);
            return true;
        });
        if (removed) {
            changed(f);
        }
        return removed;
    }

    @Override
    public synchronized Runnable watch(Consumer<@Nullable Path> changed) {
        watchers.add(changed);
        if (unlisten == null) {
            unlisten = listen.apply(this::changedElsewhere); // only while someone watches: a live session
        }
        return () -> unwatch(changed);
    }

    private synchronized void unwatch(Consumer<@Nullable Path> changed) {
        watchers.remove(changed);
        Runnable stop = unlisten;
        if (watchers.isEmpty() && stop != null) {
            unlisten = null;
            stop.run();
        }
    }

    /** Some window, or another folder's breakpoints, rewrote a file's set in some bucket (FX thread). */
    private void changedElsewhere(MarkMerge.Change change) {
        if (change.kind() != MarkMerge.Kind.BREAKPOINTS || change.bucket() != bucket()) {
            return;
        }
        String key = change.fileKey();
        if (key == null) {
            changed(null);
            return;
        }
        Path f = file(key);
        if (f != null && PathContainment.isWithin(root, f)) {
            changed(f);
        }
    }

    private void changed(@Nullable Path file) {
        for (Consumer<@Nullable Path> w : watchers) {
            w.accept(file);
        }
    }

    // --- parts ----------------------------------------------------------------------------------------

    /** The live bucket (FX thread). */
    private Map<String, List<Breakpoint>> bucket() {
        return shared.breakpointsBucket(bucketKey());
    }

    /** Saves the store and tells every window that {@code key}'s set changed (FX thread). */
    private void stored(Map<String, List<Breakpoint>> map, String key) {
        shared.saveBreakpoints();
        broadcast.accept(new MarkMerge.Change(MarkMerge.Kind.BREAKPOINTS, map, key));
    }

    private static @Nullable Path file(String key) {
        try {
            Path p = Vfs.parseStorable(key);
            return p == null ? null : p.toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static <T> T onFx(Supplier<T> task) {
        return WindowMcpBridge.mcpOnFx(task);
    }
}
