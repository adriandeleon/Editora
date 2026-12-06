package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.diff.PatchWriter;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #435: the diff viewer force-decoded git blobs as UTF-8, so a Latin-1 (or UTF-16)
 * tracked file's HEAD side rendered as mojibake and produced a spurious whole-file "change" against the
 * (correctly-decoded) working side. The fix fetches the blob's raw bytes ({@code GitService.showBytes}) and
 * decodes it with the same charset resolution the editor uses (BOM / {@code .editorconfig} charset). Here a
 * real git repo commits a Latin-1 file with an {@code .editorconfig} of {@code charset = latin1}; the opened
 * vs-HEAD diff's HEAD side must read the real accented text, not the U+FFFD mojibake UTF-8 would produce.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DiffCharsetFxTest {

    private FxWindowFixture fx;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        fx.shared.getSettings().setGitSupport(true);
        fx.shared.getSettings().setEditorConfigSupport(true);
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @Test
    void headSideDecodesLatin1BlobNotUtf8Mojibake() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-charset");
        Files.writeString(repo.resolve(".editorconfig"), "root = true\n[*]\ncharset = latin1\n");
        Path file = repo.resolve("notes.txt");
        // The committed blob is Latin-1: 'é' is byte 0xE9, which is an invalid UTF-8 start byte here.
        Files.write(file, "café\n".getBytes(StandardCharsets.ISO_8859_1));
        git(repo, "init", "-q");
        git(repo, "add", ".");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        // Change the working copy (still Latin-1) so the diff is non-empty.
        Files.write(file, "café modifié\n".getBytes(StandardCharsets.ISO_8859_1));

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        Object ops = FxTestSupport.field(diff, "ops");

        int before = FxTestSupport.callOnFx(
                () -> ((List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {})).size());
        // The window's Git state and the diff in one FX turn: a refresh between them could replace the repository
        // the diff is asked against (DiffEditableResultIntegrationFxTest had the same split).
        FxTestSupport.runOnFx(() -> {
            FxTestSupport.call(git, "applyState", new Class<?>[] {GitService.RepoState.class}, repo(repo, "main"));
            FxTestSupport.call(diff, "diffPathVsHead", new Class<?>[] {Path.class}, file);
        });

        Object pane = awaitNewPane(ops, before);
        // It sometimes never came on macOS CI (after exportedPatchAppliesToACrlfFile in the same window, then fine
        // alone), and nothing reproduces it here: say what the window held when it did not.
        // The CI failures said only that the pane had not come (repoRoot the test's repo, no new pane): the status
        // line (a refused diff says why there) and whether it came late, slowly, or never tell the cause apart.
        if (pane == null) {
            String state = FxTestSupport.callOnFx(() -> "repoRoot=" + FxTestSupport.field(git, "repoRoot")
                    + ", diff panes=" + ((List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {})).size()
                    + " (before: " + before + ")"
                    + ", status=["
                    + FxTestSupport.<javafx.scene.control.Label>field(
                                    FxTestSupport.<StatusBar>field(fx.controller, "statusBar"), "echo")
                            .getText()
                    + "]");
            long waited = System.nanoTime();
            Object late = awaitNewPane(ops, before);
            String after = late == null
                    ? "; still none after another wait"
                    : "; it came " + (System.nanoTime() - waited) / 1_000_000 + " ms after the wait ended";
            assertNotNull(pane, "a diff pane should be created; " + state + after);
        }
        String left = FxTestSupport.field(pane, "leftText");
        assertNotNull(left, "HEAD side text");
        assertTrue(left.contains("café"), "HEAD side must decode as Latin-1, was: [" + left + "]");
        assertFalse(left.contains("�"), "HEAD side must not contain the UTF-8 replacement char: [" + left + "]");

        // The working (right) side reads the same accented text — so the two sides agree on the encoding and
        // only the genuine edit differs (no spurious whole-file change).
        String right = FxTestSupport.field(pane, "rightText");
        assertNotNull(right, "working side text");
        assertTrue(right.contains("café modifié"), "working side must decode as Latin-1, was: [" + right + "]");
        assertFalse(right.contains("�"), "working side must not mojibake: [" + right + "]");
    }

    /**
     * The viewer holds every side with bare {@code \n}, so a patch written from that text never applied to a
     * CRLF file. Export puts each side's own line ending back (and keeps a shared legacy charset).
     */
    @Test
    void exportedPatchAppliesToACrlfFile() throws Exception {
        Path repo = Files.createTempDirectory("editora-diff-crlf");
        Path file = repo.resolve("notes.txt");
        Files.writeString(file, "one\r\ntwo\r\nthree\r\n");
        git(repo, "init", "-q");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "add", ".");
        git(repo, "-c", "user.email=t@e.st", "-c", "user.name=Test", "commit", "-q", "-m", "init");
        Files.writeString(file, "one\r\nTWO\r\nthree\r\n");

        Object git = FxTestSupport.field(fx.controller, "git");
        Object diff = FxTestSupport.field(fx.controller, "diffCoordinator");
        Object ops = FxTestSupport.field(diff, "ops");
        int before = FxTestSupport.callOnFx(
                () -> ((List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {})).size());
        // The window's Git state and the diff in one FX turn: a refresh between them could replace the repository
        // the diff is asked against (DiffEditableResultIntegrationFxTest had the same split).
        FxTestSupport.runOnFx(() -> {
            FxTestSupport.call(git, "applyState", new Class<?>[] {GitService.RepoState.class}, repo(repo, "main"));
            FxTestSupport.call(diff, "diffPathVsHead", new Class<?>[] {Path.class}, file);
        });

        DiffViewerPane pane = (DiffViewerPane) awaitNewPane(ops, before);
        assertNotNull(pane, "a diff pane should be created");
        DiffViewerPane shown = pane;
        DiffViewerPane.PatchRequest request = FxTestSupport.callOnFx(shown::patchRequest);
        assertFalse(request.leftText().contains("\r"), "the viewer itself keeps bare \\n");
        String[] sides = DiffCoordinator.patchSides(request);
        String patch = PatchWriter.unifiedDiff(request.leftLabel(), request.rightLabel(), sides[0], sides[1]);
        assertTrue(patch.contains("-two\r\n+TWO\r\n"), patch.replace("\r", "\\r"));

        git(repo, "checkout", "-q", "--", "notes.txt");
        Path patchFile = repo.resolve("changes.patch");
        Files.write(
                patchFile,
                DiffCoordinator.patchBytes(
                        patch,
                        request.leftFormat().charset(),
                        request.rightFormat().charset()));
        git(repo, "apply", "changes.patch");
        assertTrue(Files.readString(file).equals("one\r\nTWO\r\nthree\r\n"), "the patch applies to the CRLF file");
    }

    @Test
    void patchBytesKeepASharedLegacyCharsetAndOtherwiseUseUtf8() {
        String patch = "-café\n+cafés\n";
        Assertions.assertArrayEquals(
                patch.getBytes(StandardCharsets.ISO_8859_1), DiffCoordinator.patchBytes(patch, "latin1", "latin1"));
        Assertions.assertArrayEquals(
                patch.getBytes(StandardCharsets.UTF_8), DiffCoordinator.patchBytes(patch, "latin1", "utf-8"));
        Assertions.assertArrayEquals(
                "+€\u4e2d\n".getBytes(StandardCharsets.UTF_8),
                DiffCoordinator.patchBytes("+€\u4e2d\n", "latin1", "latin1"));
    }

    // --- helpers ---

    private static GitService.RepoState repo(Path root, String branch) {
        GitStatus status = new GitStatus(true, branch, null, 0, 0, List.of());
        return new GitService.RepoState(root, status, Map.of(), Map.of());
    }

    /**
     * The diff pane opened since {@code before} panes were open (the fixture's window is shared), or null when none
     * came with its text within the default wait. Null, not a failure: the caller says what the window held then,
     * which a thrown timeout kept it from doing (the macOS CI misses only ever said "timed out").
     */
    private @Nullable Object awaitNewPane(Object ops, int before) throws Exception {
        Object[] found = new Object[1];
        boolean came = EventuallyFx.holdsWithin(Await.DEFAULT_TIMEOUT, () -> {
            Object pane = FxTestSupport.callOnFx(() -> {
                List<?> panes = (List<?>) FxTestSupport.call(ops, "openDiffPanes", new Class<?>[] {});
                return panes.size() > before ? panes.get(panes.size() - 1) : null;
            });
            found[0] = pane != null && FxTestSupport.field(pane, "leftText") != null ? pane : null;
            return found[0] != null;
        });
        return came ? found[0] : null;
    }

    private static void git(Path dir, String... args) throws Exception {
        String[] cmd = new String[args.length + 1];
        cmd[0] = "git";
        System.arraycopy(args, 0, cmd, 1, args.length);
        Process p = new ProcessBuilder(cmd)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        byte[] out = p.getInputStream().readAllBytes();
        int code = p.waitFor();
        if (code != 0) {
            throw new IllegalStateException(
                    "git " + String.join(" ", args) + " failed: " + new String(out, StandardCharsets.UTF_8));
        }
    }
}
