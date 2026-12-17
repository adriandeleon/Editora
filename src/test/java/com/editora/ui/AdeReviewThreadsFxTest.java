package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.config.ReviewThread;
import com.editora.config.SharedConfig;
import com.editora.perf.OffFx;
import com.editora.review.AiReview;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AdeReviewThreads}, the ADE window's review threads: the repository a folder is in, a line comment added on a
 * file's line, an AI review's findings stored as an agent's threads, and a finding dismissed; kept privately or in the
 * repository's project file. The disk work runs in place (the {@link OffFx} test seam), so each answer lands before
 * the call returns, the same in every run.
 */
@Tag("fx")
class AdeReviewThreadsFxTest {

    @TempDir
    Path dir;

    private SharedConfig shared;
    private Path repo;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        shared = new SharedConfig(dir.resolve("config"), false);
        repo = Files.createDirectories(dir.resolve("repo"));
        Files.createDirectories(repo.resolve(".git")); // all the lookup needs: a folder named .git
        Files.createDirectories(repo.resolve("src"));
        Files.writeString(repo.resolve("src/A.java"), "class A {\n  int x;\n  int y;\n}\n");
        OffFx.runnerForTest((name, task) -> task.run());
    }

    @AfterEach
    void tearDown() {
        OffFx.runnerForTest(null);
        assertTrue(shared.awaitWrites(), "every review write landed");
    }

    private record Listed(@Nullable Path root, List<ReviewThread> threads) {}

    private static Listed threads(AdeReviewThreads reviews, Path folder) throws Exception {
        AtomicReference<@Nullable Listed> out = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> reviews.threads(folder, (root, list) -> out.set(new Listed(root, list))));
        return java.util.Objects.requireNonNull(out.get(), "answered in place");
    }

    /** What {@code add} answered: {@code ""} for stored, else why not. */
    private static String add(AdeReviewThreads reviews, Path folder, Path file, int line, @Nullable String text)
            throws Exception {
        AtomicReference<@Nullable String> out = new AtomicReference<>();
        FxTestSupport.runOnFx(
                () -> reviews.add(folder, file, line, "Look here", text, why -> out.set(why == null ? "" : why)));
        return java.util.Objects.requireNonNull(out.get(), "answered in place");
    }

    private static AdeAiReview.Stored addFindings(AdeReviewThreads reviews, Path folder, List<AiReview.Finding> found)
            throws Exception {
        AtomicReference<AdeAiReview.@Nullable Stored> out = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> reviews.addFindings(folder, found, "Claude Code", out::set));
        return java.util.Objects.requireNonNull(out.get(), "answered in place");
    }

    private static String dismiss(AdeReviewThreads reviews, Path folder, String id) throws Exception {
        AtomicReference<@Nullable String> out = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> reviews.dismiss(folder, id, why -> out.set(why == null ? "" : why)));
        return java.util.Objects.requireNonNull(out.get(), "answered in place");
    }

    private static AiReview.Finding finding(String path, int line, String body) {
        return new AiReview.Finding(path, line, line, ReviewThread.Severity.IMPORTANT, "correctness", body, null);
    }

    @Test
    void aFolderInNoRepositoryHasNoThreadsAndRefusesEachChange() throws Exception {
        Path plain = Files.createDirectories(dir.resolve("plain"));
        Path file = Files.writeString(plain.resolve("b.txt"), "b\n");
        AdeReviewThreads reviews = new AdeReviewThreads(shared);
        Listed listed = threads(reviews, plain);
        assertNull(listed.root());
        assertTrue(listed.threads().isEmpty());
        assertEquals(tr("ade.review.comment.noRepo"), add(reviews, plain, file, 1, null));
        AdeAiReview.Stored stored = addFindings(reviews, plain, List.of(finding("b.txt", 1, "x")));
        assertEquals(tr("ade.review.comment.noRepo"), stored.problem());
        assertEquals(0, stored.added());
        assertEquals(tr("ade.review.comment.noRepo"), dismiss(reviews, plain, "t1"));
    }

    @Test
    void aLineCommentIsAnchoredOnItsLineReadFromTheDiskOrGivenAndClampedToTheFile() throws Exception {
        AdeReviewThreads reviews = new AdeReviewThreads(shared);
        Path file = repo.resolve("src/A.java");
        assertEquals("", add(reviews, repo.resolve("src"), file, 2, null), "read from the disk");
        assertEquals("", add(reviews, repo, file, 99, "class A {\n  int x;\n  int y;\n}"), "past the end: the last");
        Listed listed = threads(reviews, repo.resolve("src"));
        assertEquals(repo, listed.root(), "a folder inside the repository finds its root");
        assertEquals(2, listed.threads().size());
        ReviewThread first = listed.threads().get(0);
        assertEquals("src/A.java", first.path());
        assertEquals(1, first.anchor().line());
        assertEquals("  int x;", first.anchor().selectedText());
        assertEquals("Look here", first.comments().get(0).body());
        assertNull(first.severity(), "a person's comment is no finding");
        assertEquals("}", listed.threads().get(1).anchor().selectedText());
    }

    @Test
    void aFileThatCannotBeReadOrIsOutsideTheRepositoryIsRefused() throws Exception {
        AdeReviewThreads reviews = new AdeReviewThreads(shared);
        String unreadable = tr("ade.review.comment.unreadable", "Gone.java");
        assertEquals(unreadable, add(reviews, repo, repo.resolve("src/Gone.java"), 1, null), "no such file");
        Path folder = Files.createDirectories(repo.resolve("src/Folder.java"));
        assertEquals(tr("ade.review.comment.unreadable", "Folder.java"), add(reviews, repo, folder, 1, null));
        Path outside = Files.writeString(dir.resolve("Out.java"), "out\n");
        assertEquals(
                tr("ade.review.comment.unreadable", "Out.java"),
                add(reviews, repo, outside, 1, "out\n"),
                "outside the repository: no path in it");
        assertTrue(threads(reviews, repo).threads().isEmpty());
    }

    @Test
    void findingsAreStoredAsTheAgentsThreadsRepeatsAndStraysLeftOutAndADismissedOneNotRaisedAgain() throws Exception {
        AdeReviewThreads reviews = new AdeReviewThreads(shared);
        Path folder = repo.resolve("src");
        List<AiReview.Finding> found = new ArrayList<>(List.of(
                finding("A.java", 2, "x is never read"),
                finding(folder.resolve("A.java").toString(), 2, "the same lines again, by absolute path"),
                finding("Gone.java", 1, "no such file"),
                finding("Gone.java", 3, "the same missing file again"),
                finding("../outside.txt", 1, "leaves the folder"),
                finding("A.java", 3, "y is never read")));
        AdeAiReview.Stored stored = addFindings(reviews, folder, found);
        assertNull(stored.problem());
        assertEquals(2, stored.added());
        assertEquals(1, stored.duplicates());
        assertEquals(3, stored.unplaced(), "two on a missing file and one outside the folder");
        Listed listed = threads(reviews, folder);
        assertEquals(2, listed.threads().size());
        ReviewThread x = listed.threads().get(0);
        assertEquals("src/A.java", x.path(), "under the folder's path in the repository");
        assertEquals(ReviewThread.Severity.IMPORTANT, x.severity());
        assertEquals("correctness", x.category());
        assertEquals("x is never read", x.comments().get(0).body());

        assertEquals("", dismiss(reviews, folder, x.id()));
        assertEquals(
                ReviewThread.State.DISMISSED,
                threads(reviews, repo).threads().get(0).state());

        AdeAiReview.Stored again = addFindings(reviews, folder, List.of(finding("A.java", 2, "x, once more")));
        assertEquals(0, again.added(), "dismissed on the same lines: not raised again");
        assertEquals(1, again.duplicates());
        assertEquals(2, threads(reviews, repo).threads().size(), "nothing written for no new finding");
    }

    @Test
    void keptInTheProjectTheFileIsLoadedFirstSoItsOtherThreadsStay() throws Exception {
        shared.getSettings().setReviewsInProject(true);
        AdeReviewThreads first = new AdeReviewThreads(shared);
        assertEquals("", add(first, repo, repo.resolve("src/A.java"), 2, null));
        AdeAiReview.Stored stored = addFindings(first, repo, List.of(finding("src/A.java", 3, "y is never read")));
        assertEquals(1, stored.added());
        assertTrue(shared.awaitWrites());
        assertTrue(Files.isRegularFile(repo.resolve(".editora/reviews.json")), "written to the project file");

        // A second store over the same config: the project file is read, not taken as empty.
        SharedConfig other = new SharedConfig(dir.resolve("config2"), false);
        other.getSettings().setReviewsInProject(true);
        AdeReviewThreads second = new AdeReviewThreads(other);
        Listed listed = threads(second, repo);
        assertEquals(2, listed.threads().size(), "both threads read from the project file");
        String id = listed.threads().get(1).id();
        SharedConfig another = new SharedConfig(dir.resolve("config3"), false);
        another.getSettings().setReviewsInProject(true);
        AdeReviewThreads third = new AdeReviewThreads(another);
        assertEquals("", dismiss(third, repo, id), "a fresh store loads the file before it dismisses");
        assertEquals(
                ReviewThread.State.DISMISSED,
                threads(third, repo).threads().get(1).state());
        assertNotNull(threads(third, repo).root());
        assertTrue(other.awaitWrites());
        assertTrue(another.awaitWrites());
    }
}
