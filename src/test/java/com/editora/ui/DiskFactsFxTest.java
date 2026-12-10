package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DiskFacts}: the FX thread answers from memory and never looks itself (PERF-01, Pauta 6.2.0); a look lands
 * later and tells the asker; a change on disk is seen once the kept answer is old; a failed look teaches nothing.
 */
@Tag("fx")
class DiskFactsFxTest {

    @TempDir
    Path dir;

    private final List<String> onFx = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() {
        BlockingSites.listenForTest(null);
    }

    private void listen() {
        BlockingSites.listenForTest((site, thread) -> {
            if (Platform.isFxApplicationThread()) {
                onFx.add(site);
            }
        });
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        Await.until(condition, "the disk fact to land");
        FxTestSupport.drainFx();
        assertTrue(condition.getAsBoolean(), "timed out");
    }

    @Test
    void anUnknownKeyAnswersNullOnFxAndTheLookLandsLater() throws Exception {
        listen();
        AtomicInteger learned = new AtomicInteger();
        DiskFacts<Path, Boolean> facts =
                FxTestSupport.callOnFx(() -> new DiskFacts<Path, Boolean>("test.isDirectory", Files::isDirectory)
                        .onLearned(learned::incrementAndGet));

        assertNull(FxTestSupport.callOnFx(() -> facts.get(dir)), "nothing known yet: no look on the FX thread");
        waitFor(() -> learned.get() == 1);
        assertEquals(Boolean.TRUE, FxTestSupport.callOnFx(() -> facts.get(dir)));
        assertTrue(onFx.isEmpty(), "never looked on the FX thread: " + onFx);
    }

    @Test
    void aChangeOnDiskIsSeenOnceTheAnswerIsOld() throws Exception {
        Path folder = dir.resolve("later");
        AtomicInteger learned = new AtomicInteger();
        AtomicLong now = new AtomicLong(System.nanoTime());
        DiskFacts<Path, Boolean> facts =
                FxTestSupport.callOnFx(() -> new DiskFacts<Path, Boolean>("test.isDirectory", Files::isDirectory)
                        .clockForTest(now::get)
                        .onLearned(learned::incrementAndGet));
        FxTestSupport.callOnFx(() -> facts.get(folder));
        waitFor(() -> learned.get() == 1);
        assertEquals(Boolean.FALSE, FxTestSupport.callOnFx(() -> facts.get(folder)));

        Files.createDirectory(folder);
        now.addAndGet(DiskFacts.FRESH_NANOS + 50_000_000L); // the answer is now older than it may be
        assertEquals(
                Boolean.FALSE, FxTestSupport.callOnFx(() -> facts.get(folder)), "the old answer, asked again behind");
        waitFor(() -> learned.get() == 2);
        assertEquals(Boolean.TRUE, FxTestSupport.callOnFx(() -> facts.get(folder)));
    }

    @Test
    void anAnswerEqualToWhatIsAssumedTellsNobody() throws Exception {
        AtomicInteger learned = new AtomicInteger();
        DiskFacts<Path, Boolean> facts =
                FxTestSupport.callOnFx(() -> new DiskFacts<Path, Boolean>("test.isDirectory", Files::isDirectory)
                        .assuming(Boolean.FALSE)
                        .onLearned(learned::incrementAndGet));
        FxTestSupport.callOnFx(() -> facts.get(dir.resolve("none")));
        waitFor(() -> {
            try {
                return FxTestSupport.callOnFx(() -> facts.knows(dir.resolve("none")));
            } catch (Exception e) {
                return false;
            }
        });
        FxTestSupport.drainFx();
        assertEquals(0, learned.get(), "a missing folder was assumed missing: no rebuild");
    }

    @Test
    void aFailedLookTeachesNothingAndIsAskedAgain() throws Exception {
        AtomicInteger looks = new AtomicInteger();
        CountDownLatch fail = new CountDownLatch(1);
        DiskFacts<Path, Boolean> facts = FxTestSupport.callOnFx(() -> new DiskFacts<Path, Boolean>("test.fails", p -> {
            looks.incrementAndGet();
            try {
                fail.await(); // the first look fails only when the test lets it: the race below, made certain
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("unreadable");
        }));
        FxTestSupport.callOnFx(() -> facts.get(dir));
        waitFor(() -> looks.get() == 1);
        // `looks` counts when the look starts, before it fails: an ask while it is still under way starts nothing.
        FxTestSupport.callOnFx(() -> facts.get(dir));
        FxTestSupport.drainFx();
        assertEquals(1, looks.get(), "one look at a time per key");
        fail.countDown();
        // Its failure reaches the FX thread (and frees the key) a moment later: ask until a second look starts.
        Await.until(
                () -> {
                    FxTestSupport.runOnFxUnchecked(() -> facts.get(dir));
                    return looks.get() >= 2;
                },
                "the failed look asked again");
        assertFalse(FxTestSupport.callOnFx(() -> facts.knows(dir)), "a failed look teaches nothing");
    }

    @Test
    void aLookRunInPlaceAnswersAtOnceWithoutCallingBack() throws Exception {
        OffFx.runnerForTest((name, task) -> task.run());
        try {
            AtomicInteger learned = new AtomicInteger();
            DiskFacts<Path, Boolean> facts =
                    FxTestSupport.callOnFx(() -> new DiskFacts<Path, Boolean>("test.isDirectory", Files::isDirectory)
                            .onLearned(learned::incrementAndGet));
            assertEquals(Boolean.TRUE, FxTestSupport.callOnFx(() -> facts.get(dir)));
            assertEquals(0, learned.get(), "the asker has the answer already");
        } finally {
            OffFx.runnerForTest(null);
        }
    }
}
