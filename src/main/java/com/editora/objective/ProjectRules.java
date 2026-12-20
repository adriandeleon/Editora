package com.editora.objective;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * What an objective starts with from its project's files besides a recipe (C9): the policies that hold it and the agent
 * file its lead works by, each approved by the developer.
 *
 * @param policies the policies, by file name
 * @param lead the lead's agent file; null for none
 */
public record ProjectRules(List<Policy.Chosen> policies, AgentProfile.@Nullable Chosen lead) {

    /** None. */
    public static final ProjectRules NONE = new ProjectRules(List.of(), null);

    public ProjectRules {
        policies = List.copyOf(policies);
    }

    /** Whether there is anything. */
    public boolean any() {
        return !policies.isEmpty() || lead != null;
    }

    /** The most autonomy {@code recipe} (null: none) and the policies allow; null for no cap. */
    public ObjectivePolicy.@Nullable Autonomy most(Recipe.@Nullable Chosen recipe) {
        ObjectivePolicy.Autonomy least = recipe == null ? null : recipe.recipe().autonomy();
        for (Policy.Chosen p : policies) {
            ObjectivePolicy.Autonomy a = p.policy().autonomy();
            if (a != null) {
                least = least == null ? a : Recipe.cap(least, a);
            }
        }
        return least;
    }
}
