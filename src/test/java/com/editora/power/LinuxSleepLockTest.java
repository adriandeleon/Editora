package com.editora.power;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.base.Os;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The logind inhibitor lock against the real logind, where there is one: logind lists the lock while it is held and
 * forgets it once released. Skipped without libsystemd, without logind, or where polkit does not let this user
 * block sleep (a CI runner with no seat).
 */
class LinuxSleepLockTest {

    @Test
    void logindListsTheLockWhileHeld() throws Exception {
        assumeTrue(Os.current() == Os.Kind.LINUX, "Linux only");
        LinuxSleepLock lock;
        try {
            lock = LinuxSleepLock.bind();
        } catch (RuntimeException e) {
            assumeTrue(false, "no libsystemd: " + e);
            return;
        }
        assumeTrue(inhibitors() != null, "no systemd-inhibit to list the locks");
        try {
            lock.acquire();
        } catch (IOException e) {
            // No logind (a container), or polkit says no: nothing to check here.
            assumeTrue(false, "logind did not grant the lock: " + e.getMessage());
            return;
        }
        try {
            int fd = lock.descriptor();
            assertTrue(fd > 2, "a descriptor is held");
            String flags = Files.readAllLines(Path.of("/proc/self/fdinfo/" + fd)).stream()
                    .filter(l -> l.startsWith("flags:"))
                    .findFirst()
                    .orElseThrow();
            long octal = Long.parseLong(flags.substring("flags:".length()).strip(), 8);
            assertTrue((octal & 02000000) != 0, "close-on-exec, so no child keeps the lock: " + flags);
            assertTrue(listsOurs(), "logind lists Editora's lock:\n" + inhibitors());
            lock.acquire(); // held already: no second lock
            assertEquals(fd, lock.descriptor());
        } finally {
            lock.release();
        }
        assertEquals(-1, lock.descriptor());
        assertFalse(listsOurs(), "released:\n" + inhibitors());
        lock.release(); // twice is harmless
    }

    private static boolean listsOurs() throws Exception {
        String pid = Long.toString(ProcessHandle.current().pid());
        List<String> lines = inhibitors();
        return lines != null
                && lines.stream()
                        .anyMatch(l -> l.contains("Editora")
                                && l.contains("An agent is working")
                                && List.of(l.strip().split("\\s+")).contains(pid));
    }

    /** {@code systemd-inhibit --list}'s rows, or null without the tool. */
    private static @Nullable List<String> inhibitors() throws Exception {
        Process p;
        try {
            p = new ProcessBuilder("systemd-inhibit", "--list", "--no-pager", "--no-legend")
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException e) {
            return null;
        }
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0) {
            return null;
        }
        return out.lines().toList();
    }
}
