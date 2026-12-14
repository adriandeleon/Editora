package com.editora.session;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.agent.TranscriptImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the History pane lists of one chat (docs/ade-history.md): its prompts with their places, and the artifacts its
 * turns left, from what a transcript log shows; and the reader that reads a log on from where it stopped.
 */
class ChatHistoryTest {

    @TempDir
    Path dir;

    private static final UnaryOperator<String> SAME = s -> s;

    private static TranscriptEvent.UserPrompt prompt(String text, long at) {
        return TranscriptEvent.UserPrompt.sentAt(text, null, true, at);
    }

    private static TranscriptLog.Note files(TranscriptEvent.FileChange... changes) {
        return new TranscriptLog.Note("files", "", 0, List.of(changes));
    }

    private static AcpJson.ToolCall call(
            String id, String title, List<DiffPreview> diffs, List<TranscriptImage> images) {
        return new AcpJson.ToolCall(id, title, "edit", "completed", List.of(), "", null, diffs, null, images);
    }

    @Test
    void promptsKeepTheirPlaceTurnAndTime() {
        ChatHistory h = ChatHistory.of(List.of(
                prompt("first", 100),
                new TranscriptEvent.AgentText("ok", 101),
                prompt("second", 200),
                TranscriptEvent.UserPrompt.sentAt("also this", null, true, 250).sentAs(null, true),
                prompt("third", 300).byAutofix("PR #1: checks failed")));
        List<ChatHistory.Prompt> ps = h.snapshot().prompts();
        assertEquals(4, ps.size());
        assertEquals(new ChatHistory.Prompt("first", 100, 0, 1, false, false, 0), ps.get(0));
        assertEquals(2, ps.get(1).turn());
        assertEquals(2, ps.get(2).turn(), "sent during turn 2: that turn's, starting none");
        assertTrue(ps.get(2).duringTurn());
        assertEquals(3, ps.get(3).turn());
        assertTrue(ps.get(3).autofix());
        assertEquals(3, ps.get(3).ordinal());
    }

    @Test
    void aFileIsListedOnceWithItsTurnsLinesAndNewestPrompt() {
        Path a = Path.of("/p/A.java");
        ChatHistory h = ChatHistory.of(List.of(
                prompt("make A", 100),
                new TranscriptEvent.ToolCall(call(
                        "t1",
                        "Write A.java",
                        List.of(new DiffPreview(a.toString(), true, 3, 0, List.of(), 0)),
                        List.of())),
                files(new TranscriptEvent.FileChange(a, true, 3, 0)),
                prompt("change A", 200),
                files(
                        new TranscriptEvent.FileChange(a, false, 2, 1),
                        new TranscriptEvent.FileChange(Path.of("/p/B.java"), false, 1, 0))));
        List<ChatHistory.Artifact> artifacts = h.snapshot().artifacts();
        assertEquals(2, artifacts.size(), "A once, B once: " + artifacts);
        ChatHistory.Artifact fileA = artifacts.get(0);
        assertEquals(ChatHistory.Kind.FILE, fileA.kind());
        assertEquals("A.java", fileA.name());
        assertEquals(a.toString(), fileA.text());
        assertTrue(fileA.created(), "created in turn 1");
        assertEquals(5, fileA.added(), "the summaries' lines, not the diff's again");
        assertEquals(1, fileA.removed());
        assertEquals(2, fileA.turns(), "the diff and the summary of turn 1 are one turn");
        assertEquals(1, fileA.prompt(), "the newest prompt that changed it");
        assertEquals(200, fileA.at());
    }

    @Test
    void picturesPlansAndLinksAreArtifacts() {
        TranscriptImage shot = TranscriptImage.ofBytes("shot.png", "image/png", new byte[] {1, 2, 3});
        TranscriptImage pasted = TranscriptImage.ofBytes("pasted.png", "image/png", new byte[] {4, 5});
        ChatHistory h = ChatHistory.of(List.of(
                prompt("look", 100).withImages(List.of(pasted)),
                new TranscriptEvent.ToolCall(call("t1", "browser_screenshot", List.of(), List.of(shot))),
                new TranscriptEvent.ToolCall(call("t1", "browser_screenshot", List.of(), List.of(shot))), // later state
                new TranscriptLog.Note("plan", "## Fix the parser\n\n1. Read it\n2. Fix it", 7, List.of()),
                new TranscriptLog.Note("plan", "", 8, List.of()), // ended in plan mode: the reply holds it
                new TranscriptEvent.AgentText(
                        "Opened https://github.com/o/r/pull/12. See (https://example.com/a_b), and https://github.com/o/r/pull/12.",
                        150)));
        List<ChatHistory.Artifact> a = h.snapshot().artifacts();
        assertEquals(
                List.of(
                        ChatHistory.Kind.IMAGE,
                        ChatHistory.Kind.IMAGE,
                        ChatHistory.Kind.PLAN,
                        ChatHistory.Kind.LINK,
                        ChatHistory.Kind.LINK),
                a.stream().map(ChatHistory.Artifact::kind).toList());
        assertEquals("pasted.png", a.get(0).name());
        assertEquals("browser_screenshot", a.get(1).name(), "a tool's picture is named by its tool");
        assertNotNull(a.get(1).image());
        assertEquals("Fix the parser", a.get(2).name());
        assertTrue(a.get(2).text().contains("2. Fix it"), "Copy takes the whole plan");
        assertEquals("https://github.com/o/r/pull/12", a.get(3).text(), "the sentence's full stop is not the link's");
        assertEquals("https://example.com/a_b", a.get(4).text());
    }

    @Test
    void urlsLoseOnlyTheSentencesPunctuation() {
        assertEquals("https://a.b/c", ChatHistory.trimUrl("https://a.b/c.,"));
        assertEquals("https://a.b/c?x=1", ChatHistory.trimUrl("https://a.b/c?x=1"));
        assertEquals("Plan", ChatHistory.firstLine("\n\n# Plan\nmore"));
    }

    @Test
    void aChatThatPrintsManyLinksKeepsTheFirst() {
        StringBuilder reply = new StringBuilder();
        for (int i = 0; i < ChatHistory.MAX_LINKS + 50; i++) {
            reply.append("https://x.test/").append(i).append(' ');
        }
        ChatHistory h = ChatHistory.of(List.of(prompt("list", 1), new TranscriptEvent.AgentText(reply.toString(), 2)));
        assertEquals(ChatHistory.MAX_LINKS, h.snapshot().artifacts().size());
    }

    // --- the reader -----------------------------------------------------------------------------------------------

    private static void append(Path log, TranscriptEvent... events) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (TranscriptEvent e : events) {
            String line = TranscriptLog.line(e, SAME);
            assertNotNull(line);
            sb.append(line).append('\n');
        }
        Files.writeString(log, sb, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    @Test
    void theReaderReadsOnlyWhatTheLogGained() throws Exception {
        Path log = dir.resolve("s1.jsonl");
        ChatHistoryReader reader = new ChatHistoryReader();
        assertEquals(ChatHistory.Snapshot.EMPTY, reader.read(log), "no log yet");
        append(log, prompt("one", 1), new TranscriptEvent.AgentText("ok", 2));
        assertEquals(1, reader.read(log).prompts().size());
        long after = reader.offset(log);
        assertEquals(Files.size(log), after);
        append(log, prompt("two", 3));
        ChatHistory.Snapshot s = reader.read(log);
        assertEquals(
                List.of("one", "two"),
                s.prompts().stream().map(ChatHistory.Prompt::text).toList());
        assertEquals(1, s.prompts().get(1).ordinal(), "numbered on from the first read");
        assertTrue(reader.offset(log) > after);
    }

    @Test
    void aLineNotEndedYetIsReadWholeNextTime() throws Exception {
        Path log = dir.resolve("s2.jsonl");
        append(log, prompt("one", 1));
        String two = TranscriptLog.line(prompt("two", 2), SAME);
        assertNotNull(two);
        Files.writeString(log, two.substring(0, 10), StandardOpenOption.APPEND); // a write under way
        ChatHistoryReader reader = new ChatHistoryReader();
        assertEquals(1, reader.read(log).prompts().size());
        Files.writeString(log, two.substring(10) + "\n", StandardOpenOption.APPEND);
        assertEquals(2, reader.read(log).prompts().size(), "the line read whole, not as two broken halves");
    }

    @Test
    void aLogWrittenAgainOrGoneIsReadFromItsStart() throws Exception {
        Path log = dir.resolve("s3.jsonl");
        ChatHistoryReader reader = new ChatHistoryReader();
        append(log, prompt("one", 1), prompt("two", 2));
        assertEquals(2, reader.read(log).prompts().size());
        Files.delete(log);
        assertEquals(ChatHistory.Snapshot.EMPTY, reader.read(log));
        assertEquals(-1, reader.offset(log), "a log gone is let go of");
        append(log, prompt("again", 3));
        assertEquals(
                List.of("again"),
                reader.read(log).prompts().stream()
                        .map(ChatHistory.Prompt::text)
                        .toList());
        Files.writeString(log, ""); // shorter than read: written again from its start
        append(log, prompt("x", 4));
        ChatHistory.Snapshot s = reader.read(log);
        assertEquals(1, s.prompts().size(), "not 'again' plus 'x': " + s.prompts());
    }

    @Test
    void retainLetsGoOfLogsNoLongerListed() throws Exception {
        Path a = dir.resolve("a.jsonl");
        Path b = dir.resolve("b.jsonl");
        append(a, prompt("a", 1));
        append(b, prompt("b", 1));
        ChatHistoryReader reader = new ChatHistoryReader();
        reader.read(a);
        reader.read(b);
        assertEquals(2, reader.kept());
        reader.retain(java.util.Set.of(a));
        assertEquals(1, reader.kept());
        assertFalse(reader.offset(b) >= 0);
    }
}
