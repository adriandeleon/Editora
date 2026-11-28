package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;

import com.editora.editor.EditorBuffer;
import com.editora.git.ChangeType;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Characterization tests for the Git state machine — the {@code applyGitState}/{@code applyGitSupport} core
 * that drives the status bar, Commit/Log windows, and gutter change bars. Built as a safety net <em>before</em>
 * the larger Git-coordinator extraction: they drive {@code applyGitState} directly with a synthetic
 * {@link GitService.RepoState} (no real repo, no async) and pin the repo-root/branch/upstream state, so a
 * future move can't silently change it.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GitStateFxTest {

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

    /** The {@link GitCoordinator} now owns the state machine; reach it on the controller for the asserts. */
    private Object git() throws Exception {
        return FxTestSupport.field(fx.controller, "git");
    }

    private void applyGitState(GitService.RepoState state) throws Exception {
        Object git = git();
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(git, "applyState", new Class<?>[] {GitService.RepoState.class}, state));
    }

    private static GitService.RepoState repo(Path root, String branch, String upstream, int ahead, int behind) {
        GitStatus status = new GitStatus(true, branch, upstream, ahead, behind, List.of());
        return new GitService.RepoState(root, status, Map.of(3, ChangeType.MODIFIED), Map.of());
    }

    @Test
    void repoStateSetsRootBranchAndUpstream() throws Exception {
        Path root = Path.of("/work/repo");
        applyGitState(repo(root, "main", "origin/main", 2, 1));

        assertEquals(root, FxTestSupport.field(git(), "repoRoot"));
        assertEquals("main", FxTestSupport.field(git(), "branchName"));
        assertEquals("origin/main", FxTestSupport.field(git(), "upstream"));
    }

    @Test
    void noneStateClearsRepoInfo() throws Exception {
        // First populate, then clear with NONE — the "not in a repo" path must wipe the repo state.
        applyGitState(repo(Path.of("/work/repo"), "main", "origin/main", 0, 0));
        applyGitState(GitService.RepoState.NONE);

        assertNull(FxTestSupport.field(git(), "repoRoot"), "NONE clears the repo root");
        assertEquals("", FxTestSupport.field(git(), "branchName"));
        assertEquals("", FxTestSupport.field(git(), "upstream"));
    }

    @Test
    void applyGitSupportOffClearsRepoState() throws Exception {
        applyGitState(repo(Path.of("/work/repo"), "develop", "origin/develop", 0, 0));
        fx.shared.getSettings().setGitSupport(false);
        Object git = git();
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(git, "applySupport"));

        assertNull(FxTestSupport.field(git(), "repoRoot"), "disabling Git clears the repo root");
        assertEquals("", FxTestSupport.field(git(), "branchName"));

        fx.shared.getSettings().setGitSupport(true); // restore for any later test ordering
    }

    /**
     * Outside a repository the status bar says "No Git" (one click from Clone / Init) and the Commit window
     * stays, showing "Not a Git repository" with its Clone button. Both used to be hidden there, so neither
     * text was ever seen. With Git switched off the segment says so and the windows go.
     */
    @Test
    void outsideARepositoryTheStatusBarSaysNoVcsAndTheCommitWindowOffersClone() throws Exception {
        StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
        Label segment = FxTestSupport.field(statusBar, "git");
        ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
        ToolWindow commit = FxTestSupport.field(fx.controller, "commitToolWindow");
        ToolWindow log = FxTestSupport.field(fx.controller, "gitLogToolWindow");
        Set<ToolWindow> unavailable = FxTestSupport.field(toolWindows, "unavailable");
        GitPanel panel = FxTestSupport.field(fx.controller, "gitPanel");
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                fx.controller,
                "addBuffer",
                new Class<?>[] {EditorBuffer.class, boolean.class},
                new EditorBuffer(),
                true));

        Object coordinator = git();
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(coordinator, "applySupport")); // Git is on (see setUp)

        applyGitState(repo(Path.of("/work/repo"), "main", "origin/main", 0, 0));
        assertTrue(FxTestSupport.callOnFx(segment::getText).contains("main"));
        assertFalse(unavailable.contains(log));

        applyGitState(GitService.RepoState.NONE);
        assertEquals(Messages.tr("statusbar.noGit"), FxTestSupport.callOnFx(segment::getText));
        assertTrue(FxTestSupport.callOnFx(segment::isVisible), "the segment is shown, not hidden");
        assertFalse(FxTestSupport.callOnFx(segment::isDisable), "and clickable: it opens Clone / Init");
        assertFalse(unavailable.contains(commit), "the Commit window stays available");
        assertTrue(unavailable.contains(log), "the Log has nothing to list");
        Node placeholder = FxTestSupport.field(panel, "placeholderPane");
        assertTrue(FxTestSupport.callOnFx(() -> panel.getChildren().contains(placeholder)), "…with its Clone button");

        fx.shared.getSettings().setGitSupport(false);
        Object git = git();
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(git, "applySupport"));
        assertEquals(Messages.tr("statusbar.gitOff"), FxTestSupport.callOnFx(segment::getText));
        assertTrue(FxTestSupport.callOnFx(segment::isVisible));
        assertTrue(FxTestSupport.callOnFx(segment::isDisable));
        assertTrue(unavailable.contains(commit), "Git off: no Commit window");

        fx.shared.getSettings().setGitSupport(true);
        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(git, "applySupport"));
        assertEquals(
                Messages.tr("statusbar.noGit"),
                FxTestSupport.callOnFx(segment::getText),
                "switched back on: no longer \"Git off\"");
    }

    /**
     * The {@code git.clone} form (moved into {@link GitCoordinator#cloneRepo()}) renders as an in-scene
     * overlay through the coordinator's {@code CoordinatorHost}/{@code WindowOps} wiring — no network.
     */
    @Test
    void cloneFormRendersAsOverlay() throws Exception {
        Object git = git();
        Object overlayHost = FxTestSupport.field(fx.controller, "overlayHost");
        assertFalse((boolean) FxTestSupport.call(overlayHost, "isShowing", new Class<?>[] {}), "no overlay up yet");

        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(git, "cloneRepo"));
        assertTrue(
                (boolean) FxTestSupport.call(overlayHost, "isShowing", new Class<?>[] {}),
                "the clone URL+destination form is shown as an in-scene overlay");

        FxTestSupport.runOnFx(() -> FxTestSupport.invoke(overlayHost, "hide")); // clean up for later tests
    }

    @Test
    void invalidatingARefreshAfterComputationStillDropsItsQueuedFxDelivery(@TempDir Path repo) throws Exception {
        Process init =
                new ProcessBuilder("git", "init", "-q").directory(repo.toFile()).start();
        assertEquals(0, init.waitFor());
        Path file = Files.writeString(repo.resolve("file.txt"), "text\n");
        GitService service = new GitService();
        try {
            AtomicInteger callbacks = new AtomicInteger();
            CountDownLatch fxBlocked = new CountDownLatch(1);
            CountDownLatch releaseFx = new CountDownLatch(1);
            Platform.runLater(() -> {
                fxBlocked.countDown();
                try {
                    releaseFx.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(fxBlocked.await(10, TimeUnit.SECONDS));
            service.refresh(file, file, ignored -> callbacks.incrementAndGet());
            ExecutorService worker = FxTestSupport.field(service, "exec");
            worker.submit(() -> {}).get(10, TimeUnit.SECONDS); // result is now queued for the FX thread

            service.invalidateRefreshes();
            releaseFx.countDown();
            FxTestSupport.runOnFx(() -> {});

            assertEquals(0, callbacks.get());
        } finally {
            service.shutdown();
        }
    }
}
