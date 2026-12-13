package com.editora.ui;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.browser.ChatBrowsers;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import com.editora.web.Browsers;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * B5's "done when" (docs/ade-browser.md): a host not on loopback is asked about once per chat, and a denied host does
 * not load. An ADE chat's agent ({@link FakeAcpAgent}, through the chat's {@code editora mcp} relay) opens a page of a
 * server on this computer's network address, which the site rule does not take for this computer's own: a card in the
 * chat's transcript asks; Allow for this chat opens it, and the next page of that host opens unasked; another host,
 * denied, is never requested from the server, and is refused unasked after that. Real headless Chrome; skipped where
 * there is none, or no network address.
 */
@Tag("fx")
class AdeSiteRuleChromeFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private HttpServer server;

    /** The Host header of every request the server got. */
    private final List<String> hosts = new CopyOnWriteArrayList<>();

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
            made.shutdown();
        }
        ChatBrowsers.setAppForTest(null);
        if (server != null) {
            server.stop(0);
        }
        assertNull(MainController.mcpServer, "no MCP server outlives the test");
    }

    /** One of this computer's IPv4 addresses that is not loopback, or null. */
    private static @Nullable String networkAddress() throws Exception {
        for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp() || nic.isLoopback()) {
                continue;
            }
            for (InetAddress a : Collections.list(nic.getInetAddresses())) {
                if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
                    return a.getHostAddress();
                }
            }
        }
        return null;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Every {@code MCPCALL[[…]]} the chat's agent answered, in order. */
    private static List<String> calls(AdeSessions sessions, String id) {
        String text;
        try {
            text = FxTestSupport.callOnFx(() -> {
                StringBuilder out = new StringBuilder();
                for (TranscriptEvent e : sessions.chat(id).transcript().entries()) {
                    if (e instanceof TranscriptEvent.AgentText t) {
                        out.append(t.text());
                    }
                }
                return out.toString();
            });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        Matcher m = Pattern.compile("MCPCALL\\[\\[(.*?)]](?!])", Pattern.DOTALL).matcher(text);
        List<String> out = new ArrayList<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** The card waiting in chat {@code id}'s transcript. */
    private static TranscriptEvent.Permission awaitCard(AdeSessions sessions, String id) throws Exception {
        AtomicReference<TranscriptEvent.Permission> card = new AtomicReference<>();
        Await.until(
                () -> onFx(() -> {
                    TranscriptModel t = sessions.chat(id).transcript();
                    if (t.pendingPermissions() == 0) {
                        return false;
                    }
                    for (TranscriptEvent e : t.entries()) {
                        if (e instanceof TranscriptEvent.Permission p) {
                            card.set(p);
                        }
                    }
                    return card.get() != null;
                }),
                "a site card in " + id);
        return card.get();
    }

    private static int cards(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> (int) sessions.chat(id).transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Permission)
                .count());
    }

    @Test
    void aHostOffLoopbackIsAskedAboutOncePerChatAndADeniedHostDoesNotLoad() throws Exception {
        assumeFalse(Browsers.chromiumPrograms().isEmpty(), "no Chrome, Edge, Chromium, Brave or Vivaldi installed");
        String ip = networkAddress();
        assumeTrue(ip != null, "no network address but loopback");
        ChatBrowsers.setAppForTest(null);
        server = HttpServer.create(new InetSocketAddress(0), 0); // every interface, so the network address answers
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            hosts.add(String.valueOf(exchange.getRequestHeaders().getFirst("Host"))
                    .toLowerCase(Locale.ROOT));
            byte[] page = ("<!doctype html><title>Page "
                            + exchange.getRequestURI().getPath() + "</title><p>hi")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        String allowed = "http://" + ip + ":" + port + "/";
        String other = "other-host.invalid"; // never resolved: denied before the browser is asked
        String denied = "http://" + other + ":" + port + "/";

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

        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.AgentText t
                                        && t.text().contains("MCP[["))
                        && !sessions.chat(id).transcript().busy()),
                "the chat's first turn done");
        String turn = "#mcpcall browser_open {\"url\":\"" + allowed + "a\"}\n"
                + "#mcpcall browser_open {\"url\":\"" + allowed + "b\"}\n"
                + "#mcpcall browser_open {\"url\":\"" + denied + "c\"}\n"
                + "#mcpcall browser_open {\"url\":\"" + denied + "d\"}";
        FxTestSupport.runOnFx(() -> sessions.send(turn));

        // The first open asks, on a card that names the host.
        TranscriptEvent.Permission first = awaitCard(sessions, id);
        assertEquals(tr("ade.siteAsk.title", ip), first.request().title());
        assertEquals(
                List.of(tr("ade.siteAsk.once"), tr("ade.siteAsk.chat"), tr("ade.siteAsk.deny")),
                first.request().options().stream().map(o -> o.name()).toList());
        assertTrue(hosts.isEmpty(), "nothing requested while the card waits: " + hosts);
        FxTestSupport.runOnFx(
                () -> sessions.chat(id).transcript().settlePermission(first.id(), AdeSessionTools.SITE_CHAT_OPTION));

        // The second host asks too; Deny.
        Await.until(() -> onFx(() -> cards(sessions, id) == 2), "the second host's card");
        TranscriptEvent.Permission second = awaitCard(sessions, id);
        assertEquals(tr("ade.siteAsk.title", other), second.request().title());
        FxTestSupport.runOnFx(
                () -> sessions.chat(id).transcript().settlePermission(second.id(), AdeSessionTools.SITE_DENY_OPTION));

        Await.until(() -> calls(sessions, id).size() == 4, "the agent's four calls answered");
        List<String> calls = calls(sessions, id);
        assertTrue(calls.get(0).contains("Title: Page /a"), calls.get(0));
        assertTrue(calls.get(1).contains("Title: Page /b"), "the same host, unasked: " + calls.get(1));
        assertTrue(calls.get(2).contains("denied " + other), calls.get(2));
        assertTrue(calls.get(3).contains("denied " + other) && calls.get(3).contains("Do not ask again"), calls.get(3));
        assertEquals(2, cards(sessions, id), "one card per host: the denied host is not asked about again");
        assertTrue(hosts.stream().noneMatch(h -> h.startsWith(other)), "the denied host never loaded: " + hosts);
        assertTrue(hosts.contains(ip + ":" + port), hosts.toString());
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        assertFalse(browsers.driving(id), "no call left driving the tab");

        // B5's links, through the window as the app builds it: a transcript's link to this computer opens in the
        // Preview pane, on the chat's own tab.
        AdePanes panes = FxTestSupport.callOnFx(() -> (AdePanes) sessions.panes());
        FxTestSupport.runOnFx(() -> sessions.openLink("http://127.0.0.1:" + port + "/linked"));
        assertEquals("preview", FxTestSupport.callOnFx(panes::shown));
        Await.until(() -> titleIs(browsers, id, "Page /linked"), "the link opened in the chat's tab");
        assertTrue(hosts.contains("127.0.0.1:" + port), hosts.toString());

        // An HTML file of the folder opens served from it, and reloads when the agent writes it.
        Path html = Files.writeString(project.resolve("index.html"), "<!doctype html><title>v1</title><p>one");
        FxTestSupport.runOnFx(() -> panes.previewHtml(project, html));
        Await.until(() -> titleIs(browsers, id, "v1"), "the HTML file served in the Preview pane");
        String served = browsers.tab(id).url();
        assertTrue(served.startsWith("http://127.0.0.1:") && served.endsWith("/index.html"), served);
        Files.writeString(html, "<!doctype html><title>v2</title><p>two");
        FxTestSupport.runOnFx(() -> sessions.chat(id)
                .transcript()
                .add(new TranscriptEvent.ToolCall(new com.editora.agent.AcpJson.ToolCall(
                        "write-1",
                        "Write index.html",
                        "edit",
                        "completed",
                        List.of(new com.editora.agent.AcpJson.Location(html.toString(), null)),
                        "",
                        null))));
        Await.until(() -> titleIs(browsers, id, "v2"), "the page reloaded on the agent's write");
    }

    private static boolean titleIs(ChatBrowsers browsers, String chatId, String title) {
        try {
            return title.equals(browsers.tab(chatId).title());
        } catch (com.editora.browser.BrowserException e) {
            return false;
        }
    }
}
