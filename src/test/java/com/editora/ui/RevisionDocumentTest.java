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
}
