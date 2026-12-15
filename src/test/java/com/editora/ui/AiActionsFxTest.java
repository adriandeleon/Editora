package com.editora.ui;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.scene.input.Clipboard;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.text.LspDiagnostic;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The AI actions beyond Explain and Rewrite, each run against a local OpenAI-compatible server: what they send, and
 * what they do with a whole answer (replace, insert, open a tab, fill the Find bar, the terminal or the PR form).
 */
@Tag("fx")
class AiActionsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static String answer(String text) {
        return "data: {\"choices\":[{\"delta\":{\"content\":" + quote(text) + "},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    /** One action's run: the window around the coordinator, the requests it sent, and how it ended. */
    private static final class Rig implements AutoCloseable {
        final AsyncTestScope scope = new AsyncTestScope();
        final List<String> requests = new CopyOnWriteArrayList<>();
        final AtomicReference<@Nullable String> status = new AtomicReference<>();
        final CountDownLatch done = new CountDownLatch(1);
        final RecordingOps ops = new RecordingOps();
        final EditorBuffer buffer;
        final AiCoordinator coordinator;

        /**
         * {@code reply} answers every request; {@code doc} is the active buffer's text; {@code finished} says which
         * status ends the run; {@code prompt} answers a text prompt.
         */
        Rig(String reply, String doc, Predicate<String> finished, String prompt) throws Exception {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, 0);
                try (var out = exchange.getResponseBody()) {
                    out.write(answer(reply).getBytes(StandardCharsets.UTF_8));
                }
            });
            server.start();
            scope.onClose(() -> server.stop(0));
            Settings settings = new Settings();
            settings.setAiEnabled(true);
            settings.setAiSupport(true);
            settings.setAiProvider("openai");
            settings.setAiEndpointOpenai(
                    "http://127.0.0.1:" + server.getAddress().getPort());
            buffer = FxTestSupport.callOnFx(() -> {
                EditorBuffer b = new EditorBuffer();
                b.setContent(doc);
                return b;
            });
            scope.onClose(() -> FxTestSupport.runOnFx(buffer::dispose));
            coordinator = FxTestSupport.callOnFx(() -> new AiCoordinator(
                    new CoordinatorHostStub() {
                        @Override
                        public Settings settings() {
                            return settings;
                        }

                        @Override
                        public EditorBuffer activeBuffer() {
                            return buffer;
                        }

                        @Override
                        public void promptText(String title, String label, String initial, Consumer<String> action) {
                            action.accept(prompt);
                        }

                        @Override
                        public void setStatus(String message) {
                            status.set(message);
                            if (message != null && finished.test(message)) {
                                done.countDown();
                            }
                        }
                    },
                    ops));
            scope.onClose(() -> FxTestSupport.runOnFx(coordinator::shutdown));
        }

        void run(Runnable action, String what) throws Exception {
            FxTestSupport.runOnFx(action);
            scope.await(done, what);
        }

        String content() throws Exception {
            return FxTestSupport.callOnFx(buffer::getContent);
        }

        @Override
        public void close() throws Exception {
            scope.close();
        }
    }

    private static final class RecordingOps implements AiCoordinator.Ops {
        final List<EditorBuffer> tabs = new CopyOnWriteArrayList<>();
        volatile @Nullable String regex;
        volatile @Nullable String typed;
        volatile boolean terminalReady;
        volatile @Nullable String diffBase;

        @Override
        public Path repoRoot() {
            return Path.of(".");
        }

        @Override
        public void stagedDiff(Path root, Consumer<String> onResult) {
            onResult.accept("");
        }

        @Override
        public void setCommitMessage(String message) {}

        @Override
        public void openCommitWindow() {}

        @Override
        public void openTab(EditorBuffer buffer) {
            tabs.add(buffer);
        }

        @Override
        public void setCommitAiAvailable(boolean available) {}

        @Override
        public void branchDiff(Path root, String base, Consumer<@Nullable String> onResult) {
            diffBase = base;
            onResult.accept("diff --git a/A.java b/A.java\n+int added;\n");
        }

        @Override
        public void findWithRegex(String pattern) {
            regex = pattern;
        }

        @Override
        public boolean typeInTerminal(String command) {
            if (terminalReady) {
                typed = command;
            }
            return terminalReady;
        }
    }

    private static Predicate<String> not(String... busyKeys) {
        return message -> {
            for (String key : busyKeys) {
                if (message.startsWith(tr(key).replace("…", ""))) {
                    return false;
                }
            }
            return !message.isEmpty();
        };
    }

    @Test
    void fixSendsTheProblemsUnderTheCaretAndReplacesTheirLines() throws Exception {
        String doc = "class A {\n    int y = x;\n}\n";
        try (Rig rig = new Rig("    int y = 0;", doc, not("status.ai.rewriting"), "")) {
            FxTestSupport.runOnFx(() -> {
                rig.buffer.setLanguageOverride("java"); // a language a server serves
                rig.buffer.setLspActive(true);
                rig.buffer.setLspDiagnostics(List.of(new LspDiagnostic(
                        1, 12, 1, 13, LspDiagnostic.Severity.ERROR, "cannot find symbol x", "", "javac")));
                rig.buffer.getArea().moveTo(1, 5); // no selection: the caret is on the problem's line
            });
            rig.run(rig.coordinator::fixSelection, "the fix to finish");
            assertEquals(1, rig.requests.size(), "sent nothing: " + rig.status.get());
            assertTrue(
                    rig.requests.getFirst().contains("line 1: cannot find symbol x (javac)"), rig.requests.getFirst());
            assertEquals("class A {\n    int y = 0;\n}\n", rig.content());
            assertEquals(ChordHint.tr("status.ai.rewritten", "edit.undo"), rig.status.get());
        }
    }

    @Test
    void fixWithNoSelectionAndNoProblemSendsNothing() throws Exception {
        try (Rig rig = new Rig("x", "a\nb\n", not(), "")) {
            rig.run(rig.coordinator::fixSelection, "the refusal");
            assertEquals(tr("status.ai.needSelection"), rig.status.get());
            assertTrue(rig.requests.isEmpty());
        }
    }

    @Test
    void simplifyReplacesTheSelectionWithThePresetInstruction() throws Exception {
        try (Rig rig =
                new Rig("return a;", "if (a) { return a; } else { return a; }\n", not("status.ai.rewriting"), "")) {
            FxTestSupport.runOnFx(() -> rig.buffer.getArea().selectRange(0, 39));
            rig.run(rig.coordinator::simplifySelection, "the rewrite to finish");
            assertTrue(rig.requests.getFirst().contains("Simplify this code"), rig.requests.getFirst());
            assertEquals("return a;\n", rig.content());
        }
    }

    @Test
    void addDocsInsertsTheCommentAboveTheSelectionAtItsIndent() throws Exception {
        String doc = "class A {\n    int add(int a, int b) {\n        return a + b;\n    }\n}\n";
        try (Rig rig = new Rig("/**\n * Adds.\n */", doc, not("status.ai.documenting"), "")) {
            FxTestSupport.runOnFx(() -> rig.buffer.getArea().selectRange(10, doc.length() - 2));
            rig.run(rig.coordinator::addDocs, "the doc comment");
            assertEquals(
                    "class A {\n    /**\n     * Adds.\n     */\n    int add(int a, int b) {\n        return a + b;\n"
                            + "    }\n}\n",
                    rig.content());
            assertEquals(ChordHint.tr("status.ai.documented", "edit.undo"), rig.status.get());
        }
    }

    @Test
    void addDocsPutsAPythonDocstringInsideTheDefinition() throws Exception {
        String doc = "def add(a, b):\n    return a + b\n";
        try (Rig rig = new Rig("\"\"\"Adds a and b.\"\"\"", doc, not("status.ai.documenting"), "")) {
            FxTestSupport.runOnFx(() -> {
                rig.buffer.setLanguageOverride("python");
                rig.buffer.getArea().selectRange(0, doc.length() - 1);
            });
            rig.run(rig.coordinator::addDocs, "the docstring");
            assertEquals("def add(a, b):\n    \"\"\"Adds a and b.\"\"\"\n    return a + b\n", rig.content());
        }
    }

    @Test
    void generateTestsOpensATabNamedLikeTheTestFileWithoutTheFence() throws Exception {
        try (Rig rig = new Rig(
                "```java\nclass ATest {}\n```", "int add() { return 1; }\n", not("status.ai.writingTests"), "")) {
            FxTestSupport.runOnFx(() -> {
                rig.buffer.setDisplayName("A.java");
                rig.buffer.getArea().selectAll();
            });
            rig.run(rig.coordinator::generateTests, "the tests");
            assertEquals(1, rig.ops.tabs.size());
            EditorBuffer tab = rig.ops.tabs.getFirst();
            assertEquals("ATest.java", FxTestSupport.callOnFx(tab::getDisplayName));
            assertEquals("class ATest {}\n", FxTestSupport.callOnFx(tab::getContent));
            assertEquals(tr("status.ai.testsReady"), rig.status.get());
            FxTestSupport.runOnFx(tab::dispose);
        }
    }

    @Test
    void explainErrorSendsTheProblemUnderTheCaretWithItsCode() throws Exception {
        String doc = "int y = x;\n";
        try (Rig rig = new Rig("It means…", doc, not("status.ai.explainingError"), "")) {
            FxTestSupport.runOnFx(() -> {
                rig.buffer.setLanguageOverride("java"); // a language a server serves
                rig.buffer.setLspActive(true);
                rig.buffer.setLspDiagnostics(List.of(new LspDiagnostic(
                        0, 8, 0, 9, LspDiagnostic.Severity.ERROR, "cannot find symbol x", "", "javac")));
                rig.buffer.getArea().moveTo(0, 4);
            });
            rig.run(rig.coordinator::explainError, "the explanation");
            assertEquals(1, rig.requests.size(), "sent nothing: " + rig.status.get());
            String request = rig.requests.getFirst();
            assertTrue(request.contains("cannot find symbol x (javac)"), request);
            assertTrue(request.contains("int y = x;"), request);
            assertEquals(1, rig.ops.tabs.size());
            FxTestSupport.runOnFx(() -> rig.ops.tabs.getFirst().dispose());
        }
    }

    @Test
    void explainErrorWithNothingToExplainSaysSo() throws Exception {
        try (Rig rig = new Rig("x", "int y = 1;\n", not(), "")) {
            rig.run(rig.coordinator::explainError, "the refusal");
            assertEquals(tr("status.ai.noError"), rig.status.get());
            assertTrue(rig.requests.isEmpty());
        }
    }

    @Test
    void regexFromDescriptionOpensTheFindBarOnAValidPattern() throws Exception {
        try (Rig rig = new Rig("```\n\\d{4}-\\d{2}\n```", "", not("status.ai.writingRegex"), "a year and month")) {
            rig.run(rig.coordinator::regexFromDescription, "the regex");
            assertTrue(rig.requests.getFirst().contains("a year and month"));
            assertEquals("\\d{4}-\\d{2}", rig.ops.regex);
            assertEquals(tr("status.ai.regexReady"), rig.status.get());
        }
    }

    @Test
    void anInvalidRegexIsNotPutInTheFindBar() throws Exception {
        try (Rig rig = new Rig("(unclosed", "", not("status.ai.writingRegex"), "anything")) {
            rig.run(rig.coordinator::regexFromDescription, "the regex");
            assertNull(rig.ops.regex);
            assertEquals(tr("status.ai.badRegex", "(unclosed"), rig.status.get());
        }
    }

    @Test
    void aShellCommandIsTypedAtAReadyPromptOrCopiedWhenNoneIs() throws Exception {
        try (Rig rig = new Rig("$ du -sh * | sort -h", "", not("status.ai.writingCommand"), "biggest folders")) {
            rig.ops.terminalReady = true;
            rig.run(rig.coordinator::shellCommandFromDescription, "the command");
            assertEquals("du -sh * | sort -h", rig.ops.typed);
            assertEquals(tr("status.ai.commandTyped"), rig.status.get());
        }
        try (Rig rig = new Rig("ls -la", "", not("status.ai.writingCommand"), "list")) {
            rig.run(rig.coordinator::shellCommandFromDescription, "the command");
            assertNull(rig.ops.typed);
            assertEquals(tr("status.ai.commandCopied"), rig.status.get());
            assertEquals(
                    "ls -la",
                    FxTestSupport.callOnFx(() -> Clipboard.getSystemClipboard().getString()));
        }
    }

    @Test
    void thePrDescriberWritesTheBodyFromTheBranchDiff() throws Exception {
        try (Rig rig = new Rig("Adds a field.", "", not("status.ai.writingPr"), "")) {
            AtomicReference<@Nullable String> body = new AtomicReference<>();
            // The body itself is what is waited for: "ready" is in the status bar before the body is handed over, so a
            // wait on the status could read the body before it is set (CI, 2026-12-14, PR #2412, shard 3).
            CountDownLatch described = new CountDownLatch(1);
            FxTestSupport.runOnFx(
                    () -> rig.coordinator.prDescriber().describe(Path.of("."), "origin/master", "Add field", text -> {
                        body.set(text);
                        described.countDown();
                    }));
            rig.scope.await(described, "the description");
            assertEquals("origin/master", rig.ops.diffBase);
            String request = rig.requests.getFirst();
            assertTrue(request.contains("+int added;"), request);
            assertTrue(request.contains("Add field"), request);
            assertNotNull(body.get());
            assertEquals("Adds a field.", body.get());
        }
    }
}
