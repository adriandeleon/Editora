package com.editora.ipc;

import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The single-instance handoff: the wire format, and the claim/forward/stale decisions end to end over a real
 * loopback socket (no GUI — {@link SingleInstance} deliberately knows nothing about windows).
 */
class SingleInstanceTest {

    private static final List<String> ARGS = List.of("--expert", "/tmp/a file.txt");

    // --- wire format -------------------------------------------------------------------------------

    @Test
    void aRequestRoundTripsThroughTheWireFormat() {
        String line = SingleInstance.buildRequest("tok", ARGS);
        assertEquals(ARGS, SingleInstance.parseRequest(line, "tok"));
    }

    @Test
    void argumentsSurviveSpacesNewlinesAndUnicode() {
        // A path is user data: re-splitting it on the far side would open the wrong file, or none.
        List<String> nasty = List.of("/tmp/two words.txt", "/tmp/with\nnewline.md", "/tmp/ünïcode ✓.txt");
        assertEquals(nasty, SingleInstance.parseRequest(SingleInstance.buildRequest("tok", nasty), "tok"));
    }

    @Test
    void aRequestWithTheWrongTokenIsRejected() {
        assertNull(SingleInstance.parseRequest(SingleInstance.buildRequest("other", ARGS), "tok"));
    }

    @Test
    void malformedRequestsAreRejectedRatherThanPartiallyApplied() {
        assertNull(SingleInstance.parseRequest(null, "tok"));
        assertNull(SingleInstance.parseRequest("", "tok"));
        assertNull(SingleInstance.parseRequest("NOT-EDITORA tok 6162", "tok"));
        assertNull(SingleInstance.parseRequest(SingleInstance.MAGIC + " tok zzzz", "tok")); // not hex
        assertNull(SingleInstance.parseRequest(SingleInstance.MAGIC, "tok")); // no token at all
    }

    @Test
    void anEmptyExpectedTokenNeverAuthenticates() {
        // Guards the degenerate case where a corrupt endpoint yields a blank token: it must not become a
        // wildcard that lets any local process drive the editor.
        assertNull(SingleInstance.parseRequest(SingleInstance.MAGIC + "  6162", ""));
        assertNull(SingleInstance.parseRequest(SingleInstance.MAGIC + "  6162", null));
    }

    /**
     * Windows ends a line with {@code \r\n}. Both sides used to write the platform separator and compare the
     * reply to the bare acknowledgement, so there every reply carried a stray {@code \r}, failed the check,
     * and no launch was ever forwarded to the running editor.
     */
    @Test
    void aLineEndedTheWindowsWayReadsTheSameAsOneEndedWithLf() throws Exception {
        String request = SingleInstance.buildRequest("tok", ARGS);
        for (String terminator : List.of("\n", "\r\n")) {
            String line = SingleInstance.readBounded(new BufferedReader(new StringReader(request + terminator)));
            assertEquals(request, line);
            assertEquals(ARGS, SingleInstance.parseRequest(line, "tok"));
        }
    }

    // --- claim / forward ---------------------------------------------------------------------------
    //
    // Claiming the endpoint is asynchronous (it drags java.net + security class loading off the startup
    // path), so these await it explicitly rather than sleeping.

    @Test
    void theFirstLaunchBecomesPrimaryAndPublishesAnEndpoint(@TempDir Path dir) throws Exception {
        SingleInstance.Result first = SingleInstance.start(dir, ARGS, true);
        try {
            assertEquals(SingleInstance.Role.PRIMARY, first.role());
            assertNotNull(first.instance());
            awaitServing(first);
            assertTrue(Files.isRegularFile(dir.resolve(SingleInstance.ENDPOINT_FILE)));
        } finally {
            close(first);
        }
    }

    @Test
    void aLaunchWithNothingToOpenIsDeliveredTooSoTheLauncherDoesNotStartASecondProcess(@TempDir Path dir)
            throws Exception {
        // Clicking the launcher again, or `editora` with no file: an empty request, not "nothing to forward".
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            primary.instance().setListener(received::add);

            SingleInstance.Result second = SingleInstance.start(dir, List.of(), true, false);

            assertTrue(second.forwarded());
            assertTrue(waitFor(() -> !received.isEmpty()), "the primary never received the launch");
            assertEquals(List.of(), received.get(0));
        } finally {
            close(primary);
        }
    }

    @Test
    void aNewFileOrDiffLaunchIsOnlySentToARunningBuildThatOpensThem(@TempDir Path dir) throws Exception {
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            primary.instance().setListener(received::add);
            List<String> diff = List.of("--diff-ui", "/a/left.txt", "/a/right.txt");

            // This build says it opens them, so the launch is handed over with its arguments.
            SingleInstance.Result sent = SingleInstance.start(dir, diff, true, SingleInstance.Needs.NEW_WINDOWS);
            assertTrue(sent.forwarded());
            assertTrue(waitFor(() -> !received.isEmpty()));
            assertEquals(List.of(diff), List.copyOf(received));

            // A build from before that, still running across an upgrade, would show nothing: not sent.
            Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
            Files.writeString(endpoint, Files.readString(endpoint).replace("opens=", "opened="));
            SingleInstance.Result held = SingleInstance.start(dir, diff, true, SingleInstance.Needs.NEW_WINDOWS);
            assertEquals(SingleInstance.Role.STANDALONE, held.role(), "it starts its own editor, as before");
            assertTrue(SingleInstance.start(dir, List.of(), true, SingleInstance.Needs.ANY)
                    .forwarded());
        } finally {
            close(primary);
        }
    }

    @Test
    void anAdeLaunchIsOnlySentToARunningBuildThatOpensTheAde(@TempDir Path dir) throws Exception {
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            primary.instance().setListener(received::add);
            List<String> ade = List.of("--ade", "--project=/work/alpha");

            // This build says it opens the ADE (CLI-07): the launch is handed over with its arguments.
            SingleInstance.Result sent = SingleInstance.start(dir, ade, true, SingleInstance.Needs.ADE);
            assertTrue(sent.forwarded());
            assertTrue(waitFor(() -> !received.isEmpty()));
            assertEquals(List.of(ade), List.copyOf(received));

            // A build from before the ADE, still running across an upgrade, would open no ADE: not sent. Its
            // --new-file and --diff-ui launches still are, since the ADE has a key of its own in the endpoint.
            Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
            Files.writeString(endpoint, Files.readString(endpoint).replace("windows=ade", "windows="));
            SingleInstance.Result held = SingleInstance.start(dir, ade, true, SingleInstance.Needs.ADE);
            assertEquals(SingleInstance.Role.STANDALONE, held.role(), "it starts its own editor, as before");
            assertTrue(SingleInstance.start(dir, List.of("--new-file"), true, SingleInstance.Needs.NEW_WINDOWS)
                    .forwarded());
        } finally {
            close(primary);
        }
    }

    @Test
    void aLaunchWithNothingToOpenIsNotSentToARunningBuildThatWouldIgnoreIt(@TempDir Path dir) throws Exception {
        // An older build still running across an upgrade: it only knows "open these files".
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
            Files.writeString(endpoint, Files.readString(endpoint).replace("accepts=any", "accepts=files"));
            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            primary.instance().setListener(received::add);

            SingleInstance.Result bare = SingleInstance.start(dir, List.of(), true, false);
            assertEquals(SingleInstance.Role.STANDALONE, bare.role(), "it starts its own editor, as before");

            SingleInstance.Result files = SingleInstance.start(dir, ARGS, true, true);
            assertTrue(files.forwarded(), "a plain file launch is still handed over");
            assertTrue(waitFor(() -> !received.isEmpty()));
            assertEquals(List.of(ARGS), List.copyOf(received));
        } finally {
            close(primary);
        }
    }

    @Test
    void aSecondLaunchIsForwardedToTheFirstRatherThanStartingAnother(@TempDir Path dir) throws Exception {
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            primary.instance().setListener(received::add);

            SingleInstance.Result second = SingleInstance.start(dir, ARGS, true);
            assertEquals(SingleInstance.Role.FORWARDED, second.role());
            assertTrue(second.forwarded());
            assertNull(second.instance(), "a forwarded launch owns nothing to clean up");

            assertTrue(waitFor(() -> !received.isEmpty()), "the primary never received the launch");
            assertEquals(ARGS, received.get(0));
        } finally {
            close(primary);
        }
    }

    @Test
    void aLaunchArrivingBeforeTheUiIsReadyIsBufferedNotDropped(@TempDir Path dir) throws Exception {
        // A click can land while the primary is still building its window — the case that made the macOS
        // handler buffer its cold-launch event too.
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            SingleInstance.Result second = SingleInstance.start(dir, ARGS, true);
            assertEquals(SingleInstance.Role.FORWARDED, second.role());

            CopyOnWriteArrayList<List<String>> received = new CopyOnWriteArrayList<>();
            // Listener installed only now, after the request has already been delivered.
            primary.instance().setListener(received::add);
            assertTrue(waitFor(() -> !received.isEmpty()), "a launch delivered before the UI existed was lost");
            assertEquals(ARGS, received.get(0));
        } finally {
            close(primary);
        }
    }

    @Test
    void anExplicitlyNewInstanceDoesNotForwardAndLeavesThePrimaryServing(@TempDir Path dir) throws Exception {
        SingleInstance.Result primary = SingleInstance.start(dir, List.of(), true);
        try {
            awaitServing(primary);
            // allowForward=false is App.shouldForwardLaunch saying no (e.g. --new-instance).
            SingleInstance.Result second = SingleInstance.start(dir, ARGS, false);
            assertEquals(SingleInstance.Role.STANDALONE, second.role());
            assertNull(second.instance(), "a live primary must not be evicted by a launch that declined to talk");
            assertTrue(primary.instance().serving(), "the original must still own the endpoint");
        } finally {
            close(primary);
        }
    }

    @Test
    void aStaleEndpointFromACrashIsReapedAndTheLaunchBecomesPrimary(@TempDir Path dir) throws Exception {
        // A crash leaves the file advertising a port nobody is listening on. Port 1 is reserved and will not
        // be bound on a test machine, so this models "the recorded port is dead".
        Files.writeString(
                dir.resolve(SingleInstance.ENDPOINT_FILE),
                "magic=" + SingleInstance.MAGIC + "\nport=1\ntoken=dead\npid=1\n");

        SingleInstance.Result result = SingleInstance.start(dir, ARGS, true);
        try {
            assertEquals(SingleInstance.Role.PRIMARY, result.role(), "a dead endpoint must not strand the launch");
            awaitServing(result);
        } finally {
            close(result);
        }
    }

    @Test
    void aCorruptEndpointDoesNotDisableHandoffForever(@TempDir Path dir) throws Exception {
        // A truncated write (disk full, a crash mid-publish) leaves a file naming no port. The claim moves
        // the new endpoint into place *without* REPLACE_EXISTING — that is what settles the startup race —
        // so an unusable leftover has to be reaped, or single-instance would stay off from then on, silently
        // and permanently. This failed on the first run of this test, which is why it is here.
        Files.writeString(dir.resolve(SingleInstance.ENDPOINT_FILE), "not a properties file at all ");

        SingleInstance.Result result = SingleInstance.start(dir, ARGS, true);
        try {
            assertEquals(SingleInstance.Role.PRIMARY, result.role());
            awaitServing(result);
        } finally {
            close(result);
        }
    }

    @Test
    void closingThePrimaryRemovesTheEndpointSoTheNextLaunchClaimsIt(@TempDir Path dir) throws Exception {
        SingleInstance.Result first = SingleInstance.start(dir, List.of(), true);
        awaitServing(first);
        first.instance().close();
        assertFalse(Files.exists(dir.resolve(SingleInstance.ENDPOINT_FILE)));

        SingleInstance.Result second = SingleInstance.start(dir, ARGS, true);
        try {
            assertEquals(SingleInstance.Role.PRIMARY, second.role());
            awaitServing(second);
        } finally {
            close(second);
        }
    }

    @Test
    void instancesInDifferentConfigDirsNeverSeeEachOther(@TempDir Path a, @TempDir Path b) throws Exception {
        // --dev and --config-dir scope an instance purely by living in different directories; a dev launch
        // handing off to the production editor would be the worst failure this could have.
        SingleInstance.Result prod = SingleInstance.start(a, List.of(), true);
        SingleInstance.Result dev = SingleInstance.start(b, ARGS, true);
        try {
            assertEquals(SingleInstance.Role.PRIMARY, prod.role());
            assertEquals(SingleInstance.Role.PRIMARY, dev.role(), "a separate config dir is a separate instance");
            awaitServing(prod);
            awaitServing(dev);
        } finally {
            close(prod);
            close(dev);
        }
    }

    // --- endpoint ownership ------------------------------------------------------------------------

    @Test
    void aClaimDoesNotDeleteAnEndpointPublishedAfterStartLooked(@TempDir Path dir) throws Exception {
        Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
        // start() saw a dead endpoint and decided to become primary…
        Files.writeString(endpoint, "magic=" + SingleInstance.MAGIC + "\nport=1\ntoken=dead\npid=1\n");
        SingleInstance late = SingleInstance.beforeClaim(dir);
        // …but before its (asynchronous) claim ran, another launch reaped that file and published its own.
        String theirs = "magic=" + SingleInstance.MAGIC + "\nport=2\ntoken=fresh\npid=2\n";
        Files.writeString(endpoint, theirs);

        late.claim();

        assertEquals(theirs, Files.readString(endpoint), "a live instance's endpoint is not ours to remove");
        assertFalse(late.serving(), "this process simply runs without receiving forwards");
        late.close();
        assertEquals(theirs, Files.readString(endpoint), "and closing must not remove it either");
    }

    @Test
    void aClaimStillReapsTheEndpointStartJudgedDead(@TempDir Path dir) throws Exception {
        Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
        Files.writeString(endpoint, "magic=" + SingleInstance.MAGIC + "\nport=1\ntoken=dead\npid=1\n");
        SingleInstance instance = SingleInstance.beforeClaim(dir);

        instance.claim();
        try {
            assertTrue(instance.serving(), "the same dead endpoint is still replaced");
            assertFalse(Files.readString(endpoint).contains("token=dead"));
        } finally {
            instance.close();
        }
    }

    @Test
    void closingDoesNotRemoveASuccessorsEndpoint(@TempDir Path dir) throws Exception {
        Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
        SingleInstance.Result first = SingleInstance.start(dir, List.of(), true);
        awaitServing(first);
        // The first instance stopped answering for a while; a later launch judged it dead and took over.
        String successor = "magic=" + SingleInstance.MAGIC + "\nport=2\ntoken=successor\npid=2\n";
        Files.writeString(endpoint, successor);

        first.instance().close();

        assertEquals(successor, Files.readString(endpoint));
    }

    /** Waits for the asynchronous claim to land and asserts this process ended up owning the endpoint. */
    private static void awaitServing(SingleInstance.Result r) throws InterruptedException {
        assertNotNull(r.instance());
        // The claim's latch is the event; the test default bounds it (5 s was short for a cold, loaded fork, where the
        // claim loads java.net and the security classes).
        assertTrue(r.instance().awaitClaim(Await.DEFAULT_TIMEOUT.toMillis()), "the claim never completed");
        assertTrue(r.instance().serving(), "the claim completed but did not acquire the endpoint");
    }

    private static void close(SingleInstance.Result r) {
        if (r != null && r.instance() != null) {
            r.instance().close();
        }
    }

    /** Waits for a condition for up to 10 s (the delivery hop is another thread). */
    private static boolean waitFor(BooleanSupplier condition) throws InterruptedException {
        return Await.holdsWithin(condition, Duration.ofSeconds(10));
    }
}
