package com.editora.browser;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.testkit.Await;
import com.editora.web.Browsers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * The ADE's browser against a real headless Chromium (Chrome, Edge, Chromium, Brave or Vivaldi, whichever is found
 * first), on a profile in a temporary folder, with pages from a local {@link HttpServer}: a page's title, two chats'
 * separate tabs, a chat's tab closed with it, no process left after the end, the idle end, and a new browser after a
 * kill. Skipped, with the reason, where no such browser is installed (CI's Linux runners have Chrome).
 */
class ChatBrowsersChromeTest {

    private static final Duration LOAD = Duration.ofSeconds(30);

    /** A page that changes every animation frame, so a screencast always has a frame to send. */
    private static final String SPIN = """
            <!doctype html><html><body style="margin:0"><div id=d style="height:100vh"></div><script>
            let n = 0; (function tick() { d.style.background = n++ % 2 ? '#c33' : '#3c3';
              requestAnimationFrame(tick); })();
            </script></body></html>""";

    /** A field over the whole page whose text, and the page's width, go into the title; a wheel scrolls it. */
    private static final String FORM = """
            <!doctype html><html><head><title>form</title><style>
            body { margin: 0; height: 3000px; } input { position: fixed; inset: 0; width: 100%; height: 100%; }
            </style></head><body><input id=f value="pick me"
              oninput="document.title = 'typed:' + this.value"
              onkeydown="if (event.key === 'ArrowLeft') document.title = 'left'">
            <script>history.scrollRestoration = 'manual'; addEventListener('scroll', () => document.title = 'scrolled:' + scrollY);</script>
            </body></html>""";

    /** A long page whose scroll goes into the title, for its scrollbar. */
    private static final String LONG = """
            <!doctype html><html><head><title>long</title></head><body style="margin:0; height: 5000px">
            <script>history.scrollRestoration = 'manual'; addEventListener('scroll', () => document.title = 'scrolled:' + scrollY);</script>
            </body></html>""";

    @TempDir
    Path dir;

    private HttpServer server;
    private String base;
    private ChatBrowsers browsers;
    private final CountDownLatch slowImage = new CountDownLatch(1);

    @BeforeEach
    void setUp() throws IOException {
        assumeFalse(Browsers.chromiumPrograms().isEmpty(), "no Chrome, Edge, Chromium, Brave or Vivaldi installed");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor()); // a slow image holds only its own request
        server.createContext("/slow.png", exchange -> {
            try {
                slowImage.await(); // released by tearDown
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.createContext("/spin", exchange -> {
            byte[] page = SPIN.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.createContext("/form", exchange -> {
            byte[] page = FORM.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.createContext("/long", exchange -> {
            byte[] page = LONG.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String name = path.length() > 1 ? path.substring(1) : "home";
            String img = name.equals("slowpage") ? "<img src='/slow.png'>" : "";
            byte[] page = ("<!doctype html><html><head><title>Page " + name + "</title></head><body><h1>" + name
                            + "</h1>" + img + "</body></html>")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        browsers = new ChatBrowsers(engine(), ChatBrowsers.IDLE);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        if (browsers != null) {
            List<ProcessHandle> tree = tree();
            browsers.shutdown();
            awaitGone(tree);
        }
        slowImage.countDown();
        if (server != null) {
            server.stop(0);
        }
    }

    private CdpEngine engine() {
        return new CdpEngine(
                () -> ChromiumProcess.program("", Browsers::chromiumPrograms, Files::isExecutable),
                dir.resolve("profile"),
                CdpEngine.CALL_TIMEOUT);
    }

    @Test
    void aChatsTabOpensALocalPageAndReadsItsTitle() throws Exception {
        long started = System.nanoTime();
        BrowserTab tab = browsers.tab("chat-a");
        tab.navigate(base + "first", LOAD);
        long firstPageMs = (System.nanoTime() - started) / 1_000_000;
        System.out.println("ADE browser: start to the first page " + firstPageMs + " ms");
        assertEquals("Page first", tab.title());
        assertEquals(base + "first", tab.url());
        assertTrue(Files.isDirectory(dir.resolve("profile")), "the profile is the one asked for");

        tab.navigate(base + "second", LOAD);
        assertEquals("Page second", tab.title(), "the second navigation waits for its own load");
        tab.navigate(base + "second#part", LOAD);
        assertEquals(base + "second#part", tab.url(), "a fragment loads nothing and still returns");
    }

    @Test
    void aPageThatCannotLoadSaysWhy() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        int closedPort;
        try (java.net.ServerSocket s = new java.net.ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = s.getLocalPort();
        }
        BrowserException e =
                assertThrows(BrowserException.class, () -> tab.navigate("http://127.0.0.1:" + closedPort + "/", LOAD));
        assertEquals(BrowserException.Reason.PAGE_FAILED, e.reason());
        assertTrue(e.detail().contains("ERR_CONNECTION_REFUSED"), e.detail());
    }

    @Test
    void twoChatsHaveSeparateTabsAndAnEndedChatsTabCloses() throws Exception {
        BrowserTab a = browsers.tab("chat-a");
        BrowserTab b = browsers.tab("chat-b");
        assertNotEquals(a.id(), b.id());
        a.navigate(base + "alpha", LOAD);
        b.navigate(base + "beta", LOAD);
        assertEquals("Page alpha", a.title());
        assertEquals("Page beta", b.title(), "one chat's page does not move the other's");

        browsers.close("chat-a");
        Await.until(() -> !listed(a.id()), "chat-a's target closed");
        assertTrue(listed(b.id()), "chat-b's tab stays");
        assertTrue(a.closed());
        assertEquals("Page beta", b.title());
    }

    @Test
    void theEndLeavesNoProcessOfTheBrowsersTree() throws Exception {
        browsers.tab("chat-a").navigate(base + "x", LOAD);
        browsers.tab("chat-b").navigate(base + "y", LOAD);
        long pid = browsers.engine().pid().orElseThrow();
        List<ProcessHandle> tree = tree();
        assertTrue(tree.size() > 1, "the browser and its helpers: " + tree.size());

        browsers.shutdown();
        awaitGone(tree);
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "the browser itself");
        assertFalse(browsers.running());
    }

    @Test
    void anIdleBrowserEndsAndTheNextUseStartsItAgain() throws Exception {
        browsers.shutdown();
        AtomicLong now = new AtomicLong();
        browsers = new ChatBrowsers(engine(), ChatBrowsers.IDLE, now::get);
        browsers.tab("chat-a").navigate(base + "x", LOAD);
        List<ProcessHandle> tree = tree();
        now.addAndGet(ChatBrowsers.IDLE.toNanos()); // ten minutes with no use
        browsers.idleCheck();
        assertFalse(browsers.running());
        awaitGone(tree);

        BrowserTab again = browsers.tab("chat-a");
        again.navigate(base + "back", LOAD);
        assertEquals("Page back", again.title());
    }

    @Test
    void aKilledBrowserIsReportedAndTheNextUseStartsANewOne() throws Exception {
        List<BrowserException> heard = new CopyOnWriteArrayList<>();
        browsers.engine().onExit((run, e) -> {
            throw new IllegalStateException("a failing listener does not stop the others");
        });
        browsers.onExit(e -> {
            heard.add(e);
            Await.changed();
        });
        BrowserTab before = browsers.tab("chat-a");
        before.navigate(base + "x", LOAD);
        long pid = browsers.engine().pid().orElseThrow();
        List<ProcessHandle> tree = tree();

        ProcessHandle.of(pid).orElseThrow().destroyForcibly();
        Await.until(() -> !heard.isEmpty(), "the exit is noticed");
        assertEquals(BrowserException.Reason.EXITED, heard.get(0).reason());
        assertTrue(before.closed(), "its tabs went with it");
        awaitGone(tree); // the helpers it left are ended too

        BrowserTab after = browsers.tab("chat-a");
        assertNotEquals(pid, browsers.engine().pid().orElseThrow(), "a new browser");
        after.navigate(base + "again", LOAD);
        assertEquals("Page again", after.title());
    }

    @Test
    void aPageThatDoesNotFinishLoadingTimesOutWithItsTitleShown() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        tab.navigate(base + "x", LOAD); // the tab's renderer is up: the budget below is the slow page's alone
        // Its image never comes, so it never loads however long the wait. The wait need only outlast the navigation's
        // commit: 800 ms did not on a loaded two-core Windows machine (Page.navigate had no answer in 800 ms).
        BrowserException e =
                assertThrows(BrowserException.class, () -> tab.navigate(base + "slowpage", Duration.ofSeconds(3)));
        assertEquals(BrowserException.Reason.TIMEOUT, e.reason());
        assertTrue(e.detail().contains("did not finish loading"), e.detail());
        assertEquals("Page slowpage", tab.title(), "the page is there; an image is still coming");
    }

    /**
     * Review of #2278: a navigation waiting for its load waited its whole timeout when its session detached, its target
     * was destroyed or the browser's socket was lost. Each now ends the wait at once, with EXITED.
     */
    @Test
    void aWaitingNavigationEndsAtOnceWhenItsTabOrTheBrowserGoes() throws Exception {
        CdpTab detached = (CdpTab) browsers.tab("chat-a");
        String session = detached.session();
        assertExitedSoon(detached, () -> {
            ObjectNode which = new ObjectMapper().createObjectNode().put("sessionId", session);
            ((CdpEngine) browsers.engine()).call(null, "Target.detachFromTarget", which);
        });
        assertEquals("Page home", load(detached), "a detached tab attaches again on its next call");

        CdpTab destroyed = (CdpTab) browsers.tab("chat-b");
        assertExitedSoon(destroyed, () -> {
            ObjectNode which = new ObjectMapper().createObjectNode().put("targetId", destroyed.id());
            ((CdpEngine) browsers.engine()).call(null, "Target.closeTarget", which);
        });

        CdpTab lost = (CdpTab) browsers.tab("chat-c");
        long pid = browsers.engine().pid().orElseThrow();
        assertExitedSoon(lost, () -> ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly));
    }

    /**
     * As a navigation's wait: a click's wait for the page it started (B3's {@code watch}) ends at once when the browser
     * goes, not after its 30 s load limit.
     */
    @Test
    void anActionsWaitForItsPageEndsAtOnceWhenTheBrowserGoes() throws Exception {
        CdpTab tab = (CdpTab) browsers.tab("chat-a");
        tab.navigate(base, LOAD);
        try (BrowserTab.Watch watch = tab.watch()) {
            ObjectNode go = new ObjectMapper().createObjectNode().put("url", base + "slowpage");
            ((CdpEngine) browsers.engine()).call(tab.session(), "Page.navigate", go); // as a click on a link would
            CompletableFuture<Boolean> settled = CompletableFuture.supplyAsync(() -> {
                try {
                    return watch.settle(Duration.ofSeconds(5), Duration.ofSeconds(60));
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            });
            Await.until(() -> titleOf(tab).equals("Page slowpage"), "the page is there, its image still coming");
            long pid = browsers.engine().pid().orElseThrow();
            long t0 = System.nanoTime();
            ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
            assertTrue(settled.get(10, TimeUnit.SECONDS), "it had started");
            assertTrue(Duration.ofNanos(System.nanoTime() - t0).toSeconds() < 5, "at once, not at the load limit");
        }
    }

    private String load(BrowserTab tab) throws BrowserException {
        tab.navigate(base, LOAD);
        return tab.title();
    }

    /** {@code tab} waits on a page whose image never comes; {@code end} makes it go: the wait ends with EXITED, soon. */
    private void assertExitedSoon(CdpTab tab, ThrowingStep end) throws Exception {
        CompletableFuture<BrowserException> wait = CompletableFuture.supplyAsync(() -> {
            try {
                tab.navigate(base + "slowpage", Duration.ofSeconds(60));
                return null;
            } catch (BrowserException e) {
                return e;
            }
        });
        Await.until(() -> titleOf(tab).equals("Page slowpage"), "the page is there, its image still coming");
        long t0 = System.nanoTime();
        end.run();
        BrowserException e = wait.get(10, TimeUnit.SECONDS);
        assertTrue(e != null && e.reason() == BrowserException.Reason.EXITED, String.valueOf(e));
        assertTrue(Duration.ofNanos(System.nanoTime() - t0).toSeconds() < 5, "at once, not at the timeout");
    }

    private static String titleOf(BrowserTab tab) {
        try {
            return tab.title();
        } catch (BrowserException e) {
            return "";
        }
    }

    @FunctionalInterface
    private interface ThrowingStep {
        void run() throws Exception;
    }

    /**
     * Review of #2278: a real browser's command line names its profile, so its watchdog ends it when Editora ends (its
     * stdin closed here by hand, as the OS closes it when the JVM dies), with every process of its tree. On the port
     * only, since D7: a piped browser ends with its pipe ({@code CdpPipeChromeTest}).
     */
    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "no watchdog on Windows")
    void theWatchdogEndsARealBrowserWhenEditoraEnds() throws Exception {
        String program = ChromiumProcess.program("", Browsers::chromiumPrograms, Files::isExecutable);
        ChromiumProcess chrome = ChromiumProcess.start(
                program, dir.resolve("watched"), Duration.ofSeconds(20), ChromiumProcess.Transport.PORT);
        List<ProcessHandle> tree = chrome.process().toHandle().descendants().toList();
        Process watchdog = chrome.watchdog();
        assertTrue(watchdog != null);
        watchdog.getOutputStream().close();
        assertTrue(chrome.process().waitFor(10, TimeUnit.SECONDS), "the browser ended with Editora");
        awaitGone(tree);
    }

    @Test
    void aClosedTabRefusesAndClosesOnce() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        browsers.engine().start(); // running already: nothing happens
        tab.close();
        tab.close();
        assertTrue(tab.closed());
        assertEquals(
                BrowserException.Reason.EXITED,
                assertThrows(BrowserException.class, () -> tab.navigate(base, LOAD))
                        .reason());
        assertEquals(
                BrowserException.Reason.EXITED,
                assertThrows(BrowserException.class, tab::title).reason());

        BrowserTab other = browsers.tab("chat-b");
        browsers.shutdown();
        other.close(); // the browser went first: closed either way, nothing thrown
        assertEquals(
                BrowserException.Reason.EXITED,
                assertThrows(BrowserException.class, () -> browsers.engine().openTab())
                        .reason(),
                "nothing to open a tab in");
    }

    @Test
    void theBrowserListsItsTabs() throws Exception {
        BrowserTab a = browsers.tab("chat-a");
        List<String> ids = browsers.engine().tabs().stream().map(BrowserTab::id).toList();
        assertTrue(ids.contains(a.id()), ids.toString());
    }

    private boolean listed(String targetId) {
        try {
            return browsers.engine().tabs().stream().anyMatch(t -> t.id().equals(targetId));
        } catch (BrowserException e) {
            return false;
        }
    }

    @Test
    void theScreencastInputAndHistoryOfATabWorkOnARealPage() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        List<String> heard = new CopyOnWriteArrayList<>();
        Runnable stopHearing = tab.onNavigated(heard::add);
        tab.navigate(base + "first", LOAD);
        tab.navigate(base + "form", LOAD);
        Await.until(() -> heard.contains(base + "form"), "the navigation heard");

        tab.viewport(400, 300, false);
        List<BrowserTab.Frame> frames = new CopyOnWriteArrayList<>();
        tab.screencast(400, 300, frames::add);
        Await.until(() -> !frames.isEmpty(), "a frame", LOAD);
        BrowserTab.Frame frame = frames.getFirst();
        assertEquals(400, frame.pageWidth(), 1, "the page laid out at the size asked for");
        assertTrue(frame.jpeg().length > 100 && (frame.jpeg()[0] & 0xff) == 0xff, "a JPEG");
        tab.frameShown(frame.ack());

        tab.mouse(new BrowserTab.MouseEvent(BrowserTab.MouseAction.MOVED, 200, 150, BrowserTab.Button.NONE, 0, 0, 0));
        for (BrowserTab.MouseAction a : List.of(BrowserTab.MouseAction.PRESSED, BrowserTab.MouseAction.RELEASED)) {
            tab.mouse(new BrowserTab.MouseEvent(a, 200, 150, BrowserTab.Button.LEFT, 1, 3, 0)); // a triple click
        }
        Await.until(() -> quietly(tab::selection).equals("pick me"), "the triple click selected the field's text");
        tab.insertText("new");
        Await.until(() -> quietly(tab::title).equals("typed:new"), "the text replaced the field's");
        tab.compose("か", 1, 1);
        Await.until(() -> quietly(tab::title).equals("typed:newか"), "a composition shows in the field");
        tab.insertText("日");
        Await.until(() -> quietly(tab::title).equals("typed:new日"), "and is committed");
        tab.key(new BrowserTab.KeyEvent(true, "!", "Digit1", 49, "!", BrowserTab.SHIFT));
        tab.key(new BrowserTab.KeyEvent(false, "!", "Digit1", 49, "", BrowserTab.SHIFT));
        Await.until(() -> quietly(tab::title).equals("typed:new日!"), "a typed key");
        tab.key(new BrowserTab.KeyEvent(true, "ArrowLeft", "ArrowLeft", 37, "", 0));
        tab.key(new BrowserTab.KeyEvent(false, "ArrowLeft", "ArrowLeft", 37, "", 0));
        Await.until(() -> quietly(tab::title).equals("left"), "a raw key");
        tab.wheel(200, 150, 0, 400, 0);
        Await.until(() -> quietly(tab::title).startsWith("scrolled:"), "the wheel scrolled the page");

        tab.stopScreencast();
        tab.stopScreencast(); // twice is nothing
        int seen = frames.size();
        tab.reload();
        Await.until(() -> quietly(tab::title).equals("form"), "reloaded");
        assertEquals(seen, frames.size(), "no frames after the stop");

        assertTrue(tab.go(-1), "back");
        Await.until(() -> quietly(tab::url).equals(base + "first"), "back to the first page");
        assertTrue(tab.go(1), "forward");
        Await.until(() -> quietly(tab::url).equals(base + "form"), "forward again");
        assertFalse(tab.go(1), "nothing further");
        tab.navigate(base + "form#part", LOAD);
        Await.until(() -> heard.contains(base + "form#part"), "a move within the page heard");
        tab.viewport(0, 0, false); // the size cleared
        stopHearing.run();
        int heardBefore = heard.size();
        tab.navigate(base + "second", LOAD);
        assertEquals(heardBefore, heard.size(), "no longer heard");
        tab.close();
        tab.stopScreencast(); // a closed tab: nothing, and no throw
        tab.frameShown(1);
    }

    /**
     * The page's scrollbar follows a drag sent as the preview sends it: a press on the thumb, moves that name no button
     * but hold the left one, a release. Before, Chromium took those moves for a hover and the page never scrolled.
     */
    @Test
    void aDragOfThePagesScrollbarScrollsIt() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        tab.navigate(base + "long", LOAD);
        tab.viewport(400, 300, false);
        Await.until(() -> quietly(tab::title).equals("long"), "the long page");
        double x = 395; // on the classic scrollbar at the right edge, over its thumb at the top
        tab.mouse(new BrowserTab.MouseEvent(BrowserTab.MouseAction.MOVED, x, 20, BrowserTab.Button.NONE, 0, 0, 0));
        tab.mouse(new BrowserTab.MouseEvent(BrowserTab.MouseAction.PRESSED, x, 20, BrowserTab.Button.LEFT, 1, 1, 0));
        for (int y = 40; y <= 200; y += 20) {
            tab.mouse(new BrowserTab.MouseEvent(BrowserTab.MouseAction.MOVED, x, y, BrowserTab.Button.NONE, 1, 0, 0));
        }
        tab.mouse(new BrowserTab.MouseEvent(BrowserTab.MouseAction.RELEASED, x, 200, BrowserTab.Button.LEFT, 0, 1, 0));
        Await.until(() -> quietly(tab::title).startsWith("scrolled:"), "the drag scrolled the page");
        tab.close();
    }

    /**
     * A frame its consumer never acknowledged does not stop the tab's next screencast, after a stop or a restart at a
     * new size: the browser counts unacknowledged frames across both and ignores a late acknowledgement, so the tab
     * acknowledges them first. Before, a hidden and shown pane, or a resized one, could get no frame again.
     */
    @Test
    void aFrameNeverAcknowledgedDoesNotStopTheNextScreencast() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        tab.navigate(base + "spin", LOAD);
        for (int round = 0; round < 5; round++) {
            List<BrowserTab.Frame> ignored = new CopyOnWriteArrayList<>();
            tab.screencast(400, 300, ignored::add); // a consumer that never acknowledges
            Await.until(() -> !ignored.isEmpty(), "a frame, round " + round, LOAD);
            if (round % 2 == 0) {
                tab.stopScreencast(); // hidden
            } // else restarted at once, as a resize does
            List<BrowserTab.Frame> drawn = new CopyOnWriteArrayList<>();
            tab.screencast(300 + round, 200, f -> {
                drawn.add(f);
                tab.frameShown(f.ack());
            });
            Await.until(() -> drawn.size() > 3, "frames go on, round " + round, LOAD);
            tab.frameShown(ignored.getFirst().ack()); // late, and nothing
        }
        tab.stopScreencast();
    }

    /**
     * Found by D7's port-against-pipe benchmark: closing the engine while frames came deadlocked. {@code close} held the
     * engine's lock while it marked the tabs closed, which takes a tab's frame lock; the connection's thread held the
     * frame lock while it acknowledged a frame, which took the engine's lock. A tab's frame work no longer waits for it.
     */
    @Test
    void aTabsFrameWorkNeverWaitsForTheEnginesLock() throws Exception {
        BrowserTab tab = browsers.tab("chat-a");
        tab.navigate(base + "spin", LOAD);
        List<BrowserTab.Frame> held = new CopyOnWriteArrayList<>();
        tab.screencast(400, 300, held::add); // never acknowledged: the stop acknowledges them under the frame lock
        Await.until(() -> !held.isEmpty(), "a frame", LOAD);
        Thread stop = Thread.ofPlatform().start(tab::stopScreencast);
        synchronized (browsers.engine()) { // as close() holds it
            stop.join(10_000);
            assertFalse(stop.isAlive(), "the stop acknowledged its frames without the engine's lock");
        }
        stop.join();
    }

    /** What {@code read} gives, or "" while the browser cannot say. */
    private interface Read {
        String get() throws BrowserException;
    }

    private static String quietly(Read read) {
        try {
            return read.get();
        } catch (BrowserException e) {
            return "";
        }
    }

    /** The running browser and every process under it. */
    private List<ProcessHandle> tree() {
        return browsers.engine().pid().stream()
                .boxed()
                .flatMap(pid -> ProcessHandle.of(pid).stream())
                .flatMap(root -> java.util.stream.Stream.concat(java.util.stream.Stream.of(root), root.descendants()))
                .toList();
    }

    private static void awaitGone(List<ProcessHandle> tree) throws InterruptedException {
        Await.until(
                () -> tree.stream().noneMatch(ProcessHandle::isAlive),
                "no process of the browser's tree left (" + tree.size() + " at the start)",
                Duration.ofSeconds(30));
    }
}
