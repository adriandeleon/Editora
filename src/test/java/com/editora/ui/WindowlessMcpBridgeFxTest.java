package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.config.HistoryRevision;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.git.GitService;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.mcp.McpBridge;
import com.editora.project.HeadlessLsp;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectServices;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADE M2 §2: the bridge of a folder no window has, one check per row of the design's table, against a temp folder,
 * a real shared configuration (Local History, reviews) and a fake language server.
 */
@Tag("fx")
class WindowlessMcpBridgeFxTest {

    @TempDir
    Path tmp;

    private Path root;
    private SharedConfig shared;
    private ProjectServices services;
    private WindowlessMcpBridge bridge;
    /** The fakes the folder's manager started: the hooks' own list, which grows as sessions start. */
    private volatile List<FakeLanguageServer> servers = List.of();

    private final List<LspManager> built = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        tmp = tmp.toRealPath();
        root = Files.createDirectories(tmp.resolve("work"));
        shared = new SharedConfig(Files.createDirectories(tmp.resolve("config")), false);
        HeadlessLsp fake = new HeadlessLsp() {
            @Override
            public LspManager build(Path folder, ProjectDiagnostics diagnostics) {
                LspManager m = new LspManager(diagnostics::accept, (t, msg) -> {});
                servers = LspTestHooks.useFakeSessions(m, LspTestHooks.caps(), s -> {
                    Hover h = new Hover(new MarkupContent("plaintext", "package main"));
                    s.hoverFuture = java.util.concurrent.CompletableFuture.completedFuture(h);
                });
                m.configure(true, Map.of("go", "gopls"));
                built.add(m);
                return m;
            }

            @Override
            public void close(LspManager manager) {
                FxTestSupport.runOnFxUnchecked(manager::close);
            }
        };
        services = new ProjectServices(root, GitService::new, fake, new WindowlessWriters(shared, null));
        bridge = new WindowlessMcpBridge(services, shared, shared::getSettings);
    }

    @AfterEach
    void tearDown() {
        bridge.close();
        FxTestSupport.runOnFxUnchecked(() -> built.forEach(LspManager::close));
    }

    private Path file(String name, String text) throws Exception {
        Path f = root.resolve(name);
        Files.createDirectories(f.getParent());
        return Files.writeString(f, text);
    }

    @Test
    void itHasNoWindowAndNothingOpen() {
        assertFalse(bridge.hasWindow());
        assertEquals(List.of(), bridge.listOpenFiles());
        assertEquals(List.of(), bridge.listTabs());
        assertEquals(Map.of(), bridge.bufferStamps());
        assertNull(bridge.getSelection());
    }

    @Test
    void readBufferReadsTheDiskWithLfAndNamesNoActiveBuffer() throws Exception {
        Path f = file("a.txt", "one\r\ntwo\r\n");
        McpBridge.BufferContent c = bridge.readBuffer(f.toString());
        assertNotNull(c);
        assertEquals("one\ntwo\n", c.text());
        assertFalse(c.dirty());
        assertTrue(services.served().knows(com.editora.config.PathKeys.key(f), "one\ntwo\n"), "remembered as read");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> bridge.readBuffer(null));
        assertTrue(e.getMessage().contains("Name a file"), e.getMessage());
        Path outside = Files.writeString(tmp.resolve("outside.txt"), "x");
        assertThrows(IllegalStateException.class, () -> bridge.readBuffer(outside.toString()));
    }

    @Test
    void editsGoToTheDiskWithALocalHistoryCopyFirst() throws Exception {
        Path f = file("a.txt", "one\r\ntwo\r\n");
        assertNull(bridge.editBuffer(f.toString(), "two", "deux", false));
        assertEquals("one\r\ndeux\r\n", Files.readString(f), "the file's own line ends kept");
        Await.until(
                () -> !bridge.localHistory(f.toString()).isEmpty(), "a Local History revision", Duration.ofSeconds(10));
        List<McpBridge.HistoryEntry> history = bridge.localHistory(f.toString());
        assertEquals(HistoryRevision.REASON_AGENT, history.get(0).reason());
        assertEquals("one\ntwo\n", bridge.localHistoryText(f.toString(), 0).replace("\r\n", "\n"));

        assertEquals("old_text not found in the file.", bridge.editBuffer(f.toString(), "nope", "x", false));
        assertNull(bridge.saveBuffer(f.toString()), "already on disk");
    }

    @Test
    void aWholeReplaceOverTextChangedSinceTheReadIsRefused() throws Exception {
        Path f = file("b.txt", "one\n");
        bridge.readBuffer(f.toString());
        Files.writeString(f, "changed by someone\n");
        String refusal = bridge.replaceBuffer(f.toString(), "mine\n");
        assertNotNull(refusal);
        assertTrue(refusal.contains("changed after you last read it"), refusal);
        assertEquals("changed by someone\n", Files.readString(f));
    }

    @Test
    void whatOnlyAWindowHasIsRefusedOrEmpty() throws Exception {
        Path f = file("a.txt", "x\n");
        assertEquals(
                "refused",
                bridge.proposeEdit(f.toString(), null, "y", false, true, null, "A")
                        .outcome());
        assertEquals(
                "refused",
                bridge.reviewProposal(f.toString(), "y", null, "A", "t").outcome());
        assertEquals(List.of(), bridge.listCommands());
        assertFalse(bridge.executeCommand("file.save"));
        assertNotNull(bridge.commandRefusal("file.save"));
        assertNotNull(bridge.openFile(f.toString(), 1, 1));
        assertNotNull(bridge.setBreakpoint(f.toString(), 1));
        assertEquals("INACTIVE", bridge.debugState().state());
        assertNotNull(bridge.showOnMap("t", List.of()));
        assertThrows(IllegalStateException.class, () -> bridge.springBeans(null));
        assertThrows(IllegalStateException.class, () -> bridge.springMappings(null));
    }

    @Test
    void searchTodosAndGitAnswerForTheFolder() throws Exception {
        file("src/a.txt", "needle here\n// TODO: tidy\n");
        Files.writeString(tmp.resolve("elsewhere.txt"), "needle\n");
        List<McpBridge.SearchMatch> found = bridge.findInFiles("needle", false, false, false);
        assertEquals(1, found.size(), "only the folder");
        assertTrue(found.get(0).file().endsWith("a.txt"));
        assertTrue(bridge.todoScan().stream().anyMatch(t -> t.text().contains("tidy")));
        assertThrows(IllegalStateException.class, () -> bridge.findInFiles("x", false, false, false, tmp.toString()));

        assertEquals(
                0,
                new ProcessBuilder("git", "init", "-q", root.toString()).start().waitFor());
        McpBridge.GitState git = bridge.gitStatus();
        assertTrue(git.repo());
        assertTrue(git.files().stream().anyMatch(g -> g.path().startsWith("src")), "the folder's own repository");
    }

    @Test
    void languageToolsOpenTheFileOnTheFoldersServerOnlyWhenAsked() throws Exception {
        Path f = file("main.go", "package main\n");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> bridge.workspaceSymbols("main"));
        assertTrue(e.getMessage().contains("read a file first"), e.getMessage());
        assertNull(services.lspIfBuilt(), "decision 5: a symbol search starts nothing");
        // 0, not -1: an edit before the first server must still wait for its first report (-1 means "never").
        assertEquals(0, bridge.diagnosticsVersion(f.toString()));
        assertNull(services.lspIfBuilt(), "asking for the version starts nothing");

        assertNull(bridge.openForLanguageServer(f.toString()));
        Await.until(() -> servers.size() == 1, "a server started for the file", Duration.ofSeconds(10));
        Await.until(() -> servers.get(0).opened.size() == 1, "the file opened on it", Duration.ofSeconds(10));
        assertEquals("package main", bridge.hover(f.toString(), 1, 1));

        long before = bridge.diagnosticsVersion(f.toString());
        LspManager lsp = services.lsp();
        LspTestHooks.publishDiagnostics(
                lsp,
                f,
                new PublishDiagnosticsParams(
                        LspTestHooks.uri(f),
                        List.of(new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), "boom"))));
        Await.until(() -> bridge.diagnosticsVersion(f.toString()) > before, "diagnostics in", Duration.ofSeconds(10));
        assertEquals("boom", bridge.getDiagnostics(f.toString()).get(0).message());
        assertEquals(List.of(), bridge.workspaceSymbols("main"), "answered once a server runs");

        // An edit while the document is open is sent to the server.
        assertNull(bridge.editBuffer(f.toString(), "main", "app", false));
        Await.until(() -> !servers.get(0).changed.isEmpty(), "the server heard the edit", Duration.ofSeconds(10));

        bridge.releaseLanguageServerFiles();
        Await.until(() -> servers.get(0).closed.size() == 1, "closed at the end of the turn", Duration.ofSeconds(10));
    }

    @Test
    void aRenameIsWrittenThroughTheWindowlessWriterOneHistoryCopyPerFile() throws Exception {
        Path f = file("main.go", "package main\n");
        assertNull(bridge.openForLanguageServer(f.toString()));
        Await.until(() -> servers.size() == 1, "a server", Duration.ofSeconds(10));
        servers.get(0).renameResponse = new org.eclipse.lsp4j.WorkspaceEdit(Map.of(
                LspTestHooks.uri(f),
                List.of(new org.eclipse.lsp4j.TextEdit(new Range(new Position(0, 8), new Position(0, 12)), "app"))));
        String done = bridge.renameSymbol(f.toString(), 1, 9, "app");
        assertTrue(done.startsWith("Renamed to app: 1 edits in 1 files."), done);
        assertEquals("package app\n", Files.readString(f));
        Await.until(() -> bridge.localHistory(f.toString()).size() == 1, "its copy", Duration.ofSeconds(10));
    }

    @Test
    void reviewsAreServedFromTheStoreWithNoWindow() throws Exception {
        assertEquals(
                0,
                new ProcessBuilder("git", "init", "-q", root.toString()).start().waitFor());
        Path f = file("a.txt", "one\ntwo\n");
        McpBridge.ReviewAdded added = bridge.addReview(f.toString(), 2, 2, "Why two?", null, "minor", null, "Agent");
        assertNull(added.error(), added.error());
        List<McpBridge.ReviewThreadInfo> threads = bridge.listReviews(f.toString(), false);
        assertEquals(1, threads.size());
        assertEquals(2, threads.get(0).startLine());
        assertNull(bridge.replyReview(added.id(), "Because.", null, "Agent"));
        assertNull(bridge.resolveReview(added.id(), "fixed", "Agent"));
        assertEquals(0, bridge.listReviews(f.toString(), false).size(), "resolved: not open");
        assertEquals(1, bridge.listReviews(null, true, root.toString()).size());
        assertNotNull(bridge.resolveReview("nope", "x", "Agent"));
    }

    @Test
    void historyIsKeptOnlyWhenLocalHistoryIsOn() throws Exception {
        Settings s = shared.getSettings();
        s.setLocalHistory(false);
        Path f = file("c.txt", "one\n");
        assertNull(bridge.editBuffer(f.toString(), "one", "two", false));
        assertEquals("two\n", Files.readString(f));
        assertEquals(List.of(), bridge.localHistory(f.toString()));
    }
}
