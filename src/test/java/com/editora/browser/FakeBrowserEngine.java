package com.editora.browser;

import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;

/** A {@link BrowserEngine} that only counts: starts, closes, the tabs it opened, and a crash on demand. */
public final class FakeBrowserEngine implements BrowserEngine {

    public final AtomicInteger starts = new AtomicInteger();
    /** Every {@link #start} call, the failed ones too. */
    public final AtomicInteger startCalls = new AtomicInteger();

    public final AtomicInteger closes = new AtomicInteger();
    public final List<Tab> opened = new CopyOnWriteArrayList<>();
    final List<ExitListener> exitListeners = new CopyOnWriteArrayList<>();
    volatile boolean running;
    /** Each new run's number, as {@link #run()} gives it. */
    volatile long runs;
    /** Runs at the start of each {@link #openTab} when set: it may throw, as a call failed by a lost socket does. */
    volatile @Nullable Hook onOpen;

    /** Runs at the start of each {@link #close} when set. */
    volatile @Nullable Runnable onClose;

    /** A step a test puts in a call of the engine's. */
    @FunctionalInterface
    interface Hook {
        void run() throws BrowserException;
    }

    volatile int failNextOpens;
    volatile @Nullable BrowserException failStart;

    /** The app's {@link ChatBrowsers} on a fake engine, in place of the real one until {@link #uninstall()}. */
    public static FakeBrowserEngine install() {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers.setAppForTest(new ChatBrowsers(engine, Duration.ofMinutes(10)));
        return engine;
    }

    /** No app browser again. */
    public static void uninstall() {
        ChatBrowsers made = ChatBrowsers.ifMade();
        if (made != null) {
            made.shutdown();
        }
        ChatBrowsers.setAppForTest(null);
    }

    @Override
    public void start() throws BrowserException {
        startCalls.incrementAndGet();
        BrowserException fail = failStart;
        if (fail != null) {
            throw fail;
        }
        starts.incrementAndGet();
        runs++;
        running = true;
    }

    @Override
    public boolean running() {
        return running;
    }

    @Override
    public OptionalLong pid() {
        return running ? OptionalLong.of(4242) : OptionalLong.empty();
    }

    @Override
    public BrowserTab openTab() throws BrowserException {
        Hook hook = onOpen;
        if (hook != null) {
            hook.run();
        }
        if (failNextOpens > 0) {
            failNextOpens--;
            throw new BrowserException(BrowserException.Reason.EXITED, "the socket closed");
        }
        Tab t = new Tab("T" + opened.size());
        opened.add(t);
        return t;
    }

    @Override
    public List<BrowserTab> tabs() {
        return List.copyOf(opened);
    }

    @Override
    public void onExit(ExitListener listener) {
        exitListeners.add(listener);
    }

    @Override
    public long run() {
        return runs;
    }

    @Override
    public void close() {
        Runnable hook = onClose;
        if (hook != null) {
            hook.run();
        }
        closes.incrementAndGet();
        running = false;
        for (Tab t : opened) {
            t.closed = true;
        }
        Await.changed();
    }

    /** The browser crashed. */
    void crash() {
        running = false;
        reportExit(runs);
    }

    /** Run {@code run}'s exit reaches the listeners (on the caller's thread, as the engine's socket thread would). */
    void reportExit(long run) {
        BrowserException why = new BrowserException(BrowserException.Reason.EXITED, "killed by signal 9");
        exitListeners.forEach(l -> l.exited(run, why));
    }

    /** A tab that records its close. */
    public static final class Tab implements BrowserTab {
        final String id;
        volatile boolean closed;

        Tab(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public void navigate(String url, Duration timeout) {}

        @Override
        public String title() {
            return "";
        }

        @Override
        public String url() {
            return "about:blank";
        }

        @Override
        public boolean closed() {
            return closed;
        }

        @Override
        public void close() {
            closed = true;
            Await.changed();
        }
    }
}
