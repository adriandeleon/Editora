package com.editora.mcp;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.testkit.Await;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** {@link McpNotifier}'s streams and watch, without HTTP: whose subscriptions reach whom, and what ends. */
class McpNotifierTest {

    private final ObjectMapper m = new ObjectMapper();
    private final McpServerTest.FakeBridge bridge = new McpServerTest.FakeBridge();
    private final McpTools tools = new McpTools(bridge, m);
    private final McpNotifier notifier = new McpNotifier(m, () -> tools);
    private final String file = McpTools.fileUri("/tmp/a.java");

    /** A stream's client that has gone: the first write fails. */
    private static final OutputStream GONE = new OutputStream() {
        @Override
        public void write(int b) throws IOException {
            throw new IOException("the client closed the stream");
        }
    };

    /**
     * MCP review 2026-11-29, finding 14: legacy subscriptions were one set for the whole server. Every GET stream got
     * the updates another client subscribed to, and nothing cleared a subscription whose client had left.
     */
    @Test
    void aLegacyClientGetsOnlyItsOwnUpdatesAndItsSubscriptionsEndWithItsStream() {
        McpNotifier.Stream mine = notifier.openLegacyWithoutWatchForTest("session-a");
        McpNotifier.Stream other = notifier.openLegacyWithoutWatchForTest(McpNotifier.ANONYMOUS);
        notifier.subscribeLegacy("session-a", file);
        notifier.tick(); // the first look only records what is there
        bridge.stamp.incrementAndGet();
        notifier.tick();
        assertEquals(1, mine.queuedForTest(), "the subscriber hears of its file");
        assertEquals(0, other.queuedForTest(), "another client does not hear of what it never subscribed to");

        mine.pump(GONE, null, () -> null); // the subscriber goes: the write of its update fails
        assertEquals(1, notifier.streamCount());
        assertEquals(Set.of(), notifier.legacySubscriptionsForTest("session-a"), "its subscriptions went with it");
        notifier.subscribeLegacy(McpNotifier.ANONYMOUS, file);
        assertEquals(Set.of(file), notifier.legacySubscriptionsForTest(McpNotifier.ANONYMOUS));
        notifier.resourcesChanged(); // something to write, which fails
        other.pump(GONE, null, () -> null);
        assertEquals(
                Set.of(),
                notifier.legacySubscriptionsForTest(McpNotifier.ANONYMOUS),
                "the clients that send no session share theirs, until their last stream ends");
        assertEquals("abc", McpNotifier.client("abc"));
        assertEquals(McpNotifier.ANONYMOUS, McpNotifier.client(null));
        assertEquals(McpNotifier.ANONYMOUS, McpNotifier.client("a b"), "a session id is visible ASCII only");
        assertEquals(McpNotifier.ANONYMOUS, McpNotifier.client("x".repeat(129)));
    }

    /**
     * MCP review 2026-11-29, finding 16: a stream's queue was unbounded, so a client that stopped reading grew it for
     * good while its pump sat in a write that never returned. Such a client is dropped: the pump is let out of the
     * write and the stream ends, leaving its pooled thread without the interrupt.
     */
    @Test
    void aClientThatStopsReadingIsDroppedRatherThanQueuedForever() throws Exception {
        McpNotifier.Stream stream = notifier.openLegacyWithoutWatchForTest(McpNotifier.ANONYMOUS);
        CountDownLatch writing = new CountDownLatch(1);
        CountDownLatch never = new CountDownLatch(1);
        OutputStream stuck = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                writing.countDown();
                try {
                    never.await(); // a client that reads nothing: the socket's buffer is full
                } catch (InterruptedException e) {
                    throw new InterruptedIOException("interrupted");
                }
            }
        };
        AtomicBoolean leftInterrupted = new AtomicBoolean(true);
        Thread pump = Thread.ofPlatform().start(() -> {
            stream.pump(stuck, null, () -> null);
            leftInterrupted.set(Thread.currentThread().isInterrupted());
        });
        notifier.resourcesChanged();
        assertTrue(writing.await(10, TimeUnit.SECONDS), "the pump is in its write");
        for (int i = 0; i <= McpNotifier.QUEUE_LIMIT; i++) {
            notifier.resourcesChanged();
        }
        pump.join(10_000);
        assertFalse(pump.isAlive(), "the dropped stream's pump ended");
        assertEquals(0, notifier.streamCount(), "and the stream is gone");
        assertFalse(leftInterrupted.get(), "the thread goes back to its pool without the interrupt");
        never.countDown();
    }

    /**
     * MCP review 2026-11-29, finding 17: the watch's executor was never shut down, so each server (each MCP enable
     * makes one) left an idle {@code mcp-watch} thread behind. It now ends with the last stream, and with a stop.
     */
    @Test
    void theWatchThreadEndsWithTheLastStreamAndWithAStop() throws Exception {
        McpNotifier.Stream stream = notifier.openLegacy(McpNotifier.ANONYMOUS, null);
        Await.until(() -> notifier.watchThreadForTest() != null, "the watch started");
        Thread first = notifier.watchThreadForTest();
        assertNotNull(first);
        notifier.resourcesChanged();
        stream.pump(GONE, null, () -> null); // the last stream ends
        first.join(10_000);
        assertFalse(first.isAlive(), "no idle mcp-watch thread is left behind");

        notifier.openLegacy(McpNotifier.ANONYMOUS, null);
        Await.until(
                () -> notifier.watchThreadForTest() != null && notifier.watchThreadForTest() != first,
                "a new stream starts a new watch");
        Thread second = notifier.watchThreadForTest();
        assertNotNull(second);
        notifier.closeAll(); // the server stops
        second.join(10_000);
        assertFalse(second.isAlive(), "stopping the server ends the watch");
    }

    /**
     * A watch that stopped and started again begins from nothing seen: a file that changed while no stream was open
     * is not reported to the next stream as an update. {@link #theWatchThreadEndsWithTheLastStreamAndWithAStop} only
     * reaches this reset when the new watch's first look beats its {@code closeAll()}, which left the package's line
     * coverage under its floor in the runs where it lost (CI, 2026-12-06).
     */
    @Test
    void aRestartedWatchStartsFromNothingSeen() {
        McpNotifier.Stream first = notifier.openLegacy(McpNotifier.ANONYMOUS, null);
        notifier.subscribeLegacy(McpNotifier.ANONYMOUS, file);
        notifier.tick(); // the file's stamp is recorded
        notifier.resourcesChanged(); // something to write, which fails
        first.pump(GONE, null, () -> null); // the last stream ends, and the watch with it

        bridge.stamp.incrementAndGet(); // the file changes while no one is watching
        McpNotifier.Stream next = notifier.openLegacyWithoutWatchForTest(McpNotifier.ANONYMOUS);
        notifier.subscribeLegacy(McpNotifier.ANONYMOUS, file);
        notifier.tick();
        assertEquals(0, next.queuedForTest(), "the new watch's first look only records what is there");

        bridge.stamp.incrementAndGet();
        notifier.tick();
        assertEquals(1, next.queuedForTest(), "a change after that is reported");
    }

    /**
     * MCP review 2026-11-29, finding 18: {@code stop()} spun with {@code onSpinWait} for up to a second while a
     * stream had not ended, burning that thread (a carrier, on a virtual one). It now waits.
     */
    @Test
    void stopWaitsForAStreamThatDoesNotEndWithoutSpinning(@TempDir Path dir) throws Exception {
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        assumeTrue(threads.isCurrentThreadCpuTimeSupported(), "no thread CPU time on this JVM");
        threads.setThreadCpuTimeEnabled(true);
        McpServer server = new McpServer(bridge, dir);
        server.start();
        server.notifierForTest().openLegacyWithoutWatchForTest(McpNotifier.ANONYMOUS); // never pumped: never ends
        long cpu = threads.getCurrentThreadCpuTime();
        long wall = System.nanoTime();
        server.stop();
        long cpuMillis = TimeUnit.NANOSECONDS.toMillis(threads.getCurrentThreadCpuTime() - cpu);
        long wallMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - wall);
        assertTrue(wallMillis >= McpServer.STOP_WAIT_MILLIS / 2, "it did wait for the stream: " + wallMillis + " ms");
        assertTrue(cpuMillis < 250, "waiting costs no CPU, spinning did: " + cpuMillis + " ms of " + wallMillis);
    }
}
