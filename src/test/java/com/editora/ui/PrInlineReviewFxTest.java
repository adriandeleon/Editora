package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.diff.DiffEngine;
import com.editora.github.GhInvocation;
import com.editora.github.PrLineDraft;
import com.editora.process.ProcessRunner;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PrInlineReview} with a real diff pane and overlay and a scripted {@code gh}: the threads read from GitHub and
 * marked on their side, a draft comment and the review summary, the card's reply and resolve, and the drafts cleared
 * once the review is sent.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PrInlineReviewFxTest {

    private static final String URL = "https://github.com/octo/app/pull/7";
    private static final String BASE = "a\nb\nc\nd\n";
    private static final String HEAD = "a\nB\nc\nd\ne\n";
    private static final String THREADS = """
            {"data":{"repository":{"pullRequest":{"reviewThreads":{"nodes":[
              {"id":"T_1","isResolved":false,"isOutdated":false,"path":"src/A.java","line":2,"startLine":null,
               "diffSide":"RIGHT","comments":{"nodes":[{"author":{"login":"ada"},"body":"Why B?","createdAt":"",
               "url":"https://github.com/octo/app/pull/7#r1"}]}}]}}}}}
            """;

    private Stage stage;
    private StackPane root;
    private OverlayHost overlay;
    private PrInlineReview inline;
    private final List<GhInvocation> calls = new ArrayList<>();
    private final Deque<String> answers = new ArrayDeque<>();
    private final List<String> statuses = new ArrayList<>();
    /** The exit code every scripted gh call ends with. */
    private int exit;
    /** Whether every scripted gh call is killed at its timeout. */
    private boolean timedOut;
    /** Where the host keeps drafts; null keeps them in memory. */
    private com.editora.config.SharedConfig shared;

    @BeforeAll
    void boot() throws Exception {
        FxTestSupport.bootToolkit();
        FxTestSupport.runOnFx(() -> {
            root = new StackPane();
            stage = new Stage();
            stage.setScene(new Scene(root, 1000, 700));
            stage.show();
            overlay = new OverlayHost();
            overlay.install(root);
        });
    }

    @AfterAll
    void close() throws Exception {
        FxTestSupport.runOnFx(stage::close);
    }

    @BeforeEach
    void setUp() throws Exception {
        calls.clear();
        answers.clear();
        statuses.clear();
        exit = 0;
        timedOut = false;
        inline = FxTestSupport.callOnFx(() -> new PrInlineReview(new PrInlineReview.Host() {
            @Override
            public OverlayHost overlayHost() {
                return overlay;
            }

            @Override
            public void setStatus(String message) {
                statuses.add(message);
            }

            @Override
            public void gh(Path dir, GhInvocation call, Consumer<ProcessRunner.Result> done) {
                calls.add(call);
                String out = answers.isEmpty() ? "{\"data\":{}}" : answers.poll();
                done.accept(
                        timedOut
                                ? new ProcessRunner.Result(-1, "", "command timed out")
                                : new ProcessRunner.Result(exit, out, exit == 0 ? "" : "HTTP 502", false, false));
            }

            @Override
            public void installKeys(TextInputControl control) {}

            @Override
            public void openUrl(String url) {
                statuses.add("open " + url);
            }

            @Override
            public boolean confirm(Confirm.Question question) {
                return true;
            }

            @Override
            public com.editora.config.SharedConfig shared() {
                return shared;
            }
        }));
    }

    @AfterEach
    void tidy() throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (overlay.isShowing()) {
                overlay.hide();
            }
            root.getChildren()
                    .removeIf(
                            n -> n != root.getChildren().get(root.getChildren().size() - 1));
        });
    }

    private DiffViewerPane pane() throws Exception {
        var model = DiffEngine.compute(BASE, HEAD, DiffEngine.DiffOptions.DEFAULT);
        DiffViewerPane pane = FxTestSupport.callOnFx(() -> new DiffViewerPane(
                "A.java", "Base", "Head", "A.java", "A.java", BASE, HEAD, model, "Monospaced", 13, true, "A.java"));
        FxTestSupport.runOnFx(() -> {
            root.getChildren().add(0, pane.node());
            root.applyCss();
            root.layout();
        });
        // The sides are laid out off the FX thread and built when that lands: a card asked for before then has no
        // line to stand on (it failed that way on a loaded CI runner, and after ReviewCoordinatorFxTest).
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> FxTestSupport.field(pane, "rightArea") != null);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the diff's sides are built");
        return pane;
    }

    private PrInlineReview.State state() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            PrInlineReview.State s = inline.state(new GitHubCoordinator.ReviewKey(Path.of("/repo"), 7));
            inline.pinned(s, "head1", URL);
            return s;
        });
    }

    private Node card() {
        StackPane overlayRoot = FxTestSupport.field(overlay, "overlayRoot");
        return overlayRoot.getChildren().get(1);
    }

    private Button button(String label) {
        return (Button) card().lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && label.equals(b.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no '" + label + "' button"));
    }

    @Test
    void threadsFromGitHubAreMarkedOnTheirSideAndDraftsJoinThem() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            inline.attachDiff(s, pane, "src/A.java");
            inline.loadThreads(s);
        });
        assertTrue(calls.get(0).args().contains("graphql"));
        DiffViewerPane.LineHook hook = pane.lineHook();
        assertNotNull(hook);
        assertEquals(Set.of(2), FxTestSupport.callOnFx(() -> hook.marked(false)), "head side, line 2");
        assertEquals(Set.of(), FxTestSupport.callOnFx(() -> hook.marked(true)));

        FxTestSupport.runOnFx(() -> hook.comment(true, 3, 4));
        FxTestSupport.runOnFx(() -> {
            ((TextArea) card().lookup(".text-area")).setText("Why keep c?");
            button(tr("github.review.saveDraft")).fire();
        });
        assertEquals(1, s.drafts.size());
        assertEquals("LEFT", s.drafts.get(0).side());
        assertEquals(3, s.drafts.get(0).startLine());
        assertEquals(Set.of(4), FxTestSupport.callOnFx(() -> hook.marked(true)), "the draft's last line");
        assertEquals(tr("github.review.summary", 1, 1, 0), PrInlineReview.summary(s));
    }

    @Test
    void theCardRepliesAndResolvesOnGitHubAndReadsTheThreadsAgain() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            inline.attachDiff(s, pane, "src/A.java");
            inline.loadThreads(s);
        });
        openCard(pane);
        assertTrue(FxTestSupport.callOnFx(overlay::isShowing), "the card opened at line 2");
        assertTrue(FxTestSupport.callOnFx(() -> card().lookupAll(".label").stream()
                .anyMatch(n -> n instanceof Label l && "Why B?".equals(l.getText()))));
        answers.add("{\"data\":{}}");
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            ((TextArea) card().lookup(".text-area")).setText("Because the spec says so.");
            button(tr("review.card.reply")).fire();
        });
        GhInvocation reply = calls.get(1);
        assertEquals("Because the spec says so.", reply.stdin());
        assertTrue(reply.args().contains("id=T_1"));
        assertTrue(statuses.contains(tr("status.github.replied")));
        assertTrue(calls.get(2).args().contains("graphql"), "the threads are read again");

        FxTestSupport.runOnFx(() -> pane.lineHook().open(false, 2));
        answers.add("{\"errors\":[{\"message\":\"no\"}]}");
        FxTestSupport.runOnFx(() -> button(tr("review.card.resolve")).fire());
        assertTrue(String.join(" ", calls.get(3).args()).contains("resolveReviewThread"));
        assertTrue(
                statuses.stream().anyMatch(m -> m.startsWith(tr("status.github.resolveFailed")) && m.contains("no")),
                "an error in the answer is a failure, and says what GitHub said: " + statuses);
    }

    @Test
    void sendingTheReviewClearsTheDraftsAndReadsTheirThreads() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        FxTestSupport.runOnFx(() -> {
            inline.attachDiff(s, pane, "src/A.java");
            s.drafts.add(PrLineDraft.create("src/A.java", false, 2, 2, "Nit."));
        });
        assertEquals(1, FxTestSupport.callOnFx(() -> inline.drafts(s)).size());
        FxTestSupport.runOnFx(() -> inline.submitted(s, inline.drafts(s)));
        assertTrue(s.drafts.isEmpty());
        assertTrue(calls.get(calls.size() - 1).args().contains("graphql"), "read again: they are threads now");
        assertFalse(PrInlineReview.summary(s).contains("1"), PrInlineReview.summary(s));
    }

    @Test
    void aDraftWrittenWhileTheReviewWasOnItsWayIsNotClearedWithTheSentOnes() throws Exception {
        PrInlineReview.State s = state();
        FxTestSupport.runOnFx(() -> s.drafts.add(PrLineDraft.create("src/A.java", false, 2, 2, "Nit.")));
        List<PrLineDraft> sent = FxTestSupport.callOnFx(() -> inline.drafts(s));
        FxTestSupport.runOnFx(() -> {
            s.drafts.add(PrLineDraft.create("src/A.java", false, 3, 3, "Written after Submit."));
            inline.submitted(s, sent);
        });
        assertEquals(1, s.drafts.size(), "only what was sent is on GitHub");
        assertEquals("Written after Submit.", s.drafts.get(0).body());
    }

    @Test
    void aClosedReviewTabsDiffsNoLongerTakeLineComments() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        GitHubCoordinator.ReviewKey key = new GitHubCoordinator.ReviewKey(Path.of("/repo"), 7);
        FxTestSupport.runOnFx(() -> inline.attachDiff(s, pane, "src/A.java"));
        assertNotNull(pane.lineHook());
        FxTestSupport.runOnFx(() -> inline.closed(key));
        assertEquals(null, pane.lineHook(), "a draft there would wait for a Submit no tab can make");
        assertEquals(null, FxTestSupport.callOnFx(() -> inline.existing(key)));
    }

    /** Opens line 2's card, once the pane's rows have a place on screen to put it. */
    private void openCard(DiffViewerPane pane) throws InterruptedException {
        Await.until(
                () -> {
                    try {
                        FxTestSupport.runOnFx(() -> {
                            if (!overlay.isShowing()) {
                                root.layout();
                                pane.lineHook().open(false, 2);
                            }
                        });
                        return FxTestSupport.callOnFx(overlay::isShowing);
                    } catch (Exception e) {
                        return false;
                    }
                },
                "line 2's card opened");
    }

    @Test
    void aReplyThatCouldNotBeSentIsInTheCardAgainWithGhsReason() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            inline.attachDiff(s, pane, "src/A.java");
            inline.loadThreads(s);
        });
        openCard(pane);
        exit = 1; // offline, rate-limited, SSO
        FxTestSupport.runOnFx(() -> {
            ((TextArea) card().lookup(".text-area")).setText("A long, careful answer.");
            button(tr("review.card.reply")).fire();
        });
        assertTrue(
                statuses.get(statuses.size() - 1).startsWith(tr("status.github.replyFailed"))
                        && statuses.get(statuses.size() - 1).contains("HTTP 502"),
                statuses.toString());
        openCard(pane);
        assertEquals(
                "A long, careful answer.",
                FxTestSupport.callOnFx(() -> ((TextArea) card().lookup(".text-area")).getText()),
                "the text typed is not lost with the failed send");
    }

    @Test
    void aReviewTabWithDraftsAsksBeforeItCloses() throws Exception {
        PrReviewPane tab =
                FxTestSupport.callOnFx(() -> new PrReviewPane(7, fp -> {}, () -> {}, url -> {}, () -> {}, () -> {}));
        PrInlineReview.State s = state();
        FxTestSupport.runOnFx(() -> inline.attachTab(s, tab));
        assertFalse(tab.hasUnsavedChanges(), "no drafts: closes at once");
        FxTestSupport.runOnFx(() -> s.drafts.add(PrLineDraft.create("a", false, 1, 1, "x")));
        assertTrue(tab.hasUnsavedChanges());
        assertFalse(tab.saveBeforeClose(), "Keep Drafts keeps the tab open");
        assertEquals("Keep Drafts", tr(tab.closeSaveActionKey()));
    }
    /** Review 2026-11-29: closed PR diff panes stayed in the review's state, each refreshed on every change. */
    @Test
    void aDisposedDiffPaneLeavesTheReviewsState() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        FxTestSupport.runOnFx(() -> inline.attachDiff(s, pane, "src/A.java"));
        assertEquals(1, s.panes.size());
        FxTestSupport.runOnFx(pane::dispose);
        assertTrue(s.panes.isEmpty(), "its tab closed: nothing holds it for its marks");
    }

    private static final String OUTDATED = """
            {"data":{"repository":{"pullRequest":{"reviewThreads":{"nodes":[
              {"id":"T_9","isResolved":false,"isOutdated":true,"path":"src/A.java","line":null,"originalLine":12,
               "diffSide":"RIGHT","comments":{"nodes":[{"author":{"login":"bob"},"body":"Gone now?","createdAt":"",
               "url":""}]}}]}}}}}
            """;

    /** Review 2026-11-29 (20): an outdated thread is on no line, so it could not be read or answered anywhere. */
    @Test
    void anOutdatedThreadIsInTheReviewTabToReadAndAnswer() throws Exception {
        PrReviewPane tab =
                FxTestSupport.callOnFx(() -> new PrReviewPane(7, fp -> {}, () -> {}, url -> {}, () -> {}, () -> {}));
        PrInlineReview.State s = state();
        answers.add(OUTDATED);
        FxTestSupport.runOnFx(() -> {
            inline.attachTab(s, tab);
            inline.loadThreads(s);
        });
        assertEquals(
                List.of("T_9"),
                PrInlineReview.unplaced(s).stream().map(t -> t.id()).toList());
        javafx.scene.layout.VBox content = FxTestSupport.field(tab, "content"); // behind a ScrollPane with no skin
        assertTrue(
                FxTestSupport.callOnFx(() -> content.lookupAll(".label").stream()
                        .anyMatch(n -> n instanceof Label l && "Gone now?".equals(l.getText()))),
                "its comments are in the tab");
        assertTrue(FxTestSupport.callOnFx(() -> content.lookupAll(".label").stream()
                .anyMatch(n -> n instanceof Label l
                        && tr("github.review.outdatedAt", "src/A.java", 12).equals(l.getText()))));
        Button reply = FxTestSupport.callOnFx(() -> (Button) content.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && tr("review.card.reply").equals(b.getText()))
                .findFirst()
                .orElseThrow());
        FxTestSupport.runOnFx(() -> {
            ((TextArea) content.lookup(".text-area")).setText("Yes, removed.");
            reply.fire();
        });
        assertTrue(calls.stream().anyMatch(c -> c.args().contains("id=T_9")), "answered from the tab");
    }

    /** Review 2026-11-29 (26): an unpinned tab marked GitHub's new-head lines on a diff that may be the old head's. */
    @Test
    void anUnpinnedReviewMarksNoThreadOnALineAndListsThemAll() throws Exception {
        PrInlineReview.State s = state();
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            inline.pinned(s, "", URL); // the head moved while the tab loaded
            inline.loadThreads(s);
        });
        assertEquals(1, PrInlineReview.unplaced(s).size(), "the placed thread is listed, not marked");
    }

    /** Review 2026-11-29 (23): a reply killed at its timeout may be on GitHub; it said only that it failed. */
    @Test
    void aReplyThatTimedOutSaysItMayHaveBeenSentAndReadsTheThreadsAgain() throws Exception {
        DiffViewerPane pane = pane();
        PrInlineReview.State s = state();
        answers.add(THREADS);
        FxTestSupport.runOnFx(() -> {
            inline.attachDiff(s, pane, "src/A.java");
            inline.loadThreads(s);
        });
        openCard(pane);
        timedOut = true;
        int before = calls.size();
        FxTestSupport.runOnFx(() -> {
            ((TextArea) card().lookup(".text-area")).setText("Slow network.");
            button(tr("review.card.reply")).fire();
        });
        assertTrue(statuses.contains(tr("status.github.replyMaybeSent")), statuses.toString());
        assertEquals(before + 2, calls.size(), "the reply, then the threads read again to see whether it landed");
    }

    /** Review 2026-11-29 (25): every failure said the same thing, whatever gh said. */
    @Test
    void aFailureSaysWhyGhFailed() {
        assertEquals(
                "Nope — HTTP 403: Resource protected by organization SAML enforcement",
                PrInlineReview.withReason(
                        "Nope",
                        new ProcessRunner.Result(
                                1, "", "HTTP 403: Resource protected by organization SAML enforcement\nmore")));
        assertEquals("Nope", PrInlineReview.withReason("Nope", new ProcessRunner.Result(1, "", "")));
        assertTrue(
                PrInlineReview.withReason("Nope", new ProcessRunner.Result(0, "{\"errors\":[1]}", ""))
                        .contains("errors"),
                "an answer with errors says them");
    }

    /**
     * Review 2026-11-29 (27): drafts lived in memory only, so a crash lost them. They are kept per pull request; on
     * their own head they are drafts again, on another one they are shown and never sent.
     */
    @Test
    void draftsSurviveARestartAndOnAnotherHeadAreShownNotSent(@org.junit.jupiter.api.io.TempDir Path cfg)
            throws Exception {
        shared = new com.editora.config.SharedConfig(cfg, false);
        shared.load();
        try {
            PrInlineReview.State s = state();
            FxTestSupport.runOnFx(() -> {
                inline.pinned(s, "head1", URL);
                inline.draftDialog(s, "src/A.java", false, 2, 2, null);
                ((TextArea) card().lookup(".text-area")).setText("Kept for a crash.");
                button(tr("github.review.saveDraft")).fire();
            });
            assertEquals(1, shared.prDrafts(URL).drafts().size(), "kept as soon as it is written");

            PrInlineReview again =
                    FxTestSupport.callOnFx(() -> new PrInlineReview(FxTestSupport.field(inline, "host")));
            PrInlineReview.State same = FxTestSupport.callOnFx(() -> {
                PrInlineReview.State st = again.state(new GitHubCoordinator.ReviewKey(Path.of("/repo"), 7));
                again.pinned(st, "head1", URL);
                return st;
            });
            assertEquals("Kept for a crash.", same.drafts.get(0).body(), "the next session has it back");

            PrInlineReview third =
                    FxTestSupport.callOnFx(() -> new PrInlineReview(FxTestSupport.field(inline, "host")));
            PrInlineReview.State moved = FxTestSupport.callOnFx(() -> {
                PrInlineReview.State st = third.state(new GitHubCoordinator.ReviewKey(Path.of("/repo"), 7));
                third.pinned(st, "head2", URL);
                return st;
            });
            assertTrue(moved.drafts.isEmpty(), "not sent with a review of another head");
            assertEquals("Kept for a crash.", moved.earlierDrafts.get(0).body(), "but shown, to be read");

            FxTestSupport.runOnFx(() -> third.closed(new GitHubCoordinator.ReviewKey(Path.of("/repo"), 7)));
            assertEquals(null, shared.prDrafts(URL), "closing the tab (asked first) lets them go");
        } finally {
            shared.shutdown();
            shared = null;
        }
    }
}
