package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.config.Settings;
import com.editora.perf.BlockingSites;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Startup regression (0.29.0): the launch's look at every server's launch command, which the first window waits for,
 * found ElixirLS's probe looking on the PATH and so waited for the user's interactive login shell, about 0.45 s on a
 * Mac with sdkman in the profile. The look must not wait for the login shell.
 */
class LspOwnCopiesLoginShellTest {

    @TempDir
    Path configDir;

    /** An empty home: an ElixirLS already installed under the real one ends its probe before it looks on the PATH. */
    @TempDir
    Path home;

    @Test
    void theLaunchsLookAtServerCommandsDoesNotWaitForTheLoginShell() throws Exception {
        Files.createDirectories(configDir);
        String realHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        ProcessRunner.forgetAugmentedPathForTest();
        CountDownLatch release = new CountDownLatch(1);
        BlockingSites.listenForTest((site, thread) -> {
            if (site.equals("ProcessRunner.augmentedPath")) {
                try {
                    release.await(); // the login shell "takes" until the test ends
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        try {
            Thread prefetch =
                    Thread.ofVirtual().start(() -> LspServerCommands.prepareOwnCopies(new Settings(), configDir));
            prefetch.join(TimeUnit.SECONDS.toMillis(20));
            assertFalse(prefetch.isAlive(), "the server commands were looked at without waiting for the PATH's build");
        } finally {
            release.countDown();
            BlockingSites.listenForTest(null);
            System.setProperty("user.home", realHome);
        }
    }
}
