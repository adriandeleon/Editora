package com.editora.editops;

import java.util.List;
import java.util.regex.Pattern;

import com.editora.editops.LinkedEdit.Mirror;
import com.editora.editops.LinkedEdit.Range;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkedEditTest {

    private static final String DOC = "<div>x</div>";
    private static final List<Range> DIV = List.of(new Range(1, 4), new Range(8, 11));

    private static String text(Range r) {
        return DOC.substring(r.start(), r.end());
    }

    @Test
    void aCaretInATagNameIsSeen() {
        assertTrue(LinkedEdit.inTagName("<"));
        assertTrue(LinkedEdit.inTagName("<di"));
        assertTrue(LinkedEdit.inTagName("x</di"));
        assertTrue(LinkedEdit.inTagName("a </"));
        assertTrue(LinkedEdit.inTagName("<my-el.Item:x_$"));
        assertFalse(LinkedEdit.inTagName(""));
        assertFalse(LinkedEdit.inTagName("<div "));
        assertFalse(LinkedEdit.inTagName("<div class"));
        assertFalse(LinkedEdit.inTagName("div"));
        assertFalse(LinkedEdit.inTagName("a < b"));
    }

    @Test
    void validRangesComeBackSorted() {
        List<Range> reversed = List.of(DIV.get(1), DIV.get(0));
        assertEquals(DIV, LinkedEdit.validate(reversed, 4, DOC.length(), LinkedEditTest::text));
        assertEquals(DIV, LinkedEdit.validate(DIV, 9, DOC.length(), LinkedEditTest::text));
    }

    @Test
    void rangesThatCannotBeLinkedAreRefused() {
        assertNull(LinkedEdit.validate(List.of(DIV.get(0)), 2, DOC.length(), LinkedEditTest::text), "one range");
        assertNull(LinkedEdit.validate(DIV, 6, DOC.length(), LinkedEditTest::text), "the caret in neither");
        assertNull(
                LinkedEdit.validate(List.of(new Range(1, 4), new Range(7, 10)), 2, DOC.length(), LinkedEditTest::text),
                "different text: an answer for another document");
        assertNull(
                LinkedEdit.validate(List.of(new Range(1, 4), new Range(3, 6)), 2, DOC.length(), LinkedEditTest::text),
                "overlapping");
        assertNull(
                LinkedEdit.validate(List.of(new Range(1, 4), new Range(8, 40)), 2, DOC.length(), LinkedEditTest::text),
                "past the end");
        assertNull(
                LinkedEdit.validate(List.of(new Range(2, 2), new Range(2, 2)), 2, DOC.length(), r -> ""),
                "two empty ranges at one point");
        assertNull(
                LinkedEdit.validate(
                        List.of(
                                new Range(0, LinkedEdit.MAX_RANGE + 1),
                                new Range(2000, 2000 + LinkedEdit.MAX_RANGE + 1)),
                        0,
                        5000,
                        r -> "x"),
                "too long to be a name");
    }

    @Test
    void anEditInsideARangeOrAtItsEndsBelongsToIt() {
        assertEquals(0, LinkedEdit.editedRange(DIV, 4, 0), "typed at the end of <div");
        assertEquals(0, LinkedEdit.editedRange(DIV, 1, 0), "typed at its start");
        assertEquals(1, LinkedEdit.editedRange(DIV, 8, 3), "the closer's whole name replaced");
        assertEquals(-1, LinkedEdit.editedRange(DIV, 3, 2), "past the name's end");
        assertEquals(-1, LinkedEdit.editedRange(DIV, 5, 0), "in the text");
    }

    @Test
    void typingInTheOpenerMirrorsOntoTheCloser() {
        // <div|>x</div> + "x" → <divx>x</div>; ranges [1,5) [9,12)
        List<Range> after = LinkedEdit.afterEdit(DIV, 0, 0, 1);
        assertEquals(List.of(new Range(1, 5), new Range(9, 12)), after);
        LinkedEdit.Plan plan = LinkedEdit.mirror(after, 0, "divx", LinkedEdit.wordPattern(null));
        assertNotNull(plan);
        assertEquals(List.of(new Mirror(9, 12, "divx")), plan.mirrors());
        assertEquals(List.of(new Range(1, 5), new Range(9, 13)), plan.ranges());
        assertEquals(0, plan.shiftCaret(), "the closer is after the caret");
    }

    @Test
    void typingInTheCloserMirrorsOntoTheOpenerAndShiftsTheCaret() {
        List<Range> after = LinkedEdit.afterEdit(DIV, 1, 3, 1); // "div" in the closer replaced by "p"
        assertEquals(List.of(new Range(1, 4), new Range(8, 9)), after);
        LinkedEdit.Plan plan = LinkedEdit.mirror(after, 1, "p", LinkedEdit.wordPattern(null));
        assertNotNull(plan);
        assertEquals(List.of(new Mirror(1, 4, "p")), plan.mirrors());
        assertEquals(List.of(new Range(1, 2), new Range(6, 7)), plan.ranges(), "<p>x</p>");
        assertEquals(-2, plan.shiftCaret());
    }

    @Test
    void mirrorsGoLastRangeFirst() {
        List<Range> three = List.of(new Range(0, 1), new Range(5, 6), new Range(10, 11));
        LinkedEdit.Plan plan =
                LinkedEdit.mirror(LinkedEdit.afterEdit(three, 1, 0, 1), 1, "ab", Pattern.compile("\\w*"));
        assertNotNull(plan);
        assertEquals(List.of(new Mirror(11, 12, "ab"), new Mirror(0, 1, "ab")), plan.mirrors());
        assertEquals(List.of(new Range(0, 2), new Range(6, 8), new Range(12, 14)), plan.ranges());
        assertEquals(1, plan.shiftCaret());
    }

    @Test
    void leavingTheWordPatternEndsTheLink() {
        Pattern ts = LinkedEdit.wordPattern("[a-zA-Z0-9:\\-\\._$]*");
        assertNull(LinkedEdit.mirror(DIV, 0, "div ", ts), "a space: an attribute follows");
        assertNull(LinkedEdit.mirror(DIV, 0, "div>", LinkedEdit.wordPattern(null)));
        assertNotNull(LinkedEdit.mirror(DIV, 0, "", ts), "an empty name keeps the link");
        assertNotNull(
                LinkedEdit.mirror(DIV, 0, "", LinkedEdit.wordPattern("[^\\s>]+")),
                "even under a pattern that needs a character (lemminx)");
        assertNotNull(LinkedEdit.mirror(DIV, 0, "Ünïcode-ok", LinkedEdit.wordPattern(null)));
    }

    @Test
    void anUnusableWordPatternFallsBackToTheDefault() {
        assertSame(LinkedEdit.wordPattern(null), LinkedEdit.wordPattern("(unclosed"));
        assertSame(LinkedEdit.wordPattern(null), LinkedEdit.wordPattern(""));
    }
}
