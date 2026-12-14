package com.editora.session;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chat's transcript log (ADE review 2026-12-10, U17): what each entry is written as, secrets hidden, read back,
 * and searched (U16).
 */
class TranscriptLogTest {

    @TempDir
    Path dir;

    private static final UnaryOperator<String> SAME = s -> s;

    private static String line(TranscriptEvent e) {
        String l = TranscriptLog.line(e, SAME);
        assertNotNull(l, "written: " + e);
        return l;
    }

    private static Object back(TranscriptEvent e) {
        Object o = TranscriptLog.parse(line(e));
        assertNotNull(o, "read back: " + e);
        return o;
    }

    /** The hover row of a message says when it was sent: a prompt and a reply keep their time in the log. */
    @Test
    void aPromptAndAReplyKeepWhenTheyWereShown() {
        long at = 1_797_000_000_000L;
        assertEquals(
                TranscriptEvent.UserPrompt.sentAt("fix it", null, true, at),
                back(new TranscriptEvent.UserPrompt("fix it", null, false, 2).stamped(at)));
        assertEquals(new TranscriptEvent.AgentText("done", at), back(new TranscriptEvent.AgentText("done", at)));
        assertEquals(
                TranscriptEvent.UNKNOWN_TIME,
                ((TranscriptEvent.AgentText) TranscriptLog.parse("{\"v\":1,\"type\":\"reply\",\"text\":\"x\"}")).at(),
                "a line written before times were kept: not known");
    }

    @Test
    void everyEntryIsWrittenAndReadBack() {
        assertEquals(
                TranscriptEvent.UserPrompt.sentAt("fix it", "ctx", true, TranscriptEvent.UNKNOWN_TIME),
                back(new TranscriptEvent.UserPrompt("fix it", "ctx", false, 3)),
                "a prompt comes back to recall, numbered again by the model; never stamped, so no time");
        assertEquals(
                new TranscriptEvent.AgentText("done", TranscriptEvent.UNKNOWN_TIME),
                back(new TranscriptEvent.AgentText("done")));
        assertEquals(new TranscriptEvent.Thought("hmm"), back(new TranscriptEvent.Thought("hmm")));
        assertEquals(new TranscriptEvent.ToolLine("ls"), back(new TranscriptEvent.ToolLine("ls")));
        assertEquals(new TranscriptEvent.Line("note"), back(new TranscriptEvent.Line("note")));
        assertEquals(new TranscriptEvent.Rewound(2, 3, "rewound"), back(new TranscriptEvent.Rewound(2, 3, "rewound")));
        TranscriptEvent.Failure f =
                assertInstanceOf(TranscriptEvent.Failure.class, back(new TranscriptEvent.Failure("boom", () -> {})));
        assertEquals("boom", f.message());
        assertNull(f.retry(), "no Retry in a log");
        assertEquals(
                new TranscriptLog.Note("permission", "Run ls?"),
                back(new TranscriptEvent.Permission(1, new AcpJson.PermissionRequest("Run ls?", List.of(), null))));
        TranscriptEvent.TurnActions none = new TranscriptEvent.TurnActions(() -> {}, () -> {}, () -> {}, () -> {});
        assertEquals(new TranscriptLog.Note("summary", "2"), back(new TranscriptEvent.TurnSummary(1, 2, none)));
        List<TranscriptEvent.FileChange> changed = List.of(
                new TranscriptEvent.FileChange(Path.of("src", "A.java"), false, 1, 2),
                new TranscriptEvent.FileChange(Path.of("b.txt"), true, 3, 0));
        // The paths come back too, so a closed session's preview links them (C12).
        assertEquals(
                new TranscriptLog.Note("files", "A.java, b.txt", 0, changed),
                back(new TranscriptEvent.TurnFiles(1, changed)));
    }

    @Test
    void aToolCallKeepsItsStateLocationsAndDiffs() {
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "t1",
                "Edit A.java",
                "edit",
                "completed",
                List.of(new AcpJson.Location("/p/A.java", 4), new AcpJson.Location("/p/B.java", null)),
                "out",
                "sed -i",
                List.of(new DiffPreview(
                        "/p/A.java",
                        false,
                        1,
                        1,
                        List.of(new DiffPreview.Line('-', "old", 4), new DiffPreview.Line('+', "new", 4)),
                        2)),
                null);
        TranscriptEvent.ToolCall read =
                assertInstanceOf(TranscriptEvent.ToolCall.class, back(new TranscriptEvent.ToolCall(call)));
        assertEquals(call, read.call());
        AcpJson.ToolCall bare = new AcpJson.ToolCall("t2", null, null, null, List.of(), "", null);
        assertEquals(bare, ((TranscriptEvent.ToolCall) back(new TranscriptEvent.ToolCall(bare))).call());
    }

    @Test
    void stateAndEmptyChunksAreNotWritten() {
        UnaryOperator<String> same = SAME;
        assertNull(TranscriptLog.line(new TranscriptEvent.AgentText(""), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.Thought(""), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.Busy(true), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.Title("t"), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.Usage("1k"), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.PermissionSettled(1, "allow"), same));
        assertNull(TranscriptLog.line(new TranscriptEvent.Cleared(), same));
    }

    @Test
    void everyTextGoesThroughTheRedaction() {
        UnaryOperator<String> hide = s -> s.replace("sk-secret", "[hidden]");
        List<TranscriptEvent> events = List.of(
                new TranscriptEvent.UserPrompt("key sk-secret", "ctx sk-secret", false),
                new TranscriptEvent.AgentText("echo sk-secret"),
                new TranscriptEvent.Thought("think sk-secret"),
                new TranscriptEvent.ToolLine("curl -H sk-secret"),
                new TranscriptEvent.Line("line sk-secret"),
                new TranscriptEvent.Failure("fail sk-secret", null),
                new TranscriptEvent.Rewound(1, 1, "note sk-secret"),
                new TranscriptEvent.Permission(1, new AcpJson.PermissionRequest("Use sk-secret?", List.of(), null)),
                new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                        "t",
                        "title sk-secret",
                        "execute",
                        "completed",
                        List.of(),
                        "out sk-secret",
                        "cmd sk-secret",
                        List.of(new DiffPreview(
                                "/p", false, 1, 0, List.of(new DiffPreview.Line('+', "k=sk-secret", 1)), 0)),
                        null)));
        for (TranscriptEvent e : events) {
            String l = TranscriptLog.line(e, hide);
            assertNotNull(l);
            assertFalse(l.contains("sk-secret"), "hidden: " + l);
            assertTrue(l.contains("[hidden]"), l);
        }
    }

    @Test
    void unreadableLinesAreSkipped() throws Exception {
        assertNull(TranscriptLog.parse("{\"v\":1,\"type\":\"reply\",\"te"), "cut short");
        assertNull(TranscriptLog.parse("{\"v\":2,\"type\":\"hologram\"}"), "a kind this build does not know");
        assertNull(TranscriptLog.parse("[1,2]"));
        assertNull(TranscriptLog.parse("{\"v\":1,\"type\":\"tool\"}"), "a call with no id");
        Path file = dir.resolve("sessions").resolve("x.jsonl");
        TranscriptLog.append(
                file,
                List.of(
                        line(new TranscriptEvent.AgentText("one")),
                        "{\"v\":1,\"type\":\"rep",
                        "",
                        line(new TranscriptEvent.AgentText("two"))));
        assertEquals(
                List.of(
                        new TranscriptEvent.AgentText("one", TranscriptEvent.UNKNOWN_TIME),
                        new TranscriptEvent.AgentText("two", TranscriptEvent.UNKNOWN_TIME)),
                TranscriptLog.read(file));
    }

    @Test
    void appendMakesAPrivateFileAndAddsToIt() throws Exception {
        Path file = dir.resolve("sessions").resolve("x.jsonl");
        assertFalse(TranscriptLog.hasContent(file));
        assertEquals(List.of(), TranscriptLog.read(file), "no log yet");
        TranscriptLog.append(file, List.of());
        assertFalse(Files.exists(file), "nothing to write makes no file");
        TranscriptLog.append(file, List.of(line(new TranscriptEvent.Line("a"))));
        TranscriptLog.append(file, List.of(line(new TranscriptEvent.Line("b"))));
        assertTrue(TranscriptLog.hasContent(file));
        assertEquals(List.of(new TranscriptEvent.Line("a"), new TranscriptEvent.Line("b")), TranscriptLog.read(file));
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        }
    }

    @Test
    void searchFindsWordsInEveryKindOfEntryIgnoringCase() throws Exception {
        Path file = dir.resolve("s.jsonl");
        List<String> lines = new ArrayList<>();
        lines.add(line(new TranscriptEvent.UserPrompt("Find the Needle", null, false)));
        lines.add(line(new TranscriptEvent.AgentText("no match here")));
        lines.add(line(new TranscriptEvent.Thought("a needle thought")));
        lines.add(line(new TranscriptEvent.ToolCall(
                new AcpJson.ToolCall("t", "grep", "search", "completed", List.of(), "needle.txt:1", null))));
        lines.add(line(new TranscriptEvent.ToolLine("grep needle")));
        lines.add(line(new TranscriptEvent.Line("line needle")));
        lines.add(line(new TranscriptEvent.Failure("failed on needle", null)));
        lines.add(line(new TranscriptEvent.AgentText("x".repeat(100) + " NEEDLE " + "y".repeat(100))));
        TranscriptLog.append(file, lines);
        List<TranscriptLog.Hit> hits = TranscriptLog.search(file, "  needle ", 50);
        assertEquals(
                List.of("prompt", "thought", "tool", "tool", "line", "line", "reply"),
                hits.stream().map(TranscriptLog.Hit::kind).toList());
        assertEquals("Find the Needle", hits.getFirst().snippet());
        String cut = hits.getLast().snippet();
        assertTrue(cut.startsWith("…") && cut.endsWith("…") && cut.contains("NEEDLE"), cut);
        assertEquals(2, TranscriptLog.search(file, "needle", 2).size(), "at most max");
        assertEquals(List.of(), TranscriptLog.search(file, " ", 5), "no words, no hits");
        assertEquals(List.of(), TranscriptLog.search(file, "needle", 0));
        assertEquals(List.of(), TranscriptLog.search(dir.resolve("none.jsonl"), "needle", 5));
    }

    @Test
    void aSnippetIsOneLine() {
        assertEquals("a b c", TranscriptLog.snippet("a\n  b\tc", 0, 1));
    }

    @Test
    void aPromptKeepsItsUuidAndWhetherItWasSentDuringTheTurnAndAMessageMarkIsKept() {
        String prompt =
                TranscriptLog.line(new TranscriptEvent.UserPrompt("also", null, false).sentAs("p-1", true), s -> s);
        org.junit.jupiter.api.Assertions.assertNotNull(prompt);
        TranscriptEvent.UserPrompt back = (TranscriptEvent.UserPrompt) TranscriptLog.parse(prompt);
        org.junit.jupiter.api.Assertions.assertNotNull(back);
        org.junit.jupiter.api.Assertions.assertEquals("p-1", back.messageId());
        org.junit.jupiter.api.Assertions.assertTrue(back.duringTurn());
        String plain = TranscriptLog.line(new TranscriptEvent.UserPrompt("one", null, false), s -> s);
        org.junit.jupiter.api.Assertions.assertNotNull(plain);
        org.junit.jupiter.api.Assertions.assertFalse(plain.contains("\"during\""), plain);

        String mark = TranscriptLog.line(new TranscriptEvent.MessageMark("m-1"), s -> s);
        org.junit.jupiter.api.Assertions.assertNotNull(mark);
        org.junit.jupiter.api.Assertions.assertEquals(
                new TranscriptEvent.MessageMark("m-1"), TranscriptLog.parse(mark));
    }

    /**
     * A side session started from a chat keeps its card in the chat's log: its id, title and when, but never its
     * state, which the catalog holds. A line without a chat is dropped, and a title is redacted as the rest.
     */
    @Test
    void aSideSessionStartedKeepsItsCardButNotItsState() {
        TranscriptEvent.SideStarted started =
                new TranscriptEvent.SideStarted("c-1", "Port the test", 1_797_000_000_000L);
        assertEquals(started, back(started));
        assertFalse(line(started).contains("status"), "the state is the catalog's: " + line(started));
        assertNull(TranscriptLog.parse("{\"v\":1,\"type\":\"sideStarted\",\"title\":\"t\"}"), "no chat named");
        String hidden = TranscriptLog.line(started, x -> x.replace("Port", "****"));
        assertNotNull(hidden);
        assertTrue(hidden.contains("**** the test"), hidden);
    }

    /**
     * {@link TranscriptLog#keeps} says yes exactly for the events {@link TranscriptLog#line} writes a line for. The ADE's
     * log filters on it, so an event kind added to one and not the other is lost from the log (a question's answer, an
     * Auto-fix result and a side session's card were, when the pictures change and those met).
     */
    @Test
    void keepsAgreesWithLineForEveryKindOfEntry() {
        List<TranscriptEvent> events = List.of(
                new TranscriptEvent.UserPrompt("go", null, false),
                new TranscriptEvent.AgentText("hi", 0),
                new TranscriptEvent.AgentText("", 0),
                new TranscriptEvent.Line("a line"),
                new TranscriptEvent.AutofixResult("pushed abc123", false),
                new TranscriptEvent.SideStarted("child", "Side", 10),
                new TranscriptEvent.Chapter("Tests", 10),
                new TranscriptEvent.Compacted("auto", 120_000, 10),
                new TranscriptEvent.Proposal("p1", "Side", "brief", true, 10),
                new TranscriptEvent.MessageMark("m-1"),
                new TranscriptEvent.PermissionSettled(1, com.editora.agent.AcpQuestions.DECLINE_OPTION),
                new TranscriptEvent.PermissionSettled(
                        2, com.editora.agent.AcpQuestions.answered(java.util.Map.of("Q?", "A"))),
                new TranscriptEvent.PermissionSettled(3, "allow_once"),
                new TranscriptEvent.PermissionSettled(4, null),
                new TranscriptEvent.Busy(true));
        for (TranscriptEvent e : events) {
            assertEquals(TranscriptLog.line(e, UnaryOperator.identity()) != null, TranscriptLog.keeps(e), e.toString());
        }
    }

    /** H9: where the agent compacted its context is kept and read back, with how and from how many tokens. */
    @Test
    void aCompactionIsKeptAndReadBack() {
        TranscriptEvent.Compacted c = new TranscriptEvent.Compacted("manual", 154_321, 1_700_000_000_000L);
        String line = TranscriptLog.line(c, UnaryOperator.identity());
        assertEquals(c, TranscriptLog.parse(java.util.Objects.requireNonNull(line), null));
        TranscriptEvent.Compacted unknown = new TranscriptEvent.Compacted("", 0, TranscriptEvent.UNKNOWN_TIME);
        assertEquals(
                unknown,
                TranscriptLog.parse(
                        java.util.Objects.requireNonNull(TranscriptLog.line(unknown, UnaryOperator.identity())), null),
                "no trigger, size or time: none read back");
    }
}
