package com.editora.claudecli;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ClaudeTranscript}: what a Claude Code CLI chat showed, kept to be shown again. */
class ClaudeTranscriptTest {

    private final ObjectMapper m = new ObjectMapper();

    @TempDir
    Path dir;

    private ObjectNode chunk(String kind, String text) {
        ObjectNode n = m.createObjectNode().put("sessionUpdate", kind);
        n.putObject("content").put("type", "text").put("text", text);
        return n;
    }

    @Test
    void streamedPiecesAreKeptAsOneMessageAndTheChatsStateIsNotKept() {
        ClaudeTranscript t = new ClaudeTranscript(dir, m);
        ClaudeTranscript.Recorder r = t.recorder("chat-1");
        r.record(chunk("user_message_chunk", "Hi"));
        r.record(chunk("agent_thought_chunk", "thinking "));
        r.record(chunk("agent_thought_chunk", "more"));
        r.record(chunk("agent_message_chunk", "Hel"));
        r.record(chunk("agent_message_chunk", "lo"));
        r.record(m.createObjectNode().put("sessionUpdate", "usage_update").put("used", 10));
        r.record(m.createObjectNode().put("sessionUpdate", "tool_call").put("toolCallId", "t1"));
        r.record(chunk("agent_message_chunk", "done"));
        assertEquals(4, t.read("chat-1").size(), "the last message waits for the turn's end");
        r.flush();

        List<ObjectNode> kept = t.read("chat-1");
        assertEquals(
                List.of(
                        "user_message_chunk",
                        "agent_thought_chunk",
                        "agent_message_chunk",
                        "tool_call",
                        "agent_message_chunk"),
                kept.stream().map(n -> n.path("sessionUpdate").asText()).toList());
        assertEquals("thinking more", kept.get(1).path("content").path("text").asText());
        assertEquals("Hello", kept.get(2).path("content").path("text").asText());
    }

    @Test
    void aBadIdOrALineCutShortIsNotAProblem() throws Exception {
        ClaudeTranscript t = new ClaudeTranscript(dir, m);
        t.recorder("../escape").record(m.createObjectNode().put("sessionUpdate", "tool_call"));
        assertFalse(Files.exists(dir.resolve("../escape.jsonl")));
        assertTrue(t.read("../escape").isEmpty());

        Files.writeString(
                dir.resolve("chat-2.jsonl"), "{\"sessionUpdate\":\"tool_call\",\"toolCallId\":\"a\"}\n{\"sessionUp");
        assertEquals(1, t.read("chat-2").size());
    }

    @Test
    void aFullFileStopsGrowingAndOnlyTheNewestChatsAreKept() throws Exception {
        ClaudeTranscript t = new ClaudeTranscript(dir, m);
        Path big = dir.resolve("big.jsonl");
        Files.writeString(big, "x".repeat((int) ClaudeTranscript.MAX_BYTES));
        t.recorder("big").record(m.createObjectNode().put("sessionUpdate", "tool_call"));
        assertEquals(ClaudeTranscript.MAX_BYTES, Files.size(big));

        for (int i = 0; i < ClaudeTranscript.MAX_CHATS + 5; i++) {
            Path f = Files.writeString(dir.resolve("old-" + i + ".jsonl"), "");
            Files.setLastModifiedTime(f, FileTime.fromMillis(1_000L * i));
        }
        t.recorder("newest").record(m.createObjectNode().put("sessionUpdate", "tool_call"));
        try (var files = Files.list(dir)) {
            assertEquals(ClaudeTranscript.MAX_CHATS, files.count());
        }
        assertTrue(Files.exists(dir.resolve("newest.jsonl")));
        assertFalse(Files.exists(dir.resolve("old-0.jsonl")), "the oldest went");
    }

    private ObjectNode prompt(String text, String id) {
        ObjectNode n = chunk("user_message_chunk", text);
        n.putObject("_meta").putObject("editora").put("messageId", id);
        return n;
    }

    private ObjectNode marker(String kind) {
        return m.createObjectNode().put("sessionUpdate", kind);
    }

    @Test
    void aRewindWaitsForTheNextPromptAndTheReplayLeavesTheRewoundPromptsOut() {
        List<ObjectNode> kept = new java.util.ArrayList<>(List.of(
                prompt("one", "p-1"),
                chunk("agent_message_chunk", "A"),
                prompt("two", "p-2"),
                chunk("agent_message_chunk", "B"),
                marker(ClaudeTranscript.REWIND_UPDATE).put("resumeAt", "m-1").put("prompt", "p-2")));
        ClaudeTranscript.Resume r = ClaudeTranscript.resumeOf("chat", kept);
        assertEquals("chat", r.cliSession());
        assertEquals("m-1", r.resumeAt(), "the CLI resumes at the message until a prompt is taken");
        assertEquals(
                List.of("one", "A"),
                ClaudeTranscript.shown(kept).stream()
                        .map(n -> n.path("content").path("text").asText())
                        .toList());

        kept.add(prompt("three", "p-3"));
        ClaudeTranscript.Resume after = ClaudeTranscript.resumeOf("chat", kept);
        assertEquals(null, after.resumeAt(), "a prompt sent since: the CLI keeps its session with it");
        assertTrue(after.kept());
        assertEquals(3, ClaudeTranscript.shown(kept).size(), "one, A, three");
    }

    @Test
    void aRewindToBeforeTheFirstPromptStartsAnotherSessionAndAForkCopiesItsOrigin() {
        List<ObjectNode> kept = List.of(
                marker(ClaudeTranscript.FORK_UPDATE).put("from", "parent").put("resumeAt", "m-0"),
                prompt("one", "p-1"),
                marker(ClaudeTranscript.REWIND_UPDATE)
                        .put("prompt", "p-1")
                        .put("cliSession", "other")
                        .put("forkFrom", "parent")
                        .put("resumeAt", "m-0"));
        ClaudeTranscript.Resume r = ClaudeTranscript.resumeOf("chat", kept);
        assertEquals("other", r.cliSession());
        assertFalse(r.kept(), "the new session is not made until a prompt goes");
        assertEquals("parent", r.forkFrom(), "it is a copy of the parent again");
        assertEquals("m-0", r.resumeAt());
        assertEquals(new ClaudeTranscript.Fork("parent", "m-0"), r.origin());
        assertTrue(ClaudeTranscript.shown(kept).isEmpty(), "markers are not shown, nor the rewound prompt");
    }
}
