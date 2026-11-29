package com.editora.lsp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A jdtls workspace another Editora process is using (a {@code --new-instance} on the same config folder) is passed
 * over for a suffixed one: a second jdtls on it waited at initialize for the Eclipse lock until it timed out. The
 * claim was per process only (the r/java review, 2026-11-28).
 */
class JdtlsWorkspaceOtherProcessTest {

    /** Holds {@code args[0]}'s lock, says so, and keeps it until its stdin closes: another process's jdtls. */
    public static void main(String[] args) throws Exception {
        try (var channel = FileChannel.open(Path.of(args[0]), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var lock = channel.lock()) {
            System.out.println("locked");
            System.out.flush();
            var _ = System.in.read();
        }
    }

    @Test
    void aWorkspaceLockedByAnotherProcessIsPassedOver(@TempDir Path base) throws Exception {
        Path lockFile = base.resolve("ws1/.metadata/.lock");
        Files.createDirectories(lockFile.getParent());
        Process other = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-cp",
                        System.getProperty("java.class.path"),
                        JdtlsWorkspaceOtherProcessTest.class.getName(),
                        lockFile.toString())
                .redirectErrorStream(true)
                .start();
        try {
            var out = new BufferedReader(new InputStreamReader(other.getInputStream(), StandardCharsets.UTF_8));
            assertEquals("locked", out.readLine(), "the other process holds the lock");

            String claimed = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "ws1");
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(claimed);
            assertEquals("ws1-2", claimed, "not the one another process's jdtls has");
        } finally {
            other.getOutputStream().close();
            other.waitFor(30, TimeUnit.SECONDS);
            other.destroyForcibly();
        }

        String after = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "ws1");
        JdtlsWorkspaces.releaseJdtlsWorkspaceName(after);
        assertEquals("ws1", after, "free again once that process is gone");
    }
}
