package com.editora.dap;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.google.gson.JsonObject;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DapManager} as a session: what the user is told when a launch cannot go ahead, which main class a
 * launch settles on, and what each control (Pause, Run to Cursor, Jump to Line, Restart, the evaluations)
 * sends to the adapter and reports back. jdtls is a fake that answers the java-debug commands; the adapter
 * is {@link FakeDebugAdapter}, speaking real DAP over a loopback socket. Nothing here starts a JDK tool:
 * where the manager compiles a loose file, a {@code /bin/sh} stand-in plays {@code javac}.
 */
@Tag("fx")
class DapManagerSessionFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en"); // the adapter's errors are shown in the UI's language
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager lsp;
    private DapManager dap;
    private FakeDebugAdapter adapter;
    private List<FakeLanguageServer> fakes;
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private final List<String> output = new CopyOnWriteArrayList<>();
    /** States, stops, notices and breakpoint answers, in the order the listener saw them. */
    private final List<String> events = new ArrayList<>();

    private final List<List<DapModels.StackFrameInfo>> stops = new CopyOnWriteArrayList<>();
    private final List<ExecuteCommandParams> commands = new CopyOnWriteArrayList<>();
    private final Map<String, Function<ExecuteCommandParams, Object>> replies = new HashMap<>();
    private volatile List<DapModels.FileBreakpoints> breakpoints = List.of();
    private final List<List<DapManager.MainClassOption>> picked = new CopyOnWriteArrayList<>();

    private Path file;
    private Path root;

    @BeforeEach
    void setUp() throws Exception {
        adapter = FakeDebugAdapter.javaDebug();
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(lsp);
        lsp.configure(true, Map.of("java", "jdtls"));
        dap = new DapManager(lsp);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString());
            dap.setServerProvidesJavaDebug(true);
            dap.setBreakpointsSupplier(() -> breakpoints);
            dap.setListener(new DapManager.Listener() {
                @Override
                public void onState(DapManager.State state) {
                    event(state.name());
                }

                @Override
                public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {
                    stops.add(frames);
                    event("stopped:" + threadId + ":" + reason);
                }

                @Override
                public void onOutput(String text, String category) {
                    output.add(category + ":" + text);
                }

                @Override
                public void onError(String message) {
                    errors.add(message);
                    event("error");
                }

                @Override
                public void onBreakpointStatus(Path f, List<DapModels.BreakpointStatus> statuses, boolean whole) {
                    event("breakpoints:" + f);
                }
            });
        });
        replies.put("vscode.java.startDebugSession", p -> adapter.port());
    }

    @AfterEach
    void tearDown() throws Exception {
        onFx(dap::shutdown);
        lsp.shutdownAll();
        adapter.close();
    }

    // --- harness --------------------------------------------------------------------------------------

    private void event(String event) {
        synchronized (events) {
            events.add(event);
            events.notifyAll();
        }
    }

    private List<String> events() {
        synchronized (events) {
            return List.copyOf(events);
        }
    }

    private int count(String event) {
        return Collections.frequency(events(), event);
    }

    private String lastState() {
        List<String> all = events();
        for (int i = all.size() - 1; i >= 0; i--) {
            String e = all.get(i);
            if (e.equals(e.toUpperCase(Locale.ROOT)) && !e.contains(":")) {
                return e;
            }
        }
        return null;
    }

    /** Waits, on the listener's own notifications, until {@code condition} holds. */
    private void await(String what, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        synchronized (events) {
            while (!condition.getAsBoolean()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new AssertionError(what + " never happened; events=" + events + " errors=" + errors
                            + " commands=" + commandNames());
                }
                TimeUnit.NANOSECONDS.timedWait(events, Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(50)));
            }
        }
    }

    private void awaitEvents(String event, int times) throws InterruptedException {
        await(times + " x " + event, () -> Collections.frequency(events, event) >= times);
    }

    private static void onFx(Runnable action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                failure[0] = t;
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(10, TimeUnit.SECONDS), "the FX thread ran the action");
        if (failure[0] != null) {
            throw new AssertionError("the action failed on the FX thread", failure[0]);
        }
    }

    /** Lets every callback already queued on the FX thread run, and the ones those queue. */
    private static void drainFx() throws Exception {
        for (int i = 0; i < 3; i++) {
            onFx(() -> {});
        }
    }

    private void open(Path f, Path projectRoot, String source) throws Exception {
        Files.createDirectories(f.getParent());
        Files.writeString(f, source);
        lsp.openDocument(f, projectRoot, "java", source);
        for (FakeLanguageServer fake : fakes) {
            fake.executeCommandHandler = params -> {
                commands.add(params);
                Function<ExecuteCommandParams, Object> reply = replies.get(params.getCommand());
                return reply == null ? null : reply.apply(params);
            };
        }
    }

    private List<String> commandNames() {
        return commands.stream().map(ExecuteCommandParams::getCommand).toList();
    }

    private static Map<String, Object> mainClass(String mainClass, String project, Path f) {
        return Map.of("mainClass", mainClass, "projectName", project, "filePath", f.toString());
    }

    /** A Maven-shaped project whose one main class jdtls lists and has a class file for. */
    private void project() throws Exception {
        root = dir.resolve("proj");
        file = root.resolve("src/main/java/App.java");
        open(file, root, "public class App {\n  public static void main(String[] a) {\n    int x = 1;\n  }\n}\n");
        Path classes = Files.createDirectories(root.resolve("target/classes"));
        Files.writeString(classes.resolve("App.class"), "compiled");
        replies.put("vscode.java.resolveMainClass", p -> List.of(mainClass("App", "proj", file)));
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of(classes.toString())));
        replies.put("vscode.java.resolveJavaExecutable", p -> "/opt/jdk/bin/java");
    }

    private final DapManager.MainClassPicker noPicker = (options, chosen) -> {
        errors.add("the main-class picker was shown with " + options.size() + " options");
        chosen.accept(null);
    };

    /** Launches the project's main class and returns the adapter's session once it is running. */
    private FakeDebugAdapter.Session launch() throws Exception {
        int running = count("RUNNING");
        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertTrue(session.configured.await(10, TimeUnit.SECONDS), "the adapter was configured");
        awaitEvents("RUNNING", running + 1);
        return session;
    }

    private FakeDebugAdapter.Session launchAndStop() throws Exception {
        FakeDebugAdapter.Session session = launch();
        stop(session, 7);
        return session;
    }

    private void stop(FakeDebugAdapter.Session session, int threadId) throws Exception {
        int before = count("stopped:" + threadId + ":breakpoint");
        session.stop(threadId, "breakpoint");
        awaitEvents("stopped:" + threadId + ":breakpoint", before + 1);
    }

    private static List<Integer> lines(SetBreakpointsArguments args) {
        List<Integer> out = new ArrayList<>();
        for (SourceBreakpoint b : args.getBreakpoints()) {
            out.add(b.getLine());
        }
        return out;
    }

    // --- a launch that cannot go ahead says why ---------------------------------------------------------

    @Test
    void aLanguageWithNoDebugAdapterIsRefusedWithAMessage() throws Exception {
        onFx(() -> dap.startLaunch(dir.resolve("notes.txt"), "plaintext", noPicker));

        assertEquals(List.of("Debugging is not supported for this file type."), errors);
        assertEquals(
                List.of(), events().stream().filter(e -> !e.equals("error")).toList(), "no session began");
    }

    @Test
    void javaDebuggingThatIsOffOrHasNoFileSaysSoInsteadOfStarting() throws Exception {
        project();
        onFx(() -> dap.startLaunch(null, noPicker));
        assertEquals(List.of("Open a Java file to debug first."), errors);

        errors.clear();
        onFx(() -> {
            dap.configure(false, "");
            dap.startLaunch(file, noPicker, "");
            dap.startAttach(file, "localhost", 5005);
            dap.startLaunchMainClass(file, new DapManager.MainClassOption("App", "proj", null), root);
        });
        String unavailable = "Java debugging is not available (enable it and install the java-debug plugin).";
        assertEquals(List.of(unavailable, unavailable, unavailable), errors);
        assertEquals(List.of(), commandNames(), "jdtls was asked nothing");
        onFx(() -> assertFalse(dap.isActive()));
    }

    @Test
    void theStandaloneAdaptersSayWhichPartIsMissing() throws Exception {
        Path script = dir.resolve("app.py");
        onFx(() -> {
            dap.startLaunch(null, "python", noPicker);
            dap.startLaunch(script, "python", noPicker);
            dap.startLaunch(dir.resolve("app.js"), "javascript", noPicker);
            dap.configure(false, "");
            dap.startLaunch(script, "python", noPicker);
        });

        assertEquals(
                List.of(
                        "Open a file to debug first.",
                        "Python debugging is not available (enable it and install debugpy).",
                        "JavaScript debugging is not available (enable it and install vscode-js-debug).",
                        "Debugging is not enabled (turn it on in Settings → Debugging)."),
                errors);
    }

    @Test
    void aLanguageIsAvailableOnlyOnceItsOwnAdapterIs() throws Exception {
        onFx(() -> {
            assertTrue(dap.isLanguageAvailable("java"));
            assertFalse(dap.isLanguageAvailable("python"), "debugpy was never detected");
            assertFalse(dap.isLanguageAvailable("javascript"));
            assertFalse(dap.isLanguageAvailable("rust"));
            assertFalse(dap.isLanguageAvailable(null));
            dap.setServerProvidesJavaDebug(false);
            assertFalse(dap.isLanguageAvailable("java"), "no bundle and no server support");
            assertFalse(dap.isAdapterAvailable());
        });
    }

    @Test
    void redetectingWithDebuggingOffLeavesNoBundleBehind() throws Exception {
        CountDownLatch detected = new CountDownLatch(1);
        Boolean[] found = new Boolean[1];
        onFx(() -> {
            dap.configure(false, dir.resolve("no-plugin-here").toString());
            dap.detect(ok -> {
                found[0] = ok;
                detected.countDown();
            });
        });

        assertTrue(detected.await(20, TimeUnit.SECONDS), "the result is delivered");
        onFx(() -> {
            assertEquals(List.of(), dap.bundlePaths(), "a located jar is not injected while debugging is off");
            assertFalse(dap.isAdapterAvailable());
        });
        assertTrue(found[0] != null, "found or not, the caller is told");
    }

    @Test
    void aJdtlsThatCannotListMainClassesEndsTheLaunchWithItsError() throws Exception {
        project();
        fakes.forEach(fake -> fake.failEverything = true);

        onFx(() -> dap.startLaunch(file, noPicker));

        await("the failure", () -> !errors.isEmpty());
        assertTrue(errors.get(0).startsWith("resolveMainClass failed: "), errors.toString());
        awaitEvents("INACTIVE", 1);
        assertEquals(List.of("STARTING", "error", "INACTIVE"), events());
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void aClasspathJdtlsCannotResolveEndsTheLaunchWithItsError() throws Exception {
        project();
        replies.put("vscode.java.resolveMainClass", p -> {
            fakes.forEach(fake -> fake.failEverything = true); // every later command fails
            return List.of(mainClass("App", "proj", file));
        });

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertTrue(errors.get(0).startsWith("Could not resolve the classpath: "), errors.toString());
        awaitEvents("INACTIVE", 1);
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void anEmptyClasspathIsReportedAsAProjectThatHasNotImported() throws Exception {
        project();
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of(), List.of()));

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertEquals(
                "Could not resolve the classpath for App — make sure the Java project has finished importing "
                        + "(watch the LSP status), then try again.",
                errors.get(0));
        awaitEvents("INACTIVE", 1);
        assertFalse(commandNames().contains("vscode.java.startDebugSession"));
    }

    @Test
    void aClasspathReplyThatHoldsNoPathsIsReportedTheSameWayWhateverItsShape() throws Exception {
        project();
        List<DapManager.ResolvedLaunch> resolved = new CopyOnWriteArrayList<>();
        DapManager.MainClassOption app = new DapManager.MainClassOption("App", "proj", null);

        replies.put("vscode.java.resolveClasspath", p -> null);
        onFx(() -> dap.resolveLaunch(file, app, r -> {
            resolved.add(r);
            event("resolved");
        }));
        awaitEvents("resolved", 1);
        replies.put("vscode.java.resolveClasspath", p -> "x".repeat(2_000)); // not a list at all, and long
        onFx(() -> dap.resolveLaunch(file, app, r -> {
            resolved.add(r);
            event("resolved");
        }));
        awaitEvents("resolved", 2);

        for (DapManager.ResolvedLaunch r : resolved) {
            assertFalse(r.ok());
            assertTrue(r.error().startsWith("Could not resolve the classpath for App"), r.error());
            assertTrue(r.error().length() < 300, "the reply itself is for the log, not the status bar");
        }
        assertFalse(commandNames().contains("vscode.java.resolveJavaExecutable"));
    }

    @Test
    void aLaunchWithNoMainClassIsRefusedBeforeJdtlsIsAsked() throws Exception {
        project();
        List<DapManager.ResolvedLaunch> resolved = new CopyOnWriteArrayList<>();

        onFx(() -> {
            dap.resolveLaunch(file, new DapManager.MainClassOption(" ", "proj", null), resolved::add);
            dap.resolveLaunch(file, new DapManager.MainClassOption(null, null, null), resolved::add);
        });

        assertEquals(2, resolved.size());
        for (DapManager.ResolvedLaunch r : resolved) {
            assertFalse(r.ok());
            assertEquals("No main class to run — set one on the run configuration.", r.error());
            assertEquals(List.of(), r.classPaths());
        }
        assertEquals(List.of(), commandNames());
    }

    @Test
    void aResolvedLaunchCarriesTheExecutableThePathsAndThePreviewFlag() throws Exception {
        project();
        replies.put("vscode.java.resolveClasspath", p -> List.of(List.of("/m/mod.jar"), List.of("/c/classes", 7)));
        replies.put("vscode.java.checkProjectSettings", p -> true);
        List<DapManager.ResolvedLaunch> resolved = new CopyOnWriteArrayList<>();

        onFx(() -> dap.resolveLaunch(file, new DapManager.MainClassOption("App", null, null), r -> {
            resolved.add(r);
            event("resolved");
        }));

        awaitEvents("resolved", 1);
        DapManager.ResolvedLaunch r = resolved.get(0);
        assertTrue(r.ok());
        assertEquals("/opt/jdk/bin/java", r.javaExec());
        assertEquals(List.of("/m/mod.jar"), r.modulePaths());
        assertEquals(List.of("/c/classes", "7"), r.classPaths(), "an entry that is not a string is still kept");
        assertTrue(r.enablePreview());
    }

    @Test
    void theProjectsMainClassesAreListedAndAFailureReadsAsNone() throws Exception {
        project();
        Path other = root.resolve("src/main/java/Tool.java");
        replies.put(
                "vscode.java.resolveMainClass",
                p -> List.of(mainClass("App", "proj", file), mainClass("Tool", "proj", other)));
        List<List<DapManager.MainClassOption>> listed = new CopyOnWriteArrayList<>();

        onFx(() -> dap.resolveMainClasses(file, options -> {
            listed.add(options);
            event("listed");
        }));
        awaitEvents("listed", 1);
        assertEquals(
                List.of("App", "Tool"),
                listed.get(0).stream().map(o -> o.className()).toList());
        assertEquals(other.toString(), listed.get(0).get(1).filePath());

        fakes.forEach(fake -> fake.failEverything = true);
        onFx(() -> dap.resolveMainClasses(file, options -> {
            listed.add(options);
            event("listed");
        }));
        awaitEvents("listed", 2);
        assertEquals(List.of(), listed.get(1));

        onFx(() -> {
            dap.resolveMainClasses(null, listed::add); // no file to route through: answered at once
            dap.configure(false, "");
            dap.resolveMainClasses(file, listed::add);
        });
        assertEquals(List.of(List.of(), List.of()), listed.subList(2, 4));
    }

    @Test
    void mainClassRepliesAreReadFromGsonObjectsToo() {
        JsonObject entry = new JsonObject();
        entry.addProperty("mainClass", "demo.App");
        entry.addProperty("projectName", "proj");
        List<Object> mixed = new ArrayList<>();
        mixed.add(entry);
        mixed.add("not an entry");

        List<DapManager.MainClassOption> parsed = FxlessAccess.parseMainClasses(mixed);

        assertEquals(List.of(new DapManager.MainClassOption("demo.App", "proj", null)), parsed);
    }

    // --- which main class a launch settles on -----------------------------------------------------------

    @Test
    void theOnlyMainClassOfTheProjectIsLaunchedFromAFileThatHasNone() throws Exception {
        project();
        Path helper = root.resolve("src/main/java/Helper.java");
        open(helper, root, "class Helper {}\n");

        onFx(() -> dap.startLaunch(helper, "java", noPicker, "", root));

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertEquals("App", session.launchArgs.get("mainClass"));
        assertEquals(root.toString(), session.launchArgs.get("cwd"));
        assertEquals(List.of(), errors);
        onFx(() -> assertEquals(helper, dap.debugFile()));
    }

    @Test
    void severalMainClassesAreOfferedAndTheChosenOneIsLaunched() throws Exception {
        project();
        Path helper = root.resolve("src/main/java/Helper.java");
        open(helper, root, "class Helper {}\n");
        Path tool = root.resolve("src/main/java/Tool.java");
        Files.writeString(root.resolve("target/classes/Tool.class"), "compiled");
        replies.put(
                "vscode.java.resolveMainClass",
                p -> List.of(mainClass("App", "proj", file), mainClass("Tool", "proj", tool)));

        onFx(() -> dap.startLaunch(
                helper,
                "java",
                (options, chosen) -> {
                    picked.add(options);
                    chosen.accept(options.get(1));
                },
                "/chosen/jdk/bin/java",
                root));

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertEquals(1, picked.size());
        assertEquals(2, picked.get(0).size());
        assertEquals("Tool", session.launchArgs.get("mainClass"));
        assertEquals(
                "/chosen/jdk/bin/java",
                ExitCodeWrappers.wrappedJava(session.launchArgs.get("javaExec")),
                "the selected JDK wins");
        assertEquals(List.of(), errors);
    }

    @Test
    void dismissingTheMainClassChooserEndsTheLaunchQuietly() throws Exception {
        project();
        Path helper = root.resolve("src/main/java/Helper.java");
        open(helper, root, "class Helper {}\n");
        replies.put(
                "vscode.java.resolveMainClass",
                p -> List.of(mainClass("App", "proj", file), mainClass("Tool", "proj", root.resolve("Tool.java"))));

        onFx(() -> dap.startLaunch(helper, "java", (options, chosen) -> chosen.accept(null), "", root));

        awaitEvents("INACTIVE", 1);
        assertEquals(List.of("STARTING", "INACTIVE"), events());
        assertEquals(List.of(), errors);
        assertEquals(0, adapter.sessionCount());
        assertFalse(commandNames().contains("vscode.java.resolveClasspath"));
    }

    @Test
    void stoppingWhileJdtlsIsStillAnsweringAbandonsTheLaunch() throws Exception {
        project();

        // The reply is delivered on a later FX pulse; by then the user has pressed Stop.
        onFx(() -> {
            dap.startLaunch(file, "java", noPicker, "", root);
            dap.stop();
        });
        drainFx();

        assertEquals(List.of("vscode.java.resolveMainClass"), commandNames(), "nothing more was asked");
        assertEquals(List.of(), errors);
        assertEquals("INACTIVE", lastState());
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void stoppingWhileTheClasspathOrTheSessionIsBeingResolvedAbandonsTheLaunch() throws Exception {
        for (String during : List.of("vscode.java.resolveClasspath", "vscode.java.startDebugSession")) {
            project();
            commands.clear();
            Function<ExecuteCommandParams, Object> answer = replies.get(during);
            replies.put(during, p -> {
                dap.stop(); // the fake answers on the FX thread, where Stop is pressed
                return answer.apply(p);
            });

            onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));
            await(during + " to be asked", () -> commandNames().contains(during));
            drainFx();

            assertEquals(List.of(), errors, during);
            assertEquals("INACTIVE", lastState(), during);
            assertEquals(0, adapter.sessionCount(), during);
            replies.put(during, answer);
        }
    }

    // --- the adapter cannot be reached, or refuses ------------------------------------------------------

    @Test
    void aJdtlsThatCannotStartTheAdapterEndsTheLaunchWithItsError() throws Exception {
        project();
        replies.put("vscode.java.checkProjectSettings", p -> {
            fakes.forEach(fake -> fake.failEverything = true); // startDebugSession is the next command
            return false;
        });

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertTrue(errors.get(0).startsWith("Could not start the debug session: "), errors.toString());
        awaitEvents("INACTIVE", 1);
    }

    @Test
    void anAdapterPortThatIsNotANumberEndsTheLaunch() throws Exception {
        project();
        replies.put("vscode.java.startDebugSession", p -> "soon");

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertEquals(List.of("The debug adapter did not return a port."), errors);
        awaitEvents("INACTIVE", 1);
        onFx(() -> assertFalse(dap.isActive()));
    }

    @Test
    void anAdapterNobodyIsListeningOnEndsTheLaunchWithAConnectError() throws Exception {
        project();
        int deadPort;
        try (ServerSocket closedAgain = new ServerSocket(0)) {
            deadPort = closedAgain.getLocalPort();
        }
        replies.put("vscode.java.startDebugSession", p -> deadPort);

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertEquals(
                "Could not connect to the debug adapter: could not connect to the debug adapter on port " + deadPort,
                errors.get(0));
        awaitEvents("INACTIVE", 1);
        onFx(() -> assertFalse(dap.isActive()));
    }

    @Test
    void aRefusalIsSaidWithoutTheJavaExceptionNamesTheAdapterPutsBeforeIt() throws Exception {
        project();
        adapter.launchFailure =
                "org.eclipse.debug.core.DebugException: com.sun.jdi.connect.VMStartException: the JVM did not start";

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertEquals("launch failed: the JVM did not start", errors.get(0));
    }

    @Test
    void theManagersOwnMessagesAreInTheUiLanguage() throws Exception {
        Messages.init("de");
        try {
            onFx(() -> dap.startLaunch(dir.resolve("notes.txt"), "plaintext", noPicker));
            onFx(() -> dap.startLaunch(null, "java", noPicker));
        } finally {
            Messages.init("en");
        }
        assertEquals(
                List.of(
                        "Dieser Dateityp lässt sich nicht debuggen.",
                        "Öffnen Sie zuerst eine Java-Datei zum Debuggen."),
                errors);
    }

    @Test
    void aLaunchTheAdapterRefusesIsReportedWithTheAdaptersWords() throws Exception {
        project();
        adapter.launchFailure = "Main class 'App' not found";

        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));

        await("the failure", () -> !errors.isEmpty());
        assertEquals("launch failed: Main class 'App' not found", errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        onFx(() -> assertFalse(dap.isActive()));
    }

    @Test
    void anAttachTheAdapterRefusesIsReportedAsAnAttach() throws Exception {
        project();
        adapter.launchFailure = "Connection refused";

        onFx(() -> dap.startAttach(file, "localhost", 5005));

        await("the failure", () -> !errors.isEmpty());
        assertEquals("attach failed: Connection refused", errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
    }

    // --- controls ---------------------------------------------------------------------------------------

    @Test
    void pauseTargetsTheFirstThreadUntilOneHasStoppedAndThenThatOne() throws Exception {
        project();
        FakeDebugAdapter.Session session = launch();

        onFx(dap::pause);
        session.awaitRequest("pauseAll"); // a Java session suspends the whole program
        assertEquals(List.of(7), session.pausedThreads, "no thread has stopped yet: the first one listed");

        // Thread 9 stops; the adapter cannot produce its stack, which must not lose the stop.
        session.runningThreads.add(9);
        stop(session, 9);
        assertEquals(List.of(), stops.get(stops.size() - 1));
        onFx(() -> {
            assertEquals(DapManager.State.SUSPENDED, dap.state());
            assertEquals(9, dap.currentThreadId());
            dap.pause(); // suspended already: nothing to pause
            dap.resume();
            dap.pause();
        });
        session.awaitRequests("pauseAll", 2);
        assertEquals(List.of(7, 9), session.pausedThreads, "the thread the user was last looking at");
    }

    @Test
    void continueAfterAWholeProgramStopResumesEveryThreadEvenAfterASteps() throws Exception {
        project();
        FakeDebugAdapter.Session session = launch();

        // Pause: java-debug suspends every thread and says so on the stop.
        onFx(dap::pause);
        session.awaitRequest("pauseAll");
        int before = count("stopped:7:pause");
        session.stop(7, "pause", true);
        awaitEvents("stopped:7:pause", before + 1);
        onFx(dap::stepOver); // a step resumes only the stepped thread: the others stay suspended
        session.awaitRequest("next");
        stop(session, 7);

        onFx(dap::resume);
        session.awaitRequest("continueAll");
        assertEquals(List.of(7), session.continuedThreads, "one continueAll, no plain continue");

        // An ordinary stop of one thread is resumed with an ordinary continue again.
        stop(session, 7);
        onFx(dap::resume);
        session.awaitRequest("continue");
        assertEquals(List.of(7, 7), session.continuedThreads);
    }

    /** The Threads view's rows as {@code "id name running"} / {@code "id name paused:reason [shown]"}. */
    private List<String> threadRows() throws Exception {
        CompletableFuture<List<DapModels.ThreadStatus>> got = new CompletableFuture<>();
        onFx(() -> dap.threadStatuses(got::complete));
        return got.get(10, TimeUnit.SECONDS).stream()
                .map(t -> t.id() + " " + t.name() + " "
                        + (t.paused() ? "paused:" + t.reason() : "running")
                        + (t.shown() ? " shown" : ""))
                .toList();
    }

    @Test
    void threadsArePausedAndResumedOneAtATimeAndTheViewSaysWhichAreSuspended() throws Exception {
        project();
        FakeDebugAdapter.Session session = launch();
        session.runningThreads.add(9); // a worker beside main (7)
        assertEquals(List.of("7 main running", "9 worker-9 running"), threadRows());

        // Pause Thread on the worker: that thread alone (no pauseAll), and its stop is shown.
        onFx(() -> dap.pauseThread(9));
        session.awaitRequest("pause");
        assertEquals(List.of(9), session.pausedThreads);
        int paused = count("stopped:9:pause");
        session.stop(9, "pause");
        awaitEvents("stopped:9:pause", paused + 1);
        assertEquals(List.of("7 main running", "9 worker-9 paused:pause shown"), threadRows());

        // main stops at a breakpoint: it is shown now, and the worker is still suspended.
        stop(session, 7);
        assertEquals(List.of("7 main paused:breakpoint shown", "9 worker-9 paused:pause"), threadRows());

        // Resume Thread on the worker: one continue for it; main's stop stays on screen.
        session.allThreadsContinued = false;
        onFx(() -> dap.resumeThread(9));
        session.awaitRequests("continue", 1);
        assertEquals(List.of(9), session.continuedThreads);
        drainFx();
        onFx(() -> {
            assertEquals(DapManager.State.SUSPENDED, dap.state());
            assertEquals(7, dap.currentThreadId());
        });
        assertEquals(List.of("7 main paused:breakpoint shown", "9 worker-9 running"), threadRows());

        // The whole program suspended, then the shown thread resumed alone: the worker is still suspended, and
        // Show Frames brings it forward.
        int whole = count("stopped:7:pause");
        session.stop(7, "pause", true);
        awaitEvents("stopped:7:pause", whole + 1);
        assertEquals(List.of("7 main paused:pause shown", "9 worker-9 paused:pause"), threadRows());
        int running = count("RUNNING");
        onFx(() -> dap.resumeThread(7));
        awaitEvents("RUNNING", running + 1);
        session.awaitRequests("continue", 2);
        assertEquals(List.of(9, 7), session.continuedThreads, "a plain continue, not continueAll");
        drainFx();
        assertEquals(List.of("7 main running", "9 worker-9 paused:pause"), threadRows());
        int shown = count("stopped:9:pause");
        onFx(() -> assertTrue(dap.showSuspendedThread(9, "pause")));
        awaitEvents("stopped:9:pause", shown + 1);
        onFx(() -> assertEquals(9, dap.currentThreadId()));
    }

    @Test
    void whichThreadsAreSuspended() {
        List<DapModels.ThreadInfo> threads = List.of(
                new DapModels.ThreadInfo(1, "main"),
                new DapModels.ThreadInfo(2, "worker"),
                new DapModels.ThreadInfo(3, "pool"));
        assertEquals(
                List.of(
                        new DapModels.ThreadStatus(1, "main", true, "", true),
                        new DapModels.ThreadStatus(2, "worker", true, "breakpoint", false),
                        new DapModels.ThreadStatus(3, "pool", false, "", false)),
                DapManager.threadStatuses(threads, Map.of(2, "breakpoint"), false, Set.of(), 1));
        assertEquals(
                List.of(
                        new DapModels.ThreadStatus(1, "main", true, "pause", false),
                        new DapModels.ThreadStatus(2, "worker", false, "", false),
                        new DapModels.ThreadStatus(3, "pool", true, "pause", false)),
                DapManager.threadStatuses(threads, Map.of(), true, Set.of(2), -1),
                "the whole program suspended: all but the one resumed on its own");
    }

    @Test
    void aPythonListeningForADebuggerIsAttachedToOverItsSocketAndStopLeavesItRunning() throws Exception {
        int running = count("RUNNING");
        onFx(() -> dap.startPythonAttach(dir, "localhost", adapter.port()));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        assertEquals("python", session.launchArgs.get("type"));
        Map<?, ?> connect = (Map<?, ?>) session.launchArgs.get("connect");
        assertEquals("localhost", connect.get("host"));
        assertEquals(adapter.port(), ((Number) connect.get("port")).intValue(), "JSON carries the port as a number");
        awaitEvents("RUNNING", running + 1);

        onFx(dap::stop);
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
        assertEquals(Boolean.FALSE, session.terminateDebuggee, "Stop detaches: debugpy would end the program");
    }

    @Test
    void aPythonListeningOnAnotherHostIsAttachedToThere() throws Exception {
        // A debugpy listening on an address that is not this machine's loopback: a container's, another machine's.
        // The attach used to connect to 127.0.0.1 whatever the host, and so never reached it.
        InetAddress elsewhere = nonLoopbackAddress();
        Assumptions.assumeTrue(elsewhere != null, "needs a network address besides loopback");
        try (FakeDebugAdapter remote = new FakeDebugAdapter(false, elsewhere)) {
            String host = elsewhere.getHostAddress();
            onFx(() -> dap.startPythonAttach(dir, host, remote.port()));
            FakeDebugAdapter.Session session = remote.awaitSession();
            session.awaitRequest("attach");
            assertEquals(host, ((Map<?, ?>) session.launchArgs.get("connect")).get("host"));
            onFx(dap::stop);
            assertTrue(session.disconnected.await(10, TimeUnit.SECONDS));
        }
    }

    /** An IPv4 address of an interface that is up and not loopback; null when the machine has none. */
    private static java.net.@org.jspecify.annotations.Nullable InetAddress nonLoopbackAddress() throws SocketException {
        for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp() || nic.isLoopback()) {
                continue;
            }
            for (InetAddress a : Collections.list(nic.getInetAddresses())) {
                if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
                    return a;
                }
            }
        }
        return null;
    }

    @Test
    void pauseDoesNothingWhenTheAdapterCannotListItsThreads() throws Exception {
        project();
        FakeDebugAdapter.Session session = launch();
        session.threadsFailure = "not now";

        onFx(dap::pause);
        session.awaitRequest("threads");
        session.threadsFailure = null;
        onFx(dap::pause);
        session.awaitRequest("pauseAll");

        assertEquals(1, session.pausedThreads.size(), "only the second Pause reached the adapter");
        assertEquals(List.of(), errors);
    }

    @Test
    void forceRunToCursorSetsEveryBreakpointAsideUntilTheNextStop() throws Exception {
        project();
        Path other = root.resolve("src/main/java/Other.java");
        breakpoints = List.of(
                new DapModels.FileBreakpoints(file, List.of(new DapModels.LineBreakpoint(1, null, null))),
                new DapModels.FileBreakpoints(other, List.of(new DapModels.LineBreakpoint(5, null, null))));
        adapter.memberBreakpoints = true;
        onFx(() -> dap.setMemberBreakpoints(
                List.of(new DapModels.MemberBreakpoint(false, "demo.Other#run", "", null, null))));
        FakeDebugAdapter.Session session = launch();
        session.awaitRequests("setBreakpoints", 2);
        session.awaitRequests("setFunctionBreakpoints", 1);
        stop(session, 7);

        onFx(() -> dap.forceRunToCursor(file, 3));
        session.awaitRequests("setBreakpoints", 4);
        session.awaitRequest("continue");
        assertEquals(other.toString(), session.breakpoints.get(2).getSource().getPath());
        assertEquals(List.of(), lines(session.breakpoints.get(2)), "the other file's breakpoints are set aside");
        assertEquals(file.toString(), session.breakpoints.get(3).getSource().getPath());
        assertEquals(List.of(4), lines(session.breakpoints.get(3)), "only the cursor line, not line 2's breakpoint");
        session.awaitRequests("setFunctionBreakpoints", 2);
        assertEquals(List.of(), session.functionBreakpoints.get(1), "no method breakpoint stops it either");

        session.framePath = file.toString();
        session.frameLine = 4; // the cursor line, 1-based
        stop(session, 7);
        session.awaitRequests("setBreakpoints", 6);
        session.awaitRequests("setFunctionBreakpoints", 3);
        assertEquals(List.of("demo.Other#run"), session.functionBreakpoints.get(2), "and they come back too");
        assertEquals(other.toString(), session.breakpoints.get(4).getSource().getPath());
        assertEquals(List.of(6), lines(session.breakpoints.get(4)), "the next stop puts them back");
        assertEquals(List.of(2), lines(session.breakpoints.get(5)));
    }

    @Test
    void hexValuesAskTheAdapterForHexadecimalNumbers() throws Exception {
        project();
        FakeDebugAdapter.Session session = launchAndStop();
        onFx(() -> dap.variables(1000, v -> {}));
        session.awaitRequest("variables");
        assertEquals(
                null,
                session.variableRequests
                        .get(session.variableRequests.size() - 1)
                        .getFormat(),
                "the adapter's own format by default");

        onFx(() -> {
            dap.setHexValues(true);
            dap.variables(1000, v -> {});
            dap.evaluateFull("x", 1, "watch", r -> {});
        });
        session.awaitRequests("variables", 2);
        session.awaitRequest("evaluate");
        assertTrue(session.variableRequests
                .get(session.variableRequests.size() - 1)
                .getFormat()
                .getHex());
        assertTrue(session.evaluateRequests
                .get(session.evaluateRequests.size() - 1)
                .getFormat()
                .getHex());
        assertTrue(dap.hexValues(), "the window keeps it for its next sessions");
    }

    @Test
    void runToCursorPlantsATemporaryBreakpointAndRemovesItAtTheNextStop() throws Exception {
        project();
        Path other = root.resolve("src/main/java/Other.java");
        breakpoints = List.of(
                new DapModels.FileBreakpoints(file, List.of(new DapModels.LineBreakpoint(1, null, null))),
                new DapModels.FileBreakpoints(other, List.of(new DapModels.LineBreakpoint(5, null, null))));
        FakeDebugAdapter.Session session = launch();
        session.awaitRequests("setBreakpoints", 2);

        onFx(() -> dap.runToCursor(file, 3)); // running: there is no paused thread to run from
        stop(session, 7);
        assertEquals(2, session.breakpoints.size(), "Run to Cursor while running sent nothing");

        onFx(() -> {
            dap.runToCursor(null, 3); // no file under the caret
            dap.runToCursor(file, 3);
        });
        session.awaitRequests("setBreakpoints", 3);
        session.awaitRequest("continue");
        assertEquals(file.toString(), session.breakpoints.get(2).getSource().getPath());
        assertEquals(List.of(2, 4), lines(session.breakpoints.get(2)), "the real breakpoint plus the cursor line");
        await("the resume", () -> "RUNNING".equals(lastState()));

        session.framePath = file.toString();
        session.frameLine = 4; // the cursor line, 1-based
        stop(session, 7);
        session.awaitRequests("setBreakpoints", 4);
        assertEquals(file.toString(), session.breakpoints.get(3).getSource().getPath());
        assertEquals(List.of(2), lines(session.breakpoints.get(3)), "only the user's own breakpoint is left");

        stop(session, 7);
        session.awaitDelivered();
        drainFx();
        assertEquals(4, session.breakpoints.size(), "a later stop has nothing to clean up");
    }

    /**
     * The window resumes some stops without showing them (a logpoint it writes itself, a recording breakpoint, filters
     * or a hit count that did not match, Thread Dump's pause): Run to Cursor cleared its temporary breakpoint at such a
     * stop and never reached the cursor. It goes on until the program stops there, or is not resumed from a stop.
     */
    @Test
    void runToCursorGoesOnPastAStopThatIsResumedAndEndsAtAStep() throws Exception {
        project();
        breakpoints =
                List.of(new DapModels.FileBreakpoints(file, List.of(new DapModels.LineBreakpoint(1, null, null))));
        FakeDebugAdapter.Session session = launch();
        session.awaitRequests("setBreakpoints", 1);
        stop(session, 7);

        onFx(() -> dap.runToCursor(file, 3));
        session.awaitRequests("setBreakpoints", 2);
        session.awaitRequests("continue", 1);
        await("the resume", () -> "RUNNING".equals(lastState()));

        stop(session, 7); // on the way: line 3 (1-based), e.g. a logpoint the window writes and resumes
        onFx(dap::resume);
        session.awaitRequests("continue", 2);
        session.awaitDelivered();
        drainFx();
        assertEquals(2, session.breakpoints.size(), "the temporary breakpoint stays for the rest of the trip");

        session.framePath = file.toString();
        session.frameLine = 4; // the cursor
        stop(session, 7);
        session.awaitRequests("setBreakpoints", 3);
        assertEquals(List.of(2), lines(session.breakpoints.get(2)), "there it has done its job");

        session.framePath = null;
        session.frameLine = 3;
        onFx(() -> dap.runToCursor(file, 3));
        session.awaitRequests("setBreakpoints", 4);
        stop(session, 7); // stopped on the way, and the user steps from there
        onFx(dap::stepOver);
        session.awaitRequest("next");
        assertEquals(5, session.breakpoints.size(), "a step ends the trip: " + session.requests);
        assertEquals(List.of(2), lines(session.breakpoints.get(4)));
    }

    /** A stop on the way that the window shows the user (a real breakpoint) ends the trip, as in VS Code and IntelliJ. */
    @Test
    void runToCursorEndsAtAStopShownOnTheWay() throws Exception {
        project();
        breakpoints =
                List.of(new DapModels.FileBreakpoints(file, List.of(new DapModels.LineBreakpoint(1, null, null))));
        FakeDebugAdapter.Session session = launch();
        session.awaitRequests("setBreakpoints", 1);
        stop(session, 7);
        onFx(() -> dap.runToCursor(file, 3));
        session.awaitRequests("setBreakpoints", 2);
        session.awaitRequests("continue", 1);
        await("the resume", () -> "RUNNING".equals(lastState()));

        stop(session, 7); // a breakpoint on the way, shown to the user
        onFx(dap::stopShown);
        session.awaitRequests("setBreakpoints", 3);
        assertEquals(
                List.of(2), lines(session.breakpoints.get(2)), "the user's breakpoints are back, the cursor's gone");
    }

    @Test
    void jumpToLineMovesTheStoppedThreadToTheAdaptersTarget() throws Exception {
        project();
        adapter.gotoTargets = true;
        FakeDebugAdapter.Session session = launch();
        List<String> jumpErrors = new CopyOnWriteArrayList<>();
        onFx(() -> {
            assertTrue(dap.supportsJumpToLine());
            dap.jumpToLine(file, 2, jumpErrors::add); // running: nothing to move
        });
        stop(session, 7);
        assertEquals(List.of(), session.gotoTargetRequests);

        session.gotoTargetIds = List.of(42, 43);
        onFx(() -> {
            dap.jumpToLine(null, 2, jumpErrors::add);
            dap.jumpToLine(file, 2, jumpErrors::add);
        });
        session.awaitRequest("goto");
        assertEquals(1, session.gotoTargetRequests.size());
        assertEquals(3, session.gotoTargetRequests.get(0).getLine(), "DAP lines are 1-based");
        assertEquals(
                file.toString(), session.gotoTargetRequests.get(0).getSource().getPath());
        assertEquals(7, session.gotoRequests.get(0).getThreadId());
        assertEquals(42, session.gotoRequests.get(0).getTargetId(), "the first target offered");
        assertEquals(List.of(), jumpErrors);
    }

    @Test
    void jumpToLineReportsALineWithNoTargetAndARefusalDifferently() throws Exception {
        project();
        adapter.gotoTargets = true;
        FakeDebugAdapter.Session session = launchAndStop();
        List<String> jumpErrors = new CopyOnWriteArrayList<>();
        Runnable jump = () -> dap.jumpToLine(file, 2, message -> {
            jumpErrors.add(message);
            event("jump-error");
        });

        onFx(jump); // no target on the line
        awaitEvents("jump-error", 1);
        session.gotoTargetsFailure = "Line 3 is outside the current function";
        onFx(jump);
        awaitEvents("jump-error", 2);
        session.gotoTargetsFailure = null;
        session.gotoTargetIds = List.of(42);
        session.gotoFailure = "Cannot jump into a finally block";
        onFx(jump);
        awaitEvents("jump-error", 3);

        assertEquals(
                List.of("", "Line 3 is outside the current function", "Cannot jump into a finally block"), jumpErrors);
        assertEquals(List.of(), errors, "a failed jump is the caller's to show");
        onFx(() -> assertEquals(DapManager.State.SUSPENDED, dap.state()));
    }

    @Test
    void anAdapterWithoutGotoTargetsDoesNotOfferJumpToLine() throws Exception {
        project();
        onFx(() -> assertFalse(dap.supportsJumpToLine(), "no session"));
        launch();
        onFx(() -> assertFalse(dap.supportsJumpToLine(), "java-debug does not advertise it"));
    }

    @Test
    void restartEndsTheSessionAndLaunchesTheSameProgramAgain() throws Exception {
        project();
        onFx(() -> dap.restart()); // nothing has been launched: nothing to restart
        assertEquals(0, adapter.sessionCount());
        FakeDebugAdapter.Session first = launch();

        onFx(dap::restart);

        assertTrue(first.disconnected.await(10, TimeUnit.SECONDS), "the first session is ended");
        FakeDebugAdapter.Session second = adapter.awaitSession();
        second.awaitRequest("launch");
        assertEquals("App", second.launchArgs.get("mainClass"));
        awaitEvents("RUNNING", 2);
        assertEquals(List.of("INACTIVE", "STARTING", "RUNNING", "INACTIVE", "STARTING", "RUNNING"), events());
        assertEquals(List.of(), errors);
    }

    @Test
    void anExceptionFilterChangedMidSessionIsSentToTheAdapter() throws Exception {
        project();
        onFx(() -> dap.setExceptionFilters(List.of("uncaught")));
        FakeDebugAdapter.Session session = launch();
        session.awaitRequest("setExceptionBreakpoints");
        assertEquals(
                List.of("uncaught"), List.of(session.exceptionBreakpoints.get(0).getFilters()));

        onFx(() -> dap.setExceptionFilters(List.of("caught", "uncaught")));
        session.awaitRequests("setExceptionBreakpoints", 2);
        assertEquals(
                List.of("caught", "uncaught"),
                List.of(session.exceptionBreakpoints.get(1).getFilters()));

        onFx(() -> dap.setExceptionFilters(null));
        session.awaitRequests("setExceptionBreakpoints", 3);
        assertEquals(List.of(), List.of(session.exceptionBreakpoints.get(2).getFilters()));
    }

    @Test
    void aContinuedEventForAnotherThreadLeavesTheStopOnScreen() throws Exception {
        project();
        FakeDebugAdapter.Session session = launchAndStop();
        int running = count("RUNNING");

        session.continued(9, false);
        session.awaitDelivered();
        drainFx();
        assertEquals(running, count("RUNNING"), "thread 7 is still stopped");
        onFx(() -> assertEquals(DapManager.State.SUSPENDED, dap.state()));

        session.continued(7, false);
        awaitEvents("RUNNING", running + 1);

        stop(session, 7);
        session.continued(9, true); // every thread, whichever one the event names
        awaitEvents("RUNNING", running + 2);
        onFx(() -> assertEquals(DapManager.State.RUNNING, dap.state()));
    }

    // --- evaluation -------------------------------------------------------------------------------------

    @Test
    void aHoverShowsAValueAndNothingForWhatCannotBeEvaluated() throws Exception {
        project();
        FakeDebugAdapter.Session session = launchAndStop();
        List<String> shown = new ArrayList<>();
        Consumer<String> show = value -> {
            synchronized (shown) {
                shown.add(value);
            }
            event("hover");
        };

        onFx(() -> dap.evaluateHover("count", 1, show));
        awaitEvents("hover", 1);
        onFx(() -> dap.evaluateHover("badName", 1, show));
        awaitEvents("hover", 2);

        assertEquals(Arrays.asList("val(count)", null), shown, "a keyword or a type name shows nothing");
        assertEquals("hover", session.evaluateRequests.get(0).getContext().toString());
        assertEquals(List.of(), errors);
    }

    @Test
    void anEvaluationTheAdapterRefusesCarriesItsMessage() throws Exception {
        project();
        launchAndStop();
        List<String> text = new CopyOnWriteArrayList<>();
        List<DapModels.EvalResult> full = new CopyOnWriteArrayList<>();

        onFx(() -> {
            dap.evaluate("badExpr", 1, "repl", r -> {
                text.add((r.failed() ? "failed:" : "") + r.text());
                event("evaluated");
            });
            dap.evaluateFull("badWatch", 1, "watch", r -> {
                full.add(r);
                event("evaluated");
            });
        });
        awaitEvents("evaluated", 2);

        assertEquals(List.of("failed:error: Cannot evaluate: badExpr"), text);
        assertTrue(full.get(0).failed());
        assertEquals("Cannot evaluate: badWatch", full.get(0).result());
        assertEquals(0, full.get(0).variablesReference());
    }

    @Test
    void withNoSessionEveryInspectionAnswersEmptyAtOnce() throws Exception {
        List<Object> answers = new ArrayList<>();
        onFx(() -> {
            dap.threads(answers::add);
            dap.stackTrace(7, answers::add);
            dap.scopes(1, answers::add);
            dap.variables(1000, answers::add);
            dap.evaluate("x", 1, "repl", r -> answers.add(r.text()));
            dap.evaluateFull("x", 1, "watch", r -> answers.add(r.result() + "/" + r.failed()));
            dap.evaluateHover("x", 1, answers::add);
            dap.setVariable(1000, "x", "2", answers::add); // nothing was set: no answer at all
            dap.selectThread(9, answers::add);
            dap.updateBreakpoints(new DapModels.FileBreakpoints(dir.resolve("A.java"), List.of()));
            dap.resume();
            dap.pause();
            dap.stepOver();
            dap.runToCursor(dir.resolve("A.java"), 1);
            dap.jumpToLine(dir.resolve("A.java"), 1, answers::add);
        });

        assertEquals(Arrays.asList(List.of(), List.of(), List.of(), List.of(), "", "/false", null, List.of()), answers);
        assertEquals(List.of(), errors);
        assertEquals(List.of(), events(), "no state change was announced");
        onFx(() -> {
            assertEquals(9, dap.currentThreadId(), "the selected thread is remembered for the next session");
            assertFalse(dap.isStepping());
            assertFalse(dap.sendProgramInput("typed"));
            assertFalse(dap.closeProgramInput());
        });
    }

    // --- a standalone adapter over stdio (a bash bridge to the scripted adapter plays debugpy) -----------

    /**
     * A stand-in for {@code python}: asked to import debugpy it succeeds, and started as the adapter it
     * connects its stdin/stdout to the scripted adapter's socket — the stdio transport, end to end, with no
     * interpreter and no debugpy.
     */
    private String standInPython() throws Exception {
        Path python = dir.resolve("python-stand-in");
        Files.writeString(
                python,
                "#!/bin/bash\nif [ \"$1\" = \"-c\" ]; then exit 0; fi\n" + "exec 3<>/dev/tcp/127.0.0.1/"
                        + adapter.port() + "\ncat <&3 &\ncat >&3\n");
        Files.setPosixFilePermissions(python, PosixFilePermissions.fromString("rwxr-xr-x"));
        return python.toString();
    }

    /** Debugging on with the stand-in interpreter, and its detection run to the end. */
    private String pythonDetected() throws Exception {
        String python = standInPython();
        CountDownLatch detected = new CountDownLatch(1);
        Boolean[] found = new Boolean[1];
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString(), true, python, false, "");
            dap.detectPython(ok -> {
                found[0] = ok;
                detected.countDown();
            });
        });
        assertTrue(detected.await(30, TimeUnit.SECONDS), "the probe finished");
        assertEquals(Boolean.TRUE, found[0], "the interpreter can import debugpy");
        onFx(() -> assertTrue(dap.isLanguageAvailable("python")));
        return python;
    }

    /**
     * Restart starts the session again only once the old adapter (and its program) has exited: started at once, a
     * program on a fixed port found the old one still holding it (LSP/DAP review 2026-12-06, M13). The stand-in
     * adapter here takes a second to exit when told to.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in interpreter is a bash script
    void restartWaitsForTheOldAdapterToExit() throws Exception {
        Path log = dir.resolve("adapter.log");
        Path python = dir.resolve("python-slow-exit");
        // Every way out takes a second and is logged: SIGTERM (the trap), and the end of stdin. Stop closes the
        // adapter's stdin before it sends SIGTERM, so `cat >&3` may end first; the script used to end there at once,
        // logging nothing, and on the macOS runner (a slower walk of the process table before the SIGTERM) that
        // read as the new adapter starting before the old one had exited. And it says goodbye on stderr as it goes,
        // as an adapter logging its shutdown does: Process.destroy() closed the adapter's pipes with the SIGTERM, so
        // its first word on the way out (on the macOS runner, bash reporting its killed `cat`) killed it with SIGPIPE
        // before the trap had logged anything, and Restart rightly went on (ProcessRegistry.destroyRoot).
        Files.writeString(
                python,
                "#!/bin/bash\nif [ \"$1\" = \"-c\" ]; then exit 0; fi\n"
                        + "echo start $$ >> '" + log + "'\n"
                        + "finish() { sleep 1; echo stopping >&2; echo exit $$ $1 >> '" + log + "'; exit 0; }\n"
                        + "trap 'finish TERM' TERM\n"
                        + "exec 3<>/dev/tcp/127.0.0.1/" + adapter.port() + "\ncat <&3 &\ncat >&3\nfinish EOF\n");
        Files.setPosixFilePermissions(python, PosixFilePermissions.fromString("rwxr-xr-x"));
        CountDownLatch detected = new CountDownLatch(1);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString(), true, python.toString(), false, "");
            dap.detectPython(ok -> detected.countDown());
        });
        assertTrue(detected.await(30, TimeUnit.SECONDS), "the probe finished");
        Path script = Files.writeString(dir.resolve("app.py"), "x = 1\n");
        onFx(() -> dap.startLaunch(script, "python", noPicker));
        FakeDebugAdapter.Session first = adapter.awaitSession();
        assertTrue(first.configured.await(10, TimeUnit.SECONDS));
        awaitEvents("RUNNING", 1);
        // What the next failure needs to name its cause (it fails on the macOS runner only, as [start, start]): was
        // the old adapter still running when Restart came, and what the session had said by then.
        List<String> before = Files.readAllLines(log);
        String old = before.isEmpty() ? "" : before.getFirst().replace("start ", "");
        boolean oldAlive = !old.isEmpty()
                && ProcessHandle.of(Long.parseLong(old))
                        .map(ProcessHandle::isAlive)
                        .orElse(false);
        List<String> eventsBefore = events();

        onFx(dap::restart);

        FakeDebugAdapter.Session second = adapter.awaitSession();
        assertTrue(second.configured.await(10, TimeUnit.SECONDS), "started again");
        List<String> lines = Files.readAllLines(log);
        assertEquals(
                List.of("start", "exit", "start"),
                lines.stream().map(l -> l.split(" ")[0]).toList(),
                () -> "the new adapter started only after the old one had exited; log=" + lines + ", old adapter "
                        + old + (oldAlive ? " running" : " gone") + " at Restart, events then=" + eventsBefore
                        + ", events=" + events() + ", errors=" + errors);
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in interpreter is a bash script
    void aPythonFileIsDebuggedThroughItsAdaptersStdinAndStdout() throws Exception {
        String python = pythonDetected();
        Path script =
                Files.writeString(Files.createDirectories(dir.resolve("py")).resolve("app.py"), "x = 1\n");
        breakpoints =
                List.of(new DapModels.FileBreakpoints(script, List.of(new DapModels.LineBreakpoint(0, null, null))));
        onFx(() -> {
            dap.setProgramArgs(List.of("--verbose", "in put"));
            dap.setExceptionFilters("python", List.of("uncaught"));
            dap.startLaunch(script, "python", noPicker);
        });

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertEquals(List.of(), errors);
        assertEquals("python", session.launchArgs.get("type"));
        assertEquals(script.toString(), session.launchArgs.get("program"));
        assertEquals(script.getParent().toString(), session.launchArgs.get("cwd"));
        assertEquals(python, session.launchArgs.get("python"), "the debuggee runs on the configured interpreter");
        assertEquals(List.of("--verbose", "in put"), session.launchArgs.get("args"));
        // Subprocesses are debugged (the default): debugpy names a port of its own for each one, asked for with
        // startDebugging, which the window answers with a session of its own.
        assertTrue(Boolean.TRUE.equals(session.initializeArgs.getSupportsStartDebuggingRequest()));
        assertEquals(true, session.launchArgs.get("subProcess"));
        assertTrue(session.configured.await(10, TimeUnit.SECONDS));
        assertEquals(script.toString(), session.breakpoints.get(0).getSource().getPath());
        assertEquals(
                List.of("uncaught"), List.of(session.exceptionBreakpoints.get(0).getFilters()));
        awaitEvents("RUNNING", 1);
        onFx(() -> assertEquals(script, dap.debugFile()));

        stop(session, 7);
        onFx(dap::stop);
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS), "the adapter is told the session is over");
        assertEquals("INACTIVE", lastState());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in interpreter is a bash script
    void aPythonLaunchTheAdapterRefusesEndsTheSessionWithItsMessage() throws Exception {
        pythonDetected();
        adapter.launchFailure = "No module named app";
        Path script = Files.writeString(dir.resolve("app.py"), "x = 1\n");

        onFx(() -> dap.startLaunch(script, "python", noPicker));

        await("the failure", () -> !errors.isEmpty());
        assertEquals("launch failed: No module named app", errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        onFx(() -> assertFalse(dap.isActive()));
    }

    /**
     * An adapter that dies while the session starts — {@code gdb -i dap} before GDB 14, a crashing debugpy — ended the
     * session with "Starting…" then "Not debugging" and nothing else: say so, with what it wrote to stderr. A later
     * session whose adapter Editora does not start (jdtls' java-debug, a remote js-debug) is not told the earlier one's
     * stderr.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in interpreter is a bash script
    void anAdapterThatDiesWhileStartingSaysSoWithItsStderr() throws Exception {
        Path python = dir.resolve("python-dies");
        Files.writeString(
                python,
                "#!/bin/bash\nif [ \"$1\" = \"-c\" ]; then exit 0; fi\necho 'Interpreter dap unrecognized' >&2\nexit 1\n");
        Files.setPosixFilePermissions(python, PosixFilePermissions.fromString("rwxr-xr-x"));
        CountDownLatch detected = new CountDownLatch(1);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString(), true, python.toString(), false, "");
            dap.detectPython(ok -> detected.countDown());
        });
        assertTrue(detected.await(30, TimeUnit.SECONDS), "the probe finished");
        Path script = Files.writeString(dir.resolve("app.py"), "x = 1\n");

        onFx(() -> dap.startLaunch(script, "python", noPicker));

        await("the failure", () -> !errors.isEmpty());
        assertEquals(
                Messages.tr("debug.error.adapterDied", DebugLanguages.PYTHON.displayName())
                        + "\nInterpreter dap unrecognized",
                errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        assertEquals(1, errors.size(), "reported once: " + errors);

        // A Java session (no stderr of its own) whose adapter drops the connection before the program runs.
        errors.clear();
        project();
        adapter.launchGate = new CompletableFuture<>();
        onFx(() -> dap.startLaunch(file, "java", noPicker, "", root));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        session.dropConnection();
        await("the failure", () -> !errors.isEmpty());
        assertEquals(
                List.of(Messages.tr("debug.error.adapterDied", DebugLanguages.JAVA.displayName())),
                errors,
                "the Python adapter's stderr is not this session's");
    }

    /**
     * An adapter that goes while its session runs, with no word that the program ended (GDB, Delve or debugpy
     * crashed or was killed), ended the session with "Not debugging" and nothing said (LSP/DAP review 2026-12-06, M2).
     */
    @Test
    void anAdapterThatExitsMidSessionSaysSo() throws Exception {
        project();
        FakeDebugAdapter.Session session = launch();
        errors.clear();

        session.dropConnection();

        await("the failure", () -> !errors.isEmpty());
        assertEquals(List.of(Messages.tr("debug.error.adapterExited", DebugLanguages.JAVA.displayName())), errors);
        await("the session to end", () -> "INACTIVE".equals(lastState()));
    }

    /**
     * A stdio adapter that died before Editora wrote {@code initialize} fails the write ("Could not connect to
     * debugpy: ClosedChannelException"), and that failure raced the adapter's exit, which says it died with what it
     * wrote to stderr ({@link #anAdapterThatDiesWhileStartingSaysSoWithItsStderr}, now and then in CI). The connect
     * failure leaves an exited adapter to its exit and reports only for one still running.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // `true` and `sleep` stand in for the adapter
    void aFailedConnectLeavesAnAdapterThatExitedToItsExit() throws Exception {
        Process exited = new ProcessBuilder("true").start();
        assertTrue(exited.waitFor(10, TimeUnit.SECONDS));
        long[] epoch = new long[1];
        List<CompletableFuture<Void>> decided = new ArrayList<>();
        onFx(() -> {
            epoch[0] = dap.beginSession();
            dap.setState(DapManager.State.STARTING);
            decided.add(dap.failConnect(epoch[0], exited, () -> "connect failed"));
        });
        decided.get(0).get(10, TimeUnit.SECONDS);
        onFx(() -> {}); // a failure it posted has run
        assertEquals(List.of(), errors, "its exit says why the session ended, with its stderr");

        Process running = new ProcessBuilder("sleep", "60").start();
        try {
            onFx(() -> dap.failConnect(epoch[0], running, () -> "connect failed"));
            await("the failure", () -> !errors.isEmpty());
            assertEquals(List.of("connect failed"), errors, "an adapter still running did not die: its connect failed");
        } finally {
            running.destroyForcibly();
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in interpreter is a bash script
    void anInterpreterThatIsGoneWhenTheSessionStartsIsReported() throws Exception {
        String python = pythonDetected();
        Files.delete(Path.of(python)); // uninstalled between the detection and the launch
        Path script = Files.writeString(dir.resolve("app.py"), "x = 1\n");

        onFx(() -> dap.startLaunch(script, "python", noPicker));

        await("the failure", () -> !errors.isEmpty());
        assertTrue(errors.get(0).startsWith("Could not start the debugger: "), errors.toString());
        assertTrue(errors.get(0).contains("python-stand-in"), errors.toString());
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        assertEquals(0, adapter.sessionCount());
    }

    @Test
    void aJdtlsFileWithNoNameToDeriveAClassFromCannotBeLaunched() throws Exception {
        Path nameless = dir.resolve("odd/.java");
        open(nameless, dir.resolve("odd"), "void main() {}\n");
        replies.put("vscode.java.resolveMainClass", p -> List.of());

        onFx(() -> dap.startLaunch(nameless, noPicker, ""));

        await("the failure", () -> !errors.isEmpty());
        assertEquals("No main class could be determined for this file.", errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
    }

    @Test
    void aScriptThatCannotBeReadEndsTheLaunchWithWhatWentWrong() throws Exception {
        Path missing = dir.resolve("scripts/gone");
        Files.createDirectories(missing.getParent());

        onFx(() ->
                dap.startCompactShebang(missing, 25, dir.resolve("jdk/bin/java").toString()));

        await("the failure", () -> !errors.isEmpty());
        assertTrue(errors.get(0).startsWith("Could not compile/launch gone: "), errors.toString());
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        assertEquals(0, adapter.sessionCount());
    }

    // --- a loose file is compiled first (a /bin/sh stand-in plays javac) --------------------------------

    /** A JDK folder whose {@code javac} is a script: records its arguments, then exits with {@code exit}. */
    private String standInJdk(String name, String body) throws Exception {
        Path bin = Files.createDirectories(dir.resolve(name).resolve("bin"));
        Path javac = bin.resolve("javac");
        Files.writeString(
                javac, "#!/bin/sh\nprintf '%s\\n' \"$@\" > '" + dir.resolve(name + "-args.txt") + "'\n" + body);
        Files.setPosixFilePermissions(javac, PosixFilePermissions.fromString("rwxr-xr-x"));
        return bin.resolve("java").toString(); // the debuggee's java: handed to the adapter, never started here
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in compiler is a /bin/sh script
    void aFileJdtlsListsNoMainClassForIsCompiledAndLaunchedByItsDeclaredClass() throws Exception {
        String jdkJava = standInJdk("jdk", "exit 0\n");
        Path loose = dir.resolve("loose/Start.java");
        open(loose, dir.resolve("loose"), "package demo;\n\npublic class Launcher {\n  void main() {}\n}\n");
        replies.put("vscode.java.resolveMainClass", p -> List.of());
        replies.put("vscode.java.resolveMainMethod", p -> List.of(Map.of("projectName", "loose_1a2b")));

        onFx(() -> dap.startLaunch(loose, noPicker, jdkJava));

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertEquals(List.of(), errors);
        assertEquals("demo.Launcher", session.launchArgs.get("mainClass"), "the declared type, not the file name");
        assertEquals("loose_1a2b", session.launchArgs.get("projectName"));
        assertEquals(jdkJava, ExitCodeWrappers.wrappedJava(session.launchArgs.get("javaExec")));
        assertEquals(loose.getParent().toString(), session.launchArgs.get("cwd"));
        List<String> javac = Files.readAllLines(dir.resolve("jdk-args.txt"));
        assertEquals("-g", javac.get(0), "local variables are kept for the debugger");
        assertEquals("-d", javac.get(1));
        assertEquals(loose.toString(), javac.get(3));
        Path classes = Path.of(javac.get(2));
        assertEquals(List.of(classes.toString()), session.launchArgs.get("classPaths"));
        assertTrue(Files.isDirectory(classes), "the classes stay for as long as the session runs");

        awaitEvents("RUNNING", 1);
        onFx(dap::stop);
        await("the temporary classes to be removed", () -> Files.notExists(classes));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in compiler is a /bin/sh script
    void aFileThatDoesNotCompileEndsTheLaunchWithTheCompilersOutput() throws Exception {
        String jdkJava = standInJdk("jdk", "echo 'Start.java:3: error: ; expected' >&2\nexit 1\n");
        Path loose = dir.resolve("loose/Start.java");
        open(loose, dir.resolve("loose"), "public class Start {\n  void main() {\n    int x\n  }\n}\n");
        replies.put("vscode.java.resolveMainClass", p -> List.of());

        onFx(() -> dap.startCompactSource(loose, jdkJava));

        await("the failure", () -> !errors.isEmpty());
        // javac's report is in the console, where its file:line is a link; the status line only says where.
        await("the report", () -> output.contains("stderr:Start.java:3: error: ; expected\n"));
        assertFalse(errors.get(0).contains("expected"), errors.get(0));
        await("the session to end", () -> "INACTIVE".equals(lastState()));
        assertEquals(0, adapter.sessionCount());
        List<String> javacArgs = Files.readAllLines(dir.resolve("jdk-args.txt"));
        Path classes = Path.of(javacArgs.get(javacArgs.indexOf("-d") + 1));
        await("the temp folder to be removed: nothing is left behind", () -> Files.notExists(classes));
    }

    @Test
    void compactSourceDebuggingIsOnlyForJavaFilesOfARecentEnoughRelease() throws Exception {
        Path script = dir.resolve("tool");
        List<String> refused = new ArrayList<>();
        onFx(() -> {
            for (Runnable start : List.<Runnable>of(
                    () -> dap.startCompactSource(script, ""),
                    () -> dap.startCompactSource(null, ""),
                    () -> dap.startCompactShebang(script, 24, ""))) {
                try {
                    start.run();
                    refused.add("started");
                } catch (IllegalArgumentException e) {
                    refused.add(e.getMessage());
                }
            }
        });

        assertEquals(
                List.of(
                        "Compact source debugging needs a .java file",
                        "Compact source debugging needs a .java file",
                        "Compact source debugging requires --source 25 or newer"),
                refused);
        assertEquals(List.of(), events());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the stand-in compiler is a /bin/sh script
    void aShebangScriptIsDebuggedThroughACopyTheUserNeverSees() throws Exception {
        String jdkJava = standInJdk("jdk", "exit 0\n");
        Path script = dir.resolve("scripts/tool");
        String source = "#!/usr/bin/env -S java --source 25\nvoid main() {\n  int answer = 42;\n}\n";
        open(script, dir.resolve("scripts"), source);
        replies.put("vscode.java.resolveMainMethod", p -> List.of(Map.of("projectName", "scripts_9f")));
        breakpoints =
                List.of(new DapModels.FileBreakpoints(script, List.of(new DapModels.LineBreakpoint(2, null, null))));

        onFx(() -> dap.startCompactShebang(script, 25, jdkJava));

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        assertEquals(List.of(), errors);
        List<String> javac = Files.readAllLines(dir.resolve("jdk-args.txt"));
        assertEquals(List.of("-g", "--release", "25", "-d"), javac.subList(0, 4));
        Path classes = Path.of(javac.get(4));
        Path copy = Path.of(javac.get(5));
        assertEquals(classes.resolve("tool.java"), copy);
        String compiled = Files.readString(copy);
        assertEquals(source.length(), compiled.length());
        assertTrue(compiled.startsWith(" ".repeat(34) + "\nvoid main()"), "the shebang is blanked, lines kept");
        assertEquals("tool", session.launchArgs.get("mainClass"));
        assertEquals("scripts_9f", session.launchArgs.get("projectName"));

        // The breakpoint is set in the copy the classes were compiled from …
        session.awaitRequest("setBreakpoints");
        assertEquals(copy.toString(), session.breakpoints.get(0).getSource().getPath());
        assertEquals(List.of(3), lines(session.breakpoints.get(0)));
        // … and what the adapter says about it is reported for the script itself.
        await("the adapter's answer", () -> events.contains("breakpoints:" + script));
        assertFalse(events().contains("breakpoints:" + copy));

        // Frames in the copy — or in its class, when the adapter names no source — read as the script.
        session.frames = List.of(
                FakeDebugAdapter.Session.frame(1, "tool.main()", copy.toString(), 3),
                FakeDebugAdapter.Session.frame(2, "tool$Helper.run()", null, 9),
                FakeDebugAdapter.Session.frame(3, "tool.lambda$0()", null, 4),
                FakeDebugAdapter.Session.frame(4, "java.lang.Thread.run()", null, 1),
                FakeDebugAdapter.Session.frame(
                        5, "Other.call()", dir.resolve("Other.java").toString(), 8));
        stop(session, 7);
        List<Path> shown = new ArrayList<>();
        for (DapModels.StackFrameInfo frame : stops.get(0)) {
            shown.add(frame.file());
        }
        assertEquals(Arrays.asList(script, script, script, null, dir.resolve("Other.java")), shown);

        // A breakpoint toggled mid-session goes to the copy as well.
        onFx(() -> dap.updateBreakpoints(
                new DapModels.FileBreakpoints(script, List.of(new DapModels.LineBreakpoint(1, null, null)))));
        session.awaitRequests("setBreakpoints", 2);
        assertEquals(copy.toString(), session.breakpoints.get(1).getSource().getPath());

        onFx(dap::stop);
        await("the copy and its classes to be removed", () -> Files.notExists(classes));
        assertEquals("INACTIVE", lastState());
    }

    // --- ending a session never holds the FX thread on the adapter (D5) ---------------------------------

    /**
     * Runs {@code trigger}, then watches the FX thread until the session has ended (one more INACTIVE), with
     * the adapter holding its {@code disconnect} answer, and fails if the FX thread is ever seen inside the
     * client's dispose wait — the bounded wait for that answer and the socket close, which froze the window on
     * every Stop and session end.
     */
    private void assertTheFxThreadNeverWaitsOnTheAdapter(FakeDebugAdapter.Session session, Runnable trigger)
            throws Exception {
        Thread[] fx = new Thread[1];
        onFx(() -> fx[0] = Thread.currentThread()); // before the trigger: this round trip must not wait on it
        int inactiveBefore = count("INACTIVE");
        trigger.run();
        List<String> seen = new ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (count("INACTIVE") <= inactiveBefore) {
            assertTrue(System.nanoTime() < deadline, () -> "the session never ended; events=" + events());
            for (StackTraceElement frame : fx[0].getStackTrace()) {
                if (frame.getClassName().equals(DapClient.class.getName())
                        && List.of("dispose", "finishDispose", "closeSocket").contains(frame.getMethodName())) {
                    seen.add(frame.getMethodName());
                }
            }
            Thread.onSpinWait();
        }
        assertTrue(
                seen.isEmpty(),
                () -> "the FX thread was seen " + seen.size() + " times waiting on the adapter in DapClient."
                        + new LinkedHashSet<>(seen));
        assertTrue(session.disconnected.await(10, TimeUnit.SECONDS), "the adapter was still told to disconnect");
    }

    @Test
    void stopReturnsAtOnceAndStillDisconnectsAndClosesTheConnection() throws Exception {
        project();
        CountDownLatch hold = new CountDownLatch(1);
        adapter.holdDisconnect = hold;
        FakeDebugAdapter.Session session = launch();

        assertTheFxThreadNeverWaitsOnTheAdapter(session, () -> Platform.runLater(dap::stop));

        hold.countDown();
        assertTrue(session.clientClosed.await(10, TimeUnit.SECONDS), "the connection is still closed afterwards");
    }

    @Test
    void aSessionTheAdapterEndsIsClosedOffTheFxThreadToo() throws Exception {
        project();
        CountDownLatch hold = new CountDownLatch(1); // an adapter that does not answer again in time
        adapter.holdDisconnect = hold;
        FakeDebugAdapter.Session session = launch();

        assertTheFxThreadNeverWaitsOnTheAdapter(session, session::terminate);
        hold.countDown();
    }
}
