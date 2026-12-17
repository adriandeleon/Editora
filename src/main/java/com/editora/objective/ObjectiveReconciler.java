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
                    case NEEDS_YOU -> new ObjectiveCommand.RunWaiting();
                    case WORKING -> new ObjectiveCommand.RunWorking();
                    case FAILED -> new ObjectiveCommand.RunFailed();
                    case DONE -> new ObjectiveCommand.RunDone();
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
