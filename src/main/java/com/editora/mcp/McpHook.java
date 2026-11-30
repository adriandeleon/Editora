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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * {@code editora hook}: what Claude Code's hooks run (the plugin's {@code hooks/hooks.json}), so the running Editora
 * sees a terminal session's changes as agent turns. It reads the hook's JSON from standard input: before an Edit,
 * Write, MultiEdit or NotebookEdit ({@code PreToolUse}) it sends {@code pre} with the file, so Editora keeps the file
 * as it is now; when the turn ends ({@code Stop}) it sends {@code stop}. It posts to the editor's {@code /hook}
 * endpoint with the token from {@code mcp-endpoint.json}. A subagent's end ({@code SubagentStop}) is not the end
 * of the turn, and a new prompt ({@code UserPromptSubmit}) ends a turn an interrupt left open, since an
 * interrupted turn may get no {@code Stop} (MCP review 2026-11-29, finding 35).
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
            run(McpStdio.configDir(o, System.getenv()), System.in, client());
        } catch (RuntimeException | IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            // Never fail Claude Code's tool call over this.
        }
        return 0;
    }

    /**
     * The hook's HTTP client: as {@code editora mcp}'s, it never goes through a proxy, so the token goes to the
     * loopback address and nowhere else, whatever {@code http.nonProxyHosts} says (MCP review 2026-11-29, finding
     * 36), and it follows no redirect.
     */
    static HttpClient client() {
        return HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Reads one hook input from {@code in} and tells the editor, when there is one to tell. */
    static void run(Path configDir, InputStream in, HttpClient http) throws IOException, InterruptedException {
        ObjectMapper m = new ObjectMapper();
        ObjectNode event = event(essentials(in, m), m);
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

    /**
     * The parts of a hook input that {@link #event} reads ({@code hook_event_name}, {@code session_id},
     * {@code tool_name}, and {@code tool_input}'s {@code file_path} / {@code notebook_path}), read as a stream: the
     * rest, a Write's whole new {@code content} among it, is skipped, not held. Reading the first MiB and parsing
     * that cut a Write of a bigger file in two, so no {@code pre} was sent and the turn never showed the file it
     * overwrote (MCP review 2026-11-29, finding 10). Null when the input is not a JSON object.
     */
    static @Nullable ObjectNode essentials(InputStream in, ObjectMapper m) throws IOException {
        ObjectNode out = m.createObjectNode();
        try (JsonParser p = m.getFactory().createParser(in)) {
            if (p.nextToken() != JsonToken.START_OBJECT) {
                return null;
            }
            while (p.nextToken() == JsonToken.FIELD_NAME) {
                String field = p.currentName();
                JsonToken value = p.nextToken();
                if (List.of("hook_event_name", "session_id", "tool_name").contains(field)
                        && value == JsonToken.VALUE_STRING) {
                    out.put(field, p.getText());
                } else if (field.equals("tool_input") && value == JsonToken.START_OBJECT) {
                    ObjectNode input = out.putObject("tool_input");
                    while (p.nextToken() == JsonToken.FIELD_NAME) {
                        String name = p.currentName();
                        JsonToken v = p.nextToken();
                        if ((name.equals("file_path") || name.equals("notebook_path")) && v == JsonToken.VALUE_STRING) {
                            input.put(name, p.getText());
                        } else {
                            p.skipChildren();
                        }
                    }
                } else {
                    p.skipChildren();
                }
            }
        }
        return out;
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
        if ("Stop".equals(hook) || "UserPromptSubmit".equals(hook)) {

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
