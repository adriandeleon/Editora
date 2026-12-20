package com.editora.objective;

import java.nio.file.Path;
import java.util.List;

import com.editora.agent.AgentLimits.Tool;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Recipes worked in order, policies and agent files (C9, docs/design/ade/objectives.md): when a stage's gate opens, what
 * its agents may use meanwhile, and that each only narrows.
 */
class RecipeOrderTest {

    private static final long T0 = 1_000;

    /** Plan and sign off; a test seen failing; a free build; a file and a review. */
    static final String FEATURE = """
            {
              "version": 2,
              "name": "Feature",
              "stages": [
                {"title": "Plan", "tools": ["web"], "signOff": "The plan is approved"},
                {"title": "Test first", "check": "A test checks it", "evidence": "test", "tests": "RetryTest",
                 "failsFirst": true, "tools": ["edit", "run"]},
                {"title": "Build"},
                {"title": "Review", "artifacts": ["docs/report.md"], "tools": []}
              ]
            }
            """;

    static final String POLICY = """
            {"version": 1, "name": "Engineering", "autonomy": "collaborative", "constraints": "No new dependency",
             "tools": ["edit", "run"], "protect": ["pom.xml", "src/legal/"]}
            """;

    static final String TESTER = """
            {"version": 1, "name": "Careful tester", "role": "tester", "instructions": "Write the failing case first.",
             "tools": ["run"]}
            """;

    private static Objective made(ProjectRules rules) {
        Recipe r = Recipe.parse(FEATURE).recipe();
        assertNotNull(r, "the recipe reads: " + Recipe.parse(FEATURE).problem());
        return ObjectiveTransitions.create(
                        "o-1",
                        "/p",
                        new ObjectiveSpec("Retry payments", "", List.of("It retries"), ObjectivePolicy.DEFAULT)
                                .withRecipe(new Recipe.Chosen("feature.json", "f", r))
                                .withRules(rules),
                        "lead",
                        T0)
                .objective();
    }

    private static Policy.Chosen policy(String text) throws ProjectJson.Wrong {
        return new Policy.Chosen("engineering.json", "f", Policy.parse(text));
    }

    private static ObjectiveTransitions.Changed changed(Objective o, ObjectiveCommand c, long at) {
        ObjectiveTransitions.Result r = ObjectiveTransitions.apply(o, c, at);
        return (ObjectiveTransitions.Changed) r;
    }

    private static PlanMatcher.Input step(String text, String status, Integer stage) {
        return new PlanMatcher.Input(
                "", text, PlanStep.Status.parse(status), "", List.of(), "", "", "", "", List.of(), stage);
    }

    private static ObjectiveCommand plan(PlanMatcher.Input... steps) {
        return new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, List.of(steps));
    }

    private static Evidence tests(int passed, int failed, long at) {
        return new Evidence(
                "",
                Evidence.Source.OBSERVED,
                "",
                "Maven test",
                "/w",
                false,
                failed == 0 ? 0 : 1,
                passed,
                failed,
                0,
                List.of(new Evidence.ClassResult("com.example.RetryTest", passed, failed)),
                new WorkspaceRevision("head", "t1"),
                false,
                at,
                at + 1,
                false,
                0);
    }

    private static Objective signedOff() {
        Objective o = made(ProjectRules.NONE);
        return changed(o, new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET), T0 + 10)
                .objective();
    }

    @Test
    void aStageOpensTheNextOnceItsGateDoesAndStaysPassed() {
        Objective o = made(ProjectRules.NONE);
        assertEquals(0, o.recipe().at());
        ObjectiveTransitions.Changed signed =
                changed(o, new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET), T0 + 10);
        assertEquals(1, signed.objective().recipe().at(), "the sign-off opens the gate");
        assertEquals(ObjectiveEvent.Kind.STAGE, signed.events().getLast().kind());
        assertEquals("2", signed.events().getLast().detail());
        Objective back = changed(
                        signed.objective(),
                        new ObjectiveCommand.SetCriterion("c2", Criterion.Status.UNVERIFIED),
                        T0 + 20)
                .objective();
        assertEquals(1, back.recipe().at(), "a check that no longer holds does not send the work back");
    }

    /** A test-first stage is passed by the test failing: were it to wait for it to pass, the build could never begin. */
    @Test
    void aTestFirstStageOpensOnceItsTestIsSeenToFail() {
        Objective o = signedOff();
        Objective passed = changed(o, new ObjectiveCommand.RecordEvidence(tests(1, 0, T0 + 20), ""), T0 + 21)
                .objective();
        assertEquals(1, passed.recipe().at(), "a test that passes before the change shows nothing");
        Objective failed = changed(o, new ObjectiveCommand.RecordEvidence(tests(0, 1, T0 + 20), ""), T0 + 21)
                .objective();
        assertEquals(2, failed.recipe().at());
    }

    @Test
    void aFreeStageIsPassedByItsStepsOrByALaterStagesStepBegun() {
        Objective building = changed(
                        signedOff(), new ObjectiveCommand.RecordEvidence(tests(0, 1, T0 + 20), ""), T0 + 21)
                .objective();
        Objective going = changed(
                        building, plan(step("Write it", "in_progress", 3), step("Report", "pending", 4)), T0 + 30)
                .objective();
        assertEquals(2, going.recipe().at());
        assertEquals(
                3,
                changed(going, plan(step("Write it", "completed", 3), step("Report", "pending", 4)), T0 + 40)
                        .objective()
                        .recipe()
                        .at(),
                "its steps done");
        assertEquals(
                3,
                changed(going, plan(step("Write it", "in_progress", 3), step("Report", "in_progress", 4)), T0 + 40)
                        .objective()
                        .recipe()
                        .at(),
                "the next stage's begun");
    }

    @Test
    void aPlanNamesItsStagesAndCannotBeginALaterOne() {
        Objective o = made(ProjectRules.NONE);
        assertEquals(
                new ObjectiveTransitions.Refused("laterStage"),
                ObjectiveTransitions.apply(o, plan(step("Write it", "in_progress", 3)), T0 + 10));
        assertEquals(
                new ObjectiveTransitions.Refused("noStage"),
                ObjectiveTransitions.apply(o, plan(step("Write it", "pending", null)), T0 + 10));
        assertEquals(
                new ObjectiveTransitions.Refused("unknownStage"),
                ObjectiveTransitions.apply(o, plan(step("Write it", "pending", 5)), T0 + 10));
        Objective planned = changed(o, plan(step("Agree", "in_progress", 1), step("Write it", "pending", 3)), T0 + 10)
                .objective();
        assertEquals(
                List.of(1, 3),
                planned.plan().live().stream().map(PlanStep::stage).toList());
        Objective again = changed(
                        planned, plan(step("Agree", "completed", null), step("Write it", "pending", null)), T0 + 20)
                .objective();
        assertEquals(
                List.of(1, 3),
                again.plan().live().stream().map(PlanStep::stage).toList(),
                "a step sent again without its stage keeps it");
        Objective free = ObjectiveTransitions.create("o-2", "/p", "X", List.of("y"), "lead", T0)
                .objective();
        assertEquals(
                new ObjectiveTransitions.Refused("unknownStage"),
                ObjectiveTransitions.apply(free, plan(step("Write it", "pending", 1)), T0 + 10),
                "no recipe has no stage");
    }

    /** Sent back by the developer, the gate that was open opens again only by what comes after. */
    @Test
    void theDeveloperPutsTheWorkInAnyStage() {
        Objective o = changed(made(ProjectRules.NONE), new ObjectiveCommand.SetStage(4), T0 + 5)
                .objective();
        assertTrue(o.recipe().current().isEmpty(), "past them all: none holds it");
        assertTrue(o.recipe().tools().permits(Tool.EDIT));
        ObjectiveTransitions.Changed back = changed(signedOff(), new ObjectiveCommand.SetStage(0), T0 + 50);
        assertEquals("1 you", back.events().getLast().detail());
        Objective after = changed(
                        back.objective(), new ObjectiveCommand.SetCriterion("c1", Criterion.Status.MET), T0 + 60)
                .objective();
        assertEquals(0, after.recipe().at(), "the old sign-off opens nothing");
        assertFalse(
                ObjectiveTransitions.apply(after, new ObjectiveCommand.SetStage(0), T0 + 70)
                        instanceof ObjectiveTransitions.Changed,
                "there already");
        assertEquals(
                new ObjectiveTransitions.Refused("unknownStage"),
                ObjectiveTransitions.apply(after, new ObjectiveCommand.SetStage(5), T0 + 70));
    }

    /** A version 1 recipe is told in order, as before, and holds nothing. */
    @Test
    void aRecipeOfVersionOneHoldsNothing() {
        Recipe r = Recipe.parse(RecipeTest.BUG_FIX).recipe();
        Objective o = ObjectiveTransitions.create(
                        "o-1",
                        "/p",
                        new ObjectiveSpec("Fix", "", List.of(), ObjectivePolicy.DEFAULT)
                                .withRecipe(new Recipe.Chosen("bugfix.json", "f", r)),
                        "lead",
                        T0)
                .objective();
        assertTrue(o.recipe().current().isEmpty());
        assertTrue(!o.recipe().holds());
        assertEquals("", ObjectiveBrief.stage(o));
        assertNotNull(changed(o, plan(step("Fix it", "in_progress", null)), T0 + 10));
    }

    @Test
    void aStagesToolsArePermittedAndTheOthersRefusedWithWhatOpensTheNext() {
        Objective o = made(ProjectRules.NONE);
        assertNull(ObjectiveLimits.refusal(o, AgentProfile.Use.NONE, Tool.WEB, null, null));
        String no = ObjectiveLimits.refusal(o, AgentProfile.Use.NONE, Tool.EDIT, Path.of("/p"), Path.of("/p/A.java"));
        assertNotNull(no);
        assertTrue(no.contains("stage 1 of 4, \"Plan\""), no);
        assertTrue(no.contains("reading, web"), no);
        assertTrue(no.contains("c2 (the developer marks it)"), no);
        Objective next = signedOff();
        assertNull(ObjectiveLimits.refusal(next, AgentProfile.Use.NONE, Tool.EDIT, null, null));
        assertNotNull(ObjectiveLimits.refusal(next, AgentProfile.Use.NONE, Tool.WEB, null, null));
    }

    /** Stage, policy and agent file together permit only what all do. */
    @Test
    void aPolicyAndAnAgentFileOnlyNarrow() throws Exception {
        AgentProfile tester = AgentProfile.parse(TESTER);
        assertEquals(Role.Kind.TESTER, tester.role());
        AgentProfile.Use use = AgentProfile.Use.of(new AgentProfile.Chosen("tester.json", "f", tester));
        Objective o = made(new ProjectRules(List.of(policy(POLICY)), null));
        assertTrue(o.recipe().tools().keys().isEmpty(), "the stage permits the web, the policy does not: reading only");
        assertEquals("No new dependency", o.constraints());
        Objective second = changed(o, new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET), T0 + 10)
                .objective();
        assertEquals(List.of("edit", "run"), second.recipe().tools().keys());
        assertNull(ObjectiveLimits.refusal(second, AgentProfile.Use.NONE, Tool.EDIT, null, null));
        String no = ObjectiveLimits.refusal(second, use, Tool.EDIT, null, null);
        assertNotNull(no);
        assertTrue(no.contains("Careful tester"), no);
        assertEquals(
                ObjectivePolicy.Autonomy.COLLABORATIVE, new ProjectRules(List.of(policy(POLICY)), null).most(null));
    }

    @Test
    void aFileAPolicyProtectsIsRefusedWhateverTheStagePermits() throws Exception {
        Objective o = changed(
                        made(new ProjectRules(List.of(policy(POLICY)), null)),
                        new ObjectiveCommand.SetCriterion("c2", Criterion.Status.MET),
                        T0 + 10)
                .objective();
        Path folder = Path.of("/w");
        assertNotNull(ObjectiveLimits.refusal(o, AgentProfile.Use.NONE, Tool.EDIT, folder, Path.of("/w/pom.xml")));
        assertNotNull(ObjectiveLimits.refusal(
                o, AgentProfile.Use.NONE, Tool.EDIT, folder, Path.of("/w/src/x/../legal/Terms.java")));
        assertNull(ObjectiveLimits.refusal(o, AgentProfile.Use.NONE, Tool.EDIT, folder, Path.of("/w/src/A.java")));
        assertEquals(
                List.of("pom.xml"),
                ObjectiveLimits.breached(o, AgentProfile.Use.NONE, List.of("src/A.java", "pom.xml")));
        Objective planning = made(ProjectRules.NONE);
        assertEquals(
                List.of("src/A.java"),
                ObjectiveLimits.breached(planning, AgentProfile.Use.NONE, List.of("src/A.java")),
                "no file at all while the stage does not permit it");
    }

    @Test
    void theBriefSaysTheStageTheToolsThePoliciesAndTheAgentFile() throws Exception {
        AgentProfile lead = AgentProfile.parse(TESTER.replace("tester\"", "implementer\""));
        assertNull(lead.role(), "implementer is the lead");
        Objective o =
                made(new ProjectRules(List.of(policy(POLICY)), new AgentProfile.Chosen("implementer.json", "f", lead)));
        String brief = ObjectiveBrief.of(o, "lead", s -> s);
        for (String said : List.of(
                ObjectiveBrief.ORDERED,
                "You are in stage 1 of 4, \"Plan\", now",
                "tools: reading, web",
                "Engineering: tools: reading, edit, run; no agent changes pom.xml, src/legal/",
                "Write the failing case first.")) {
            assertTrue(brief.contains(said), said + " in " + brief);
        }
    }
}
