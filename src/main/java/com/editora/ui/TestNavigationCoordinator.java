package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.scene.control.Tab;

import com.editora.build.BuildTool;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.run.RunnerPaths;
import com.editora.run.StackTraceLinks;
import com.editora.search.SourceFileFinder;
import com.editora.test.CoverageRuns;
import com.editora.test.JavaTestScanner;
import com.editora.test.PytestScanner;
import com.editora.test.TestNode;
import com.editora.test.TestRunRecognizer;
import com.editora.test.TestSourceLocator;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Routes test and stack locations and applies project gutter eligibility. */
final class TestNavigationCoordinator {
    interface Host {

        EditorArea editorArea();

        ConfigManager config();

        ProjectManager projects();

        @Nullable
        Project windowProject();

        ToolWindowManager toolWindows();

        LspManager lspManager();

        ToolWindow testResultsToolWindow();

        WindowChromeCoordinator chrome();

        FileWorkflowCoordinator fileWorkflows();

        WindowSessionCoordinator sessions();

        CoordinatorHost coordinatorHost();

        List<BuildCoordinator> buildCoordinators();

        RunCoordinator runCoordinator();

        /** The window's debugger (Debug Test on a Python test). */
        default @Nullable DebugCoordinator debugCoordinator() {
            return null;
        }

        TestRunCoordinator testRunCoordinator();

        LspCoordinator lspCoordinator();

        boolean isLocalBuffer(EditorBuffer b);

        boolean lspEnabled();

        void openAndGoto(Path file, int line0, int col0);

        void setStatus(String message);

        @Nullable
        EditorBuffer activeBuffer();

        @Nullable
        EditorBuffer bufferOf(@Nullable Tab tab);

        /** {@link #bufferOf}, building the editor of a restored tab the session restore has not reached yet. */
        @Nullable
        EditorBuffer ensureBuffer(@Nullable Tab tab);

        @Nullable
        Tab tabForPath(Path file);
    }

    private final Host host;

    TestNavigationCoordinator(Host host) {
        this.host = host;
        this.pythonTests = new PythonTestRunner(new PythonTestRunner.Host() {
            @Override
            public RunCoordinator runCoordinator() {
                return host.runCoordinator();
            }

            @Override
            public TestRunCoordinator testRunCoordinator() {
                return host.testRunCoordinator();
            }

            @Override
            public @Nullable Path projectRoot() {
                return TestNavigationCoordinator.this.projectRoot();
            }

            @Override
            public String interpreterChoice() {
                return host.config().getWorkspaceState().getPythonInterpreter();
            }

            @Override
            public Settings settings() {
                return host.config().getSettings();
            }

            @Override
            public void setStatus(String message) {
                host.setStatus(message);
            }

            @Override
            public void openAndGoto(Path file, int line0, int col0) {
                host.openAndGoto(file, line0, col0);
            }

            @Override
            public boolean canDebug(@Nullable Path where) {
                return host.debugCoordinator() != null
                        && host.debugCoordinator().debugEffectiveFor("python", where);
            }

            @Override
            public void debugTests(
                    Path anchor, Path cwd, List<String> pytestIds, List<String> unittestIds, @Nullable String label) {
                if (host.debugCoordinator() != null) {
                    host.debugCoordinator().python.debugPythonTests(anchor, cwd, pytestIds, unittestIds, label);
                }
            }

            @Override
            public void openFrame(TestNode node, Runnable fallback) {
                StackTraceLinks.Link frame = TestRunCoordinator.firstFrame(node.stackTrace(), node.sourceFileHint());
                if (frame == null) {
                    fallback.run();
                } else {
                    openRunLink(frame, fallback);
                }
            }
        });
    }

    /** Python tests (pytest, else unittest) — the gutter ▶ of a test file, Run Test at Caret, {@code test.run}. */
    final PythonTestRunner pythonTests;

    /** Node.js test files ({@code node --test}) — the gutter ▶ of a {@code *.test.js} / {@code test/} file. */
    private final NodeTestRunner nodeTests = new NodeTestRunner(new NodeTestRunner.Host() {
        @Override
        public RunCoordinator runCoordinator() {
            return host.runCoordinator();
        }

        @Override
        public TestRunCoordinator testRunCoordinator() {
            return host.testRunCoordinator();
        }

        @Override
        public @Nullable Path projectRoot() {
            return TestNavigationCoordinator.this.projectRoot();
        }

        @Override
        public Settings settings() {
            return host.config().getSettings();
        }

        @Override
        public void setStatus(String message) {
            host.setStatus(message);
        }

        @Override
        public void openFrame(TestNode node, Runnable fallback) {
            StackTraceLinks.Link frame = node.stackTrace() == null
                    ? null
                    : TestRunCoordinator.firstFrame(node.stackTrace(), node.sourceFileHint());
            if (frame == null) {
                fallback.run();
            } else {
                openRunLink(frame, fallback);
            }
        }
    });

    /** Test files under their own runners (Jest, Vitest, Deno, RSpec, Minitest, PHPUnit, ExUnit, Dart). */
    private final ToolTestRunner toolTests = new ToolTestRunner(new ToolTestRunner.Host() {
        @Override
        public RunCoordinator runCoordinator() {
            return host.runCoordinator();
        }

        @Override
        public TestRunCoordinator testRunCoordinator() {
            return host.testRunCoordinator();
        }

        @Override
        public void setStatus(String message) {
            host.setStatus(message);
        }

        @Override
        public void openLink(StackTraceLinks.Link link, Runnable fallback) {
            openRunLink(link, fallback);
        }
    });

    /** Runs {@code spec}, a test file under its own runner, into Test Results; false when Test Results is off. */
    boolean runToolTests(ToolTestRunner.Spec spec) {
        if (!host.config().getSettings().isTestRunner()
                || host.coordinatorHost().simpleModeActive()) {
            return false;
        }
        toolTests.run(spec);
        return true;
    }

    /** Runs a Node.js test file's tests into Test Results; false when Test Results is off (it runs as a script). */
    boolean runNodeTestFile(Path file) {
        if (!host.config().getSettings().isTestRunner()
                || host.coordinatorHost().simpleModeActive()) {
            return false;
        }
        nodeTests.run(file);
        return true;
    }

    /** Runs a Node.js test file's tests narrowed by {@code nodeFlags} into Test Results; false when it is off. */
    boolean runNodeTestFile(Path file, List<String> nodeFlags) {
        if (!host.config().getSettings().isTestRunner()
                || host.coordinatorHost().simpleModeActive()) {
            return false;
        }
        nodeTests.run(file, nodeFlags);
        return true;
    }

    /** Runs the tests of a Python test file (Run File on {@code test_*.py}); false when it has none. */
    boolean runPythonTestFile(Path file, String text) {
        if (file == null
                || !PytestScanner.isTestFile(file.getFileName().toString())
                || PytestScanner.scan(text).isEmpty()) {
            return false;
        }
        pythonTests.run(file, text, null);
        return true;
    }

    /** Whether {@code root} looks like a Python project (for {@code test.run} with no Python file in front). */
    static boolean looksLikePythonProject(@Nullable Path root) {
        if (root == null || Vfs.isRemote(root)) {
            return false;
        }
        for (String marker :
                List.of("pyproject.toml", "setup.py", "setup.cfg", "pytest.ini", "tox.ini", "conftest.py")) {
            if (Files.isRegularFile(root.resolve(marker))) {
                return true;
            }
        }
        return false;
    }

    /** A stack-trace location double-clicked in the Run/Debug console: resolve + jump. An absolute
     *  path opens directly; a Java frame resolves through its qualified class against the project's source
     *  roots; a bare file name resolves against the open tabs, then the run file's directory, then the
     *  active project root's top level. */
    void openRunLink(StackTraceLinks.Link link) {
        openRunLink(link, null);
    }

    /** As above; {@code onUnresolved} runs instead of the "file not found" status when nothing resolves. */
    void openRunLink(StackTraceLinks.Link link, @Nullable Runnable onUnresolved) {
        // Ask the Java server first when one is running (#744): it resolves the frame against the real
        // classpath, so it can place a frame inside a dependency or the JDK — which the local
        // regex + filesystem walk below can never do, because there is no such file in the project.
        Path anchor = lspStackTraceAnchor();
        if (anchor != null && link.raw() != null) {
            host.lspManager().resolveStackTraceLocation(anchor, link.raw(), uri -> {
                if (uri == null) {
                    openRunLinkLocally(link, onUnresolved); // no answer — heuristic
                } else {
                    // One we can't open falls back to the heuristic too.
                    openResolvedFrame(anchor, uri, link, () -> openRunLinkLocally(link, onUnresolved));
                }
            });
            return;
        }
        openRunLinkLocally(link, onUnresolved);
    }

    /** The file whose session answers stack-trace resolution: the active buffer if the Java server serves
     *  it, else null (which keeps the local heuristic as the only path — e.g. a Python traceback). */
    @Nullable
    Path lspStackTraceAnchor() {
        if (!host.lspEnabled()) {
            return null;
        }
        EditorBuffer b = host.activeBuffer();
        Path path = b == null ? null : b.getPath();
        return b != null && path != null && host.lspManager().isManaged(path) && "java".equals(b.getLanguage())
                ? path
                : null;
    }

    /**
     * Opens a server-resolved frame URI, or runs {@code otherwise} when it names something we can't open. A
     * {@code jdt://} answer is a library frame and opens as read-only class-file source (#665). Whether the file is
     * there is looked at off the FX thread (PERF-01, Pauta 6.2.0).
     */
    void openResolvedFrame(Path anchor, String uri, StackTraceLinks.Link link, Runnable otherwise) {
        if (uri.startsWith("jdt:")) {
            host.lspCoordinator().openLibraryFrame(anchor, uri, link.line() - 1);
            return;
        }
        Path file;
        try {
            file = host.lspManager().pathForServerUri(anchor, uri);
        } catch (RuntimeException notAUsableUri) {
            file = null;
        }
        if (file == null) {
            otherwise.run();
            return;
        }
        Path target = file;
        lookupRunner.accept(() -> {
            BlockingSites.enter("TestNavigationCoordinator.openResolvedFrame");
            boolean there;
            try {
                there = Files.isRegularFile(target);
            } catch (RuntimeException e) {
                there = false;
            }
            boolean open = there;
            OffFx.onFx(() -> {
                if (open) {
                    host.openAndGoto(target, link.line() - 1, 0); // console lines are 1-based
                } else {
                    otherwise.run();
                }
            });
        });
    }

    void openRunLinkLocally(StackTraceLinks.Link link) {
        openRunLinkLocally(link, null);
    }

    /**
     * Resolves a frame without a language server — the default, since LSP is off until a server is installed.
     *
     * <p>A Java frame names a bare file ({@code Bar.java}), which on its own finds a file only when it is
     * open or sits directly in the project root. Its qualified class says where the file really is, so
     * {@code com/foo/Bar.java} is looked up under the project's source roots off the FX thread; the old
     * bare-name heuristics remain as the fallback for everything that is not such a frame.
     */
    void openRunLinkLocally(StackTraceLinks.Link link, @Nullable Runnable onUnresolved) {
        String sourcePath = StackTraceLinks.javaSourcePath(link);
        Path open = sourcePath == null ? null : openFileEndingWith(sourcePath);
        if (open != null) {
            finishRunLink(link, open, onUnresolved);
            return;
        }
        if (sourcePath == null) {
            resolveRunLinkFileAsync(link.file(), resolved -> finishRunLink(link, resolved, onUnresolved));
            return;
        }
        locateSource(sourcePath, true, found -> {
            if (found != null) {
                finishRunLink(link, found, onUnresolved);
            } else {
                resolveRunLinkFileAsync(link.file(), resolved -> finishRunLink(link, resolved, onUnresolved));
            }
        });
    }

    private void finishRunLink(StackTraceLinks.Link link, @Nullable Path resolved, @Nullable Runnable onUnresolved) {
        if (resolved != null) {
            host.openAndGoto(resolved, link.line() - 1, Math.max(0, link.column() - 1)); // both printed 1-based
        } else if (onUnresolved != null) {
            onUnresolved.run();
        } else {
            host.setStatus(tr("status.run.linkNotFound", link.file()));
        }
    }

    /** An open file whose path ends with {@code relPath} ('/'-separated) — the same class, not merely the same name. */
    private @Nullable Path openFileEndingWith(String relPath) {
        for (Tab t : host.editorArea().tabs()) {
            EditorBuffer b = host.bufferOf(t);
            Path path = b == null ? null : b.getPath();
            if (path != null && endsWithPath(path, relPath)) {
                return path;
            }
        }
        return null;
    }

    /** Separator-safe "{@code path} ends with the segments of {@code relPath}" (a Windows path has no '/'). */
    static boolean endsWithPath(Path path, String relPath) {
        String normalized = path.toString().replace('\\', '/');
        return normalized.equals(relPath) || normalized.endsWith("/" + relPath);
    }

    /**
     * The folder source lookups search: this window's project. It used to fall back to the {@code ProjectManager}'s
     * active project (the window opened last), so a window without a project resolved a trace into another one's.
     */
    private @Nullable Path projectRoot() {
        Project project = host.windowProject();
        return project == null ? null : project.rootPath();
    }

    /** Supersedes an in-flight navigation lookup: the latest double-click is the one the user means. */
    private final AtomicInteger navigationLookup = new AtomicInteger();

    /** Test seam: how a blocking lookup is run off the FX thread. */
    Consumer<Runnable> lookupRunner =
            task -> Thread.ofVirtual().name("source-locate").start(task);

    /**
     * Finds the project file whose path ends with {@code relPath} — never on the FX thread, where a walk of
     * a large or cold tree freezes the window — and reports it (or null) back on the FX thread.
     *
     * @param navigation a jump the user asked for: a newer one supersedes it, so two quick double-clicks do
     *     not land in whichever order the disk answers. False for a lookup something else is waiting on.
     */
    void locateSource(String relPath, boolean navigation, Consumer<Path> onResult) {
        Path root = projectRoot();
        if (root == null) {
            onResult.accept(null);
            return;
        }
        int mine = navigation ? navigationLookup.incrementAndGet() : -1;
        BooleanSupplier superseded = () -> navigation && mine != navigationLookup.get();
        lookupRunner.accept(() -> {
            Path found = SourceFileFinder.find(root, relPath, superseded);
            Platform.runLater(() -> {
                if (!superseded.getAsBoolean()) {
                    onResult.accept(found);
                }
            });
        });
    }

    /**
     * The file a console link names, resolved with the disk looked at off the FX thread (PERF-01, Pauta 6.2.0):
     * what the window knows (its project, open tabs, last run folder) is taken here, the stats run on a thread of
     * their own, and {@code onResult} gets the file, or null, on the FX thread.
     */
    void resolveRunLinkFileAsync(String fileToken, Consumer<@Nullable Path> onResult) {
        RunLinkInputs inputs = runLinkInputs();
        lookupRunner.accept(() -> {
            BlockingSites.enter("TestNavigationCoordinator.resolveRunLinkFile");
            Path found = resolveRunLinkOnDisk(fileToken, inputs);
            OffFx.onFx(() -> onResult.accept(found));
        });
    }

    /** As {@link #resolveRunLinkFileAsync}, answered on the calling thread. TEST SEAM. */
    @Nullable
    Path resolveRunLinkFile(String fileToken) {
        return resolveRunLinkOnDisk(fileToken, runLinkInputs());
    }

    /** What the window knows that a link resolves against: taken on the FX thread. */
    record RunLinkInputs(
            @Nullable Path root,
            List<Path> openPaths,
            @Nullable Path lastRunDir) {}

    private RunLinkInputs runLinkInputs() {
        List<Path> open = new ArrayList<>();
        for (Tab t : host.editorArea().tabs()) {
            EditorBuffer b = host.bufferOf(t);
            if (b != null && b.getPath() != null) {
                open.add(b.getPath());
            }
        }
        return new RunLinkInputs(
                projectRoot(), List.copyOf(open), host.runCoordinator().lastRunDir());
    }

    static @Nullable Path resolveRunLinkOnDisk(String fileToken, RunLinkInputs in) {
        try {
            Path p = Path.of(fileToken);
            if (p.isAbsolute() && Files.isRegularFile(p)) {
                return p; // a genuinely local absolute path (a local run/build log)
            }
            // A CI log carries the *runner's* paths (absolute /home/runner/work/<r>/<r>/… or repo-relative),
            // which don't exist locally — try progressively shorter repo-relative suffixes under the project
            // root so a GitHub Actions failure frame still jumps to the local file. Exact paths are tried
            // first (candidate 0), so local behaviour is unchanged.
            Path root = in.root(); // this window's project, not the window opened last
            if (root != null) {
                for (String candidate : RunnerPaths.candidates(fileToken)) {
                    Path c = root.resolve(candidate);
                    if (Files.isRegularFile(c)) {
                        return c;
                    }
                }
            }
            if (p.isAbsolute()) {
                return null; // absolute, not local, and no repo-relative suffix matched
            }
            String name = p.getFileName().toString();
            for (Path open : in.openPaths()) { // an open tab with that file name wins
                if (open.getFileName() != null && open.getFileName().toString().equals(name)) {
                    return open;
                }
            }
            Path lastRunDir = in.lastRunDir();
            if (lastRunDir != null) {
                Path sibling = lastRunDir.resolve(name);
                if (Files.isRegularFile(sibling)) {
                    return sibling;
                }
            }
            // (The old "<project root>/<bare name>" fallback is subsumed by the candidate walk above — the
            // last candidate is always the bare file name, resolved against the same root.)
        } catch (RuntimeException ignored) {
            // Malformed path token — treat as unresolvable.
        }
        return null;
    }

    /** The build coordinator that owns {@code tool} (for the Test Results rerun/stop hooks). */
    Optional<BuildCoordinator> buildCoordinatorFor(BuildTool tool) {
        return host.buildCoordinators().stream().filter(c -> c.tool() == tool).findFirst();
    }

    /** {@code test.run}: run the {@code test} task of the first detected build tool for the active context. */
    void runTestsForContext() {
        EditorBuffer active = host.activeBuffer();
        if (active != null && active.isPython() && active.getPath() != null) {
            pythonTests.runAll(active.getPath()); // a Python file in front: its project's tests
            return;
        }
        for (BuildCoordinator c : host.buildCoordinators()) {
            if (c.isEnabled() && c.isDetected()) {
                c.runTask(TestRunRecognizer.defaultTestTask(c.tool()), List.of());
                return;
            }
        }
        // The project's Python markers are looked at off the FX thread (PERF-01, Pauta 6.2.0).
        Path root = projectRoot();
        OffFx.then("TestNavigationCoordinator.looksLikePythonProject", () -> looksLikePythonProject(root), python -> {
            if (Boolean.TRUE.equals(python.value())) {
                pythonTests.runAll(null);
            } else {
                host.setStatus(tr("status.testrunner.noBuildTool"));
            }
        });
    }

    /**
     * Run Tests with Coverage: the project's tests through its build tool, with coverage measured ({@link
     * CoverageRuns}); the report is read when the run ends (the coverage marks look again then) and the gutter shows
     * it. A tool with no way that needs no project changes says so; a Python file in front says how pytest does it.
     */
    void runTestsWithCoverage() {
        Settings settings = host.config().getSettings();
        if (!settings.isCoverage()) {
            host.setStatus(tr("status.coverage.offForRun"));
            return;
        }
        EditorBuffer active = host.activeBuffer();
        for (BuildCoordinator c : host.buildCoordinators()) {
            if (!c.isEnabled() || !c.isDetected()) {
                continue;
            }
            BuildTool tool = c.tool();
            if (tool == BuildTool.GRADLE) {
                Path root = c.markerRoot();
                if (root != null && Vfs.isRemote(root)) {
                    host.setStatus(tr("status.coverage.gradleRemote")); // the init script would be on this machine
                    return;
                }
                Path script = host.config().getConfigDir().resolve("coverage").resolve(CoverageRuns.GRADLE_INIT_NAME);
                // Written off the FX thread (PERF-01, Pauta 6.2.0), every time: an older Editora's script is replaced.
                OffFx.then(
                        "TestNavigationCoordinator.gradleCoverageScript",
                        () -> {
                            Files.createDirectories(script.getParent());
                            Files.writeString(script, CoverageRuns.GRADLE_INIT_SCRIPT);
                            return script;
                        },
                        written -> {
                            List<String> args = written.ok() ? CoverageRuns.taskArgs(tool, written.value()) : null;
                            if (args == null) {
                                host.setStatus(tr("status.coverage.runFailed", written.why()));
                                return;
                            }
                            startCoverageRun(c, args);
                        });
                return;
            }
            List<String> args = CoverageRuns.taskArgs(tool, null);
            if (args == null) {
                host.setStatus(tr("status.coverage.unsupportedTool", tool.displayName()));
                return;
            }
            startCoverageRun(c, args);
            return;
        }
        host.setStatus(
                tr(active != null && active.isPython() ? "status.coverage.python" : "status.testrunner.noBuildTool"));
    }

    private void startCoverageRun(BuildCoordinator c, List<String> args) {
        host.setStatus(tr("status.coverage.running"));
        c.runTask(args, List.of());
    }

    /** Whether a JVM build tool (Maven/Gradle) is detected + enabled — the JUnit test gutter's build-side gate. */
    boolean jvmBuildDetected() {
        return host.buildCoordinators().stream()
                .anyMatch(c -> (c.tool() == BuildTool.MAVEN || c.tool() == BuildTool.GRADLE)
                        && c.isEnabled()
                        && c.isDetected());
    }

    /** Pushes the project main-method gutter gate to a buffer (not Simple mode + a file whose machine can run it +
     *  a detected Maven/Gradle project). */
    void applyMainGutter(EditorBuffer buffer) {
        // Show the ▶ for any detected Maven/Gradle project; run/debug availability (jdtls, or the mvn
        // classpath fallback) is checked at click time so the gutter is not hidden when only the fallback works.
        // A remote project's main class runs on its host (while that may run commands).
        buffer.setMainGutterEnabled(!host.chrome().simpleModeActive()
                && buffer.getPath() != null
                && RemoteExec.runsFor(buffer.getPath())
                && jvmBuildDetected());
        // Independent of Simple mode and of where it runs: a class of a build is never Run File's single source file.
        buffer.setJvmBuildProject(buffer.getPath() != null && jvmBuildDetected());
    }

    /** Pushes the JUnit test-gutter gate to a buffer (Test Runner on + not Simple mode + local + JVM project). */
    void applyTestGutter(EditorBuffer buffer) {
        boolean eligible = host.config().getSettings().isTestRunner()
                && !host.chrome().simpleModeActive()
                && RemoteExec.runsFor(buffer.getPath()) // tests run through the build, on a remote file's host
                && jvmBuildDetected();
        buffer.setTestGutterEnabled(eligible);
        if (eligible) {
            refineTestGutterWithServer(buffer); // #745 — asynchronous; only ever turns the gutter OFF
        }
    }

    /**
     * Confirms the test gutter against jdtls's project model ({@code java.project.isTestFile}, #745).
     *
     * <p>{@code JavaTestScanner} decides syntactically — a class carrying {@code @Test} methods — which is
     * right nearly always but can't see source roots, so it decorates a {@code src/main/java} class that
     * happens to carry such an annotation. The server knows which folders are test folders.
     *
     * <p>Deliberately a <b>refinement, not a gate</b>: the scanner's answer is applied immediately and this
     * only ever removes the gutter, and only on a definite {@code false}. A null (no session, command
     * failed, server still starting) leaves the scanner's answer alone, so the gutter never disappears
     * merely because the server isn't ready. Cached per path — this runs on every tab switch.
     */
    void refineTestGutterWithServer(EditorBuffer buffer) {
        Path path = buffer.getPath();
        if (path == null
                || !"java".equals(buffer.getLanguage()) // jdtls knows Java's source roots, not Kotlin's or Groovy's
                || !host.lspEnabled()
                || !host.lspManager().isManaged(path)) {
            return;
        }
        Boolean cached = testFileByPath.get(path);
        if (cached != null) {
            if (!cached) {
                buffer.setTestGutterEnabled(false);
            }
            return;
        }
        host.lspManager().isTestFile(path, isTest -> {
            if (isTest == null) {
                return; // "don't know" — keep the scanner's answer
            }
            testFileByPath.put(path, isTest);
            if (!isTest && buffer.getPath() == path) {
                buffer.setTestGutterEnabled(false);
            }
        });
    }

    /** jdtls's verdict on whether a path is a test source (#745); session-scoped, cleared on LSP restart. */
    final Map<Path, Boolean> testFileByPath = new ConcurrentHashMap<>();

    /** Gutter test ▶ / {@code test.runAtCaret}: run one class/method via the detected JVM build tool. */
    void runSingleTest(JavaTestScanner.TestTarget target) {
        runSingleTest(host.activeBuffer(), target);
    }

    /** As above, for a ▶ in {@code buffer}: a Python test runs through pytest (else unittest). */
    void runSingleTest(@Nullable EditorBuffer buffer, JavaTestScanner.TestTarget target) {
        if (buffer != null && buffer.isPython() && buffer.getPath() != null) {
            pythonTests.run(buffer.getPath(), buffer.getContent(), target);
            return;
        }
        if (buffer != null && isCppTest(buffer)) {
            host.runCoordinator().runCppTest(buffer, target); // its program, with the test's filter
            return;
        }
        for (BuildCoordinator c : host.buildCoordinators()) {
            if ((c.tool() == BuildTool.MAVEN || c.tool() == BuildTool.GRADLE) && c.isEnabled() && c.isDetected()) {
                c.runTask(
                        TestRunRecognizer.singleTestTask(c.tool(), target.className(), target.methodName()), List.of());
                return;
            }
        }
        host.setStatus(tr("status.testrunner.noBuildTool"));
    }

    /** A C or C++ buffer: its ▶ glyphs are tests only when it includes a test framework (RunScan). */
    private static boolean isCppTest(EditorBuffer b) {
        return "c".equals(b.getLanguage()) || "cpp".equals(b.getLanguage());
    }

    /** Runs/debugs a test method (or its whole class) at the caret. */
    void runTestAtCaret(boolean classLevel, boolean debug) {
        EditorBuffer b = host.activeBuffer();
        // Run (not debug) in another runner's test file: as Run File runs it, narrowed to the test at the caret.
        if (!debug && !classLevel && host.runCoordinator().runTestAtCaret(b)) {
            return;
        }
        // A live or starting debug launch: the same check as F5's — said, or asked about.
        if (debug
                && host.debugCoordinator() != null
                && !host.debugCoordinator().fileLaunch.clearToDebugTest()) {
            return;
        }
        // A pytest file's test at the caret is debugged with debugpy running pytest (Fixer D's hunk).
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().python.debugPythonTestAtCaret(b, classLevel)) {
            return;
        }
        // A JavaScript/TypeScript test file's test at the caret is debugged under node --test.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().fileLaunch.debugJsTestAtCaret(b)) {
            return;
        }
        // An RSpec example or a Minitest test at the caret is debugged under rdbg: RSpec or Rails by its line.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().ruby.debugTestAtCaret(b)) {
            return;
        }
        // An ExUnit test at the caret is debugged on ElixirLS: mix test file:line.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().elixir.debugTestAtCaret(b)) {
            return;
        }
        // A PHPUnit test at the caret is debugged on Xdebug: PHPUnit runs the file, filtered to it.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().php.debugTestAtCaret(b)) {
            return;
        }
        // A Dart test file's test or group at the caret is debugged on dart (or flutter) debug_adapter --test.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().fileLaunch.debugDartTestAtCaret(b)) {
            return;
        }
        // A Go test file's test at the caret is debugged under Delve's test mode.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator().fileLaunch.debugGoTestAtCaret(b)) {
            return;
        }
        // A C or C++ test at the caret (GoogleTest, Catch2, doctest): its program debugged, filtered to it.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator()
                        .cppTests
                        .debugAtCaret(b, () -> runTestAtCaretAfterCsharp(b, classLevel, debug))) {
            return;
        }
        // A C# test at the caret: dotnet test runs it, its host waiting, and netcoredbg attaches to it.
        if (debug
                && host.debugCoordinator() != null
                && new CsharpTestDebug(host.debugCoordinator())
                        .debugAtCaret(b, () -> runTestAtCaretAfterCsharp(b, classLevel, debug))) {
            return;
        }
        runTestAtCaretAfterCsharp(b, classLevel, debug);
    }

    /** {@link #runTestAtCaret}'s rest, after a C# test was not found at the caret. */
    private void runTestAtCaretAfterCsharp(@Nullable EditorBuffer b, boolean classLevel, boolean debug) {
        // A Rust test at the caret is debugged on CodeLLDB: its test binary, filtered to it.
        if (debug
                && host.debugCoordinator() != null
                && host.debugCoordinator()
                        .fileLaunch
                        .debugRustTestAtCaret(b, () -> runJavaTestAtCaret(b, classLevel, debug))) {
            return;
        }
        runJavaTestAtCaret(b, classLevel, debug);
    }

    /** {@link #runTestAtCaret}'s JUnit test at the caret, after no Rust test was found there. */
    private void runJavaTestAtCaret(@Nullable EditorBuffer b, boolean classLevel, boolean debug) {
        JavaTestScanner.TestTarget target = b == null ? null : b.testTargetAtCaret(classLevel);
        if (target == null) {
            host.setStatus(tr("status.testrunner.noTestAtCaret"));
            return;
        }
        if (debug) {
            debugSingleTest(target);
        } else {
            runSingleTest(target);
        }
    }

    /** Editor context-menu path for a scanned JUnit class/method. */
    void debugSingleTest(JavaTestScanner.TestTarget target) {
        if (host.debugCoordinator() != null
                && !host.debugCoordinator().fileLaunch.clearToDebugTest()) {
            return; // the editor menu's Debug Test: F5's check
        }
        // A pytest test's ▶ (its editor-menu Debug Test): debugpy runs it under pytest (Fixer D's hunk).
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.isPython() && host.debugCoordinator() != null) {
            host.debugCoordinator().python.debugPythonGlyph(b, target);
            return;
        }
        if (b != null && isCppTest(b) && host.debugCoordinator() != null) {
            host.debugCoordinator().cppTests.debugGlyph(b, target);
            return;
        }
        for (BuildCoordinator c : host.buildCoordinators()) {
            if ((c.tool() == BuildTool.MAVEN || c.tool() == BuildTool.GRADLE) && c.isEnabled() && c.isDetected()) {
                host.testRunCoordinator().debugSingleTest(c.tool(), target, args -> c.runTask(args, List.of()));
                return;
            }
        }
        host.setStatus(tr("status.testrunner.noBuildTool"));
    }

    /** Gates the Test Results tool window: hidden when the feature is off or in Simple UI mode (it becomes
     *  available again on the next test run). Also re-gates every buffer's JUnit test gutter. */
    void applyTestRunner() {
        if (host.testResultsToolWindow() == null) {
            return;
        }
        if (!host.config().getSettings().isTestRunner() || host.chrome().simpleModeActive()) {
            host.toolWindows().setAvailable(host.testResultsToolWindow(), false);
        }
        host.coordinatorHost().forEachBuffer(this::applyTestGutter);
    }

    /**
     * Test Results double-click: jump to the test.
     *
     * <p>A failure carries a stack trace, and its frame is the better target — the exact line that threw —
     * so it is tried first. When that frame does not resolve (no source for it in this project) the
     * name-based lookup every passing test gets is used instead; a failed test used to stop at "file not
     * found" there.
     */
    void jumpToTestSource(TestNode node, @Nullable BuildTool tool) {
        StackTraceLinks.Link frame = node.stackTrace() == null
                ? null
                : TestRunCoordinator.firstFrame(node.stackTrace(), node.sourceFileHint());
        if (frame != null) {
            openRunLink(frame, () -> jumpToTestByName(node, tool));
        } else {
            jumpToTestByName(node, tool);
        }
    }

    /** Opens the test's source file (found by its class name) and jumps to the method once it has loaded. */
    private void jumpToTestByName(TestNode node, @Nullable BuildTool tool) {
        String className = node.className();
        String hint = className == null || tool == null ? null : TestSourceLocator.pathHint(className, tool);
        if (hint == null) {
            host.setStatus(tr("status.testrunner.noSource", node.displayName()));
            return;
        }
        resolveJvmTestSource(hint, true, file -> {
            if (file == null) {
                host.setStatus(tr("status.testrunner.noSource", node.displayName()));
                return;
            }
            host.fileWorkflows().openPath(file);
            EditorBuffer buffer = host.bufferOf(host.tabForPath(file));
            if (buffer == null) {
                return;
            }
            // openPath only starts the load: the tab is an empty shell until the text arrives, and a jump
            // made now searches nothing and leaves the caret on line 1. Queue it behind the load.
            host.fileWorkflows().afterBufferLoad(buffer, () -> jumpToTestMethod(file, node.methodName()));
        });
    }

    /**
     * Resolves a test's source from {@code pathHint} ({@code com/foo/BarTest.java}, or a bare name): an open
     * tab of that class, then the project's source roots and — off the FX thread — a pruned walk of the
     * project, then the bare-name heuristics. Reports the file, or null, on the FX thread.
     */
    void resolveTestSource(String pathHint, boolean navigation, Consumer<Path> onResult) {
        Path open = openFileEndingWith(pathHint);
        if (open != null) {
            onResult.accept(open);
            return;
        }
        String name = pathHint.substring(pathHint.lastIndexOf('/') + 1);
        locateSource(pathHint, navigation, found -> {
            if (found != null) {
                onResult.accept(found);
            } else {
                resolveRunLinkFileAsync(name, onResult::accept);
            }
        });
    }

    /**
     * The file a test-JVM debug attach should be anchored to: the test class's source, else the active
     * buffer's file. Never superseded by a navigation lookup — an attach is waiting on the answer.
     */
    void resolveTestClassAnchor(String className, Consumer<Path> onResult) {
        Consumer<Path> orActive = found -> {
            EditorBuffer active = host.activeBuffer();
            onResult.accept(found != null ? found : active == null ? null : active.getPath());
        };
        String hint = TestSourceLocator.pathHint(className, BuildTool.MAVEN);
        if (hint == null) {
            orActive.accept(null);
        } else {
            resolveJvmTestSource(hint, false, orActive);
        }
    }

    /**
     * {@link #resolveTestSource} for a JVM test class's {@code .java} hint: when there is no such Java file, the
     * Kotlin one, then the Groovy one ({@code com/foo/BarTest.kt}); a JVM test class may be written in either.
     */
    void resolveJvmTestSource(String javaHint, boolean navigation, Consumer<Path> onResult) {
        resolveJvmTestSource(javaHint, 0, navigation, onResult);
    }

    private void resolveJvmTestSource(String javaHint, int next, boolean navigation, Consumer<Path> onResult) {
        List<String> exts = TestSourceLocator.JVM_SOURCE_EXTENSIONS;
        String hint = !javaHint.endsWith(".java") || next == 0
                ? javaHint
                : javaHint.substring(0, javaHint.length() - ".java".length()) + exts.get(next);
        resolveTestSource(hint, navigation, found -> {
            if (found == null && javaHint.endsWith(".java") && next + 1 < exts.size()) {
                resolveJvmTestSource(javaHint, next + 1, navigation, onResult);
            } else {
                onResult.accept(found);
            }
        });
    }

    /** Moves the caret to a test method's declaration in an already-open file (text search; strips param/
     *  parameterized/subtest suffixes). Best-effort — leaves the caret at the top if not found. */
    void jumpToTestMethod(Path file, @Nullable String methodName) {
        EditorBuffer buffer = host.ensureBuffer(host.tabForPath(file)); // a restored tab not built yet: build it
        if (buffer == null || methodName == null || methodName.isBlank()) {
            return;
        }
        String name = TestSourceLocator.filterMethodName(methodName);
        if (name == null) {
            return; // not reached: a method name stays one when filtered
        }
        for (char sep : new char[] {'/', ' '}) { // a Go subtest path, a display name
            int cut = name.indexOf(sep);
            if (cut > 0) {
                name = name.substring(0, cut);
            }
        }
        String text = buffer.getContent();
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(text);
        if (!m.find()) {
            return;
        }
        int idx = m.start();
        int line = 1;
        int lineStart = 0;
        for (int i = 0; i < idx; i++) {
            if (text.charAt(i) == '\n') {
                line++;
                lineStart = i + 1;
            }
        }
        host.sessions().gotoInFile(file, line, idx - lineStart + 1, true);
    }
}
