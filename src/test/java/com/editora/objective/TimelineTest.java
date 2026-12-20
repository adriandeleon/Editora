package com.editora.objective;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An objective's timeline (C10): its events and points by plan step, files put back, and forks. */
class TimelineTest {

    private static final String LEAD = "chat-1";

    private Objective o;
    private final List<ObjectiveEvent> log = new ArrayList<>();
    private long now = 1_000;

    private static String tree(char c) {
        return String.valueOf(c).repeat(40);
    }

    private void start() {
        ObjectiveTransitions.Changed made = ObjectiveTransitions.create(
                "o-1", "/p", ObjectiveSpec.of("Fix it", List.of("It works", "It is tested")), LEAD, now);
        o = made.objective();
        log.addAll(made.events());
    }

    private ObjectiveTransitions.Result send(ObjectiveCommand c) {
        now += 1_000;
        ObjectiveTransitions.Result r = ObjectiveTransitions.apply(o, c, now);
        if (r instanceof ObjectiveTransitions.Changed ch) {
            o = ch.objective();
            log.addAll(ch.events());
        }
        return r;
    }

    private void plan(PlanStep.Status one, PlanStep.Status two) {
        send(new ObjectiveCommand.UpdatePlan(
                Plan.Source.AGENT_LIST, List.of(step("Write a test", one), step("Fix the bug", two))));
    }

    private static PlanMatcher.Input step(String text, PlanStep.Status status) {
        return new PlanMatcher.Input("", text, status, "", null, null, null, null, null, null);
    }

    private void turn(String run, int n, char before, char after, List<String> steps, List<String> completed) {
        if (!completed.isEmpty()) {
            send(new ObjectiveCommand.KeepCheckpoint(new PlanStep.Checkpoint(run, n, tree(after)), completed));
        }
        send(new ObjectiveCommand.RecordTurn(
                new TurnRecord(run, n, now + 1, List.of("a.txt"), steps, now, tree(before), tree(after))));
    }

    /** Two steps done in two turns. */
    private void worked() {
        start();
        send(new ObjectiveCommand.BriefSent(LEAD));
        send(new ObjectiveCommand.SetBase(new WorkspaceRevision("", tree('a'))));
        plan(PlanStep.Status.IN_PROGRESS, PlanStep.Status.PENDING);
        plan(PlanStep.Status.DONE, PlanStep.Status.PENDING);
        turn(LEAD, 1, 'a', 'b', List.of("s1"), List.of("s1"));
        plan(PlanStep.Status.DONE, PlanStep.Status.IN_PROGRESS);
        send(new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET));
        plan(PlanStep.Status.DONE, PlanStep.Status.DONE);
        turn(LEAD, 2, 'b', 'c', List.of("s2"), List.of("s2"));
    }

    private static String said(Timeline.Entry e) {
        return e.step()
                + (switch (e) {
                    case Timeline.Happened h -> "|" + h.event().kind();
                    case Timeline.Kept k -> "|*" + k.point().id();
                });
    }

    @Test
    void theEventsAndTheFilesKeptAreInOrderEachAtItsStep() {
        worked();
        assertEquals(
                List.of(
                        "|CREATED",
                        "|BRIEF_SENT",
                        "|*start",
                        "|PLAN",
                        "s1|STEP",
                        "s1|STEP",
                        "s1|*chat-1#1",
                        "s2|STEP",
                        "s2|CRITERION",
                        "s2|STEP",
                        "s2|*chat-1#2"),
                Timeline.of(o, log).entries().stream().map(TimelineTest::said).toList(),
                "a turn's point stands for its own event, and for the one that kept its steps' files");
    }

    @Test
    void theLogNotReadThePointsAreStillThere() {
        worked();
        assertEquals(
                List.of("|*start", "s1|*chat-1#1", "s2|*chat-1#2"),
                Timeline.of(o, List.of()).entries().stream()
                        .map(TimelineTest::said)
                        .toList());
    }

    @Test
    void aTurnWhoseFilesAreNotKeptStaysALine() {
        start();
        send(new ObjectiveCommand.RecordTurn(new TurnRecord(LEAD, 1, now, List.of("a.txt"), List.of())));
        assertEquals(
                List.of("|CREATED", "|TURN"),
                Timeline.of(o, log).entries().stream().map(TimelineTest::said).toList());
        assertEquals(List.of(), Timeline.points(o));
    }

    @Test
    void filesPutBackReopenTheStepsTakenBackAndTheFilesBeforeArePutBackTheSameWay() {
        worked();
        assertEquals(
                List.of("s1", "s2"),
                Timeline.undone(o, Timeline.point(o, "start").orElseThrow()));
        send(new ObjectiveCommand.Restored(LEAD + "#1", tree('d'), 3, List.of(LEAD)));

        assertEquals(PlanStep.Status.DONE, o.plan().step("s1").orElseThrow().status());
        assertEquals(PlanStep.Status.PENDING, o.plan().step("s2").orElseThrow().status());
        ObjectiveHistory.Restore kept = o.history().restores().getFirst();
        assertEquals("k1", kept.id());
        assertEquals(
                List.of(new ObjectiveHistory.Reopened("s2", new PlanStep.Checkpoint(LEAD, 2, tree('c')))),
                kept.reopened());
        String told = ObjectiveBrief.restored(o, LEAD);
        assertTrue(told != null && told.contains("your turn 1 left them"), told);
        assertNull(ObjectiveBrief.restored(o, "chat-9"), "another folder's run hears nothing");
        String plan = ObjectiveBrief.planChanged(o, s -> s);
        assertTrue(plan != null && plan.contains("s2"), "the lead hears which step is to be done again: " + plan);

        // the lead's list, sent without knowing, does not do the step again
        plan(PlanStep.Status.DONE, PlanStep.Status.DONE);
        assertEquals(PlanStep.Status.PENDING, o.plan().step("s2").orElseThrow().status());

        List<String> said =
                Timeline.of(o, log).entries().stream().map(TimelineTest::said).toList();
        assertEquals(
                said.indexOf("|*k1") + 1, said.indexOf("|RESTORED"), "the files before, then the restore: " + said);

        send(new ObjectiveCommand.RestoreTold(LEAD));
        assertNull(ObjectiveBrief.restored(o, LEAD));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class, send(new ObjectiveCommand.RestoreTold(LEAD)), "told once");

        send(new ObjectiveCommand.Restored("k1", tree('b'), 3, List.of(LEAD)));
        assertEquals(PlanStep.Status.DONE, o.plan().step("s2").orElseThrow().status(), "its files are back");
        assertNull(ObjectiveBrief.planChanged(o, s -> s), "and it is not to be done again");
        assertEquals("k2", o.history().restores().getLast().id());
        assertEquals(
                List.of("s2"),
                Timeline.undone(o, Timeline.point(o, LEAD + "#1").orElseThrow()),
                "done again, it is still the second turn's work");
        assertEquals(
                new PlanStep.Checkpoint(LEAD, 2, tree('c')),
                o.plan().step("s2").orElseThrow().checkpoint());
        assertInstanceOf(
                ObjectiveTransitions.Refused.class,
                send(new ObjectiveCommand.Restored("k9", tree('b'), 3, List.of(LEAD))));
    }

    @Test
    void aPointWithTheWorkAnEarlierRestoreTookOutHasItsStepsDone() {
        worked();
        send(new ObjectiveCommand.Restored("start", tree('d'), 3, List.of(LEAD)));
        assertEquals(PlanStep.Status.PENDING, o.plan().step("s1").orElseThrow().status());
        Timeline.Point one = Timeline.point(o, LEAD + "#1").orElseThrow();
        Plan forked = ObjectiveTransitions.fork(o, "o-2", "chat-5", one, now)
                .objective()
                .plan();
        assertEquals(PlanStep.Status.DONE, forked.step("s1").orElseThrow().status(), "the first turn did it");
        assertEquals(PlanStep.Status.PENDING, forked.step("s2").orElseThrow().status());

        send(new ObjectiveCommand.Restored(one.id(), tree('a'), 1, List.of(LEAD)));
        assertEquals(PlanStep.Status.DONE, o.plan().step("s1").orElseThrow().status());
        assertEquals(PlanStep.Status.PENDING, o.plan().step("s2").orElseThrow().status());

        // a turn after the first restore began without that work: its files do not have it
        send(new ObjectiveCommand.Restored("start", tree('d'), 1, List.of(LEAD)));
        turn(LEAD, 3, 'a', 'f', List.of(), List.of());
        send(new ObjectiveCommand.Restored("start", tree('f'), 1, List.of(LEAD)));
        send(new ObjectiveCommand.Restored(LEAD + "#3", tree('a'), 1, List.of(LEAD)));
        assertEquals(PlanStep.Status.PENDING, o.plan().step("s1").orElseThrow().status());
    }

    @Test
    void aStepDoneWithNoWordThatItBeganIsDoneAgainWithItsFilesToo() {
        start();
        send(new ObjectiveCommand.SetBase(new WorkspaceRevision("", tree('a'))));
        plan(PlanStep.Status.IN_PROGRESS, PlanStep.Status.PENDING);
        plan(PlanStep.Status.DONE, PlanStep.Status.DONE); // seen in the app: the second was never in progress
        turn(LEAD, 1, 'a', 'b', List.of("s1"), List.of("s1", "s2"));
        send(new ObjectiveCommand.Restored("start", tree('d'), 3, List.of(LEAD)));
        assertEquals(
                List.of("s1", "s2"),
                o.history().restores().getFirst().reopened().stream()
                        .map(Object::toString)
                        .map(s -> s.replaceFirst("^\\w+\\[step=(\\w+),.*", "$1"))
                        .toList());
        send(new ObjectiveCommand.Restored(LEAD + "#1", tree('a'), 1, List.of(LEAD)));
        assertEquals(PlanStep.Status.DONE, o.plan().step("s1").orElseThrow().status());
        assertEquals(PlanStep.Status.DONE, o.plan().step("s2").orElseThrow().status());
    }

    @Test
    void aStepDoneInATurnThatChangedNoFileStaysDone() {
        start();
        send(new ObjectiveCommand.SetBase(new WorkspaceRevision("", tree('a'))));
        plan(PlanStep.Status.DONE, PlanStep.Status.PENDING);
        send(new ObjectiveCommand.KeepCheckpoint(new PlanStep.Checkpoint(LEAD, 1, tree('a')), List.of("s1")));
        assertEquals(List.of(), Timeline.undone(o, Timeline.point(o, "start").orElseThrow()));
    }

    @Test
    void whatARoleChangedInItsOwnWorktreeIsThereFromItsMerge() {
        worked();
        long added = now;
        send(new ObjectiveCommand.AddRole(
                new Role("chat-2", Role.Kind.TESTER, "", added, "/tree", "base", 0, List.of())));
        plan(PlanStep.Status.DONE, PlanStep.Status.PENDING);
        plan(PlanStep.Status.DONE, PlanStep.Status.DONE);
        turn("chat-2", 1, 'b', 'e', List.of("s2"), List.of("s2"));
        Timeline.Point two = Timeline.point(o, LEAD + "#2").orElseThrow();
        assertEquals(List.of(), Timeline.undone(o, two), "not merged: not in the lead's folder to take out of it");
        assertEquals(List.of(), Timeline.mergedAfter(o, two));
        send(new ObjectiveCommand.RoleBrought("chat-2", "base2", true));
        assertEquals(List.of("s2"), Timeline.undone(o, two));
        assertEquals(1, Timeline.mergedAfter(o, two).size());
    }

    @Test
    void onlySoManyRestoresAreKeptAndNoIdIsGivenTwice() {
        worked();
        for (int i = 0; i < ObjectiveHistory.MAX + 2; i++) {
            send(new ObjectiveCommand.Restored("start", tree('d'), 1, List.of()));
        }
        assertEquals(ObjectiveHistory.MAX, o.history().restores().size());
        assertEquals("k3", o.history().restores().getFirst().id());
        assertEquals(
                "k" + (ObjectiveHistory.MAX + 2),
                o.history().restores().getLast().id());
    }

    @Test
    void aForkIsTheSameContractWithNothingCheckedAndThePlanAsItStoodThere() {
        worked();
        Timeline.Point one = Timeline.point(o, LEAD + "#1").orElseThrow();
        plan(PlanStep.Status.DONE, PlanStep.Status.IN_PROGRESS);
        send(new ObjectiveCommand.Forked(one.id(), "o-2"));
        assertEquals(
                "|FORKED",
                said(Timeline.of(o, log).entries().getLast()),
                "the whole objective's, not the step's being done");
        ObjectiveTransitions.Changed made = ObjectiveTransitions.fork(o, "o-2", "chat-5", one, now);
        Objective fork = made.objective();
        assertEquals(o.outcome(), fork.outcome());
        assertEquals(List.of("chat-5"), fork.runIds());
        assertEquals(ObjectiveState.READY, fork.state());
        assertEquals(1, o.metCount());
        assertEquals(0, fork.metCount(), "what was checked there does not count here");
        assertFalse(fork.review().exists());
        assertEquals(o.base(), fork.base(), "a test fails on the same code before the change");
        assertEquals(PlanStep.Status.DONE, fork.plan().step("s1").orElseThrow().status());
        assertEquals(
                PlanStep.Status.PENDING, fork.plan().step("s2").orElseThrow().status());
        assertEquals(
                new ObjectiveHistory.Origin("o-1", LEAD + "#1"), fork.history().origin());
        assertEquals(
                List.of(ObjectiveEvent.Kind.CREATED, ObjectiveEvent.Kind.FORK_OF, ObjectiveEvent.Kind.BASE),
                made.events().stream().map(ObjectiveEvent::kind).toList());
        assertTrue(ObjectiveBrief.of(fork, s -> s).contains("another attempt"));
    }

    @Test
    void theHistorySurvivesARestartAndAnEndedObjectiveCanBeForked(@TempDir Path dir) throws Exception {
        ObjectiveStore store = new ObjectiveStore(dir);
        String id =
                store.create("/p", "Fix it", List.of("It works"), LEAD, 1_000).id();
        store.apply(id, new ObjectiveCommand.SetBase(new WorkspaceRevision("", tree('a'))), 2_000);
        store.apply(
                id,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.AGENT_LIST, List.of(step("Fix the bug", PlanStep.Status.DONE))),
                2_100);
        store.apply(
                id,
                new ObjectiveCommand.KeepCheckpoint(new PlanStep.Checkpoint(LEAD, 1, tree('b')), List.of("s1")),
                2_200);
        store.apply(
                id,
                new ObjectiveCommand.RecordTurn(
                        new TurnRecord(LEAD, 1, 2_200, List.of("a.txt"), List.of("s1"), 2_050, tree('a'), tree('b'))),
                2_200);
        store.apply(id, new ObjectiveCommand.Restored(Timeline.START, tree('d'), 2, List.of(LEAD, "chat-2")), 3_000);
        store.apply(id, new ObjectiveCommand.Cancel(), 4_000);
        Timeline.Point start =
                Timeline.point(store.find(id).orElseThrow(), Timeline.START).orElseThrow();
        Objective fork = store.fork("o-fork", id, "chat-5", start, 5_000);

        ObjectiveStore again = new ObjectiveStore(dir);
        assertEquals(store.find(id).orElseThrow(), again.find(id).orElseThrow());
        ObjectiveHistory.Restore restored =
                again.find(id).orElseThrow().history().restores().getFirst();
        assertEquals(
                List.of(new ObjectiveHistory.Reopened("s1", new PlanStep.Checkpoint(LEAD, 1, tree('b')))),
                restored.reopened());
        assertEquals(fork, again.find("o-fork").orElseThrow());
        assertNotEquals(ObjectiveHistory.NONE, again.find(id).orElseThrow().history());
        List<ObjectiveEvent> events = again.events(id);
        assertEquals(ObjectiveEvent.Kind.FORKED, events.getLast().kind());
        assertEquals("start=o-fork", events.getLast().detail());
        assertTrue(Files.readString(dir.resolve("objectives/index.json"))
                .contains("\"schemaVersion\" : " + ObjectiveStore.SCHEMA_VERSION));
    }
}
