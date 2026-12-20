package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

import com.editora.objective.ObjectiveEvent.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Taking an objective's files over and giving them back (C12): its states, what is kept, what its agents hear. */
class HandoverTest {

    private static final String LEAD = "chat-1";
    private static final String TREE = "a".repeat(40);

    private Objective o = ObjectiveTransitions.create(
                    "o-1", "/p", ObjectiveSpec.of("Fix it", List.of("It works")), LEAD, 1_000)
            .objective();
    private final List<ObjectiveEvent> log = new ArrayList<>();
    private long now = 2_000;

    private String send(ObjectiveCommand c) {
        ObjectiveTransitions.Result r = ObjectiveTransitions.apply(o, c, now++);
        if (r instanceof ObjectiveTransitions.Changed ch) {
            o = ch.objective();
            log.addAll(ch.events());
            return "";
        }
        return r instanceof ObjectiveTransitions.Refused refused ? refused.reason() : "unchanged";
    }

    private void works() {
        assertEquals("", send(new ObjectiveCommand.RunWorking(false)));
    }

    private void takenFromARunningTurn() {
        works();
        assertEquals("", send(new ObjectiveCommand.TakeOver(true)));
        assertEquals("", send(new ObjectiveCommand.RunStopped()));
        assertEquals("", send(new ObjectiveCommand.TakenOver(TREE)));
    }

    private String told() {
        return ObjectiveBrief.givenBack(o, LEAD, s -> s);
    }

    @Test
    void aRunningTurnEndsFirstAndThenTheFilesAreTheDevelopers() {
        works();
        assertEquals("", send(new ObjectiveCommand.TakeOver(true)));
        assertEquals(ObjectiveState.PAUSING, o.state());
        assertTrue(o.handover().on());
        assertFalse(o.handover().ready(), "its turn may still write");
        assertEquals("unchanged", send(new ObjectiveCommand.TakenOver(TREE)), "not while a turn is ending");
        assertEquals("takingOver", send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD))));

        assertEquals("", send(new ObjectiveCommand.RunStopped()));
        assertEquals(ObjectiveState.PAUSED, o.state());
        assertEquals(Objective.Reasons.TAKEN_OVER, o.stateReason());
        assertEquals("takingOver", send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD))), "files not read yet");
        assertEquals("", send(new ObjectiveCommand.TakenOver(TREE)));
        assertTrue(o.handover().ready());
        assertEquals(TREE, o.handover().taken().tree());
        assertEquals("unchanged", send(new ObjectiveCommand.TakeOver(false)), "twice is once");
        assertEquals(1, log.stream().filter(e -> e.kind() == Kind.TAKEN_OVER).count());
    }

    @Test
    void nothingARunSaysTakesTheFilesBack() {
        takenFromARunningTurn();
        for (ObjectiveCommand late : List.of(
                new ObjectiveCommand.RunWorking(false),
                new ObjectiveCommand.RunWorking(true),
                new ObjectiveCommand.RunWaiting(false),
                new ObjectiveCommand.RunDone(false),
                new ObjectiveCommand.RunFailed(),
                new ObjectiveCommand.RunStopped())) {
            assertEquals("unchanged", send(late), late.toString());
        }
        send(new ObjectiveCommand.RequestDecision(new Decision.Ask(
                LEAD, "Which?", "", List.of(new Decision.Option("a", ""), new Decision.Option("b", "")), -1, "")));
        assertEquals(ObjectiveState.PAUSED, o.state(), "a decision asked late waits for the files to be given back");
        assertEquals("", send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD))));
        assertEquals(ObjectiveState.WAITING_FOR_DECISION, o.state());
    }

    @Test
    void givenBackItGoesOnAndItsLeadHearsWhatChangedOnce() {
        takenFromARunningTurn();
        assertNull(told());
        assertEquals("", send(new ObjectiveCommand.GiveBack(List.of("src/A.java", "README.md"), List.of(LEAD))));
        assertFalse(o.handover().on());
        assertEquals(ObjectiveState.PAUSED, o.state());
        assertEquals(Objective.Reasons.STOPPED, o.stateReason(), "its lead is asked to go on");
        String note = told();
        assertTrue(note.contains("- src/A.java\n- README.md\n"), note);
        assertTrue(note.contains("do not undo it"), note);
        assertEquals(
                "2",
                log.stream()
                        .filter(e -> e.kind() == Kind.GIVEN_BACK)
                        .findFirst()
                        .orElseThrow()
                        .detail());
        works();
        assertEquals("", send(new ObjectiveCommand.GiveBackTold(LEAD)));
        assertNull(told());
        assertEquals("unchanged", send(new ObjectiveCommand.GiveBackTold(LEAD)));
    }

    @Test
    void nothingChangedIsNothingToTell() {
        takenFromARunningTurn();
        assertEquals("", send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD))));
        assertNull(told());
    }

    @Test
    void whatCannotBeKnownIsSaidAndNotPassedOffAsNoChange() {
        takenFromARunningTurn();
        assertEquals("", send(new ObjectiveCommand.GiveBack(null, List.of(LEAD))));
        assertFalse(o.handover().returned().known());
        String note = told();
        assertTrue(note.contains("could not tell every file"), note);
        assertEquals(
                "",
                log.stream()
                        .filter(e -> e.kind() == Kind.GIVEN_BACK)
                        .findFirst()
                        .orElseThrow()
                        .detail());
    }

    @Test
    void aRunThatMissedOneHearsOfBoth() {
        takenFromARunningTurn();
        send(new ObjectiveCommand.GiveBack(List.of("a.txt"), List.of(LEAD)));
        send(new ObjectiveCommand.TakeOver(false));
        send(new ObjectiveCommand.TakenOver(TREE));
        send(new ObjectiveCommand.GiveBack(List.of("b.txt"), List.of(LEAD)));
        String note = told();
        assertTrue(note.contains("- b.txt\n- a.txt\n"), note);
        send(new ObjectiveCommand.TakeOver(false));
        send(new ObjectiveCommand.TakenOver(TREE));
        send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD)));
        assertNotNull(told(), "an empty one does not drop what was not told");
    }

    @Test
    void manyFilesAreCountedNotListed() {
        takenFromARunningTurn();
        List<String> files = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            files.add("f" + i + ".txt");
        }
        send(new ObjectiveCommand.GiveBack(files, List.of(LEAD)));
        assertEquals(100, o.handover().returned().count());
        assertEquals(Handover.MAX_FILES, o.handover().returned().files().size());
        assertTrue(told().contains("and 80 more files"), told());
    }

    @Test
    void anObjectiveReadyForReviewIsThereAgainAndNotAskedToGoOn() {
        works();
        send(new ObjectiveCommand.RecordTurn(new TurnRecord(LEAD, 1, 1_500, List.of("src/A.java"), List.of())));
        send(new ObjectiveCommand.RunDone(false));
        assertEquals(ObjectiveState.REVIEW_READY, o.state());
        assertEquals("", send(new ObjectiveCommand.TakeOver(false)));
        assertEquals(ObjectiveState.PAUSED, o.state());
        assertFalse(o.handover().taken().goOn());
        send(new ObjectiveCommand.TakenOver(TREE));
        assertEquals("", send(new ObjectiveCommand.GiveBack(List.of("src/A.java"), List.of(LEAD))));
        assertEquals(ObjectiveState.REVIEW_READY, o.state());
        assertNotNull(told(), "its lead hears of it whenever it is prompted next");
    }

    @Test
    void oneNotStartedYetIsReadyAgain() {
        assertEquals("", send(new ObjectiveCommand.TakeOver(false)));
        send(new ObjectiveCommand.TakenOver(TREE));
        assertEquals("", send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD))));
        assertEquals(ObjectiveState.READY, o.state());
    }

    @Test
    void aSpentBudgetStillHoldsItOnceGivenBack() {
        send(new ObjectiveCommand.SetBudget(1, 0, 0));
        works();
        send(new ObjectiveCommand.TakeOver(true));
        send(new ObjectiveCommand.Spend(LEAD, 1, 0, null));
        assertEquals(ObjectiveState.PAUSING, o.state(), "it is being taken over: its turn has not ended");
        send(new ObjectiveCommand.RunStopped());
        assertEquals(Objective.Reasons.TAKEN_OVER, o.stateReason());
        send(new ObjectiveCommand.TakenOver(TREE));
        send(new ObjectiveCommand.GiveBack(List.of(), List.of(LEAD)));
        assertEquals(Objective.Reasons.BUDGET, o.stateReason());
    }

    @Test
    void theQuitCuttingItsTurnOffLeavesItTakenOver() {
        works();
        send(new ObjectiveCommand.TakeOver(true));
        assertEquals("", send(new ObjectiveCommand.Interrupted()));
        assertEquals(Objective.Reasons.TAKEN_OVER, o.stateReason());
        assertEquals("", send(new ObjectiveCommand.TakenOver("")), "with no Git there is no tree, and it is ready");
        assertTrue(o.handover().ready());
    }

    @Test
    void acceptedOrCancelledItIsNobodysAnyMore() {
        takenFromARunningTurn();
        assertEquals("", send(new ObjectiveCommand.Accept(true)));
        assertEquals(ObjectiveState.COMPLETED, o.state());
        assertFalse(o.handover().on());
    }

    @Test
    void acceptedToBeCommittedTheFilesAreTakenAsTheyAreAndItsRunsWouldHearOfIt() {
        takenFromARunningTurn();
        assertEquals("", send(new ObjectiveCommand.Integrate(ObjectiveCommand.Integration.COMMIT, true)));
        assertEquals(ObjectiveState.INTEGRATING, o.state());
        assertFalse(o.handover().on());
        Handover.Returned told = o.handover().untold(LEAD);
        assertNotNull(told, "the commit may fail, and its lead go on");
        assertFalse(told.known(), "nobody read what changed");
    }

    @Test
    void aStepWhoseFilesTheDeveloperChangedIsNamed() {
        send(new ObjectiveCommand.UpdatePlan(
                Plan.Source.TOOL,
                List.of(
                        new PlanMatcher.Input("", "First", PlanStep.Status.DONE, "", null, null),
                        new PlanMatcher.Input("", "Second", PlanStep.Status.DONE, "", null, null),
                        new PlanMatcher.Input("", "Third", PlanStep.Status.PENDING, "", null, null))));
        List<String> ids = o.plan().live().stream().map(PlanStep::id).toList();
        works();
        send(new ObjectiveCommand.RecordTurn(
                new TurnRecord(LEAD, 1, 1_500, List.of("src/A.java"), List.of(ids.get(0), ids.get(2)))));
        assertEquals(List.of(ids.get(0)), Handover.touched(o, List.of("src/A.java", "x")));
        assertEquals(List.of(), Handover.touched(o, List.of("x")));
    }

    @Test
    void aRestartKeepsIt() {
        assertFalse(written().has("handover"), "never taken over is not written");
        takenFromARunningTurn();
        assertEquals(o.handover(), reread());
        send(new ObjectiveCommand.GiveBack(List.of("a.txt"), List.of(LEAD)));
        assertEquals(o.handover(), reread());
        assertEquals(1, reread().returned().count());
    }

    private com.fasterxml.jackson.databind.JsonNode written() {
        return ObjectiveStoreJson.write(ObjectiveStore.SCHEMA_VERSION, List.of(o))
                .path("objectives")
                .get(0);
    }

    private Handover reread() {
        return ObjectiveStoreJson.readHandover(written().path("handover"));
    }
}
