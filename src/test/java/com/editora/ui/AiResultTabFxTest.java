package com.editora.ui;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

import com.editora.ai.AiProvider;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What a read-only AI action leaves behind and what it sends. AI-10: a failed Explain or Generate Tests used to leave
 * an empty untitled tab ({@code explanation.md}, {@code FooTest.java}) with the error only on the status line. AI-7:
 * the read-only actions sent the selection or diff as it was, secrets included, unlike the Editora Agent.
 */
@Tag("fx")
class AiResultTabFxTest {
    /** Obviously fake: a value assigned to a name that says secret. */
    private static final String FAKE_SECRET = "FAKEfake0000notreal";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A server that answers every request with {@code status} and {@code body}, keeping what it was sent. */
    private static HttpServer server(AsyncTestScope scope, int status, String body, List<String> requests)
            throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String sent = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (exchange.getRequestURI().getPath().endsWith("/chat/completions")) {
                requests.add(sent);
            }
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", status == 200 ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(status, out.length);
            try (OutputStream o = exchange.getResponseBody()) {
                o.write(out);
            }
        });
        server.start();
        scope.onClose(() -> server.stop(0));
        return server;
    }

    private static AiCoordinator coordinator(
            AsyncTestScope scope, HttpServer server, Ops ops, String selected, CountDownLatch ended) throws Exception {
        Settings settings = new Settings();
        settings.setAiEnabled(true);
        settings.setAiSupport(true);
        settings.setAiProvider("lmstudio");
        settings.setAiEndpointFor(
                AiProvider.LMSTUDIO, "http://127.0.0.1:" + server.getAddress().getPort());
        EditorBuffer source = FxTestSupport.callOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            buffer.setContent(selected);
            buffer.getArea().selectAll();
            return buffer;
        });
        scope.onClose(() -> FxTestSupport.runOnFx(source::dispose));
        scope.onClose(() -> FxTestSupport.runOnFx(() -> {
            if (ops.opened != null) ops.opened.dispose();
        }));
        AiCoordinator coordinator = FxTestSupport.callOnFx(() -> new AiCoordinator(
                new CoordinatorHostStub() {
                    @Override
                    public Settings settings() {
                        return settings;
                    }

                    @Override
                    public EditorBuffer activeBuffer() {
                        return source;
                    }

                    @Override
                    public void setStatus(String message) {
                        if (!message.isEmpty() && !message.endsWith("…")) {
                            ended.countDown(); // the action's last word: done, failed, cancelled
                        }
                    }
                },
                ops));
        scope.onClose(() -> FxTestSupport.runOnFx(coordinator::shutdown));
        return coordinator;
    }

    @Test
    void aFailedExplainOrGenerateTestsClosesItsEmptyTab() throws Exception {
        for (boolean tests : new boolean[] {false, true}) {
            try (AsyncTestScope scope = new AsyncTestScope()) {
                List<String> requests = new CopyOnWriteArrayList<>();
                HttpServer server = server(scope, 401, "{\"error\":{\"message\":\"bad key\"}}", requests);
                Ops ops = new Ops();
                CountDownLatch ended = new CountDownLatch(1);
                AiCoordinator coordinator = coordinator(scope, server, ops, "int x = 1;", ended);

                FxTestSupport.runOnFx(tests ? coordinator::generateTests : coordinator::explainSelection);
                assertNotNull(ops.opened, "the result tab opens while it waits");
                scope.await(ended, "the failure");
                FxTestSupport.runOnFx(() -> {});

                assertEquals(List.of(ops.opened), ops.closed, (tests ? "tests" : "explain") + ": the empty tab goes");
            }
        }
    }

    @Test
    void anExplainThatAnsweredKeepsItsTab() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            List<String> requests = new CopyOnWriteArrayList<>();
            HttpServer server = server(
                    scope,
                    200,
                    "data: {\"choices\":[{\"delta\":{\"content\":\"It sets x.\"}}]}\n\n"
                            + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n",
                    requests);
            Ops ops = new Ops();
            CountDownLatch ended = new CountDownLatch(1);
            AiCoordinator coordinator =
                    coordinator(scope, server, ops, "String token = \"" + FAKE_SECRET + "\";", ended);

            FxTestSupport.runOnFx(coordinator::explainSelection);
            scope.await(ended, "the answer");
            FxTestSupport.runOnFx(() -> {});

            assertTrue(ops.closed.isEmpty());
            assertTrue(FxTestSupport.callOnFx(ops.opened::getContent).startsWith("It sets x."));
            assertEquals(1, requests.size());
            assertFalse(requests.get(0).contains(FAKE_SECRET), "AI-7: the secret stays on this machine");
            assertTrue(requests.get(0).contains("[REDACTED:secret]"), requests.get(0));
        }
    }

    @Test
    void secretsAreHiddenFromWhatAReadOnlyActionSends() {
        String key = "test-key-not-real-0000";
        String diff = "+API_TOKEN=" + FAKE_SECRET + "\n+url = https://me:hunter2pass@example.test/x\n+uses " + key;
        String sent = AiCoordinator.withoutSecrets(diff, List.of(key), Map.of());
        assertFalse(sent.contains(FAKE_SECRET), sent);
        assertFalse(sent.contains("hunter2pass"), sent);
        assertFalse(sent.contains(key), sent);
        assertTrue(sent.contains("3 secret values were hidden"), sent);

        String plain = "int x = 1;";
        assertSame(plain, AiCoordinator.withoutSecrets(plain, List.of(), Map.of()), "nothing to hide: as it was");
    }

    private static final class Ops implements AiCoordinator.Ops {
        volatile EditorBuffer opened;
        final List<EditorBuffer> closed = new CopyOnWriteArrayList<>();

        @Override
        public Path repoRoot() {
            return null;
        }

        @Override
        public void stagedDiff(Path root, Consumer<String> onResult) {}

        @Override
        public void setCommitMessage(String message) {}

        @Override
        public void openCommitWindow() {}

        @Override
        public void openTab(EditorBuffer buffer) {
            opened = buffer;
        }

        @Override
        public void closeTab(EditorBuffer buffer) {
            closed.add(buffer);
        }

        @Override
        public void setCommitAiAvailable(boolean available) {}
    }
}
