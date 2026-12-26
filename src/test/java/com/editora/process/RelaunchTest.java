package com.editora.process;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Restart now": the command line it starts again, and the wait for the editor it replaces. */
class RelaunchTest {

    @Test
    void theCommandLineOfThisProcessIsKnownSoARestartCanBeOffered() {
        assertTrue(Relaunch.available());
        assertFalse(Relaunch.commandLine().orElseThrow().isEmpty());
    }

    @Test
    void aRelaunchedEditorWaitsForTheOneItReplacesAndAnOrdinaryLaunchDoesNot() throws Exception {
        Process previous = new ProcessBuilder(
                        ProcessHandle.current().info().command().orElseThrow(), "-version")
                .redirectErrorStream(true)
                .start();
        Relaunch.awaitExit(Long.toString(previous.pid()), 30);
        assertFalse(previous.isAlive(), "returns once the previous process is gone");
        previous.waitFor(5, TimeUnit.SECONDS);
        long start = System.nanoTime();
        Relaunch.awaitExit(null, 30);
        Relaunch.awaitExit("not a pid", 30);
        assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5), "no wait for an ordinary launch");
    }

    /** ProcessHandle leaves the arguments out of a line over 4 KB: {@code java} with a long class path had none. */
    @Test
    @EnabledOnOs(OS.LINUX)
    void theArgumentsLinuxKeepsAreTheOnesJavaReports() {
        ProcessHandle.current()
                .info()
                .arguments()
                .ifPresent(args -> assertEquals(List.of(args), Relaunch.procArguments()));
        assertTrue(Relaunch.procArguments().size() > 1, "this test JVM has arguments");
    }

    @Test
    void aSeparateEditorIsStartedWithItsOwnArguments() {
        List<String> given = List.of("--wait", "a.txt");
        List<String> own = List.of("--no-session");
        assertEquals(
                Optional.of(List.of("/opt/editora/bin/Editora", "--no-session")),
                Relaunch.separateCommand(List.of("/opt/editora/bin/Editora", "--wait", "a.txt"), given, own));
        assertEquals(
                Optional.of(List.of("C:\\Editora\\Editora.exe", "--no-session")),
                Relaunch.separateCommand(List.of("C:\\Editora\\editora-cli.exe"), given, own),
                "not the console launcher");
        assertEquals(
                Optional.of(List.of("/jdk/bin/java", "-jar", "e.jar", "--no-session")),
                Relaunch.separateCommand(List.of("/jdk/bin/java", "-jar", "e.jar", "--wait", "a.txt"), given, own));
        assertEquals(
                Optional.empty(),
                Relaunch.separateCommand(List.of("java.exe"), given, own),
                "Windows does not tell a java process's arguments");
    }

    @Test
    void aCancelledQuitDisarmsTheRestart() {
        try {
            assertTrue(Relaunch.arm());
        } finally {
            Relaunch.disarm(); // nothing starts when this test JVM exits
        }
    }
}
