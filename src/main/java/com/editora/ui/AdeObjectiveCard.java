package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Budget;
import com.editora.objective.Criterion;
import com.editora.objective.Decision;
import com.editora.objective.Evidence;
import com.editora.objective.EvidenceRules;
import com.editora.objective.FailBefore;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.Plan;
import com.editora.objective.PlanStep;
import com.editora.objective.Role;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The objective a chat works on, over its transcript (docs/design/ade/gap-analysis.md §8): one line with the outcome,
 * the state and how many criteria are met, and, opened, the criteria to mark, the latest events and the developer's
 * actions. One per side of the ADE's middle column; {@link #show} updates it in place, so a click on a criterion keeps
 * its focus. The state is said in words beside its colour. FX thread.
 */
final class AdeObjectiveCard extends VBox {

    static final String STYLE = "ade-objective";

    /** Events listed when the card is open. */
    static final int RECENT = 8;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final AdeObjectives objectives;
    private final Label outcome = new Label();
    private final Label state = new Label();
    private final Label count = new Label();
    private final Button toggle = new Button();
    private final VBox details = new VBox();

    /** The most of the window's height the opened details take before they scroll. */
    static final double DETAILS_SHARE = 0.45;

    /** The open decisions over the details: what {@link #detailsScroll} scrolls. */
    private final VBox body = new VBox();

    /**
     * The open decisions and the details, scrolled past {@link #DETAILS_SHARE} of the window's height together: a
     * decision outside it pushed the card past a small window, the menu bar and this card's toggle off it.
     */
    private final javafx.scene.control.ScrollPane detailsScroll = new javafx.scene.control.ScrollPane(body);

    private final VBox criteria = new VBox();
    private final VBox events = new VBox();

    /** The newest evidence, newest first (O4). */
    private final VBox evidence = new VBox();

    private final Label evidenceHeading = new Label(tr("ade.objective.evidence.heading"));

    /** Evidence rows listed when the card is open. */
    static final int RECENT_EVIDENCE = 5;

    private final HBox actions;
    private final Button accept = new Button(tr("ade.objective.accept"));
    private final Button edit = new Button(tr("ade.objective.edit"));
    private final Button cancel = new Button(tr("ade.objective.cancel"));
    private final Button giveUp = new Button(tr("ade.objective.giveUp"));

    private @Nullable Objective shown;

    /** How much the agent decides alone, and the constraints when there are some (O2). */
    private final Label policy = new Label();

    /** The open decisions its agents asked (O3): shown whether the card is open or not while one waits. */
    private final VBox decisions = new VBox();

    /** The decisions {@link #decisions} shows, to fill it again only when they change (a typed answer keeps). */
    private java.util.List<Decision> decisionsShown = java.util.List.of();

    /** The plan's heading: its revision and how many steps are done (O6). */
    private final Label planHeading = new Label();

    /** The plan's steps, in its order, and what its last revision changed when it changed the scope (O6). */
    private final VBox plan = new VBox();

    /** The objective's views, each the pane that shows it (O7). */
    private final AdeObjectiveWorkspace workspace;

    /** The recipe it started with and its stages, each marked once its criteria are met (O9). */
    private final VBox recipe = new VBox();

    /** Its roles, each a link to its run, and its budget, what it may spend and what its runs spent (O10). */
    private final VBox roles = new VBox();

    private final Label budget = new Label();

    /** Adds a tester or a reviewer, each with the lead's model or another its agent offers (O10). */
    private final MenuButton addRole = new MenuButton(tr("ade.objective.role.add"));

    private final Button budgetButton = new Button(tr("ade.objective.budget.edit"));

    /** The changes to review, by step or criterion (O8). */
    private final AdeObjectiveReview review;

    /** Whether the details were open when last shown: opening them reads the review's files again (O8). */
    private boolean shownOpen;

    /** What {@link AdeObjectives#failBeforeState} said when the criteria were last filled (O5). */
    private String failBeforeShown = "";

    AdeObjectiveCard(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add(STYLE);
        setAccessibleRole(AccessibleRole.TEXT);
        Label glyph = new Label("◎");
        glyph.getStyleClass().add("ade-objective-glyph");
        Label label = new Label(tr("ade.objective.label"));
        label.getStyleClass().add("ade-objective-label");
        outcome.getStyleClass().add("ade-objective-outcome");
        outcome.setMinWidth(0);
        HBox.setHgrow(outcome, Priority.ALWAYS);
        outcome.setMaxWidth(Double.MAX_VALUE);
        state.getStyleClass().add("ade-objective-state");
        state.setMinWidth(Region.USE_PREF_SIZE);
        count.getStyleClass().add("ade-objective-count");
        count.setMinWidth(Region.USE_PREF_SIZE);
        toggle.getStyleClass().addAll("flat", "ade-objective-toggle");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(toggle, tr("ade.objective.details"));
        toggle.setAccessibleText(tr("ade.objective.details"));
        toggle.setOnAction(e -> {
            Objective o = shown;
            if (o != null) {
                objectives.setExpanded(o.id(), !objectives.expanded(o.id()));
            }
        });
        HBox line = UiZoom.spacing(new HBox(glyph, label, outcome, state, count, toggle), 8);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("ade-objective-line");

        for (Button b : List.of(accept, edit, cancel, giveUp)) {
            b.getStyleClass().add("ade-objective-action");
        }
        accept.getStyleClass().add("accent");
        accept.setOnAction(e -> act(objectives::accept));
        edit.setOnAction(e -> act(objectives::edit));
        cancel.setOnAction(e -> act(o -> objectives.send(o, new ObjectiveCommand.Cancel())));
        giveUp.setOnAction(e -> act(o -> objectives.send(o, new ObjectiveCommand.GiveUp())));
        addRole.getStyleClass().add("ade-objective-action");
        budgetButton.getStyleClass().add("ade-objective-action");
        ControlNames.tip(addRole, tr("ade.objective.role.add.tip"));
        ControlNames.tip(budgetButton, tr("ade.objective.budget.tip"));
        addRole.setOnShowing(e -> act(this::fillAddRole));
        budgetButton.setOnAction(e -> act(objectives::editBudget));
        actions = UiZoom.spacing(new HBox(accept, edit, cancel, giveUp, addRole, budgetButton), 6);
        actions.setAlignment(Pos.CENTER_LEFT);
        Label recent = new Label(tr("ade.objective.recent"));
        recent.getStyleClass().add("ade-objective-heading");
        criteria.getStyleClass().add("ade-objective-criteria");
        events.getStyleClass().add("ade-objective-events");
        policy.getStyleClass().add("ade-objective-policy");
        policy.setWrapText(true);
        evidenceHeading.getStyleClass().add("ade-objective-heading");
        evidence.getStyleClass().add("ade-objective-evidence");
        planHeading.getStyleClass().add("ade-objective-heading");
        plan.getStyleClass().add("ade-objective-plan");
        recipe.getStyleClass().add("ade-objective-recipe");
        recipe.managedProperty().bind(recipe.visibleProperty());
        roles.getStyleClass().add("ade-objective-roles");
        roles.managedProperty().bind(roles.visibleProperty());
        UiZoom.spacing(roles, 2);
        budget.getStyleClass().add("ade-objective-budget");
        budget.setWrapText(true);
        budget.managedProperty().bind(budget.visibleProperty());
        UiZoom.spacing(recipe, 2);
        UiZoom.spacing(plan, 2);
        workspace = new AdeObjectiveWorkspace(v -> act(o -> objectives.showView(o, v)));
        review = new AdeObjectiveReview(objectives);
        details.getChildren()
                .addAll(
                        workspace,
                        policy,
                        budget,
                        recipe,
                        roles,
                        criteria,
                        planHeading,
                        plan,
                        review,
                        evidenceHeading,
                        evidence,
                        actions,
                        recent,
                        events);
        details.getStyleClass().add("ade-objective-details");
        UiZoom.spacing(details, 6);
        decisions.getStyleClass().add("ade-objective-decisions");
        UiZoom.spacing(decisions, 8);
        // Opened, the details scroll past a part of the window's height (a long plan, the review's groups, O8), and
        // a waiting decision with them: the card sits over the session, and a taller one would push the window's
        // content past its edges.
        detailsScroll.getStyleClass().addAll("ade-objective-details-scroll", "edge-to-edge");
        detailsScroll.setFitToWidth(true);
        detailsScroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        sceneProperty().addListener((o, was, scene) -> {
            detailsScroll.maxHeightProperty().unbind();
            if (scene != null) {
                detailsScroll.maxHeightProperty().bind(scene.heightProperty().multiply(DETAILS_SHARE));
            }
        });
        body.getChildren().addAll(decisions, details);
        getChildren().addAll(line, detailsScroll);
    }

    private void act(java.util.function.Consumer<Objective> action) {
        Objective o = shown;
        if (o != null) {
            action.accept(o);
        }
    }

    /** The objective last shown (tests). */
    @Nullable
    Objective shown() {
        return shown;
    }

    /** Shows {@code o}, in place. */
    void show(Objective o) {
        Objective was = shown;
        shown = o;
        outcome.setText(o.outcome());
        ControlNames.tip(outcome, o.outcome());
        String stateText = stateText(o);
        state.setText(stateText);
        state.getStyleClass().removeIf(c -> c.startsWith("objective-"));
        state.getStyleClass()
                .add("objective-" + o.state().name().toLowerCase(Locale.ROOT).replace('_', '-'));
        if (o.state() == ObjectiveState.WAITING_FOR_DECISION || o.state() == ObjectiveState.PAUSED) {
            state.getStyleClass().add("objective-needs-you"); // it waits on the developer: amber
        }
        count.setText(
                o.criteria().isEmpty()
                        ? ""
                        : tr(
                                "ade.objective.criteria",
                                o.metCount(),
                                o.criteria().size()));
        count.setVisible(!o.criteria().isEmpty());
        count.setManaged(!o.criteria().isEmpty());
        setAccessibleText(tr("ade.objective.label") + ": " + o.outcome() + ", " + stateText);
        String autonomy = AdeObjectives.autonomyName(o.policy().autonomy());
        policy.setText(
                o.constraints().isEmpty()
                        ? tr("ade.objective.policy", autonomy)
                        : tr("ade.objective.policyConstrained", autonomy, o.constraints()));
        ControlNames.tip(policy, AdeObjectives.autonomyHint(o.policy().autonomy()));
        fillRecipe(o);
        fillRoles(o);
        fillBudget(o);
        boolean open = objectives.expanded(o.id());
        workspace.show(o);
        toggle.setText(open ? "▾" : "▸");
        details.setVisible(open);
        details.setManaged(open);
        boolean ended = o.state().terminal();
        actions.setVisible(!ended);
        actions.setManaged(!ended);
        boolean busy = ObjectiveTransitions.busy(o);
        accept.setDisable(busy || !o.pendingDecisions().isEmpty()); // refused while a decision waits (O3)
        cancel.setDisable(busy);
        giveUp.setDisable(busy);
        String noRole = objectives.roleRefusal(o);
        addRole.setDisable(noRole != null);
        ControlNames.tip(addRole, tr(noRole == null ? "ade.objective.role.add.tip" : noRole));
        String failBefore = objectives.failBeforeState(o); // O5: its base kept, its runs on it going
        if (was == null
                || !was.id().equals(o.id())
                || !was.criteria().equals(o.criteria())
                || !was.evidence().equals(o.evidence())
                || !failBefore.equals(failBeforeShown)
                || was.state().terminal() != ended) {
            failBeforeShown = failBefore;
            fillCriteria(o, ended);
            fillEvidence(o);
        }
        if (was == null
                || !was.id().equals(o.id())
                || !was.plan().equals(o.plan())
                || !was.criteria().equals(o.criteria())) {
            fillPlan(o);
        }
        if (was == null
                || !was.id().equals(o.id())
                || !was.review().equals(o.review())
                || !was.plan().equals(o.plan())
                || !was.criteria().equals(o.criteria())
                || was.state().terminal() != ended) {
            review.show(o);
        } else if (open && !shownOpen) {
            review.refresh(); // opened: files may have changed by hand since
        }
        shownOpen = open;
        showDecisions(o, open, ended);
        if (open && (was == null || was.seq() != o.seq() || events.getChildren().isEmpty())) {
            objectives.events(o.id(), list -> {
                if (shown != null && shown.id().equals(o.id())) {
                    fillEvents(list);
                }
            });
        }
    }

    /** The open decisions (O3): a pending one always, a deferred one with the details; none once it has ended. */
    private void showDecisions(Objective o, boolean open, boolean ended) {
        java.util.List<Decision> list = ended
                ? java.util.List.of()
                : o.decisions().stream()
                        .filter(d -> d.pending() || (open && d.open()))
                        .toList();
        if (!list.equals(decisionsShown) || !o.id().equals(decisionsOf)) {
            decisionsShown = list;
            decisionsOf = o.id();
            decisions.getChildren().clear();
            for (Decision d : list) {
                decisions
                        .getChildren()
                        .add(new AdeObjectiveDecision(
                                d,
                                (status, text) -> act(now -> now.decision(d.id())
                                        .ifPresent(current -> objectives.answer(now, current, status, text)))));
            }
        }
        decisions.setVisible(!list.isEmpty());
        decisions.setManaged(!list.isEmpty());
        detailsScroll.setVisible(open || !list.isEmpty());
        detailsScroll.setManaged(open || !list.isEmpty());
    }

    /** The objective whose decisions {@link #decisions} shows. */
    private @org.jspecify.annotations.Nullable String decisionsOf;

    /**
     * Puts the keyboard where {@code focus} says (O7: Mission Control and a notification's link): a decision's answer,
     * Accept when it can be pressed, else the card's details toggle.
     */
    void focus(AdeObjectives.Focus focus, String decisionId) {
        if (focus == AdeObjectives.Focus.DECISION) {
            for (AdeObjectiveDecision d : decisionViews()) {
                if (d.decisionId.equals(decisionId)) {
                    d.focusAnswer();
                    return;
                }
            }
        }
        if (focus == AdeObjectives.Focus.REVIEW && accept.isVisible() && !accept.isDisabled()) {
            accept.requestFocus();
            return;
        }
        toggle.requestFocus();
    }

    /** The opened details' height on screen (tests). */
    double detailsHeight() {
        return detailsScroll.getHeight();
    }

    /** The roles' lines: the heading, then a line per role (tests). */
    List<String> roleLines() {
        return roles.getChildren().stream()
                .map(n -> n instanceof Labeled l ? l.getText() : "")
                .toList();
    }

    /** The budget's line; empty when it has no limit (tests). */
    String budgetText() {
        return budget.isVisible() ? budget.getText() : "";
    }

    /** The Add Role menu (tests). */
    MenuButton addRoleMenu() {
        return addRole;
    }

    /** Shows {@code o}'s roles, if it has any: a heading, then each role, a link that shows its run. */
    private void fillRoles(Objective o) {
        roles.setVisible(!o.roles().isEmpty());
        if (o.roles().isEmpty()) {
            roles.getChildren().clear();
            return;
        }
        Label heading = new Label(tr("ade.objective.roles"));
        heading.getStyleClass().add("ade-objective-heading");
        List<javafx.scene.Node> rows = new ArrayList<>();
        rows.add(heading);
        List<com.editora.agent.AcpJson.ModelInfo> offered = objectives.roleModels(o);
        for (Role r : o.roles()) {
            String model = r.model().isEmpty() ? tr("ade.objective.role.agentModel") : modelName(offered, r.model());
            javafx.scene.control.Hyperlink row =
                    new javafx.scene.control.Hyperlink(tr("ade.objective.role.row", roleName(r.kind()), model));
            row.getStyleClass().add("ade-objective-role");
            ControlNames.tip(row, tr("ade.objective.role.tip." + r.kind().key()));
            row.setOnAction(e -> objectives.showRun(r.runId()));
            rows.add(row);
        }
        roles.getChildren().setAll(rows);
    }

    /** Role {@code kind}'s name. */
    static String roleName(Role.Kind kind) {
        return tr("ade.objective.role.kind." + kind.key());
    }

    /** Shows {@code o}'s budget when it has a limit: what was spent of each, and that it is spent when it is. */
    private void fillBudget(Objective o) {
        Budget b = o.budget();
        budget.setVisible(b.limited());
        if (!b.limited()) {
            return;
        }
        List<String> parts = new ArrayList<>();
        if (b.maxTurns() > 0) {
            parts.add(tr("ade.objective.budget.part.turns", b.turns(), b.maxTurns()));
        }
        if (b.maxMinutes() > 0) {
            parts.add(tr("ade.objective.budget.part.minutes", b.workedMs() / 60_000, b.maxMinutes()));
        }
        if (b.maxCost() > 0) {
            parts.add(tr("ade.objective.budget.part.cost", money(b.cost()), money(b.maxCost())));
        }
        String spent = String.join(" · ", parts);
        String over = b.overrun();
        budget.setText(
                over == null
                        ? tr("ade.objective.budget.line", spent)
                        : tr("ade.objective.budget.spentLine", AdeObjectives.limitName(over), spent));
        budget.getStyleClass().remove("objective-needs-you");
        if (over != null) {
            budget.getStyleClass().add("objective-needs-you");
        }
    }

    /** {@code amount} in US dollars, as the agents report it. */
    static String money(double amount) {
        return String.format(Locale.ROOT, "$%.2f", amount);
    }

    /** The Add Role menu's rows, read as it opens: per role, the lead's model, then each other its agent offers. */
    private void fillAddRole(Objective o) {
        String leadModel = objectives.leadModel(o);
        List<com.editora.agent.AcpJson.ModelInfo> models = objectives.roleModels(o);
        List<javafx.scene.control.MenuItem> items = new ArrayList<>();
        for (Role.Kind kind : Role.Kind.values()) {
            javafx.scene.control.Menu menu = new javafx.scene.control.Menu(roleName(kind));
            javafx.scene.control.MenuItem same = new javafx.scene.control.MenuItem(
                    leadModel.isEmpty()
                            ? tr("ade.objective.role.sameModel")
                            : tr("ade.objective.role.sameModelNamed", modelName(models, leadModel)));
            same.setOnAction(e -> act(x -> objectives.addRole(x, kind, null)));
            menu.getItems().add(same);
            for (com.editora.agent.AcpJson.ModelInfo m : models) {
                if (m.modelId().equals(leadModel)) {
                    continue;
                }
                javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(m.name());
                item.getProperties().put("editora.model", m.modelId());
                item.setOnAction(e -> act(x -> objectives.addRole(x, kind, m.modelId())));
                menu.getItems().add(item);
            }
            items.add(menu);
        }
        addRole.getItems().setAll(items);
    }

    /** Model {@code id}'s name among {@code models}; the id itself when it is not there (its agent not live). */
    private static String modelName(List<com.editora.agent.AcpJson.ModelInfo> models, String id) {
        return models.stream()
                .filter(m -> m.modelId().equals(id) && !m.name().isBlank())
                .map(com.editora.agent.AcpJson.ModelInfo::name)
                .findFirst()
                .orElse(id);
    }

    /** The recipe's lines: its heading, then a line per stage (tests). */
    List<String> recipeLines() {
        return recipe.getChildren().stream()
                .map(n -> n instanceof Label l ? l.getText() : "")
                .toList();
    }

    /** Shows {@code o}'s recipe, if it has one: its name and how many stages are met, then each stage. */
    private void fillRecipe(Objective o) {
        com.editora.objective.RecipeUse use = o.recipe();
        recipe.setVisible(use.exists());
        if (!use.exists()) {
            recipe.getChildren().clear();
            return;
        }
        List<com.editora.objective.RecipeUse.Stage> checked =
                use.stages().stream().filter(s -> !s.criteria().isEmpty()).toList();
        long met = checked.stream().filter(s -> s.met(o)).count();
        Label heading = new Label(tr("ade.objective.recipe", use.name(), met, checked.size()));
        heading.getStyleClass().add("ade-objective-heading");
        heading.setWrapText(true);
        ControlNames.tip(
                heading, tr("ade.objective.recipe.tip", com.editora.objective.RecipeLoader.FOLDER + "/" + use.file()));
        List<javafx.scene.Node> rows = new ArrayList<>();
        rows.add(heading);
        int n = 0;
        for (com.editora.objective.RecipeUse.Stage s : use.stages()) {
            n++;
            boolean free = s.criteria().isEmpty();
            boolean done = !free && s.met(o);
            Label row = new Label((free ? "·" : done ? "✓" : "○") + "  " + n + ". " + s.title());
            row.getStyleClass().addAll("ade-objective-stage", done ? "stage-met" : free ? "stage-free" : "stage-open");
            row.setWrapText(true);
            row.setMinHeight(Region.USE_PREF_SIZE);
            List<String> what = new ArrayList<>();
            if (!s.check().isEmpty()) {
                what.add(tr("ade.objective.recipe.check", s.check()));
            }
            if (!s.signOff().isEmpty()) {
                what.add(tr("ade.objective.recipe.signOff", s.signOff()));
            }
            String state = tr(
                    free
                            ? "ade.objective.recipe.free"
                            : done ? "ade.objective.recipe.met" : "ade.objective.recipe.open");
            row.setAccessibleText(
                    n + ". " + s.title() + ", " + state + (what.isEmpty() ? "" : ", " + String.join(", ", what)));
            if (!what.isEmpty()) {
                ControlNames.tip(row, String.join("\n", what));
            }
            rows.add(row);
        }
        recipe.getChildren().setAll(rows);
    }

    /** The review section (tests). */
    AdeObjectiveReview review() {
        return review;
    }

    /** The views' bar (tests). */
    AdeObjectiveWorkspace workspace() {
        return workspace;
    }

    /** Accept (tests). */
    Button acceptButton() {
        return accept;
    }

    /** The details toggle (tests). */
    Button detailsToggle() {
        return toggle;
    }

    /** The decision views shown (tests). */
    java.util.List<AdeObjectiveDecision> decisionViews() {
        return decisions.getChildren().stream()
                .map(AdeObjectiveDecision.class::cast)
                .toList();
    }

    /** The plan's steps (O6): none shown until its agent sends one. */
    private void fillPlan(Objective o) {
        plan.getChildren().clear();
        Plan p = o.plan();
        boolean any = p.exists();
        planHeading.setVisible(any);
        planHeading.setManaged(any);
        plan.setVisible(any);
        plan.setManaged(any);
        if (!any) {
            return;
        }
        List<PlanStep> live = p.live();
        planHeading.setText(tr("ade.objective.plan.heading", p.revision(), Plan.doneCount(o), live.size()));
        Plan.Change change = p.change();
        if (change != null && change.material() && change.revision() == p.revision()) {
            Label scope =
                    new Label(tr("ade.objective.plan.scope", change.revision(), change.added(), change.dropped()));
            scope.setWrapText(true);
            scope.getStyleClass().addAll("ade-objective-plan-scope", "plan-scope-warn");
            plan.getChildren().add(scope);
        }
        for (PlanStep step : live) {
            plan.getChildren().add(stepRow(o, step));
        }
    }

    /** One step: its mark, id and text, and under it what it waits for and what checks it. */
    static VBox stepRow(Objective o, PlanStep step) {
        boolean done = Plan.verified(step, o);
        boolean claimed = Plan.claimed(step, o);
        String mark = done ? "✓" : step.status() == PlanStep.Status.IN_PROGRESS ? "▸" : "○";
        Label text = new Label(mark + "  " + step.id() + "  " + step.text());
        text.setWrapText(true);
        text.getStyleClass().add("ade-objective-step");
        if (done) {
            text.getStyleClass().add("step-done");
        }
        VBox row = new VBox(text);
        row.getStyleClass().add("ade-objective-step-row");
        List<String> notes = new java.util.ArrayList<>();
        if (!step.dependsOn().isEmpty()) {
            notes.add(tr("ade.objective.plan.after", String.join(", ", step.dependsOn())));
        }
        if (claimed) {
            notes.add(tr("ade.objective.plan.claimed", step.criterion()));
        } else if (!step.criterion().isEmpty()) {
            notes.add(tr("ade.objective.plan.checks", step.criterion()));
        }
        if (!notes.isEmpty()) {
            Label under = new Label(String.join(" · ", notes));
            under.setWrapText(true);
            under.getStyleClass().add("ade-objective-step-note");
            if (claimed) {
                under.getStyleClass().add("step-claimed-warn");
            }
            row.getChildren().add(under);
        }
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(step.id() + ", " + step.text() + ", "
                + tr("ade.objective.plan.status."
                        + (claimed ? "CLAIMED" : step.status().name()))
                + (notes.isEmpty() ? "" : ", " + String.join(", ", notes)));
        return row;
    }

    /** The plan's step rows shown (tests). */
    List<VBox> stepRows() {
        return plan.getChildren().stream()
                .filter(VBox.class::isInstance)
                .map(VBox.class::cast)
                .toList();
    }

    /** The plan's heading as shown, "" when hidden (tests). */
    String planHeadingText() {
        return planHeading.isVisible() ? planHeading.getText() : "";
    }

    private void fillCriteria(Objective o, boolean ended) {
        criteria.getChildren().clear();
        for (Criterion c : o.criteria()) {
            criteria.getChildren().add(criterionRow(o, c, ended));
        }
    }

    /**
     * One criterion: a box the developer ticks, or, for one checked by tests, its status in words and why (O4); and a
     * menu of how it is checked.
     */
    private VBox criterionRow(Objective o, Criterion c, boolean ended) {
        javafx.scene.Node mark;
        if (c.byEvidence()) {
            Label text = new Label(c.id() + "  " + c.text());
            text.setWrapText(true);
            text.getStyleClass().add("ade-objective-criterion");
            Label status = new Label(criterionStatus(c, o.evidence()));
            status.setWrapText(true);
            status.getStyleClass().addAll("ade-objective-criterion-status", statusStyle(c.status()));
            VBox both = new VBox(text, status);
            String before = failBeforeLine(o, c);
            if (before != null) {
                Label line = new Label(before);
                line.setWrapText(true);
                line.getStyleClass().addAll("ade-objective-fail-before", failBeforeStyle(o, c));
                both.getChildren().add(line);
            }
            both.setAccessibleRole(AccessibleRole.TEXT);
            both.setAccessibleText(text.getText() + ", " + status.getText() + (before == null ? "" : ", " + before));
            mark = both;
        } else {
            CheckBox box = new CheckBox(c.id() + "  " + c.text());
            box.setWrapText(true);
            box.setSelected(c.met());
            box.setDisable(ended);
            box.getStyleClass().add("ade-objective-criterion");
            box.setOnAction(e -> act(now -> objectives.setCriterion(now, c.id(), box.isSelected())));
            box.setMaxWidth(Double.MAX_VALUE); // grows, so every row's menu sits at the right edge
            mark = box;
        }
        HBox.setHgrow(mark, Priority.ALWAYS);
        TextField named = new TextField(c.check());
        named.setPromptText(tr("ade.objective.check.testClass.prompt"));
        named.getStyleClass().add("ade-objective-check-class");
        named.setVisible(false);
        named.setManaged(false);
        MenuButton how = new MenuButton(checkText(c));
        how.getStyleClass().addAll("flat", "ade-objective-check");
        how.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(how, tr("ade.objective.check.tip"));
        how.setAccessibleText(tr("ade.objective.check.tip") + ": " + checkText(c));
        how.setDisable(ended);
        MenuItem manual = new MenuItem(tr("ade.objective.check.manual"));
        manual.setOnAction(e -> act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.MANUAL, "")));
        MenuItem allTests = new MenuItem(tr("ade.objective.check.allTests"));
        allTests.setOnAction(e -> act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.TEST, "")));
        MenuItem testClass = new MenuItem(tr("ade.objective.check.testClass"));
        testClass.setOnAction(e -> {
            named.setVisible(true);
            named.setManaged(true);
            named.requestFocus();
            named.selectAll();
        });
        how.getItems().addAll(manual, allTests, testClass);
        if (c.byEvidence() && !c.check().isEmpty()) {
            // O5: does the test fail on the code before the change, and why
            MenuItem failsBefore = new MenuItem(tr("ade.objective.failBefore.run"));
            com.editora.editor.RowReasons.because(failsBefore, objectives.failBeforeUnavailable(o, c.id()));
            failsBefore.setOnAction(e -> act(now -> objectives.failBefore(now, c.id())));
            how.getItems().addAll(new javafx.scene.control.SeparatorMenuItem(), failsBefore);
        }
        named.setOnAction(e -> {
            String name = named.getText().strip();
            if (!name.isEmpty()) {
                act(now -> objectives.setCheck(now, c.id(), Criterion.Kind.TEST, name));
            }
        });
        named.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                named.setVisible(false);
                named.setManaged(false);
                e.consume();
            }
        });
        HBox line = UiZoom.spacing(new HBox(mark, how), 6);
        line.setAlignment(Pos.BASELINE_LEFT); // the menu's words on the criterion's first line
        VBox row = new VBox(line, named);
        row.getStyleClass().add("ade-objective-criterion-row");
        return row;
    }

    /**
     * What a test class criterion's newest run on the base showed, or that one runs, in words; null when neither (O5).
     */
    @Nullable
    String failBeforeLine(Objective o, Criterion c) {
        if (!c.byEvidence() || c.check().isEmpty()) {
            return null;
        }
        if (objectives.failBeforeRunning(o, c.id())) {
            return tr("ade.objective.failBefore.runningShort");
        }
        FailBefore newest = newestFailBefore(o, c.check());
        return newest == null ? null : failBeforeText(newest);
    }

    /** The style of that line: amber when the run on the base shows nothing sure about the change. */
    private String failBeforeStyle(Objective o, Criterion c) {
        FailBefore newest = newestFailBefore(o, c.check());
        return newest != null && newest.result() != FailBefore.Result.FAILS_ASSERTION
                ? "fail-before-warn" // amber: the test does not show the bug, or not surely
                : "fail-before-shown";
    }

    /** The newest run on the base of the class {@code check} names; null for none. */
    static @Nullable FailBefore newestFailBefore(Objective o, String check) {
        FailBefore newest = null;
        long at = Long.MIN_VALUE;
        for (Evidence e : o.evidence()) {
            FailBefore fb = e.failBefore();
            if (fb != null && fb.ran(check) && e.finishedAt() >= at) {
                newest = fb;
                at = e.finishedAt();
            }
        }
        return newest;
    }

    /** What a run on the base showed, in words (O5). */
    static String failBeforeText(FailBefore fb) {
        return tr("ade.objective.failBefore.result." + fb.result().name(), fb.reason(), fb.base());
    }

    /** The style a test criterion's status takes: its colour, named for what the colour means. */
    static String statusStyle(Criterion.Status status) {
        return switch (status) {
            case MET -> "criterion-passed"; // green: verified
            case NOT_MET -> "criterion-failed"; // red: broken
            case STALE -> "criterion-stale-warn"; // amber: not true of the files now
            case UNVERIFIED -> "criterion-unverified";
        };
    }

    /** How {@code c} is checked, as its menu says it. */
    static String checkText(Criterion c) {
        if (!c.byEvidence()) {
            return tr("ade.objective.check.byYou");
        }
        return c.check().isEmpty() ? tr("ade.objective.check.byTests") : tr("ade.objective.check.byClass", c.check());
    }

    /** A test criterion's status in words, with what it rests on (O4). */
    static String criterionStatus(Criterion c, List<Evidence> evidence) {
        Evidence basis = EvidenceRules.basis(c, evidence).orElse(null);
        return switch (c.status()) {
            case MET ->
                tr(
                        "ade.objective.criterion.met",
                        basis == null ? "" : basis.revision().shortTree());
            case NOT_MET -> {
                int failed = basis == null ? 0 : failedFor(basis, c.check());
                yield tr("ade.objective.criterion.notMet", failed);
            }
            case STALE -> {
                if (basis != null && basis.moved()) {
                    yield tr("ade.objective.criterion.moved");
                }
                yield basis != null && !basis.revision().known()
                        ? tr("ade.objective.criterion.unknownFiles")
                        : tr("ade.objective.criterion.stale");
            }
            case UNVERIFIED -> tr("ade.objective.criterion.unverified");
        };
    }

    /** How many tests failed in {@code e} of what {@code check} names. */
    private static int failedFor(Evidence e, String check) {
        if (check.isEmpty()) {
            return e.failed();
        }
        int failed = 0;
        for (Evidence.ClassResult c : e.classes()) {
            if (c.name().equals(check)
                    || c.name().endsWith("." + check)
                    || c.name().endsWith("$" + check)) {
                failed += c.failed();
            }
        }
        return failed;
    }

    /** The newest evidence, newest first; the heading and list hidden with none (O4). */
    private void fillEvidence(Objective o) {
        evidence.getChildren().clear();
        List<Evidence> list = o.evidence();
        for (int i = list.size() - 1; i >= Math.max(0, list.size() - RECENT_EVIDENCE); i--) {
            Label row = new Label(evidenceText(list.get(i)));
            row.getStyleClass().add("ade-objective-evidence-row");
            if (list.get(i).source() == Evidence.Source.REPORTED) {
                row.getStyleClass().add("reported");
            }
            row.setWrapText(true);
            evidence.getChildren().add(row);
        }
        boolean any = !list.isEmpty();
        evidence.setVisible(any);
        evidence.setManaged(any);
        evidenceHeading.setVisible(any);
        evidenceHeading.setManaged(any);
    }

    /** One piece of evidence in words: when, what ran, how it went, and who saw it at which files. */
    static String evidenceText(Evidence e) {
        String when = TIME.format(Instant.ofEpochMilli(e.finishedAt()).atZone(ZoneId.systemDefault()));
        String command = e.command().isEmpty() ? tr("ade.objective.evidence.tests") : e.command();
        FailBefore before = e.failBefore();
        if (before != null) {
            String text = when + "  " + tr("ade.objective.evidence.failBefore", before.test(), failBeforeText(before));
            return e.stale() ? text + " · " + tr("ade.objective.evidence.stale") : text;
        }
        if (e.source() == Evidence.Source.REPORTED) {
            return when + "  "
                    + tr(
                            e.exitCode() == 0
                                    ? "ade.objective.evidence.reported.passed"
                                    : "ade.objective.evidence.reported.failed",
                            command);
        }
        String text = when + "  "
                + tr(
                        "ade.objective.evidence.observed",
                        command,
                        e.passed(),
                        e.failed(),
                        e.revision().shortTree());
        if (e.moved()) {
            text += " · " + tr("ade.objective.evidence.moved");
        } else if (!e.revision().known()) {
            text += " · " + tr("ade.objective.evidence.unknownFiles");
        } else if (e.stale()) {
            text += " · " + tr("ade.objective.evidence.stale");
        }
        return text;
    }

    private void fillEvents(List<ObjectiveEvent> list) {
        events.getChildren().clear();
        int from = Math.max(0, list.size() - RECENT);
        for (int i = list.size() - 1; i >= from; i--) {
            ObjectiveEvent e = list.get(i);
            Label row = new Label(
                    TIME.format(Instant.ofEpochMilli(e.at()).atZone(ZoneId.systemDefault())) + "  " + eventText(e));
            row.getStyleClass().add("ade-objective-event");
            row.setWrapText(true);
            events.getChildren().add(row);
        }
    }

    /** {@code o}'s state in words, with its reason when it has one. */
    static String stateText(Objective o) {
        String text = tr("ade.objective.state." + o.state().name());
        String reason = o.stateReason();
        return reason == null ? text : text + " · " + tr("ade.objective.reason." + reason);
    }

    /** One event in words. */
    static String eventText(ObjectiveEvent e) {
        return switch (e.kind()) {
            case CREATED -> tr("ade.objective.event.created");
            case STATE -> {
                ObjectiveState to = e.to();
                String text = to == null ? "" : tr("ade.objective.state." + to.name());
                yield e.detail().isEmpty() ? text : text + " · " + tr("ade.objective.reason." + e.detail());
            }
            case CRITERION -> {
                String[] parts = e.detail().split("=", 2);
                String status = parts.length == 2 ? parts[1] : "";
                yield tr(
                        switch (status) {
                            case "MET" -> "ade.objective.event.met";
                            case "NOT_MET" -> "ade.objective.event.notMet";
                            case "STALE" -> "ade.objective.event.stale";
                            default -> "ade.objective.event.unmet";
                        },
                        parts[0]);
            }
            case CHECK -> {
                String[] parts = e.detail().split("=", 2);
                boolean tests = parts.length == 2 && "TEST".equals(parts[1]);
                yield tr(tests ? "ade.objective.event.check.tests" : "ade.objective.event.check.manual", parts[0]);
            }
            case EVIDENCE -> {
                String[] parts = e.detail().split("=", 2);
                boolean reported = parts.length == 2 && "REPORTED".equals(parts[1]);
                yield tr(reported ? "ade.objective.event.evidence.reported" : "ade.objective.event.evidence", parts[0]);
            }
            case EVIDENCE_STALE ->
                tr("ade.objective.event.evidenceStale", e.detail().replace(",", ", "));
            case BASE -> tr("ade.objective.event.base", e.detail());
            case FAIL_BEFORE -> {
                String[] parts = e.detail().split("=", 2);
                FailBefore.Result result = FailBefore.result(parts.length == 2 ? parts[1] : null);
                yield tr("ade.objective.event.failBefore." + result.name(), parts[0]);
            }
            case REVISED -> tr("ade.objective.event.revised", e.detail());
            case PLAN -> {
                String revision = e.detail().split(" ", 2)[0].replaceFirst("^r", "");
                yield tr(
                        e.detail().endsWith(" scope") ? "ade.objective.event.planScope" : "ade.objective.event.plan",
                        revision);
            }
            case STEP -> {
                String[] parts = e.detail().split("=", 2);
                PlanStep.Status status = PlanStep.Status.parse(parts.length == 2 ? parts[1] : null);
                yield tr("ade.objective.event.step." + status.name(), parts[0]);
            }
            case TURN -> {
                String[] parts = e.detail().split("=", 2);
                yield tr("ade.objective.event.turn", parts.length == 2 ? parts[1] : "?");
            }
            case REVIEW -> {
                String[] parts = e.detail().split("=", 2);
                String key = parts[0];
                String ref = key.substring(key.indexOf(':') + 1);
                yield tr(
                        "revision".equals(parts.length == 2 ? parts[1] : "")
                                ? "ade.objective.event.review.revision"
                                : "ade.objective.event.review.accepted",
                        "-".equals(ref) ? tr("ade.objective.review.rest") : ref);
            }
            case BRIEF_SENT -> tr("ade.objective.event.briefSent");
            case DECISION_ASKED -> tr("ade.objective.event.decisionAsked", e.detail());
            case DECISION_ANSWERED -> {
                String[] parts = e.detail().split("=", 2);
                String status = parts.length == 2 ? parts[1].toLowerCase(Locale.ROOT) : "";
                yield tr(
                        "ade.objective.event.decisionAnswered",
                        parts[0],
                        status.isEmpty() ? "" : tr("ade.objective.decision.status." + status));
            }
            case ROLE -> {
                String[] parts = e.detail().split("=", 2);
                Role.Kind kind = Role.Kind.parse(parts.length == 2 ? parts[1] : null);
                yield kind == null ? "…" : tr("ade.objective.event.role." + kind.key());
            }
            case BUDGET_SET -> tr("ade.objective.event.budgetSet");
            case BUDGET -> tr("ade.objective.event.budget." + budgetKey(e.detail()));
            case OTHER -> "…";
        };
    }

    /** {@code key} when it names a limit, else {@link Budget#TURNS}: a newer build's limit is said as one. */
    static String budgetKey(String key) {
        return switch (key) {
            case Budget.MINUTES, Budget.COST -> key;
            default -> Budget.TURNS;
        };
    }
}
