package com.editora.process;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ProcessRunner} against real processes. It is the single chokepoint every subprocess in the app goes
 * through — git, mermaid, the build tools, LSP/DAP detection, external tools — so its timeout has to actually
 * bound a run, and it must never be possible for a child to wedge the calling thread forever.
 *
 * <p>POSIX shell utilities, so Windows sits these out.
 */
@DisabledOnOs(OS.WINDOWS)
class ProcessRunnerProcessTest {

    @Test
    void normalCommandsAreUnaffected(@TempDir Path dir) {
        ProcessRunner.Result r = ProcessRunner.run(dir, Duration.ofSeconds(10), List.of("echo", "hello"));
        assertEquals(0, r.exit());
        assertEquals("hello", r.out().strip());
        assertTrue(r.ok());
    }

    @Test
    void stderrIsCaptured(@TempDir Path dir) {
        ProcessRunner.Result r =
                ProcessRunner.run(dir, Duration.ofSeconds(10), List.of("sh", "-c", "echo oops >&2; exit 3"));
        assertEquals(3, r.exit());
        assertEquals("oops", r.err().strip());
    }

    /** A download goes to its file whole, past the 10 MiB a captured output keeps, and nothing of it is kept. */
    @Test
    void runToStreamWritesEveryByteToTheSink(@TempDir Path dir) throws Exception {
        java.io.ByteArrayOutputStream sink = new java.io.ByteArrayOutputStream();
        ProcessRunner.Result r = ProcessRunner.runToStream(
                dir,
                Duration.ofSeconds(30),
                List.of("sh", "-c", "head -c 12000000 /dev/zero; printf '\\377'; echo warn >&2"),
                Map.of(),
                sink,
                null);
        assertTrue(r.ok(), r.message());
        assertEquals(12_000_001, sink.size());
        assertEquals((byte) 0xFF, sink.toByteArray()[12_000_000]);
        assertEquals("", r.out());
        assertEquals("warn", r.err().strip());
    }

    /** A sink that cannot be written ends the run and says why. */
    @Test
    void runToStreamStopsWhenTheSinkFails(@TempDir Path dir) {
        java.io.OutputStream full = new java.io.OutputStream() {
            @Override
            public void write(int b) throws java.io.IOException {
                throw new java.io.IOException("No space left on device");
            }
        };
        ProcessRunner.Result r = ProcessRunner.runToStream(
                dir, Duration.ofSeconds(30), List.of("sh", "-c", "yes"), Map.of(), full, null);
        assertFalse(r.ok());
        assertTrue(r.err().contains("No space left on device"), r.err());
    }

    @Test
    void stdinIsPipedAndClosed(@TempDir Path dir) {
        ProcessRunner.Result r = ProcessRunner.run(dir, Duration.ofSeconds(10), List.of("cat"), Map.of(), "piped\n");
        assertEquals(0, r.exit(), "cat must see EOF and exit");
        assertEquals("piped", r.out().strip());
    }

    /**
     * {@code run} is for output Editora parses, so its child is pinned to the C locale; {@code
     * runInUserLocale} is for the user's own tools, whose child must see the locale exactly as Editora
     * inherited it. Before the split both forced {@code LC_ALL=C}, which made a JVM child treat file names as
     * ASCII and print {@code ?} for everything else.
     */
    @Test
    void onlyTheParsingRunnerForcesTheCLocaleOnItsChild(@TempDir Path dir) {
        List<String> printLcAll = List.of("sh", "-c", "printf %s \"${LC_ALL-<unset>}\"");
        String inherited = System.getenv("LC_ALL") == null ? "<unset>" : System.getenv("LC_ALL");

        assertEquals(
                "C", ProcessRunner.run(dir, Duration.ofSeconds(10), printLcAll).out());
        assertEquals(
                inherited,
                ProcessRunner.runInUserLocale(dir, Duration.ofSeconds(10), printLcAll)
                        .out());
        assertEquals(
                inherited,
                ProcessRunner.runInUserLocale(dir, Duration.ofSeconds(10), printLcAll, Map.of(), "ignored")
                        .out(),
                "the stdin-feeding form (External Tools) is a user tool too");
        assertEquals(
                "tr_TR.UTF-8",
                ProcessRunner.runInUserLocale(dir, Duration.ofSeconds(10), printLcAll, Map.of("LC_ALL", "tr_TR.UTF-8"))
                        .out(),
                "extraEnv still wins");
    }

    /**
     * The timeout used to be unreachable: stdout was drained inline on the calling thread, and
     * {@code waitFor(timeout)} only ran once that drain hit EOF — which needs the child to exit. So a child
     * that outlived its timeout was simply waited for. Measured before the fix: a 1 s timeout on {@code sleep
     * 5} returned after 5011 ms with exit=0.
     */
    @Test
    void theTimeoutActuallyBoundsARun(@TempDir Path dir) {
        long t0 = System.nanoTime();
        ProcessRunner.Result r = ProcessRunner.run(dir, Duration.ofMillis(300), List.of("sleep", "10"));
        long elapsed = (System.nanoTime() - t0) / 1_000_000;
        assertEquals(-1, r.exit());
        assertTrue(r.err().contains("timed out"), r.err());
        assertTrue(elapsed < 5_000, "should give up at ~300 ms, took " + elapsed + "ms");
    }

    /**
     * With no stdin to feed, the child's stdin must still be closed. Leaving it open meant anything that
     * reads stdin ({@code grep}, {@code cat}, {@code sort}, {@code jq}) blocked on input that could never
     * come — so it never exited, never closed stdout, and the inline drain never returned. The single-thread
     * service executor then blocked every later run for the session.
     */
    @Test
    void aChildThatReadsStdinSeesEofRatherThanHangingForever() throws Exception {
        AtomicReference<ProcessRunner.Result> result = new AtomicReference<>();
        Thread t = new Thread(
                () -> result.set(ProcessRunner.run(Path.of("/tmp"), Duration.ofSeconds(2), List.of("grep", "foo"))));
        t.setDaemon(true);
        t.start();
        t.join(15_000);
        assertFalse(t.isAlive(), "ProcessRunner wedged on a child waiting for stdin");
        assertEquals(1, result.get().exit(), "grep read EOF and found nothing");
    }

    /** A runaway tool must not be able to grow the capture buffer without bound (the app runs -Xmx2g). */
    @Test
    void capturedOutputIsCapped(@TempDir Path dir) {
        ProcessRunner.Result r =
                ProcessRunner.run(dir, Duration.ofSeconds(30), List.of("sh", "-c", "yes x | head -c 12000000"));
        assertEquals(0, r.exit(), "the child must not be blocked by the cap — keep draining, stop storing");
        assertTrue(r.outTruncated(), "a successful caller must be told that stdout is incomplete");
        assertFalse(r.errTruncated());
        assertTrue(r.out().length() <= 10 * 1024 * 1024, "captured " + r.out().length() + " bytes");
        assertTrue(
                r.out().length() > 1_000_000,
                "but it still captures a lot: " + r.out().length());
    }

    @Test
    void outputAtTheLimitIsCompleteButTheNextByteMarksItTruncated(@TempDir Path dir) {
        ProcessRunner.Result exact =
                ProcessRunner.run(dir, Duration.ofSeconds(30), List.of("sh", "-c", "head -c 10485760 /dev/zero"));
        ProcessRunner.Result over =
                ProcessRunner.run(dir, Duration.ofSeconds(30), List.of("sh", "-c", "head -c 10485761 /dev/zero"));

        assertFalse(exact.outTruncated());
        assertTrue(over.outTruncated());
        assertEquals(exact.out().length(), over.out().length());
    }

    // --- runLines: stop the child at the line that satisfies the caller -----------------------------------

    @Test
    void aStreamingRunIsKilledAtTheLineThatFillsTheCallersBudget(@TempDir Path dir) {
        // Prints forever: only stopping it ends the run before the 60 s timeout.
        List<String> endless = List.of("sh", "-c", "i=0; while :; do echo line $i; i=$((i+1)); done");
        List<String> seen = new ArrayList<>();
        long started = System.nanoTime();

        ProcessRunner.Result r = ProcessRunner.runLines(dir, Duration.ofSeconds(60), endless, line -> {
            seen.add(line);
            return seen.size() == 100;
        });

        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        assertEquals(100, seen.size(), "nothing is delivered after the stop");
        assertEquals("line 0", seen.get(0));
        assertEquals("line 99", seen.get(99));
        assertFalse(r.timedOut());
        assertTrue(elapsedMs < 30_000, "the child was killed, not waited for: " + elapsedMs + " ms");
    }

    @Test
    void aStreamingRunThatIsNeverStoppedDeliversEveryLineAndTheExitCode(@TempDir Path dir) {
        List<String> seen = new ArrayList<>();
        ProcessRunner.Result r = ProcessRunner.runLines(
                dir, Duration.ofSeconds(10), List.of("sh", "-c", "printf 'a\\nb\\nlast'; exit 1"), line -> {
                    seen.add(line);
                    return false;
                });
        assertEquals(List.of("a", "b", "last"), seen, "a final line without a line break still arrives");
        assertEquals(1, r.exit());
        assertFalse(r.outTruncated());
    }
}
