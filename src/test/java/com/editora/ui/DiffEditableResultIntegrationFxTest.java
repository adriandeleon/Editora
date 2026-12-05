package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import javafx.scene.control.Button;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import com.editora.editor.EditorBuffer;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DiffEditableResultIntegrationFxTest {

    private FxWindowFixture fx;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        fx.shared.getSettings().setGitSupport(true);
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @Test
    void appliesDraftThroughUndoableBackgroundBufferWithoutSaving() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-result");
        Path file = repo.resolve("sample.txt");
        Files.writeString(file, "base\n");
        git(repo, "init", "-q");
        git(repo, "add", "sample.txt");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        Files.writeString(file, "working\n");

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        Object ops = FxTestSupport.field(diff, "ops");
        int previousPanes = paneCount(ops);
        // The window's own Git state and the diff in one FX turn: a refresh landing between them replaced the injected
        // repository, and the diff opened nothing ("a new diff pane" timed out on macOS CI).
        FxTestSupport.runOnFx(() -> {
            applyStateNow(git, repo(repo));
            FxTestSupport.call(diff, "diffPathVsHead", new Class<?>[] {Path.class}, file);
        });

        DiffViewerPane pane = awaitPaneAfter(ops, previousPanes);
        assertNotNull(pane);
        FxTestSupport.runOnFx(() -> {
            pane.toggleResultEditing();
            CodeArea result = FxTestSupport.field(pane, "resultArea");
            result.replaceText("draft\n");
            ((Button) FxTestSupport.field(pane, "applyResultButton")).fire();
        });

        EditorBuffer buffer = awaitBuffer(ops, file);
        assertNotNull(buffer, "applying the result should open the target in a background editor buffer");
        assertEquals("draft\n", FxTestSupport.callOnFx(buffer::text));
        assertEquals("working\n", Files.readString(file), "Apply Result must not save implicitly");

        FxTestSupport.runOnFx(() -> ((Button) FxTestSupport.field(pane, "undoButton")).fire());
        assertEquals("working\n", FxTestSupport.callOnFx(buffer::text));
    }

    @Test
    void rejectsDraftWhenTheLocalFileChangedAfterTheDiffOpened() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-result-stale");
        Path file = repo.resolve("sample.txt");
        Files.writeString(file, "base\n");
        git(repo, "init", "-q");
        git(repo, "add", "sample.txt");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        Files.writeString(file, "working\n");

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        Object ops = FxTestSupport.field(diff, "ops");
        int previousPanes = paneCount(ops);
        // The window's own Git state and the diff in one FX turn: a refresh landing between them replaced the injected
        // repository, and the diff opened nothing ("a new diff pane" timed out on macOS CI).
        FxTestSupport.runOnFx(() -> {
            applyStateNow(git, repo(repo));
            FxTestSupport.call(diff, "diffPathVsHead", new Class<?>[] {Path.class}, file);
        });

        DiffViewerPane pane = awaitPaneAfter(ops, previousPanes);
        assertNotNull(pane);
        FxTestSupport.runOnFx(() -> {
            pane.toggleResultEditing();
            ((CodeArea) FxTestSupport.field(pane, "resultArea")).replaceText("draft\n");
        });
        Files.writeString(file, "external\n");
        FxTestSupport.runOnFx(() -> ((Button) FxTestSupport.field(pane, "applyResultButton")).fire());
        awaitApplySettled(pane);

        assertEquals("external\n", Files.readString(file));
        assertTrue(pane.hasDirtyResult(), "a rejected draft must remain available to the user");
        EditorBuffer buffer = FxTestSupport.callOnFx(
                () -> (EditorBuffer) FxTestSupport.call(ops, "openBufferFor", new Class<?>[] {Path.class}, file));
        assertEquals(null, buffer, "stale rejection must happen before opening or mutating an editor buffer");
    }

    @Test
    void gitFolderReviewKeepsEachWorkingFileEditable() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-folder-editable");
        Path folder = Files.createDirectories(repo.resolve("src"));
        Path file = folder.resolve("sample.txt");
        Files.writeString(file, "base\n");
        git(repo, "init", "-q");
        git(repo, "add", "src/sample.txt");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        Files.writeString(file, "working\n");

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        // The window's own Git state and the diff in one FX turn: a refresh landing between them replaced the injected
        // repository, and the diff opened nothing ("a new diff pane" timed out on macOS CI).
        FxTestSupport.runOnFx(() -> {
            applyStateNow(git, repo(repo));
            FxTestSupport.call(diff, "diffPathVsHead", new Class<?>[] {Path.class}, folder);
        });

        DiffViewerPane pane = awaitGitFolderPane();
        assertEquals(DiffViewerPane.EditableSide.RIGHT, pane.editableSide());
        assertTrue(((Button) FxTestSupport.field(pane, "applyAllButton")).isVisible());
    }

    @Test
    void gitHistoryRevisionCanApplyChangesToTheWorkingFile() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-history-editable");
        Path file = repo.resolve("sample.txt");
        Files.writeString(file, "committed\n");
        git(repo, "init", "-q");
        git(repo, "add", "sample.txt");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        Files.writeString(file, "working\n");

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        Object ops = FxTestSupport.field(diff, "ops");
        int previousPanes = paneCount(ops);
        // The window's own Git state and the diff in one FX turn: a refresh landing between them replaced the injected
        // repository, and the diff opened nothing ("a new diff pane" timed out on macOS CI).
        FxTestSupport.runOnFx(() -> {
            applyStateNow(git, repo(repo));
            FxTestSupport.call(
                    diff,
                    "diffCommitFileVsWorking",
                    new Class<?>[] {String.class, String.class, Path.class},
                    "HEAD",
                    "sample.txt",
                    file);
        });

        DiffViewerPane pane = awaitPaneAfter(ops, previousPanes);
        assertNotNull(pane);
        assertEquals(DiffViewerPane.EditableSide.RIGHT, pane.editableSide());
        assertTrue(pane.matchesEditableText("working\n"));
        assertTrue(((Button) FxTestSupport.field(pane, "applyAllButton")).isVisible());

        FxTestSupport.runOnFx(() -> FxTestSupport.call(pane, "applyBlock", new Class<?>[] {int.class}, 0));
        awaitApplySettled(pane);
        EditorBuffer buffer = awaitBuffer(ops, file);
        assertNotNull(buffer, "applying a history hunk should open the working file in a background buffer");
        // The buffer is listed as soon as its background open lands; the hunk's text replaces the loaded text after
        // that (worked out off the FX thread), so the replacement is waited for before the text is compared.
        EventuallyFx.untilOnFx(
                "the hunk replaces the loaded text", Await.DEFAULT_TIMEOUT, () -> !"working\n".equals(buffer.text()));
        assertEquals("committed\n", FxTestSupport.callOnFx(buffer::text));
        assertEquals("working\n", Files.readString(file), "history hunk apply must not save implicitly");
    }

    private DiffViewerPane awaitGitFolderPane() throws Exception {
        TabPane tabs = FxTestSupport.field(fx.controller, "tabPane");
        return EventuallyFx.valueOnFx("the Git folder diff to load", Duration.ofSeconds(10), () -> {
            for (int i = tabs.getTabs().size() - 1; i >= 0; i--) {
                Tab tab = tabs.getTabs().get(i);
                if (tab.getUserData() instanceof DirectoryReviewPane review && review.activePane() != null) {
                    return review.activePane();
                }
            }
            return null;
        });
    }

    /** FX thread: makes {@code state} the window's Git state. */
    private static void applyStateNow(Object git, GitService.RepoState state) {
        FxTestSupport.call(git, "applyState", new Class<?>[] {GitService.RepoState.class}, state);
    }

    private static GitService.RepoState repo(Path root) {
        return new GitService.RepoState(root, new GitStatus(true, "main", null, 0, 0, List.of()), Map.of(), Map.of());
    }

    private static int paneCount(Object ops) throws Exception {
        return FxTestSupport.callOnFx(
                () -> ((List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {})).size());
    }

    private static EditorBuffer awaitBuffer(Object ops, Path file) throws Exception {
        Callable<EditorBuffer> open =
                () -> (EditorBuffer) FxTestSupport.call(ops, "openBufferFor", new Class<?>[] {Path.class}, file);
        EventuallyFx.until("the buffer of " + file.getFileName(), () -> FxTestSupport.callOnFx(open) != null);
        return FxTestSupport.callOnFx(open);
    }

    private static void awaitApplySettled(DiffViewerPane pane) throws Exception {
        EventuallyFx.untilOnFx(
                "diff apply did not complete",
                Await.DEFAULT_TIMEOUT,
                () -> !FxTestSupport.<Boolean>field(pane, "applyPending"));
    }

    private DiffViewerPane awaitPaneAfter(Object ops, int previousPanes) throws Exception {
        Callable<DiffViewerPane> newest = () -> {
            List<?> panes = (List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {});
            return panes.size() <= previousPanes ? null : (DiffViewerPane) panes.get(panes.size() - 1);
        };
        try {
            EventuallyFx.until("a new diff pane", () -> FxTestSupport.callOnFx(newest) != null);
        } catch (AssertionError e) {
            throw new AssertionError(e.getMessage() + "; the window said: " + SaveDecisionsFxTest.lastMessage(fx), e);
        }
        return FxTestSupport.callOnFx(newest);
    }

    private static void git(Path dir, String... args) throws Exception {
        String[] command = new String[args.length + 1];
        command[0] = "git";
        System.arraycopy(args, 0, command, 1, args.length);
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new IllegalStateException(output);
        }
    }
}
