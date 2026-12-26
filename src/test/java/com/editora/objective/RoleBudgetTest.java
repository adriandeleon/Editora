package com.editora.objective;

import java.util.List;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roles and budgets (O10, docs/design/ade/objectives.md): a role adds a run of the objective and is said once; a
 * budget's limits are kept, what was spent is counted per run, and spending it says so once and pauses a busy
 * objective; the brief tells a role's run its role and the lead its roles and budget.
 */
class RoleBudgetTest {

    private static final long T0 = 1_000;

    private static Objective made() {
        return ObjectiveTransitions.create(
                        "o-1", "/p", ObjectiveSpec.of("Fix the parser", List.of("Signs parse")), "lead", T0)
                .objective();
    }

    private static Objective changed(Objective o, ObjectiveCommand command) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, command, T0 + 1))
                .objective();
    }

    private static List<ObjectiveEvent> events(Objective o, ObjectiveCommand command) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, command, T0 + 1))
                .events();
    }

    private static String refused(Objective o, ObjectiveCommand command) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, command, T0 + 1))
                .reason();
    }

    private static Role role(String run, Role.Kind kind) {
        return new Role(run, kind, "", T0);
    }

    @Test
    void aRoleAddsARunOfTheObjectiveOnceAndNoMoreThanTheMost() {
        Objective o = made();
        ObjectiveCommand add = new ObjectiveCommand.AddRole(role("tester-1", Role.Kind.TESTER));
        Objective after = changed(o, add);
        assertEquals(List.of("lead", "tester-1"), after.runIds());
        assertEquals(Role.Kind.TESTER, after.role("tester-1").orElseThrow().kind());
        assertTrue(after.role("lead").isEmpty(), "the lead has no role");
        assertEquals(
                List.of(ObjectiveEvent.Kind.ROLE),
                events(o, add).stream().map(ObjectiveEvent::kind).toList());
        assertEquals("tester-1=tester", events(o, add).getFirst().detail());

        assertEquals("knownRun", refused(after, add), "the same run twice");
        assertEquals(
                "knownRun", refused(o, new ObjectiveCommand.AddRole(role("lead", Role.Kind.REVIEWER))), "the lead");
        Objective full = o;
        for (int i = 0; i < Role.MAX; i++) {
            full = changed(full, new ObjectiveCommand.AddRole(role("r" + i, Role.Kind.REVIEWER)));
        }
        assertEquals("tooManyRoles", refused(full, new ObjectiveCommand.AddRole(role("one-more", Role.Kind.TESTER))));
        Objective ended = changed(o, new ObjectiveCommand.Cancel());
        assertEquals("ended", refused(ended, add));
    }

    @Test
    void limitsAreClampedAndTheFirstSpentIsNamed() {
        assertFalse(Budget.NONE.limited());
        assertNull(Budget.NONE.overrun());
        assertEquals(Long.MAX_VALUE, Budget.NONE.msLeft());
        Budget wild = Budget.NONE.limits(-3, 99_999, Double.NaN);
        assertEquals(0, wild.maxTurns());
        assertEquals(Budget.MOST_MINUTES, wild.maxMinutes());
        assertEquals(0, wild.maxCost());

        Budget b = Budget.NONE.limits(2, 10, 1.0);
        assertTrue(b.limited());
        assertNull(b.overrun());
        assertEquals(600_000, b.msLeft());
        Budget oneTurn = b.spent("lead", 1, 60_000, null);
        assertNull(oneTurn.overrun(), "within all three");
        assertEquals(540_000, oneTurn.msLeft());
        assertEquals(Budget.MINUTES, oneTurn.overrun(600_000), "had its runs worked ten minutes");
        assertEquals(Budget.TURNS, oneTurn.spent("tester", 1, 0, null).overrun(), "two turns, of any runs");
        assertEquals(Budget.MINUTES, b.spent("lead", 0, 600_000, null).overrun());
        assertEquals(Budget.COST, b.spent("lead", 0, 0, 1.0).overrun());
        assertEquals(
                Budget.TURNS, b.spent("lead", 2, 600_000, 2.0).overrun(), "turns first, when all are spent at once");
    }

    @Test
    void costIsEachRunsOwnTotalAddedUpAndAFreshCountIsAllNew() {
        Budget b = Budget.NONE.limits(0, 0, 10);
        b = b.spent("lead", 0, 0, 0.40);
        b = b.spent("lead", 0, 0, 0.42); // its agent's running total: 0.02 more, not 0.42
        b = b.spent("tester", 0, 0, 0.10);
        assertEquals(0.52, b.cost(), 1e-9);
        b = b.spent("lead", 0, 0, 0.05); // lower than it said: a new agent process counts again
        assertEquals(0.57, b.cost(), 1e-9);
        assertEquals(b, b.spent("lead", 0, 0, null), "no report: nothing changes");
        assertEquals(b, b.spent("lead", 0, 0, Double.NaN), "no number: nothing changes");
        assertEquals(b, b.spent("lead", 0, 0, -1.0), "below nothing: nothing changes");
    }

    @Test
    void spendingTheBudgetIsSaidOnceAndPausesAWorkingObjective() {
        Objective o = changed(made(), new ObjectiveCommand.SetBudget(2, 0, 0));
        assertEquals(2, o.budget().maxTurns());
        assertEquals(
                "2/0/0.0",
                events(made(), new ObjectiveCommand.SetBudget(2, 0, 0))
                        .getFirst()
                        .detail());
        assertSame(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.SetBudget(2, 0, 0), T0 + 1)
                        .getClass(),
                "the same limits: unchanged");
        Objective working = changed(o, new ObjectiveCommand.RunWorking());

        ObjectiveCommand turn = new ObjectiveCommand.Spend("lead", 1, 5_000, null);
        Objective one = changed(working, turn);
        assertEquals(List.of(), events(working, turn), "within it: counted, nothing said");
        assertEquals(ObjectiveState.RUNNING, one.state());
        assertEquals(5_000, one.budget().workedMs());

        List<ObjectiveEvent> spent = events(one, turn);
        assertEquals(
                List.of(ObjectiveEvent.Kind.BUDGET, ObjectiveEvent.Kind.STATE),
                spent.stream().map(ObjectiveEvent::kind).toList());
        assertEquals(Budget.TURNS, spent.getFirst().detail());
        Objective two = changed(one, turn);
        assertEquals(ObjectiveState.PAUSED, two.state());
        assertEquals(Objective.Reasons.BUDGET, two.stateReason());
        assertEquals(List.of(), events(two, turn), "spent before: not said again");

        // A stop after it leaves the budget's reason; a raise keeps it paused until the developer's next prompt.
        assertSame(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(two, new ObjectiveCommand.RunStopped(), T0 + 2)
                        .getClass());
        assertSame(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(two, new ObjectiveCommand.RunWorking(), T0 + 2)
                        .getClass(),
                "a run still listed as working while it is stopped: still paused for the budget");
        Objective stoppedLate = changed(
                changed(changed(made(), new ObjectiveCommand.SetBudget(1, 0, 0)), new ObjectiveCommand.RunWorking()),
                new ObjectiveCommand.Spend("lead", 1, 0, null));
        assertEquals(Objective.Reasons.BUDGET, stoppedLate.stateReason());
        Objective unpaused = stoppedLate.withState(ObjectiveState.RUNNING, null, T0 + 3);
        Objective stopped = changed(unpaused, new ObjectiveCommand.RunStopped());
        assertEquals(Objective.Reasons.BUDGET, stopped.stateReason(), "stopped while it is spent: for the budget");
        Objective raised = changed(two, new ObjectiveCommand.SetBudget(5, 0, 0));
        assertNull(raised.budget().overrun());
        assertEquals(ObjectiveState.PAUSED, raised.state());
        assertEquals(
                ObjectiveState.RUNNING,
                changed(raised, new ObjectiveCommand.RunWorking()).state());

        // Spent while nothing works: said, and the state left as it is.
        Objective idle = changed(made(), new ObjectiveCommand.SetBudget(1, 0, 0));
        assertEquals(
                List.of(ObjectiveEvent.Kind.BUDGET),
                events(idle, turn).stream().map(ObjectiveEvent::kind).toList());
        assertEquals(ObjectiveState.READY, changed(idle, turn).state());
    }

    @Test
    void aLimitAlreadySpentAsItIsSetIsSaidAndStopsAWorkingObjective() {
        ObjectiveCommand turn = new ObjectiveCommand.Spend("lead", 1, 0, null);
        Objective three = changed(changed(changed(made(), turn), turn), turn); // three turns, no limit yet
        assertNull(three.budget().overrun());

        // Idle: the limit set and spent, said once; the state left as it is.
        ObjectiveCommand two = new ObjectiveCommand.SetBudget(2, 0, 0);
        assertEquals(
                List.of(ObjectiveEvent.Kind.BUDGET_SET, ObjectiveEvent.Kind.BUDGET),
                events(three, two).stream().map(ObjectiveEvent::kind).toList());
        Objective set = changed(three, two);
        assertEquals(ObjectiveState.READY, set.state());
        assertEquals(List.of(), events(set, turn), "said when set: not again at the next turn");
        assertEquals(
                List.of(ObjectiveEvent.Kind.BUDGET_SET),
                events(set, new ObjectiveCommand.SetBudget(1, 0, 0)).stream()
                        .map(ObjectiveEvent::kind)
                        .toList(),
                "lowered while spent: only the new limit");

        // Working: paused for it, as a turn that spends it pauses it.
        Objective working = changed(three, new ObjectiveCommand.RunWorking());
        assertEquals(
                List.of(ObjectiveEvent.Kind.BUDGET_SET, ObjectiveEvent.Kind.BUDGET, ObjectiveEvent.Kind.STATE),
                events(working, two).stream().map(ObjectiveEvent::kind).toList());
        Objective paused = changed(working, two);
        assertEquals(ObjectiveState.PAUSED, paused.state());
        assertEquals(Objective.Reasons.BUDGET, paused.stateReason());
    }

    @Test
    void theBriefTellsARoleItsRoleAndTheLeadItsRolesAndBudget() {
        UnaryOperator<String> same = UnaryOperator.identity();
        Objective o = changed(made(), new ObjectiveCommand.AddRole(role("tester-1", Role.Kind.TESTER)));
        o = changed(o, new ObjectiveCommand.AddRole(role("reviewer-1", Role.Kind.REVIEWER)));
        o = changed(o, new ObjectiveCommand.SetBudget(10, 30, 2.5));

        String lead = ObjectiveBrief.of(o, "lead", same);
        assertEquals(ObjectiveBrief.of(o, same), lead, "a lead is told the brief alone");
        assertTrue(lead.contains("side sessions work on it: a tester, a reviewer."), lead);
        assertTrue(lead.contains("Budget, for all its runs together: 10 turns, 30 minutes of run time, $2.50;"), lead);
        assertFalse(lead.contains("## Your role"), lead);

        String tester = ObjectiveBrief.of(o, "tester-1", same);
        assertTrue(tester.startsWith(lead), "the whole brief, then the role");
        assertTrue(tester.contains("## Your role: tester"), tester);
        assertTrue(tester.contains("do not change the production code"), tester);
        String reviewer = ObjectiveBrief.of(o, "reviewer-1", same);
        assertTrue(reviewer.contains("## Your role: reviewer"), reviewer);
        assertTrue(reviewer.contains("Editora holds you in Plan mode: you read, you do not edit."), reviewer);
        assertEquals(
                reviewer, ObjectiveBrief.of(o, Role.Kind.REVIEWER, false, same), "a role being started, by its kind");

        String none = ObjectiveBrief.of(made(), same);
        assertFalse(none.contains("side sessions"), none);
        assertFalse(none.contains("Budget"), none);
    }
}
