package com.editora.plugin;

import java.util.ArrayList;
import java.util.List;

import com.editora.plugin.Decorations.GutterIcon;
import com.editora.plugin.Decorations.GutterMark;
import com.editora.plugin.Decorations.InlineNote;
import com.editora.plugin.Decorations.Range;
import com.editora.plugin.Decorations.Severity;
import com.editora.plugin.Decorations.Tint;
import com.editora.plugin.Decorations.TokenRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The decoration values a plugin builds (plugin API level 2): checked as they are made, copied, and built up. */
class DecorationsTest {

    @Test
    void aRangeRefusesNegativePositionsAndAnEndBeforeItsStart() {
        assertThrows(IllegalArgumentException.class, () -> new Range(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Range(0, 0, 0, -2));
        assertThrows(IllegalArgumentException.class, () -> new Range(2, 0, 1, 5), "ends on an earlier line");
        assertThrows(IllegalArgumentException.class, () -> new Range(1, 4, 1, 3), "ends before it starts");
        assertEquals(new Range(3, 1, 3, 4), Range.of(3, 1, 4));
        assertEquals(new Range(3, 0, 4, 0), Range.line(3), "a whole line runs to the start of the next");
        assertEquals(new Range(1, 2, 1, 2), new Range(1, 2, 1, 2), "an empty range is allowed");
    }

    @Test
    void notesAndMarksRefuseNegativeLines() {
        assertThrows(IllegalArgumentException.class, () -> new InlineNote(-1, 0, "x", Tint.INFO, null, null));
        assertThrows(IllegalArgumentException.class, () -> new InlineNote(0, -2, "x", Tint.INFO, null, null));
        assertEquals(
                InlineNote.END_OF_LINE,
                InlineNote.endOfLine(4, "note", Tint.MUTED).col());
        assertThrows(IllegalArgumentException.class, () -> new GutterMark(-1, GutterIcon.DOT, Tint.ACCENT, null, null));
        assertThrows(NullPointerException.class, () -> new Decorations.Highlight(Range.of(0, 0, 1), null));
        assertThrows(
                NullPointerException.class, () -> new Decorations.Problem(Range.of(0, 0, 1), Severity.ERROR, null));
    }

    @Test
    void theListsAreCopiedAndNullIsEmpty() {
        List<Decorations.Highlight> mine = new ArrayList<>();
        mine.add(new Decorations.Highlight(Range.of(0, 0, 1), Tint.WARNING));
        Decorations d = new Decorations(null, mine, null, null, null);
        mine.clear();
        assertEquals(1, d.highlights().size(), "the plugin's own list changing later changes nothing");
        assertTrue(d.tokens().isEmpty());
        assertFalse(d.isEmpty());
        assertTrue(Decorations.none().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> d.highlights().clear());
    }

    @Test
    void theBuilderCollectsEachKind() {
        Decorations d = Decorations.builder()
                .token(Range.of(0, 0, 3), TokenRole.KEYWORD)
                .token(new Decorations.TokenStyle(Range.of(1, 0, 2), TokenRole.TYPE, true, false))
                .highlight(Range.line(2), Tint.SUCCESS)
                .problem(Range.of(0, 0, 1), Severity.WARNING, "careful")
                .problem(new Decorations.Problem(Range.of(1, 0, 1), Severity.ERROR, "no", "E1", "https://x.test"))
                .note(InlineNote.endOfLine(0, "note", Tint.INFO))
                .gutter(new GutterMark(1, GutterIcon.FLAG, Tint.ERROR, "tip", "k"))
                .build();
        assertEquals(2, d.tokens().size());
        assertFalse(d.tokens().get(0).bold(), "the short form keeps the theme's weight");
        assertTrue(d.tokens().get(1).bold());
        assertEquals(1, d.highlights().size());
        assertEquals(2, d.problems().size());
        assertNull(d.problems().get(0).code());
        assertEquals("E1", d.problems().get(1).code());
        assertEquals(1, d.notes().size());
        assertEquals("k", d.gutter().get(0).key());
    }
}
