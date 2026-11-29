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

    private String event(String json) throws Exception {
        var e = McpHook.event(m.readTree(json), m);
        return e == null ? null : e.toString();
    }

    @Test
    void anEditOrWriteIsPreAndTheEndOfATurnIsStop() throws Exception {
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"pre\",\"path\":\"/r/A.java\"}",
                event("{\"hook_event_name\":\"PreToolUse\",\"session_id\":\"s1\",\"tool_name\":\"Edit\","
                        + "\"tool_input\":{\"file_path\":\"/r/A.java\"}}"));
        assertEquals(
                "{\"event\":\"pre\",\"path\":\"/r/n.ipynb\"}",
                event("{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"NotebookEdit\","
                        + "\"tool_input\":{\"notebook_path\":\"/r/n.ipynb\"}}"));
        assertEquals(
                "{\"session\":\"s1\",\"event\":\"stop\"}",
                event("{\"hook_event_name\":\"Stop\",\"session_id\":\"s1\"}"));
        assertNull(event(
                "{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"Read\",\"tool_input\":{\"file_path\":\"/r/A\"}}"));
        assertNull(
                event(
                        "{\"hook_event_name\":\"PreToolUse\",\"tool_name\":\"Write\",\"tool_input\":{\"file_path\":\"rel\"}}"),
                "a relative path is not followed");
        assertNull(event("{\"hook_event_name\":\"UserPromptSubmit\"}"));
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
                + "\"tool_input\":{\"file_path\":\"/r/New.java\"}}";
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
            assertEquals(List.of("pre s9 /r/New.java", "stop s9 null"), heard);
        } finally {
            server.stop();
        }
    }
}
