package com.editora.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.editora.base.Os;
import com.editora.build.BuildService;
import com.editora.build.BuildTool;
import com.editora.build.OutputTail;
import com.editora.config.Settings;
import com.editora.maven.PomBuildConfig;
import com.editora.process.ExecTargets;
import com.editora.search.DependencyDirs;
import com.editora.search.GitignoreFilter;
import com.editora.search.ProjectWalk;
import com.editora.test.JavaTestScanner;
import com.editora.test.JvmReportDirs;
import com.editora.test.ParsedSuite;
import com.editora.test.TestDebug;
import com.editora.test.TestResultParser;
import com.editora.test.TestResultParsers;
import com.editora.test.TestRun;
import com.editora.test.TestRunRecognizer;
import com.editora.test.TestTreeBuilder;
import org.jspecify.annotations.Nullable;

/**
 * A folder's test runs with no window (docs/ade-m2-project-services.md §2, step 3): what the agent's
 * {@code run_tests} starts and {@code test_results} reads when no window has the folder. It runs the folder's
 * build tool as the Tests window does — the task {@code test.runAtCaret}, {@code test.runClassAtCaret} and
 * {@code test.run} would derive, without a caret — and keeps the last run: Maven and Gradle results from their
 * JUnit XML reports (only the ones this run wrote), Go and Cargo results from the output.
 *
 * <p>A window's Tests panel keeps its own run ({@code ui.TestRunCoordinator}); the two share the report sweep
 * ({@link #reportFiles}). Every method may be called from any thread; the build's callbacks come on the FX thread.
 */
public final class TestRunTracker implements AutoCloseable {

    /** How a run is started: a {@link BuildService} in the app, a fake in tests. */
    public interface Builds {
        /** Starts {@code argv} in {@code dir}; {@code listener} hears the run (FX thread). */
        void run(Path dir, List<String> argv, BuildService.Listener listener);

        void stop();

        void shutdown();
    }

    /** {@link Builds} over a new {@link BuildService}. */
    public static Builds buildService() {
        BuildService service = new BuildService();
        return new Builds() {
            @Override
            public void run(Path dir, List<String> argv, BuildService.Listener listener) {
                service.run(dir, argv, listener);
            }

            @Override
            public void stop() {
                service.stop();
            }

            @Override
            public void shutdown() {
                service.shutdown();
            }
        };
    }

    /** The build tools a windowless run uses, in the order they are looked for. */
    static final List<BuildTool> TOOLS = List.of(BuildTool.MAVEN, BuildTool.GRADLE, BuildTool.GO, BuildTool.CARGO);

    /** How deep the report walk looks for a module's report directory (as the Tests window does). */
    private static final int WALK_DEPTH = 5;

    private final Path root;
    private final Builds builds;
    private final Supplier<Settings> settings;
    private final boolean windows;

    private @Nullable TestRun last;

    /** The end of {@link #last}'s output. */
    private OutputTail tail = new OutputTail();

    private @Nullable TestResultParser parser;
    private final Map<Path, Long> baseline = new HashMap<>();
    private boolean closed;

    /** Reads the reports a run wrote, off the FX thread; made with the first Maven or Gradle run. */
    private @Nullable ExecutorService sweeper;

    /**
     * Told when a run starts, gains results or ends ({@link ProjectServices#watchTests}). Any thread, sometimes under
     * this tracker's lock: it must only note the change, never call back in at once.
     */
    private volatile Runnable onChange = () -> {};

    public TestRunTracker(Path root, Builds builds, Supplier<Settings> settings) {
        this(root, builds, settings, Os.isWindows());
    }

    TestRunTracker(Path root, Builds builds, Supplier<Settings> settings, boolean windows) {
        this.root = root;
        this.builds = builds;
        this.settings = settings;
        this.windows = windows;
    }

    /** The last run (running or done), or null before the first. Read its tree on one thread at a time. */
    public synchronized @Nullable TestRun last() {
        return last;
    }

    /**
     * {@code reader}'s answer about the last run, read under this tracker's lock so no result is merged meanwhile;
     * null before the first run. {@code reader} must be quick: the build's threads wait for it.
     */
    public synchronized <T> @Nullable T read(Function<TestRun, T> reader) {
        TestRun run = last;
        return run == null ? null : reader.apply(run);
    }

    /** The end of the last run's output as it was printed, bounded; empty before the first run (C4). */
    public synchronized String lastOutput() {
        return tail.text();
    }

    /** Sets what hears each change to the last run (see {@link #onChange}). */
    void onChange(Runnable listener) {
        this.onChange = listener;
    }

    /** When the last run started (epoch milliseconds), or -1. */
    public synchronized long lastStart() {
        TestRun run = last;
        return run == null ? -1 : run.startedAtMillis();
    }

    /**
     * Starts the tests at {@code line} (1-based) of {@code file}: the test method there, or its whole class with
     * {@code wholeClass}; with {@code file} null, every test of the folder. Returns null once the run started, else
     * why it did not (the agent reads it). Any thread; the run itself starts on the build's own threads.
     */
    public synchronized @Nullable String run(@Nullable Path file, int line, boolean wholeClass) {
        return start(file, line, wholeClass, -1, null);
    }

    /**
     * A run of the test at {@code line} (1-based) of {@code file} (its class with {@code wholeClass}) whose test JVM
     * waits for a debugger (docs/ade-debugger.md §2f): Maven forks it suspended on {@code mavenPort}, Gradle on the
     * port its {@code Listening for transport} line names. {@code output} hears each line of the build (any thread),
     * which is how the debugger knows when to attach. The run shows in {@link #last} as any run does.
     *
     * @return the build tool once the run started, else why not
     */
    public synchronized DebugRun runDebug(
            Path file, int line, boolean wholeClass, int mavenPort, Consumer<String> output) {
        String refused = start(file, line, wholeClass, mavenPort, output);
        TestRun run = last;
        return refused != null || run == null ? new DebugRun(null, refused) : new DebugRun(run.tool(), null);
    }

    /**
     * Runs every test of the folder with the test JVM waiting for a debugger (Debug Tests, docs/ade-debugger.md §2f):
     * Maven's on {@code mavenPort}, Gradle's on the port its banner names in {@code output}. Maven and Gradle only.
     */
    public synchronized DebugRun runDebugSuite(int mavenPort, Consumer<String> output) {
        String refused = start(null, 0, false, mavenPort, output);
        TestRun run = last;
        return refused != null || run == null ? new DebugRun(null, refused) : new DebugRun(run.tool(), null);
    }

    /** What {@link #runDebug} started: the build tool, or why nothing started. */
    public record DebugRun(
            @Nullable BuildTool tool, @Nullable String refusal) {}

    /** {@link #run}, or with {@code output} a debug run whose Maven test JVM waits on {@code mavenPort}. */
    private @Nullable String start(
            @Nullable Path file, int line, boolean wholeClass, int mavenPort, @Nullable Consumer<String> output) {
        if (closed) {
            return "The folder's services have closed.";
        }
        if (last != null && last.isRunning()) {
            return "A test run is still going: wait for its results (test_results) first.";
        }
        Settings s = settings.get();
        if (!s.isTestRunner()) {
            return "The test runner is off in Settings (Tools → Test Runner).";
        }
        if (!ExecTargets.runsHere(root)) {
            return "This folder is on another machine: run its test command with run_shell.";
        }
        BuildTool tool = toolFor(root, s);
        if (tool == null) {
            return "No Maven, Gradle, Go or Cargo build in " + root.getFileName()
                    + ". Run the project's test command with run_shell.";
        }
        List<String> task;
        if (file == null && output != null) {
            task = TestDebug.debugSuiteArgs(tool, mavenPort); // Debug Tests: the whole suite, suspended
            if (task.isEmpty()) {
                return "Only Maven and Gradle tests are debugged here: debug " + tool.displayName()
                        + " tests in an IDE window.";
            }
        } else if (file == null) {
            task = TestRunRecognizer.defaultTestTask(tool);
        } else {
            if (tool != BuildTool.MAVEN && tool != BuildTool.GRADLE) {
                return "Only Maven and Gradle tests run one at a time here: leave out path to run them all, or use"
                        + " run_shell.";
            }
            JavaTestScanner.TestTarget target;
            try {
                target = targetAt(file, line, wholeClass);
            } catch (IOException e) {
                return "Could not read " + file.getFileName() + ": " + e.getMessage();
            }
            if (target == null) {
                return "No JUnit test at line " + line + " of " + file.getFileName()
                        + " (outline gives the lines of its tests).";
            }
            task = output == null
                    ? TestRunRecognizer.singleTestTask(tool, target.className(), target.methodName())
                    : TestDebug.debugTaskArgs(tool, target.className(), target.methodName(), null, mavenPort);
        }
        List<String> argv = new ArrayList<>(tool.executable(root, root, windows, tool.commandIn(s)));
        argv.addAll(task);
        argv = new ArrayList<>(TestRunRecognizer.augmentArgv(tool, argv));
        TestRun run = new TestRun(tool, root, task, List.of(), System.currentTimeMillis());
        TestResultParser p = TestResultParsers.forTool(tool);
        boolean fileBased = TestResultParsers.isFileBased(tool);
        baseline.clear();
        if (fileBased) {
            baseline.putAll(mtimes(reportFiles(tool, root, configuredDirs(tool))));
        }
        if (fileBased && sweeper == null) {
            sweeper = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "test-reports " + root.getFileName());
                t.setDaemon(true);
                return t;
            });
        }
        last = run;
        parser = p;
        OutputTail end = new OutputTail();
        tail = end;
        onChange.run();
        builds.run(root, List.copyOf(argv), new Listener(run, tool, p, fileBased, output, end));
        return null;
    }

    /** Stops the running tests, if any. */
    public void stop() {
        builds.stop();
    }

    /** Stops what runs and lets the build's threads go; the last run stays readable. */
    @Override
    public synchronized void close() {
        closed = true;
        builds.shutdown();
        if (sweeper != null) {
            sweeper.shutdown();
        }
    }

    /** The folder's build tool for tests: the first of {@link #TOOLS} that is on and whose file is there. */
    static @Nullable BuildTool toolFor(Path root, Settings settings) {
        for (BuildTool tool : TOOLS) {
            if (!tool.enabledIn(settings)) {
                continue;
            }
            for (String marker : tool.markers()) {
                if (Files.isRegularFile(root.resolve(marker))) {
                    return tool;
                }
            }
        }
        return null;
    }

    /**
     * The JUnit target {@code line} (1-based) of {@code file} means, as the editor's caret there would: the test on
     * that line or whose body holds it, else (with {@code wholeClass}, or on the class's own lines) the class.
     */
    static JavaTestScanner.@Nullable TestTarget targetAt(Path file, int line, boolean wholeClass) throws IOException {
        String source = Files.readString(file).replace("\r\n", "\n");
        String language = JavaTestScanner.languageOf(String.valueOf(file.getFileName()));
        Map<Integer, JavaTestScanner.TestTarget> targets = new LinkedHashMap<>();
        for (JavaTestScanner.TestTarget t : JavaTestScanner.scan(language, source)) {
            targets.put(t.line(), t);
        }
        if (targets.isEmpty()) {
            return null;
        }
        JavaTestScanner.TestTarget best = JavaTestScanner.targetAt(source, targets, Math.max(0, line - 1));
        if (best == null) {
            if (!wholeClass) {
                return null;
            }
            for (JavaTestScanner.TestTarget t : targets.values()) {
                if (t.methodName() == null) {
                    return t;
                }
            }
            return null;
        }
        return wholeClass ? new JavaTestScanner.TestTarget(best.line(), best.className(), null, false) : best;
    }

    private List<Path> configuredDirs(BuildTool tool) {
        return tool == BuildTool.MAVEN
                ? JvmReportDirs.reportDirs(tool, root, PomBuildConfig.read(root))
                : JvmReportDirs.reportDirs(tool, root);
    }

    private static Map<Path, Long> mtimes(List<Path> files) {
        Map<Path, Long> out = new HashMap<>();
        for (Path f : files) {
            try {
                out.put(f, Files.getLastModifiedTime(f).toMillis());
            } catch (IOException e) {
                // gone or unreadable: parsed if this run writes it
            }
        }
        return out;
    }

    /** Hears one run; drops what arrives after a newer run began. */
    private final class Listener implements BuildService.Listener {
        private final TestRun run;
        private final BuildTool tool;
        private final TestResultParser parser;
        private final boolean fileBased;
        private final @Nullable Consumer<String> output;
        private final OutputTail end;

        Listener(
                TestRun run,
                BuildTool tool,
                TestResultParser parser,
                boolean fileBased,
                @Nullable Consumer<String> output,
                OutputTail end) {
            this.end = end;
            this.run = run;
            this.tool = tool;
            this.parser = parser;
            this.fileBased = fileBased;
            this.output = output;
        }

        @Override
        public void onStart(String commandLine) {}

        @Override
        public void onOutput(String line, boolean stderr) {
            end.add(line);
            Consumer<String> tap = output;
            if (tap != null) {
                tap.accept(line);
            }
            if (!fileBased) {
                merge(parser.onLine(line, stderr));
            }
        }

        @Override
        public void onExit(int code) {
            if (!fileBased) {
                merge(parser.onExit(code));
                finish(code);
                return;
            }
            ExecutorService io;
            synchronized (TestRunTracker.this) {
                io = sweeper;
            }
            if (io == null || io.isShutdown()) {
                finish(code);
                return;
            }
            io.execute(() -> {
                merge(sweep()); // file I/O and XML parsing: never on the FX thread
                finish(code);
            });
        }

        /** The reports this run wrote (not the ones that were there before it). */
        private List<ParsedSuite> sweep() {
            Map<Path, Long> before;
            synchronized (TestRunTracker.this) {
                before = Map.copyOf(baseline);
            }
            List<ParsedSuite> suites = new ArrayList<>();
            for (Path file : reportFiles(tool, root, configuredDirs(tool))) {
                Long was = before.get(file);
                try {
                    if (was != null && was == Files.getLastModifiedTime(file).toMillis()) {
                        continue; // a report from an earlier run
                    }
                } catch (IOException e) {
                    continue;
                }
                ParsedSuite suite = parser.parseReportFile(file);
                if (suite != null) {
                    suites.add(suite);
                }
            }
            return suites;
        }

        private void finish(int code) {
            synchronized (TestRunTracker.this) {
                run.finish(code, System.currentTimeMillis());
            }
            onChange.run();
        }

        @Override
        public void onError(String message) {
            end.add(message);
            finish(-1); // the build tool did not start
        }

        private void merge(List<ParsedSuite> suites) {
            if (suites.isEmpty()) {
                return;
            }
            synchronized (TestRunTracker.this) {
                if (last != run) {
                    return;
                }
                for (ParsedSuite suite : suites) {
                    TestTreeBuilder.merge(run.root(), suite);
                }
            }
            onChange.run();
        }
    }

    /** Directory names that never hold a module, so the report-dir walk does not enter them. */
    private static final Set<String> NOT_A_MODULE = DependencyDirs.NAMES;

    /**
     * The {@code TEST-*.xml} files of every module's report directory under {@code root}, and of {@code configured}
     * (a pom's own folders). Pruned so it never enumerates the project: dot-directories, dependency trees, anything
     * below the depth limit, and a report directory's own contents. The Tests window's sweep uses it too.
     */
    public static List<Path> reportFiles(BuildTool tool, Path root, List<Path> configured) {
        Set<Path> dirs = new LinkedHashSet<>(JvmReportDirs.reportDirs(tool, root));
        dirs.addAll(configured);
        ProjectWalk.walk(
                root,
                new ProjectWalk.Options(WALK_DEPTH + 1, Integer.MAX_VALUE, GitignoreFilter.NONE),
                new ProjectWalk.Visitor() {
                    @Override
                    public boolean enter(Path dir, String rel) {
                        String name = rel.substring(rel.lastIndexOf('/') + 1);
                        if (JvmReportDirs.isReportDirName(tool, name)) {
                            dirs.add(dir);
                            return false; // its files are listed below; nothing nested is another module
                        }
                        long depth = rel.chars().filter(c -> c == '/').count() + 1;
                        return depth < WALK_DEPTH && !NOT_A_MODULE.contains(name);
                    }

                    @Override
                    public ProjectWalk.Verdict file(Path file, String rel, BasicFileAttributes attrs) {
                        return ProjectWalk.Verdict.SKIP; // only directories matter to this walk
                    }
                });
        // A set: Gradle's standard dir (build/test-results/test) lies inside the walked one
        // (build/test-results), and a file listed twice was parsed and merged twice on every sweep.
        Set<Path> files = new LinkedHashSet<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> list = Files.walk(dir, 2)) {
                list.filter(Files::isRegularFile)
                        .filter(f -> {
                            String n = f.getFileName().toString();
                            return n.startsWith("TEST-") && n.endsWith(".xml");
                        })
                        .forEach(files::add);
            } catch (Exception ignored) {
                // skip an unreadable dir
            }
        }
        return new ArrayList<>(files);
    }
}
