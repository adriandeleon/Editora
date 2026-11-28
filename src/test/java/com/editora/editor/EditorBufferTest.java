package com.editora.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.editora.editor.git.BlameInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EditorBufferTest {

    @Test
    void detectsLineEndings() {
        assertEquals("LF", EditorBuffer.detectLineEnding("a\nb\nc"));
        assertEquals("CRLF", EditorBuffer.detectLineEnding("a\r\nb"));
        assertEquals("LF", EditorBuffer.detectLineEnding(""));
        assertEquals("LF", EditorBuffer.detectLineEnding(null));
        // A mix counts as CRLF (any Windows ending present).
        assertEquals("CRLF", EditorBuffer.detectLineEnding("a\nb\r\nc"));
    }

    @Test
    void theBlameColumnMeasuresEachDistinctLabelOnce() {
        var ann = new BlameInfo("Ann", "2026-01-02", "", "", "a1");
        var bob = new BlameInfo("Bob", "2026-02-03", "", "", "b2");
        List<BlameInfo> lines = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            lines.add(i % 3 == 0 ? bob : ann);
        }
        lines.add(null);
        assertEquals(Set.of("Ann  2026-01-02", "Bob  2026-02-03"), EditorBuffer.distinctBlameLabels(lines));
    }
}
