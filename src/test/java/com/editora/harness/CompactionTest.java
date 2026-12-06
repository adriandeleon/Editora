package com.editora.harness;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompactionTest {

    private static ChatRequests.Message user(String t) {
        return new ChatRequests.Message("user", t);
    }

    private static ChatRequests.Message call(String id) {
        return ChatRequests.Message.assistant("", List.of(new ChatRequests.ToolCall(id, "read_file", "{}")), null);
    }

    private static ChatRequests.Message result(String id, String text) {
        return ChatRequests.Message.toolResult(id, text);
    }

    private static ChatRequests.Message answer(String t) {
        return ChatRequests.Message.assistant(t, List.of(), null);
    }

    private final String big = "line one of a big file\n" + "x".repeat(5_000);

    private final List<ChatRequests.Message> history = List.of(
            user("first"),
            call("a"),
            result("a", big),
            answer("ok"),
            user("second"),
            call("b"),
            result("b", big),
            answer("ok"),
            user("third"),
            call("c"),
            result("c", big),
            answer("ok"));

    @Test
    void itIsDueAtThreeQuartersOfTheWindow() {
        assertFalse(Compaction.due(95_000, 128_000));
        assertTrue(Compaction.due(96_000, 128_000));
        assertFalse(Compaction.due(1_000_000, 0), "an unknown window never compacts by itself");
    }

    @Test
    void theLastTwoTurnsAreKept() {
        assertEquals(4, Compaction.keepFrom(history, 2));
        assertEquals(0, Compaction.keepFrom(history.subList(0, 8), 2), "two turns: nothing older to touch");
    }

    @Test
    void onlyLongToolResultsBeforeTheKeptTurnsAreStubbed() {
        Compaction.Stubbed s = Compaction.stubOldResults(history, 2);
        assertTrue(s.history().get(2).content().startsWith(Compaction.STUB_PREFIX + "line one of a big file"));
        assertEquals("a", s.history().get(2).toolCallId(), "the stub still answers its call");
        assertEquals(big, s.history().get(6).content(), "the kept turns are whole");
        assertTrue(s.droppedChars() > 4_000);
        assertEquals(history.size(), s.history().size());
        assertEquals(0, Compaction.stubOldResults(s.history(), 2).droppedChars(), "a stub is not stubbed again");
    }

    @Test
    void aSummaryStandsInForTheOldTurns() {
        List<ChatRequests.Message> after = Compaction.withSummary("we fixed A", history.subList(4, 12));
        assertEquals("user", after.get(0).role());
        assertTrue(after.get(0).content().contains("we fixed A"));
        assertEquals("assistant", after.get(1).role());
        assertEquals("second", after.get(2).content());
        assertEquals("", EditoraAgent.shownPrompt(after.get(0).content()), "the summary is not replayed as a prompt");
    }
}
