package com.editora.claudecli;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ClaudeUpdates}: what the panel is shown of the recorded sessions. */
class ClaudeUpdatesTest {

    private final ObjectMapper m = new ObjectMapper();

    private List<ObjectNode> updates(String fixture) throws IOException {
        ClaudeUpdates u = new ClaudeUpdates(m);
        List<ObjectNode> out = new ArrayList<>();
        for (ClaudeStream.Event e : ClaudeStreamTest.events(m, fixture)) {
            out.addAll(u.translate(e));
        }
        return out;
    }

    private static String text(List<ObjectNode> updates, String kind) {
        StringBuilder sb = new StringBuilder();
        for (ObjectNode n : updates) {
            if (n.path("sessionUpdate").asText().equals(kind)) {
                sb.append(n.path("content").path("text").asText());
            }
        }
        return sb.toString();
    }

    private static List<ObjectNode> of(List<ObjectNode> updates, String kind) {
        return updates.stream()
                .filter(n -> n.path("sessionUpdate").asText().equals(kind))
                .toList();
    }

    @Test
    void streamedTextIsShownOnceThoughTheWholeMessageRepeatsIt() throws IOException {
        List<ObjectNode> updates = updates("text.jsonl");
        assertEquals("Hello from Claude", text(updates, "agent_message_chunk"));
        assertFalse(of(updates, "usage_update").isEmpty());
        assertTrue(of(updates, "usage_update").get(0).path("used").asLong() > 0);
    }

    @Test
    void anEditBecomesAToolCardWithItsFileThenItsResult() throws IOException {
        List<ObjectNode> updates = updates("edit-ask.jsonl");
        ObjectNode call = of(updates, "tool_call").stream()
                .filter(n -> n.path("kind").asText().equals("edit"))
                .findFirst()
                .orElseThrow();
        assertEquals("Edit ${CWD}/note.txt", call.path("title").asText());
        assertEquals("in_progress", call.path("status").asText());
        assertEquals(
                "${CWD}/note.txt", call.path("locations").get(0).path("path").asText());
        assertEquals("goodbye", call.path("rawInput").path("new_string").asText());

        ObjectNode done = of(updates, "tool_call_update").stream()
                .filter(n -> n.path("toolCallId")
                        .asText()
                        .equals(call.path("toolCallId").asText()))
                .findFirst()
                .orElseThrow();
        assertEquals("completed", done.path("status").asText());
        assertTrue(text(updates, "agent_message_chunk").contains("done"));
    }

    @Test
    void aFileChangeShowsTheDiffFromTheTextBeforeTheCall() {
        ClaudeUpdates u = new ClaudeUpdates(m);
        ObjectNode input = m.createObjectNode().put("file_path", "/p/a.txt").put("content", "new\n");
        u.translate(new ClaudeStream.Assistant(
                "msg", "claude", List.of(new ClaudeStream.ToolUse("t1", "Write", input)), null));
        u.rememberBefore("t1", "old\n");
        assertEquals("/p/a.txt", u.pathOf("t1"));
        ObjectNode done = u.toolResult(new ClaudeStream.ToolResult("t1", "ok", false), "new\n");
        var diff = done.path("content").get(1);
        assertEquals("diff", diff.path("type").asText());
        assertEquals("/p/a.txt", diff.path("path").asText());
        assertEquals("old\n", diff.path("oldText").asText());
        assertEquals("new\n", diff.path("newText").asText());
        assertNull(u.pathOf("t1"), "a finished call is forgotten");
    }

    @Test
    void onlyAnEditsResultShowsADiff() {
        ClaudeUpdates u = new ClaudeUpdates(m);
        ObjectNode input = m.createObjectNode().put("file_path", "/p/a.txt");
        u.translate(new ClaudeStream.Assistant(
                "msg", "claude", List.of(new ClaudeStream.ToolUse("r1", "Read", input)), null));
        assertEquals("/p/a.txt", u.pathOf("r1"));
        assertNull(u.editedPath("r1"), "a read changes nothing");
        ObjectNode done = u.toolResult(new ClaudeStream.ToolResult("r1", "1\thello", false), "hello\n");
        assertEquals(1, done.path("content").size(), "the read's text, no diff: " + done);
    }

    @Test
    void aMessageThatWasNotStreamedIsShownWholeAndASubagentsIsNot() {
        ClaudeUpdates u = new ClaudeUpdates(m);
        List<ObjectNode> own = u.translate(
                new ClaudeStream.Assistant("x", "<synthetic>", List.of(new ClaudeStream.Text("API Error")), null));
        assertEquals("API Error", text(own, "agent_message_chunk"));
        List<ObjectNode> sub = u.translate(new ClaudeStream.Delta("y", "inner", false, "toolu_parent"));
        assertTrue(sub.isEmpty());
        List<ObjectNode> thought = u.translate(new ClaudeStream.Delta("z", "hmm", true, null));
        assertEquals("hmm", text(thought, "agent_thought_chunk"));
    }

    @Test
    void toolsAreDescribedForTheirCards() {
        var empty = m.createObjectNode();
        assertEquals(
                new ClaudeUpdates.ToolInfo("Run git status", "execute", null),
                ClaudeUpdates.describe("Bash", m.createObjectNode().put("command", "git status\nmore")));
        assertEquals(
                new ClaudeUpdates.ToolInfo("Search TODO", "search", "src"),
                ClaudeUpdates.describe(
                        "Grep", m.createObjectNode().put("pattern", "TODO").put("path", "src")));
        assertEquals(
                new ClaudeUpdates.ToolInfo("editora: read_buffer", "other", null),
                ClaudeUpdates.describe("mcp__editora__read_buffer", empty));
        assertEquals(new ClaudeUpdates.ToolInfo("Mystery", "other", null), ClaudeUpdates.describe("Mystery", empty));
        assertEquals("edit", ClaudeUpdates.describe("NotebookEdit", empty).kind());
    }

    /**
     * Before: the CLI's usage updates had no window size, so the composer's ring stayed empty for a Claude Code chat.
     * Once the CLI said its window, each usage update carries it.
     */
    @Test
    void usageUpdatesCarryTheWindowOnceTheCliSaidIt() throws IOException {
        ClaudeUpdates u = new ClaudeUpdates(m);
        ClaudeStream.MessageUsage turn = new ClaudeStream.MessageUsage(new ClaudeStream.Usage(2, 14, 21_540, 12_892));
        ObjectNode before = of(u.translate(turn), "usage_update").getFirst();
        assertFalse(before.has("size"), "no window said yet");

        ObjectNode context = u.contextUpdate(new ClaudeStream.ContextUsage(
                34_889,
                1_000_000,
                List.of(
                        new ClaudeStream.ContextPart("system_prompt", "System prompt", 3_818, "used"),
                        new ClaudeStream.ContextPart("free_space", "Free space", 932_111, "free"))));
        assertEquals("usage_update", context.path("sessionUpdate").asText());
        assertEquals(34_889, context.path("used").asLong());
        assertEquals(1_000_000, context.path("size").asLong());
        var parts = context.path("_meta").path("editora").path(ClaudeUpdates.CONTEXT_META);
        assertEquals(2, parts.size());
        assertEquals("system_prompt", parts.get(0).path("id").asText());
        assertEquals("System prompt", parts.get(0).path("name").asText());
        assertEquals(3_818, parts.get(0).path("tokens").asLong());
        assertEquals("free", parts.get(1).path("kind").asText());

        ObjectNode after = of(u.translate(turn), "usage_update").getFirst();
        assertEquals(1_000_000, after.path("size").asLong());
        assertEquals(2 + 21_540 + 12_892 + 14, after.path("used").asLong());
        assertEquals(1_000_000, u.contextSize());
    }
}
