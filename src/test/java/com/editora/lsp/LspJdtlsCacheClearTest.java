package com.editora.lsp;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LspManager#clearJdtlsWorkspaces} ({@code lsp.clearJavaIndexCaches}): nothing else ever deletes a jdtls
 * workspace, so the folder grew by one per Java project ever opened. The clear must free the idle ones and never
 * touch one a server is using.
 */
class LspJdtlsCacheClearTest {

    @TempDir
    Path tempDir;

    /** {@code <config>/jdtls-workspaces}: the shared index is its sibling, {@code <config>/jdtls-shared-index}. */
    private Path base;

    @BeforeEach
    void makeBase() throws Exception {
        base = Files.createDirectories(tempDir.resolve("jdtls-workspaces"));
    }

    private Path sharedIndex(int bytes) throws Exception {
        Path shared = Files.createDirectories(tempDir.resolve("jdtls-shared-index"));
        Files.write(shared.resolve("1234567890.index"), new byte[bytes]);
        return shared;
    }

    private Path workspace(String name, int bytes) throws Exception {
        Path ws = base.resolve(name);
        Files.createDirectories(ws.resolve(".metadata"));
        Files.write(ws.resolve(".metadata/index.dat"), new byte[bytes]);
        return ws;
    }

    @Test
    void idleWorkspacesAreDeletedAndTheirSizeReported() throws Exception {
        Path a = workspace("clear-idle-a", 1000);
        Path b = workspace("clear-idle-b-2", 500);

        var result = LspManager.clearJdtlsWorkspaces(base);

        assertEquals(new LspManager.JdtlsCacheClearResult(2, 1500, 0), result);
        assertFalse(Files.exists(a));
        assertFalse(Files.exists(b));
        assertTrue(Files.isDirectory(base), "the base folder itself stays");
    }

    @Test
    void aWorkspaceClaimedByALiveSessionIsKept() throws Exception {
        Path ws = workspace("clear-claimed", 100);
        String claimed = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "clear-claimed");
        try {
            assertEquals("clear-claimed", claimed);
            var result = LspManager.clearJdtlsWorkspaces(base);
            assertEquals(new LspManager.JdtlsCacheClearResult(0, 0, 1), result);
            assertTrue(Files.exists(ws.resolve(".metadata/index.dat")));
        } finally {
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(claimed);
        }
        // The clear released only its own claims: the session's claim was still in force above, and the name
        // is claimable again now that the session let it go.
        String again = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "clear-claimed");
        JdtlsWorkspaces.releaseJdtlsWorkspaceName(again);
        assertEquals("clear-claimed", again);
    }

    @Test
    void aWorkspaceLockedByAnotherServerIsKept() throws Exception {
        Path ws = workspace("clear-locked", 100);
        Path idle = workspace("clear-unlocked", 100);
        Path lockFile = ws.resolve(".metadata/.lock");
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var ignored = channel.lock()) {
            var result = LspManager.clearJdtlsWorkspaces(base);
            assertEquals(1, result.deleted());
            assertEquals(1, result.kept());
        }
        assertTrue(Files.exists(ws.resolve(".metadata/index.dat")), "a locked index is never half-deleted");
        assertFalse(Files.exists(idle));
    }

    @Test
    void failureMarkersGoWithTheirWorkspace() throws Exception {
        workspace("clear-marked", 10);
        Path marker = base.resolve(".clear-marked.initialize-failed");
        Path orphan = base.resolve(".clear-gone.initialize-failed");
        Files.writeString(marker, "initialize failed");
        Files.writeString(orphan, "initialize failed");
        Path unrelated = base.resolve("notes.txt");
        Files.writeString(unrelated, "not a workspace");

        LspManager.clearJdtlsWorkspaces(base);

        assertFalse(Files.exists(marker));
        assertFalse(Files.exists(orphan));
        assertTrue(Files.exists(unrelated), "only workspace folders and their markers are touched");
    }

    @Test
    void aMissingBaseClearsNothing() {
        var none = new LspManager.JdtlsCacheClearResult(0, 0, 0);
        assertEquals(none, LspManager.clearJdtlsWorkspaces(base.resolve("never-created")));
        assertEquals(none, LspManager.clearJdtlsWorkspaces(null));
    }

    @Test
    void theSharedLibraryIndexGoesWhenNoServerUsesAnyWorkspace() throws Exception {
        workspace("clear-shared-a", 1000);
        Path shared = sharedIndex(4000);

        var result = LspManager.clearJdtlsWorkspaces(base);

        assertEquals(new LspManager.JdtlsCacheClearResult(2, 5000, 0), result, "the shared index is one more cache");
        assertFalse(Files.exists(shared));
    }

    @Test
    void theSharedLibraryIndexAloneIsCleared() throws Exception {
        Files.delete(base); // a workspace folder never made, or cleared by hand: the shared index still goes
        Path shared = sharedIndex(300);
        assertEquals(new LspManager.JdtlsCacheClearResult(1, 300, 0), LspManager.clearJdtlsWorkspaces(base));
        assertFalse(Files.exists(shared));
        assertEquals(
                new LspManager.JdtlsCacheClearResult(0, 0, 0),
                LspManager.clearJdtlsWorkspaces(base),
                "nothing left, nothing counted twice");
    }

    @Test
    void theSharedLibraryIndexStaysWhileAServerOfThisProcessRuns() throws Exception {
        Path idle = workspace("clear-shared-idle", 100);
        workspace("clear-shared-live", 100);
        Path shared = sharedIndex(4000);
        String claimed = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "clear-shared-live");
        try {
            var result = LspManager.clearJdtlsWorkspaces(base);

            assertEquals(new LspManager.JdtlsCacheClearResult(1, 100, 2), result);
            assertFalse(Files.exists(idle));
            assertTrue(Files.exists(shared.resolve("1234567890.index")), "a running jdtls reads it");
        } finally {
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(claimed);
        }
    }

    @Test
    void theSharedLibraryIndexStaysWhileAServerStartsOnAFolderWithNoWorkspaceYet() throws Exception {
        Path shared = sharedIndex(100);
        // claimed at the start, before the server makes its workspace folder and begins filling the shared index
        String claimed = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "clear-shared-starting");
        try {
            var result = LspManager.clearJdtlsWorkspaces(base);

            assertEquals(new LspManager.JdtlsCacheClearResult(0, 0, 1), result);
            assertTrue(Files.exists(shared.resolve("1234567890.index")));
        } finally {
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(claimed);
        }
    }

    @Test
    void theSharedLibraryIndexStaysWhileAnotherProcessRunsAServer() throws Exception {
        Path ws = workspace("clear-shared-locked", 100);
        Path shared = sharedIndex(100);
        try (var channel = FileChannel.open(
                        ws.resolve(".metadata/.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var ignored = channel.lock()) {
            var result = LspManager.clearJdtlsWorkspaces(base);
            assertEquals(new LspManager.JdtlsCacheClearResult(0, 0, 2), result);
        }
        assertTrue(Files.exists(shared.resolve("1234567890.index")));
    }

    @Test
    void theSharedIndexFolderIsTheWorkspacesSibling() {
        assertEquals(
                tempDir.resolve("jdtls-shared-index").toAbsolutePath(),
                JdtlsWorkspaces.sharedIndexDir(tempDir.resolve("jdtls-workspaces")));
    }
}
