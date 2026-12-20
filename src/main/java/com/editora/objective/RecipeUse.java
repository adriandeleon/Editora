package com.editora.objective;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * What an objective keeps of its project's files (O9, C9): the recipe it was started with, as the developer approved it,
 * its stages, each with the ids of the criteria made for it, and the one it is in; the policies that hold it; and its
 * lead's agent file. Pure.
 *
 * <p>A recipe from version {@link Recipe#ORDERED} is worked in order: the objective is in one stage ({@link #current}),
 * and goes on once that stage's gate is open ({@link #advanced}). It stays gone on: files changed later make a check
 * stale, which Accept minds, but do not send the work back. The developer may put it in any stage ({@link #movedTo}).
 *
 * @param file the recipe's file name in {@code .editora/workflows/}; empty for none
 * @param fingerprint the SHA-256 of the text approved ({@link Recipe#fingerprint})
 * @param name its name then
 * @param stages its stages then, in order
 * @param ordered whether the stages are held to that order
 * @param at the place of the stage it is in, from 0; the number of stages once all are passed
 * @param since when the developer last sent it back to a stage (epoch ms), 0 for never: a gate opens by what came after
 * @param policies the project's policies that hold it, by file name
 * @param lead the agent file its lead works by
 */
public record RecipeUse(
        String file,
        String fingerprint,
        String name,
        List<Stage> stages,
        boolean ordered,
        int at,
        long since,
        List<Policy.Use> policies,
        AgentProfile.Use lead) {

    /** No recipe, policy or agent file. */
    public static final RecipeUse NONE = new RecipeUse("", "", "", List.of());

    public RecipeUse {
        stages = List.copyOf(stages);
        at = Math.clamp(at, 0, stages.size());
        policies = List.copyOf(policies);
        Objects.requireNonNull(lead, "lead");
    }

    /** A recipe whose stages are not held to their order, with no policy and no agent file. */
    public RecipeUse(String file, String fingerprint, String name, List<Stage> stages) {
        this(file, fingerprint, name, stages, false, 0, 0, List.of(), AgentProfile.Use.NONE);
    }

    /**
     * One stage as the objective keeps it.
     *
     * @param title what it does
     * @param check the id of the criterion that checks it; empty for none
     * @param signOff the id of the developer's sign-off criterion; empty for none
     * @param tools the tools its agents may use in it
     * @param artifacts the ids of the criteria for the files it must leave
     * @param failsFirst whether its gate opens once {@code check}'s test was seen to fail ({@link Recipe.Stage})
     */
    public record Stage(
            String title, String check, String signOff, ToolLimit tools, List<String> artifacts, boolean failsFirst) {

        public Stage {
            Objects.requireNonNull(tools, "tools");
            artifacts = List.copyOf(artifacts);
        }

        /** One with no limit on its tools and no file it must leave. */
        public Stage(String title, String check, String signOff) {
            this(title, check, signOff, ToolLimit.NONE, List.of(), false);
        }

        /** Its criteria's ids: the check, the files it must leave, the sign-off. */
        public List<String> criteria() {
            List<String> out = new ArrayList<>();
            if (!check.isEmpty()) {
                out.add(check);
            }
            out.addAll(artifacts);
            if (!signOff.isEmpty()) {
                out.add(signOff);
            }
            return out;
        }

        /**
         * Whether {@code objective} met it: it has criteria and each is there and met. A criterion edited away leaves
         * it not met.
         */
        public boolean met(Objective objective) {
            List<String> ids = criteria();
            return !ids.isEmpty()
                    && ids.stream()
                            .allMatch(id ->
                                    objective.criterion(id).map(Criterion::met).orElse(false));
        }

        /** Its criteria {@code objective} still waits for before its gate opens; those edited away hold nothing. */
        List<Criterion> closed(Objective objective, long since) {
            List<Criterion> out = new ArrayList<>();
            for (String id : criteria()) {
                Criterion c = objective.criterion(id).orElse(null);
                if (c != null && !(failsFirst && id.equals(check) ? failed(objective, c, since) : met(c, since))) {
                    out.add(c);
                }
            }
            return out;
        }

        private static boolean met(Criterion c, long since) {
            return c.met() && c.checkedAt() >= since;
        }

        /** Whether a test run Editora observed failed {@code c}, or failed it on the code before the change. */
        private static boolean failed(Objective objective, Criterion c, long since) {
            for (Evidence e : objective.evidence()) {
                if (e.source() == Evidence.Source.OBSERVED
                        && e.finishedAt() >= since
                        && e.covers(c)
                        && e.failed() > 0
                        && !e.passed(c)) {
                    return true;
                }
            }
            FailBefore before = FailBefore.newest(objective.evidence(), c.check());
            return since == 0 && before != null && before.result() == FailBefore.Result.FAILS_ASSERTION;
        }
    }

    /** Whether there is a recipe. */
    public boolean exists() {
        return !file.isEmpty();
    }

    /** Whether it holds its agents to anything: a stage in order, a policy, or its lead's agent file. */
    public boolean holds() {
        return ordered || !policies.isEmpty() || lead.tools().set();
    }

    /** The stage the objective is in; empty with no ordered recipe, or once every stage is passed. */
    public Optional<Stage> current() {
        return ordered && at < stages.size() ? Optional.of(stages.get(at)) : Optional.empty();
    }

    /** The tools its stage and policies permit its agents now. */
    public ToolLimit tools() {
        ToolLimit out = current().map(Stage::tools).orElse(ToolLimit.NONE);
        for (Policy.Use p : policies) {
            out = out.and(p.tools());
        }
        return out;
    }

    /**
     * It with {@code objective} as far along its stages as its gates let it. A stage with criteria is passed once none
     * is closed; one with none once its plan's steps are done, or once a step of a later stage was begun.
     */
    RecipeUse advanced(Objective objective) {
        if (!ordered) {
            return this;
        }
        int next = at;
        while (next < stages.size() && passed(objective, next)) {
            next++;
        }
        return next == at ? this : with(next, since);
    }

    private boolean passed(Objective objective, int place) {
        Stage stage = stages.get(place);
        if (!stage.criteria().isEmpty()) {
            return stage.closed(objective, since).isEmpty();
        }
        List<PlanStep> steps = objective.plan().live();
        List<PlanStep> own = steps.stream().filter(s -> s.stage() == place + 1).toList();
        boolean done = !own.isEmpty()
                && own.stream().allMatch(s -> s.status() == PlanStep.Status.DONE)
                && own.stream().anyMatch(s -> s.changedAt() >= since);
        return done
                || steps.stream()
                        .anyMatch(s -> s.stage() > place + 1
                                && s.status() != PlanStep.Status.PENDING
                                && s.changedAt() >= since);
    }

    /**
     * It in the stage at {@code place} (the number of stages for past them all), by the developer at {@code now}. Sent
     * back, a gate already open counts no more: it opens by what comes after.
     */
    RecipeUse movedTo(int place, long now) {
        return with(place, place < at ? now : since);
    }

    private RecipeUse with(int place, long from) {
        return new RecipeUse(file, fingerprint, name, stages, ordered, place, from, policies, lead);
    }

    /** What an objective starts with once its project's files are applied to what the developer typed. */
    public record Applied(List<Criterion> criteria, String constraints, ObjectivePolicy policy, RecipeUse use) {}

    /** {@code chosen} applied alone ({@link #apply(Recipe.Chosen, ProjectRules, List, String, ObjectivePolicy)}). */
    public static Applied apply(
            Recipe.Chosen chosen, List<Criterion> criteria, String constraints, ObjectivePolicy policy) {
        return apply(chosen, ProjectRules.NONE, criteria, constraints, policy);
    }

    /**
     * {@code chosen} (null: no recipe) and {@code rules} applied to the developer's {@code criteria}, {@code
     * constraints} and {@code policy}: the recipe's criteria after theirs, numbered on; its constraints after theirs,
     * then each policy's; the autonomy capped ({@link Recipe#cap}) by all, never raised. A stage's check is met by hand
     * or by what Editora observes, as the recipe says; a file it must leave by that file; its sign-off is the
     * developer's.
     */
    public static Applied apply(
            Recipe.@Nullable Chosen chosen,
            ProjectRules rules,
            List<Criterion> criteria,
            String constraints,
            ObjectivePolicy policy) {
        List<Criterion> out = new ArrayList<>(criteria);
        int next = 0;
        for (Criterion c : criteria) {
            next = Math.max(next, number(c.id()));
        }
        List<Stage> stages = new ArrayList<>();
        for (Recipe.Stage s :
                chosen == null ? List.<Recipe.Stage>of() : chosen.recipe().stages()) {
            String check = "";
            String signOff = "";
            List<String> artifacts = new ArrayList<>();
            if (!s.check().isEmpty()) {
                check = "c" + (++next);
                out.add(new Criterion(check, s.check(), s.evidence(), s.target(), Criterion.Status.UNVERIFIED, 0));
            }
            for (String file : s.artifacts()) {
                String id = "c" + (++next);
                artifacts.add(id);
                out.add(new Criterion(id, file, Criterion.Kind.ARTIFACT, file, Criterion.Status.UNVERIFIED, 0));
            }
            if (!s.signOff().isEmpty()) {
                signOff = "c" + (++next);
                out.add(Criterion.manual(signOff, s.signOff()));
            }
            stages.add(new Stage(s.title(), check, signOff, s.tools(), artifacts, s.failsFirst()));
        }
        List<String> all = new ArrayList<>();
        all.add(constraints);
        if (chosen != null) {
            all.add(chosen.recipe().constraints());
        }
        rules.policies().forEach(p -> all.add(p.policy().constraints()));
        String joined = String.join(
                "; ", all.stream().filter(c -> !c.isEmpty()).distinct().toList());
        return new Applied(
                out,
                joined,
                new ObjectivePolicy(Recipe.cap(policy.autonomy(), rules.most(chosen))),
                new RecipeUse(
                        chosen == null ? "" : chosen.file(),
                        chosen == null ? "" : chosen.fingerprint(),
                        chosen == null ? "" : chosen.recipe().name(),
                        stages,
                        chosen != null && chosen.recipe().ordered(),
                        0,
                        0,
                        rules.policies().stream().map(Policy.Use::of).toList(),
                        AgentProfile.Use.of(rules.lead())));
    }

    /** The number of criterion id {@code cN}; 0 for another id. */
    private static int number(String id) {
        if (id.length() > 1 && id.charAt(0) == 'c') {
            try {
                return Integer.parseInt(id.substring(1));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }
}
