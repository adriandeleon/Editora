package com.editora.process;

import java.time.Instant;
import java.util.List;

import com.editora.process.ProcessRegistryStaleParentTest.FakeHandle;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ProcessRegistry#stopHandleTree} on fakes, so nothing real is ended: it never asks Editora to end, and still
 * ends a server an agent started with what that server started (master readiness review 2026-12-11, R2). The stops
 * run in order on the one reaper thread, so a stop queued after another has run means the first has too.
 */
class ProcessRegistryStopTreeTest {

    private static final Instant SEEN = Instant.parse("2026-12-11T10:00:00Z");

    @Test
    void aStopNeverAsksEditoraToEnd() throws InterruptedException {
        FakeHandle editora = new FakeHandle(ProcessHandle.current().pid(), SEEN);
        FakeHandle after = new FakeHandle(987_654_330L, SEEN);

        ProcessRegistry.stopHandleTree(editora, 60_000);
        ProcessRegistry.stopHandleTree(after, 60_000);

        Await.until(() -> after.asked > 0, "the stop queued after it ran");
        assertEquals(0, editora.asked, "a process with Editora's id was asked to end");
    }

    @Test
    void aServerAnAgentStartedIsStoppedWithWhatItStarted() throws InterruptedException {
        // An agent Editora started started the server, so the server and its children are Editora's descendants:
        // they are what the Running section lists, and a stop must still reach the children.
        FakeHandle worker = new FakeHandle(987_654_322L, SEEN);
        FakeHandle server = new FakeHandle(987_654_321L, SEEN, List.of(worker));

        ProcessRegistry.stopHandleTree(server, 60_000);

        Await.until(() -> server.asked > 0 && worker.asked > 0, "the server and its worker asked to end");
    }
}
