package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;

import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P8 of docs/ade-redesign-proposals-2026-12-12.md, the ship track in the session header: Working · Review · Committed ·
 * PR open · Merged, derived from the turn, the files changed and uncommitted, the pull request and a way back. Its
 * steps follow the session's state, its chips run review mode or the PR pane, and narrow it gives way to the current
 * step's chip alone while the title keeps its width.
 */
@Tag("fx")
class AdeShipTrackFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A header host whose counts are {@code files} changed, {@code uncommitted} of them not committed. */
    private static final class FakeHost implements AdeSessionHeader.Host {
        final List<String> ran = new ArrayList<>();
        int files;
        int uncommitted;

        AdeRowMarks.@Nullable Pr pr;

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            int n = base.head() ? uncommitted : files;
            List<GitChanges.FileDiff> diffs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                diffs.add(new GitChanges.FileDiff("f" + i + ".txt", 'M', List.of(), List.of(), 2, 1, false, false));
            }
            done.accept(new GitChanges.Result(diffs, false, ""));
        }

        @Override
        public void branchOf(Path folder, Consumer<String> done) {
            done.accept("main");
        }

        @Override
        public void run(String id) {
            ran.add(id);
        }

        @Override
        public AdeRowMarks.@Nullable Pr pr(SessionRecord shown) {
            return pr;
        }
    }

    private static SessionRecord worktreeSession(SessionRecord.Status status) {
        return SessionRecord.create("claude", "/p/shop", "Trim the spaces", 1L)
                .withWorktree("/p/shop-agent-x", "agent/x", "main")
                .withStatus(status);
    }

    private static StackPane laidOut(AdeSessionHeader header, double width) {
        StackPane root = new StackPane(header);
        Scene scene = new Scene(root, width, 60);
        for (String sheet : AdeChrome.sheets()) {
            scene.getStylesheets().add(sheet);
        }
        relayout(root);
        return root;
    }

    private static void relayout(StackPane root) {
        root.applyCss();
        for (int i = 0; i < 5 && (i == 0 || root.isNeedsLayout()); i++) {
            root.layout();
        }
    }

    private static AdeShipTrack.State state(
            SessionRecord.Status status, int files, int uncommitted, AdeRowMarks.@Nullable PrState pr) {
        return new AdeShipTrack.State(status, true, files, uncommitted, pr, false);
    }

    @Test
    void theStepIsDerivedFromTheTurnTheFilesThePullRequestAndAWayBack() {
        SessionRecord.Status done = SessionRecord.Status.DONE;
        assertEquals(
                AdeShipTrack.Step.WORKING,
                AdeShipTrack.current(state(SessionRecord.Status.WORKING, 3, 3, null)),
                "a turn running: Working, whatever is changed");
        assertEquals(
                AdeShipTrack.Step.WORKING,
                AdeShipTrack.current(state(SessionRecord.Status.NEEDS_YOU, 3, 3, null)),
                "waiting on you is still working");
        assertEquals(AdeShipTrack.Step.WORKING, AdeShipTrack.current(state(done, 0, 0, null)), "nothing changed yet");
        assertEquals(AdeShipTrack.Step.REVIEW, AdeShipTrack.current(state(done, 3, 1, null)));
        assertEquals(
                AdeShipTrack.Step.REVIEW,
                AdeShipTrack.current(state(done, 3, -1, null)),
                "not known to be committed: Review");
        assertEquals(AdeShipTrack.Step.COMMITTED, AdeShipTrack.current(state(done, 3, 0, null)));
        assertEquals(AdeShipTrack.Step.PR_OPEN, AdeShipTrack.current(state(done, 3, 0, AdeRowMarks.PrState.OPEN)));
        assertEquals(AdeShipTrack.Step.PR_OPEN, AdeShipTrack.current(state(done, 3, 0, AdeRowMarks.PrState.DRAFT)));
        assertEquals(AdeShipTrack.Step.MERGED, AdeShipTrack.current(state(done, 3, 0, AdeRowMarks.PrState.MERGED)));
        assertEquals(
                AdeShipTrack.Step.COMMITTED,
                AdeShipTrack.current(state(done, 3, 0, AdeRowMarks.PrState.CLOSED)),
                "a closed pull request: back to what the branch holds");
        assertEquals(
                AdeShipTrack.Step.MERGED,
                AdeShipTrack.current(new AdeShipTrack.State(done, true, 0, 0, null, true)),
                "merged from the header, nothing changed since");
        assertEquals(
                AdeShipTrack.Step.REVIEW,
                AdeShipTrack.current(new AdeShipTrack.State(done, true, 2, 2, null, true)),
                "changed again after a way back");
        assertNull(
                AdeShipTrack.current(new AdeShipTrack.State(done, false, 3, 3, null, false)),
                "a project-folder session has no branch of its own to ship");
        assertEquals(AdeSessions.SESSION_REVIEW, AdeShipTrack.command(AdeShipTrack.Step.REVIEW));
        assertEquals(AdeSessions.SESSION_REVIEW, AdeShipTrack.command(AdeShipTrack.Step.COMMITTED));
        assertEquals(AdeWindow.paneCommand("pr"), AdeShipTrack.command(AdeShipTrack.Step.PR_OPEN));
        assertEquals(AdeWindow.paneCommand("pr"), AdeShipTrack.command(AdeShipTrack.Step.MERGED));
    }

    @Test
    void theHeadersTrackFollowsTheSessionFromWorkingToMerged() throws Exception {
        FakeHost host = new FakeHost();
        host.files = 2;
        host.uncommitted = 2;
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession(SessionRecord.Status.WORKING), Path.of("/p/shop-agent-x"));
            laidOut(header, 1400);
            AdeShipTrack track = header.track();
            assertEquals(AdeShipTrack.Step.WORKING, track.step(), "a turn running");
            assertEquals("todo", track.where(AdeShipTrack.Step.REVIEW));
            assertEquals(tr("ade.track.accessible", tr("ade.track.working"), 1, 5), track.getAccessibleText());

            header.show(worktreeSession(SessionRecord.Status.DONE), Path.of("/p/shop-agent-x"));
            header.refresh();
            assertEquals(AdeShipTrack.Step.REVIEW, track.step(), "the turn ended with uncommitted files");
            assertEquals("on", track.where(AdeShipTrack.Step.REVIEW));
            assertEquals("todo", track.where(AdeShipTrack.Step.COMMITTED));
            assertEquals(
                    tr("ade.track.step.on", tr("ade.track.review")),
                    track.chip(AdeShipTrack.Step.REVIEW).getAccessibleText(),
                    "the step says where it is in words, not by colour alone");

            host.uncommitted = 0; // committed
            header.refresh();
            assertEquals(AdeShipTrack.Step.COMMITTED, track.step());
            assertEquals("done", track.where(AdeShipTrack.Step.REVIEW));
            assertEquals("on", track.where(AdeShipTrack.Step.COMMITTED));

            host.pr = new AdeRowMarks.Pr(AdeRowMarks.PrState.OPEN, 12, null, AdeRowMarks.Checks.NONE);
            header.prChanged(); // the watch read it: no git read of the header's own
            assertEquals(AdeShipTrack.Step.PR_OPEN, track.step());
            assertEquals("done", track.where(AdeShipTrack.Step.COMMITTED));

            host.pr = new AdeRowMarks.Pr(AdeRowMarks.PrState.MERGED, 12, null, AdeRowMarks.Checks.NONE);
            header.prChanged();
            assertEquals(AdeShipTrack.Step.MERGED, track.step());
            assertEquals("on", track.where(AdeShipTrack.Step.MERGED));
            assertEquals("done", track.where(AdeShipTrack.Step.PR_OPEN));

            header.show(
                    SessionRecord.create("claude", "/p/shop", "In the project", 1L)
                            .withStatus(SessionRecord.Status.DONE),
                    Path.of("/p/shop"));
            assertNull(track.step(), "no track for a project-folder session");
            assertFalse(track.isVisible());
        });
    }

    @Test
    void itsChipsRunReviewModeOrThePrPane() throws Exception {
        FakeHost host = new FakeHost();
        host.files = 1;
        host.uncommitted = 1;
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession(SessionRecord.Status.DONE), Path.of("/p/shop-agent-x"));
            header.refresh();
            laidOut(header, 1400);
            header.track().chip(AdeShipTrack.Step.REVIEW).fire();
            header.track().chip(AdeShipTrack.Step.PR_OPEN).fire();
            assertEquals(List.of(AdeSessions.SESSION_REVIEW, AdeWindow.paneCommand("pr")), host.ran);
        });
    }

    @Test
    void narrowTheTrackCollapsesToTheCurrentStepAndTheTitleKeepsItsWidth() throws Exception {
        FakeHost host = new FakeHost();
        host.files = 3;
        host.uncommitted = 0;
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession(SessionRecord.Status.DONE), Path.of("/p/shop-agent-x"));
            header.refresh();
            laidOut(header, 1400);
            AdeShipTrack track = header.track();
            assertEquals(AdeShipTrack.Step.COMMITTED, track.step());
            assertFalse(track.compact(), "wide: every step");
            assertEquals(
                    List.of(
                            tr("ade.track.review"),
                            tr("ade.track.committed"),
                            tr("ade.track.prOpen"),
                            tr("ade.track.merged")),
                    track.shownWords());

            StackPane narrow = laidOut(header, 560);
            assertTrue(track.compact(), "narrow: the current step's chip alone");
            assertEquals(List.of(tr("ade.track.committed")), track.shownWords());
            double chips = track.getWidth();
            assertTrue(chips <= track.compactWidth() + 1, "only one chip laid out: " + chips);
            assertTrue(
                    track.getBoundsInParent().getMaxX() <= narrow.getWidth(),
                    "the chip stays inside the header: " + track.getBoundsInParent());

            laidOut(header, 1400);
            assertFalse(track.compact(), "wide again: the whole track is back");
            assertEquals(4, track.shownWords().size());
        });
    }
}
