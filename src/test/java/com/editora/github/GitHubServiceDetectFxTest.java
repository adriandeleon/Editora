package com.editora.github;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.editor.EditorFx;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What answers a request to ask {@code gh} again ({@code GitHubService.redetect}: GitHub: Refresh, a command that met
 * a cached "not signed in") that comes while a probe is already running, against a {@code gh} stand-in (a POSIX shell
 * script) that can hold its first {@code auth status} after printing its answer. The requests go through
 * {@link GitHubService#redetectIfOlderThan} with no minimum age, the command's path to it.
 */
@Tag("fx") // the answer is posted on the FX thread
class GitHubServiceDetectFxTest {

    private static final String SIGNED_IN = "{\"hosts\":{\"github.com\":[{\"state\":\"success\","
            + "\"active\":true,\"host\":\"github.com\",\"login\":\"octocat\"}]}}";
    private static final String SIGNED_OUT = "{\"hosts\":{}}";

    /**
     * The first {@code auth status} prints the sign-in, says so in {@code answered}, and then waits for {@code go}:
     * that probe has read the world and has not ended yet. Every later one answers at once. {@code pr list} (the
     * activity probe, on the same lane) also waits for {@code go}.
     */
    private static final String FAKE_GH = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/gh.log"
            if [ "$1" = "--version" ]; then echo "gh version 2.96.0 (test stand-in)"; exit 0; fi
            if [ "$1 $2 $3" = "auth status --json" ]; then
              cat "$D/auth.json"
              if [ ! -f "$D/answered" ]; then
                : > "$D/answered"
                while [ ! -f "$D/go" ]; do sleep 0.05; done
              fi
              exit 0
            fi
            if [ "$1 $2" = "pr list" ]; then
              while [ ! -f "$D/go" ]; do sleep 0.05; done
              echo "[]"; exit 0
            fi
            exit 1
            """;

    private Path bin;
    private GitHubService service;

    @BeforeEach
    void setUp() throws Exception {
        Assumptions.assumeFalse(
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"),
                "the gh stand-in is a POSIX shell script");
        EditorFx.boot();
        bin = Files.createTempDirectory("editora-gh-detect").toRealPath();
        Files.writeString(bin.resolve("fakegh"), FAKE_GH);
        service = new GitHubService();
        service.setCommand("sh " + bin.resolve("fakegh"));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (bin == null) {
            return;
        }
        Files.writeString(bin.resolve("go"), "1"); // nothing stays held when a test failed early
        service.shutdown(); // each test has waited for every gh it started
        try (var paths = Files.walk(bin)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    /**
     * A request made after the running probe read the sign-in is not answered with that probe's answer: the user
     * signed out ({@code gh auth logout}) after it read "signed in" and then asked again, and was told "ready". It
     * joined the running probe; {@code GitHubReadinessFxTest.aCommandReprobesACachedNegative} timed out on macOS CI
     * waiting for the signed-out probe that never came (its Refresh joined the previous test's re-probe).
     */
    @Test
    void aRequestMadeWhileAProbeRunsGetsAProbeOfItsOwn() throws Exception {
        Files.writeString(bin.resolve("auth.json"), SIGNED_IN);
        CompletableFuture<GitHubService.Availability> first = new CompletableFuture<>();
        service.detect(first::complete);
        Await.until(() -> Files.exists(bin.resolve("answered")), "the first probe to read the sign-in");

        Files.writeString(bin.resolve("auth.json"), SIGNED_OUT); // gh auth logout
        CompletableFuture<GitHubService.Availability> second = new CompletableFuture<>();
        assertTrue(service.redetectIfOlderThan(Duration.ZERO, second::complete)); // asked again
        Files.writeString(bin.resolve("go"), "1");

        assertTrue(first.get(20, TimeUnit.SECONDS).ready(), "the first probe read a sign-in");
        GitHubService.Availability now = second.get(20, TimeUnit.SECONDS);
        assertFalse(now.ready(), "the request after the sign-out was answered by the probe before it: " + now);
        assertEquals(GitHubService.AuthState.SIGNED_OUT, now.auth());
        assertEquals(now, service.availability(), "and the signed-out answer is the one cached");
        assertEquals(2, authProbes(), "one probe each");
    }

    /** Requests made before a probe starts still share it, asking again included: no gh process per caller. */
    @Test
    void requestsMadeBeforeAProbeStartsShareIt() throws Exception {
        Files.writeString(bin.resolve("auth.json"), SIGNED_IN);
        Files.writeString(bin.resolve("answered"), "1"); // no hold in auth status
        // The probe lane runs one task at a time: an activity probe held in its pr list keeps the probe queued.
        CompletableFuture<GitHubService.Activity> activity = new CompletableFuture<>();
        service.openActivity(bin, activity::complete);
        Await.until(() -> logged("pr list") == 1, "the activity probe to hold the probe lane");
        CompletableFuture<GitHubService.Availability> first = new CompletableFuture<>();
        CompletableFuture<GitHubService.Availability> second = new CompletableFuture<>();
        service.detect(first::complete);
        assertTrue(service.redetectIfOlderThan(Duration.ZERO, second::complete));
        Files.writeString(bin.resolve("go"), "1");

        assertTrue(first.get(20, TimeUnit.SECONDS).ready());
        assertTrue(second.get(20, TimeUnit.SECONDS).ready());
        assertEquals(1, authProbes(), "both answered by one probe");
        activity.get(20, TimeUnit.SECONDS); // its gh calls have all ended
    }

    private long authProbes() throws Exception {
        return logged("auth status");
    }

    private long logged(String prefix) {
        Path log = bin.resolve("gh.log");
        if (!Files.exists(log)) {
            return 0;
        }
        try (var lines = Files.lines(log)) {
            return lines.filter(line -> line.startsWith(prefix)).count();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
