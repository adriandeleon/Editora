package com.editora.process;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisabledOnOs(OS.WINDOWS)
class ProcessRegistryProcessTest {

    public static final class ExitDuringGrace {
        public static void main(String[] args) throws Exception {
            ProcessRegistry.installShutdownHook();
            Process parent = new ProcessBuilder(
                            "/usr/bin/python3",
                            "-u",
                            "-c",
                            "import subprocess,sys,time; "
                                    + "p=subprocess.Popen([sys.executable,'-u','-c',"
                                    + "'import signal,os,time;signal.signal(signal.SIGTERM,signal.SIG_IGN);"
                                    + "print(os.getpid(),flush=True);time.sleep(30)'],stdout=subprocess.PIPE,text=True); "
                                    + "print(p.stdout.readline().strip(),flush=True);time.sleep(30)")
                    .start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(parent.getInputStream()))) {
                System.out.println(reader.readLine());
                System.out.flush();
            }
            ProcessRegistry.track(parent);
            ProcessRegistry.killTree(parent);
            parent.waitFor(3, TimeUnit.SECONDS);
            System.exit(0); // within the grace period: the shutdown hook owns the captured child
        }
    }

    @Test
    void forcePhaseRetainsAChildAfterItsParentExits() throws Exception {
        Process parent = new ProcessBuilder(
                        "/usr/bin/python3",
                        "-u",
                        "-c",
                        "import subprocess,sys,time; "
                                + "p=subprocess.Popen([sys.executable,'-u','-c',"
                                + "'import signal,os,time;signal.signal(signal.SIGTERM,signal.SIG_IGN);"
                                + "print(os.getpid(),flush=True);time.sleep(30)'],stdout=subprocess.PIPE,text=True); "
                                + "print(p.stdout.readline().strip(),flush=True);time.sleep(30)")
                .start();
        long childPid;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(parent.getInputStream()))) {
            childPid = Long.parseLong(reader.readLine());
        }
        ProcessHandle child = ProcessHandle.of(childPid).orElseThrow();

        try {
            ProcessRegistry.track(parent);
            ProcessRegistry.killTree(parent);
            assertTrue(parent.waitFor(3, TimeUnit.SECONDS), "the wrapper should accept TERM");
            exitWithin(child, 5);
            assertFalse(child.isAlive(), "the retained descendant must receive the forced phase");
        } finally {
            child.destroyForcibly();
            parent.destroyForcibly();
        }
    }

    /**
     * A process ended with SIGTERM can still write while it shuts down. {@link Process#destroy} closed Editora's ends
     * of its pipes along with the SIGTERM, so the first thing it wrote on its way out (a shell reporting its killed
     * foreground job, a server's last log line) killed it with SIGPIPE before its own handler had finished: the
     * restart test's stand-in debug adapter on the macOS runner, gone at once without logging its exit. Here the
     * handler writes only once killTree has returned, so the pipes are closed by then if they are closed at all.
     */
    @Test
    void aTerminatedProcessCanStillWriteWhileItShutsDown(@TempDir Path dir) throws Exception {
        Path go = dir.resolve("go");
        Path log = dir.resolve("log");
        Process p = new ProcessBuilder(
                        "/bin/bash",
                        "-c",
                        "trap 'while [ ! -e \"$0\" ]; do sleep 0.05; done; echo bye >&2; echo bye;"
                                + " echo exit >> \"$1\"; exit 0' TERM; echo up; while :; do sleep 0.05; done",
                        go.toString(),
                        log.toString())
                .start();
        try {
            BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream()));
            assertEquals("up", out.readLine(), "the handler is in place"); // not closed: that would close the pipe
            ProcessRegistry.track(p);

            ProcessRegistry.killTree(p);
            Files.writeString(go, "");

            assertTrue(p.waitFor(10, TimeUnit.SECONDS), "the process ended");
            assertEquals(0, p.exitValue(), "it ended by its handler, not of a signal (141: SIGPIPE)");
            assertEquals(List.of("exit"), Files.readAllLines(log));
        } finally {
            p.destroyForcibly();
        }
    }

    /**
     * A debug adapter that dies leaves the program it started behind: by the time it is killed its children have
     * another parent, and a walk from it finds none. What was remembered while it ran is ended with it (M2).
     */
    @Test
    void aDeadRootsRememberedDescendantsAreKilledWithIt() throws Exception {
        Process adapter = new ProcessBuilder("/bin/sh", "-c", "sleep 600 & echo $!; wait").start();
        long programPid;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(adapter.getInputStream()))) {
            programPid = Long.parseLong(reader.readLine().strip());
        }
        ProcessHandle program = ProcessHandle.of(programPid).orElseThrow();
        try {
            ProcessRegistry.track(adapter);
            ProcessRegistry.rememberDescendants(adapter);
            Await.until( // the look runs on the reaper thread
                    () -> ProcessRegistry.rememberedForTest(adapter) > 0,
                    "the program was seen while the adapter ran",
                    Duration.ofSeconds(10));

            adapter.destroyForcibly(); // the adapter crashes: the program is reparented
            assertTrue(adapter.waitFor(5, TimeUnit.SECONDS));
            assertTrue(program.isAlive(), "precondition: the program outlived its adapter");

            ProcessRegistry.killTree(adapter); // as DapClient's dispose does after the adapter died
            exitWithin(program, 5);
            assertFalse(program.isAlive(), "the program a dead adapter started is ended with it");
        } finally {
            program.destroyForcibly();
            adapter.destroyForcibly();
        }
    }

    @Test
    void shutdownHookOwnsCapturedChildrenDuringTheGracePeriod() throws Exception {
        Process helper = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-cp",
                        System.getProperty("java.class.path"),
                        ExitDuringGrace.class.getName())
                .start();
        ProcessHandle child = null;
        try {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(helper.getInputStream()))) {
                child = ProcessHandle.of(Long.parseLong(reader.readLine())).orElseThrow();
            }
            assertTrue(helper.waitFor(8, TimeUnit.SECONDS));
            exitWithin(child, 5);
            assertFalse(child.isAlive(), "the forked JVM shutdown hook must force-kill the captured child");
        } finally {
            if (child != null) {
                child.destroyForcibly();
            }
            helper.destroyForcibly();
        }
    }

    /**
     * A server that was just sent {@code shutdown}/{@code exit} is waited for (bounded) by the shutdown
     * hook instead of being force-killed in the middle of saving its state.
     */
    @Test
    void anExpectedExitIsAwaitedWithinABound() throws Exception {
        Process reader = new ProcessBuilder("/usr/bin/python3", "-c", "import sys; sys.stdin.read()").start();
        try {
            ProcessRegistry.expectExit(reader);
            assertFalse(
                    ProcessRegistry.awaitExpectedExits(50),
                    "a process that is still running must not be waited on forever");

            reader.getOutputStream().close(); // its own way out: end of input
            assertTrue(ProcessRegistry.awaitExpectedExits(10_000), "an exiting process should be awaited");
            assertTrue(reader.waitFor(5, TimeUnit.SECONDS));
            Assertions.assertEquals(0, reader.exitValue(), "it left by itself, not by a kill");
        } finally {
            reader.destroyForcibly();
        }
    }

    /** Once its owner gives up and kills it, a process is no longer something the hook waits for. */
    @Test
    void killTreeEndsTheWaitForAnExpectedExit() throws Exception {
        Process reader = new ProcessBuilder("/usr/bin/python3", "-c", "import sys; sys.stdin.read()").start();
        try {
            ProcessRegistry.expectExit(reader);
            ProcessRegistry.killTree(reader);
            assertTrue(ProcessRegistry.awaitExpectedExits(0), "a killed process must not hold the shutdown hook");
        } finally {
            reader.destroyForcibly();
        }
    }

    /** Waits for {@code process} to exit, up to {@code seconds}; the caller asserts it is gone. */
    private static void exitWithin(ProcessHandle process, long seconds) throws Exception {
        try {
            process.onExit().get(seconds, TimeUnit.SECONDS);
        } catch (TimeoutException stillRunning) {
            // the assertion that follows says so
        }
    }
}
