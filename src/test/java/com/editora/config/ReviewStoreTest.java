package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewThreads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code reviews.json}: written, read back by the next start, and shared by two processes on one folder. */
class ReviewStoreTest {

    @TempDir
    Path dir;

    private SharedConfig a;
    private SharedConfig b;

    @AfterEach
    void stop() {
        if (b != null) {
            b.shutdown();
        }
        if (a != null) {
            a.shutdown();
        }
    }

    private static SharedConfig open(Path dir) {
        SharedConfig s = new SharedConfig(dir, false);
        s.setFxThreadForTest(Runnable::run);
        s.claimInstance();
        new ConfigManager(s).load();
        return s;
    }

    private static List<ReviewThread> started(List<ReviewThread> threads, String path, String body) {
        TextAnchor anchor = ReviewAnchors.capture("one\ntwo\n", 1, 1);
        return ReviewThreads.now()
                .start(threads, ReviewThreads.Start.onFile(path, anchor), ReviewAuthor.user(), body, "TWO");
    }

    @Test
    void threadsSurviveARestartWithEverythingTheyHold() throws Exception {
        a = open(dir);
        a.setReviewThreads("/repo", started(List.of(), "src/A.java", "Rename this."));
        a.awaitWrites();
        String json = Files.readString(dir.resolve("reviews.json"));
        assertTrue(
                json.contains("\"schemaVersion\" : " + ReviewStore.SCHEMA_VERSION)
                        || json.contains("\"schemaVersion\":1"),
                json);
        a.shutdown();
        a = null;

        b = open(dir);
        List<ReviewThread> back = b.reviewThreads("/repo");
        assertEquals(1, back.size());
        ReviewThread t = back.get(0);
        assertEquals("src/A.java", t.path());
        assertEquals("Rename this.", t.root().body());
        assertEquals("TWO", t.root().suggestion());
        assertEquals("two", t.anchor().selectedText());
        assertEquals(List.of(), b.reviewThreads("/other"));
        b.setReviewThreads("/repo", List.of());
        assertTrue(b.allReviewThreads().isEmpty(), "an empty repository is dropped");
    }

    @Test
    void twoProcessesOnOneConfigFolderKeepEachOthersThreads() throws Exception {
        a = open(dir);
        b = open(dir);
        a.setReviewThreads("/repo-a", started(List.of(), "a.txt", "FROM-A"));
        a.awaitWrites();
        b.setReviewThreads("/repo-b", started(List.of(), "b.txt", "FROM-B"));
        b.awaitWrites();
        String json = Files.readString(dir.resolve("reviews.json"));
        assertTrue(json.contains("FROM-A") && json.contains("FROM-B"), json);
    }
    /**
     * Review 2026-11-29: {@code reviews.json}'s thread lists had no identity to merge by, so two processes adding to
     * one repository (or replying to one thread) kept only the later writer's list.
     */
    @Test
    void twoProcessesAddingToOneRepositoryOrThreadKeepBoth() throws Exception {
        a = open(dir);
        List<ReviewThread> first = started(List.of(), "a.txt", "FIRST");
        a.setReviewThreads("/repo", first);
        a.awaitWrites();
        b = open(dir); // started after: it read FIRST
        assertEquals(1, b.reviewThreads("/repo").size());
        a.setReviewThreads("/repo", started(a.reviewThreads("/repo"), "c.txt", "FROM-A"));
        a.awaitWrites();
        b.setReviewThreads("/repo", started(b.reviewThreads("/repo"), "b.txt", "FROM-B"));
        b.awaitWrites();
        String json = Files.readString(dir.resolve("reviews.json"));
        assertTrue(json.contains("FIRST") && json.contains("FROM-A") && json.contains("FROM-B"), json);

        String id = first.get(0).id();
        ReviewThreads clock = ReviewThreads.now();
        a.setReviewThreads("/repo", clock.reply(a.reviewThreads("/repo"), id, ReviewAuthor.user(), "REPLY-A", null));
        a.awaitWrites();
        b.setReviewThreads("/repo", clock.reply(b.reviewThreads("/repo"), id, ReviewAuthor.user(), "REPLY-B", null));
        b.awaitWrites();
        json = Files.readString(dir.resolve("reviews.json"));
        assertTrue(json.contains("REPLY-A") && json.contains("REPLY-B"), json);
    }
    /** Review 2026-11-29: each file of a review tab asked for its mark copied the repository's whole viewed map. */
    @Test
    void theViewedMarksAreReadWithoutCopyingThem() throws Exception {
        a = open(dir);
        a.setReviewViewed("/repo", "a.txt", "1:a/1:b");
        Map<String, String> once = a.reviewViewed("/repo");
        assertTrue(once.getClass().getName().contains("Unmodifiable"), "a read-only view: " + once.getClass());
        assertEquals("1:a/1:b", once.get("a.txt"));
        a.setReviewViewed("/repo", "b.txt", "2:c/2:d");
        assertEquals(1, once.size(), "a mark set later is a new map: a view in hand does not change under its reader");
        assertEquals(2, a.reviewViewed("/repo").size());
    }
    /** Review 2026-11-29 (38): viewed marks were never pruned; the oldest go past a limit per repository. */
    @Test
    void theOldestViewedMarksGoPastTheLimit() throws Exception {
        a = open(dir);
        for (int i = 0; i <= SharedConfig.MAX_VIEWED_PER_REPO; i++) {
            a.setReviewViewed("/repo", "f" + i, "d");
        }
        Map<String, String> kept = a.reviewViewed("/repo");
        assertEquals(SharedConfig.MAX_VIEWED_PER_REPO, kept.size());
        assertTrue(!kept.containsKey("f0") && kept.containsKey("f" + SharedConfig.MAX_VIEWED_PER_REPO));
        a.setReviewViewed("/repo", "f1", "d2"); // marked again: the newest now
        a.setReviewViewed("/repo", "new", "d");
        assertTrue(a.reviewViewed("/repo").containsKey("f1")
                && !a.reviewViewed("/repo").containsKey("f2"));
    }
}
