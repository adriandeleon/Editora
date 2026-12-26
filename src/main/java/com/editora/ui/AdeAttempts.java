package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Attempts;
import com.editora.objective.Evidence;
import com.editora.objective.Objective;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The attempts at one objective beside each other, over its changes (C13): who makes each, where it stands and what it
 * has to show (criteria met, the newest observed test run, files, turns and cost), with its differences from the one
 * shown, its session, and Keep This One. Hidden while there is one attempt. FX thread.
 */
final class AdeAttempts extends VBox {

    private final AdeObjectives objectives;

    /** What the rows were filled from, to fill them again only when it changed. */
    private List<Objective> filled = List.of();

    private String filledFor = "";

    AdeAttempts(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-attempts");
        UiZoom.spacing(this, 6);
        setVisible(false);
        setManaged(false);
    }

    /** Shows the attempts at {@code o}'s objective, {@code o} the one the others are compared with. */
    void show(Objective o) {
        List<Objective> all = objectives.coordination().attempts(o);
        boolean several = all.size() > 1;
        setVisible(several);
        setManaged(several);
        if (!several) {
            filled = List.of();
            getChildren().clear();
            return;
        }
        if (all.equals(filled) && o.id().equals(filledFor)) {
            return;
        }
        String focused = focusedKey();
        filled = all;
        filledFor = o.id();
        Label heading = AdeObjectiveSection.heading(tr("ade.attempt.heading", all.size()));
        getChildren().setAll(heading);
        for (Objective x : all) {
            getChildren().add(row(o, x, all));
        }
        if (focused != null) {
            lookupAll(".ade-objective-action").stream()
                    .filter(n -> focused.equals(n.getUserData()))
                    .findFirst()
                    .ifPresent(Node::requestFocus);
        }
    }

    /** The key of the button of it that has the keyboard; null for none. */
    private @Nullable String focusedKey() {
        Node at = getScene() == null ? null : getScene().getFocusOwner();
        return at != null
                        && at.getUserData() instanceof String key
                        && lookupAll(".ade-objective-action").contains(at)
                ? key
                : null;
    }

    private Node row(Objective shown, Objective x, List<Objective> all) {
        AdeCoordination coordination = objectives.coordination();
        boolean here = x.id().equals(shown.id());
        String name = AdeCoordination.attemptName(all, x);
        Label title = new Label(
                (here ? tr("ade.attempt.this", name) : name) + " · " + who(x) + " · " + AdeObjectiveCard.stateText(x));
        title.getStyleClass().add("ade-attempt-title");
        title.setWrapText(true);
        Label score = new Label(scoreText(Attempts.score(x)));
        score.getStyleClass().add("ade-attempt-score");
        score.setWrapText(true);
        FlowPane actions = new FlowPane(UiZoom.px(6), UiZoom.px(4));
        actions.setAlignment(Pos.CENTER_LEFT);
        if (!here) {
            actions.getChildren().add(action("compare", x, name, "ade.timeline.compare", null, () -> {
                Objective now = objectives.find(shown.id());
                coordination.compare(now == null ? shown : now, x);
            }));
            actions.getChildren()
                    .add(action(
                            "show",
                            x,
                            name,
                            "ade.radar.show",
                            null,
                            () -> objectives.open(x.id(), AdeObjectives.Focus.REVIEW, "")));
        }
        if (!x.state().terminal()) {
            actions.getChildren()
                    .add(action(
                            "keep",
                            x,
                            name,
                            "ade.attempt.keep",
                            coordination.keepUnavailable(x),
                            () -> coordination.keep(x)));
        }
        VBox row = new VBox(title, score);
        if (!actions.getChildren().isEmpty()) {
            row.getChildren().add(actions);
        }
        UiZoom.spacing(row, 2);
        row.getStyleClass().add("ade-attempt");
        if (here) {
            row.getStyleClass().add("ade-attempt-here");
        }
        row.setAccessibleText(title.getText() + ", " + score.getText());
        return row;
    }

    private static Button action(
            String id, Objective x, String name, String key, @Nullable String why, Runnable pressed) {
        Button b = new Button(tr(key));
        b.getStyleClass().add("ade-objective-action");
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setUserData(id + ":" + x.id());
        ControlNames.tip(b, tr(why == null ? key + ".tip" : why));
        b.setAccessibleText(tr(key) + ": " + name + (why == null ? "" : ", " + tr(why)));
        if (why != null) {
            b.getStyleClass().add("unavailable"); // pressed, it says why
        }
        b.setOnAction(e -> pressed.run());
        return b;
    }

    /** The agent that leads {@code x}, with its model when one was chosen. */
    private String who(Objective x) {
        SessionRecord lead = objectives.record(com.editora.objective.ObjectiveAttention.leadRun(x));
        if (lead == null) {
            return tr("ade.objective.plan.lead");
        }
        String agent = com.editora.agent.AcpAgentRegistry.from(lead.agentId()).displayName();
        String model = objectives.leadModel(x);
        return model.isEmpty()
                ? agent
                : tr("ade.handOff.model", agent, AdeObjectiveCard.modelName(objectives.roleModels(x), model));
    }

    /** What an attempt has to show, in words; each part only when it has one, but for the tests. */
    static String scoreText(Attempts.Score s) {
        List<String> parts = new ArrayList<>();
        if (s.criteria() > 0) {
            parts.add(tr("ade.mission.criteria", s.met(), s.criteria()));
        }
        Evidence tests = s.tests();
        if (tests == null) {
            parts.add(tr("ade.attempt.noTests"));
        } else {
            String text = tr("ade.attempt.tests", tests.passed(), tests.failed());
            parts.add(tests.stale() ? text + " (" + tr("ade.objective.evidence.stale") + ")" : text);
        }
        parts.add(tr("ade.objective.changes.files", s.files()));
        parts.add(tr("ade.attempt.turns", s.turns()));
        if (s.cost() > 0) {
            parts.add(AdeObjectiveCard.money(s.cost()));
        }
        return String.join(" · ", parts);
    }

    // ---- for tests ----

    /** The attempts' first lines, in order. */
    List<String> titles() {
        return lookupAll(".ade-attempt-title").stream()
                .map(n -> ((Label) n).getText())
                .toList();
    }

    /** Button {@code id} ({@code compare}, {@code show}, {@code keep}) of objective {@code objectiveId}; null for none. */
    @Nullable
    Button button(String id, String objectiveId) {
        return lookupAll(".ade-objective-action").stream()
                .filter(n -> Objects.equals(n.getUserData(), id + ":" + objectiveId))
                .map(Button.class::cast)
                .findFirst()
                .orElse(null);
    }
}
