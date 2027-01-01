package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.git.GitFormat;
import com.editora.git.RebasePlan.Action;
import com.editora.git.RebasePlan.Commit;
import com.editora.git.RebasePlan.Step;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Interactive Rebase form, by its keys, and a rebase run through it on a real repository. */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxTracked.class)
class InteractiveRebaseFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static void key(InteractiveRebaseDialog form, KeyCode code, String text, boolean alt) {
        form.list.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, text, text, code, false, false, alt, false));
    }

    @Test
    void keysSetActionsMoveRowsAndAReworkGetsItsMessage() throws Exception {
        List<Commit> commits = List.of(
                new Commit("a".repeat(40), "add a", "add a"),
                new Commit("b".repeat(40), "add b", "add b"),
                new Commit("c".repeat(40), "add c", "add c"));
        FxTestSupport.runOnFx(() -> {
            InteractiveRebaseDialog form = new InteractiveRebaseDialog(commits);
            assertTrue(form.changesNothing());

            key(form, KeyCode.S, "s", false); // squash the first: nothing above it to squash into
            assertFalse(form.runnable().get());
            key(form, KeyCode.R, "r", false);
            form.message.setText("A, reworded");
            assertTrue(form.runnable().get());

            form.list.getSelectionModel().select(2);
            key(form, KeyCode.UP, "", true); // Alt+Up: c above b
            key(form, KeyCode.DELETE, "", false);
            assertEquals(
                    List.of(
                            new Step(commits.get(0), Action.REWORD, "A, reworded"),
                            new Step(commits.get(2), Action.DROP),
                            new Step(commits.get(1), Action.PICK)),
                    form.steps());
            assertFalse(form.changesNothing());
        });
    }

    /** GIT-10: the message of squashed commits is edited in the form, on the squashed commit or the one it goes into. */
    @Test
    void theMessageOfSquashedCommitsIsEditedTogether() throws Exception {
        List<Commit> commits = List.of(
                new Commit("a".repeat(40), "add a", "add a"),
                new Commit("b".repeat(40), "add b", "add b\n\nwhy b"),
                new Commit("c".repeat(40), "add c", "add c"));
        FxTestSupport.runOnFx(() -> {
            InteractiveRebaseDialog form = new InteractiveRebaseDialog(commits);
            assertTrue(form.message.isDisabled(), "a picked commit keeps its message");
            form.list.getSelectionModel().select(1);
            key(form, KeyCode.S, "s", false);
            assertFalse(form.message.isDisabled());
            assertEquals("add a\n\nadd b\n\nwhy b", form.message.getText(), "both messages, to edit");
            assertEquals(new Step(commits.get(1), Action.SQUASH), form.steps().get(1), "not edited: put together");

            form.message.setText("a with b");
            assertEquals(
                    List.of(
                            new Step(commits.get(0), Action.PICK),
                            new Step(commits.get(1), Action.SQUASH, "a with b"),
                            new Step(commits.get(2), Action.PICK)),
                    form.steps());
            form.list.getSelectionModel().select(0);
            assertEquals("a with b", form.message.getText(), "the commit it goes into has the same message");
            assertFalse(form.message.isDisabled());

            form.list.getSelectionModel().select(2);
            assertTrue(form.message.isDisabled());
            assertEquals("add c", form.message.getText());
            key(form, KeyCode.S, "s", false); // one squashed later adds its message to what was written
            assertEquals("a with b\n\nadd c", form.message.getText());
            assertEquals(
                    List.of(
                            new Step(commits.get(0), Action.PICK),
                            new Step(commits.get(1), Action.SQUASH),
                            new Step(commits.get(2), Action.SQUASH, "a with b\n\nadd c")),
                    form.steps());

            form.message.setText(" ");
            assertFalse(form.runnable().get(), "a commit needs a message");
            form.message.setText("all three");
            assertTrue(form.runnable().get());

            key(form, KeyCode.P, "p", false); // c on its own again, with its own message
            assertEquals("add c", form.message.getText());
            form.list.getSelectionModel().select(1);
            key(form, KeyCode.P, "p", false);
            assertTrue(form.changesNothing(), "nothing squashed: what was written for it is not used");
        });
    }

    /**
     * The rows as the form draws them, and the action box. Both are drawn only once the form is laid out in a scene,
     * as the window's pulse lays it out: here that is done on purpose, so what is read does not hang on a pulse.
     */
    @Test
    void theRowsSayTheirActionAndTheActionBoxSetsIt() throws Exception {
        List<Commit> commits = List.of(
                new Commit("a".repeat(40), "add a", "add a"),
                new Commit("b".repeat(40), "add b", "add b"),
                new Commit("c".repeat(40), "add c", "add c"));
        FxTestSupport.runOnFx(() -> {
            InteractiveRebaseDialog form = new InteractiveRebaseDialog(commits);
            new Scene(form.body(), 640, 480);
            key(form, KeyCode.R, "r", false);
            form.message.setText("A, reworded\n\nwith a body");
            form.list.getSelectionModel().select(1);
            key(form, KeyCode.D, "d", false);
            layOut(form);

            assertEquals(
                    List.of(
                            List.of(
                                    InteractiveRebaseDialog.actionName(Action.REWORD),
                                    GitFormat.shortHash("a".repeat(40)),
                                    "A, reworded"),
                            List.of(
                                    InteractiveRebaseDialog.actionName(Action.DROP),
                                    GitFormat.shortHash("b".repeat(40)),
                                    "add b"),
                            List.of(
                                    InteractiveRebaseDialog.actionName(Action.PICK),
                                    GitFormat.shortHash("c".repeat(40)),
                                    "add c")),
                    List.of(cellLabels(form, 0), cellLabels(form, 1), cellLabels(form, 2)),
                    "each row: its action, its short hash, and its subject (a reword's new first line)");
            assertTrue(cell(form, 1).getStyleClass().contains("danger"), "a dropped commit reads red");
            assertFalse(cell(form, 2).getStyleClass().contains("danger"));
            assertEquals(
                    InteractiveRebaseDialog.actionName(Action.DROP),
                    form.action.getConverter().toString(form.action.getValue()),
                    "the action box names the selected row's action");

            // The action box sets the selected row's action, as its keys do; choosing the action it has is no change.
            form.list.getSelectionModel().select(2);
            form.action.setValue(Action.FIXUP);
            assertEquals(Action.FIXUP, form.steps().get(2).action());
            form.set(Action.FIXUP);
            assertEquals(Action.FIXUP, form.steps().get(2).action());
            layOut(form);
            assertEquals(
                    InteractiveRebaseDialog.actionName(Action.FIXUP),
                    cellLabels(form, 2).get(0));
        });
    }

    private static void layOut(InteractiveRebaseDialog form) {
        form.body().applyCss();
        form.body().layout();
    }

    private static ListCell<?> cell(InteractiveRebaseDialog form, int index) {
        for (Node node : form.list.lookupAll(".list-cell")) {
            if (node instanceof ListCell<?> c && c.getIndex() == index && !c.isEmpty()) {
                return c;
            }
        }
        throw new AssertionError("no cell shows row " + index);
    }

    private static List<String> cellLabels(InteractiveRebaseDialog form, int index) {
        List<String> texts = new ArrayList<>();
        if (cell(form, index).getGraphic() instanceof Parent line) {
            for (Node child : line.getChildrenUnmodifiable()) {
                if (child instanceof Label label) {
                    texts.add(label.getText());
                }
            }
        }
        return texts;
    }

    @Test
    void aRebaseRunThroughTheFormRewritesTheBranch(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        for (String name : List.of("a", "b", "c")) {
            repo.write(name + ".txt", name + "\n");
            repo.commitAll("add " + name);
        }
        String a = repo.git("rev-parse", "HEAD~2").text().strip();
        Path file = repo.root.resolve("base.txt");
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, file);
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, a));
            settle(async, git);
            InteractiveRebaseDialog form = FxTestSupport.callOnFx(() -> windows.rebaseForm);
            assertNotNull(form, "the form was shown");
            FxTestSupport.runOnFx(() -> {
                assertEquals(3, form.rows.size(), "a, b and c: from the chosen commit to the tip");
                form.list.getSelectionModel().select(1);
                key(form, KeyCode.S, "s", false); // b into a
                form.message.setText("a and b\n\nas one");
                form.list.getSelectionModel().select(2);
                key(form, KeyCode.D, "d", false); // c dropped
                Button start = startButton(fx.controller.stage.getScene().getRoot());
                assertNotNull(start, "the Start Rebasing button");
                start.fire();
            });
            settle(async, git);

            assertEquals("2", repo.git("rev-list", "--count", "HEAD").text().strip(), "base, then a with b in it");
            assertTrue(Files.exists(repo.root.resolve("b.txt")));
            assertFalse(Files.exists(repo.root.resolve("c.txt")), "c was dropped");
            assertEquals(
                    "a and b\n\nas one",
                    repo.git("log", "-1", "--format=%B").text().strip(),
                    "the message written for the squash");
        }
    }

    /**
     * Regression (GIT-3): git ends {@code rebase -i --autostash} with success even when applying the carried changes
     * back conflicted, leaving them in the stash and conflict markers in the file; that was said "Rebased
     * interactively". It is said as Merge and Rebase Onto say it.
     */
    @Test
    void carriedChangesThatConflictAreNotASuccess(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        repo.write("f.txt", "a\n");
        repo.commitAll("add a");
        repo.write("f.txt", "b\n");
        repo.commitAll("edit b");
        repo.write("f.txt", "mine, not committed\n"); // carried across; conflicts once b is dropped
        String a = repo.git("rev-parse", "HEAD~1").text().strip();
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, repo.root.resolve("base.txt"));
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, a));
            settle(async, git);
            InteractiveRebaseDialog form = FxTestSupport.callOnFx(() -> windows.rebaseForm);
            assertNotNull(form, "the form was shown");
            FxTestSupport.runOnFx(() -> {
                form.list.getSelectionModel().select(1);
                key(form, KeyCode.D, "d", false); // b dropped
                startButton(fx.controller.stage.getScene().getRoot()).fire();
            });
            settle(async, git);

            assertEquals("add a", repo.git("log", "-1", "--format=%s").text().strip(), "the rebase itself ran");
            assertTrue(repo.git("stash", "list").text().contains("autostash"), "git kept the changes in the stash");
            String echo = FxTestSupport.callOnFx(() -> {
                StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
                Label label = FxTestSupport.field(statusBar, "echo");
                return label.getText();
            });
            assertEquals(
                    tr(
                            "status.git.opAutostashKept",
                            GitCoordinator.operationName(com.editora.git.GitOperation.Kind.REBASE)),
                    echo);
        }
    }

    /**
     * Regression (GIT-5): the size check measured the todo before it was quoted for the shell. A reworded message of
     * backslashes doubles twice on the way to {@code -c sequence.editor=…}: a todo under the limit became an argument
     * over Linux's 128 KiB, and the rebase failed to start instead of saying it is too long.
     */
    @Test
    void aPlanTooLongOnceQuotedIsRefusedBeforeGitRuns(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        repo.write("a.txt", "a\n");
        repo.commitAll("add a");
        String a = repo.git("rev-parse", "HEAD").text().strip();
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, repo.root.resolve("base.txt"));
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, a));
            settle(async, git);
            InteractiveRebaseDialog form = FxTestSupport.callOnFx(() -> windows.rebaseForm);
            assertNotNull(form, "the form was shown");
            String message = "reworded " + "\\".repeat(45_000);
            FxTestSupport.runOnFx(() -> {
                key(form, KeyCode.R, "r", false);
                form.message.setText(message);
                assertTrue(
                        com.editora.git.RebasePlan.todo(form.steps()).length() < com.editora.git.RebasePlan.MAX_TODO,
                        "the todo itself is under the limit");
                startButton(fx.controller.stage.getScene().getRoot()).fire();
            });
            settle(async, git);

            assertEquals(a, repo.git("rev-parse", "HEAD").text().strip(), "nothing was rewritten");
            String echo = FxTestSupport.callOnFx(() -> {
                StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
                Label label = FxTestSupport.field(statusBar, "echo");
                return label.getText();
            });
            assertEquals(tr("status.git.rebasePlan.tooLong"), echo);
        }
    }

    /**
     * Regression (GIT-11): the picker offered the branch's last 100 commits, merges and the commits behind them
     * included, and each of those was refused only once picked. It offers the commits back to the newest merge.
     */
    @Test
    void thePickerOffersOnlyTheCommitsAfterTheNewestMerge(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        repo.git("checkout", "-q", "-b", "side");
        repo.write("s.txt", "s\n");
        repo.commitAll("side only");
        repo.git("checkout", "-q", "main");
        repo.write("m.txt", "m\n");
        repo.commitAll("main before the merge");
        repo.git("merge", "-q", "--no-ff", "side", "-m", "merge side");
        repo.write("a.txt", "a\n");
        repo.commitAll("add a");
        repo.write("b.txt", "b\n");
        repo.commitAll("add b");
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, repo.root.resolve("base.txt"));
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(windows::chooseInteractiveRebase);
            settle(async, git);
            List<String> offered = FxTestSupport.callOnFx(
                    () -> windows.rebaseChoices.stream().map(c -> c.subject()).toList());
            assertEquals(List.of("add b", "add a"), offered, "neither the merge nor a commit behind it");
        }
    }

    /**
     * Regression (GIT-10): the form rewrote commits the upstream already has without a word. It says how many of them
     * are pushed; with no upstream, or none pushed, it says nothing.
     */
    @Test
    void theFormSaysWhenCommitsAreAlreadyPushed(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        for (String name : List.of("a", "b", "c")) {
            repo.write(name + ".txt", name + "\n");
            repo.commitAll("add " + name);
        }
        String a = repo.git("rev-parse", "HEAD~2").text().strip();
        String c = repo.git("rev-parse", "HEAD").text().strip();
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, repo.root.resolve("base.txt"));
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, a));
            settle(async, git);
            InteractiveRebaseDialog none = FxTestSupport.callOnFx(() -> windows.rebaseForm);
            assertNotNull(none, "the form was shown");
            assertFalse(
                    FxTestSupport.callOnFx(() -> none.body().getChildren().contains(none.pushedWarning)),
                    "no upstream: nothing to warn of");

            repo.git("branch", "published", "HEAD~1"); // a and b are on the upstream, c is not
            repo.git("branch", "-q", "--set-upstream-to=published");
            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, a));
            settle(async, git);
            InteractiveRebaseDialog form = FxTestSupport.callOnFx(() -> windows.rebaseForm);
            assertNotNull(form);
            assertTrue(form != none, "a new form");
            assertTrue(FxTestSupport.callOnFx(() -> form.body().getChildren().contains(form.pushedWarning)));
            assertEquals(tr("dialog.rebase.pushed", 2), FxTestSupport.callOnFx(() -> form.pushedWarning.getText()));
            assertEquals(c, repo.git("rev-parse", "HEAD").text().strip(), "showing the form rewrote nothing");
        }
    }

    @Test
    void aCommitNotOnTheBranchIsRefused(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        repo.git("checkout", "-q", "-b", "side");
        repo.write("s.txt", "s\n");
        repo.commitAll("side only");
        String side = repo.git("rev-parse", "HEAD").text().strip();
        repo.git("checkout", "-q", "main");
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            GitLogReloadFxTest.open(fx.controller, repo.root.resolve("base.txt"));
            GitCoordinator git = GitLogReloadFxTest.applyRepo(fx, repo.root);
            GitWindowCoordinator windows = FxTestSupport.field(fx.controller, "gitWindows");

            FxTestSupport.runOnFx(() -> windows.interactiveRebaseIn(repo.root, side));
            settle(async, git);
            assertEquals(null, FxTestSupport.callOnFx(() -> windows.rebaseForm));
            String echo = FxTestSupport.callOnFx(() -> {
                StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
                Label label = FxTestSupport.field(statusBar, "echo");
                return label.getText();
            });
            assertEquals(tr("status.git.rebasePlan.notOnBranch"), echo);
        }
    }

    private static void settle(AsyncTestScope async, GitCoordinator git) throws Exception {
        for (int round = 0; round < 3; round++) {
            OffFxTracked.awaitIdle();
            for (String lane : List.of("exec", "networkExec", "historyExec")) {
                ExecutorService worker = FxTestSupport.field(git.service(), lane);
                async.awaitWorker(worker);
                async.awaitFx();
            }
        }
    }

    private static Button startButton(Node node) {
        if (node instanceof Button b && tr("dialog.rebase.start").equals(b.getText())) {
            return b;
        }
        if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Button found = startButton(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
