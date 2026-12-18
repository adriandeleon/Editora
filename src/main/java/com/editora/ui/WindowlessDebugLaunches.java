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
import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.JsLaunch;
import com.editora.editops.LineEndings;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.process.ExecTargets;
import com.editora.process.ProgramArgs;
import com.editora.project.DebugLaunch;
import com.editora.project.ProjectServices;
import com.editora.project.TestRunTracker;
import com.editora.run.PythonRunPlan;
import com.editora.run.RunConfigWorkingDirectory;
import com.editora.run.ScriptRunCommand;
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
                        .start(() -> attachJava(
                                tests,
                                lsp,
                                dap,
                                file,
                                (port, out) -> tests.runDebug(file, line, wholeClass, port, out),
                                stopped,
                                failed));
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
    static void attachJava(
            TestRunTracker tests,
            LspManager lsp,
            DapManager dap,
            Path file,
            java.util.function.BiFunction<Integer, Consumer<String>, TestRunTracker.DebugRun> startRun,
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
        TestRunTracker.DebugRun run = startRun.apply(mavenPort, out -> {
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

    /**
     * Debug Tests (§2f): every test of the folder, as Run Tests runs them, with the test JVM waiting for the debugger.
     * Maven and Gradle; the attach goes through the folder's jdtls, opened on one of the build's Java test files. Reads
     * the disk: off the FX thread.
     *
     * @throws IllegalStateException with why, when the folder has no such build or no Java test file
     */
    static DebugLaunch suite(ProjectServices services, Settings s) {
        if (!s.isDebugSupport()) {
            throw new IllegalStateException(tr("ade.debugStart.off"));
        }
        Path root = services.root();
        if (!ExecTargets.runsHere(root)) {
            throw new IllegalStateException(tr("ade.debugStart.remote"));
        }
        Path file = firstJavaTest(root);
        if (file == null) {
            throw new IllegalStateException(tr("ade.debugStart.noJavaTests"));
        }
        TestRunTracker tests = services.tests();
        LspManager lsp = services.lsp();
        String text = readLf(file);
        Path serverRoot = Objects.requireNonNullElse(
                LspCoordinator.diskRoot(
                        new LspRootMemo.Key(root, file, LspServerRegistry.JAVA_SERVER_ID, lsp.looseRoot()), text),
                root);
        String label = tr("ade.debugStart.suiteLabel", String.valueOf(root.getFileName()));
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
                    lsp.openDocument(file, serverRoot, "java", text);
                    opened.set(true);
                }
                Thread.ofVirtual()
                        .name("debug-suite-attach")
                        .start(() -> attachJava(tests, lsp, dap, file, tests::runDebugSuite, stopped, failed));
                return () -> {
                    stopped.set(true);
                    TestRun run = tests.last();
                    if (run != null && run.isRunning()) {
                        tests.stop();
                    }
                    if (opened.get()) {
                        Platform.runLater(() -> lsp.closeDocument(file));
                    }
                };
            }
        };
    }

    /** Starts a Maven or Gradle run with its app's JVM waiting for the debugger ({@link AdeConfigRuns#startDebug}). */
    @FunctionalInterface
    interface BuildRunStarter {
        /** Starts it; {@code port} is where a Maven run's JVM listens (a Gradle one's names its own). Blocking. */
        AdeConfigRuns.Run start(int port) throws IOException;
    }

    /** How long a Maven or Gradle run may build before its app waits for the debugger: a first build downloads. */
    static final long BUILD_RUN_DEADLINE_MS = 10 * 60_000;

    /**
     * The launch that debugs {@code cfg}, a Maven or Gradle run read off the project's files ({@link
     * AdeConfigRuns#debugsBuildRun}): {@code starter} starts it as the Run pane's Start does (under Running, with its
     * log and Stop), its app's JVM waiting for the debugger, which attaches once it listens through the folder's jdtls,
     * opened on the build's first Java source file. Ending the session stops the run. Reads the disk: off the FX
     * thread.
     *
     * @throws IllegalStateException with why, when it cannot be debugged here
     */
    static DebugLaunch buildRun(ProjectServices services, Settings s, RunConfiguration cfg, BuildRunStarter starter) {
        if (!s.isDebugSupport()) {
            throw new IllegalStateException(tr("ade.debugStart.off"));
        }
        Path root = services.root();
        if (!ExecTargets.runsHere(root)) {
            throw new IllegalStateException(tr("ade.debugStart.remote"));
        }
        if (!AdeConfigRuns.debugsBuildRun(cfg)) {
            throw new IllegalStateException(tr("ade.debugStart.configInIde", AdeConfigRuns.kindName(cfg.type())));
        }
        Path file = firstJavaSource(root);
        if (file == null) {
            throw new IllegalStateException(tr("ade.debugStart.noJavaSource"));
        }
        boolean maven = AdeConfigRuns.MAVEN.equals(cfg.type());
        int port;
        try {
            port = maven ? JdwpAttachRetry.freeLoopbackPort() : -1;
        } catch (IOException e) {
            throw new IllegalStateException("No free port for the app's JVM: " + e.getMessage());
        }
        LspManager lsp = services.lsp();
        String text = readLf(file);
        Path serverRoot = Objects.requireNonNullElse(
                LspCoordinator.diskRoot(
                        new LspRootMemo.Key(root, file, LspServerRegistry.JAVA_SERVER_ID, lsp.looseRoot()), text),
                root);
        String label = cfg.name();
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                AtomicBoolean stopped = new AtomicBoolean();
                AtomicBoolean opened = new AtomicBoolean();
                java.util.concurrent.atomic.AtomicReference<AdeConfigRuns.@Nullable Run> started =
                        new java.util.concurrent.atomic.AtomicReference<>();
                if (!lsp.isManaged(file)) {
                    lsp.openDocument(file, serverRoot, "java", text); // the attach is routed through it (jdtls)
                    opened.set(true);
                }
                Thread.ofVirtual().name("debug-app-attach").start(() -> {
                    AdeConfigRuns.Run run;
                    try {
                        run = starter.start(port);
                    } catch (IOException | RuntimeException e) {
                        failed.accept(tr("ade.configs.startFailed", label, String.valueOf(e.getMessage())));
                        return;
                    }
                    started.set(run);
                    if (stopped.get()) {
                        AdeConfigRuns.stop(run); // the session ended while it started
                        return;
                    }
                    attachApp(lsp, dap, file, run, maven ? port : -1, stopped, failed);
                });
                return () -> {
                    stopped.set(true);
                    AdeConfigRuns.Run run = started.get();
                    if (run != null && run.process().isAlive()) {
                        AdeConfigRuns.stop(run); // the build and the app it forked end with the session
                    }
                    if (opened.get()) {
                        Platform.runLater(() -> lsp.closeDocument(file));
                    }
                };
            }
        };
    }

    /**
     * Attaches once {@code run}'s app JVM listens: on {@code port}, else (-1, Gradle) on the port the banner in its log
     * names. Off the FX thread: it polls the port and the log.
     */
    private static void attachApp(
            LspManager lsp,
            DapManager dap,
            Path file,
            AdeConfigRuns.Run run,
            int port,
            AtomicBoolean stopped,
            Consumer<String> failed) {
        long deadline = System.currentTimeMillis() + BUILD_RUN_DEADLINE_MS;
        while (!stopped.get()) {
            int at = port > 0 ? port : bannerPort(run.log());
            if (at > 0
                    && JdwpAttachRetry.probe("127.0.0.1", at, JdwpAttachRetry.PROBE_TIMEOUT_MS)
                            == JdwpAttachRetry.Probe.ACCEPTING
                    && served(lsp, file)) {
                Platform.runLater(() -> {
                    if (!stopped.get()) {
                        dap.startAttach(file, "localhost", at);
                    }
                });
                return;
            }
            if (!run.process().isAlive()) {
                failed.accept(
                        tr("ade.debugStart.appEnded", run.name(), run.log().toString()));
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                AdeConfigRuns.stop(run);
                failed.accept(tr(
                        "ade.debugStart.appNoWait",
                        run.name(),
                        BUILD_RUN_DEADLINE_MS / 60_000,
                        run.log().toString()));
                return;
            }
            sleep(JdwpAttachRetry.INTERVAL_MS);
        }
    }

    /** The port the JVM banner in {@code log} names ({@code Listening for transport dt_socket at address: 5005}), else -1. */
    static int bannerPort(Path log) {
        try (java.util.stream.Stream<String> lines = Files.lines(log, java.nio.charset.StandardCharsets.UTF_8)) {
            return lines.mapToInt(TestDebug::jdwpPort)
                    .filter(p -> p > 0)
                    .findFirst()
                    .orElse(-1);
        } catch (IOException | UncheckedIOException e) {
            return -1;
        }
    }

    /**
     * The first Java source file of the build under {@code root} ({@code src/main/java}, sorted by path so the same file
     * routes every time), else its first Java test file; null when there is none.
     */
    static @Nullable Path firstJavaSource(Path root) {
        Path dir = root.resolve("src/main/java");
        if (Files.isDirectory(dir)) {
            try (java.util.stream.Stream<Path> walk = Files.walk(dir, TEST_DEPTH)) {
                Path found = walk.filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
                        .sorted()
                        .findFirst()
                        .orElse(null);
                if (found != null) {
                    return found;
                }
            } catch (IOException | UncheckedIOException e) {
                // unreadable: the tests may do
            }
        }
        return firstJavaTest(root);
    }

    /** How deep {@link #firstJavaTest} looks under a test source folder. */
    private static final int TEST_DEPTH = 12;

    /**
     * The first Java test file of the build under {@code root} (Maven's and Gradle's {@code src/test/java}, then any
     * {@code src/test}), sorted by path so the same file routes every time; null when there is none.
     */
    static @Nullable Path firstJavaTest(Path root) {
        for (Path dir : List.of(root.resolve("src/test/java"), root.resolve("src/test"))) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (java.util.stream.Stream<Path> walk = Files.walk(dir, TEST_DEPTH)) {
                Path found = walk.filter(p -> p.toString().endsWith(".java") && Files.isRegularFile(p))
                        .sorted()
                        .findFirst()
                        .orElse(null);
                if (found != null) {
                    return found;
                }
            } catch (IOException | UncheckedIOException e) {
                // unreadable: look in the next folder
            }
        }
        return null;
    }

    // --- run configurations ---------------------------------------------------------------------------

    /**
     * The launch that debugs {@code cfg} (already rebased onto the folder, {@link AdeConfigRuns#rebased}) with no
     * window (§2f, decision 5): a Python script or module under debugpy, or a Node.js program under js-debug, planned
     * as Run plans it, with the configuration's arguments, environment and working folder. Reads the disk: off the FX
     * thread.
     *
     * @throws IllegalStateException with why, when the configuration cannot be debugged here as it is
     */
    static DebugLaunch configuration(ProjectServices services, Settings s, RunConfiguration cfg) {
        if (!s.isDebugSupport()) {
            throw new IllegalStateException(tr("ade.debugStart.off"));
        }
        Path root = services.root();
        List<String> args;
        List<String> options;
        try {
            args = ProgramArgs.parse(cfg.args());
        } catch (ProgramArgs.UnclosedQuoteException e) {
            throw new IllegalStateException(tr("status.run.argsUnclosedQuote", String.valueOf(e.quote())));
        }
        try {
            options = ProgramArgs.parse(cfg.interpreterOptions());
        } catch (ProgramArgs.UnclosedQuoteException e) {
            throw new IllegalStateException(
                    tr("status.run.optionsUnclosedQuote", cfg.name(), String.valueOf(e.quote())));
        }
        if (ScriptRunCommand.isPython(cfg.type())) {
            return pythonConfig(root, s, cfg, args, options);
        }
        if (ScriptRunCommand.NODE.equals(cfg.type())) {
            return nodeConfig(root, s, cfg, args, options);
        }
        if (ScriptRunCommand.NPM.equals(cfg.type())) {
            return npmConfig(root, s, cfg, args);
        }
        throw new IllegalStateException(tr("ade.debugStart.configInIde", AdeConfigRuns.kindName(cfg.type())));
    }

    private static DebugLaunch pythonConfig(
            Path root, Settings s, RunConfiguration cfg, List<String> args, List<String> options) {
        boolean module = ScriptRunCommand.PYTHON_MODULE.equals(cfg.type());
        if (cfg.target().isBlank()) {
            throw new IllegalStateException(tr("status.run.configNeedsTarget", cfg.name()));
        }
        Path cwd = RunConfigWorkingDirectory.resolve(cfg, root);
        if (cwd == null) {
            throw new IllegalStateException(tr("status.run.configNeedsWorkingDir", cfg.name()));
        }
        ScriptConfigPlan plan = ScriptConfigPlan.of(cfg, root, root, cwd, false, false);
        if (plan.dirMissing()) {
            throw new IllegalStateException(tr("status.run.workingDirMissing", cfg.name(), cwd.toString()));
        }
        Path script = plan.script();
        if (!module && (script == null || plan.scriptMissing())) {
            throw new IllegalStateException(
                    script == null
                            ? tr("status.run.configNeedsTarget", cfg.name())
                            : tr("status.run.scriptMissing", cfg.name(), script.toString()));
        }
        RuntimeException envError = plan.envError();
        if (envError != null) {
            throw new IllegalStateException(String.valueOf(envError.getMessage()));
        }
        Path anchor = module || script == null ? cwd.resolve("__main__.py") : script;
        String target =
                module ? cfg.target().strip() : ExecTargets.forPath(anchor).toTargetPath(anchor);
        PythonRunPlan.Request request = new PythonRunPlan.Request(
                anchor,
                root,
                target,
                false,
                List.of(),
                module ? null : plan.firstLine(),
                cfg.interpreter(),
                options,
                "",
                PythonRunLauncher.setting(cwd, s),
                plan.env());
        PythonRunPlan.Host host = PythonRunLauncher.hostFor(cwd);
        String label = cfg.name().isBlank() ? String.valueOf(anchor.getFileName()) : cfg.name();
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.detectPython(found -> {
                    if (!found) {
                        failed.accept(tr("ade.debugStart.noDebugpy"));
                        return;
                    }
                    dap.setProgramArgs(List.of());
                    dap.setPythonPlan(request, host);
                    if (module) {
                        dap.startPythonModule(anchor, target, args, cwd);
                    } else {
                        dap.startPythonScript(anchor, args, cwd);
                    }
                });
                return null;
            }
        };
    }

    /**
     * An npm script under vscode-js-debug, as the IDE window's Debug launches one ({@code NodeDebugLaunch}): the
     * folder's package manager runs {@code run <script>} with js-debug attached to the Node.js processes it starts.
     * The ADE's chat folder is trusted (a session opens only on one), so npm's own trust gate is not asked again, as
     * the Run pane's Start does not ask it.
     */
    static DebugLaunch npmConfig(Path root, Settings s, RunConfiguration cfg, List<String> args) {
        if (cfg.target().isBlank()) {
            throw new IllegalStateException(tr("status.run.configNeedsTarget", cfg.name()));
        }
        DebugPlanning.NodeRead read = DebugPlanning.readNode(cfg, root);
        Path cwd = read.cwd();
        if (cwd == null) {
            throw new IllegalStateException(tr("status.run.configNeedsWorkingDir", cfg.name()));
        }
        if (!Files.isDirectory(cwd)) {
            throw new IllegalStateException(tr("status.run.workingDirMissing", cfg.name(), cwd.toString()));
        }
        RuntimeException envError = read.envError();
        if (envError != null) {
            throw new IllegalStateException(String.valueOf(envError.getMessage()));
        }
        com.editora.build.NpmPackageManager.Detection detected = read.npm();
        if (detected == null) { // a folder on another host: js-debug runs here
            throw new IllegalStateException(
                    tr("status.debug.nodeConfigRemote", tr("settings.runConfig.type." + cfg.type())));
        }
        String override = s.getNpmCommand();
        List<String> manager = com.editora.build.BuildExecutable.resolve(
                List.of(),
                com.editora.build.NpmPackageManager.overrideApplies(override, detected.manager()) ? override : "",
                detected.manager());
        Map<String, String> env = new java.util.LinkedHashMap<>(NpmRunSupport.environment(System.getenv("NO_COLOR")));
        env.putAll(read.env());
        DapManager.JsProgram program =
                NodeDebugConfigs.forPackageManager(ScriptRunCommand.npm(manager, cfg.target(), args), cwd, env);
        if (program == null) {
            throw new IllegalStateException(
                    tr("status.debug.configTypeUnsupported", tr("settings.runConfig.type." + cfg.type())));
        }
        Path anchor = cwd.resolve("package.json");
        String label = cfg.name().isBlank() ? cfg.target().strip() : cfg.name();
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.detectJs(found -> {
                    if (!found) {
                        failed.accept(tr("ade.debugStart.noJsDebug"));
                        return;
                    }
                    dap.setProgramArgs(List.of());
                    dap.setJsProjectRoot(root);
                    dap.setJsNodeArgs(List.of());
                    dap.setJsProgram(program);
                    dap.startLaunch(anchor, "javascript", (choices, chosen) -> chosen.accept(null), "", null);
                });
                return null;
            }
        };
    }

    private static DebugLaunch nodeConfig(
            Path root, Settings s, RunConfiguration cfg, List<String> args, List<String> options) {
        DebugPlanning.NodeRead read = DebugPlanning.readNode(cfg, root);
        Path cwd = read.cwd();
        if (cwd == null) {
            throw new IllegalStateException(tr("status.run.configNeedsWorkingDir", cfg.name()));
        }
        if (!Files.isDirectory(cwd)) { // said now, as Python's plan says it, not by the adapter once it starts
            throw new IllegalStateException(tr("status.run.workingDirMissing", cfg.name(), cwd.toString()));
        }
        RuntimeException envError = read.envError();
        if (envError != null) {
            throw new IllegalStateException(String.valueOf(envError.getMessage()));
        }
        Path script = read.script();
        if (script == null || read.scriptMissing()) {
            throw new IllegalStateException(tr("status.run.scriptMissing", cfg.name(), String.valueOf(script)));
        }
        NodeRunLauncher.Ready ready = NodeRunLauncher.planNow(new NodeRunLauncher.Spec(
                script,
                root,
                cfg.interpreter(),
                s.getNodePath(),
                args,
                options,
                false,
                read.env(),
                cfg.workingDir().isBlank() ? null : cwd));
        String error = ready.plan().error();
        if (error != null) {
            throw new IllegalStateException(tr(error));
        }
        DapManager.JsProgram program = NodeDebugConfigs.fromRunPlan(
                ready.plan().argv(), ready.target(), ready.plan().env(), ready.dir());
        if (program == null || !NodeDebugConfigs.debuggableRuntime(program.runtime())) {
            throw new IllegalStateException(
                    tr("status.debug.configTypeUnsupported", tr("settings.runConfig.type." + cfg.type())));
        }
        String label = cfg.name().isBlank() ? String.valueOf(script.getFileName()) : cfg.name();
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.detectJs(found -> {
                    if (!found) {
                        failed.accept(tr("ade.debugStart.noJsDebug"));
                        return;
                    }
                    dap.setProgramArgs(List.of());
                    dap.setJsProjectRoot(root);
                    dap.setJsNodeArgs(List.of());
                    dap.setJsProgram(program);
                    dap.startLaunch(script, "javascript", (choices, chosen) -> chosen.accept(null), "", null);
                });
                return null;
            }
        };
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
