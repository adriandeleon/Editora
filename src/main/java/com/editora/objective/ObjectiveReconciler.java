package com.editora.objective;

import java.util.Collection;
import java.util.Optional;

/**
 * What the runs' activity asks of an objective: one command, or none. Pure, and level-triggered: it looks at what the
 * runs do now, not at what changed, so asking again changes nothing ({@link ObjectiveTransitions} treats a command
 * whose effect holds as unchanged). It never ends an objective.
 *
 * <p>The runs together: one that waits on the developer wins, then one that works, then a failed one, then a finished
 * one; runs that are all idle ask for a stop.
 */
public final class ObjectiveReconciler {

    private ObjectiveReconciler() {}

    /**
     * The command for {@code objective} with its runs doing {@code runs} now.
     *
     * @param firstSinceLaunch true for the first look after the app started: an objective still working or asking
     *     with no run doing so was cut off by the quit, and is {@link ObjectiveCommand.Interrupted}
     */
    public static Optional<ObjectiveCommand> commandFor(
            Objective objective, Collection<RunStatus> runs, boolean firstSinceLaunch) {
        return commandFor(objective, runs, firstSinceLaunch, false, false);
    }

    /**
     * As {@link #commandFor(Objective, Collection, boolean)}, knowing more (C2).
     *
     * @param planning whether its lead's agent is in its plan mode: a gated objective plans
     * @param testsRunning whether a test run is going in one of its runs' folders: done runs are verified first
     */
    public static Optional<ObjectiveCommand> commandFor(
            Objective objective,
            Collection<RunStatus> runs,
            boolean firstSinceLaunch,
            boolean planning,
            boolean testsRunning) {
        return commandFor(objective, runs, firstSinceLaunch, planning, false, testsRunning);
    }

    /**
     * As {@link #commandFor(Objective, Collection, boolean, boolean, boolean)}; {@code planWaits}: its lead's plan
     * waits for the developer to implement it, so runs that are done wait on them, planning (C2).
     */
    public static Optional<ObjectiveCommand> commandFor(
            Objective objective,
            Collection<RunStatus> runs,
            boolean firstSinceLaunch,
            boolean planning,
            boolean planWaits,
            boolean testsRunning) {
        if (objective.state().terminal() || runs.isEmpty()) {
            return Optional.empty();
        }
        RunStatus now = together(runs);
        if (firstSinceLaunch
                && ObjectiveTransitions.busy(objective)
                && now != RunStatus.WORKING
                && now != RunStatus.NEEDS_YOU) {
            return Optional.of(new ObjectiveCommand.Interrupted());
        }
        return Optional.of(
                switch (now) {
                    case NEEDS_YOU -> new ObjectiveCommand.RunWaiting(planning);
                    case WORKING -> new ObjectiveCommand.RunWorking(planning);
                    case FAILED -> new ObjectiveCommand.RunFailed();
                    case DONE ->
                        // a plan left waiting does not take back a pause the developer chose
                        planWaits && objective.state() != ObjectiveState.PAUSED
                                ? new ObjectiveCommand.RunWaiting(true)
                                : new ObjectiveCommand.RunDone(testsRunning);
                    case IDLE -> new ObjectiveCommand.RunStopped();
                });
    }

    /** What the runs do together, by the order in the class comment. */
    static RunStatus together(Collection<RunStatus> runs) {
        RunStatus best = RunStatus.IDLE;
        for (RunStatus r : runs) {
            if (rank(r) > rank(best)) {
                best = r;
            }
        }
        return best;
    }

    private static int rank(RunStatus status) {
        return switch (status) {
            case IDLE -> 0;
            case DONE -> 1;
            case FAILED -> 2;
            case WORKING -> 3;
            case NEEDS_YOU -> 4;
        };
    }
}
