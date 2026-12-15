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

        /** What Left behind reads (T8), how often it was asked, and what its rows did. */
        List<AdeLeftBehind.Item> left = List.of();

        int leftReads;
        final List<AdeLeftBehind.Item> opened = new ArrayList<>();
        final List<String> drafted = new ArrayList<>();

        /** The reading Left behind was last asked about. */
        GitChanges.@Nullable Result leftFrom;

        @Override
        public void leftBehind(Path folder, GitChanges.Result branch, Consumer<List<AdeLeftBehind.Item>> done) {
            leftReads++;
            leftFrom = branch;
            done.accept(left);
        }

        @Override
        public void showLeftBehind(AdeLeftBehind.Item item) {
            opened.add(item);
        }

        @Override
        public void askAgent(String prompt) {
            drafted.add(prompt);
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
    void leftBehindShowsBeforeCommittedOnlyWhileTheChangeLeftMarkersBehind() throws Exception {
        FakeHost host = new FakeHost();
        host.files = 2;
        host.uncommitted = 2;
        Path folder = Path.of("/p/shop-agent-x");
        AdeLeftBehind.Item todo =
                new AdeLeftBehind.Item(folder.resolve("src/App.java"), 12, 8, "TODO", "// TODO handle null");
        AdeLeftBehind.Item skip =
                new AdeLeftBehind.Item(folder.resolve("test/app.test.js"), 3, 3, "it.skip(", "it.skip('adds', () => {");
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession(SessionRecord.Status.DONE), folder);
            header.refresh();
            laidOut(header, 1400);
            AdeShipTrack track = header.track();
            int shown = host.leftReads;
            assertTrue(shown >= 1, "read with the counts, as the track shows");
            assertFalse(track.leftChip().isVisible(), "nothing left behind: no step");

            host.left = List.of(todo, skip);
            header.refresh();
            laidOut(header, 1400);
            assertEquals(shown + 1, host.leftReads, "read again only when the header reads again, never on a timer");
            assertEquals(2, host.leftFrom.files().size(), "from the header's own branch reading: no read of its own");
            assertTrue(track.leftChip().isVisible());
            assertEquals(tr("ade.track.leftBehind", 2), track.leftChip().getText());
            assertEquals(
                    tr("ade.track.leftBehind.accessible", 2), track.leftChip().getAccessibleText());
            int at = track.getChildren().indexOf(track.leftChip());
            // After Review and Outside the task (H8): both warn before Committed, Left behind the last of them.
            assertEquals(track.getChildren().indexOf(track.outsideChip()) + 1, at, "after Outside the task");
            assertTrue(track.getChildren().indexOf(track.chip(AdeShipTrack.Step.REVIEW)) < at, "after Review");
            assertEquals(
                    track.getChildren().indexOf(track.chip(AdeShipTrack.Step.COMMITTED)) - 1, at, "before Committed");
            assertEquals(AdeShipTrack.Step.REVIEW, track.step(), "a warning, not a step: Commit is still next (D6)");

            javafx.scene.control.ContextMenu menu = track.leftMenu();
            List<javafx.scene.control.MenuItem> rows = menu.getItems();
            assertEquals(4, rows.size(), "two rows, a separator, Ask the Agent");
            assertEquals(
                    "TODO · src/App.java:12 · // TODO handle null", rows.get(0).getText());
            assertEquals(
                    "it.skip( · test/app.test.js:3 · it.skip('adds', () => {",
                    rows.get(1).getText());
            assertEquals(tr("ade.track.leftBehind.ask"), rows.get(3).getText());
            rows.get(1).fire();
            assertEquals(List.of(skip), host.opened, "a row opens the Diff pane at its hunk");
            rows.get(3).fire();
            assertEquals(List.of(AdeLeftBehind.prompt(List.of(todo, skip), folder)), host.drafted, "drafted only");
            assertTrue(host.ran.isEmpty(), "no command ran: nothing was committed or sent");

            StackPane narrow = laidOut(header, 560);
            assertTrue(track.compact());
            assertFalse(track.leftChip().isVisible(), "narrow: the current step's chip alone");
            assertTrue(track.getBoundsInParent().getMaxX() <= narrow.getWidth());
            laidOut(header, 1400);
            assertTrue(track.leftChip().isVisible(), "wide again");

            host.uncommitted = 0;
            header.refresh();
            assertEquals(AdeShipTrack.Step.COMMITTED, track.step(), "Left behind never stops a commit (D6)");
            assertTrue(track.leftChip().isVisible(), "still said after the commit");

            host.files = 0;
            host.left = List.of(todo);
            int reads = host.leftReads;
            header.refresh();
            assertEquals(reads, host.leftReads, "nothing changed against the base: no scan");
            assertFalse(track.leftChip().isVisible());

            host.files = 2;
            header.show(
                    SessionRecord.create("claude", "/p/shop", "In the project", 1L)
                            .withStatus(SessionRecord.Status.DONE),
                    Path.of("/p/shop"));
            header.refresh();
            assertFalse(track.leftChip().isVisible(), "no track, no Left behind");
            assertEquals(reads, host.leftReads, "a project-folder session is not scanned");
        });
    }

    /** The window's Left behind works the list out of the header's reading off the FX thread, and hands it back on it. */
    @Test
    void theHostsLeftBehindReadsTheBranchDiffOffTheFxThread() throws Exception {
        GitChanges.Result branch = new GitChanges.Result(GitChanges.parse("""
                        diff --git a/src/App.java b/src/App.java
                        --- a/src/App.java
                        +++ b/src/App.java
                        @@ -1 +1,2 @@
                         class App {}
                        +// TODO later
                        """), false, "");
        java.util.concurrent.CompletableFuture<List<AdeLeftBehind.Item>> got =
                new java.util.concurrent.CompletableFuture<>();
        java.util.concurrent.atomic.AtomicBoolean onFx = new java.util.concurrent.atomic.AtomicBoolean();
        AdeSessionHeader.Host window = new AdeSessionHeader.Host() { // the default: the window's own
                    @Override
                    public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
                        done.accept(GitChanges.Result.UNAVAILABLE);
                    }

                    @Override
                    public void branchOf(Path folder, Consumer<String> done) {
                        done.accept("");
                    }

                    @Override
                    public void run(String id) {}
                };
        FxTestSupport.runOnFx(() -> window.leftBehind(Path.of("/w"), branch, items -> {
            onFx.set(javafx.application.Platform.isFxApplicationThread());
            got.complete(items);
        }));
        List<AdeLeftBehind.Item> items = got.get(20, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(1, items.size());
        assertEquals(Path.of("/w/src/App.java"), items.get(0).file());
        assertEquals(2, items.get(0).line());
        assertTrue(onFx.get(), "handed back on the FX thread");
    }

    /** The Commit question and todo_scan wait for the window's Git off the FX thread, and never on it. */
    @Test
    void awaitAsksTheReaderOnTheFxThreadAndRefusesToWaitOnIt() throws Exception {
        java.util.concurrent.atomic.AtomicReference<GitService.ChangesBase> asked =
                new java.util.concurrent.atomic.AtomicReference<>();
        AdeLeftBehind.Reader reader = (folder, base, done) -> {
            assertTrue(javafx.application.Platform.isFxApplicationThread(), "the window's Git is asked on FX");
            asked.set(base);
            done.accept(new GitChanges.Result(
                    List.of(GitChanges.untracked("t.py", "@pytest.mark.skip\n", false)), false, ""));
        };
        List<AdeLeftBehind.Item> items = AdeLeftBehind.await(reader, Path.of("/w"), GitService.ChangesBase.HEAD);
        assertEquals("@pytest.mark.skip", items.get(0).marker());
        assertEquals(GitService.ChangesBase.HEAD, asked.get());
        assertEquals(
                List.of(),
                AdeLeftBehind.await(
                        (folder, base, done) -> {
                            throw new IllegalStateException("no Git");
                        },
                        Path.of("/w"),
                        GitService.ChangesBase.HEAD),
                "a reader that fails: nothing left behind");
        FxTestSupport.runOnFx(() -> org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> AdeLeftBehind.await(reader, Path.of("/w"), GitService.ChangesBase.HEAD),
                "waiting on the FX thread would wait forever"));
    }

    @Test
    void leftBehindsMenuCountsWhatItDoesNotList() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeShipTrack track = new AdeShipTrack(id -> {});
            List<AdeLeftBehind.Item> many = new ArrayList<>();
            for (int i = 1; i <= AdeShipTrack.MENU_ROWS + 3; i++) {
                many.add(new AdeLeftBehind.Item(Path.of("/w/A.java"), i, 1, "TODO", "// TODO " + i));
            }
            track.leftBehind(many, Path.of("/w"));
            List<javafx.scene.control.MenuItem> rows = track.leftMenu().getItems();
            assertEquals(AdeShipTrack.MENU_ROWS + 3, rows.size(), "the rows, the count, a separator, Ask the Agent");
            javafx.scene.control.MenuItem more = rows.get(AdeShipTrack.MENU_ROWS);
            assertEquals(tr("ade.track.leftBehind.more", 3), more.getText());
            assertTrue(com.editora.editor.RowReasons.isPlaceholder(more), "a label, not a row that cannot run");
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

    /**
     * Outside the task (H8) and Left behind (T8) came in on two branches at the same place: both show at once, Outside
     * the task first, then Left behind, then Committed, and the full width counts both.
     */
    @Test
    void outsideTheTaskAndLeftBehindShowTogetherBeforeCommitted() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeShipTrack track = new AdeShipTrack(command -> {});
            new Scene(new StackPane(track), 1400, 80);
            track.show(AdeShipTrack.Step.REVIEW);
            double bare = track.fullWidth();
            track.outside(List.of(new AdeOutsideTask.Item(
                    "pom.xml",
                    List.of(AdeOutsideTask.Reason.CONFIG),
                    "",
                    new GitChanges.FileDiff("pom.xml", 'M', List.of(), List.of(), 1, 0, false, false))));
            track.leftBehind(
                    List.of(new AdeLeftBehind.Item(Path.of("/w/A.java"), 3, 4, "TODO", "// TODO")), Path.of("/w"));

            assertTrue(track.outsideChip().isVisible());
            assertTrue(track.leftChip().isVisible());
            List<javafx.scene.Node> kids = track.getChildren();
            int review = kids.indexOf(track.chip(AdeShipTrack.Step.REVIEW));
            assertEquals(review + 1, kids.indexOf(track.outsideChip()));
            assertEquals(review + 2, kids.indexOf(track.leftChip()));
            assertEquals(review + 3, kids.indexOf(track.chip(AdeShipTrack.Step.COMMITTED)));
            track.applyCss();
            assertTrue(
                    track.fullWidth()
                            > bare
                                    + track.outsideChip().prefWidth(-1)
                                    + track.leftChip().prefWidth(-1)
                                    - 1,
                    "the full width counts both warnings");

            track.outside(List.of());
            assertFalse(track.outsideChip().isVisible(), "each hides on its own");
            assertTrue(track.leftChip().isVisible());
        });
    }
}
