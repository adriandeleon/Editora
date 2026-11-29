package com.editora.ui;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The temporary document a diff's revision is lent to its language server as: its name, and what is too large. */
class RevisionDocumentTest {

    @Test
    void aSiblingInTheSameLanguageThatIsNeverTheFileItself() {
        Path file = Path.of("/work/src/demo/App.java");
        Path doc = RevisionDocument.documentFor(file);
        assertEquals(Path.of("/work/src/demo/App__editora_revision.java"), doc);
        assertTrue(RevisionDocument.is(doc));
        assertFalse(RevisionDocument.is(file));
        assertEquals(
                Path.of("/p/pkg/mod__editora_revision.py"), RevisionDocument.documentFor(Path.of("/p/pkg/mod.py")));
        assertEquals(
                Path.of("/p/web/view.test__editora_revision.tsx"),
                RevisionDocument.documentFor(Path.of("/p/web/view.test.tsx")));
    }

    @Test
    void noDocumentWithoutAServerOrWhereTheNameDecidesTheLanguage() {
        assertNull(RevisionDocument.documentFor(Path.of("/p/notes.txt")), "plain text has no server");
        assertNull(RevisionDocument.documentFor(Path.of("/p/Dockerfile")), "a renamed Dockerfile is not one");
        assertNull(RevisionDocument.documentFor(Path.of("/p/App.java.gpg")), "an encrypted file is never lent");
        assertFalse(RevisionDocument.is(null));
    }

    @Test
    void theEditorsSizeLimitsDecideWhatFits() {
        assertTrue(RevisionDocument.fits("class A {}\n", "java", 50_000));
        String lines = "x\n".repeat(60_000);
        assertFalse(RevisionDocument.fits(lines, "java", 50_000), "past Java's large-source limit");
        assertFalse(RevisionDocument.fits(lines, "go", 50_000), "the large-source tier has no server for Go");
        assertTrue(RevisionDocument.fits(lines, "go", 0), "no large-source tier");
        assertFalse(RevisionDocument.fits("x\n".repeat(200_000), "go", 0), "a large file has no server at all");
    }
    /**
     * Review 2026-11-29: two diffs of one file against different revisions lent one document, so a question about the
     * second was answered from the first's text.
     */
    @Test
    void eachRevisionTextIsItsOwnDocument() {
        Path file = Path.of("/work/src/demo/App.java");
        Path a = RevisionDocument.documentFor(file, "class App { int a; }");
        Path b = RevisionDocument.documentFor(file, "class App { int b; }");
        assertTrue(RevisionDocument.is(a) && RevisionDocument.is(b));
        assertFalse(a.equals(b), a + " vs " + b);
        assertEquals(a, RevisionDocument.documentFor(file, "class App { int a; }"), "the same text, the same document");
        assertTrue(a.getFileName().toString().matches("App__editora_revision_[0-9a-f]{8}\\.java"), a.toString());
        assertNull(RevisionDocument.documentFor(Path.of("/p/notes.txt"), "x"));
    }

    /** Review 2026-11-29: the diff's file side, compared with the buffer that was edited since, on the caret's line. */
    @Test
    void aDiffIsStaleOnALineTheBufferNoLongerHas() {
        assertTrue(DiffCodeIntel.sameLine("a\nb\nc\n", "a\nb\nc\n", 1));
        assertFalse(DiffCodeIntel.sameLine("a\nb\nc\n", "x\na\nb\nc\n", 1), "a line inserted above it");
        assertTrue(DiffCodeIntel.sameLine("a\r\nb\n", "a\nb\n", 0), "line endings are not text");
        assertFalse(DiffCodeIntel.sameLine("a\nb", "a", 1), "the buffer lost the line");
        assertTrue(DiffCodeIntel.sameLine("a", "a", 5), "neither has it");
    }

    /**
     * Review 2026-11-29: compared ignoring whitespace, an unchanged row shows each side's own spelling (the unified view
     * the revision's), so the caret's column was used on a differently indented line of the file.
     */
    @Test
    void aColumnOfALineSpelledWithOtherWhitespaceIsTheSameCharacterInTheFile() {
        assertEquals(4, DiffViewerPane.mapColumn("        g();", "    g();", 8), "on g");
        assertEquals(6, DiffViewerPane.mapColumn("        g();", "    g();", 10), "on )");
        assertEquals(2, DiffViewerPane.mapColumn("a + b", "a+b", 4), "on b");
        assertEquals(7, DiffViewerPane.mapColumn("same", "same", 7), "the same text: the column as it is");
        assertEquals(2, DiffViewerPane.mapColumn("ab", "abc", 9), "past the end: after the same characters");
    }
}
