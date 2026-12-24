package com.editora.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TrustStore#revokeStored}: revoking an entry as Settings lists it. Apart from {@code TrustStoreTest}, whose
 * regression tests must compile against the code before this method (scripts/ci/fail-before.sh).
 */
class TrustStoreRevokeStoredTest {

    @Test
    void aRemoteEntryGoesWhetherOrNotItsHostIsConnected(@TempDir Path dir) throws IOException {
        TrustStore store = new TrustStore();
        try (FakeRemoteHost host = new FakeRemoteHost(dir, "ana@build:22")) {
            Path app = host.path("/srv/app");
            store.trust(app);
            store.trust(host.path("/srv/other"));
            store.approveWorktreeSetup(app, "sha");
            store.revokeStored("sftp://ana@build:22/srv/app");
            assertFalse(store.isTrusted(app));
            assertEquals(Map.of(), store.worktreeSetups);
            assertEquals(List.of("sftp://ana@build:22/srv/other"), store.trustedRoots());
        }
        store.revokeStored("sftp://ana@build:22/srv/other"); // the host is gone
        assertEquals(List.of(), store.trustedRoots());
    }

    @Test
    void aRemoteEntryLeavesTheLocalFolderOfThatNameTrusted() {
        Path local = Path.of("/srv/app");
        TrustStore store = new TrustStore();
        store.trust(local);
        store.roots.put("sftp://ana@build:22/srv/app", true);
        store.revokeStored("sftp://ana@build:22/srv/app");
        assertEquals(1, store.trustedRoots().size());
        assertTrue(store.isTrusted(local));
    }

    @Test
    void anEntryThatIsNoPathHereCanStillBeRevoked() {
        TrustStore store = new TrustStore();
        store.roots.put("\0not-a-path", true); // a NUL is invalid on every supported filesystem
        store.revokeStored("\0not-a-path");
        assertEquals(List.of(), store.trustedRoots());
    }
}
