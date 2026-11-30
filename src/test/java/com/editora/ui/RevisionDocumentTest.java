package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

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
    /** Review 2026-11-29 (29): the mark went before the last dot, so a suffix that means something lost its meaning. */
    @Test
    void theMarkKeepsTheSuffixesTheirServersReadFromTheName() {
        assertEquals("foo__editora_revision_test.go", RevisionDocument.renamed("foo_test.go"), "still a Go test file");
        assertEquals("x__editora_revision_windows_amd64.go", RevisionDocument.renamed("x_windows_amd64.go"));
        assertEquals("x__editora_revision_linux_test.go", RevisionDocument.renamed("x_linux_test.go"));
        assertEquals("my_handler__editora_revision.go", RevisionDocument.renamed("my_handler.go"), "no build suffix");
        assertEquals(
                "index__editora_revision.d.ts", RevisionDocument.renamed("index.d.ts"), "still a declaration file");
        assertEquals("App__editora_revision.java", RevisionDocument.renamed("App.java"));
        Path go = RevisionDocument.documentFor(Path.of("/p/pkg/foo_test.go"), "package foo");
        if (go != null) { // a Go server is known to this build
            assertTrue(
                    go.getFileName().toString().matches("foo__editora_revision_[0-9a-f]{8}_test\\.go"), go.toString());
        }
    }

    /** Review 2026-11-29 (28): a server that spelled the revision's URI back otherwise opened the phantom file. */
    @Test
    void aRespelledRevisionIsTheSameDocumentAndAnotherRevisionIsNot() {
        Path doc = Path.of("/var/p/App__editora_revision_1a2b3c4d.java");
        assertTrue(DiffCodeIntel.sameDocument(Path.of("/private/var/p/App__editora_revision_1a2b3c4d.java"), doc));
        assertTrue(DiffCodeIntel.sameDocument(doc, doc));
        assertFalse(DiffCodeIntel.sameDocument(Path.of("/var/p/App__editora_revision_ffffffff.java"), doc));
        assertFalse(DiffCodeIntel.sameDocument(Path.of("/var/p/App.java"), doc), "the file itself is no revision");
        assertTrue(com.editora.lsp.LspManager.isRevisionDocument(doc), "(33) its diagnostics are no build's errors");
        assertFalse(com.editora.lsp.LspManager.isRevisionDocument(Path.of("/var/p/App.java")));
    }

    /**
     * Review 2026-11-29 (21): a selection across two hunks of a pull request's patch was sent as one comment, which
     * GitHub refuses with the whole review. It stays in the hunk of its last line; a fold row stands for its lines.
     */
    @Test
    void aCommentRangeStaysInTheHunkOfItsLastLine() {
        int[] nos = {9, 10, -1, 80, 81};
        boolean[] none = new boolean[nos.length];
        assertEquals(List.of(79, 80), lines(DiffViewerPane.hunkLines(nos, none, 0, 4)), "10 to 80 is a jump");
        assertEquals(List.of(8, 9), lines(DiffViewerPane.hunkLines(nos, none, 0, 2)), "a filler is no break");
        int[] folded = {1, 2, 3, 20, 21};
        boolean[] fold = {false, false, true, false, false}; // row 2 stands for lines 3..19
        assertEquals(List.of(0, 20), lines(DiffViewerPane.hunkLines(folded, fold, 0, 4)), "one hunk across its fold");
        assertNull(DiffViewerPane.hunkLines(new int[] {-1, -1}, new boolean[2], 0, 1));
    }

    /**
     * Review 2026-11-29, against jdtls 1.63: the revision declares the file's own type again, and jdtls took the name
     * for the file's, so the revision's own members had no hover or definition. Its declaration is lent under a name
     * of the same length (no position moves), and the hover shows the name back.
     */
    @Test
    void aJavaRevisionIsLentUnderAStandInForItsOwnTypeOfTheSameLength() {
        Path file = Path.of("/p/src/demo/App.java");
        String text =
                "// class App, said before\npackage demo;\n\n/** The \"class App\". */\npublic final class App {\n"
                        + "    App() {}\n}\n";
        String lent = RevisionDocument.lentText(file, text);
        assertEquals(text.length(), lent.length());
        assertEquals(text.replace("final class App {", "final class Ap$ {"), lent, "only the declaration");
        assertEquals(
                "record Wid_(int a) {}",
                RevisionDocument.lentText(Path.of("/p/Wid$.java"), "record Wid$(int a) {}"),
                "a name ending in $");
        assertEquals("@interface Ma$ {}", RevisionDocument.lentText(Path.of("/p/Mak.java"), "@interface Mak {}"));
        assertEquals("class Other {}", RevisionDocument.lentText(file, "class Other {}"), "no declaration of it");
        assertEquals("class App {}", RevisionDocument.lentText(Path.of("/p/app.py"), "class App {}"), "Java only");
        assertEquals(
                "String s = \"\"\"\n class App\n\"\"\"; enum App {}".indexOf("App {}"),
                RevisionDocument.javaTypeDeclaration("String s = \"\"\"\n class App\n\"\"\"; enum App {}", "App"),
                "not in a text block");
        assertEquals(-1, RevisionDocument.javaTypeDeclaration("new App(); App.class", "App"));

        String hover = "```java\nint demo.Ap$.helper()\n```\n\nSource: *[rev](file:///p/src/demo/"
                + "App__editora_revision_1a2b3c4d.java#8)* see [docs](https://example.com/Ap$x)";
        assertEquals(
                "```java\nint demo.App.helper()\n```\n\nSource: *rev* see [docs](https://example.com/Ap$x)",
                RevisionDocument.shownHover(file, hover),
                "the name back; a link to the revision is no link");
    }

    /** Review 2026-11-29: Go to Definition from the revision's outline, when jdtls has no place for its own member. */
    @Test
    void theRevisionsOutlineSaysWhereANameIsDeclared() {
        String text =
                "class Ap$ {\n    /** Two. */\n    @Override\n    int helper(int a) {\n        return a;\n    }\n}\n";
        var helper = new com.editora.lsp.SymbolNode("helper(int) : int", "", "Method", 1, 5, List.of());
        var app = new com.editora.lsp.SymbolNode("Ap$", "", "Class", 0, 6, List.of(helper));
        assertEquals(
                List.of(3, 8), lines(RevisionDocument.declaredIn(List.of(app), "helper", text)), "past its Javadoc");
        assertNull(RevisionDocument.declaredIn(List.of(app), "help", text), "a whole name");
        assertEquals("helper", RevisionDocument.identifierAt(text, 3, 10));
        assertEquals("helper", RevisionDocument.identifierAt(text, 3, 14), "just after it");
        assertNull(RevisionDocument.identifierAt(text, 3, 3), "on blanks");
        assertNull(RevisionDocument.identifierAt(text, 40, 0), "past the end");
    }

    private static List<Integer> lines(int[] a) {
        return a == null ? null : List.of(a[0], a[1]);
    }
}
