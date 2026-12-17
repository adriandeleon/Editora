package com.editora.objective;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * An objective's plan (O6, docs/design/ade/objectives.md): its steps with ids that last, and how it was last revised.
 * Its agent's plan list ({@link Source#AGENT_LIST}) is matched to the steps at each update ({@link PlanMatcher}); a
 * plan its agent set with {@code objective_plan} ({@link Source#TOOL}) is changed only by that tool after.
 *
 * @param revision 0 with no plan; 1 for the first; one more each time a step is added, dropped or reworded
 * @param source where the steps came from
 * @param steps in the plan's order, dropped ones after; ids unique
 * @param next the number of the last id given: the next new step is {@code s<next + 1>}
 * @param change what its last revision did; null with no plan
 */
public record Plan(
        int revision,
        Source source,
        List<PlanStep> steps,
        int next,
        @Nullable Change change) {

    /** Where a plan's steps came from. */
    public enum Source {
        /** No plan yet. */
        NONE,
        /** The agent's own plan list (an ACP plan update), matched to the steps each time it is sent. */
        AGENT_LIST,
        /** The agent's {@code objective_plan} tool: ids, dependencies and checks as it gave them. */
        TOOL;

        static Source parse(@Nullable String name) {
            if (name != null) {
                try {
                    return valueOf(name.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException unknown) {
                    // a newer build's source: kept as a plan the tool set, so no agent list replaces it
                    return TOOL;
                }
            }
            return NONE;
        }
    }

    /**
     * What a revision did.
     *
     * @param revision the revision it made
     * @param added steps new, or back after being dropped
     * @param dropped steps the plan no longer has
     * @param reworded steps whose text changed
     * @param material whether it changed the scope: a step not done was dropped, or the steps not done grew by more
     *     than half (and by at least {@link #MATERIAL_GROWTH}); never for the first plan
     * @param at when (epoch ms)
     */
    public record Change(int revision, int added, int dropped, int reworded, boolean material, long at) {}

    /** No plan yet. */
    public static final Plan NONE = new Plan(0, Source.NONE, List.of(), 0, null);

    /** Steps in the plan at most; an agent list longer is cut there, an {@code objective_plan} longer is refused. */
    public static final int MAX_LIVE = 30;

    /** Steps kept at most, dropped ones included: past it the oldest dropped go. */
    public static final int MAX_KEPT = 60;

    /** The fewest steps not done a revision must add, over half of them, to change the scope. */
    public static final int MATERIAL_GROWTH = 2;

    public Plan {
        Objects.requireNonNull(source, "source");
        steps = List.copyOf(steps);
        if (steps.stream().map(PlanStep::id).distinct().count() != steps.size()) {
            throw new IllegalArgumentException("Plan step ids repeat");
        }
    }

    /** Whether there is a plan. */
    public boolean exists() {
        return revision > 0;
    }

    /** The steps the plan has now, in its order. */
    public List<PlanStep> live() {
        return steps.stream().filter(s -> !s.dropped()).toList();
    }

    /** Step {@code stepId}, dropped or not. */
    public Optional<PlanStep> step(String stepId) {
        return steps.stream().filter(s -> s.id().equals(stepId)).findFirst();
    }

    /**
     * Whether {@code step} of {@code objective}'s plan is done: its agent says so and, when it names a criterion, that
     * criterion is met. Its agent's word alone never does a step that names a check.
     */
    public static boolean verified(PlanStep step, Objective objective) {
        if (step.status() != PlanStep.Status.DONE) {
            return false;
        }
        return step.criterion().isEmpty()
                || objective.criterion(step.criterion()).map(Criterion::met).orElse(false);
    }

    /** Whether {@code step} is done by its agent's word only: it names a criterion that is not met. */
    public static boolean claimed(PlanStep step, Objective objective) {
        return step.status() == PlanStep.Status.DONE && !verified(step, objective);
    }

    /** How many steps of the plan are done, as {@link #verified} counts them. */
    public static int doneCount(Objective objective) {
        return (int) objective.plan().live().stream()
                .filter(s -> verified(s, objective))
                .count();
    }

    Plan withoutCriteria(java.util.Set<String> kept) {
        if (steps.stream().allMatch(s -> s.criterion().isEmpty() || kept.contains(s.criterion()))) {
            return this;
        }
        return new Plan(
                revision,
                source,
                steps.stream()
                        .map(s -> s.criterion().isEmpty() || kept.contains(s.criterion()) ? s : s.withoutCriterion())
                        .toList(),
                next,
                change);
    }
}
