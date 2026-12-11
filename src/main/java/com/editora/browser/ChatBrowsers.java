package com.editora.browser;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The app's one browser and each chat's tab in it (docs/ade-browser.md, "One tab per chat"). The browser starts on
 * the first {@link #tab}, not before: nothing here runs at launch, nor when the ADE opens. A chat's tab is made on its
 * first use and closed when the chat is archived, released or deleted ({@link #chatEnded}). The browser ends when the
 * last ADE window closes ({@link #endAll}), after {@link #IDLE} with no use, and with the app (its process is tracked
 * by {@code ProcessRegistry}). A browser that crashed or was killed is reported ({@link #onExit}) and started again by
 * the next use.
 *
 * <p>{@link #tab} blocks while the browser starts, so it is never called on the FX thread; {@link #chatEnded} and
 * {@link #endAll} do not block, and may be.
 */
public final class ChatBrowsers {

    private static final Logger LOG = Logger.getLogger(ChatBrowsers.class.getName());

    /** How long the browser stays with no use before it ends. */
    public static final Duration IDLE = Duration.ofMinutes(10);

    /** The app's one, made by the first use; null until then. */
    private static volatile @Nullable ChatBrowsers app;

    /**
     * The app's browser, made now when it is the first use: the program named in Settings ({@code programSetting},
     * blank to find one) on the profile under {@code configDir}. Starts no process; {@link #tab} does.
     */
    public static ChatBrowsers app(Path configDir, Supplier<String> programSetting) {
        ChatBrowsers made = app;
        if (made != null) {
            return made;
        }
        synchronized (ChatBrowsers.class) {
            made = app;
            if (made == null) {
                made = new ChatBrowsers(new CdpEngine(configDir, programSetting), IDLE);
                app = made;
            }
            return made;
        }
    }

    /** TEST SEAM: {@code browsers} as the app's (a fake engine's), or none again. */
    public static void setAppForTest(@Nullable ChatBrowsers browsers) {
        app = browsers;
    }

    /** The app's browser when something has used it; null before. Loads and starts nothing. */
    public static @Nullable ChatBrowsers ifMade() {
        return app;
    }

    /**
     * Chat {@code chatId} was archived, released or deleted: its tab, if it has one, closes. Does nothing when no chat
     * ever used the browser. Does not block.
     */
    public static void chatEnded(String chatId) {
        ChatBrowsers made = app;
        if (made != null) {
            made.close(chatId);
        }
    }

    /** The last ADE window closed: the browser ends. The next use starts it again. Does not block. */
    public static void endAll() {
        ChatBrowsers made = app;
        if (made != null) {
            made.run(made::shutdown);
        }
    }

    private final BrowserEngine engine;
    private final Duration idle;
    private final LongSupplier clock;

    /** Whether the idle check runs by itself; not with a test's clock. */
    private final boolean timer;
    /** One thread for the idle timer and the closes that must not block the caller. Daemon: it never holds the app. */
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ade-browser");
        t.setDaemon(true);
        return t;
    });

    private final List<Consumer<BrowserException>> exitListeners = new CopyOnWriteArrayList<>();

    private final Map<String, BrowserTab> tabs = new HashMap<>(); // guarded by this
    private long lastUse; // the clock's nanoseconds, guarded by this
    private @Nullable ScheduledFuture<?> idleCheck; // guarded by this
    private volatile @Nullable BrowserException lastExit;

    ChatBrowsers(BrowserEngine engine, Duration idle) {
        this(engine, idle, System::nanoTime, true);
    }

    /**
     * {@code clock} in nanoseconds (tests), with no idle timer: the test calls {@link #idleCheck} itself. A timer on
     * real time over a clock that does not move would fire again and again 1 ns apart, and end the browser behind the
     * test's back.
     */
    ChatBrowsers(BrowserEngine engine, Duration idle, LongSupplier clock) {
        this(engine, idle, clock, false);
    }

    private ChatBrowsers(BrowserEngine engine, Duration idle, LongSupplier clock, boolean timer) {
        this.engine = engine;
        this.idle = idle;
        this.clock = clock;
        this.timer = timer;
        engine.onExit(this::exited);
    }

    /**
     * Chat {@code chatId}'s tab: the browser started when it is not running (again, after a crash or the idle end),
     * the tab made when the chat has none or its tab was closed. Counts as a use for the idle timer. Blocks.
     */
    public BrowserTab tab(String chatId) throws BrowserException {
        synchronized (this) {
            used();
            boolean wasRunning = engine.running();
            BrowserTab tab;
            try {
                tab = tabOf(chatId);
            } catch (BrowserException e) {
                if (e.reason() != BrowserException.Reason.EXITED || !wasRunning) {
                    throw e; // a start that failed is not tried twice (it can take START_WAIT each time)
                }
                // It went between the check and the call (a kill not yet noticed): once more, on a new browser.
                engine.close();
                tabs.clear();
                tab = tabOf(chatId);
            }
            used(); // the idle wait counts from a ready tab, not from before a slow start
            return tab;
        }
    }

    /** Something used the browser (a frame drawn, a tool called): the idle timer starts again. */
    public synchronized void touch() {
        used();
    }

    /** Whether the browser is running now. */
    public boolean running() {
        return engine.running();
    }

    /** The engine (tests, and the measurements in docs/ade-browser.md). */
    BrowserEngine engine() {
        return engine;
    }

    /** Whether chat {@code chatId} has an open tab now. */
    public synchronized boolean hasTab(String chatId) {
        BrowserTab t = tabs.get(chatId);
        return t != null && !t.closed();
    }

    /** Why the browser last exited on its own (a crash, a kill), or null: for the Preview pane's empty state. */
    public @Nullable BrowserException lastExit() {
        return lastExit;
    }

    /**
     * {@code listener} hears each exit the app did not ask for, on the engine's thread, until the returned stop runs.
     * The browser lives as long as the app: a listener of a window or a pane must be stopped when that closes.
     */
    public Runnable onExit(Consumer<BrowserException> listener) {
        exitListeners.add(listener);
        return () -> exitListeners.remove(listener);
    }

    /** How many listeners hear the exits (tests). */
    int exitListenerCount() {
        return exitListeners.size();
    }

    /** Closes chat {@code chatId}'s tab, off the caller's thread. */
    void close(String chatId) {
        // On the worker, never the caller's thread: a start in progress holds the lock for seconds (the FX thread
        // calls).
        run(() -> {
            BrowserTab t;
            synchronized (this) {
                t = tabs.remove(chatId);
            }
            if (t != null) {
                t.close();
            }
        });
    }

    /**
     * Ends the browser and forgets every tab. Waits for a start in progress to finish first, so it is called off the FX
     * thread; {@link #endAll} is the FX thread's. The engine closes under the lock, so a {@link #tab} that comes
     * meanwhile waits and starts a new browser, never gets a tab of the one ending.
     */
    public void shutdown() {
        synchronized (this) {
            tabs.clear();
            cancelIdle();
            engine.close();
        }
    }

    // --- inside ------------------------------------------------------------------------------------------------------

    private BrowserTab tabOf(String chatId) throws BrowserException {
        if (!engine.running()) {
            tabs.clear();
            engine.start();
        }
        BrowserTab t = tabs.get(chatId);
        if (t == null || t.closed()) {
            t = engine.openTab();
            tabs.put(chatId, t);
        }
        return t;
    }

    private void used() {
        lastUse = clock.getAsLong();
        if (idleCheck == null) {
            idleCheck = schedule(idle.toNanos());
        }
    }

    /**
     * The idle timer ran out: the browser ends unless it was used since, in which case the timer is set again. Ends it
     * under the lock, as {@link #shutdown} does.
     */
    void idleCheck() {
        synchronized (this) {
            idleCheck = null;
            long unused = clock.getAsLong() - lastUse;
            if (unused < idle.toNanos()) {
                idleCheck = schedule(idle.toNanos() - unused);
                return;
            }
            tabs.clear();
            LOG.log(Level.FINE, "ADE browser: idle for {0}, ending it", idle);
            engine.close();
        }
    }

    private @Nullable ScheduledFuture<?> schedule(long nanos) {
        if (!timer) {
            return null;
        }
        try {
            return worker.schedule(this::idleCheck, Math.max(1, nanos), TimeUnit.NANOSECONDS);
        } catch (RejectedExecutionException shuttingDown) {
            return null;
        }
    }

    /** Whether an idle check is set to run (tests). */
    synchronized boolean timerSet() {
        return idleCheck != null;
    }

    private void cancelIdle() {
        ScheduledFuture<?> check = idleCheck;
        idleCheck = null;
        if (check != null) {
            check.cancel(false);
        }
    }

    /**
     * Run {@code run} of the browser exited on its own. Ignored when a newer run started since: the exit was noticed
     * while a {@link #tab} that held the lock started the browser again (its call failed first), and the tabs, the idle
     * timer and {@link #lastExit} are the new run's.
     */
    private void exited(long run, BrowserException why) {
        synchronized (this) {
            if (run != engine.run()) {
                LOG.log(Level.FINE, "ADE browser: run {0} exited after a new one started", run);
                return;
            }
            lastExit = why;
            tabs.clear();
            cancelIdle();
        }
        for (Consumer<BrowserException> l : exitListeners) {
            try {
                l.accept(why);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "ADE browser: an exit listener failed", e);
            }
        }
    }

    private void run(Runnable work) {
        try {
            worker.execute(work);
        } catch (RejectedExecutionException shuttingDown) {
            work.run();
        }
    }
}
