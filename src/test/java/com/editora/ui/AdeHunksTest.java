package com.editora.ui;

import java.util.List;

import com.editora.git.GitChanges;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The Diff pane's hunks, and what Keep and Undo of one hunk make of a file (docs/ade-side-panes.md). */
class AdeHunksTest {

    private static final String BEFORE = "one\ntwo\nthree\nfour\nfive\nsix\nseven\neight\n";
    private static final String NOW = "one\nTWO\nthree\nfour\nfive\nsix\nseven\neight\nnine\n";

    @Test
    void twoChangesApartAreTwoHunks() {
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(BEFORE, NOW);
        assertEquals(2, hunks.size());
        AdeHunks.Hunk first = hunks.get(0);
        assertEquals(List.of("two\n"), first.oldLines());
        assertEquals(List.of("TWO\n"), first.newLines());
        assertEquals(2, first.firstLine());
        assertEquals(1, first.added());
        assertEquals(1, first.removed());
        AdeHunks.Hunk second = hunks.get(1);
        assertEquals(List.of(), second.oldLines());
        assertEquals(List.of("nine\n"), second.newLines());
        assertEquals(9, second.firstLine());
    }

    @Test
    void undoOfOneHunkLeavesTheOtherAlone() {
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(BEFORE, NOW);
        assertEquals("one\ntwo\nthree\nfour\nfive\nsix\nseven\neight\nnine\n", AdeHunks.revert(NOW, hunks.get(0)));
        assertEquals(BEFORE.replace("two", "TWO"), AdeHunks.revert(NOW, hunks.get(1)));
    }

    @Test
    void keepOfOneHunkTakesItIntoTheBaseline() {
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(BEFORE, NOW);
        String kept = AdeHunks.apply(BEFORE, hunks.get(0));
        assertEquals(BEFORE.replace("two", "TWO"), kept);
        // What is left to review is the other hunk only.
        List<AdeHunks.Hunk> left = AdeHunks.hunks(kept, NOW);
        assertEquals(1, left.size());
        assertEquals(List.of("nine\n"), left.get(0).newLines());
    }

    @Test
    void aNewFileIsOneHunkFromNothing() {
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(null, "a\nb");
        assertEquals(1, hunks.size());
        assertEquals(List.of("a\n", "b"), hunks.get(0).newLines());
        assertEquals("", AdeHunks.revert("a\nb", hunks.get(0)));
        assertEquals("a\nb", AdeHunks.apply(null, hunks.get(0)));
    }

    @Test
    void aFileChangedSinceTheHunkIsNotTouched() {
        AdeHunks.Hunk hunk = AdeHunks.hunks(BEFORE, NOW).get(0);
        assertNull(AdeHunks.revert(NOW.replace("TWO", "Two"), hunk));
        assertNull(AdeHunks.revert("one\n", hunk));
        assertNull(AdeHunks.apply("other\n", hunk));
    }

    @Test
    void lineEndsAreComparedAsLf() {
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(BEFORE.replace("\n", "\r\n"), NOW);
        assertEquals(2, hunks.size());
        assertEquals(List.of("x\n", "y\n"), AdeHunks.lines("x\r\ny\r\n"));
    }

    @Test
    void gitsHunksKeepTheirContextAndNumbers() {
        GitChanges.FileDiff file = GitChanges.parse("""
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1,3 +1,3 @@
                 one
                -two
                +TWO
                 three
                @@ -8,0 +9 @@
                +nine
                """).get(0);
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(file);
        assertEquals(2, hunks.size());
        AdeHunks.Hunk h = hunks.get(0);
        assertEquals(0, h.oldStart());
        assertEquals(List.of("one\n", "two\n", "three\n"), h.oldLines());
        assertEquals(List.of("one\n", "TWO\n", "three\n"), h.newLines());
        assertEquals(2, h.firstLine(), "the first changed line, past the context");
        assertEquals(1, h.added());
        assertEquals(1, h.removed());
        assertEquals("one\ntwo\nthree\nfour\n", AdeHunks.revert("one\nTWO\nthree\nfour\n", h));
        AdeHunks.Hunk insert = hunks.get(1);
        assertEquals(8, insert.oldStart());
        assertEquals(BEFORE + "nine\n", AdeHunks.apply(BEFORE, insert));
        assertEquals(BEFORE, AdeHunks.revert(BEFORE + "nine\n", insert));
    }

    @Test
    void aHunkWithNoLineEndNoteIsLeftOut() {
        GitChanges.FileDiff file = GitChanges.parse("""
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1 +1 @@
                -a
                +b
                \\ No newline at end of file
                """).get(0);
        assertEquals(List.of(), AdeHunks.hunks(file));
    }
}
