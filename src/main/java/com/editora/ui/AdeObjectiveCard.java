package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Budget;
import com.editora.objective.Decision;
import com.editora.objective.FailBefore;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.PlanStep;
import com.editora.objective.Role;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The objective a chat works on, over its transcript (docs/design/ade/gap-analysis.md §8): one line with the outcome,
 * the state and how many criteria are met; a decision waiting on the developer; and, opened, the objective's views
 * (O7), one status line (autonomy, budget, recipe, roles) and the developer's actions. The views themselves are the
 * side panes' objective parts ({@link AdeObjectiveSection}, C1): the plan in the Plan pane, the review in the Diff
 * pane, the criteria and evidence in the Run pane, the events in the History pane. One per side of the ADE's middle
 * column; {@link #show} updates it in place, so a click on it keeps its focus. The state is said in words beside its
 * colour. FX thread.
 */
final class AdeObjectiveCard extends VBox {

    static final String STYLE = "ade-objective";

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
    private final javafx.scene.control.ScrollPane detailsScroll = new javafx.scene.control.ScrollPane(body) {
        @Override
        public javafx.geometry.Orientation getContentBias() {
            return javafx.geometry.Orientation.HORIZONTAL; // what it holds wraps: its height is the one at its width
        }

        @Override
        protected double computePrefHeight(double width) {
            return width <= 0
                    ? super.computePrefHeight(width)
                    : snappedTopInset()
                            + body.prefHeight(width - snappedLeftInset() - snappedRightInset())
                            + snappedBottomInset();
        }
    };

    /** Accept and the rest; a narrow column (a side pane open) wraps them, never cuts them. */
    private final FlowPane actions = new FlowPane();

    private final Button accept = new Button(tr("ade.objective.accept"));
    private final Button edit = new Button(tr("ade.objective.edit"));
    private final Button cancel = new Button(tr("ade.objective.cancel"));
    private final Button giveUp = new Button(tr("ade.objective.giveUp"));
    /** Pause while a run works or asks; Resume once paused (C2). */
    private final Button pause = new Button(tr("ade.objective.pause"));

    private final Button resume = new Button(tr("ade.objective.resume"));
    /** Take Over (C12): the developer edits the files by hand while the agents wait. */
    private final Button takeOver = new Button(tr("ade.takeOver.button"));
    /** The folder its lead works in, by name, on the card's one line (C12). */
    private final Label place = new Label();
    /** Who has the files while they are taken over, with what can be done (C12): open or not. */
    private final VBox handover = new VBox();

    private final Label handoverWords = new Label();
    private final Button handoverChanges = new Button(tr("ade.takeOver.changes"));
    private final Button handoverIde = new Button(tr("ade.hybrid.open"));
    private final Button handoverResume = new Button(tr("ade.objective.resume"));
    private final HBox handoverActions = new HBox();
    /** Accept and Commit, Accept and Open PR (C2): integrating until the commit or the pull request exists. */
    private final MenuButton acceptAnd = new MenuButton(tr("ade.objective.acceptAnd"));
    /** Integrating: back to review, nothing undone (C2). */
    private final Button backToReview = new Button(tr("ade.objective.backToReview"));

    private @Nullable Objective shown;

    /** How much the agent decides alone, and the constraints when there are some (O2). */
    private final Label policy = new Label();

    /**
     * The status line: autonomy and constraints (O2), which wraps, then budget (O10), recipe (O9) and roles (O10) after
     * it. A FlowPane never sizes a child under its width, so the autonomy line, long with constraints, is its own: in
     * the FlowPane it made the whole card wider than a narrow column, its buttons cut under the side pane.
     */
    private final FlowPane status = new FlowPane();

    /** The autonomy line over {@link #status}. */
    private final VBox statusBox = new VBox(policy, status);

    /** The open decisions its agents asked (O3): shown whether the card is open or not while one waits. */
    private final VBox decisions = new VBox();

    /** The decisions {@link #decisions} shows, to fill it again only when they change (a typed answer keeps). */
    private java.util.List<Decision> decisionsShown = java.util.List.of();

    /** The objective's views, each the pane that shows it (O7). */
    private final AdeObjectiveWorkspace workspace;

    /** The recipe it started with and how many of its stages are met (O9); its stages are the Plan pane's. */
    private final Label recipe = new Label();

    /** Its roles, each a link to its run (O10). */
    private final List<javafx.scene.control.Hyperlink> roleLinks = new ArrayList<>();

    /** Per role in a worktree of its own (C8), by run: what it has to merge, and what can be done with it. */
    private final java.util.Map<String, MenuButton> roleMerges = new java.util.LinkedHashMap<>();

    /** What the roles changed outside their steps, a line per role (C8): shown while there is some, open or not. */
    private final VBox outside = new VBox();

    /** What {@link #outside} shows, to fill it again only when it changes. */
    private List<com.editora.objective.Ownership.Outside> outsideShown = List.of();

    /** The objective {@link #outside} is of. */
    private String outsideOf = "";

    /** Whether a role that writes is added in a worktree of its own (C8), as last ticked in Add Role. */
    private boolean ownWorktree = true;

    /** What its budget may spend and what its runs spent (O10). */
    private final Label budget = new Label();

    /** Its lead's branch, the files changed, its lead's context (C3); first on the status line. */
    private final Label glance = new Label();

    /** The criteria its lead's agent suggested, each to add or drop (C3): shown while one waits, open or not. */
    private final VBox suggestions = new VBox();

    /** The suggestions {@link #suggestions} shows, to fill it again only when they change. */
    private List<String> suggestionsShown = List.of();

    /** Adds a tester or a reviewer, each with the lead's model or another its agent offers (O10). */
    private final MenuButton addRole = new MenuButton(tr("ade.objective.role.add"));

    private final Button budgetButton = new Button(tr("ade.objective.budget.edit"));

    /** Hand Off To, Another Attempt With and its artifacts (C13). */
    private final MenuButton more = new MenuButton(tr("ade.objective.more"));

    /** Which attempt it is, of how many (C13): opens them beside each other; hidden for a single one. */
    private final javafx.scene.control.Hyperlink attempt = new javafx.scene.control.Hyperlink();

    /** The files it shares with other work, a line each (C13): what both changed always, a plan's with the details. */
    private final VBox radar = new VBox();

    /** What {@link #radar} shows, to fill it again only when it changes. */
    private java.util.Map<com.editora.objective.ConflictRadar.Overlap, String> radarShown = java.util.Map.of();

    AdeObjectiveCard(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add(STYLE);
        setAccessibleRole(AccessibleRole.TEXT);
        Label glyph = new Label("◎");
        glyph.getStyleClass().add("ade-objective-glyph");
        Label label = new Label(tr("ade.objective.label"));
        label.getStyleClass().add("ade-objective-label");
        outcome.getStyleClass().add("ade-objective-outcome");
        outcome.setMinWidth(UiZoom.px(90)); // beside a worktree's long name too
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
        place.getStyleClass().add("ade-objective-place");
        place.setMinWidth(0);
        place.managedProperty().bind(place.visibleProperty());
        // Narrow (a side pane open), the line keeps what differs: the outcome and the worktree, not the word Objective.
        label.visibleProperty().bind(widthProperty().greaterThan(UiZoom.px(600)));
        label.managedProperty().bind(label.visibleProperty());
        HBox line = UiZoom.spacing(new HBox(glyph, label, outcome, place, state, count, toggle), 8);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("ade-objective-line");

        handoverWords.setWrapText(true);
        handoverWords.setMinWidth(0);
        handoverWords.getStyleClass().add("objective-needs-you");
        handoverResume.getStyleClass().add("accent");
        UiZoom.spacing(handoverActions, 6);
        handoverActions.getChildren().addAll(handoverResume, handoverIde, handoverChanges);
        handover.getStyleClass().add("ade-objective-outside");
        UiZoom.spacing(handover, 4);
        handover.getChildren().addAll(handoverWords, handoverActions);
        for (Button b : List.of(handoverResume, handoverIde, handoverChanges, takeOver)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.getStyleClass().add("ade-objective-action");
        }
        ControlNames.tip(takeOver, tr("ade.takeOver.tip"));
        ControlNames.tip(handoverResume, tr("ade.takeOver.resume.tip"));
        takeOver.setOnAction(e -> act(objectives.takeOver()::take));
        handoverResume.setOnAction(e -> act(objectives::resume));
        handoverIde.setOnAction(e -> act(objectives::showHybrid));
        handoverChanges.setOnAction(e -> act(objectives.takeOver()::showChanges));
        for (Button b : List.of(accept, edit, cancel, giveUp, pause, resume, backToReview)) {
            b.getStyleClass().add("ade-objective-action");
        }
        acceptAnd.getStyleClass().add("ade-objective-action");
        javafx.scene.control.MenuItem commit = com.editora.editor.MenuChords.tag(
                new javafx.scene.control.MenuItem(tr("ade.objective.integrate.commit")), AdeObjectives.ACCEPT_COMMIT);
        commit.setOnAction(e -> act(o -> objectives.integrate(o, ObjectiveCommand.Integration.COMMIT)));
        javafx.scene.control.MenuItem pr = com.editora.editor.MenuChords.tag(
                new javafx.scene.control.MenuItem(tr("ade.objective.integrate.pr")), AdeObjectives.ACCEPT_PR);
        pr.setOnAction(e -> act(o -> objectives.integrate(o, ObjectiveCommand.Integration.PR)));
        acceptAnd.getItems().setAll(commit, pr);
        ControlNames.tip(pause, tr("ade.objective.pause.tip"));
        ControlNames.tip(resume, tr("ade.objective.resume.tip"));
        ControlNames.tip(backToReview, tr("ade.objective.backToReview.tip"));
        pause.setOnAction(e -> act(objectives::pause));
        resume.setOnAction(e -> act(objectives::resume));
        backToReview.setOnAction(e -> act(o -> objectives.send(o, new ObjectiveCommand.StopIntegrating())));
        accept.getStyleClass().add("accent");
        accept.setOnAction(e -> act(objectives::accept));
        edit.setOnAction(e -> act(objectives::edit));
        cancel.setOnAction(e -> act(o -> objectives.send(o, new ObjectiveCommand.Cancel())));
        giveUp.setOnAction(e -> act(o -> objectives.send(o, new ObjectiveCommand.GiveUp())));
        addRole.getStyleClass().add("ade-objective-action");
        budgetButton.getStyleClass().add("ade-objective-action");
        ControlNames.tip(addRole, tr("ade.objective.role.add.tip"));
        ControlNames.tip(budgetButton, tr("ade.objective.budget.tip"));
        addRole.setOnShowing(e -> act(o -> {
            fillAddRole(o);
            objectives.readAgentFiles(o, () -> act(this::fillAddRole)); // C9: read again as it opens
        }));
        budgetButton.setOnAction(e -> act(objectives::editBudget));
        more.getStyleClass().add("ade-objective-action");
        ControlNames.tip(more, tr("ade.objective.more.tip"));
        more.setOnShowing(e -> act(this::fillMore));
        attempt.getStyleClass().add("ade-objective-role");
        ControlNames.tip(attempt, tr("ade.attempt.count.tip"));
        attempt.setOnAction(e -> act(o -> objectives.showView(o, AdeObjectiveWorkspace.View.CHANGES)));
        actions.getChildren()
                .addAll(
                        pause,
                        resume,
                        takeOver,
                        accept,
                        acceptAnd,
                        backToReview,
                        edit,
                        cancel,
                        giveUp,
                        addRole,
                        budgetButton,
                        more);
        actions.setHgap(UiZoom.px(6));
        actions.setVgap(UiZoom.px(6));
        actions.setAlignment(Pos.CENTER_LEFT);
        for (javafx.scene.control.Control c : List.of(accept, edit, cancel, giveUp, addRole, budgetButton, more)) {
            c.setMinWidth(Region.USE_PREF_SIZE);
        }
        policy.getStyleClass().add("ade-objective-policy");
        policy.setWrapText(true);
        policy.setMinWidth(0);
        policy.setMinHeight(Region.USE_PREF_SIZE);
        UiZoom.spacing(statusBox, 2);
        budget.getStyleClass().add("ade-objective-budget");
        budget.managedProperty().bind(budget.visibleProperty());
        glance.getStyleClass().add("ade-objective-glance");
        glance.managedProperty().bind(glance.visibleProperty());
        suggestions.getStyleClass().add("ade-objective-suggestions");
        UiZoom.spacing(suggestions, 4);
        recipe.getStyleClass().add("ade-objective-recipe-line");
        recipe.managedProperty().bind(recipe.visibleProperty());
        status.getStyleClass().add("ade-objective-status");
        status.setHgap(UiZoom.px(10));
        status.setVgap(UiZoom.px(2));
        status.setRowValignment(javafx.geometry.VPos.BASELINE);
        workspace = new AdeObjectiveWorkspace(v -> act(o -> objectives.showView(o, v)));
        details.getChildren().addAll(workspace, statusBox, actions);
        details.getStyleClass().add("ade-objective-details");
        UiZoom.spacing(details, 6);
        decisions.getStyleClass().add("ade-objective-decisions");
        UiZoom.spacing(decisions, 8);
        // A waiting decision, with the details opened, scrolls past a part of the window's height: the card sits
        // over the session, and a taller one would push the window's content past its edges.
        detailsScroll.getStyleClass().addAll("ade-objective-details-scroll", "edge-to-edge");
        detailsScroll.setFitToWidth(true);
        detailsScroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        sceneProperty().addListener((o, was, scene) -> {
            detailsScroll.maxHeightProperty().unbind();
            if (scene != null) {
                detailsScroll.maxHeightProperty().bind(scene.heightProperty().multiply(DETAILS_SHARE));
            }
        });
        outside.getStyleClass().add("ade-objective-outside");
        UiZoom.spacing(outside, 4);
        radar.getStyleClass().addAll("ade-objective-outside", "ade-objective-radar");
        UiZoom.spacing(radar, 4);
        body.getChildren().addAll(handover, decisions, outside, radar, suggestions, details);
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
        String glanced = objectives.glance(o);
        glance.setText(glanced);
        glance.setVisible(!glanced.isEmpty());
        List<javafx.scene.Node> line = new ArrayList<>(List.of(glance, budget, recipe));
        for (int i = 0; i < roleLinks.size(); i++) {
            line.add(roleLinks.get(i));
            MenuButton merge = roleMerges.get(o.roles().get(i).runId());
            if (merge != null) {
                line.add(merge);
            }
        }
        List<Objective> attempts = objectives.coordination().attempts(o);
        if (attempts.size() > 1) { // C13
            attempt.setText(tr("ade.attempt.count", AdeCoordination.attemptName(attempts, o), attempts.size()));
            line.add(attempt);
        }
        status.getChildren().setAll(line);
        boolean open = objectives.expanded(o.id());
        workspace.show(o);
        toggle.setText(open ? "▾" : "▸");
        details.setVisible(open);
        details.setManaged(open);
        boolean ended = o.state().terminal();
        actions.setVisible(!ended);
        actions.setManaged(!ended);
        boolean busy = ObjectiveTransitions.busy(o);
        boolean integrating = o.state() == ObjectiveState.INTEGRATING;
        accept.setDisable(busy || !o.holdingDecisions().isEmpty()); // refused while a decision waits (O3, C6)
        acceptAnd.setDisable(accept.isDisabled());
        shown(accept, !integrating);
        shown(acceptAnd, !integrating);
        shown(backToReview, integrating);
        shown(pause, busy); // C2: Pause while a run works or asks, Resume once paused
        pause.setDisable(o.state() == ObjectiveState.PAUSING);
        shown(resume, o.state() == ObjectiveState.PAUSED && !o.handover().on());
        shown(takeOver, !ended && !integrating && !o.handover().on()); // C12
        boolean ready = o.handover().ready();
        shown(handover, o.handover().on() && !ended);
        handoverWords.setText(tr(ready ? "ade.takeOver.on" : "ade.takeOver.taking"));
        shown(handoverActions, ready);
        String at = objectives.takeOver().placeOf(o);
        java.nio.file.Path folder = objectives.takeOver().folder(o);
        place.setText(at);
        place.setVisible(!at.isEmpty());
        ControlNames.tip(place, folder == null ? null : folder.toString());
        cancel.setDisable(busy || integrating);
        giveUp.setDisable(busy || integrating);
        String noRole = objectives.roleRefusal(o);
        addRole.setDisable(noRole != null);
        ControlNames.tip(addRole, tr(noRole == null ? "ade.objective.role.add.tip" : noRole));
        showDecisions(o, open, ended);
    }

    private static void shown(javafx.scene.Node node, boolean on) {
        node.setVisible(on);
        node.setManaged(on);
    }

    /** Pause, shown while a run works or asks (C2; tests). */
    Button pauseButton() {
        return pause;
    }

    /** Resume, shown while paused (C2; tests). */
    Button resumeButton() {
        return resume;
    }

    /** Take Over (C12; tests). */
    Button takeOverButton() {
        return takeOver;
    }

    /** Resume, Open in the IDE and Show My Changes while the developer has the files (C12; tests); none otherwise. */
    List<Button> handoverButtons() {
        return handover.isVisible() && handoverActions.isVisible()
                ? List.of(handoverResume, handoverIde, handoverChanges)
                : List.of();
    }

    /** The folder its lead works in, as the card names it (C12; tests). */
    String placeText() {
        return place.isVisible() ? place.getText() : "";
    }

    /** Accept and…, its rows Commit and Open PR (C2; tests). */
    MenuButton acceptAndMenu() {
        return acceptAnd;
    }

    /** Back to Review, shown while integrating (C2; tests). */
    Button backToReviewButton() {
        return backToReview;
    }

    /**
     * The open decisions (O3): a pending or expired one always, one set aside (kept blocked or not, C6) with the
     * details; none once it has ended.
     */
    private void showDecisions(Objective o, boolean open, boolean ended) {
        java.util.List<Decision> list = ended
                ? java.util.List.of()
                : o.decisions().stream()
                        .filter(d -> d.pending() || d.status() == Decision.Status.EXPIRED || (open && d.open()))
                        .toList();
        if (!list.equals(decisionsShown) || !o.id().equals(decisionsOf)) {
            java.util.Map<String, AdeObjectiveDecision.Typed> typed = new java.util.HashMap<>();
            if (o.id().equals(decisionsOf)) { // another decision asked or answered never drops an answer being typed
                decisionViews().forEach(v -> typed.put(v.decisionId, v.typed()));
            }
            decisionsShown = list;
            decisionsOf = o.id();
            decisions.getChildren().clear();
            for (Decision d : list) {
                decisions
                        .getChildren()
                        .add(new AdeObjectiveDecision(
                                o,
                                d,
                                (status, text) -> act(now -> now.decision(d.id())
                                        .ifPresent(current -> objectives.answer(now, current, status, text)))));
            }
            decisionViews().forEach(v -> {
                AdeObjectiveDecision.Typed was = typed.get(v.decisionId);
                if (was != null) {
                    v.goOnWith(was);
                }
            });
        }
        decisions.setVisible(!list.isEmpty());
        decisions.setManaged(!list.isEmpty());
        List<String> suggested = ended ? List.of() : o.suggested();
        if (!suggested.equals(suggestionsShown)) {
            suggestionsShown = suggested;
            suggestions.getChildren().clear();
            if (!suggested.isEmpty()) {
                Label title = new Label(tr("ade.objective.suggested.title"));
                title.getStyleClass().add("ade-objective-suggested-title");
                ControlNames.tip(title, tr("ade.objective.suggested.tip"));
                suggestions.getChildren().add(title);
            }
            for (String text : suggested) {
                Label words = new Label(text);
                words.setWrapText(true);
                words.setMinWidth(0);
                words.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(words, Priority.ALWAYS);
                Button add = new Button(tr("ade.objective.suggested.add"));
                Button drop = new Button(tr("ade.objective.suggested.drop"));
                add.getStyleClass().add("ade-objective-action");
                drop.getStyleClass().add("ade-objective-action");
                add.setAccessibleText(tr("ade.objective.suggested.add.accessible", text));
                drop.setAccessibleText(tr("ade.objective.suggested.drop.accessible", text));
                add.setMinWidth(Region.USE_PREF_SIZE);
                drop.setMinWidth(Region.USE_PREF_SIZE);
                add.setOnAction(e -> act(now -> objectives.addSuggestion(now, text)));
                drop.setOnAction(e -> act(now -> objectives.dropSuggestion(now, text)));
                HBox row = UiZoom.spacing(new HBox(words, add, drop), 6);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("ade-objective-suggestion");
                suggestions.getChildren().add(row);
            }
        }
        boolean suggesting = !suggested.isEmpty();
        suggestions.setVisible(suggesting);
        suggestions.setManaged(suggesting);
        boolean strayed = showOutside(o, ended);
        boolean shares = showRadar(o, open, ended);
        boolean body = open || !list.isEmpty() || suggesting || strayed || shares || handover.isVisible();
        detailsScroll.setVisible(body);
        detailsScroll.setManaged(body);
    }

    /** Fills {@link #outside}: per role, the files it changed that its steps do not name (C8). Whether there are some. */
    private boolean showOutside(Objective o, boolean ended) {
        List<com.editora.objective.Ownership.Outside> list = ended ? List.of() : com.editora.objective.Ownership.of(o);
        if (!list.equals(outsideShown) || !o.id().equals(outsideOf)) {
            outsideShown = list;
            outsideOf = o.id();
            java.util.Map<String, List<String>> files = new java.util.LinkedHashMap<>();
            list.forEach(f ->
                    files.computeIfAbsent(f.runId(), k -> new ArrayList<>()).add(f.file()));
            outside.getChildren().clear();
            files.forEach((run, of) -> outside.getChildren().add(outsideRow(o, run, of)));
        }
        shown(outside, !list.isEmpty());
        return !list.isEmpty();
    }

    /** Fills {@link #radar} (C13): what {@code o} shares with other open work. Whether there is some to show. */
    private boolean showRadar(Objective o, boolean open, boolean ended) {
        java.util.Map<com.editora.objective.ConflictRadar.Overlap, String> lines = new java.util.LinkedHashMap<>();
        if (!ended) {
            objectives.coordination().lines(o).forEach((overlap, text) -> {
                if (open || overlap.kind() == com.editora.objective.ConflictRadar.Kind.CHANGED) {
                    lines.put(overlap, text);
                }
            });
        }
        if (!lines.equals(radarShown)) {
            radarShown = lines;
            radar.getChildren().clear();
            lines.forEach((overlap, text) -> radar.getChildren().add(radarRow(overlap, text)));
        }
        shown(radar, !lines.isEmpty());
        return !lines.isEmpty();
    }

    private HBox radarRow(com.editora.objective.ConflictRadar.Overlap overlap, String text) {
        boolean planned = overlap.kind() == com.editora.objective.ConflictRadar.Kind.PLANNED;
        Label words = new Label(text);
        words.getStyleClass().add(planned ? "ade-objective-radar-planned" : "objective-needs-you");
        words.setWrapText(true);
        words.setMinWidth(0);
        words.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(words, Priority.ALWAYS);
        ControlNames.tip(words, String.join("\n", overlap.files()));
        HBox row = UiZoom.spacing(new HBox(words), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        if (!overlap.within()) {
            Button show = new Button(tr("ade.radar.show"));
            show.getStyleClass().add("ade-objective-action");
            show.setMinWidth(Region.USE_PREF_SIZE);
            show.setAccessibleText(tr("ade.radar.show") + ": " + text);
            ControlNames.tip(show, tr("ade.radar.show.tip"));
            show.setOnAction(e -> objectives.open(overlap.objectiveId(), AdeObjectives.Focus.REVIEW, ""));
            row.getChildren().add(show);
        }
        return row;
    }

    /** The lines of files shared with other work, each its text and Show for another objective's (C13; tests). */
    List<HBox> radarRows() {
        return radar.isVisible()
                ? radar.getChildren().stream().map(HBox.class::cast).toList()
                : List.of();
    }

    /** The More menu's rows, read as it opens (C13). */
    private void fillMore(Objective o) {
        AdeCoordination c = objectives.coordination();
        javafx.scene.control.Menu handOff = new javafx.scene.control.Menu(tr("ade.handOff.menu"));
        handOff.getItems().setAll(choiceItems(o, true));
        com.editora.editor.RowReasons.because(handOff, c.handOffUnavailable(o));
        javafx.scene.control.Menu again = new javafx.scene.control.Menu(tr("ade.attempt.menu"));
        again.getItems().setAll(choiceItems(o, false));
        com.editora.editor.RowReasons.because(again, c.attemptUnavailable(o));
        javafx.scene.control.MenuItem artifacts = com.editora.editor.MenuChords.tag(
                new javafx.scene.control.MenuItem(tr("ade.artifacts.menu")), AdeObjectives.ARTIFACTS);
        artifacts.setOnAction(e -> act(objectives::showArtifacts));
        more.getItems().setAll(handOff, again, new javafx.scene.control.SeparatorMenuItem(), artifacts);
    }

    /** A row per agent and model: {@code handsOff} hands {@code o} to it, else it makes another attempt. */
    private List<javafx.scene.control.MenuItem> choiceItems(Objective o, boolean handsOff) {
        List<javafx.scene.control.MenuItem> items = new ArrayList<>();
        List<AdeCoordination.Choice> choices = objectives.coordination().choices(o);
        boolean own = true;
        for (AdeCoordination.Choice choice : choices) {
            if (own && choice.agent() != choices.getFirst().agent()) {
                own = false;
                items.add(new javafx.scene.control.SeparatorMenuItem()); // the lead's own agent, then the others
            }
            javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(choice.name());
            item.setMnemonicParsing(false);
            item.setOnAction(e -> act(now -> {
                if (handsOff) {
                    objectives.coordination().handOff(now, choice.agent(), choice.model());
                } else {
                    objectives.coordination().attempt(now, choice.agent(), choice.model());
                }
            }));
            items.add(item);
        }
        return items;
    }

    /** Opens the rows of Hand Off To or Another Attempt With at the More menu, or says why not (C13's commands). */
    private void chooseAgent(Objective o, boolean handsOff) {
        AdeCoordination c = objectives.coordination();
        String why = handsOff ? c.handOffUnavailable(o) : c.attemptUnavailable(o);
        List<javafx.scene.control.MenuItem> items = why == null ? choiceItems(o, handsOff) : List.of();
        if (items.isEmpty()) {
            objectives.say(tr(why == null ? "ade.objective.role.noLead" : why));
            return;
        }
        javafx.scene.Node at = actions.isVisible() && details.isVisible() ? more : toggle;
        chooser.hide();
        chooser.getItems().setAll(items);
        chooser.show(at, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    /** Where the two commands choose an agent (C13). */
    private final javafx.scene.control.ContextMenu chooser = new javafx.scene.control.ContextMenu();

    /** The agents the hand-off or attempt command offers now (C13; tests). */
    javafx.scene.control.ContextMenu chooser() {
        return chooser;
    }

    /** The More menu (C13; tests). */
    MenuButton moreMenu() {
        return more;
    }

    /** Which attempt it is, in words; empty for a single one (C13; tests). */
    String attemptText() {
        return attempt.getParent() == null ? "" : attempt.getText();
    }

    private HBox outsideRow(Objective o, String run, List<String> files) {
        String name = AdeObjectivePlan.ownerText(o, run);
        String named = AdeWaysBack.named(files);
        Label words = new Label(tr("ade.objective.role.outside", name, named));
        words.getStyleClass().add("objective-needs-you");
        words.setWrapText(true);
        words.setMinWidth(0);
        words.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(words, Priority.ALWAYS);
        ControlNames.tip(words, tr("ade.objective.role.outside.tip") + "\n" + String.join("\n", files));
        Button show = new Button(tr("ade.objective.role.outside.show"));
        Button allow = new Button(tr("ade.objective.role.outside.allow"));
        show.setAccessibleText(tr("ade.objective.role.outside.show.accessible", name));
        allow.setAccessibleText(tr("ade.objective.role.outside.allow.accessible", name, named));
        ControlNames.tip(allow, tr("ade.objective.role.outside.tip"));
        for (Button b : List.of(show, allow)) {
            b.getStyleClass().add("ade-objective-action");
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        show.setOnAction(e -> objectives.showRoleChanges(run));
        allow.setOnAction(e -> act(now -> objectives.roles().allow(now, run, files)));
        HBox row = UiZoom.spacing(new HBox(words, show, allow), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** The lines of files changed outside a role's steps, each its text, Show and Allow (C8; tests). */
    List<HBox> outsideRows() {
        return outside.isVisible()
                ? outside.getChildren().stream().map(HBox.class::cast).toList()
                : List.of();
    }

    /** Role {@code run}'s merge menu (C8; tests); null for one in the lead's folder. */
    @Nullable
    MenuButton mergeMenu(String run) {
        return roleMerges.get(run);
    }

    /** The suggested criteria's rows, each its text, Add and Drop (C3; tests). */
    List<HBox> suggestionRows() {
        return suggestions.getChildren().stream()
                .filter(HBox.class::isInstance)
                .map(HBox.class::cast)
                .toList();
    }

    /** The status line's glance: branch, files, context (C3; tests). */
    String glanceText() {
        return glance.isVisible() ? glance.getText() : "";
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
        if (focus == AdeObjectives.Focus.HAND_OFF || focus == AdeObjectives.Focus.ATTEMPT) {
            act(o -> chooseAgent(o, focus == AdeObjectives.Focus.HAND_OFF)); // C13
            return;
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

    /** The room the opened details have and do not fill, under what they hold (tests). */
    double emptyUnderDetails() {
        return detailsScroll.getHeight() - body.prefHeight(body.getWidth());
    }

    /** The status line's words: autonomy, budget, recipe, then each role (tests). */
    String statusText() {
        return java.util.stream.Stream.concat(
                        java.util.stream.Stream.of((javafx.scene.Node) policy), status.getChildren().stream())
                .filter(javafx.scene.Node::isVisible)
                .map(n -> n instanceof Labeled l ? l.getText() : "")
                .collect(java.util.stream.Collectors.joining(" · "));
    }

    /** The roles' lines: a line per role (tests). */
    List<String> roleLines() {
        return roleLinks.stream().map(Labeled::getText).toList();
    }

    /** The budget's line; empty when it has no limit (tests). */
    String budgetText() {
        return budget.isVisible() ? budget.getText() : "";
    }

    /** The Add Role menu (tests). */
    MenuButton addRoleMenu() {
        return addRole;
    }

    /** {@code o}'s roles, each a link that shows its run. */
    private void fillRoles(Objective o) {
        roleLinks.clear();
        roleMerges.keySet().retainAll(o.roles().stream().map(Role::runId).toList());
        List<com.editora.agent.AcpJson.ModelInfo> offered = objectives.roleModels(o);
        for (Role r : o.roles()) {
            String model = r.model().isEmpty() ? tr("ade.objective.role.agentModel") : modelName(offered, r.model());
            javafx.scene.control.Hyperlink row =
                    new javafx.scene.control.Hyperlink(tr("ade.objective.role.row", roleName(r.kind()), model));
            row.getStyleClass().add("ade-objective-role");
            ControlNames.tip(row, tr("ade.objective.role.tip." + r.kind().key()));
            row.setOnAction(e -> objectives.showRun(r.runId()));
            roleLinks.add(row);
            if (r.apart() && !o.state().terminal()) {
                fillMerge(o, r);
            } else {
                roleMerges.remove(r.runId());
            }
        }
    }

    /** Role {@code r}'s merge menu (C8), kept as the card is shown again, so that an open one stays. */
    private void fillMerge(Objective o, Role r) {
        MenuButton menu = roleMerges.computeIfAbsent(r.runId(), run -> {
            MenuButton made = new MenuButton();
            made.getStyleClass().addAll("flat", "ade-objective-role-merge");
            made.setMinWidth(Region.USE_PREF_SIZE);
            ControlNames.tip(made, tr("ade.objective.role.merge.tip"));
            javafx.scene.control.MenuItem merge =
                    new javafx.scene.control.MenuItem(tr("ade.objective.role.merge.action"));
            javafx.scene.control.MenuItem update =
                    new javafx.scene.control.MenuItem(tr("ade.objective.role.update.action"));
            javafx.scene.control.MenuItem show = new javafx.scene.control.MenuItem(tr("ade.objective.role.merge.show"));
            merge.setOnAction(e -> act(now -> objectives.roles().merge(now, run)));
            update.setOnAction(e -> act(now -> objectives.roles().update(now, run)));
            show.setOnAction(e -> objectives.showRoleChanges(run));
            made.getItems().setAll(merge, update, show);
            return made;
        });
        int files = o.unmerged(r.runId()).size();
        menu.setText(files == 0 ? tr("ade.objective.role.merge.none") : tr("ade.objective.role.merge.files", files));
        menu.setAccessibleText(
                tr("ade.objective.role.merge.accessible", AdeObjectivePlan.ownerText(o, r.runId()), files));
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
            com.editora.editor.RowReasons.because( // C8: at most one
                    menu,
                    kind == Role.Kind.COORDINATOR && objectives.coordinated(o)
                            ? "ade.objective.refused.oneCoordinator"
                            : null);
            javafx.scene.control.MenuItem same = new javafx.scene.control.MenuItem(
                    leadModel.isEmpty()
                            ? tr("ade.objective.role.sameModel")
                            : tr("ade.objective.role.sameModelNamed", modelName(models, leadModel)));
            same.setOnAction(e -> act(x -> objectives.addRole(x, kind, null, ownWorktree)));
            menu.getItems().add(same);
            for (com.editora.agent.AcpJson.ModelInfo m : models) {
                if (m.modelId().equals(leadModel)) {
                    continue;
                }
                javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(m.name());
                item.getProperties().put("editora.model", m.modelId());
                item.setOnAction(e -> act(x -> objectives.addRole(x, kind, m.modelId(), ownWorktree)));
                menu.getItems().add(item);
            }
            List<javafx.scene.control.MenuItem> byFile = new ArrayList<>();
            for (com.editora.objective.RecipeLoader.Found<com.editora.objective.AgentProfile> file :
                    objectives.agentFiles(o, kind)) { // C9: the project's agent files for it
                com.editora.objective.AgentProfile profile = java.util.Objects.requireNonNull(file.value());
                javafx.scene.control.MenuItem item =
                        new javafx.scene.control.MenuItem(tr("ade.recipe.row", profile.name(), file.file()));
                item.setMnemonicParsing(false);
                item.getProperties().put("editora.recipe.file", file.file());
                com.editora.editor.RowReasons.because(
                        item, objectives.agentFilesTrusted(o) ? null : "ade.recipe.untrusted");
                item.setOnAction(e -> act(x -> objectives.addRoleBy(x, kind, file, ownWorktree)));
                byFile.add(item);
            }
            if (!byFile.isEmpty()) {
                menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
                menu.getItems().addAll(byFile);
            }
            if (objectives.canWorkApart(o, kind)) { // C8
                javafx.scene.control.CheckMenuItem own =
                        new javafx.scene.control.CheckMenuItem(tr("ade.objective.role.ownWorktree"));
                own.setSelected(ownWorktree);
                own.setOnAction(e -> ownWorktree = own.isSelected());
                menu.getItems().addAll(new javafx.scene.control.SeparatorMenuItem(), own);
            }
            items.add(menu);
        }
        addRole.getItems().setAll(items);
    }

    /** Model {@code id}'s name among {@code models}; the id itself when it is not there (its agent not live). */
    static String modelName(List<com.editora.agent.AcpJson.ModelInfo> models, String id) {
        return models.stream()
                .filter(m -> m.modelId().equals(id) && !m.name().isBlank())
                .map(com.editora.agent.AcpJson.ModelInfo::name)
                .findFirst()
                .orElse(id);
    }

    /** {@code o}'s recipe, if it has one: its name and how many stages are met; its stages are the Plan pane's. */
    private void fillRecipe(Objective o) {
        com.editora.objective.RecipeUse use = o.recipe();
        recipe.setVisible(use.exists());
        if (!use.exists()) {
            return;
        }
        List<com.editora.objective.RecipeUse.Stage> checked =
                use.stages().stream().filter(s -> !s.criteria().isEmpty()).toList();
        long met = checked.stream().filter(s -> s.met(o)).count();
        recipe.setText(
                !use.ordered()
                        ? tr("ade.objective.recipe", use.name(), met, checked.size())
                        : use.current().isPresent() // C9
                                ? tr(
                                        "ade.objective.recipe.ordered",
                                        use.name(),
                                        use.at() + 1,
                                        use.stages().size(),
                                        use.current().get().title())
                                : tr(
                                        "ade.objective.recipe.orderedDone",
                                        use.name(),
                                        use.stages().size()));
        ControlNames.tip(
                recipe, tr("ade.objective.recipe.tip", com.editora.objective.RecipeLoader.FOLDER + "/" + use.file()));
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

    /** {@code o}'s state in words, with its reason when it has one. */
    static String stateText(Objective o) {
        String text = tr("ade.objective.state." + o.state().name());
        String reason = o.stateReason();
        return reason == null ? text : text + " · " + tr("ade.objective.reason." + reason);
    }

    /** The developer's changes to a plan that have words (C5); a newer build's has none. */
    private static final List<String> PLAN_EDITS = java.util.Arrays.stream(com.editora.objective.PlanEdit.Kind.values())
            .map(Enum::name)
            .toList();

    /** One event in words. */
    static String eventText(ObjectiveEvent e) {
        return eventText(e, null);
    }

    /** One event of {@code o} in words: its agents by their names (C7). */
    static String eventText(ObjectiveEvent e, @Nullable Objective o) {
        return switch (e.kind()) {
            case CREATED -> tr("ade.objective.event.created");
            case STARTED -> tr("ade.objective.event.started");
            case SUGGESTED -> tr("ade.objective.event.suggested", e.detail());
            case SUGGESTION_ADDED -> tr("ade.objective.event.suggestionAdded", e.detail());
            case SUGGESTION_DROPPED -> tr("ade.objective.event.suggestionDropped");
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
                String kind = parts.length == 2 ? parts[1] : "";
                yield tr(
                        switch (kind) {
                            case "TEST" -> "ade.objective.event.check.tests";
                            case "BUILD" -> "ade.objective.event.check.build";
                            case "ANALYSIS" -> "ade.objective.event.check.analysis";
                            case "DIAGNOSTICS" -> "ade.objective.event.check.diagnostics";
                            case "ARTIFACT" -> "ade.objective.event.check.artifact";
                            default -> "ade.objective.event.check.manual";
                        },
                        parts[0]);
            }
            case EVIDENCE -> {
                String[] parts = e.detail().split("=", 2);
                boolean reported = parts.length == 2 && "REPORTED".equals(parts[1]);
                String text = tr(
                        reported ? "ade.objective.event.evidence.reported" : "ade.objective.event.evidence", parts[0]);
                yield o == null
                        ? text
                        : o.evidence().stream() // what it showed, while it is kept (C10: a failure reads as one)
                                .filter(v -> v.id().equals(parts[0]) && v.failBefore() == null)
                                .findFirst()
                                .map(v -> text + " · " + AdeObjectiveSection.foundText(v))
                                .orElse(text);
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
            case PLAN_EDIT -> {
                String[] parts = e.detail().split(" ", 3);
                yield parts.length < 3 || !PLAN_EDITS.contains(parts[1])
                        ? "…"
                        : tr("ade.objective.event.planEdit." + parts[1], parts[2]);
            }
            case CHECKPOINT -> {
                String[] parts = e.detail().split("=", 2);
                yield tr(
                        "ade.objective.event.checkpoint",
                        parts[0].replace(",", ", "),
                        parts.length == 2 ? parts[1] : "?");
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
                int eq = e.detail().lastIndexOf('='); // an intent may have one too (C7)
                String key = eq < 0 ? e.detail() : e.detail().substring(0, eq);
                String ref = key.substring(key.indexOf(':') + 1);
                String name = ref.equals("-")
                        ? AdeObjectiveReview.restTitle(key)
                        : o == null
                                ? ref
                                : key.startsWith("agent:")
                                        ? AdeObjectivePlan.ownerText(o, ref)
                                        : o.plan().live().stream() // an intent as its step words it
                                                .map(PlanStep::intent)
                                                .filter(i -> key.startsWith("intent:") && i.equalsIgnoreCase(ref))
                                                .findFirst()
                                                .orElse(ref);
                yield tr(
                        "revision".equals(e.detail().substring(eq + 1))
                                ? "ade.objective.event.review.revision"
                                : "ade.objective.event.review.accepted",
                        name);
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
            case DECISION_EXPIRED -> tr("ade.objective.event.decisionExpired", e.detail());
            case DECISION_RECORDED -> tr("ade.objective.event.decisionRecorded", e.detail());
            case ROLE -> {
                String[] parts = e.detail().split("=", 2);
                Role.Kind kind = Role.Kind.parse(parts.length == 2 ? parts[1] : null);
                yield kind == null ? "…" : tr("ade.objective.event.role." + kind.key());
            }
            case ASSIGNED -> {
                String[] parts = e.detail().split("=", 2);
                yield tr("ade.objective.event.assigned", parts[0], ownerNamed(o, parts.length == 2 ? parts[1] : ""));
            }
            case ROLE_MERGED, ROLE_UPDATED, ROLE_ALLOWED -> {
                String[] parts = e.detail().split("=", 2);
                String key = e.kind() == ObjectiveEvent.Kind.ROLE_MERGED
                        ? "ade.objective.event.roleMerged"
                        : e.kind() == ObjectiveEvent.Kind.ROLE_UPDATED
                                ? "ade.objective.event.roleUpdated"
                                : "ade.objective.event.roleAllowed";
                yield tr(
                        key,
                        o == null ? "…" : AdeObjectivePlan.ownerText(o, parts[0]),
                        parts.length == 2 ? parts[1] : "?");
            }
            case STAGE -> { // C9
                boolean you = e.detail().endsWith(" you");
                String number = you ? e.detail().substring(0, e.detail().length() - 4) : e.detail();
                boolean past = o != null
                        && number.equals(String.valueOf(o.recipe().stages().size() + 1));
                yield past
                        ? tr("ade.objective.event.stagesPassed")
                        : tr(you ? "ade.objective.event.stageYou" : "ade.objective.event.stage", number);
            }
            case BREACH -> {
                String[] parts = e.detail().split("=", 2);
                yield tr("ade.objective.event.breach", parts.length == 2 ? parts[1] : "?");
            }
            case REPORT -> {
                String[] parts = e.detail().split("=", 2);
                yield tr(
                        "ade.objective.event.report",
                        o == null || parts.length < 2 ? "…" : AdeObjectivePlan.ownerText(o, parts[1]));
            }
            case BUDGET_SET -> tr("ade.objective.event.budgetSet");
            case BUDGET -> tr("ade.objective.event.budget." + budgetKey(e.detail()));
            case PLAN_APPROVED -> tr("ade.objective.event.planApproved");
            case RESTORED -> tr("ade.objective.event.restored", pointName(o, pointOf(e)));
            case TAKEN_OVER -> tr("ade.objective.event.takenOver");
            case GIVEN_BACK ->
                e.detail().isEmpty()
                        ? tr("ade.objective.event.givenBackUnknown")
                        : tr("ade.objective.event.givenBack", Integer.parseInt(e.detail()));
            case HANDED_OFF -> {
                String[] parts = e.detail().split("=", 2);
                yield tr(
                        "ade.objective.event.handedOff",
                        com.editora.agent.AcpAgentRegistry.from(parts.length == 2 ? parts[1] : "")
                                .displayName());
            }
            case FORKED -> tr("ade.objective.event.forked", pointName(o, pointOf(e)));
            case FORK_OF -> tr("ade.objective.event.forkOf", pointName(null, pointOf(e)));
            case CONTEXT -> {
                String[] parts = e.detail().split("=", 2);
                yield tr(
                        switch (parts[0]) {
                            case "PINNED" -> "ade.objective.event.pinned";
                            case "LEFT_OUT" -> "ade.objective.event.leftOut";
                            default -> "ade.objective.event.unmarked";
                        },
                        parts.length == 2 ? parts[1] : "");
            }
            case OTHER -> "…";
        };
    }

    /** The point of a timeline {@code e} names (C10). */
    private static String pointOf(ObjectiveEvent e) {
        int eq = e.detail().lastIndexOf('=');
        return eq < 0 ? e.detail() : e.detail().substring(0, eq);
    }

    /** Point {@code id} of {@code o}'s timeline in words (C10): a role's turn by the role's name. */
    static String pointName(@Nullable Objective o, String id) {
        if (id.equals(com.editora.objective.Timeline.START)) {
            return tr("ade.timeline.point.start");
        }
        int hash = id.lastIndexOf('#');
        if (hash < 0) {
            return tr("ade.timeline.point.kept", id.replaceFirst("^k", ""));
        }
        String run = id.substring(0, hash);
        String turn = id.substring(hash + 1);
        return o == null || o.role(run).isEmpty() && !o.ledBefore(run)
                ? tr("ade.timeline.point.turn", turn)
                : tr("ade.timeline.point.roleTurn", AdeObjectivePlan.ownerText(o, run), turn);
    }

    /** The run of {@code o} its agents name {@code name} ({@link Objective#ownerName}), in the app's words. */
    private static String ownerNamed(@Nullable Objective o, String name) {
        return o == null
                ? name
                : o.ownerNamed(name)
                        .map(run -> AdeObjectivePlan.ownerText(o, run))
                        .orElse(name);
    }

    /** {@code key} when it names a limit, else {@link Budget#TURNS}: a newer build's limit is said as one. */
    static String budgetKey(String key) {
        return switch (key) {
            case Budget.MINUTES, Budget.COST -> key;
            default -> Budget.TURNS;
        };
    }
}
