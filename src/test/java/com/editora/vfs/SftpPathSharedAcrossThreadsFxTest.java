package com.editora.vfs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One remote path read from several threads at once, as the editor does: a file's load reads its attributes while
 * the tab's own looks (may it be written? does a save need the administrator?) read them on other threads, through
 * the same {@link Path}. Apache MINA's SFTP path keeps the attributes of a read in the path itself, for as long as
 * any read of it is under way, and counts those reads in a plain field. Shared between threads, one thread's read
 * answered another's from that cache (old attributes), and a lost count threw {@code IllegalStateException:
 * SftpPathImpl.cacheAttributes(boolean) not properly nested}: the file failed to open ("Failed to open: ...", the
 * GitRemoteWindowFxTest flake).
 */
@Tag("fx")
class SftpPathSharedAcrossThreadsFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage(); // the fixture's connection hands its result back on the FX thread
    }

    /** A read of {@code path}'s size on a thread of its own, with what it saw. */
    private static final class Read {
        final AtomicLong size = new AtomicLong(-1);
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final Thread thread;

        Read(String name, Path path) {
            thread = Thread.ofPlatform().name(name).start(() -> {
                try {
                    size.set(Files.readAttributes(path, BasicFileAttributes.class)
                            .size());
                } catch (Throwable t) {
                    failure.set(t);
                }
            });
        }

        /** Done, or stopped where it waits: for its answer from the host, or for another read of the path. */
        boolean settled() {
            Thread.State state = thread.getState();
            return state == Thread.State.TERMINATED
                    || state == Thread.State.WAITING
                    || state == Thread.State.TIMED_WAITING
                    || state == Thread.State.BLOCKED;
        }

        long await() throws Throwable {
            thread.join(Duration.ofSeconds(30));
            assertTrue(!thread.isAlive(), thread.getName() + " finished");
            if (failure.get() != null) {
                throw failure.get();
            }
            return size.get();
        }
    }

    /**
     * Forces the interleaving: a first read is held at the host; a second read of the same path starts; the first is
     * answered while the second is still under way; the file then grows; and a third read starts. With MINA's own
     * path the third read was answered from the first one's cache — the size from before the file grew — without
     * asking the host. Each read must see the file as it is when it asks.
     */
    @Test
    void aReadOfAPathAnotherThreadIsReadingAsksTheHostItself(@TempDir Path dir) throws Throwable {
        try (EmbeddedSftpFixture sftp = EmbeddedSftpFixture.start(dir)) {
            Path onServer = Files.writeString(sftp.serverPath("a.txt"), "one\n");
            Path shared = sftp.remotePath("a.txt");
            List<EmbeddedSftpFixture.StatHold> holds = sftp.holdNextStats(2);
            try {
                Read first = new Read("first", shared);
                assertTrue(holds.get(0).arrived().await(30, TimeUnit.SECONDS), "the first read reached the host");
                Read second = new Read("second", shared);
                Await.until(second::settled, "the second read to wait (for the host, or for the first read)");

                holds.get(0).release().countDown();
                assertEquals(4L, first.await(), "the first read");
                assertTrue(holds.get(1).arrived().await(30, TimeUnit.SECONDS), "the second read reached the host");

                Files.writeString(onServer, "one\ntwo\n"); // the file grows while the second read is under way
                Read third = new Read("third", shared);
                Await.until(third::settled, "the third read to finish or to wait");

                holds.get(1).release().countDown();
                assertEquals(8L, second.await(), "the second read asked after the file grew");
                assertEquals(8L, third.await(), "the third read sees the file as it is, not the first read's answer");
            } finally {
                holds.forEach(hold -> hold.release().countDown());
            }
        }
    }

    /** Many reads of one path at once all arrive: none fails with "not properly nested". */
    @Test
    void attributesOfOnePathReadOnManyThreadsAtOnceAllArrive(@TempDir Path dir) throws Exception {
        try (EmbeddedSftpFixture sftp = EmbeddedSftpFixture.start(dir)) {
            Files.writeString(sftp.serverPath("a.txt"), "one\n");
            Path shared = sftp.remotePath("a.txt");
            ExecutorService pool = Executors.newFixedThreadPool(8);
            try {
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Long>> reads = new ArrayList<>();
                for (int t = 0; t < 8; t++) {
                    reads.add(pool.submit(() -> {
                        go.await();
                        long size = 0;
                        for (int i = 0; i < 400; i++) {
                            size = Files.readAttributes(shared, BasicFileAttributes.class)
                                    .size();
                        }
                        return size;
                    }));
                }
                go.countDown();
                for (Future<Long> read : reads) {
                    assertEquals(4L, read.get(2, TimeUnit.MINUTES), "every read sees the file");
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
