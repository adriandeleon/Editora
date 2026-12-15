package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.ai.AgentProviders;
import com.editora.build.BuildService;
import com.editora.config.SharedConfig;
import com.editora.git.GitService;
import com.editora.harness.AgentConfig;
import com.editora.harness.EditorState;
import com.editora.harness.EditoraAgent;
import com.editora.harness.FakeModelServer;
import com.editora.history.HistoryRevision;
import com.editora.io.PathKeys;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.mcp.McpBridge;
import com.editora.project.HeadlessLsp;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectFileWriter;
import com.editora.project.ProjectServices;
import com.editora.project.TestRunTracker;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE M2 exit test (docs/ade-m2-project-services.md, step 6): an Editora Agent turn on a folder no window has.
 * It reads a file without starting any language server, edits it — the edit lands on disk with a Local History
 * copy first, and the folder's server reports on it — and runs the tests through the folder's own test runs. The
 * model is offered none of the window-only tools (the debug tools are not: {@link WindowlessAgentDebugFxTest}).
 *
 * <p>Fakes stand in for the model (a {@link FakeModelServer}), gopls ({@link LspTestHooks}) and {@code go test}
 * (a {@link TestRunTracker.Builds} that plays its {@code -json} output). The ACP host reads and writes as an ADE
 * chat does: the agent's reads mark the text as served, and its writes go through the folder's writer.
 */
@Tag("fx")
class WindowlessAgentTurnFxTest {

    @TempDir
    Path tmp;

    private Path root;
    private SharedConfig shared;
    private ProjectServices services;
    private WindowlessMcpBridge bridge;
    private volatile List<FakeLanguageServer> servers = List.of();
    private final List<LspManager> built = new CopyOnWriteArrayList<>();
    private final List<List<String>> buildRuns = new CopyOnWriteArrayList<>();

    /** Plays {@code go test -json} for a folder with one passing and one failing test, as the build would (FX). */
    private final TestRunTracker.Builds goTest = new TestRunTracker.Builds() {
        @Override
        public void run(Path dir, List<String> argv, BuildService.Listener l) {
            buildRuns.add(argv);
            Platform.runLater(() -> {
                l.onStart(String.join(" ", argv));
                l.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestGreet\"}", false);
                l.onOutput("{\"Action\":\"pass\",\"Package\":\"ex\",\"Test\":\"TestGreet\",\"Elapsed\":0.01}", false);
                l.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestShout\"}", false);
                l.onOutput(
                        "{\"Action\":\"output\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Output\":\"want HI\\n\"}",
                        false);
                l.onOutput("{\"Action\":\"fail\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Elapsed\":0.01}", false);
                l.onExit(1);
            });
        }

        @Override
        public void stop() {}

        @Override
        public void shutdown() {}
    };

    /** The ACP side of an ADE chat, reduced to what a turn touches: the disk, the served text, the writer. */
    private final class Host implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, Integer line, Integer limit) throws Exception {
            Path file = Path.of(path);
            String text = Files.readString(file);
            services.served().served(PathKeys.key(file), text); // as AgentSession marks what it read
            return text;
        }

        @Override
        public void writeTextFile(String path, String content) throws Exception {
            Path file = Path.of(path);
            services.writer()
                    .write(file, PathKeys.key(file), content, null, ProjectFileWriter.OpenBuffers.RELOAD_CLEAN);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture("allow_once"); // the user allows each step
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            return requestPermission(request.title(), request.options());
        }
    }

    private final Host host = new Host();

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        tmp = tmp.toRealPath();
        root = Files.createDirectories(tmp.resolve("work"));
        shared = new SharedConfig(Files.createDirectories(tmp.resolve("config")), false);
        HeadlessLsp fake = new HeadlessLsp() {
            @Override
            public LspManager build(Path folder, ProjectDiagnostics diagnostics) {
                LspManager m = new LspManager(diagnostics::accept, (t, msg) -> {});
                servers = LspTestHooks.useFakeSessions(m, LspTestHooks.caps(), s -> {});
                m.configure(true, Map.of("go", "gopls"));
                built.add(m);
                return m;
            }

            @Override
            public void close(LspManager manager) {
                FxTestSupport.runOnFxUnchecked(manager::close);
            }
        };
        services = new ProjectServices(
                root,
                GitService::new,
                fake,
                new WindowlessWriters(shared, null),
                folder -> new TestRunTracker(folder, goTest, shared::getSettings));
        bridge = new WindowlessMcpBridge(services, shared, shared::getSettings);
    }

    @AfterEach
    void tearDown() {
        bridge.close();
        FxTestSupport.runOnFxUnchecked(() -> built.forEach(LspManager::close));
    }

    private AcpClient start(FakeModelServer model) throws Exception {
        AgentConfig config = new AgentConfig(
                AgentProviders.DEEPSEEK,
                model.endpoint(),
                "deepseek-chat",
                "sk-FAKE",
                0,
                () -> EditorState.NONE,
                bridge,
                40);
        AcpClient client = new AcpClient(new InProcessAcpTransport("editora", EditoraAgent.server(config)), root, host);
        assertTrue(client.start());
        client.initialize().get(30, TimeUnit.SECONDS);
        return client;
    }

    /** The text of the tool result the model got back for call {@code id}, from the request that followed it. */
    private static String toolResult(FakeModelServer model, String id) {
        for (JsonNode request : model.requests) {
            for (JsonNode m : request.path("messages")) {
                if ("tool".equals(m.path("role").asText())
                        && id.equals(m.path("tool_call_id").asText())) {
                    return m.path("content").asText();
                }
            }
        }
        throw new AssertionError("no result for " + id);
    }

    private static List<String> toolNames(JsonNode request) {
        List<String> names = new ArrayList<>();
        request.path("tools")
                .forEach(t -> names.add(t.path("function").path("name").asText()));
        return names;
    }

    @Test
    void aTurnReadsEditsWithAHistoryCopyGetsDiagnosticsAndRunsTestsWithNoWindow() throws Exception {
        Path main =
                Files.writeString(root.resolve("main.go"), "package main\n\nfunc greet() string { return \"hi\" }\n");
        Files.writeString(root.resolve("go.mod"), "module ex\n");
        try (FakeModelServer model = new FakeModelServer()) {
            model.reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("r1", "read_file", "{\"path\":\"main.go\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("It greets.", 10, 5)))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "e1",
                            "edit_file",
                            "{\"path\":\"main.go\",\"old_text\":\"\\\"hi\\\"\",\"new_text\":\"\\\"HI\\\"\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("t1", "run_tests", "{}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("Done.", 10, 5)));
            AcpClient client = start(model);
            try {
                String session =
                        client.newSession(root).get(30, TimeUnit.SECONDS).sessionId();

                // Turn 1: a read starts no language server (servers start on the first LSP question).
                assertEquals(
                        "end_turn",
                        client.prompt(session, "What does main.go do?").get(30, TimeUnit.SECONDS));
                assertTrue(toolResult(model, "r1").contains("func greet()"), toolResult(model, "r1"));
                assertNull(services.lspIfBuilt(), "no server before the first LSP tool");
                assertTrue(servers.isEmpty());

                List<String> offered = toolNames(model.requests.get(0));
                assertTrue(offered.contains("read_file") && offered.contains("run_tests"), offered::toString);
                for (String windowOnly : List.of("propose_edit", "show_file", "spring_beans")) {
                    assertFalse(offered.contains(windowOnly), windowOnly + " needs a window: " + offered);
                }
                String system = model.requests
                        .get(0)
                        .path("messages")
                        .get(0)
                        .path("content")
                        .asText();
                assertTrue(system.contains("Local History"), "the windowless prompt says where edits go");

                // Turn 2: the edit, then the tests. The server the edit starts reports a problem on the new text.
                CompletableFuture<String> turn = client.prompt(session, "Make it shout, then run the tests.");
                Await.until(
                        () -> !servers.isEmpty() && !servers.get(0).opened.isEmpty(),
                        "the edit opened main.go on the folder's server",
                        Duration.ofSeconds(20));
                LspTestHooks.publishDiagnostics(
                        services.lsp(),
                        main,
                        new PublishDiagnosticsParams(
                                LspTestHooks.uri(main),
                                List.of(new Diagnostic(
                                        new Range(new Position(2, 0), new Position(2, 4)),
                                        "greet is unused",
                                        DiagnosticSeverity.Warning,
                                        "gopls"))));
                assertEquals("end_turn", turn.get(30, TimeUnit.SECONDS));

                assertEquals(
                        "package main\n\nfunc greet() string { return \"HI\" }\n",
                        Files.readString(main).replace("\r\n", "\n"),
                        "the edit is on disk");
                Await.until(() -> !bridge.localHistory(main.toString()).isEmpty(), "its Local History copy");
                List<McpBridge.HistoryEntry> history = bridge.localHistory(main.toString());
                assertEquals(HistoryRevision.REASON_AGENT, history.get(0).reason());
                assertTrue(
                        bridge.localHistoryText(main.toString(), 0).contains("\"hi\""),
                        "the copy holds the text from before the edit");

                String edited = toolResult(model, "e1");
                assertTrue(edited.contains("greet is unused"), "the edit waited for the server's report: " + edited);

                String tests = toolResult(model, "t1");
                assertEquals(List.of(List.of("go", "test", "-json", "./...")), buildRuns);
                assertTrue(tests.contains("TestShout"), tests);
                McpBridge.TestSummary summary = bridge.testResults(true);
                assertTrue(summary.ran());
                assertFalse(summary.running());
                assertEquals(1, summary.passed());
                assertEquals(1, summary.failed());
            } finally {
                client.dispose();
            }
        }
    }
}
