package com.editora.editor.markdown;

import java.util.List;

import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorBuffer.MarkdownViewMode;
import com.editora.editor.EditorFx;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Folding the live Markdown preview's sections: the chevrons beside the headings, Fold All and the other fold
 * commands while the preview is where the user is, a fold kept across a re-render, and a link or a Find match in
 * a folded section opening it.
 */
@Tag("fx")
class PreviewFoldFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    private static final String DOC = """
            # Title

            Intro paragraph.

            ## Alpha

            Alpha body one.

            ### Alpha inner

            Alpha inner body.

            ## Beta

            Beta body.
            """;

    private static EditorBuffer markdown(String text) {
        EditorBuffer buffer = new EditorBuffer();
        buffer.setLanguageOverride("markdown");
        buffer.getArea().replaceText(text);
        return buffer;
    }

    private static ScrollPane pane(EditorBuffer buffer) {
        return EditorFx.call(EditorFx.field(buffer, "previewPanes"), "previewPane");
    }

    private static MarkdownPreview preview(EditorBuffer buffer) {
        return EditorFx.field(EditorFx.field(buffer, "previewPanes"), "markdownPreview");
    }

    private static VBox column(EditorBuffer buffer) {
        return EditorFx.field(preview(buffer), "column");
    }

    private static void open(EditorBuffer buffer, MarkdownViewMode mode) throws Exception {
        EditorFx.awaitChange(() -> pane(buffer).contentProperty(), () -> buffer.setMarkdownViewMode(mode));
        layout(buffer);
    }

    private static void rerender(EditorBuffer buffer, Runnable edit) throws Exception {
        EditorFx.awaitChange(() -> preview(buffer).showsProperty(), () -> {
            edit.run();
            buffer.refreshPreview();
        });
        layout(buffer);
    }

    private static void layout(EditorBuffer buffer) throws Exception {
        EditorFx.onFx(() -> {
            buffer.getNode().applyCss();
            buffer.getNode().layout();
        });
        EditorFx.drain();
    }

    /** The index of the block that is the heading with anchor {@code slug}. */
    private static int heading(MarkdownPreview p, String slug) {
        List<MarkdownPreview.Entry> entries = EditorFx.field(p, "entries");
        for (MarkdownPreview.Entry e : entries) {
            if (slug.equals(e.slug)) {
                return e.index;
            }
        }
        throw new AssertionError("no heading " + slug);
    }

    private static String shown(EditorBuffer buffer) {
        return EditorFx.textOf(column(buffer));
    }

    private static void click(Node target) {
        Bounds b = target.localToScene(target.getBoundsInLocal());
        double x = (b.getMinX() + b.getMaxX()) / 2;
        double y = (b.getMinY() + b.getMaxY()) / 2;
        Event.fireEvent(
                target,
                new MouseEvent(
                        MouseEvent.MOUSE_CLICKED,
                        x,
                        y,
                        x,
                        y,
                        MouseButton.PRIMARY,
                        1,
                        false,
                        false,
                        false,
                        false,
                        true,
                        false,
                        false,
                        true,
                        false,
                        true,
                        new PickResult(target, x, y)));
    }

    @Test
    void aHeadingsChevronFoldsItsSectionAndARerenderKeepsItFolded() throws Exception {
        EditorBuffer[] ref = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            ref[0] = markdown(DOC);
            stage[0] = EditorFx.show(ref[0], 700, 500);
        });
        EditorBuffer buffer = ref[0];
        open(buffer, MarkdownViewMode.PREVIEW);
        double[] height = new double[1];
        EditorFx.onFx(() -> {
            MarkdownPreview p = preview(buffer);
            height[0] = column(buffer).prefHeight(-1);
            // Title, Alpha and Alpha inner have something under them; Beta (the last block's heading) has too.
            assertEquals(4, p.toggles().size(), "a chevron per foldable heading on screen");
            Label alpha = p.toggles().stream()
                    .filter(t -> t.getProperties().get("editora.md.foldEntry") instanceof MarkdownPreview.Entry e
                            && "alpha".equals(e.slug))
                    .findFirst()
                    .orElseThrow();
            click(alpha);
        });
        layout(buffer);
        EditorFx.onFx(() -> {
            MarkdownPreview p = preview(buffer);
            String text = shown(buffer);
            assertTrue(text.contains("Alpha"), "the heading stays");
            assertFalse(text.contains("Alpha body one."), "its section is folded: " + text);
            assertFalse(text.contains("Alpha inner body."), "deeper headings go with it");
            assertTrue(text.contains("Beta body."), "the next heading of its level ends it");
            assertTrue(p.isFolded(heading(p, "alpha")));
            assertTrue(p.isHidden(heading(p, "alpha-inner")));
            assertTrue(column(buffer).prefHeight(-1) < height[0], "a folded section takes no space");
            assertEquals(3, p.toggles().size(), "Alpha inner's chevron went with its block: Title, Alpha, Beta");
        });

        // Typing elsewhere re-renders: the fold is the heading's, so it stays.
        rerender(buffer, () -> {
            int at = buffer.getArea().getText().indexOf("Beta body.");
            buffer.getArea().insertText(at, "Edited ");
        });
        EditorFx.onFx(() -> {
            String text = shown(buffer);
            assertTrue(text.contains("Edited Beta body."));
            assertFalse(text.contains("Alpha body one."), "still folded after the re-render");
        });

        // A link to a heading inside the folded section opens it.
        EditorFx.onFx(() -> assertTrue(preview(buffer).scrollToAnchor("alpha-inner")));
        layout(buffer);
        EditorFx.onFx(() -> {
            MarkdownPreview p = preview(buffer);
            assertFalse(p.isFolded(heading(p, "alpha")));
            assertTrue(shown(buffer).contains("Alpha inner body."));
            stage[0].close();
            buffer.dispose();
        });
    }

    @Test
    void theFoldCommandsFoldThePreviewWhileOnlyItShows() throws Exception {
        EditorBuffer[] ref = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            ref[0] = markdown(DOC);
            stage[0] = EditorFx.show(ref[0], 700, 500);
        });
        EditorBuffer buffer = ref[0];
        open(buffer, MarkdownViewMode.PREVIEW);
        EditorFx.onFx(() -> assertTrue(buffer.previewFoldCommand(PreviewMenu.Fold.FOLD_ALL)));
        layout(buffer);
        EditorFx.onFx(() -> {
            String text = shown(buffer);
            assertTrue(text.contains("Title"));
            assertFalse(text.contains("Intro paragraph."), "the title's section is the whole document");
            assertTrue(buffer.getFoldManager().collapsedStartLines().isEmpty(), "the hidden source did not fold");
            // Unfold at the top of the view: the title.
            assertTrue(buffer.previewFoldCommand(PreviewMenu.Fold.UNFOLD));
        });
        layout(buffer);
        EditorFx.onFx(() -> {
            String text = shown(buffer);
            assertTrue(text.contains("Intro paragraph."));
            assertFalse(text.contains("Alpha body one."), "Alpha is still folded");
            assertTrue(buffer.previewFoldCommand(PreviewMenu.Fold.UNFOLD_ALL));
        });
        layout(buffer);
        EditorFx.onFx(() -> {
            assertTrue(shown(buffer).contains("Alpha inner body."));
            assertTrue(buffer.previewFoldCommand(PreviewMenu.Fold.TOGGLE));
        });
        layout(buffer);
        EditorFx.onFx(() -> assertFalse(shown(buffer).contains("Intro paragraph."), "Toggle folded the title"));

        // In Split, with the keyboard in the editor, the fold commands are the editor's.
        EditorFx.onFx(() -> buffer.setMarkdownViewMode(MarkdownViewMode.SPLIT)); // the same pane content
        layout(buffer);
        EditorFx.onFx(() -> {
            buffer.getArea().requestFocus();
            assertFalse(buffer.previewFoldCommand(PreviewMenu.Fold.FOLD_ALL));
            stage[0].close();
            buffer.dispose();
        });
    }

    private static int lineOf(EditorBuffer buffer, String text) {
        String[] lines = buffer.getArea().getText().split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].equals(text)) {
                return i;
            }
        }
        throw new AssertionError("no line: " + text);
    }

    @Test
    void inSplitTheEditorsAndThePreviewsFoldsMirrorEachOther() throws Exception {
        EditorBuffer[] ref = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            ref[0] = markdown(DOC);
            stage[0] = EditorFx.show(ref[0], 900, 500);
        });
        EditorBuffer buffer = ref[0];
        // Folded in Preview mode: only the preview folds (the source is out of sight).
        open(buffer, MarkdownViewMode.PREVIEW);
        EditorFx.onFx(() -> {
            MarkdownPreview p = preview(buffer);
            assertTrue(p.setFolded(heading(p, "beta"), true));
            assertTrue(buffer.getFoldManager().collapsedStartLines().isEmpty());
        });
        // Entering Split keeps it, in both views.
        rerender(buffer, () -> buffer.setMarkdownViewMode(MarkdownViewMode.SPLIT));
        int alpha = lineOf(buffer, "## Alpha");
        int beta = lineOf(buffer, "## Beta");
        EditorFx.onFx(() -> {
            assertTrue(buffer.getFoldManager().isCollapsed(beta), "the editor folded what the preview had folded");
            assertTrue(preview(buffer).isFolded(heading(preview(buffer), "beta")));

            // Preview → editor.
            MarkdownPreview p = preview(buffer);
            assertTrue(p.setFolded(heading(p, "alpha"), true));
            assertTrue(buffer.getFoldManager().isCollapsed(alpha), "a fold in the preview folds the editor");
            assertTrue(p.setFolded(heading(p, "alpha"), false));
            assertFalse(buffer.getFoldManager().isCollapsed(alpha), "and an unfold unfolds it");

            // Editor → preview.
            buffer.getFoldManager().unfold(beta);
            assertFalse(p.isFolded(heading(p, "beta")), "an unfold in the editor unfolds the preview");
            buffer.getFoldManager()
                    .fold(new com.editora.fold.FoldRegions.Region(alpha, lineOf(buffer, "Alpha inner body.")));
            assertTrue(p.isFolded(heading(p, "alpha")), "a fold in the editor folds the preview");
        });
        layout(buffer);
        EditorFx.onFx(() -> {
            assertFalse(shown(buffer).contains("Alpha body one."));
            stage[0].close();
            buffer.dispose();
        });
    }
}
