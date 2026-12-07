package com.editora.ui;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import com.editora.build.BuildTool;
import com.editora.config.Breakpoint;
import com.editora.config.MemberBreakpoint;
import com.editora.config.RunCompound;
import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.ExceptionFilterCatalog;
import com.editora.dap.ExitCodeWrappers;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorFx;
import com.editora.editor.debug.BreakpointManager;
import com.editora.i18n.Messages;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.run.BuildBeforeLaunch;
import com.editora.run.StackTraceLinks;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.debug.BreakpointNotVerifiedReason;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Debug commands as the user reaches them — Debug, Debug Main Class, a saved configuration, Attach,
 * Restart, Run to Cursor, Jump to Line, the panel's buttons — against a fake jdtls and a scripted adapter:
 * what each one starts, and what the status bar says when it starts nothing. Also what happens to stored
 * breakpoints when a file is renamed or another window rewrites them.
 */
// The debugger's scans, merge and apply texts are worked out off the FX thread (PERF-01): here in place, so
// each lands before the command returns. HandlersDebugOffFxThreadFxTest runs them where the app does.
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
@Tag("fx")
class DebugCoordinatorCommandsFxTest {

    private static final String SOURCE = "package demo;\npublic class Args {\n  int a;\n  int b;\n  int c;\n}\n";

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path project;

    @TempDir
    Path loose;

    /** Status-bar messages, debug-state segments and tool-window availability, in order. */
    private final List<String> log = new ArrayList<>();

    private final List<EditorBuffer> buffers = new ArrayList<>();
    private EditorBuffer active;
    private LspManager lspManager;
    private DapManager dap;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private List<FakeLanguageServer> fakes;
    private final Map<String, Object> replies = new ConcurrentHashMap<>();
    private final List<String> commands = new CopyOnWriteArrayList<>();
    private final Map<String, List<Breakpoint>> store = new LinkedHashMap<>();
    /** The project's method breakpoints and field watchpoints, as the Ops keeps them. */
    private final List<MemberBreakpoint> members = new CopyOnWriteArrayList<>();

    /** The web addresses the window was asked to open in the browser. */
    private final List<String> opened = new CopyOnWriteArrayList<>();

    private final List<String> edited = new ArrayList<>();
    private final List<String> stored = new ArrayList<>();
    private volatile boolean saveOk = true;
    private volatile String promptAnswer;
    private volatile String promptInitial;
    private int settingsSaves;
    private OverlayHost overlay;
    private StackPane sceneRoot;
    private int saves;
    /** The files Debug saved, in order. */
    private final List<Path> savedFiles = new ArrayList<>();
    /** This window's saved run configurations, as the Ops hands them to Debug. */
    private final List<RunConfiguration> configs = new ArrayList<>();
    /** This window's project folder (null: the project root of the pom-backed fixture is not a window's). */
    private Path windowProject;

    private final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void setStatus(String message) {
            record("status:" + message);
        }

        @Override
        public void openExternalUrl(String url) {
            opened.add(url);
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            promptInitial = initial;
            String answer = promptAnswer;
            if (answer != null) {
                onAccept.accept(answer);
            }
        }

        @Override
        public OverlayHost overlayHost() {
            return overlay;
        }

        @Override
        public void requestSave() {
            settingsSaves++;
        }
    }

    /** The build tool command the Ops hands out (null: the tool's own name). */
    private volatile List<String> buildCommand;

    /** The user declines every workspace-trust prompt: {@link Ops#buildExecutable} answers null. */
    private volatile boolean refuseTrust;

    /** Which tool's gate was asked, from which folder ({@code lein@proj}). */
    private final List<String> trustAsked = new CopyOnWriteArrayList<>();

    /** Saves held back, answered when the test says (null: answered at once, as before). */
    private List<Runnable> heldSaves;

    private final class Ops implements DebugCoordinator.Ops {
        @Override
        public void saveThen(EditorBuffer buffer, Consumer<Boolean> then) {
            if (heldSaves != null) {
                heldSaves.add(() -> then.accept(saveBuffer(buffer)));
            } else {
                then.accept(saveBuffer(buffer));
            }
        }

        @Override
        public List<String> buildExecutable(BuildTool tool, Path root) {
            trustAsked.add(tool.id() + "@" + root.getFileName());
            if (refuseTrust) {
                return null; // the user declined the tasks tree's workspace-trust prompt
            }
            List<String> given = buildCommand;
            return given != null ? given : List.of(tool.commandExample());
        }

        @Override
        public void openToolWindow() {}

        @Override
        public void editConfiguration(String name) {
            edited.add(name);
        }

        @Override
        public void toggleToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {
            record("available:" + available);
        }

        @Override
        public void setStatusDebug(String text) {
            record("state:" + text);
        }

        @Override
        public void setStatusDebugLoading(boolean loading) {}

        @Override
        public boolean saveBuffer(EditorBuffer buffer) {
            saves++;
            savedFiles.add(buffer.getPath());
            if (saveOk) {
                buffer.markClean(); // as a real save leaves it: Debug goes on once the saved file is clean
            }
            return saveOk;
        }

        @Override
        public List<RunConfiguration> runConfigurations() {
            return List.copyOf(configs);
        }

        @Override
        public Path projectRoot() {
            return windowProject;
        }

        @Override
        public String programArgs(Path path) {
            return path.getFileName().toString().equals("Args.java") ? "--from-file-store" : "";
        }

        @Override
        public void openLink(StackTraceLinks.Link link) {}

        @Override
        public void openPath(Path file) {}

        @Override
        public EditorBuffer bufferForPath(Path file) {
            return buffers.stream()
                    .filter(b -> file.equals(b.getPath()))
                    .findFirst()
                    .orElse(null);
        }

        @Override
        public List<String> debugWatches() {
            return List.of();
        }

        @Override
        public List<String> debugAttachTargets() {
            return attachTargets == null ? List.of() : List.copyOf(attachTargets);
        }

        @Override
        public void persistDebugAttachTargets(List<String> targets) {
            if (attachTargets != null) {
                attachTargets.clear();
                attachTargets.addAll(targets);
            }
        }

        @Override
        public void persistDebugWatches(List<String> watches) {}

        @Override
        public Map<String, List<Breakpoint>> breakpointMap() {
            return store;
        }

        @Override
        public List<MemberBreakpoint> memberBreakpoints() {
            return List.copyOf(members);
        }

        @Override
        public void persistMemberBreakpoints(List<MemberBreakpoint> breakpoints) {
            members.clear();
            members.addAll(breakpoints);
        }

        @Override
        public void saveBreakpoints() {}

        @Override
        public void breakpointsStored(Map<String, ?> bucket, String fileKey) {
            stored.add(String.valueOf(fileKey));
        }
    }

    private Host host;

    @BeforeEach
    void setUp() throws Exception {
        // Debug's and Run's plans read in place: these tests read what a command said as soon as it returns.
        // ProcessesOffFxThreadFxTest and DebugProgramConsoleFxTest drive the real planner threads.
        DebugPlanning.planner = (name, task) -> task.run();
        Files.writeString(project.resolve("pom.xml"), "<project/>\n");
        adapter = FakeDebugAdapter.javaDebug();
        replies.put("vscode.java.startDebugSession", adapter.port());
        lspManager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(lspManager, LspTestHooks.caps());
        lspManager.configure(true, Map.of("java", "jdtls"));
        dap = new DapManager(lspManager);
        FxTestSupport.runOnFx(() -> {
            sceneRoot = new StackPane();
            new Scene(sceneRoot, 900, 600);
            overlay = new OverlayHost();
            overlay.install(sceneRoot);
            host = new Host();
            host.settings.setDebugSupport(true);
            // The pom.xml above marks a Maven project for routing only; nothing here can be built, so the
            // build-before-launch step (its own tests live in RunCoordinatorFlowsFxTest) stays off.
            host.settings.setBuildBeforeRun(false);
            host.settings.setLspSupport(true);
            LspCoordinator lsp = new LspCoordinator(host, lspManager, new LspOpsStub());
            lsp.setServerAvailableForTest("java", true);
            dap.configure(true, project.resolve("no-plugin-here").toString());
            dap.setServerProvidesJavaDebug(true);
            debug = new DebugCoordinator(host, dap, lspManager, lsp, new Ops());
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        DebugPlanning.planner = (name, task) -> Thread.ofVirtual().name(name).start(task);
        FxTestSupport.runOnFx(() -> {
            debug.shutdown();
            dap.shutdown();
        });
        lspManager.close(); // close, not shutdownAll: it also stops the folder watchers (inotify instances)
        adapter.close();
    }

    // --- a Map card's gutter ------------------------------------------------------

    @Test
    void aMapCardsGutterShowsAndTogglesBreakpointsInATabOrInTheStore() throws Exception {
        Path closed = project.resolve("src/Closed.java");
        Files.createDirectories(closed.getParent());
        String text = "class Closed {\n  // why\n  int a = 1;\n  int b = 2;\n}\n";
        Files.writeString(closed, text);
        String key = DebugCoordinator.key(closed);
        Path openFile = project.resolve("src/Open.java");
        EditorBuffer open = buffer(openFile, SOURCE);
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(open);
            assertTrue(debug.mapFollow.cardBreakpointsOn(closed), "a Java file with no tab");
            assertTrue(debug.mapFollow.cardBreakpointsOn(openFile), "a Java tab");
            assertFalse(
                    debug.mapFollow.cardBreakpointsOn(project.resolve("notes.txt")), "a language that does not debug");

            // A file with no tab: its stored breakpoints change, and the other windows are told.
            debug.mapFollow.toggleCardBreakpoint(closed, 2, text);
            List<Breakpoint> set = store.get(key);
            assertEquals(List.of(2), set.stream().map(Breakpoint::line).toList());
            assertEquals("  int a = 1;", set.getFirst().lineText());
            assertTrue(stored.contains(key));
            Map<Integer, MapCardGutter.Breakpoint> marks = debug.mapFollow.cardBreakpoints(closed);
            assertEquals(Set.of(2), marks.keySet());
            assertNull(marks.get(2).classes(), "a plain breakpoint");

            debug.mapFollow.toggleCardBreakpoint(closed, 1, text);
            assertTrue(log.contains("status:" + tr("status.debug.noCodeOnLine")), "a comment line has no code");
            assertEquals(1, store.get(key).size());

            // How a stored breakpoint looks: disabled, waiting for another, muted.
            store.put(
                    key,
                    new ArrayList<>(List.of(
                            Breakpoint.plain(0, "class Closed {").withId("first"),
                            Breakpoint.plain(2, "  int a = 1;").withEnabled(false),
                            Breakpoint.plain(3, "  int b = 2;").withTriggeredBy("first"))));
            marks = debug.mapFollow.cardBreakpoints(closed);
            assertEquals("disabled", marks.get(2).classes());
            assertEquals("triggered", marks.get(3).classes());
            assertFalse(marks.get(3).tooltip().isBlank(), "it says what it waits for");
            debug.breakpointMenus.toggleMuteBreakpoints();
            marks = debug.mapFollow.cardBreakpoints(closed);
            assertEquals("muted", marks.get(0).classes());
            assertEquals("disabled muted", marks.get(2).classes());
            assertTrue(marks.get(0).tooltip().startsWith(tr("debug.breakpoint.muted")));
            debug.breakpointMenus.toggleMuteBreakpoints();

            debug.mapFollow.toggleCardBreakpoint(closed, 2, text);
            assertEquals(
                    List.of(0, 3), store.get(key).stream().map(Breakpoint::line).toList(), "a second click removes it");
            store.remove(key);

            // A file with a tab: through the tab, as its gutter would.
            debug.mapFollow.toggleCardBreakpoint(openFile, 2, SOURCE);
            assertTrue(open.getBreakpointManager().isBreakpoint(2));
            assertEquals(Set.of(2), debug.mapFollow.cardBreakpoints(openFile).keySet());
            debug.mapFollow.toggleCardBreakpoint(openFile, 2, SOURCE);
            assertFalse(open.getBreakpointManager().isBreakpoint(2));

            // A tab's breakpoints as its gutter draws them, muted ones too; a line with no code gets none.
            debug.mapFollow.toggleCardBreakpoint(openFile, 3, SOURCE);
            debug.breakpointMenus.toggleMuteBreakpoints();
            assertEquals(
                    "muted", debug.mapFollow.cardBreakpoints(openFile).get(3).classes());
            debug.breakpointMenus.toggleMuteBreakpoints();
            debug.mapFollow.toggleCardBreakpoint(openFile, 6, SOURCE);
            assertFalse(open.getBreakpointManager().isBreakpoint(6), "the empty last line");
            debug.mapFollow.toggleCardBreakpoint(openFile, 3, SOURCE);

            // One that waits for a breakpoint there is none of yet is drawn as a plain one.
            store.put(
                    key,
                    new ArrayList<>(List.of(Breakpoint.plain(2, "  int a = 1;").withTriggeredBy("nobody"))));
            assertNull(debug.mapFollow.cardBreakpoints(closed).get(2).classes());
            store.remove(key);
            assertFalse(debug.mapFollow.cardBreakpointsOn(project.resolve("NOTICE")), "a file of no language");

            // Debugging off: no strip, and a click does nothing.
            host.settings.setDebugSupport(false);
            assertFalse(debug.mapFollow.cardBreakpointsOn(closed));
            debug.mapFollow.toggleCardBreakpoint(closed, 2, text);
            assertNull(store.get(key));
            host.settings.setDebugSupport(true);
        });
        assertEquals("b", MapDebugFollow.lineOf("a\r\nb\r\n", 1));
        assertEquals("", MapDebugFollow.lineOf("a\nb", 5));
        assertEquals("b", MapDebugFollow.lineOf("a\nb", 1));
    }

    // --- harness --------------------------------------------------------------------------------------

    private void record(String entry) {
        synchronized (log) {
            log.add(entry);
            log.notifyAll();
        }
    }

    /**
     * Whether {@code message} is a launch's progress line, "Building X for debugging…" or "Debugging X." (review 3,
     * C203 and choice 12): every launch says them, so the checks below look only at the other messages.
     */
    static boolean progress(String message) {
        return framed(message, "status.debug.building") || framed(message, "status.debug.sessionStartedNamed");
    }

    /** Whether {@code message} is the {@code key} message around a file name. */
    private static boolean framed(String message, String key) {
        String[] parts = Messages.tr(key, "\u0001").split("\u0001", -1);
        if (message.length() <= parts[0].length() + parts[1].length()
                || !message.startsWith(parts[0])
                || !message.endsWith(parts[1])) {
            return false;
        }
        // The test files' names have no spaces: "Debugging is unavailable for this file …" is not "Debugging X.".
        return !message.substring(parts[0].length(), message.length() - parts[1].length())
                .contains(" ");
    }

    private List<String> statuses() {
        synchronized (log) {
            return log.stream()
                    .filter(e -> e.startsWith("status:"))
                    .map(e -> e.substring("status:".length()))
                    .filter(m -> !progress(m))
                    .toList();
        }
    }

    private void clearLog() {
        synchronized (log) {
            log.clear();
        }
    }

    /** Waits on the coordinator's own reports (status bar, debug-state segment) until {@code condition}. */
    private void await(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        synchronized (log) {
            while (!condition.getAsBoolean()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new AssertionError(what + " never happened; log=" + log + " commands=" + commands);
                }
                TimeUnit.NANOSECONDS.timedWait(log, Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(50)));
            }
        }
    }

    private void awaitStatus(String message) throws InterruptedException {
        await("status '" + message + "'", () -> log.contains("status:" + message));
    }

    private void awaitState(String key) throws InterruptedException {
        String entry = "state:" + (key == null ? null : tr(key));
        await(entry, () -> !log.isEmpty() && lastState().equals(entry));
    }

    private String lastState() {
        for (int i = log.size() - 1; i >= 0; i--) {
            if (log.get(i).startsWith("state:")) {
                return log.get(i);
            }
        }
        return "";
    }

    private EditorBuffer buffer(Path file, String source) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        EditorBuffer[] made = new EditorBuffer[1];
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(source);
            // Its Run scan landed: it runs on the editors' shared pool, and Debug File waits for it (whenRunScanned),
            // so with the pool busy the launch ran after a test had read what it did, and only the configuration's
            // trust question had been asked.
            b.settleRunScanForTest();
            buffers.add(b);
            active = b;
            made[0] = b;
        });
        return made[0];
    }

    /**
     * Holds every worker of the editors' scan pool (where a tab's Run scan runs) until the returned release runs: what
     * a loaded run of many test classes does to it by chance.
     */
    private static Runnable holdEditorScanPool() throws Exception {
        Field poolField = EditorBuffer.class.getDeclaredField("HIGHLIGHT_POOL");
        poolField.setAccessible(true);
        ThreadPoolExecutor pool = (ThreadPoolExecutor) poolField.get(null);
        return EditorFx.holdPool(pool, pool.getMaximumPoolSize());
    }

    /** A saved Java tab on the fake jdtls, in front. */
    private Path open(String relative) throws Exception {
        Path file = project.resolve(relative);
        buffer(file, SOURCE);
        lspManager.openDocument(file, project, "java", SOURCE);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params.getCommand());
                return replies.get(params.getCommand());
            };
        }
        return file;
    }

    /** jdtls lists {@code classes} as the project's main classes, each in its own file under demo/. */
    private void mainClasses(String... classes) throws Exception {
        Path out = Files.createDirectories(project.resolve("target/classes"));
        replies.put("vscode.java.resolveClasspath", List.of(List.of(), List.of(out.toString())));
        List<Map<String, Object>> listed = new ArrayList<>();
        for (String cls : classes) {
            String simple = cls.substring(cls.lastIndexOf('.') + 1);
            listed.add(Map.of(
                    "mainClass",
                    cls,
                    "projectName",
                    "proj",
                    "filePath",
                    project.resolve("src/main/java/demo/" + simple + ".java").toString()));
        }
        replies.put("vscode.java.resolveMainClass", listed);
    }

    private FakeDebugAdapter.Session session(String kind) throws Exception {
        FakeDebugAdapter.Session session;
        try {
            session = adapter.awaitSession();
        } catch (AssertionError e) {
            throw new AssertionError("no debug session was started; log=" + log, e);
        }
        session.awaitRequest(kind);
        return session;
    }

    /** Waits until {@code list} has {@code size} entries, and returns its last. */
    private static <T> T awaitNth(List<T> list, int size) throws InterruptedException {
        if (!Await.holdsWithin(() -> list.size() >= size, Duration.ofSeconds(10))) {
            throw new AssertionError("only " + list.size() + " of " + size + ": " + list);
        }
        return list.get(size - 1);
    }

    /** Debug on the active file, up to a running session. */
    private FakeDebugAdapter.Session launch() throws Exception {
        FxTestSupport.runOnFx(() -> debug.debugStart());
        FakeDebugAdapter.Session session = session("launch");
        // java-debug configures a session only once its launch has created it (initialized, then the
        // breakpoints and configurationDone): a test that changes breakpoints on a "live" session starts there.
        assertTrue(session.configured.await(10, TimeUnit.SECONDS), "the adapter was configured");
        awaitState("debug.state.running");
        return session;
    }

    private void stopAt(FakeDebugAdapter.Session session, Path file, int line1) throws Exception {
        session.framePath = file.toString();
        session.frameLine = line1;
        session.stop(7, "breakpoint");
        awaitState("debug.state.suspended");
    }

    private Button button(String name) {
        return FxTestSupport.field(debug.panel(), name);
    }

    private void press(String name) throws Exception {
        Button b = button(name);
        FxTestSupport.runOnFx(() -> {
            assertFalse(b.isDisabled(), "the " + name + " button is usable in this state");
            b.fire();
        });
    }

    private static RunConfiguration config(String name, String type, String mainClass, String beforeLaunch) {
        return new RunConfiguration(
                name,
                type,
                "",
                mainClass,
                "proj",
                "one 'two three'",
                "-Dmode=test",
                "",
                "GREETING=hi",
                beforeLaunch,
                "");
    }

    // --- the launch fix pass -------------------------------------------

    /** jdtls's answers to {@code java/buildWorkspace}: publishes {@code errors} for {@code file}, then {@code status}. */
    private void buildAnswers(Path file, int status, String... errors) {
        for (FakeLanguageServer fake : fakes) {
            fake.rawHandler = raw -> {
                commands.add(raw.method());
                if (!"java/buildWorkspace".equals(raw.method())) {
                    return null;
                }
                List<Diagnostic> list = new ArrayList<>();
                for (String message : errors) {
                    var d = new Diagnostic(new Range(new Position(2, 4), new Position(2, 9)), message);
                    d.setSeverity(DiagnosticSeverity.Error);
                    list.add(d);
                }
                LspTestHooks.publishDiagnostics(
                        lspManager,
                        project.resolve("src/main/java/demo/Args.java"),
                        new PublishDiagnosticsParams(file.toUri().toString(), list));
                return status;
            };
        }
    }

    /**
     * Editora runs jdtls with autobuild off, so a project launch ran whatever was in its class folder: nothing
     * on a fresh project, the old code after an edit. Debug now builds first; compile errors are listed in the
     * console (as links to their lines) and nothing is launched.
     */
    @Test
    void aProjectIsBuiltBeforeItIsDebuggedAndCompileErrorsStopTheLaunch() throws Exception {
        Path args = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        Path other = project.resolve("src/main/java/demo/Other.java"); // not open: its errors still count
        Path outside = loose.resolve("Elsewhere.java");
        buildAnswers(other, 2, "Type mismatch: cannot convert from String to int");
        CodeArea console = FxTestSupport.field(debug.panel(), "console");

        FxTestSupport.runOnFx(() -> debug.debugStart());

        awaitStatus(tr("status.debug.buildErrors", 1));
        String shown = FxTestSupport.callOnFx(console::getText);
        String line = other + ":3: error: Type mismatch: cannot convert from String to int";
        assertTrue(shown.contains(line + "\n"), shown);
        assertTrue(StackTraceLinks.parse(line) != null, "a link to the line");
        assertTrue(shown.contains(tr("debug.console.buildFailed")), shown);
        FxTestSupport.drainFx();
        assertEquals(0, adapter.sessionCount(), "nothing was launched on the old class files");
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));

        // A build that reports errors it published nowhere still stops the launch, and says where to look.
        clearLog();
        buildAnswers(outside, 2);
        FxTestSupport.runOnFx(() -> debug.debugStart());
        awaitStatus(tr("status.debug.buildErrorsUnlisted"));
        assertEquals(0, adapter.sessionCount());

        // A clean build launches.
        buildAnswers(outside, 1);
        FakeDebugAdapter.Session session = launch();
        assertEquals("demo.Args", session.launchArgs.get("mainClass"));
        assertTrue(commands.indexOf("java/buildWorkspace") < commands.lastIndexOf("vscode.java.resolveMainClass"));
        assertEquals(args, FxTestSupport.callOnFx(dap::debugFile));
    }

    /**
     * A method breakpoint set by name and a field watchpoint set from a variable go to the session as function and
     * data breakpoints: at its start, then on every change — muting, disabling — and a local variable is no field.
     */
    @Test
    void methodBreakpointsAndFieldWatchpointsReachTheSessionAndFollowEveryChange() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        adapter.memberBreakpoints = true;
        promptAnswer = "demo.Args#run";
        FxTestSupport.runOnFx(() -> debug.memberBreakpoints().promptByName(MemberBreakpoint.Kind.METHOD, ""));
        awaitStatus(tr("status.debug.methodBreakpointAdded", "Args.run()"));
        assertEquals(List.of(MemberBreakpoint.method("demo.Args", "run")), members);

        FakeDebugAdapter.Session session = launch();
        assertEquals(List.of("demo.Args#run"), awaitNth(session.functionBreakpoints, 1), "sent at the start");
        assertEquals(List.of(), awaitNth(session.dataBreakpoints, 1));

        FxTestSupport.runOnFx(() -> debug.memberBreakpoints().watchVariable(5, "count"));
        awaitStatus(tr("status.debug.fieldWatchpointAdded", "Args.count"));
        assertEquals(List.of("demo.Args#count/WRITE"), awaitNth(session.dataBreakpoints, 2));
        FxTestSupport.runOnFx(() -> debug.memberBreakpoints().watchVariable(5, "local"));
        awaitStatus(tr("status.debug.notAField", "local"));

        FxTestSupport.runOnFx(debug.breakpointMenus::toggleMuteBreakpoints);
        assertEquals(List.of(), awaitNth(session.functionBreakpoints, 3), "muted: none");
        assertEquals(List.of(), awaitNth(session.dataBreakpoints, 3));
        FxTestSupport.runOnFx(debug.breakpointMenus::toggleMuteBreakpoints);
        assertEquals(List.of("demo.Args#run"), awaitNth(session.functionBreakpoints, 4));
        assertEquals(List.of("demo.Args#count/WRITE"), awaitNth(session.dataBreakpoints, 4));

        FxTestSupport.runOnFx(() -> debug.memberBreakpoints()
                .replace(MemberBreakpoint.method("demo.Args", "run").withEnabled(false)));
        assertEquals(List.of(), awaitNth(session.functionBreakpoints, 5), "a disabled one is not sent");
        assertEquals(2, members.size(), "but kept");

        // Debug: Breakpoints lists both, after the line breakpoints.
        List<BreakpointsPicker.Entry> listed = FxTestSupport.callOnFx(
                () -> new BreakpointsPicker(host, new Ops(), dap, () -> {}, () -> false, debug.memberBreakpoints())
                        .entries());
        assertEquals(
                List.of("Args.run()", "Args.count"),
                listed.stream().map(BreakpointsPicker::label).toList());
        assertEquals("○", BreakpointsPicker.mark(listed.get(0)), "disabled");
        assertEquals("◉", BreakpointsPicker.mark(listed.get(1)));
    }

    /** Stop while the build before a launch runs: nothing is launched once it finishes. */
    @Test
    void stopDuringTheBuildBeforeALaunchLaunchesNothing() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        CountDownLatch built = new CountDownLatch(1);
        AtomicReference<Runnable> stopNow = new AtomicReference<>();
        for (FakeLanguageServer fake : fakes) {
            fake.rawHandler = raw -> {
                stopNow.get().run(); // the user presses Stop while jdtls is still building
                built.countDown();
                return 1;
            };
        }
        stopNow.set(() -> debug.stop());

        FxTestSupport.runOnFx(() -> debug.debugStart());

        assertTrue(built.await(10, TimeUnit.SECONDS));
        FxTestSupport.drainFx();
        assertEquals(0, adapter.sessionCount());
        assertTrue(
                statuses().contains(tr("status.debug.launchCancelled")),
                statuses().toString());
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
    }

    /** Debug ▶ on a class with a saved configuration debugs that configuration, as Run ▶ runs it. */
    @Test
    void debugOnAFileUsesTheRunConfigurationOfItsClass() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        Files.writeString(
                project.resolve("src/main/java/demo/Args.java"),
                "package demo;\npublic class Args {\n    public static void main(String[] a) {}\n}\n");
        FxTestSupport.runOnFx(() -> active.setContent(
                "package demo;\npublic class Args {\n    public static void main(String[] a) {}\n}\n"));
        configs.add(config("FromConfig", "java", "demo.Args", ""));
        configs.add(config("Unrelated", "java", "demo.Other", ""));

        FakeDebugAdapter.Session session = launch();

        assertEquals("one \"two three\"", session.launchArgs.get("args"), "the configuration's arguments");
        assertEquals("-Dmode=test", session.launchArgs.get("vmArgs"));
        assertEquals(
                Map.of("GREETING", "hi"),
                ((Map<?, ?>) session.launchArgs.get("env"))
                        .entrySet().stream()
                                .filter(e -> e.getKey().equals("GREETING"))
                                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    /** Restart reads the configuration again: an edit made since the first launch applies. */
    @Test
    void restartUsesTheConfigurationAsItIsNow() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        RunConfiguration first = config("App", "java", "demo.Args", "");
        configs.add(first);
        FxTestSupport.runOnFx(() -> debug.debugConfig(first));
        FakeDebugAdapter.Session one = session("launch");
        assertEquals("one \"two three\"", one.launchArgs.get("args"));

        configs.set(
                0,
                new RunConfiguration(
                        "App", "java", "", "demo.Args", "proj", "edited", "-Dmode=test", "", "GREETING=hi", "", ""));
        FxTestSupport.runOnFx(() -> debug.restart());

        assertTrue(one.disconnected.await(10, TimeUnit.SECONDS));
        FakeDebugAdapter.Session two = session("launch");
        assertEquals("edited", two.launchArgs.get("args"));
    }

    /**
     * A compound of saved configurations debugs each in a session of its own, in order; with Stop All on, Stop in one
     * of them ends both, and a session started again for something else is no longer the compound's.
     */
    @Test
    void aCompoundDebugsItsConfigurationsSideBySideAndStopsThemTogether() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        configs.add(config("Server", "java", "demo.Args", ""));
        configs.add(config("Client", "java", "demo.Args", ""));
        FxTestSupport.runOnFx(
                () -> debug.launchJson.debugRunCompound(new RunCompound("Both", List.of("Server", "Client"), true)));
        FakeDebugAdapter.Session server = session("launch");
        FakeDebugAdapter.Session client = session("launch");
        assertEquals(2, FxTestSupport.callOnFx(() -> debug.sessions().size()), "a session each");
        List<DebugSession> both = FxTestSupport.callOnFx(() -> debug.sessions().all());
        assertTrue(
                FxTestSupport.callOnFx(() -> both.stream().allMatch(x -> x.compound != null && x.compound.holds(x))));

        FxTestSupport.runOnFx(() -> debug.inSession(both.getFirst(), debug::stop)); // Stop in the server
        assertTrue(server.disconnected.await(10, TimeUnit.SECONDS));
        assertTrue(client.disconnected.await(10, TimeUnit.SECONDS), "and the client stops with it");

        FxTestSupport.runOnFx(
                () -> debug.launchJson.debugRunCompound(new RunCompound("Missing", List.of("Server", "Gone"), false)));
        assertEquals(
                tr("status.debug.compoundMissing", "Missing", "Gone"),
                statuses().getLast(),
                "none is started");
    }

    /**
     * A compound's plans land after its loop opened every session and focused the last: each still starts the session
     * that asked for it, not the focused one (review 2026-11-17: all members launched into the last session).
     */
    @Test
    void aCompoundsPlansThatLandLaterEachStartTheirOwnSession() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        configs.add(config("Server", "java", "demo.Args", ""));
        configs.add(config("Client", "java", "demo.Args", ""));
        List<Runnable> held = new ArrayList<>();
        DebugPlanning.planner = (name, task) -> held.add(task); // read later, as the planner thread does
        FxTestSupport.runOnFx(
                () -> debug.launchJson.debugRunCompound(new RunCompound("Both", List.of("Server", "Client"), true)));
        DebugPlanning.planner = (name, task) -> task.run();
        FxTestSupport.runOnFx(() -> {
            while (!held.isEmpty()) {
                held.removeFirst().run();
            }
        });
        session("launch");
        session("launch");
        List<DebugSession> both = FxTestSupport.callOnFx(() -> debug.sessions().all());
        assertEquals(2, both.size());
        OnFx.until(() -> both.stream().allMatch(x -> x.dap.isActive()), "both sessions to run a program");
        assertTrue(
                FxTestSupport.callOnFx(() -> both.stream().allMatch(x -> x.dap.isActive())),
                "both sessions run a program of their own");
    }

    /**
     * A compound's members wait for an unsaved file of the project to be saved, and the saves land after the loop
     * focused the last session: each still starts its own session (review 2026-11-21: the save path had no session).
     */
    @Test
    void aCompoundsSavesThatLandLaterEachStartTheirOwnSession() throws Exception {
        open("src/main/java/demo/Args.java");
        EditorBuffer args = FxTestSupport.callOnFx(host::activeBuffer);
        FxTestSupport.runOnFx(() -> args.getFocusedArea().insertText(0, "// edited\n"));
        mainClasses("demo.Args");
        configs.add(config("Server", "java", "demo.Args", ""));
        configs.add(config("Client", "java", "demo.Args", ""));
        heldSaves = new ArrayList<>();
        FxTestSupport.runOnFx(
                () -> debug.launchJson.debugRunCompound(new RunCompound("Both", List.of("Server", "Client"), true)));
        List<Runnable> saves = heldSaves;
        heldSaves = null;
        FxTestSupport.runOnFx(() -> saves.forEach(Runnable::run));
        session("launch");
        session("launch");
        List<DebugSession> both = FxTestSupport.callOnFx(() -> debug.sessions().all());
        assertEquals(2, both.size());
        assertTrue(
                Await.holdsWithin(() -> allActive(both), Duration.ofSeconds(10)),
                "both sessions run a program of their own");
    }

    /** Whether every one of {@code sessions} runs a program, read on the FX thread. */
    private static boolean allActive(List<DebugSession> sessions) {
        try {
            return FxTestSupport.callOnFx(() -> sessions.stream().allMatch(x -> x.dap.isActive()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** F5 again while the first launch's plan is still being read: it is getting ready, not launched twice. */
    @Test
    void f5AgainWhileTheLaunchIsPlannedSaysItIsStartingAndLaunchesOnce() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        List<Runnable> held = new ArrayList<>();
        DebugPlanning.planner = (name, task) -> held.add(task); // read later, as the planner thread does
        FxTestSupport.runOnFx(() -> debug.debugStart());
        int planned = held.size();
        assertTrue(planned > 0, "the first press is planning");
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals(planned, held.size(), "the second press planned nothing");
        String said = tr("status.debug.alreadyStarting", "\u0000");
        assertTrue(
                statuses().getLast().endsWith(said.substring(said.indexOf('\u0000') + 1)),
                "it says the launch is getting ready: " + statuses().getLast());
        DebugPlanning.planner = (name, task) -> task.run();
        FxTestSupport.runOnFx(() -> {
            while (!held.isEmpty()) {
                held.removeFirst().run();
            }
        });
        session("launch");
    }

    /** The other unsaved Java files of the project are saved before a launch; other files are not. */
    @Test
    void unsavedJavaFilesOfTheProjectAreSavedBeforeDebug() throws Exception {
        EditorBuffer helper =
                buffer(project.resolve("src/main/java/demo/Helper.java"), "package demo;\nclass Helper {}\n");
        EditorBuffer notes = buffer(project.resolve("notes.txt"), "notes\n");
        EditorBuffer elsewhere = buffer(loose.resolve("Other.java"), "class Other {}\n");
        FxTestSupport.runOnFx(() -> {
            helper.getFocusedArea().insertText(0, "// edited\n");
            notes.getFocusedArea().insertText(0, "more ");
            elsewhere.getFocusedArea().insertText(0, "// edited\n");
        });
        Path args = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");

        launch();

        assertTrue(savedFiles.contains(helper.getPath()), "the project's unsaved Java file: " + savedFiles);
        assertFalse(savedFiles.contains(notes.getPath()), "not a text file: " + savedFiles);
        assertFalse(savedFiles.contains(elsewhere.getPath()), "not another project's file: " + savedFiles);
        assertFalse(savedFiles.contains(args), "the launched file was not dirty");
    }

    /** A configuration's before-launch build runs in the project root, whatever folder the program runs in. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aBeforeLaunchStepRunsInTheProjectRoot() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        Files.createDirectories(project.resolve("sub"));
        CodeArea console = FxTestSupport.field(debug.panel(), "console");
        RunConfiguration cfg = new RunConfiguration(
                "Sub", "java", "", "demo.Args", "proj", "", "", "sub", "", "sh -c 'echo at:$PWD'", "");

        FxTestSupport.runOnFx(() -> debug.debugConfig(cfg));

        FakeDebugAdapter.Session session = session("launch");
        String shown = FxTestSupport.callOnFx(console::getText);
        assertTrue(shown.contains("at:" + project.toRealPath()) || shown.contains("at:" + project), shown);
        assertEquals(project.resolve("sub").toString(), session.launchArgs.get("cwd"), "the program runs in sub");
    }

    /**
     * A plain-folder project window: a file's program runs in the project root, and Debug Main Class works
     * there too — both used to be Maven/Gradle only.
     */
    @Test
    void aPlainFolderProjectRunsInItsRootAndHasMainClasses() throws Exception {
        windowProject = loose;
        Path main = loose.resolve("app/Main.java");
        String source = "public class Main {\n    public static void main(String[] a) {}\n}\n";
        buffer(main, source);
        lspManager.openDocument(main, loose, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params.getCommand());
                return replies.get(params.getCommand());
            };
        }
        Path bin = Files.createDirectories(loose.resolve("ws/bin"));
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "Main", "projectName", "loose_1", "filePath", main.toString())));
        replies.put("vscode.java.resolveClasspath", List.of(List.of(), List.of(bin.toString())));
        replies.put("vscode.java.resolveJavaExecutable", javaExecutable());

        FakeDebugAdapter.Session first = launch();
        assertEquals(loose.toString(), first.launchArgs.get("cwd"), "the project root, not app/");

        FxTestSupport.runOnFx(() -> debug.stop());
        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS));
        clearLog();
        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClass());
        FakeDebugAdapter.Session second = session("launch");
        assertEquals("Main", second.launchArgs.get("mainClass"));
        List<?> cp = (List<?>) second.launchArgs.get("classPaths");
        assertTrue(Files.isRegularFile(Path.of(String.valueOf(cp.get(0))).resolve("Main.class")), "compiled: " + cp);
        assertFalse(
                statuses().contains(tr("status.debug.noProject")), statuses().toString());
    }

    /**
     * Review 3, A201 and choice 10: a plain folder whose jdtls build reports errors — jdtls's nested source root
     * ("The declared package … does not match the expected package") — is compiled by javac from the source root
     * its package line declares, and runs. A broken file the program does not reach does not stop it; only javac's
     * own errors do, said as a failed build.
     */
    @Test
    void aPlainFolderJdtlsCannotBuildIsCompiledWithJavacAndOnlyErrorsItReachesStopIt() throws Exception {
        windowProject = loose;
        Path util = loose.resolve("src/com/acme/util/Util.java");
        Files.createDirectories(util.getParent());
        Files.writeString(
                util,
                "package com.acme.util;\npublic class Util {\n    public static int twice(int x) { return 2 * x; }\n}\n");
        Files.writeString(loose.resolve("src/Unrelated.java"), "class Unrelated { int x = \"not an int\"; }\n");
        Path main = loose.resolve("src/com/acme/app/Main.java");
        String source = "package com.acme.app;\nimport com.acme.util.Util;\npublic class Main {\n"
                + "    public static void main(String[] a) { System.out.println(Util.twice(21)); }\n}\n";
        buffer(main, source);
        lspManager.openDocument(main, loose, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params.getCommand());
                return replies.get(params.getCommand());
            };
        }
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "Main", "projectName", "loose_1", "filePath", main.toString())));
        replies.put("vscode.java.resolveJavaExecutable", javaExecutable());
        for (FakeLanguageServer fake : fakes) { // jdtls's build: its nested source root's errors (status 2)
            fake.rawHandler = raw -> {
                if (!"java/buildWorkspace".equals(raw.method())) {
                    return null;
                }
                var d = new Diagnostic(
                        new Range(new Position(0, 0), new Position(0, 7)),
                        "The declared package \"com.acme.util\" does not match the expected package \"\"");
                d.setSeverity(DiagnosticSeverity.Error);
                LspTestHooks.publishDiagnostics(
                        lspManager,
                        main,
                        new PublishDiagnosticsParams(util.toUri().toString(), List.of(d)));
                return 2;
            };
        }

        FakeDebugAdapter.Session first = launch();

        assertEquals("com.acme.app.Main", first.launchArgs.get("mainClass"));
        Path classes = Path.of(String.valueOf(((List<?>) first.launchArgs.get("classPaths")).get(0)));
        assertTrue(
                Files.isRegularFile(classes.resolve("com/acme/util/Util.class")), "javac compiled the other package");
        assertFalse(Files.exists(classes.resolve("Unrelated.class")), "nor what the program does not reach");
        assertFalse(
                statuses().contains(tr("status.debug.buildErrors", 1)),
                statuses().toString());

        // A compile error the program reaches: javac's report, and the launch is refused as a failed build.
        FxTestSupport.runOnFx(() -> debug.stop());
        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS));
        awaitState(null);
        Files.writeString(
                util,
                "package com.acme.util;\npublic class Util {\n    public static int twice(int x) { return \"no\"; }\n}\n");
        clearLog();
        FxTestSupport.runOnFx(() -> debug.debugStart());
        awaitStatus(tr("status.debug.error", tr("status.debug.compileFailed", main.getFileName())));
        FxTestSupport.drainFx();
        CodeArea console = FxTestSupport.field(debug.panel(), "console");
        assertTrue(FxTestSupport.callOnFx(console::getText).contains("Util.java:3: error"), "javac's own report");
        Label header = FxTestSupport.field(debug.panel(), "status");
        assertEquals(tr("debugpanel.state.buildFailed"), FxTestSupport.callOnFx(header::getText));
        assertEquals(1, adapter.sessionCount(), "nothing was launched the second time");
    }

    /**
     * Review 3, A202: a Gradle launch runs on jdtls's class path (Buildship's bin/main), which only jdtls writes, while
     * {@code gradle compileJava} writes build/classes. Debug Main Class now runs jdtls's build after Gradle's compile.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in Gradle is a /bin/sh command
    void aGradleMainClassIsBuiltByJdtlsAfterGradlesCompile() throws Exception {
        Path gp = Files.createDirectories(loose.resolve("gp"));
        Files.writeString(gp.resolve("build.gradle"), "plugins { id 'application' }\n");
        Path app = gp.resolve("src/main/java/demo/App.java");
        String source = "package demo;\npublic class App {\n    public static void main(String[] a) {}\n}\n";
        buffer(app, source);
        lspManager.openDocument(app, gp, "java", source);
        Path ran = loose.resolve("gradle-ran.txt");
        buildCommand = List.of("/bin/sh", "-c", "printf '%s' \"$*\" > '" + ran + "'", "gradle");
        FxTestSupport.runOnFx(() -> host.settings.setBuildBeforeRun(true));
        List<Boolean> gradleFirst = new CopyOnWriteArrayList<>();
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params.getCommand());
                return replies.get(params.getCommand());
            };
            fake.rawHandler = raw -> {
                if ("java/buildWorkspace".equals(raw.method())) {
                    gradleFirst.add(Files.exists(ran));
                    return 1;
                }
                return null;
            };
        }
        Path bin = Files.createDirectories(gp.resolve("bin/main"));
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "demo.App", "projectName", "gp", "filePath", app.toString())));
        replies.put("vscode.java.resolveClasspath", List.of(List.of(), List.of(bin.toString())));
        replies.put("vscode.java.resolveJavaExecutable", javaExecutable());

        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClass());

        FakeDebugAdapter.Session session = session("launch");
        assertEquals("demo.App", session.launchArgs.get("mainClass"));
        assertEquals(List.of(true), gradleFirst, "jdtls built once, after Gradle's compile");
        assertTrue(
                Files.readString(ran).contains("compileJava " + BuildBeforeLaunch.GRADLE_DAEMON_IDLE),
                "the 10-minute daemon");
    }

    /**
     * Debug Test / Debug via Build attach to a JVM their run started: Stop used to detach only, and the test or
     * app ran on. Every JVM of the run is attached in turn — several surefire forks each wait
     * suspended on a port of their own.
     */
    @Test
    void anAttachedTestRunIsStoppedWithItsSessionAndItsOtherJvmsAreAttachedInTurn() throws Exception {
        Path test = open("src/main/java/demo/Args.java");
        List<String> owner = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> debug.attach.attachToPort(test, "localhost", 41001, () -> owner.add("stopped")));
        FakeDebugAdapter.Session first = session("attach");
        awaitState("debug.state.running");

        clearLog();
        FxTestSupport.runOnFx(() -> debug.attach.attachToPort(test, "localhost", 41002, () -> owner.add("stopped")));
        assertEquals(List.of(tr("status.debug.attachQueued", 41002)), statuses(), "the second fork waits its turn");
        assertEquals(1, adapter.sessionCount());

        first.terminate(); // the first fork's test finished
        FakeDebugAdapter.Session second = session("attach");
        assertEquals(41002.0, ((Number) second.launchArgs.get("port")).doubleValue());
        awaitState("debug.state.running");

        FxTestSupport.runOnFx(() -> debug.stop());
        assertTrue(second.disconnected.await(10, TimeUnit.SECONDS));
        assertEquals(List.of("stopped"), owner, "Stop ends the run that owns the JVM, once");
    }

    /** Each missing piece of Java debugging says what to do about it. */
    @Test
    void unavailableJavaDebuggingSaysWhichPieceIsMissing() throws Exception {
        open("src/main/java/demo/Args.java");
        FxTestSupport.runOnFx(() -> host.settings.setLspSupport(false));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        FxTestSupport.runOnFx(() -> host.settings.setLspSupport(true));
        FxTestSupport.runOnFx(
                () -> dap.configure(true, project.resolve("no-plugin-here").toString()));
        FxTestSupport.runOnFx(() -> dap.setServerProvidesJavaDebug(false));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals(List.of(tr("status.debug.javaNeedsLsp"), tr("status.debug.javaDebugMissing")), statuses());
        assertEquals(0, adapter.sessionCount());
    }

    private static String javaExecutable() {
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java")
                .toString();
    }

    // --- Debug (the active file) ------------------------------------------------------------------------

    /** One "unavailable" message covered Python debugging switched off and debugpy missing alike. */
    @Test
    void aPythonFileThatCannotBeDebuggedSaysWhy() throws Exception {
        buffer(loose.resolve("app.py"), "print(1)\n");
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals(List.of(tr("status.debug.debugpyMissing", "python3")), statuses());

        clearLog();
        FxTestSupport.runOnFx(() -> {
            host.settings.setPythonDebugEnabled(false);
            debug.debugStart();
            host.settings.setPythonDebugEnabled(true);
        });
        assertEquals(List.of(tr("status.debug.pythonOff")), statuses());
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void debugOnNothingDebuggableSaysWhyAndStartsNothing() throws Exception {
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals(List.of(tr("status.debug.saveFirst")), statuses());

        clearLog();
        buffer(loose.resolve("notes.txt"), "plain text\n");
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals(List.of(tr("status.debug.unavailable")), statuses());

        clearLog();
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        saveOk = false;
        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().insertText(0, "// edited\n");
            assertTrue(active.isDirty());
            debug.debugStart();
        });
        FxTestSupport.drainFx();
        assertEquals(1, saves, "the edited file is saved first");
        assertEquals(List.of(), statuses(), "a cancelled save is its own explanation");
        assertEquals(List.of(), commands, "and nothing was launched");
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
    }

    @Test
    void debugAgainContinuesAPausedSessionAndRetargetsARunningOneToAnotherFile() throws Exception {
        Path args = open("src/main/java/demo/Args.java");
        EditorBuffer argsBuffer = active;
        mainClasses("demo.Args", "demo.Other");
        FakeDebugAdapter.Session first = launch();
        assertEquals("demo.Args", first.launchArgs.get("mainClass"));
        assertEquals("--from-file-store", first.launchArgs.get("args"), "the file's remembered program arguments");

        awaitState("debug.state.running");
        clearLog();
        FxTestSupport.runOnFx(() -> debug.debugStart()); // same file, running: nothing to continue or replace
        assertEquals(List.of(tr("status.debug.alreadyRunning", "Args.java")), statuses(), "and it says so");
        Path other = open("src/main/java/demo/Other.java");
        List<String> asked = new ArrayList<>();
        debug.fileLaunch.confirmRetarget = question -> {
            asked.add(question);
            return false; // "Cancel": a running program is not ended by a key pressed in another tab
        };
        FxTestSupport.runOnFx(() -> debug.debugStart());
        // A running session can be kept beside the new one: the question offers Debug Both.
        assertEquals(List.of(tr("dialog.debug.retargetBothQuestion", "Args.java", "Other.java")), asked);
        assertEquals(1, first.disconnected.getCount(), "declined: the running session goes on");
        debug.fileLaunch.confirmRetarget = question -> true;
        FxTestSupport.runOnFx(() -> debug.debugStart());

        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS), "the running session is replaced");
        FakeDebugAdapter.Session second = session("launch");
        assertEquals("demo.Other", second.launchArgs.get("mainClass"));
        assertEquals(2, adapter.sessionCount(), "Debug on the same file started no second session");
        assertEquals(other, FxTestSupport.callOnFx(dap::debugFile));

        awaitState("debug.state.running");
        stopAt(second, other, 3);
        FxTestSupport.runOnFx(() -> {
            active = argsBuffer; // looking at another file while paused
            debug.debugStart();
        });
        second.awaitRequest("continue");
        assertEquals(2, adapter.sessionCount(), "a paused session is continued, never replaced");
        assertEquals(1, second.disconnected.getCount());
        assertEquals(args, argsBuffer.getPath());
    }

    @Test
    void restartRepeatsTheLaunchFromTheTabAndStillWorksOnceTheTabIsClosed() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session first = launch();

        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().insertText(0, "// edited\n");
            debug.restart();
        });
        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS));
        FakeDebugAdapter.Session second = session("launch");
        assertEquals("demo.Args", second.launchArgs.get("mainClass"));
        assertEquals(1, saves, "the edited file is saved again before it is debugged again");
        awaitState("debug.state.running");

        FxTestSupport.runOnFx(() -> {
            buffers.clear(); // the tab was closed while its program runs
            active = null;
            debug.restart();
        });
        assertTrue(second.disconnected.await(10, TimeUnit.SECONDS));
        assertEquals("demo.Args", session("launch").launchArgs.get("mainClass"));
        assertEquals(1, saves, "there is no buffer left to save");
    }

    // --- Attach -----------------------------------------------------------------------------------------

    @Test
    void attachParsesHostAndPortAndRestartAttachesAgain() throws Exception {
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        assertEquals(List.of(tr("status.debug.saveFirst")), statuses());

        clearLog();
        Path file = open("src/main/java/demo/Args.java");
        promptAnswer = " not-a-port ";
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        assertEquals(List.of(tr("status.debug.badAddress", "not-a-port")), statuses());
        assertEquals(0, adapter.sessionCount());

        promptAnswer = "build.example.test:8000";
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        FakeDebugAdapter.Session first = session("attach");
        assertEquals("build.example.test", first.launchArgs.get("hostName"));
        assertEquals("8000", String.valueOf(first.launchArgs.get("port")).replace(".0", ""));
        assertEquals(file, FxTestSupport.callOnFx(dap::debugFile));
        awaitState("debug.state.running");
        assertTrue(FxTestSupport.callOnFx(debug::restartAvailable), "an attach the user made can be made again");

        FxTestSupport.runOnFx(() -> debug.restart());
        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS));
        FakeDebugAdapter.Session second = session("attach");
        assertEquals("build.example.test", second.launchArgs.get("hostName"));

        promptAnswer = "5005"; // a bare port: this machine
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        assertEquals("localhost", session("attach").launchArgs.get("hostName"));
    }

    /** The project's remembered attach addresses; null: not kept (every Attach asks). */
    private @org.jspecify.annotations.Nullable List<String> attachTargets;

    @Test
    void attachRemembersItsAddressesAndReattachUsesTheLastOne() throws Exception {
        attachTargets = new ArrayList<>();
        Path file = open("src/main/java/demo/Args.java");
        FxTestSupport.runOnFx(() -> debug.attach.debugReattach());
        assertEquals(List.of(tr("status.debug.noEarlierAttach")), statuses());

        promptAnswer = "build.example.test:8000"; // nothing remembered yet: Attach asks
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        session("attach");
        awaitState("debug.state.running");
        assertEquals(List.of("build.example.test:8000"), attachTargets);

        FxTestSupport.runOnFx(() -> debug.attach.debugReattach());
        assertEquals("build.example.test", session("attach").launchArgs.get("hostName"));
        awaitState("debug.state.running");

        // With an address remembered, Attach offers it first and "Another address…" last.
        promptAnswer = "localhost:5006";
        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        answerPicker(1, KeyCode.ENTER);
        assertEquals(
                "5006", String.valueOf(session("attach").launchArgs.get("port")).replace(".0", ""));
        awaitState("debug.state.running");
        assertEquals(List.of("localhost:5006", "build.example.test:8000"), attachTargets, "most recent first");

        FxTestSupport.runOnFx(() -> debug.attach.debugAttach());
        answerPicker(1, KeyCode.ENTER); // the earlier one
        assertEquals("build.example.test", session("attach").launchArgs.get("hostName"));
        assertEquals(List.of("build.example.test:8000", "localhost:5006"), attachTargets);
        assertEquals(file, FxTestSupport.callOnFx(dap::debugFile));
    }

    @Test
    void anAttachAddressIsRememberedOnceMostRecentFirstAndAtMostEight() {
        List<String> eight = List.of("a:1", "b:2", "c:3", "d:4", "e:5", "f:6", "g:7", "h:8");
        assertEquals(
                List.of("c:3", "a:1", "b:2", "d:4", "e:5", "f:6", "g:7", "h:8"),
                DebugAttach.rememberAttachTarget(eight, "c:3"));
        List<String> nine = DebugAttach.rememberAttachTarget(eight, "i:9");
        assertEquals(DebugAttach.MAX_ATTACH_TARGETS, nine.size());
        assertEquals("i:9", nine.get(0));
        assertFalse(nine.contains("h:8"), "the oldest one goes");
        assertEquals(List.of("x:1"), DebugAttach.rememberAttachTarget(List.of("X:1"), "x:1"));
    }

    @Test
    void attachAndTheOtherCommandsSayWhenDebuggingIsNotAvailable() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FxTestSupport.runOnFx(() -> {
            dap.setServerProvidesJavaDebug(false); // jdtls came up without java-debug
            promptAnswer = "5005";
            debug.attach.debugAttach();
            debug.javaLaunch.debugMainClass();
            debug.debugConfig(config("App", "java", "demo.Args", ""));
            debug.attach.attachToPort(active.getPath(), "localhost", 5005);
            debug.debugStart();
        });
        FxTestSupport.drainFx();

        String unavailable = tr("status.debug.javaDebugMissing"); // the missing piece, from every entry (A7)
        assertEquals(List.of(unavailable, unavailable, unavailable, unavailable, unavailable), statuses());
        assertEquals(0, adapter.sessionCount());

        clearLog();
        FxTestSupport.runOnFx(() -> {
            host.settings.setDebugSupport(false);
            debug.ifDebug(() -> record("status:ran"));
            host.settings.setDebugSupport(true);
            debug.ifDebug(() -> record("status:ran"));
        });
        assertEquals(List.of(tr("statusbar.tip.debugDisabled"), "ran"), statuses());
    }

    @Test
    void aJdtlsThatLosesItsDebugCommandsTakesTheDebugWindowAway() throws Exception {
        open("src/main/java/demo/Args.java");
        FxTestSupport.runOnFx(() -> debug.applyGating());
        await("the window to be offered", () -> log.contains("available:true"));
        assertTrue(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor("java")));

        clearLog();
        FxTestSupport.runOnFx(() -> {
            debug.refreshJavaDebugAvailability(); // the fake jdtls advertises no java-debug command
            debug.refreshJavaDebugAvailability(); // nothing changed the second time: no second re-gate
        });

        assertFalse(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor("java")));
        assertFalse(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor("ruby")));
        assertFalse(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor("javascript")));
        assertFalse(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor(null)));
        synchronized (log) {
            assertEquals(1, log.stream().filter(e -> e.startsWith("available:")).count(), log.toString());
        }
    }

    // --- Debug Main Class -------------------------------------------------------------------------------

    @Test
    void debugMainClassNeedsAJavaFileOfAProjectWithAMainClass() throws Exception {
        buffer(loose.resolve("notes.txt"), "plain text\n");
        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClass());
        assertEquals(List.of(tr("status.debug.needJavaFile")), statuses());

        clearLog();
        buffer(loose.resolve("Loose.java"), "public class Loose {}\n");
        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClass());
        assertEquals(List.of(tr("status.debug.noProject")), statuses());

        clearLog();
        open("src/main/java/demo/Args.java");
        replies.put("vscode.java.resolveMainClass", List.of());
        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClass());
        awaitStatus(tr("status.debug.noMainClass"));

        clearLog();
        mainClasses("demo.Args", "demo.Other");
        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClassNamed("demo.Missing"));
        awaitStatus(tr("status.debug.noMainClass"));
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void debugMainClassLaunchesTheProjectsOnlyMainClassFromAnyOfItsFiles() throws Exception {
        open("src/main/java/demo/Helper.java");
        mainClasses("demo.Args");
        saveOk = true;

        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().insertText(0, "// edited\n");
            debug.javaLaunch.debugMainClass();
        });

        FakeDebugAdapter.Session session = session("launch");
        assertEquals("demo.Args", session.launchArgs.get("mainClass"));
        assertEquals(project.toString(), session.launchArgs.get("cwd"));
        assertEquals(
                "--from-file-store", session.launchArgs.get("args"), "the arguments kept for the class's own file");
        assertEquals(1, saves);
        assertEquals(List.of(), statuses());
        awaitState("debug.state.running");

        FxTestSupport.runOnFx(() -> debug.restart());
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
        assertEquals("demo.Args", session("launch").launchArgs.get("mainClass"), "Restart debugs the same class");
    }

    // --- a saved configuration --------------------------------------------------------------------------

    /**
     * Debug on a Clojure file of a Leiningen project, or on its configuration, starts {@code lein}, which evaluates
     * {@code project.clj}: Leiningen's workspace-trust gate asks first, as Run does, and "no" starts nothing.
     */
    @Test
    void aDeclinedTrustDebugsNoClojureFileOrConfigurationOfALeiningenProject() throws Exception {
        windowProject = project;
        Files.writeString(project.resolve("project.clj"), "(defproject demo \"0.1.0\")\n");
        // The editors' scan pool busy, as in a loaded run of many classes: the new tab's Run scan waits behind other
        // work, and Debug File waits for that scan (whenRunScanned) unless the tab was made with it landed.
        Runnable release = holdEditorScanPool();
        try {
            buffer(project.resolve("src/demo/core.clj"), "(ns demo.core)\n\n(defn -main [& args]\n  (println args))\n");
            refuseTrust = true;

            FxTestSupport.runOnFx(debug::debugStart);
            FxTestSupport.runOnFx(() -> debug.debugConfig(
                    new RunConfiguration("Lein", "clojure", "src/demo/core.clj", "", "", "", "", "", "", "", "")));
            FxTestSupport.drainFx();
        } finally {
            release.run();
        }

        String lein = "lein@" + project.getFileName();
        assertEquals(List.of(lein, lein), trustAsked);
        assertEquals(List.of(), statuses(), "the gate itself says why");
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void aConfigurationThatCannotBeDebuggedSaysWhatIsMissing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            debug.debugConfig(config("Script", "python", "", ""));
            debug.debugConfig(config("Blank", "java", " ", ""));
            debug.debugConfig(config("File", "java", "src/main/java/demo/Args.java", ""));
            debug.debugConfig(config("NoTab", "java", "demo.Args", ""));
        });
        assertEquals(
                List.of(
                        tr("status.run.configNeedsTarget", "Script"),
                        tr("status.run.configNeedsMainClass", "Blank"),
                        tr("status.run.mainClassIsAFile", "src/main/java/demo/Args.java"),
                        tr("status.run.configNeedsJavaFile")),
                statuses());
        assertEquals(
                List.of("Script", "Blank", "File"), edited, "the form is opened at the configuration to put right");

        clearLog();
        buffer(loose.resolve("Loose.java"), "public class Loose {}\n");
        FxTestSupport.runOnFx(() -> debug.debugConfig(config("Loose", "java", "Loose", "")));
        assertEquals(List.of(tr("status.debug.noProject")), statuses());

        clearLog();
        buffers.clear();
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Other");
        FxTestSupport.runOnFx(() -> debug.debugConfig(config("Gone", "java", "demo.Args", "")));
        awaitStatus(tr("status.debug.configClassNotFound", "Gone", "demo.Args")); // names what is missing
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void aConfigurationIsDebuggedWithItsArgumentsEnvironmentAndWorkingDirectory() throws Exception {
        open("src/main/java/demo/Helper.java");
        mainClasses("demo.Args", "demo.Other");
        Path work = Files.createDirectories(project.resolve("work"));
        RunConfiguration cfg = new RunConfiguration(
                "App",
                "java",
                "",
                "demo.Other",
                "proj",
                "one 'two three'",
                "-Dmode=test",
                work.toString(),
                "GREETING=hi",
                "",
                "");

        FxTestSupport.runOnFx(() -> debug.debugConfig(cfg));

        FakeDebugAdapter.Session session = session("launch");
        assertEquals("demo.Other", session.launchArgs.get("mainClass"));
        assertEquals(work.toString(), session.launchArgs.get("cwd"));
        assertEquals("-Dmode=test", session.launchArgs.get("vmArgs"));
        assertEquals(Map.of("GREETING", "hi"), session.launchArgs.get("env"));
        assertTrue(String.valueOf(session.launchArgs.get("args")).startsWith("one "), session.launchArgs.toString());
        assertEquals(List.of(), statuses());
        awaitState("debug.state.running");

        FxTestSupport.runOnFx(() -> debug.restart());
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
        assertEquals("demo.Other", session("launch").launchArgs.get("mainClass"), "Restart debugs the configuration");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the before-launch step is a /bin/sh command
    void aBeforeLaunchBuildIsShownInTheConsoleAndGatesTheSession() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        CodeArea console = FxTestSupport.field(debug.panel(), "console");

        FxTestSupport.runOnFx(() -> debug.debugConfig(
                config("Built", "java", "demo.Args", "sh -c 'echo compiling; echo \"1 warning\" >&2'")));

        FakeDebugAdapter.Session session = session("launch");
        assertEquals("demo.Args", session.launchArgs.get("mainClass"));
        awaitState("debug.state.running");
        String shown = FxTestSupport.callOnFx(console::getText);
        assertTrue(shown.contains("$ sh -c echo compiling; echo \"1 warning\" >&2\n"), shown);
        assertTrue(shown.contains("compiling\n") && shown.contains("1 warning\n"), shown);
        assertTrue(
                statuses().contains(tr("status.run.beforeLaunch", "Built")),
                statuses().toString());

        // A build that fails is not followed by a session on the previous class files.
        FxTestSupport.runOnFx(() -> debug.stop());
        awaitState(null);
        clearLog();
        FxTestSupport.runOnFx(() -> debug.debugConfig(
                config("Broken", "java", "demo.Args", "sh -c 'echo \"Args.java:3: error\"; exit 3'")));
        awaitStatus(tr("status.run.beforeLaunchFailed", "Broken", "Args.java:3: error"));
        FxTestSupport.drainFx();
        assertEquals(1, adapter.sessionCount(), "no session followed the failed build");
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));

        // One that cannot even be started says so in the console as well.
        clearLog();
        String missing = project.resolve("no-such-build-tool").toString();
        FxTestSupport.runOnFx(() -> debug.debugConfig(config("Missing", "java", "demo.Args", missing)));
        await(
                "the failure",
                () -> log.stream()
                        .anyMatch(e -> e.startsWith("status:")
                                && !e.equals("status:" + tr("status.run.beforeLaunch", "Missing"))));
        assertEquals(1, adapter.sessionCount());
        assertTrue(FxTestSupport.callOnFx(console::getText).contains("$ " + missing + "\n"));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the before-launch step is a /bin/sh command
    void stopEndsABeforeLaunchBuildAndASecondLaunchIsRefusedWhileItRuns() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        Button stop = button("stop");

        FxTestSupport.runOnFx(() -> debug.debugConfig(config("Slow", "java", "demo.Args", "sh -c 'exec sleep 300'")));
        awaitStatus(tr("status.run.beforeLaunch", "Slow"));
        assertTrue(FxTestSupport.callOnFx(debug::sessionLive), "a build in progress counts as a live session");

        FxTestSupport.runOnFx(() -> debug.debugConfig(config("Again", "java", "demo.Args", "sh -c 'exit 0'")));
        awaitStatus(tr("status.run.busy"));

        FxTestSupport.runOnFx(() -> {
            assertFalse(stop.isDisabled(), "Stop is usable while the build runs");
            stop.fire();
        });
        awaitStatus(tr("status.run.beforeLaunchStopped", "Slow"));
        FxTestSupport.drainFx();
        assertEquals(0, adapter.sessionCount(), "the launch the build was gating did not happen");
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
    }

    // --- controls while a session is live ---------------------------------------------------------------

    @Test
    void thePanelsButtonsDriveTheSession() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();

        press("pause");
        session.awaitRequest("pauseAll"); // a Java session: the whole program
        stopAt(session, file, 3);

        press("stepOver");
        session.awaitRequest("next");
        awaitState("debug.state.running");
        stopAt(session, file, 4);
        press("stepInto");
        session.awaitRequest("stepIn");
        awaitState("debug.state.running");
        stopAt(session, file, 4);
        press("stepOut");
        session.awaitRequest("stepOut");
        awaitState("debug.state.running");
        stopAt(session, file, 5);

        press("start"); // paused: the green button continues
        session.awaitRequest("continue");
        awaitState("debug.state.running");
        assertEquals(1, adapter.sessionCount());

        press("stop");
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
        awaitState(null);
    }

    @Test
    void runToCursorUsesTheCaretLineOfTheFileInFront() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();

        FxTestSupport.runOnFx(() -> debug.debugRunToCursor()); // running: nothing is paused to run from
        stopAt(session, file, 3);
        assertEquals(0, session.breakpoints.size());

        FxTestSupport.runOnFx(() -> active.getFocusedArea().moveTo(4, 0));
        press("runToCursor");
        session.awaitRequest("setBreakpoints");
        session.awaitRequest("continue");
        assertEquals(file.toString(), session.breakpoints.get(0).getSource().getPath());
        assertEquals(5, session.breakpoints.get(0).getBreakpoints()[0].getLine(), "the caret's line, 1-based");
    }

    @Test
    void jumpToLineIsRefusedWithAReasonWhenTheAdapterCannotOrTheLineHasNoTarget() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session plain = launch();
        FxTestSupport.runOnFx(() -> debug.debugJumpToLine()); // running: nothing to move
        stopAt(plain, file, 3);
        assertEquals(List.of(), statuses());

        FxTestSupport.runOnFx(() -> debug.debugJumpToLine());
        assertEquals(List.of(tr("status.debug.jumpUnsupported")), statuses());

        FxTestSupport.runOnFx(() -> debug.stop());
        awaitState(null);
        clearLog();
        adapter.gotoTargets = true;
        FakeDebugAdapter.Session session = launch();
        stopAt(session, file, 3);
        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().moveTo(2, 0);
            debug.debugJumpToLine();
        });
        awaitStatus(tr("status.debug.jumpNoTarget"));
        assertEquals(3, session.gotoTargetRequests.get(0).getLine());

        session.gotoTargetsFailure = "Cannot jump out of the current function";
        FxTestSupport.runOnFx(() -> debug.debugJumpToLine());
        awaitStatus("Cannot jump out of the current function");

        session.gotoTargetsFailure = null;
        session.gotoTargetIds = List.of(9);
        FxTestSupport.runOnFx(() -> debug.debugJumpToLine());
        session.awaitRequest("goto");
        assertEquals(9, session.gotoRequests.get(0).getTargetId());
    }

    /**
     * Debug: Toggle Inline Breakpoint asks the running debugger where the caret's line can stop and puts the
     * breakpoint at the position at or before the caret, sent as a column breakpoint that stops only there; again,
     * it takes it away. With no debugger that says, a Java line is refused with how to get one.
     */
    @Test
    void anInlineBreakpointGoesWhereTheDebuggerSaysTheLineCanStop() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(active);
            active.getFocusedArea().moveTo(3, 6);
            debug.breakpointMenus.toggleInlineBreakpointAtCaret();
        });
        awaitStatus(tr("status.debug.inlineNeedsDebugger", 4));
        assertEquals(
                null, FxTestSupport.callOnFx(() -> active.getBreakpointManager().get(3)));

        clearLog();
        adapter.breakpointLocations = true;
        FakeDebugAdapter.Session session = launch();
        stopAt(session, file, 3);
        session.locationColumns = List.of(3, 7); // "  int b;": the line, and "b"
        int before = session.breakpoints.size();
        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().moveTo(3, 8); // after "b"
            debug.breakpointMenus.toggleInlineBreakpointAtCaret();
        });
        awaitStatus(tr("status.debug.inlineAdded", 4, 7));
        assertEquals(4, session.locationRequests.getFirst().getLine(), "the caret's line, 1-based");
        var bp = FxTestSupport.callOnFx(() -> active.getBreakpointManager().get(3));
        assertEquals(List.of(6), bp.columns());
        assertFalse(bp.stopsOnLine(), "only there");
        await("the column breakpoint sent", () -> {
            if (session.breakpoints.size() <= before) {
                return false;
            }
            var last = session.breakpoints.getLast().getBreakpoints();
            return last.length == 1 && last[0].getColumn() != null;
        });
        var sent = session.breakpoints.getLast().getBreakpoints();
        assertEquals(4, sent[0].getLine());
        assertEquals(7, sent[0].getColumn(), "the debugger's own column, 1-based");

        FxTestSupport.runOnFx(() -> debug.breakpointMenus.toggleInlineBreakpointAtCaret());
        awaitStatus(tr("status.debug.inlineRemoved", 4, 7));
        assertEquals(
                null, FxTestSupport.callOnFx(() -> active.getBreakpointManager().get(3)), "it stopped nowhere else");

        session.locationColumns = List.of();
        FxTestSupport.runOnFx(() -> debug.breakpointMenus.toggleInlineBreakpointAtCaret());
        awaitStatus(tr("status.debug.noInlineHere", 4));
    }

    @Test
    void exceptionBreakpointsArePickedPerFilterAndReachTheLiveSession() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();
        assertEquals(0, session.exceptionBreakpoints.size(), "java-debug has none on by default");
        var uncaught = new DapModels.ExceptionFilterOption("uncaught", "Uncaught Exceptions", false);
        assertEquals("    Uncaught Exceptions", FxTestSupport.callOnFx(() -> debug.exceptionRow("java", uncaught)));

        FxTestSupport.runOnFx(() -> debug.toggleExceptionFilter("java", "uncaught"));
        session.awaitRequest("setExceptionBreakpoints");
        assertEquals(
                List.of("uncaught"), List.of(session.exceptionBreakpoints.get(0).getFilters()));
        assertEquals("✓ Uncaught Exceptions", FxTestSupport.callOnFx(() -> debug.exceptionRow("java", uncaught)));
        FxTestSupport.runOnFx(() -> debug.toggleExceptionFilter("java", "uncaught"));
        session.awaitRequests("setExceptionBreakpoints", 2);
        assertEquals(List.of(), List.of(session.exceptionBreakpoints.get(1).getFilters()));

        assertEquals(
                List.of(
                        tr("status.debug.exceptionFilters", "Java", "Uncaught Exceptions"),
                        tr("status.debug.exceptionFiltersNone", "Java")),
                statuses());
    }

    @Test
    void theExceptionFilterOrderIsTheAdapters() {
        var options = ExceptionFilterCatalog.known("python");
        assertEquals(List.of("uncaught"), DebugCoordinator.toggledFilter(List.of(), "uncaught", options));
        assertEquals(
                List.of("raised", "uncaught"), DebugCoordinator.toggledFilter(List.of("uncaught"), "raised", options));
        assertEquals(
                List.of("raised"), DebugCoordinator.toggledFilter(List.of("raised", "uncaught"), "uncaught", options));
    }

    @Test
    void endingProgramInputWithNoProgramOfOursSaysSo() throws Exception {
        FxTestSupport.runOnFx(() -> debug.endProgramInput());

        assertEquals(List.of(tr("status.debug.noProgramInput")), statuses());
    }

    @Test
    void anAdapterErrorAndANoticeReachTheStatusBarAndTheConsole() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        CodeArea console = FxTestSupport.field(debug.panel(), "console");
        FakeDebugAdapter.Session session = launch();

        session.userNotification("ERROR", "Cannot evaluate the condition 'i =='");
        awaitStatus(tr("status.debug.error", "Cannot evaluate the condition 'i =='"));
        assertTrue(
                FxTestSupport.callOnFx(console::getText).contains("Cannot evaluate the condition 'i =='"),
                "the notice is in the console as well");

        adapter.launchFailure = "The class is not on the classpath";
        FxTestSupport.runOnFx(() -> debug.restart());
        awaitStatus(tr("status.debug.error", "launch failed: The class is not on the classpath"));
        awaitState(null);
    }

    @Test
    void aReportOfSeveralLinesGoesToTheConsoleAndItsFirstLineToTheStatusBar() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        CodeArea console = FxTestSupport.field(debug.panel(), "console");
        adapter.launchFailure = "Could not launch the program:\nError: no main method in class demo.Args";

        FxTestSupport.runOnFx(() -> debug.debugStart());

        awaitStatus(tr(
                "status.debug.error",
                tr("debug.error.detailsInConsole", "launch failed: Could not launch the program:")));
        String text = FxTestSupport.callOnFx(console::getText);
        assertTrue(text.contains("Error: no main method in class demo.Args"), text);
        assertFalse(
                statuses().stream().anyMatch(s -> s.contains("no main method")), "the detail stays off the status bar");
    }

    /**
     * DAP's error {@code showUser: false} keeps a refusal off the status bar (it goes to the Debug console), and its
     * {@code url} is offered as a link labelled {@code urlLabel} that opens in the browser; both were ignored (LSP/DAP
     * review 2026-12-06, U19).
     */
    @Test
    void anAdapterErrorsShowUserAndLinkAreHonoured() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        CodeArea console = FxTestSupport.field(debug.panel(), "console");
        adapter.launchFailure = "The adapter is still warming up";
        adapter.launchFailureBody = Map.of("error", Map.of("id", 1, "format", "warming up", "showUser", false));

        FxTestSupport.runOnFx(() -> debug.debugStart());

        Await.until(
                () -> fxTrue(() -> console.getText().contains("The adapter is still warming up")),
                "the quiet error in the console",
                Duration.ofSeconds(30));
        awaitState(null);
        assertFalse(
                statuses().stream().anyMatch(s -> s.contains("warming up")),
                "showUser false stays off the status bar: " + statuses());

        adapter.launchFailure = "No JDK found";
        adapter.launchFailureBody = Map.of(
                "error",
                Map.of(
                        "id", 2,
                        "format", "No JDK found",
                        "url", "https://example.org/jdk",
                        "urlLabel", "Install a JDK"));
        FxTestSupport.runOnFx(() -> debug.debugStart());

        awaitStatus(tr("status.debug.error", "launch failed: No JDK found"));
        Await.until(() -> fxTrue(active::isInstallBarShown), "the link banner", Duration.ofSeconds(30));
        assertTrue(
                FxTestSupport.callOnFx(console::getText)
                        .contains(tr("debug.error.link", "Install a JDK", "https://example.org/jdk")),
                "the console names the link");
        FxTestSupport.runOnFx(() -> {
            Button link = null;
            for (Node n : active.getNode().lookup(".lsp-install-bar").lookupAll(".button")) {
                if (n instanceof Button b && "Install a JDK".equals(b.getText())) {
                    link = b;
                }
            }
            assertTrue(link != null, "a button labelled as the adapter labelled the link");
            link.fire();
        });
        assertEquals(List.of("https://example.org/jdk"), opened);
        assertFalse(FxTestSupport.callOnFx(active::isInstallBarShown), "the banner goes once used");

        // Only a web address is offered.
        awaitState(null);
        adapter.launchFailure = "Bad link";
        adapter.launchFailureBody = Map.of("error", Map.of("id", 3, "format", "Bad link", "url", "file:///etc/passwd"));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        awaitStatus(tr("status.debug.error", "launch failed: Bad link"));
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(active::isInstallBarShown), "no banner for a file: address");
    }

    private static boolean fxTrue(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    // --- pickers ----------------------------------------------------------------------------------------

    /** The rows of the picker on screen, as shown. */
    private List<String> pickerRows() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Node card = sceneRoot.lookup(".command-palette");
            assertTrue(card != null, "a picker is showing");
            ListView<?> list = (ListView<?>) card.lookup(".list-view");
            return list.getItems().stream().map(String::valueOf).toList();
        });
    }

    /** Highlights row {@code index} of the picker and presses {@code key} in its field. */
    private void answerPicker(int index, KeyCode key) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Node card = sceneRoot.lookup(".command-palette");
            assertTrue(card != null, "a picker is showing");
            ((ListView<?>) card.lookup(".list-view")).getSelectionModel().select(index);
            card.lookup(".text-field")
                    .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
        });
        FxTestSupport.drainFx();
    }

    @Test
    void severalMainClassesAreOfferedAndTheChosenOneIsDebugged() throws Exception {
        open("src/main/java/demo/Helper.java");
        mainClasses("demo.Args", "demo.Other");
        CountDownLatch listed = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> {
            debug.javaLaunch.debugMainClass();
            dap.resolveMainClasses(active.getPath(), options -> listed.countDown()); // answered after the first
        });
        assertTrue(listed.await(20, TimeUnit.SECONDS), "jdtls answered");
        FxTestSupport.drainFx();

        assertEquals(2, pickerRows().size());
        answerPicker(1, KeyCode.ENTER);

        assertEquals("demo.Other", session("launch").launchArgs.get("mainClass"));
        assertEquals(List.of(), statuses());
    }

    @Test
    void anAdaptersCommandOrPathIsSetThroughThePickerAndAPrompt() throws Exception {
        String python = project.resolve("no-such-python").toString();
        host.settings.setPythonDebugCommand("python3");

        FxTestSupport.runOnFx(() -> debug.chooseAdapterPath());
        assertEquals(
                List.of(
                        "java",
                        "python",
                        "javascript",
                        "go",
                        "rust",
                        "cpp",
                        "csharp",
                        "ruby",
                        "php",
                        "bash",
                        "dart",
                        "lua",
                        "firefox",
                        "elixir",
                        "powershell"),
                pickerRows());
        promptAnswer = "  " + python + " ";
        answerPicker(1, KeyCode.ENTER);

        assertEquals("python3", promptInitial, "the prompt starts from the current value");
        assertEquals(python, host.settings.getPythonDebugCommand(), "trimmed, and stored for Python only");
        assertEquals("", host.settings.getJsDebugPath());
        assertEquals(List.of(tr("status.settingChanged", "Python", python)), statuses());
        assertEquals(1, settingsSaves);

        clearLog();
        String plugin = project.resolve("no-plugin-here").toString();
        promptAnswer = plugin;
        FxTestSupport.runOnFx(() -> debug.chooseAdapterPath());
        answerPicker(0, KeyCode.ENTER);
        assertEquals(plugin, host.settings.getJavaDebugPluginPath());
        assertEquals(List.of(tr("status.settingChanged", "Java", plugin)), statuses());

        clearLog();
        promptAnswer = "/opt/js-debug";
        FxTestSupport.runOnFx(() -> debug.chooseAdapterPath());
        answerPicker(2, KeyCode.ENTER);
        assertEquals("/opt/js-debug", host.settings.getJsDebugPath());
        assertEquals(List.of(tr("status.settingChanged", "JavaScript", "/opt/js-debug")), statuses());

        clearLog();
        FxTestSupport.runOnFx(() -> debug.chooseAdapterPath());
        answerPicker(1, KeyCode.ESCAPE);
        assertEquals(List.of(), statuses(), "a dismissed picker changes nothing");
        assertEquals(python, host.settings.getPythonDebugCommand());
        assertEquals(3, settingsSaves);
    }

    @Test
    void anAdapterIsTurnedOnAndOffFromThePicker() throws Exception {
        // An interpreter that does not exist: turning Python on probes for debugpy, and must start nothing.
        host.settings.setPythonDebugCommand(project.resolve("no-such-python").toString());
        host.settings.setPythonDebugEnabled(false);
        boolean javascript = host.settings.isJsDebugEnabled();

        FxTestSupport.runOnFx(() -> debug.chooseAdapterToggle());
        assertEquals(
                List.of(
                        "python",
                        "javascript",
                        "go",
                        "rust",
                        "cpp",
                        "csharp",
                        "ruby",
                        "php",
                        "bash",
                        "dart",
                        "lua",
                        "firefox",
                        "elixir",
                        "powershell"),
                pickerRows());
        answerPicker(0, KeyCode.ENTER);
        assertTrue(host.settings.isPythonDebugEnabled());
        assertEquals(javascript, host.settings.isJsDebugEnabled(), "the other adapter is left as it was");
        assertEquals(List.of(tr("status.settingToggled", "Python", tr("common.on"))), statuses());

        clearLog();
        FxTestSupport.runOnFx(() -> debug.chooseAdapterToggle());
        answerPicker(0, KeyCode.ENTER);
        assertFalse(host.settings.isPythonDebugEnabled());
        assertEquals(List.of(tr("status.settingToggled", "Python", tr("common.off"))), statuses());
        assertEquals(2, settingsSaves);
        assertFalse(FxTestSupport.callOnFx(() -> debug.debugEffectiveFor("python")), "debugpy was never found");

        clearLog();
        FxTestSupport.runOnFx(() -> debug.chooseAdapterToggle());
        answerPicker(0, KeyCode.ESCAPE);
        assertEquals(List.of(), statuses(), "a dismissed picker toggles nothing");
        assertEquals(2, settingsSaves);
    }

    // --- breakpoints by key -----------------------------------------------------------------------------

    @Test
    void aBreakpointIsToggledAtTheCaretOnlyWhereThereIsAGutterForIt() throws Exception {
        FxTestSupport.runOnFx(
                () -> debug.caretBreakpoints.toggleBreakpointAtCaret()); // no file in front: nothing to say
        assertEquals(List.of(), statuses());

        buffer(loose.resolve("notes.txt"), "plain\ntext\n");
        FxTestSupport.runOnFx(() -> debug.caretBreakpoints.toggleBreakpointAtCaret());
        assertEquals(List.of(tr("status.debug.noBreakpointsHere")), statuses());

        clearLog();
        open("src/main/java/demo/Args.java");
        EditorBuffer b = active;
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(b);
            b.getFocusedArea().moveTo(3, 0);
            debug.caretBreakpoints.toggleBreakpointAtCaret();
        });
        assertEquals(
                List.of(3),
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().snapshot().stream()
                        .map(Breakpoint::line)
                        .toList()));
        assertEquals(
                List.of(3),
                store.get(b.getPath().toString()).stream().map(Breakpoint::line).toList());

        FxTestSupport.runOnFx(() -> debug.caretBreakpoints.toggleBreakpointAtCaret());
        assertNull(store.get(b.getPath().toString()), "the last breakpoint of a file takes its entry with it");

        FxTestSupport.runOnFx(() -> {
            host.settings.setDebugSupport(false);
            debug.caretBreakpoints.toggleBreakpointAtCaret();
            debug.caretBreakpoints.editBreakpointAtCaret();
        });
        assertEquals(List.of(tr("statusbar.tip.debugDisabled"), tr("statusbar.tip.debugDisabled")), statuses());
        assertEquals(
                List.of(), FxTestSupport.callOnFx(() -> b.getBreakpointManager().snapshot()));
    }

    @Test
    void aTemporaryBreakpointIsRemovedOnceTheProgramStopsOnIt() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        EditorBuffer b = active;
        mainClasses("demo.Args");
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(b);
            b.getFocusedArea().moveTo(2, 0);
            debug.caretBreakpoints.toggleBreakpointAtCaret(); // an ordinary one on line 3
            b.getFocusedArea().moveTo(3, 0);
            debug.breakpointMenus.toggleTemporaryBreakpointAtCaret();
        });
        assertEquals(List.of(tr("status.debug.temporaryAdded", 4)), statuses());
        assertTrue(FxTestSupport.callOnFx(() -> b.getBreakpointManager().get(3).temporary()));
        assertTrue(store.get(file.toString()).stream().anyMatch(Breakpoint::temporary), "saved as temporary");

        FakeDebugAdapter.Session session = launch();
        stopAt(session, file, 3); // the ordinary breakpoint stays
        int sent = session.breakpoints.size();
        stopAt(session, file, 4);
        awaitStatus(tr("status.debug.temporaryRemoved", 4));
        assertEquals(
                List.of(2),
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().snapshot().stream()
                        .map(Breakpoint::line)
                        .toList()),
                "the temporary breakpoint is gone, the ordinary one is not");
        await("the breakpoints re-sent", () -> session.breakpoints.size() > sent);
        SetBreakpointsArguments last = session.breakpoints.get(session.breakpoints.size() - 1);
        assertEquals(1, last.getBreakpoints().length, "the live session no longer has it");
        assertEquals(3, last.getBreakpoints()[0].getLine());

        // Toggled on an ordinary breakpoint it makes that one temporary; on a temporary one it removes it.
        FxTestSupport.runOnFx(() -> {
            b.getFocusedArea().moveTo(2, 0);
            debug.breakpointMenus.toggleTemporaryBreakpointAtCaret();
        });
        assertTrue(FxTestSupport.callOnFx(() -> b.getBreakpointManager().get(2).temporary()));
        FxTestSupport.runOnFx(() -> debug.breakpointMenus.toggleTemporaryBreakpointAtCaret());
        assertFalse(FxTestSupport.callOnFx(() -> b.getBreakpointManager().isBreakpoint(2)));
    }

    @Test
    void breakpointsOfFilesWithNoTabAreArmedAtLaunchFromTheirCurrentText() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        Path closed = project.resolve("src/main/java/demo/Closed.java");
        Files.writeString(closed, "package demo;\n\nclass Closed {\n    int marked;\n}\n");
        Path gone = project.resolve("src/main/java/demo/Deleted.java");
        // Stored on line 3 (0-based 2) with its text; a line was since added above it. The other file no
        // longer exists.
        store.put(closed.toString(), new ArrayList<>(List.of(new Breakpoint(2, "", "", true, "int marked;"))));
        store.put(gone.toString(), new ArrayList<>(List.of(at(7))));

        FakeDebugAdapter.Session session = launch();
        session.awaitRequests("setBreakpoints", 2);

        Map<String, Integer> armed = new HashMap<>();
        for (var request : session.breakpoints) {
            armed.put(request.getSource().getPath(), request.getBreakpoints()[0].getLine());
        }
        assertEquals(4, armed.get(closed.toString()), "re-anchored to where its line is now (1-based)");
        assertEquals(8, armed.get(gone.toString()), "an unreadable file keeps its stored line");
    }

    @Test
    void anEditedFileIsSavedBeforeItsMainClassOrConfigurationIsDebugged() throws Exception {
        open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        saveOk = false;

        FxTestSupport.runOnFx(() -> {
            active.getFocusedArea().insertText(0, "// edited\n");
            debug.javaLaunch.debugMainClass();
            debug.debugConfig(config("App", "java", "demo.Args", ""));
        });
        FxTestSupport.drainFx();

        assertEquals(2, saves);
        assertEquals(List.of(), statuses());
        assertEquals(List.of(), commands, "a refused save launches nothing");
    }

    // --- a compact source -------------------------------------------------------------------------------

    /** A tab whose editor has found its compact {@code main}. */
    private EditorBuffer compact(Path file, String source) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        CountDownLatch scanned = new CountDownLatch(1);
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer made = new EditorBuffer();
            made.setOnRunnableChanged(scanned::countDown);
            made.setPath(file);
            made.setContent(source);
            buffers.add(made);
            active = made;
            return made;
        });
        assertTrue(scanned.await(20, TimeUnit.SECONDS), "the editor never found a main in " + file.getFileName());
        assertTrue(FxTestSupport.callOnFx(b::isCompactSource));
        return b;
    }

    @Test
    void aShebangScriptForAnOlderJavaIsNotDebugged() throws Exception {
        compact(loose.resolve("tool"), "#!/usr/bin/env -S java --source 21\nvoid main() {\n}\n");

        FxTestSupport.runOnFx(() -> debug.debugStart());

        assertEquals(List.of(tr("status.debug.needSource25", 21)), statuses());
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in compiler is a /bin/sh script
    void aCompactSourceIsCompiledWithTheSelectedJdkAndDebuggedAsTheClassNamedAfterIt() throws Exception {
        Path jdk = loose.resolve("jdk");
        Path javac = Files.createDirectories(jdk.resolve("bin")).resolve("javac");
        Files.writeString(jdk.resolve("bin").resolve("java"), ""); // a JDK that exists
        Files.writeString(javac, "#!/bin/sh\nprintf '%s\\n' \"$@\" > '" + loose.resolve("javac-args.txt") + "'\n");
        Files.setPosixFilePermissions(javac, PosixFilePermissions.fromString("rwxr-xr-x"));
        host.settings.setMavenJdkHome(jdk.toString());
        Path file = loose.resolve("Hello.java");
        compact(file, "void main() {\n    IO.println(\"hi\");\n}\n");
        lspManager.openDocument(file, loose, "java", Files.readString(file));
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> replies.get(params.getCommand());
        }

        FxTestSupport.runOnFx(() -> debug.debugStart());

        FakeDebugAdapter.Session session = session("launch");
        assertEquals("Hello", session.launchArgs.get("mainClass"));
        assertEquals(
                jdk.resolve("bin").resolve("java").toString(),
                ExitCodeWrappers.wrappedJava(session.launchArgs.get("javaExec")));
        List<String> args = Files.readAllLines(loose.resolve("javac-args.txt"));
        assertEquals(file.toString(), args.get(args.size() - 1));
        assertEquals("-g", args.get(0));

        // A shebang script goes through a copy compiled for the release it names.
        awaitState("debug.state.running");
        FxTestSupport.runOnFx(() -> debug.stop());
        awaitState(null);
        Path script = loose.resolve("tool");
        compact(script, "#!/usr/bin/env -S java --source 25\nvoid main() {\n}\n");
        lspManager.openDocument(script, loose, "java", Files.readString(script));
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> replies.get(params.getCommand());
        }
        FxTestSupport.runOnFx(() -> debug.debugStart());
        assertEquals("tool", session("launch").launchArgs.get("mainClass"));
        List<String> shebangArgs = Files.readAllLines(loose.resolve("javac-args.txt"));
        assertEquals(List.of("-g", "--release", "25"), shebangArgs.subList(0, 3));
        assertTrue(shebangArgs.get(shebangArgs.size() - 1).endsWith("tool.java"), shebangArgs.toString());
    }

    // --- what the adapter says about breakpoints, threads and frames ------------------------------------

    private static org.eclipse.lsp4j.debug.Breakpoint answer(
            Integer id, boolean verified, int line1, String message, boolean failed) {
        org.eclipse.lsp4j.debug.Breakpoint b = FakeDebugAdapter.Session.breakpoint(id, verified, line1, message);
        if (failed) {
            b.setReason(BreakpointNotVerifiedReason.FAILED);
        }
        return b;
    }

    /** A wired Java tab in front with breakpoints on the given 0-based lines. */
    private EditorBuffer withBreakpoints(String relative, int... lines) throws Exception {
        open(relative);
        EditorBuffer b = active;
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(b);
            for (int line : lines) {
                b.toggleBreakpoint(line);
            }
        });
        return b;
    }

    @Test
    void aBreakpointTheAdapterRejectsIsReportedOnceAndOneItMovesFollowsTheAdapter() throws Exception {
        EditorBuffer b = withBreakpoints("src/main/java/demo/Args.java", 1, 2);
        mainClasses("demo.Args");
        // Line 2 has no code: rejected. Line 3 is bound to the next line with code, line 5.
        adapter.sessionBreakpointAnswer = args -> List.of(
                answer(1, false, 2, "No executable code found at line 2", true), answer(2, true, 5, null, false));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");

        awaitStatus(tr("status.debug.breakpointInvalid", "Args.java:2", "No executable code found at line 2"));
        awaitStatus(tr("status.debug.breakpointMoved", 3, 5));
        assertEquals(
                List.of(1, 4),
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().snapshot().stream()
                        .map(Breakpoint::line)
                        .sorted()
                        .toList()),
                "the dot sits where the program will really stop");
        session.awaitRequests("setBreakpoints", 2); // the move re-sends the file, now at that line
        FxTestSupport.drainFx();
        synchronized (log) {
            assertEquals(
                    1,
                    log.stream().filter(e -> e.contains("No executable code")).count(),
                    "the same rejection is not repeated for every answer: " + log);
        }
        assertEquals(
                BreakpointManager.LiveState.VERIFIED,
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().live(4).state()));
    }

    @Test
    void aBreakpointRejectedWithoutAReasonGetsTheGenericOne() throws Exception {
        withBreakpoints("src/main/java/demo/Args.java", 3);
        mainClasses("demo.Args");
        adapter.sessionBreakpointAnswer = args -> List.of(answer(1, false, 4, "", true));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        adapter.awaitSession().awaitRequest("launch");

        awaitStatus(tr("status.debug.breakpointInvalid", "Args.java:4", tr("debug.breakpoint.rejected")));
    }

    @Test
    void aConditionTheAdapterCannotEvaluateIsFlaggedOnTheBreakpointThatCarriesIt() throws Exception {
        EditorBuffer b = withBreakpoints("src/main/java/demo/Args.java", 2, 3, 4);
        FxTestSupport.runOnFx(() -> {
            b.getBreakpointManager().setCondition(2, "a ==");
            b.getBreakpointManager().setLogMessage(3, "b is {b +}");
            b.getBreakpointManager().setCondition(4, "c > 1");
        });
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();
        session.awaitRequest("setBreakpoints");

        session.userNotification("ERROR", "Cannot evaluate the condition 'a =='");
        awaitStatus(tr("status.debug.error", "Cannot evaluate the condition 'a =='"));
        session.userNotification("WARNING", "Cannot format the log message 'b is {b +}'");
        awaitStatus(tr("status.debug.error", "Cannot format the log message 'b is {b +}'"));

        List<BreakpointManager.LiveState> states = FxTestSupport.callOnFx(() -> List.of(
                b.getBreakpointManager().live(2).state(),
                b.getBreakpointManager().live(3).state(),
                b.getBreakpointManager().live(4).state()));
        assertEquals(states.get(0), states.get(1), "the condition and the log message are flagged alike");
        assertFalse(states.get(0) == states.get(2), "the breakpoint whose condition is fine is left alone: " + states);
        assertTrue(
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().live(2).tooltip())
                        .contains("Cannot evaluate the condition 'a =='"),
                "hovering the breakpoint says what the adapter said");
    }

    @Test
    void aStopInCodeWithNoSourceSelectsTheFirstFrameThatHasSomeAndSaysSo() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();
        session.frames = List.of(
                FakeDebugAdapter.Session.frame(1, "Unsafe.park", null, 1),
                FakeDebugAdapter.Session.frame(2, "Object.wait", "/jdk/src/java.base/Object.java", 300),
                FakeDebugAdapter.Session.frame(3, "Args.main", file.toString(), 4));

        session.stop(7, "pause");
        awaitState("debug.state.suspended");
        awaitStatus(tr("status.debug.stoppedWithoutSource", "Unsafe.park"));
        ListView<DapModels.StackFrameInfo> stack = FxTestSupport.field(debug.panel(), "stack");
        assertEquals(2, FxTestSupport.callOnFx(() -> stack.getSelectionModel().getSelectedIndex()));

        // Picking a library frame says there is nothing to show, instead of failing to open a tab.
        clearLog();
        FxTestSupport.runOnFx(() -> stack.getSelectionModel().select(1));
        awaitStatus(tr("status.debug.noSource", "Object.wait"));
    }

    @Test
    void pickingAThreadThatIsStillRunningSaysSoAndStaysOnTheStoppedOne() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        mainClasses("demo.Args");
        FakeDebugAdapter.Session session = launch();
        session.runningThreads.add(9);
        stopAt(session, file, 3);
        ComboBox<DapModels.ThreadInfo> threads = FxTestSupport.field(debug.panel(), "threads");
        await("both threads to be listed", () -> threads.getItems().size() == 2);
        assertEquals(7, FxTestSupport.callOnFx(() -> threads.getValue().id()));

        clearLog();
        FxTestSupport.runOnFx(() -> threads.getSelectionModel().select(1)); // worker-9: not suspended
        awaitStatus(tr("status.debug.threadRunning"));
        session.awaitRequests("stackTrace", 3); // the stop, the running thread (refused), and back to 7
        session.awaitDelivered();
        FxTestSupport.drainFx();
        assertEquals(7, FxTestSupport.callOnFx(() -> threads.getValue().id()), "the selector shows the stopped thread");
        assertEquals(7, FxTestSupport.callOnFx(dap::currentThreadId), "and Step is aimed at it again");
        assertEquals(DapManager.State.SUSPENDED, FxTestSupport.callOnFx(dap::state));
    }

    @Test
    void debuggingIsOnlyEffectiveWithTheFeatureTheServerAndTheAdapterAllOn() throws Exception {
        open("src/main/java/demo/Args.java");
        FxTestSupport.runOnFx(() -> {
            assertTrue(debug.debugEffective());
            host.settings.setLspSupport(false);
            assertFalse(debug.debugEffective(), "Java debugging runs inside the language server");
            host.settings.setLspSupport(true);
            host.settings.setDebugSupport(false);
            assertFalse(debug.debugEffectiveFor("java"));
            assertFalse(debug.debugEffectiveFor("python"));
            host.settings.setDebugSupport(true);
            assertFalse(debug.debugEffectiveFor("go"), "no adapter for the language");
            assertTrue(debug.isDebuggableBuffer(active));
            assertFalse(debug.isDebuggableBuffer(null));

            active = null;
            debug.debugRunToCursor();
            debug.debugJumpToLine();
        });

        assertEquals(List.of(), statuses(), "with no file in front those two have nothing to act on");
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
    }

    @Test
    void anAttachWithNoAnchorGoesThroughTheFirstFileTheServerHas() {
        Path a = Path.of("/proj/src/A.java");
        Path b = Path.of("/proj/src/B.java");

        assertEquals(b, DebugAttach.attachRouting(null, List.of(a, b), null, b::equals));
        assertNull(DebugAttach.attachRouting(null, List.of(a, b), null, p -> false));
        assertNull(DebugAttach.attachRouting(null, List.of(), null, p -> true));
    }

    // --- stored breakpoints follow the file -------------------------------------------------------------

    private static Breakpoint at(int line) {
        return new Breakpoint(line, "", "", true, "");
    }

    @Test
    void aRenamedFileTakesItsBreakpointsAlongInTheStoreAndInTheLiveSession() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        EditorBuffer b = active;
        mainClasses("demo.Args");
        store.put(file.toString(), new ArrayList<>(List.of(at(2))));
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(b);
            debug.restoreBreakpoints(b);
            assertEquals(
                    List.of(2),
                    b.getBreakpointManager().snapshot().stream()
                            .map(Breakpoint::line)
                            .toList());
        });
        FakeDebugAdapter.Session session = launch();
        session.awaitRequest("setBreakpoints");
        assertEquals(file.toString(), session.breakpoints.get(0).getSource().getPath());

        Path renamed = file.resolveSibling("Renamed.java");
        Files.move(file, renamed);
        FxTestSupport.runOnFx(() -> {
            b.setPath(renamed);
            debug.bufferPathChanged(b, file);
            debug.bufferPathChanged(b, renamed); // the same path again: nothing to carry over
        });
        // Whether the old file is gone is asked off the FX thread (PERF-01): the breakpoints follow when it answers.
        EventuallyFx.until(
                "the breakpoints stored under the new name",
                () -> FxTestSupport.callOnFx(() -> store.get(renamed.toString())) != null);

        assertNull(store.get(file.toString()), "nothing is left under the old name");
        assertEquals(
                List.of(2),
                store.get(renamed.toString()).stream().map(Breakpoint::line).toList());
        session.awaitRequests("setBreakpoints", 3);
        assertEquals(file.toString(), session.breakpoints.get(1).getSource().getPath());
        assertEquals(0, session.breakpoints.get(1).getBreakpoints().length, "the old path is cleared at the adapter");
        assertEquals(renamed.toString(), session.breakpoints.get(2).getSource().getPath());
        assertEquals(3, session.breakpoints.get(2).getBreakpoints()[0].getLine());
    }

    @Test
    void aSaveAsCopyKeepsTheOriginalsBreakpointsWhereTheyWere() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        EditorBuffer b = active;
        store.put(file.toString(), new ArrayList<>(List.of(at(2))));
        FxTestSupport.runOnFx(() -> {
            debug.wireBuffer(b);
            debug.restoreBreakpoints(b);
        });
        Path copy = file.resolveSibling("Copy.java");
        Files.copy(file, copy);

        FxTestSupport.runOnFx(() -> {
            b.setPath(copy);
            debug.bufferPathChanged(b, file);
        });
        // Whether the original is still there is asked off the FX thread (PERF-01): wait for the copy's entry.
        EventuallyFx.until(
                "the breakpoints stored for the copy",
                () -> FxTestSupport.callOnFx(() -> store.get(copy.toString())) != null);

        assertEquals(
                List.of(2),
                store.get(file.toString()).stream().map(Breakpoint::line).toList());
        assertEquals(
                List.of(2),
                store.get(copy.toString()).stream().map(Breakpoint::line).toList());
    }

    @Test
    void breakpointsOfClosedFilesFollowARenamedFolder() throws Exception {
        Path oldDir = project.resolve("src/main/java/old");
        Path newDir = project.resolve("src/main/java/fresh");
        store.put(oldDir.resolve("A.java").toString(), new ArrayList<>(List.of(at(4))));
        store.put(project.resolve("src/main/java/keep/B.java").toString(), new ArrayList<>(List.of(at(1))));

        FxTestSupport.runOnFx(() -> {
            debug.pathRenamed(oldDir, newDir);
            debug.pathRenamed(project.resolve("src/main/java/unrelated"), project.resolve("elsewhere"));
        });

        assertEquals(
                List.of(
                        newDir.resolve("A.java").toString(),
                        project.resolve("src/main/java/keep/B.java").toString()),
                store.keySet().stream().sorted().toList());
        assertEquals(List.of("null"), stored, "the other windows are told once, for the rename that moved something");
    }

    @Test
    void breakpointsRewrittenByAnotherWindowAreShownAndSentToTheLiveSession() throws Exception {
        Path file = open("src/main/java/demo/Args.java");
        EditorBuffer b = active;
        mainClasses("demo.Args");
        FxTestSupport.runOnFx(() -> debug.wireBuffer(b));
        FakeDebugAdapter.Session session = launch();

        store.put(file.toString(), new ArrayList<>(List.of(at(1), at(3))));
        FxTestSupport.runOnFx(() -> {
            debug.breakpointsChangedElsewhere(new LinkedHashMap<String, Object>(), file.toString()); // another project
            debug.breakpointsChangedElsewhere(
                    store, project.resolve("Other.java").toString()); // another file
            assertEquals(List.of(), b.getBreakpointManager().snapshot());
            debug.breakpointsChangedElsewhere(store, file.toString());
            debug.breakpointsChangedElsewhere(store, null); // "several files": the same set again
        });

        assertEquals(
                List.of(1, 3),
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().snapshot().stream()
                        .map(Breakpoint::line)
                        .toList()));
        session.awaitRequest("setBreakpoints");
        session.awaitDelivered();
        assertEquals(1, session.breakpoints.size(), "an unchanged set is not sent twice");
        assertEquals(2, session.breakpoints.get(0).getBreakpoints().length);
    }

    @Test
    void stopWhileATestRunWaitsForItsJvmEndsThatRunInstead() throws Exception {
        // Debug Test on Maven: the build runs, the fork is not listening yet, there is no session.
        List<String> ended = new ArrayList<>();
        FxTestSupport.runOnFx(() -> debug.setPendingAttach(() -> ended.add("build stopped")));
        assertTrue(FxTestSupport.callOnFx(debug::sessionLive), "the wait counts as live: the window stays");
        assertTrue(FxTestSupport.callOnFx(() -> FxTestSupport.<Boolean>field(debug.panel(), "preparing")));

        FxTestSupport.runOnFx(() -> debug.stop());
        assertEquals(List.of("build stopped"), ended);
        assertFalse(FxTestSupport.callOnFx(debug::sessionLive));
        assertFalse(FxTestSupport.callOnFx(() -> FxTestSupport.<Boolean>field(debug.panel(), "preparing")));

        FxTestSupport.runOnFx(() -> debug.stop()); // nothing waits any more: inert
        assertEquals(List.of("build stopped"), ended);
    }

    @Test
    void closedFilesBreakpointsAreArmedAtLaunchUnlessTheStoreEntryIsUnusable() {
        Path closed = project.resolve("Closed.java");
        Map<String, List<Breakpoint>> map = new LinkedHashMap<>();
        map.put(closed.toString(), List.of(at(4), new Breakpoint(6, "", "", false, "")));
        map.put(project.resolve("Empty.java").toString(), List.of());
        map.put(project.resolve("Null.java").toString(), null);
        map.put("bad\u0000path", List.of(at(1)));
        map.put(project.resolve("Open.java").toString(), List.of(at(2)));

        var armed = DebugCoordinator.closedFileBreakpoints(
                map, Set.of(project.resolve("Open.java").toString()), p -> true, p -> null);

        assertEquals(1, armed.size());
        assertEquals(closed, armed.get(0).file());
        assertEquals(
                List.of(4),
                armed.get(0).breakpoints().stream().map(lb -> lb.line()).toList());
        assertEquals(List.of(), DebugCoordinator.closedFileBreakpoints(null, null, p -> true, p -> null));
        // A recording breakpoint in a closed file is sent recording, read or not.
        Map<String, List<Breakpoint>> recording = Map.of(closed.toString(), List.of(at(4).withRecording(true)));
        assertTrue(DebugCoordinator.closedFileBreakpoints(recording, Set.of(), p -> true, p -> null)
                .getFirst()
                .breakpoints()
                .getFirst()
                .recording());
        assertTrue(DebugCoordinator.closedFileBreakpoints(
                        recording, Set.of(), p -> true, p -> List.of("a", "b", "c", "d", "e", "f"))
                .getFirst()
                .breakpoints()
                .getFirst()
                .recording());
    }
}
