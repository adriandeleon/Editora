package com.editora.ui;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mark as reviewed's fingerprints and keys (docs/ade-side-panes.md, "Mark as reviewed"). */
class AdeReviewedTest {

    @Test
    void aFingerprintIsTheTextsWhateverItsLineEnds() {
        String lf = AdeReviewed.fingerprint("one\ntwo\n");
        assertEquals(16, lf.length());
        assertEquals(lf, AdeReviewed.fingerprint("one\r\ntwo\r\n"), "a buffer and the disk agree");
        assertNotEquals(lf, AdeReviewed.fingerprint("one\ntwo!\n"), "any change of the text shows");
        assertEquals(AdeReviewed.GONE, AdeReviewed.fingerprint(null), "a deleted file");
    }

    @Test
    void aFileIsNamedRelativeToTheChatsFolderWhenInsideIt() {
        Path folder = Path.of("/work/project-agent-x").toAbsolutePath();
        assertEquals("src/A.java", AdeReviewed.key(folder, folder.resolve("src/A.java")));
        Path outside = Path.of("/elsewhere/B.java").toAbsolutePath();
        assertEquals(outside.toString(), AdeReviewed.key(folder, outside));
        assertEquals(outside.toString(), AdeReviewed.key(null, outside));
    }

    @Test
    void aMarkHoldsWhileTheTextIsTheOneMarkedAndIsStaleAfterAChange() {
        Map<String, String> marks = Map.of("a.txt", "f1");
        assertTrue(AdeReviewed.reviewed(marks, "a.txt", "f1"));
        assertFalse(AdeReviewed.stale(marks, "a.txt", "f1"));
        assertFalse(AdeReviewed.reviewed(marks, "a.txt", "f2"), "changed again: to review again");
        assertTrue(AdeReviewed.stale(marks, "a.txt", "f2"), "and its mark is to be dropped");
        assertFalse(AdeReviewed.stale(marks, "b.txt", "f2"), "a file never marked is not stale");
    }
}
