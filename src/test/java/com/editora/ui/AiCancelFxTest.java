package com.editora.ui;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.editora.ai.AiProvider;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.*;

/**
 * AI → Cancel in the middle of a streamed Explain (review AI-1): the service drops every later callback of a
 * cancelled generation, so the coordinator itself must end the action, or the result tab's "Generating…" spinner
 * stays up over the partial text for good.
 */
@Tag("fx")
class AiCancelFxTest {
    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void cancelMidStreamTakesTheGeneratingSpinnerDown() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            CountDownLatch release = new CountDownLatch(1);
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                try {
                    exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                    exchange.sendResponseHeaders(200, 0);
                    OutputStream out = exchange.getResponseBody();
                    out.write("data: {\"choices\":[{\"delta\":{\"content\":\"Partial\"}}]}\n\n"
                            .getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    // the rest never comes while the test looks: the user cancels mid-stream
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException(e);
                } finally {
                    exchange.close();
                }
            });
            server.start();
            scope.onClose(() -> server.stop(0));
            scope.onClose(release::countDown);
            Settings settings = new Settings();
            settings.setAiEnabled(true);
            settings.setAiSupport(true);
            settings.setAiProvider("lmstudio");
            settings.setAiEndpointFor(
                    AiProvider.LMSTUDIO,
                    "http://127.0.0.1:" + server.getAddress().getPort());
            EditorBuffer source = FxTestSupport.callOnFx(() -> {
                EditorBuffer buffer = new EditorBuffer();
                buffer.setContent("selected text");
                buffer.getArea().selectAll();
                return buffer;
            });
            scope.onClose(() -> FxTestSupport.runOnFx(source::dispose));
            Ops ops = new Ops();
            scope.onClose(() -> FxTestSupport.runOnFx(() -> {
                if (ops.openedBuffer != null) ops.openedBuffer.dispose();
            }));
            CountDownLatch streamed = new CountDownLatch(1);
            String[] status = {""};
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
                            status[0] = message;
                        }
                    },
                    ops));
            scope.onClose(() -> FxTestSupport.runOnFx(coordinator::shutdown));
            FxTestSupport.runOnFx(coordinator::explainSelection);
            EditorBuffer target = ops.openedBuffer;
            assertNotNull(target, "Explain opens its result tab");
            FxTestSupport.runOnFx(() -> target.getArea().textProperty().addListener((o, a, b) -> {
                if (b.contains("Partial")) streamed.countDown();
            }));
            scope.await(streamed, "the first streamed text");
            assertTrue(FxTestSupport.callOnFx(target::isPreviewLoading), "the spinner is up while it streams");

            FxTestSupport.runOnFx(coordinator::cancel);

            assertFalse(FxTestSupport.callOnFx(target::isPreviewLoading), "Cancel takes the spinner down");
            assertFalse(FxTestSupport.callOnFx(coordinator::isBusy));
            assertEquals(tr("status.ai.cancelled"), FxTestSupport.callOnFx(() -> status[0]));
            // the dropped stream's end (released now) changes nothing afterwards
            release.countDown();
            FxTestSupport.runOnFx(() -> {});
            assertFalse(FxTestSupport.callOnFx(target::isPreviewLoading));
            assertEquals("Partial", FxTestSupport.callOnFx(target::getContent), "no provenance line on a cancel");
        }
    }

    private static class Ops implements AiCoordinator.Ops {
        volatile EditorBuffer openedBuffer;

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
            openedBuffer = buffer;
        }

        @Override
        public void setCommitAiAvailable(boolean available) {}
    }
}
