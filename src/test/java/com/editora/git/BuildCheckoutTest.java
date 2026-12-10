package com.editora.git;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The dev-build git identity: never on the caller's thread, never in the wrong repository. */
class BuildCheckoutTest {

    private static ProcessRunner.Result result(int exit, String out) {
        return new ProcessRunner.Result(exit, out, "");
    }

    /**
     * The lookup spawns {@code git} (and may first pay for the login-shell PATH probe), and it used to run
     * inline on the FX thread from the Welcome page — reading git's output to EOF <em>before</em> the
     * {@code waitFor} that carried its 2 s timeout, so a git that never exited froze the window for good.
     */
    @Test
    void aGitLookupNeverRunsOnTheThreadThatAsksForIt() throws Exception {
        var release = new CountDownLatch(1);
        var ranOn = new AtomicReference<Thread>();

        CompletableFuture<String> lookup = BuildCheckout.lookup(() -> {
            ranOn.set(Thread.currentThread());
            try {
                release.await(); // a git that has not answered yet
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "abc1234";
        });

        assertFalse(lookup.isDone(), "the caller got its answer-in-waiting back without waiting");
        assertEquals("", lookup.getNow(""), "which reads as 'not known yet' to a non-blocking caller");
        release.countDown();
        assertEquals("abc1234", lookup.get(10, TimeUnit.SECONDS));
        assertTrue(ranOn.get() != Thread.currentThread() && ranOn.get().isDaemon());
    }

    @Test
    void aFailingOrEmptyLookupCompletesBlankInsteadOfFailing() throws Exception {
        assertEquals(
                "",
                BuildCheckout.lookup(() -> {
                            throw new IllegalStateException("git blew up");
                        })
                        .get(10, TimeUnit.SECONDS));
        assertEquals("", BuildCheckout.lookup(() -> null).get(10, TimeUnit.SECONDS));
    }

    @Test
    void theCommitIsAHexHashFromASuccessfulGitOrNothing() {
        assertEquals("32334d0b", BuildCheckout.commitFrom(result(0, "32334d0b\n")));
        assertEquals("", BuildCheckout.commitFrom(result(128, "fatal: not a git repository")));
        assertEquals("", BuildCheckout.commitFrom(result(0, "fatal: not a git repository")), "not a hash");
        assertEquals("", BuildCheckout.commitFrom(result(-1, "")), "timed out or could not start");
        assertEquals("", BuildCheckout.commitFrom(null), "no checkout to ask about");
    }

    @Test
    void theBranchIsASingleRefNameOrNothing() {
        assertEquals("fix/review-process-env", BuildCheckout.branchFrom(result(0, "fix/review-process-env\n")));
        assertEquals("", BuildCheckout.branchFrom(result(0, "HEAD\n")), "a detached checkout has no branch");
        assertEquals("", BuildCheckout.branchFrom(result(0, "fatal: bad thing")), "an error line, not a ref");
        assertEquals("", BuildCheckout.branchFrom(result(128, "master")));
        assertEquals("", BuildCheckout.branchFrom(result(0, "  \n")));
        assertEquals("", BuildCheckout.branchFrom(null));
    }

    /**
     * {@code git} is asked about the checkout this build lives in. It used to run in the launch working
     * directory, so an editor started from inside some other repository reported that repository's commit.
     */
    @Test
    void gitIsAskedAboutTheBuildsOwnCheckoutNotTheLaunchDirectory(@org.junit.jupiter.api.io.TempDir Path dir)
            throws Exception {
        Path classes = Files.createDirectories(dir.resolve("target/classes"));
        Path jar = Files.createFile(dir.resolve("target/editora.jar"));
        Path runtime = Files.createDirectories(dir.resolve("image/lib/runtime"));

        // A dev run: the exploded classes directory.
        assertEquals(classes, BuildCheckout.checkoutDir(classes.toUri().toURL(), runtime.toString()));
        // A jar: the folder that holds it.
        assertEquals(jar.getParent(), BuildCheckout.checkoutDir(jar.toUri().toURL(), runtime.toString()));
        // A jlinked image keeps its classes in jrt:, so fall back to the bundled runtime's directory.
        assertEquals(
                runtime,
                BuildCheckout.checkoutDir(URI.create("jrt:/com.editora").toURL(), runtime.toString()));
        assertEquals(runtime, BuildCheckout.checkoutDir(null, runtime.toString()));
        // Nothing usable: no directory, so git is never run.
        assertEquals(null, BuildCheckout.checkoutDir(null, null));
        assertEquals(
                null, BuildCheckout.checkoutDir(null, dir.resolve("missing").toString()));
    }

    @Test
    void theAccessorsAnswerAtOnceAndAgreeWithTheirLookups() throws Exception {
        // Whatever this checkout is, the non-blocking accessor returns immediately; once the lookup has
        // finished, it reports exactly the lookup's answer (cached — one lookup per process).
        assertEquals(BuildCheckout.gitCommitAsync(), BuildCheckout.gitCommitAsync());
        String commit = BuildCheckout.gitCommitAsync().get(60, TimeUnit.SECONDS);
        assertEquals(commit, BuildCheckout.gitCommit());
        assertTrue(commit.isEmpty() || commit.matches("[0-9a-f]{4,40}"), commit);
        String branch = BuildCheckout.gitBranchAsync().get(60, TimeUnit.SECONDS);
        assertEquals(branch, BuildCheckout.gitBranch());
    }
}
