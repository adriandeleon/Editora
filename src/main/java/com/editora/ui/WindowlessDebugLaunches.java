package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.build.BuildTool;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.JsLaunch;
import com.editora.editops.LineEndings;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.process.ExecTargets;
import com.editora.project.DebugLaunch;
import com.editora.project.ProjectServices;
import com.editora.project.TestRunTracker;
import com.editora.run.PythonRunPlan;
import com.editora.test.JdwpAttachRetry;
import com.editora.test.PytestScanner;
import com.editora.test.TestDebug;
import com.editora.test.TestRun;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The test launches of a folder's debugger with no window (docs/ade-debugger.md §2f, decision 5): the test at a line of
 * a file, planned off the FX thread from the file and the folder alone, as the IDE plans {@code test.debugAtCaret}
 * from a caret.
 *
 * <ul>
 *   <li><b>Java</b> (Maven, Gradle): the folder's test runs fork the test JVM suspended ({@link
 *       TestRunTracker#runDebug}); the file is opened on the folder's jdtls, and the debugger attaches once the JVM
 *       listens: Maven's on the port chosen here, polled as the Tests window polls it ({@link JdwpAttachRetry});
 *       Gradle's on the port its banner names.
 *   <li><b>Python</b>: the pytest node id of the test under debugpy, from the folder, with {@code unittest} to fall
 *       back on, as {@code PythonDebugLaunch} does.
 *   <li><b>Node</b>: the file under {@code node --test}, narrowed to the test by name ({@link JsLaunch#testArgsAt}),
 *       planned by {@link NodeRunLauncher} as Run plans it.
 * </ul>
 */
final class WindowlessDebugLaunches {

    private WindowlessDebugLaunches() {}

    /** Why a file is not one this debugger starts tests in. */
    static final String NOT_A_TEST_LANGUAGE = "With no IDE window, tests are debugged in Java (Maven, Gradle), Python"
            + " (pytest, unittest) and Node (node --test). Debug this one in an IDE window.";

    /**
     * The launch that debugs the test at {@code line} (1-based) of {@code file}, or its whole class or suite with
     * {@code wholeClass}. Reads the disk: off the FX thread.
     *
     * @throws IllegalStateException with why, when the file is not a test this debugger starts
     */
    static DebugLaunch test(ProjectServices services, Settings s, Path file, int line, boolean wholeClass) {
        if (!s.isDebugSupport()) {
            throw new IllegalStateException("Debugging is off in Settings (Debugging).");
        }
        if (!ExecTargets.runsHere(file)) {
            throw new IllegalStateException("This folder is on another machine: debug it in an IDE window.");
        }
        String name = String.valueOf(file.getFileName());
        String label = name + ":" + line;
        String text = readLf(file);
        if (name.endsWith(".java")) {
            return java(services, file, line, wholeClass, label);
        }
        if (PytestScanner.isTestFile(name)) {
            return python(services.root(), s, file, text, line, wholeClass, label);
        }
        if (JsLaunch.isTestFile(file)) {
            return node(services.root(), s, file, text, line, label);
        }
        throw new IllegalStateException(NOT_A_TEST_LANGUAGE);
    }

    // --- Java ---------------------------------------------------------------------------------------

    private static DebugLaunch java(ProjectServices services, Path file, int line, boolean wholeClass, String label) {
        TestRunTracker tests = services.tests();
        LspManager lsp = services.lsp();
        String text = readLf(file);
        Path root = services.root();
        Path serverRoot = Objects.requireNonNullElse(
                LspCoordinator.diskRoot(
                        new LspRootMemo.Key(root, file, LspServerRegistry.JAVA_SERVER_ID, lsp.looseRoot()), text),
                root);
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                AtomicBoolean stopped = new AtomicBoolean();
                AtomicBoolean opened = new AtomicBoolean();
                if (!lsp.isManaged(file)) {
                    lsp.openDocument(file, serverRoot, "java", text); // the attach is routed through it (jdtls)
                    opened.set(true);
                }
                Thread.ofVirtual()
                        .name("debug-test-attach")
                        .start(() -> attachJava(tests, lsp, dap, file, line, wholeClass, stopped, failed));
                return () -> {
                    stopped.set(true);
                    TestRun run = tests.last();
                    if (run != null && run.isRunning()) {
                        tests.stop(); // the build that forked the JVM ends with the session
                    }
                    if (opened.get()) {
                        Platform.runLater(() -> lsp.closeDocument(file));
                    }
                };
            }
        };
    }

    /**
     * Starts the debug run and attaches once its test JVM listens. Off the FX thread: it polls a port and waits for the
     * file to be served.
     */
    private static void attachJava(
            TestRunTracker tests,
            LspManager lsp,
            DapManager dap,
            Path file,
            int line,
            boolean wholeClass,
            AtomicBoolean stopped,
            Consumer<String> failed) {
        int mavenPort;
        try {
            mavenPort = JdwpAttachRetry.freeLoopbackPort();
        } catch (IOException e) {
            failed.accept("No free port for the test JVM: " + e.getMessage());
            return;
        }
        AtomicLong deadline = new AtomicLong(System.currentTimeMillis() + JdwpAttachRetry.DEADLINE_MS);
        AtomicInteger bannerPort = new AtomicInteger(-1);
        TestRunTracker.DebugRun run = tests.runDebug(file, line, wholeClass, mavenPort, out -> {
            if (TestDebug.isSurefireTestsBanner(out)) {
                deadline.set(System.currentTimeMillis() + JdwpAttachRetry.DEADLINE_MS); // the wait starts again here
            }
            int port = TestDebug.jdwpPort(out);
            if (port > 0) {
                bannerPort.set(port);
            }
        });
        if (run.refusal() != null || run.tool() == null) {
            failed.accept(Objects.requireNonNullElse(run.refusal(), "The test run did not start."));
            return;
        }
        boolean maven = run.tool() == BuildTool.MAVEN;
        while (!stopped.get()) {
            int port = maven ? mavenPort : bannerPort.get();
            if (port > 0
                    && JdwpAttachRetry.probe("127.0.0.1", port, JdwpAttachRetry.PROBE_TIMEOUT_MS)
                            == JdwpAttachRetry.Probe.ACCEPTING
                    && served(lsp, file)) { // java-debug starts through the jdtls that serves the file
                int at = port;
                Platform.runLater(() -> {
                    if (!stopped.get()) {
                        dap.startAttach(file, "localhost", at);
                    }
                });
                return;
            }
            TestRun now = tests.last();
            if (now == null || !now.isRunning()) {
                failed.accept("The test run ended before its JVM waited for the debugger: the build may have"
                        + " failed (test_results says how it went).");
                return;
            }
            if (System.currentTimeMillis() > deadline.get()) {
                tests.stop();
                failed.accept("The test JVM did not wait for the debugger within " + JdwpAttachRetry.DEADLINE_MS / 1000
                        + " s.");
                return;
            }
            sleep(JdwpAttachRetry.INTERVAL_MS);
        }
    }

    /** Whether the folder's jdtls serves {@code file} yet (it may still be starting). */
    private static boolean served(LspManager lsp, Path file) {
        try {
            return WindowMcpBridge.mcpOnFx(() -> lsp.isManaged(file));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --- Python -------------------------------------------------------------------------------------

    private static DebugLaunch python(
            Path root, Settings s, Path file, String text, int line, boolean wholeClass, String label) {
        PytestScanner.TestTarget target = PytestScanner.atLine(text, line - 1);
        if (wholeClass && target != null && target.className() != null) {
            target = new PytestScanner.TestTarget(target.line(), target.endLine(), target.className(), null);
        }
        String relative = root.relativize(file).toString().replace('\\', '/');
        List<String> pytest = List.of(PytestScanner.nodeId(relative, target));
        List<String> unittest = PythonDebugLaunch.unittestFallback(text, relative, target);
        Path dir = Objects.requireNonNullElse(file.getParent(), root);
        PythonRunPlan.Request request = PythonRunPlan.Request.file(
                file,
                root,
                ExecTargets.forPath(file).toTargetPath(file),
                List.of(),
                PythonDebugLaunch.firstLine(text),
                "",
                PythonRunLauncher.setting(dir, s));
        PythonRunPlan.Host host = PythonRunLauncher.hostFor(dir);
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.detectPython(
                        found -> { // debugpy is looked for at each start: it may have been installed since
                            if (!found) {
                                failed.accept(
                                        "debugpy is not installed for this folder's Python (Settings → Debugging).");
                                return;
                            }
                            dap.setProgramArgs(List.of());
                            dap.setPythonPlan(request, host);
                            dap.startPythonTest(file, pytest, unittest, root);
                        });
                return null;
            }
        };
    }

    // --- Node ---------------------------------------------------------------------------------------

    private static DebugLaunch node(Path root, Settings s, Path file, String text, int line, String label) {
        List<String> nodeArgs = new ArrayList<>(List.of("--test"));
        nodeArgs.addAll(JsLaunch.testArgsAt(text, line - 1)); // Node's test pattern, Deno's test name
        NodeRunLauncher.Ready ready = NodeRunLauncher.planNow(new NodeRunLauncher.Spec(
                file, root, "", s.getNodePath(), List.of(), List.copyOf(nodeArgs), false, Map.of(), null));
        String problem = ready.plan().error() != null
                ? ready.plan().error()
                : NodeDebugConfigs.nodeRuns(ready, file)
                        ? JsLaunch.launchProblemKey(String.valueOf(file.getFileName()), null)
                        : null;
        if (problem != null) {
            throw new IllegalStateException(tr(problem, "?"));
        }
        DapManager.JsProgram planned = NodeDebugConfigs.fromRunPlan(
                ready.plan().argv(), ready.target(), ready.plan().env(), ready.dir());
        DapManager.JsProgram program =
                planned != null && NodeDebugConfigs.debuggableRuntime(planned.runtime()) ? planned : null;
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.detectJs(found -> {
                    if (!found) {
                        failed.accept("vscode-js-debug is not installed (Settings → Debugging).");
                        return;
                    }
                    dap.setProgramArgs(List.of());
                    dap.setJsProjectRoot(root);
                    dap.setJsNodeArgs(program == null ? nodeArgs : List.of());
                    dap.setJsProgram(program);
                    dap.startLaunch(file, "javascript", (options, chosen) -> chosen.accept(null), "", null);
                });
                return null;
            }
        };
    }

    // --- parts ----------------------------------------------------------------------------------------

    private static String readLf(Path file) {
        try {
            return LineEndings.toLf(Files.readString(file));
        } catch (IOException | UncheckedIOException e) {
            throw new IllegalStateException("Could not read " + file.getFileName() + ": " + e.getMessage());
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
