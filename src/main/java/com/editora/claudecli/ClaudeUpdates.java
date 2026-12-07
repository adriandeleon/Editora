package com.editora.claudecli;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Turns the CLI's {@link ClaudeStream} events into the ACP {@code session/update} payloads the AI Agent panel shows:
 * text and thinking as message and thought chunks, tool calls as tool cards (their file as a location, an edit as a
 * diff) and the context size as a usage update. One per chat; not thread-safe (the CLI's reader thread owns it).
 *
 * <p>Text arrives twice: streamed ({@code --include-partial-messages}) and again in the whole assistant message. The
 * stream is shown; a whole message's text is shown only when nothing of that message was streamed (the CLI's own
 * messages, which are never streamed). A subagent's messages are left out: its tool call shows it.
 */
public final class ClaudeUpdates {

    /** How much of a tool's result a card shows; the model has all of it. */
    static final int RESULT_PREVIEW_CHARS = 2_000;

    /** A diff block is left out above this size, as the Editora Agent does. */
    static final int MAX_DIFF_CHARS = 200_000;

    private final ObjectMapper m;
    private final Set<String> streamed = new HashSet<>();
    private final Map<String, ToolInfo> tools = new HashMap<>();

    public ClaudeUpdates(ObjectMapper m) {
        this.m = m;
    }

    /** What a tool card shows of a call. */
    public record ToolInfo(
            String title, String kind, @Nullable String path) {}

    /** The text of a file before a tool call changed it, by tool call id ({@link #rememberBefore}). */
    private final Map<String, String> before = new HashMap<>();

    /** Keeps {@code text}, the file's text before the call {@code toolUseId} changes it, for the card's diff. */
    public void rememberBefore(String toolUseId, String text) {
        before.put(toolUseId, text);
    }

    /** The updates {@code event} makes, in order (none for most events). */
    public List<ObjectNode> translate(ClaudeStream.Event event) {
        List<ObjectNode> out = new ArrayList<>();
        switch (event) {
            case ClaudeStream.Delta d
            when d.parentToolUseId() == null && !d.text().isEmpty() -> {
                streamed.add(d.messageId());
                out.add(chunk(d.thinking() ? "agent_thought_chunk" : "agent_message_chunk", d.text()));
            }
            case ClaudeStream.Assistant a
            when a.parentToolUseId() == null -> {
                boolean wasStreamed = streamed.remove(a.messageId());
                for (ClaudeStream.Block b : a.blocks()) {
                    switch (b) {
                        case ClaudeStream.Text t
                        when !wasStreamed && !t.text().isEmpty() -> out.add(chunk("agent_message_chunk", t.text()));
                        case ClaudeStream.Thinking t
                        when !wasStreamed && !t.text().isEmpty() -> out.add(chunk("agent_thought_chunk", t.text()));
                        case ClaudeStream.ToolUse u -> out.add(toolCall(u));
                        default -> {}
                    }
                }
            }
            case ClaudeStream.ToolResults r
            when r.parentToolUseId() == null -> {
                for (ClaudeStream.ToolResult result : r.results()) {
                    out.add(toolResult(result, null));
                }
            }
            case ClaudeStream.MessageUsage u
            when u.usage().promptTokens() > 0 -> {
                ObjectNode n = update("usage_update");
                n.put("used", u.usage().promptTokens() + u.usage().outputTokens());
                out.add(n);
            }
            default -> {}
        }
        return out;
    }

    /** The {@code tool_call} that opens a call's card. */
    ObjectNode toolCall(ClaudeStream.ToolUse u) {
        ToolInfo info = describe(u.name(), u.input());
        tools.put(u.id(), info);
        ObjectNode n = update("tool_call")
                .put("toolCallId", u.id())
                .put("title", info.title())
                .put("kind", info.kind())
                .put("status", "in_progress");
        n.set("rawInput", u.input());
        if (info.path() != null) {
            n.putArray("locations").addObject().put("path", info.path());
        }
        return n;
    }

    /**
     * The {@code tool_call_update} that closes a call's card: its result's start and, for a file the call changed
     * ({@code after} its text now, null when unknown), the diff from the text it had before.
     */
    public ObjectNode toolResult(ClaudeStream.ToolResult r, @Nullable String after) {
        ObjectNode n = update("tool_call_update")
                .put("toolCallId", r.toolUseId())
                .put("status", r.error() ? "failed" : "completed");
        ArrayNode content = n.putArray("content");
        content.addObject()
                .put("type", "content")
                .putObject("content")
                .put("type", "text")
                .put("text", preview(r.text()));
        ToolInfo info = tools.remove(r.toolUseId());
        String old = before.remove(r.toolUseId());
        if (!r.error() && info != null && info.kind().equals("edit") && info.path() != null && after != null) {
            diff(content, info.path(), old, after);
        }
        return n;
    }

    /** The path the call {@code toolUseId} names, when it is a file tool's ({@link #describe}). */
    public @Nullable String pathOf(String toolUseId) {
        ToolInfo info = tools.get(toolUseId);
        return info == null ? null : info.path();
    }

    /** The file the call {@code toolUseId} changes, when it is one of the edit tools; null for any other call. */
    public @Nullable String editedPath(String toolUseId) {
        ToolInfo info = tools.get(toolUseId);
        return info == null || !info.kind().equals("edit") ? null : info.path();
    }

    /** Adds a diff block of {@code path} (no {@code oldText}: a new file), unless either side is too large. */
    public static void diff(ArrayNode content, String path, @Nullable String oldText, String newText) {
        if (newText.length() > MAX_DIFF_CHARS || (oldText != null && oldText.length() > MAX_DIFF_CHARS)) {
            return;
        }
        ObjectNode d = content.addObject().put("type", "diff").put("path", path);
        if (oldText != null) {
            d.put("oldText", oldText);
        }
        d.put("newText", newText);
    }

    /**
     * A tool card's title, ACP kind and file for the CLI's tool {@code name} called with {@code input}: the built-in
     * tools by name, an MCP tool ({@code mcp__server__tool}) by its own name. Pure.
     */
    public static ToolInfo describe(String name, JsonNode input) {
        String file = firstText(input, "file_path", "notebook_path");
        String path = file != null ? file : firstText(input, "path");
        return switch (name) {
            case "Read" -> new ToolInfo(titled("Read", file), "read", file);
            case "Edit", "MultiEdit" -> new ToolInfo(titled("Edit", file), "edit", file);
            case "Write" -> new ToolInfo(titled("Write", file), "edit", file);
            case "NotebookEdit" -> new ToolInfo(titled("Edit notebook", file), "edit", file);
            case "Glob" -> new ToolInfo(titled("Find files", firstText(input, "pattern")), "search", path);
            case "Grep" -> new ToolInfo(titled("Search", firstText(input, "pattern")), "search", path);
            case "LS" -> new ToolInfo(titled("List", path), "read", path);
            case "Bash", "PowerShell" ->
                new ToolInfo(titled("Run", firstLine(firstText(input, "command"))), "execute", null);
            case "BashOutput", "KillShell", "Monitor" -> new ToolInfo(name, "execute", null);
            case "WebFetch" -> new ToolInfo(titled("Fetch", firstText(input, "url")), "fetch", null);
            case "WebSearch" -> new ToolInfo(titled("Web search", firstText(input, "query")), "fetch", null);
            case "Task", "Agent" -> new ToolInfo(titled("Agent", firstText(input, "description")), "think", null);
            case "TodoWrite", "ExitPlanMode" -> new ToolInfo(name, "think", null);
            default -> {
                if (name.startsWith("mcp__")) {
                    int cut = name.indexOf("__", 5);
                    String tool = cut < 0 ? name.substring(5) : name.substring(cut + 2);
                    String server = cut < 0 ? "" : name.substring(5, cut);
                    yield new ToolInfo(server.isEmpty() ? tool : server + ": " + tool, "other", path);
                }
                yield new ToolInfo(name, "other", path);
            }
        };
    }

    private static String titled(String verb, @Nullable String what) {
        return what == null || what.isBlank() ? verb : verb + " " + what;
    }

    private static @Nullable String firstLine(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String line = text.strip().lines().findFirst().orElse("");
        return line.length() <= 120 ? line : line.substring(0, 119) + "…";
    }

    private static @Nullable String firstText(JsonNode input, String... fields) {
        for (String f : fields) {
            JsonNode v = input.get(f);
            if (v != null && v.isTextual() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        return null;
    }

    static String preview(String text) {
        return text.length() <= RESULT_PREVIEW_CHARS ? text : text.substring(0, RESULT_PREVIEW_CHARS) + "\n…";
    }

    /** A text chunk update of {@code kind}. */
    public ObjectNode chunk(String kind, String text) {
        ObjectNode n = update(kind);
        n.putObject("content").put("type", "text").put("text", text);
        return n;
    }

    private ObjectNode update(String kind) {
        return m.createObjectNode().put("sessionUpdate", kind);
    }
}
