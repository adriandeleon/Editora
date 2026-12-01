package com.editora.process;

import java.util.List;

import com.editora.process.ProcessRegistryStaleParentTest.FakeHandle;
import org.junit.jupiter.api.Test;

import static com.editora.process.ProcessRegistryStaleParentTest.ROOT_START;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ProcessRegistry#descendantsOf(ProcessHandle)}, for a process Editora did not start (a debug adapter's
 * program, a ledger row): only what started after the root, as for a {@link Process} (see
 * {@link ProcessRegistryStaleParentTest}).
 */
class ProcessRegistryHandleDescendantsTest {

    @Test
    void aHandleRootKeepsOnlyWhatStartedAfterIt() {
        FakeHandle child = new FakeHandle(5001, ROOT_START.plusMillis(5));
        FakeHandle older = new FakeHandle(612, ROOT_START.minusSeconds(60));
        FakeHandle unknown = new FakeHandle(700, null);
        FakeHandle root = new FakeHandle(4242, ROOT_START, List.of(child, older, unknown));

        assertEquals(List.of(child), ProcessRegistry.descendantsOf(root));
        root.alive = false;
        assertTrue(ProcessRegistry.descendantsOf(root).isEmpty(), "a root that has exited has no descendants");
    }
}
