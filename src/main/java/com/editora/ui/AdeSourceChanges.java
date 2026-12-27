package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * How many source files of a folder changed since each app that runs from it started, for the Run pane's Running rows
 * (docs/ade-side-panes.md, "Changed since it started"). A fact about the files, by their modification times: it does
 * not say that the app uses them. An app that reloads itself ({@link AdeRunningApps#reloads}) gets no count.
 *
 * <p>The files are what Git tracks or would track, else a walk of the folder; tests, documentation, lock files, logs
 * and hidden folders are left out ({@link #counts}). Blocking, one call at a time: off the FX thread. It rests between
 * two counts for {@link #REST} times what the last one took, so a large folder costs little too.
 */
final class AdeSourceChanges {

    /** The files changed since an app started: how many, and the latest few, relative to the folder. */
    record Changes(int count, List<String> latest) {
        Changes {
            latest = List.copyOf(latest);
        }
    }

    /** How many names {@link Changes#latest} holds. */
    static final int NAMES = 5;

    /** More files than this are not looked at: no count, rather than a slow one. */
    static final int MAX_FILES = 50_000;

    /** After a count, no other one for this many times as long as it took. */
    static final int REST = 20;

    /** A process's start as the system tells it can be this much early (Linux keeps its boot time in seconds). */
    static final Duration START_SLACK = Duration.ofSeconds(1);

    /** What names the files of a folder, relative to it; null when it cannot. Tests give their own. */
    interface Lister {
        @Nullable
        List<String> files(Path folder);
    }

    private final Lister lister;
    private final LongSupplier clock;

    private @Nullable Path lastFolder;
    private Map<Long, Instant> lastStarts = Map.of();
    private Map<Long, Changes> last = Map.of();
    private long notBefore;

    AdeSourceChanges() {
        this(AdeSourceChanges::list, System::nanoTime);
    }

    AdeSourceChanges(Lister lister, LongSupplier clock) {
        this.lister = lister;
        this.clock = clock;
    }

    /** {@code apps} with what changed in {@code folder} since each one started. Reads no file when none asks for it. */
    List<AdeRunningApps.App> stamp(Path folder, List<AdeRunningApps.App> apps) {
        Map<Long, Instant> starts = new HashMap<>();
        for (AdeRunningApps.App a : apps) {
            Instant since = since(a);
            if (since != null) {
                starts.put(a.pid(), since);
            }
        }
        if (starts.isEmpty()) {
            return apps;
        }
        long now = clock.getAsLong();
        if (!folder.equals(lastFolder) || !starts.equals(lastStarts) || now - notBefore >= 0) {
            last = count(folder, starts);
            lastFolder = folder;
            lastStarts = starts;
            long ended = clock.getAsLong();
            notBefore = ended + (ended - now) * REST;
        }
        return apps.stream().map(a -> a.withChanges(last.get(a.pid()))).toList();
    }

    /** From when a change counts for {@code app}; null when none does. Pure. */
    static @Nullable Instant since(AdeRunningApps.App app) {
        Instant started = app.started();
        if (started == null || app.reloads()) {
            return null;
        }
        return app.source() == AdeRunningApps.Source.ADE ? started : started.plus(START_SLACK); // the ADE's is exact
    }

    private record Changed(String file, Instant when) {}

    private Map<Long, Changes> count(Path folder, Map<Long, Instant> starts) {
        Instant earliest =
                starts.values().stream().min(Comparator.naturalOrder()).orElseThrow();
        List<String> files = lister.files(folder);
        if (files == null || files.size() > MAX_FILES) {
            return Map.of();
        }
        List<Changed> changed = new ArrayList<>();
        for (String file : files) {
            if (counts(file)) {
                Instant when = changedAt(folder, file);
                if (when != null && when.isAfter(earliest)) {
                    changed.add(new Changed(file, when));
                }
            }
        }
        changed.sort(Comparator.comparing(Changed::when).reversed().thenComparing(Changed::file));
        Map<Long, Changes> out = new HashMap<>();
        starts.forEach((pid, since) -> {
            List<String> after = changed.stream()
                    .filter(c -> c.when().isAfter(since))
                    .map(Changed::file)
                    .toList();
            if (!after.isEmpty()) {
                out.put(pid, new Changes(after.size(), after.subList(0, Math.min(NAMES, after.size()))));
            }
        });
        return out;
    }

    /** When {@code file} last changed: its time, or its folder's when Git still lists it but it was deleted. */
    private static @Nullable Instant changedAt(Path folder, String file) {
        try {
            Path path = folder.resolve(file);
            try {
                BasicFileAttributes at = Files.readAttributes(path, BasicFileAttributes.class);
                return at.isRegularFile() ? at.lastModifiedTime().toInstant() : null; // a submodule is a folder
            } catch (NoSuchFileException deleted) {
                Path parent = path.getParent();
                return parent == null ? null : Files.getLastModifiedTime(parent).toInstant();
            }
        } catch (IOException | InvalidPathException e) {
            return null;
        }
    }

    /** The Java files of {@code folder}, tests too, changed after {@code since}: a debugged program may lack them. */
    static List<Path> javaChangedSince(Path folder, Instant since) {
        List<String> files = list(folder);
        if (files == null) {
            return List.of();
        }
        List<Path> out = new ArrayList<>();
        for (String file : files) {
            if (file.endsWith(".java")) {
                Path path = folder.resolve(file);
                Instant when = changedAt(folder, file);
                if (when != null && when.isAfter(since) && Files.isRegularFile(path)) {
                    out.add(path);
                }
            }
        }
        return out;
    }

    private static final Set<String> NOT_SOURCE = Set.of(
            "md",
            "markdown",
            "adoc",
            "asciidoc",
            "rst",
            "txt",
            "log",
            "lock",
            "pid",
            "tmp",
            "bak",
            "orig",
            "db",
            "sqlite",
            "sqlite3");

    private static final Set<String> LOCK_FILES =
            Set.of("package-lock.json", "npm-shrinkwrap.json", "pnpm-lock.yaml", "go.sum");

    /** Whether a change of {@code file} (relative, {@code /}-separated) can matter to a running app. Pure. */
    static boolean counts(String file) {
        String name = file.substring(file.lastIndexOf('/') + 1);
        if (file.startsWith(".") || file.contains("/.")) {
            return false;
        }
        return !NOT_SOURCE.contains(AdeUntestedChanges.extension(file))
                && !LOCK_FILES.contains(name.toLowerCase(Locale.ROOT))
                && !AdeUntestedChanges.isTest(file);
    }

    /** What Git tracks or would track in {@code folder}, else what a walk finds. Blocking. */
    static @Nullable List<String> list(Path folder) {
        ProcessRunner.Result git =
                GitService.runBackground(folder, false, "ls-files", "-z", "--cached", "--others", "--exclude-standard");
        if (git.ok()) {
            return git.outTruncated()
                    ? null
                    : List.of(git.out().split("\0")).stream()
                            .filter(f -> !f.isEmpty())
                            .distinct() // a file in conflict is listed once per side
                            .toList();
        }
        return walk(folder);
    }

    /** Folders a walk does not enter: what builds and package managers write. */
    private static final Set<String> BUILT = Set.of(
            "node_modules",
            "target",
            "build",
            "out",
            "dist",
            "bin",
            "obj",
            "venv",
            "__pycache__",
            "vendor",
            "coverage",
            "logs");

    private static @Nullable List<String> walk(Path folder) {
        List<String> out = new ArrayList<>();
        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    String name = String.valueOf(dir.getFileName());
                    return !dir.equals(folder) && (name.startsWith(".") || BUILT.contains(name))
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    out.add(folder.relativize(file).toString().replace('\\', '/'));
                    return out.size() > MAX_FILES ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE; // unreadable: not counted
                }
            });
        } catch (IOException e) {
            return null;
        }
        return out;
    }
}
