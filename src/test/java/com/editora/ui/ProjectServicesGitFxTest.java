package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.config.Project;
import com.editora.git.GitService;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 step 1: a project window takes a lease on its folder's services and runs Git through the folder's one
 * {@code GitService}, so an agent session on the same folder shares it. Closing the window releases its lease and
 * leaves the service working for the other holder.
 */
@Tag("fx")
class ProjectServicesGitFxTest {

    @TempDir
    Path work;

    @Test
    void aProjectWindowSharesItsFoldersGitServiceAndClosingItLeavesItWorking() throws Exception {
        FxTestSupport.bootToolkit();
        GitTestRepo repo = GitTestRepo.init(Files.createDirectories(work.resolve("proj")));
        repo.write("a.txt", "a\n");
        repo.commitAll("first");

        FxWindowFixture fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
        try {
            ProjectServicesRegistry registry = fx.windowManager.projectServices();
            Project project = fx.shared.projects().createOrGet("proj", repo.root);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(project));
            FxTestSupport.drainFx();
            MainController window = controllerFor(fx, project.id());

            ProjectServices live = registry.live(repo.root);
            assertNotNull(live, "the window holds a lease on its project folder");
            GitService windowGit = FxTestSupport.callOnFx(window.git::service);
            assertSame(live.git(), windowGit, "the window's Git is the folder's shared service");

            // An agent session on the same folder: the same set, the same service.
            ProjectServicesRegistry.Lease session = registry.acquire(repo.root, "session:test");
            assertSame(live, session.services());
            assertEquals(2, registry.leaseCount(repo.root));

            FxTestSupport.runOnFx(window::disposeWindow);
            FxTestSupport.drainFx();
            assertEquals(1, registry.leaseCount(repo.root), "closing the window released its lease");
            assertFalse(live.isClosed());

            CompletableFuture<GitService.RepoState> status = new CompletableFuture<>();
            FxTestSupport.runOnFx(() -> live.git().status(repo.root, status::complete));
            GitService.RepoState state = status.get(30, TimeUnit.SECONDS);
            assertTrue(state.isRepo(), "the shared service still answers after the window closed");
            assertEquals(repo.root.toRealPath(), state.root().toRealPath());
            session.close();
        } finally {
            fx.dispose();
        }
    }

    @Test
    void aWindowOnTheSameFolderAsALiveSessionAdoptsItsSet() throws Exception {
        FxTestSupport.bootToolkit();
        GitTestRepo repo = GitTestRepo.init(Files.createDirectories(work.resolve("proj")));
        repo.write("a.txt", "a\n");
        repo.commitAll("first");

        FxWindowFixture fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
        try {
            ProjectServicesRegistry registry = fx.windowManager.projectServices();
            ProjectServicesRegistry.Lease session = registry.acquire(repo.root, "session:first");
            GitService sessionGit = session.services().git();

            Project project = fx.shared.projects().createOrGet("proj", repo.root);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(project));
            FxTestSupport.drainFx();
            MainController window = controllerFor(fx, project.id());
            assertSame(sessionGit, FxTestSupport.callOnFx(window.git::service), "adopt, never duplicate");
            Await.until(
                    FxTestSupport.fxCondition(() -> window.git.repoRoot() != null),
                    "the window's Git status through the shared service");
            session.close();
        } finally {
            fx.dispose();
        }
    }

    private static MainController controllerFor(FxWindowFixture fx, String key) {
        List<?> holders = FxTestSupport.field(fx.windowManager, "windows");
        for (Object h : holders) {
            if (key.equals(FxTestSupport.call(h, "key", new Class<?>[] {}))) {
                return (MainController) FxTestSupport.call(h, "controller", new Class<?>[] {});
            }
        }
        throw new IllegalStateException("no window for " + key);
    }
}
