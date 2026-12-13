package com.editora.project;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.git.GitService;
import com.editora.process.CommandLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ProjectServicesRegistryTest {

    @TempDir
    Path work;

    /** A scheduler the test runs by hand: each scheduled task, and whether it was cancelled. */
    private static final class ManualScheduler implements ProjectServicesRegistry.Scheduler {
        final List<Runnable> tasks = new ArrayList<>();
        final List<Duration> delays = new ArrayList<>();
        final AtomicInteger cancelled = new AtomicInteger();

        @Override
        public Runnable schedule(Duration delay, Runnable task) {
            tasks.add(task);
            delays.add(delay);
            return cancelled::incrementAndGet;
        }
    }

    private final ManualScheduler scheduler = new ManualScheduler();
    private final AtomicInteger built = new AtomicInteger();
    private final ProjectServicesRegistry registry = new ProjectServicesRegistry(
            root -> {
                built.incrementAndGet();
                return ProjectServicesRegistry.newServices(root);
            },
            scheduler);

    @Test
    void acquireReleaseAndReacquireShareOneSetUntilItIdlesOut() throws Exception {
        Path folder = Files.createDirectories(work.resolve("p"));
        ProjectServicesRegistry.Lease a = registry.acquire(folder, "window:p");
        ProjectServicesRegistry.Lease b = registry.acquire(folder, "session:1");
        ProjectServices set = a.services();
        assertSame(set, b.services());
        assertEquals(1, built.get());
        assertEquals(2, registry.leaseCount(folder));
        assertSame(a.services(), registry.live(folder));

        a.close();
        a.close(); // twice is harmless
        assertEquals(1, registry.leaseCount(folder));
        assertTrue(scheduler.tasks.isEmpty(), "a set with a lease left is not scheduled to close");

        b.close();
        assertEquals(List.of(ProjectServicesRegistry.IDLE_CLOSE), scheduler.delays);
        assertEquals(Duration.ofMinutes(10), ProjectServicesRegistry.IDLE_CLOSE, "decision 7");
        assertNull(registry.live(folder), "an idle set is not live: no one works there");
        assertFalse(set.isClosed(), "not before the idle close runs");

        ProjectServicesRegistry.Lease c = registry.acquire(folder, "session:2");
        assertSame(set, c.services(), "acquired during the grace period: the same set");
        assertEquals(1, scheduler.cancelled.get(), "the pending idle close was cancelled");
        scheduler.tasks.get(0).run(); // a cancelled task that ran anyway changes nothing
        assertFalse(c.services().isClosed());
        c.close();
    }

    @Test
    void theIdleCloseFiresOnceAndANewLeaseBuildsAFreshSet() throws Exception {
        Path folder = Files.createDirectories(work.resolve("p"));
        ProjectServicesRegistry.Lease a = registry.acquire(folder, "session:1");
        ProjectServices first = a.services();
        GitService git = first.git();
        a.close();
        scheduler.tasks.get(0).run();
        assertTrue(first.isClosed());
        assertThrows(IllegalStateException.class, first::git);
        scheduler.tasks.get(0).run(); // fires once: a second run is a no-op
        assertTrue(first.isClosed());

        ProjectServicesRegistry.Lease b = registry.acquire(folder, "session:2");
        assertNotSame(first, b.services());
        assertNotSame(git, b.services().git());
        assertEquals(2, built.get());
        b.close();
    }

    @Test
    void aCloseCancelledTooLateNeverClosesTheSetBeforeItsOwnIdleTime() throws Exception {
        // Review L8: release schedules close A; an acquire cancels A while A already waits for the lock; a second
        // release schedules B. A must not close the set then: only B, after its own IDLE_CLOSE.
        Path folder = Files.createDirectories(work.resolve("p"));
        ProjectServicesRegistry.Lease first = registry.acquire(folder, "session:1");
        ProjectServices set = first.services();
        first.close(); // schedules A
        ProjectServicesRegistry.Lease second = registry.acquire(folder, "session:2"); // cancels A (too late)
        second.close(); // schedules B
        assertEquals(2, scheduler.tasks.size());

        scheduler.tasks.get(0).run(); // A runs anyway
        assertFalse(set.isClosed(), "a stale close task leaves the set to the newer one");
        scheduler.tasks.get(1).run(); // B
        assertTrue(set.isClosed(), "the newest close still closes the set");
    }

    @Test
    void aReleasedLeaseHandsOutNoServices() throws Exception {
        // Review L9: after close() the set may be closed or kept alive by another holder; it is not this holder's.
        Path folder = Files.createDirectories(work.resolve("p"));
        ProjectServicesRegistry.Lease lease = registry.acquire(folder, "session:1");
        lease.services();
        lease.close();
        IllegalStateException e = assertThrows(IllegalStateException.class, lease::services);
        assertTrue(e.getMessage().contains("session:1"), e.getMessage());
    }

    @Test
    void aSymlinkedPathGivesTheSameSet() throws Exception {
        Path folder = Files.createDirectories(work.resolve("real"));
        Path link;
        try {
            link = Files.createSymbolicLink(work.resolve("link"), folder);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            assumeTrue(false, "no symbolic links here: " + e);
            return;
        }
        ProjectServicesRegistry.Lease a = registry.acquire(folder, "window:p");
        ProjectServicesRegistry.Lease b = registry.acquire(link, "session:1");
        assertSame(a.services(), b.services());
        assertEquals(folder.toRealPath(), a.services().root());
        a.close();
        b.close();
    }

    @Test
    void aWorktreeInsideAProjectIsAFolderOfItsOwn() throws Exception {
        Path project = Files.createDirectories(work.resolve("p"));
        Path worktree = Files.createDirectories(project.resolve(".claude/worktrees/w"));
        ProjectServicesRegistry.Lease window = registry.acquire(project, "window:p");
        ProjectServicesRegistry.Lease session = registry.acquire(worktree, "session:1");
        assertNotSame(window.services(), session.services(), "decision 2: its own service set");
        assertEquals(2, registry.liveSets().size());
        window.close();
        session.close();
    }

    @Test
    void liveNeverBuildsASet() throws Exception {
        Path folder = Files.createDirectories(work.resolve("p"));
        assertNull(registry.live(folder));
        assertEquals(0, built.get());
    }

    @Test
    void closeAllStopsEverySetAndItsPendingCloses() throws Exception {
        Path held = Files.createDirectories(work.resolve("held"));
        Path idle = Files.createDirectories(work.resolve("idle"));
        ProjectServicesRegistry.Lease h = registry.acquire(held, "window:h");
        ProjectServicesRegistry.Lease i = registry.acquire(idle, "session:i");
        ProjectServices idleSet = i.services();
        i.close();
        registry.closeAll();
        assertTrue(h.services().isClosed());
        assertTrue(idleSet.isClosed());
        assertEquals(1, scheduler.cancelled.get());
        h.close(); // releasing a lease on a closed set schedules nothing
        assertEquals(1, scheduler.tasks.size());
    }

    @Test
    void theGitCommandLogReachesEverySubscriberUntilItLeaves() throws Exception {
        Path folder = Files.createDirectories(work.resolve("p"));
        ProjectServicesRegistry.Lease lease = registry.acquire(folder, "window:p");
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();
        Runnable leaveFirst =
                lease.services().subscribeGitLog(e -> first.add(e.argv().get(0)));
        lease.services().subscribeGitLog(new CommandLog() {
            @Override
            public void record(Entry entry) {
                second.add(entry.argv().get(0));
            }

            @Override
            public void started(List<String> argv) {
                second.add("started " + argv.get(0));
            }
        });
        lease.services().subscribeGitLog(e -> {
            throw new IllegalStateException("a broken console");
        });
        CommandLogMulticast log = lease.services().gitLogForTest();
        log.started(List.of("fetch"));
        log.record(new CommandLog.Entry(List.of("commit"), 0, "", null, 1));
        leaveFirst.run();
        log.record(new CommandLog.Entry(List.of("push"), 0, "", null, 1));
        assertEquals(List.of("commit"), first);
        assertEquals(List.of("started fetch", "commit", "push"), second);
        lease.close();
    }
}
