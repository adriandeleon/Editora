package com.editora.ui;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.mcp.ide.ClaudeIdeServer;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Claude Code's IDE connection from a real window: the lock file, the port its terminals get, and what you select
 * pushed to a connected client ({@code selection_changed}), once, after the caret rests.
 */
@Tag("fx")
class ClaudeIdeWindowFxTest {

    @TempDir
    Path dir;

    private AsyncTestScope async;
    private FxWindowFixture fx;
    private Settings settings;
    private final ObjectMapper m = new ObjectMapper();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        System.setProperty(ClaudeIdeServer.IDE_DIR_PROPERTY, dir.resolve("ide").toString());
        async = new AsyncTestScope();
        fx = async.own(FxWindowFixture.create());
        settings = fx.shared.getSettings();
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            FxTestSupport.runOnFx(() -> {
                settings.setClaudeIdeTrial(false);
                settings.setMcpSupport(false);
                FxTestSupport.invoke(fx.controller, "applyMcpSupport");
            });
        } finally {
            System.clearProperty(ClaudeIdeServer.IDE_DIR_PROPERTY);
            async.close();
        }
    }

    private static final class Client implements WebSocket.Listener {
        final LinkedBlockingQueue<String> received = new LinkedBlockingQueue<>();
        private final StringBuilder part = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            part.append(data);
            if (last) {
                received.add(part.toString());
                part.setLength(0);
            }
            ws.request(1);
            return null;
        }
    }

    private <T> T onFx(java.util.concurrent.Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Regression: when the window closed while {@code claude-ide-start} ran, the start's {@code runLater} still attached
     * the server to the closed window, and its lock file and server lived until the JVM exited. It is stopped and its
     * lock file removed instead.
     */
    @Test
    void aTrialThatFinishesStartingAfterItsWindowClosedIsStopped() throws Exception {
        Thread start = onFx(() -> {
            settings.setMcpSupport(true);
            settings.setClaudeIdeTrial(true);
            FxTestSupport.invoke(fx.controller, "applyMcpSupport");
            Thread t = fx.controller.mcpSupport.claudeIdeStartForTest;
            fx.controller.mcpSupport.stopMcpIfOwner(); // the window closes while the server starts
            return t;
        });
        assertTrue(start != null, "a start was under way");
        start.join(Await.DEFAULT_TIMEOUT);
        assertFalse(start.isAlive(), "the start finished");
        FxTestSupport.runOnFx(() -> {}); // the start's runLater, queued before this one, has run
        assertEquals(
                Map.of(),
                onFx(() -> fx.controller.mcpSupport.terminalEnvironment()),
                "the closed window's terminals get no port: the server is not attached to it");
        Path ide = dir.resolve("ide");
        Await.until(
                () -> {
                    try (var files = Files.list(ide)) {
                        return files.noneMatch(f -> f.toString().endsWith(".lock"));
                    } catch (java.io.IOException e) {
                        return false;
                    }
                },
                "the late server's lock file is removed");
    }

    @Test
    void theWindowTellsAConnectedClaudeCodeWhatIsSelected() throws Exception {
        Path file = Files.writeString(dir.resolve("A.txt"), "one\ntwo\nthree\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> onFx(() -> {
                    EditorBuffer b =
                            (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
                    return b != null && file.equals(b.getPath()) && !b.isLoading();
                }),
                "the file opened");
        FxTestSupport.runOnFx(() -> {
            settings.setMcpSupport(true);
            settings.setClaudeIdeTrial(true);
            FxTestSupport.invoke(fx.controller, "applyMcpSupport");
        });
        Path ide = dir.resolve("ide");
        Await.until(
                () -> {
                    try (var files = Files.list(ide)) {
                        return files.anyMatch(f -> f.toString().endsWith(".lock"));
                    } catch (java.io.IOException e) {
                        return false;
                    }
                },
                "the lock file is written");
        Path lock;
        try (var files = Files.list(ide)) {
            lock = files.filter(f -> f.toString().endsWith(".lock")).findFirst().orElseThrow();
        }
        String port = lock.getFileName().toString().replace(".lock", "");
        Await.until(
                () -> port.equals(onFx(
                        () -> fx.controller.mcpSupport.terminalEnvironment().get("CLAUDE_CODE_SSE_PORT"))),
                "the window's terminals get its port");
        assertEquals(
                "true",
                onFx(() -> fx.controller.mcpSupport.terminalEnvironment().get("ENABLE_IDE_INTEGRATION")));

        String token = m.readTree(Files.readString(lock)).get("authToken").asText();
        Client client = new Client();
        WebSocket ws = HttpClient.newHttpClient()
                .newWebSocketBuilder()
                .header("x-claude-code-ide-authorization", token)
                .subprotocols("mcp")
                .buildAsync(URI.create("ws://127.0.0.1:" + port), client)
                .get(10, TimeUnit.SECONDS);
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
            b.getArea().selectRange(4, 7); // "two"
        });
        JsonNode pushed = null;
        for (int i = 0; i < 10 && pushed == null; i++) {
            String msg = client.received.poll(2, TimeUnit.SECONDS);
            if (msg != null && msg.contains("selection_changed")) {
                pushed = m.readTree(msg);
            }
        }
        assertTrue(pushed != null, "selection_changed arrived");
        assertEquals("two", pushed.at("/params/text").asText());
        assertEquals(file.toString(), pushed.at("/params/filePath").asText());
        assertEquals(1, pushed.at("/params/selection/start/line").asInt(), "0-based");
        assertEquals(3, pushed.at("/params/selection/end/character").asInt());
        ws.sendClose(WebSocket.NORMAL_CLOSURE, "").get(10, TimeUnit.SECONDS);
    }
}
