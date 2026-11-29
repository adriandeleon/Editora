package com.editora.terminal;

import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe ({@code -Dterminal.zombie.probe=true}): a pty4j shell's {@link ProcessHandle#onExit} completes when it
 * exits, and {@link ProcessHandle#isAlive} can still say true afterwards. pty4j reaps the shell on a thread of its
 * own, and until it has, the exited shell is a zombie that {@code isAlive()} counts as alive. This is why
 * {@code TerminalToolWindowFxTest}'s "shell ended" check passed only on a rerun now and then: it asked
 * {@code isAlive()} right after {@code onExit()}. It now takes {@code onExit()} as the answer. Measured here: 12 of
 * 200 shells. No deterministic form: nothing holds pty4j's reaper.
 */
@Tag("probe")
class PtyZombieAfterExitProbeTest {

    @Test
    void anExitedShellCanStillCountAsAliveUntilPty4jReapsIt() throws Exception {
        assumeTrue(Boolean.getBoolean("terminal.zombie.probe"), "set -Dterminal.zombie.probe=true");
        assumeTrue(!System.getProperty("os.name").startsWith("Windows"), "a POSIX shell");
        boolean seen = false;
        for (int i = 0; i < 1000 && !seen; i++) {
            PtyProcess shell = new PtyProcessBuilder(new String[] {"/bin/sh", "-c", "exit 0"}).start();
            var handle = ProcessHandle.of(shell.pid());
            if (handle.isPresent()) {
                handle.get().onExit().join();
                seen = handle.get().isAlive();
            }
            shell.waitFor();
        }
        assertTrue(seen, "no shell counted as alive after its onExit in 1000");
    }
}
