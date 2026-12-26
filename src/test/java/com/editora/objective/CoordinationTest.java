package com.editora.objective;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C13 (docs/design/ade/objectives.md): the files two pieces of work share, the attempts at one objective and the one
 * kept, an objective handed to another agent, and the list of what it leaves to read.
 */
class CoordinationTest {

    private static final UnaryOperator<String> SAME = UnaryOperator.identity();
    /** Each objective's lead works in a folder named by its run. */
    private static final UnaryOperator<String> OWN = run -> "/w/" + run;

    private static final String TREE = "a".repeat(40);

    private static Objective after(Objective o, ObjectiveCommand command, long at) {
        return assertInstanceOf(
                        ObjectiveTransitions.Changed.class,
                        ObjectiveTransitions.apply(o, command, at),
                        () -> "for " + command)
                .objective();
    }

    private static String refused(Objective o, ObjectiveCommand command) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, command, 900))
                .reason();
    }

    private static Objective made(String id, String project, String lead) {
        return ObjectiveTransitions.create(
                        id, project, ObjectiveSpec.of("Outcome of " + id, List.of("It works")), lead, 100)
                .objective();
    }

    private static Objective turn(Objective o, String run, int turn, long ended, String... files) {
        return after(
                o,
                new ObjectiveCommand.RecordTurn(
                        new TurnRecord(run, turn, ended, List.of(files), List.of(), ended - 10, "", "")),
                ended);
    }

    private static Objective plan(Objective o, long at, PlanStep.Status status, String... files) {
        return after(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(new PlanMatcher.Input(
                                "", "Do it", status, "", null, null, null, null, null, List.of(files)))),
                at);
    }

    // ---- Conflict Radar ----

    @Test
    void twoOpenObjectivesOfAProjectShareTheFilesBothChanged() {
        Objective a = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java", "src/B.java");
        Objective b = turn(made("b", "/p", "rb"), "rb", 1, 210, "src/B.java", "src/C.java");
        Objective elsewhere = turn(made("c", "/q", "rc"), "rc", 1, 220, "src/B.java");

        Map<String, List<ConflictRadar.Overlap>> found = ConflictRadar.of(List.of(a, b, elsewhere), OWN);

        assertEquals(
                Map.of(
                        "a",
                        List.of(new ConflictRadar.Overlap(
                                "b", "", "", ConflictRadar.Kind.CHANGED, false, List.of("src/B.java"))),
                        "b",
                        List.of(new ConflictRadar.Overlap(
                                "a", "", "", ConflictRadar.Kind.CHANGED, false, List.of("src/B.java")))),
                found);
        assertEquals(1, ConflictRadar.changed(found.get("a")));
        assertTrue(
                ConflictRadar.of(List.of(a, b), run -> "/p").get("a").getFirst().sameFolder());
        assertFalse(
                ConflictRadar.of(List.of(a, b), run -> "").get("a").getFirst().sameFolder(), "not known: not said");

        Objective ended = after(b, new ObjectiveCommand.Cancel(), 300);
        assertEquals(Map.of(), ConflictRadar.of(List.of(a, ended), OWN), "one that ended meets nothing");
    }

    @Test
    void aPlannedFileMeetsOneChangedOrPlannedElsewhereAndSaysSo() {
        Objective a = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/pay/Retry.java", "README.md");
        Objective b = plan(made("b", "/p", "rb"), 210, PlanStep.Status.PENDING, "src/pay/");

        List<ConflictRadar.Overlap> found = ConflictRadar.of(List.of(a, b), OWN).get("b");

        assertEquals(
                List.of(new ConflictRadar.Overlap(
                        "a", "", "", ConflictRadar.Kind.PLANNED, false, List.of("src/pay/Retry.java"))),
                found);
        assertEquals(0, ConflictRadar.changed(found), "nothing both changed yet");

        Objective c = plan(made("c", "/p", "rc"), 220, PlanStep.Status.PENDING, "src/pay/Limit.java");
        assertEquals(
                List.of("src/pay/Limit.java"),
                ConflictRadar.of(List.of(b, c), OWN).get("b").getFirst().files(),
                "the narrower of two plans");

        Objective done = plan(made("d", "/p", "rd"), 230, PlanStep.Status.DONE, "src/pay/");
        assertEquals(Map.of(), ConflictRadar.of(List.of(a, done), OWN), "a step that is done plans nothing");
    }

    @Test
    void aRoleInItsOwnWorktreeSharesWithTheLeadWhatBothChangedSinceTheLastMerge() {
        Objective o = turn(made("a", "/p", "ra"), "ra", 1, 150, "src/Old.java");
        o = after(
                o,
                new ObjectiveCommand.AddRole(new Role("t", Role.Kind.TESTER, "", 200, "/t", "base0", 0, List.of())),
                200);
        o = turn(o, "t", 1, 300, "src/A.java", "src/Old.java");
        assertEquals(Map.of(), ConflictRadar.of(List.of(o), OWN), "the role started from the lead's earlier change");

        o = turn(o, "ra", 2, 310, "src/A.java");
        assertEquals(
                List.of(new ConflictRadar.Overlap(
                        "a", "t", "ra", ConflictRadar.Kind.CHANGED, false, List.of("src/A.java"))),
                ConflictRadar.of(List.of(o), OWN).get("a"));

        Objective merged = after(o, new ObjectiveCommand.RoleBrought("t", "base1", true), 400);
        assertEquals(Map.of(), ConflictRadar.of(List.of(merged), OWN), "merged: there is nothing left to meet");
    }

    // ---- attempts ----

    private static Objective another(Objective of, String id, String run, long now) {
        Objective source = of.base().known() ? of : after(of, new ObjectiveCommand.SetBase(base()), now);
        Timeline.Point start = Timeline.point(source, Timeline.START).orElseThrow();
        return ObjectiveTransitions.fork(source, id, run, start, now).objective();
    }

    private static WorkspaceRevision base() {
        return new WorkspaceRevision("b".repeat(40), TREE);
    }

    @Test
    void attemptsAreOneFamilyAndDoNotAlarmEachOther() {
        Objective first = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java");
        Objective second = turn(another(first, "b", "rb", 300), "rb", 1, 310, "src/A.java");
        Objective third = another(second, "c", "rc", 400);
        Objective other = made("z", "/p", "rz");
        List<Objective> all = List.of(third, other, second, first);

        for (Objective o : List.of(first, second, third)) {
            assertEquals(
                    List.of("a", "b", "c"),
                    Attempts.of(o, all).stream().map(Objective::id).toList());
        }
        assertEquals(List.of(other), Attempts.of(other, all));
        assertEquals(List.of(other), Attempts.of(other, List.of(other)));
        assertEquals(Map.of(), ConflictRadar.of(all, OWN), "one of them is kept: they do not meet");

        assertEquals(
                List.of("b", "c"),
                Attempts.of(third, List.of(third, second, other)).stream()
                        .map(Objective::id)
                        .toList(),
                "the first one gone from the store");
        Objective ended = after(first, new ObjectiveCommand.Cancel(), 500);
        assertEquals(
                List.of("c"),
                Attempts.givenUpFor(second, List.of(ended, second, third, other)).stream()
                        .map(Objective::id)
                        .toList());
    }

    @Test
    void anAttemptIsScoredByWhatWasObserved() {
        Objective o = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java", "src/B.java");
        o = after(o, new ObjectiveCommand.Spend("ra", 1, 90_000, 0.5), 210);
        assertNull(Attempts.score(o).tests(), "no test run was observed");
        o = after(o, new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET), 220);

        Attempts.Score score = Attempts.score(o);

        assertEquals(1, score.met());
        assertEquals(1, score.criteria());
        assertEquals(2, score.files());
        assertEquals(1, score.turns());
        assertEquals(90_000, score.worked());
        assertEquals(0.5, score.cost());
    }

    @Test
    void oneGivenUpForAnotherSaysWhy() {
        Objective o = after(made("a", "/p", "ra"), new ObjectiveCommand.Cancel(true), 200);
        assertEquals(ObjectiveState.CANCELLED, o.state());
        assertEquals(Objective.Reasons.OTHER_KEPT, o.stateReason());
        assertNull(
                after(made("b", "/p", "rb"), new ObjectiveCommand.Cancel(), 200).stateReason());
    }

    // ---- hand off ----

    @Test
    void aHandOffMakesTheNewRunTheLeadAndKeepsTheRest() {
        Objective o = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java");
        o = after(o, new ObjectiveCommand.AddRole(new Role("v", Role.Kind.REVIEWER, "", 210)), 210);

        ObjectiveTransitions.Changed changed = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(o, new ObjectiveCommand.HandOff("rb", "codex"), 300));
        Objective handed = changed.objective();

        assertEquals("rb", ObjectiveAttention.leadRun(handed));
        assertEquals(List.of("ra", "v", "rb"), handed.runIds());
        assertTrue(handed.ledBefore("ra"));
        assertFalse(handed.ledBefore("rb"));
        assertFalse(handed.ledBefore("v"), "a role never led it");
        assertFalse(handed.ledBefore("x"), "nor did a stranger");
        assertEquals("earlier lead", handed.ownerName("ra"));
        assertEquals("lead", handed.ownerName("rb"));
        assertEquals(o.state(), handed.state());
        assertEquals(o.review(), handed.review());
        assertEquals(ObjectiveEvent.Kind.HANDED_OFF, changed.events().getFirst().kind());
        assertEquals("rb=codex", changed.events().getFirst().detail());

        assertEquals("knownRun", refused(handed, new ObjectiveCommand.HandOff("ra", "claude")));
        Objective working = after(o, new ObjectiveCommand.RunWorking(), 310);
        assertEquals("busy", refused(working, new ObjectiveCommand.HandOff("rb", "codex")));
        Objective taken = after(o, new ObjectiveCommand.TakeOver(false), 320);
        assertEquals("notNow", refused(taken, new ObjectiveCommand.HandOff("rb", "codex")));
        Objective ended = after(o, new ObjectiveCommand.Cancel(), 330);
        assertEquals("ended", refused(ended, new ObjectiveCommand.HandOff("rb", "codex")));
    }

    @Test
    void theNextLeadReadsWhatWasKeptAndTheLastWordsAsAnothers() {
        Objective o = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java");
        String told = ObjectiveBrief.handedOff(o, "Claude Code", "Half done.\nNext: the tests", SAME);

        assertTrue(told.contains("Files changed so far: src/A.java."), told);
        assertTrue(told.contains("> Half done.\n> Next: the tests"), told);
        assertFalse(told.contains("Decisions the developer made"), told);
        assertTrue(ObjectiveBrief.handedOff(made("b", "/p", "rb"), "Claude Code", " ", SAME)
                .contains("Files changed so far: none."));
        String longest = ObjectiveBrief.handedOff(o, "Claude Code", "x".repeat(50_000), SAME);
        assertTrue(longest.length() < ObjectiveBrief.LAST_WORDS + 2_000, "cut: " + longest.length());
        assertTrue(
                ObjectiveBrief.handedOff(o, "Claude Code", "token=abc", t -> t.replace("abc", "•••"))
                        .contains("token=•••"),
                "redacted");
    }

    @Test
    void theNextLeadHearsWhatTheDeveloperChangedByHand() {
        Objective o = turn(made("a", "/p", "ra"), "ra", 1, 200, "src/A.java");
        assertFalse(ObjectiveBrief.handedOff(o, "Claude Code", "", SAME).contains("by hand"));
        o = after(o, new ObjectiveCommand.TakeOver(false), 300);
        o = after(o, new ObjectiveCommand.TakenOver(TREE), 310);
        o = after(o, new ObjectiveCommand.GiveBack(List.of("src/B.java"), List.of()), 320);

        assertTrue(
                ObjectiveBrief.handedOff(o, "Claude Code", "", SAME)
                        .contains("by hand, which you do not undo: src/B.java."),
                ObjectiveBrief.handedOff(o, "Claude Code", "", SAME));
    }

    // ---- the list of artifacts ----

    @Test
    void theArtifactsAreThePlanTheReportsTheRecordsTheOutputsAndTheDocuments() {
        Objective o = plan(made("a", "/p", "ra"), 150, PlanStep.Status.PENDING);
        assertEquals(
                List.of(ArtifactIndex.Kind.PLAN),
                ArtifactIndex.of(o).stream().map(ArtifactIndex.Item::kind).toList());
        o = after(o, new ObjectiveCommand.AddRole(new Role("v", Role.Kind.REVIEWER, "", 160)), 160);
        o = after(o, new ObjectiveCommand.KeepReport("v", 1, "Looks right\nmore"), 170);
        o = turn(o, "ra", 1, 200, "src/A.java", "docs/design.md", "docs/flow.SVG", "a.md/code.java");
        o = turn(o, "ra", 2, 220, "docs/design.md");

        List<ArtifactIndex.Item> items = ArtifactIndex.of(o);

        assertEquals(
                List.of("PLAN r1", "DOCUMENT docs/design.md", "DOCUMENT docs/flow.SVG", "REPORT Looks right"),
                items.stream().map(i -> i.kind() + " " + i.title()).toList());
        assertEquals(220, items.get(1).at(), "a document once, as last changed");
        assertEquals(
                Optional.of("a1"),
                items.stream()
                        .filter(i -> i.kind() == ArtifactIndex.Kind.REPORT)
                        .map(ArtifactIndex.Item::id)
                        .findFirst());
    }
}
