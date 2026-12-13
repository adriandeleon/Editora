package com.editora.project;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;

/**
 * The latest diagnostics the folder's headless language-server manager heard, per file: what a windowless
 * {@code get_diagnostics} answers (ADE M2). A window keeps its own (its Problems window); both hear the same shared
 * server. Thread-safe: the manager reports on the FX thread, tools read on their workers.
 *
 * <p>Files are keyed by their real path ({@link #key}), as the set's root is: a server that reports a file through a
 * symlinked folder and a tool that asks by the real path (or the other way round) meet on one entry.
 */
public final class ProjectDiagnostics {

    private final Map<Path, List<LspDiagnostic>> byFile = new ConcurrentHashMap<>();
    private final AtomicLong version = new AtomicLong();
    private final Map<Path, Long> fileVersions = new ConcurrentHashMap<>();
    private final List<Runnable> watchers = new CopyOnWriteArrayList<>();

    /**
     * Has {@code onChange} hear every report (and the clear when the manager closes), on the thread that made it. It
     * only notes the change: a reader asks {@link #of} or {@link #all} later. Running the returned handle stops it.
     */
    public Runnable watch(Runnable onChange) {
        watchers.add(onChange);
        return () -> watchers.remove(onChange);
    }

    /** How many {@link #watch} watchers there are (tests: a hidden pane leaves none). */
    public int watcherCount() {
        return watchers.size();
    }

    private void changed() {
        for (Runnable watcher : watchers) {
            watcher.run();
        }
    }

    /** Records {@code diagnostics} for {@code file}; an empty list clears it. Bumps {@link #version}. */
    public void accept(Path file, List<LspDiagnostic> diagnostics) {
        Path key = key(file);
        if (diagnostics == null || diagnostics.isEmpty()) {
            byFile.remove(key);
        } else {
            byFile.put(key, List.copyOf(diagnostics));
        }
        fileVersions.put(key, version.incrementAndGet());
        changed();
    }

    /** The diagnostics of {@code file}, empty when there are none. */
    public List<LspDiagnostic> of(Path file) {
        return byFile.getOrDefault(key(file), List.of());
    }

    /**
     * The diagnostics kept under {@code key}, as {@link #keyOf} gave it; empty when there are none. Reads no disk: a
     * reader that asks again and again for the same files (the ADE's Problems pane, every pulse while reports come)
     * works out their keys once (ADE review round 2, L4).
     */
    public List<LspDiagnostic> ofKey(Path key) {
        return byFile.getOrDefault(key, List.of());
    }

    /**
     * {@code file}'s key, as {@link #of} works it out: its real path, so it reads the disk. Null when it could not be
     * resolved to a real path (the file or its folder does not exist): a key worked out then may not match once it
     * does, so it is not one to keep.
     */
    public static @Nullable Path keyOf(Path file) {
        Path key = key(file);
        return java.nio.file.Files.exists(key, java.nio.file.LinkOption.NOFOLLOW_LINKS) ? key : null;
    }

    /** Every file with diagnostics, and its list (a snapshot). */
    public Map<Path, List<LspDiagnostic>> all() {
        return Map.copyOf(byFile);
    }

    /** Bumped on every report: a tool waits for it to move after an edit, as {@code diagnosticsVersion} does. */
    public long version() {
        return version.get();
    }

    /**
     * When {@code file}'s diagnostics last came in, as a {@link #version} stamp; 0 before any did. A tool waits for it
     * to move after an edit, as a window's {@code diagnosticsVersion} does.
     */
    public long version(Path file) {
        return fileVersions.getOrDefault(key(file), 0L);
    }

    /**
     * {@code file}'s key: its real path; for a file that does not exist (yet, or any more), its real folder and its
     * name; else its absolute normalized path.
     */
    static Path key(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        try {
            return absolute.toRealPath();
        } catch (IOException | SecurityException e) {
            Path parent = absolute.getParent();
            Path name = absolute.getFileName();
            if (parent == null || name == null) {
                return absolute;
            }
            try {
                return parent.toRealPath().resolve(name);
            } catch (IOException | SecurityException e2) {
                return absolute;
            }
        }
    }

    /** Forgets everything (the manager closed). */
    void clear() {
        byFile.clear();
        fileVersions.clear();
        version.incrementAndGet();
        changed();
    }
}
