package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where a long prompt, plan or subagent text is folded (ADE UI/UX review 2026-12-11, C1, C13, C26). Pure. */
class AdeFoldedTextTest {

    private static String numbered(int lines, String prefix) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) {
            sb.append(prefix).append(i).append('\n');
        }
        return sb.toString().stripTrailing();
    }

    @Test
    void aShortTextDoesNotFoldAndALongOneDoesByLinesOrCharacters() {
        assertFalse(AdeFoldedText.folds("one\ntwo", 15, 2_000));
        assertTrue(AdeFoldedText.folds(numbered(16, "l"), 15, 2_000));
        assertTrue(AdeFoldedText.folds("x".repeat(2_001), 15, 2_000));
        assertEquals(0, AdeFoldedText.lines(""));
        assertEquals(3, AdeFoldedText.lines("a\nb\nc"));
        assertEquals("one\ntwo", AdeFoldedText.cut("one\ntwo", 15, 2_000, false));
    }

    @Test
    void plainTextIsCutAtALineBreakElseASpace() {
        assertEquals(numbered(15, "line "), AdeFoldedText.cut(numbered(40, "line "), 15, 2_000, false));
        String words = "word ".repeat(1_000);
        String head = AdeFoldedText.cut(words, 15, 2_000, false);
        assertTrue(head.length() <= 2_000);
        assertTrue(head.endsWith("word"), "not mid-word: " + head.substring(head.length() - 10));
    }

    @Test
    void markdownIsCutWhereABlockEndsNeverInsideACodeFence() {
        String plan =
                "# Plan\n\n" + numbered(10, "- step ") + "\n\n```java\n" + numbered(15, "code ") + "\n```\n\nAfter.";
        String head = AdeFoldedText.cut(plan, 20, 6_000, true);
        assertFalse(head.contains("```"), "the cut at line 20 fell in the fence: it goes before it\n" + head);
        assertTrue(head.endsWith("- step 10"), head);
    }

    @Test
    void aCutAfterAClosedFenceKeepsTheWholeFence() {
        String md = "Intro\n```\n" + numbered(14, "c") + "\n```\n" + numbered(30, "tail ");
        String head = AdeFoldedText.cut(md, 20, 6_000, true);
        assertTrue(head.endsWith("```"), head);
        assertEquals(2, head.split("```", -1).length - 1, "both fence lines");
    }

    @Test
    void aFenceWithNoEarlierBoundaryIsClosedWhereItIsCut() {
        String md = "```\n" + numbered(40, "c");
        String head = AdeFoldedText.cut(md, 20, 6_000, true);
        assertTrue(head.endsWith("\n```"), "the open fence is closed: " + head);
    }

    @Test
    void aListItemIsNotSplitMidItem() {
        String md = numbered(12, "1. item ").replace("\n", "\n   more of it\n");
        String head = AdeFoldedText.cut(md, 20, 6_000, true);
        assertTrue(head.endsWith("more of it"), "ends with a whole item: " + head);
    }
}
