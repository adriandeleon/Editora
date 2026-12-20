package com.editora.objective;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Workflow recipes (O9, docs/design/ade/objectives.md): what a file may say, that it can only narrow what an
 * objective may do, and what an objective started with one gets.
 */
class RecipeTest {

    /** A recipe with every field: three stages, a test check, a free stage, a check by hand with a sign-off. */
    static final String BUG_FIX = """
            {
              "version": 1,
              "name": "Bug fix",
              "description": "Reproduce, fix, verify",
              "autonomy": "collaborative",
              "constraints": "Keep the public API",
              "stages": [
                {"title": "Reproduce the bug in a test", "check": "A test fails on the bug", "evidence": "test",
                 "tests": "ParserTest"},
                {"title": "Fix the bug"},
                {"title": "Verify", "check": "The fix is reviewed", "signOff": "The developer approved the fix"}
              ]
            }
            """;

    private static Recipe.Problem problem(String text) {
        Recipe.Parsed parsed = Recipe.parse(text);
        assertNull(parsed.recipe(), "refused: " + text);
        return parsed.problem();
    }

    private static String recipe(String extra, String stages) {
        return "{\"version\": 1, \"name\": \"R\"" + extra + ", \"stages\": " + stages + "}";
    }

    @Test
    void aRecipeIsReadWithItsStagesTheirChecksAndCaps() {
        Recipe r = Recipe.parse(BUG_FIX).recipe();
        assertNotNull(r);
        assertEquals("Bug fix", r.name());
        assertEquals("Reproduce, fix, verify", r.description());
        assertEquals(ObjectivePolicy.Autonomy.COLLABORATIVE, r.autonomy());
        assertEquals("Keep the public API", r.constraints());
        assertEquals(3, r.stages().size());
        Recipe.Stage first = r.stages().getFirst();
        assertEquals(Criterion.Kind.TEST, first.evidence());
        assertEquals("ParserTest", first.target());
        assertEquals(
                new Recipe.Stage("Fix the bug", "", Criterion.Kind.MANUAL, "", ""),
                r.stages().get(1));
        assertEquals("The developer approved the fix", r.stages().get(2).signOff());
        assertEquals(Criterion.Kind.MANUAL, r.stages().get(2).evidence(), "a check with no evidence is by hand");
        assertNull(Recipe.parse(recipe("", "[{\"title\": \"One\"}]")).recipe().autonomy(), "no autonomy: no cap");
    }

    /**
     * Nothing a recipe does not know is taken: a field for permissions, a mode, tools or commands refuses the whole
     * file, at the top or in a stage, so no recipe can widen what the agent may do.
     */
    @Test
    void aFieldItDoesNotKnowRefusesTheWholeFileSoNoPermissionCanBeGiven() {
        for (String field : List.of("permissions", "mode", "tools", "allowedTools", "commands", "env", "mcpServers")) {
            Recipe.Problem p = problem(recipe(", \"" + field + "\": \"bypassPermissions\"", "[{\"title\": \"One\"}]"));
            assertEquals("field", p.key());
            assertEquals(field, p.args().getFirst(), "named, then the fields there are");
        }
        assertEquals(
                new Recipe.Problem("needsVersion", List.of("stages[2].tools", "2")),
                problem(recipe("", "[{\"title\": \"One\"}, {\"title\": \"Two\", \"tools\": [\"edit\"]}]")),
                "a stage's tools only narrow, and only in a recipe worked in order (C9)");
        assertEquals(
                new Recipe.Problem("tools", List.of("stages[1].tools", "Bash")),
                problem("{\"version\": 2, \"name\": \"R\", \"stages\": [{\"title\": \"One\", \"tools\": [\"Bash\"]}]}"),
                "a class of tools, never one tool by name");
    }

    @Test
    void aWrongFileSaysWhatIsWrong() {
        assertEquals("json", problem("not json").key());
        assertEquals("json", problem("[1, 2]").key());
        assertEquals(new Recipe.Problem("missing", List.of("version")), problem("{\"name\": \"R\", \"stages\": []}"));
        assertEquals(
                new Recipe.Problem("version", List.of("3", "2")),
                problem("{\"version\": 3, \"name\": \"R\", \"stages\": [{\"title\": \"One\"}]}"));
        assertEquals(
                new Recipe.Problem("missing", List.of("name")),
                problem("{\"version\": 1, \"name\": \" \", \"stages\": [{\"title\": \"One\"}]}"));
        assertEquals(new Recipe.Problem("stages", List.of("12")), problem(recipe("", "[]")));
        String thirteen = "[" + String.join(", ", java.util.Collections.nCopies(13, "{\"title\": \"S\"}")) + "]";
        assertEquals(new Recipe.Problem("stages", List.of("12")), problem(recipe("", thirteen)));
        assertEquals(new Recipe.Problem("missing", List.of("stages[1].title")), problem(recipe("", "[{}]")));
        assertEquals(
                new Recipe.Problem("evidence", List.of("stages[1].evidence", "coverage")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"evidence\": \"coverage\"}]")));
        assertEquals(
                new Recipe.Problem("testsWithoutTest", List.of("stages[1].tests")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"tests\": \"ATest\"}]")));
        assertEquals(
                new Recipe.Problem("missing", List.of("stages[1].check")),
                problem(recipe("", "[{\"title\": \"T\", \"evidence\": \"test\"}]")));
        assertEquals(
                new Recipe.Problem("autonomy", List.of("yolo")),
                problem(recipe(", \"autonomy\": \"yolo\"", "[{\"title\": \"T\"}]")));
        assertEquals(new Recipe.Problem("value", List.of("stages[1].title")), problem(recipe("", "[{\"title\": 5}]")));
        assertEquals(
                new Recipe.Problem("tooLong", List.of("name", "80")),
                problem("{\"version\": 1, \"name\": \"" + "n".repeat(81) + "\", \"stages\": [{\"title\": \"T\"}]}"));
        assertEquals("size", problem(" ".repeat(Recipe.MAX_BYTES + 1)).key());
    }

    /** Version 2 (C9): stages held to their order, each with its tools, the files it leaves, a test seen failing. */
    @Test
    void aRecipeWorkedInOrderSaysWhatEachStagePermitsAndLeaves() {
        Recipe r = Recipe.parse(RecipeOrderTest.FEATURE).recipe();
        assertNotNull(r);
        assertTrue(r.ordered());
        assertEquals(List.of("web"), r.stages().get(0).tools().keys());
        assertTrue(r.stages().get(1).failsFirst());
        assertFalse(r.stages().get(2).tools().set(), "no tools named: no limit");
        assertTrue(r.stages().get(3).tools().set(), "an empty list: reading only");
        assertEquals(List.of("docs/report.md"), r.stages().get(3).artifacts());
        assertFalse(Recipe.parse(BUG_FIX).recipe().ordered());
        String out = "{\"version\": 2, \"name\": \"R\", \"stages\": [{\"title\": \"T\", \"artifacts\": [\"../x\"]}]}";
        assertEquals("path", problem(out).key(), "a file outside the project is none of its");
        assertEquals(
                new Recipe.Problem("testsWithoutTest", List.of("stages[1].failsFirst")),
                problem("{\"version\": 2, \"name\": \"R\", \"stages\": [{\"title\": \"T\", \"check\": \"c\","
                        + " \"failsFirst\": true}]}"));
    }

    /** A recipe's autonomy caps the developer's: it may lower it, never raise it. */
    @Test
    void theAutonomyIsCappedNeverRaised() {
        for (ObjectivePolicy.Autonomy chosen : ObjectivePolicy.Autonomy.values()) {
            assertEquals(chosen, Recipe.cap(chosen, null), "no cap");
            for (ObjectivePolicy.Autonomy most : ObjectivePolicy.Autonomy.values()) {
                ObjectivePolicy.Autonomy got = Recipe.cap(chosen, most);
                assertTrue(got.ordinal() <= chosen.ordinal(), "never above the developer's: " + chosen + " " + most);
                assertEquals(Math.min(chosen.ordinal(), most.ordinal()), got.ordinal());
            }
        }
    }

    @Test
    void theFingerprintIsOfTheTextLineEndsAside() {
        assertEquals(Recipe.fingerprint("a\nb\n"), Recipe.fingerprint("a\r\nb\r\n"));
        assertNotEquals(Recipe.fingerprint("a\nb\n"), Recipe.fingerprint("a\nc\n"));
        assertEquals(64, Recipe.fingerprint("").length());
    }

    /**
     * An objective made with a recipe: its criteria after the developer's, numbered on, a test check with its class, a
     * sign-off by hand; its constraints after theirs; the autonomy capped; the stages kept with their criteria; the
     * brief lists them and says the recipe changes no permission. Marking a stage's criteria meets it.
     */
    @Test
    void anObjectiveMadeWithARecipeGetsItsCriteriaConstraintsAndCappedAutonomy() {
        Recipe r = Recipe.parse(BUG_FIX).recipe();
        Recipe.Chosen chosen = new Recipe.Chosen("bugfix.json", Recipe.fingerprint(BUG_FIX), r);
        ObjectiveSpec spec = new ObjectiveSpec(
                        "Fix the parser",
                        "No new dependency",
                        List.of("the parser accepts signs"),
                        new ObjectivePolicy(ObjectivePolicy.Autonomy.AUTONOMOUS))
                .withRecipe(chosen);
        Objective o = ObjectiveTransitions.create("o-1", "/p", spec, "run-1", 1).objective();
        assertEquals(
                List.of("c1", "c2", "c3", "c4"),
                o.criteria().stream().map(Criterion::id).toList());
        assertEquals(
                new Criterion(
                        "c2",
                        "A test fails on the bug",
                        Criterion.Kind.TEST,
                        "ParserTest",
                        Criterion.Status.UNVERIFIED,
                        0),
                o.criteria().get(1));
        assertEquals(Criterion.Kind.MANUAL, o.criterion("c3").orElseThrow().kind());
        assertEquals(
                "The developer approved the fix",
                o.criterion("c4").orElseThrow().text());
        assertEquals("No new dependency; Keep the public API", o.constraints());
        assertEquals(ObjectivePolicy.Autonomy.COLLABORATIVE, o.policy().autonomy(), "capped by the recipe");
        assertEquals(
                new RecipeUse(
                        "bugfix.json",
                        Recipe.fingerprint(BUG_FIX),
                        "Bug fix",
                        List.of(
                                new RecipeUse.Stage("Reproduce the bug in a test", "c2", ""),
                                new RecipeUse.Stage("Fix the bug", "", ""),
                                new RecipeUse.Stage("Verify", "c3", "c4"))),
                o.recipe());

        String brief = ObjectiveBrief.of(o, s -> s);
        assertTrue(brief.contains("Recipe \"Bug fix\" (.editora/workflows/bugfix.json)"), brief);
        assertTrue(brief.contains("1. [ ] Reproduce the bug in a test (checked by c2)"), brief);
        assertTrue(brief.contains("2. [ ] Fix the bug\n"), brief);
        assertTrue(brief.contains("3. [ ] Verify (checked by c3; signed off by the developer: c4)"), brief);
        assertTrue(brief.contains("The recipe changes nothing of your permissions."), brief);

        RecipeUse.Stage verify = o.recipe().stages().get(2);
        assertFalse(verify.met(o));
        Objective one = ((ObjectiveTransitions.Changed)
                        ObjectiveTransitions.apply(o, new ObjectiveCommand.SetCriterion("c3", Criterion.Status.MET), 2))
                .objective();
        assertFalse(verify.met(one), "its sign-off still waits");
        Objective both = ((ObjectiveTransitions.Changed) ObjectiveTransitions.apply(
                        one, new ObjectiveCommand.SetCriterion("c4", Criterion.Status.MET), 3))
                .objective();
        assertTrue(verify.met(both));
        assertTrue(ObjectiveBrief.of(both, s -> s).contains("3. [x] Verify"));
        assertFalse(o.recipe().stages().get(1).met(both), "a stage nothing checks is never met");
    }

    /** A recipe that allows more than the developer chose changes nothing: plan only stays plan only. */
    @Test
    void aRecipeNeverRaisesTheDevelopersAutonomy() {
        Recipe r = Recipe.parse(recipe(", \"autonomy\": \"autonomous\"", "[{\"title\": \"T\"}]"))
                .recipe();
        ObjectiveSpec spec = new ObjectiveSpec(
                        "Look", "", List.of(), new ObjectivePolicy(ObjectivePolicy.Autonomy.PLAN_ONLY))
                .withRecipe(new Recipe.Chosen("r.json", "f", r));
        Objective o = ObjectiveTransitions.create("o-1", "/p", spec, "run-1", 1).objective();
        assertEquals(ObjectivePolicy.Autonomy.PLAN_ONLY, o.policy().autonomy());
        assertEquals(List.of(), o.criteria(), "a stage with no check makes no criterion");
        assertEquals(1, o.recipe().stages().size());
    }

    /** Editing the objective keeps its recipe; a criterion edited away leaves its stage not met. */
    @Test
    void anEditKeepsTheRecipe() {
        Recipe r = Recipe.parse(BUG_FIX).recipe();
        Objective o = ObjectiveTransitions.create(
                        "o-1",
                        "/p",
                        new ObjectiveSpec("Fix it", "", List.of(), ObjectivePolicy.DEFAULT)
                                .withRecipe(new Recipe.Chosen("bugfix.json", "f", r)),
                        "run-1",
                        1)
                .objective();
        Objective edited = ((ObjectiveTransitions.Changed) ObjectiveTransitions.apply(
                        o,
                        new ObjectiveCommand.Revise(new ObjectiveSpec(
                                "Fix it well", o.constraints(), List.of("A test fails on the bug"), o.policy())),
                        2))
                .objective();
        assertEquals(o.recipe(), edited.recipe());
        assertFalse(edited.recipe().stages().get(2).met(edited));
    }

    /** C4: a stage's check may be a build, an analysis, diagnostics or a file; each names only its own target. */
    @Test
    void aStageMayBeCheckedByABuildAnAnalysisDiagnosticsOrAFile() {
        Recipe r = Recipe.parse(
                        recipe(
                                "",
                                "[{\"title\": \"A\", \"check\": \"builds\", \"evidence\": \"build\", \"tasks\": \"package  -q\"},"
                                        + " {\"title\": \"B\", \"check\": \"clean\", \"evidence\": \"analysis\", \"tasks\": \"lint\"},"
                                        + " {\"title\": \"C\", \"check\": \"quiet\", \"evidence\": \"diagnostics\"},"
                                        + " {\"title\": \"D\", \"check\": \"jar\", \"evidence\": \"artifact\", \"file\": \"target/a.jar\"}]"))
                .recipe();
        assertNotNull(r);
        assertEquals(
                List.of(
                        new Recipe.Stage("A", "builds", Criterion.Kind.BUILD, "package -q", ""),
                        new Recipe.Stage("B", "clean", Criterion.Kind.ANALYSIS, "lint", ""),
                        new Recipe.Stage("C", "quiet", Criterion.Kind.DIAGNOSTICS, Criterion.NEW_ISSUES, ""),
                        new Recipe.Stage("D", "jar", Criterion.Kind.ARTIFACT, "target/a.jar", "")),
                r.stages());
        assertEquals(
                new Recipe.Problem("tasksWithoutBuild", List.of("stages[1].tasks")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"tasks\": \"package\"}]")));
        assertEquals(
                new Recipe.Problem("fileWithoutArtifact", List.of("stages[1].file")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"file\": \"a.jar\"}]")));
        assertEquals(
                new Recipe.Problem("missing", List.of("stages[1].tasks")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"evidence\": \"analysis\"}]")));
        assertEquals(
                new Recipe.Problem("missing", List.of("stages[1].file")),
                problem(recipe("", "[{\"title\": \"T\", \"check\": \"c\", \"evidence\": \"artifact\"}]")));
    }
}
