package com.editora.dap;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.http.CapturedResponses;
import com.editora.http.HttpClientService;
import com.editora.http.HttpExchange;
import com.editora.http.HttpFile;
import com.editora.http.HttpScripts;
import com.editora.http.HttpTests;
import com.editora.http.NodeResponseScripts;
import com.editora.http.ResponseScripts;
import com.editora.http.RunEnvironment;
import com.editora.http.SecretGate;
import com.editora.i18n.Messages;
import com.editora.process.ProcessRunner;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Debug Request end to end with the real vscode-js-debug and Node (skipped without them): a script waits on its
 * inspector, Editora's debugger attaches, stops on a breakpoint in an inline {@code > {% %}} block — at its line of the
 * {@code .http} file, the locals readable — and then in a handler file, and the request's result arrives once the
 * scripts are resumed.
 */
@Tag("fx")
class DebugScriptsIntegrationTest {

    private record Stop(String reason, List<DapModels.StackFrameInfo> frames) {}

    private HttpServer server;
    private HttpClientService svc;
    private DapManager manager;

    @BeforeAll
    static void bootFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyRunning) {
            // another test booted it
        }
        Platform.setImplicitExit(false);
        Messages.init("en");
    }

    @AfterEach
    void stop() throws Exception {
        debuggedPastTimeout(null);
        if (manager != null) {
            DapManager m = manager;
            CountDownLatch done = new CountDownLatch(1);
            Platform.runLater(() -> {
                m.shutdown();
                done.countDown();
            });
            done.await(10, TimeUnit.SECONDS);
        }
        if (svc != null) {
            svc.shutdown();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void aBreakpointInTheHttpFileAndOneInAHandlerFileBothStop(@TempDir Path tmp) throws Exception {
        List<String> unguarded = new CopyOnWriteArrayList<>();
        HttpExchange ex = debugRun(tmp, null, unguarded);
        int[] v = NodeResponseScripts.version(
                ProcessRunner.resolveExecutable(List.of("node")).get(0));
        boolean keepsModel = HttpScripts.guardFor(v) == HttpScripts.Guard.NONE || HttpScripts.allowsInspector(v);
        String told = keepsModel ? "null" : "v" + v[0] + "." + v[1] + "." + v[2];
        assertEquals(List.of(told, told), unguarded);
        if (keepsModel) {
            assertTrue(ex.result().warnings().isEmpty(), ex.result().warnings().toString());
        }
    }

    @Test
    void anOlderNodeIsDebuggedWithoutItsPermissionModelAndSaysSo(@TempDir Path tmp) throws Exception {
        assumeTrue(!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"), "a sh stand-in");
        String real = ProcessRunner.resolveExecutable(List.of("node")).get(0);
        // A Node that says it is 22.23.2 (no --allow-inspector there) and runs the real one otherwise.
        Path fake = tmp.resolve("bin").resolve("node");
        Files.createDirectories(fake.getParent());
        Files.writeString(
                fake,
                "#!/bin/sh\nif [ \"$1\" = \"--version\" ]; then echo v22.23.2; exit 0; fi\nexec \"" + real
                        + "\" \"$@\"\n");
        assertTrue(fake.toFile().setExecutable(true));
        List<String> unguarded = new CopyOnWriteArrayList<>();
        HttpExchange ex = debugRun(tmp.resolve("run"), fake.toString(), unguarded);
        assertEquals(List.of("v22.23.2", "v22.23.2"), unguarded, "the debugger is told, for each script");
        assertTrue(
                ex.result().warnings().stream().anyMatch(w -> w.contains("Node.js v22.23.2 cannot let a debugger in")),
                ex.result().warnings().toString());
    }

    /** Whether {@code stop}'s top frame is at 0-based {@code line} of {@code file} (a real path). */
    private static boolean isAt(Stop stop, Path file, int line) throws IOException {
        DapModels.StackFrameInfo top =
                stop.frames().isEmpty() ? null : stop.frames().get(0);
        return top != null && top.file() != null && file.equals(top.file().toRealPath()) && top.line() == line;
    }

    /**
     * Where the run stopped instead of at a breakpoint ({@code stop}; null: nowhere) and, the run resumed to its end,
     * what its scripts reported. A script whose Node.js died says so with its exit code. That was this test's flake
     * (2026-12-12): Node.js 24 died on a V8 check (SIGTRAP, exit code 133) when vscode-js-debug's evaluates raced the
     * {@code --inspect-brk} break on start, so the inline script never reached its breakpoint and the run stopped first
     * in {@code check.js}, which read as breakpoints hit in the wrong order.
     */
    private String missed(
            @Nullable Stop stop, AtomicBoolean draining, CountDownLatch done, AtomicReference<List<HttpExchange>> got)
            throws InterruptedException {
        String where = stop == null || stop.frames().isEmpty()
                ? "no stop"
                : "stopped at " + stop.frames().get(0).file() + ":"
                        + stop.frames().get(0).line();
        draining.set(true);
        Platform.runLater(manager::resume);
        if (!done.await(30, TimeUnit.SECONDS)) {
            return where + "; the run did not finish";
        }
        HttpTests tests = got.get().get(0).result().tests();
        return where + "; the scripts reported: " + tests;
    }

    /**
     * Sets the engine's package-private test seam {@code NodeResponseScripts.debuggedPastTimeoutForTest} (run once when
     * a debugged script outlives the timeout an undebugged one is stopped at). It lives in the editora-http library
     * now, out of this package's reach at compile time; the tests run on the class path, where reflection reaches it.
     */
    private static void debuggedPastTimeout(Runnable seam) throws ReflectiveOperationException {
        Field f = NodeResponseScripts.class.getDeclaredField("debuggedPastTimeoutForTest");
        f.setAccessible(true);
        f.set(null, seam);
    }

    /**
     * Debug Request of a request with an inline handler and a handler file, each with a breakpoint, on {@code node}
     * (null: the one on the PATH): both stop, at their files and lines, and the result arrives once resumed. What each
     * script's debugger was told of its Node ({@code unguardedNode}) is added to {@code unguarded}.
     */
    private HttpExchange debugRun(Path tmp, String node, List<String> unguarded) throws Exception {
        Path home = Path.of(System.getProperty("user.home"));
        assumeTrue(DebugAdapterLocator.locateJsDebugServer("", home).isPresent(), "needs vscode-js-debug");
        Files.createDirectories(tmp);
        Path dir = Files.createDirectories(tmp.resolve("api")).toRealPath();
        Path cache = Files.createDirectories(tmp.resolve("cache"));

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            byte[] b = "{\"id\":7}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();

        Path httpFile = dir.resolve("api.http");
        String text = "### one\nGET http://127.0.0.1:" + server.getAddress().getPort() + "/x\n\n> {%\n"
                + "  const id = response.body.id;\n" // line 4 (0-based)
                + "  const twice = id * 2;\n" // line 5: the breakpoint
                + "  client.test('id', () => client.assert(twice === 14));\n%}\n> ./check.js\n";
        Files.writeString(httpFile, text);
        Path check = dir.resolve("check.js");
        Files.writeString(check, "const seen = response.status;\nclient.log('status', seen);\n"); // breakpoint: line 1

        manager = new DapManager(null);
        BlockingQueue<Stop> stops = new LinkedBlockingQueue<>();
        AtomicBoolean draining = new AtomicBoolean();
        List<String> errors = new CopyOnWriteArrayList<>();
        manager.setListener(new DapManager.Listener() {
            @Override
            public void onState(DapManager.State state) {}

            @Override
            public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {
                if (draining.get()) {
                    manager.resume(); // a failure is being reported: the run goes on to its end (FX thread)
                    return;
                }
                stops.add(new Stop(reason, frames));
            }

            @Override
            public void onOutput(String text, String category) {}

            @Override
            public void onError(String message) {
                errors.add(message);
            }
        });
        manager.setBreakpointsSupplier(() -> List.of(
                new DapModels.FileBreakpoints(httpFile, List.of(new DapModels.LineBreakpoint(5, null, null))),
                new DapModels.FileBreakpoints(check, List.of(new DapModels.LineBreakpoint(1, null, null)))));
        CompletableFuture<Boolean> detected = new CompletableFuture<>();
        Platform.runLater(() -> {
            manager.configure(true, "", false, "", true, "");
            manager.detectJs(detected::complete);
        });
        assumeTrue(detected.get(60, TimeUnit.SECONDS), "needs node on the PATH");

        List<String> labels = new CopyOnWriteArrayList<>();
        NodeResponseScripts.Debugger debugger = (port, label, shim, unguardedNode) -> {
            labels.add(label);
            unguarded.add(String.valueOf(unguardedNode));
            Platform.runLater(() -> manager.startJsAttach(
                    port, label, shim.getParent(), List.of(shim.toString(), "<node_internals>/**")));
        };
        ResponseScripts scripts = new NodeResponseScripts(
                new NodeResponseScripts.Settings(
                        true, node == null ? "node" : node, Duration.ofSeconds(5), cache, debugger),
                new NodeResponseScripts.Trust() {
                    @Override
                    public SecretGate.Verdict allowRun(BooleanSupplier cancelled) {
                        return SecretGate.Verdict.ALLOWED;
                    }

                    @Override
                    public boolean isTrusted(Path file) {
                        return true;
                    }
                },
                httpFile,
                dir);
        CountDownLatch pastTimeout = new CountDownLatch(1);
        debuggedPastTimeout(pastTimeout::countDown);
        svc = new HttpClientService();
        AtomicReference<List<HttpExchange>> got = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        svc.runAll(
                HttpFile.parse(text).stream().map(HttpFile::parseRequest).toList(),
                RunEnvironment.of(Map.of()),
                dir,
                new CapturedResponses(),
                SecretGate.UNCHECKED,
                scripts,
                null,
                all -> {
                    got.set(all);
                    done.countDown();
                });

        Stop inline = stops.poll(60, TimeUnit.SECONDS);
        if (inline == null || !isAt(inline, httpFile, 5)) {
            fail("the .http breakpoint (line 5) never hit: " + missed(inline, draining, done, got) + "; errors: "
                    + errors);
        }
        // Past the 5 s timeout: a paused script is not stopped. The launch says when its timeout has passed.
        assertTrue(pastTimeout.await(30, TimeUnit.SECONDS), "the script's timeout passed while it was paused");
        Platform.runLater(manager::resume);

        Stop inFile = stops.poll(60, TimeUnit.SECONDS);
        if (inFile == null || !isAt(inFile, check.toRealPath(), 1)) {
            fail("the handler file's breakpoint (line 1) never hit: " + missed(inFile, draining, done, got)
                    + "; errors: " + errors);
        }
        Platform.runLater(manager::resume);

        assertTrue(done.await(60, TimeUnit.SECONDS), "the run finishes once the scripts are resumed");
        HttpTests tests = got.get().get(0).result().tests();
        assertEquals(1, tests.passed(), tests.toString());
        assertEquals(List.of("status 200"), tests.log());
        assertEquals(List.of("Response handler of one", "Response handler of one"), labels);
        return got.get().get(0);
    }
}
