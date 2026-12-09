package com.editora.dap;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.debug.StackFrame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DapClient}'s transport: requests must not be written on the thread that issues them (Resume, Step,
 * evaluate and the variables requests come from the FX thread), must still arrive in order and with the
 * final {@code disconnect}, and a stop must not fetch a whole runaway stack.
 */
class DapClientTransportTest {

    private static final DapClient.Host NO_HOST = new DapClient.Host() {
        @Override
        public void onStopped(int threadId, String reason) {}

        @Override
        public void onContinued() {}

        @Override
        public void onOutput(String text, String category) {}

        @Override
        public void onTerminated() {}

        @Override
        public void onError(String message) {}
    };

    /**
     * A session disposed while {@link DapClient#connectStreams} wires it (the session stopped, the window closed, as
     * JvmAttachFxTest's teardown can): the shut-down executor refuses the transport's watcher. That is a cancellation,
     * as a dispose before the wiring is, not a "Failed to wire" warning with a RejectedExecutionException's stack.
     */
    @Test
    void aSessionDisposedWhileItsStreamsAreWiredIsCancelledWithoutAWarning() throws Exception {
        DapClient client = new DapClient(NO_HOST);
        PipedOutputStream adapterSide = new PipedOutputStream();
        PipedInputStream fromAdapter = new PipedInputStream(adapterSide);
        AtomicBoolean closed = new AtomicBoolean();
        List<LogRecord> warnings = new CopyOnWriteArrayList<>();
        Logger log = Logger.getLogger(DapClient.class.getName());
        Handler capture = new Handler() {
            @Override
            public void publish(LogRecord r) {
                if (r.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(r);
                }
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        log.addHandler(capture);
        try {
            client.setBeforeWatchForTest(client::dispose);
            CompletableFuture<?> connected =
                    client.connectStreams(fromAdapter, OutputStream.nullOutputStream(), () -> closed.set(true), "test");
            // A cancellation, as a dispose before the wiring gives (get throws it as it is, not wrapped).
            assertThrows(
                    CancellationException.class, () -> connected.get(10, TimeUnit.SECONDS), "cancelled, not failed");
            assertEquals(List.of(), warnings.stream().map(LogRecord::getMessage).toList());
            assertTrue(closed.get(), "the transport is closed with the session");
        } finally {
            log.removeHandler(capture);
            client.dispose();
            adapterSide.close();
        }
    }

    /**
     * An adapter that accepted the connection and then reads nothing — paused in its own debugger, or
     * wedged. 32 MB of requests is more than the loopback socket buffers hold, so a write made on the
     * calling thread blocks part-way through and never returns.
     */
    @Test
    void requestsToAnAdapterThatIsNotReadingDoNotBlockTheCaller() throws Exception {
        try (ServerSocket deaf = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            List<Socket> accepted = new ArrayList<>();
            Thread acceptor = new Thread(() -> {
                try {
                    accepted.add(deaf.accept()); // accepted, and never read from
                } catch (IOException ignored) {
                    // the test closed the listener
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            DapClient client = new DapClient(NO_HOST);
            String expression = "x".repeat(100_000);
            try {
                assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
                    client.connect(deaf.getLocalPort(), "test"); // sends initialize; nobody answers
                    for (int i = 0; i < 320; i++) {
                        client.evaluate(expression, 1, "repl");
                    }
                    client.resume(1);
                });
            } finally {
                // Bounded too: the queued disconnect is given a moment, not the adapter's whole silence.
                assertTimeoutPreemptively(Duration.ofSeconds(30), client::dispose);
                for (Socket socket : accepted) {
                    socket.close();
                }
            }
        }
    }

    /** dispose() closes the socket right after {@code disconnect}; the request must be on the wire first. */
    @Test
    void disposeStillDeliversDisconnectBeforeClosingTheSocket() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();

            client.dispose();

            session.awaitRequest("disconnect");
        }
    }

    /**
     * A session that must end its program before disconnecting (Flutter: disconnect alone leaves the app on its
     * device) is asked to terminate by the dispose that waits, too, and quitting waits for the one that does not
     * (LSP/DAP review 2026-12-06, D13).
     */
    @Test
    void bothDisposesTerminateFirstWhenAsked() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            client.setTerminateFirst(true);

            client.dispose();

            session.awaitRequest("disconnect");
            int terminate = session.requests.indexOf("terminate");
            assertTrue(
                    terminate >= 0 && terminate < session.requests.indexOf("disconnect"), session.requests.toString());
        }
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            client.setTerminateFirst(true);

            client.disposeInBackground();

            assertTrue(
                    com.editora.process.ProcessRegistryTestHooks.awaitCleanups(10_000),
                    "quitting waits for the terminate and disconnect under way");
            int terminate = session.requests.indexOf("terminate");
            assertTrue(
                    terminate >= 0 && terminate < session.requests.indexOf("disconnect"), session.requests.toString());
        }
    }

    /** Requests issued back to back arrive in the order they were issued. */
    @Test
    void requestsArriveInTheOrderTheyWereIssued() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            // The handshake is not over when launch() answers: the adapter sends `initialized` on its own
            // thread and the client replies with configurationDone from its reader thread. Counted before
            // that reply lands, it would turn up among the requests below.
            session.awaitRequest("configurationDone");
            int before = session.requests.size();

            List<CompletableFuture<?>> sent = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                sent.add(client.next(1));
                sent.add(client.threads());
                sent.add(client.stackTrace(1));
            }
            CompletableFuture.allOf(sent.toArray(new CompletableFuture[0])).get(20, TimeUnit.SECONDS);

            List<String> received = List.copyOf(session.requests.subList(before, session.requests.size()));
            List<String> expected = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                expected.addAll(List.of("next", "threads", "stackTrace"));
            }
            assertEquals(expected, received);
            client.dispose();
        }
    }

    // --- stack traces ----------------------------------------------------------------------------------

    private static List<StackFrame> deepStack(int depth) {
        List<StackFrame> frames = new ArrayList<>(depth);
        for (int i = 0; i < depth; i++) {
            StackFrame frame = new StackFrame();
            frame.setId(i + 1);
            frame.setName("recurse");
            frame.setLine(10);
            frames.add(frame);
        }
        return frames;
    }

    /** A runaway recursion: each stop and each step used to fetch and map every one of its frames. */
    @Test
    void aStopFetchesOnlyTheInnermostFramesFromAnAdapterThatPages() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            adapter.delayedStackTraceLoading = true;
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            session.frames = deepStack(20_000);

            var frames = client.stackTrace(1).get(10, TimeUnit.SECONDS);

            var request = session.stackTraceRequests.get(session.stackTraceRequests.size() - 1);
            assertEquals(0, request.getStartFrame());
            assertEquals(DapClient.STACK_FRAME_LIMIT, request.getLevels());
            assertEquals(DapClient.STACK_FRAME_LIMIT, frames.size(), "not all 20,000");
            assertEquals(1, frames.get(0).id(), "the innermost frame comes first");
            client.dispose();
        }
    }

    /** A stop asks for the top of the stack, and the rest when the Call Stack's "more frames" row asks (D3). */
    @Test
    void aStopAsksForTheTopFramesAndTheRestOnlyWhenAsked() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            adapter.delayedStackTraceLoading = true;
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            session.frames = deepStack(300);

            var top = client.stackPage(1, true, 0, DapClient.FIRST_FRAMES).get(10, TimeUnit.SECONDS);
            assertEquals(DapClient.FIRST_FRAMES, top.frames().size());
            assertEquals(300, top.depth());
            assertEquals(true, top.more());
            var rest = client.stackPage(1, true, top.frames().size(), DapClient.STACK_FRAME_LIMIT)
                    .get(10, TimeUnit.SECONDS);
            var request = session.stackTraceRequests.get(session.stackTraceRequests.size() - 1);
            assertEquals(DapClient.FIRST_FRAMES, request.getStartFrame());
            assertEquals(250, rest.frames().size());
            assertEquals(DapClient.FIRST_FRAMES + 1, rest.frames().get(0).id(), "the frames below the first ones");
            assertEquals(false, rest.more());
            client.dispose();
        }
    }

    /** An adapter that sends every frame whatever it is asked: nothing more to ask for, and still capped. */
    @Test
    void anAdapterThatDoesNotPageHasNoMoreFramesToAskFor() throws Exception {
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            session.frames = deepStack(1_500);

            var page = client.stackPage(1, true, 0, DapClient.FIRST_FRAMES).get(10, TimeUnit.SECONDS);
            assertEquals(DapClient.STACK_FRAME_LIMIT, page.frames().size());
            assertEquals(false, page.more());
            client.dispose();
        }
    }

    @Test
    void aPageWithoutATotalMayHaveMoreBelowItWhenFull() {
        List<DapModels.StackFrameInfo> fifty = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            fifty.add(new DapModels.StackFrameInfo(i, "f", null, 0, 0));
        }
        assertEquals(true, DapClient.page(0, 50, 50, fifty, null).more());
        assertEquals(false, DapClient.page(0, 60, 50, fifty, null).more(), "fewer than asked: all of it");
        assertEquals(false, DapClient.page(0, 50, 50, fifty, 50).more());
        assertEquals(true, DapClient.page(0, 50, 50, fifty, 0).more(), "0: an unknown total");
        assertEquals(120, DapClient.page(0, 50, 50, fifty, 120).depth());
    }

    /** Without the capability the arguments are not the adapter's to honour: ask as before. */
    @Test
    void anAdapterThatDoesNotAdvertisePagingIsStillAskedForAWindowAndCapped() throws Exception {
        // java-debug pages without saying so: it must still be asked for a window (D4), and an adapter that
        // sends everything anyway is cut to the innermost frames.
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            session.frames = deepStack(1_500);

            var frames = client.stackTrace(1).get(10, TimeUnit.SECONDS);

            var request = session.stackTraceRequests.get(session.stackTraceRequests.size() - 1);
            assertEquals(DapClient.STACK_FRAME_LIMIT, request.getLevels());
            assertEquals(0, request.getStartFrame());
            assertEquals(DapClient.STACK_FRAME_LIMIT, frames.size());
            assertEquals(1, frames.get(0).id(), "the innermost frames are kept");
            client.dispose();
        }
    }

    /**
     * Ending a session closes its socket under the DAP reader, which lsp4j logged at INFO with a stack trace —
     * and Editora's Debug Log records INFO, so every Stop and every closed window added a
     * {@code SocketException: Socket closed} trace there. The reader of a disposed session now ends quietly.
     */
    @Test
    void disposingASessionLogsNoStreamClosedTrace() throws Exception {
        Logger lsp4j = Logger.getLogger("org.eclipse.lsp4j.jsonrpc.json.StreamMessageProducer");
        List<LogRecord> records = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        lsp4j.addHandler(handler);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            DapClient client = new DapClient(NO_HOST);
            client.connect(adapter.port(), "test").get(10, TimeUnit.SECONDS);
            client.launch(Map.of("type", "test", "request", "launch")).get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();
            assertTrue(session.configured.await(10, TimeUnit.SECONDS));

            client.dispose();

            // The reader has ended once no client session thread is still reading.
            assertTrue(
                    Await.holdsWithin(() -> !clientReaderAlive() || !records.isEmpty(), Duration.ofSeconds(10)),
                    "the client's DAP reader never ended");
            assertTrue(
                    records.isEmpty(),
                    () -> "lsp4j logged the stream close: "
                            + records.stream().map(LogRecord::getMessage).toList());
        } finally {
            lsp4j.removeHandler(handler);
        }
    }

    /** Whether a {@code dap-session} thread is still in lsp4j's read loop. */
    private static boolean clientReaderAlive() {
        for (var entry : Thread.getAllStackTraces().entrySet()) {
            if (!entry.getKey().getName().equals("dap-session")) {
                continue;
            }
            for (StackTraceElement frame : entry.getValue()) {
                if (frame.getClassName().endsWith("StreamMessageProducer")
                        && frame.getMethodName().equals("listen")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Against java-debug's order — {@code initialized} only once the launch has created the session, and
     * configuration refused before that — the handshake still installs the breakpoints and finishes.
     */
    @Test
    void theHandshakeConfiguresAJavaDebugSessionOnceItsLaunchHasCreatedIt() throws Exception {
        try (FakeDebugAdapter adapter = FakeDebugAdapter.javaDebug()) {
            adapter.sessionBreakpointAnswer = args ->
                    List.of(FakeDebugAdapter.Session.breakpoint(1, true, args.getBreakpoints()[0].getLine(), null));
            DapClient client = new DapClient(NO_HOST);
            client.setBreakpoints(List.of(new DapModels.FileBreakpoints(
                    Path.of("/work/App.java").toAbsolutePath(), List.of(new DapModels.LineBreakpoint(4, null, null)))));
            client.setExceptionFilters(List.of("uncaught"));
            client.connect(adapter.port(), "java").get(10, TimeUnit.SECONDS);
            FakeDebugAdapter.Session session = adapter.awaitSession();

            client.launch(Map.of("type", "java", "request", "launch")).get(10, TimeUnit.SECONDS);

            assertTrue(session.configured.await(10, TimeUnit.SECONDS), "configurationDone was accepted");
            assertEquals(
                    List.of("initialize", "launch", "setBreakpoints", "setExceptionBreakpoints", "configurationDone"),
                    session.requests.subList(0, 5));
            client.dispose();
        }
    }
}
