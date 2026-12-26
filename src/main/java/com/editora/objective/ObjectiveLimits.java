package com.editora.objective;

import java.nio.file.Path;
import java.util.List;

import com.editora.agent.AgentLimits.Tool;
import org.jspecify.annotations.Nullable;

/**
 * What an objective does not let a run do now (C9): use a tool its recipe's stage, its policies or the run's agent file
 * leave out, or change a file a policy protects. Pure.
 */
public final class ObjectiveLimits {

    private ObjectiveLimits() {}

    /** Whether {@code objective} holds any of its runs to anything. */
    public static boolean any(Objective objective) {
        return objective.recipe().holds()
                || objective.roles().stream().anyMatch(r -> r.profile().tools().set());
    }

    /** The agent file run {@code runId} works by: its role's, else the lead's. */
    public static AgentProfile.Use profile(Objective objective, String runId) {
        return objective
                .role(runId)
                .map(Role::profile)
                .orElse(objective.recipe().lead());
    }

    /** The tools run {@code runId} may use now. */
    public static ToolLimit tools(Objective objective, String runId) {
        return objective.recipe().tools().and(profile(objective, runId).tools());
    }

    /** The policy of {@code objective} that protects {@code file}, a path under the run's folder; null for none. */
    public static Policy.@Nullable Use protectedBy(Objective objective, String file) {
        return objective.recipe().policies().stream()
                .filter(p -> FilePatterns.match(p.protect(), file))
                .findFirst()
                .orElse(null);
    }

    /**
     * Why run {@code runId} of {@code objective} may not use a tool of class {@code tool} now, in its agent's words
     * (English, as the brief); null when it may. {@code profile}: the agent file it works by. {@code folder}: where it
     * works; {@code file}: the file it would change. Either null when not known: a protected file is then not seen.
     */
    public static @Nullable String refusal(
            Objective objective, AgentProfile.Use profile, Tool tool, @Nullable Path folder, @Nullable Path file) {
        RecipeUse recipe = objective.recipe();
        String how = " Do not do it another way.";
        RecipeUse.Stage stage = recipe.current().orElse(null);
        if (stage != null && !stage.tools().permits(tool)) {
            return "Refused: " + stageName(recipe) + " permits " + stage.tools().words() + ", and this would "
                    + does(tool) + "." + how + " " + opens(objective);
        }
        for (Policy.Use p : recipe.policies()) {
            if (!p.tools().permits(tool)) {
                return "Refused: the project's policy \"" + p.name() + "\" permits "
                        + p.tools().words() + ", and this would " + does(tool) + "." + how
                        + " Say in your reply what you need.";
            }
        }
        if (!profile.tools().permits(tool)) {
            return "Refused: the project lets you, as \"" + profile.name() + "\", use "
                    + profile.tools().words() + ", and this would " + does(tool) + "." + how
                    + " Say in your reply what you need.";
        }
        String name = tool == Tool.EDIT ? under(folder, file) : null;
        Policy.Use protects = name == null ? null : protectedBy(objective, name);
        if (protects != null) {
            return "Refused: the project's policy \"" + protects.name() + "\" lets no agent change " + name + "." + how
                    + " Say in your reply what should change in it.";
        }
        return null;
    }

    /**
     * Why a run may not read {@code file}, as it works in {@code folder}, in its agent's words (C11): the developer left
     * it out of {@code context}; null when it may.
     */
    public static @Nullable String readRefusal(ObjectiveContext context, @Nullable Path folder, @Nullable Path file) {
        String name = context.leftOut().isEmpty() ? null : under(folder, file);
        return name == null || context.markOf(name) != ObjectiveContext.Mark.LEFT_OUT
                ? null
                : "Refused: the developer left " + context.leftBy(name) + " out of this objective, and this would read "
                        + name + ". Do not read it another way. Say in your reply if you cannot go on without it.";
    }

    /** {@code file} under {@code folder}, with {@code /}; null when either is not known or it is elsewhere. */
    static @Nullable String under(@Nullable Path folder, @Nullable Path file) {
        if (folder == null || file == null) {
            return null;
        }
        Path root = folder.toAbsolutePath().normalize();
        Path at = root.resolve(file).normalize();
        return at.startsWith(root) && !at.equals(root)
                ? root.relativize(at).toString().replace('\\', '/')
                : null;
    }

    /**
     * Of {@code files}, changed in a turn of a run that works by {@code profile}, those it may not change now: all when
     * it may not edit, else the protected ones.
     */
    public static List<String> breached(Objective objective, AgentProfile.Use profile, List<String> files) {
        if (!objective.recipe().tools().and(profile.tools()).permits(Tool.EDIT)) {
            return List.copyOf(files);
        }
        return files.stream().filter(f -> protectedBy(objective, f) != null).toList();
    }

    private static String does(Tool tool) {
        return switch (tool) {
            case EDIT -> "change a file";
            case RUN -> "run a command or another server's tool";
            case WEB -> "reach the web";
        };
    }

    /** {@code recipe}'s stage now as its agent is told it: {@code stage 2 of 4, "Write a test that fails",}. */
    static String stageName(RecipeUse recipe) {
        return "stage " + (recipe.at() + 1) + " of " + recipe.stages().size() + ", \""
                + recipe.current().map(RecipeUse.Stage::title).orElse("") + "\",";
    }

    /** What opens the gate of the stage {@code objective} is in, as its agent is told. */
    static String opens(Objective objective) {
        RecipeUse recipe = objective.recipe();
        RecipeUse.Stage stage = recipe.current().orElse(null);
        if (stage == null) {
            return "";
        }
        if (stage.criteria().isEmpty()) {
            return "The stage is done once its plan steps are; say in your reply what you need.";
        }
        List<String> waits = stage.closed(objective, recipe.since()).stream()
                .map(c -> c.id() + " (" + waitsFor(stage, c) + ")")
                .toList();
        return "The next stage opens once " + String.join(" and ", waits)
                + (waits.size() == 1 ? " is settled" : " are settled")
                + "; when you have done what you can for it, say so and end your turn.";
    }

    private static String waitsFor(RecipeUse.Stage stage, Criterion c) {
        if (stage.failsFirst() && c.id().equals(stage.check())) {
            return "its test is seen to fail in a run Editora watched";
        }
        return switch (c.kind()) {
            case ARTIFACT -> "the file " + c.check() + " is there, looked for as your turn ends";
            case MANUAL, COVERAGE, REVIEW -> "the developer marks it";
            case TEST -> "its tests pass in a run Editora watched";
            case BUILD, ANALYSIS, DIAGNOSTICS -> "its check passes in Editora";
        };
    }
}
