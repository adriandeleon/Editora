package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.config.TrustStore;
import com.editora.objective.Criterion;
import com.editora.objective.Recipe;
import com.editora.objective.RecipeApprovals;
import com.editora.objective.RecipeLoader;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The composer's workflow recipes (O9, docs/design/ade/objectives.md): a project's {@code .editora/workflows/} read
 * off the FX thread, and the question before a recipe is first used or after it changed, which shows every word it
 * would add to the objective and the agent's prompt. Trust alone uses nothing, and a folder not trusted offers none.
 */
final class AdeRecipes implements AdeObjectiveComposer.Recipes {

    private final RecipeApprovals approvals;
    private final Supplier<@Nullable Window> window;

    AdeRecipes(RecipeApprovals approvals, Supplier<@Nullable Window> window) {
        this.approvals = approvals;
        this.window = window;
    }

    @Override
    public void list(Path folder, Consumer<AdeObjectiveComposer.Listing> then) {
        Thread.ofVirtual().name("recipes-list").start(() -> {
            boolean trusted = TrustStore.trustedNow(folder);
            List<RecipeLoader.Entry> entries = RecipeLoader.list(folder);
            if (!entries.isEmpty()) {
                approvals.approved(folder, entries.getFirst().file()); // read the approvals here, not on the FX thread
            }
            Platform.runLater(() -> then.accept(new AdeObjectiveComposer.Listing(trusted, entries)));
        });
    }

    @Override
    public boolean allow(Path folder, RecipeLoader.Entry entry) {
        Recipe.Chosen chosen = entry.chosen();
        if (chosen == null) {
            return false;
        }
        String approved = approvals.approved(folder, entry.file());
        return switch (RecipeLoader.gate(TrustStore.trustedNow(folder), approved, entry.fingerprint())) {
            case USE -> true;
            case UNTRUSTED -> false;
            case ASK -> {
                Path name = folder.getFileName();
                if (!Confirm.ask(
                        window.get(),
                        question(name == null ? folder.toString() : name.toString(), chosen, approved != null),
                        560)) {
                    yield false;
                }
                approvals.approve(folder, entry.file(), entry.fingerprint());
                yield true;
            }
        };
    }

    /**
     * The question before {@code chosen} of project {@code project} is used for the first time, or after it changed
     * ({@code changed}): its every word that goes to the objective and the agent. Pure.
     */
    static Confirm.Question question(String project, Recipe.Chosen chosen, boolean changed) {
        Recipe r = chosen.recipe();
        String file = RecipeLoader.FOLDER + "/" + chosen.file();
        StringBuilder what = new StringBuilder();
        what.append(tr(changed ? "ade.recipe.ask.changed" : "ade.recipe.ask.new", project, file));
        what.append("\n\n").append(r.name());
        if (!r.description().isEmpty()) {
            what.append("\n").append(r.description());
        }
        what.append("\n\n").append(tr("ade.recipe.ask.stages"));
        int n = 0;
        for (Recipe.Stage s : r.stages()) {
            what.append("\n  ").append(++n).append(". ").append(s.title());
            if (!s.check().isEmpty()) {
                what.append("\n     ")
                        .append(
                                s.evidence() == Criterion.Kind.TEST
                                        ? tr(
                                                "ade.recipe.ask.checkTests",
                                                s.check(),
                                                s.tests().isEmpty() ? tr("ade.recipe.ask.allTests") : s.tests())
                                        : tr("ade.recipe.ask.check", s.check()));
            }
            if (!s.signOff().isEmpty()) {
                what.append("\n     ").append(tr("ade.recipe.ask.signOff", s.signOff()));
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
        Recipe.Problem p = entry.parsed().problem();
        if (p == null) {
            return "";
        }
        return tr("ade.recipe.problem." + p.key(), p.args().toArray());
    }
}
