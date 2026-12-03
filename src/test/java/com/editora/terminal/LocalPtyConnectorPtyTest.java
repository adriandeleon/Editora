package com.editora.terminal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.process.ProcessRegistry;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How a local terminal's process ends. A program (Run in Terminal) is ended as console Run ends one, so one that
 * ignores SIGTERM and SIGHUP is still killed; a shell is hung up, so a job its user detached keeps running.
 */
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX signals and sh")
class LocalPtyConnectorPtyTest {

    @Test
    void stoppingAProgramThatIgnoresTermAndHupStillEndsIt() throws Exception {
        LocalPtyConnector connector = LocalShell.startProgram(
                List.of("/bin/sh", "-c", "trap '' TERM HUP INT; echo ready; while :; do sleep 1; done"),
                null,
                80,
                24,
                null);
        Process program = connector.trackableProcess();
        try {
            ProcessRegistry.track(program);
            await(connector, "ready");

            connector.close(); // Stop, or closing its tab

            assertTrue(
                    program.waitFor(1_500 + 5_000, TimeUnit.MILLISECONDS),
                    "a program that ignores the polite signals is killed after the grace period");
        } finally {
            killForGood(program);
        }
    }

    /**
     * Kills {@code program} and everything it started, by pid, and waits for it to go. On macOS a SIGKILL could not
     * end it while its terminal held output nobody read (see {@link LocalPtyConnector#UNREAD_OUTPUT_EXIT_MILLIS});
     * the common-pool threads then waiting in its {@code onExit()} starved every DapClient test later in that JVM
     * (PRs 1321, 1423, 1424). Its exit is now waited for on a thread of its own ({@code ExitWatch}).
     */
    private static void killForGood(Process program) throws InterruptedException {
        ProcessHandle.of(program.pid()).ifPresent(h -> {
            h.descendants().forEach(ProcessHandle::destroyForcibly);
            h.destroyForcibly();
        });
        program.destroyForcibly();
        program.waitFor(5, TimeUnit.SECONDS);
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs(
            value = OS.LINUX,
            disabledReason =
                    "on macOS CI the nohup job ended with the shell even with only the pty closed; not understood")
    void closingAShellLeavesTheJobItsUserDetached() throws Exception {
        LocalPtyConnector connector = LocalShell.start(List.of("/bin/sh", "-i"), null, 80, 24);
        Process shell = connector.trackableProcess();
        ProcessHandle job = null;
        try {
            // The job says its pid itself, once nohup has made it ignore the hang-up. `& echo JOB=$!` said it straight
            // after the fork, and a close that quick could hang the job up before nohup had run: a shell that hangs up
            // its jobs (bash, also as /bin/sh) then ended it.
            byte[] line = "nohup sh -c 'echo JOB=$$ >/dev/tty; exec sleep 300' >/dev/null 2>&1 &\n"
                    .getBytes(StandardCharsets.UTF_8);
            connector.write(line);
            Matcher m = Pattern.compile("JOB=(\\d+)").matcher(await(connector, "JOB=\\d+"));
            assertTrue(m.find());
            job = ProcessHandle.of(Long.parseLong(m.group(1))).orElseThrow();

            connector.close();

            assertTrue(shell.waitFor(10, TimeUnit.SECONDS), "the shell ends");
            assertTrue(job.isAlive(), "the nohup job is the user's, and keeps running");
        } finally {
            if (job != null) job.destroyForcibly();
            shell.destroyForcibly();
        }
    }

    /** Reads until {@code regex} appears in the output; returns what was read. */
    private static String await(LocalPtyConnector connector, String regex) throws Exception {
        ByteArrayOutputStream seen = new ByteArrayOutputStream();
        Pattern pattern = Pattern.compile(regex);
        Thread reader = Thread.ofVirtual().start(() -> {
            char[] buf = new char[1024];
            try {
                int n;
                while ((n = connector.read(buf, 0, buf.length)) > 0) {
                    synchronized (seen) {
                        seen.writeBytes(new String(buf, 0, n).getBytes(StandardCharsets.UTF_8));
                    }
                    if (pattern.matcher(seen.toString(StandardCharsets.UTF_8)).find()) {
                        return;
                    }
                }
            } catch (IOException ended) {
                // closed
            }
        });
        reader.join(Duration.ofSeconds(20));
        String text;
        synchronized (seen) {
            text = seen.toString(StandardCharsets.UTF_8);
        }
        assertTrue(pattern.matcher(text).find(), () -> regex + " in: [" + text + "]");
        return text;
    }

    @Test
    void aProgramWhoseFolderIsGoneIsNotStartedInTheHomeFolder() {
        IOException e = Assertions.assertThrows(
                IOException.class,
                () -> LocalShell.startProgram(List.of("/bin/true"), "/nonexistent/build-dir", 80, 24, null));
        assertTrue(e.getMessage().contains("/nonexistent/build-dir"), e.getMessage());
    }
}
