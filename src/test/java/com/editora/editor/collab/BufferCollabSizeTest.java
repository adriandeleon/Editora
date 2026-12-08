package com.editora.editor.collab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * COLLAB-10: a document is refused for sharing by the bytes its snapshot takes, not only by its characters: 6 million
 * CJK characters are not a large file, but 18 MB of UTF-8.
 */
class BufferCollabSizeTest {

    @Test
    void aDocumentIsTooLargeToShareByItsBytes() {
        String cjk = "中".repeat(6_000_000);
        assertTrue(BufferCollab.tooLargeToSend(cjk.length(), () -> cjk));
        String ascii = "a".repeat(6_000_000);
        assertFalse(BufferCollab.tooLargeToSend(ascii.length(), () -> ascii));
        assertFalse(
                BufferCollab.tooLargeToSend(1_000, () -> {
                    throw new AssertionError("a small document is not measured");
                }),
                "a small document");
    }
}
