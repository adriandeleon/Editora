package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.io.PathKeys;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PathKeys#canonical} never resolves a path on the FX thread (PERF-01, Pauta 6.2.0): there it answers what
 * it knew before the last invalidation, or the plain absolute form, and resolves behind; off it, it resolves now.
 */
@Tag("fx")
class PathKeysOffFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @AfterEach
    void tearDown() {
        BlockingSites.listenForTest(null);
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        AtomicReference<T> out = new AtomicReference<>();
        AtomicReference<Exception> failed = new AtomicReference<>();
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
        if (failed.get() != null) {
            throw failed.get();
        }
        return out.get();
    }

    @Test
    void theFxThreadAnswersFromMemoryAndResolvesBehind() throws Exception {
        // The temp folder's own real path (macOS: /var is /private/var, which an earlier test may have resolved), and
        // the work on a thread of its own: a test before this one may have left it running in place.
        OffFx.runnerForTest(null);
        Path base = dir.toRealPath();
        Path real = Files.createDirectories(base.resolve("real"));
        Path link;
        try {
            link = Files.createSymbolicLink(base.resolve("link"), real);
        } catch (UnsupportedOperationException | IOException | SecurityException noLinks) {
            Assumptions.abort("no symbolic links here");
            return;
        }
        Path file = Files.writeString(real.resolve("a.txt"), "x");
        Path viaLink = link.resolve("a.txt");
        List<String> onFx = new CopyOnWriteArrayList<>();
        BlockingSites.listenForTest((site, thread) -> {
            if (Platform.isFxApplicationThread()) {
                onFx.add(site);
            }
        });

        // The look behind is held until the cold answer is read: the FX call starts it and then reads the cache
        // again, and a virtual thread that finished in between made the cold answer the resolved one (a rerun pass,
        // seven times in sixty CI runs). Released, it runs here, off the FX thread.
        List<Runnable> held = new CopyOnWriteArrayList<>();
        OffFx.runnerForTest((name, task) -> held.add(task));
        Path cold;
        try {
            cold = onFx(() -> PathKeys.canonical(viaLink));
        } finally {
            OffFx.runnerForTest(null);
        }
        assertEquals(viaLink.toAbsolutePath().normalize(), cold, "never resolved: the plain form meanwhile");
        assertEquals(1, held.size(), "and its look behind was started");
        held.forEach(Runnable::run);
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        Path landed;
        do {
            landed = onFx(() -> PathKeys.canonical(viaLink));
            assertTrue(System.nanoTime() < until, "the look behind never landed");
        } while (!landed.equals(file.toRealPath()));

        onFx(() -> {
            PathKeys.invalidateCanonicalCache(); // focus regained: the disk may have shifted
            return null;
        });
        assertEquals(file.toRealPath(), onFx(() -> PathKeys.canonical(viaLink)), "what was known, meanwhile");
        assertEquals(List.of(), onFx, "nothing resolved on the FX thread");

        assertEquals(file.toRealPath(), PathKeys.canonical(viaLink), "off the FX thread: resolved now");
    }

    /** The order the CI runs met by chance, made certain: a look behind that lands before the FX call answers. */
    @Test
    void aLookBehindThatLandsBeforeTheAnswerIsInIt() throws Exception {
        Path base = dir.toRealPath();
        Path real = Files.createDirectories(base.resolve("real"));
        Path link;
        try {
            link = Files.createSymbolicLink(base.resolve("link"), real);
        } catch (UnsupportedOperationException | IOException | SecurityException noLinks) {
            Assumptions.abort("no symbolic links here");
            return;
        }
        Path file = Files.writeString(real.resolve("b.txt"), "x");
        OffFx.runnerForTest((name, task) -> {
            Thread t = Thread.ofVirtual().name(name).start(task);
            try {
                t.join(); // a look behind that is done before the FX thread goes on
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            assertEquals(file.toRealPath(), onFx(() -> PathKeys.canonical(link.resolve("b.txt"))));
        } finally {
            OffFx.runnerForTest(null);
        }
    }

    /** {@link OffFx} work run in place resolves for itself, also while a look behind for the same path is out. */
    @Test
    void offFxWorkRunInPlaceResolvesWhileALookBehindIsOut() throws Exception {
        Path base = dir.toRealPath();
        Path real = Files.createDirectories(base.resolve("real"));
        Path link;
        try {
            link = Files.createSymbolicLink(base.resolve("link"), real);
        } catch (UnsupportedOperationException | IOException | SecurityException noLinks) {
            Assumptions.abort("no symbolic links here");
            return;
        }
        Path file = Files.writeString(real.resolve("c.txt"), "x");
        Path viaLink = link.resolve("c.txt");
        List<Runnable> held = new CopyOnWriteArrayList<>();
        OffFx.runnerForTest((name, task) -> held.add(task));
        try {
            onFx(() -> PathKeys.canonical(viaLink)); // its look behind is out, and stays out
            OffFx.runnerForTest((name, task) -> task.run());
            AtomicReference<Path> found = new AtomicReference<>();
            onFx(() -> {
                OffFx.then("path-keys-test", () -> PathKeys.canonical(viaLink), a -> found.set(a.value()));
                return null;
            });
            assertEquals(file.toRealPath(), found.get());
        } finally {
            OffFx.runnerForTest(null);
            held.forEach(Runnable::run);
        }
    }
}
