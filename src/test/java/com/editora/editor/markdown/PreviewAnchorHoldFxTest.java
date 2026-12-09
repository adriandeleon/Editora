package com.editora.editor.markdown;

import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.editor.EditorFx;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A heading a link jumps to is held at the top of the preview until the pane can show it there. The jump is made on
 * estimates (blocks are measured only as they come into view), and in a full test run, {@code PreviewAnchorLinkFxTest}
 * found the preview at the end of the document instead, or at its top.
 */
@Tag("fx")
class PreviewAnchorHoldFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    private static String document() {
        StringBuilder md = new StringBuilder("# Contents\n\n- [Marker 30](#marker-30)\n\n");
        for (int i = 1; i <= 40; i++) {
            md.append("## Marker ").append(i).append("\n\n");
            md.append("Paragraph ").append(i).append(" line one.\n\nAnd a second paragraph.\n\n");
        }
        return md.toString();
    }

    /**
     * A pane not laid out yet has nothing to scroll, so the jump can only be held until it is, and the hold ran 1.5 s
     * from the jump: a first layout later than that (a busy machine, a tab shown later) left the preview at the top.
     */
    @Test
    void aHeadingJumpedToBeforeThePaneIsLaidOutIsWhereItComesUp() throws Exception {
        String doc = document();
        int target = doc.substring(0, doc.indexOf("## Marker 30\n")).split("\n", -1).length - 1;
        MarkdownPreview.Plan plan = MarkdownPreview.plan(doc, null);
        MarkdownPreview preview = EditorFx.callFx(MarkdownPreview::new);
        ScrollPane pane = EditorFx.callFx(() -> {
            ScrollPane p = new ScrollPane();
            p.setFitToWidth(true); // as BufferPreview's
            preview.attach(p);
            preview.show(plan, link -> {}, null, MarkdownPreview.KEEP_VIEW);
            return p;
        });
        // In no window yet: rendered, but nothing laid out to scroll.
        assertTrue(EditorFx.callFx(() -> preview.scrollToAnchor("marker-30")), "the heading is there");

        // Longer than the jump used to be held, counted in pulses rather than slept.
        long from = System.nanoTime();
        while (System.nanoTime() - from < 2_000_000_000L) {
            EditorFx.awaitPulses(10);
        }
        Stage stage = EditorFx.callFx(() -> {
            Stage s = new Stage();
            s.setScene(new Scene(new StackPane(pane), 800, 500));
            s.show();
            return s;
        });
        try {
            EditorFx.awaitUntil(
                    pane::viewportBoundsProperty, () -> pane.getViewportBounds().getHeight() > 100);
            EditorFx.awaitPulses(5);
            assertEquals(target, EditorFx.callFx(preview::topLine), 1.0, "the preview comes up at the heading");
        } finally {
            EditorFx.onFx(stage::hide);
        }
    }

    /**
     * Paragraphs of one long source line each are estimated at one line and wrap to several, so a heading near the
     * end is placed past the end of the estimated document: the jump scrolled to the end, and the rule that keeps a
     * reader at the end (Go to End) kept the pane there once the blocks were measured, and through the next render.
     */
    @Test
    void aHeadingEstimatedPastTheEndComesUpAtTheTopOnceMeasured() throws Exception {
        StringBuilder md = new StringBuilder("# Contents\n\n");
        String words = "word ".repeat(120);
        for (int i = 1; i <= 40; i++) {
            md.append("## Marker ")
                    .append(i)
                    .append("\n\n")
                    .append(words)
                    .append(i)
                    .append("\n\n");
        }
        String doc = md.toString();
        int target = doc.substring(0, doc.indexOf("## Marker 34\n")).split("\n", -1).length - 1;
        MarkdownPreview.Plan plan = MarkdownPreview.plan(doc, null);
        MarkdownPreview preview = EditorFx.callFx(MarkdownPreview::new);
        ScrollPane pane = EditorFx.callFx(() -> {
            ScrollPane p = new ScrollPane();
            p.setFitToWidth(true);
            preview.attach(p);
            return p;
        });
        Stage stage = EditorFx.callFx(() -> {
            Stage s = new Stage();
            s.setScene(new Scene(new StackPane(pane), 500, 400));
            s.show();
            return s;
        });
        try {
            EditorFx.awaitPulses(3);
            EditorFx.onFx(() -> preview.show(plan, link -> {}, null, MarkdownPreview.KEEP_VIEW));
            EditorFx.awaitPulses(3);
            assertTrue(EditorFx.callFx(() -> preview.scrollToAnchor("marker-34")), "the heading is there");
            EditorFx.awaitPulses(5);
            assertEquals(target, EditorFx.callFx(preview::topLine), 1.0, "the heading is at the top");

            EditorFx.onFx(() -> preview.show(plan, link -> {}, null, MarkdownPreview.KEEP_VIEW)); // a re-render
            EditorFx.awaitPulses(5);
            assertEquals(target, EditorFx.callFx(preview::topLine), 1.0, "and stays there through a render");

            // Text typed above it while it is held: the heading moves down two lines and stays at the top.
            String edited = doc.replace("## Marker 10\n", "Inserted paragraph.\n\n## Marker 10\n");
            MarkdownPreview.Plan editedPlan = MarkdownPreview.plan(edited, null);
            EditorFx.onFx(() -> preview.show(editedPlan, link -> {}, null, MarkdownPreview.KEEP_VIEW));
            EditorFx.awaitPulses(5);
            assertEquals(target + 2, EditorFx.callFx(preview::topLine), 1.0, "the heading, not its old line");
        } finally {
            EditorFx.onFx(stage::hide);
        }
    }
}
