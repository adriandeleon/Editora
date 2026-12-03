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
