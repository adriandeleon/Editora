package com.editora.process;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.perf.BlockingSites;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for {@link ProcessRunner}'s pure helpers (the login-shell PATH marker parse). */
class ProcessRunnerTest {

    private static final String B = "__EDITORA_PATH_BEGIN__";
    private static final String E = "__EDITORA_PATH_END__";

    @Test
    void extractsPathBetweenMarkers() {
        String out = B + "/usr/bin:/opt/homebrew/bin" + E;
        assertEquals("/usr/bin:/opt/homebrew/bin", ProcessRunner.extractMarked(out, B, E));
    }

    @Test
    void ignoresShellBannerNoiseAroundMarkers() {
        // An interactive rc may print a banner/prompt before and after; markers fence the PATH off.
        String out = "Welcome to zsh!\n\u001B[32mprompt\u001B[0m " + B + "/a:/b" + E + "\n% ";
        assertEquals("/a:/b", ProcessRunner.extractMarked(out, B, E));
    }

    @Test
    void nullWhenMarkerMissing() {
        assertNull(ProcessRunner.extractMarked("no markers here", B, E));
        assertNull(ProcessRunner.extractMarked(B + "/only/begin", B, E));
        assertNull(ProcessRunner.extractMarked("/only/end" + E, B, E));
    }

    @Test
    void nullWhenEmptyOrBlankBetweenMarkers() {
        assertNull(ProcessRunner.extractMarked(B + E, B, E));
        assertNull(ProcessRunner.extractMarked(B + "   " + E, B, E));
    }

    @Test
    void nullInput() {
        assertNull(ProcessRunner.extractMarked(null, B, E));
    }

    @Test
    void usesFirstBeginAndFollowingEnd() {
        // A path value can't contain the markers themselves, but be explicit about the scan order.
        String out = B + "/a" + E + " trailing " + B + "/b" + E;
        assertEquals("/a", ProcessRunner.extractMarked(out, B, E));
    }

    // --- resolveExecutable -------------------------------------------------------------------------

    private static Path executable(Path file) throws IOException {
        Files.writeString(file, "");
        file.toFile().setExecutable(true); // stands in for Windows, where isExecutable is true for any file
        return file;
    }

    /**
     * npm, Maven and Gradle ship a POSIX shell shim beside the real Windows launcher. The shim was found
     * first (extension-less, "executable"), and CreateProcess cannot start it.
     */
    @Test
    void onWindowsTheRealLauncherWinsOverThePosixShimBesideIt(@org.junit.jupiter.api.io.TempDir Path dir)
            throws IOException {
        executable(dir.resolve("npm"));
        Path npmCmd = executable(dir.resolve("npm.cmd"));
        executable(dir.resolve("gradle"));
        Path gradleBat = executable(dir.resolve("gradle.bat"));
        executable(dir.resolve("onlyshim"));
        String path = dir.toString();

        assertEquals(
                List.of(npmCmd.toString(), "run", "build"),
                ProcessRunner.resolveExecutable(List.of("npm", "run", "build"), path, true));
        assertEquals(List.of(gradleBat.toString()), ProcessRunner.resolveExecutable(List.of("gradle"), path, true));
        assertEquals(
                List.of(npmCmd.toString()),
                ProcessRunner.resolveExecutable(List.of("npm.cmd"), path, true),
                "a name that already carries its extension resolves as written");
        assertEquals(
                List.of("onlyshim"),
                ProcessRunner.resolveExecutable(List.of("onlyshim"), path, true),
                "a shim with no launcher is left for ProcessBuilder, not resolved to a file Windows cannot run");
        // Elsewhere the extension-less file is the executable.
        assertEquals(
                List.of(dir.resolve("npm").toString(), "run"),
                ProcessRunner.resolveExecutable(List.of("npm", "run"), path, false));
    }

    /**
     * Started from an activated environment, its bin folder leads the augmented PATH: the login shell's PATH
     * (which went first) has lost the activation, so python3 meant the system Python.
     */
    @Test
    void anActivatedEnvironmentsBinLeadsThePath() {
        assertEquals(
                List.of("/work/.venv/bin", "/opt/conda/bin"),
                ProcessRunner.activatedEnvironmentBins(
                        Map.of("VIRTUAL_ENV", "/work/.venv", "CONDA_PREFIX", "/opt/conda"), false));
        assertEquals(
                List.of("C:\\envs\\ml\\Scripts", "C:\\envs\\ml"),
                ProcessRunner.activatedEnvironmentBins(Map.of("CONDA_PREFIX", "C:\\envs\\ml"), true));
        assertEquals(List.of(), ProcessRunner.activatedEnvironmentBins(Map.of("VIRTUAL_ENV", " "), false));
    }

    /**
     * A test's PATH stands whatever a build already under way caches when it ends. The seam used to write the cache
     * itself, so a warm-up a previous test had started, finishing after the test set its PATH, replaced it with this
     * machine's own (a real jdtls or JDK where the test had put none).
     */
    @Test
    void aTestsPathIsNotOverwrittenByABuildThatEndsAfterIt() throws Exception {
        ProcessRunner.forgetAugmentedPathForTest();
        CountDownLatch building = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread[] builder = new Thread[1];
        BlockingSites.listenForTest((site, thread) -> {
            if (thread == builder[0] && site.equals("ProcessRunner.augmentedPath")) {
                building.countDown();
                try {
                    release.await(); // the build is under way, held here until the test has set its PATH
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        try {
            builder[0] = Thread.ofVirtual().unstarted(ProcessRunner::augmentedPath);
            builder[0].start();
            assertTrue(building.await(30, TimeUnit.SECONDS), "the build started");

            ProcessRunner.useAugmentedPathForTest("/the/test/path");
            release.countDown();
            builder[0].join();

            assertEquals("/the/test/path", ProcessRunner.augmentedPath());
            assertTrue(ProcessRunner.augmentedPathReady());
        } finally {
            release.countDown();
            BlockingSites.listenForTest(null);
            ProcessRunner.useAugmentedPathForTest(null);
        }
        assertNotEquals("/the/test/path", ProcessRunner.augmentedPath(), "the built PATH again once the test's ends");
    }

    /**
     * Startup regression (0.29.0, about 0.45 s on a Mac): the launch's warm-up, which the first window waits for,
     * looked a server up on the PATH and so waited for the interactive login shell. Inside withoutLoginShellWait an
     * unbuilt PATH answers the provisional one at once, says so, and what waits for the real one runs when it lands.
     */
    @Test
    void withoutLoginShellWaitAnswersTheProvisionalPathAndTheRealOneFollows() throws Exception {
        ProcessRunner.forgetAugmentedPathForTest();
        CountDownLatch release = new CountDownLatch(1);
        BlockingSites.listenForTest((site, thread) -> {
            if (site.equals("ProcessRunner.augmentedPath")) {
                try {
                    release.await(); // every build of the PATH is held: the login shell "takes" until released
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        try {
            AtomicReference<String> answered = new AtomicReference<>();
            boolean[] provisional = {false};
            Thread asker = Thread.ofVirtual()
                    .start(() -> provisional[0] =
                            ProcessRunner.withoutLoginShellWait(() -> answered.set(ProcessRunner.augmentedPath())));
            asker.join(TimeUnit.SECONDS.toMillis(20));
            assertFalse(asker.isAlive(), "the answer did not wait for the PATH's build");
            assertTrue(provisional[0], "the provisional PATH was answered");
            assertEquals(ProcessRunner.provisionalPath(), answered.get());

            CountDownLatch ready = new CountDownLatch(1);
            ProcessRunner.whenAugmentedPathReady(ready::countDown);
            assertEquals(1, ready.getCount(), "nothing runs before the PATH is built");
            release.countDown();
            assertTrue(ready.await(60, TimeUnit.SECONDS), "it runs once the PATH is built");
            assertTrue(ProcessRunner.augmentedPathReady());
            assertFalse(
                    ProcessRunner.withoutLoginShellWait(ProcessRunner::augmentedPath), "a built PATH is the real one");
        } finally {
            release.countDown();
            BlockingSites.listenForTest(null);
        }
    }

    @Test
    void whenAugmentedPathReadyRunsAtOnceWhenItIsBuilt() {
        ProcessRunner.useAugmentedPathForTest("/the/test/path");
        try {
            Thread[] ranOn = new Thread[1];
            ProcessRunner.whenAugmentedPathReady(() -> ranOn[0] = Thread.currentThread());
            assertEquals(Thread.currentThread(), ranOn[0]);
        } finally {
            ProcessRunner.useAugmentedPathForTest(null);
        }
    }
}
