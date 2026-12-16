package com.editora.ui;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

import com.editora.browser.BrowserTab;
import com.editora.browser.ChatBrowsers;
import com.editora.process.ListeningProcess;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import com.editora.web.Browsers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * B2's "Done when" (docs/ade-browser.md): an app from the Running section shows in the Preview pane and can be clicked
 * and typed in, and no frames come while the pane is hidden. Against a real headless Chromium, on a profile in a
 * temporary folder, with the app a local {@link HttpServer}; skipped, with the reason, where none is installed.
 */
@Tag("fx")
class AdePreviewPaneChromeFxTest {

    /**
     * The app: a button over the top half that says it was clicked, a field over the bottom half whose text goes into
     * the title, and, at {@code /spin}, a page that changes every animation frame and counts in its title.
     */
    private static final String APP = """
            <!doctype html><html><head><title>ready</title><style>
            html, body { margin: 0; height: 100%; }
            button { position: absolute; left: 0; top: 0; width: 100%; height: 50%; }
            input { position: absolute; left: 0; top: 50%; width: 100%; height: 50%; font-size: 40px; }
            </style></head><body>
            <button onclick="document.title = 'clicked'">Click</button>
            <input oninput="document.title = 'typed:' + this.value"
                   onkeydown="if (event.key === 'Enter') document.title = 'entered:' + this.value">
            </body></html>""";

    private static final String SPIN = """
            <!doctype html><html><head><title>0</title></head><body><div id=d style="height:100vh"></div><script>
            let n = 0;
            (function tick() { n++; document.title = String(n);
              d.style.background = n % 2 ? '#c33' : '#3c3'; requestAnimationFrame(tick); })();
            </script></body></html>""";

    /** A page that asks for a missing address, then throws, then says "done" in its title. */
    private static final String THROWS = """
            <!doctype html><html><head><title>loading</title></head><body><p>Broken app</p><script>
            fetch('/api/missing').finally(() => {
              setTimeout(() => { throw new Error('boom'); }, 0);
              setTimeout(() => { document.title = 'done'; }, 0);
            });
            </script></body></html>""";

    /** A long page whose scroll goes into its title, for its scrollbar. */
    private static final String LONG = """
            <!doctype html><html><head><title>long</title></head><body style="margin:0; height: 5000px">
            <script>history.scrollRestoration = 'manual'; addEventListener('scroll', () => document.title = 'scrolled:' + scrollY);</script>
            </body></html>""";

    @TempDir
    Path dir;

    private HttpServer server;
    private int port;
    private Stage stage;
    private AdePreviewPane pane;
    private Path folder;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        assumeFalse(Browsers.chromiumPrograms().isEmpty(), "no Chrome, Edge, Chromium, Brave or Vivaldi installed");
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/api/", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] page = (path.equals("/spin")
                            ? SPIN
                            : path.equals("/throws") ? THROWS : path.equals("/long") ? LONG : APP)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
        folder = Files.createDirectories(dir.resolve("app"));
        ChatBrowsers.setAppForTest(null);
        ChatBrowsers.app(dir.resolve("config"), () -> ""); // found as the app would find it
        List<ListeningProcess> app =
                List.of(new ListeningProcess(ProcessHandle.current().pid(), List.of(port), List.of("app"), folder));
        FxTestSupport.runOnFx(() -> {
            pane = new AdePreviewPane(AdePreviewPaneFxTest.host(new CopyOnWriteArrayList<>(), () -> app));
            stage = new Stage();
            stage.setScene(new Scene(pane.view(), 800, 600));
            stage.show();
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (pane != null) {
                pane.dispose();
            }
            if (stage != null) {
                stage.close();
            }
        });
        ChatBrowsers made = ChatBrowsers.ifMade();
        if (made != null) {
            made.shutdown();
        }
        ChatBrowsers.setAppForTest(null);
        if (server != null) {
            server.stop(0);
        }
    }

    /**
     * Waits for the pane's first frame. One full build on a loaded machine timed out here with nothing more said; the
     * same build's {@code ChatBrowsersChromeTest} had a browser start fail with "did not answer on its pipe" (fixed in
     * {@code ChromiumProcess.givesUp}), which would leave this pane with no frame and its reason in the status line. A
     * timeout now says what the pane shows, so the next one names its cause.
     */
    private void firstFrame(String what) throws Exception {
        try {
            FxTestSupport.awaitFxCondition(() -> pane.frames().drawn() > 0, what, java.time.Duration.ofSeconds(60));
        } catch (AssertionError timedOut) {
            String state = FxTestSupport.callOnFx(() -> {
                BrowserTab t = pane.tab();
                return "status \"" + pane.statusText() + "\", empty state " + pane.emptyState() + ", busy "
                        + pane.busy().get() + ", casting " + pane.casting() + ", frames received "
                        + pane.frames().received() + ", drawn " + pane.frames().drawn() + ", tab "
                        + (t == null ? "none" : t.id()) + ", address "
                        + pane.address().getText();
            });
            ChatBrowsers made = ChatBrowsers.ifMade();
            throw new AssertionError(
                    timedOut.getMessage() + "; the pane: " + state + "; the browser "
                            + (made == null ? "not made" : made.running() ? "running" : "not running"),
                    timedOut);
        }
    }

    /** The scene point at ({@code fx}, {@code fy}) of the frame as drawn, each a fraction of its size. */
    private Point2D at(double fx, double fy) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            double w = pane.image().getLayoutBounds().getWidth();
            double h = pane.image().getLayoutBounds().getHeight();
            return pane.page().localToScene(w * fx, h * fy);
        });
    }

    private void click(Point2D p) throws Exception {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            mouse(type, p);
        }
    }

    /** A left-button mouse event at scene point {@code p}, the button held for a press or a drag. */
    private void mouse(javafx.event.EventType<MouseEvent> type, Point2D p) throws Exception {
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                pane.page(),
                new MouseEvent(
                        type,
                        p.getX(),
                        p.getY(),
                        0,
                        0,
                        MouseButton.PRIMARY,
                        1,
                        false,
                        false,
                        false,
                        false,
                        type != MouseEvent.MOUSE_RELEASED,
                        false,
                        false,
                        false,
                        false,
                        false,
                        null)));
    }

    private void type(String text) throws Exception {
        for (char c : text.toCharArray()) {
            FxTestSupport.runOnFx(() -> Event.fireEvent(
                    pane.page(),
                    new KeyEvent(
                            KeyEvent.KEY_TYPED, String.valueOf(c), "", KeyCode.UNDEFINED, false, false, false, false)));
        }
    }

    private void press(KeyCode code) throws Exception {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            FxTestSupport.runOnFx(
                    () -> Event.fireEvent(pane.page(), new KeyEvent(type, "", "", code, false, false, false, false)));
        }
    }

    private static String title(BrowserTab tab) {
        try {
            return tab.title();
        } catch (Exception e) {
            return "";
        }
    }

    /** The /spin page's frame count, its title; -1 while the title is not one. */
    private static int count(BrowserTab tab) {
        try {
            return Integer.parseInt(title(tab));
        } catch (NumberFormatException notYet) {
            return -1;
        }
    }

    @Test
    void anAppFromTheRunningSectionShowsAndCanBeClickedAndTypedInAndHiddenItSendsNoFrames() throws Exception {
        SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
        AdePane.Context chat = new AdePane.Context(new TranscriptModel(), folder, null, record);
        FxTestSupport.runOnFx(() -> pane.followChat(chat));
        FxTestSupport.awaitFxCondition(() -> pane.emptyButtons().size() == 1, "the running app offered");
        FxTestSupport.runOnFx(() -> pane.emptyButtons().getFirst().fire());

        long started = System.nanoTime();
        firstFrame("the app's first frame");
        System.out.println(
                "ADE preview: open to the first frame drawn " + (System.nanoTime() - started) / 1_000_000 + " ms");
        BrowserTab tab = FxTestSupport.callOnFx(pane::tab);
        assertNotNull(tab);
        assertEquals("http://localhost:" + port + "/", tab.url());
        Await.until(() -> title(tab).equals("ready"), "the app loaded");
        FxTestSupport.runOnFx(() -> assertEquals(AdePreviewPane.Empty.NONE, pane.emptyState()));

        click(at(0.5, 0.25));
        Await.until(() -> title(tab).equals("clicked"), "the click reached the button");

        click(at(0.5, 0.75));
        type("héllo");
        Await.until(() -> title(tab).equals("typed:héllo"), "the typing reached the field");
        press(KeyCode.BACK_SPACE);
        Await.until(() -> title(tab).equals("typed:héll"), "Backspace too");
        press(KeyCode.ENTER);
        Await.until(() -> title(tab).equals("entered:héll"), "and Enter");

        // The pane stops its screencast at once, but the stop reaches the tab on the pane's calls thread, which a
        // loaded
        // machine runs late: frames still come until it does. So the calls thread is held busy here, as on a loaded CI
        // runner (where reading the count as the pane stopped flaked), and the count is taken once the stop is through.
        CountDownLatch busy = new CountDownLatch(1);
        pane.onCallsThread(() -> {
            try {
                busy.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        FxTestSupport.runOnFx(() -> pane.follow(null)); // AdePanes hid the pane
        FxTestSupport.awaitFxCondition(() -> !pane.casting(), "the screencast stopped");
        long asHidden = pane.frames().received();
        tab.navigate("http://localhost:" + port + "/spin", AdePreviewPane.LOAD);
        Await.until(() -> pane.frames().received() > asHidden, "frames still come while the stop waits its turn");
        busy.countDown();
        pane.onCallsThread(() -> {}).get(10, TimeUnit.SECONDS); // the stop has reached the tab
        long before = pane.frames().received();
        int first = count(tab);
        Await.until(() -> count(tab) > first + 30, "the hidden page drew 30 more frames");
        assertEquals(before, pane.frames().received(), "no frames while hidden");

        FxTestSupport.runOnFx(() -> pane.followChat(chat)); // shown again
        Await.until(() -> pane.frames().received() > before, "frames again once shown");
        FxTestSupport.awaitFxCondition(
                () -> pane.address().getText().endsWith("/spin"), "the address followed the page while hidden");
        assertTrue(pane.frames().drawn() > 1);
        assertFalse(tab.closed());
    }

    /**
     * The page's scrollbar can be dragged in the pane: a press on its thumb at the frame's right edge, a drag down and
     * a release scroll the page. Before, the drag's moves reached Chromium naming no button, which took them for a
     * hover, and the page stayed put.
     */
    @Test
    void thePagesScrollbarCanBeDragged() throws Exception {
        SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
        AdePane.Context chat = new AdePane.Context(new TranscriptModel(), folder, null, record);
        FxTestSupport.runOnFx(() -> {
            pane.followChat(chat);
            pane.open("localhost:" + port + "/long");
        });
        firstFrame("the long page's first frame");
        BrowserTab tab = FxTestSupport.callOnFx(pane::tab);
        assertNotNull(tab);
        Await.until(() -> title(tab).equals("long"), "the long page loaded");

        double edge = 0.995; // on the classic scrollbar, a few pixels in from the frame's right edge
        mouse(MouseEvent.MOUSE_PRESSED, at(edge, 0.06)); // on its thumb, below the up arrow
        for (double y = 0.1; y <= 0.5; y += 0.05) {
            mouse(MouseEvent.MOUSE_DRAGGED, at(edge, y));
        }
        mouse(MouseEvent.MOUSE_RELEASED, at(edge, 0.5));
        Await.until(() -> title(tab).startsWith("scrolled:"), "the drag scrolled the page");
    }

    /**
     * B4's "Done when": a page's thrown error shows in both the Preview pane's strip and the agent's {@code
     * browser_console}, and its failed request in the strip and {@code browser_network}, for the same chat's tab.
     */
    @Test
    void aPagesThrownErrorShowsInTheStripAndInTheAgentsTools() throws Exception {
        SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
        AdePane.Context chat = new AdePane.Context(new TranscriptModel(), folder, null, record);
        FxTestSupport.runOnFx(() -> {
            pane.followChat(chat);
            pane.open("localhost:" + port + "/throws");
        });
        firstFrame("the page's first frame");
        BrowserTab tab = FxTestSupport.callOnFx(pane::tab);
        assertNotNull(tab);
        Await.until(() -> title(tab).equals("done"), "the page's script ran");

        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 2, "the error and the failed request counted");
        FxTestSupport.runOnFx(() -> pane.console().toggleButton().fire());
        List<AdePreviewConsole.Line> rows =
                FxTestSupport.callOnFx(() -> pane.console().rows());
        assertTrue(rows.stream().anyMatch(r -> r.text().startsWith("Uncaught Error: boom  throws:")), "" + rows);
        assertTrue(rows.stream()
                .anyMatch(r -> r.text().startsWith("GET 404 ") && r.text().endsWith("/api/missing")));

        com.fasterxml.jackson.databind.ObjectMapper m = new com.fasterxml.jackson.databind.ObjectMapper();
        com.editora.browser.BrowserTools tools =
                new com.editora.browser.BrowserTools(() -> java.util.Objects.requireNonNull(ChatBrowsers.ifMade()), m);
        String console = tools.call(record.id(), folder, "browser_console", m.readTree("{}"))
                .path("content")
                .path(0)
                .path("text")
                .asText();
        assertTrue(console.contains("Uncaught Error: boom  at http://localhost:" + port + "/throws"), console);
        assertFalse(console.contains("Recording started"), "the pane had asked already: " + console);
        String network = tools.call(record.id(), folder, "browser_network", m.readTree("{\"failed\":true}"))
                .path("content")
                .path(0)
                .path("text")
                .asText();
        assertTrue(network.contains("GET 404 Not Found http://localhost:" + port + "/api/missing  Fetch"), network);
    }
}
