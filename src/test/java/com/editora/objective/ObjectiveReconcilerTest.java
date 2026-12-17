package com.editora.objective;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the runs' activity asks of an objective (docs/design/ade/gap-analysis.md §7). */
class ObjectiveReconcilerTest {

    private static Objective in(ObjectiveState state, String reason) {
        return ObjectiveTransitions.create("o-1", "/p", "x", List.of(), "chat-1", 1)
                .objective()
                .withState(state, reason, 1);
    }

    private static Optional<ObjectiveCommand> look(Objective o, boolean first, RunStatus... runs) {
        return ObjectiveReconciler.commandFor(o, List.of(runs), first);
    }

    @Test
    void eachRunStatusAsksForItsCommand() {
        Objective o = in(ObjectiveState.RUNNING, null);
        assertInstanceOf(
                ObjectiveCommand.RunWorking.class,
                look(o, false, RunStatus.WORKING).orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.RunWaiting.class,
                look(o, false, RunStatus.NEEDS_YOU).orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.RunFailed.class,
                look(o, false, RunStatus.FAILED).orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.RunDone.class, look(o, false, RunStatus.DONE).orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.RunStopped.class,
                look(o, false, RunStatus.IDLE).orElseThrow());
    }

    @Test
    void aRunThatWaitsWinsOverOneThatWorks() {
        assertEquals(
                RunStatus.NEEDS_YOU,
                ObjectiveReconciler.together(List.of(RunStatus.DONE, RunStatus.WORKING, RunStatus.NEEDS_YOU)));
        assertEquals(RunStatus.WORKING, ObjectiveReconciler.together(List.of(RunStatus.FAILED, RunStatus.WORKING)));
        assertEquals(RunStatus.FAILED, ObjectiveReconciler.together(List.of(RunStatus.DONE, RunStatus.FAILED)));
        assertEquals(RunStatus.DONE, ObjectiveReconciler.together(List.of(RunStatus.IDLE, RunStatus.DONE)));
    }

    @Test
    void theFirstLookAfterALaunchFindsWhatTheQuitCutOff() {
        // the catalog reads a chat stored as working or asking as idle: its agent died with the app
        assertInstanceOf(
                ObjectiveCommand.Interrupted.class,
                look(in(ObjectiveState.RUNNING, null), true, RunStatus.IDLE).orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.Interrupted.class,
                look(in(ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.ASKED), true, RunStatus.IDLE)
                        .orElseThrow());
        // a finished objective, or a failed turn's wait, is not cut off
        assertInstanceOf(
                ObjectiveCommand.RunDone.class,
                look(in(ObjectiveState.REVIEW_READY, null), true, RunStatus.DONE)
                        .orElseThrow());
        assertInstanceOf(
                ObjectiveCommand.RunFailed.class,
                look(in(ObjectiveState.WAITING_FOR_DECISION, Objective.Reasons.RUN_FAILED), true, RunStatus.FAILED)
                        .orElseThrow());
    }

    @Test
    void aRestartLeavesAnInterruptedObjectivePausedWithItsReason() {
        Objective running = in(ObjectiveState.RUNNING, null);
        Objective after = assertInstanceOf(
                        ObjectiveTransitions.Changed.class,
                        ObjectiveTransitions.apply(
                                running, look(running, true, RunStatus.IDLE).orElseThrow(), 2))
                .objective();
        assertEquals(ObjectiveState.PAUSED, after.state());
        assertEquals(Objective.Reasons.INTERRUPTED, after.stateReason());
        // the later looks, with the run still idle, leave it so
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        after, look(after, false, RunStatus.IDLE).orElseThrow(), 3));
    }

    @Test
    void noRunsOrAnEndedObjectiveAskNothing() {
        assertTrue(look(in(ObjectiveState.RUNNING, null), false).isEmpty());
        assertTrue(look(in(ObjectiveState.COMPLETED, null), false, RunStatus.WORKING)
                .isEmpty());
    }
}
