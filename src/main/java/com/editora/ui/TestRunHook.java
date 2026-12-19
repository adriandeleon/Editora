package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.build.BuildTool;
import com.editora.project.ObservedRuns;
import org.jspecify.annotations.Nullable;

/**
 * The seam by which {@link BuildCoordinator} hands a recognized test run to the Test Results feature
 * ({@code TestRunCoordinator}) without duplicating {@code BuildService}: the same single process keeps running
 * through the coordinator's own service, and its listener callbacks are forwarded here so the test tree can be
 * built from the very same output stream (or, for JVM tools, so the hook can start polling the reports dir).
 *
 * <p>{@link #onTestRunStart} returns whether the hook <em>claimed</em> the run: it declines (returns
 * {@code false}) when the feature is toggled off or suppressed (Simple UI mode), in which case the run behaves
 * exactly as before (no {@code -json} augmentation, no forwarding). When the hook is {@code null}, none of this
 * engages.
 */
interface TestRunHook {

    /**
     * Notifies that a test run is starting. {@code resolvedArgv} is the fully-resolved command (already
     * augmented, e.g. Go's {@code -json}). Returns {@code true} if the hook is active and claimed the run.
     */
    boolean onTestRunStart(
            BuildTool tool, Path workingDir, List<String> taskArgs, List<String> toggleArgs, List<String> resolvedArgv);

    /** The claimed run just started is observed through {@code tap} (C4): its results go there once they are read. */
    default void observedBy(ObservedRuns.Tap tap) {
        tap.dropped();
    }

    /** A raw output line of a claimed run (forwarded from {@code BuildService.Listener.onOutput}). */
    void onTestOutput(String line, boolean stderr);

    /**
     * What a claimed run's raw output line comes to, worked out on the thread that read it from the process, not
     * on the FX thread (PERF-01, Pauta 6.2.0): {@code apply} runs on the FX thread with what the line's parse found,
     * and {@code shown} is what the raw Output console shows for it (null: nothing). Lines are prepared one at a
     * time and in order. Default: the line handed to {@link #onTestOutput} and {@link #consoleLine} as it is.
     */
    default PreparedLine prepareTestOutput(String line, boolean stderr) {
        return new PreparedLine(() -> onTestOutput(line, stderr), consoleLine(line, stderr));
    }

    /** A prepared output line ({@link #prepareTestOutput}). */
    record PreparedLine(Runnable apply, @Nullable String shown) {}

    /** The claimed run exited with {@code code}. */
    void onTestExit(int code);

    /**
     * The claimed run ended because the user stopped it; {@code code} is what the killed process reported
     * (143 after SIGTERM) and is not a verdict. Default: as an exit, for a hook that does not tell them apart.
     */
    default void onTestStopped(int code) {
        onTestExit(code);
    }

    /** The claimed run failed to launch / errored. */
    void onTestError(String message);

    /**
     * What the raw Output console should show for {@code raw} during a claimed run — Go turns its
     * {@code -json} events back into readable text (or {@code null} to suppress a bookkeeping event). Default:
     * the line verbatim.
     */
    default @Nullable String consoleLine(String raw, boolean stderr) {
        return raw;
    }
}
