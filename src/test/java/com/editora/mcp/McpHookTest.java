package com.editora.mcp;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** {@code editora hook}: which Claude Code hook inputs it passes on, and the round trip to a running server's /hook. */
class McpHookTest {

    private final ObjectMapper m = new ObjectMapper();

    /** An absolute path as this OS writes it ({@code /r/A.java} is not absolute on Windows), and as JSON text. */
    private static final String A = Path.of("/r/A.java").toAbsolutePath().toString();

    private static final String NEW = Path.of("/r/New.java").toAbsolutePath().toString();

    private String json(String path) throws Exception {
        return m.writeValueAsString(path);
    }

    private String event(String json) throws Exception {
        var e = McpHook.event(m.readTree(json), m);
        return e == null ? null : e.toString();
    }

    @Test
    void anEditOrWriteIsPreAndTheEndOfATurnIsStop() throws Exception {
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"pre\",\"path\":" + json(A) + "}",
                event("{\"hook_event_name\":\"PreToolUse\",\"session_id\":\"s1\",\"tool_name\":\"Edit\","
                        + "\"tool_input\":{\"file_path\":" + json(A) + "}}"));
        String notebook = Path.of("/r/n.ipynb").toAbsolutePath().toString();
        assertEquals(
                "{\"event\":\"pre\",\"path\":" + json(notebook) + "}",
                event("{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"NotebookEdit\","
                        + "\"tool_input\":{\"notebook_path\":" + json(notebook) + "}}"));
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"stop\"}",
                event("{\"hook_event_name\":\"Stop\",\"session_id\":\"s1\"}"));
        assertNull(event(
                "{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"Read\",\"tool_input\":{\"file_path\":\"/r/A\"}}"));
        assertNull(
                event(
                        "{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"Write\",\"tool_input\":{\"file_path\":\"rel\"}}"),
                "a relative path is not followed");
        assertNull(event("{\"hook_event_name\":\"SessionStart\"}"));
        assertNull(event("[]"));
        assertEquals(URI.create("http://127.0.0.1:5/hook"), McpHook.hookUri(URI.create("http://127.0.0.1:5/mcp")));
    }

    @Test
    void theHookReachesTheRunningEditorsBridgeAndIsQuietWithoutOne(@TempDir Path dir) throws Exception {
        List<String> heard = new ArrayList<>();
        McpBridge bridge = new McpToolsTest.StubBridge() {
            @Override
            public void agentHookEvent(String event, String session, String path) {
                heard.add(event + " " + session + " " + path);
            }
        };
        HttpClient http = HttpClient.newHttpClient();
        String pre = "{\"hook_event_name\":\"PreToolUse\",\"session_id\":\"s9\",\"tool_name\":\"Write\","
                + "\"tool_input\":{\"file_path\":" + json(NEW) + "}}";
        McpHook.run(dir, new ByteArrayInputStream(pre.getBytes(StandardCharsets.UTF_8)), http); // no editor: no-op
        assertEquals(List.of(), heard);

        McpServer server = new McpServer(bridge, dir);
        server.start();
        try {
            McpHook.run(dir, new ByteArrayInputStream(pre.getBytes(StandardCharsets.UTF_8)), http);
            McpHook.run(
                    dir,
                    new ByteArrayInputStream(
                            "{\"hook_event_name\":\"Stop\",\"session_id\":\"s9\"}".getBytes(StandardCharsets.UTF_8)),
                    http);
            assertEquals(List.of("pre s9 " + NEW, "stop s9 null"), heard);
        } finally {
            server.stop();
        }
    }
    /**
     * MCP review 2026-11-29, finding 35: a subagent's end counted as the end of the turn, so the main turn's later
     * edits started a new one; and a turn the user interrupted got no {@code Stop}, so it ran into the next. A
     * subagent's end is passed over, and the next prompt ends a turn still open.
     */
    @Test
    void aSubagentsEndIsNotTheTurnsAndANewPromptEndsATurnLeftOpen() throws Exception {
        assertNull(
                event("{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"agent_id\":\"a1\"}"),
                "the main turn goes on");
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"stop\"}",
                event("{\"hook_event_name\":\"UserPromptSubmit\",\"session_id\":\"s1\",\"prompt\":\"go on\"}"));
    }

    /**
     * MCP review 2026-11-29, finding 36: the hook's client used the system proxy settings, so a user who changed
     * {@code http.nonProxyHosts} sent the token to the proxy. Like {@code editora mcp}'s, it never uses one.
     */
    @Test
    void theHookNeverGoesThroughAProxy() {
        HttpClient client = McpHook.client();
        assertEquals(java.util.Optional.of(HttpClient.Builder.NO_PROXY), client.proxy());
        assertEquals(HttpClient.Redirect.NEVER, client.followRedirects());
    }

    /**
     * MCP review 2026-11-29, finding 10: the hook read the first MiB of its input and parsed that, so a Write of a
     * bigger file was cut in two, failed to parse, and sent nothing. Its file is found however long the content.
     */
    @Test
    void aWriteOfABigFileIsStillSeen() throws Exception {
        String content = "x".repeat(3 * 1024 * 1024);
        String input = "{\"session_id\":\"s1\",\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"Write\","
                + "\"tool_input\":{\"content\":" + json(content) + ",\"file_path\":" + json(NEW) + ",\"n\":[1,{}]},"
                + "\"transcript_path\":\"/t\"}";
        var essentials = McpHook.essentials(
                new java.io.ByteArrayInputStream(input.getBytes(java.nio.charset.StandardCharsets.UTF_8)), m);
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"pre\",\"path\":" + json(NEW) + "}",
                String.valueOf(McpHook.event(essentials, m)));
        assertEquals(
                null,
                McpHook.essentials(
                        new java.io.ByteArrayInputStream("[1]".getBytes(java.nio.charset.StandardCharsets.UTF_8)), m),
                "not an object");
    }
}
