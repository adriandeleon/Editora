package com.editora.ui;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The line arithmetic of keeping and undoing agent changes, at the ends of a file especially. */
class AgentHunksTest {

    private static AgentHunks.Hunk only(String before, String now) {
        List<AgentHunks.Hunk> hunks = AgentHunks.diff(before, now);
        assertEquals(1, hunks.size(), hunks.toString());
        return hunks.get(0);
    }

    /** Keeping every change of {@code before → now} makes the baseline {@code now}; undoing them all gives {@code before}. */
    private static void roundTrip(String before, String now) {
        String baseline = before;
        String text = now;
        for (AgentHunks.Hunk h : AgentHunks.diff(before, now).reversed()) { // from the end: earlier lines stay put
            baseline = AgentHunks.keep(baseline, h);
            AgentHunks.Edit undo = AgentHunks.undo(text, 0, h);
            text = text.substring(0, undo.start()) + undo.text() + text.substring(undo.end());
        }
        assertEquals(now, baseline, "kept all: " + before.replace("\n", "⏎") + " → " + now.replace("\n", "⏎"));
        assertEquals(before, text, "undone all: " + before.replace("\n", "⏎") + " → " + now.replace("\n", "⏎"));
    }

    @Test
    void aChangedLineIsOneHunkByLineOfTheTextNow() {
        AgentHunks.Hunk h = only("a\nb\nc\n", "a\nB\nc\n");
        assertEquals(new AgentHunks.Hunk(1, List.of("b"), 1, List.of("B")), h);
        assertEquals(1, h.toGitHunk().line());
        assertEquals(1, h.toGitHunk().count());
    }

    @Test
    void keepAndUndoAreExactEverywhereInTheFile() {
        roundTrip("a\nb\nc\n", "a\nB\nc\n"); // middle
        roundTrip("a\nb\nc\n", "A\nb\nc\n"); // first line
        roundTrip("a\nb\nc", "a\nb\nC"); // last line, no final newline
        roundTrip("a\nb\nc\n", "a\nb\nc\nd\n"); // added at the end
        roundTrip("a\nb\nc\n", "a\nc\n"); // a pure deletion
        roundTrip("a\nb\nc\n", "b\nc\n"); // the first line deleted
        roundTrip("a\nb\nc\n", "a\nb\n"); // the last line deleted
        roundTrip("a\nb", "a\nb\n"); // a final newline added
        roundTrip("", "new file\n"); // a created file
        roundTrip("x\n", ""); // everything removed
        roundTrip("one\ntwo\nthree\nfour\n", "ONE\ntwo\nTHREE\nfour\nfive\n"); // several hunks
    }

    @Test
    void keepingOneChangeLeavesTheOthersToReview() {
        String before = "one\ntwo\nthree\n";
        String now = "ONE\ntwo\nTHREE\n";
        List<AgentHunks.Hunk> hunks = AgentHunks.diff(before, now);
        String baseline = AgentHunks.keep(before, hunks.get(0));
        assertEquals("ONE\ntwo\nthree\n", baseline);
        assertEquals(
                List.of(new AgentHunks.Hunk(2, List.of("three"), 2, List.of("THREE"))), AgentHunks.diff(baseline, now));
    }

    @Test
    void undoInANarrowedRegionCountsFromItsFirstLine() {
        AgentHunks.Hunk h = only("l0\nl1\nl2\nl3\n", "l0\nl1\nL2\nl3\n");
        String region = "l1\nL2"; // lines 1–2 of the document
        AgentHunks.Edit undo = AgentHunks.undo(region, 1, h);
        assertEquals("l1\nl2", region.substring(0, undo.start()) + undo.text() + region.substring(undo.end()));
    }

    @Test
    void anEditIsTheSmallestReplacement() {
        assertEquals(new AgentHunks.Edit(4, 5, "X"), AgentHunks.edit("abc\nd\nef", "abc\nX\nef"));
        assertEquals(new AgentHunks.Edit(3, 3, "\nz"), AgentHunks.edit("abc", "abc\nz"));
        assertEquals(new AgentHunks.Edit(4, 4, ""), AgentHunks.edit("same", "same"), "nothing to replace");
    }

    @Test
    void aBaselineReadFromDiskComparesAsTheBufferHoldsIt() {
        assertEquals(List.of(), AgentHunks.diff("a\r\nb\r\n", "a\nb\n"));
        assertEquals("a\nb\nc", AgentHunks.normalized("a\r\nb\rc"));
    }
}
