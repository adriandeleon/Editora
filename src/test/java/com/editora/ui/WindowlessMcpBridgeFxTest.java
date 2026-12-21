package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.git.GitService;
import com.editora.history.HistoryRevision;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.mcp.McpBridge;
import com.editora.project.FolderBreakpoints;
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

import static com.editora.i18n.Messages.tr;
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
        assertTrue(services.served().knows(com.editora.io.PathKeys.key(f), "one\ntwo\n"), "remembered as read");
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

    // --- the folder's debugger (docs/ade-debugger.md, phase 1) ---------------------------------------

    /** The changes the debug bridge told the windows about, and what listens to them. */
    private final List<MarkMerge.Change> broadcasts = new CopyOnWriteArrayList<>();

    private final List<java.util.function.Consumer<MarkMerge.Change>> markListeners = new CopyOnWriteArrayList<>();

    /** A bridge whose folder has a debugger, over the real breakpoint store. */
    private WindowlessMcpBridge debugBridge(ProjectServices[] set) {
        WindowlessDebugSetup debuggers = new WindowlessDebugSetup(
                shared,
                () -> {
                    throw new IllegalStateException("no session starts here");
                },
                change -> {
                    broadcasts.add(change);
                    markListeners.forEach(l -> l.accept(change));
                },
                l -> {
                    markListeners.add(l);
                    return () -> markListeners.remove(l);
                });
        set[0] = new ProjectServices(root, GitService::new, null, null, null, debuggers);
        return new WindowlessMcpBridge(set[0], shared, shared::getSettings);
    }

    @Test
    void readingTheDebugStateBuildsNoDebuggerAndControlsRefuseWithNoSession() {
        ProjectServices[] set = new ProjectServices[1];
        WindowlessMcpBridge debug = debugBridge(set);
        try {
            assertEquals("INACTIVE", debug.debugState().state());
            assertEquals(0L, debug.debugStarts());
            assertEquals(0L, debug.debugStops());
            assertNull(set[0].debuggerIfBuilt(), "reading the state builds nothing (§3a)");
            assertEquals("No debug session is running.", debug.debugControl("over"));
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> debug.evaluate("1 + 1"));
            assertEquals("No debug session is running.", e.getMessage());
        } finally {
            debug.close();
        }
    }

    @Test
    void breakpointsAreWrittenToTheStoreAndEveryWindowIsTold() throws Exception {
        ProjectServices[] set = new ProjectServices[1];
        WindowlessMcpBridge debug = debugBridge(set);
        try {
            Path f = file("src/shelf.py", "a = 1\nb = 2\nc = 3\n");
            assertNull(debug.setBreakpoint(f.toString(), 2));
            assertNull(debug.setBreakpoint(f.toString(), 2), "set again: still one, not toggled off");
            String key = DebugCoordinator.key(f);
            List<com.editora.config.Breakpoint> stored = FxTestSupport.callOnFx(
                    () -> List.copyOf(shared.breakpointsBucket("").get(key)));
            assertEquals(1, stored.size());
            assertEquals(1, stored.get(0).line(), "the store keeps 0-based lines");
            assertEquals("b = 2", stored.get(0).lineText(), "with the line's text, to re-anchor it later");
            assertEquals(1, broadcasts.size(), "the windows are told once, for the one write");
            MarkMerge.Change told = broadcasts.get(0);
            assertEquals(MarkMerge.Kind.BREAKPOINTS, told.kind());
            assertEquals(key, told.fileKey());
            assertTrue(
                    FxTestSupport.callOnFx(() -> told.bucket() == shared.breakpointsBucket("")),
                    "the live bucket a window on the file compares with, so it shows the breakpoint");

            assertTrue(debug.hasBreakpoint(f.toString(), 2));
            assertFalse(debug.hasBreakpoint(f.toString(), 3));
            assertEquals(List.of(new McpBridge.BreakpointInfo(f.toString(), 2, true, "")), debug.breakpoints(null));
            assertEquals(List.of(), debug.breakpoints(file("other.py", "x\n")));

            debug.removeBreakpoint(f.toString(), 2);
            assertEquals(List.of(), debug.breakpoints(null));
            assertEquals(2, broadcasts.size());

            assertTrue(debug.setBreakpoint(f.toString(), 99).contains("outside"));
            Path outside = Files.writeString(tmp.resolve("outside.py"), "x\n");
            assertTrue(debug.setBreakpoint(outside.toString(), 1).startsWith("Refused"));
        } finally {
            debug.close();
        }
    }

    @Test
    void aChangeMadeInAWindowReachesWhatWatchesTheFoldersBreakpoints() throws Exception {
        Path f = file("src/shelf.py", "a = 1\nb = 2\n");
        StoreBreakpoints store = new StoreBreakpoints(root, shared, broadcasts::add, l -> {
            markListeners.add(l);
            return () -> markListeners.remove(l);
        });
        List<Path> heard = new CopyOnWriteArrayList<>();
        Runnable stop = store.watch(p -> heard.add(p == null ? Path.of("-") : p));
        assertEquals(1, markListeners.size(), "it listens to the windows only while watched");
        String key = DebugCoordinator.key(f);
        FxTestSupport.runOnFx(() -> {
            var bucket = shared.breakpointsBucket("");
            bucket.put(
                    key,
                    List.of(new com.editora.config.Breakpoint(0, "", "", true, "a = 1", "", false, List.of(), false)));
            markListeners.forEach(l -> l.accept(new MarkMerge.Change(MarkMerge.Kind.BREAKPOINTS, bucket, key)));
            markListeners.forEach(l -> l.accept(new MarkMerge.Change(MarkMerge.Kind.BOOKMARKS, bucket, key)));
            markListeners.forEach(l ->
                    l.accept(new MarkMerge.Change(MarkMerge.Kind.BREAKPOINTS, shared.breakpointsBucket("other"), key)));
        });
        assertEquals(List.of(f), heard, "only this bucket's breakpoints, not bookmarks or another project's");
        var sent = store.of(f);
        assertEquals(
                List.of(0),
                sent.breakpoints().stream()
                        .map(com.editora.dap.DapModels.LineBreakpoint::line)
                        .toList());
        stop.run();
        assertTrue(markListeners.isEmpty());
    }

    /**
     * The folder's breakpoints refuse what is not a line of a file in the folder, set a line once, list one file's or
     * all, and remove only what is there.
     */
    @Test
    void theFoldersBreakpointsKeepToItsFilesAndLines() throws Exception {
        Path a = file("src/a.py", "a = 1\r\nb = 2\n");
        Path b = file("src/b.py", "c = 3\n");
        StoreBreakpoints store = new StoreBreakpoints(root, shared, broadcasts::add, l -> () -> {});
        assertTrue(store.set(tmp.resolve("outside.py"), 1).startsWith("Refused"));
        assertTrue(store.set(root.resolve("gone.py"), 1).startsWith("No such file"));
        assertEquals("Line 4 is outside a.py.", store.set(a, 4));
        assertEquals("Line 0 is outside a.py.", store.set(a, 0));
        assertTrue(store.set(Files.createDirectories(root.resolve("dir")), 1).startsWith("No such file"));
        assertNull(store.set(a, 2));
        assertNull(store.set(a, 2), "a line set twice is set once");
        assertNull(store.set(a, 1));
        assertNull(store.set(b, 1));
        assertEquals(
                List.of(1, 2),
                store.list(a).stream().map(FolderBreakpoints.Line::line).toList());
        assertEquals(3, store.list(null).size());
        assertEquals(
                List.of(a, a, b),
                store.list(null).stream().map(FolderBreakpoints.Line::file).toList());
        assertFalse(store.remove(a, 5));
        assertFalse(store.remove(root.resolve("src/none.py"), 1));
        assertTrue(store.remove(a, 1));
        assertTrue(store.remove(b, 1));
        assertEquals(
                List.of(2),
                store.list(null).stream().map(FolderBreakpoints.Line::line).toList());
        assertEquals(1, store.forAdapter().size(), "only the folder's files reach the adapter");
    }

    @Test
    void aFolderUsesTheBucketOfTheProjectThatHoldsIt() {
        var outer = new com.editora.config.Project("outer", "Outer", tmp.toString());
        var inner = new com.editora.config.Project("inner", "Inner", root.toString());
        Path worktree = root.resolve(".claude/worktrees/feature");
        assertEquals("inner", StoreBreakpoints.bucketKey(root, List.of(outer, inner)));
        assertEquals("inner", StoreBreakpoints.bucketKey(worktree, List.of(outer, inner)), "decision 4: a worktree");
        assertEquals("outer", StoreBreakpoints.bucketKey(root, List.of(outer)));
        assertEquals("", StoreBreakpoints.bucketKey(root, List.of()), "no project: the no-project bucket");
    }

    @Test
    void aTestIsDebuggedOnlyInTheLanguagesOfVersionOne() throws Exception {
        ProjectServices[] set = new ProjectServices[1];
        WindowlessMcpBridge debug = debugBridge(set);
        try {
            Path notes = file("notes.txt", "x\n");
            assertEquals(WindowlessDebugLaunches.NOT_A_TEST_LANGUAGE, debug.startDebugTest(notes, 1, false));
            Path outside = Files.writeString(tmp.resolve("test_out.py"), "def test_x():\n    pass\n");
            assertTrue(debug.startDebugTest(outside, 1, false).startsWith("Refused"));
            assertTrue(
                    debug.startDebugTest(root.resolve("gone_test.py"), 1, false).startsWith("No such file"));
            FxTestSupport.runOnFx(() -> shared.getSettings().setDebugSupport(false));
            Path test = file("test_shelf.py", "def test_total():\n    assert 1\n");
            assertEquals("Debugging is off in Settings (Debugging).", debug.startDebugTest(test, 1, false));
            assertNull(set[0].debuggerIfBuilt(), "a refused start builds no debugger");
        } finally {
            debug.close();
        }
    }

    /**
     * The launch is planned before anything starts (docs/ade-debugger.md §2b): each language's test is named by its
     * file and line, a file it cannot read is refused with why, and planning builds no debug session.
     */
    @Test
    void eachLanguagesTestIsPlannedByItsFileAndLine() throws Exception {
        Settings s = shared.getSettings();
        Path py = file("test_shelf.py", "class TestShelf:\n    def test_total(self):\n        assert 1\n");
        assertEquals(
                "test_shelf.py:2",
                WindowlessDebugLaunches.test(services, s, py, 2, false).label());
        assertEquals(
                "test_shelf.py:2",
                WindowlessDebugLaunches.test(services, s, py, 2, true).label());
        Path loose = file("test_loose.py", "x = 1\n");
        assertEquals(
                "test_loose.py:1",
                WindowlessDebugLaunches.test(services, s, loose, 1, true).label());
        Path js = file("shelf.test.js", "test('adds', () => {});\n");
        try {
            assertEquals(
                    "shelf.test.js:1",
                    WindowlessDebugLaunches.test(services, s, js, 1, false).label());
        } catch (IllegalStateException noNode) { // no Node on this machine: the plan says so before anything starts
            assertFalse(noNode.getMessage().isBlank());
        }
        Path unreadable = Files.createDirectories(root.resolve("test_dir.py"));
        IllegalStateException e = assertThrows(
                IllegalStateException.class, () -> WindowlessDebugLaunches.test(services, s, unreadable, 1, false));
        assertTrue(e.getMessage().startsWith("Could not read test_dir.py"), e.getMessage());
        assertNull(services.debuggerIfBuilt(), "planning builds no debugger");
    }

    private static com.editora.config.RunConfiguration cfg(
            String name, String type, String target, String args, String dir, String env, String options) {
        return new com.editora.config.RunConfiguration(
                name, type, target, "", "", args, "", dir, env, "", "", "", options, false, "");
    }

    /**
     * Phase 4 (docs/ade-debugger.md §2f): a Python or Node.js configuration is planned as Run plans it, with its name or
     * its file as the session's label; one that cannot run as it is (no target, a missing script or working folder, an
     * unclosed quote) is refused with why, as is a kind an IDE window debugs; Debug Tests routes through the build's
     * first Java test file and is refused where there is none. Planning starts nothing.
     */
    @Test
    void eachConfigurationAndTheSuiteArePlannedOrRefusedWithWhy() throws Exception {
        Settings s = shared.getSettings();
        file("app.py", "print('hi')\n");
        file("index.js", "console.log('hi')\n");
        assertEquals(
                "Shelf",
                WindowlessDebugLaunches.configuration(services, s, cfg("Shelf", "python", "app.py", "--x", "", "", ""))
                        .label());
        assertEquals(
                "app.py",
                WindowlessDebugLaunches.configuration(services, s, cfg("", "python", "app.py", "", "", "", "-u"))
                        .label(),
                "no name: the file's");
        assertEquals(
                "Mod",
                WindowlessDebugLaunches.configuration(services, s, cfg("Mod", "python-module", "app", "", "", "", ""))
                        .label());
        file("package.json", "{\"scripts\": {\"dev\": \"node index.js\"}}\n");
        assertEquals(
                "npm run dev",
                WindowlessDebugLaunches.configuration(services, s, cfg("npm run dev", "npm", "dev", "", "", "", ""))
                        .label(),
                "an npm script: the package manager under js-debug");
        try {
            assertEquals(
                    "Js",
                    WindowlessDebugLaunches.configuration(services, s, cfg("Js", "node", "index.js", "", "", "", ""))
                            .label());
        } catch (IllegalStateException noNode) { // no Node on this machine: the plan says so before anything starts
            assertFalse(noNode.getMessage().isBlank());
        }

        List<String> refusals = new java.util.ArrayList<>();
        for (com.editora.config.RunConfiguration bad : List.of(
                cfg("NoTarget", "python", "", "", "", "", ""),
                cfg("Missing", "python", "gone.py", "", "", "", ""),
                cfg("NoDir", "python", "app.py", "", "no/such/dir", "", ""),
                cfg("Quote", "python", "app.py", "\"open", "", "", ""),
                cfg("Options", "python", "app.py", "", "", "", "'open"),
                cfg("GoneJs", "node", "gone.js", "", "", "", ""),
                cfg("NoDirJs", "node", "index.js", "", "no/such/dir", "", ""),
                cfg("NoScript", "npm", "", "", "", "", ""),
                cfg("NoDirNpm", "npm", "dev", "", "no/such/dir", "", ""),
                cfg("App", "java", "", "", "", "", ""))) {
            IllegalStateException e = assertThrows(
                    IllegalStateException.class,
                    () -> WindowlessDebugLaunches.configuration(services, s, bad),
                    bad.name());
            assertFalse(e.getMessage().isBlank(), bad.name());
            refusals.add(e.getMessage());
        }
        assertEquals(tr("ade.debugStart.configInIde", "Java"), refusals.getLast(), "Java debugs in an IDE window");
        assertTrue(refusals.get(1).contains("gone.py"), refusals.get(1));

        IllegalStateException noJava = assertThrows(
                IllegalStateException.class,
                () -> WindowlessDebugLaunches.buildRun(
                        services, s, cfg("mvn javafx:run", "maven", "javafx:run", "", "", "", ""), port -> {
                            throw new java.io.IOException("not reached");
                        }));
        assertEquals(tr("ade.debugStart.noJavaSource"), noJava.getMessage(), "no Java file to attach through");
        file("src/main/java/app/Main.java", "package app;\nclass Main { public static void main(String[] a) {} }\n");
        assertEquals(root.resolve("src/main/java/app/Main.java"), WindowlessDebugLaunches.firstJavaSource(root));
        assertEquals(
                "mvn javafx:run",
                WindowlessDebugLaunches.buildRun(
                                services, s, cfg("mvn javafx:run", "maven", "javafx:run", "", "", "", ""), port -> {
                                    throw new java.io.IOException("planned only");
                                })
                        .label());
        assertEquals(
                tr("ade.debugStart.configInIde", "Maven"),
                assertThrows(
                                IllegalStateException.class,
                                () -> WindowlessDebugLaunches.buildRun(
                                        services,
                                        s,
                                        cfg("mvn exec:java", "maven", "exec:java", "", "", "", ""),
                                        port -> {
                                            throw new java.io.IOException("not reached");
                                        }))
                        .getMessage());

        assertNull(WindowlessDebugLaunches.firstJavaTest(root), "no test folder");
        IllegalStateException none =
                assertThrows(IllegalStateException.class, () -> WindowlessDebugLaunches.suite(services, s));
        assertEquals(tr("ade.debugStart.noJavaTests"), none.getMessage());
        Path loose = file("src/test/LooseTest.java", "class LooseTest {}\n");
        assertEquals(
                loose, WindowlessDebugLaunches.firstJavaTest(root), "any src/test, when there is no src/test/java");
        file("src/test/java/b/BTest.java", "class BTest {}\n");
        Path first = file("src/test/java/a/ATest.java", "class ATest {}\n");
        assertEquals(first, WindowlessDebugLaunches.firstJavaTest(root), "sorted: the same file every time");
        assertTrue(
                assertThrows(IllegalStateException.class, () -> WindowlessDebugLaunches.suite(services, s))
                        .getMessage()
                        .startsWith("No test runs for"),
                "this set runs no tests: the start says so before anything runs");

        s.setDebugSupport(false);
        try {
            assertEquals(
                    tr("ade.debugStart.off"),
                    assertThrows(IllegalStateException.class, () -> WindowlessDebugLaunches.suite(services, s))
                            .getMessage());
            assertEquals(
                    tr("ade.debugStart.off"),
                    assertThrows(
                                    IllegalStateException.class,
                                    () -> WindowlessDebugLaunches.configuration(
                                            services, s, cfg("Shelf", "python", "app.py", "", "", "", "")))
                            .getMessage());
        } finally {
            s.setDebugSupport(true);
        }
        assertNull(services.debuggerIfBuilt(), "planning builds no debugger");
    }

    /**
     * A start with no line is refused before planning, and a planned start the folder cannot debug is refused with
     * why: neither leaves a session, so the state reads inactive and controls refuse.
     */
    @Test
    void aStartTheDebuggerCannotMakeLeavesNoSession() throws Exception {
        ProjectServices[] set = new ProjectServices[1];
        WindowlessMcpBridge debug = debugBridge(set);
        try {
            Path test = file("test_shelf.py", "def test_total():\n    assert 1\n");
            assertEquals("Give the line of the test method or class.", debug.startDebugTest(test, 0, false));
            assertNull(set[0].debuggerIfBuilt());
            String refused = debug.startDebugTest(test, 1, false); // this set has no language servers to build on
            assertEquals("No language servers for " + root, refused);
            assertEquals("INACTIVE", debug.debugState().state());
            assertEquals(0L, debug.debugStarts());
            assertEquals(0L, debug.debugStops());
            assertEquals("No debug session is running.", debug.debugControl("stop"));
        } finally {
            debug.close();
        }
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
        assertTrue(done.startsWith("Rename to app: 1 edit in 1 file."), done);
        assertEquals("package app\n", Files.readString(f));
        Await.until(() -> bridge.localHistory(f.toString()).size() == 1, "its copy", Duration.ofSeconds(10));
    }

    @Test
    void aPlannedRenameChangesNothingUntilItIsAppliedAndAMoveIsRefused() throws Exception {
        Path f = file("main.go", "package main\n");
        assertNull(bridge.openForLanguageServer(f.toString()));
        Await.until(() -> servers.size() == 1, "a server", Duration.ofSeconds(10));
        servers.get(0).renameResponse = new org.eclipse.lsp4j.WorkspaceEdit(Map.of(
                LspTestHooks.uri(f),
                List.of(new org.eclipse.lsp4j.TextEdit(new Range(new Position(0, 8), new Position(0, 12)), "app"))));
        McpBridge.PlannedChange plan = bridge.planRename(f.toString(), 1, 9, "app");
        assertEquals("package main\n", Files.readString(f), "planned, not applied");
        assertEquals(1, plan.files().size());
        assertEquals("package app\n", plan.files().getFirst().after());
        assertFalse(plan.movesFiles());

        // A rename that moves the file needs an IDE window: refused, and nothing is written.
        Path moved = root.resolve("app.go");
        org.eclipse.lsp4j.TextDocumentEdit textEdit = new org.eclipse.lsp4j.TextDocumentEdit(
                new org.eclipse.lsp4j.VersionedTextDocumentIdentifier(LspTestHooks.uri(f), null),
                List.of(org.eclipse.lsp4j.jsonrpc.messages.Either.forLeft(
                        new org.eclipse.lsp4j.TextEdit(new Range(new Position(0, 8), new Position(0, 12)), "app"))));
        List<
                        org.eclipse.lsp4j.jsonrpc.messages.Either<
                                org.eclipse.lsp4j.TextDocumentEdit, org.eclipse.lsp4j.ResourceOperation>>
                changes = List.of(
                        org.eclipse.lsp4j.jsonrpc.messages.Either.forLeft(textEdit),
                        org.eclipse.lsp4j.jsonrpc.messages.Either.forRight(
                                new org.eclipse.lsp4j.RenameFile(LspTestHooks.uri(f), LspTestHooks.uri(moved))));
        org.eclipse.lsp4j.WorkspaceEdit moving = new org.eclipse.lsp4j.WorkspaceEdit();
        moving.setDocumentChanges(changes);
        servers.get(0).renameResponse = moving;
        McpBridge.PlannedChange move = bridge.planRename(f.toString(), 1, 9, "app");
        assertTrue(move.movesFiles());
        IllegalStateException refused =
                assertThrows(IllegalStateException.class, () -> bridge.applyChange(move, null, "agent"));
        assertTrue(refused.getMessage().contains("IDE window"), refused.getMessage());
        assertEquals("package main\n", Files.readString(f));
        assertFalse(Files.exists(moved));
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
