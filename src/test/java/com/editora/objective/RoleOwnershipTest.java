package com.editora.objective;

import java.util.List;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Roles with work and files of their own (C8, docs/design/ade/objectives.md): the coordinator gives steps out, all or
 * none; a role's files outside its steps are named; what it did in its own worktree, its turns and its test runs, is the
 * objective's only once merged; its reports are kept.
 */
class RoleOwnershipTest {

    private static final UnaryOperator<String> SAME = UnaryOperator.identity();

    private static Objective after(Objective o, ObjectiveCommand command, long at) {
        return assertInstanceOf(ObjectiveTransitions.Changed.class, ObjectiveTransitions.apply(o, command, at))
                .objective();
    }

    private static String refused(Objective o, ObjectiveCommand command) {
        return assertInstanceOf(ObjectiveTransitions.Refused.class, ObjectiveTransitions.apply(o, command, 900))
                .reason();
    }

    private static PlanMatcher.Input step(String text, List<String> files) {
        return new PlanMatcher.Input("", text, PlanStep.Status.PENDING, "", null, null, null, null, null, files);
    }

    /** The lead, a tester in its own worktree {@code /t}, a coordinator, and a plan of three steps. */
    private static Objective made() {
        Objective o = ObjectiveTransitions.create(
                        "o-1", "/p", ObjectiveSpec.of("Fix the parser", List.of("Signs parse")), "lead", 100)
                .objective();
        o = after(
                o,
                new ObjectiveCommand.AddRole(new Role("t", Role.Kind.TESTER, "", 110, "/t", "base0", 0, List.of())),
                110);
        o = after(o, new ObjectiveCommand.AddRole(new Role("c", Role.Kind.COORDINATOR, "", 120)), 120);
        return after(
                o,
                new ObjectiveCommand.UpdatePlan(
                        Plan.Source.TOOL,
                        List.of(
                                step("Fix it", List.of("src/main/")),
                                step("Write the tests", List.of()),
                                step("Document it", List.of("docs/*.md")))),
                130);
    }

    private static ObjectiveCommand.AssignSteps.Assignment give(String step, String run, List<String> files) {
        return new ObjectiveCommand.AssignSteps.Assignment(step, run, files);
    }

    private static TurnRecord turn(String run, int turn, long from, long to, String... files) {
        return new TurnRecord(run, turn, to, List.of(files), List.of(), from, "", "");
    }

    @Test
    void aPatternNamesAFileAFolderOrPartOfANameAndNothingElse() {
        assertTrue(FilePatterns.matches("src/A.java", "src/A.java"));
        assertFalse(FilePatterns.matches("src/A.java", "src/A.javac"));
        assertTrue(FilePatterns.matches("src/test", "src/test/java/ATest.java"), "a folder, no slash");
        assertTrue(FilePatterns.matches("src/test/", "src/test/java/ATest.java"));
        assertFalse(FilePatterns.matches("src/test", "src/testing/A.java"), "not a name it begins");
        assertTrue(FilePatterns.matches("docs/*.md", "docs/a.md"));
        assertFalse(FilePatterns.matches("docs/*.md", "docs/de/a.md"), "* stays in its folder");
        assertTrue(FilePatterns.matches("**/*Test.java", "src/test/java/ATest.java"));
        assertTrue(FilePatterns.matches("**/*Test.java", "ATest.java"), "**/ is no folder too");
        assertTrue(FilePatterns.matches("src/**", "src/a/b"));
        assertTrue(FilePatterns.matches("a?.txt", "ab.txt"));
        assertFalse(FilePatterns.matches("a?.txt", "a/.txt"));
        assertFalse(FilePatterns.matches("a.b", "axb"), "a dot is a dot");
        assertEquals(List.of("src/a", "b"), FilePatterns.normal(List.of(" ./src\\a ", "src/a", " ", "b")));
        assertEquals(List.of(), FilePatterns.normal(List.of("x".repeat(FilePatterns.MAX_LENGTH + 1))), "never cut");
    }

    @Test
    void theCoordinatorGivesStepsAllOrNoneAndTheLeadIsToldWhoDidIt() {
        Objective o = made();
        ObjectiveTransitions.Changed given = assertInstanceOf(
                ObjectiveTransitions.Changed.class,
                ObjectiveTransitions.apply(
                        o,
                        new ObjectiveCommand.AssignSteps(
                                "c", List.of(give("s2", "t", List.of("src/test/")), give("s1", "", null))),
                        200));
        PlanStep tests = given.objective().plan().step("s2").orElseThrow();
        assertEquals("t", tests.owner());
        assertEquals(List.of("src/test/"), tests.files());
        assertEquals(
                List.of("src/main/"),
                given.objective().plan().step("s1").orElseThrow().files(),
                "kept");
        assertEquals(
                List.of("s2=tester"),
                given.events().stream()
                        .filter(e -> e.kind() == ObjectiveEvent.Kind.ASSIGNED)
                        .map(ObjectiveEvent::detail)
                        .toList(),
                "the lead had s1 already");
        assertEquals("c", given.objective().plan().untold().getLast().by());
        String told = ObjectiveBrief.planChanged(given.objective(), SAME);
        assertTrue(told.contains("The coordinator: step s2 \"Write the tests\" is now for the tester"), told);
        assertFalse(told.contains("The developer changed"), told);
        assertTrue(ObjectiveBrief.onlyPlanChanged(told), told);

        // One wrong entry keeps none of them.
        assertEquals(
                "unknownStep",
                refused(
                        o,
                        new ObjectiveCommand.AssignSteps("c", List.of(give("s2", "t", null), give("s9", "t", null)))));
        assertEquals(
                "unknownRole", refused(o, new ObjectiveCommand.AssignSteps("c", List.of(give("s2", "nobody", null)))));
        assertEquals(
                "notCoordinator", refused(o, new ObjectiveCommand.AssignSteps("t", List.of(give("s2", "t", null)))));
        assertEquals("noSteps", refused(o, new ObjectiveCommand.AssignSteps("c", List.of())));
        assertEquals(
                "oneCoordinator",
                refused(o, new ObjectiveCommand.AddRole(new Role("c2", Role.Kind.COORDINATOR, "", 200))));
    }

    @Test
    void filesOnlyAreKeptWithoutANewOwner() {
        Objective o = made();
        Objective after =
                after(o, new ObjectiveCommand.AssignSteps("c", List.of(give("s1", "", List.of("src/main/a/")))), 200);
        assertEquals(
                List.of("src/main/a/"), after.plan().step("s1").orElseThrow().files());
        assertEquals(o.plan().untold(), after.plan().untold(), "no owner changed: nothing to tell");
    }

    @Test
    void aRolesFilesOutsideItsStepsAreNamedUntilAllowed() {
        Objective o = after(
                made(), new ObjectiveCommand.AssignSteps("c", List.of(give("s2", "t", List.of("src/test/")))), 200);
        o = after(
                o,
                new ObjectiveCommand.RecordTurn(
                        turn("t", 1, 210, 220, "src/test/ATest.java", "src/main/A.java", "pom.xml")),
                220);
        o = after(o, new ObjectiveCommand.RecordTurn(turn("lead", 1, 210, 221, "docs/a.md", "pom.xml")), 221);
        assertEquals(
                List.of(new Ownership.Outside("t", "pom.xml", null), new Ownership.Outside("t", "src/main/A.java", "")),
                Ownership.of(o),
                "another worktree: the lead's turn at the same time explains nothing; the lead itself is never named");
        Objective allowed = after(o, new ObjectiveCommand.AllowFiles("t", List.of("pom.xml")), 230);
        assertEquals(List.of(new Ownership.Outside("t", "src/main/A.java", "")), Ownership.of(allowed));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(allowed, new ObjectiveCommand.AllowFiles("t", List.of("pom.xml")), 240));
    }

    @Test
    void aRoleWhoseStepsNameNoFilesIsHeldOffTheOthersAlone() {
        Objective o = made(); // s2 is the lead's still: the tester has no step
        o = after(
                o,
                new ObjectiveCommand.RecordTurn(turn("t", 1, 210, 220, "src/test/ATest.java", "src/main/A.java")),
                220);
        assertEquals(List.of(new Ownership.Outside("t", "src/main/A.java", "")), Ownership.of(o));
    }

    @Test
    void inASharedFolderAFileAnotherRunChangedMeanwhileIsNotNamed() {
        Objective o = ObjectiveTransitions.create("o-1", "/p", ObjectiveSpec.of("Fix", List.of()), "lead", 100)
                .objective();
        o = after(o, new ObjectiveCommand.AddRole(new Role("t", Role.Kind.TESTER, "", 110)), 110);
        o = after(o, new ObjectiveCommand.AddRole(new Role("r", Role.Kind.REVIEWER, "", 110)), 111);
        o = after(o, new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, List.of(step("Fix it", List.of("src/")))), 130);
        o = after(o, new ObjectiveCommand.RecordTurn(turn("lead", 1, 200, 300, "src/A.java")), 300);
        o = after(o, new ObjectiveCommand.RecordTurn(turn("t", 1, 250, 260, "src/A.java", "src/B.java")), 301);
        o = after(o, new ObjectiveCommand.RecordTurn(turn("r", 1, 250, 260, "src/B.java")), 302);
        assertEquals(
                List.of(),
                Ownership.of(o).stream().filter(x -> x.runId().equals("r")).toList(),
                "it only reads");
        assertEquals(
                List.of(),
                Ownership.of(o).stream()
                        .filter(x -> x.file().equals("src/A.java"))
                        .toList(),
                "the lead changed it meanwhile: whose edit it was is not known");
    }

    @Test
    void whatARoleDidInItsWorktreeIsReviewedOnceMerged() {
        Objective o = after(made(), new ObjectiveCommand.RecordTurn(turn("lead", 1, 200, 210, "src/main/A.java")), 210);
        o = after(o, new ObjectiveCommand.RecordTurn(turn("t", 1, 210, 220, "src/test/ATest.java")), 220);
        assertEquals(List.of("src/main/A.java"), o.landed().files());
        assertEquals(List.of("src/test/ATest.java"), o.unmerged("t"));
        assertEquals(List.of(), o.unmerged("lead"));
        Objective only = o;
        assertTrue(ReviewGroup.of(only, ReviewGroup.By.AGENT).stream()
                .noneMatch(g -> g.files().contains("src/test/ATest.java")));

        Objective updated = after(o, new ObjectiveCommand.RoleBrought("t", "base1", false), 230);
        assertEquals("base1", updated.role("t").orElseThrow().base());
        assertEquals(
                List.of("src/test/ATest.java"), updated.unmerged("t"), "the lead's files came in, nothing went out");

        Objective merged = after(updated, new ObjectiveCommand.RoleBrought("t", "base2", true), 240);
        assertEquals(List.of(), merged.unmerged("t"));
        assertEquals(
                List.of("src/main/A.java", "src/test/ATest.java"),
                merged.landed().files());
        Objective again =
                after(merged, new ObjectiveCommand.RecordTurn(turn("t", 2, 250, 260, "src/test/B.java")), 260);
        assertEquals(List.of("src/test/B.java"), again.unmerged("t"), "what came after waits for the next merge");
        assertEquals("unknownRole", refused(merged, new ObjectiveCommand.RoleBrought("c", "x", true)), "no worktree");
    }

    @Test
    void aTestRunInARolesWorktreeCountsOnceTheLeadHasItsFiles() {
        Objective o = after(made(), new ObjectiveCommand.SetCheck("c1", Criterion.Kind.TEST, "ParserTest"), 200);
        Evidence run = ObjectiveEvidenceTest.observed(
                "/t", "tree-t", 0, true, List.of(new Evidence.ClassResult("com.example.ParserTest", 4, 0)));
        o = after(o, new ObjectiveCommand.RecordEvidence(run), 300);
        assertTrue(o.evidence().getFirst().apart());
        assertFalse(o.allMet(), "it ran files the objective does not have");

        ObjectiveCommand other = new ObjectiveCommand.FilesRead("/p", new WorkspaceRevision("head", "tree-x"));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(o, other, 310),
                "the lead's are others");

        Objective landed = after(o, new ObjectiveCommand.FilesRead("/p", new WorkspaceRevision("head", "tree-t")), 320);
        assertFalse(landed.evidence().getFirst().apart());
        assertEquals("/p", landed.evidence().getFirst().folder());
        assertTrue(landed.allMet(), "the very files it ran at are the lead's now");

        Objective moved = after(o, new ObjectiveCommand.FilesRead("/t", new WorkspaceRevision("head", "tree-u")), 330);
        assertTrue(moved.evidence().getFirst().stale(), "the role changed its files: it counts for nothing");
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(
                        moved, new ObjectiveCommand.FilesRead("/p", new WorkspaceRevision("head", "tree-t")), 340),
                "a stale one never lands");
    }

    @Test
    void reportsAreKeptOncePerTurnTheOldestGoingFirst() {
        Objective o =
                after(made(), new ObjectiveCommand.KeepReport("t", 1, "\n## **Two** tests fail\n\nBoth on `-1`."), 200);
        Artifact first = o.artifacts().getFirst();
        assertEquals(new Artifact("a1", Artifact.Kind.REPORT, "t", 1, "Two tests fail", 200), first);
        Objective kept = o;
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(kept, new ObjectiveCommand.KeepReport("t", 1, "again"), 210));
        assertInstanceOf(
                ObjectiveTransitions.Unchanged.class,
                ObjectiveTransitions.apply(kept, new ObjectiveCommand.KeepReport("t", 2, "  "), 210));
        assertEquals("unknownRole", refused(o, new ObjectiveCommand.KeepReport("lead", 1, "x")), "the lead has none");
        for (int i = 2; i <= Artifact.MAX + 1; i++) {
            o = after(o, new ObjectiveCommand.KeepReport("t", i, "r" + i), 200 + i);
        }
        assertEquals(Artifact.MAX, o.artifacts().size());
        assertEquals("a2", o.artifacts().getFirst().id());
        assertEquals("a" + (Artifact.MAX + 1), o.artifacts().getLast().id(), "an id is never given again");
    }

    @Test
    void eachRoleIsToldWhereItWorksAndTheLeadThatItsWorkIsMergedByTheDeveloper() {
        Objective o = after(
                made(), new ObjectiveCommand.AssignSteps("c", List.of(give("s2", "t", List.of("src/test/")))), 200);
        String tester = ObjectiveBrief.of(o, "t", SAME);
        assertTrue(tester.contains("in a worktree of your own"), tester);
        assertTrue(tester.contains("files: src/test/"), tester);
        String coordinator = ObjectiveBrief.of(o, "c", SAME);
        assertTrue(coordinator.contains("## Your role: coordinator"), coordinator);
        assertTrue(coordinator.contains("objective_assign"), coordinator);
        assertTrue(coordinator.contains("you read, you do not edit"), coordinator);
        String lead = ObjectiveBrief.of(o, "lead", SAME);
        assertTrue(lead.contains("a tester (in a worktree of its own), a coordinator"), lead);
        assertTrue(lead.contains("when the developer merges it"), lead);
        assertFalse(lead.contains("## Your role"), lead);
        String begin = ObjectiveBrief.assigned(List.of(o.plan().step("s2").orElseThrow()), SAME);
        assertTrue(begin.contains("- s2: Write the tests (files: src/test/)"), begin);
        assertTrue(begin.endsWith("Do it now, as your role says, then end your turn."), begin);
    }
}
