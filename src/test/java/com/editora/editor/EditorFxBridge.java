package com.editora.editor;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.editor.markdown.MarkdownPreview;
import com.editora.editor.markdown.PreviewBlocks;

/** What tests in other packages may ask of this package's test helpers. */
public final class EditorFxBridge {

    private EditorFxBridge() {}

    /** Every text run of {@code buffer}'s rendered preview, joined without separators inside a block: of the
     *  whole document, the blocks not on screen built to be read (the column holds only the visible ones). */
    public static String previewText(EditorBuffer buffer) {
        MarkdownPreview preview = EditorFx.field(EditorFx.field(buffer, "previewPanes"), "markdownPreview");
        StringBuilder sb = new StringBuilder();
        for (Node block : PreviewBlocks.all(preview)) {
            collect(block, sb);
        }
        return sb.toString();
    }

    private static void collect(Node node, StringBuilder sb) {
        if (node instanceof Text t) {
            sb.append(t.getText());
        } else if (node instanceof Labeled l && l.getText() != null) {
            sb.append(l.getText());
        }
        if (node instanceof Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) {
                collect(c, sb);
            }
            if (node instanceof TextFlow) {
                sb.append('\n');
            }
        }
    }
}
