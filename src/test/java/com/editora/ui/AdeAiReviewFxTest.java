package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeCommitTest.write;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI review before the pull request in the real window (docs/ade-side-panes.md, "AI review"): the Diff pane's AI Review
 * runs a second agent of the session's kind, in its plan mode, over the worktree's branch; its finding lands under its
 * line in the Diff pane, with nothing of the review in the session's own transcript. Fix sends the finding alone to the
 * session's agent; a second review leaves the same finding out; Dismiss takes it away.
 */
@Tag("fx")
class AdeAiReviewFxTest {

    @TempDir
    Path dir;

    private @Nullable FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            f.dispose();
        }
    }

    private FxWindowFixture fx() {
        return java.util.Objects.requireNonNull(fx);
    }

    /** A trusted Git project with one commit, and the ADE open on it, its agent the fake one in plan mode. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        write(project, "a.txt", "one\n");
        git(project, "add", ".");
        git(project, "commit", "-q", "-m", "first");
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var st = shared.getSettings();
            st.setKeymap("cua");
            st.setAiEnabled(true);
            st.setAgentSupport(true);
            st.setAgentCommand(FakeAcpAgent.commandLine("plan"));
            shared.getTrustStore().trust(project);
        });
        fx = f;
        FxTestSupport.runOnFx(() -> f.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> f.ade() != null
                        && f.ade().isBuilt()
                        && f.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) f.ade().content());
    }

    private SessionRecord start(AdeSessions sessions, String name) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "", true, name));
            fx().ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the session started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the session recorded");
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String echo() {
        try {
            return FxTestSupport.callOnFx(() -> fx().ade().echoText());
        } catch (Exception e) {
            return "";
        }
    }

    /** Waits for the echo area to say {@code expected}; else fails with what it says. */
    private void awaitEcho(String expected, String what) throws InterruptedException {
        if (!Await.holdsWithin(() -> expected.equals(echo()), java.time.Duration.ofSeconds(30))) {
            assertEquals(expected, echo(), what);
        }
    }

    /** The review comments the Diff pane's list shows under their lines. FX thread. */
    private static List<Node> bubbles(AdeDiffPane diff) {
        diff.list().layout();
        return List.copyOf(diff.list().lookupAll(".ade-review-comment"));
    }

    private static String texts(Node bubble) {
        StringBuilder out = new StringBuilder();
        for (Node n : bubble.lookupAll(".label")) {
            if (n instanceof Label l) {
                out.append(l.getText()).append(" | ");
            }
        }
        return out.toString();
    }

    private static Button button(Node bubble, String style) {
        Node b = bubble.lookup("." + style);
        assertTrue(b instanceof Button, style + " on the comment");
        return (Button) b;
    }

    private static List<String> prompts(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .map(e -> ((TranscriptEvent.UserPrompt) e).text())
                .toList();
    }

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    @Test
    void aReviewsFindingLandsUnderItsLineWithFixAndDismissAndIsNotRaisedTwice() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "ai-review");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one\ntwo, added\n");
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(AdeWindow.paneCommand("diff")));
        AdeDiffPane diff =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        assertNotNull(diff);
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.aiReview.button"), diff.reviewButton().getText());
            assertFalse(diff.reviewButton().isDisabled(), "a session is shown");
            assertEquals("", diff.reviewStatus(), "no review runs");
        });

        // AI Review: the reviewer reads the branch's change and its finding lands under line 2.
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(AdeDiffPane.AI_REVIEW));
        awaitEcho(tr("ade.aiReview.added", 1), "the review stored its finding");
        Await.until(() -> onFx(() -> bubbles(diff).size() == 1), "the finding shows under its line");
        FxTestSupport.runOnFx(() -> {
            Node bubble = bubbles(diff).get(0);
            String said = texts(bubble);
            assertTrue(said.contains("REVIEWED in mode plan"), "reviewed in the agent's plan mode: " + said);
            assertTrue(
                    said.contains(
                            tr("ade.aiReview.severityKind", tr("ade.aiReview.severity.important"), "correctness")),
                    said);
            assertEquals(AdeDiffPane.Kind.BRANCH, diff.scope().kind(), "the pane shows what was reviewed");
            assertEquals(tr("ade.aiReview.button"), diff.reviewButton().getText(), "the review ended");
            assertEquals("", diff.reviewStatus());
            TranscriptModel transcript = sessions.chat(r.id()).transcript();
            assertTrue(prompts(transcript).isEmpty(), "nothing of the review is in the session's transcript");
            assertFalse(replies(transcript).contains("REVIEWED"));
        });

        // Fix: the finding alone goes to the session's agent, as a prompt of the session.
        FxTestSupport.runOnFx(
                () -> button(bubbles(diff).get(0), "ade-review-comment-fix").fire());
        Await.until(
                () -> onFx(() -> prompts(sessions.chat(r.id()).transcript()).stream()
                        .anyMatch(p -> p.startsWith("Fix this code review finding in "))),
                "Fix sent the finding to the session's agent");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(r.id()).transcript()).contains("REVIEWED in mode plan")),
                "the agent got the finding's text");
        Await.until(
                () -> onFx(() -> texts(bubbles(diff).get(0)).contains(tr("ade.review.comment.sent"))),
                "the comment says it was sent");

        // A second review raises the same finding again: it is left out, not added twice.
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(AdeDiffPane.AI_REVIEW));
        String again = AdeAiReview.said(new AdeAiReview.Stored(0, 1, 0, null), null);
        awaitEcho(again, "the second review left the repeat out");
        FxTestSupport.runOnFx(() -> assertEquals(1, bubbles(diff).size(), "still one comment"));
        assertEquals(1, openFindings(sessions, tree), "Open PR warns of the open finding");

        // Dismiss: the finding goes away.
        FxTestSupport.runOnFx(
                () -> button(bubbles(diff).get(0), "ade-review-comment-dismiss").fire());
        awaitEcho(tr("ade.aiReview.dismissed"), "dismissed");
        Await.until(() -> onFx(() -> bubbles(diff).isEmpty()), "a dismissed finding is not shown");
        assertEquals(0, openFindings(sessions, tree), "a dismissed finding is no longer open");

        // Open PR's Review First shows the Diff pane, where the findings are.
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(AdeWindow.paneCommand("files")));
        FxTestSupport.runOnFx(() -> assertEquals("files", sessions.sidePanes().shown()));
        FxTestSupport.runOnFx(() -> sessions.openPr.findings.show());
        FxTestSupport.runOnFx(() -> assertEquals("diff", sessions.sidePanes().shown()));
    }

    /** What Open PR counts as the AI review findings still open in {@code folder}. */
    private static int openFindings(AdeSessions sessions, Path folder) throws Exception {
        java.util.concurrent.CompletableFuture<Integer> n = new java.util.concurrent.CompletableFuture<>();
        FxTestSupport.runOnFx(() -> sessions.openPr.findings.open(folder, n::complete));
        return n.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void stopEndsAReviewWhoseAgentIsStillAtWorkAndNothingLands() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "ai-review-stop");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        // The fake reviewer reads, then keeps its turn open until it is cancelled.
        write(tree, "a.txt", "one\n#hangreview\n");
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(AdeWindow.paneCommand("diff")));
        AdeDiffPane diff =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        assertNotNull(diff);
        FxTestSupport.runOnFx(diff::aiReview);
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.aiReview.stop"), diff.reviewButton().getText(), "AI Review turns into Stop");
            assertFalse(diff.reviewStatus().isEmpty(), "the bar says what runs");
        });
        Await.until(
                () -> onFx(() -> tr("ade.aiReview.doing", "Read a.txt").equals(diff.reviewStatus())),
                "the bar follows what the reviewer reads");
        FxTestSupport.runOnFx(() -> diff.reviewButton().fire());
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.aiReview.stopped"), fx().ade().echoText());
            assertEquals(tr("ade.aiReview.button"), diff.reviewButton().getText());
            assertEquals("", diff.reviewStatus());
            assertTrue(bubbles(diff).isEmpty(), "nothing landed");
        });
    }
}
