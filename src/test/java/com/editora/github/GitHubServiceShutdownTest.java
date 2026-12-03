package com.editora.github;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.time.Duration;

import com.editora.process.CommandLog;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a closed window's {@link GitHubService} lets go of, though a thread of its own may still hold it. */
class GitHubServiceShutdownTest {

    /**
     * The window's console sink (its command log) stayed installed after {@code shutdown()}. The availability probe
     * runs {@code gh} on a thread of its own, which holds the service until {@code gh} answers, and through that sink
     * the service held the whole closed window: {@code WindowReleasedOnCloseFxTest} failed on CI for the half minute
     * a probe took there. Here this frame plays the probe's thread: it keeps the service.
     */
    @Test
    void aShutDownServiceNoLongerHoldsItsWindowsCommandLog() throws Exception {
        GitHubService service = new GitHubService();
        WeakReference<CommandLog> sink = install(service);
        service.shutdown();
        assertTrue(
                Await.holdsWithin(
                        () -> {
                            System.gc();
                            return sink.get() == null;
                        },
                        Duration.ofSeconds(10)),
                "the service still holds the window's command log after shutdown");
        Reference.reachabilityFence(service); // held to the end, as the probe's thread holds it
    }

    /** Installs a command log standing for a window's console and keeps no strong reference to it. */
    private static WeakReference<CommandLog> install(GitHubService service) {
        Object window = new Object();
        CommandLog log = entry -> window.hashCode();
        service.setCommandLog(log);
        return new WeakReference<>(log);
    }
}
