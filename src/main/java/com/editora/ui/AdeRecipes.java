package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.config.TrustStore;
import com.editora.objective.AgentProfile;
import com.editora.objective.Policy;
import com.editora.objective.Recipe;
import com.editora.objective.RecipeApprovals;
import com.editora.objective.RecipeLoader;
import com.editora.objective.RecipeLoader.Found;
import com.editora.objective.ToolLimit;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The composer's workflow recipes (O9, docs/design/ade/objectives.md): a project's {@code .editora/workflows/} read
 * off the FX thread, and the question before a recipe is first used or after it changed, which shows every word it
 * would add to the objective and the agent's prompt. Its policies and agent files are read and asked about the same way
 * (C9). Trust alone uses nothing, and a folder not trusted offers none.
 */
final class AdeRecipes implements AdeObjectiveComposer.Recipes {

    private final RecipeApprovals approvals;
    private final Supplier<@Nullable Window> window;

    /** Opens a file of a project folder to be edited (C3: a starter recipe just written). */
    private final BiConsumer<Path, Path> open;

    /** Says what happened in the window's echo line. */
    private final Consumer<String> say;

    AdeRecipes(RecipeApprovals approvals, Supplier<@Nullable Window> window) {
        this(approvals, window, (folder, file) -> {}, text -> {});
    }

    AdeRecipes(
            RecipeApprovals approvals,
            Supplier<@Nullable Window> window,
            BiConsumer<Path, Path> open,
            Consumer<String> say) {
        this.approvals = approvals;
        this.window = window;
        this.open = open;
        this.say = say;
    }

    @Override
    public void create(Path folder, Runnable then) {
        Thread.ofVirtual().name("recipes-create").start(() -> {
            Path file;
            try {
                file = RecipeLoader.createStarter(folder);
            } catch (java.io.IOException | RuntimeException e) {
                String why = String.valueOf(e.getMessage());
                Platform.runLater(() -> say.accept(tr("ade.recipe.createFailed", why)));
                return;
            }
            Path written = file;
            Platform.runLater(() -> {
                say.accept(tr("ade.recipe.created", RecipeLoader.FOLDER + "/" + written.getFileName()));
                open.accept(folder, written);
                then.run();
            });
        });
    }

    @Override
    public void list(Path folder, Consumer<AdeObjectiveComposer.Listing> then) {
        Thread.ofVirtual().name("recipes-list").start(() -> {
            boolean trusted = TrustStore.trustedNow(folder);
            List<RecipeLoader.Entry> entries = RecipeLoader.list(folder);
            List<Found<Policy>> policies = RecipeLoader.policies(folder); // C9
            List<Found<AgentProfile>> agents = RecipeLoader.agents(folder);
            java.util.Set<String> approved = new java.util.HashSet<>();
            for (Found<Policy> p : policies) { // the approvals are read here too, not on the FX thread
                if (trusted
                        && p.value() != null
                        && p.fingerprint()
                                .equals(approvals.approved(
                                        folder, RecipeApprovals.name(RecipeLoader.POLICIES, p.file())))) {
                    approved.add(p.file());
                }
            }
            approvals.approved(folder, "");
            Platform.runLater(
                    () -> then.accept(new AdeObjectiveComposer.Listing(trusted, entries, policies, agents, approved)));
        });
    }

    @Override
    public boolean allow(Path folder, RecipeLoader.Entry entry) {
        Recipe.Chosen chosen = entry.chosen();
        if (chosen == null) {
            return false;
        }
        return allowed(
                folder, entry.file(), entry.fingerprint(), (project, changed) -> question(project, chosen, changed));
    }

    @Override
    public boolean allowPolicy(Path folder, Found<Policy> file) {
        Policy p = file.value();
        return p != null
                && allowed(
                        folder,
                        RecipeApprovals.name(RecipeLoader.POLICIES, file.file()),
                        file.fingerprint(),
                        (project, changed) -> policyQuestion(project, file.file(), p, changed));
    }

    @Override
    public boolean allowAgent(Path folder, Found<AgentProfile> file) {
        AgentProfile a = file.value();
        return a != null
                && allowed(
                        folder,
                        RecipeApprovals.name(RecipeLoader.AGENTS, file.file()),
                        file.fingerprint(),
                        (project, changed) -> agentQuestion(project, file.file(), a, changed));
    }

    /** Words a question of project's name and whether the file changed since it was approved. */
    @FunctionalInterface
    private interface Asking {
        Confirm.Question ask(String project, boolean changed);
    }

    /** Whether the file approved as {@code name} may be used: its folder trusted, and this text approved, now or before. */
    private boolean allowed(Path folder, String name, String fingerprint, Asking asking) {
        String approved = approvals.approved(folder, name);
        return switch (RecipeLoader.gate(TrustStore.trustedNow(folder), approved, fingerprint)) {
            case USE -> true;
            case UNTRUSTED -> false;
            case ASK -> {
                Path last = folder.getFileName();
                if (!Confirm.ask(
                        window.get(),
                        asking.ask(last == null ? folder.toString() : last.toString(), approved != null),
                        560)) {
                    yield false;
                }
                approvals.approve(folder, name, fingerprint);
                yield true;
            }
        };
    }

    /** The question before policy {@code p} of {@code project} is used: all it holds the agents to (C9). Pure. */
    static Confirm.Question policyQuestion(String project, String file, Policy p, boolean changed) {
        StringBuilder what = new StringBuilder(tr(
                changed ? "ade.recipe.ask.policy.changed" : "ade.recipe.ask.policy.new",
                project,
                RecipeLoader.POLICIES + "/" + file));
        named(what, p.name(), p.description());
        if (!p.constraints().isEmpty()) {
            what.append("\n\n").append(tr("ade.recipe.ask.constraints", p.constraints()));
        }
        if (p.autonomy() != null) {
            what.append("\n\n").append(tr("ade.recipe.ask.autonomy", AdeObjectives.autonomyName(p.autonomy())));
        }
        if (p.tools().set()) {
            what.append("\n\n").append(tools(p.tools()));
        }
        if (!p.protect().isEmpty()) {
            what.append("\n\n").append(tr("ade.recipe.ask.protect", String.join(", ", p.protect())));
        }
        what.append("\n\n").append(tr("ade.recipe.ask.once"));
        return new Confirm.Question(
                tr("ade.recipe.ask.policy.title"), null, what.toString(), tr("ade.recipe.ask.policy.action"));
    }

    /** The question before agent file {@code a} of {@code project} is used: every word its agent is told (C9). Pure. */
    static Confirm.Question agentQuestion(String project, String file, AgentProfile a, boolean changed) {
        com.editora.objective.Role.Kind role = a.role();
        StringBuilder what = new StringBuilder(tr(
                changed ? "ade.recipe.ask.agent.changed" : "ade.recipe.ask.agent.new",
                project,
                RecipeLoader.AGENTS + "/" + file,
                role == null ? tr("ade.objective.plan.lead") : AdeObjectiveCard.roleName(role)));
        named(what, a.name(), a.description());
        if (a.tools().set()) {
            what.append("\n\n").append(tools(a.tools()));
        }
        what.append("\n\n")
                .append(tr("ade.recipe.ask.agent.instructions"))
                .append("\n")
                .append(a.instructions());
        what.append("\n\n").append(tr("ade.recipe.ask.once"));
        return new Confirm.Question(
                tr("ade.recipe.ask.agent.title"), null, what.toString(), tr("ade.recipe.ask.agent.action"));
    }

    private static void named(StringBuilder what, String name, String description) {
        what.append("\n\n").append(name);
        if (!description.isEmpty()) {
            what.append("\n").append(description);
        }
    }

    /** The tools {@code limit} permits, in words (C9). */
    static String tools(ToolLimit limit) {
        return limit.allowed().isEmpty()
                ? tr("ade.recipe.ask.toolsNone")
                : tr(
                        "ade.recipe.ask.tools",
                        String.join(
                                ", ",
                                limit.allowed().stream()
                                        .map(t -> tr("ade.recipe.tool." + t.key()))
                                        .toList()));
    }

    /**
     * The question before {@code chosen} of project {@code project} is used for the first time, or after it changed
     * ({@code changed}): its every word that goes to the objective and the agent. Pure.
     */
    static Confirm.Question question(String project, Recipe.Chosen chosen, boolean changed) {
        Recipe r = chosen.recipe();
        String recipeFile = RecipeLoader.FOLDER + "/" + chosen.file();
        StringBuilder what = new StringBuilder();
        what.append(tr(changed ? "ade.recipe.ask.changed" : "ade.recipe.ask.new", project, recipeFile));
        what.append("\n\n").append(r.name());
        if (!r.description().isEmpty()) {
            what.append("\n").append(r.description());
        }
        what.append("\n\n").append(tr(r.ordered() ? "ade.recipe.ask.stagesOrdered" : "ade.recipe.ask.stages"));
        int n = 0;
        for (Recipe.Stage s : r.stages()) {
            what.append("\n  ").append(++n).append(". ").append(s.title());
            if (!s.check().isEmpty()) {
                what.append("\n     ").append(checkedBy(s));
            }
            if (s.failsFirst()) { // C9
                what.append("\n     ").append(tr("ade.recipe.ask.failsFirst"));
            }
            for (String file : s.artifacts()) {
                what.append("\n     ").append(tr("ade.recipe.ask.artifact", file));
            }
            if (!s.signOff().isEmpty()) {
                what.append("\n     ").append(tr("ade.recipe.ask.signOff", s.signOff()));
            }
            if (s.tools().set()) {
                what.append("\n     ").append(tools(s.tools()));
            }
        }
        if (!r.constraints().isEmpty()) {
            what.append("\n\n").append(tr("ade.recipe.ask.constraints", r.constraints()));
        }
        if (r.autonomy() != null) {
            what.append("\n\n").append(tr("ade.recipe.ask.autonomy", AdeObjectives.autonomyName(r.autonomy())));
        }
        what.append("\n\n").append(tr("ade.recipe.ask.once"));
        return new Confirm.Question(tr("ade.recipe.ask.title"), null, what.toString(), tr("ade.recipe.ask.action"));
    }

    /** Why {@code entry} cannot be used, as the composer's row says it. */
    static String problem(RecipeLoader.Entry entry) {
        return problem(entry.parsed().problem());
    }

    /** {@code p} in words; empty for none. */
    static String problem(Recipe.@Nullable Problem p) {
        return p == null ? "" : tr("ade.recipe.problem." + p.key(), p.args().toArray());
    }

    /** What checks stage {@code s}, in words: the developer approves the recipe by it, its tasks included (C4). */
    private static String checkedBy(Recipe.Stage s) {
        String target = s.target();
        return switch (s.evidence()) {
            case TEST ->
                tr("ade.recipe.ask.checkTests", s.check(), target.isEmpty() ? tr("ade.recipe.ask.allTests") : target);
            case BUILD ->
                tr("ade.recipe.ask.checkBuild", s.check(), target.isEmpty() ? tr("ade.recipe.ask.usualBuild") : target);
            case ANALYSIS -> tr("ade.recipe.ask.checkAnalysis", s.check(), target);
            case DIAGNOSTICS -> tr("ade.recipe.ask.checkDiagnostics", s.check());
            case ARTIFACT -> tr("ade.recipe.ask.checkArtifact", s.check(), target);
            case MANUAL, COVERAGE, REVIEW -> tr("ade.recipe.ask.check", s.check());
        };
    }
}
