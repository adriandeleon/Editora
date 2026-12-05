package com.editora.ui;

import java.time.Duration;
import java.util.function.Consumer;

import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;

import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorBuffer.MarkdownViewMode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A link to a heading clicked in the preview takes the preview there. With only the preview showing that is
 * the whole effect a reader can see; the entries of a generated table of contents are such links.
 */
@Tag("fx")
class PreviewAnchorLinkFxTest {

    private static FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        FxTestSupport.runOnFx(() -> {
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            stage.setWidth(1000);
            stage.setHeight(700);
            stage.show();
        });
        FxTestSupport.drainFx();
    }

    @AfterAll
    static void dispose() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        fx = null;
    }

    private static String document() {
        StringBuilder md = new StringBuilder("# Contents\n\n- [Marker 30](#marker-30)\n- [Nowhere](#nowhere)\n\n");
        for (int i = 1; i <= 40; i++) {
            md.append("## Marker ").append(i).append("\n\n");
            md.append("Paragraph ").append(i).append(" line one.\n\nAnd a second paragraph.\n\n");
        }
        return md.toString();
    }

    private static double topLine(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Object preview = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "markdownPreview");
            return preview == null ? -1.0 : (Double) FxTestSupport.call(preview, "topLine", new Class<?>[] {});
        });
    }

    @Test
    void anAnchorLinkClickedInThePreviewScrollsThePreviewAndMovesTheCaret() throws Exception {
        String doc = document();
        int target = doc.substring(0, doc.indexOf("## Marker 30\n")).split("\n", -1).length - 1;
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            buffer.setContent(doc);
            buffer.setLanguageOverride("markdown");
            FxTestSupport.call(
                    fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, buffer, true);
            buffer.getArea().moveTo(0);
            buffer.setMarkdownViewMode(MarkdownViewMode.PREVIEW);
            return buffer;
        });
        // Wait for the first render: until then there is nothing to scroll.
        PulseChecks.until(
                () -> FxTestSupport.callOnFx(() -> b.scrollPreviewToAnchor("contents")),
                "the preview never rendered",
                Duration.ofSeconds(20));
        PulseChecks.until(() -> topLine(b) < 3, "the preview laid out at the top"); // laid out
        assertTrue(topLine(b) < 3, "starts at the top: " + topLine(b));

        // What a click on a rendered link does: the buffer's link handler gets the link's destination.
        Consumer<String> click = FxTestSupport.field(b, "openUrlHandler");
        FxTestSupport.runOnFx(() -> click.accept("#marker-30"));
        PulseChecks.until(
                () -> Math.abs(topLine(b) - target) <= 1.0, "the preview scrolled to the heading"); // laid out
        assertEquals(target, topLine(b), 1.0, "the preview is at the heading");
        assertEquals(
                target,
                (int) FxTestSupport.callOnFx(() -> b.getArea().getCurrentParagraph()),
                "and so is the caret, for when the editor is shown again");

        FxTestSupport.runOnFx(() -> click.accept("#nowhere"));
        // the refusal is said in the window's message log: what the click ends in
        PulseChecks.until(
                () -> {
                    try {
                        return tr("status.link.noAnchor", "#nowhere").equals(SaveDecisionsFxTest.lastMessage(fx));
                    } catch (RuntimeException notYet) {
                        return false; // nothing said yet
                    }
                },
                "the refusal in the message log");
        assertEquals(tr("status.link.noAnchor", "#nowhere"), SaveDecisionsFxTest.lastMessage(fx));
        assertEquals(target, topLine(b), 1.0, "and nothing moved");
        FxTestSupport.runOnFx(b::markClean);
    }

    /**
     * The heading a link took the preview to stays at the top when the preview changes height — a window resized, a
     * bar come up, a pane still taking its size just after the jump — both while the jump's line is held and after a
     * gesture of the reader's has let it go. The scroll pane kept its fraction instead, so the heading moved by a
     * share of the change: eight lines for a window 250 px shorter, and on a busy macOS runner a few lines (or the
     * whole way back to the top) when the pane settled after the click.
     */
    @Test
    void theHeadingALinkShowedStaysAtTheTopWhenThePreviewChangesHeight() throws Exception {
        String doc = document();
        int target = doc.substring(0, doc.indexOf("## Marker 30\n")).split("\n", -1).length - 1;
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            buffer.setContent(doc);
            buffer.setLanguageOverride("markdown");
            FxTestSupport.call(
                    fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, buffer, true);
            buffer.getArea().moveTo(0);
            buffer.setMarkdownViewMode(MarkdownViewMode.PREVIEW);
            return buffer;
        });
        Stage stage = FxTestSupport.field(fx.controller, "stage");
        try {
            PulseChecks.until(
                    () -> FxTestSupport.callOnFx(() -> b.scrollPreviewToAnchor("contents")),
                    "the preview never rendered",
                    Duration.ofSeconds(20));
            Consumer<String> click = FxTestSupport.field(b, "openUrlHandler");
            FxTestSupport.runOnFx(() -> click.accept("#marker-30"));
            PulseChecks.until(() -> Math.abs(topLine(b) - target) <= 1.0, "at the heading", Duration.ofSeconds(5));

            // Shorter, while the jump's line is held.
            double tall = viewportHeight(b);
            FxTestSupport.runOnFx(() -> stage.setHeight(450));
            PulseChecks.until(() -> viewportHeight(b) < tall - 100, "the preview got shorter", Duration.ofSeconds(5));
            FxTestSupport.drainFx();
            assertEquals(target, topLine(b), 1.0, "the heading stays at the top of a shorter preview");

            // Taller again, after the reader let the held line go (a click in the preview does).
            FxTestSupport.runOnFx(() -> {
                Object preview = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "markdownPreview");
                FxTestSupport.call(preview, "releaseAnchor", new Class<?>[] {});
            });
            double shorter = viewportHeight(b);
            FxTestSupport.runOnFx(() -> stage.setHeight(700));
            PulseChecks.until(() -> viewportHeight(b) > shorter + 100, "the preview got taller", Duration.ofSeconds(5));
            FxTestSupport.drainFx();
            assertEquals(target, topLine(b), 1.0, "and of a taller one");
        } finally {
            FxTestSupport.runOnFx(() -> {
                stage.setHeight(700);
                b.markClean();
            });
        }
    }

    private static double viewportHeight(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Object preview = FxTestSupport.field(FxTestSupport.field(b, "previewPanes"), "markdownPreview");
            ScrollPane pane = FxTestSupport.field(preview, "pane");
            return pane.getViewportBounds().getHeight();
        });
    }
}
