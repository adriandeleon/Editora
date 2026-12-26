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
        Role role = objective.role(runId).orElse(null);
        String brief = role == null ? of(objective, redact) : of(objective, role.kind(), role.apart(), redact);
        return brief + profile(role == null ? objective.recipe().lead() : role.profile(), redact);
    }

    /** What the project's agent file says a run works by (C9), after its brief; empty for none. */
    public static String profile(AgentProfile.Use profile, UnaryOperator<String> redact) {
        if (!profile.exists()) {
            return "";
        }
        return "\n## How this project wants you to work\n\nFrom " + RecipeLoader.AGENTS + "/" + profile.file()
                + " (\"" + redact.apply(profile.name()) + "\"), as the developer approved it. It adds to the above and"
                + " lifts none of it.\n\n" + redact.apply(profile.instructions()) + "\n"
                + (profile.tools().set()
                        ? "\nTools you may use: " + profile.tools().words() + ". " + HELD + "\n"
                        : "");
    }

    /**
     * The brief a run of role {@code kind} is told; the lead's for null (O10). {@code apart}: it works in a worktree of
     * its own (C8).
     */
    public static String of(
            Objective objective, Role.@Nullable Kind kind, boolean apart, UnaryOperator<String> redact) {
        String brief = of(objective, redact);
        return kind == null ? brief : brief + "\n" + role(kind, apart) + "\n";
    }

    /** Where a role's run works, as it and the lead are told (C8). */
    private static String place(boolean apart) {
        return apart
                ? "in a worktree of your own, started from the lead's files as they were. What you change reaches the"
                        + " lead's folder when the developer merges it, and a test run counts for a criterion once it"
                        + " is merged"
                : "in the same folder";
    }

    /** What a role's run is asked, in place of the lead's work (O10). English, as the brief. */
    static String role(Role.Kind kind, boolean apart) {
        return switch (kind) {
            case COORDINATOR ->
                "## Your role: coordinator\n\nYou are this objective's coordinator, a side session of the run"
                        + " that leads it, in the same folder. Editora holds you in Plan mode: you read, you do not edit."
                        + " Decide who does each step of the plan that is not done: the lead, who writes the production"
                        + " code, or one of the roles beside it. If you have Editora's objective_assign tool, give the"
                        + " steps with it, each with the files it is to change, so that no two runs change the same"
                        + " files; objective_get lists the runs, the steps and the roles' reports. Editora has a role"
                        + " begin the steps you give it. Give a step to a role only when it fits that role. With no such"
                        + " tool, or no plan yet, say in your last message who should do what: it reaches the lead as a"
                        + " note. End your turn once the steps are given.";
            case TESTER ->
                "## Your role: tester\n\nYou are this objective's tester, a side session of the run that"
                        + " leads it, " + place(apart)
                        + ". Write and run the tests that check its criteria, those checked by"
                        + " tests first, and the plan's steps marked for you; keep to the files those steps name, and do not change the"
                        + " production code, which is the lead's. End each turn with what you"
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
                    .append(recipe.ordered() ? ORDERED : RECIPE)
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
                if (!stage.artifacts().isEmpty()) { // C9
                    notes.add("leaves the files of " + String.join(", ", stage.artifacts()));
                }
                if (stage.failsFirst()) {
                    notes.add("its test is to be seen failing first; it passes once the change is made");
                }
                if (stage.tools().set()) {
                    notes.add("tools: " + stage.tools().words());
                }
                if (!notes.isEmpty()) {
                    sb.append(" (").append(String.join("; ", notes)).append(')');
                }
                sb.append('\n');
            }
            String now = stage(objective);
            if (!now.isEmpty()) {
                sb.append('\n').append(redact.apply(now)).append('\n');
            }
        }
        policies(sb, recipe, redact);
        sb.append(redact.apply(files(objective.context())));
        if (objective.plan().exists()) {
            sb.append("\nPlan (revision ").append(objective.plan().revision()).append("):\n");
            planSteps(sb, objective, redact);
        }
        if (!objective.roles().isEmpty()) { // O10
            List<String> kinds = new java.util.ArrayList<>();
            objective
                    .roles()
                    .forEach(r -> kinds.add("a " + r.kind().key() + (r.apart() ? " (in a worktree of its own)" : "")));
            sb.append("\nBeside the run that leads it, side sessions work on it: ")
                    .append(String.join(", ", kinds))
                    .append(". What each reports reaches the lead as a note before its next prompt.");
            if (objective.roles().stream().anyMatch(Role::apart)) { // C8
                sb.append(" What one changes in a worktree of its own reaches the lead's folder when the developer"
                        + " merges it.");
            }
            sb.append('\n');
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
        ObjectiveHistory.Origin origin = objective.history().origin();
        if (origin != null) { // C10
            sb.append("\nThis is another attempt at an objective that was worked on before, in a folder of its own. The"
                            + " files here are as ")
                    .append(
                            origin.point().equals(Timeline.START)
                                    ? "they were before its first turn"
                                    : "they were at one point of it")
                    .append(". Nothing that was checked there counts here, and nothing here changes it.\n");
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

    /** The project's policies that hold its runs (C9): their constraints are the objective's, said above. */
    private static void policies(StringBuilder sb, RecipeUse recipe, UnaryOperator<String> redact) {
        List<String> lines = new java.util.ArrayList<>();
        for (Policy.Use p : recipe.policies()) {
            List<String> says = new java.util.ArrayList<>();
            if (p.tools().set()) {
                says.add("tools: " + p.tools().words());
            }
            if (!p.protect().isEmpty()) {
                says.add("no agent changes " + String.join(", ", p.protect()));
            }
            if (!says.isEmpty()) {
                lines.add("- " + redact.apply(p.name() + ": " + String.join("; ", says)));
            }
        }
        if (!lines.isEmpty()) {
            sb.append("\nThe project's policies, as the developer approved them. ")
                    .append(HELD)
                    .append('\n')
                    .append(String.join("\n", lines))
                    .append('\n');
        }
    }

    /** The files pinned and left out (C11), each list in a line of its own after a blank one; empty for none. */
    private static String files(ObjectiveContext context) {
        StringBuilder sb = new StringBuilder();
        if (!context.pinned().isEmpty()) {
            sb.append("\nFiles the developer pinned, to work from: ")
                    .append(String.join(", ", context.pinned()))
                    .append(". Read each that you do not have in your context as it is now before you go on.\n");
        }
        if (!context.leftOut().isEmpty()) {
            sb.append("\nFiles and folders the developer left out: ")
                    .append(String.join(", ", context.leftOut()))
                    .append(
                            ". Do not read them by any tool or command, and do not rest your work on what they say; say in"
                                    + " your reply if you cannot go on without one.\n");
        }
        return sb.toString();
    }

    /** Most files named to a run that is told what the developer changed (C12). */
    private static final int GIVEN_BACK_FILES = 20;

    /**
     * What run {@code runId} is told once the developer gave the files back (C12): those they changed, and the done
     * steps whose work is in them; null when there is nothing it has not heard. English, as the brief.
     */
    public static @Nullable String givenBack(Objective objective, String runId, UnaryOperator<String> redact) {
        Handover.Returned r = objective.handover().untold(runId);
        if (r == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(
                "The developer took the files of this folder over, worked in them by hand," + " and gave them back.");
        if (!r.files().isEmpty()) {
            List<String> named =
                    r.files().subList(0, Math.min(GIVEN_BACK_FILES, r.files().size()));
            sb.append(" They changed:\n");
            named.forEach(f -> sb.append("- ").append(f).append('\n'));
            int more = r.count() - named.size();
            if (more > 0) {
                sb.append("- and ").append(more).append(more == 1 ? " more file\n" : " more files\n");
            }
        }
        if (!r.known()) {
            sb.append(r.files().isEmpty() ? " " : "")
                    .append(
                            "Editora could not tell every file they changed: check the files before you rely on them.\n");
        }
        sb.append("Read a file again before you edit it, keep what the developer did, and do not undo it.");
        List<String> steps = Handover.touched(objective, r.files());
        if (!steps.isEmpty()) {
            sb.append(" Their changes are in files of steps that are done (")
                    .append(String.join(", ", steps))
                    .append("): check that each still holds.");
        }
        sb.append(
                " Checks that ran before are out of date: run them again. If the plan no longer fits, change it before"
                        + " you go on.");
        return redact.apply(sb.toString());
    }

    private static final String CONTEXT_CHANGED = "## The developer changed this objective's files";

    /**
     * What run {@code runId} is told once the developer pinned files or left some out (C11): all of them as they are
     * now; null when it heard of the last change.
     */
    public static @Nullable String contextChanged(Objective objective, String runId, UnaryOperator<String> redact) {
        ObjectiveContext context = objective.context();
        if (!context.untold().contains(runId)) {
            return null;
        }
        return CONTEXT_CHANGED + "\n"
                + (context.any()
                        ? redact.apply(files(context))
                        : "\nNo file is pinned or left out any more: read what you need.\n");
    }

    /** Whether {@code told}, what went with a prompt, is {@link #contextChanged}'s text alone (C11). */
    public static boolean onlyContextChanged(String told) {
        return told.startsWith(CONTEXT_CHANGED);
    }

    /**
     * Which stage of its recipe {@code objective} is in, what may be used there and what opens the next (C9); empty when
     * it has no recipe held to its order. Told with the brief, and again with a run's next prompt once it changed.
     */
    public static String stage(Objective objective) {
        RecipeUse recipe = objective.recipe();
        if (!recipe.ordered()) {
            return "";
        }
        RecipeUse.Stage stage = recipe.current().orElse(null);
        if (stage == null) {
            return "Every stage of the recipe is passed: work on as the developer asks.";
        }
        return "You are in " + ObjectiveLimits.stageName(recipe) + " now"
                + (stage.tools().set()
                        ? "; tools you may use in it: " + stage.tools().words()
                        : "") + ". "
                + ObjectiveLimits.opens(objective);
    }

    /** {@code objective}'s plan, a line a step: its id, whether it is done, who does it and what it waits for. */
    private static void planSteps(StringBuilder sb, Objective objective, UnaryOperator<String> redact) {
        for (PlanStep step : objective.plan().live()) {
            Plan.StepState state = Plan.state(step, objective);
            sb.append("- [")
                    .append(state == Plan.StepState.DONE ? 'x' : ' ')
                    .append("] ")
                    .append(step.id())
                    .append(": ")
                    .append(redact.apply(step.text()));
            List<String> notes = new java.util.ArrayList<>();
            if (step.status() == PlanStep.Status.IN_PROGRESS) {
                notes.add("in progress");
            }
            Plan.blockedBy(step, objective) // C6
                    .ifPresent(d -> notes.add("blocked: decision " + d.id() + " is not answered"));
            if (!step.owner().isEmpty()) { // C5
                notes.add("for the " + objective.ownerName(step.owner()));
            }
            if (step.stage() > 0 && objective.recipe().ordered()) { // C9
                notes.add("stage " + step.stage());
            }
            if (!step.files().isEmpty()) { // C8
                notes.add("files: " + String.join(", ", step.files()));
            }
            if (!step.dependsOn().isEmpty()) {
                notes.add("after " + String.join(", ", step.dependsOn()));
            }
            if (!step.criterion().isEmpty()) {
                notes.add("done when " + step.criterion() + " is met"
                        + switch (state) {
                            case CLAIMED -> "; not yet";
                            case EXPECTED_FAILURE -> "; its test fails as expected until the change is made";
                            default -> "";
                        });
            }
            if (!notes.isEmpty()) {
                sb.append(" (").append(String.join("; ", notes)).append(')');
            }
            sb.append('\n');
        }
    }

    /** Run {@code runId}'s point {@code id} of a timeline, in words for an agent. */
    private static String pointWords(Objective objective, String runId, String id) {
        if (id.equals(Timeline.START)) {
            return "they were before the objective's first turn";
        }
        int hash = id.lastIndexOf('#');
        if (hash < 0) {
            return "they were before the developer last put files back";
        }
        String run = id.substring(0, hash);
        return run.equals(runId)
                ? "your turn " + id.substring(hash + 1) + " left them"
                : "turn " + id.substring(hash + 1) + " of the " + objective.ownerName(run) + " left them";
    }

    /**
     * What run {@code runId} is told once the developer put the files of its folder back (C10); null when it was told
     * of every time.
     */
    public static @Nullable String restored(Objective objective, String runId) {
        return objective
                .history()
                .untold(runId)
                .map(r -> "The developer put the files of this folder back as "
                        + pointWords(objective, runId, r.target())
                        + ". What was changed after that, by you or by anyone, is not in the folder any more. Read a"
                        + " file again before you edit it, and do not assume that your later changes are there.")
                .orElse(null);
    }

    /**
     * What {@code objective}'s lead is told of the developer's changes to the plan it has not heard of (C5): each in a
     * line, then the plan as it is now; null when there is none. English, as the brief.
     */
    public static @Nullable String planChanged(Objective objective, UnaryOperator<String> redact) {
        Plan plan = objective.plan();
        if (plan.untold().isEmpty()) {
            return null;
        }
        boolean developer = plan.untold().stream().anyMatch(e -> e.by().isEmpty());
        boolean coordinator = plan.untold().stream().anyMatch(e -> !e.by().isEmpty()); // C8
        StringBuilder sb = new StringBuilder(developer ? PLAN_CHANGED : PLAN_ASSIGNED)
                .append(" (now revision ")
                .append(plan.revision())
                .append(")\n\n");
        for (PlanEdit e : plan.untold()) {
            String step = e.stepId()
                    + plan.step(e.stepId())
                            .map(s -> " \"" + redact.apply(s.text()) + "\"")
                            .orElse("");
            String place = e.value().isEmpty() ? "first" : "after " + e.value();
            sb.append("- ")
                    .append(
                            switch (e.kind()) {
                                case INSERT -> "Added step " + step + ", " + place + ".";
                                case MOVE -> "Moved step " + step + ": " + place + ".";
                                case RETRY -> "Step " + step + " is to be done again.";
                                case CANCEL -> "Cancelled step " + step + ": do not do it.";
                                case REASSIGN ->
                                    (e.by().isEmpty() ? "Step " : "The coordinator: step ") + step + " is now for the "
                                            + objective.ownerName(e.value())
                                            + (e.value().isEmpty()
                                                    ? ": yours."
                                                    : " (session " + e.value() + "): leave it to that session"
                                                            + (e.by().isEmpty()
                                                                    ? "; if you have Editora's send_to_session tool,"
                                                                            + " hand it over."
                                                                    : ", which Editora has begin it."));
                            })
                    .append('\n');
        }
        sb.append("\nThe plan now:\n");
        planSteps(sb, objective, redact);
        return sb.append("\nWork by it, and keep your own plan in line with it. What the ")
                .append(developer ? coordinator ? "developer or the coordinator" : "developer" : "coordinator")
                .append(" changed stands: do not undo it, ask when you disagree.\n")
                .toString();
    }

    private static final String PLAN_ASSIGNED = "## The coordinator gave out this objective's plan";

    private static final String PLAN_CHANGED = "## The developer changed this objective's plan";

    /** Whether {@code told}, what went with a prompt, is {@link #planChanged}'s text alone, with no brief before it. */
    public static boolean onlyPlanChanged(String told) {
        return told.startsWith(PLAN_CHANGED) || told.startsWith(PLAN_ASSIGNED);
    }

    /** At most this many files named in one of the notes below. */
    private static final int NAMED = 30;

    private static String named(List<String> files) {
        List<String> some = files.subList(0, Math.min(NAMED, files.size()));
        return String.join(", ", some) + (files.size() > NAMED ? ", and " + (files.size() - NAMED) + " more" : "");
    }

    /** What the lead hears once role {@code name}'s {@code files} were merged into its folder (C8). */
    public static String merged(String name, List<String> files) {
        return "The developer merged the " + name + "'s changes into your folder, uncommitted: " + named(files)
                + ". Read those files again before you change them.";
    }

    /** The prompt that has a role resolve {@code files}, in its worktree with both sides in them (C8). */
    public static String resolve(List<String> files) {
        return "The lead changed some of the files you changed, and Git could not merge them. Your worktree now has the"
                + " lead's other changes, and these files with both sides between conflict markers (the first side is"
                + " yours): " + named(files)
                + ". Resolve them so that both intents hold, leave no marker, run the tests they affect, then end your"
                + " turn: the developer merges again.";
    }

    /** What a role hears once the developer let it change {@code files} outside its steps (C8). */
    public static String allowed(List<String> files) {
        return "The developer lets you change these files outside your steps: " + named(files) + ".";
    }

    /**
     * The prompt that has a role begin the steps {@code steps} the coordinator gave it (C8): the brief, which has the
     * plan, goes before it.
     */
    public static String assigned(List<PlanStep> steps, UnaryOperator<String> redact) {
        StringBuilder sb = new StringBuilder("The coordinator gave you ")
                .append(steps.size() == 1 ? "this step" : "these steps")
                .append(" of the plan:\n");
        steps.forEach(s -> sb.append("- ")
                .append(s.id())
                .append(": ")
                .append(redact.apply(s.text()))
                .append(s.files().isEmpty() ? "" : " (files: " + String.join(", ", s.files()) + ")")
                .append('\n'));
        return sb.append(steps.size() == 1 ? "Do it now" : "Do them now")
                .append(", as your role says, then end your turn.")
                .toString();
    }

    /** Most of what the earlier lead said last that the next one reads; the rest is in its session (C13). */
    static final int LAST_WORDS = 4_000;

    /**
     * The first prompt of the run {@code objective} was handed to (C13), after its brief: what the one before it left,
     * as Editora kept it, not from memory: the files changed, the decisions made, the checks and the reports, and
     * {@code lastWords}, what it said last. English, as the brief.
     */
    public static String handedOff(Objective objective, String from, String lastWords, UnaryOperator<String> redact) {
        StringBuilder sb = new StringBuilder("The developer handed this objective to you from another agent session (")
                .append(from)
                .append(
                        "). You lead it now, in the same folder: what was done so far is in the files, committed or not."
                                + " You do not have that session's conversation.\n");
        List<String> files = objective.landed().files();
        sb.append("\nFiles changed so far: ")
                .append(files.isEmpty() ? "none" : named(files))
                .append(".\n");
        Handover.Returned byHand = objective.handover().returned();
        if (byHand != null && !byHand.files().isEmpty()) {
            sb.append("The developer changed these by hand, which you do not undo: ")
                    .append(named(byHand.files()))
                    .append(".\n");
        }
        List<Decision> made =
                objective.decisions().stream().filter(Decision::decided).toList();
        if (!made.isEmpty()) {
            sb.append("\nDecisions the developer made, which hold for you too:\n");
            for (Decision d : made) {
                sb.append("- ")
                        .append(d.id())
                        .append(": ")
                        .append(redact.apply(d.question()))
                        .append(" → ")
                        .append(redact.apply(d.answer().isEmpty() ? d.status().name() : d.answer()))
                        .append('\n');
            }
        }
        if (!objective.artifacts().isEmpty()) {
            sb.append("\nReports of the roles (objective_report reads one whole, where you have Editora's tools):\n");
            objective
                    .artifacts()
                    .forEach(a -> sb.append("- ")
                            .append(a.id())
                            .append(", the ")
                            .append(objective.ownerName(a.runId()))
                            .append(": ")
                            .append(redact.apply(a.title()))
                            .append('\n'));
        }
        String said = lastWords.strip();
        if (!said.isEmpty()) {
            sb.append("\nWhat it said last, not checked by Editora:\n\n")
                    .append(quoted(redact.apply(said)))
                    .append('\n');
        }
        return sb.append(
                        "\nRead the files as they are now before you change them, see which steps of the plan are done,"
                                + " then go on with the objective.")
                .toString();
    }

    /** {@code text} cut at {@link #LAST_WORDS}, each line marked as another's. */
    private static String quoted(String text) {
        String cut = text.length() > LAST_WORDS ? text.substring(0, LAST_WORDS) + "…" : text;
        return "> " + cut.replace("\n", "\n> ");
    }

    /** What a run that led the objective before another hears with each prompt (C13). */
    public static final String LED_BEFORE = "Another session leads this objective now, in this same folder. Answer what"
            + " the developer asks; do not go on with the plan, and change a file only when they ask for it here.";

    /**
     * What a run hears once another objective changed files it changed too (C13): {@code outcome}, its {@code files},
     * and whether it works in the same folder.
     */
    public static String shared(String outcome, List<String> files, boolean sameFolder, UnaryOperator<String> redact) {
        return "Another open objective of this project (\"" + redact.apply(outcome)
                + "\") changed files you changed too, "
                + (sameFolder ? "in this same folder: " : "in a folder of its own: ")
                + named(files)
                + (sameFolder
                        ? ". Read them again before you edit them, and leave its changes be."
                        : ". Keep your changes to those files small and apart from what is not yours to change, so that"
                                + " both can be merged.");
    }

    /** The prompt that has the lead explain {@code what}, some lines of it (C13): a question, nothing to change. */
    public static String explain(String what, List<String> files) {
        return "The developer reviews " + what + " and asks you to explain it: " + String.join(", ", files)
                + ". Say what it changes and why, what it rests on or could break, and how it was checked, naming a"
                + " command only if it was run. Change no file, and end your turn.";
    }

    /** The prompt another attempt at an objective begins with, after its brief (C13). */
    public static final String ATTEMPT =
            "Work on this objective, as the brief above says, your own way: do not look for the other attempt.";

    /** The prompt that has an idle lead hear of the changes now (C5); {@link #planChanged} goes before it. */
    public static final String PLAN_GO_ON = "Go on with the objective by the plan as it is now.";

    /**
     * How the agent puts a major decision to the developer (O3), for an autonomy that gates decisions. Hedged: an agent
     * that reaches Editora by no MCP has no such tool.
     */
    static final String DECISIONS = "If you have Editora's request_decision tool, put a major decision to the"
            + " developer with it (the question, the options with their trade-offs, your recommendation), then end your"
            + " turn: the answer comes as your next prompt. Do not decide it yourself meanwhile. When only some plan"
            + " steps wait for it, name them in 'blocks' and go on with the others. A decision that expired or is kept"
            + " blocked is not approved. objective_get reads this objective again.";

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

    /** How a recipe held to its order is worked (C9). Hedged: an agent may have no objective_plan. */
    static final String ORDERED = "Work in its stages, in order. Editora holds you to them: you are in one stage at a"
            + " time, the next opens once this one's gate does, and a tool the stage does not permit is refused."
            + " If you have Editora's objective_plan tool, keep your plan with it, each step with its stage's number; a"
            + " step of a later stage cannot be begun yet. A stage the developer signs off waits for them: say it is"
            + " ready and end your turn. The recipe gives you no permission you did not have.";

    /** How a limit is kept (C9). */
    static final String HELD = "Editora refuses what they do not permit; do not look for another way to do it, say what"
            + " you need instead.";

    /** How the agent's plan is kept (O6). Hedged: an agent that reaches Editora by no MCP has no such tool. */
    static final String PLAN = "Editora keeps your plan list as this objective's plan, a step's id kept when you reword"
            + " it. If you have Editora's objective_plan tool, you may keep it there instead, with the steps each waits"
            + " for and the criterion that checks each; a step that names a criterion is done only when it is met. Give"
            + " each step its intent and why there, and the files it is to change where you know them: the developer reviews your changes grouped by intent, with your"
            + " reason beside them."
            + " The plan is the lead's: a side session's own list does not change it. The developer may change it too;"
            + " you are told, and what they changed stands.";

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
