package com.editora.mcp;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import com.editora.config.ConfigManager;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * {@code editora hook}: what Claude Code's hooks run (the plugin's {@code hooks/hooks.json}), so the running Editora
 * sees a terminal session's changes as agent turns. It reads the hook's JSON from standard input: before an Edit,
 * Write, MultiEdit or NotebookEdit ({@code PreToolUse}) it sends {@code pre} with the file, so Editora keeps the file
 * as it is now; when the turn ends ({@code Stop}) it sends {@code stop}. It posts to the editor's {@code /hook}
 * endpoint with the token from {@code mcp-endpoint.json}.
 *
 * <p>It never stands in Claude Code's way: no output, exit 0 whatever happens (no editor running, MCP off, a bad
 * input), and a short time limit.
 */
public final class McpHook {

    public static final String COMMAND = "hook";

    /** How long the hook waits for the editor at most. */
    static final Duration TIMEOUT = Duration.ofSeconds(3);

    private McpHook() {}

    public static int main(List<String> args) {
        try {
            McpStdio.Options o = McpStdio.parse(args);
            Path dir = ConfigManager.configDirFor(o.configDir(), o.dev());
            run(dir, System.in, HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        } catch (RuntimeException | IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // Never fail Claude Code's tool call over this.
        }
        return 0;
    }

    /** Reads one hook input from {@code in} and tells the editor, when there is one to tell. */
    static void run(Path configDir, InputStream in, HttpClient http) throws IOException, InterruptedException {
        ObjectMapper m = new ObjectMapper();
        JsonNode input = m.readTree(in.readNBytes(1 << 20));
        ObjectNode event = event(input, m);
        McpStdio.Endpoint endpoint = McpStdio.readEndpoint(configDir, m);
        if (event == null || endpoint == null) {
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(hookUri(endpoint.url()))
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + endpoint.token())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(event.toString(), StandardCharsets.UTF_8))
                .build();
        http.send(request, HttpResponse.BodyHandlers.discarding());
    }

    /** {@code /hook} beside the endpoint's {@code /mcp}. Pure. */
    static URI hookUri(URI mcp) {
        return mcp.resolve("/hook");
    }

    /** The event to send for a Claude Code hook input, or null for one Editora does not follow. Pure. */
    static @Nullable ObjectNode event(@Nullable JsonNode input, ObjectMapper m) {
        if (input == null || !input.isObject()) {
            return null;
        }
        String hook = input.path("hook_event_name").asText("");
        ObjectNode e = m.createObjectNode();
        if (input.hasNonNull("session_id")) {
            e.put("session", input.get("session_id").asText());
        }
        if ("Stop".equals(hook) || "SubagentStop".equals(hook)) {
            e.put("event", "stop");
            return e;
        }
        if (!"PreToolUse".equals(hook)) {
            return null;
        }
        String tool = input.path("tool_name").asText("");
        if (!List.of("Edit", "Write", "MultiEdit", "NotebookEdit").contains(tool)) {
            return null;
        }
        JsonNode ti = input.path("tool_input");
        String path = ti.hasNonNull("file_path")
                ? ti.get("file_path").asText()
                : ti.path("notebook_path").asText("");
        if (path.isBlank() || !Path.of(path).isAbsolute()) {
            return null;
        }
        e.put("event", "pre");
        e.put("path", path);
        return e;
    }
}
