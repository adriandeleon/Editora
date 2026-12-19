package com.editora.objective;

import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * What the developer asks of an objective, as the composer and the Edit dialog take it (docs/design/ade/
 * gap-analysis.md §9, O2): the outcome, the constraints, the criteria one per line, and the policy.
 *
 * @param outcome what the developer wants, in their words
 * @param constraints what the agent must not do; empty for none
 * @param criteria the acceptance criteria's texts in order; blank ones are dropped where they are used
 * @param policy how it may run
 * @param recipe the workflow recipe it starts with (O9), applied when it is made; null for none, and ignored by a
 *     revision: an objective keeps the recipe it was made with
 * @param limits the budget's limits it starts with (C3: the composer's Budget chip), nothing spent; {@link Budget#NONE}
 *     for none. Applied when it is made, ignored by a revision: the card's Budget… changes it after
 */
public record ObjectiveSpec(
        String outcome,
        String constraints,
        List<String> criteria,
        ObjectivePolicy policy,
        Recipe.@Nullable Chosen recipe,
        Budget limits) {

    public ObjectiveSpec {
        outcome = outcome.strip();
        constraints = constraints.strip();
        criteria = List.copyOf(criteria);
        Objects.requireNonNull(policy, "policy");
        limits = Budget.NONE.limits(limits.maxTurns(), limits.maxMinutes(), limits.maxCost());
    }

    /** No budget limits. */
    public ObjectiveSpec(
            String outcome,
            String constraints,
            List<String> criteria,
            ObjectivePolicy policy,
            Recipe.@Nullable Chosen recipe) {
        this(outcome, constraints, criteria, policy, recipe, Budget.NONE);
    }

    /** An objective with no recipe. */
    public ObjectiveSpec(String outcome, String constraints, List<String> criteria, ObjectivePolicy policy) {
        this(outcome, constraints, criteria, policy, null);
    }

    /** This spec with {@code chosen} as its recipe. */
    public ObjectiveSpec withRecipe(Recipe.@Nullable Chosen chosen) {
        return new ObjectiveSpec(outcome, constraints, criteria, policy, chosen, limits);
    }

    /** An outcome and criteria, no constraints, the default policy. */
    public static ObjectiveSpec of(String outcome, List<String> criteria) {
        return new ObjectiveSpec(outcome, "", criteria, ObjectivePolicy.DEFAULT);
    }
}
