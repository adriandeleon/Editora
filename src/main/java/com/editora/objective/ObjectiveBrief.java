package com.editora.objective;

import java.util.List;
import java.util.function.UnaryOperator;

import org.jspecify.annotations.Nullable;

/**
 * The objective as its agent is told it: the outcome, the constraints and the criteria, in a short Markdown block that
 * goes with the next prompt and again after a compaction. It says that the developer marks the criteria: the agent is
 * asked to say how it checked each, not to mark them; a criterion checked by tests is named so, with what Editora must
 * see run (O4). It says how much the agent may do alone ({@link
 * ObjectivePolicy.Autonomy}). A recipe's stages are listed, with what checks each (O9). A role's run is told its role,
 * and the lead the roles beside it and the budget (O10). Pure.
 */
public final class ObjectiveBrief {

    private ObjectiveBrief() {}

    /**
     * The brief run {@code runId} of {@code objective} is told: {@link #of(Objective, UnaryOperator)}, and for a role's
     * run its role last, over what the brief asks of the lead (O10).
     */
    public static String of(Objective objective, String runId, UnaryOperator<String> redact) {
        return of(objective, objective.role(runId).map(Role::kind).orElse(null), redact);
    }

    /** The brief a run of role {@code kind} is told; the lead's for null (O10). */
    public static String of(Objective objective, Role.@Nullable Kind kind, UnaryOperator<String> redact) {
        String brief = of(objective, redact);
        return kind == null ? brief : brief + "\n" + role(kind) + "\n";
    }

    /** What a role's run is asked, in place of the lead's work (O10). English, as the brief. */
    static String role(Role.Kind kind) {
        return switch (kind) {
            case TESTER ->
                "## Your role: tester\n\nYou are this objective's tester, a side session of the run that"
                        + " leads it, in the same folder. Write and run the tests that check its criteria, those checked by"
                        + " tests first; do not change the production code, which is the lead's. End each turn with what you"
                        + " ran and what it showed: it reaches the lead as a note.";
            case REVIEWER ->
                "## Your role: reviewer\n\nYou are this objective's reviewer, a side session of the run"
                        + " that leads it, in the same folder. Editora holds you in Plan mode: you read, you do not edit."
                        + " Review the lead's changes against the outcome, the constraints and the criteria. End each turn"
                        + " with your findings, each with its file and line, and which criteria you believe met and why: it"
                        + " reaches the lead as a note.";
        };
    }

    /** The brief for {@code objective}, its texts through {@code redact}. */
    public static String of(Objective objective, UnaryOperator<String> redact) {
        StringBuilder sb = new StringBuilder();
        sb.append("## Objective (revision ").append(objective.revision()).append(")\n\n");
        sb.append("Outcome: ").append(redact.apply(objective.outcome())).append('\n');
        if (!objective.constraints().isEmpty()) {
            sb.append("\nConstraints: ")
                    .append(redact.apply(objective.constraints()))
                    .append('\n');
        }
        if (!objective.criteria().isEmpty()) {
            sb.append("\nAcceptance criteria (the developer marks them; Editora marks those it checks):\n");
            for (Criterion c : objective.criteria()) {
                sb.append("- [")
                        .append(c.met() ? 'x' : ' ')
                        .append("] ")
                        .append(c.id())
                        .append(": ")
                        .append(redact.apply(c.text()));
                if (c.byEvidence()) {
                    sb.append(" (")
                            .append(how(c, redact))
                            .append(c.status() == Criterion.Status.STALE ? "; the last run is stale" : "")
                            .append(')');
                }
                sb.append('\n');
            }
            if (objective.criteria().stream().anyMatch(c -> c.kind() == Criterion.Kind.TEST)) {
                sb.append('\n').append(TESTS).append('\n');
            }
            if (objective.criteria().stream().anyMatch(Criterion::runnable)) {
                sb.append('\n').append(CHECKS).append('\n');
            }
        }
        if (!objective.suggested().isEmpty()) { // C3
            sb.append("\nCriteria you suggested, waiting for the developer to add or drop (not criteria yet):\n");
            for (String text : objective.suggested()) {
                sb.append("- ").append(redact.apply(text)).append('\n');
            }
        }
        RecipeUse recipe = objective.recipe();
        if (recipe.exists()) { // O9
            sb.append("\nRecipe \"")
                    .append(redact.apply(recipe.name()))
                    .append("\" (")
                    .append(RecipeLoader.FOLDER)
                    .append('/')
                    .append(recipe.file())
                    .append("), as the developer approved it. ")
                    .append(RECIPE)
                    .append('\n');
            int n = 0;
            for (RecipeUse.Stage stage : recipe.stages()) {
                sb.append(++n)
                        .append(". [")
                        .append(stage.met(objective) ? 'x' : ' ')
                        .append("] ")
                        .append(redact.apply(stage.title()));
                List<String> notes = new java.util.ArrayList<>();
                if (!stage.check().isEmpty()) {
                    notes.add("checked by " + stage.check());
                }
                if (!stage.signOff().isEmpty()) {
                    notes.add("signed off by the developer: " + stage.signOff());
                }
                if (!notes.isEmpty()) {
                    sb.append(" (").append(String.join("; ", notes)).append(')');
                }
                sb.append('\n');
            }
        }
        if (objective.plan().exists()) {
            sb.append("\nPlan (revision ").append(objective.plan().revision()).append("):\n");
            for (PlanStep step : objective.plan().live()) {
                sb.append("- [")
                        .append(Plan.verified(step, objective) ? 'x' : ' ')
                        .append("] ")
                        .append(step.id())
                        .append(": ")
                        .append(redact.apply(step.text()));
                List<String> notes = new java.util.ArrayList<>();
                if (step.status() == PlanStep.Status.IN_PROGRESS) {
                    notes.add("in progress");
                }
                if (!step.dependsOn().isEmpty()) {
                    notes.add("after " + String.join(", ", step.dependsOn()));
                }
                if (!step.criterion().isEmpty()) {
                    notes.add("done when " + step.criterion() + " is met"
                            + (Plan.claimed(step, objective) ? "; not yet" : ""));
                }
                if (!notes.isEmpty()) {
                    sb.append(" (").append(String.join("; ", notes)).append(')');
                }
                sb.append('\n');
            }
        }
        if (!objective.roles().isEmpty()) { // O10
            List<String> kinds = new java.util.ArrayList<>();
            objective.roles().forEach(r -> kinds.add("a " + r.kind().key()));
            sb.append("\nBeside the run that leads it, side sessions work on it: ")
                    .append(String.join(", ", kinds))
                    .append(". What each reports reaches the lead as a note before its next prompt.\n");
        }
        Budget budget = objective.budget();
        if (budget.limited()) { // O10
            List<String> limits = new java.util.ArrayList<>();
            if (budget.maxTurns() > 0) {
                limits.add(budget.maxTurns() + " turns");
            }
            if (budget.maxMinutes() > 0) {
                limits.add(budget.maxMinutes() + " minutes of run time");
            }
            if (budget.maxCost() > 0) {
                limits.add(String.format(java.util.Locale.ROOT, "$%.2f", budget.maxCost()));
            }
            sb.append("\nBudget, for all its runs together: ")
                    .append(String.join(", ", limits))
                    .append(String.format(
                            java.util.Locale.ROOT,
                            "; spent so far: %d turns, %d minutes, $%.2f.",
                            budget.turns(),
                            budget.workedMs() / 60_000,
                            budget.cost()))
                    .append(" Editora stops the runs when it is spent; leave the work where the developer can pick it")
                    .append(" up.\n");
        }
        sb.append('\n').append(autonomy(objective.policy().autonomy())).append('\n');
        if (objective.policy().autonomy() != ObjectivePolicy.Autonomy.AUTONOMOUS) {
            sb.append('\n').append(DECISIONS).append('\n');
        }
        sb.append('\n').append(PLAN).append('\n');
        sb.append('\n').append(SUGGEST).append('\n');
        sb.append("\nWork toward this outcome. When you finish, say for each criterion whether you believe it is met")
                .append(" and how you checked it (the command you ran and what it showed). Do not claim a check you")
                .append(" did not run.\n");
        return sb.toString();
    }

    /**
     * How the agent puts a major decision to the developer (O3), for an autonomy that gates decisions. Hedged: an agent
     * that reaches Editora by no MCP has no such tool.
     */
    static final String DECISIONS = "If you have Editora's request_decision tool, put a major decision to the"
            + " developer with it (the question, the options with their trade-offs, your recommendation), then end your"
            + " turn: the answer comes as your next prompt. Do not decide it yourself meanwhile. objective_get reads"
            + " this objective again.";

    /**
     * How the lead suggests criteria (C3). Hedged: an agent that reaches Editora by no MCP has no such tool, and only
     * the lead's is taken.
     */
    static final String SUGGEST = "If you lead this objective, have Editora's suggest_criteria tool, and the"
            + " criteria above do not say how to tell the outcome is reached, suggest some, best in your first turn:"
            + " each waits for the developer to add or drop it, and only an added one is a criterion.";

    /** How a recipe's stages are worked (O9): its words are the agent's to follow, not to widen. */
    static final String RECIPE =
            "Work in its stages, in order, and make them your plan's first steps, each step checked"
                    + " by its stage's criterion where it has one. A stage is done only when its criteria are met; do not start"
                    + " a stage before the ones before it are done. A stage the developer signs off waits for them: say it is"
                    + " ready and end your turn. The recipe changes nothing of your permissions.";

    /** How the agent's plan is kept (O6). Hedged: an agent that reaches Editora by no MCP has no such tool. */
    static final String PLAN = "Editora keeps your plan list as this objective's plan, a step's id kept when you reword"
            + " it. If you have Editora's objective_plan tool, you may keep it there instead, with the steps each waits"
            + " for and the criterion that checks each; a step that names a criterion is done only when it is met.";

    /**
     * How a criterion checked by tests is met (O4). Hedged: an agent may have no tool that runs tests through Editora.
     */
    static final String TESTS = "A criterion checked by tests is met only by a test run Editora observes at the"
            + " current files: run_tests where you have it, or the developer's Run Tests in the Run pane. Tests you run"
            + " in your own shell count as reported, not observed, and do not meet it. Any edit after a run makes it"
            + " stale.";

    /** How a criterion checked by a build, static analysis, diagnostics or a file is met (C4). */
    static final String CHECKS = "The other criteria Editora checks are met only by a check it runs or observes itself"
            + " at the current files: the developer starts it. The same command in your own shell counts as reported, so"
            + " run it to know where you stand, then say the criterion is ready to be checked. Any edit after a check"
            + " makes it stale.";

    /** How {@code c}, a criterion evidence decides, is checked: what must pass. */
    static String how(Criterion c, UnaryOperator<String> redact) {
        String check = redact.apply(c.check());
        return switch (c.kind()) {
            case TEST -> "checked by tests: " + (check.isEmpty() ? "every test of the folder" : check) + " must pass";
            case BUILD -> "checked by a build: " + (check.isEmpty() ? "the project's build" : check) + " must succeed";
            case ANALYSIS -> "checked by static analysis: " + check + " must pass";
            case DIAGNOSTICS ->
                c.check().isEmpty()
                        ? "checked by the language servers: no errors in the changed files"
                        : "checked by the language servers: no new problems in the changed files";
            case ARTIFACT -> "checked by a file: " + check + " must exist, written since the objective began";
            case MANUAL, COVERAGE, REVIEW -> "checked by the developer";
        };
    }

    /** What {@code autonomy} lets the agent do, as the brief says it. */
    static String autonomy(ObjectivePolicy.Autonomy autonomy) {
        return switch (autonomy) {
            case PLAN_ONLY ->
                "Autonomy: plan only. Investigate and write a plan; do not edit files or run anything that changes"
                        + " them. The session stays in Plan mode: asking to leave it is answered no.";
            case COLLABORATIVE ->
                "Autonomy: collaborative. Present your plan and wait for the developer's approval before you edit, and"
                        + " ask before any major decision.";
            case AUTONOMOUS ->
                "Autonomy: autonomous. Work within the permissions you have; ask only when a permission asks you to.";
        };
    }
}
