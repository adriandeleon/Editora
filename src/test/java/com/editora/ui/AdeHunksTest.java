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
        assertEquals(List.of("one\n", "two\n", "three\n", "four\n", "five\n"), first.oldLines());
        assertEquals(List.of("one\n", "TWO\n", "three\n", "four\n", "five\n"), first.newLines());
        assertEquals(2, first.firstLine());
        assertEquals(1, first.added());
        assertEquals(1, first.removed());
        AdeHunks.Hunk second = hunks.get(1);
        assertEquals(List.of("six\n", "seven\n", "eight\n"), second.oldLines());
        assertEquals(List.of("six\n", "seven\n", "eight\n", "nine\n"), second.newLines());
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
        assertEquals(1, left.get(0).added());
        assertEquals(9, left.get(0).firstLine());
    }

    /**
     * ADE UI/UX review 2026-12-11, W23: K and U on a file row keep or put back all its hunks. The first hunk here adds a
     * line, which moves the second: taken last first, in any order given, each lands where it was.
     */
    @Test
    void keepAndUndoOfAWholeFileTakeEveryHunkInAnyOrder() {
        String now = "one\nTWO\nextra\nthree\nfour\nfive\nsix\nseven\neight\nnine\n";
        List<AdeHunks.Hunk> hunks = AdeHunks.hunks(BEFORE, now);
        assertEquals(2, hunks.size());
        assertEquals(now, AdeHunks.applyAll(BEFORE, hunks));
        assertEquals(now, AdeHunks.applyAll(BEFORE, hunks.reversed()));
        assertEquals(BEFORE, AdeHunks.revertAll(now, hunks));
        assertEquals(BEFORE, AdeHunks.revertAll(now, hunks.reversed()));
        assertEquals(BEFORE, AdeHunks.applyAll(BEFORE, List.of()), "no hunk: the base as it is");
        assertNull(AdeHunks.revertAll("something else\n", hunks), "the file changed since: nothing put back");
        assertNull(AdeHunks.applyAll("something else\n", hunks), "the base changed since: nothing kept");
        assertEquals("a\nb", AdeHunks.applyAll(null, AdeHunks.hunks(null, "a\nb")), "a new file");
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
    void aDeletionIsNotUndoneAtAPlaceThatOnlyHasTheSameLines() {
        AdeHunks.Hunk deleted = AdeHunks.hunks("a\nb\nc\nd\n", "a\nd\n").get(0);
        assertEquals("a\nb\nc\nd\n", AdeHunks.revert("a\nd\n", deleted));
        // A line added above it since (in the IDE): the deleted lines must not go in at the old index, above "a".
        assertNull(AdeHunks.revert("x\na\nd\n", deleted));
        AdeHunks.Hunk brace = AdeHunks.hunks("}\n}\nend\n", "}\nend\n").get(0);
        assertNull(AdeHunks.revert("}\n}\nend\n", brace), "the same lone brace further up is another line");
    }

    @Test
    void aHunkThatWasTheWholeFileOnlyGoesBackOverTheWholeFile() {
        AdeHunks.Hunk emptied = AdeHunks.hunks("a\nb\n", "").get(0);
        assertEquals("a\nb\n", AdeHunks.revert("", emptied));
        assertNull(AdeHunks.revert("typed since\n", emptied), "the file has new text: not the hunk's to replace");
    }

    @Test
    void agentHunksShowTheirContextButCountOnlyTheChange() {
        AdeHunks.Hunk h = AdeHunks.hunks(BEFORE, NOW).get(0);
        assertEquals(List.of("one\n", "two\n", "three\n", "four\n", "five\n"), h.oldLines());
        assertEquals(0, h.oldStart());
        assertEquals(2, h.firstLine());
        assertEquals(1, h.added());
        assertEquals(1, h.removed());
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
