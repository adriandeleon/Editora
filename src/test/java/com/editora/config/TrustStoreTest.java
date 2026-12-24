package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.io.PathKeys;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the trusted-workspace-root store. */
class TrustStoreTest {

    @Test
    void nothingIsTrustedByDefault(@TempDir Path dir) {
        TrustStore store = new TrustStore();
        assertFalse(store.isTrusted(dir), "a fresh store must trust nothing");
        assertFalse(store.isTrusted(null));
        assertTrue(store.trustedRoots().isEmpty());
    }

    @Test
    void trustsAnExplicitlyTrustedRoot(@TempDir Path dir) {
        TrustStore store = new TrustStore();
        store.trust(dir);
        assertTrue(store.isTrusted(dir));
        assertEquals(1, store.trustedRoots().size());
    }

    @Test
    void trustIsInheritedBySubfolders(@TempDir Path dir) throws Exception {
        Path module = Files.createDirectories(dir.resolve("server/build"));
        TrustStore store = new TrustStore();
        store.trust(dir);
        assertTrue(store.isTrusted(module), "a trusted root must cover its nested build roots");
    }

    @Test
    void trustDoesNotLeakToTheParent(@TempDir Path dir) throws Exception {
        Path child = Files.createDirectories(dir.resolve("child"));
        TrustStore store = new TrustStore();
        store.trust(child);
        assertFalse(store.isTrusted(dir), "trusting a subfolder must not trust its parent");
    }

    @Test
    void trustDoesNotLeakToASiblingSharingAStringPrefix(@TempDir Path dir) throws Exception {
        // The trap: "app2".startsWith("app") is true as a *string* but false as a path.
        Path app = Files.createDirectories(dir.resolve("app"));
        Path app2 = Files.createDirectories(dir.resolve("app2"));
        TrustStore store = new TrustStore();
        store.trust(app);
        assertTrue(store.isTrusted(app));
        assertFalse(store.isTrusted(app2), "a sibling sharing a name prefix must not inherit trust");
    }

    @Test
    void revokeDropsTheEntry(@TempDir Path dir) {
        TrustStore store = new TrustStore();
        store.trust(dir);
        store.revoke(dir);
        assertFalse(store.isTrusted(dir));
        assertTrue(store.trustedRoots().isEmpty());
    }

    @Test
    void revokeAllClearsEverything(@TempDir Path dir) throws Exception {
        Path a = Files.createDirectories(dir.resolve("a"));
        Path b = Files.createDirectories(dir.resolve("b"));
        TrustStore store = new TrustStore();
        store.trust(a);
        store.trust(b);
        store.revokeAll();
        assertFalse(store.isTrusted(a));
        assertFalse(store.isTrusted(b));
    }

    @Test
    void anEntryExplicitlySetFalseIsNotTrusted(@TempDir Path dir) {
        TrustStore store = new TrustStore();
        store.roots.put(PathKeys.canonical(dir).toString(), false);
        assertFalse(store.isTrusted(dir));
        assertTrue(store.trustedRoots().isEmpty());
    }

    @Test
    void aSymlinkedRootResolvesToTheSameEntry(@TempDir Path dir) throws Exception {
        Path real = Files.createDirectories(dir.resolve("real"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (UnsupportedOperationException | IOException e) {
            return; // no symlink support (e.g. Windows without privilege) — nothing to assert
        }
        TrustStore store = new TrustStore();
        store.trust(real);
        assertTrue(store.isTrusted(link), "the same folder reached via a symlink is the same trust entry");
        assertEquals(1, store.trustedRoots().size());
    }

    /**
     * Regression: a folder trusted on the FX thread before its real path was known is stored as it was spelled
     * (canonical never looks on the FX thread). On macOS a temp folder is {@code /var/…} spelled and
     * {@code /private/var/…} resolved, and a {@code .venv} in a folder trusted that way was still held back as
     * untrusted (PythonInterpreterStatusFxTest failed on every cold macOS shard).
     */
    @Test
    void aRootStoredUnderALinkedSpellingCoversTheFolderItResolvesTo(@TempDir Path dir) throws Exception {
        Path real = Files.createDirectories(dir.resolve("real"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (UnsupportedOperationException | IOException e) {
            return; // no symlink support (e.g. Windows without privilege) — nothing to assert
        }
        Path venv = Files.createDirectories(real.resolve("proj/.venv"));
        TrustStore store = new TrustStore();
        store.roots.put(link.resolve("proj").toString(), true); // what trust() stores on a cold FX thread
        assertTrue(store.isTrusted(venv), "the folder the trusted spelling resolves to is trusted");
        assertTrue(store.isTrusted(link.resolve("proj/.venv")));
        assertFalse(store.isTrusted(real), "not its parent");
    }

    /**
     * Regression (AdeWorktreeSessionsFxTest on Windows CI, 2026-12-24: no trust prompt after a revoke): a folder stored
     * as it was spelled (there {@code RUNNER~1} for {@code runneradmin}) was revoked under its resolved name only, so
     * the entry stayed and the folder was still trusted.
     */
    @Test
    void revokeDropsAnEntryStoredUnderALinkedSpelling(@TempDir Path dir) throws Exception {
        Path real = Files.createDirectories(dir.resolve("real/proj"));
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, real.getParent());
        } catch (UnsupportedOperationException | IOException e) {
            return; // no symlink support (e.g. Windows without privilege) — nothing to assert
        }
        Path spelled = link.resolve("proj");
        for (Path asked : List.of(real, spelled)) { // Settings revokes the stored spelling, the window its project
            TrustStore store = new TrustStore();
            store.roots.put(spelled.toString(), true); // what trust() stores on a cold FX thread
            store.worktreeSetups.put(spelled.toString(), "sha");
            store.trust(dir.resolve("other"));

            store.revoke(asked);

            assertFalse(store.isTrusted(real), "still trusted after revoking " + asked);
            assertFalse(store.isTrusted(spelled));
            assertTrue(store.worktreeSetups.isEmpty(), "its approved worktree setup goes with it");
            assertEquals(1, store.trustedRoots().size(), "another folder's trust stays");
        }
    }

    @Test
    void revokingAFolderLeavesTheTrustOfTheFolderAboveIt(@TempDir Path dir) throws Exception {
        Path child = Files.createDirectories(dir.resolve("child"));
        TrustStore store = new TrustStore();
        store.trust(dir);
        store.trust(child);
        store.revoke(child);
        assertEquals(1, store.trustedRoots().size());
        assertTrue(store.isTrusted(child), "inherited still");
    }

    @Test
    void anUnparseableStoredKeyIsIgnoredRatherThanThrowing(@TempDir Path dir) {
        TrustStore store = new TrustStore();
        store.roots.put("\0not-a-path", true); // a NUL is invalid on every supported filesystem
        store.trust(dir);
        assertTrue(store.isTrusted(dir), "a bad key must not stop a good one from matching");
    }

    @org.junit.jupiter.api.Test
    void trustingAFolderOnAHostSaysNothingAboutTheSameFolderHere(@org.junit.jupiter.api.io.TempDir Path dir)
            throws IOException {
        TrustStore store = new TrustStore();
        // The same path, here and on the host. ("/srv/app" here is a drive-relative path on Windows; it does not
        // have to exist, and which folder it names makes no difference to what is trusted.)
        Path local = Path.of("/srv/app");
        try (FakeRemoteHost host = new FakeRemoteHost(dir, "ana@build:22")) {
            Path remote = host.path("/srv/app");

            store.trust(remote);

            Assertions.assertTrue(store.isTrusted(remote));
            Assertions.assertTrue(store.isTrusted(remote.resolve("server")), "inherited");
            Assertions.assertFalse(store.isTrusted(local), "the local folder was never trusted");
            Assertions.assertEquals(
                    List.of("sftp://ana@build:22/srv/app"), store.trustedRoots(), "stored with its host");

            store.revoke(remote);
            store.trust(local);
            Assertions.assertTrue(store.isTrusted(local));
            Assertions.assertFalse(store.isTrusted(remote), "nor the other way round");
        }
    }

    @org.junit.jupiter.api.Test
    void aTrustedRemoteFolderIsNotTrustedOnAnotherHostAndIsHarmlessWhileDisconnected(
            @org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        TrustStore store = new TrustStore();
        try (FakeRemoteHost one = new FakeRemoteHost(dir, "ana@one:22");
                FakeRemoteHost two = new FakeRemoteHost(dir, "ana@two:22")) {
            store.trust(one.path("/srv/app"));

            Assertions.assertFalse(store.isTrusted(two.path("/srv/app")));
        }
        // Both hosts are gone: the entry resolves to nothing and matches nothing, without throwing.
        Assertions.assertFalse(store.isTrusted(Path.of("/srv/app")));
    }
}
