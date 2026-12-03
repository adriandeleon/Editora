package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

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
                form.list.getSelectionModel().select(2);
                key(form, KeyCode.D, "d", false); // c dropped
                Button start = startButton(fx.controller.stage.getScene().getRoot());
                assertNotNull(start, "the Start Rebasing button");
                start.fire();
            });
            settle(async, git);

            assertEquals("add a", repo.git("log", "-1", "--format=%s").text().strip());
            assertEquals("2", repo.git("rev-list", "--count", "HEAD").text().strip(), "base, then a with b in it");
            assertTrue(Files.exists(repo.root.resolve("b.txt")));
            assertFalse(Files.exists(repo.root.resolve("c.txt")), "c was dropped");
            assertEquals(
                    "add a\n\nadd b",
                    repo.git("log", "-1", "--format=%B").text().strip(),
                    "the squash kept both");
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
                javafx.scene.control.Label label = FxTestSupport.field(statusBar, "echo");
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
