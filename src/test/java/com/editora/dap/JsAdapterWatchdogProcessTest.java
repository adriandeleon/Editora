package com.editora.dap;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.base.Os;
import com.editora.run.PythonInterpreters;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A local js-debug server ends when the Editora that started it is gone (2026-12-11: 30 servers from killed test and
 * screenshot runs were still listening ten days on). A stand-in server that listens like {@code dapDebugServer.js} and
 * never reads stdin is started with {@link JsAdapterWatchdog#command}, as Editora starts js-debug, and its stdin closed
 * as the OS closes it when Editora's process ends.
 */
class JsAdapterWatchdogProcessTest {

    @TempDir
    Path tmp;

    /** Listens on a port it picks, says so as js-debug does, and never reads stdin. */
    private static final String SERVER = """
            require('net').createServer().listen(0, '127.0.0.1', function () {
              console.log('Debug server listening at 127.0.0.1:' + this.address().port);
            });
            """;

    private static String node() {
        String node = PythonInterpreters.onAugmentedPath("node").orElse(null);
        assumeTrue(node != null, "needs node on the PATH");
        return node;
    }

    private Process started(List<String> command) throws Exception {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
        String line = out.readLine();
        assertNotNull(line, "the server started");
        assertTrue(line.startsWith("Debug server listening at"), line);
        return p;
    }

    @Test
    void theServerEndsWhenItsStdinCloses() throws Exception {
        Path server = Files.writeString(tmp.resolve("dapDebugServer.js"), SERVER);
        List<String> command = JsAdapterWatchdog.command(node(), server);
        assertEquals("--require", command.get(1), "the watchdog loads first");
        assertEquals(List.of(server.toString(), "0", "127.0.0.1"), command.subList(3, 6), "then js-debug's own");
        Process p = started(command);
        try {
            p.getOutputStream().close(); // what the OS does when Editora's process ends, however it ended
            assertTrue(p.waitFor(15, TimeUnit.SECONDS), "the server ended with Editora");
            assertEquals(0, p.exitValue());
        } finally {
            p.destroyForcibly();
        }
    }

    @Test
    void theServersWorkerThreadsKeepRunning() throws Exception {
        // js-debug hashes scripts in a worker thread, and node loads the watchdog there too, where stdin ends at once.
        // When that ended the thread, no breakpoint stop showed a frame (Node.js integration lane, 2026-12-11).
        Path server = Files.writeString(tmp.resolve("dapDebugServer.js"), """
                const { Worker } = require('worker_threads');
                const w = new Worker(`
                  const { parentPort } = require('worker_threads');
                  process.stdin.on('end', () => parentPort.postMessage('the worker outlived its stdin'));
                  process.stdin.resume();`, { eval: true });
                w.on('message', m => { console.log(m); process.exit(0); });
                w.on('exit', c => { console.log('the worker ended'); process.exit(0); });
                """);
        Process p = new ProcessBuilder(JsAdapterWatchdog.command(node(), server))
                .redirectErrorStream(true)
                .start();
        try { // stdin stays open: Editora is still running
            String line =
                    new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8)).readLine();
            assertEquals("the worker outlived its stdin", line);
        } finally {
            p.destroyForcibly();
            p.waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void aNodeChildOfTheServerIsLeftAlone() throws Exception {
        // A node child js-debug starts with its own arguments loads the watchdog too; its stdin is not Editora's.
        Path child = Files.writeString(tmp.resolve("child.js"), SERVER);
        Process p = started(JsAdapterWatchdog.command(node(), child));
        try {
            p.getOutputStream().close();
            assertFalse(p.waitFor(1500, TimeUnit.MILLISECONDS), "only the server ends with its stdin");
        } finally {
            p.destroyForcibly();
            p.waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void withoutTheWatchdogTheSameServerOutlivesItsStdin() throws Exception {
        // The leak itself: what Editora started before the watchdog.
        Path server = Files.writeString(tmp.resolve("dapDebugServer.js"), SERVER);
        Process p = started(List.of(node(), server.toString(), "0", "127.0.0.1"));
        try {
            p.getOutputStream().close();
            assertFalse(p.waitFor(1500, TimeUnit.MILLISECONDS), "a server that never reads stdin stays");
        } finally {
            p.destroyForcibly();
            p.waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void theScriptIsWrittenOnceAndOnlyThisUserCanWriteIt() throws Exception {
        Path a = JsAdapterWatchdog.script();
        assertNotNull(a);
        assertEquals(a, JsAdapterWatchdog.script(), "one file per run");
        assertEquals(JsAdapterWatchdog.SCRIPT, Files.readString(a));
        if (!Os.isWindows()) {
            assertFalse(
                    Files.getPosixFilePermissions(a).contains(java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE),
                    "no other user can change what node loads");
        }
    }
}
