package com.editora.project;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import org.jspecify.annotations.Nullable;

/**
 * The debugger of one folder with no IDE window (docs/ade-debugger.md §2a): the debug sessions an ADE chat, or the
 * user in the ADE, started there. Built on the first debug action by {@link ProjectServices#debugger}; nothing runs
 * until a session starts. Each session has its own {@link DapManager} on the folder's headless language-server
 * manager (a Java session debugs inside the jdtls the agent's tools use) and its own {@link DebugModel}.
 *
 * <ul>
 *   <li><b>Breakpoints</b> come from the app's one store ({@link FolderBreakpoints}), read off the FX thread before a
 *       start, and a change made anywhere reaches every live session at once.
 *   <li><b>The lease.</b> While a session lives the debugger holds its own lease on the folder's services, so the
 *       set's idle close never closes a set under a live session; the lease goes with the last session.
 *   <li><b>The caps.</b> {@link #MAX_PER_FOLDER} live sessions here and {@link AppCap#MAX} in the app. A start past
 *       either is refused with the reason; nothing is ended to make room (decision 9).
 * </ul>
 *
 * <p>FX-confined, as each manager's callbacks are: call it on the FX thread, except {@link #stopAll}, which hops
 * there.
 */
public final class FolderDebugger {

    private static final Logger LOG = Logger.getLogger(FolderDebugger.class.getName());

    /** How many live sessions one folder may have (decision 9). */
    public static final int MAX_PER_FOLDER = 4;

    /** Who started a session from the Debug pane, as opposed to an agent's bridge. */
    public static final String USER = "user";

    /** The live sessions of every folder debugger of the app, for the app-wide cap. Thread-safe. */
    public static final class AppCap {
        /** How many live sessions the app may have (a window's {@code MAX_SESSIONS}). */
        public static final int MAX = 8;

        /** The app's own cap. */
        public static final AppCap APP = new AppCap();

        private int live;

        /** Counts one more live session, or false when the app has {@link #MAX} already. */
        synchronized boolean take() {
            if (live >= MAX) {
                return false;
            }
            live++;
            return true;
        }

        synchronized void give() {
            live = Math.max(0, live - 1);
        }

        /** How many sessions are live in the app. */
        public synchronized int live() {
            return live;
        }
    }

    /** The app's parts a folder debugger is built from: the app implements it in {@code ui}, tests with fakes. */
    public interface Setup {
        /** A new manager for one session, configured from the Debugging settings. FX thread. */
        DapManager manager();

        /** The folder's breakpoints in the app's store. */
        FolderBreakpoints breakpoints();

        /** A lease on the folder's services, held while a session lives. */
        AutoCloseable keepAlive();

        /** The app-wide cap. */
        default AppCap cap() {
            return AppCap.APP;
        }
    }

    private final Path root;
    private final Setup setup;
    private final List<DebugModel> sessions = new ArrayList<>();
    /**
     * The folder's breakpoints as its live sessions were last told them, by file. Every session's supplier answers
     * from it: a folder's managers share one supplier ({@link DapManager#newSession} shares the settings), so it is
     * the folder's, not a session's.
     */
    private final Map<Path, DapModels.FileBreakpoints> current = new HashMap<>();

    private final List<Runnable> watchers = new CopyOnWriteArrayList<>();

    /** What hears every folder's debugger (the ADE's rail badge, sidebar marks and Paused cards). FX thread. */
    private static final List<java.util.function.Consumer<FolderDebugger>> EVERY = new CopyOnWriteArrayList<>();

    private @Nullable AutoCloseable lease;
    private @Nullable Runnable unwatchBreakpoints;
    private boolean closed;

    FolderDebugger(Path root, Setup setup) {
        this.root = root;
        this.setup = setup;
    }

    /** The folder. */
    public Path root() {
        return root;
    }

    /** The folder's live sessions, oldest first. */
    public List<DebugModel> sessions() {
        return List.copyOf(sessions);
    }

    /** The newest live session, which the folder's own bridge acts on; null when none lives. */
    public @Nullable DebugModel focused() {
        return sessions.isEmpty() ? null : sessions.get(sessions.size() - 1);
    }

    /** The newest live session {@code starter} started, or null. */
    public @Nullable DebugModel startedBy(String starter) {
        for (int i = sessions.size() - 1; i >= 0; i--) {
            DebugModel m = sessions.get(i);
            if (m.starter().equals(starter)) {
                return m;
            }
        }
        return null;
    }

    /** The folder's breakpoints. */
    public FolderBreakpoints breakpoints() {
        return setup.breakpoints();
    }

    /**
     * Has {@code onChange} hear every change: a session started or ended, a stop, new output. FX thread. Running the
     * returned handle stops it.
     */
    public Runnable watch(Runnable onChange) {
        watchers.add(onChange);
        return () -> watchers.remove(onChange);
    }

    /**
     * Has {@code onChange} hear each change of every folder's debugger, with the debugger that changed: what a view of
     * all folders watches (the ADE's rail badge, sidebar marks and Paused cards), as no debugger may exist yet when
     * it starts watching. FX thread. Running the returned handle stops it.
     */
    public static Runnable watchEvery(java.util.function.Consumer<FolderDebugger> onChange) {
        EVERY.add(onChange);
        return () -> EVERY.remove(onChange);
    }

    /**
     * Starts {@code launch}: the folder's breakpoints are read off the FX thread first, then the launch starts the
     * manager. Returns the session at once (in {@link DebugModel#STARTING}).
     *
     * @throws IllegalStateException with why, when the debugger is closed or a cap is reached
     */
    public DebugModel start(DebugLaunch launch, String starter) {
        if (closed) {
            throw new IllegalStateException("The folder's services have closed.");
        }
        if (sessions.size() >= MAX_PER_FOLDER) {
            throw new IllegalStateException("This folder already has " + MAX_PER_FOLDER
                    + " debug sessions. Stop one (debug_stop, or Stop in the Debug pane) first.");
        }
        AppCap cap = setup.cap();
        if (!cap.take()) {
            throw new IllegalStateException("Editora already runs " + AppCap.MAX
                    + " debug sessions. Stop one first: nothing is ended to make room.");
        }
        DapManager dap;
        try {
            dap = setup.manager();
        } catch (RuntimeException e) {
            cap.give();
            throw e;
        }
        DebugModel model = new DebugModel(root, starter, launch.label(), dap, this::changed);
        dap.setListener(model);
        dap.setBreakpointsSupplier(() -> List.copyOf(current.values()));
        if (sessions.isEmpty()) {
            holdLease();
        }
        sessions.add(model);
        notifyWatchers();
        FolderBreakpoints store = setup.breakpoints();
        Thread.ofVirtual().name("debug-breakpoints").start(() -> {
            List<DapModels.FileBreakpoints> all;
            try {
                all = store.forAdapter();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Reading the breakpoints of " + root + " failed", e);
                all = List.of();
            }
            List<DapModels.FileBreakpoints> read = all;
            Platform.runLater(() -> launch(model, launch, read));
        });
        return model;
    }

    private void launch(DebugModel model, DebugLaunch launch, List<DapModels.FileBreakpoints> breakpoints) {
        if (model.ended()) {
            return; // stopped while the breakpoints were read
        }
        tell(breakpoints, true); // the fresh read: a live session hears any file that changed meanwhile
        try {
            Runnable owner = launch.start(model.manager(), why -> {
                if (Platform.isFxApplicationThread()) {
                    model.launchFailed(why);
                } else {
                    Platform.runLater(() -> model.launchFailed(why));
                }
            });
            model.setStopOwner(owner);
            if (model.ended() && owner != null) {
                owner.run(); // it failed before start returned: what it started still ends
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Starting " + launch.label() + " failed", e);
            model.launchFailed("The debug session did not start: " + e.getMessage());
        }
    }

    /** A breakpoint changed somewhere: each live session is told {@code file}'s new set (every file's with null). */
    private void breakpointsChanged(@Nullable Path file) {
        FolderBreakpoints store = setup.breakpoints();
        Thread.ofVirtual().name("debug-breakpoints").start(() -> {
            List<DapModels.FileBreakpoints> now;
            try {
                now = file == null ? store.forAdapter() : List.of(store.of(file));
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Reading the breakpoints of " + root + " failed", e);
                return;
            }
            Platform.runLater(() -> tell(now, file == null));
        });
    }

    /**
     * Makes {@code now} the folder's breakpoints ({@code whole}: every file's, so a file missing from it has none) and
     * tells each live session the files whose set changed.
     */
    private void tell(List<DapModels.FileBreakpoints> now, boolean whole) {
        List<DapModels.FileBreakpoints> changes = new ArrayList<>(now);
        if (whole) { // a file that has none any more is told so, with an empty set
            for (Path gone : List.copyOf(current.keySet())) {
                if (now.stream().noneMatch(fb -> fb.file().equals(gone))) {
                    changes.add(new DapModels.FileBreakpoints(gone, List.of()));
                }
            }
        }
        for (DapModels.FileBreakpoints fb : changes) {
            DapModels.FileBreakpoints before =
                    fb.breakpoints().isEmpty() ? current.remove(fb.file()) : current.put(fb.file(), fb);
            if (fb.equals(before) || (before == null && fb.breakpoints().isEmpty())) {
                continue;
            }
            for (DebugModel model : List.copyOf(sessions)) {
                if (!model.ended() && model.manager().isActive()) {
                    model.manager().updateBreakpoints(fb);
                }
            }
        }
    }

    /** Ends every session (the set's close, app exit). Any thread. */
    public void stopAll() {
        if (Platform.isFxApplicationThread()) {
            stopAllNow();
            return;
        }
        try {
            Platform.runLater(this::stopAllNow);
        } catch (IllegalStateException toolkitGone) {
            stopAllNow(); // app exit after the toolkit stopped: nothing else touches the managers now
        }
    }

    private void stopAllNow() {
        for (DebugModel model : List.copyOf(sessions)) {
            model.stop();
        }
    }

    /** The set closed: every session ends and no new one starts. Any thread. */
    void close() {
        closed = true;
        stopAll();
    }

    // --- parts ----------------------------------------------------------------------------------------

    // --- the forgotten-session rule (decision 8) -----------------------------------------------------

    /** How long a paused session may go with nobody acting on it, reading it or showing it before it ends. */
    private static volatile java.time.Duration forgetAfter = java.time.Duration.ofMinutes(30);

    /** What waits {@code delay} and then runs a check on the FX thread; tests run it by hand. */
    private static volatile java.util.function.BiConsumer<java.time.Duration, Runnable> later =
            (delay, check) -> java.util.concurrent.CompletableFuture.delayedExecutor(
                            delay.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                    .execute(() -> Platform.runLater(check));

    /** How many minutes a paused session may go with nobody looking before it ends. */
    public static long forgetMinutes() {
        return forgetAfter.toMinutes();
    }

    /** Sets how long a paused session may go unlooked at, and what waits (tests). */
    static void useForgetting(
            java.time.Duration after, java.util.function.BiConsumer<java.time.Duration, Runnable> wait) {
        forgetAfter = after;
        later = wait;
    }

    /** The paused stop each session's check waits on, so a stop arms one check however many changes follow it. */
    private final Map<DebugModel, Long> armed = new java.util.WeakHashMap<>();

    /** The session that ended last, until the next change: what a watcher reads to tell of an end. */
    private @Nullable DebugModel lastEnded;

    /** The session that ended with the change being told, else null. FX thread. */
    public @Nullable DebugModel lastEnded() {
        return lastEnded;
    }

    /** A new stop arms its check: once {@link #forgetAfter} passes, a session still paused there may end. */
    private void armForgetting(DebugModel model) {
        long stop = model.stopStamp();
        if (!"SUSPENDED".equals(model.state()) || armed.getOrDefault(model, 0L) == stop) {
            return;
        }
        armed.put(model, stop);
        later.accept(forgetAfter, () -> checkForgotten(model, stop));
    }

    /**
     * A paused session nobody acted on, read or showed for {@link #forgetAfter} ends, with a line that says why; one
     * looked at since waits the rest of the time again. A new stop, or its end, drops the check. FX thread.
     */
    private void checkForgotten(DebugModel model, long stop) {
        if (model.ended() || model.stopStamp() != stop || !"SUSPENDED".equals(model.state())) {
            return;
        }
        long idle = model.idleNanos();
        long limit = forgetAfter.toNanos();
        if (model.viewed() || idle < limit) {
            java.time.Duration rest = java.time.Duration.ofNanos(model.viewed() ? limit : limit - idle);
            later.accept(rest, () -> checkForgotten(model, stop));
            return;
        }
        model.forget("Ended: paused " + forgetAfter.toMinutes() + " minutes with nobody looking.");
    }

    // --- hot code replace (§2h) -----------------------------------------------------------------------

    /** Whether a live session is a running Java program, which can take an edit of its source. FX thread. */
    boolean takesJavaEdits() {
        return sessions.stream().anyMatch(DebugModel::takesJavaEdits);
    }

    /** Whether a live session is loading an edit now. FX thread. */
    boolean replacing() {
        return sessions.stream().anyMatch(DebugModel::replacing);
    }

    /**
     * {@code file} was written by the agent, and jdtls knows it ({@link ProjectServices#javaSourceWritten}): each live session takes it as {@code
     * mode} says ({@link DebugModel#sourceWritten}). FX thread.
     */
    public void sourceWritten(Path file, DapManager.CodeReplaceMode mode) {
        for (DebugModel model : List.copyOf(sessions)) {
            model.sourceWritten(file, mode);
        }
    }

    private void changed(DebugModel model) {
        lastEnded = model.ended() && sessions.contains(model) ? model : null;
        if (!model.ended()) {
            armForgetting(model);
        }
        if (model.ended() && sessions.remove(model)) {
            setup.cap().give();
            DapManager dap = model.manager();
            Platform.runLater(dap::shutdown); // not inside its own callback
            if (sessions.isEmpty()) {
                current.clear(); // the next start reads them afresh
                dropLease();
            }
        }
        notifyWatchers();
        lastEnded = null;
    }

    private void notifyWatchers() {
        for (Runnable w : watchers) {
            try {
                w.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A debug watcher failed", e);
            }
        }
        for (java.util.function.Consumer<FolderDebugger> w : EVERY) {
            try {
                w.accept(this);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A debug watcher failed", e);
            }
        }
    }

    private void holdLease() {
        try {
            lease = setup.keepAlive();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "No lease on " + root + " for its debug session", e);
        }
        unwatchBreakpoints = setup.breakpoints().watch(this::breakpointsChanged);
    }

    private void dropLease() {
        Runnable unwatch = unwatchBreakpoints;
        unwatchBreakpoints = null;
        if (unwatch != null) {
            unwatch.run();
        }
        AutoCloseable held = lease;
        lease = null;
        if (held != null) {
            try {
                held.close();
            } catch (Exception e) {
                LOG.log(Level.WARNING, "Releasing the debug lease on " + root + " failed", e);
            }
        }
    }
}
