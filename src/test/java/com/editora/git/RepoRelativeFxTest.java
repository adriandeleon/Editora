package com.editora.git;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression ({@code DiffCharsetFxTest} on macOS CI: "File is not in the repository"): on the FX thread
 * {@link GitService#repoRelative} compared the repository root's real path, already looked at, with a new file's path
 * as given, not looked at yet. Under a temp folder macOS spells the first {@code /private/var/…} and the second
 * {@code /var/…}, so a file inside the repository was taken for one outside it and its diff was refused. Here the
 * root is a symbolic link (as {@code /var} is on macOS) whose real path is known, and the file's is not.
 */
@Tag("fx")
class RepoRelativeFxTest {

    @TempDir
    Path tmp;

    @BeforeAll
    static void boot() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @AfterEach
    void tearDown() {
        OffFx.runnerForTest(null);
    }

    @Test
    void aFileNotLookedAtYetIsStillInsideARootThatWas() throws Exception {
        Path real = Files.createDirectory(tmp.resolve("real"));
        Path root = Files.createSymbolicLink(tmp.resolve("link"), real);
        Path file = Files.writeString(root.resolve("new.txt"), "x");
        assertEquals(real.toRealPath(), GitService.realPath(root), "the root's real path is known (looked off FX)");
        OffFx.runnerForTest((name, task) -> {}); // the look behind the FX ask never lands: the file stays unknown

        String rel = onFx(() -> GitService.repoRelative(root, file));

        assertEquals("new.txt", rel);
    }

    /**
     * The other way round ({@code DiffCharsetFxTest} on macOS CI again, 2026-12-07): the file's real path known, the
     * root's not yet (a repository just learned, {@code /var/…}), the file's {@code /private/var/…}.
     */
    @Test
    void aRootNotLookedAtYetStillHoldsAFileThatWas() throws Exception {
        Path real = Files.createDirectory(tmp.resolve("real2"));
        Path root = Files.createSymbolicLink(tmp.resolve("link2"), real);
        Path file = Files.writeString(root.resolve("new.txt"), "x");
        assertEquals(real.toRealPath().resolve("new.txt"), GitService.realPath(file), "the file's real path known");
        OffFx.runnerForTest((name, task) -> {}); // the root's look never lands

        assertEquals("new.txt", onFx(() -> GitService.repoRelative(root, file)));
    }

    /**
     * Regression ({@code DiffEditableResultIntegrationFxTest} on macOS CI, 2026-12-24: "File is not in the
     * repository"): neither path was looked at yet, and the root's look landed after the root had been answered as
     * given. The file was then answered with its real path, both counted as known, and the root as given
     * ({@code /var/…}) against the file's real path ({@code /private/var/…}) was taken for the final answer.
     */
    @Test
    void aLookThatLandsBetweenTheTwoAnswersDoesNotPutTheFileOutside() throws Exception {
        Path real = Files.createDirectory(tmp.resolve("real3"));
        Path root = Files.createSymbolicLink(tmp.resolve("link3"), real);
        Path file = Files.writeString(root.resolve("new.txt"), "x");
        List<Runnable> looks = new ArrayList<>();
        OffFx.runnerForTest((name, task) -> {
            looks.add(task);
            if (looks.size() == 2) { // the root's look is held until the file is asked about; then both land
                looks.forEach(Runnable::run);
            }
        });

        assertEquals("new.txt", onFx(() -> GitService.repoRelative(root, file)));
        assertEquals(2, looks.size(), "the root's look, then the file's");
    }

    /** The fallback is for a file not looked at yet: one reached through a link out of the repository stays out. */
    @Test
    void aFileWhoseRealPathLeavesTheRepositoryStaysOutside() throws Exception {
        Path repo = Files.createDirectory(tmp.resolve("repo"));
        Path outside = Files.createDirectory(tmp.resolve("outside"));
        Files.writeString(outside.resolve("x.txt"), "x");
        Files.createSymbolicLink(repo.resolve("out"), outside);
        Path file = repo.resolve("out").resolve("x.txt");
        GitService.realPath(repo);
        GitService.realPath(file); // both looked at, off FX

        assertEquals(null, onFx(() -> GitService.repoRelative(repo, file)));
    }

    private static <T> @Nullable T onFx(java.util.concurrent.Callable<T> work) throws Exception {
        AtomicReference<@Nullable T> out = new AtomicReference<>();
        AtomicReference<@Nullable Exception> failed = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                out.set(work.call());
            } catch (Exception e) {
                failed.set(e);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        Exception e = failed.get();
        if (e != null) {
            throw e;
        }
        return out.get();
    }
}
