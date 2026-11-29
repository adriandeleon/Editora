package com.editora.ui;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.editora.ai.AiProvider;
import com.editora.config.Settings;
import com.editora.diff.DiffEngine;
import com.editora.editor.EditorBuffer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code diff.reviewWalkthroughAi}: the review's diffs go to AI Actions and the answer streams into a new
 * {@code walkthrough.md} buffer in Markdown preview, with the provenance line when it completes.
 */
@Tag("fx")
class AiReviewWalkthroughFxTest {
    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @ParameterizedTest
    @CsvSource({"stop, status.ai.done", "length, status.ai.walkthroughIncomplete"})
    void walkthroughStreamsIntoAMarkdownBuffer(String finishReason, String statusKey) throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            AtomicReference<String> requestBody = new AtomicReference<>();
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response =
                        ("data: {\"model\":\"m1\",\"choices\":[{\"delta\":{\"content\":\"## What it does\"}}]}\n\n"
                                        + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"" + finishReason
                                        + "\"}]}\n\n"
                                        + "data: [DONE]\n\n")
                                .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, response.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(response);
                }
                exchange.close();
            });
            server.start();
            scope.onClose(() -> server.stop(0));
            Settings settings = new Settings();
            settings.setAiEnabled(true);
            settings.setAiSupport(true);
            settings.setAiProvider("lmstudio");
            settings.setAiEndpointFor(
                    AiProvider.LMSTUDIO,
                    "http://127.0.0.1:" + server.getAddress().getPort());
            settings.setAiModelFor(AiProvider.LMSTUDIO, "");
            Ops ops = new Ops();
            scope.onClose(() -> FxTestSupport.runOnFx(() -> {
                if (ops.openedBuffer != null) ops.openedBuffer.dispose();
            }));
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> status = new AtomicReference<>();
            AiCoordinator coordinator = FxTestSupport.callOnFx(() -> new AiCoordinator(
                    new CoordinatorHostStub() {
                        @Override
                        public Settings settings() {
                            return settings;
                        }

                        @Override
                        public void setStatus(String message) {
                            status.set(message);
                            if (!message.equals(tr("status.ai.walkingThrough"))) done.countDown();
                        }
                    },
                    ops));
            scope.onClose(() -> FxTestSupport.runOnFx(coordinator::shutdown));
            String prompt = FxTestSupport.callOnFx(() -> {
                var model = DiffEngine.compute("x\n", "y\n", DiffEngine.DiffOptions.DEFAULT);
                var pane = new DiffViewerPane(
                        "src/Foo.java",
                        "L",
                        "R",
                        "a/src/Foo.java",
                        "b/src/Foo.java",
                        "x\n",
                        "y\n",
                        model,
                        "Monospaced",
                        13,
                        true,
                        "src/Foo.java");
                return ReviewWalkthrough.prompt(List.of(pane.patchRequest()));
            });
            FxTestSupport.runOnFx(() -> {
                assertTrue(coordinator.checkReady());
                coordinator.reviewWalkthrough(prompt);
                assertEquals("walkthrough.md", ops.openedBuffer.getDisplayName());
                assertEquals(EditorBuffer.MarkdownViewMode.PREVIEW, ops.openedBuffer.getMarkdownViewMode());
            });
            scope.await(done, "walkthrough response");
            assertEquals(tr(statusKey), status.get());
            String body = requestBody.get();
            assertTrue(body.contains("briefing a colleague"), body);
            assertTrue(body.contains("-x\\n+y"), body);
            String content = FxTestSupport.callOnFx(ops.openedBuffer::getContent);
            if ("stop".equals(finishReason)) {
                assertEquals("## What it does\n\n---\n\n**Agent:** LM Studio / Bionic  \n**Model:** m1\n", content);
            } else {
                assertEquals("## What it does", content); // no provenance line under a cut-off answer
            }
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
