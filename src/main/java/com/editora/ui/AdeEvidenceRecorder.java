package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.build.BuildTaskKind;
import com.editora.build.BuildTool;
import com.editora.objective.Evidence;
import com.editora.objective.WorkspaceRevision;
import com.editora.project.ObservedRuns;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.test.TestCounts;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.test.TestRun;
import com.editora.test.TestRunRecognizer;
import com.editora.test.TestSourceLocator;
import com.editora.test.TestStatus;
import org.jspecify.annotations.Nullable;

/**
 * Observes the test runs in the folders that objectives work in, and makes evidence of them (O4,
 * docs/design/ade/objectives.md). It holds a lease on each folder's services while an objective that is not ended
 * works there; a lease builds nothing until a part is used. It hears each run of the folder's windowless test runs
 * ({@link TestRunTracker}: the Run pane's Run Tests, the Editora Agent's {@code run_tests}): when one starts, it reads
 * the folder's files ({@link AdeWorkspaceRevisions}); when it ends, it reads them again and hands the run as {@link
 * Evidence.Source#OBSERVED} evidence to the window, with the files at its start and whether they moved while it ran.
 *
 * <p>It hears the IDE windows' runs in those folders too (C4, {@link ObservedRuns}): their test runs, and the builds and
 * static analyses their build tools run. One in a module below the folder is evidence only for the tests it ran, never
 * of the whole folder.
 *
 * <p>A run that started before the folder was followed is no evidence: its start was not seen. Git and the runs are
 * read on a thread of its own, one look at a time; the window hears on the FX thread. Follow and dispose on the FX
 * thread.
 */
final class AdeEvidenceRecorder {

    private static final Logger LOG = Logger.getLogger(AdeEvidenceRecorder.class.getName());

    /** What the window gives and hears. */
    interface Host {
        /** A lease on {@code folder}'s services; null when there are none to take. */
        ProjectServicesRegistry.@Nullable Lease lease(Path folder);

        /**
         * A run was observed in a followed folder (its {@link Evidence#folder}); {@code output} is the end of what it
         * printed, as printed. FX thread.
         */
        void observed(Evidence evidence, String output);

        /** The app's runs outside this window (C4); null for none to hear, the default. */
        default @Nullable ObservedRuns runs() {
            return null;
        }

        /** {@code folder}'s files were read afresh as {@code revision}. FX thread. */
        void filesRead(String folder, WorkspaceRevision revision);

        /** A test run started or ended in a followed folder ({@link #testing}). FX thread. */
        default void testsChanged() {}
    }

    /** One followed folder. */
    private static final class Followed {
        final String key;
        final Path folder;
        final ProjectServicesRegistry.Lease lease;
        final ProjectServices services;
        final AtomicBoolean queued = new AtomicBoolean();

        @Nullable
        Runnable unwatch;

        /** The start of the last run looked at, and of the last run recorded (epoch ms); -1 for none. Look thread. */
        long seenStart = -1;

        long recordedStart = -1;

        /** The files when the run being watched started; null when its start was not seen. Look thread. */
        @Nullable
        WorkspaceRevision atStart;

        volatile boolean stopped;

        Followed(String key, Path folder, ProjectServicesRegistry.Lease lease) {
            this.key = key;
            this.folder = folder;
            this.lease = lease;
            this.services = lease.services();
        }
    }

    /** A run as it stood when looked at, read under the runs' lock. */
    record Snapshot(
            long start,
            long finish,
            boolean running,
            int exitCode,
            String command,
            boolean whole,
            TestCounts counts,
            List<Evidence.ClassResult> classes,
            List<Evidence.MethodResult> methods) {}

    private final Host host;
    private final AdeWorkspaceRevisions revisions;
    private final ExecutorService looks;
    private final Map<String, Followed> followed = new HashMap<>();
    /** What runs in the followed folders, per folder key: a token a run (C2, C4). Any thread. */
    private final Map<String, Set<Object>> testing = new java.util.concurrent.ConcurrentHashMap<>();

    /** The folders followed, as the look thread and the runs' threads see them. */
    private volatile List<Followed> following = List.of();

    /** A run elsewhere in the app, in a followed folder: that folder, and its files as the run started (C4). */
    private record Watched(Followed folder, WorkspaceRevision atStart) {}

    /** The runs elsewhere that go now, by the run itself. Look thread. */
    private final Map<ObservedRuns.Run, List<Watched>> elsewhere = new java.util.IdentityHashMap<>();

    private Runnable unlisten = () -> {};

    private boolean disposed;

    AdeEvidenceRecorder(Host host, AdeWorktrees.Git git) {
        this.host = host;
        this.revisions = new AdeWorkspaceRevisions(git);
        this.looks = Executors.newSingleThreadExecutor(
                Thread.ofVirtual().name("ade-evidence").factory());
    }

    /** The key a folder's evidence carries: the registry's key (its real path), as a string. */
    static String key(Path folder) {
        return ProjectServicesRegistry.key(folder).toString();
    }

    /** Whether a test run is going in the followed folder keyed {@code key}, as last looked at (C2). Any thread. */
    boolean testing(String key) {
        Set<Object> runs = testing.get(key);
        return runs != null && !runs.isEmpty();
    }

    /** Says that {@code run} goes in the folder keyed {@code key}, or ended there. Any thread. */
    void going(String key, Object run, boolean on) {
        boolean was = testing(key);
        Set<Object> runs = testing.computeIfAbsent(key, k -> java.util.concurrent.ConcurrentHashMap.newKeySet());
        if (on) {
            runs.add(run);
        } else {
            runs.remove(run);
        }
        if (was != testing(key)) {
            Platform.runLater(() -> {
                if (!disposed) {
                    host.testsChanged();
                }
            });
        }
    }

    /** Reads {@code folder}'s files now, blocking; one reader for all, since each repository has one evidence index. */
    WorkspaceRevision filesOf(Path folder) {
        return readQuietly(folder);
    }

    /** Follows the test runs of {@code folders}, and no others. FX thread. */
    void follow(Set<Path> folders) {
        if (disposed) {
            return;
        }
        Map<String, Path> wanted = new HashMap<>();
        for (Path f : folders) {
            wanted.putIfAbsent(key(f), f);
        }
        for (String key : new ArrayList<>(followed.keySet())) {
            if (!wanted.containsKey(key)) {
                stop(followed.remove(key));
            }
        }
        for (Map.Entry<String, Path> e : wanted.entrySet()) {
            if (followed.containsKey(e.getKey())) {
                continue;
            }
            ProjectServicesRegistry.Lease lease = host.lease(e.getValue());
            if (lease == null) {
                continue;
            }
            Followed f = new Followed(e.getKey(), e.getValue(), lease);
            followed.put(f.key, f);
            looks.execute(() -> skipPast(f)); // runs before it was followed are no evidence
            f.unwatch = f.services.watchTests(() -> changed(f));
        }
        following = List.copyOf(followed.values());
        listen(!followed.isEmpty());
    }

    /** Hears the app's runs while a folder is followed, and not otherwise: nobody listening costs a run nothing. */
    private void listen(boolean on) {
        ObservedRuns runs = host.runs();
        if (runs == null || on == listening) {
            return;
        }
        listening = on;
        unlisten.run();
        unlisten = !on
                ? () -> {}
                : runs.listen(new ObservedRuns.Listener() {
                    @Override
                    public void started(ObservedRuns.Run run) {
                        onLooks(() -> startedElsewhere(run));
                    }

                    @Override
                    public void ended(ObservedRuns.Run run, ObservedRuns.@Nullable End end) {
                        // a test run's results are read here, on the thread that owns them
                        TestRun tests = end == null ? null : end.tests();
                        Snapshot s = tests == null ? null : snapshot(tests);
                        onLooks(() -> endedElsewhere(run, end, s));
                    }
                });
    }

    private boolean listening;

    private void onLooks(Runnable look) {
        try {
            looks.execute(look);
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            // disposed meanwhile
        }
    }

    /** A run started elsewhere in the app: the files of each followed folder it runs in are read. Look thread. */
    private void startedElsewhere(ObservedRuns.Run run) {
        Path root = ProjectServicesRegistry.key(run.root());
        List<Watched> in = new ArrayList<>();
        for (Followed f : following) {
            // a build of one module is no build of the folder; its tests are still its tests
            boolean here = run.kind() == null ? root.startsWith(Path.of(f.key)) : root.equals(Path.of(f.key));
            if (here && !f.stopped) {
                going(f.key, run, true);
                in.add(new Watched(f, readQuietly(f.folder)));
            }
        }
        if (!in.isEmpty()) {
            elsewhere.put(run, in);
        }
    }

    /** That run ended: evidence for each of those folders, unless it says nothing. Look thread. */
    private void endedElsewhere(ObservedRuns.Run run, ObservedRuns.@Nullable End end, @Nullable Snapshot s) {
        List<Watched> in = elsewhere.remove(run);
        if (in == null) {
            return; // in no followed folder, or its start was not seen
        }
        for (Watched w : in) {
            going(w.folder().key, run, false);
            if (end == null || w.folder().stopped) {
                continue;
            }
            WorkspaceRevision after = readQuietly(w.folder().folder);
            boolean moved = w.atStart().known() && after.known() && !w.atStart().sameFiles(after);
            Evidence evidence;
            if (s != null) {
                boolean whole = s.whole()
                        && ProjectServicesRegistry.key(run.root()).toString().equals(w.folder().key);
                evidence = tests(s, w.folder().key, whole, w.atStart(), moved);
            } else {
                evidence = Evidence.check(
                        run.kind() == BuildTaskKind.ANALYSIS ? Evidence.Kind.ANALYSIS : Evidence.Kind.BUILD,
                        run.command(),
                        w.folder().key,
                        end.exitCode(),
                        0,
                        0,
                        Evidence.Issues.NONE,
                        w.atStart(),
                        moved,
                        run.startedAt(),
                        end.finishedAt());
            }
            Platform.runLater(() -> {
                if (!disposed && !w.folder().stopped) {
                    host.observed(evidence, end.output());
                }
            });
        }
    }

    /** Run {@code s} of tests in the folder keyed {@code folder}, as evidence at files {@code at}. */
    private static Evidence tests(Snapshot s, String folder, boolean whole, WorkspaceRevision at, boolean moved) {
        return new Evidence(
                        "",
                        Evidence.Source.OBSERVED,
                        "",
                        s.command(),
                        folder,
                        whole,
                        s.exitCode(),
                        s.counts().passed(),
                        s.counts().failedOrErrored(),
                        s.counts().skipped(),
                        s.classes(),
                        at,
                        moved,
                        s.start(),
                        s.finish(),
                        false,
                        0)
                .withMethods(s.methods());
    }

    /** The folders followed, by key (tests). */
    Set<String> followedKeys() {
        return Set.copyOf(followed.keySet());
    }

    /**
     * Reads {@code folder}'s files now, off the FX thread; the window hears them ({@link Host#filesRead}), then {@code
     * then} runs, both on the FX thread.
     */
    void readFiles(String folder, Runnable then) {
        readFiles(List.of(folder), then);
    }

    /** As {@link #readFiles(String, Runnable)} for each of {@code folders}, {@code then} once after the last. */
    void readFiles(List<String> folders, Runnable then) {
        if (disposed) {
            return;
        }
        looks.execute(() -> {
            Map<String, WorkspaceRevision> read = new HashMap<>();
            for (String folder : folders) {
                read.put(folder, readQuietly(Path.of(folder)));
            }
            Platform.runLater(() -> {
                if (disposed) {
                    return;
                }
                read.forEach(host::filesRead);
                then.run();
            });
        });
    }

    /**
     * Keeps {@code tree} as objective {@code objectiveId}'s base in {@code folder}'s repository, off the FX thread;
     * {@code then} hears what was kept on the FX thread (O5).
     */
    void keepBase(Path folder, String objectiveId, String tree, java.util.function.Consumer<WorkspaceRevision> then) {
        if (disposed) {
            return;
        }
        try {
            looks.execute(() -> {
                WorkspaceRevision kept = revisions.keepBase(folder, objectiveId, tree);
                Platform.runLater(() -> {
                    if (!disposed) {
                        then.accept(kept);
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            // disposed meanwhile
        }
    }

    void dispose() {
        disposed = true;
        listen(false);
        followed.values().forEach(this::stop);
        followed.clear();
        following = List.of();
        looks.shutdownNow();
    }

    private void stop(@Nullable Followed f) {
        if (f == null) {
            return;
        }
        f.stopped = true;
        testing.remove(f.key); // no longer followed: nothing of it is known to run
        Runnable unwatch = f.unwatch;
        if (unwatch != null) {
            unwatch.run();
        }
        f.lease.close();
    }

    /** The folder's runs changed (any thread, maybe under the runs' lock): one look follows. */
    private void changed(Followed f) {
        if (f.stopped || !f.queued.compareAndSet(false, true)) {
            return;
        }
        try {
            looks.execute(() -> {
                f.queued.set(false);
                look(f);
            });
        } catch (java.util.concurrent.RejectedExecutionException closed) {
            f.queued.set(false); // disposed meanwhile
        }
    }

    /** The run in the folder when it was first followed, if any, is passed over. Look thread. */
    private void skipPast(Followed f) {
        TestRunTracker runs = f.services.testsIfBuilt();
        long start = runs == null ? -1 : runs.lastStart();
        f.seenStart = start;
        f.recordedStart = start;
    }

    /** Reads the folder's last run; a new one's start reads the files, its end makes evidence. Look thread. */
    private void look(Followed f) {
        if (f.stopped) {
            return;
        }
        TestRunTracker runs = f.services.testsIfBuilt();
        Snapshot s = runs == null ? null : runs.read(AdeEvidenceRecorder::snapshot);
        if (runs == null || s == null) {
            return;
        }
        going(f.key, f, s.running());
        if (s.start() != f.seenStart) {
            f.seenStart = s.start();
            f.atStart = s.running() ? readQuietly(f.folder) : null;
        }
        if (s.running() || s.start() == f.recordedStart) {
            return;
        }
        f.recordedStart = s.start();
        WorkspaceRevision end = readQuietly(f.folder);
        WorkspaceRevision start = f.atStart;
        f.atStart = null;
        // A run that ended before its start was looked at: its files are those at its end, which it just read.
        WorkspaceRevision at = start != null ? start : end;
        boolean moved =
                start != null && start.known() && end.known() && !start.tree().equals(end.tree());
        Evidence evidence = tests(s, f.key, s.whole(), at, moved);
        String output = runs.lastOutput();
        Platform.runLater(() -> {
            if (!disposed && !f.stopped) {
                host.observed(evidence, output);
            }
        });
    }

    private WorkspaceRevision readQuietly(Path folder) {
        try {
            return revisions.read(folder);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "Could not read the files of " + folder, e);
            return WorkspaceRevision.UNKNOWN;
        }
    }

    /** {@code run} as evidence needs it; under the runs' lock, so quick. */
    static Snapshot snapshot(TestRun run) {
        TestCounts counts = run.counts();
        List<Evidence.ClassResult> classes = new ArrayList<>();
        collect(run.root(), classes);
        Map<String, int[]> byMethod = new java.util.LinkedHashMap<>();
        if (!run.isRunning()) {
            collectMethods(run.root(), byMethod); // only its end needs them
        }
        List<Evidence.MethodResult> methods = new ArrayList<>();
        byMethod.forEach((name, counted) -> {
            int cut = name.lastIndexOf('#');
            methods.add(
                    new Evidence.MethodResult(name.substring(0, cut), name.substring(cut + 1), counted[0], counted[1]));
        });
        BuildTool tool = run.tool();
        String command = (tool == null ? "" : tool.displayName() + " ") + String.join(" ", run.taskArgs());
        boolean whole = tool != null && run.taskArgs().equals(TestRunRecognizer.defaultTestTask(tool));
        long finish = run.isRunning() ? 0 : run.startedAtMillis() + run.elapsedMillis(System.currentTimeMillis());
        return new Snapshot(
                run.startedAtMillis(),
                finish,
                run.isRunning(),
                run.exitCode(),
                command.strip(),
                whole,
                counts,
                classes,
                methods);
    }

    /** The test methods under {@code node} by {@code class#method}, every case of one counted into it (C4). */
    private static void collectMethods(TestNode node, Map<String, int[]> out) {
        String method = node.children().isEmpty() ? TestSourceLocator.filterMethodName(node.methodName()) : null;
        if (method != null && !method.isEmpty() && node.className() != null) {
            count(node, out.computeIfAbsent(node.className() + "#" + method, k -> new int[2]));
        }
        for (TestNode child : node.children()) {
            collectMethods(child, out);
        }
    }

    /** The suites (test classes) under {@code node}, with their counts, at most {@link Evidence#MAX_CLASSES}. */
    private static void collect(TestNode node, List<Evidence.ClassResult> out) {
        for (TestNode child : node.children()) {
            if (out.size() >= Evidence.MAX_CLASSES) {
                return;
            }
            if (child.kind() == TestNodeKind.SUITE || child.kind() == TestNodeKind.CLASS) {
                int[] passedFailed = new int[2];
                count(child, passedFailed);
                String name = child.className() != null ? child.className() : child.id();
                if (name == null) {
                    name = child.displayName() == null ? "" : child.displayName();
                }
                out.add(new Evidence.ClassResult(name, passedFailed[0], passedFailed[1]));
            } else {
                collect(child, out);
            }
        }
    }

    /** Counts the tests under {@code node}: passed into {@code [0]}, failed or broken into {@code [1]}. */
    private static void count(TestNode node, int[] passedFailed) {
        if (node.children().isEmpty()) {
            if (node.status() == TestStatus.PASSED) {
                passedFailed[0]++;
            } else if (node.status() == TestStatus.FAILED || node.status() == TestStatus.ERROR) {
                passedFailed[1]++;
            }
            return;
        }
        for (TestNode child : node.children()) {
            count(child, passedFailed);
        }
    }
}
