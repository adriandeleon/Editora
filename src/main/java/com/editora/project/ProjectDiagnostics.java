package com.editora.project;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.text.LspDiagnostic;

/**
 * The latest diagnostics the folder's headless language-server manager heard, per file: what a windowless
 * {@code get_diagnostics} answers (ADE M2). A window keeps its own (its Problems window); both hear the same shared
 * server. Thread-safe: the manager reports on the FX thread, tools read on their workers.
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
        Path key = file.toAbsolutePath().normalize();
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
        return byFile.getOrDefault(file.toAbsolutePath().normalize(), List.of());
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
        return fileVersions.getOrDefault(file.toAbsolutePath().normalize(), 0L);
    }

    /** Forgets everything (the manager closed). */
    void clear() {
        byFile.clear();
        fileVersions.clear();
        version.incrementAndGet();
        changed();
    }
}
