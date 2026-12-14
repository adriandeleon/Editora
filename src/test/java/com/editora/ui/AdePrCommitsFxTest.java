package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import com.editora.agent.AcpJson;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The branch's commits in the ADE's PR pane (T10 of docs/ade-ide-tools.md; docs/ade-side-panes.md, "The PR pane"):
 * the list, a commit linked to the turn that made it, a commit from outside the session, the cap, when the pane reads,
 * and Enter opening the commit read-only in review mode's diff.
 */
@Tag("fx")
class AdePrCommitsFxTest {

    private static final Path FOLDER = Path.of("/work/agent-fix");
    private static final long NOW = 1_700_000_000L;

    private static final AdePrCommits.Commit MADE = new AdePrCommits.Commit(
            "1a2b3c4d5e6f7a8b9c0d1a2b3c4d5e6f7a8b9c0d", "1a2b3c4", NOW - 2 * 3600, "Fix the parser");
    private static final AdePrCommits.Commit OUTSIDE = new AdePrCommits.Commit(
            "ffffeeee0000111122223333444455556666aaaa", "ffffeee", NOW - 60, "Bump the version");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private final FakePrHost host = new FakePrHost();

    /** What the window did for the commit rows. */
    private static final class Actions implements AdePrPane.CommitActions {
        final List<Integer> turns = new ArrayList<>();
        final List<String> opened = new ArrayList<>();
        final List<String> said = new ArrayList<>();
        boolean shows = true;

        @Override
        public boolean showTurn(int turn) {
            turns.add(turn);
            return shows;
        }

        @Override
        public void openCommit(Path folder, AdePrCommits.Commit commit) {
            opened.add(folder + " " + commit.hash());
        }

        @Override
        public void say(String text) {
            said.add(text);
        }
    }

    private AdePrWatch watch() {
        return new AdePrWatch(host, () -> true, new AdePrWatch.Events() {
            @Override
            public void adopt(SessionRecord record, int number, com.editora.github.Forge forge) {}

            @Override
            public void merged(SessionRecord record) {}
        });
    }

    private static SessionRecord chat() {
        return SessionRecord.create("claude", "/work/p", "Fix the parser", 1L)
                .withWorktree(FOLDER.toString(), "agent/fix", "main");
    }

    private static AdePr.Branch branch(String head, int ahead) {
        return new AdePr.Branch(null, "agent/fix", "main", ahead, 0, "", 0, "origin", "", head, "main");
    }

    /** A transcript whose turn 2 ran {@code git commit} and printed {@link #MADE}'s short hash. */
    private static TranscriptModel transcript() {
        TranscriptModel m = new TranscriptModel();
        m.add(new TranscriptEvent.UserPrompt("Look at the parser", null, false));
        m.add(new TranscriptEvent.UserPrompt("Fix it and commit", null, false));
        m.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                "t1",
                "git commit -m 'Fix the parser'",
                "execute",
                "completed",
                List.of(),
                "[agent/fix 1a2b3c4] Fix the parser\n 1 file changed, 2 insertions(+)",
                "git commit -m 'Fix the parser'")));
        return m;
    }

    private static Scene show(AdePrPane pane) {
        Scene scene = new Scene(new StackPane(pane.view()), 420, 900);
        pane.view().applyCss();
        pane.view().layout();
        return scene;
    }

    private static String shownText(AdePrPane pane) {
        pane.view().applyCss();
        pane.view().layout();
        StringBuilder out = new StringBuilder();
        pane.view().lookupAll(".label").forEach(n -> {
            if (n instanceof Label l && l.isVisible() && l.getText() != null) {
                out.append(l.getText()).append('\n');
            }
        });
        pane.view().lookupAll(".hyperlink").forEach(n -> {
            if (n instanceof Hyperlink h && h.isVisible()) {
                out.append(h.getText()).append('\n');
            }
        });
        return out.toString();
    }

    @Test
    void theCommitsAheadAreListedNewestFirstWithHashTimeAndWhereTheyCameFrom() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.setNowSeconds(() -> NOW);
            show(pane);
            host.branch = branch("ffffeeee0000111122223333444455556666aaaa", 2);
            host.commits = new AdePrCommits.Read(List.of(OUTSIDE, MADE), false, "");
            pane.follow(transcript());
            w.follow(chat(), FOLDER);

            List<AdePrPane.CommitRow> rows = pane.commitRows();
            assertEquals(
                    List.of(OUTSIDE, MADE),
                    rows.stream().map(AdePrPane.CommitRow::commit).toList());
            assertEquals(AdePrCommits.NONE, rows.get(0).turn(), "made in no turn of this session");
            assertEquals(2, rows.get(1).turn(), "made by turn 2's git commit");
            String text = shownText(pane);
            assertTrue(text.contains(tr("ade.pr.commits.count", 2)), text);
            assertTrue(text.contains("Fix the parser"), text);
            assertTrue(text.contains(tr("ade.pr.commit.meta", "1a2b3c4", tr("blame.hoursAgo", 2))), text);
            assertTrue(text.contains(tr("ade.pr.commit.turn", 2)), text);
            assertTrue(text.contains(tr("ade.pr.commit.notFromSession")), text);
            assertEquals("", pane.commitsMoreText());
            assertTrue(pane.commitSpoken(rows.get(1)).contains(tr("ade.pr.commit.turn", 2)));
            w.dispose();
        });
    }

    @Test
    void theTurnsLinkScrollsTheTranscriptAndAnOutsideCommitSaysItHasNone() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            Actions actions = new Actions();
            pane.setCommitActions(actions);
            show(pane);
            host.branch = branch("h1", 2);
            host.commits = new AdePrCommits.Read(List.of(OUTSIDE, MADE), false, "");
            pane.follow(transcript());
            w.follow(chat(), FOLDER);
            pane.view().applyCss();
            pane.view().layout();

            Hyperlink link = (Hyperlink) pane.view().lookupAll(".ade-pr-commit-turn").stream()
                    .filter(javafx.scene.Node::isVisible)
                    .findFirst()
                    .orElseThrow();
            link.fire();
            assertEquals(List.of(2), actions.turns, "the link scrolls the transcript to turn 2");

            pane.commitsList().getSelectionModel().select(0);
            assertFalse(pane.showCommitTurn(), "a commit from outside has no turn");
            assertEquals(List.of(2), actions.turns);
            assertEquals(List.of(tr("ade.pr.commit.notFromSession.said", "ffffeee")), actions.said);

            actions.shows = false; // the turn was dropped from a long transcript's start
            pane.commitsList().getSelectionModel().select(1);
            assertFalse(pane.showCommitTurn());
            assertEquals(tr("ade.pr.commit.turnGone", 2), actions.said.getLast());
            w.dispose();
        });
    }

    @Test
    void enterOrADoubleClickOpensTheCommitInReviewMode() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            Actions actions = new Actions();
            pane.setCommitActions(actions);
            show(pane);
            host.branch = branch("h1", 2);
            host.commits = new AdePrCommits.Read(List.of(OUTSIDE, MADE), false, "");
            pane.follow(transcript());
            w.follow(chat(), FOLDER);

            assertFalse(pane.openCommit(), "nothing selected");
            pane.commitsList().getSelectionModel().select(1);
            pane.commitsList()
                    .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of(FOLDER + " " + MADE.hash()), actions.opened);
            w.dispose();
        });
    }

    @Test
    void aLongBranchIsCappedAndSaysSo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            show(pane);
            List<AdePrCommits.Commit> many = new ArrayList<>();
            for (int i = 0; i < AdePrCommits.MAX; i++) {
                many.add(new AdePrCommits.Commit(String.format("%040x", i), String.format("%07x", i), NOW, "c" + i));
            }
            host.branch = branch("h1", 450);
            host.commits = new AdePrCommits.Read(many, true, "");
            pane.follow(new TranscriptModel());
            w.follow(chat(), FOLDER);
            assertEquals(AdePrCommits.MAX, pane.commitRows().size());
            assertEquals(tr("ade.pr.commits.more", AdePrCommits.MAX), pane.commitsMoreText());
            w.dispose();
        });
    }

    /** The cost line: one read when the pane shows, one more when the head moves, none while it is hidden. */
    @Test
    void theCommitsAreReadWhenThePaneShowsAndWhenTheHeadMovesNeverWhileHidden() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            host.branch = branch("h1", 1);
            host.commits = new AdePrCommits.Read(List.of(MADE), false, "");
            w.follow(chat(), FOLDER);
            assertEquals(0, pane.commitReads(), "hidden: nothing read");
            assertFalse(host.calls.stream().anyMatch(c -> c.startsWith("commits")), host.calls.toString());

            pane.follow(transcript());
            assertEquals(1, pane.commitReads(), "shown: read once");
            w.refresh();
            assertEquals(1, pane.commitReads(), "the same head: not read again");
            host.branch = branch("h2", 2);
            w.refresh();
            assertEquals(2, pane.commitReads(), "a new head: read again");
            assertTrue(host.calls.contains("commits h2"), host.calls.toString());

            pane.follow(null);
            host.branch = branch("h3", 3);
            w.refresh();
            assertEquals(2, pane.commitReads(), "hidden again: nothing read");
            pane.follow(transcript());
            assertEquals(3, pane.commitReads(), "shown again: read again");

            host.branch = branch("h3", 0);
            w.refresh();
            assertTrue(pane.commitRows().isEmpty(), "nothing ahead of the base: no list");
            assertFalse(pane.commitsList().isVisible());
            w.dispose();
        });
    }

    @Test
    void aFailedReadSaysWhyInTheList() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            show(pane);
            host.branch = branch("h1", 1);
            host.commits = AdePrCommits.Read.failed("fatal: bad revision\nmore");
            pane.follow(new TranscriptModel());
            w.follow(chat(), FOLDER);
            assertTrue(pane.commitRows().isEmpty());
            assertTrue(pane.commitsList().isVisible());
            Label placeholder = (Label) pane.commitsList().getPlaceholder();
            assertNotNull(placeholder);
            assertEquals(tr("ade.pr.commits.failed", "fatal: bad revision"), placeholder.getText());
            w.dispose();
        });
    }

    // --- review mode on one commit ------------------------------------------------------------------------------

    private static final String PATCH = """
            diff --git a/src/A.java b/src/A.java
            index 1111111..2222222 100644
            --- a/src/A.java
            +++ b/src/A.java
            @@ -1,3 +1,3 @@
             class A {
            -  int one;
            +  long one;
             }
            """;

    /** A Diff pane host that answers one commit's diff and keeps what the echo area was told. */
    private static final class DiffHost implements AdeDiffPane.Host {
        final List<String> said = new ArrayList<>();
        final List<String> asked = new ArrayList<>();

        @Override
        public void openInIde(Path file, int line) {}

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            done.accept(GitChanges.merge(List.of(), List.of(), false));
        }

        @Override
        public void commitChanges(Path folder, String hash, Consumer<GitChanges.Result> done) {
            asked.add(folder + " " + hash);
            done.accept(GitChanges.merge(GitChanges.parse(PATCH), List.of(), false));
        }

        @Override
        public AdeWindow.Echo echo() {
            return new AdeWindow.Echo() {
                @Override
                public void say(@Nullable String text) {
                    if (text != null) {
                        said.add(text);
                    }
                }

                @Override
                public void sayWithAction(String text, String action, Runnable run) {
                    said.add(text);
                }

                @Override
                public void error(String text) {
                    said.add(text);
                }
            };
        }
    }

    @Test
    void reviewModeShowsOneCommitReadOnly() throws Exception {
        FxTestSupport.runOnFx(() -> {
            DiffHost diffHost = new DiffHost();
            AdeDiffPane diff = new AdeDiffPane(diffHost, true);
            new Scene(new StackPane(diff.view()), 900, 700);
            diff.followChat(new AdePane.Context(new TranscriptModel(), FOLDER, null, chat()));
            diff.reviewCommit(FOLDER, MADE.hash(), MADE.shortHash(), MADE.subject());

            assertEquals(AdeDiffPane.Kind.COMMIT, diff.scope().kind());
            assertEquals(List.of(FOLDER + " " + MADE.hash()), diffHost.asked);
            List<AdeDiffPane.Row> rows = diff.rowsView();
            assertTrue(
                    rows.getFirst() instanceof AdeDiffPane.FileRow f && f.name().equals("src/A.java"), rows.toString());
            assertTrue(rows.stream().anyMatch(r -> r instanceof AdeDiffPane.HunkRow), rows.toString());
            diff.view().applyCss();
            diff.view().layout();
            assertTrue(diff.view().lookupAll(".label").stream()
                    .anyMatch(n -> n.isVisible()
                            && n instanceof Label l
                            && tr("ade.diff.scope.commit", "1a2b3c4", "Fix the parser")
                                    .equals(l.getText())));
            assertFalse(
                    diff.view().lookupAll(".button").stream()
                            .anyMatch(n -> n.isVisible()
                                    && n instanceof javafx.scene.control.Button b
                                    && tr("ade.diff.undo").equals(b.getText())),
                    "no Undo on a commit's hunk");

            diff.list().getSelectionModel().select(1);
            diff.keepSelected();
            diff.undoSelected();
            diff.toggleReviewed();
            assertEquals(
                    3,
                    diffHost.said.stream()
                            .filter(tr("ade.diff.commitReadOnly")::equals)
                            .count(),
                    diffHost.said.toString());
        });
    }

    // --- the transcript's jump to a turn ------------------------------------------------------------------------

    @Test
    void theTranscriptScrollsToATurnsPromptAndSaysWhenItHasNone() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<javafx.stage.Stage> stages = new ArrayList<>();
        AdeTranscript t = FxTestSupport.callOnFx(() -> {
            for (int i = 1; i <= 3; i++) {
                model.add(new TranscriptEvent.UserPrompt("Prompt " + i, null, false));
                model.add(new TranscriptEvent.AgentText("Reply " + i, TranscriptEvent.UNKNOWN_TIME));
            }
            AdeTranscript view = new AdeTranscript(model, location -> {});
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(new Scene(new StackPane(view), 600, 400));
            stage.show();
            stages.add(stage);
            view.attach();
            return view;
        });
        try {
            FxTestSupport.awaitFxCondition(
                    () -> t.shownEntries().stream().allMatch(e -> e.node != null), "a cell for every entry shown");
            FxTestSupport.runOnFx(() -> {
                assertTrue(t.jumpToTurn(2));
                assertTrue(
                        t.cursor() instanceof AdeTranscriptEntry.Prompt p && p.turn == 2, String.valueOf(t.cursor()));
                assertFalse(t.jumpToTurn(9), "no such turn");
            });
        } finally {
            FxTestSupport.runOnFx(() -> stages.forEach(javafx.stage.Stage::close));
        }
    }
}
