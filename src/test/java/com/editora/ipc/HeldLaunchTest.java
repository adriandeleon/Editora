package com.editora.ipc;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.editora.ipc.SingleInstance.HoldResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code editora --wait} and {@code command | editora -} over a real loopback connection. */
class HeldLaunchTest {

    private record Arrived(List<String> args, HeldLaunch held) {}

    @TempDir
    Path dir;

    private SingleInstance editor;
    private final LinkedBlockingQueue<Arrived> arrived = new LinkedBlockingQueue<>();

    private void startEditor() throws Exception {
        editor = SingleInstance.start(dir, List.of(), true).instance();
        assertTrue(editor.awaitClaim(20_000) && editor.serving());
        editor.setHeldListener((args, held) -> arrived.add(new Arrived(args, held)));
    }

    @AfterEach
    void stop() {
        if (editor != null) {
            editor.close();
        }
    }

    private CompletableFuture<HoldResult> hold(String input, String... args) {
        ByteArrayInputStream in =
                input == null ? null : new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8));
        return CompletableFuture.supplyAsync(() -> SingleInstance.hold(dir, List.of(args), in));
    }

    private Arrived next() throws Exception {
        Arrived a = arrived.poll(20, TimeUnit.SECONDS);
        assertNotNull(a, "the launch never arrived");
        return a;
    }

    @Test
    void theLaunchWaitsUntilItIsAnsweredWhileOthersAreServed() throws Exception {
        startEditor();
        CompletableFuture<HoldResult> waiting = hold(null, "--wait", "/a/COMMIT_EDITMSG");
        Arrived a = next();
        assertEquals(List.of("--wait", "/a/COMMIT_EDITMSG"), a.args());

        assertTrue(SingleInstance.start(dir, List.of("/b.txt"), true).forwarded(), "another launch gets through");
        assertEquals(List.of("/b.txt"), next().args());
        assertFalse(waiting.isDone());

        a.held().done(true);
        a.held().done(false); // only the first answer counts
        assertEquals(HoldResult.DONE, waiting.get(20, TimeUnit.SECONDS));
    }

    @Test
    void standardInputArrivesWhole() throws Exception {
        startEditor();
        CompletableFuture<HoldResult> waiting = hold("héllo\nworld\n", "--stdin");
        Arrived a = next();
        assertEquals("héllo\nworld\n", new String(a.held().input(0).readAllBytes(), StandardCharsets.UTF_8));
        a.held().done(false);
        assertEquals(HoldResult.FAILED, waiting.get(20, TimeUnit.SECONDS));
    }

    /** The tab of {@code tail -f log | editora -} is closed while lines still arrive: the answer gets through. */
    @Test
    void theAnswerArrivesThoughInputIsLeftUnread() throws Exception {
        startEditor();
        InputStream endless = new InputStream() {
            @Override
            public int read() {
                return 'x';
            }
        };
        CompletableFuture<HoldResult> waiting =
                CompletableFuture.supplyAsync(() -> SingleInstance.hold(dir, List.of("--stdin"), endless));
        HeldLaunch held = next().held();
        assertEquals('x', held.input(0).read());
        held.done(true);
        assertEquals(HoldResult.DONE, waiting.get(20, TimeUnit.SECONDS));
    }

    @Test
    void anEditorThatEndsWithoutAnsweringIsReportedAsLost() throws Exception {
        startEditor();
        CompletableFuture<HoldResult> waiting = hold(null, "--wait", "/a.txt");
        next();
        editor.close();
        assertEquals(HoldResult.LOST, waiting.get(20, TimeUnit.SECONDS));
    }

    @Test
    void anOlderEditorIsNotAskedToWait() throws Exception {
        assertEquals(HoldResult.NOT_RUNNING, SingleInstance.hold(dir, List.of(), null));
        startEditor();
        Path endpoint = dir.resolve(SingleInstance.ENDPOINT_FILE);
        Files.writeString(endpoint, Files.readString(endpoint).replace("holds=", "held="));
        assertEquals(HoldResult.TOO_OLD, SingleInstance.hold(dir, List.of("--wait", "/a.txt"), null));
        assertTrue(arrived.isEmpty());
    }

    @Test
    void aPlainListenerNeverLeavesALaunchHanging() throws Exception {
        startEditor();
        CopyOnWriteArrayList<List<String>> plain = new CopyOnWriteArrayList<>();
        editor.setListener(plain::add);
        assertEquals(HoldResult.FAILED, hold(null, "--wait", "/a.txt").get(20, TimeUnit.SECONDS));
        assertEquals(1, plain.size());
    }
}
