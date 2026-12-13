package com.editora.browser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Linux and macOS start of a piped browser, with a shell standing in for the browser: its fds 3 and 4 are the
 * FIFOs, nothing is left on disk, and an open the other side never makes is given up when that side ends or the wait
 * passes, its blocked thread let go.
 */
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "FIFOs and /bin/sh")
class PosixPipeLaunchTest {

    @TempDir
    Path dir;

    @Test
    void theShellOpensTheFifosAsFdsThreeAndFourThenBecomesTheProgram() {
        assertEquals(
                List.of(
                        "/bin/sh",
                        "-c",
                        PosixPipeLaunch.LAUNCHER,
                        "editora-browser",
                        "/t/in",
                        "/t/out",
                        "/usr/bin/chrome",
                        "--remote-debugging-pipe"),
                PosixPipeLaunch.command(
                        Path.of("/t/in"), Path.of("/t/out"), List.of("/usr/bin/chrome", "--remote-debugging-pipe")));
    }

    @Test
    void theProgramReadsFdThreeAndWritesFdFourAndNoFifoIsLeftOnDisk() throws Exception {
        // An echo of fd 3 to fd 4: what Editora sends comes back.
        PipedProcess p =
                PosixPipeLaunch.start(List.of("/bin/sh", "-c", "exec cat <&3 >&4"), Duration.ofSeconds(10), dir);
        try {
            try (Stream<Path> left = Files.list(dir)) {
                assertEquals(List.of(), left.toList(), "the FIFOs and their folder are gone once open");
            }
            p.toBrowser().write("ping\0".getBytes(StandardCharsets.UTF_8));
            p.toBrowser().close();
            assertEquals("ping\0", new String(p.fromBrowser().readAllBytes(), StandardCharsets.UTF_8));
            assertTrue(p.process().waitFor(10, TimeUnit.SECONDS), "it ended with its input");
        } finally {
            p.closeEnds();
            p.process().destroyForcibly();
        }
    }

    @Test
    void aFifoThatCannotBeMadeOrOpenedSaysSo() throws Exception {
        IOException notMade = assertThrows(
                IOException.class, () -> PosixPipeLaunch.mkfifo(dir.resolve("gone/in"), dir.resolve("gone/out")));
        assertTrue(notMade.getMessage().startsWith("mkfifo failed with"), notMade.getMessage());

        Path notAFifo = Files.createDirectories(dir.resolve("a-folder"));
        Process any = new ProcessBuilder("sleep", "30").start();
        try {
            IOException notOpened = assertThrows(
                    IOException.class,
                    () -> PosixPipeLaunch.open(any, notAFifo, dir.resolve("out"), Duration.ofSeconds(30)));
            assertTrue(notOpened.getMessage().contains("did not open"), notOpened.getMessage());
        } finally {
            any.destroyForcibly();
        }
    }

    @Test
    void anOpenTheOtherSideNeverMakesEndsWithThatSide() throws Exception {
        Path in = dir.resolve("in");
        Path out = dir.resolve("out");
        PosixPipeLaunch.mkfifo(in, out);
        Process ended = new ProcessBuilder("/bin/sh", "-c", "exit 0").start();
        IOException e =
                assertThrows(IOException.class, () -> PosixPipeLaunch.open(ended, in, out, Duration.ofSeconds(30)));
        assertTrue(e.getMessage().contains("ended before"), e.getMessage());
    }

    @Test
    void anOpenTheOtherSideNeverMakesEndsWhenTheWaitPasses() throws Exception {
        Path in = dir.resolve("in");
        Path out = dir.resolve("out");
        PosixPipeLaunch.mkfifo(in, out);
        Process silent = new ProcessBuilder("sleep", "30").start();
        try {
            long start = System.nanoTime();
            IOException e = assertThrows(
                    IOException.class, () -> PosixPipeLaunch.open(silent, in, out, Duration.ofMillis(300)));
            assertTrue(e.getMessage().contains("did not open"), e.getMessage());
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10), "not held by the blocked open");
        } finally {
            silent.destroyForcibly();
        }
    }
}
