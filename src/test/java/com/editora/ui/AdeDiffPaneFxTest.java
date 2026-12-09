package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.FakeAcpAgent;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.git.GitChanges;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's Diff pane (docs/ade-side-panes.md, "The Diff pane"): a chat's agent changes hunk by hunk, Keep and Undo
 * of one hunk with K and U, Alt+↓ / Alt+↑ between hunks, Enter opening the line in the IDE, a worktree's branch
 * against its base, and no reading at all while the pane is hidden.
 */
@Tag("fx")
class AdeDiffPaneFxTest {

    private static final String BEFORE = "one\ntwo\nthree\nfour\nfive\nsix\nseven\neight\n";
    private static final String NOW = "one\nTWO\nthree\nfour\nfive\nsix\nseven\neight\nnine\n";

    @TempDir
    Path dir;

    private AgentCoordinator coordinator;
    private AgentSession session;
    private FakeHost host;
    private Path file;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void chatThatChangedAFile() throws Exception {
        Host stub = new Host();
        stub.settings.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        coordinator = new AgentCoordinator(stub, new AgentPermissionFxTest.Ops());
        session = FxTestSupport.callOnFx(coordinator::startSession);
        file = Files.writeString(dir.resolve("a.txt"), BEFORE);
        FxTestSupport.runOnFx(session::beginTurn);
        session.readTextFile(file.toString(), null, null);
        session.writeTextFile(file.toString(), NOW);
        assertNotNull(FxTestSupport.callOnFx(session::endTurn));
        host = new FakeHost();
    }

    @AfterEach
    void end() throws Exception {
        FxTestSupport.runOnFx(coordinator::shutdown);
    }

    private AdePane.Context context(@Nullable SessionRecord record) {
        return new AdePane.Context(session.transcript(), dir, session, record);
    }

    /** A pane on screen (in a scene of its own) following the chat. FX thread. */
    private AdeDiffPane shownPane(@Nullable SessionRecord record) {
        AdeDiffPane pane = new AdeDiffPane(host);
        new Scene(pane.view(), 480, 640);
        pane.followChat(context(record));
        return pane;
    }

    private static void press(AdeDiffPane pane, KeyCode code, boolean alt) {
        pane.list().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, alt, false));
    }

    private static int hunks(AdeDiffPane pane) {
        return (int) pane.rows().stream()
                .filter(r -> r instanceof AdeDiffPane.HunkRow)
                .count();
    }

    @Test
    void theAgentsChangesAreListedFileByFileAndHunkByHunk() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the file's two hunks listed");
        FxTestSupport.runOnFx(() -> {
            List<AdeDiffPane.Row> rows = pane.rows();
            AdeDiffPane.FileRow head = assertInstanceOf(AdeDiffPane.FileRow.class, rows.get(0));
            assertEquals("a.txt", head.name());
            assertEquals(2, head.added());
            assertEquals(1, head.removed());
            assertEquals(tr("ade.diff.turn", "1"), head.detail());
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scopeBox().getValue().kind());
            assertEquals(2, pane.scopeBox().getItems().size(), "agent changes, then turn 1");
            assertEquals(
                    AdeDiffPane.Kind.TURN, pane.scopeBox().getItems().get(1).kind());
        });
    }

    @Test
    void altDownMovesBetweenHunksUnderAKeymapThatBindsItToMoveLine() throws Exception {
        // Through the window's key dispatcher, not straight at the list: these keymaps bind Alt+Down to Move Line
        // Down, and the dispatcher used to take it before the list saw it (ADE screenshot run, 2026-12-09).
        for (String name : List.of("cua", "vscode", "sublime")) {
            AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
            FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
            FxTestSupport.runOnFx(() -> {
                List<String> ran = new ArrayList<>();
                KeymapManager keymap = new KeymapManager();
                keymap.loadNamed(name);
                CommandRegistry registry = new CommandRegistry();
                for (String chord : List.of("M-down", "M-up")) {
                    String id = keymap.commandFor(chord);
                    assertNotNull(id, name + " binds " + chord);
                    registry.register(Command.of(id, id, () -> ran.add(id)));
                }
                new KeyDispatcher(registry, keymap, text -> {})
                        .install(pane.list().getScene());
                pane.list().getSelectionModel().clearSelection();

                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, true, false));
                assertInstanceOf(
                        AdeDiffPane.HunkRow.class,
                        pane.list().getSelectionModel().getSelectedItem(),
                        name + ": Alt+Down selects the first hunk");
                int first = pane.list().getSelectionModel().getSelectedIndex();
                javafx.event.Event.fireEvent(
                        pane.list(),
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, true, false));
                assertTrue(pane.list().getSelectionModel().getSelectedIndex() > first, name + ": then the next");
                javafx.event.Event.fireEvent(
                        pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, true, false));
                assertEquals(first, pane.list().getSelectionModel().getSelectedIndex(), name + ": Alt+Up goes back");
                assertEquals(List.of(), ran, name + ": the keymap's Move Line never ran");
            });
        }
    }

    @Test
    void eachRowIsDrawnAndSpokenWithItsCountsAndKeys() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.view().applyCss();
            pane.view().layout();
            List<String> spoken = new ArrayList<>();
            for (javafx.scene.Node n : pane.list().lookupAll(".list-cell")) {
                if (n instanceof javafx.scene.control.ListCell<?> cell && !cell.isEmpty()) {
                    spoken.add(cell.getAccessibleText());
                }
            }
            List<AdeDiffPane.Row> rows = pane.rows();
            assertTrue(spoken.contains(AdeDiffPane.spoken((AdeDiffPane.FileRow) rows.get(0))), spoken.toString());
            assertTrue(spoken.contains(AdeDiffPane.spoken((AdeDiffPane.HunkRow) rows.get(1))), spoken.toString());
            assertEquals(
                    tr("ade.diff.hunkSpoken", "a.txt", 2, 1, 1), AdeDiffPane.spoken((AdeDiffPane.HunkRow) rows.get(1)));
            assertTrue(
                    pane.list().lookupAll(".agent-diff-line").size() >= 3, "the hunks' lines, as the panel draws them");
            assertEquals(tr("ade.diff.summary", 1, 2), AdeDiffPane.summaryOf(rows));
        });
    }

    @Test
    void aTurnsReviewShowsThatTurnAndTheCommandsActOnTheShownPane() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.register(registry, () -> pane);
            pane.review(1);
            assertEquals(AdeDiffPane.Kind.TURN, pane.scopeBox().getValue().kind());
            assertEquals(1, pane.scopeBox().getValue().turn());
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "turn 1's hunks");
        FxTestSupport.runOnFx(() -> {
            registry.run(AdeDiffPane.NEXT_HUNK);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex());
            registry.run(AdeDiffPane.PREVIOUS_HUNK);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "wraps back to the last hunk");
            registry.run(AdeDiffPane.OPEN_IN_IDE);
            assertEquals(List.of(file + ":9"), host.opened);
            pane.list().getSelectionModel().clearSelection();
            registry.run(AdeDiffPane.KEEP_HUNK);
            assertEquals(tr("ade.diff.noHunk"), host.said, "no hunk selected: it says so");
            registry.run(AdeDiffPane.UNDO_HUNK);
            assertEquals(tr("ade.diff.noHunk"), host.said);
            registry.run(AdeDiffPane.REFRESH);
            pane.review(null);
            assertEquals(AdeDiffPane.Kind.AGENT, pane.scopeBox().getValue().kind());
            pane.followChat(null);
            assertEquals(tr("ade.diff.noSession"), pane.placeholderText());
            assertTrue(pane.rows().isEmpty());
        });
    }

    @Test
    void altArrowsWalkTheHunksAndEnterOpensTheLineInTheIde() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            press(pane, KeyCode.DOWN, true);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex(), "the first hunk");
            press(pane, KeyCode.DOWN, true);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "the second hunk");
            press(pane, KeyCode.DOWN, true);
            assertEquals(1, pane.list().getSelectionModel().getSelectedIndex(), "wraps past the file's head");
            press(pane, KeyCode.UP, true);
            assertEquals(2, pane.list().getSelectionModel().getSelectedIndex(), "and back");
            press(pane, KeyCode.ENTER, false);
            assertEquals(List.of(file + ":9"), host.opened, "the hunk's first changed line");
            pane.list().getSelectionModel().select(0);
            press(pane, KeyCode.ENTER, false);
            assertEquals(file + ":1", host.opened.get(1), "a file's head opens the file");
        });
    }

    @Test
    void kKeepsOneHunkAndLeavesTheOtherToReview() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.K, false);
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the kept hunk leaves the list");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane.HunkRow left = (AdeDiffPane.HunkRow) pane.rows().get(1);
            assertEquals(9, left.hunk().firstLine(), "the hunk adding nine is left");
            assertEquals(1, left.hunk().added());
            AgentChangeSets changes = session.changes();
            assertNotNull(changes);
            assertEquals(BEFORE.replace("two", "TWO"), changes.sinceReview().get(file), "kept into the review");
        });
        assertEquals(NOW, Files.readString(file), "Keep changes no file");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.K, false);
        });
        FxTestSupport.awaitFxCondition(() -> pane.rows().isEmpty(), "all kept");
        FxTestSupport.runOnFx(() -> assertEquals(tr("ade.diff.allKept"), pane.placeholderText()));
    }

    @Test
    void uUndoesOneHunkInTheFileAndOffersItBack() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(2);
            press(pane, KeyCode.U, false);
        });
        FxTestSupport.awaitFxCondition(() -> host.action != null, "the undo to finish");
        assertEquals(BEFORE.replace("two", "TWO"), Files.readString(file), "only that hunk's lines went back");
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the undone hunk leaves the list");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.undone", "a.txt"), host.said);
            assertEquals(tr("ade.undo"), host.actionText);
            host.action.run(); // the echo area's Undo
        });
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunk back in the list");
        assertEquals(NOW, Files.readString(file), "the undo is undone");
    }

    @Test
    void aHunkTheFileNoLongerHasIsNotUndone() throws Exception {
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(null));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "the hunks listed");
        Files.writeString(file, "rewritten\n"); // changed under the pane since it read
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            press(pane, KeyCode.U, false);
        });
        FxTestSupport.awaitFxCondition(
                () -> tr("ade.diff.changedSince", "a.txt").equals(host.said), "the pane says why");
        assertEquals("rewritten\n", Files.readString(file), "left as it is");
    }

    @Test
    void aWorktreeChatsBranchIsComparedWithItsBaseAndKFoldsAHunk() throws Exception {
        host.result = new GitChanges.Result(GitChanges.parse("""
                        diff --git a/a.txt b/a.txt
                        --- a/a.txt
                        +++ b/a.txt
                        @@ -1,3 +1,3 @@
                         one
                        -two
                        +TWO
                         three
                        """), false, "");
        SessionRecord record =
                SessionRecord.create("claude", dir.toString(), "x", 1L).withWorktree(dir.toString(), "agent/x", "main");
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> shownPane(record));
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 1, "the branch's hunk listed");
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdeDiffPane.Kind.BRANCH, pane.scopeBox().getValue().kind(), "a worktree's branch first");
            assertEquals(List.of(dir + "@main"), host.asked);
            press(pane, KeyCode.DOWN, true);
            press(pane, KeyCode.K, false);
            AdeDiffPane.HunkRow row = (AdeDiffPane.HunkRow) pane.rows().get(1);
            assertTrue(row.kept(), "folded as kept");
            press(pane, KeyCode.K, false);
            assertTrue(!((AdeDiffPane.HunkRow) pane.rows().get(1)).kept(), "K again unfolds it");
        });
    }

    @Test
    void aHiddenDiffPaneReadsNothingAndAShownOneFollowsTheChat() throws Exception {
        AdePanes panes = FxTestSupport.callOnFx(() -> new AdePanes(new KeymapManager(), host));
        FxTestSupport.runOnFx(() -> {
            panes.followChat(context(null));
            assertNull(panes.pane("diff"), "not built while hidden");
            panes.show("diff");
        });
        AdeDiffPane pane = FxTestSupport.callOnFx(() -> (AdeDiffPane) panes.pane("diff"));
        assertNotNull(pane);
        FxTestSupport.awaitFxCondition(() -> hunks(pane) == 2, "shown, it reads the chat");
        int read = FxTestSupport.callOnFx(pane::readings);
        FxTestSupport.runOnFx(() -> {
            panes.show(null);
            assertTrue(!pane.listening(), "hidden, it listens to no transcript");
            session.transcript().add(new TranscriptEvent.Busy(false)); // the chat's turn ended
            assertTrue(!pane.settling(), "and so starts no reading");
            assertEquals(read, pane.readings(), "a hidden pane does no work");
        });
        FxTestSupport.runOnFx(() -> {
            panes.show("diff");
            session.transcript().add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.awaitFxCondition(() -> pane.readings() > read + 1, "shown again, it reads as turns end");
    }

    /** The window's side, as the pane sees it. FX thread. */
    private static final class FakeHost implements AdeDiffPane.Host, AdeController.Echo {
        final List<String> opened = new ArrayList<>();
        final List<String> asked = new ArrayList<>();
        GitChanges.Result result = new GitChanges.Result(List.of(), false, "");

        @Nullable
        String said;

        @Nullable
        String actionText;

        @Nullable
        Runnable action;

        @Override
        public void openInIde(Path file, int line) {
            opened.add(file + ":" + line);
        }

        @Override
        public void changes(Path folder, String base, Consumer<GitChanges.Result> done) {
            asked.add(folder + "@" + base);
            done.accept(result);
        }

        @Override
        public AdeController.Echo echo() {
            return this;
        }

        @Override
        public void say(@Nullable String text) {
            said = text;
        }

        @Override
        public void sayWithAction(String text, String actionLabel, Runnable run) {
            said = text;
            actionText = actionLabel;
            action = run;
        }
    }

    private static final class Host extends CoordinatorHostStub {
        final com.editora.config.Settings settings = new com.editora.config.Settings();

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }
    }
}
