package com.editora.objective;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The five states the blueprint draws that no step entered before C2 (docs/design/ade/comparison-plan.md, BLUEPRINT.md
 * §15): DRAFT, PLANNING, PAUSING, VERIFYING and INTEGRATING, each entered and left as the state machine says.
 */
class ObjectiveLifecycleTest {

    private static final long T0 = 1_000;

    @TempDir
    Path dir;

    private static Objective made(ObjectivePolicy.Autonomy autonomy, String... criteria) {
        ObjectiveSpec spec =
                new ObjectiveSpec("Retry payments", "", List.of(criteria), new ObjectivePolicy(autonomy), null);
        return ObjectiveTransitions.create("o-1", "/p", spec, "chat-1", T0).objective();
    }

    private static Objective made(String... criteria) {
        return made(ObjectivePolicy.Autonomy.COLLABORATIVE, criteria);
    }

    private static Objective changed(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .objective();
    }

    private static String refused(Objective o, ObjectiveCommand c) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, c, T0 + 1))
                .reason();
    }

    private static void unchanged(Objective o, ObjectiveCommand c) {
        assertInstanceOf(ObjectiveTransitions.Unchanged.class, ObjectiveTransitions.apply(o, c, T0 + 1));
    }

    @Test
    void aDraftHasNoRunUntilStartGivesItItsLead() {
        ObjectiveSpec spec = ObjectiveSpec.of("Retry payments", List.of("Retries are logged"));
        ObjectiveTransitions.Changed made = ObjectiveTransitions.createDraft("o-1", "/p", spec, T0);
        Objective draft = made.objective();
        assertEquals(ObjectiveState.DRAFT, draft.state());
        assertEquals(List.of(), draft.runIds(), "a draft has no run");
        assertEquals(ObjectiveEvent.Kind.CREATED, made.events().getFirst().kind());
        assertEquals("", ObjectiveAttention.leadRun(draft));
        assertEquals(ObjectiveAttention.Group.NEEDS_YOU, ObjectiveAttention.group(draft), "it waits to be started");

        unchanged(draft, new ObjectiveCommand.RunWorking());
        unchanged(draft, new ObjectiveCommand.RunDone());
        assertEquals("notNow", refused(draft, new ObjectiveCommand.Accept(true)), "nothing to accept yet");
        assertEquals("notNow", refused(draft, new ObjectiveCommand.Pause()));
        assertEquals("notNow", refused(draft, new ObjectiveCommand.Start(" ")), "a start needs a run");
        Objective revised =
                changed(draft, new ObjectiveCommand.Revise(ObjectiveSpec.of("Retry card payments", List.of())));
        assertEquals(ObjectiveState.DRAFT, revised.state(), "a draft is edited as a draft");

        ObjectiveTransitions.Changed began = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(draft, new ObjectiveCommand.Start("chat-9"), T0 + 1));
        Objective started = began.objective();
        assertEquals(ObjectiveState.READY, started.state());
        assertEquals(List.of("chat-9"), started.runIds());
        assertEquals("chat-9", ObjectiveAttention.leadRun(started));
        assertEquals(
                List.of(ObjectiveEvent.Kind.STARTED, ObjectiveEvent.Kind.STATE),
                began.events().stream().map(ObjectiveEvent::kind).toList());
        unchanged(started, new ObjectiveCommand.Start("chat-9"));
        assertEquals("notNow", refused(started, new ObjectiveCommand.Start("chat-2")), "started once");
        assertEquals(
                ObjectiveState.RUNNING,
                changed(started, new ObjectiveCommand.RunWorking()).state());
    }

    @Test
    void aGatedObjectivePlansWhileItsLeadIsInPlanModeAndItsPlanWaits() {
        Objective o = made();
        Objective planning = changed(o, new ObjectiveCommand.RunWorking(true));
        assertEquals(ObjectiveState.PLANNING, planning.state());
        assertTrue(ObjectiveTransitions.busy(planning), "a run works: not ended, a stop pauses it");
        assertEquals(ObjectiveAttention.Group.RUNNING, ObjectiveAttention.group(planning));
        assertEquals("busy", refused(planning, new ObjectiveCommand.Cancel()));

        Objective asking = changed(planning, new ObjectiveCommand.RunWaiting(true));
        assertEquals(ObjectiveState.PLANNING, asking.state(), "its plan waits for approval: still planning");
        assertEquals(Objective.Reasons.ASKED, asking.stateReason());
        assertEquals(ObjectiveAttention.Group.NEEDS_YOU, ObjectiveAttention.group(asking));

        Objective approved = changed(asking, new ObjectiveCommand.RunWorking(false));
        assertEquals(ObjectiveState.RUNNING, approved.state(), "the plan approved, the agent left its plan mode");
        assertEquals(
                ObjectiveState.REVIEW_READY,
                changed(planning, new ObjectiveCommand.RunDone()).state());
        assertEquals(
                ObjectiveState.PAUSED,
                changed(planning, new ObjectiveCommand.RunStopped()).state());

        Objective plainAsk = changed(made(), new ObjectiveCommand.RunWaiting(false));
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, plainAsk.state(), "not in plan mode: an ordinary wait");

        Objective autonomous = made(ObjectivePolicy.Autonomy.AUTONOMOUS);
        assertEquals(
                ObjectiveState.RUNNING,
                changed(autonomous, new ObjectiveCommand.RunWorking(true)).state(),
                "an autonomous objective has no plan to wait on");
    }

    @Test
    void pauseIsPausingUntilTheTurnEndsThenPaused() {
        Objective running = changed(made(), new ObjectiveCommand.RunWorking());
        assertEquals("notNow", refused(made(), new ObjectiveCommand.Pause()), "nothing works: nothing to pause");

        Objective pausing = changed(running, new ObjectiveCommand.Pause());
        assertEquals(ObjectiveState.PAUSING, pausing.state());
        assertTrue(ObjectiveTransitions.busy(pausing));
        unchanged(pausing, new ObjectiveCommand.Pause());
        unchanged(pausing, new ObjectiveCommand.RunWorking());
        unchanged(pausing, new ObjectiveCommand.RunWaiting());
        assertEquals("busy", refused(pausing, new ObjectiveCommand.Accept(true)));

        for (ObjectiveCommand ended : List.of(
                new ObjectiveCommand.RunDone(), new ObjectiveCommand.RunStopped(), new ObjectiveCommand.RunFailed())) {
            Objective paused = changed(pausing, ended);
            assertEquals(ObjectiveState.PAUSED, paused.state(), ended + " ends the pause");
            assertEquals(Objective.Reasons.STOPPED, paused.stateReason());
        }
        Objective interrupted = changed(pausing, new ObjectiveCommand.Interrupted());
        assertEquals(Objective.Reasons.INTERRUPTED, interrupted.stateReason(), "a quit while pausing");

        Objective paused = changed(pausing, new ObjectiveCommand.RunDone());
        unchanged(paused, new ObjectiveCommand.Pause());

        // No turn runs (its plan waits, its turn ended): paused at once, and the waiting plan does not take it back.
        Objective planWaits = changed(made(), new ObjectiveCommand.RunWaiting(true));
        Objective pausedNow = changed(planWaits, new ObjectiveCommand.Pause(false));
        assertEquals(ObjectiveState.PAUSED, pausedNow.state(), "no turn will end: paused, not pausing");
        assertEquals(
                Optional.of(new ObjectiveCommand.RunDone(false)),
                ObjectiveReconciler.commandFor(pausedNow, List.of(RunStatus.DONE), false, false, true, false),
                "the plan still waits, the pause stands");
        unchanged(pausedNow, new ObjectiveCommand.RunDone(false));
        assertEquals(
                ObjectiveState.RUNNING,
                changed(paused, new ObjectiveCommand.RunWorking()).state(),
                "resumed");
    }

    @Test
    void doneRunsAreVerifiedWhileATestRunsOrATestCriterionIsStale() {
        Objective running = changed(made(), new ObjectiveCommand.RunWorking());
        Objective testing = changed(running, new ObjectiveCommand.RunDone(true));
        assertEquals(ObjectiveState.VERIFYING, testing.state());
        assertEquals(Objective.Reasons.TESTS_RUNNING, testing.stateReason());
        assertFalse(ObjectiveTransitions.busy(testing));
        assertEquals(ObjectiveAttention.Group.RUNNING, ObjectiveAttention.group(testing));
        Objective review = changed(testing, new ObjectiveCommand.RunDone(false));
        assertEquals(ObjectiveState.REVIEW_READY, review.state(), "the test run ended");
        Objective again = changed(review, new ObjectiveCommand.RunDone(true));
        assertEquals(ObjectiveState.VERIFYING, again.state(), "a test run started after the review began");
        unchanged(review, new ObjectiveCommand.RunDone(false));

        Criterion stale = new Criterion("c1", "Tests pass", Criterion.Kind.TEST, "", Criterion.Status.STALE, T0);
        Objective withStale = running.withCriteria(List.of(stale), T0);
        Objective staleDone = changed(withStale, new ObjectiveCommand.RunDone());
        assertEquals(ObjectiveState.VERIFYING, staleDone.state());
        assertEquals(Objective.Reasons.STALE, staleDone.stateReason());
        assertEquals(
                ObjectiveAttention.Group.REVIEW,
                ObjectiveAttention.group(staleDone),
                "it waits for a test run someone starts");
        assertEquals("unmet", refused(staleDone, new ObjectiveCommand.Accept(false)));
        assertEquals(
                ObjectiveState.COMPLETED,
                changed(staleDone, new ObjectiveCommand.Accept(true)).state());

        Criterion manualStale = Criterion.manual("c1", "Looks right");
        Objective manual = running.withCriteria(List.of(manualStale), T0);
        assertEquals(
                ObjectiveState.REVIEW_READY,
                changed(manual, new ObjectiveCommand.RunDone()).state(),
                "a criterion checked by hand is not verified by tests");
    }

    @Test
    void acceptedToCommitOrOpenAPullRequestItIsIntegratingUntilThatExists() {
        Objective review =
                changed(changed(made("Logged"), new ObjectiveCommand.RunWorking()), new ObjectiveCommand.RunDone());
        assertEquals(
                "unmet",
                refused(review, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.COMMIT, false)),
                "as Accept: refused with criteria unmet unless overridden");

        Objective committing =
                changed(review, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.COMMIT, true));
        assertEquals(ObjectiveState.INTEGRATING, committing.state());
        assertEquals(Objective.Reasons.COMMIT, committing.stateReason());
        assertEquals(ObjectiveAttention.Group.REVIEW, ObjectiveAttention.group(committing));
        assertEquals("notNow", refused(committing, new ObjectiveCommand.Accept(true)));
        assertEquals(
                "notNow", refused(committing, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.PR, true)));
        unchanged(committing, new ObjectiveCommand.RunDone());
        unchanged(committing, new ObjectiveCommand.RunWorking());

        Objective done = changed(committing, new ObjectiveCommand.Integrated());
        assertEquals(ObjectiveState.COMPLETED, done.state());
        assertEquals(Objective.Reasons.COMMITTED_UNMET, done.stateReason(), "committed unmet, recorded so (C3)");
        Objective back = changed(committing, new ObjectiveCommand.StopIntegrating());
        assertEquals(ObjectiveState.REVIEW_READY, back.state(), "back to review, nothing undone");
        unchanged(back, new ObjectiveCommand.Integrated());
        unchanged(back, new ObjectiveCommand.StopIntegrating());

        Objective met =
                review.withCriteria(List.of(review.criteria().getFirst().withStatus(Criterion.Status.MET, T0)), T0);
        Objective pr = changed(met, new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.PR, false));
        assertEquals(Objective.Reasons.PR, pr.stateReason());
        Objective completed = changed(pr, new ObjectiveCommand.Integrated());
        assertEquals(ObjectiveState.COMPLETED, completed.state());
        assertEquals(Objective.Reasons.PR_OPENED, completed.stateReason(), "its pull request opened, all met (C3)");
    }

    @Test
    void theReconcilerSaysPlanningAndTestsRunning() {
        Objective o = made();
        assertEquals(
                Optional.of(new ObjectiveCommand.RunWorking(true)),
                ObjectiveReconciler.commandFor(o, List.of(RunStatus.WORKING), false, true, false));
        assertEquals(
                Optional.of(new ObjectiveCommand.RunWaiting(true)),
                ObjectiveReconciler.commandFor(o, List.of(RunStatus.NEEDS_YOU), false, true, false));
        assertEquals(
                Optional.of(new ObjectiveCommand.RunDone(true)),
                ObjectiveReconciler.commandFor(o, List.of(RunStatus.DONE), false, false, true));
        assertEquals(
                Optional.of(new ObjectiveCommand.RunDone(false)),
                ObjectiveReconciler.commandFor(o, List.of(RunStatus.DONE), false));
        assertEquals(
                Optional.of(new ObjectiveCommand.RunWaiting(true)),
                ObjectiveReconciler.commandFor(o, List.of(RunStatus.DONE), false, false, true, false),
                "its turn done, its plan waits to be implemented: planning, waiting on the developer");
        Objective review = changed(changed(o, new ObjectiveCommand.RunWorking()), new ObjectiveCommand.RunDone());
        Objective planWaits = changed(review, new ObjectiveCommand.RunWaiting(true));
        assertEquals(ObjectiveState.PLANNING, planWaits.state(), "a plan seen waiting after the review began");
    }

    @Test
    void aDraftIsStoredAndReadBackAndStartedThroughTheStore() throws Exception {
        ObjectiveStore store = new ObjectiveStore(dir);
        Objective draft = store.createDraft(null, "/p", ObjectiveSpec.of("Retry payments", List.of("Logged")), T0);
        assertEquals(ObjectiveState.DRAFT, draft.state());
        ObjectiveStore again = new ObjectiveStore(dir);
        Objective read = again.find(draft.id()).orElseThrow();
        assertEquals(ObjectiveState.DRAFT, read.state());
        assertEquals(List.of(), read.runIds(), "read back with no run");
        assertEquals(
                List.of("Logged"), read.criteria().stream().map(Criterion::text).toList());
        assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                again.apply(draft.id(), new ObjectiveCommand.Start("chat-1"), T0 + 1));
        assertEquals(Optional.of(draft.id()), again.openFor("chat-1").map(Objective::id));
        assertEquals(
                List.of(ObjectiveEvent.Kind.CREATED, ObjectiveEvent.Kind.STARTED, ObjectiveEvent.Kind.STATE),
                again.events(draft.id()).stream().map(ObjectiveEvent::kind).toList());
    }
}
