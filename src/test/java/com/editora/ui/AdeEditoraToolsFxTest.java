package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.io.AtomicFileWrite;
import com.editora.mcp.McpServer;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Editora's MCP tools in ADE chats (docs/ade-sessions.md, "Editora's tools"): an ADE chat's agent is offered the
 * {@code editora} MCP server on the IDE's terms, its {@code --root} the chat's folder; with only the ADE open the server
 * still runs (started for the ADE, or kept when the last IDE window closes), and a tool call about the chat's folder is
 * answered by the folder's windowless bridge. Before, ADE chats were offered no server at all.
 */
@Tag("fx")
class AdeEditoraToolsFxTest {

    private static final long DELAY = 1_000;
    private static final ObjectMapper M = new ObjectMapper();

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AtomicLong now = new AtomicLong(1_000_000);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
        assertNull(MainController.mcpServer, "no MCP server outlives the test");
    }

    /** The app with an IDE window and an ADE window, the MCP server on or off from the start. */
    private AdeSessions openAde(boolean mcp) throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setMcpSupport(mcp);
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = () -> {});
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.idleForTest(now::get, DELAY, 6));
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat in the project with {@code prompt}, shown; returns its record id. */
    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    /** Every {@code KEY[[…]]} the chat's agent answered, in order. */
    private static List<String> answers(AdeSessions sessions, String id, String key) {
        String text;
        try {
            text = FxTestSupport.callOnFx(() -> replies(sessions.chat(id).transcript()));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        // Up to the first "]]" that is not followed by another "]": a JSON answer may end in "]]]".
        Matcher m = Pattern.compile(Pattern.quote(key) + "\\[\\[(.*?)]](?!])").matcher(text);
        List<String> out = new java.util.ArrayList<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** Waits for the chat's {@code n}th {@code KEY[[…]]} answer and returns it. */
    private String awaitAnswer(AdeSessions sessions, String id, String key, int n) throws Exception {
        Await.until(() -> answers(sessions, id, key).size() >= n, "the agent's answer " + key + " #" + n);
        return answers(sessions, id, key).get(n - 1);
    }

    /** The MCP servers a {@code MCP[[…]]} answer lists. */
    private static JsonNode servers(String answer) throws Exception {
        JsonNode servers = M.readTree(answer);
        assertTrue(servers.isArray(), answer);
        return servers;
    }

    private void assertEditoraWithRoot(JsonNode servers) {
        assertEquals(1, servers.size(), servers.toString());
        JsonNode editora = servers.get(0);
        assertEquals("editora", editora.path("name").asText());
        List<String> args = new java.util.ArrayList<>();
        editora.path("args").forEach(a -> args.add(a.asText()));
        int mcp = args.indexOf("mcp");
        assertTrue(mcp >= 0, args.toString());
        int root = args.indexOf("--root");
        assertTrue(root > mcp, "the chat's folder: " + args);
        assertEquals(project.toString(), args.get(root + 1));
    }

    private static boolean serverRunning() {
        McpServer s = MainController.mcpServer;
        return s != null && s.isRunning();
    }

    @Test
    void anAdeChatsSessionNewAndResumeCarryEditorasServerWhileTheSettingIsOn() throws Exception {
        AdeSessions sessions = openAde(true);
        String first = startChat(sessions, "first #mcp");
        assertEditoraWithRoot(servers(awaitAnswer(sessions, first, "MCP", 1)));

        // Released while idle, the chat resumes as it is sent a prompt: session/resume offers the server too.
        String second = startChat(sessions, "second #echo");
        Await.until(() -> answers(sessions, second, "PROMPT").size() == 1, "the second chat answered");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            assertTrue(sessions.list().select(first));
            sessions.send("again #mcp");
        });
        assertEditoraWithRoot(servers(awaitAnswer(sessions, first, "MCP", 2)));

        // Turned off in Settings: a new chat and a resumed one are offered none.
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setAgentEditoraTools(false));
        String off = startChat(sessions, "off #mcp");
        assertEquals(0, servers(awaitAnswer(sessions, off, "MCP", 1)).size(), "none when off");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(second));
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            assertTrue(sessions.list().select(first));
            sessions.send("off again #mcp");
        });
        assertEquals(0, servers(awaitAnswer(sessions, first, "MCP", 3)).size(), "a resume is offered none either");
    }

    /**
     * The last IDE window closes with the ADE open: its MCP server stays, for the ADE's chats, owned by no window; a
     * chat's tool call about a file in its folder, and a path-less search, are answered by the folder's windowless
     * bridge through {@code editora mcp --root}.
     */
    @Test
    void withOnlyTheAdeOpenAChatsToolCallsReachItsFolderThroughTheWindowlessBridge() throws Exception {
        AdeSessions sessions = openAde(true);
        Await.until(AdeEditoraToolsFxTest::serverRunning, "the IDE window's MCP server runs");
        McpServer started = MainController.mcpServer;
        Path file = Files.writeString(project.resolve("notes.txt"), "written on disk by the test\n");
        FxTestSupport.runOnFx(() -> {
            assertSame(fx.controller, MainController.mcpOwner);
            assertTrue(fx.windowManager.requestClose(fx.controller), "only the ADE now");
            assertSame(started, MainController.mcpServer, "the same server, its port and token");
            assertNull(MainController.mcpOwner, "kept for the ADE, owned by no window");
            assertTrue(fx.windowManager.liveControllers().isEmpty());
        });
        String id = startChat(sessions, "#mcpcall read_buffer {\"path\":\"" + jsonPath(file) + "\"}");
        String read = awaitAnswer(sessions, id, "MCPCALL", 1);
        assertTrue(read.contains("written on disk by the test"), "read from its folder, with no window: " + read);

        FxTestSupport.runOnFx(() -> sessions.send("#mcpcall find_in_files {\"query\":\"written on disk\"}"));
        String found = awaitAnswer(sessions, id, "MCPCALL", 2);
        assertFalse(found.startsWith("ERROR") || found.startsWith("ISERROR"), found);
        assertTrue(found.contains("notes.txt"), "a call naming no file searched the chat's folder: " + found);
    }

    /**
     * A launch that opened only the ADE, with the MCP setting off (the default): the first chat starts the server for
     * the ADE's chats alone (docs/ade-harness-wants.md, H1), owned by no window, and its calls work through its relay;
     * a client with only the endpoint file's token is refused. The chats' own setting turned off stops it; with MCP on
     * as well it would stay, open to every client, as before.
     */
    @Test
    void anAdeOnlyLaunchStartsTheServerForItsChatsAloneWithMcpOff() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> {
            assertTrue(fx.windowManager.requestClose(fx.controller), "only the ADE now");
            assertNull(MainController.mcpServer, "nothing runs until a chat needs it");
            assertFalse(fx.shared.getSettings().isMcpSupport());
            assertTrue(fx.shared.getSettings().isAgentEditoraTools(), "the chats' tools: on by default");
        });
        String id = startChat(sessions, "#mcp");
        assertEditoraWithRoot(servers(awaitAnswer(sessions, id, "MCP", 1)));
        Await.until(AdeEditoraToolsFxTest::serverRunning, "the ADE started the server, MCP off");
        FxTestSupport.runOnFx(() -> assertNull(MainController.mcpOwner, "no window owns it"));
        Path file = Files.writeString(project.resolve("a.txt"), "only the ADE\n");
        FxTestSupport.runOnFx(() -> sessions.send("#mcpcall read_buffer {\"path\":\"" + jsonPath(file) + "\"}"));
        assertTrue(awaitAnswer(sessions, id, "MCPCALL", 1).contains("only the ADE"), "the chat's calls work");

        McpServer server = MainController.mcpServer;
        java.net.http.HttpResponse<String> outside = java.net.http.HttpClient.newHttpClient()
                .send(
                        java.net.http.HttpRequest.newBuilder(java.net.URI.create(server.url()))
                                .header("Authorization", "Bearer " + server.token())
                                .header("Content-Type", "application/json")
                                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                                .build(),
                        java.net.http.HttpResponse.BodyHandlers.ofString());
        assertEquals(401, outside.statusCode(), "the endpoint file's token alone: refused while MCP is off");

        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setAgentEditoraTools(false);
            fx.windowManager.broadcastSettingsApplied();
            assertNull(MainController.mcpServer, "the chats opted out, MCP off: the server stops");
        });
        String none = startChat(sessions, "#mcp");
        assertEquals(0, servers(awaitAnswer(sessions, none, "MCP", 1)).size(), "and a new chat gets no tools");
    }

    /**
     * MCP turned off in an IDE window while an ADE chat is connected: the window's server is kept for the ADE's chats
     * alone, owned by no window (docs/ade-harness-wants.md, H1), and the chat's calls go on working.
     */
    @Test
    void turningMcpOffKeepsTheServerForConnectedChats() throws Exception {
        AdeSessions sessions = openAde(true);
        Await.until(AdeEditoraToolsFxTest::serverRunning, "the IDE window's MCP server runs");
        McpServer started = MainController.mcpServer;
        String id = startChat(sessions, "#mcp");
        assertEditoraWithRoot(servers(awaitAnswer(sessions, id, "MCP", 1)));
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setMcpSupport(false);
            fx.controller.applyMcpSupport();
            fx.windowManager.broadcastSettingsApplied();
            assertSame(started, MainController.mcpServer, "kept: the same server, port and token");
            assertNull(MainController.mcpOwner, "owned by no window, open to the chats alone");
        });
        Path file = Files.writeString(project.resolve("kept.txt"), "kept for the chat\n");
        FxTestSupport.runOnFx(() -> sessions.send("#mcpcall read_buffer {\"path\":\"" + jsonPath(file) + "\"}"));
        assertTrue(awaitAnswer(sessions, id, "MCPCALL", 1).contains("kept for the chat"));
    }

    /**
     * Idle release ends the chat's relay with its agent: {@code editora mcp} is the agent's child, and an agent's
     * process tree goes when it is released. One relay per live chat, never one per released chat.
     */
    @Test
    void idleReleaseEndsTheChatsRelay() throws Exception {
        AdeSessions sessions = openAde(true);
        String first = startChat(sessions, "#mcpstart");
        String pid = awaitAnswer(sessions, first, "MCPPID", 1);
        ProcessHandle relay = ProcessHandle.of(Long.parseLong(pid)).orElseThrow();
        // The relay the chat was offered (the JDK cannot read so long a command line back), running.
        assertTrue(relay.isAlive(), "the chat's relay runs");
        assertEditoraWithRoot(servers(awaitAnswer(sessions, first, "MCP", 1)));
        String second = startChat(sessions, "second #echo");
        Await.until(() -> answers(sessions, second, "PROMPT").size() == 1, "the second chat answered");
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
        });
        Await.until(() -> !relay.isAlive(), "the relay ended with the released agent");
    }

    /**
     * An IDE window that opens while the ADE's server runs takes it over (calls that name no file then go to it); the
     * Editora Agent, whose tools are in-process, is offered no server; a private folder's chat gets one without
     * {@code --root}.
     */
    @Test
    void aWindowTakesTheAdesServerOverAndTheEditoraAgentIsOfferedNone() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setMcpSupport(true);
            AdeChatPlace place = new AdeChatPlace(sessions.chatOwner(), project);
            AgentSession chat = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));
            chat.setAgent(AcpAgentRegistry.AgentDef.EDITORA);
            assertEquals(List.of(), place.ops().editoraTools(), "the Editora Agent has its tools in-process");
            assertNull(MainController.mcpServer, "and no server is started for it");

            AdeChatPlace privateFolder = new AdeChatPlace(sessions.chatOwner(), null);
            AgentSession inPrivate =
                    privateFolder.bind(new AgentSession(privateFolder, AtomicFileWrite.systemFileOperations()));
            inPrivate.setAgent(AcpAgentRegistry.AgentDef.CLAUDE);
            List<AcpJson.McpServer> tools = privateFolder.ops().editoraTools();
            assertEquals(1, tools.size());
            assertFalse(tools.get(0).args().contains("--root"), "no folder yet: the server's own window answers");
            assertNotNull(MainController.mcpServer, "started for the ADE");
            assertNull(MainController.mcpOwner);

            fx.controller.applyMcpSupport(); // a window applies MCP as it opens
            assertSame(fx.controller, MainController.mcpOwner, "the IDE window took it over");
            chat.dispose();
            inPrivate.dispose();
        });
    }

    /**
     * What the server answers through while no IDE window owns it: an open IDE window's file goes to that window, and
     * with none open a call that names no file, a project to open or a loose file is refused with the reason, never
     * opened. A server that failed to start for the ADE is forgotten, so the next chat tries again; one stopped while
     * it started is stopped once it has.
     */
    @Test
    void theAppRouterAnswersWithNoWindowAndAFailedOrStoppedStartIsForgotten() throws Exception {
        openAde(false);
        Path file = Files.writeString(project.resolve("a.txt"), "a\n");
        McpWindowRouter.AppWindows app = new McpWindowRouter.AppWindows(fx.windowManager, dir);
        assertSame(fx.controller, app.home(), "the open IDE window takes the calls that name no file");
        List<McpWindowRouter.Route> routes = app.routes(file);
        assertSame(fx.controller, routes.getFirst().bridge());
        assertTrue(routes.getFirst().home());
        assertEquals(dir, app.configDirectory());

        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));
        IllegalStateException none =
                org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, app::home);
        assertEquals(McpWindowRouter.NO_HOME, none.getMessage());
        assertTrue(app.routes(file).isEmpty(), "no window and no chat: nowhere to go");
        IllegalStateException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> app.openProject(project));
        assertTrue(refused.getMessage().contains(project.toString()), refused.getMessage());
        assertEquals(WindowlessMcpBridge.NO_WINDOW, app.openLoose(file, 1, 1));

        FxTestSupport.runOnFx(() -> {
            McpServer failed = new McpServer(WindowMcpSupport.appRouter(fx.windowManager), dir.resolve("config"));
            MainController.mcpServer = failed;
            WindowMcpSupport.startedForAde(failed, new java.io.IOException("the port was refused"));
            assertNull(MainController.mcpServer, "forgotten: the next chat starts another");
        });
        McpServer late = new McpServer(WindowMcpSupport.appRouter(fx.windowManager), dir.resolve("config"));
        late.start(); // as ensureForAde's thread does, while MCP was turned off meanwhile
        assertTrue(late.isRunning());
        FxTestSupport.runOnFx(() -> {
            assertNull(MainController.mcpServer, "turned off while it started");
            WindowMcpSupport.startedForAde(late, null);
        });
        Await.until(() -> !late.isRunning(), "a server stopped while it started is stopped once it has");
    }

    /** {@code path} as a JSON string's content (a Windows path's backslashes escaped). */
    private static String jsonPath(Path path) {
        return path.toString().replace("\\", "\\\\");
    }
}
