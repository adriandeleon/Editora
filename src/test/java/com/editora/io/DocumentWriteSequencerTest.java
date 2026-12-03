package com.editora.io;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentWriteSequencerTest {

    @Test
    void aNewerTicketSuppressesAnOlderQueuedWrite() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        Path file = Path.of("file.txt");
        try (var old = sequencer.begin(file);
                var current = sequencer.begin(file)) {
            assertFalse(old.runIfCurrent(() -> true).executed());
            assertTrue(current.runIfCurrent(() -> true).executed());
        }
    }

    @Test
    void ticketsForDifferentPathsDoNotSupersedeEachOther() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        try (var first = sequencer.begin(Path.of("one.txt"));
                var second = sequencer.begin(Path.of("two.txt"))) {
            assertTrue(first.runIfCurrent(() -> true).executed());
            assertTrue(second.runIfCurrent(() -> true).executed());
        }
    }

    @Test
    void explicitSupersedeInvalidatesOutstandingTicket() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        Path file = Path.of("file.txt");
        try (var ticket = sequencer.begin(file)) {
            sequencer.supersede(file);
            assertFalse(ticket.runIfCurrent(() -> true).executed());
        }
    }

    @Test
    void ticketInvalidationDoesNotCancelANewerOwner() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        Path file = Path.of("file.txt");
        try (var old = sequencer.begin(file);
                var current = sequencer.begin(file)) {
            old.invalidate();
            assertFalse(old.runIfCurrent(() -> true).executed());
            assertTrue(current.runIfCurrent(() -> true).executed());
        }
    }

    @Test
    void currentTicketCanInvalidateItself() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        try (var ticket = sequencer.begin(Path.of("file.txt"))) {
            ticket.invalidate();
            assertFalse(ticket.runIfCurrent(() -> true).executed());
        }
    }

    @Test
    void supersedeNeverWaitsForAnInFlightWrite() throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        Path file = Path.of("file.txt");
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
                var ticket = sequencer.begin(file)) {
            var write = executor.submit(() -> ticket.runIfCurrent(() -> {
                entered.countDown();
                try {
                    release.await(); // held until supersede has returned: one that waited for it never would
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return true;
            }));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                var supersede = executor.submit(() -> sequencer.supersede(file));
                // Returning at all is the proof; the bound only ends a test that would otherwise hang.
                supersede.get(Await.DEFAULT_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            } finally {
                release.countDown(); // before the executor's close waits for the held write
            }
            write.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void aNewerTicketPreventsAnOlderStagedCommit(@TempDir Path dir) throws Exception {
        DocumentWriteSequencer sequencer = new DocumentWriteSequencer();
        Path file = Files.writeString(dir.resolve("file.txt"), "baseline");
        CountDownLatch staged = new CountDownLatch(1);
        CountDownLatch checkCommit = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor();
                var old = sequencer.begin(file)) {
            var oldWrite =
                    executor.submit(() -> old.runIfCurrent(() -> AtomicFileWrite.writeIf(file, "old".getBytes(), () -> {
                        staged.countDown();
                        try {
                            checkCommit.await();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return false;
                        }
                        return old.isCurrent();
                    })));
            assertTrue(staged.await(5, TimeUnit.SECONDS));
            try (var current = sequencer.begin(file)) {
                checkCommit.countDown();
                var oldOutcome = oldWrite.get(5, TimeUnit.SECONDS);
                assertTrue(oldOutcome.executed());
                assertFalse(oldOutcome.value());

                var currentOutcome = current.runIfCurrent(() -> {
                    AtomicFileWrite.write(file, "current".getBytes());
                    return true;
                });
                assertTrue(currentOutcome.executed());
            }
        } finally {
            checkCommit.countDown();
        }
        assertTrue("current".equals(Files.readString(file)));
    }
}
