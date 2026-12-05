package com.editora.ui;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import com.editora.editor.EditorBuffer;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Code intelligence on a diff's file side, against a real window and repository: the caret there names the file's
 * own line (filler rows and the other side name none), and acting "from the file" opens it at that place first.
 */
@Tag("fx")
class DiffCodeIntelFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /**
     * The collapse switch is remembered for the next diff, JVM-wide: a test run before this one in the same JVM may
     * have turned it off, and then nothing is folded.
     */
    @BeforeEach
    void collapseByDefault() throws Exception {
        Field remembered = DiffViewerPane.class.getDeclaredField("rememberedCollapseContext");
        remembered.setAccessible(true);
        remembered.setBoolean(null, true);
    }

    private static <T> T onFx(Callable<T> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theFileSideNamesTheFilesLineAndActsFromTheFileThere(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        Path file = repo.write("letters.txt", "a\nb\nc\nd\n");
        repo.commitAll("init");
        repo.write("letters.txt", "a\nnew\nb\nc\nd\n"); // a line added: the left side has a filler row there
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            GitCoordinator git = FxTestSupport.field(fx.controller, "git");
            GitStatus status = new GitStatus(true, "main", null, 0, 0, List.of());
            FxTestSupport.runOnFx(
                    () -> git.applyState(new GitService.RepoState(repo.root, status, Map.of(), Map.of())));
            DiffCoordinator diff = FxTestSupport.field(fx.controller, "diffCoordinator");
            FxTestSupport.runOnFx(() -> diff.diffGitPanelFile("letters.txt", false));
            Await.until(() -> onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane()) != null, "the diff opened");
            DiffViewerPane pane = onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane());
            assertEquals(file.toRealPath(), onFx(pane::localFile).toRealPath());

            assertNull(onFx(() -> fx.controller.diffIntel.at()), "the keyboard is not on the file side yet");
            FocusProbe.untilInWindow(onFx(pane::localArea), "the file side");
            FocusProbe focus = FxTestSupport.callOnFx(() -> {
                var area = pane.localArea();
                FocusProbe asked = FocusProbe.request(area);
                area.moveTo(3, 1); // row 3 of the right side: "c"
                return asked;
            });
            focus.await(() -> pane.localArea().isFocused(), "the file side has the keyboard");
            DiffCodeIntel.At at = onFx(() -> fx.controller.diffIntel.at());
            assertEquals(3, at.line(), "the file's own line (0-based)");
            assertEquals(1, at.column());

            boolean[] ran = {false};
            assertTrue(onFx(() -> fx.controller.diffIntel.fromFile(() -> ran[0] = true)));
            Await.until(() -> ran[0], "the action ran from the file");
            EditorBuffer b =
                    onFx(() -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
            assertEquals(file.toRealPath(), b.getPath().toRealPath());
            assertEquals(3, onFx(() -> b.getArea().getCurrentParagraph()), "at the same line");
            assertEquals(1, onFx(() -> b.getArea().getCaretColumn()));
        } finally {
            fx.dispose();
        }
    }

    @Test
    void theRevisionSidesUnchangedLinesAndTheUnifiedViewNameTheFilesLine(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("letters.txt", "a\nb\nc\nd\n");
        repo.commitAll("init");
        repo.write("letters.txt", "a\nnew\nb\nC\nd\n"); // one line added, one changed
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            GitCoordinator git = FxTestSupport.field(fx.controller, "git");
            GitStatus status = new GitStatus(true, "main", null, 0, 0, List.of());
            FxTestSupport.runOnFx(
                    () -> git.applyState(new GitService.RepoState(repo.root, status, Map.of(), Map.of())));
            DiffCoordinator diff = FxTestSupport.field(fx.controller, "diffCoordinator");
            FxTestSupport.runOnFx(() -> diff.diffGitPanelFile("letters.txt", false));
            Await.until(() -> onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane()) != null, "the diff opened");
            DiffViewerPane pane = onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane());
            Await.until(() -> onFx(() -> FxTestSupport.field(pane, "leftArea") != null), "the sides are built");
            org.fxmisc.richtext.CodeArea left = onFx(() -> FxTestSupport.field(pane, "leftArea"));
            int[] leftNos = onFx(() -> FxTestSupport.field(pane, "leftLineNos"));
            int rowOfB = -1;
            int rowOfC = -1;
            for (int r = 0; r < leftNos.length; r++) {
                if (leftNos[r] == 2) rowOfB = r;
                if (leftNos[r] == 3) rowOfC = r;
            }
            int b = rowOfB;
            int c = rowOfC;
            FocusProbe.untilInWindow(left, "the revision side");
            FocusProbe focus = FxTestSupport.callOnFx(() -> {
                FocusProbe asked = FocusProbe.request(left);
                left.moveTo(b, 0); // "b": unchanged, the file's line 3 (after "new")
                return asked;
            });
            focus.await(left::isFocused, "the revision side has the keyboard");
            DiffCodeIntel.At at = onFx(() -> fx.controller.diffIntel.at());
            assertEquals(2, at.line(), "the file's own line of an unchanged revision line (0-based)");

            FxTestSupport.runOnFx(() -> left.moveTo(c, 0)); // "c": changed, the file has "C" there
            assertNull(onFx(() -> fx.controller.diffIntel.at()));
            assertTrue(onFx(() -> fx.controller.diffIntel.fromFile(() -> {})), "handled: it says so");
            assertEquals(
                    tr("status.diff.lineNotInFile"),
                    onFx(() -> FxTestSupport.<javafx.scene.control.Label>field(
                                    FxTestSupport.<StatusBar>field(fx.controller, "statusBar"), "echo")
                            .getText()));

            FxTestSupport.runOnFx(pane::toggleViewMode);
            Await.until(
                    () -> onFx(() -> FxTestSupport.field(pane, "unifiedArea") != null), "the unified view is built");
            org.fxmisc.richtext.CodeArea unified = onFx(() -> FxTestSupport.field(pane, "unifiedArea"));
            List<com.editora.diff.DiffModels.UnifiedRow> rows = onFx(() -> FxTestSupport.field(pane, "unifiedRows"));
            int added = -1;
            int removed = -1;
            for (int r = 0; r < rows.size(); r++) {
                if (rows.get(r).type() == com.editora.diff.DiffModels.UnifiedType.ADD
                        && "new".equals(rows.get(r).text())) added = r;
                if (rows.get(r).type() == com.editora.diff.DiffModels.UnifiedType.REMOVE) removed = r;
            }
            int add = added;
            int rem = removed;
            FocusProbe.untilInWindow(unified, "the unified view");
            FocusProbe unifiedFocus = FxTestSupport.callOnFx(() -> {
                FocusProbe asked = FocusProbe.request(unified);
                unified.moveTo(add, 1);
                return asked;
            });
            unifiedFocus.await(unified::isFocused, "the unified view has the keyboard");
            DiffCodeIntel.At u = onFx(() -> fx.controller.diffIntel.at());
            assertEquals(1, u.line(), "an added line is the file's line");
            assertEquals(1, u.column());
            FxTestSupport.runOnFx(() -> unified.moveTo(rem, 0));
            assertNull(onFx(() -> fx.controller.diffIntel.at()), "a removed line is not in the file");
        } finally {
            fx.dispose();
        }
    }
    /**
     * Review 2026-11-29: side by side, the "N unchanged lines" row carries the first hidden line's number, so a hover
     * there asked about that line at the marker text's column, and Go to Definition opened the file there.
     */
    @Test
    void aFoldedRunOfUnchangedLinesIsNoLineOfTheFile(@TempDir Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        StringBuilder before = new StringBuilder();
        for (int i = 1; i <= 30; i++) {
            before.append("line ").append(i).append('\n');
        }
        repo.write("long.txt", before.toString());
        repo.commitAll("init");
        repo.write("long.txt", before.toString().replace("line 28\n", "line twenty-eight\n"));
        // The fold is remembered app-wide (a static): an earlier test that turned it off left it off for this one.
        java.lang.reflect.Field remembered = DiffViewerPane.class.getDeclaredField("rememberedCollapseContext");
        remembered.setAccessible(true);
        remembered.setBoolean(null, true);
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            GitCoordinator git = FxTestSupport.field(fx.controller, "git");
            GitStatus status = new GitStatus(true, "main", null, 0, 0, List.of());
            FxTestSupport.runOnFx(
                    () -> git.applyState(new GitService.RepoState(repo.root, status, Map.of(), Map.of())));
            DiffCoordinator diff = FxTestSupport.field(fx.controller, "diffCoordinator");
            FxTestSupport.runOnFx(() -> diff.diffGitPanelFile("long.txt", false));
            Await.until(() -> onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane()) != null, "the diff opened");
            DiffViewerPane pane = onFx(() -> new DiffOpsHost(fx.controller).activeDiffPane());
            Await.until(() -> onFx(() -> FxTestSupport.field(pane, "rightArea") != null), "the sides are built");
            boolean[] folded = onFx(() -> FxTestSupport.field(pane, "sideCollapsed"));
            assertTrue(folded.length > 0 && folded[0], "the first rows are folded away");
            FocusProbe.untilInWindow(onFx(pane::localArea), "the file side");
            FocusProbe focus = FxTestSupport.callOnFx(() -> {
                var area = pane.localArea();
                FocusProbe asked = FocusProbe.request(area);
                area.moveTo(0, 3);
                return asked;
            });
            focus.await(() -> pane.localArea().isFocused(), "the file side has the keyboard");
            assertNull(onFx(pane::localCaret), "the fold's marker is no line of the file");
            assertNull(onFx(() -> fx.controller.diffIntel.at()));
        } finally {
            fx.dispose();
        }
    }
}
