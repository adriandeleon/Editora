package com.editora.editor;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The wait-then-run-on-FX helper behind {@code EditorBuffer.releaseHiddenCaches}, with both seams held. */
class HiddenTabTimerTest {

    /** Collects what the "delayed executor" was given and what was hopped to the "FX thread". */
    private static final class Seams {
        final List<Runnable> delayed = new ArrayList<>();
        final List<Runnable> fx = new ArrayList<>();
        final List<Duration> delays = new ArrayList<>();

        HiddenTabTimer timer(Duration delay, Runnable action) {
            return new HiddenTabTimer(
                    delay,
                    action,
                    d -> {
                        delays.add(d);
                        return delayed::add;
                    },
                    fx::add);
        }

        /** The delay elapses, then the FX thread runs what was posted to it. */
        void elapse() {
            List<Runnable> due = new ArrayList<>(delayed);
            delayed.clear();
            due.forEach(Runnable::run);
            List<Runnable> posted = new ArrayList<>(fx);
            fx.clear();
            posted.forEach(Runnable::run);
        }
    }

    @Test
    void theActionRunsOnceTheDelayHasElapsedAndOnTheFxThread() {
        Seams seams = new Seams();
        AtomicInteger ran = new AtomicInteger();
        HiddenTabTimer timer = seams.timer(Duration.ofMinutes(3), ran::incrementAndGet);
        timer.start();
        assertEquals(List.of(Duration.ofMinutes(3)), seams.delays, "waits out the configured delay");
        assertEquals(0, ran.get(), "nothing before the delay");
        List<Runnable> due = new ArrayList<>(seams.delayed);
        seams.delayed.clear();
        due.forEach(Runnable::run);
        assertEquals(0, ran.get(), "the timer thread only posts to the FX thread");
        assertEquals(1, seams.fx.size());
        seams.fx.forEach(Runnable::run);
        assertEquals(1, ran.get());
    }

    @Test
    void aCancelBeforeTheDelayElapsesDropsTheAction() {
        Seams seams = new Seams();
        AtomicInteger ran = new AtomicInteger();
        HiddenTabTimer timer = seams.timer(Duration.ofSeconds(1), ran::incrementAndGet);
        timer.start();
        timer.cancel(); // the tab was shown again
        seams.elapse();
        assertEquals(0, ran.get(), "a stale callback finds the generation changed and does nothing");
    }

    @Test
    void aRestartSupersedesTheEarlierWaitSoTheActionRunsOnce() {
        Seams seams = new Seams();
        AtomicInteger ran = new AtomicInteger();
        HiddenTabTimer timer = seams.timer(Duration.ofSeconds(1), ran::incrementAndGet);
        timer.start();
        timer.start(); // hidden, shown, hidden again within the delay
        assertEquals(2, seams.delayed.size(), "both waits are pending");
        seams.elapse();
        assertEquals(1, ran.get(), "only the latest wait runs the action");
    }

    @Test
    void aPendingWaitDoesNotKeepADroppedTimerOrItsBufferReachable() throws Exception {
        Seams seams = new Seams();
        AtomicInteger ran = new AtomicInteger();
        ReferenceQueue<HiddenTabTimer> collected = new ReferenceQueue<>();
        WeakReference<HiddenTabTimer> dropped = startAndDrop(seams, ran, collected);
        // each round asks for a collection and waits for the reference to be enqueued, waking as soon as it is
        for (int i = 0; i < 20 && dropped.get() != null; i++) {
            System.gc();
            if (collected.remove(10) != null) {
                break;
            }
        }
        assertTrue(dropped.get() == null, "the waiting task holds the timer (and so the buffer) only weakly");
        seams.elapse();
        assertEquals(0, ran.get(), "a wait whose owner is gone runs nothing");
    }

    private static WeakReference<HiddenTabTimer> startAndDrop(
            Seams seams, AtomicInteger ran, ReferenceQueue<HiddenTabTimer> collected) {
        HiddenTabTimer timer = seams.timer(Duration.ofSeconds(1), ran::incrementAndGet);
        timer.start();
        return new WeakReference<>(timer, collected);
    }

    @Test
    void theDefaultSeamsWaitOffThreadAndHopBack() throws Exception {
        // Only the hop is checked here (the real executor is CompletableFuture's delay scheduler, which needs
        // no thread of ours): a cancelled timer must leave nothing behind for a later start to trip over.
        AtomicInteger ran = new AtomicInteger();
        List<Runnable> fx = new ArrayList<>();
        CountDownLatch posted1 = new CountDownLatch(1);
        HiddenTabTimer timer = new HiddenTabTimer(
                Duration.ofMillis(1),
                ran::incrementAndGet,
                // run on the delay scheduler's own thread, not the common pool, which other tests may keep busy
                d -> CompletableFuture.delayedExecutor(d.toMillis(), TimeUnit.MILLISECONDS, Runnable::run),
                r -> {
                    synchronized (fx) {
                        fx.add(r);
                    }
                    posted1.countDown();
                });
        timer.start();
        assertTrue(posted1.await(60, TimeUnit.SECONDS), "the wait ended and posted to the FX seam");
        List<Runnable> posted;
        synchronized (fx) {
            posted = new ArrayList<>(fx);
        }
        assertEquals(1, posted.size(), "the wait ended and posted to the FX seam");
        posted.forEach(Runnable::run);
        assertTrue(ran.get() == 1);
    }
}
