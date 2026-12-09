package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewThreads;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Send all review comments from the ADE's Diff pane: which threads go, and the one prompt they make. */
class AdeReviewCommentsTest {

    private static final String A = "one\ntwo\nthree\nfour\nfive\n";
    private static final Path ROOT = Path.of("/repo").toAbsolutePath();

    private long clock = 100;
    private final ReviewThreads threads = new ReviewThreads(() -> clock++);

    private List<ReviewThread> comment(List<ReviewThread> all, String path, int line, String body) {
        return threads.start(
                all,
                ReviewThreads.Start.onFile(path, ReviewAnchors.capture(A, line, line)),
                ReviewAuthor.user(),
                body,
                null);
    }

    @Test
    void openCommentsOnTheFoldersFilesWaitUntilSentAsTheyAre() {
        List<ReviewThread> all = comment(List.of(), "src/B.java", 3, "rename");
        all = comment(all, "src/A.java", 4, "later line");
        all = comment(all, "src/A.java", 1, "first line");
        all = comment(all, "docs/x.md", 0, "outside the folder");
        all = comment(all, "../escape.txt", 0, "not in the repository");
        ReviewThread resolved = all.get(0);
        List<ReviewThread> withResolved = new java.util.ArrayList<>(all);
        withResolved.add(new ReviewThread(
                "done",
                "src/A.java",
                ReviewThread.Side.NEW,
                null,
                resolved.anchor(),
                ReviewThread.State.RESOLVED,
                "fixed",
                null,
                null,
                resolved.comments(),
                1,
                1));

        Map<String, Long> sent = new HashMap<>();
        List<ReviewThread> waiting = AdeReviewComments.waitingIn(ROOT, ROOT.resolve("src"), withResolved, sent);
        assertEquals(
                List.of("first line", "later line", "rename"),
                waiting.stream().map(t -> t.comments().get(0).body()).toList(),
                "by file, then by line; not resolved, outside the folder or the repository");
        assertEquals(4, AdeReviewComments.waitingIn(ROOT, null, all, sent).size(), "the whole repository");

        sent.put(waiting.get(0).id(), waiting.get(0).updatedAt());
        assertEquals(
                2,
                AdeReviewComments.waitingIn(ROOT, ROOT.resolve("src"), all, sent)
                        .size(),
                "a sent one waits no more");
        sent.put(waiting.get(1).id(), waiting.get(1).updatedAt() - 1);
        assertEquals(
                2,
                AdeReviewComments.waitingIn(ROOT, ROOT.resolve("src"), all, sent)
                        .size(),
                "one that changed since it was sent waits again");
    }

    @Test
    void severalCommentsAreOnePromptGroupedByFileAndOrderedByLine() {
        List<ReviewThread> all = comment(List.of(), "src/B.java", 2, "B's comment");
        all = comment(all, "src/A.java", 3, "A at four");
        all = comment(all, "src/A.java", 0, "A at one");
        List<AdeReviewComments.Item> items = all.stream()
                .map(t -> AdeReviewComments.item(ROOT.resolve(t.path()), t.path(), t, A))
                .toList();

        String prompt = AdeReviewComments.prompt(items);

        assertTrue(prompt.startsWith("Address these 3 code review comments on 2 files"), prompt);
        int a = prompt.indexOf("\n# src/A.java\n");
        int a1 = prompt.indexOf("## Line 1 (comment 1 of 3)");
        int a4 = prompt.indexOf("## Line 4 (comment 2 of 3)");
        int b = prompt.indexOf("\n# src/B.java\n");
        int b3 = prompt.indexOf("## Line 3 (comment 3 of 3)");
        assertTrue(a >= 0 && a < a1 && a1 < a4 && a4 < b && b < b3, prompt);
        assertTrue(prompt.indexOf("A at one") > a1 && prompt.indexOf("A at one") < a4, "each under its line");
        assertTrue(prompt.contains("B's comment"));
        assertEquals(items.get(0).prompt(), AdeReviewComments.prompt(List.of(items.get(0))), "one alone as it is");
    }
}
