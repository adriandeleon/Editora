package com.editora.process;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Killing a process tree never kills a process that started before the tree's root. {@link Process#descendants()}
 * goes by parent pid and checks start times only while the root is in the process table; once the root has exited
 * it lists every process naming the root's pid as its parent, and on Windows that can be a process whose real parent
 * died long ago (the boot-time children of {@code smss.exe}). From 2026-11-29 the Windows FX CI lane's machine went
 * down about once in seven runs inside the Git test classes; this is the walk that could do it.
 */
class ProcessRegistryStaleParentTest {

    static final Instant ROOT_START = Instant.parse("2026-12-01T06:00:00Z");

    @Test
    void theWalkAfterTheGracePeriodKillsTheRootsChildrenButNotAnOlderProcessThatNamesItsPid() throws Exception {
        FakeHandle child = new FakeHandle(5001, ROOT_START.plusSeconds(1));
        FakeHandle bootTime = new FakeHandle(612, ROOT_START.minus(Duration.ofHours(2))); // csrss.exe, say
        FakeProcess root = new FakeProcess(ROOT_START, List.of(child, bootTime));

        ProcessRegistry.killTree(root);
        ProcessRegistry.afterGraceForTest().get(30, TimeUnit.SECONDS);

        assertTrue(child.asked > 0, "the root's own child is ended");
        assertEquals(0, bootTime.asked, "a process older than the root was killed: it is not the root's");
    }

    @Test
    void aRootThatHasAlreadyExitedTakesNothingWithIt() throws Exception {
        FakeHandle bootTime = new FakeHandle(612, ROOT_START.minus(Duration.ofHours(2)));
        FakeProcess root = new FakeProcess(ROOT_START, List.of(bootTime));
        root.alive = false; // never seen running: its start, and so its children, cannot be told apart

        ProcessRegistry.killTree(root);
        ProcessRegistry.afterGraceForTest().get(30, TimeUnit.SECONDS);

        assertEquals(0, bootTime.asked, "an exited root's pid named someone else's process, and it was killed");
    }

    /** A process as the JDK sees it: alive, with a start time and the descendants the OS lists for it. */
    static final class FakeHandle implements ProcessHandle {
        private final long pid;
        private final @Nullable Instant start;
        private final List<ProcessHandle> descendants;
        volatile boolean alive = true;
        volatile int asked;

        FakeHandle(long pid, @Nullable Instant start) {
            this(pid, start, List.of());
        }

        FakeHandle(long pid, @Nullable Instant start, List<ProcessHandle> descendants) {
            this.pid = pid;
            this.start = start;
            this.descendants = descendants;
        }

        @Override
        public long pid() {
            return pid;
        }

        @Override
        public Optional<ProcessHandle> parent() {
            return Optional.empty();
        }

        @Override
        public Stream<ProcessHandle> children() {
            return descendants.stream();
        }

        @Override
        public Stream<ProcessHandle> descendants() {
            return descendants.stream();
        }

        @Override
        public Info info() {
            return new FakeInfo(start);
        }

        @Override
        public CompletableFuture<ProcessHandle> onExit() {
            return new CompletableFuture<>();
        }

        @Override
        public boolean supportsNormalTermination() {
            return true;
        }

        @Override
        public boolean destroy() {
            asked++;
            return true;
        }

        @Override
        public boolean destroyForcibly() {
            asked++;
            return true;
        }

        @Override
        public boolean isAlive() {
            return alive;
        }

        @Override
        public int compareTo(ProcessHandle other) {
            return Long.compare(pid, other.pid());
        }
    }

    private record FakeInfo(@Nullable Instant start) implements ProcessHandle.Info {
        @Override
        public Optional<String> command() {
            return Optional.of("fake");
        }

        @Override
        public Optional<String> commandLine() {
            return Optional.of("fake");
        }

        @Override
        public Optional<String[]> arguments() {
            return Optional.empty();
        }

        @Override
        public Optional<Instant> startInstant() {
            return Optional.ofNullable(start);
        }

        @Override
        public Optional<Duration> totalCpuDuration() {
            return Optional.empty();
        }

        @Override
        public Optional<String> user() {
            return Optional.empty();
        }
    }

    /** A root that exits when destroyed, after which the OS still lists the same processes under its pid. */
    private static final class FakeProcess extends Process {
        private final Instant start;
        private final List<ProcessHandle> listed;
        volatile boolean alive = true;

        FakeProcess(Instant start, List<ProcessHandle> listed) {
            this.start = start;
            this.listed = listed;
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() {
            return 0;
        }

        @Override
        public int exitValue() {
            return 0;
        }

        @Override
        public void destroy() {
            alive = false;
        }

        @Override
        public Process destroyForcibly() {
            alive = false;
            return this;
        }

        @Override
        public boolean isAlive() {
            return alive;
        }

        @Override
        public long pid() {
            return 4242;
        }

        @Override
        public ProcessHandle.Info info() {
            return new FakeInfo(alive ? start : null);
        }

        @Override
        public Stream<ProcessHandle> descendants() {
            return listed.stream();
        }

        @Override
        public CompletableFuture<Process> onExit() {
            return new CompletableFuture<>();
        }
    }

    @Test
    void theFakeRootStopsSayingItsStartOnceItHasExited() {
        FakeProcess root = new FakeProcess(ROOT_START, List.of());
        assertTrue(root.info().startInstant().isPresent());
        root.destroy();
        assertFalse(root.info().startInstant().isPresent());
    }
}
