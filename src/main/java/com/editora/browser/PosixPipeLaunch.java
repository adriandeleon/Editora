package com.editora.browser;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * Starts the browser on Linux and macOS with its DevTools pipe ({@code --remote-debugging-pipe}), with no native code.
 * Java's {@link ProcessBuilder} passes only fds 0 to 2, so two FIFOs are made in a new {@code 0700} folder, and {@code
 * /bin/sh} opens them as the browser's fds 3 and 4 before it becomes the browser ({@link #LAUNCHER}: {@code exec}, so
 * the pid is the browser's). Editora opens the other ends, and the FIFOs and their folder are deleted once both sides
 * hold them: nothing is left on disk, and no other program can open them.
 */
final class PosixPipeLaunch {

    /**
     * {@code $1} the FIFO the browser reads (its fd 3), {@code $2} the one it writes (its fd 4), then the browser's own
     * command line. {@code sh} opens the reading end first and Editora the writing end first, so neither waits on the
     * other.
     */
    static final String LAUNCHER = "in=$1; out=$2; shift 2; exec \"$@\" 3<\"$in\" 4>\"$out\"";

    /** What the shell's {@code exec} answers when the program is not there, or is not a program. */
    static final int NOT_FOUND = 127;

    static final int NOT_EXECUTABLE = 126;

    private static final long LOOK_MS = 25;

    private PosixPipeLaunch() {}

    /** The command that starts {@code argv} with the FIFOs {@code in} and {@code out} as its fds 3 and 4. Pure. */
    static List<String> command(Path in, Path out, List<String> argv) {
        List<String> cmd = new ArrayList<>(List.of("/bin/sh", "-c", LAUNCHER, "editora-browser"));
        cmd.add(in.toString());
        cmd.add(out.toString());
        cmd.addAll(argv);
        return cmd;
    }

    /**
     * Starts {@code argv} (output and errors merged, the user's environment) and opens its pipe, waiting up to {@code
     * wait} for the shell to open its ends. Throws when the shell cannot start, or when it ends or hangs before it opens
     * them; the process is ended then.
     */
    static PipedProcess start(List<String> argv, Duration wait) throws IOException, InterruptedException {
        return start(argv, wait, Path.of(System.getProperty("java.io.tmpdir")));
    }

    /** As {@link #start(List, Duration)}, with the FIFOs' folder made in {@code parent}. */
    static PipedProcess start(List<String> argv, Duration wait, Path parent) throws IOException, InterruptedException {
        Path dir = Files.createTempDirectory(parent, "editora-browser-pipe-");
        Path in = dir.resolve("in");
        Path out = dir.resolve("out");
        try {
            ChromiumProcess.ownerOnly(dir);
            mkfifo(in, out);
            ProcessBuilder pb = new ProcessBuilder(command(in, out, argv)).redirectErrorStream(true);
            ProcessRunner.applyUserEnv(pb); // the user's locale: the pages' language is theirs
            Process process = pb.start();
            try {
                return open(process, in, out, wait);
            } catch (IOException | InterruptedException | RuntimeException e) {
                ProcessRegistry.killTree(process);
                throw e;
            }
        } finally {
            Files.deleteIfExists(in); // the open ends stay open; the names go
            Files.deleteIfExists(out);
            Files.deleteIfExists(dir);
        }
    }

    static void mkfifo(Path in, Path out) throws IOException, InterruptedException {
        ProcessBuilder pb =
                new ProcessBuilder("mkfifo", "-m", "600", in.toString(), out.toString()).redirectErrorStream(true);
        ProcessRunner.applyStandardEnv(pb); // its failure is put in a log line: English
        Process mk = pb.start();
        String said = new String(mk.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        if (!mk.waitFor(10, TimeUnit.SECONDS)) {
            mk.destroyForcibly();
            throw new IOException("mkfifo did not finish");
        }
        if (mk.exitValue() != 0) {
            throw new IOException("mkfifo failed with " + mk.exitValue() + (said.isEmpty() ? "" : ": " + said));
        }
    }

    /**
     * Opens Editora's ends: the writing end of {@code in}, then the reading end of {@code out}, each blocking until the
     * shell opens its own. When the shell ends or {@code wait} passes first, the blocked open is let go by opening the
     * FIFOs for both reading and writing (which never blocks), and the open fails.
     */
    static PipedProcess open(Process process, Path in, Path out, Duration wait)
            throws IOException, InterruptedException {
        CompletableFuture<PipedProcess> opened = new CompletableFuture<>();
        Thread opener = Thread.ofPlatform()
                .daemon()
                .name("ade-browser-pipe-open")
                .start(() -> {
                    OutputStream toBrowser = null;
                    try {
                        toBrowser = new FileOutputStream(in.toFile());
                        InputStream fromBrowser = new FileInputStream(out.toFile());
                        opened.complete(new PipedProcess(process, toBrowser, fromBrowser));
                    } catch (IOException | RuntimeException e) {
                        closeQuietly(toBrowser);
                        opened.completeExceptionally(e);
                    }
                });
        long deadline = System.nanoTime() + wait.toNanos();
        while (true) {
            try {
                return opened.get(LOOK_MS, TimeUnit.MILLISECONDS);
            } catch (ExecutionException e) {
                throw new IOException("the browser's pipe did not open: " + e.getCause(), e.getCause());
            } catch (TimeoutException notYet) {
                // look again
            }
            boolean ended = !process.isAlive();
            if (ended || System.nanoTime() - deadline > 0) {
                letGo(opener, in, out);
                PipedProcess late = opened.getNow(null);
                if (late != null) {
                    late.closeEnds();
                }
                throw new IOException(
                        ended ? "the browser ended before it opened its pipe" : "the browser's pipe did not open");
            }
        }
    }

    /** Ends {@code opener}'s blocked opens: a FIFO opened for reading and writing has both ends at once. */
    private static void letGo(Thread opener, Path in, Path out) throws InterruptedException {
        List<FileChannel> held = new ArrayList<>();
        try {
            for (Path fifo : List.of(in, out)) {
                try {
                    held.add(FileChannel.open(fifo, StandardOpenOption.READ, StandardOpenOption.WRITE));
                } catch (IOException ignored) {
                    // gone: nothing waits on it
                }
            }
            opener.join(Duration.ofSeconds(2));
        } finally {
            for (FileChannel c : held) {
                closeQuietly(c);
            }
        }
    }

    private static void closeQuietly(@Nullable AutoCloseable c) {
        if (c == null) {
            return;
        }
        try {
            c.close();
        } catch (Exception ignored) {
            // already gone
        }
    }
}
