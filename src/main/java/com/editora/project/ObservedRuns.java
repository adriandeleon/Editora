package com.editora.project;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.build.BuildTaskKind;
import com.editora.build.BuildTool;
import com.editora.build.OutputTail;
import com.editora.test.TestRun;
import com.editora.test.TestRunRecognizer;
import org.jspecify.annotations.Nullable;

/**
 * The build tools' runs the whole app makes that check something of a project: a build or a static analysis, and the
 * test runs of the IDE windows' Test Results (C4 of docs/design/ade/comparison-plan.md). Whoever starts one calls {@link
 * #begin} and tells the {@link Tap} how it goes; whoever wants evidence of them listens (the ADE's objectives). While
 * nobody listens, {@link #begin} gives no tap and a run costs nothing.
 *
 * <p>One per app. {@link #begin} and the tap's calls come on any thread, and a listener must only note what it hears.
 */
public final class ObservedRuns {

    /** Hears runs start and end. Any thread; quick. */
    public interface Listener {
        /** {@code run} started. */
        void started(Run run);

        /** {@code run} ended with {@code end}; null when it says nothing (stopped, or replaced by another). */
        void ended(Run run, @Nullable End end);
    }

    /**
     * One run.
     *
     * @param root the folder it runs in
     * @param kind what it checks; null for a test run
     * @param startedAt when, in epoch milliseconds
     */
    public record Run(
            Path root,
            BuildTool tool,
            List<String> args,
            @Nullable BuildTaskKind kind,
            long startedAt) {
        public Run {
            args = List.copyOf(args);
        }

        /** Its command in words: {@code Maven package}. */
        public String command() {
            return (tool.displayName() + " " + String.join(" ", args)).strip();
        }
    }

    /**
     * How a run ended.
     *
     * @param exitCode its exit code; -1 when it did not start
     * @param output the end of what it printed, as printed
     * @param tests a test run's results, read on the FX thread; null for the others
     */
    public record End(int exitCode, String output, @Nullable TestRun tests, long finishedAt) {}

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    /** Has {@code listener} hear every run from now on, until the returned action is run. */
    public Runnable listen(Listener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * {@code tool} starts {@code args} in {@code root}: what to tell of it, or null when nobody listens or it checks
     * nothing.
     */
    public @Nullable Tap begin(Path root, BuildTool tool, List<String> args) {
        if (listeners.isEmpty()) {
            return null;
        }
        BuildTaskKind kind = TestRunRecognizer.isTestRun(tool, args) ? null : BuildTaskKind.of(tool, args);
        if (kind == null && !TestRunRecognizer.isTestRun(tool, args)) {
            return null;
        }
        Tap tap = new Tap(new Run(root, tool, args, kind, System.currentTimeMillis()));
        listeners.forEach(l -> l.started(tap.run));
        return tap;
    }

    /** What a run's starter tells of it: its lines, then one end; what comes after that is ignored. */
    public final class Tap {
        private final Run run;
        private final OutputTail tail = new OutputTail();
        private final AtomicBoolean over = new AtomicBoolean();

        private Tap(Run run) {
            this.run = run;
        }

        /** Whether its results come from Test Results ({@link #tested}) rather than its exit. */
        public boolean testRun() {
            return run.kind() == null;
        }

        /** The run printed {@code line}. */
        public void line(String line) {
            tail.add(line);
        }

        /** The run exited with {@code code}. */
        public void ended(int code) {
            end(new End(code, tail.text(), null, System.currentTimeMillis()));
        }

        /** The test run ended, its results {@code tests}. FX thread. */
        public void tested(TestRun tests) {
            end(new End(tests.exitCode(), tail.text(), tests, System.currentTimeMillis()));
        }

        /** The run says nothing: stopped by the user, replaced by another, or its results were read by nobody. */
        public void dropped() {
            end(null);
        }

        private void end(@Nullable End end) {
            if (over.compareAndSet(false, true)) {
                listeners.forEach(l -> l.ended(run, end));
            }
        }
    }
}
