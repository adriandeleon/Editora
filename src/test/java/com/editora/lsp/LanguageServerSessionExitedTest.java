package com.editora.lsp;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LanguageServerSession#exited()} is what a replacement jdtls waits for before it takes the project's
 * {@code -data} workspace. It read complete whenever the session had no process yet, so a session disposed between
 * claiming its workspace and forking released the claim at once, and then forked a server onto it: the replacement
 * started on a locked workspace (LSP/DAP review 2026-12-06, L8). Now it completes only once start() has forked
 * nothing, or the process it forked has gone.
 */
class LanguageServerSessionExitedTest {

    @TempDir
    Path root;

    private LanguageServerSession session(List<String> command) {
        return new LanguageServerSession(
                new LspServerRegistry.ServerSpec("exit-test", command, List.of()),
                root,
                params -> {},
                (type, message) -> {});
    }

    private static List<String> javaVersion() {
        return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-version");
    }

    @Test
    void aSessionDisposedWhileItsStartIsUnderWayHasNotExitedBeforeTheFork() throws Exception {
        LanguageServerSession s = session(javaVersion());
        AtomicBoolean exitedAtDispose = new AtomicBoolean(true);
        s.beforeForkForTest = () -> {
            s.dispose(); // the window closed (or the server was restarted) while start() was on its way
            exitedAtDispose.set(s.exited().isDone());
        };

        assertFalse(s.start(), "a session disposed during its start does not start");

        assertFalse(exitedAtDispose.get(), "exited() must not read complete while a fork is still to come");
        Await.until(() -> s.exited().isDone(), "the forked process to be killed and gone", Duration.ofSeconds(30));
        assertEquals(LanguageServerSession.Phase.DISPOSED, s.phase());
    }

    @Test
    void aStartThatForksNothingCompletesExited() {
        LanguageServerSession s = session(List.of("editora-no-such-language-server-" + System.nanoTime()));
        AtomicBoolean exitedBeforeFork = new AtomicBoolean(true);
        s.beforeForkForTest = () -> exitedBeforeFork.set(s.exited().isDone());

        assertFalse(s.start(), "the command does not exist");

        assertFalse(exitedBeforeFork.get(), "before the fork it was not known yet");
        assertTrue(s.exited().isDone(), "start() returned without a process: nothing is left to wait for");
        assertTrue(s.startFailed());
    }

    @Test
    void aSessionDisposedBeforeItsStartBeganHasExitedAndNeverForks() {
        LanguageServerSession s = session(javaVersion());
        AtomicBoolean forkAttempted = new AtomicBoolean();
        s.beforeForkForTest = () -> forkAttempted.set(true);

        s.dispose();
        assertTrue(s.exited().isDone(), "no start can fork a process for a disposed session");

        assertFalse(s.start());
        assertFalse(forkAttempted.get(), "a disposed session's start forks nothing");
    }

    @Test
    void thePhaseOnlyMovesForward() {
        LanguageServerSession s = session(javaVersion());
        assertEquals(LanguageServerSession.Phase.STARTING, s.phase());
        s.initializedForTest();
        assertEquals(LanguageServerSession.Phase.READY, s.phase());
        s.simulateServerDeathForTest();
        assertEquals(LanguageServerSession.Phase.DEAD, s.phase());
        assertTrue(s.ended());
        assertFalse(s.isDisposed(), "a crash is not a teardown");
        s.dispose();
        assertEquals(LanguageServerSession.Phase.DISPOSED, s.phase());
        s.initializedForTest(); // a late handshake answer cannot bring it back
        assertEquals(LanguageServerSession.Phase.DISPOSED, s.phase());
    }
}
