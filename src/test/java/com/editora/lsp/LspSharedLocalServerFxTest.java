package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 step 2 (decision 1, 2026-12-08): every local server is shared between the managers on one root, not only
 * jdtls. Here gopls, between a window's manager and a folder's headless one (an ADE agent session's): one process,
 * both hear its diagnostics, either can leave it to the other, a document the headless manager lends and the window
 * opens counts two holders, and the server is evicted only after the last holder of either kind lets go.
 */
@Tag("fx")
class LspSharedLocalServerFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private final List<LanguageServerSession> sessions = new CopyOnWriteArrayList<>();
    private final List<FakeLanguageServer> servers = new CopyOnWriteArrayList<>();
    private final List<String> windowDiagnostics = new CopyOnWriteArrayList<>();
    private final List<String> headlessDiagnostics = new CopyOnWriteArrayList<>();
    private LspManager window;
    private LspManager headless;

    private LspManager manager(List<String> diagnostics) {
        LspManager m =
                new LspManager((file, list) -> diagnostics.add(file.getFileName() + ":" + list.size()), (t, msg) -> {});
        m.setSessionStarterForTest(session -> {
            FakeLanguageServer server = new FakeLanguageServer();
            sessions.add(session);
            servers.add(server);
            session.attachForTest(server, new ServerCapabilities());
        });
        m.configure(true, Map.of("go", "gopls"));
        return m;
    }

    @BeforeEach
    void setUp() {
        window = manager(windowDiagnostics);
        headless = manager(headlessDiagnostics);
        window.shareServersForTest(headless); // one process
    }

    @AfterEach
    void tearDown() {
        window.close();
        headless.close();
    }

    private Path goFile(String name) throws Exception {
        return Files.writeString(root.resolve(name), "package main\n");
    }

    @Test
    void aWindowAndAHeadlessManagerOnOneRootRunOneGopls() throws Exception {
        Path one = goFile("a.go");
        Path two = goFile("b.go");
        headless.openDocument(one, root, "go", "package main");
        assertTrue(window.isRunning("go", root), "the window sees the agent's server: no 'starting' for it");
        assertTrue(window.hasSession("go", root));
        window.openDocument(two, root, "go", "package main");

        assertEquals(1, sessions.size(), "one gopls for the folder, not one per holder");
        assertEquals(2, servers.get(0).opened.size());
        assertTrue(window.isManaged(two));
        assertTrue(headless.isManaged(one));
    }

    @Test
    void bothHoldersHearTheSharedServersDiagnostics() throws Exception {
        Path one = goFile("a.go");
        headless.openDocument(one, root, "go", "package main");
        window.openDocument(one, root, "go", "package main");
        Diagnostic d = new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "boom");
        sessions.get(0).publishDiagnostics(new PublishDiagnosticsParams(LspTestHooks.uri(one), List.of(d)));
        awaitFx(
                () -> windowDiagnostics.contains("a.go:1") && headlessDiagnostics.contains("a.go:1"),
                "the diagnostics in both managers: window " + windowDiagnostics + ", headless " + headlessDiagnostics);
    }

    @Test
    void closingOneManagerLeavesTheServerToTheOther() throws Exception {
        Path one = goFile("a.go");
        Path two = goFile("b.go");
        headless.openDocument(one, root, "go", "package main");
        window.openDocument(two, root, "go", "package main");

        window.close(); // the IDE window closes while the agent session holds the folder

        assertFalse(sessions.get(0).isDisposed(), "the agent session's server keeps running");
        assertTrue(headless.isManaged(one));
        assertTrue(
                servers.get(0).closed.stream()
                        .anyMatch(c -> c.getTextDocument().getUri().equals(LspTestHooks.uri(two))),
                "the window's document is closed on it");
    }

    @Test
    void aDocumentLentHeadlesslyAndOpenedInAWindowIsClosedOnlyAfterBoth() throws Exception {
        Path one = goFile("a.go");
        Path lent = goFile("lent.go");
        headless.openDocument(one, root, "go", "package main"); // the server runs for the folder
        Runnable loan = headless.lendDocument(lent, "package main");
        assertNotNull(loan, "lent on the running server");
        window.openDocument(lent, root, "go", "package main"); // a window opens the same file in a tab
        FakeLanguageServer server = servers.get(0);
        String uri = LspTestHooks.uri(lent);
        assertTrue(window.openedMoreThanOnce(lent), "two holders: the buffer resends its text (H1)");

        loan.run();
        assertTrue(
                server.closed.stream()
                        .noneMatch(c -> c.getTextDocument().getUri().equals(uri)),
                "the tab has it");
        window.closeDocument(lent);
        assertTrue(
                server.closed.stream()
                        .anyMatch(c -> c.getTextDocument().getUri().equals(uri)),
                "closed once the last holder let go");
    }

    @Test
    void theServerIsEvictedOnlyAfterTheLastHolderOfEitherKind() throws Exception {
        window.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        headless.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path one = goFile("a.go");
        Path two = goFile("b.go");
        headless.openDocument(one, root, "go", "package main");
        window.openDocument(two, root, "go", "package main");

        headless.closeDocument(one); // the agent's turn ends: its handles are released
        drainFx();
        // Must not happen: well past the 50 ms grace, the server the window still uses stays up.
        assertFalse(
                Await.holdsWithin(() -> sessions.get(0).isDisposed(), Duration.ofMillis(400)),
                "the window still has a document open on it");
        assertTrue(window.isManaged(two));

        window.closeDocument(two);
        awaitFx(() -> sessions.get(0).isDisposed(), "evicted once nobody holds a document");
    }

    private static void drainFx() throws Exception {
        var latch = new CountDownLatch(1);
        Platform.runLater(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX queue did not drain");
    }

    private static void awaitFx(BooleanSupplier condition, String what) throws Exception {
        drainFx();
        Await.until(condition, what, Duration.ofSeconds(10));
    }
}
