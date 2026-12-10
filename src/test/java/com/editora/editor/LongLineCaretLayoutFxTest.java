package com.editora.editor;

import java.lang.reflect.Method;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A caret or selection that moves on a long line must not make the line's cell measure itself again. Measuring
 * costs a full layout of the line's text two to five times (TextFlow switches its wrapping width to 0 and back),
 * which on a minified file's 5 MiB line stalled the FX thread past 20 s on macOS: InitialFileLoadFxTest's
 * long-line test timed out in CI. RichTextFX 0.11.7-inlay.5 lays out only the text flow for these moves.
 */
@Tag("fx")
class LongLineCaretLayoutFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    @Test
    void movingTheCaretOrSelectionOnALongLineDoesNotMeasureItsCellAgain() throws Exception {
        String content = "x".repeat(256 * 1024) + "\nshort line\n";
        EditorBuffer[] buffer = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            buffer[0] = new EditorBuffer();
            // The long-line profile a file of this shape opens with: no wrapping, the line laid out in segments.
            buffer[0].setLargeFile(true);
            buffer[0].wrap().setSuppressed(true);
            buffer[0].setWordWrap(false);
            buffer[0].setInitialContent(content, true);
            stage[0] = EditorFx.show(buffer[0], 900, 400);
        });
        try {
            // Settled: the long line's cell was measured and three pulses since have left it alone.
            int before = -1;
            for (int round = 0; ; round++) {
                EditorFx.awaitPulses(3);
                int now = EditorFx.callFx(() -> measures(buffer[0]));
                if (now == before) {
                    break;
                }
                assertTrue(round < 100, "the long line's cell is still being measured after 300 pulses");
                before = now;
            }

            for (int i = 1; i <= 4; i++) {
                int at = i * 50_000;
                EditorFx.onFx(() -> buffer[0].getArea().moveTo(at));
                EditorFx.awaitPulses(2);
            }
            EditorFx.onFx(() -> buffer[0].getArea().selectRange(10, 200_000));
            EditorFx.awaitPulses(2);
            EditorFx.onFx(() -> buffer[0].getArea().selectRange(100, 100));
            EditorFx.awaitPulses(2);

            assertEquals(
                    before,
                    EditorFx.callFx(() -> measures(buffer[0])),
                    "each caret or selection move measured the long line's cell again");
        } finally {
            EditorFx.onFx(() -> stage[0].close());
        }
    }

    /**
     * Only the pieces of a long line near the screen are drawn: a full repaint (the first frame, a resize, a window
     * closing) drew every glyph of a 5 MiB line, and in software rendering on a macOS CI runner that held the render
     * lock past the 20 s an FX task may take. Scrolling along the line moves which pieces show, and hiding them does
     * not measure the line's cell again (a jump along the line does, on its own).
     */
    @Test
    void onlyThePiecesOfALongLineNearTheScreenAreDrawn() throws Exception {
        String content = "x".repeat(256 * 1024) + "\nshort line\n";
        EditorBuffer[] buffer = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            buffer[0] = new EditorBuffer();
            buffer[0].setLargeFile(true);
            buffer[0].wrap().setSuppressed(true);
            buffer[0].setWordWrap(false);
            buffer[0].setInitialContent(content, true);
            stage[0] = EditorFx.show(buffer[0], 900, 400);
        });
        try {
            EditorFx.awaitPulses(3);
            int pieces = EditorFx.callFx(() -> pieces(buffer[0], false));
            assertEquals(64, pieces, "the line is laid out in 4 KiB pieces");
            int shown = EditorFx.callFx(() -> pieces(buffer[0], true));
            assertTrue(shown >= 1 && shown <= 3, "only the pieces near the screen are shown, not " + shown);
            assertTrue(EditorFx.callFx(() -> firstShown(buffer[0])) == 0, "at the start of the line, its first piece");

            EditorFx.onFx(() -> {
                buffer[0].getArea().moveTo(256 * 1024);
                buffer[0].getArea().requestFollowCaret();
            });
            EditorFx.awaitPulses(3);

            assertEquals(63, EditorFx.callFx(() -> lastShown(buffer[0])), "at the end of the line, its last piece");
            shown = EditorFx.callFx(() -> pieces(buffer[0], true));
            assertTrue(shown >= 1 && shown <= 3, "still only the pieces near the screen, not " + shown);

            // Every piece drawn again, and one layout pass hides the far ones: that must not measure the cell.
            int measured = EditorFx.callFx(() -> measures(buffer[0]));
            EditorFx.onFx(() -> {
                pieceNodes(buffer[0]).forEach(piece -> piece.setOpacity(1));
                buffer[0].getArea().requestLayout();
            });
            EditorFx.awaitPulses(3);
            shown = EditorFx.callFx(() -> pieces(buffer[0], true));
            assertTrue(shown >= 1 && shown <= 3, "hidden again after a layout pass, not " + shown + " shown");
            assertEquals(
                    measured,
                    EditorFx.callFx(() -> measures(buffer[0])),
                    "hiding pieces does not measure the line's cell again");
        } finally {
            EditorFx.onFx(() -> stage[0].close());
        }
    }

    /**
     * An idle editor costs no culling work: the pass runs after a layout of the area, not on every pulse. It asked
     * the area which paragraphs are on screen about 60 times a second, about 1 ms of FX time a second for nothing
     * (the release perf A/B's idle FX time, 72 to 100 ms per 20 s against v0.30.1).
     */
    @Test
    void anIdleEditorDoesNoCullingWorkOnEachPulse() throws Exception {
        String content = "x".repeat(256 * 1024) + "\n" + "short line\n".repeat(200);
        EditorBuffer[] buffer = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            buffer[0] = new EditorBuffer();
            buffer[0].setLargeFile(true);
            buffer[0].wrap().setSuppressed(true);
            buffer[0].setWordWrap(false);
            buffer[0].setInitialContent(content, true);
            stage[0] = EditorFx.show(buffer[0], 900, 400);
            buffer[0].getArea().requestFocus();
        });
        try {
            LongLineCulling culling = EditorFx.callFx(() -> LongLineCulling.of(buffer[0].getArea()));
            assertTrue(culling != null, "the main view culls its long lines");
            EditorFx.awaitPulses(10);
            int settled = EditorFx.callFx(culling::looks);
            EditorFx.awaitPulses(60);
            int idle = EditorFx.callFx(culling::looks) - settled;
            assertTrue(idle <= 2, "60 idle pulses looked at the area " + idle + " times");

            // Scrolling along the line lays the area out again: it is looked at, and the far end's pieces show.
            EditorFx.onFx(() -> {
                buffer[0].getArea().moveTo(256 * 1024);
                buffer[0].getArea().requestFollowCaret();
            });
            EditorFx.awaitPulses(3);
            assertTrue(EditorFx.callFx(culling::looks) > settled + idle, "a scroll is looked at");
            assertEquals(63, EditorFx.callFx(() -> lastShown(buffer[0])), "at the end of the line, its last piece");
        } finally {
            EditorFx.onFx(() -> stage[0].close());
        }
    }

    /** The pieces of paragraph 0's text, all of them or only those shown. FX thread. */
    private static int pieces(EditorBuffer buffer, boolean shownOnly) {
        int n = 0;
        for (Node piece : pieceNodes(buffer)) {
            if (!shownOnly || piece.getOpacity() > 0) {
                n++;
            }
        }
        return n;
    }

    private static int firstShown(EditorBuffer buffer) {
        java.util.List<Node> all = pieceNodes(buffer);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getOpacity() > 0) {
                return i;
            }
        }
        return -1;
    }

    private static int lastShown(EditorBuffer buffer) {
        java.util.List<Node> all = pieceNodes(buffer);
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).getOpacity() > 0) {
                return i;
            }
        }
        return -1;
    }

    private static java.util.List<Node> pieceNodes(EditorBuffer buffer) {
        for (Node node : buffer.getArea().lookupAll(".paragraph-text")) {
            java.util.List<Node> pieces = ((Parent) node)
                    .getChildrenUnmodifiable().stream()
                            .filter(InitialDocument::isLongLineSegment)
                            .toList();
            if (!pieces.isEmpty()) {
                return pieces;
            }
        }
        throw new AssertionError("the long line has no pieces on screen");
    }

    /** How often the cell of paragraph 0 has computed its preferred height (the fork counts it). FX thread. */
    private static int measures(EditorBuffer buffer) throws ReflectiveOperationException {
        for (Node node : buffer.getArea().lookupAll(".paragraph-box")) {
            Parent box = (Parent) node;
            Method index = box.getClass().getDeclaredMethod("getIndex");
            index.setAccessible(true);
            if ((int) index.invoke(box) == 0) {
                Method count = box.getClass().getDeclaredMethod("prefHeightComputations");
                count.setAccessible(true);
                return (int) count.invoke(box);
            }
        }
        throw new AssertionError("the long line has no cell on screen");
    }
}
