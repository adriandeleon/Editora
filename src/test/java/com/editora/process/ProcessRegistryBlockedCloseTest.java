package com.editora.process;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.base.Os;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One process whose end blocks never keeps another from being ended. Every grace period, and every kill asked for on
 * the FX thread, runs on one thread; on Windows, closing a pipe another thread is reading waits until that read
 * ends, so a program that left something holding its output stopped every later Stop and terminal close until
 * Editora was restarted.
 */
class ProcessRegistryBlockedCloseTest {

    @Test
    void aPipeWhoseCloseBlocksDoesNotKeepTheNextProcessFromBeingKilled() throws Exception {
        CountDownLatch closing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        InputStream held = new InputStream() {
            @Override
            public int read() {
                return -1;
            }

            @Override
            public void close() {
                closing.countDown();
                awaitQuietly(release);
            }
        };
        StubProcess first = new StubProcess(held);
        StubProcess second = new StubProcess(InputStream.nullInputStream());
        try {
            ProcessRegistry.killTree(first);
            assertTrue(closing.await(30, TimeUnit.SECONDS), "precondition: the first one's pipe is being closed");

            ProcessRegistry.killTree(second);

            assertTrue(second.forced.await(30, TimeUnit.SECONDS), "the second process was never force-killed");
        } finally {
            release.countDown(); // the thread is this JVM's only one: later tests need it back
        }
    }

    /**
     * The same with real processes, for Windows, where it happened: the killed program left one behind that holds its
     * stderr and that the walk no longer finds (its own parent has gone), while a reader waits on that stderr.
     */
    @Test
    void aSurvivorHoldingAKilledProgramsPipeDoesNotKeepTheNextProcessFromBeingKilled() throws Exception {
        List<String> command = Os.isWindows()
                ? List.of(
                        "cmd",
                        "/c",
                        "cmd /c start /b ping -n 30 127.0.0.1 >nul & echo up & ping -n 60 127.0.0.1 >nul 2>nul")
                : List.of("/bin/sh", "-c", "(sleep 30 >/dev/null &); echo up; exec sleep 60 2>/dev/null");
        Process first = new ProcessBuilder(command).start();
        StubProcess second = new StubProcess(InputStream.nullInputStream());
        try {
            BufferedReader out = new BufferedReader(new InputStreamReader(first.getInputStream()));
            assertEquals("up", out.readLine().strip(), "precondition: the survivor has started");
            Thread reader = Thread.ofPlatform().daemon().start(() -> {
                try {
                    first.getErrorStream().transferTo(OutputStream.nullOutputStream());
                } catch (IOException closed) {
                    // the close this test is about
                }
            });

            ProcessRegistry.killTree(first);
            assertTrue(first.waitFor(10, TimeUnit.SECONDS), "precondition: the program ended");
            assertTrue(reader.isAlive(), "precondition: something still holds its stderr");
            ProcessRegistry.killTree(second);

            assertTrue(second.forced.await(12, TimeUnit.SECONDS), "the second process was never force-killed");
        } finally {
            first.destroyForcibly();
        }
    }

    @Test
    void aTerminalWhoseHangUpBlocksIsStillForceKilled() {
        CountDownLatch release = new CountDownLatch(1);
        StubShell shell = new StubShell(release);
        try {
            CompletableFuture<Void> asked = new CompletableFuture<>();
            Thread.ofPlatform().daemon().start(() -> {
                ProcessRegistry.killTree(shell);
                asked.complete(null);
            });

            assertDoesNotThrow(() -> asked.get(30, TimeUnit.SECONDS), "killTree waited for the hang-up");
            assertDoesNotThrow(
                    () -> assertTrue(shell.forced.await(30, TimeUnit.SECONDS), "the shell was never force-killed"));
        } finally {
            release.countDown();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** A process that ignores the polite end and notes the forced one. */
    private static class StubProcess extends Process {
        final CountDownLatch forced = new CountDownLatch(1);
        private final InputStream out;

        StubProcess(InputStream out) {
            this.out = out;
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return out;
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            forced.await();
            return 1;
        }

        @Override
        public int exitValue() {
            if (isAlive()) {
                throw new IllegalThreadStateException("still running");
            }
            return 1;
        }

        @Override
        public boolean isAlive() {
            return forced.getCount() > 0;
        }

        @Override
        public long pid() {
            return 4243;
        }

        @Override
        public void destroy() {
            // ignored, as a program that handles SIGTERM may
        }

        @Override
        public Process destroyForcibly() {
            forced.countDown();
            return this;
        }
    }

    private static final class StubShell extends StubProcess implements ProcessRegistry.HangsUp {
        private final CountDownLatch release;

        StubShell(CountDownLatch release) {
            super(InputStream.nullInputStream());
            this.release = release;
        }

        @Override
        public void hangUp() {
            awaitQuietly(release);
        }
    }
}
