package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.objective.Budget;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.Recipe;
import com.editora.objective.RecipeLoader;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The start screen's objective composer (docs/design/ade/gap-analysis.md §9, O2): an Objective chip that makes the
 * session start for an objective, its prompt the outcome; under the prompt, the acceptance criteria one per line and
 * the constraints; and an autonomy chip. Plan only is offered only for an agent known to have a plan mode, since
 * nothing else would hold it to planning. A Recipe chip offers the project's workflow recipes (O9): one chosen adds its
 * stages' criteria and constraints, and caps the autonomy. Made only while objectives are switched on, so a start screen
 * without them loads none of their classes. FX thread.
 */
final class AdeObjectiveComposer {

    /** What the composer asks of the window for recipes (O9). */
    interface Recipes {
        /** Reads {@code folder}'s recipes off the FX thread; {@code then} gets them on it. */
        void list(Path folder, Consumer<Listing> then);

        /**
         * Whether {@code entry} of {@code folder} may be used: its folder trusted, and this very file approved, asked
         * first when it is new or changed. FX thread.
         */
        boolean allow(Path folder, RecipeLoader.Entry entry);

        /**
         * Writes a starter recipe in {@code folder}'s {@link RecipeLoader#FOLDER} and opens it to be edited (C3: the
         * chip's row when the project has none). FX thread.
         */
        default void create(Path folder, Runnable then) {}
    }

    /** A folder's recipes as read, and whether it was trusted then. */
    record Listing(boolean trusted, List<RecipeLoader.Entry> entries) {

        static final Listing NONE = new Listing(false, List.of());

        Listing {
            entries = List.copyOf(entries);
        }
    }

    final ToggleButton toggle = new ToggleButton(tr("ade.objective.composer.toggle"));
    final MenuButton autonomyChip = new MenuButton();
    final MenuButton recipeChip = new MenuButton();
    /** What the objective's runs may spend, set before it starts (C3); none by default. */
    final Button budgetChip = new Button();

    final TextArea criteria = new TextArea();
    final TextField constraints = new TextField();
    /** Saves the objective typed as a draft, with no run until it is started (C2). */
    final Button saveDraft = new Button(tr("ade.objective.composer.saveDraft"));

    private final VBox fields = new VBox();

    private ObjectivePolicy.Autonomy autonomy = ObjectivePolicy.DEFAULT.autonomy();

    private final @Nullable Recipes recipes;

    /** The project the session starts in, whose recipes are offered; null while none is chosen. */
    private @Nullable Path folder;

    /** Its recipes as last read. */
    private Listing listing = Listing.NONE;

    /** The recipe chosen, as it was approved; null for none. */
    private Recipe.@Nullable Chosen recipe;

    /** Counts the readings asked for: an answer to an older one is dropped. */
    private int readings;

    /** The saved draft these fields were filled from, which Send starts (C2); empty for a new objective. */
    private String draftId = "";

    /** The budget's limits chosen with {@link #budgetChip}, nothing spent; {@link Budget#NONE} for none (C3). */
    private Budget limits = Budget.NONE;

    /** Asks for a budget's limits, {@code [turns, minutes, cost]}; empty when cancelled. A test replaces it (C3). */
    java.util.function.Function<Budget, java.util.Optional<double[]>> askBudget = b -> AdeObjectives.budgetDialog(
            budgetChip.getScene() == null ? null : budgetChip.getScene().getWindow(), b);

    /** Whether the agent chosen has a plan mode; null while not known. */
    private @Nullable Boolean planMode;

    /**
     * A composer whose fields start the session on Ctrl+Enter ({@code start}); {@code changed} runs when it is
     * switched on or off. {@code recipes} reads and allows the project's recipes; null offers none.
     */
    AdeObjectiveComposer(Runnable start, Runnable changed, @Nullable Recipes recipes) {
        this.recipes = recipes;
        toggle.getStyleClass().addAll("ade-start-chip", "ade-start-objective");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(toggle, tr("ade.objective.composer.toggle.tip"));
        toggle.setAccessibleHelp(tr("ade.objective.composer.toggle.tip"));
        autonomyChip.getStyleClass().addAll("ade-composer-chip", "ade-start-chip", "ade-start-autonomy");
        autonomyChip.setPopupSide(Side.BOTTOM);
        autonomyChip.setMinWidth(Region.USE_PREF_SIZE);
        autonomyChip.managedProperty().bind(autonomyChip.visibleProperty());
        recipeChip.getStyleClass().addAll("ade-composer-chip", "ade-start-chip", "ade-start-recipe");
        recipeChip.setPopupSide(Side.BOTTOM);
        recipeChip.setMinWidth(Region.USE_PREF_SIZE);
        recipeChip.managedProperty().bind(recipeChip.visibleProperty());
        recipeChip.setOnShowing(e -> read()); // read again as it opens: a file changed since is asked about again
        budgetChip.getStyleClass().addAll("ade-composer-chip", "ade-start-chip", "ade-start-budget");
        budgetChip.setMinWidth(Region.USE_PREF_SIZE);
        budgetChip.managedProperty().bind(budgetChip.visibleProperty());
        budgetChip.setOnAction(e -> askBudget.apply(limits).ifPresent(v -> {
            limits = Budget.NONE.limits((int) Math.round(v[0]), (int) Math.round(v[1]), v[2]);
            show();
        }));

        criteria.getStyleClass().addAll("ade-composer-input", "ade-objective-criteria-input");
        criteria.setWrapText(true);
        criteria.setPrefRowCount(3);
        criteria.setPromptText(tr("ade.objective.composer.criteria"));
        criteria.setAccessibleText(tr("ade.objective.dialog.criteria"));
        constraints.getStyleClass().add("ade-objective-constraints-input");
        constraints.setPromptText(tr("ade.objective.composer.constraints"));
        constraints.setAccessibleText(tr("ade.objective.dialog.constraints"));
        TextInputKeymap.installShared(criteria);
        TextInputKeymap.installShared(constraints);
        // Enter adds a criterion; Ctrl+Enter starts, as Enter does in the constraints' one line.
        criteria.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && e.isShortcutDown()) {
                e.consume();
                start.run();
            }
        });
        constraints.setOnAction(e -> start.run());
        fields.getStyleClass().add("ade-objective-fields");
        saveDraft.getStyleClass().add("ade-objective-save-draft");
        ControlNames.tip(saveDraft, tr("ade.objective.composer.saveDraft.tip"));
        fields.getChildren().addAll(criteria, constraints, saveDraft);
        UiZoom.spacing(fields, 4);
        fields.managedProperty().bind(fields.visibleProperty());

        toggle.selectedProperty().addListener((o, was, now) -> {
            show();
            read();
            changed.run();
        });
        show();
    }

    /** The fields that go under the prompt while it is on. */
    Node fields() {
        return fields;
    }

    /** Whether the session starts for an objective. */
    boolean on() {
        return toggle.isSelected();
    }

    /** The autonomy chosen. */
    ObjectivePolicy.Autonomy autonomy() {
        return autonomy;
    }

    /**
     * Chooses {@code value}; plan only falls back to collaborative for an agent known to have no plan mode, and the
     * recipe chosen caps it.
     */
    void autonomy(ObjectivePolicy.Autonomy value) {
        Recipe.Chosen r = recipe;
        ObjectivePolicy.Autonomy capped =
                r == null ? value : Recipe.cap(value, r.recipe().autonomy());
        autonomy = capped == ObjectivePolicy.Autonomy.PLAN_ONLY && Boolean.FALSE.equals(planMode)
                ? ObjectivePolicy.Autonomy.COLLABORATIVE
                : capped;
        show();
    }

    /** The recipe chosen; null for none. */
    Recipe.@Nullable Chosen recipe() {
        return recipe;
    }

    /** The project chosen is {@code value}: its recipes are offered, and one chosen in another goes. */
    void folder(@Nullable Path value) {
        if (Objects.equals(folder, value)) {
            return;
        }
        folder = value;
        recipe = null;
        listing = Listing.NONE;
        show();
        read();
    }

    /** Reads the project's recipes again, while the composer is on. */
    void read() {
        Recipes r = recipes;
        Path f = folder;
        if (r == null || f == null || !toggle.isSelected()) {
            return;
        }
        int reading = ++readings;
        r.list(f, l -> {
            if (reading == readings && f.equals(folder)) {
                listed(l);
            }
        });
    }

    /**
     * The project's recipes were read: the one chosen stays only while its file is there, trusted and as approved; one
     * changed since is asked about again when chosen again.
     */
    void listed(Listing value) {
        listing = value;
        Recipe.Chosen r = recipe;
        if (r != null
                && !(value.trusted()
                        && value.entries().stream()
                                .anyMatch(e -> e.file().equals(r.file())
                                        && e.fingerprint().equals(r.fingerprint())
                                        && e.recipe() != null))) {
            recipe = null;
        }
        show();
    }

    /** Chooses {@code entry} (null: no recipe), once the window allows it. */
    private void choose(RecipeLoader.@Nullable Entry entry) {
        Recipes r = recipes;
        Path f = folder;
        if (entry == null) {
            recipe = null;
        } else if (r != null && f != null && entry.chosen() != null && r.allow(f, entry)) {
            recipe = entry.chosen();
        }
        autonomy(autonomy);
    }

    /** The objective typed, its outcome {@code outcome} (the prompt). */
    AdeObjectives.Draft draft(String outcome) {
        return new AdeObjectives.Draft(
                outcome.strip(),
                List.of(criteria.getText().split("\\R")),
                constraints.getText().strip(),
                autonomy,
                recipe,
                draftId,
                limits);
    }

    /** The budget's limits chosen (C3; tests). */
    Budget limits() {
        return limits;
    }

    /**
     * Fills the fields from draft {@code o} (C2), switched on: Send starts it. Its criteria and constraints are the
     * stored ones, a recipe's included, so no recipe is chosen again.
     */
    void fill(com.editora.objective.Objective o) {
        toggle.setSelected(true);
        recipe = null;
        criteria.setText(String.join(
                "\n",
                o.criteria().stream().map(com.editora.objective.Criterion::text).toList()));
        constraints.setText(o.constraints());
        autonomy(o.policy().autonomy());
        Budget b = o.budget();
        limits = Budget.NONE.limits(b.maxTurns(), b.maxMinutes(), b.maxCost());
        draftId = o.id();
        show();
    }

    /** The draft the fields were filled from (C2); empty for none. */
    String draftId() {
        return draftId;
    }

    /** After a start: the next objective's fields start empty, the toggle and the autonomy as they were. */
    void cleared() {
        criteria.clear();
        constraints.clear();
        draftId = "";
        limits = Budget.NONE; // a budget is the objective's own, not the next one's
        show();
        read(); // the recipe chosen stays, as the autonomy does, while its file is as approved
    }

    /** The agent chosen offers {@code modes} (empty: not known yet): whether Plan only can be offered. */
    void modes(List<AcpJson.ModeInfo> modes) {
        planMode = modes.isEmpty() ? null : modes.stream().anyMatch(AdePlanApproval::isPlanMode);
        autonomy(autonomy);
    }

    private void show() {
        boolean now = toggle.isSelected();
        fields.setVisible(now);
        autonomyChip.setVisible(now);
        toggle.setAccessibleText(tr(now ? "ade.objective.composer.toggle.on" : "ade.objective.composer.toggle"));
        autonomyChip.setText(AdeObjectives.autonomyName(autonomy));
        String hint = AdeObjectives.autonomyHint(autonomy);
        ControlNames.tip(autonomyChip, hint);
        autonomyChip.setAccessibleText(
                tr("ade.objective.composer.autonomy.accessible", AdeObjectives.autonomyName(autonomy)));
        autonomyChip.setAccessibleHelp(hint);
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        for (ObjectivePolicy.Autonomy a : ObjectivePolicy.Autonomy.values()) {
            boolean unheld = a == ObjectivePolicy.Autonomy.PLAN_ONLY && Boolean.FALSE.equals(planMode);
            RadioMenuItem row = new RadioMenuItem(
                    unheld
                            ? tr("ade.objective.autonomy.noPlanMode", AdeObjectives.autonomyName(a))
                            : AdeObjectives.autonomyName(a));
            row.setToggleGroup(group);
            row.setSelected(a == autonomy);
            RowReasons.because(row, unheld ? "ade.objective.refused.noPlanMode" : null);
            Recipe.Chosen chosen = recipe;
            ObjectivePolicy.Autonomy most =
                    chosen == null ? null : chosen.recipe().autonomy();
            if (!unheld && chosen != null && most != null && Recipe.cap(a, most) != a) {
                RowReasons.set(row, tr("ade.recipe.capped", chosen.recipe().name(), AdeObjectives.autonomyName(most)));
            }
            row.setOnAction(e -> autonomy(a));
            rows.add(row);
        }
        autonomyChip.getItems().setAll(rows);
        showRecipes(now);
        showBudget(now);
    }

    /** The Budget chip (C3): its limits in short once some are set. */
    private void showBudget(boolean on) {
        budgetChip.setVisible(on);
        List<String> parts = new ArrayList<>();
        if (limits.maxTurns() > 0) {
            parts.add(tr("ade.objective.budget.chip.turns", limits.maxTurns()));
        }
        if (limits.maxMinutes() > 0) {
            parts.add(tr("ade.objective.budget.chip.minutes", limits.maxMinutes()));
        }
        if (limits.maxCost() > 0) {
            parts.add(AdeObjectiveCard.money(limits.maxCost()));
        }
        String set = String.join(" · ", parts);
        budgetChip.setText(set.isEmpty() ? tr("ade.objective.budget.chip") : tr("ade.objective.budget.chipSet", set));
        budgetChip.getStyleClass().remove("ade-start-budget-set");
        if (!set.isEmpty()) {
            budgetChip.getStyleClass().add("ade-start-budget-set"); // set: drawn as a chosen chip is
        }
        ControlNames.tip(budgetChip, tr("ade.objective.budget.chip.tip"));
        budgetChip.setAccessibleText(
                set.isEmpty() ? tr("ade.objective.budget.chip") : tr("ade.objective.budget.chipSet", set));
        budgetChip.setAccessibleHelp(tr("ade.objective.budget.chip.tip"));
    }

    /**
     * The Recipe chip, shown whenever the composer is on (C3): the project's recipes, or a row that creates one when it
     * has none.
     */
    private void showRecipes(boolean on) {
        Recipe.Chosen chosen = recipe;
        recipeChip.setVisible(on && recipes != null);
        String name = chosen == null ? tr("ade.recipe.none") : chosen.recipe().name();
        recipeChip.setText(chosen == null ? tr("ade.recipe.chip") : tr("ade.recipe.chipChosen", name));
        ControlNames.tip(recipeChip, tr("ade.recipe.chip.tip", RecipeLoader.FOLDER));
        recipeChip.setAccessibleText(tr("ade.recipe.accessible", name));
        recipeChip.setAccessibleHelp(tr("ade.recipe.chip.tip", RecipeLoader.FOLDER));
        ToggleGroup group = new ToggleGroup();
        List<MenuItem> rows = new ArrayList<>();
        RadioMenuItem none = new RadioMenuItem(tr("ade.recipe.none"));
        none.setToggleGroup(group);
        none.setSelected(chosen == null);
        none.setOnAction(e -> choose(null));
        rows.add(none);
        for (RecipeLoader.Entry entry : listing.entries()) {
            Recipe r = entry.recipe();
            RadioMenuItem row =
                    new RadioMenuItem(r == null ? entry.file() : tr("ade.recipe.row", r.name(), entry.file()));
            row.setToggleGroup(group);
            row.setSelected(chosen != null && chosen.file().equals(entry.file()));
            row.getProperties().put("editora.recipe.file", entry.file());
            String reason =
                    !listing.trusted() ? tr("ade.recipe.untrusted") : r == null ? AdeRecipes.problem(entry) : null;
            RowReasons.set(row, reason);
            row.setOnAction(e -> choose(entry));
            rows.add(row);
        }
        Recipes r = recipes;
        Path f = folder;
        if (listing.entries().isEmpty() && r != null) {
            MenuItem create = new MenuItem(tr("ade.recipe.createOne"));
            create.getProperties().put("editora.recipe.create", Boolean.TRUE);
            RowReasons.set(create, f == null ? tr("ade.recipe.createOne.noFolder") : null);
            create.setOnAction(e -> {
                if (f != null) {
                    r.create(f, this::read);
                }
            });
            rows.add(create);
        }
        recipeChip.getItems().setAll(rows);
    }
}
