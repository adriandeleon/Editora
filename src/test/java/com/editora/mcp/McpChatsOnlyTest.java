package com.editora.mcp;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The server for the ADE's chats alone (docs/ade-harness-wants.md, H1): with the MCP setting off, a request needs a
 * live chat's token as well as the bearer token, and a chat's requests are answered about its own folder, whatever
 * folder they name. Real loopback HTTP, a canned bridge, no JavaFX.
 */
class McpChatsOnlyTest {

    private static final String LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";

    private static final String GIT =
            "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"git_status\",\"arguments\":{}}}";

    @Test
    void chatsOnlyRefusesTheBearerTokenAloneAndLetsALiveChatIn(@TempDir Path dir) throws Exception {
        McpServer s = new McpServer(new McpServerTest.FakeBridge(), dir);
        AtomicBoolean only = new AtomicBoolean(true);
        s.chatsOnly(only::get);
        int port = s.start();
        String chat = McpChats.register("chat-only-1", null, dir);
        try {
            assertEquals(401, post(port, s.token(), null, null, LIST).statusCode(), "the endpoint file's token alone");
            assertEquals(
                    401, post(port, s.token(), "not-a-live-token", null, LIST).statusCode(), "a made-up chat");
            assertEquals(200, post(port, s.token(), chat, null, LIST).statusCode(), "a live chat's relay");
            assertEquals(401, post(port, null, chat, null, LIST).statusCode(), "the chat token is not a bearer token");
            assertEquals(401, hook(port, s.token(), null).statusCode(), "a terminal Claude Code's hook is refused too");

            McpChats.unregister(chat);
            assertEquals(401, post(port, s.token(), chat, null, LIST).statusCode(), "an ended chat is refused");

            only.set(false); // the MCP setting turned on: no restart
            assertEquals(200, post(port, s.token(), null, null, LIST).statusCode(), "open to the user's own clients");
        } finally {
            McpChats.unregister(chat);
            s.stop();
        }
    }

    @Test
    void aChatsRequestsAreAnsweredAboutItsOwnFolderWhateverTheyName(@TempDir Path dir) throws Exception {
        McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
        McpServer s = new McpServer(bridge, dir);
        s.chatsOnly(() -> true);
        int port = s.start();
        Path own = dir.resolve("worktree").toAbsolutePath();
        String chat = McpChats.register("chat-only-2", null, own);
        try {
            Path other = dir.resolve("someone-else").toAbsolutePath();
            assertEquals(200, post(port, s.token(), chat, other.toString(), GIT).statusCode());
            assertEquals(own.normalize(), bridge.scopes.getLast(), "the chat's folder, not the one the request named");
            assertFalse(bridge.scopes.contains(other.normalize()));
        } finally {
            McpChats.unregister(chat);
            s.stop();
        }
    }

    @Test
    void theRulesArePure() {
        assertTrue(McpServer.letIn(false, null), "anyone with the bearer token while MCP is on");
        assertFalse(McpServer.letIn(true, null));
        assertFalse(McpServer.letIn(true, "nobody-holds-this"));
        String chat = McpChats.register("chat-only-3", null, Path.of("relative")); // not absolute: no folder kept
        try {
            assertTrue(McpServer.letIn(true, chat));
            McpChats.Chat c = McpChats.chatFor(chat);
            assertNull(c == null ? "missing" : c.folder(), "a relative folder is no folder");
            Path named = Path.of("/named").toAbsolutePath();
            assertEquals(named, McpServer.rootFor(named, c), "no folder of its own: the one named");
            assertEquals(named, McpServer.rootFor(named, null), "no chat: the one named");
            Path own = Path.of("/own/x/..").toAbsolutePath();
            String pinned = McpChats.register("chat-only-4", null, own);
            try {
                assertEquals(own.normalize(), McpServer.rootFor(named, McpChats.chatFor(pinned)));
                assertEquals(own.normalize(), McpServer.rootFor(null, McpChats.chatFor(pinned)));
                assertTrue(McpChats.anyHeld());
            } finally {
                McpChats.unregister(pinned);
            }
        } finally {
            McpChats.unregister(chat);
        }
    }

    private static HttpResponse<String> post(
            int port, @Nullable String bearer, @Nullable String chat, @Nullable String root, String body)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) {
            b.header("Authorization", "Bearer " + bearer);
        }
        if (chat != null) {
            b.header(McpChats.TOKEN_HEADER, chat);
        }
        if (root != null) {
            b.header(McpServer.ROOT_HEADER, McpStdio.headerValue(root));
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> hook(int port, String bearer, @Nullable String chat) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/hook"))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", "Bearer " + bearer)
                .POST(HttpRequest.BodyPublishers.ofString("{}"));
        if (chat != null) {
            b.header(McpChats.TOKEN_HEADER, chat);
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }
}
