package com.editora.editor.markdown;

import java.nio.file.Path;

import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;

import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorBuffer.MarkdownViewMode;
import com.editora.editor.EditorFx;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Jupyter notebook in the 3-mode preview: its cells and outputs instead of its JSON tree, with no scroll sync to the
 * JSON's lines; a notebook that cannot be read says why; turned off, it is a JSON file again.
 */
@Tag("fx")
class NotebookPreviewFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    private static EditorBuffer notebook(String json) {
        EditorBuffer buffer = new EditorBuffer();
        buffer.setPath(Path.of("analysis", "sales.ipynb").toAbsolutePath());
        buffer.setLanguageOverride("json");
        buffer.getArea().replaceText(json);
        buffer.setStructuredPreviewEnabled(true);
        buffer.setNotebookPreviewEnabled(true);
        return buffer;
    }

    private static ScrollPane pane(EditorBuffer buffer) {
        return EditorFx.call(EditorFx.field(buffer, "previewPanes"), "previewPane");
    }

    /**
     * {@code text} with its runs joined: a highlighted code block is one text node per token ({@code df}, {@code .},
     * {@code head}, {@code ()}), each its own line in {@link EditorFx#textOf}, once its colours land.
     */
    private static String runs(String text) {
        return text.replace("\n", "");
    }

    private static String shown(EditorBuffer buffer) {
        buffer.getNode().applyCss();
        buffer.getNode().layout();
        return EditorFx.textOf(pane(buffer).getContent());
    }

    @Test
    void theCellsAndOutputsShowInsteadOfTheJsonTree() throws Exception {
        EditorBuffer[] ref = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            EditorBuffer buffer = notebook(com.editora.structured.NotebookTest.NOTEBOOK);
            assertTrue(buffer.isNotebook());
            assertTrue(buffer.hasNotebookPreview());
            assertFalse(buffer.hasStructuredPreview(), "the notebook preview takes the JSON tree's place");
            assertTrue(buffer.hasPreview());
            assertTrue(buffer.hasExportablePreview());
            stage[0] = EditorFx.show(buffer, 800, 600);
            ref[0] = buffer;
        });
        EditorBuffer buffer = ref[0];
        EditorFx.awaitChange(
                () -> pane(buffer).contentProperty(), () -> buffer.setMarkdownViewMode(MarkdownViewMode.PREVIEW));
        // The preview builds its blocks over the next pulses, and a highlighted code block fills its text in once
        // its tokens are back from the highlighting pool: wait for both.
        Await.until(
                EditorFx.checkOnFx(() -> {
                    String t = shown(buffer);
                    return t.contains("loaded 12 rows") && runs(t).contains("df.head()");
                }),
                "the code cell and its output shown");
        EditorFx.onFx(() -> {
            String text = shown(buffer);
            assertTrue(text.contains("Sales"), "the Markdown cell's heading: " + text);
            assertTrue(text.contains("In [3]:"), text);
            assertTrue(runs(text).contains("df.head()"), "the code cell: " + text);
            assertTrue(text.contains("loaded 12 rows"), "its printed output: " + text);
            assertFalse(text.contains("cell_type"), "not the JSON: " + text);

            Object sync = EditorFx.field(buffer, "scrollSync");
            assertEquals(
                    MarkdownPreview.KEEP_VIEW,
                    (double) EditorFx.call(sync, "anchorLine"),
                    "the preview's lines are not the JSON's: nothing is synced to them");

            // Turned off, the notebook is JSON again, previewed as its tree.
            buffer.setNotebookPreviewEnabled(false);
            assertTrue(buffer.hasStructuredPreview());
            buffer.dispose();
            stage[0].close();
        });
    }

    @Test
    void aNotebookThatCannotBeReadSaysWhy() throws Exception {
        EditorBuffer[] ref = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            EditorBuffer buffer = notebook("{\"nbformat\": 3, \"worksheets\": []}");
            stage[0] = EditorFx.show(buffer, 800, 600);
            ref[0] = buffer;
        });
        EditorBuffer buffer = ref[0];
        EditorFx.awaitChange(
                () -> pane(buffer).contentProperty(), () -> buffer.setMarkdownViewMode(MarkdownViewMode.PREVIEW));
        Await.until(EditorFx.checkOnFx(() -> shown(buffer).contains("nbformat 3")), "the reason shown");
        EditorFx.onFx(() -> {
            String text = shown(buffer);
            assertTrue(text.contains(tr("preview.notebook.unreadable")), text);
            assertTrue(text.contains("nbformat 3"), text);
            buffer.dispose();
            stage[0].close();
        });
    }
}
