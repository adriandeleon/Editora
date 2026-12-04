package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.config.Breakpoint;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.perf.OffFx;
import com.editora.run.StackTraceLinks;
import com.editora.testkit.Await;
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
 * The Java debug commands as the window runs them — {@link DebugCoordinator} over the real {@link DapManager}
 * and {@link LspManager}, with a jdtls and a debug adapter that answer in-process — down to the request the
 * adapter receives.
 */
@Tag("fx")
class DebugJavaLaunchFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path project;

    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<EditorBuffer> buffers = new ArrayList<>();
    private EditorBuffer active;
    private LspManager lspManager;
    private DapManager dap;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private List<FakeLanguageServer> fakes;
    private final Map<String, Object> replies = new ConcurrentHashMap<>();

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
            statuses.add(message);
        }
    }

    private final class Ops implements DebugCoordinator.Ops {
        @Override
        public void openToolWindow() {}

        @Override
        public void editConfiguration(String name) {}

        @Override
        public void toggleToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public void setStatusDebug(String text) {}

        @Override
        public void setStatusDebugLoading(boolean loading) {}

        @Override
        public boolean saveBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public String programArgs(Path path) {
            return "";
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
        public void persistDebugWatches(List<String> watches) {}

        @Override
        public Map<String, List<Breakpoint>> breakpointMap() {
            return Map.of();
        }

        @Override
        public void saveBreakpoints() {}
    }

    private Host host;
    private LspCoordinator lsp;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(project.resolve("pom.xml"), "<project/>\n");
        adapter = FakeDebugAdapter.javaDebug();
        replies.put("vscode.java.startDebugSession", adapter.port());
        lspManager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(lspManager);
        lspManager.configure(true, Map.of("java", "jdtls"));
        dap = new DapManager(lspManager);
        FxTestSupport.runOnFx(() -> {
            host = new Host();
            host.settings.setDebugSupport(true);
            host.settings.setLspSupport(true);
            // The pom.xml marks a Maven project for routing only; nothing here can be built, so the
            // build-before-launch step (tested in RunCoordinatorFlowsFxTest) stays off.
            host.settings.setBuildBeforeRun(false);
            lsp = new LspCoordinator(host, lspManager, new LspOpsStub());
            lsp.setServerAvailableForTest("java", true);
            dap.configure(true, project.resolve("no-plugin-here").toString());
            dap.setServerProvidesJavaDebug(true);
            debug = new DebugCoordinator(host, dap, lspManager, lsp, new Ops());
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            debug.shutdown();
            dap.shutdown();
        });
        lspManager.close(); // close, not shutdownAll: it also stops the folder watchers (inotify instances)
        adapter.close();
    }

    /** A saved Java tab on the fake jdtls, in front. */
    private Path open(String relative, String source) throws Exception {
        Path file = project.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(source);
            buffers.add(b);
            active = b;
        });
        lspManager.openDocument(file, project, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> replies.get(params.getCommand());
        }
        return file;
    }

    private Map<String, Object> request(String kind) throws Exception {
        FakeDebugAdapter.Session session;
        try {
            session = adapter.awaitSession();
        } catch (AssertionError e) {
            throw new AssertionError("no debug session was started; statuses=" + statuses, e);
        }
        session.awaitRequest(kind);
        return session.launchArgs;
    }

    private void classpath() throws Exception {
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        replies.put("vscode.java.resolveClasspath", List.of(List.of(), List.of(classes.toString())));
    }

    /**
     * jdtls names a main class of a named module {@code <module>/<class>}; the gutter ▶ passes the plain
     * class name. Compared whole, they never matched and the status bar said "No main class was found".
     */
    @Test
    void theGutterDebugsAMainClassOfANamedModule() throws Exception {
        Path file = open("src/main/java/app/core/ModMain.java", "package app.core;\npublic class ModMain {\n}\n");
        classpath();
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of(
                        "mainClass",
                        "app.core/app.core.ModMain",
                        "projectName",
                        "modproj",
                        "filePath",
                        file.toString())));

        FxTestSupport.runOnFx(() -> debug.javaLaunch.debugMainClassNamed("app.core.ModMain"));

        Map<String, Object> launch = request("launch");
        assertEquals(
                "app.core/app.core.ModMain", launch.get("mainClass"), "the launch keeps the module-qualified name");
        assertEquals(project.toString(), launch.get("cwd"));
        assertEquals(
                List.of(),
                statuses.stream()
                        .filter(m -> !DebugCoordinatorCommandsFxTest.progress(m))
                        .toList());
    }

    /** Debug on the active file of a project runs where Run and the gutter do: the project root. */
    @Test
    void debugStartOnAProjectFileRunsInTheProjectRoot() throws Exception {
        Path file = open("src/main/java/demo/Args.java", "package demo;\npublic class Args {\n}\n");
        classpath();
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "demo.Args", "projectName", "proj", "filePath", file.toString())));

        FxTestSupport.runOnFx(() -> debug.debugStart());

        assertEquals(project.toString(), request("launch").get("cwd"));
    }

    /**
     * Who starts the debugged program follows the setting, from the next launch: on (the default), the launch
     * asks the adapter to hand the command line back so the program has a standard input; off, the adapter
     * starts it as it always did.
     */
    @Test
    void theProgramConsoleSettingDecidesWhoStartsTheDebuggedProgram() throws Exception {
        Path file = open("src/main/java/demo/Args.java", "package demo;\npublic class Args {\n}\n");
        classpath();
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "demo.Args", "projectName", "proj", "filePath", file.toString())));
        assertTrue(new Settings().isDebugProgramConsole(), "on unless the user turns it off");

        FxTestSupport.runOnFx(() -> {
            // As set up: no plugin jar of this machine's, so applying changes nothing about jdtls itself.
            host.settings.setJavaDebugPluginPath(
                    project.resolve("no-plugin-here").toString());
            debug.applySupport(); // what every settings apply does
            debug.debugStart();
        });
        assertEquals("integratedTerminal", request("launch").get("console"));

        FxTestSupport.runOnFx(() -> {
            debug.stop();
            host.settings.setDebugProgramConsole(false);
            debug.applySupport();
            debug.debugStart();
        });
        assertEquals("internalConsole", request("launch").get("console"));
    }

    /**
     * A debugger attached to a JVM that a test or build run started cannot be restarted by re-attaching: the
     * JVM stops listening once resumed, and the session was left showing "Running" with no debuggee. Restart
     * now leaves the session alone and says why.
     */
    @Test
    void restartLeavesASessionAttachedToATestRunAloneAndSaysWhy() throws Exception {
        Path file = open("src/test/java/demo/LoopTest.java", "package demo;\npublic class LoopTest {\n}\n");

        FxTestSupport.runOnFx(() -> debug.attach.attachToPort(file, "localhost", 5005));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        EventuallyFx.untilOnFx(
                "the attach never reached RUNNING",
                Duration.ofSeconds(10),
                () -> dap.state() == DapManager.State.RUNNING);
        statuses.clear();

        FxTestSupport.runOnFx(() -> debug.restart());
        FxTestSupport.drainFx();
        // A restart would have stopped this session first, from the FX turn above: the client answers the
        // adapter's ping after anything it sent before it, so a disconnect would have reached the adapter now.
        session.awaitDelivered();
        FxTestSupport.drainFx();

        assertEquals(List.of(tr("status.debug.cannotRestartAttached")), statuses);
        assertEquals(DapManager.State.RUNNING, FxTestSupport.callOnFx(dap::state), "the session is untouched");
        assertEquals(1, adapter.sessionCount(), "no second attach was made");
        assertEquals(1, session.disconnected.getCount(), "and the first was not disconnected");
    }

    /**
     * … and the control no longer invites the attempt: the panel's Restart button is disabled for such a
     * session, with the reason on hover (on the button's holder — a disabled button gets no mouse events), and
     * the palette grays the command with the same sentence. Pressing R in the panel still says why.
     */
    @Test
    void restartIsDisabledWithItsReasonWhileAttachedToATestRun() throws Exception {
        Path file = open("src/test/java/demo/LoopTest.java", "package demo;\npublic class LoopTest {\n}\n");
        DebugPanel panel = debug.panel();
        Button restart = FxTestSupport.field(panel, "restart");
        Node holder = FxTestSupport.field(panel, "restartHolder");

        FxTestSupport.runOnFx(() -> debug.attach.attachToPort(file, "localhost", 5005));
        adapter.awaitSession().awaitRequest("attach");
        EventuallyFx.untilOnFx(
                "the attach never reached RUNNING",
                Duration.ofSeconds(10),
                () -> dap.state() == DapManager.State.RUNNING);
        FxTestSupport.drainFx();

        assertTrue(FxTestSupport.callOnFx(restart::isDisabled), "Restart cannot do anything for this session");
        Tooltip why =
                FxTestSupport.callOnFx(() -> (Tooltip) holder.getProperties().get("javafx.scene.control.Tooltip"));
        assertEquals(tr("status.debug.cannotRestartAttached"), why == null ? null : why.getText());
        assertFalse(FxTestSupport.callOnFx(debug::restartAvailable));
        Button stop = FxTestSupport.field(panel, "stop");
        assertFalse(FxTestSupport.callOnFx(stop::isDisabled), "the session can still be stopped");

        statuses.clear();
        FxTestSupport.runOnFx(() -> panel.fireEvent(new KeyEvent(
                KeyEvent.KEY_PRESSED,
                "",
                "",
                KeyCode.R,
                true, // Restart is Shift+R in the panel (a bare r restarted the program by accident)
                false,
                false,
                false)));
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.debug.cannotRestartAttached")), statuses, "the key path still explains");

        // The session that follows, started the ordinary way, can be restarted again.
        FxTestSupport.runOnFx(dap::stop);
        FxTestSupport.drainFx();
        Path main = open("src/main/java/demo/Args.java", "package demo;\npublic class Args {\n}\n");
        classpath();
        replies.put(
                "vscode.java.resolveMainClass",
                List.of(Map.of("mainClass", "demo.Args", "projectName", "proj", "filePath", main.toString())));
        FxTestSupport.runOnFx(() -> debug.debugStart());
        adapter.awaitSession().awaitRequest("launch");
        EventuallyFx.untilOnFx(
                "Restart stayed disabled for a launched session", Duration.ofSeconds(10), () -> !restart.isDisabled());
        assertTrue(FxTestSupport.callOnFx(debug::restartAvailable));
        assertNull(FxTestSupport.callOnFx(() -> holder.getProperties().get("javafx.scene.control.Tooltip")));
    }

    /**
     * F5 on a Java tab whose server root is still being looked for off the FX thread (PERF-01): the tab is not open
     * on jdtls yet, and every jdtls command of the launch was answered "no language server for file" — the session
     * ended before it began ("resolveMainClass failed"). TriggeredBreakpointsProbeFxTest pressed F5 as soon as Java
     * debugging read available, which is before the new tab's root is known, and timed out on CI (2026-12-04,
     * "INACTIVE, no frames"). The launch now waits for the tab to be opened on jdtls, then goes on.
     */
    @Test
    void debugStartWaitsForATabWhoseServerRootIsStillLookedFor() throws Exception {
        List<Runnable> rootLooks = new CopyOnWriteArrayList<>();
        // The root look is held until the test releases it; every other piece of off-FX work runs as usual.
        OffFx.runnerForTest((name, task) -> {
            if ("lsp-root-look".equals(name)) {
                rootLooks.add(task);
            } else {
                Thread.ofVirtual().name(name).start(task);
            }
        });
        try {
            Path file = project.resolve("src/main/java/demo/Args.java");
            Files.createDirectories(file.getParent());
            String source = "package demo;\npublic class Args {\n}\n";
            Files.writeString(file, source);
            classpath();
            replies.put(
                    "vscode.java.resolveMainClass",
                    List.of(Map.of("mainClass", "demo.Args", "projectName", "proj", "filePath", file.toString())));
            // The tab's session is made when its root lands, and the launch asks it at once: answers set beforehand.
            LspTestHooks.useFakeSessions(
                    lspManager,
                    LspTestHooks.caps(),
                    fake -> fake.executeCommandHandler = params -> replies.get(params.getCommand()));
            EditorBuffer b = FxTestSupport.callOnFx(EditorBuffer::new);
            FxTestSupport.runOnFx(() -> {
                b.setPath(file);
                b.setContent(source);
                buffers.add(b);
                active = b;
                lsp.syncBuffer(b); // opened on its server as a new tab is: once its root is known
            });
            assertFalse(lspManager.isManaged(file), "not open on jdtls while its root is looked for");
            assertFalse(rootLooks.isEmpty(), "its root is being looked for");

            FxTestSupport.runOnFx(() -> debug.debugStart());
            // The launch goes as far as it can without jdtls: refused (before the fix), or waiting for the tab to be
            // opened there. The wait is read reflectively, so that this test also runs, and fails, on the code before.
            String refused = "no language server for file";
            Await.until(
                    () -> statuses.stream().anyMatch(m -> m.contains(refused)) || waitsToOpen(file),
                    "the launch refused, or waiting for its tab to open on jdtls");
            assertFalse(statuses.stream().anyMatch(m -> m.contains(refused)), "refused: " + statuses);

            rootLooks.forEach(look -> Thread.ofVirtual().name("lsp-root-look").start(look));
            assertEquals("demo.Args", request("launch").get("mainClass"));
            assertTrue(lspManager.isManaged(file));
        } finally {
            OffFx.runnerForTest(null);
        }
    }

    /** Whether a launch waits for {@code file} to be opened on its server ({@code LspCoordinator.whenManaged}). */
    private boolean waitsToOpen(Path file) {
        java.lang.reflect.Field field;
        try {
            field = LspCoordinator.class.getDeclaredField("afterOpen");
        } catch (NoSuchFieldException e) {
            return false; // the code before the fix: nothing waits
        }
        field.setAccessible(true);
        try {
            return FxTestSupport.callOnFx(() -> ((Map<?, ?>) field.get(lsp)).containsKey(file));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
