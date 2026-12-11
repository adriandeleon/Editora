package com.editora.browser;

import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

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
    public volatile @Nullable BrowserException failStart;

    /** The app's {@link ChatBrowsers} on a fake engine, in place of the real one until {@link #uninstall()}. */
    public static FakeBrowserEngine install() {
        FakeBrowserEngine engine = new FakeBrowserEngine();
        ChatBrowsers.setAppForTest(new ChatBrowsers(engine, Duration.ofMinutes(10)));
        return engine;
    }

    /** How many exit listeners {@code browsers} has: what a closed pane left behind. */
    public static int exitListeners(ChatBrowsers browsers) {
        return browsers.exitListenerCount();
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
    public void crash() {
        running = false;
        reportExit(runs);
    }

    /** Run {@code run}'s exit reaches the listeners (on the caller's thread, as the engine's socket thread would). */
    void reportExit(long run) {
        BrowserException why = new BrowserException(BrowserException.Reason.EXITED, "killed by signal 9");
        exitListeners.forEach(l -> l.exited(run, why));
    }

    /** A tab that records what it was asked: pages, input, screencasts; a test sends it frames and navigations. */
    public static final class Tab implements BrowserTab {
        final String id;
        volatile boolean closed;

        /** Every call, in order, as text: {@code navigate http://…}, {@code mouse PRESSED 10,20 LEFT}, … */
        public final List<String> calls = new CopyOnWriteArrayList<>();

        /** The frames shown, by their ack numbers. */
        public final List<Integer> acks = new CopyOnWriteArrayList<>();

        private volatile @Nullable Consumer<Frame> frames;
        private final List<Consumer<String>> navigated = new CopyOnWriteArrayList<>();
        public volatile String url = "about:blank";
        public volatile String selected = "";

        /** What {@link #navigate} throws next, once. */
        public volatile @Nullable BrowserException failNavigate;

        Tab(String id) {
            this.id = id;
        }

        private void record(String call) {
            calls.add(call);
            Await.changed();
        }

        /** Whether a screencast runs. */
        public boolean casting() {
            return frames != null;
        }

        /** Sends {@code frame} as the browser would; false when no screencast runs. */
        public boolean send(Frame frame) {
            Consumer<Frame> to = frames;
            if (to == null) {
                return false;
            }
            to.accept(frame);
            return true;
        }

        /** The page moved to {@code to}, as a click in it would. */
        public void moveTo(String to) {
            url = to;
            navigated.forEach(l -> l.accept(to));
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public void navigate(String to, Duration timeout) throws BrowserException {
            record("navigate " + to);
            BrowserException fail = failNavigate;
            if (fail != null) {
                failNavigate = null;
                throw fail;
            }
            moveTo(to);
        }

        @Override
        public String title() {
            return "";
        }

        @Override
        public String url() {
            return url;
        }

        @Override
        public boolean closed() {
            return closed;
        }

        @Override
        public void close() {
            closed = true;
            frames = null;
            Await.changed();
        }

        @Override
        public boolean go(int delta) {
            record("go " + delta);
            return true;
        }

        @Override
        public void reload() {
            record("reload");
        }

        @Override
        public void viewport(int width, int height, boolean mobile) {
            record("viewport " + width + "x" + height + (mobile ? " mobile" : ""));
        }

        @Override
        public void screencast(int maxWidth, int maxHeight, Consumer<Frame> to) {
            frames = to;
            record("screencast " + maxWidth + "x" + maxHeight);
        }

        @Override
        public void stopScreencast() {
            if (frames != null) {
                frames = null;
                record("stopScreencast");
            }
        }

        @Override
        public void frameShown(int ack) {
            acks.add(ack);
            Await.changed();
        }

        @Override
        public void mouse(MouseEvent e) {
            record("mouse " + e.action() + " " + Math.round(e.x()) + "," + Math.round(e.y()) + " " + e.button() + " "
                    + e.clicks() + " " + e.modifiers());
        }

        @Override
        public void wheel(double x, double y, double dx, double dy, int modifiers) {
            record("wheel " + Math.round(x) + "," + Math.round(y) + " " + Math.round(dx) + "," + Math.round(dy));
        }

        @Override
        public void key(KeyEvent e) {
            record("key " + (e.down() ? "down " : "up ") + e.key() + " " + e.code() + " " + e.keyCode() + " ["
                    + e.text() + "] " + e.modifiers());
        }

        @Override
        public void insertText(String text) {
            record("insert " + text);
        }

        @Override
        public void compose(String text, int selectionStart, int selectionEnd) {
            record("compose " + text + " " + selectionStart + "-" + selectionEnd);
        }

        @Override
        public String selection() {
            return selected;
        }

        @Override
        public Runnable onNavigated(Consumer<String> listener) {
            navigated.add(listener);
            return () -> navigated.remove(listener);
        }
    }
}
