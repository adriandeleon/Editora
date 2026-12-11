package com.editora.ui;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.browser.BrowserTools;
import com.editora.browser.ChatBrowsers;
import com.editora.mcp.McpChats;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import com.editora.web.Browsers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * B3's "done when" (docs/ade-browser.md): an ADE chat's agent, in one turn, opens a test page of the app it runs,
 * clicks its button and reads the text the click changed, through Editora's MCP server and the chat's own tab of a
 * real headless Chrome. The agent is {@link FakeAcpAgent}, whose {@code #mcpcall} lines start the chat's {@code editora
 * mcp} relay, with the chat's token in its environment, as a real agent would. Skipped, with the reason, where no Chromium-family browser is installed.
 */
@Tag("fx")
class AdeBrowserToolsFxTest {

    private static final ObjectMapper M = new ObjectMapper();

    /** A button over the page's top left, whose click changes a line. */
    private static final String APP = """
            <!doctype html><html><head><title>Counter</title></head><body style="margin:0">
            <button style="position:fixed;left:0;top:0;width:300px;height:150px"
              onclick="document.getElementById('out').textContent = 'Clicked once'">Count</button>
            <div style="height:170px"></div><p id=out>Not clicked</p></body></html>""";

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private HttpServer server;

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
        ChatBrowsers made = ChatBrowsers.ifMade();
        if (made != null) {
            made.shutdown(); // the browser started for the chat, on the test's own profile
        }
        ChatBrowsers.setAppForTest(null);
        if (server != null) {
            server.stop(0);
        }
        assertNull(MainController.mcpServer, "no MCP server outlives the test");
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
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
        Matcher m = Pattern.compile(Pattern.quote(key) + "\\[\\[(.*?)]](?!])").matcher(text);
        List<String> out = new ArrayList<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    @Test
    void anAgentsTurnOpensATestPageClicksItsButtonAndReadsTheChangedText() throws Exception {
        assumeFalse(Browsers.chromiumPrograms().isEmpty(), "no Chrome, Edge, Chromium, Brave or Vivaldi installed");
        ChatBrowsers.setAppForTest(null); // the app's browser is made by the first tool call, on this test's profile
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            byte[] page = APP.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.start();
        String app = "http://127.0.0.1:" + server.getAddress().getPort() + "/";

        Path project = Files.createDirectories(dir.resolve("project")).toRealPath();
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setMcpSupport(true);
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

        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "#mcp"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);

        // The relay is the chat's: it holds the chat's token, in its environment and never on its command line, so its
        // browser tools act on the chat's tab.
        Await.until(() -> answers(sessions, id, "MCP").size() == 1, "the servers offered");
        JsonNode servers = M.readTree(answers(sessions, id, "MCP").getFirst());
        List<String> args = new ArrayList<>();
        servers.path(0).path("args").forEach(a -> args.add(a.asText()));
        JsonNode env = servers.path(0).path("env").path(0);
        assertEquals(McpChats.TOKEN_ENV, env.path("name").asText(), servers.toString());
        String token = env.path("value").asText();
        assertFalse(token.isBlank());
        assertTrue(args.stream().noneMatch(a -> a.contains(token) || a.equals("--chat")), args.toString());

        // One turn: open the app, click the button where it is, read the page.
        String turn = "#mcpcall browser_open {\"url\":\"" + app + "\"}\n"
                + "#mcpcall browser_click {\"x\":150,\"y\":75}\n"
                + "#mcpcall browser_read {}";
        FxTestSupport.runOnFx(() -> sessions.send(turn));

        Await.until(() -> answers(sessions, id, "MCPCALL").size() == 3, "the agent's three calls answered");
        List<String> calls = answers(sessions, id, "MCPCALL");
        String opened = calls.get(0);
        String clicked = calls.get(1);
        String read = calls.get(2);
        for (String c : calls) {
            assertFalse(c.startsWith("ERROR") || c.startsWith("ISERROR") || c.startsWith("failed"), c);
        }
        assertTrue(opened.startsWith(BrowserTools.DATA_LINE) && opened.contains("Title: Counter"), opened);
        assertTrue(clicked.contains("Clicked the point (150, 75)."), clicked);
        assertTrue(read.contains("text \"Clicked once\""), "the text the click changed: " + read);
        assertFalse(read.contains("Not clicked"), read);

        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        assertTrue(browsers.hasTab(id), "the chat's own tab");
        assertFalse(browsers.driving(id), "no call left driving it");
    }
}
