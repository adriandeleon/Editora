package com.editora.editor;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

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
}
