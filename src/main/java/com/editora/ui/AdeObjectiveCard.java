package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Criterion;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveTransitions;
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
    private final VBox criteria = new VBox();
    private final VBox events = new VBox();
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
        actions = UiZoom.spacing(new HBox(accept, edit, cancel, giveUp), 6);
        actions.setAlignment(Pos.CENTER_LEFT);
        Label recent = new Label(tr("ade.objective.recent"));
        recent.getStyleClass().add("ade-objective-heading");
        criteria.getStyleClass().add("ade-objective-criteria");
        events.getStyleClass().add("ade-objective-events");
        policy.getStyleClass().add("ade-objective-policy");
        policy.setWrapText(true);
        details.getChildren().addAll(policy, criteria, actions, recent, events);
        details.getStyleClass().add("ade-objective-details");
        UiZoom.spacing(details, 6);
        decisions.getStyleClass().add("ade-objective-decisions");
        UiZoom.spacing(decisions, 8);
        getChildren().addAll(line, decisions, details);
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
        boolean open = objectives.expanded(o.id());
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
        if (was == null || !was.criteria().equals(o.criteria()) || was.state().terminal() != ended) {
            fillCriteria(o, ended);
        }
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
    }

    /** The objective whose decisions {@link #decisions} shows. */
    private @org.jspecify.annotations.Nullable String decisionsOf;

    /** The decision views shown (tests). */
    java.util.List<AdeObjectiveDecision> decisionViews() {
        return decisions.getChildren().stream()
                .map(AdeObjectiveDecision.class::cast)
                .toList();
    }

    private void fillCriteria(Objective o, boolean ended) {
        criteria.getChildren().clear();
        for (Criterion c : o.criteria()) {
            CheckBox box = new CheckBox(c.id() + "  " + c.text());
            box.setWrapText(true);
            box.setSelected(c.met());
            box.setDisable(ended);
            box.getStyleClass().add("ade-objective-criterion");
            box.setOnAction(e -> act(now -> objectives.setCriterion(now, c.id(), box.isSelected())));
            criteria.getChildren().add(box);
        }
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
                yield tr("MET".equals(status) ? "ade.objective.event.met" : "ade.objective.event.unmet", parts[0]);
            }
            case REVISED -> tr("ade.objective.event.revised", e.detail());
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
            case OTHER -> "…";
        };
    }
}
