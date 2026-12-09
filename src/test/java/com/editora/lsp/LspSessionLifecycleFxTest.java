package com.editora.lsp;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Session <b>lifetime</b>: idle eviction (#669), the crash-vs-deliberate-teardown distinction (#666), and the
 * per-root jdtls workspace claim (#668). Each of these is a past fix whose behaviour lived only in the code —
 * the pure helpers around them are unit-tested, but nothing exercised the actual transitions.
 *
 * <p>Driven through {@code setSessionStarterForTest} (no fork) with {@code setIdleEvictionGraceForTest}
 * shortening the 3-minute production grace, and {@code simulateServerDeathForTest} standing in for the
 * {@code process.onExit()} that cannot happen without a process.
 */
@Tag("fx")
class LspSessionLifecycleFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<LanguageServerSession> sessions = new CopyOnWriteArrayList<>();
    private final List<String> crashedServers = new CopyOnWriteArrayList<>();
    private final List<Path> crashedRoots = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        sessions.clear();
        crashedServers.clear();
        crashedRoots.clear();
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            sessions.add(session);
            session.attachForTest(new FakeLanguageServer(), new ServerCapabilities());
        });
        manager.setOnSessionCrashed((serverId, r) -> {
            crashedServers.add(serverId);
            crashedRoots.add(r);
        });
        manager.configure(true, Map.of("java", "jdtls"));
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
    }

    private Path javaFile(String name) throws Exception {
        Path f = root.resolve(name);
        Files.writeString(f, "class X {}\n");
        return f;
    }

    private static void drainFx() throws Exception {
        var latch = new CountDownLatch(1);
        Platform.runLater(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX queue did not drain");
    }

    /** Polls until {@code condition} holds or the timeout expires, draining FX each round. */
    private static void awaitFx(BooleanSupplier condition, String what) throws Exception {
        drainFx();
        Await.until(condition, what, Duration.ofSeconds(10));
    }

    // --- #669: idle eviction ------------------------------------------------------------------------

    /**
     * Closing the last document of a root evicts its session after the grace period. Before #669 the server
     * stayed alive until the window closed, so browsing Java files across N roots accumulated N jdtls JVMs.
     */
    @Test
    void closingTheLastDocumentEvictsTheSessionAfterTheGrace() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");
        assertTrue(manager.hasSessionForTest("java", root));

        manager.closeDocument(f);

        awaitFx(() -> !manager.hasSessionForTest("java", root), "the idle session to be evicted");
        drainFx(); // the eviction drops the session, then disposes it, in one FX task: seen dropped, it may not be yet
        assertTrue(sessions.get(0).isDisposed(), "the evicted session must be disposed, not merely dropped");
    }

    /**
     * A Java debug session runs inside the jdtls process, so the session it was started on must outlive its
     * last open document — and become evictable again once the debug session releases it.
     */
    @Test
    void aRetainedSessionIsNotEvictedUntilItIsReleased() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");
        Runnable lease = manager.retain(f);

        manager.closeDocument(f);
        drainFx();
        assertFalse(
                manager.evictionPendingForTest("java", root), "no eviction is even scheduled for a retained session");
        assertTrue(manager.hasSessionForTest("java", root), "a session hosting a debug adapter is in use");
        assertFalse(sessions.get(0).isDisposed());

        lease.run();
        lease.run(); // idempotent
        awaitFx(() -> !manager.hasSessionForTest("java", root), "the released session to be evicted");
    }

    /** An eviction must NOT fire while the session still serves another open document. */
    @Test
    void aSessionStillServingAnotherDocumentIsNotEvicted() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = javaFile("A.java");
        Path b = javaFile("B.java");
        manager.openDocument(a, root, "java", "class A {}");
        manager.openDocument(b, root, "java", "class B {}");

        manager.closeDocument(a);
        drainFx();
        assertFalse(manager.evictionPendingForTest("java", root), "no eviction is scheduled while B.java is open");

        assertTrue(manager.hasSessionForTest("java", root), "B.java is still open — the session must survive");
        assertTrue(manager.isManaged(b));
    }

    /**
     * Reopening within the grace cancels the pending eviction — this is what stops tab churn inside one
     * project from cold-restarting the server.
     */
    @Test
    void reopeningWithinTheGraceCancelsTheEviction() throws Exception {
        // A grace that cannot run out during the test: a short one let a stalled test thread reopen only after the
        // eviction had already run, so the reopen started a second session. The pending eviction is the witness.
        manager.setIdleEvictionGraceForTest(Duration.ofHours(1));
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");
        manager.closeDocument(f);
        assertTrue(manager.evictionPendingForTest("java", root), "closing the last document schedules an eviction");

        manager.openDocument(f, root, "java", "class A {}"); // reopened before the grace elapses

        drainFx();
        assertFalse(manager.evictionPendingForTest("java", root), "the pending eviction should have been cancelled");
        assertTrue(manager.hasSessionForTest("java", root), "the pending eviction should have been cancelled");
        assertTrue(manager.isManaged(f));
        assertEquals(1, sessions.size(), "no new session should have been created");
    }

    // --- #666: a crash is not a teardown -------------------------------------------------------------

    /**
     * A server that dies on its own is dropped AND reported, so the coordinator can clear stale diagnostics
     * and restart it. Before #666 it stayed cached looking alive: {@code isManaged} kept returning true, so
     * the re-open guard never fired and LSP was silently dead for the rest of the session.
     */
    @Test
    void aServerThatDiesOnItsOwnIsDroppedAndReported() throws Exception {
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");

        sessions.get(0).simulateServerDeathForTest();
        awaitFx(() -> !crashedServers.isEmpty(), "the crash callback");

        assertEquals("java", crashedServers.get(0));
        assertEquals(root, crashedRoots.get(0));
        assertFalse(manager.isManaged(f), "a dead session must not keep claiming the document");
        assertFalse(manager.hasSessionForTest("java", root), "the dead session must be uncached");
    }

    /**
     * A deliberate teardown must NOT be reported as a crash — otherwise disabling a server, or closing a
     * window, would re-fork it in a loop.
     */
    @Test
    void aDeliberateShutdownIsNotReportedAsACrash() throws Exception {
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");

        manager.shutdownServer("java"); // synchronous: a crash notice would already be queued on the FX thread
        drainFx();

        assertTrue(crashedServers.isEmpty(), "shutdownServer must not look like a crash (#666)");
    }

    @Test
    void shutdownAllIsNotReportedAsACrashEither() throws Exception {
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");

        manager.shutdownAll(); // synchronous: a crash notice would already be queued on the FX thread
        drainFx();

        assertTrue(crashedServers.isEmpty(), "shutdownAll must not look like a crash (#666)");
    }

    /** After a crash the next open starts a fresh session rather than handing back the dead one. */
    @Test
    void reopeningAfterACrashStartsAFreshSession() throws Exception {
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");
        sessions.get(0).simulateServerDeathForTest();
        awaitFx(() -> !crashedServers.isEmpty(), "the crash callback");

        manager.openDocument(f, root, "java", "class A {}");

        assertTrue(manager.isManaged(f));
        assertEquals(2, sessions.size(), "a fresh session must be created after a crash");
    }

    /** Death is reported once, however many times it is signalled. */
    @Test
    void aRepeatedDeathSignalReportsOnlyOnce() throws Exception {
        Path f = javaFile("A.java");
        manager.openDocument(f, root, "java", "class A {}");
        LanguageServerSession s = sessions.get(0);

        s.simulateServerDeathForTest();
        s.simulateServerDeathForTest();
        s.simulateServerDeathForTest();
        awaitFx(() -> !crashedServers.isEmpty(), "the crash callback");
        drainFx(); // each signal returned before the wait, so a second notice would already be queued

        assertEquals(1, crashedServers.size(), "the dead-reported latch must make this idempotent");
    }

    // --- One owner for session state (LSP/DAP review 2026-12-06, L7 and L14) ------------------------------

    /**
     * A server that dies while a document is being opened on it must not keep the document. Its death dropped the
     * session on the process-exit thread before the document was bound to it, and the open bound it anyway: only a
     * disposed session was refused, and the drop disposes it only after it has cleared the maps. The buffer stayed on
     * the dead server, looking served, and the crash notice's reopen saw it managed already (L7). The interleaving is
     * pinned: the death runs on its own thread and is held after the drop until the open has tried to bind.
     */
    @Test
    void aServerThatDiesWhileADocumentOpensOnItDoesNotKeepTheDocument() throws Exception {
        CountDownLatch dropped = new CountDownLatch(1);
        CountDownLatch bound = new CountDownLatch(1);
        manager.setDropProbeForTest(() -> {
            dropped.countDown();
            try {
                bound.await(10, TimeUnit.SECONDS); // not disposed yet: the open binds meanwhile
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread[] death = new Thread[1];
        manager.setSessionStarterForTest(session -> {
            sessions.add(session);
            session.attachForTest(new FakeLanguageServer(), new ServerCapabilities());
            // the process exits between sessionForRoot and the binding
            death[0] = Thread.ofPlatform().name("test-server-exit").start(session::simulateServerDeathForTest);
            try {
                assertTrue(dropped.await(10, TimeUnit.SECONDS), "the dead session was dropped");
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        });
        Path f = javaFile("A.java");

        manager.openDocument(f, root, "java", "class A {}");
        bound.countDown();
        death[0].join(10_000);

        assertFalse(manager.isManaged(f), "a document must not be left on a dead server");
        assertNull(manager.sessionForTest(f));
        assertFalse(manager.hasSessionForTest("java", root), "the dead session is gone");
        awaitFx(() -> !crashedServers.isEmpty(), "the crash notice that reopens the document");
        assertTrue(manager.sessionTableEmptyForTest(), "nothing of the dead session is left");
    }

    /**
     * Stopping every server leaves nothing of them behind: loans, debug leases and pending idle evictions went on
     * holding the disposed sessions, and a loan handed one back to the next request (L14).
     */
    @Test
    void stoppingEveryServerLeavesNoLoanLeaseOrEvictionBehind() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofHours(1));
        manager.setMultiRootFolders(false);
        Path one = Files.createDirectories(root.resolve("one"));
        Path two = Files.createDirectories(root.resolve("two"));
        Path a = Files.writeString(one.resolve("A.java"), "class A {}\n");
        Path lent = Files.writeString(one.resolve("L.java"), "class L {}\n");
        Path b = Files.writeString(two.resolve("B.java"), "class B {}\n");
        manager.openDocument(a, one, "java", "class A {}");
        manager.openDocument(b, two, "java", "class B {}");
        Runnable loan = manager.lendDocument(lent, "class L {}");
        assertNotNull(loan, "the server for one/ runs");
        Runnable lease = manager.retain(a);
        manager.closeDocument(b);
        assertTrue(manager.evictionPendingForTest("java", two), "closing two/'s last document arms its eviction");

        manager.restartAll();

        assertNull(manager.sessionForTest(lent), "a loan must not hand back a disposed session");
        assertFalse(manager.evictionPendingForTest("java", two), "no eviction is left armed for a stopped server");
        assertTrue(manager.sessionTableEmptyForTest(), "nothing of the stopped sessions is left");
        lease.run(); // ending the old lease and loan afterwards is harmless
        loan.run();
        assertTrue(manager.sessionTableEmptyForTest());
    }

    /** An idle eviction takes the document loans on the evicted session with it: none hands back the dead server. */
    @Test
    void anEvictedSessionIsNotHandedBackByALoan() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = javaFile("A.java");
        Path lent = javaFile("L.java");
        manager.openDocument(a, root, "java", "class A {}");
        Runnable loan = manager.lendDocument(lent, "class L {}");
        assertNotNull(loan);

        manager.closeDocument(a); // a loan is not an open document: the session is evicted after the grace

        awaitFx(() -> !manager.hasSessionForTest("java", root), "the idle session to be evicted");
        drainFx(); // dropped and disposed in one FX task: let it finish
        assertTrue(sessions.get(0).isDisposed());
        assertNull(manager.sessionForTest(lent), "a loan must not hand back a disposed session");
        loan.run();
        assertTrue(manager.sessionTableEmptyForTest());
    }

    // --- #668: the per-root jdtls workspace claim ----------------------------------------------------

    /**
     * jdtls gets a dedicated {@code -data} workspace per root. Two managers (i.e. two windows) opening the
     * SAME root must not be handed the same directory — one Eclipse workspace admits a single process, and
     * the second would wedge at {@code initialize} until its 60 s timeout.
     */
    @Test
    void twoManagersOnOneRootClaimDifferentJdtlsWorkspaces() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path project = root.resolve("proj");
        Files.createDirectories(project);
        Path f = project.resolve("A.java");
        Files.writeString(f, "class A {}");

        List<List<String>> commandsSeen = new CopyOnWriteArrayList<>();
        LspManager second = new LspManager((a, b) -> {}, (a, b) -> {});
        try {
            manager.setJdtlsWorkspaceBase(base);
            second.setJdtlsWorkspaceBase(base);
            second.setSessionStarterForTest(
                    session -> session.attachForTest(new FakeLanguageServer(), new ServerCapabilities()));
            second.configure(true, Map.of("java", "jdtls"));

            manager.openDocument(f, project, "java", "class A {}");
            second.openDocument(f, project, "java", "class A {}");

            // Both claimed a workspace dir under the base; they must be distinct directories.
            try (var entries = Files.list(base)) {
                List<String> dirs =
                        entries.map(p -> p.getFileName().toString()).sorted().toList();
                assertEquals(2, dirs.size(), "each live session needs its own -data dir, got " + dirs);
                assertTrue(
                        dirs.get(1).startsWith(dirs.get(0)),
                        "the second claim should be the canonical name plus a suffix, got " + dirs);
            }
        } finally {
            second.shutdownAll();
        }
    }

    /** Dropping a session releases its claim, so the canonical (index-reusing) dir is available again. */
    @Test
    void disposingASessionReleasesItsWorkspaceClaim() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path project = root.resolve("proj");
        Files.createDirectories(project);
        Path f = project.resolve("A.java");
        Files.writeString(f, "class A {}");

        manager.setJdtlsWorkspaceBase(base);
        manager.openDocument(f, project, "java", "class A {}");
        String first;
        try (var entries = Files.list(base)) {
            first = entries.findFirst().orElseThrow().getFileName().toString();
        }

        manager.shutdownServer("java");
        manager.openDocument(f, project, "java", "class A {}");

        // The freed canonical name must be reused rather than a new suffixed dir accumulating.
        try (var entries = Files.list(base)) {
            List<String> dirs = entries.map(p -> p.getFileName().toString()).toList();
            assertEquals(1, dirs.size(), "the released claim should be recycled, got " + dirs);
            assertEquals(first, dirs.get(0), "the canonical dir preserves jdtls's persisted index");
        }
    }

    /** A jdtls session that cannot finish initialize may have a corrupt Eclipse resource tree. Its data
     *  directory is only a rebuildable index, so an unlocked failed cache is removed before auto-restart. */
    @Test
    void failedJdtlsInitializationRemovesItsUnlockedWorkspace() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path project = root.resolve("proj");
        Files.createDirectories(project);
        Path f = project.resolve("A.java");
        Files.writeString(f, "class A {}");

        manager.setJdtlsWorkspaceBase(base);
        manager.setSessionStarterForTest(sessions::add); // leave initialize incomplete
        manager.openDocument(f, project, "java", "class A {}");

        Path workspace;
        try (var entries = Files.list(base)) {
            workspace = entries.findFirst().orElseThrow();
        }
        Path corruptIndex = workspace.resolve(".metadata/corrupt-index");
        Files.createDirectories(corruptIndex.getParent());
        Files.writeString(corruptIndex, "broken");

        sessions.get(0).simulateServerDeathForTest();
        awaitFx(() -> !crashedServers.isEmpty(), "the failed initialize crash callback");

        assertFalse(Files.exists(workspace), "the unlocked failed jdtls cache should be discarded");
    }

    /** If another process still owns Eclipse's lock, recovery must preserve its directory and route the
     *  retry to a fresh suffix instead of timing out against the same cache forever. */
    @Test
    void failedLockedJdtlsWorkspaceIsMarkedAndBypassed() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path project = root.resolve("proj");
        Files.createDirectories(project);
        Path f = project.resolve("A.java");
        Files.writeString(f, "class A {}");

        manager.setJdtlsWorkspaceBase(base);
        manager.setSessionStarterForTest(sessions::add);
        manager.openDocument(f, project, "java", "class A {}");

        Path workspace;
        try (var entries = Files.list(base)) {
            workspace = entries.findFirst().orElseThrow();
        }
        Path lockFile = workspace.resolve(".metadata/.lock");
        Files.createDirectories(lockFile.getParent());
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var ignored = channel.lock()) {
            sessions.get(0).simulateServerDeathForTest();
            awaitFx(() -> !crashedServers.isEmpty(), "the failed initialize crash callback");
            assertTrue(Files.exists(workspace), "a cache owned by another process must not be deleted");

            manager.openDocument(f, project, "java", "class A {}");
            assertEquals(2, sessions.size(), "the retry should create a fresh session");
            try (var entries = Files.list(base)) {
                List<String> dirs = entries.filter(Files::isDirectory)
                        .map(p -> p.getFileName().toString())
                        .sorted()
                        .toList();
                assertEquals(2, dirs.size());
                assertTrue(dirs.get(1).endsWith("-2"), "the failed canonical cache should be bypassed: " + dirs);
            }
        }
    }

    /**
     * A failure marker is not permanent: once nothing holds the Eclipse lock any more, the next claim removes
     * the rebuildable cache and its marker and reuses the canonical name. Nothing used to delete a marker, so
     * one timed-out handshake orphaned the index and burned a fresh suffix on every later start.
     */
    @Test
    void aMarkedWorkspaceIsReclaimedOnceItsLockIsFree() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path workspace = base.resolve("abc123");
        Path lockFile = workspace.resolve(".metadata/.lock");
        Files.createDirectories(lockFile.getParent());
        Path marker = base.resolve(".abc123.initialize-failed");
        Files.writeString(marker, "initialize failed");

        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var ignored = channel.lock()) {
            String whileLocked = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "abc123");
            JdtlsWorkspaces.releaseJdtlsWorkspaceName(whileLocked);
            assertEquals("abc123-2", whileLocked, "a cache someone still holds is bypassed");
            assertTrue(Files.exists(marker));
        }

        String afterRelease = JdtlsWorkspaces.claimUsableJdtlsWorkspaceName(base, "abc123");
        JdtlsWorkspaces.releaseJdtlsWorkspaceName(afterRelease);
        assertEquals("abc123", afterRelease, "the canonical name is reused once the lock is free");
        assertFalse(Files.exists(marker), "the marker heals itself");
        assertFalse(Files.exists(workspace), "the failed cache is rebuilt from scratch");
    }

    /**
     * The repair must wait for the failed server to exit. Killing is non-blocking, so probing the Eclipse
     * lock straight after it found the session's own dying JVM and marked a cache that was free a moment later.
     */
    @Test
    void aFailedWorkspaceIsRepairedOnlyAfterItsServerHasExited() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        Path workspace = base.resolve("def456");
        Path lockFile = workspace.resolve(".metadata/.lock");
        Files.createDirectories(lockFile.getParent());
        Path marker = base.resolve(".def456.initialize-failed");
        manager.setJdtlsWorkspaceBase(base);
        var exited = new CompletableFuture<Void>();

        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var ignored = channel.lock()) { // the dying server still holds its lock
            manager.repairAfterExit("java@x", exited, "def456");
            assertFalse(manager.pendingExitsForTest().isDone(), "the repair waits for the server's exit");
            assertFalse(Files.exists(marker), "nothing is decided while the server is still exiting");
        }
        exited.complete(null);
        manager.pendingExitsForTest().get(10, TimeUnit.SECONDS);

        assertFalse(Files.exists(workspace), "with the server gone its cache is free and is discarded");
        assertFalse(Files.exists(marker), "and it is not marked as failed");
    }

    /** Only jdtls gets a {@code -data} dir; another server must not have one invented for it. */
    @Test
    void aNonJavaServerGetsNoJdtlsWorkspace() throws Exception {
        Path base = root.resolve("jdtls-workspaces");
        manager.configure(true, Map.of("python", "pyright-langserver --stdio"));
        manager.setJdtlsWorkspaceBase(base);

        Path py = root.resolve("a.py");
        Files.writeString(py, "x = 1\n");
        manager.openDocument(py, root, "python", "x = 1\n");

        assertTrue(manager.isManaged(py), "the python session should still start");
        assertFalse(Files.exists(base), "no jdtls workspace should be created for a non-java server");
    }
}
