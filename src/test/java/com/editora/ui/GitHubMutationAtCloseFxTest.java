package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadPoolExecutor;

import com.editora.github.GhInvocation;
import com.editora.github.GitHubService;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review 2026-11-29 (24): closing a window killed a review, reply, resolve or viewed mark halfway: only a checkout
 * counted as a mutation to let finish, so {@code shutdown} interrupted the call and gh with it.
 */
@Tag("fx")
class GitHubMutationAtCloseFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aSendInFlightWhenTheWindowClosesFinishes(@TempDir Path dir) throws Exception {
        Assumptions.assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path started = dir.resolve("started");
        Path landed = dir.resolve("landed");
        Path gh = dir.resolve("fake-gh");
        Files.writeString(
                gh,
                "#!/bin/sh\ntouch '" + started + "'\ncat >/dev/null\nsleep 1\ntouch '" + landed
                        + "'\necho '{\"data\":{}}'\n");
        Files.setPosixFilePermissions(gh, PosixFilePermissions.fromString("rwxr-xr-x"));
        GitHubService service = new GitHubService();
        service.setCommand(gh.toString());
        ThreadPoolExecutor exec = FxTestSupport.field(service, "exec");
        service.prThreads(dir, new GhInvocation(List.of("api", "graphql"), "the reply's body"), r -> {});
        Await.until(() -> exec.getActiveCount() == 1 && Files.exists(started), "gh is running the send");
        service.shutdown(); // the window closes
        assertTrue(
                Await.holdsWithin(() -> Files.exists(landed), Duration.ofSeconds(10)),
                "the send was let finish, not killed halfway");
    }
}
