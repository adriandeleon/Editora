package com.editora.editor;

import java.util.List;
import java.util.Map;

import com.editora.text.LspDiagnostic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How plugins' markup follows an edit until the decorators answer again ({@link PluginMarkup#edited}). */
class PluginMarkupTest {

    private static PluginMarkup.Wash wash(int line) {
        return new PluginMarkup.Wash(line, 0, line, 4, "accent");
    }

    private static PluginMarkup.Note note(int line) {
        return new PluginMarkup.Note(line, -1, "n" + line, "info", null, "o", null);
    }

    private static PluginMarkup.Mark mark(int line) {
        return new PluginMarkup.Mark(line, "dot", "muted", null, "o", "k" + line);
    }

    private static LspDiagnostic problem(int line) {
        return new LspDiagnostic(line, 0, line, 2, LspDiagnostic.Severity.WARNING, "p" + line, null, "plugin");
    }

    private static final PluginMarkup MARKUP = new PluginMarkup(
            List.of(wash(1), wash(5)),
            Map.of(1, List.of(note(1)), 5, List.of(note(5))),
            Map.of(1, mark(1), 3, mark(3), 5, mark(5)),
            List.of(problem(1), problem(5)));

    @Test
    void linesAddedAboveMoveEverythingBelowDown() {
        PluginMarkup after = MARKUP.edited(3, 0, 2); // two lines typed on line 3
        assertEquals(List.of(wash(1), wash(7)), after.washes());
        PluginMarkup.Note n5 = note(5);
        PluginMarkup.Mark m5 = mark(5);
        assertEquals(
                Map.of(
                        1,
                        List.of(note(1)),
                        7,
                        List.of(new PluginMarkup.Note(7, -1, n5.text(), "info", null, "o", null))),
                after.notes(),
                "a note moves, its text stays");
        assertEquals(
                Map.of(1, mark(1), 3, mark(3), 7, new PluginMarkup.Mark(7, "dot", "muted", null, "o", m5.key())),
                after.marks(),
                "the edited line keeps its mark");
        assertEquals(List.of(problem(1), problem(5).shifted(2)), after.problems());
    }

    @Test
    void linesRemovedTakeTheirMarkupWithThem() {
        PluginMarkup after = MARKUP.edited(2, 3, 0); // lines 3 to 5 joined onto line 2
        assertEquals(List.of(wash(1)), after.washes(), "the wash on a removed line is gone");
        assertEquals(Map.of(1, List.of(note(1))), after.notes());
        assertEquals(Map.of(1, mark(1)), after.marks());
        assertEquals(List.of(problem(1)), after.problems());
    }

    @Test
    void anEditWithinALineHidesThatLinesWashesNotesAndProblemsButKeepsItsMark() {
        PluginMarkup after = MARKUP.edited(5, 0, 0);
        assertEquals(List.of(wash(1)), after.washes(), "drawn on text that moved under it, it would be wrong");
        assertEquals(Map.of(1, List.of(note(1))), after.notes());
        assertEquals(MARKUP.marks(), after.marks(), "a mark is about the line, which is still there");
        assertEquals(List.of(problem(1)), after.problems());
    }

    @Test
    void anEditBelowEverythingChangesNothing() {
        assertSame(MARKUP, MARKUP.edited(9, 1, 0));
        assertSame(PluginMarkup.NONE, PluginMarkup.NONE.edited(0, 2, 0));
        assertTrue(PluginMarkup.NONE.isEmpty());
    }

    @Test
    void aWashEndingAtTheStartOfTheEditedLineStays() {
        PluginMarkup.Wash wholeLine = new PluginMarkup.Wash(2, 0, 3, 0, "muted"); // all of line 2
        PluginMarkup m = new PluginMarkup(List.of(wholeLine), Map.of(), Map.of(), List.of());
        assertEquals(List.of(wholeLine), m.edited(3, 0, 0).washes());
    }
}
