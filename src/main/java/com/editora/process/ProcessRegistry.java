package com.editora.process;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

/**
 * Central registry of long-lived <em>managed external processes</em> — the LSP language servers and
 * DAP debug adapters Editora spawns. It exists so those servers never outlive the app:
 *
 * <ol>
 *   <li><b>JVM shutdown hook</b> ({@link #installShutdownHook}) stops every live process tree on exit:
 *       SIGTERM first, a bounded wait, then a force-kill of whatever is left (see {@link #killAll}). A
 *       shutdown hook runs on a normal quit <em>and on SIGTERM</em> (a plain {@code kill}, the OS asking the
 *       app to quit, most crashes) — so the close-handler teardown is no longer the only path that reaps
 *       servers. (Nothing can catch SIGKILL / {@code kill -9}; that's what the ledger below is for.)
 *   <li><b>Escalating kill</b> ({@link #killTree}) — destroy the descendant tree (SIGTERM, children
 *       first so a wrapper script like {@code jdtls → python → java} can't orphan the real server), then,
 *       after a grace period, force-kill anything still alive. Non-blocking, so it's safe to call from the
 *       FX thread during a window close.
 *   <li><b>Startup reaping</b> ({@link #reapOrphans}) — a small on-disk ledger of spawned root PIDs (with
 *       each process's start time + executable, to be safe against PID reuse) lets a <em>fresh</em> launch
 *       kill any server leaked by a previous run that died hard (SIGKILL / power loss), and clears the
 *       stale entries. Every row names the Editora process that <em>owns</em> it, and each process writes
 *       only its own ledger file, so a second instance on the same config dir neither kills the first
 *       one's live servers nor erases its rows.
 * </ol>
 *
 * <p>Only processes that genuinely outlive their spawn call need tracking (servers/adapters); short-lived
 * probes that are started and immediately destroyed do not. Uses only {@code java.base}
 * ({@link Process}/{@link ProcessHandle}) — no dependency, no {@code module-info} change.
 */
public final class ProcessRegistry {

    private static final Logger LOG = Logger.getLogger(ProcessRegistry.class.getName());

    /** Grace period after SIGTERM before a still-alive tree is force-killed (see {@link #killTree}). */
    public static final long GRACE_MS = 1500;

    /** Live tracked roots (the {@link Process} we started). */
    private static final Set<Process> LIVE = ConcurrentHashMap.newKeySet();

    /** What each live root is, for the Activity view; a root tracked without a label has none here. */
    private static final Map<Process, ProcessLabel> LABELS = new ConcurrentHashMap<>();

    /** Descendants captured for delayed escalation, retained independently after their root exits. */
    private static final Set<ProcessHandle> PENDING_REAPS = ConcurrentHashMap.newKeySet();

    /**
     * Processes that have been asked to exit through their own protocol ({@link #expectExit}) and are being
     * given a moment to do it. The shutdown hook waits for these, briefly, before force-killing.
     */
    private static final Set<Process> EXITING = ConcurrentHashMap.newKeySet();

    /** The longest the shutdown hook waits for {@link #EXITING} processes before force-killing them. */
    static final long EXIT_WAIT_MS = 3000;

    /** Metadata for the on-disk ledger, keyed by pid (so a crash-leaked server can be reaped next run). */
    private static final ConcurrentHashMap<Long, LedgerEntry> LEDGER = new ConcurrentHashMap<>();

    /**
     * Ledger rows for programs a launcher started elsewhere (a container, a WSL distribution), keyed by their
     * process: ending the launcher here does not end them there, so after a crash the next Editora stops them
     * through a {@linkplain #registerOrphanReaper reaper}.
     */
    private static final ConcurrentHashMap<Process, LedgerEntry> REMOTE_LEDGER = new ConcurrentHashMap<>();

    /** Stops a program a crashed Editora left on a target, from its ledger row's record (kind removed). */
    @FunctionalInterface
    public interface OrphanReaper {
        /** True when it was found and stopped; false when it was not there any more (or not that program). */
        boolean reap(List<String> fields) throws IOException;
    }

    private static final ConcurrentHashMap<String, OrphanReaper> REAPERS = new ConcurrentHashMap<>();

    /** How long the shutdown hook waits for the targets to be asked to force-stop their programs. */
    static final long REMOTE_KILL_WAIT_MS = 2000;

    private static final Object LEDGER_FILE_LOCK = new Object();

    /** A ledger write asked for on the FX thread is queued on the reaper thread; one queued write is enough. */
    private static final AtomicBoolean LEDGER_WRITE_QUEUED = new AtomicBoolean();
    /** The shared ledger older versions wrote ({@code spawned-servers.txt}): read and cleared, never written. */
    private static volatile @Nullable Path ledgerFile;
    /** This process's own ledger ({@code spawned-servers.<pid>.<start>.txt}) — the only one it writes. */
    private static volatile @Nullable Path ownLedgerFile;

    /** This Editora process, stamped on every ledger row it writes. */
    private static final Owner SELF = Owner.of(ProcessHandle.current());

    private static final AtomicBoolean HOOK_INSTALLED = new AtomicBoolean();

    /**
     * A single daemon scheduler for the delayed force-kill in {@link #killTree}, and for every kill asked for on the
     * FX thread. Nothing that can wait on another process runs here ({@link #aside}): one task that blocks stops
     * every later one, so no program or terminal could be ended until Editora was restarted.
     */
    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "editora-process-reaper");
        t.setDaemon(true);
        return t;
    });

    private ProcessRegistry() {}

    /**
     * A process that is ended by hanging up its terminal rather than by signalling its tree: an interactive shell.
     * Closing a terminal sends its shell SIGHUP, and the shell passes it on to its jobs — except the ones the user
     * detached on purpose ({@code nohup}, {@code disown}), which a terminal emulator leaves running. Killing the
     * shell's descendants would take those too. Only the shell itself is force-killed if it is still there after the
     * grace period.
     */
    public interface HangsUp {
        /** Hangs the terminal up. May block (it closes the terminal): called on a thread of its own. */
        void hangUp();
    }

    /**
     * Registers the JVM shutdown hook that stops every live tracked process tree on exit. Idempotent;
     * call once from {@code App.main}. Cheap and safe even on the {@code --help}/{@code --version} paths
     * (nothing is tracked there, so the hook is a no-op).
     */
    public static void installShutdownHook() {
        if (HOOK_INSTALLED.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(ProcessRegistry::killAll, "editora-shutdown-reaper"));
        }
    }

    /**
     * Points the ledger at {@code <configDir>/spawned-servers.txt}. Call once at startup before any spawn.
     *
     * <p>That name is the ledger of earlier versions, shared by every process — which is why a second
     * instance used to kill the first one's servers. It is now only read (and cleared) by {@link
     * #reapOrphans}; this process records its own children in a sibling file named after itself (see {@link
     * #ownLedgerFor}), which no other process ever rewrites. {@code null} detaches the ledger.
     */
    public static void setLedgerFile(Path file) {
        ledgerFile = file;
        ownLedgerFile = file == null ? null : ownLedgerFor(file, SELF);
    }

    /**
     * Tracks a freshly-started long-lived process: it joins the live set (for the shutdown hook), is
     * recorded in the ledger (for next-run reaping), and is auto-removed when it exits on its own.
     */
    public static void track(Process p) {
        track(p, ProcessLabel.UNLABELLED);
    }

    /** One live tracked root and what it is, as {@link #tracked()} lists it. */
    public record Tracked(Process process, ProcessLabel label) {}

    /** Every live tracked root with its label, for the Activity view. Any thread. */
    public static List<Tracked> tracked() {
        List<Tracked> out = new ArrayList<>();
        for (Process p : LIVE) {
            out.add(new Tracked(p, LABELS.getOrDefault(p, ProcessLabel.UNLABELLED)));
        }
        return out;
    }

    /** What {@code p} was tracked as, or null when it is not tracked. Any thread. */
    public static @Nullable ProcessLabel labelOf(Process p) {
        return LIVE.contains(p) ? LABELS.getOrDefault(p, ProcessLabel.UNLABELLED) : null;
    }

    /**
     * {@link #track(Process)}, saying what the process is so the Activity view can name it, group it and act on
     * it ({@link ProcessLabel}).
     */
    public static void track(Process p, ProcessLabel label) {
        if (p == null) {
            return;
        }
        if (label != null && label != ProcessLabel.UNLABELLED) {
            LABELS.put(p, label);
        }
        LIVE.add(p);
        if (p instanceof RemoteProcess remote) {
            // Its pid belongs to another machine: never a row a local reap could read. A target that ends
            // Editora's programs by itself when Editora goes (an SSH session) records nothing; one that does
            // not (a container) says how to find the program again, which asks the target, so off this thread.
            p.onExit().thenRun(() -> untrack(p));
            lastRemoteThreadForTest = Thread.ofVirtual().name("orphan-record").start(() -> recordRemote(remote));
            return;
        }
        startOf(p); // remembered now, for the walk after a kill, when the process no longer says
        LedgerEntry entry = LedgerEntry.of(p);
        LEDGER.put(p.pid(), entry);
        writeLedger();
        // Self-clean if the process dies on its own (crash, server self-exit) so we don't try to kill a
        // reused PID later, and the live set stays accurate.
        p.onExit().thenRun(() -> untrack(p));
    }

    private static void recordRemote(RemoteProcess p) {
        List<String> record = p.orphanRecord();
        if (record == null || record.isEmpty() || !LIVE.contains(p)) {
            return;
        }
        REMOTE_LEDGER.put(p, LedgerEntry.remote(record, SELF));
        if (!LIVE.contains(p)) {
            REMOTE_LEDGER.remove(p); // it ended while being recorded: untrack has run, or is about to
        }
        writeLedger();
    }

    /**
     * Registers how rows of {@code kind} ({@link RemoteProcess#orphanRecord}'s first field) are reaped. Call
     * before {@link #reapOrphans}; a row of a kind nobody registered is left alone.
     */
    public static void registerOrphanReaper(String kind, OrphanReaper reaper) {
        REAPERS.put(kind, reaper);
    }

    /** Stops tracking a process (called after it's been killed, or when it exits). */
    public static void untrack(Process p) {
        if (p == null) {
            return;
        }
        LIVE.remove(p);
        LABELS.remove(p);
        if (p instanceof RemoteProcess) {
            if (REMOTE_LEDGER.remove(p) != null) {
                writeLedger();
            }
        } else if (LEDGER.remove(p.pid()) != null) {
            writeLedger();
        }
    }

    /**
     * Marks {@code p} as shutting down on request — a language server that was sent {@code shutdown} and is
     * about to receive {@code exit}. Its owner still calls {@link #killTree} once its own bounded wait ends;
     * this only matters when the JVM itself exits first (the last window closing starts both at once), where
     * the shutdown hook would otherwise force-kill a server in the middle of saving its state.
     */
    public static void expectExit(Process p) {
        if (p != null && p.isAlive()) {
            EXITING.add(p);
            p.onExit().thenRun(() -> EXITING.remove(p));
        }
    }

    /** Graceful endings under way that quitting waits for; see {@link #cleanupUnderway}. */
    private static final Map<Long, CompletableFuture<?>> CLEANUPS = new ConcurrentHashMap<>();

    private static final java.util.concurrent.atomic.AtomicLong CLEANUP_IDS =
            new java.util.concurrent.atomic.AtomicLong();

    /**
     * Notes {@code work}, a graceful ending of a child under way on a daemon thread (a debug session asking its adapter
     * to terminate a Flutter app on its device, or to let a remote program go before detaching), so that the JVM
     * exiting waits for it (bounded) instead of stopping it mid-way and leaving that program running or stopped at a
     * breakpoint (LSP/DAP review 2026-12-06, D13).
     */
    public static void cleanupUnderway(CompletableFuture<?> work) {
        if (work != null && !work.isDone()) {
            long id = CLEANUP_IDS.incrementAndGet();
            CLEANUPS.put(id, work);
            work.whenComplete((v, e) -> CLEANUPS.remove(id));
        }
    }

    /** Blocks until every {@link #cleanupUnderway} work is done or {@code timeoutMillis} passes; true when all are. */
    static boolean awaitCleanups(long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        // Until none is left: a step that ends registers the next (terminate, then disconnect) before it is done.
        while (!CLEANUPS.isEmpty()) {
            for (CompletableFuture<?> work : List.copyOf(CLEANUPS.values())) {
                long remaining = deadline - System.nanoTime();
                try {
                    work.get(Math.max(0, remaining), TimeUnit.NANOSECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                } catch (java.util.concurrent.ExecutionException ignored) {
                    // it ended, badly: nothing more to wait for
                } catch (java.util.concurrent.TimeoutException e) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Blocks until every {@link #expectExit} process has exited or {@code timeoutMillis} passes; true when
     * none is left alive. Returns immediately when nothing is exiting, so an ordinary quit pays nothing.
     */
    static boolean awaitExpectedExits(long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        for (Process p : List.copyOf(EXITING)) {
            long remaining = deadline - System.nanoTime();
            try {
                if (remaining <= 0 || !p.waitFor(remaining, TimeUnit.NANOSECONDS)) {
                    return false;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /**
     * Kills a process tree with escalation, then untracks it. Sends SIGTERM to the descendants (children
     * first) and the root now, then schedules a force-kill of any survivor after {@link #GRACE_MS}.
     * <b>Non-blocking</b> — safe on the FX thread. If the process exits from the SIGTERM, the scheduled
     * step is a harmless no-op; if the JVM exits before it runs, the shutdown hook force-kills it. Editora's ends of
     * the root's pipes stay open through the grace period (see {@link #destroyRoot}) and are closed after it.
     */
    public static void killTree(@Nullable Process p) {
        if (p == null) {
            return;
        }
        EXITING.remove(p); // its owner's wait is over; from here it is killed, not waited for
        if (onFxThread() && offFx(() -> killTree(p))) {
            return; // the walk of the process table and the ledger write below are not for the FX thread
        }
        if (p instanceof RemoteProcess remote) {
            killRemoteTree(remote);
            return;
        }
        if (p instanceof HangsUp shell) {
            hangUpThenKill(p, shell);
            return;
        }
        List<ProcessHandle> descendants = withRemembered(p, descendantsOf(p));
        retainPending(descendants);
        destroyHandles(descendants, false);
        destroyRoot(p, false);
        try {
            List<ProcessHandle> captured = descendants;
            SCHEDULER.schedule(
                    () -> {
                        // A child can be reparented as soon as the wrapper exits. Keep the original handles;
                        // asking the dead parent for descendants again can no longer find those survivors.
                        destroyHandles(captured, true);
                        List<ProcessHandle> late = descendantsOf(p);
                        retainPending(late);
                        destroyHandles(late, true); // also catch descendants forked during the grace period
                        destroyRoot(p, true);
                        closeStreams(p); // what the SIGTERM left open, for a reader something else still holds up
                        releaseDeadPending();
                        untrack(p);
                    },
                    GRACE_MS,
                    TimeUnit.MILLISECONDS);
        } catch (RuntimeException ex) {
            // Scheduler rejected (JVM shutting down): force-kill now and move on.
            destroyHandles(descendants, true);
            destroyTree(p, true);
            releaseDeadPending();
            untrack(p);
        }
    }

    /** {@link #killTree} for a {@link HangsUp}: the hang-up now, and only the root forced after the grace period. */
    private static void hangUpThenKill(Process p, HangsUp shell) {
        hangUpAside(shell);
        try {
            SCHEDULER.schedule(
                    () -> {
                        destroyRoot(p, true);
                        untrack(p);
                    },
                    GRACE_MS,
                    TimeUnit.MILLISECONDS);
        } catch (RuntimeException ex) {
            destroyRoot(p, true);
            untrack(p);
        }
    }

    /** Hangs {@code shell} up on a thread of its own; when that fails, the force that follows still ends it. */
    private static void hangUpAside(HangsUp shell) {
        aside("process-hang-up", () -> {
            try {
                shell.hangUp();
            } catch (RuntimeException ignored) {
                // best effort: the force-kill ends the shell
            }
        });
    }

    /**
     * Runs {@code work}, which may block for as long as some other process likes, on a daemon thread of its own. A
     * platform thread, not a virtual one: a close that waits in native code would hold a carrier thread all along.
     */
    private static void aside(String name, Runnable work) {
        Thread.ofPlatform().daemon().name(name).start(work);
    }

    /**
     * TEST SEAM — the last thread started to record a remote program or to hand rows to their reapers, so a test
     * joins it instead of waiting a fixed time.
     */
    static volatile @Nullable Thread lastRemoteThreadForTest;

    /**
     * TEST SEAM — a task on the grace-period scheduler due {@link #GRACE_MS} from now: once it has run, so has
     * every grace-period task scheduled before it (one thread, earlier first).
     */
    static Future<?> afterGraceForTest() {
        return SCHEDULER.schedule(() -> {}, GRACE_MS, TimeUnit.MILLISECONDS);
    }

    /** Whether {@code p} is tracked: started, not yet ended or killed. */
    public static boolean isTracked(Process p) {
        return p != null && LIVE.contains(p);
    }

    /**
     * Interrupts a process tree as Ctrl-C in a terminal does — SIGINT to the root and its descendants — and
     * kills whatever is still alive after {@link #GRACE_MS} with {@link #killTree}. For a Python program, whose
     * default SIGTERM handling ends it on the spot: interrupted, it raises {@code KeyboardInterrupt}, so its
     * {@code finally} blocks, {@code with} exits and {@code atexit} handlers run. On Windows (no SIGINT for
     * another process) and for a remote process this is {@link #killTree}. Non-blocking.
     */
    public static void interruptThenKillTree(Process p) {
        if (p == null) {
            return;
        }
        if (p instanceof RemoteProcess || isWindows()) {
            killTree(p);
            return;
        }
        if (onFxThread() && offFx(() -> interruptThenKillTree(p))) {
            return;
        }
        List<ProcessHandle> descendants = descendantsOf(p);
        retainPending(descendants);
        List<String> kill = new ArrayList<>(List.of("kill", "-INT"));
        for (ProcessHandle h : descendants) {
            kill.add(Long.toString(h.pid()));
        }
        kill.add(Long.toString(p.pid()));
        try {
            SCHEDULER.execute(() -> {
                signal(kill);
                try {
                    SCHEDULER.schedule(
                            () -> {
                                if (p.isAlive()) {
                                    killTree(p);
                                } else {
                                    // Children that outlived their interrupted parent, by their original handles.
                                    destroyHandles(descendants, true);
                                    releaseDeadPending();
                                    untrack(p);
                                }
                            },
                            GRACE_MS,
                            TimeUnit.MILLISECONDS);
                } catch (RuntimeException ex) {
                    killTree(p);
                }
            });
        } catch (RuntimeException ex) {
            killTree(p); // scheduler rejected (JVM shutting down)
        }
    }

    /** Runs {@code kill -INT …}; when it cannot be run, the escalation that follows still ends the tree. */
    private static void signal(List<String> argv) {
        try {
            ProcessBuilder pb =
                    new ProcessBuilder(argv).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
            ProcessRunner.applyStandardEnv(pb);
            Process kill = pb.start();
            kill.waitFor(2, TimeUnit.SECONDS);
        } catch (IOException e) {
            // no `kill`: the scheduled killTree is the fallback
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isWindows() {
        return Os.isWindows();
    }

    /** {@link #killTree} for a child on another machine: the target signals the group, there are no handles. */
    private static void killRemoteTree(RemoteProcess p) {
        signalRemote(p, false);
        try {
            SCHEDULER.schedule(
                    () -> {
                        signalRemote(p, true);
                        untrack(p);
                    },
                    GRACE_MS,
                    TimeUnit.MILLISECONDS);
        } catch (RuntimeException ex) {
            signalRemote(p, true);
            untrack(p);
        }
    }

    private static void signalRemote(RemoteProcess p, boolean force) {
        try {
            if (p.isAlive()) {
                p.signalTree(force);
            }
        } catch (RuntimeException ignored) {
            // best effort: the connection may already be gone, and with it the process
        }
    }

    /** SIGTERM (force=false) or SIGKILL (force=true) the whole tree, children before the root so a wrapper
     *  script can't reparent-orphan its real child. Snapshots descendants before touching the root. */
    private static void destroyTree(Process p, boolean force) {
        try {
            List<ProcessHandle> tree = descendantsOf(p);
            destroyHandles(tree, force);
            destroyRoot(p, force);
        } catch (RuntimeException ignored) {
            // best effort
        }
    }

    /**
     * Runs {@code work} on the reaper thread; false when the scheduler refuses it (the JVM is shutting down), and
     * the caller then does the work itself.
     */
    private static boolean offFx(Runnable work) {
        try {
            SCHEDULER.execute(work);
            return true;
        } catch (RuntimeException rejected) {
            return false;
        }
    }

    /** Whether this is the JavaFX application thread; false where the toolkit is not loaded. */
    private static boolean onFxThread() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * When each local process this class may walk started, read while it ran: the walk after its grace period comes
     * when it has been killed, and a dead process no longer says.
     */
    private static final Map<Process, Instant> STARTS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * The processes {@code process} started, and theirs, that started no earlier than it did; none when its start is
     * not known.
     *
     * <p>{@link Process#descendants()} goes by parent pid, and checks start times only while the root is in the
     * process table. Once the root has exited it returns every process that names the root's pid as its parent. On
     * Windows a process keeps the pid of a parent long gone, so that can be anyone's — and the walk after the grace
     * period always runs on a root just killed. From 2026-11-29 the Windows FX lane's runner died about once in seven
     * runs (no log, no heartbeat, no cancel), each time inside the Git test classes, which kill many short-lived
     * {@code git.exe}: most likely a {@code git.exe} had reused the pid of the {@code smss.exe} instance that started
     * {@code csrss.exe} and {@code wininit.exe} at boot, and force-killing those takes a machine down. Every genuine
     * descendant started after its root.
     */
    static List<ProcessHandle> descendantsOf(Process process) {
        BlockingSites.enter("ProcessRegistry.descendants");
        try {
            Optional<Instant> start = startOf(process);
            return start.isEmpty() ? List.of() : startedSince(process.descendants(), start.get());
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    /**
     * {@link #descendantsOf(Process)} for a process this JVM did not start (a program a debug adapter launched, a
     * row of the ledger): those that started no earlier than {@code root}, none when its start is not known.
     */
    public static List<ProcessHandle> descendantsOf(ProcessHandle root) {
        BlockingSites.enter("ProcessRegistry.descendants");
        try {
            Optional<Instant> start = root.info().startInstant();
            return start.isEmpty() || !root.isAlive() ? List.of() : startedSince(root.descendants(), start.get());
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private static List<ProcessHandle> startedSince(Stream<ProcessHandle> found, Instant root) {
        return found.filter(
                        h -> h.info().startInstant().map(s -> !s.isBefore(root)).orElse(false))
                .toList();
    }

    /** When {@code process} started: remembered from a look while it ran, or read now if it still runs. */
    private static Optional<Instant> startOf(Process process) {
        Instant known = STARTS.get(process);
        if (known != null) {
            return Optional.of(known);
        }
        if (!process.isAlive()) {
            return Optional.empty();
        }
        Optional<Instant> start = process.info().startInstant();
        start.ifPresent(s -> STARTS.put(process, s));
        return start;
    }

    private static void retainPending(List<ProcessHandle> handles) {
        boolean changed = false;
        for (ProcessHandle handle : handles) {
            if (handle != null && handle.isAlive() && PENDING_REAPS.add(handle)) {
                LEDGER.put(handle.pid(), LedgerEntry.of(handle));
                handle.onExit().thenRun(() -> releasePending(handle));
                changed = true;
            }
        }
        if (changed) {
            writeLedger();
        }
    }

    private static void releaseDeadPending() {
        boolean changed = false;
        for (ProcessHandle handle : List.copyOf(PENDING_REAPS)) {
            if (!handle.isAlive() && PENDING_REAPS.remove(handle)) {
                LEDGER.remove(handle.pid());
                changed = true;
            }
        }
        if (changed) {
            writeLedger();
        }
    }

    private static void releasePending(ProcessHandle handle) {
        if (PENDING_REAPS.remove(handle)) {
            LEDGER.remove(handle.pid());
            writeLedger();
        }
    }

    /**
     * The descendants of each process {@link #rememberDescendants} looked at, as last seen while it ran. A debug
     * adapter that dies leaves the program it started behind: by the time it is killed, its children have gone to
     * another parent and a walk from it finds none. The program (a Flask or Express server holding its port) ran
     * on with nothing to stop it (LSP/DAP review 2026-12-06, M2).
     */
    private static final Map<Process, Set<ProcessHandle>> REMEMBERED = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Notes what {@code p} has started so far, so that {@link #killTree} ends it even once {@code p} has died. Call
     * when it has just started something it owns (a debug adapter's program: after launch, at a {@code process}
     * event). Non-blocking: the walk of the process table runs on the reaper thread. Handles keep their start time,
     * so a pid reused since is never signalled.
     */
    public static void rememberDescendants(@Nullable Process p) {
        if (p == null || p instanceof RemoteProcess || !p.isAlive()) {
            return;
        }
        Runnable look = () -> {
            List<ProcessHandle> now = descendantsOf(p);
            if (!now.isEmpty() && p.isAlive()) {
                REMEMBERED
                        .computeIfAbsent(p, k -> ConcurrentHashMap.newKeySet())
                        .addAll(now);
            }
        };
        if (!offFx(look)) {
            look.run();
        }
    }

    /** {@code found} with what {@link #rememberDescendants} saw of {@code p} and is still alive; forgets it. */
    private static List<ProcessHandle> withRemembered(Process p, List<ProcessHandle> found) {
        Set<ProcessHandle> seen = REMEMBERED.remove(p);
        if (seen == null || seen.isEmpty()) {
            return found;
        }
        List<ProcessHandle> all = new ArrayList<>(found);
        for (ProcessHandle h : seen) {
            if (h.isAlive() && !all.contains(h)) {
                all.add(h);
            }
        }
        return all;
    }

    /**
     * Force-ends {@code root}, a process this JVM did not start (the program a debug adapter launched), with what it
     * started. Non-blocking: the walk of the process table runs on the reaper thread, not the FX thread that Stop and
     * Restart call this from (PERF-01; LSP/DAP review 2026-12-06, D7). The handle's start time guards against a pid
     * reused since.
     */
    public static void killHandleTree(@Nullable ProcessHandle root) {
        if (root == null) {
            return;
        }
        Runnable work = () -> {
            if (root.isAlive()) {
                descendantsOf(root).forEach(ProcessHandle::destroyForcibly);
                root.destroyForcibly();
            }
        };
        if (!offFx(work)) {
            work.run(); // the scheduler refused it: the JVM is shutting down
        }
    }

    /**
     * Ends {@code root}, a process this JVM did not start (a server an agent started from its own shell), with what it
     * started, as {@link #killTree} ends one it did: SIGTERM to the descendants and the root now, so a server shuts
     * down cleanly, then a force-kill of whatever is still alive after {@code graceMs}. Non-blocking: the walk of the
     * process table runs on the reaper thread. The handle's start time guards against a pid reused since. The caller
     * makes sure the process is the user's to stop.
     */
    public static void stopHandleTree(@Nullable ProcessHandle root, long graceMs) {
        if (root == null) {
            return;
        }
        Runnable work = () -> {
            // Editora and what launched it are never stopped. Any other root cannot have Editora below it, so its
            // descendants are all fair game, including those of a server an agent Editora started had started.
            if (!root.isAlive() || !stoppable(root, editoraAndAncestors())) {
                return;
            }
            List<ProcessHandle> descendants = descendantsOf(root);
            destroyHandles(descendants, false);
            destroyHandle(root, false);
            Runnable force = () -> {
                destroyHandles(descendants, true);
                destroyHandles(descendantsOf(root), true); // started during the grace period
                destroyHandle(root, true);
            };
            try {
                SCHEDULER.schedule(force, Math.max(0, graceMs), TimeUnit.MILLISECONDS);
            } catch (RuntimeException rejected) {
                force.run(); // the JVM is shutting down
            }
        };
        if (!offFx(work)) {
            work.run();
        }
    }

    /**
     * This process's id and its ancestors' (what launched Editora: a shell, a terminal, a notebook server). A stop of a
     * process Editora did not start never ends one of them. Walks the parent chain.
     */
    public static Set<Long> editoraAndAncestors() {
        Set<Long> out = new java.util.LinkedHashSet<>();
        Optional<ProcessHandle> at = Optional.of(ProcessHandle.current());
        while (at.isPresent() && out.add(at.get().pid())) {
            at = at.get().parent();
        }
        return out;
    }

    /**
     * Whether {@link #stopHandleTree} may end {@code root}: not Editora, nor what launched it ({@code line}), whose end
     * would end Editora (master readiness review, R2). Pure.
     */
    static boolean stoppable(ProcessHandle root, Set<Long> line) {
        return !line.contains(root.pid());
    }

    /**
     * Whether a process that started at {@code now} is the one seen to start at {@code seen}: false when both are known
     * and differ (its id was given to a new process). Unknown on either side cannot tell, and says true. Pure.
     */
    public static boolean sameProcess(Optional<Instant> now, @Nullable Instant seen) {
        return seen == null || now.isEmpty() || now.get().equals(seen);
    }

    private static void destroyHandle(ProcessHandle handle, boolean force) {
        destroyHandles(List.of(handle), force);
    }

    /** TEST SEAM — how many of {@code p}'s descendants are remembered. */
    static int rememberedForTest(Process p) {
        Set<ProcessHandle> seen = REMEMBERED.get(p);
        return seen == null ? 0 : seen.size();
    }

    private static void destroyHandles(List<ProcessHandle> handles, boolean force) {
        for (ProcessHandle handle : handles) {
            try {
                if (handle.isAlive()) {
                    if (force) {
                        handle.destroyForcibly();
                    } else {
                        handle.destroy();
                    }
                }
            } catch (RuntimeException ignored) {
                // best effort per descendant; one inaccessible process must not skip the rest
            }
        }
    }

    /**
     * SIGTERM ({@code force} false) or SIGKILL {@code process}. The SIGTERM goes through its handle: {@link
     * Process#destroy} also closes Editora's ends of the process's pipes at once, so a process that writes anything
     * as it shuts down died of SIGPIPE before its own handler had run — a shell reporting its foreground job killed,
     * a server's last log line. A debug adapter so ended skipped its own shutdown, and the restart test's stand-in
     * adapter on the macOS runner never logged its exit (the shell's report came after the close there).
     */
    private static void destroyRoot(Process process, boolean force) {
        try {
            if (process.isAlive()) {
                if (force) {
                    process.destroyForcibly();
                } else {
                    terminate(process);
                }
            }
        } catch (RuntimeException ignored) {
            // best effort
        }
    }

    /** SIGTERM, leaving the pipes open; {@link Process#destroy} for a process that has no handle. */
    private static void terminate(Process process) {
        ProcessHandle handle;
        try {
            handle = process.toHandle();
        } catch (UnsupportedOperationException e) {
            process.destroy();
            return;
        }
        handle.destroy();
    }

    /**
     * Closes Editora's ends of {@code process}'s pipes, as {@link Process#destroy} does, on a thread of its own: on
     * Windows the close of a pipe another thread is reading waits until that read ends, which is when the last
     * process holding the other end (a grandchild that outlived the kill) lets go of it. Measured on Windows Server
     * 2025 with JDK 25: over 40 s, in {@code FileDescriptor.close0}; on Linux, 0 ms.
     */
    private static void closeStreams(Process process) {
        aside("process-pipe-close", () -> closeStreamsNow(process));
    }

    private static void closeStreamsNow(Process process) {
        try {
            process.getOutputStream().close();
        } catch (IOException | RuntimeException ignored) {
            // already closed, or nothing to close
        }
        try {
            process.getInputStream().close();
        } catch (IOException | RuntimeException ignored) {
            // already closed, or nothing to close
        }
        try {
            process.getErrorStream().close();
        } catch (IOException | RuntimeException ignored) {
            // already closed, or nothing to close
        }
    }

    /**
     * The shutdown hook: stop every live tree, politely first. Servers that were just sent their own
     * {@code shutdown}/{@code exit} ({@link #expectExit}) get up to {@link #EXIT_WAIT_MS} to leave by themselves.
     * Then each remaining tree gets SIGTERM (children before the root), all of them together get up to
     * {@link #GRACE_MS} to exit, and only what is still alive is force-killed. Synchronous — the JVM is
     * exiting — and bounded: each wait ends the moment the last process is gone, so a quit with well-behaved
     * children is not delayed.
     *
     * <p>Force-killing at once, as this used to, gave a language server no chance to release its workspace
     * lock or flush its index, and cut a running program off mid-write. Trees already inside
     * {@link #killTree}'s grace period have had their SIGTERM, so those are force-killed without a second wait.
     */
    static void killAll() {
        // A debug session ended as the last window closed: its adapter is still being told to end the program
        // (terminate) or let it go (detach), on a daemon thread the JVM would otherwise stop mid-way (D13).
        awaitCleanups(EXIT_WAIT_MS);
        awaitExpectedExits(EXIT_WAIT_MS); // let a server that was just sent shutdown/exit finish cleanly
        EXITING.clear();
        destroyHandles(List.copyOf(PENDING_REAPS), true);
        List<Process> roots = List.copyOf(LIVE);
        List<ProcessHandle> asked = new ArrayList<>();
        List<RemoteProcess> remote = new ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(GRACE_MS);
        for (Process p : roots) {
            if (p instanceof RemoteProcess r) {
                signalRemote(r, false);
                remote.add(r);
                continue;
            }
            if (p instanceof HangsUp shell) {
                // A shell: its jobs get the hang-up from it, and what the user detached keeps running.
                hangUpAside(shell); // the wait below gives it the grace period; then the root is forced
                handleOf(p).ifPresent(asked::add);
                continue;
            }
            List<ProcessHandle> tree = withRemembered(p, descendantsOf(p));
            destroyHandles(tree, false);
            destroyRoot(p, false);
            asked.addAll(tree);
            handleOf(p).ifPresent(asked::add);
        }
        awaitExit(asked, GRACE_MS);
        destroyHandles(asked, true); // the handles captured above: a child is reparented once its wrapper exits
        for (Process p : roots) {
            if (p instanceof HangsUp) {
                destroyRoot(p, true);
            } else if (!(p instanceof RemoteProcess)) {
                destroyTree(p, true); // and anything forked during the grace period
            }
        }
        List<RemoteProcess> stubborn = new ArrayList<>();
        for (RemoteProcess r : remote) {
            try {
                r.waitFor(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS); // the same grace
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (r.isAlive()) {
                stubborn.add(r);
            }
        }
        forceRemoteNow(stubborn);
        PENDING_REAPS.clear();
        LIVE.clear();
        LABELS.clear();
        REMOTE_LEDGER.clear();
        // The killed PIDs are now dead, so the next launch's reapOrphans would no-op on them anyway; still,
        // clear the ledger we can account for (a hard crash that skips this hook is what reaping handles).
        LEDGER.clear();
        writeLedger();
    }

    /**
     * Force-stops {@code remote} and waits, at most {@link #REMOTE_KILL_WAIT_MS} in all, until each target has
     * been asked: the JVM is exiting, and a request still on its way when it does is never sent.
     */
    private static void forceRemoteNow(List<RemoteProcess> remote) {
        if (remote.isEmpty()) {
            return;
        }
        List<Thread> asking = new ArrayList<>();
        for (RemoteProcess r : remote) {
            asking.add(Thread.ofVirtual().name("editora-shutdown-remote").start(() -> {
                try {
                    r.signalTreeNow(true, REMOTE_KILL_WAIT_MS);
                } catch (RuntimeException ignored) {
                    // best effort: the target may be gone, and the program with it
                }
            }));
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REMOTE_KILL_WAIT_MS);
        for (Thread t : asking) {
            try {
                t.join(Duration.ofNanos(Math.max(1, deadline - System.nanoTime())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static Optional<ProcessHandle> handleOf(Process p) {
        try {
            return Optional.of(p.toHandle());
        } catch (RuntimeException alreadyGone) {
            return Optional.empty();
        }
    }

    /** Blocks until none of {@code handles} is alive, or {@code millis} have passed. */
    private static void awaitExit(List<ProcessHandle> handles, long millis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        while (System.nanoTime() < deadline && anyAlive(handles)) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static boolean anyAlive(List<ProcessHandle> handles) {
        for (ProcessHandle handle : handles) {
            try {
                if (handle.isAlive()) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // an inaccessible process is not ours to wait for
            }
        }
        return false;
    }

    /**
     * Reaps any server leaked by a previous run that died too hard for the shutdown hook to run (SIGKILL,
     * power loss). Reads every ledger in the config dir — the legacy shared one and each per-process one — and
     * for each row whose <b>owner is gone</b> and whose recorded pid is still alive with a matching start time
     * + executable (guarding against PID reuse killing an innocent process), force-kills its tree. A ledger
     * with no live owner is then deleted. Call once at startup, before any new server starts.
     *
     * <p>Rows owned by a <em>live</em> Editora process are not touched at all: that is a second instance on
     * the same config dir (a launch that was not forwarded), and its language servers, debug adapters, builds
     * and running programs are very much in use. Before rows carried an owner, starting a second editor
     * force-killed every one of them and then emptied the ledger the first editor relied on.
     */
    public static void reapOrphans() {
        Path legacy = ledgerFile;
        if (legacy == null) {
            return;
        }
        BlockingSites.enter("ProcessRegistry.reapOrphans");
        int reaped = 0;
        List<LedgerEntry> remoteOrphans = new ArrayList<>();
        for (Path file : ledgerFiles(legacy)) {
            List<LedgerEntry> entries;
            synchronized (LEDGER_FILE_LOCK) {
                try {
                    entries = parseLedger(Files.readAllLines(file, StandardCharsets.UTF_8));
                } catch (IOException e) {
                    LOG.log(Level.FINE, "Could not read process ledger " + file, e);
                    continue;
                }
            }
            boolean liveOwner = false;
            for (LedgerEntry e : entries) {
                Optional<Live> ownerNow = liveState(e.owner().pid());
                if (!ownerGone(e.owner(), SELF, ownerNow)) {
                    liveOwner = true; // another running Editora's row (or our own): leave it, and its file
                    continue;
                }
                if (e.remote() != null) {
                    remoteOrphans.add(e); // its pid is the target's: only its reaper may act on it
                    continue;
                }
                Optional<ProcessHandle> handle = ProcessHandle.of(e.pid());
                if (handle.isEmpty()) {
                    continue; // already gone
                }
                ProcessHandle h = handle.get();
                ProcessHandle.Info info = h.info();
                boolean reap = h.isAlive()
                        && shouldReap(
                                e, SELF, ownerNow, info.startInstant().map(Instant::toEpochMilli), info.command());
                if (reap) {
                    descendantsOf(h).forEach(ProcessHandle::destroyForcibly);
                    h.destroyForcibly();
                    reaped++;
                }
            }
            if (!liveOwner) {
                // Survivors were killed, dead ones are irrelevant, and nobody alive will write this file again.
                synchronized (LEDGER_FILE_LOCK) {
                    try {
                        Files.deleteIfExists(file);
                    } catch (IOException ignored) {
                        // best effort — it is read again (and its dead pids skipped) on the next launch
                    }
                }
            }
        }
        if (reaped > 0) {
            LOG.info("Reaped " + reaped + " orphaned language/debug server process(es) from a previous run");
        }
        if (!remoteOrphans.isEmpty()) {
            // A target may be slow to answer (a WSL distribution boots first): not on the startup path.
            lastRemoteThreadForTest =
                    Thread.ofVirtual().name("orphan-reaper-remote").start(() -> reapRemote(remoteOrphans));
        }
    }

    /** Hands each row to the reaper of its kind; the target checks the program is still the one recorded. */
    static int reapRemote(List<LedgerEntry> rows) {
        int reaped = 0;
        for (LedgerEntry row : rows) {
            List<String> record = row.remote();
            if (record == null || record.isEmpty()) {
                continue;
            }
            OrphanReaper reaper = REAPERS.get(record.get(0));
            if (reaper == null) {
                continue;
            }
            try {
                if (reaper.reap(record.subList(1, record.size()))) {
                    reaped++;
                }
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.FINE, "Could not reap a program a previous run left on " + record.get(0), e);
            }
        }
        if (reaped > 0) {
            LOG.info("Stopped " + reaped + " program(s) a previous run left in containers or WSL");
        }
        return reaped;
    }

    /** The legacy ledger (when present) plus every per-process ledger beside it. */
    private static List<Path> ledgerFiles(Path legacy) {
        List<Path> out = new ArrayList<>();
        if (Files.isRegularFile(legacy)) {
            out.add(legacy);
        }
        Path dir = legacy.getParent();
        Path legacyName = legacy.getFileName();
        if (dir == null || legacyName == null || !Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> siblings = Files.list(dir)) {
            siblings.filter(p -> isOwnLedgerName(
                            legacyName.toString(), p.getFileName().toString()))
                    .filter(Files::isRegularFile)
                    .sorted()
                    .forEach(out::add);
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Could not list process ledgers in " + dir, e);
        }
        return out;
    }

    /** What the OS reports about {@code pid} right now, or empty when no such process is running. */
    private static Optional<Live> liveState(long pid) {
        if (pid <= 0) {
            return Optional.empty();
        }
        try {
            return ProcessHandle.of(pid).filter(ProcessHandle::isAlive).map(h -> {
                ProcessHandle.Info info = h.info();
                return new Live(info.startInstant().map(Instant::toEpochMilli), info.command());
            });
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    // --- pure, unit-tested helpers -------------------------------------------------------------------

    /**
     * The Editora process a ledger row belongs to: its pid, start instant and executable. {@link #NONE} for a
     * row written by a version that did not record one.
     */
    record Owner(long pid, long startEpochMillis, String command) {

        /** No owner recorded — a legacy row, reaped on the child's identity alone as it always was. */
        static final Owner NONE = new Owner(0L, 0L, "");

        Owner {
            command = command == null ? "" : command;
        }

        boolean known() {
            return pid > 0;
        }

        static Owner of(ProcessHandle process) {
            ProcessHandle.Info info = process.info();
            long start = info.startInstant().map(Instant::toEpochMilli).orElse(0L);
            return new Owner(process.pid(), start, info.command().orElse(""));
        }
    }

    /** A running process as the OS describes it now: its start instant and executable, where exposed. */
    record Live(Optional<Long> startMillis, Optional<String> command) {}

    /** A ledger row: the spawned root pid plus enough identity to avoid killing a reused PID next run, and the
     *  Editora process that spawned it. */
    record LedgerEntry(
            long pid,
            long startEpochMillis,
            String command,
            Owner owner,
            @Nullable List<String> remote) {

        LedgerEntry {
            owner = owner == null ? Owner.NONE : owner;
            remote = remote == null ? null : List.copyOf(remote);
        }

        LedgerEntry(long pid, long startEpochMillis, String command, Owner owner) {
            this(pid, startEpochMillis, command, owner, null);
        }

        /** A row with no recorded owner (the legacy format). */
        LedgerEntry(long pid, long startEpochMillis, String command) {
            this(pid, startEpochMillis, command, Owner.NONE);
        }

        /**
         * A row for a program on a target ({@link RemoteProcess#orphanRecord}): no local pid (0, which no reap
         * of this machine acts on), the record as a seventh field, which earlier versions do not read.
         */
        static LedgerEntry remote(List<String> record, Owner owner) {
            return new LedgerEntry(0L, 0L, "", owner, record);
        }

        static LedgerEntry of(Process p) {
            return of(p.toHandle());
        }

        /** A row for a process this JVM spawned, stamped with this JVM as its owner. */
        static LedgerEntry of(ProcessHandle process) {
            ProcessHandle.Info info = process.info();
            long start = info.startInstant().map(Instant::toEpochMilli).orElse(0L);
            String cmd = info.command().orElse("");
            return new LedgerEntry(process.pid(), start, cmd, SELF);
        }

        /**
         * Tab-separated: {@code pid \t startEpochMillis \t command}, followed — when the owner is known — by
         * {@code \t ownerPid \t ownerStartEpochMillis \t ownerCommand}. An executable path has no tabs, but
         * any are stripped defensively so the field count stays exact. A row without an owner is byte-for-byte
         * the format earlier versions wrote.
         */
        String format() {
            String row = pid + "\t" + startEpochMillis + "\t" + field(command);
            if (!owner.known()) {
                return row;
            }
            row += "\t" + owner.pid() + "\t" + owner.startEpochMillis() + "\t" + field(owner.command());
            return remote == null ? row : row + "\t" + encodeRecord(remote);
        }

        /** The record's fields joined by U+001F, each with {@code %}, tab, CR, LF and U+001F escaped. */
        static String encodeRecord(List<String> record) {
            StringBuilder out = new StringBuilder();
            for (String field : record) {
                if (!out.isEmpty()) {
                    out.append('\u001f');
                }
                for (char c : field.toCharArray()) {
                    switch (c) {
                        case '%' -> out.append("%25");
                        case '\t' -> out.append("%09");
                        case '\n' -> out.append("%0A");
                        case '\r' -> out.append("%0D");
                        case '\u001f' -> out.append("%1F");
                        default -> out.append(c);
                    }
                }
            }
            return out.toString();
        }

        static List<String> decodeRecord(String text) {
            List<String> out = new ArrayList<>();
            for (String field : text.split("\u001f", -1)) {
                out.add(field.replace("%1F", "\u001f")
                        .replace("%0D", "\r")
                        .replace("%0A", "\n")
                        .replace("%09", "\t")
                        .replace("%25", "%"));
            }
            return List.copyOf(out);
        }

        private static String field(String text) {
            return text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
        }

        static Optional<LedgerEntry> parse(String line) {
            if (line == null || line.isBlank()) {
                return Optional.empty();
            }
            String[] parts = line.split("\t", -1);
            // 2-3 fields: a legacy row. 6: an owned row. 7: an owned row for a program on a target. Anything
            // else is a torn or foreign line — skipped, because half an owner must never be read as "no owner"
            // (that would make the row reapable).
            if (parts.length != 2 && parts.length != 3 && parts.length != 6 && parts.length != 7) {
                return Optional.empty();
            }
            try {
                long pid = Long.parseLong(parts[0].trim());
                long start = Long.parseLong(parts[1].trim());
                String cmd = parts.length >= 3 ? parts[2] : "";
                Owner owner = parts.length >= 6
                        ? new Owner(Long.parseLong(parts[3].trim()), Long.parseLong(parts[4].trim()), parts[5])
                        : Owner.NONE;
                if (parts.length == 7) {
                    if (pid != 0 || !owner.known() || parts[6].isEmpty()) {
                        return Optional.empty(); // a target's row always has an owner and never a local pid
                    }
                    return Optional.of(LedgerEntry.remote(decodeRecord(parts[6]), owner));
                }
                return Optional.of(new LedgerEntry(pid, start, cmd, owner));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
    }

    static List<LedgerEntry> parseLedger(List<String> lines) {
        List<LedgerEntry> out = new ArrayList<>();
        for (String line : lines) {
            LedgerEntry.parse(line).ifPresent(out::add);
        }
        return out;
    }

    /**
     * This process's own ledger file beside {@code legacy}: {@code spawned-servers.txt} →
     * {@code spawned-servers.<pid>.<startMillis>.txt}. The start instant keeps the name unique even when a
     * pid is reused, so a new process can never mistake a dead one's leftover file for its own. Pure.
     */
    static Path ownLedgerFor(Path legacy, Owner owner) {
        String name = legacy.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        return legacy.resolveSibling(stem + "." + owner.pid() + "." + owner.startEpochMillis() + extension);
    }

    /** Whether {@code candidate} is a per-process ledger name derived from {@code legacyName}. Pure. */
    static boolean isOwnLedgerName(String legacyName, String candidate) {
        int dot = legacyName.lastIndexOf('.');
        String stem = dot > 0 ? legacyName.substring(0, dot) : legacyName;
        String extension = dot > 0 ? legacyName.substring(dot) : "";
        if (candidate.length() <= stem.length() + 1 + extension.length()
                || !candidate.startsWith(stem + ".")
                || !candidate.endsWith(extension)) {
            return false;
        }
        String middle = candidate.substring(stem.length() + 1, candidate.length() - extension.length());
        return middle.matches("\\d+\\.\\d+");
    }

    /**
     * Whether the Editora process that wrote a row is gone, so its children are orphans. {@code ownerNow} is
     * what the OS reports for the owner's pid (empty = no such process). Pure → unit-tested.
     *
     * <ul>
     *   <li>No recorded owner (a legacy row): gone — there is nobody to ask, so the row is judged on the
     *       child's identity alone, as before.
     *   <li>The owner's pid is this process's: gone unless it <em>is</em> this process (same start instant) —
     *       we hold the pid, so any other owner that had it is dead.
     *   <li>No process has that pid: gone.
     *   <li>A process has it and started at the recorded instant: alive.
     *   <li>A process has it but the start instants differ or cannot be compared: gone only if its executable
     *       differs from the recorded one (the pid was reused by something else). With the same executable it
     *       is treated as <b>alive</b>. The alternative reading — "a reused pid" — would force-kill a running
     *       editor's servers whenever two JVMs disagree about one process's start time, which on Linux
     *       happens after the wall clock is stepped (the start instant is derived from the boot time). A
     *       leaked server lingering until that pid is free again is much the smaller harm.
     * </ul>
     */
    static boolean ownerGone(Owner owner, Owner self, Optional<Live> ownerNow) {
        if (owner == null || !owner.known()) {
            return true;
        }
        if (owner.pid() == self.pid()) {
            return owner.startEpochMillis() != self.startEpochMillis();
        }
        if (ownerNow.isEmpty()) {
            return true;
        }
        Live live = ownerNow.get();
        if (owner.startEpochMillis() > 0
                && live.startMillis().isPresent()
                && live.startMillis().get() == owner.startEpochMillis()) {
            return false;
        }
        if (!owner.command().isBlank() && live.command().isPresent()) {
            return !owner.command().equals(live.command().get());
        }
        return false; // cannot prove it is gone
    }

    /**
     * Whether a still-alive process with the given actual identity is the same server we recorded — i.e.
     * safe to reap. Requires the executable to match, and (when both the recorded and actual start times
     * are known) the start instants to be equal. Conservative: if we recorded a start time but the live
     * process reports none, we don't reap (can't prove identity, so leave it alone). Pure → unit-tested.
     */
    static boolean shouldReap(LedgerEntry recorded, Optional<Long> actualStartMillis, Optional<String> actualCommand) {
        // Executable must match (and be non-blank); this alone rejects an unrelated reused PID.
        if (recorded.command().isBlank()
                || actualCommand.isEmpty()
                || !recorded.command().equals(actualCommand.get())) {
            return false;
        }
        // If we recorded a real start time, the live process must report the same one.
        if (recorded.startEpochMillis() > 0) {
            return actualStartMillis.isPresent() && actualStartMillis.get() == recorded.startEpochMillis();
        }
        // No recorded start time (rare — the OS didn't report one at spawn): command match is all we have.
        return true;
    }

    /**
     * The full reaping decision for one row: its owner must be gone ({@link #ownerGone}) <em>and</em> the live
     * process must still be the server that was recorded ({@link #shouldReap(LedgerEntry, Optional, Optional)}).
     * Pure → unit-tested.
     */
    static boolean shouldReap(
            LedgerEntry recorded,
            Owner self,
            Optional<Live> ownerNow,
            Optional<Long> actualStartMillis,
            Optional<String> actualCommand) {
        return ownerGone(recorded.owner(), self, ownerNow) && shouldReap(recorded, actualStartMillis, actualCommand);
    }

    /**
     * Writes this process's rows to its own ledger file — never to another process's, and never to the legacy
     * shared one. An empty ledger is deleted rather than written empty, so the config dir does not collect a
     * file per launch. Replaced atomically, so a reader in another process sees the old rows or the new ones,
     * never a torn file.
     */
    private static void writeLedger() {
        Path file = ownLedgerFile;
        if (file == null) {
            return;
        }
        if (onFxThread()) {
            // PERF-01 (Pauta 6.2.0): the FX thread never writes the file. Every write takes the rows as they are
            // when it runs, so one queued write covers every change made before it.
            if (LEDGER_WRITE_QUEUED.compareAndSet(false, true)) {
                try {
                    SCHEDULER.execute(() -> {
                        LEDGER_WRITE_QUEUED.set(false);
                        writeLedger();
                    });
                } catch (RuntimeException rejected) {
                    LEDGER_WRITE_QUEUED.set(false); // JVM shutting down: the shutdown hook writes the last rows
                }
            }
            return;
        }
        BlockingSites.enter("ProcessRegistry.writeLedger");
        synchronized (LEDGER_FILE_LOCK) {
            // Snapshot inside the lock: two writers racing with the snapshot outside could land out of order
            // and leave the older rows on disk.
            List<String> lines = new ArrayList<>();
            for (LedgerEntry e : LEDGER.values()) {
                lines.add(e.format());
            }
            for (LedgerEntry e : REMOTE_LEDGER.values()) {
                lines.add(e.format());
            }
            try {
                if (lines.isEmpty()) {
                    Files.deleteIfExists(file);
                    return;
                }
                Path tmp = file.resolveSibling("." + file.getFileName() + ".tmp");
                Files.write(tmp, lines, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ignored) {
                // best effort — the shutdown hook + in-memory live set still cover the common cases
            }
        }
    }
}
