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
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.ConfigurationParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DidChangeWorkspaceFoldersParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.WorkspaceFoldersOptions;
import org.eclipse.lsp4j.WorkspaceServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Multi-root {@code workspaceFolders} through the real {@link LspManager} wiring: a second root of the same server
 * joins the running session as a workspace folder ({@code didChangeWorkspaceFolders}) when the server takes folder
 * changes, and keeps a server of its own otherwise; a root leaves the workspace when its last document's grace is
 * over; a crash reopens every root; per-folder answers ({@code workspace/configuration}, watched files). Driven
 * through {@code setSessionStarterForTest} with {@link FakeLanguageServer}s, no process.
 */
@Tag("fx")
class LspMultiRootFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path tmp;

    private Path rootA;
    private Path rootB;
    private LspManager manager;
    private final List<LanguageServerSession> sessions = new CopyOnWriteArrayList<>();
    private final List<FakeLanguageServer> servers = new CopyOnWriteArrayList<>();
    private final List<Path> crashedRoots = new CopyOnWriteArrayList<>();
    private final List<List<LspDiagnostic>> shown = new CopyOnWriteArrayList<>();
    private volatile ServerCapabilities caps = multiRootCaps();

    static ServerCapabilities multiRootCaps() {
        var folders = new WorkspaceFoldersOptions();
        folders.setSupported(true);
        folders.setChangeNotifications(true);
        var ws = new WorkspaceServerCapabilities();
        ws.setWorkspaceFolders(folders);
        var caps = new ServerCapabilities();
        caps.setWorkspace(ws);
        return caps;
    }

    @BeforeEach
    void setUp() throws Exception {
        LanguageServerSession.forgetMultiRootForTest();
        rootA = Files.createDirectories(tmp.resolve("alpha"));
        rootB = Files.createDirectories(tmp.resolve("beta"));
        manager = new LspManager((f, d) -> shown.add(d), (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            var fake = new FakeLanguageServer();
            sessions.add(session);
            servers.add(fake);
            session.attachForTest(fake, caps);
        });
        manager.setOnSessionCrashed((id, r) -> crashedRoots.add(r));
        manager.setMultiRootFolders(true);
        manager.configure(true, Map.of("go", "gopls", "python", "pyright-langserver", "rust", "rust-analyzer"));
    }

    @AfterEach
    void tearDown() {
        manager.shutdownAll();
        LanguageServerSession.forgetMultiRootForTest();
    }

    private static Path file(Path dir, String name) throws Exception {
        return Files.writeString(dir.resolve(name), "package x\n");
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

    private static List<String> uris(List<WorkspaceFolder> folders) {
        return folders.stream().map(WorkspaceFolder::getUri).toList();
    }

    private static String dirUri(Path dir) {
        return DocumentUris.ofDirectory(dir);
    }

    @Test
    void aSecondRootJoinsTheRunningServerAsAWorkspaceFolder() throws Exception {
        Path a = file(rootA, "a.go");
        Path b = file(rootB, "b.go");
        manager.openDocument(a, rootA, "go", "package a");
        manager.openDocument(b, rootB, "go", "package b");

        assertEquals(1, sessions.size(), "one server process for both roots");
        FakeLanguageServer fake = servers.get(0);
        assertEquals(1, fake.workspaceFolderChanges.size());
        DidChangeWorkspaceFoldersParams change = fake.workspaceFolderChanges.get(0);
        assertEquals(List.of(dirUri(rootB)), uris(change.getEvent().getAdded()));
        assertTrue(change.getEvent().getRemoved().isEmpty());
        assertEquals(2, fake.opened.size(), "both documents opened on it");

        LanguageServerSession s = sessions.get(0);
        assertEquals(
                List.of(dirUri(rootA), dirUri(rootB)), uris(s.workspaceFolders().get()));
        assertEquals(rootA, manager.sessionRoot(a));
        assertEquals(rootB.toAbsolutePath().normalize(), manager.sessionRoot(b));
        assertTrue(manager.hasLiveSession("go", rootB));
        assertTrue(manager.isRunning("go", rootB));
        assertSame(s, manager.runningSessionFor(b));
    }

    @Test
    void aServerThatDoesNotTakeFolderChangesKeepsOneProcessPerRoot() throws Exception {
        caps = new ServerCapabilities();
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");

        assertEquals(2, sessions.size());
        assertTrue(servers.get(0).workspaceFolderChanges.isEmpty());
    }

    @Test
    void aDynamicRegistrationOfFolderChangesCountsAsSupport() throws Exception {
        caps = new ServerCapabilities();
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        sessions.get(0)
                .registerCapability(new RegistrationParams(
                        List.of(new Registration("f1", MultiRootFolders.DID_CHANGE_FOLDERS, null))))
                .get();
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");

        assertEquals(1, sessions.size());
        assertEquals(1, servers.get(0).workspaceFolderChanges.size());
    }

    @Test
    void theKillSwitchKeepsOneProcessPerRoot() throws Exception {
        manager.setMultiRootFolders(false);
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");

        assertEquals(2, sessions.size());
    }

    @Test
    void aServerKeptOnePerRootNeverJoins() throws Exception {
        manager.configure(true, Map.of("html", "vscode-html-language-server"));
        manager.openDocument(file(rootA, "a.html"), rootA, "html", "<p>");
        manager.openDocument(file(rootB, "b.html"), rootB, "html", "<p>");

        assertEquals(2, sessions.size(), "the HTML server's settings are its root's");
    }

    @Test
    void aGatedServerJoinsOnlyFromATrustedRoot() throws Exception {
        manager.setFolderTrust(folder -> folder.startsWith(rootA));
        manager.openDocument(file(rootA, "a.rs"), rootA, "rust", "fn main() {}");
        manager.openDocument(file(rootB, "b.rs"), rootB, "rust", "fn main() {}");
        assertEquals(2, sessions.size(), "an untrusted root keeps its own trust check");

        Path rootC = Files.createDirectories(tmp.resolve("gamma"));
        manager.setFolderTrust(folder -> !folder.startsWith(rootB));
        manager.openDocument(file(rootC, "c.rs"), rootC, "rust", "fn main() {}");
        assertEquals(2, sessions.size(), "a trusted root joins the trusted server");
        assertTrue(sessions.get(0).hasFolder(rootC));

        manager.setFolderTrust(folder -> folder.startsWith(rootA)); // gamma's trust revoked
        assertTrue(manager.restartForTrust(), "a joined root's revoked trust stops the server it joined");
        assertTrue(sessions.get(0).isDisposed());
    }

    @Test
    void aRootLeavesTheWorkspaceWhenItsLastDocumentClosesAndComesBack() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = file(rootA, "a.go");
        Path b = file(rootB, "b.go");
        manager.openDocument(a, rootA, "go", "package a");
        manager.openDocument(b, rootB, "go", "package b");
        LanguageServerSession s = sessions.get(0);
        FakeLanguageServer fake = servers.get(0);

        manager.closeDocument(b);
        awaitFx(() -> fake.workspaceFolderChanges.size() == 2, "beta to leave the workspace");
        assertEquals(
                List.of(dirUri(rootB)),
                uris(fake.workspaceFolderChanges.get(1).getEvent().getRemoved()));
        assertFalse(s.isDisposed(), "alpha's document keeps the server");
        assertFalse(manager.hasLiveSession("go", rootB));
        assertEquals(List.of(rootA), s.folderRoots());

        manager.openDocument(b, rootB, "go", "package b");
        assertEquals(1, sessions.size(), "beta joins again, no new process");
        assertEquals(3, fake.workspaceFolderChanges.size());
        assertEquals(
                List.of(dirUri(rootB)),
                uris(fake.workspaceFolderChanges.get(2).getEvent().getAdded()));
    }

    @Test
    void theFirstRootLeavesWhileAnotherStaysAndReturnsOnItsNextOpen() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = file(rootA, "a.go");
        Path b = file(rootB, "b.go");
        manager.openDocument(a, rootA, "go", "package a");
        manager.openDocument(b, rootB, "go", "package b");
        LanguageServerSession s = sessions.get(0);
        FakeLanguageServer fake = servers.get(0);

        manager.closeDocument(a);
        awaitFx(() -> fake.workspaceFolderChanges.size() == 2, "alpha to leave the workspace");
        assertEquals(
                List.of(dirUri(rootA)),
                uris(fake.workspaceFolderChanges.get(1).getEvent().getRemoved()));
        assertFalse(s.isDisposed());

        manager.openDocument(a, rootA, "go", "package a");
        assertEquals(1, sessions.size());
        assertTrue(s.hasFolder(rootA), "alpha is a workspace folder again");
        assertEquals(
                List.of(dirUri(rootA)),
                uris(fake.workspaceFolderChanges.get(2).getEvent().getAdded()));
    }

    @Test
    void closingEveryRootsDocumentsEvictsTheServer() throws Exception {
        manager.setIdleEvictionGraceForTest(Duration.ofMillis(50));
        Path a = file(rootA, "a.go");
        Path b = file(rootB, "b.go");
        manager.openDocument(a, rootA, "go", "package a");
        manager.openDocument(b, rootB, "go", "package b");

        manager.closeDocument(a);
        manager.closeDocument(b);
        awaitFx(() -> sessions.get(0).isDisposed(), "the idle server to be evicted");
        assertFalse(manager.hasLiveSession("go", rootA));
        assertFalse(manager.hasLiveSession("go", rootB));
    }

    @Test
    void aCrashReopensEveryRootTheServerServed() throws Exception {
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");

        sessions.get(0).simulateServerDeathForTest();
        awaitFx(() -> crashedRoots.size() == 2, "a crash notice per root");
        assertEquals(List.of(rootA, rootB), crashedRoots);
        assertFalse(manager.hasLiveSession("go", rootB), "the joined root's alias goes with the server");
    }

    @Test
    void pyrightIsAnsweredEachFoldersOwnInterpreter() throws Exception {
        manager.setPythonInterpreterResolver(root ->
                root.toAbsolutePath().normalize().equals(rootB) ? "/envs/beta/bin/python" : "/envs/alpha/bin/python");
        Path a = file(rootA, "a.py");
        Path b = file(rootB, "b.py");
        manager.openDocument(a, rootA, "python", "x = 1");
        manager.openDocument(b, rootB, "python", "y = 2");
        LanguageServerSession s = sessions.get(0);
        assertEquals(1, sessions.size());
        awaitFx(() -> "/envs/beta/bin/python".equals(manager.pythonPathFor(b)), "beta's interpreter");
        assertEquals("/envs/alpha/bin/python", manager.pythonPathFor(a));

        var params = new ConfigurationParams(List.of(item(rootA), item(rootB)));
        List<Object> answers = s.configuration(params).get();
        assertEquals("/envs/alpha/bin/python", pythonPathIn(answers.get(0)));
        assertEquals("/envs/beta/bin/python", pythonPathIn(answers.get(1)));
    }

    /**
     * A Python root inside another (a {@code backend/} with its own virtual environment) shared the outer root's
     * Pyright, whose program for the outer folder takes in the inner one's files too: it published for them last, with
     * the outer interpreter, and a package only the inner environment has was an unresolved import.
     */
    @Test
    void aPythonRootNestedInAnotherKeepsAServerOfItsOwn() throws Exception {
        Path backend = Files.createDirectories(rootA.resolve("backend"));
        Path a = file(rootA, "a.py");
        Path b = file(backend, "b.py");
        manager.openDocument(a, rootA, "python", "x = 1");
        assertFalse(manager.isRunning("python", backend), "it has a server of its own to start");
        manager.openDocument(b, backend, "python", "y = 2");

        assertEquals(2, sessions.size(), "a server each");
        assertTrue(servers.get(0).workspaceFolderChanges.isEmpty(), "the outer server is not given the inner root");
        assertEquals(
                List.of(dirUri(rootA)), uris(sessions.get(0).workspaceFolders().get()));
        assertEquals(
                List.of(dirUri(backend)),
                uris(sessions.get(1).workspaceFolders().get()));
        assertSame(sessions.get(1), manager.runningSessionFor(b));

        manager.openDocument(file(rootB, "c.py"), rootB, "python", "z = 3");
        assertEquals(2, sessions.size(), "a root beside them still joins a running server");
    }

    @Test
    void aPythonRootAroundOneAlreadyOpenKeepsAServerOfItsOwn() throws Exception {
        Path backend = Files.createDirectories(rootA.resolve("backend"));
        manager.openDocument(file(backend, "b.py"), backend, "python", "y = 2");
        manager.openDocument(file(rootA, "a.py"), rootA, "python", "x = 1");

        assertEquals(2, sessions.size());
        assertTrue(servers.get(0).workspaceFolderChanges.isEmpty());
    }

    @Test
    void theOuterPyrightsWordOnAFileTheInnerOneServesIsNotShown() throws Exception {
        Path backend = Files.createDirectories(rootA.resolve("backend"));
        Path b = file(backend, "b.py");
        manager.openDocument(file(rootA, "a.py"), rootA, "python", "x = 1");
        manager.openDocument(b, backend, "python", "import betapkg");

        // As with Problems on the whole project, where the outer server checks the inner root's files as well.
        sessions.get(0).publishDiagnostics(published(b, "Import \"betapkg\" could not be resolved"));
        sessions.get(1).publishDiagnostics(published(b, "\"undefined_beta\" is not defined"));
        awaitFx(() -> !shown.isEmpty(), "the inner server's diagnostics");
        sessions.get(0).publishDiagnostics(published(b, "Import \"betapkg\" could not be resolved"));
        drainFx();

        assertEquals(1, shown.size(), "the inner server's only: " + shown);
        assertTrue(shown.get(0).get(0).message().contains("undefined_beta"));
    }

    private static PublishDiagnosticsParams published(Path file, String message) {
        var at = new Range(new Position(0, 0), new Position(0, 1));
        return new PublishDiagnosticsParams(DocumentUris.of(file), List.of(new Diagnostic(at, message)));
    }

    /** Only Pyright checks a folder's files with that folder's own settings: gopls and the rest share as before. */
    @Test
    void anotherServersNestedRootStillJoins() throws Exception {
        Path inner = Files.createDirectories(rootA.resolve("inner"));
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(inner, "b.go"), inner, "go", "package b");
        assertEquals(1, sessions.size());
    }

    private static ConfigurationItem item(Path folder) {
        var item = new ConfigurationItem();
        item.setScopeUri(DocumentUris.ofDirectory(folder));
        item.setSection("python");
        return item;
    }

    private static Object pythonPathIn(Object answer) {
        return answer instanceof Map<?, ?> m ? m.get("pythonPath") : null;
    }

    @Test
    void watchedFileChangesInAJoinedRootReachTheServer() throws Exception {
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");
        FakeLanguageServer fake = servers.get(0);

        Path changed = rootB.resolve("c.go");
        manager.notifyWatchedFiles(List.of(new LspManager.WatchedFile(changed, LspManager.WatchedKind.CREATED)));
        assertEquals(1, fake.watchedFiles.size());
        assertEquals(
                DocumentUris.of(changed),
                fake.watchedFiles.get(0).getChanges().get(0).getUri());
        assertTrue(LspManager.holds(sessions.get(0), changed));
        assertFalse(LspManager.holds(sessions.get(0), tmp.resolve("elsewhere.go")));
    }

    @Test
    void aRootJoinsAServerStillStartingThatTookFolderChangesBefore() throws Exception {
        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a"); // learns gopls takes folders
        manager.shutdownAll();
        sessions.clear();
        servers.clear();
        List<LanguageServerSession> starting = new CopyOnWriteArrayList<>();
        manager.setSessionStarterForTest(starting::add); // never attaches: still starting

        manager.openDocument(file(rootA, "a.go"), rootA, "go", "package a");
        manager.openDocument(file(rootB, "b.go"), rootB, "go", "package b");

        assertEquals(1, starting.size(), "beta waits on alpha's starting server");
        LanguageServerSession s = starting.get(0);
        var fake = new FakeLanguageServer();
        s.attachForTest(fake, multiRootCaps());
        assertTrue(s.hasFolder(rootB));
        assertEquals(2, s.workspaceFolders().get().size());
    }
}
