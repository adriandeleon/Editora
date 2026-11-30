package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.editor.EditorBuffer;
import com.editora.text.LspTextEdit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Inlay hints end-to-end through a real {@link EditorBuffer} (#824): they must render <em>at their column</em>
 * and leave the document alone.
 *
 * <p>The fork already proves the index translation ({@code InlayIndexTest}, {@code InlayTest}); what is
 * asserted here is Editora's own wiring — that {@code setInlayHints} reaches the area's inlay factory, that
 * clearing removes them again, and above all that nothing about the buffer's text or selection changes,
 * since a hint leaking into the document would corrupt a file on save.
 */
@Tag("fx")
class InlayHintRenderFxTest {

    private static final String TEXT = "copy(true);";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static EditorBuffer buffer() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(TEXT);
            return b;
        });
    }

    @Test
    void hintsNeverEnterTheDocument() throws Exception {
        EditorBuffer b = buffer();
        FxTestSupport.runOnFx(() -> b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:"))));

        assertEquals(TEXT, FxTestSupport.callOnFx(b::getContent), "the hint must not reach the document");
        assertEquals(TEXT.length(), FxTestSupport.callOnFx(() -> b.getContent().length()));
    }

    @Test
    void aSelectionAcrossAHintYieldsOnlyDocumentText() throws Exception {
        EditorBuffer b = buffer();
        FxTestSupport.runOnFx(() -> {
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:")));
            b.getArea().selectAll();
        });
        // The label is scenery: copying the line must not pick it up.
        assertEquals(TEXT, FxTestSupport.callOnFx(() -> b.getArea().getSelectedText()));
    }

    /**
     * A hint whose label part names a location goes there on Ctrl/Cmd-click (the hint's type, as Ctrl/Cmd-click on a
     * name goes to its definition); the click places no caret.
     */
    @Test
    void ctrlClickOnAHintGoesWhereItsLabelPartPoints() throws Exception {
        EditorBuffer b = buffer();
        java.nio.file.Path target = java.nio.file.Path.of("/w/item.rs");
        java.util.List<String> went = new java.util.ArrayList<>();
        javafx.stage.Stage stage = FxTestSupport.callOnFx(() -> {
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:", "the parameter", target, 3, 11)));
            b.setInlayHintNavigator((file, line, col) -> went.add(file + ":" + line + ":" + col));
            javafx.stage.Stage st = new javafx.stage.Stage();
            st.setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane(b.getArea()), 600, 200));
            st.show();
            return st;
        });
        try {
            FxTestSupport.drainFx();
            javafx.geometry.Point2D at = FxTestSupport.callOnFx(() -> {
                b.getArea().layout();
                javafx.scene.Node label = b.getArea().lookupAll(".inlay-hint").stream()
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("the hint is drawn"));
                var bounds = label.localToScene(label.getBoundsInLocal());
                return new javafx.geometry.Point2D(bounds.getCenterX(), bounds.getCenterY());
            });
            FxTestSupport.runOnFx(() -> javafx.event.Event.fireEvent(
                    b.getArea(),
                    new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            at.getX(),
                            at.getY(),
                            at.getX(),
                            at.getY(),
                            javafx.scene.input.MouseButton.PRIMARY,
                            1,
                            false,
                            true, // Ctrl (the shortcut on Linux and Windows)
                            false,
                            true, // Cmd (the shortcut on macOS)
                            false,
                            false,
                            false,
                            false,
                            false,
                            true,
                            null)));
            assertEquals(List.of(target + ":3:11"), went);
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    /**
     * A hint with edits is written into the code on a double-click, as one undo step, the caret after it; once the
     * text changed after the hints came, a double-click writes nothing (its positions would land elsewhere).
     */
    @Test
    void doubleClickOnAHintWritesItIntoTheCode() throws Exception {
        EditorBuffer b = buffer();
        EditorBuffer.InlayHint hint = new EditorBuffer.InlayHint(
                0, 5, "overwrite:", null, null, 0, 0, List.of(new LspTextEdit(0, 5, 0, 5, "overwrite: ")));
        javafx.stage.Stage stage = FxTestSupport.callOnFx(() -> {
            b.setInlayHints(List.of(hint));
            javafx.stage.Stage st = new javafx.stage.Stage();
            st.setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane(b.getArea()), 600, 200));
            st.show();
            return st;
        });
        try {
            FxTestSupport.drainFx();
            doubleClickHint(b);
            assertEquals("copy(overwrite: true);", FxTestSupport.callOnFx(b::getContent));
            assertEquals(16, FxTestSupport.<Integer>callOnFx(() -> b.getArea().getCaretPosition()), "after it");
            FxTestSupport.runOnFx(() -> b.getArea().undo());
            assertEquals(TEXT, FxTestSupport.callOnFx(b::getContent), "one undo step");

            FxTestSupport.runOnFx(() -> b.setInlayHints(List.of(hint)));
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> b.getArea().insertText(0, "x"));
            doubleClickHint(b);
            assertEquals("x" + TEXT, FxTestSupport.callOnFx(b::getContent), "stale: nothing written");
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    private static void doubleClickHint(EditorBuffer b) throws Exception {
        javafx.geometry.Point2D at = FxTestSupport.callOnFx(() -> {
            b.getArea().layout();
            javafx.scene.Node label = b.getArea().lookupAll(".inlay-hint").stream()
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("the hint is drawn"));
            var bounds = label.localToScene(label.getBoundsInLocal());
            return new javafx.geometry.Point2D(bounds.getCenterX(), bounds.getCenterY());
        });
        FxTestSupport.runOnFx(() -> javafx.event.Event.fireEvent(
                b.getArea(),
                new javafx.scene.input.MouseEvent(
                        javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                        at.getX(),
                        at.getY(),
                        at.getX(),
                        at.getY(),
                        javafx.scene.input.MouseButton.PRIMARY,
                        2,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        true,
                        null)));
    }

    /**
     * Every typing pause asks the server for the hints again, and most answers are what is shown: such an answer
     * does not refresh the areas, which re-laid out every line that has a hint.
     */
    @Test
    void theSameHintsAgainRefreshNothing() throws Exception {
        EditorBuffer b = buffer();
        int[] changes = FxTestSupport.callOnFx(() -> {
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:")));
            int[] count = {0};
            b.getArea().inlayFactoryProperty().addListener((o, was, now) -> count[0]++);
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:")));
            int same = count[0];
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "other:")));
            return new int[] {same, count[0]};
        });
        assertEquals(0, changes[0], "an equal answer leaves the areas alone");
        assertTrue(changes[1] > 0, "a different one refreshes them");
    }

    /**
     * A different answer swaps the factory once, never through null: the null in between cleared every hinted line
     * and the real factory rebuilt it, two re-layouts per line per answer.
     */
    @Test
    void aNewAnswerRefreshesOnceWithoutANullFactory() throws Exception {
        EditorBuffer b = buffer();
        List<Object> seen = FxTestSupport.callOnFx(() -> {
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:")));
            List<Object> values = new ArrayList<>();
            b.getArea().inlayFactoryProperty().addListener((o, was, now) -> values.add(now == null ? "null" : now));
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "other:")));
            return values;
        });
        assertEquals(1, seen.size(), "one change per answer: " + seen);
        assertTrue(!"null".equals(seen.get(0)), "never through a null factory");
        assertEquals(
                "other:",
                FxTestSupport.callOnFx(
                        () -> b.getArea().getInlayFactory().apply(0).get(0).getText()));
    }

    @Test
    void clearingRemovesThem() throws Exception {
        EditorBuffer b = buffer();
        FxTestSupport.runOnFx(() -> {
            b.setInlayHints(List.of(new EditorBuffer.InlayHint(0, 5, "overwrite:")));
            b.setInlayHints(null);
        });
        assertEquals(TEXT, FxTestSupport.callOnFx(b::getContent));
        assertTrue(FxTestSupport.callOnFx(() -> b.getArea().getInlayFactory() == null
                || b.getArea().getInlayFactory().apply(0) == null
                || b.getArea().getInlayFactory().apply(0).isEmpty()));
    }

    @Test
    void theFactoryReportsHintsOnTheRightLineOnly() throws Exception {
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer x = new EditorBuffer();
            x.setContent("first();\nsecond(true);");
            return x;
        });
        FxTestSupport.runOnFx(() -> b.setInlayHints(List.of(new EditorBuffer.InlayHint(1, 7, "flag:"))));

        assertEquals(0, FxTestSupport.callOnFx(() -> {
            var on0 = b.getArea().getInlayFactory().apply(0);
            return on0 == null ? 0 : on0.size();
        }));
        assertEquals(
                1,
                FxTestSupport.callOnFx(
                        () -> b.getArea().getInlayFactory().apply(1).size()));
        assertEquals(
                7,
                FxTestSupport.callOnFx(
                        () -> b.getArea().getInlayFactory().apply(1).get(0).getColumn()));
    }
}
