package com.editora.test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.editora.build.BuildTool;
import org.jspecify.annotations.Nullable;

/**
 * One test-run session: the results {@link TestNode} tree plus the invocation that produced it (tool, working
 * dir, task/toggle args) and its timing. Owned + mutated on the FX thread by {@code ui.TestRunCoordinator}.
 */
public final class TestRun {

    private final TestNode root = TestNode.root();
    private final @Nullable BuildTool tool;
    private final @Nullable Path workingDir;
    private final List<String> taskArgs;
    private final List<String> toggleArgs;
    private final long startedAtMillis;
    private @Nullable Long finishedAtMillis;
    private boolean running = true;
    private int exitCode;

    public TestRun(
            @Nullable BuildTool tool,
            @Nullable Path workingDir,
            List<String> taskArgs,
            List<String> toggleArgs,
            long startedAtMillis) {
        this.tool = tool;
        this.workingDir = workingDir;
        this.taskArgs = List.copyOf(taskArgs);
        this.toggleArgs = List.copyOf(toggleArgs);
        this.startedAtMillis = startedAtMillis;
    }

    /** When the run started, in epoch milliseconds. */
    public long startedAtMillis() {
        return startedAtMillis;
    }

    public TestNode root() {
        return root;
    }

    public @Nullable BuildTool tool() {
        return tool;
    }

    public @Nullable Path workingDir() {
        return workingDir;
    }

    public List<String> taskArgs() {
        return taskArgs;
    }

    public List<String> toggleArgs() {
        return toggleArgs;
    }

    public boolean isRunning() {
        return running;
    }

    public int exitCode() {
        return exitCode;
    }

    public void finish(int exitCode, long finishedAtMillis) {
        this.running = false;
        this.exitCode = exitCode;
        this.finishedAtMillis = finishedAtMillis;
    }

    public long elapsedMillis(long nowMillis) {
        long end = finishedAtMillis != null ? finishedAtMillis : nowMillis;
        return Math.max(0, end - startedAtMillis);
    }

    /** Rolls up node statuses then tallies the leaves. */
    public TestCounts counts() {
        root.rollUp();
        return root.tally();
    }

    /**
     * The task args for a rerun limited to the failed tests, or an empty list when the tool can't target
     * individual tests (npm) — the caller then falls back to a full rerun. Pure; reads the current tree.
     */
    public List<String> failedTestFilters() {
        List<TestNode> failed = root.failedLeaves();
        BuildTool tool = this.tool;
        if (failed.isEmpty() || tool == null) { // no tool: an external run, whose driver reruns its own tests
            return List.of();
        }
        return switch (tool) {
            case MAVEN -> {
                // Parameterized invocations (isOdd(int)[1], isOdd(int)[2]) collapse to one isOdd filter:
                // Surefire accepts neither the parameter list nor the index, and a duplicate adds nothing.
                Set<String> filters = new LinkedHashSet<>();
                for (TestNode t : failed) {
                    filters.add(TestSourceLocator.filterClassName(t.className()) + "#"
                            + TestSourceLocator.mavenMethodFilter(t.methodName()));
                }
                yield TestRunRecognizer.mavenTestFilter(String.join(",", filters));
            }
            case GRADLE -> {
                List<String> args = new ArrayList<>(List.of("test"));
                Set<String> seen = new LinkedHashSet<>();
                for (TestNode t : failed) {
                    String filter = t.className() + "." + TestSourceLocator.filterMethodName(t.methodName());
                    if (seen.add(filter)) {
                        args.add("--tests");
                        args.add(filter);
                    }
                }
                yield List.copyOf(args);
            }
            case GO -> {
                Set<String> names = new LinkedHashSet<>();
                for (TestNode t : failed) {
                    if (!GoTestJsonParser.isSynthetic(t.methodName())) { // "[build failed]" is not a -run target
                        names.add(t.methodName());
                    }
                }
                if (names.isEmpty()) {
                    yield List.of(); // only a package/build failure — the caller does a full rerun
                }
                yield List.of("test", "-run", TestSourceLocator.goRunPattern(names), "./...");
            }
            case CARGO -> {
                List<String> args = new ArrayList<>(List.of("test", "--"));
                Set<String> seen = new LinkedHashSet<>();
                for (TestNode t : failed) {
                    if (seen.add(t.methodName())) {
                        args.add(t.methodName());
                    }
                }
                yield List.copyOf(args);
            }
            case NPM, CLOJURE, LEIN, BABASHKA, SBT, MILL, SCALA_CLI ->
                List.of(); // no universal per-test filter — caller does a full rerun
        };
    }
}
