package com.editora.editor;

import java.nio.file.Path;
import java.util.List;

import com.editora.text.LspTextEdit;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which of a line's inlay hints the pointer is over: the one whose label the drawn node shows. */
class InlayHintLookupTest {

    @Test
    void theHintIsFoundByItsDrawnLabelPaddingAndAll() {
        EditorBuffer.InlayHint count = new EditorBuffer.InlayHint(2, 10, "count: ", "the count", null, 0, 0);
        EditorBuffer.InlayHint type =
                new EditorBuffer.InlayHint(2, 20, ": Item", "struct Item", Path.of("/w/item.rs"), 3, 11);
        List<EditorBuffer.InlayHint> line = List.of(count, type);
        assertEquals(type, BufferInlays.hintLabelled(line, ": Item"));
        assertEquals(count, BufferInlays.hintLabelled(line, "count:"), "the drawn label without its padding");
        assertNull(BufferInlays.hintLabelled(line, ": Other"));
    }

    @Test
    void theTooltipSaysWhatAClickAndADoubleClickDo() {
        String goTo = tr("inlay.hint.goTo");
        String accept = tr("inlay.hint.accept");
        assertNull(BufferInlays.hintTipText(new EditorBuffer.InlayHint(0, 4, ": i32")), "nothing to say");
        assertEquals(
                "struct Item\n" + goTo,
                BufferInlays.hintTipText(
                        new EditorBuffer.InlayHint(0, 4, ": Item", "struct Item", Path.of("/w/a.rs"), 1, 2)));
        List<LspTextEdit> edits = List.of(new LspTextEdit(0, 4, 0, 4, ": i32"));
        assertEquals(
                accept,
                BufferInlays.hintTipText(new EditorBuffer.InlayHint(0, 4, ": i32", null, null, 0, 0, edits)),
                "the double-click alone");
        assertEquals(
                "i32\n" + goTo + "\n" + accept,
                BufferInlays.hintTipText(
                        new EditorBuffer.InlayHint(0, 4, ": i32", "i32", Path.of("/w/a.rs"), 1, 2, edits)));
    }
}
