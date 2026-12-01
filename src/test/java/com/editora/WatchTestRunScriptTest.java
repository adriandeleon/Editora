package com.editora;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code scripts/ci/watch-test-run.sh} runs full-tests.yml's Windows test steps. From 2026-11-29 about one Windows FX
 * run in seven hung past every limit: a process the tests left running held the step's output, the job was cancelled
 * at its own limit, and GitHub kept no log. The script passes a run's status and output through, and stops a run that
 * outlasts its time with a failure that names the class it was in, so the log is kept.
 */
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "checked here with Linux/macOS bash; CI runs it with Git Bash")
class WatchTestRunScriptTest {

    @TempDir
    Path dir;

    @Test
    void aRunThatEndsKeepsItsStatusAndItsOutput() throws Exception {
        Result r = watch(60, "echo '[INFO] Running com.example.ATest'; echo done-here; exit 3");
        assertEquals(3, r.status, r.out);
        assertTrue(r.out.contains("done-here"), r.out);
        assertFalse(r.out.contains("::error::"), r.out);
    }

    /**
     * A command started with {@code &} in a non-interactive shell inherits SIGINT ignored; a test's Python then ignored
     * Stop's interrupt and ProcessRegistryInterruptProcessTest failed 3/3 on the macOS pure lane. A shell that
     * interrupts itself must end, not go on.
     */
    @Test
    void theRunGetsInterruptsAtTheirDefault() throws Exception {
        Result r = watch(60, "sh -c 'kill -INT $$; echo the-interrupt-was-ignored'");
        assertFalse(r.out.contains("the-interrupt-was-ignored"), r.out);
    }

    @Test
    void aRunThatOutlastsItsTimeIsStoppedAndNamesTheClassItWasIn() throws Exception {
        Path pidFile = dir.resolve("pid");
        Result r = watch(1, "echo $$ > '" + pidFile + "'; echo '[INFO] Running com.example.HangsTest'; sleep 30");
        assertEquals(124, r.status, r.out);
        assertTrue(r.out.contains("still running after 1s, in com.example.HangsTest"), r.out);
        assertTrue(r.out.contains("the test command's own (killed now)"), r.out);
        long pid = Long.parseLong(Files.readString(pidFile).strip());
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "the hung command still runs");
    }

    /**
     * macOS's {@code /bin/bash} is 3.2, which cannot parse a here-document with quotes inside a command substitution:
     * the macOS pure lane failed to start ("unexpected EOF while looking for matching `''") although only Windows
     * runs that part. Checked as text, so Linux's bash 5 sees it too.
     */
    @Test
    void noHereDocumentInsideACommandSubstitutionForMacOsBash32() throws Exception {
        String text = Files.readString(Path.of("scripts/ci/watch-test-run.sh"));
        assertFalse(
                java.util.regex.Pattern.compile("\\$\\(\\s*cat\\s*<<")
                        .matcher(text)
                        .find(),
                "a $(cat << ...) here-document does not parse on macOS's bash 3.2: write it to a file first");
    }

    @Test
    void theScriptParsesWithTheSystemBash() throws Exception {
        Path bash = Path.of("/bin/bash"); // 3.2 on macOS, where the pure lane runs this script
        Process p = new ProcessBuilder(bash.toString(), "-n", "scripts/ci/watch-test-run.sh")
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(30, TimeUnit.SECONDS), "bash -n did not finish");
        assertEquals(0, p.exitValue(), out);
    }

    private record Result(int status, String out) {}

    private Result watch(int seconds, String command) throws Exception {
        Path script = Path.of("scripts/ci/watch-test-run.sh");
        assertTrue(Files.isRegularFile(script), "Run from the Maven project root");
        ProcessBuilder pb = new ProcessBuilder(
                        "bash", script.toString(), Integer.toString(seconds), "--", "bash", "-c", command)
                .redirectErrorStream(true);
        pb.environment().put("WATCH_LOG", dir.resolve("run.log").toString());
        Process p = pb.start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "the script did not finish: " + out);
        return new Result(p.exitValue(), out);
    }
}
