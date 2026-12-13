package com.editora.browser;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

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

    /**
     * While set and not yet counted down, a tab opened from now on has its {@link Tab#navigate} load the page and then
     * wait for it before returning: the page is there, but its caller hears that the load ended late, as a thread a
     * busy machine has not run yet would.
     */
    public volatile @Nullable CountDownLatch holdLoadEnds;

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

    /** How many listeners hear {@code browsers}' driving: what a closed pane left behind. */
    public static int drivingListeners(ChatBrowsers browsers) {
        return browsers.drivingListenerCount();
    }

    /** {@code log} heard an error {@code text}, as a page's uncaught exception (tests outside this package). */
    public static void error(PageLog log, String text) {
        log.message(System.currentTimeMillis(), PageLog.Level.ERROR, text, "", List.of());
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
        t.loadEnds = holdLoadEnds;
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

        /**
         * Where the next pages {@link #navigate}d to redirect, as their server would answer: a place the guard stops
         * fails the navigation as the browser's does ({@code net::ERR_ABORTED}); null: none.
         */
        public volatile @Nullable String redirectTo;

        /** Where the page goes by itself once {@link #navigate} loaded it (a script), through the guard; null: none. */
        public volatile @Nullable String afterLoad;

        /** Whether a {@link #watch}'s settle waits until its thread is interrupted (a click's wait the user stops). */
        public volatile boolean hangSettle;

        /** Whether {@link #navigate} waits until its thread is interrupted (a call the user stops). */
        public volatile boolean hangNavigate;

        /** What {@link #onNavigated} waits for before it adds its listener (a slow connection); null: none. */
        public volatile @Nullable CountDownLatch holdOnNavigated;

        /** Whether {@link #onNavigated} was called (it may still wait on {@link #holdOnNavigated}). */
        public volatile boolean navigatedAsked;

        /** What a {@link #navigate} that loaded its page waits for before it returns (the engine's holdLoadEnds). */
        volatile @Nullable CountDownLatch loadEnds;

        /** The page's elements, for {@link #elements}; the boxes of those that have one; the password fields. */
        public volatile List<Element> elements = List.of();

        public final Map<Integer, Rect> boxes = new ConcurrentHashMap<>();
        public final Set<Integer> passwords = ConcurrentHashMap.newKeySet();

        /** What a mouse release does to the page (a click's effect), or null. */
        public volatile @Nullable Runnable onRelease;

        /** The guard's rule and listener, once {@link #guard} was called. */
        public volatile @Nullable Predicate<String> allowed;

        private volatile @Nullable Consumer<String> blocked;

        /** The tab's console and network, as {@link #log} gives it once asked; a test records into it. */
        public final PageLog pageLog = new PageLog();

        private volatile boolean logOn;
        private double clock;

        Tab(String id) {
            this.id = id;
        }

        /** The page logged {@code text} at {@code level} ({@code error}, {@code warning}, {@code log}, …). */
        public void console(String level, String text) {
            pageLog.message(System.currentTimeMillis(), PageLog.level(level), text, url, List.of());
        }

        /** As {@link #console(String, String)}, thrown at {@code where} ({@code url:line:column}). */
        public void console(String level, String text, String where) {
            pageLog.message(System.currentTimeMillis(), PageLog.level(level), text, where, List.of());
        }

        /**
         * The page asked for {@code target} with {@code method}, answered {@code status} in 12 ms (0: not yet, {@link
         * #answer} later). Returns the request's id.
         */
        public synchronized String request(String method, String target, int status) {
            String id = "r" + (clock += 1);
            pageLog.sent(id, System.currentTimeMillis(), clock, method, target, "Fetch", List.of(), false);
            if (status > 0) {
                answer(id, status);
            }
            return id;
        }

        /** Request {@code id}, sent at its time on the fake clock, is answered {@code status} 12 ms later. */
        public synchronized void answer(String id, int status) {
            double sent = Double.parseDouble(id.substring(1));
            pageLog.responded(id, status, "", List.of());
            pageLog.finished(id, sent + 0.012);
        }

        /** The page asked for {@code target}, which failed with {@code error}. */
        public synchronized void failedRequest(String target, String error) {
            String id = "r" + (clock += 1);
            pageLog.sent(id, System.currentTimeMillis(), clock, "GET", target, "Fetch", List.of(), false);
            pageLog.failed(id, error, false, clock + 0.001);
        }

        /** The main frame loads a new document at {@code target}: the strip's page starts again. */
        public synchronized void newPage(String target) {
            String id = "d" + (clock += 1);
            pageLog.sent(id, System.currentTimeMillis(), clock, "GET", target, "Document", List.of(), true);
            pageLog.responded(id, 200, "OK", List.of());
            pageLog.finished(id, clock + 0.002);
            moveTo(target);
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
            if (hangNavigate) {
                try {
                    new java.util.concurrent.CountDownLatch(1).await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new BrowserException(BrowserException.Reason.TIMEOUT, to + ": interrupted", e);
                }
            }
            BrowserException fail = failNavigate;
            if (fail != null) {
                failNavigate = null;
                throw fail;
            }
            String redirect = redirectTo;
            if (redirect != null) {
                Predicate<String> rule = allowed;
                if (rule != null && !rule.test(redirect)) {
                    tryToGo(redirect); // stopped, and the guard's listener hears it
                    throw new BrowserException(BrowserException.Reason.PAGE_FAILED, to + ": net::ERR_ABORTED");
                }
                moveTo(redirect);
                return;
            }
            moveTo(to);
            String then = afterLoad;
            if (then != null) {
                tryToGo(then);
            }
            CountDownLatch held = loadEnds;
            if (held != null) {
                try {
                    held.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new BrowserException(BrowserException.Reason.TIMEOUT, to + ": interrupted", e);
                }
            }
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
        public void colorScheme(@Nullable String scheme) {
            colorScheme = scheme;
            record("colorScheme " + (scheme == null ? "system" : scheme));
        }

        private volatile @Nullable String colorScheme;

        @Override
        public @Nullable String colorScheme() {
            return colorScheme;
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
            Runnable effect = onRelease;
            if (e.action() == MouseAction.RELEASED && effect != null) {
                effect.run();
            }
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
        public Runnable onNavigated(Consumer<String> listener) throws BrowserException {
            navigatedAsked = true;
            CountDownLatch hold = holdOnNavigated;
            if (hold != null) {
                try {
                    hold.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new BrowserException(BrowserException.Reason.TIMEOUT, "onNavigated: interrupted", e);
                }
            }
            navigated.add(listener);
            return () -> navigated.remove(listener);
        }

        /** The page tried to go to {@code to}: the guard lets it, or stops it as the browser's would. */
        public void tryToGo(String to) {
            Predicate<String> rule = allowed;
            Consumer<String> told = blocked;
            if (rule != null && !rule.test(to)) {
                if (told != null) {
                    told.accept(to);
                }
                return;
            }
            moveTo(to);
        }

        @Override
        public List<Element> elements() {
            record("elements");
            return elements;
        }

        @Override
        public @Nullable Rect scrollTo(int ref) {
            record("scrollTo " + ref);
            return boxes.get(ref);
        }

        @Override
        public boolean focus(int ref) {
            record("focus " + ref);
            return boxes.containsKey(ref);
        }

        @Override
        public boolean password(int ref) {
            return passwords.contains(ref);
        }

        @Override
        public boolean selectAll(int ref) {
            record("selectAll " + ref);
            return boxes.containsKey(ref);
        }

        @Override
        public Picture screenshot(@Nullable Rect clip, int maxSide) {
            record("screenshot " + (clip == null ? "page" : Math.round(clip.width()) + "x" + Math.round(clip.height()))
                    + " " + maxSide);
            return new Picture(new byte[] {(byte) 0x89, 'P', 'N', 'G'}, 1, 1);
        }

        @Override
        public void guard(Predicate<String> rule, Consumer<String> stopped) {
            boolean first = allowed == null;
            allowed = rule;
            blocked = stopped;
            if (first) {
                record("guard");
            }
        }

        @Override
        public PageLog log() {
            if (!logOn) {
                logOn = true;
                record("log");
            }
            return pageLog;
        }

        @Override
        public @Nullable PageLog loggedSoFar() {
            return logOn ? pageLog : null;
        }

        @Override
        public Watch watch() {
            return new Watch() {
                @Override
                public boolean settle(Duration start, Duration load) throws InterruptedException {
                    if (hangSettle) {
                        new java.util.concurrent.CountDownLatch(1).await();
                    }
                    return false;
                }

                @Override
                public void close() {}
            };
        }
    }
}
