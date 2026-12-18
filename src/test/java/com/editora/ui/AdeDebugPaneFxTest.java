package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.control.TreeItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.FakeDebugAdapter;
import com.editora.git.GitService;
import com.editora.i18n.Messages;
import com.editora.lsp.LspManager;
import com.editora.mcp.McpBridge;
import com.editora.project.DebugLaunch;
import com.editora.project.DebugModel;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's Debug pane (docs/ade-debugger.md §2e, §4 {@code AdeDebugPaneFxTest}): its empty state builds no debugger; a
 * stop of the folder's own debugger shows the stack and the variables; Continue and the step keys act on it, and the
 * keys are the window's only while a session is paused; the rail's badge; the Paused card and its log line; the mirror
 * of an IDE window's session; Ask the Agent drafts and does not send. A real session against {@link FakeDebugAdapter}.
 */
@Tag("fx")
class AdeDebugPaneFxTest {

    @TempDir
    Path tmp;

    private Path root;
    private SharedConfig shared;
    private ProjectServices services;
    private FakeDebugAdapter adapter;
    private LspManager lsp;
    private final List<Stage> stages = new ArrayList<>();
    private final Host host = new Host();

    @BeforeAll
    static void boot() throws Exception {
        Messages.init("en");
        FxTestSupport.bootToolkit();
    }

    /** A host whose folder's services are live, and whose IDE window's session the test plays. */
    private final class Host implements AdePaneHost {
        final List<String> opened = new CopyOnWriteArrayList<>();
        final List<String> windowActions = new CopyOnWriteArrayList<>();
        boolean ideWindow;
        McpBridge.@Nullable DebugState windowState;
        List<com.editora.config.RunConfiguration> configs = List.of();
        AdeConfigRuns.@Nullable Found projectRun;
        final List<String> debugStarts = new CopyOnWriteArrayList<>();

        @Nullable
        String refusal;

        @Override
        public List<com.editora.config.RunConfiguration> runConfigurations(Path project) {
            return configs;
        }

        @Override
        public AdeConfigRuns.@Nullable Found projectRun(Path folder) {
            return projectRun;
        }

        @Override
        public void debugTests(Path folder, Consumer<@Nullable String> done) {
            debugStarts.add("tests in " + folder.getFileName());
            done.accept(refusal);
        }

        @Override
        public void debugConfiguration(
                com.editora.config.RunConfiguration config,
                Path project,
                Path folder,
                Consumer<@Nullable String> done) {
            debugStarts.add(config.name() + " in " + folder.getFileName());
            done.accept(refusal);
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public @Nullable ProjectServices liveServices(Path folder) {
            return folder.equals(root) ? services : null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {
            opened.add(folder.relativize(file).toString().replace('\\', '/') + ":" + line);
        }

        @Override
        public void showInIde(Path folder, String toolWindow) {
            opened.add("tool " + toolWindow);
        }

        @Override
        public boolean ideWindowOn(Path folder) {
            return ideWindow;
        }

        boolean debugSupport = true;

        @Override
        public boolean debugSupport() {
            return debugSupport;
        }

        @Override
        public McpBridge.@Nullable DebugState windowDebugState(Path folder) {
            return windowState;
        }

        @Override
        public boolean windowDebugControl(Path folder, String action) {
            windowActions.add(action);
            return true;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return (dir, shell) -> (columns, rows) -> {
                throw new IOException("no shells here");
            };
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return TerminalPanel.Config.defaults();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return TerminalPalettes.EDITORA_DARK;
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of(root);
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        tmp = tmp.toRealPath();
        root = Files.createDirectories(tmp.resolve("work"));
        shared = new SharedConfig(Files.createDirectories(tmp.resolve("config")), false);
        adapter = FakeDebugAdapter.javaDebug();
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        StoreBreakpoints store = new StoreBreakpoints(root, shared, change -> {}, listener -> () -> {});
        services = new ProjectServices(root, GitService::new, null, null, null, set -> new FolderDebugger.Setup() {
            private @Nullable DapManager template;

            @Override
            public DapManager manager() {
                DapManager first = template;
                if (first == null) {
                    first = new DapManager(lsp);
                    first.configure(true, root.resolve("no-plugin-here").toString());
                    template = first;
                }
                return first.newSession();
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return store;
            }

            @Override
            public AutoCloseable keepAlive() {
                return () -> {};
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            FolderDebugger d = services.debuggerIfBuilt();
            if (d != null) {
                d.stopAll();
            }
            stages.forEach(Stage::close);
        });
        adapter.close();
        lsp.shutdownAll();
    }

    private AdePanes panes() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager(), host);
            Stage stage = new Stage();
            stage.setScene(new Scene(panes.view(), 520, 800));
            stage.show();
            stages.add(stage);
            return panes;
        });
    }

    /** Starts a session of the folder's debugger, attached to the fake adapter, as {@code starter} started it. */
    private FakeDebugAdapter.Session start(String starter) throws Exception {
        FxTestSupport.runOnFx(() -> services.debugger()
                .start(
                        new DebugLaunch() {
                            @Override
                            public String label() {
                                return "test_shelf.py:2";
                            }

                            @Override
                            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                                dap.startPythonAttach(root, "localhost", adapter.port());
                                return null;
                            }
                        },
                        starter));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        session.frames = List.of(
                FakeDebugAdapter.Session.frame(
                        7, "total", root.resolve("shelf.py").toString(), 2),
                FakeDebugAdapter.Session.frame(
                        8, "test_total", root.resolve("test_shelf.py").toString(), 5));
        session.variables.put(
                FakeDebugAdapter.Session.LOCALS, List.of(FakeDebugAdapter.Session.variable("count", "3", 0)));
        return session;
    }

    /**
     * Gives the Files viewer the focus. The viewer sits in a SplitPane, which adds its items to the scene graph only
     * on the next layout pass after the pane is shown: until then the viewer has no scene and requestFocus() does
     * nothing, so a slow runner that has not had that pulse yet waited out the deadline. Wait for the scene, then
     * request the focus. "Focus" is the scene's focus owner, not isFocused(): the window may never be the active one.
     */
    private static void focusViewer(AdeFilesPane files) throws Exception {
        await("the viewer is in the window", () -> files.viewer().getScene() != null);
        FxTestSupport.runOnFx(() -> files.viewer().requestFocus());
        await("the viewer has the focus", files::ownsFocus);
    }

    private static javafx.scene.input.KeyEvent key(KeyCode code) {
        return new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    private static void await(String what, java.util.function.BooleanSupplier until) throws InterruptedException {
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(until::getAsBoolean);
                    } catch (Exception e) {
                        return false;
                    }
                },
                what,
                Duration.ofSeconds(20));
    }

    @Test
    void notDebuggingBuildsNoDebuggerAndAStopShowsTheStackAndVariables() throws Exception {
        AdePanes panes = panes();
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            panes.follow(chat, root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        assertTrue(FxTestSupport.callOnFx(pane::statusText).startsWith("Not debugging"));
        assertFalse(FxTestSupport.callOnFx(pane::controlsShown), "no controls with no session");
        assertNull(services.debuggerIfBuilt(), "opening the pane builds no debugger (§3a)");

        FakeDebugAdapter.Session session = start("bridge:7");
        session.stop(1, "breakpoint");
        await("the stop in the pane", () -> pane.frames().getItems().size() == 2);
        assertEquals(
                "test_shelf.py:2, started by the agent: paused",
                FxTestSupport.callOnFx(pane::statusText),
                "who started it, and its state");
        assertEquals(
                "total, shelf.py:2",
                FxTestSupport.callOnFx(
                        () -> pane.frameText(pane.frames().getItems().get(0))));
        await("the variables, read when shown", () -> {
            List<TreeItem<AdeDebugPane.VariableRow>> scopes =
                    pane.variables().getRoot().getChildren();
            return scopes.size() == 1
                    && scopes.get(0).getChildren().stream()
                            .anyMatch(v -> v.getValue().name().equals("count"));
        });
        assertEquals(
                "count = 3",
                FxTestSupport.callOnFx(() -> {
                    TreeItem<AdeDebugPane.VariableRow> count =
                            pane.variables().getRoot().getChildren().get(0).getChildren().stream()
                                    .filter(v -> v.getValue().name().equals("count"))
                                    .findFirst()
                                    .orElseThrow();
                    pane.variables().getSelectionModel().select(count);
                    return pane.variableText();
                }),
                "a variable's row menu copies name = value");
        FxTestSupport.runOnFx(() -> pane.frames().getSelectionModel().select(0));
        FxTestSupport.runOnFx(pane::openSelected);
        assertEquals(List.of("shelf.py:2"), host.opened, "a frame opens at its 1-based line");

        assertTrue(FxTestSupport.callOnFx(pane::resume));
        session.awaitRequest("continue");
        DebugModel model = FxTestSupport.callOnFx(pane::shownSession);
        assertTrue(FxTestSupport.callOnFx(model::takenOver), "acting in the pane makes the session the user's (§3c)");
    }

    /**
     * Phase 4 (§2e): with nothing debugged the pane offers Debug Tests, and Debug App when the project has a
     * configuration a debugger runs; a refusal is said under them; a session the pane shows is looked at, so the
     * forgotten-session rule leaves it be, until the pane follows another folder.
     */
    @Test
    void theEmptyPaneDebugsTheTestsOrTheAppAndASessionOnScreenIsLookedAt() throws Exception {
        host.configs = List.of(
                new com.editora.config.RunConfiguration(
                        "Serve", "shell", "serve.sh", "", "", "", "", "", "", "", "", "", "", false, ""),
                new com.editora.config.RunConfiguration(
                        "Shelf", "python", "shelf.py", "", "", "", "", "", "", "", "", "", "", false, ""));
        AdePanes panes = panes();
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            panes.follow(chat, root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        await(
                "Debug App, once the configurations are read",
                () -> pane.debugAppButton().isVisible());
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.nextActionsShown(), "nothing debugged: the next actions");
            assertTrue(pane.debugTests());
            assertTrue(pane.debugApp());
        });
        assertEquals(List.of("tests in work", "Shelf in work"), host.debugStarts, "the shell script is not the app");

        host.refusal = "Debug Tests needs a Maven or Gradle build with Java tests.";
        FxTestSupport.runOnFx(pane::debugTests);
        assertEquals(host.refusal, FxTestSupport.callOnFx(pane::startNoteText), "why it did not start");

        FakeDebugAdapter.Session session = start("bridge:7");
        session.stop(1, "breakpoint");
        await("the stop in the pane", () -> pane.frames().getItems().size() == 2);
        DebugModel model = FxTestSupport.callOnFx(pane::shownSession);
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.nextActionsShown(), "a session: its controls in their place");
            assertEquals("", pane.startNoteText(), "and no old refusal");
            assertTrue(model.viewed(), "shown: looked at");
            assertFalse(pane.applyCodeButton().isVisible(), "a Python session has no code changes to apply");
            panes.follow(chat, tmp);
            assertFalse(model.viewed(), "another folder: no longer looked at");
        });
    }

    /**
     * A project that saved no configuration: Debug App debugs the Python run its files name (Django's {@code
     * runserver}, a Flask app, a main file), the npm script or the Maven or Gradle run they name, as the Run pane's Debug does; a Maven goal it cannot make wait for the debugger has none.
     */
    @Test
    void debugAppTakesThePythonRunTheProjectsFilesName() throws Exception {
        host.projectRun = new AdeConfigRuns.Found(
                new com.editora.config.RunConfiguration(
                        "flask run",
                        "python-module",
                        "flask",
                        "",
                        "",
                        "--app app:app run --reload",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        false,
                        ""),
                "app.py");
        AdePanes panes = panes();
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            panes.follow(chat, root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        await(
                "Debug App, once the project's files are read",
                () -> pane.debugAppButton().isVisible());
        FxTestSupport.runOnFx(() -> assertTrue(pane.debugApp()));
        assertEquals(List.of("flask run in work"), host.debugStarts);

        host.projectRun = new AdeConfigRuns.Found(
                new com.editora.config.RunConfiguration(
                        "npm run dev", "npm", "dev", "", "", "", "", "", "", "", "", "", "", false, ""),
                "package.json");
        FxTestSupport.runOnFx(() -> panes.follow(chat, tmp));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> panes.follow(chat, root));
        await("Debug App for the npm script", () -> pane.debugAppButton().isVisible());
        FxTestSupport.runOnFx(() -> assertTrue(pane.debugApp()));
        assertEquals(List.of("flask run in work", "npm run dev in work"), host.debugStarts);

        host.projectRun = new AdeConfigRuns.Found(
                new com.editora.config.RunConfiguration(
                        "mvn exec:java", "maven", "exec:java", "", "", "", "", "", "", "", "", "", "", false, ""),
                "pom.xml");
        FxTestSupport.runOnFx(() -> panes.follow(chat, tmp));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> panes.follow(chat, root));
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertFalse(
                FxTestSupport.callOnFx(() -> pane.debugAppButton().isVisible()),
                "a Maven goal it cannot debug: no Debug App");
    }

    /** The pane's words: each state and stop reason, a variable row of each shape, a frame with no file or line. */
    @Test
    void statesReasonsRowsAndFramesAreSaidInWords() throws Exception {
        assertEquals(tr("ade.debugPane.state.paused"), AdeDebugPane.stateWord("SUSPENDED"));
        assertEquals(tr("ade.debugPane.state.running"), AdeDebugPane.stateWord("RUNNING"));
        assertEquals(tr("ade.debugPane.state.starting"), AdeDebugPane.stateWord(DebugModel.STARTING));
        assertEquals(tr("ade.debugPane.state.ended"), AdeDebugPane.stateWord("TERMINATED"));
        for (String bp : List.of("breakpoint", "function breakpoint", "data breakpoint", "instruction breakpoint")) {
            assertEquals(tr("ade.debugPane.reason.breakpoint"), AdeDebugPane.reasonWord(bp), bp);
        }
        assertEquals(tr("ade.debugPane.reason.step"), AdeDebugPane.reasonWord("step"));
        assertEquals(tr("ade.debugPane.reason.exception"), AdeDebugPane.reasonWord("exception"));
        assertEquals(tr("ade.debugPane.reason.pause"), AdeDebugPane.reasonWord("pause"));
        assertEquals(tr("ade.debugPane.reason.entry"), AdeDebugPane.reasonWord("entry"));
        assertEquals(tr("ade.debugPane.reason.pause"), AdeDebugPane.reasonWord(""), "no reason: paused");
        assertEquals("goto", AdeDebugPane.reasonWord("goto"), "the adapter's own word");

        assertEquals("Locals", AdeDebugPane.rowText(new AdeDebugPane.VariableRow("Locals", "", "", 0)));
        assertEquals("n = 3", AdeDebugPane.rowText(new AdeDebugPane.VariableRow("n", "3", "", 0)));
        assertEquals("n: int = 3", AdeDebugPane.rowText(new AdeDebugPane.VariableRow("n", "3", "int", 0)));

        AdePanes panes = panes();
        FxTestSupport.runOnFx(() -> {
            panes.follow(new TranscriptModel(), root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        FxTestSupport.runOnFx(() -> {
            assertEquals("main", pane.frameText(new DapModels.StackFrameInfo(1, "main", null, 3, 0, null, "", null)));
            assertEquals(
                    tr("ade.debugPane.frame", "main", "a.py"),
                    pane.frameText(
                            new DapModels.StackFrameInfo(1, "main", root.resolve("a.py"), -1, 0, null, "", null)),
                    "no line: the file alone");
            assertFalse(pane.askAgent(), "no stop: nothing to ask about");
            assertFalse(pane.copySelected(), "no frame selected");
            String off = pane.breakpointText(new FolderBreakpoints.Line(root.resolve("a.py"), 4, false, "n > 2"));
            assertTrue(off.startsWith("a.py:4 " + tr("ade.debugPane.bpDisabled")), off);
            assertTrue(off.endsWith(tr("ade.debugPane.bpWhen", "n > 2")), "no session: no state: " + off);
        });
    }

    /**
     * Phase 5 (§2c): the Files viewer's breakpoint column shows only for a file a debugger runs, with debugging on; a
     * click on a line sets a breakpoint in the folder's store and a second removes it; a change made elsewhere (an IDE
     * window, the agent) is drawn at once; the arrow marks the line a session is paused at; leaving stops watching.
     */
    @Test
    void theFilesViewersColumnTogglesTheFoldersBreakpointsAndMarksThePausedLine() throws Exception {
        Path shelf = Files.writeString(root.resolve("shelf.py"), "def total():\n    return 3\n");
        Path notes = Files.writeString(root.resolve("notes.txt"), "x\n");
        List<String> refusals = new CopyOnWriteArrayList<>();
        int[] redraws = new int[1];
        AdeViewerBreakpoints column =
                FxTestSupport.callOnFx(() -> new AdeViewerBreakpoints(host, () -> redraws[0]++, refusals::add));
        FxTestSupport.runOnFx(() -> column.show(root, notes));
        assertFalse(FxTestSupport.callOnFx(column::active), "a text file: no debugger, no column");
        assertNull(FxTestSupport.callOnFx(() -> column.cell(0)));
        assertNull(services.debuggerIfBuilt(), "nothing built for a file with no debugger");
        host.debugSupport = false;
        FxTestSupport.runOnFx(() -> column.show(root, shelf));
        assertFalse(FxTestSupport.callOnFx(column::active), "debugging off in Settings");
        assertFalse(FxTestSupport.callOnFx(() -> column.toggle(1)));
        host.debugSupport = true;
        FxTestSupport.runOnFx(() -> {
            column.leave();
            column.show(root, shelf);
        });
        assertTrue(FxTestSupport.callOnFx(column::active));
        javafx.scene.layout.StackPane empty =
                (javafx.scene.layout.StackPane) FxTestSupport.callOnFx(() -> column.cell(1));
        assertTrue(empty.getChildren().isEmpty(), "a slot with no breakpoint, as wide as the rest");
        assertEquals(tr("ade.viewerBreakpoints.none", 2), empty.getAccessibleText());

        FxTestSupport.runOnFx(() -> empty.fireEvent(new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                0,
                0,
                0,
                0,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                true,
                false,
                false,
                null)));
        await("the click set a breakpoint on line 2", () -> column.lines().equals(java.util.Map.of(2, true)));
        FolderBreakpoints store =
                FxTestSupport.callOnFx(() -> services.debugger().breakpoints());
        assertEquals(1, FxTestSupport.callOnFx(() -> store.list(shelf)).size(), "in the folder's store");
        javafx.scene.layout.StackPane dot =
                (javafx.scene.layout.StackPane) FxTestSupport.callOnFx(() -> column.cell(1));
        assertTrue(dot.getChildren().getFirst().getStyleClass().contains("breakpoint-marker"));
        assertEquals(tr("ade.viewerBreakpoints.on", 2), dot.getAccessibleText());

        assertNull(store.set(shelf, 1)); // set elsewhere: the column hears the store
        await("drawn at once", () -> column.lines().containsKey(1));
        assertTrue(
                FxTestSupport.callOnFx(() -> {
                    org.fxmisc.richtext.CodeArea viewer = new org.fxmisc.richtext.CodeArea("a\nb\n");
                    viewer.moveTo(0, 0);
                    return column.toggleAtCaret(viewer);
                }),
                "the keyboard's way: the caret's line");
        await("removed", () -> !column.lines().containsKey(1));
        assertTrue(FxTestSupport.callOnFx(() -> column.toggle(9)), "past the end: asked, and refused");
        Await.until(() -> !refusals.isEmpty(), "the store says why");
        assertTrue(refusals.getFirst().contains("outside"), refusals::toString);

        FakeDebugAdapter.Session session = start("bridge:1");
        session.stop(1, "breakpoint");
        await("the arrow on the paused line", () -> column.pausedLine() == 2);
        javafx.scene.layout.StackPane paused =
                (javafx.scene.layout.StackPane) FxTestSupport.callOnFx(() -> column.cell(1));
        assertEquals(2, paused.getChildren().size(), "the dot and the arrow");
        assertTrue(paused.getChildren().get(1).getStyleClass().contains("exec-arrow"));
        assertEquals(
                tr("ade.viewerBreakpoints.on", 2) + " " + tr("ade.viewerBreakpoints.paused"),
                paused.getAccessibleText());
        FxTestSupport.runOnFx(() -> services.debuggerIfBuilt().focused().resume());
        await("no arrow once it runs", () -> column.pausedLine() == -1);

        int before = FxTestSupport.callOnFx(() -> redraws[0]);
        FxTestSupport.runOnFx(column::leave);
        assertNull(store.set(shelf, 1));
        assertEquals(before + 1, FxTestSupport.callOnFx(() -> redraws[0]), "cleared once, then deaf");
        assertEquals(
                tr("ade.viewerBreakpoints.off", 4), AdeViewerBreakpoints.slotText(4, false, false), "a breakpoint off");
    }

    /**
     * Phase 5, wired: the Files viewer's gutter carries the breakpoint column after the line numbers; a click in it
     * sets the line's breakpoint, the IDE's Toggle Breakpoint toggles the caret's line while the viewer has the focus,
     * the paused line gets the arrow, and a hidden pane watches nothing.
     */
    @Test
    void theFilesViewersGutterCarriesTheBreakpointColumn() throws Exception {
        Path shelf = Files.writeString(root.resolve("shelf.py"), "def total():\n    return 3\n");
        AdePanes panes = panes();
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            panes.register(registry);
            panes.follow(new TranscriptModel(), root);
            panes.show("files");
        });
        AdeFilesPane files = (AdeFilesPane) FxTestSupport.callOnFx(() -> panes.pane("files"));
        FxTestSupport.runOnFx(() -> files.reveal(shelf, 1));
        await("the column shows for the Python file", () -> files.breakpoints().active());

        javafx.scene.layout.HBox line2 = (javafx.scene.layout.HBox) FxTestSupport.callOnFx(
                () -> files.viewer().getParagraphGraphicFactory().apply(1));
        assertEquals(2, line2.getChildren().size(), "the line number, then the breakpoint slot");
        javafx.scene.Node slot = line2.getChildren().get(1);
        assertTrue(slot.getStyleClass().contains("ade-breakpoint-slot"));
        FxTestSupport.runOnFx(() -> slot.fireEvent(new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                0,
                0,
                0,
                0,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                true,
                false,
                false,
                null)));
        await(
                "a click in the gutter set line 2's breakpoint",
                () -> files.breakpoints().lines().containsKey(2));
        assertEquals(
                1,
                FxTestSupport.callOnFx(() -> services.debugger().breakpoints().list(shelf))
                        .size());

        FxTestSupport.runOnFx(() -> files.viewer().moveTo(0, 0));
        assertFalse(
                FxTestSupport.callOnFx(() -> files.ownsFocus() || files.toggleBreakpointAtCaret()),
                "the focus elsewhere: the key leaves the viewer alone");
        focusViewer(files);
        assertTrue(FxTestSupport.callOnFx(() -> registry.run(AdePanes.TOGGLE_BREAKPOINT)));
        await(
                "Toggle Breakpoint set the caret's line",
                () -> files.breakpoints().lines().containsKey(1));

        FakeDebugAdapter.Session session = start("bridge:1");
        session.stop(1, "breakpoint");
        await("the arrow on line 2", () -> files.breakpoints().pausedLine() == 2);
        FxTestSupport.runOnFx(() -> panes.show("debug"));
        await("hidden: it watches nothing", () -> !files.breakpoints().active());
        FxTestSupport.runOnFx(() -> {
            panes.show("files");
            files.reveal(shelf, 1); // shown again, the viewer starts empty: the file shown once more
        });
        await("shown again: it watches again", () -> files.breakpoints().active());
        assertEquals(2, FxTestSupport.callOnFx(() -> files.breakpoints().pausedLine()));
    }

    /**
     * Regression: the store worked out its project bucket once, when the folder's debugger was built, so a folder that
     * became a project afterwards (an IDE window opened on it registers one) kept writing to the global bucket, where
     * the project's IDE window never saw its breakpoints. It is worked out at each use now.
     */
    @Test
    void toggleBreakpointWorksWhileTheWindowIsNotTheActiveOne() throws Exception {
        Path shelf = Files.writeString(root.resolve("shelf.py"), "def total():\n    return 3\n");
        AdePanes panes = panes();
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            panes.register(registry);
            panes.follow(new TranscriptModel(), root);
            panes.show("files");
        });
        AdeFilesPane files = (AdeFilesPane) FxTestSupport.callOnFx(() -> panes.pane("files"));
        FxTestSupport.runOnFx(() -> files.reveal(shelf, 1));
        await("the column shows for the Python file", () -> files.breakpoints().active());
        FxTestSupport.runOnFx(() -> files.viewer().moveTo(0, 0));
        focusViewer(files);
        // Another window is the active one, as on a CI desktop that never gives this one the OS focus.
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                files.viewer().getScene().getWindow(), "setFocused", new Class<?>[] {boolean.class}, false));
        assertTrue(FxTestSupport.callOnFx(files::ownsFocus), "still the scene's focus owner");
        assertFalse(FxTestSupport.callOnFx(() -> files.viewer().isFocused()), "the window is not the active one");

        assertTrue(FxTestSupport.callOnFx(() -> registry.run(AdePanes.TOGGLE_BREAKPOINT)));
        await(
                "Toggle Breakpoint set the caret's line",
                () -> files.breakpoints().lines().containsKey(1));
    }

    @Test
    void aFolderThatBecomesAProjectAfterItsDebuggerWasBuiltWritesToTheProjectsBreakpoints() throws Exception {
        Path shelf = Files.writeString(root.resolve("shelf.py"), "def total():\n    return 3\n");
        StoreBreakpoints store = new StoreBreakpoints(root, shared, change -> {}, listener -> () -> {});
        assertEquals("", FxTestSupport.callOnFx(store::bucketKey), "no project yet: the global bucket");
        String id = FxTestSupport.callOnFx(
                () -> shared.projects().createOrGet("work", root).id());
        assertEquals(id, FxTestSupport.callOnFx(store::bucketKey), "the project registered since");
        assertNull(store.set(shelf, 2));
        assertTrue(
                FxTestSupport.callOnFx(() -> shared.breakpointsBucket(id).containsKey(DebugCoordinator.key(shelf))),
                "in the project's bucket, which its IDE window reads");
        assertFalse(
                FxTestSupport.callOnFx(() -> shared.breakpointsBucket("").containsKey(DebugCoordinator.key(shelf))));
    }

    /** The breakpoints list, the evaluate field and Remove Breakpoint, on a paused session. */
    @Test
    void aPausedSessionEvaluatesAndItsBreakpointsAreListedBoundAndRemoved() throws Exception {
        Path shelf = Files.writeString(root.resolve("shelf.py"), "def total():\n    return 3\n");
        Path test = Files.writeString(root.resolve("test_shelf.py"), "x\nx\nx\nx\ndef test_total():\n");
        FolderBreakpoints store =
                FxTestSupport.callOnFx(() -> services.debugger().breakpoints());
        assertNull(store.set(shelf, 2)); // off the FX thread, as the store wants
        assertNull(store.set(test, 5));
        AdePanes panes = panes();
        FxTestSupport.runOnFx(() -> {
            panes.follow(new TranscriptModel(), root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        FakeDebugAdapter.Session session = start("bridge:7");
        session.stop(1, "breakpoint");
        await("the stop in the pane", () -> pane.frames().getItems().size() == 2);
        await("both breakpoints listed", () -> pane.breakpoints().getItems().size() == 2);
        FxTestSupport.runOnFx(() -> {
            String first = pane.breakpointText(pane.breakpoints().getItems().get(0));
            assertTrue(first.startsWith("shelf.py:2"), first);
            pane.frames().getSelectionModel().select(0);
            assertTrue(pane.copySelected(), "a frame copies as words");
            pane.evaluateField().setText("count * 2");
            pane.evaluateField().fireEvent(new javafx.event.ActionEvent());
        });
        await("the evaluation in the console", () -> pane.consoleText().contains("> count * 2"));
        FxTestSupport.runOnFx(() -> {
            pane.evaluateField().setText("   ");
            pane.evaluateField().fireEvent(new javafx.event.ActionEvent()); // nothing typed: nothing asked
            pane.frames().getSelectionModel().select(1); // the caller's frame: its variables are read
        });
        await("the caller's frame selected", () -> {
            DebugModel shown = pane.shownSession();
            return shown != null && shown.selectedFrame() == 8;
        });
        host.opened.clear();
        FxTestSupport.runOnFx(() -> {
            pane.frames().fireEvent(key(KeyCode.ENTER)); // Enter opens the frame's line
            pane.frames()
                    .fireEvent(new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            0,
                            0,
                            0,
                            0,
                            MouseButton.PRIMARY,
                            2,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            true,
                            false,
                            false,
                            null));
            pane.breakpoints().getSelectionModel().select(1);
            pane.breakpoints().fireEvent(key(KeyCode.ENTER)); // Enter opens the breakpoint's line
        });
        assertEquals(List.of("test_shelf.py:5", "test_shelf.py:5", "test_shelf.py:5"), host.opened);
        FxTestSupport.runOnFx(() -> {
            pane.frames().fireEvent(key(KeyCode.A)); // another key, a single click: nothing opens
            pane.frames()
                    .fireEvent(new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            0,
                            0,
                            0,
                            0,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            true,
                            false,
                            false,
                            null));
            pane.breakpoints().fireEvent(key(KeyCode.A));
            pane.frames().getSelectionModel().clearSelection(); // no frame: the session's stays picked
            pane.frames().fireEvent(key(KeyCode.ENTER));
        });
        assertEquals(3, host.opened.size(), "nothing more opened");
        assertEquals(8, FxTestSupport.callOnFx(() -> pane.shownSession().selectedFrame()));
        FxTestSupport.runOnFx(() -> {
            pane.breakpoints().getSelectionModel().select(0);
            pane.breakpoints().fireEvent(key(KeyCode.BACK_SPACE)); // Backspace removes it
        });
        await("one breakpoint left", () -> pane.breakpoints().getItems().size() == 1);
        assertEquals(1, store.list(null).size(), "removed from the folder's store");
        FxTestSupport.runOnFx(() -> {
            pane.breakpoints().getSelectionModel().select(0);
            pane.breakpoints().fireEvent(key(KeyCode.DELETE)); // so does Delete
        });
        await("no breakpoint left", () -> pane.breakpoints().getItems().isEmpty());
    }

    @Test
    void theStepKeysAreTheWindowsOnlyWhileASessionIsPausedAndTheBadgeSaysSo() throws Exception {
        AdePanes panes = panes();
        CommandRegistry registry = new CommandRegistry();
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            panes.register(registry);
            panes.railBadges();
            panes.follow(chat, root);
        });
        for (String id : AdePanes.DEBUG_KEYS) {
            assertTrue(registry.get(id).isEmpty(), id + " passes its key on while nothing is paused");
        }
        FakeDebugAdapter.Session session = start("bridge:1");
        await("the badge while it runs", () -> panes.rail().badge("debug") != null);
        session.stop(1, "breakpoint");
        await("the step keys", () -> registry.get("debug.stepOver").isPresent());
        await("an amber badge", () -> {
            AdePaneBadges.Badge b = panes.rail().badge("debug");
            return b != null && b.tone() == AdePaneBadges.Tone.AMBER;
        });
        for (String id : AdePanes.DEBUG_KEYS) {
            assertTrue(registry.get(id).isPresent(), id + " is the window's while paused");
        }
        assertTrue(FxTestSupport.callOnFx(() -> registry.run("debug.stepOver")));
        session.awaitRequest("next");
        await("the keys go once it runs", () -> registry.get("debug.stepOver").isEmpty());
        session.stop(1, "step");
        await("the keys again", () -> registry.get("debug.stepIntoOrFullScreen").isPresent());
        assertTrue(FxTestSupport.callOnFx(() -> registry.run("debug.stepIntoOrFullScreen")), "F11 in CUA");
        session.awaitRequest("stepIn");
        assertTrue(
                FxTestSupport.callOnFx(
                        () -> services.debuggerIfBuilt().focused().takenOver()),
                "a key is the user acting on it");

        // Every key acts on the session with the Debug pane hidden, then through the pane once it shows it.
        Map<String, String> requests = new java.util.LinkedHashMap<>();
        requests.put("debug.stepOut", "stepOut");
        requests.put("debug.continue", "continue");
        requests.put("debug.start", "continue");
        requests.put("debug.stepInto", "stepIn");
        Map<String, Integer> sent = new java.util.HashMap<>(Map.of("stepIn", 1)); // F11 above
        for (boolean viaPane : List.of(false, true)) {
            if (viaPane) {
                FxTestSupport.runOnFx(() -> panes.show("debug"));
            }
            for (Map.Entry<String, String> e : requests.entrySet()) {
                pausedAgain(session, registry, e.getKey());
                assertTrue(FxTestSupport.callOnFx(() -> registry.run(e.getKey())), e.getKey());
                session.awaitRequests(e.getValue(), sent.merge(e.getValue(), 1, Integer::sum));
            }
        }
        pausedAgain(session, registry, "debug.stop");
        assertTrue(FxTestSupport.callOnFx(() -> registry.run("debug.stop")));
        session.awaitRequest("disconnect"); // stopped through the pane
    }

    /** Stops the program again and waits until the session took the stop in and the key is the window's. */
    private void pausedAgain(FakeDebugAdapter.Session session, CommandRegistry registry, String key) throws Exception {
        long stamp = FxTestSupport.callOnFx(
                () -> services.debuggerIfBuilt().focused().stopStamp());
        session.stop(1, "step");
        await(key + " is the window's at the new stop", () -> {
            DebugModel m = services.debuggerIfBuilt().focused();
            return m != null
                    && m.stopStamp() > stamp
                    && "SUSPENDED".equals(m.state())
                    && registry.get(key).isPresent();
        });
    }

    @Test
    void aStopPutsAPausedCardInTheChatsOfItsFolderAndTheLogKeepsALine() throws Exception {
        TranscriptModel here = new TranscriptModel();
        TranscriptModel elsewhere = new TranscriptModel();
        List<java.util.Set<String>> paused = new CopyOnWriteArrayList<>();
        AdeDebugStops stops = FxTestSupport.callOnFx(() -> new AdeDebugStops(
                () -> List.of(
                        new AdeDebugStops.Chat("a", root, here),
                        new AdeDebugStops.Chat("b", tmp.resolve("other"), elsewhere)),
                paused::add));
        try {
            FakeDebugAdapter.Session session = start("bridge:2");
            session.stop(1, "breakpoint");
            await("the card", () -> here.entries().stream().anyMatch(e -> e instanceof TranscriptEvent.Paused));
            TranscriptEvent.Paused card = FxTestSupport.callOnFx(() -> here.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.Paused)
                    .map(e -> (TranscriptEvent.Paused) e)
                    .findFirst()
                    .orElseThrow());
            assertEquals("shelf.py:2", card.where());
            assertEquals("total", card.method());
            assertEquals("breakpoint", card.reason());
            assertEquals("Paused at shelf.py:2", card.logLine(), "decision 12: the log keeps a plain line");
            assertTrue(
                    FxTestSupport.callOnFx(() -> elsewhere.entries().isEmpty()), "a chat in another folder gets none");
            assertEquals(Set.of("a"), FxTestSupport.callOnFx(stops::paused), "the sidebar marks the chat");
            assertEquals(
                    root.resolve("shelf.py") + ":2",
                    FxTestSupport.callOnFx(() -> AdeDebugStops.card(
                                    services.debuggerIfBuilt().focused(), tmp.resolve("other")))
                            .where(),
                    "a file outside the folder: its whole path");
            FxTestSupport.runOnFx(() -> services.debuggerIfBuilt().focused().resume());
            session.awaitRequest("continue");
            await(
                    "one card per stop",
                    () -> here.entries().stream()
                                    .filter(e -> e instanceof TranscriptEvent.Paused)
                                    .count()
                            == 1);
            await("the mark goes once it runs", () -> stops.paused().isEmpty());

            session.frames = List.of(FakeDebugAdapter.Session.frame(9, "<native>", null, 0));
            session.stop(1, "pause");
            await(
                    "a card for the new stop",
                    () -> here.entries().stream()
                                    .filter(e -> e instanceof TranscriptEvent.Paused)
                                    .count()
                            == 2);
            TranscriptEvent.Paused noSource =
                    FxTestSupport.callOnFx(() -> (TranscriptEvent.Paused) here.entries().stream()
                            .filter(e -> e instanceof TranscriptEvent.Paused)
                            .reduce((a, b) -> b)
                            .orElseThrow());
            assertEquals("<native>", noSource.where(), "no source: the frame's name");
            assertEquals(tr("ade.debug.logLineNoFile", "<native>"), noSource.logLine());

            String logged = String.valueOf(com.editora.session.TranscriptLog.line(card, s -> s));
            assertTrue(logged.contains("\"type\":\"line\"") && logged.contains("Paused at shelf.py:2"), logged);
        } finally {
            FxTestSupport.runOnFx(stops::dispose);
        }
    }

    @Test
    void anIdeWindowsSessionIsMirroredAndItsControlsGoToTheWindow() throws Exception {
        host.ideWindow = true;
        host.windowState = new McpBridge.DebugState(
                "SUSPENDED",
                List.of(new McpBridge.Frame(1, "main", root.resolve("App.java").toString(), 9, 1)),
                1,
                List.of());
        AdePanes panes = panes();
        FxTestSupport.runOnFx(() -> {
            panes.follow(new TranscriptModel(), root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        assertEquals(
                "Debugging in the IDE window: paused in main, App.java:9. Continue, the steps and Stop act on its session.",
                FxTestSupport.callOnFx(pane::statusText));
        assertTrue(FxTestSupport.callOnFx(pane::stepOver));
        assertTrue(FxTestSupport.callOnFx(pane::stopSession));
        assertEquals(List.of("over", "stop"), host.windowActions, "forwarded to the window's commands (decision 3)");
        assertNull(services.debuggerIfBuilt(), "the window's session builds nothing here");
    }

    @Test
    void askTheAgentDraftsTheStopAndSendsNothing() throws Exception {
        AdePanes panes = panes();
        List<String> drafted = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> {
            panes.setAskAgent(drafted::add);
            panes.follow(new TranscriptModel(), root);
            panes.show("debug");
        });
        AdeDebugPane pane = (AdeDebugPane) FxTestSupport.callOnFx(() -> panes.pane("debug"));
        assertFalse(FxTestSupport.callOnFx(pane::askAgent), "nothing to ask about with no stop");
        FakeDebugAdapter.Session session = start("bridge:3");
        session.stop(1, "breakpoint");
        await("the stop", () -> pane.frames().getItems().size() == 2);
        await(
                "its variables",
                () -> services.debuggerIfBuilt()
                                .focused()
                                .snapshot(10)
                                .variables()
                                .size()
                        > 1);
        assertTrue(FxTestSupport.callOnFx(pane::askAgent));
        assertEquals(1, drafted.size());
        String prompt = drafted.get(0);
        assertTrue(prompt.startsWith("The debugger paused here."), prompt);
        assertTrue(prompt.contains("Paused in total at shelf.py:2"), "paths relative to the folder: " + prompt);
        assertTrue(prompt.contains("count"), prompt);
        assertFalse(session.requests.contains("evaluate"), "drafting runs nothing in the program");
    }
}
