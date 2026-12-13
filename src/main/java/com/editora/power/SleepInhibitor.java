package com.editora.power;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;

/**
 * Asks the OS to keep the machine from sleeping while {@link #hold held}: a logind inhibitor lock on Linux
 * ({@link LinuxSleepLock}), an IOKit power assertion on macOS ({@link MacSleepLock}) and
 * {@code SetThreadExecutionState} on Windows ({@link WindowsSleepLock}).
 *
 * <p>Every OS call runs on one long-lived daemon thread, {@value #THREAD}: Windows keeps the state per thread, so the
 * thread that asked must stay alive while it holds, and a D-Bus round trip has no place on the FX thread. The calls
 * are bound on first use, so startup pays nothing. A call that fails never reaches the caller: the first failure is
 * logged once at INFO, later ones at FINE, and the machine is simply not held. Without the calls (no logind in a
 * container or WSL, native access refused) the inhibitor does nothing.
 */
public final class SleepInhibitor {

    private static final Logger LOG = Logger.getLogger(SleepInhibitor.class.getName());

    /** A system property: {@code off} holds nothing (the tests set it, so no test keeps the developer's machine up). */
    public static final String PROPERTY = "editora.keepAwake";

    /** The name of the thread that makes every OS call. */
    static final String THREAD = "editora-keep-awake";

    /** One OS's way to hold the machine awake. Called on the inhibitor's thread only. */
    interface Lock {
        /** Takes the hold; throws when the OS refuses or the service is missing. */
        void acquire() throws Exception;

        /** Lets the hold go. */
        void release() throws Exception;
    }

    /** Binds an OS's calls; throws when they are missing or native access is refused. */
    @FunctionalInterface
    interface Binder {
        Lock bind() throws Exception;
    }

    private final String platform;
    private final Binder binder;
    private final Executor thread;

    // The inhibitor thread's state.
    private @Nullable Lock lock;
    private boolean unbound;
    private boolean held;
    private boolean logged;

    SleepInhibitor(String platform, Binder binder, Executor thread) {
        this.platform = platform;
        this.binder = binder;
        this.thread = thread;
    }

    /** The inhibitor for the OS this run behaves as ({@link Os#current}), or one that does nothing when off. */
    public static SleepInhibitor forCurrentOs() {
        if ("off".equals(System.getProperty(PROPERTY))) {
            return new SleepInhibitor("none", () -> NOTHING, Runnable::run);
        }
        return forOs(Os.current());
    }

    /** The inhibitor for {@code os}, on a thread of its own. */
    static SleepInhibitor forOs(Os.Kind os) {
        return switch (os) {
            case LINUX -> onItsThread("logind", LinuxSleepLock::bind);
            case MAC -> onItsThread("IOKit", MacSleepLock::bind);
            case WINDOWS -> onItsThread("kernel32", WindowsSleepLock::bind);
        };
    }

    /** An inhibitor over {@code binder}'s calls, made on a thread of its own ({@link #newThread}). */
    static SleepInhibitor onItsThread(String platform, Binder binder) {
        return new SleepInhibitor(platform, binder, newThread());
    }

    /**
     * The one thread every call of an inhibitor runs on. It starts with the first call and never times out, so a
     * Windows hold stays with it.
     */
    private static ExecutorService newThread() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, THREAD);
            t.setDaemon(true);
            return t;
        });
    }

    /** What this inhibitor asks: {@code logind}, {@code IOKit}, {@code kernel32}, or {@code none}. */
    public String platform() {
        return platform;
    }

    /** Holds the machine awake, or lets it go. Returns at once; the OS call runs on the inhibitor's thread. */
    public void hold(boolean awake) {
        thread.execute(() -> apply(awake));
    }

    private void apply(boolean awake) {
        if (awake == held) {
            return;
        }
        if (!awake) {
            held = false;
            Lock bound = lock;
            if (bound != null) {
                try {
                    bound.release();
                } catch (Exception | LinkageError e) {
                    failed("could not release the hold", e);
                }
            }
            return;
        }
        Lock bound = bind();
        if (bound == null) {
            return;
        }
        try {
            bound.acquire();
            held = true;
        } catch (Exception | LinkageError e) {
            failed("the OS did not grant the hold", e);
        }
    }

    private @Nullable Lock bind() {
        Lock bound = lock;
        if (bound != null || unbound) {
            return bound;
        }
        try {
            bound = binder.bind();
            lock = bound;
            return bound;
        } catch (Exception | LinkageError e) {
            // A missing library, an unexpected platform, or IllegalCallerException when native access is denied.
            unbound = true;
            failed("the OS calls are unavailable, so nothing keeps the machine awake", e);
            return null;
        }
    }

    private void failed(String what, Throwable e) {
        Level level = logged ? Level.FINE : Level.INFO;
        logged = true;
        LOG.log(level, "Keep awake (" + platform + "): " + what + ": " + e, e);
    }

    /** Whether the OS hold is taken now. For tests: call after {@link #drain}. */
    boolean held() {
        return held;
    }

    /** Waits until every call asked so far has run. For tests. */
    void drain() throws InterruptedException, ExecutionException, TimeoutException {
        CompletableFuture.runAsync(() -> {}, thread).get(30, TimeUnit.SECONDS);
    }

    private static final Lock NOTHING = new Lock() {
        @Override
        public void acquire() {}

        @Override
        public void release() {}
    };
}
