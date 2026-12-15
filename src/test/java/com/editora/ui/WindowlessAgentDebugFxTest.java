package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.ai.AgentProviders;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.git.GitService;
import com.editora.harness.AgentConfig;
import com.editora.harness.EditorState;
import com.editora.harness.EditoraAgent;
import com.editora.harness.FakeModelServer;
import com.editora.lsp.LspManager;
import com.editora.mcp.McpBridge;
import com.editora.project.DebugLaunch;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The agent round trip of the ADE debugger's phase 2 ({@code docs/ade-debugger.md} §4): an Editora Agent on a folder no
 * window has debugs a test through the folder's own debugger. It is offered the debug tools, starts no adapter before
 * the first one, runs {@code debug_test} with a breakpoint (asked first), reads the stop, evaluates (asked again),
 * steps, reads the next stop and stops; the breakpoint it set is in the store the IDE windows read.
 *
 * <p>Fakes stand in for the model ({@link FakeModelServer}) and the adapter ({@link FakeDebugAdapter}, attached to as
 * debugpy is). The launch is the test's: what reaches the adapter is the folder debugger's own.
 */
@Tag("fx")
class WindowlessAgentDebugFxTest {

    @TempDir
    Path tmp;

    private Path root;
    private SharedConfig shared;
    private ProjectServices services;
    private WindowlessMcpBridge bridge;
    private FakeDebugAdapter adapter;
    private LspManager lsp;
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final List<String> launched = new CopyOnWriteArrayList<>();

    /** The ACP side of an ADE chat, reduced to what a debug turn touches: the permission questions. */
    private final class Host implements AcpClient.Host {
        @Override
        public void onUpdate(AcpJson.Update update) {}

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, Integer line, Integer limit) throws Exception {
            return Files.readString(Path.of(path));
        }

        @Override
        public void writeTextFile(String path, String content) throws Exception {
            Files.writeString(Path.of(path), content);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            asked.add(title);
            return CompletableFuture.completedFuture("allow_once");
        }

        @Override
        public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
            return requestPermission(request.title(), request.options());
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        tmp = tmp.toRealPath();
        root = Files.createDirectories(tmp.resolve("work"));
        shared = new SharedConfig(Files.createDirectories(tmp.resolve("config")), false);
        adapter = FakeDebugAdapter.javaDebug();
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        services = new ProjectServices(root, GitService::new, null, null, null, set -> new FolderDebugger.Setup() {
            private @Nullable DapManager template;

            @Override
            public DapManager manager() {
                DapManager first = template;
                if (first == null) {
                    first = new DapManager(lsp);
                    first.configure(true, root.resolve("no-plugin-here").toString());
                    template = first;
                }
                return first.newSession();
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return new StoreBreakpoints(root, shared, change -> {}, listener -> () -> {});
            }

            @Override
            public AutoCloseable keepAlive() {
                return () -> {};
            }
        });
        bridge = new WindowlessMcpBridge(services, shared, shared::getSettings);
        bridge.useTestLaunches((set, settings, file, line, whole) -> new DebugLaunch() {
            @Override
            public String label() {
                return file.getFileName() + ":" + line;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                launched.add(root.relativize(file) + ":" + line + (whole ? " (class)" : ""));
                dap.startPythonAttach(root, "localhost", adapter.port());
                return null;
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        bridge.close();
        FxTestSupport.runOnFx(() -> {
            FolderDebugger d = services.debuggerIfBuilt();
            if (d != null) {
                d.stopAll();
            }
        });
        adapter.close();
        lsp.shutdownAll();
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
        AcpClient client =
                new AcpClient(new InProcessAcpTransport("editora", EditoraAgent.server(config)), root, new Host());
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
    void theAgentDebugsATestThroughTheFoldersOwnDebugger() throws Exception {
        Path shelf = Files.writeString(
                root.resolve("shelf.py"), "def total(items):\n    count = len(items)\n" + "    return count * 2\n");
        Files.writeString(
                root.resolve("test_shelf.py"),
                "from shelf import total\n\ndef test_total():\n" + "    assert total([1, 2]) == 3\n");
        try (FakeModelServer model = new FakeModelServer()) {
            model.reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall(
                            "d1",
                            "debug_test",
                            "{\"path\":\"test_shelf.py\",\"line\":4,\"breakpoints\":\"shelf.py:2\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("e1", "evaluate", "{\"expression\":\"count * 2\"}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("s1", "debug_step", "{\"action\":\"over\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.toolCall("x1", "debug_stop", "{}")))
                    .reply(FakeModelServer.Reply.sse(
                            FakeModelServer.toolCall("b1", "breakpoints", "{\"action\":\"list\"}")))
                    .reply(FakeModelServer.Reply.sse(FakeModelServer.answer("count is 2, so total is 4.", 10, 5)));
            AcpClient client = start(model);
            try {
                String session =
                        client.newSession(root).get(30, TimeUnit.SECONDS).sessionId();
                assertNull(services.debuggerIfBuilt(), "nothing debug-related before the first debug tool");

                CompletableFuture<String> turn = client.prompt(session, "Why does test_total fail?");

                // The adapter's part: the folder's session attaches, gets the stored breakpoint, stops on it.
                FakeDebugAdapter.Session debuggee = adapter.awaitSession();
                debuggee.awaitRequest("attach");
                debuggee.awaitRequest("setBreakpoints");
                debuggee.frames = List.of(
                        FakeDebugAdapter.Session.frame(7, "total", shelf.toString(), 2),
                        FakeDebugAdapter.Session.frame(
                                8, "test_total", root.resolve("test_shelf.py").toString(), 4));
                debuggee.variables.put(
                        FakeDebugAdapter.Session.LOCALS,
                        List.of(FakeDebugAdapter.Session.variable("items", "[1, 2]", 0)));
                debuggee.stop(1, "breakpoint");

                // debug_step over: the next line.
                debuggee.awaitRequest("next");
                debuggee.frames = List.of(
                        FakeDebugAdapter.Session.frame(7, "total", shelf.toString(), 3),
                        FakeDebugAdapter.Session.frame(
                                8, "test_total", root.resolve("test_shelf.py").toString(), 4));
                debuggee.variables.put(
                        FakeDebugAdapter.Session.LOCALS,
                        List.of(
                                FakeDebugAdapter.Session.variable("items", "[1, 2]", 0),
                                FakeDebugAdapter.Session.variable("count", "2", 0)));
                debuggee.stop(1, "step");

                assertEquals("end_turn", turn.get(60, TimeUnit.SECONDS));

                List<String> offered = toolNames(model.requests.get(0));
                for (String tool :
                        List.of("debug_test", "debug_state", "evaluate", "debug_step", "debug_stop", "breakpoints")) {
                    assertTrue(offered.contains(tool), tool + " is offered with no window: " + offered);
                }
                assertEquals(List.of("test_shelf.py:4"), launched, "one launch, for the test at the line asked");

                String stopped = toolResult(model, "d1");
                assertTrue(stopped.contains("Breakpoints: shelf.py:2"), stopped);
                assertTrue(stopped.contains("Paused in total at shelf.py:2"), stopped);
                assertTrue(stopped.contains("items = [1, 2]"), stopped);
                assertEquals("count * 2 = val(count * 2)", toolResult(model, "e1"));
                String stepped = toolResult(model, "s1");
                assertTrue(stepped.contains("Paused in total at shelf.py:3"), stepped);
                assertTrue(stepped.contains("count = 2"), stepped);
                assertEquals("Stopped the debug session.", toolResult(model, "x1"));
                assertEquals("shelf.py:2", toolResult(model, "b1"), "the breakpoint stays, the user's to keep");

                assertEquals(2, asked.size(), "debug_test and evaluate asked; step, stop and breakpoints did not");
                assertTrue(asked.get(0).contains("Debug the test at test_shelf.py:4"), asked::toString);
                assertTrue(asked.get(1).contains("count * 2"), asked::toString);
                debuggee.disconnected.await(10, TimeUnit.SECONDS);
                String after = bridge.debugState().state();
                assertTrue(List.of("TERMINATED", "INACTIVE").contains(after), "the session ended: " + after);
                for (String action : List.of("continue", "over", "into", "out", "stop")) {
                    assertEquals("No debug session is running.", bridge.debugControl(action), action);
                }
                assertEquals(
                        "No debug session is running.",
                        org.junit.jupiter.api.Assertions.assertThrows(
                                        IllegalStateException.class, () -> bridge.evaluate("count"))
                                .getMessage());
                assertNull(bridge.takeCodeReplaceNote(), "nothing was replaced");
                assertEquals(List.of(), bridge.breakpoints(root.resolve("test_shelf.py")), "one file's: none there");
                assertEquals(
                        List.of(new McpBridge.BreakpointInfo(shelf.toString(), 2, true, "")),
                        bridge.breakpoints(null),
                        "in the store the IDE windows read");
            } finally {
                client.dispose();
            }
        }
    }

    /**
     * §2d: an IDE window open on the folder owns every new start, and the calls after it, so the chat's agent debugs in
     * the window; a session the chat started before the window opened stays with the ADE until it ends.
     */
    @Test
    void anIdeWindowOnTheFolderOwnsEveryNewStartButNotTheChatsLiveSession() throws Exception {
        Path test = Files.writeString(root.resolve("test_shelf.py"), "def test_total():\n    assert 1\n");
        List<String> window = new CopyOnWriteArrayList<>();
        McpBridge ide = new com.editora.harness.FakeBridge() {
            @Override
            public @Nullable String startDebugTest(Path file, int line, boolean wholeClass) {
                window.add("start " + file.getFileName() + ":" + line);
                return null;
            }

            @Override
            public @Nullable String debugControl(String action) {
                window.add(action);
                return null;
            }

            @Override
            public DebugState debugState() {
                return new DebugState("SUSPENDED", List.of(), -1, List.of());
            }
        };
        java.util.concurrent.atomic.AtomicReference<@Nullable McpBridge> open =
                new java.util.concurrent.atomic.AtomicReference<>(ide);
        WindowlessMcpBridge chat = new WindowlessMcpBridge(services, shared, shared::getSettings, open::get);
        try {
            chat.useTestLaunches((set, settings, file, line, whole) -> new DebugLaunch() {
                @Override
                public String label() {
                    return "test_shelf.py:" + line;
                }

                @Override
                public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                    launched.add("test_shelf.py:" + line);
                    dap.startPythonAttach(root, "localhost", adapter.port());
                    return null;
                }
            });
            assertNull(chat.startDebugTest(test, 2, false));
            assertEquals(List.of("start test_shelf.py:2"), window, "the window debugs it");
            assertEquals("SUSPENDED", chat.debugState().state(), "and the chat reads the window's session");
            assertNull(chat.debugControl("over"));
            assertEquals("over", window.get(1));
            assertTrue(launched.isEmpty());
            assertNull(services.debuggerIfBuilt(), "the folder's own debugger is not even built");

            // No window: the folder's debugger starts it. Then a window opens: the live session stays here.
            open.set(null);
            assertNull(chat.startDebugTest(test, 2, false));
            adapter.awaitSession().awaitRequest("attach");
            assertEquals(List.of("test_shelf.py:2"), launched);
            open.set(ide);
            String mine = chat.debugState().state();
            assertTrue(List.of("STARTING", "RUNNING").contains(mine), "its own session, not the window's: " + mine);
            assertNull(chat.debugControl("stop"));
            assertEquals(2, window.size(), "the stop went to its own session, not the window");
            Await.until(
                    () -> "SUSPENDED".equals(chat.debugState().state()),
                    "once its session ended, the window owns the folder again");
        } finally {
            chat.close();
        }
    }

    /**
     * Phase 3: while any ADE session lives on the folder, the user's from the Debug pane included, the window starts
     * none of its own there, so a chat's calls stay with the folder's debugger even with a window open; once the ADE's
     * last session ends, the window owns the folder again.
     */
    @Test
    void anAdeSessionOnTheFolderKeepsEveryChatsCallsInTheAdeWhileAWindowIsOpen() throws Exception {
        List<String> window = new CopyOnWriteArrayList<>();
        McpBridge ide = new com.editora.harness.FakeBridge() {
            @Override
            public @Nullable String debugControl(String action) {
                window.add(action);
                return null;
            }

            @Override
            public DebugState debugState() {
                return new DebugState("SUSPENDED", List.of(), -1, List.of());
            }
        };
        FxTestSupport.runOnFx(() -> services.debugger()
                .start(
                        new DebugLaunch() {
                            @Override
                            public String label() {
                                return "test_shelf.py:2";
                            }

                            @Override
                            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                                dap.startPythonAttach(root, "localhost", adapter.port());
                                return null;
                            }
                        },
                        FolderDebugger.USER));
        adapter.awaitSession().awaitRequest("attach");
        WindowlessMcpBridge chat = new WindowlessMcpBridge(services, shared, shared::getSettings, () -> ide);
        try {
            String state = chat.debugState().state();
            assertTrue(List.of("STARTING", "RUNNING").contains(state), "the ADE's session, not the window's: " + state);
            assertNull(chat.debugControl("stop"));
            assertTrue(window.isEmpty(), "nothing went to the window");
            Await.until(
                    () -> "SUSPENDED".equals(chat.debugState().state()),
                    "once the ADE's session ended, the window owns the folder again");
        } finally {
            chat.close();
        }
    }
}
