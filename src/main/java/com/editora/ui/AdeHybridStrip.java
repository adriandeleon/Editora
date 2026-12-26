package com.editora.ui;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Decision;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveState;
import com.editora.objective.Plan;
import com.editora.objective.PlanStep;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The objective beside the source (C12, docs/design/ade/objectives.md): what an IDE window in Hybrid shows over its
 * editor. One line says the objective, its state and the step its agent is at; the other the folder both work in, what
 * to tell the agent, and Take Over or Resume. FX thread.
 */
final class AdeHybridStrip extends VBox {

    /** What the strip does; each is given the objective as it is then. */
    interface Actions {
        void takeOver(Objective o);

        void resume(Objective o);

        void showChanges(Objective o);

        /** Sends {@code text} to the lead; false when it could not go, which is said. */
        boolean steer(Objective o, String text);

        /** Shows the objective in the ADE window, at the decision it waits for when it does. */
        void showInAde(Objective o);

        /** Back to the IDE alone. */
        void close();
    }

    private final Actions actions;
    private final Label outcome = new Label();
    private final Label state = new Label();
    private final Label step = new Label();
    private final Label place = new Label();
    private final Label note = new Label();
    private final TextField steering = new TextField();
    private final Button send = new Button(tr("ade.hybrid.send"));
    private final Button takeOver = new Button(tr("ade.takeOver.button"));
    private final Button resume = new Button(tr("ade.objective.resume"));
    private final Button changes = new Button(tr("ade.takeOver.changes"));
    private final Button inAde = new Button(tr("ade.hybrid.inAde"));
    private @Nullable Objective shown;

    AdeHybridStrip(Actions actions) {
        this.actions = actions;
        getStyleClass().add("hybrid-strip");
        setAccessibleRole(AccessibleRole.TEXT);
        Label glyph = new Label("◎");
        glyph.getStyleClass().add("hybrid-glyph");
        outcome.getStyleClass().add("hybrid-outcome");
        state.getStyleClass().add("hybrid-state");
        state.setMinWidth(Region.USE_PREF_SIZE);
        step.getStyleClass().add("hybrid-muted");
        place.getStyleClass().add("hybrid-place");
        note.getStyleClass().add("hybrid-muted");
        outcome.setMinWidth(60);
        step.setMinWidth(0);
        place.setMinWidth(60);
        note.setWrapText(true);
        HBox.setHgrow(step, Priority.ALWAYS);
        step.setMaxWidth(Double.MAX_VALUE);
        Button close = new Button("✕");
        close.getStyleClass().addAll("flat", "hybrid-close");
        close.setMinWidth(Region.USE_PREF_SIZE);
        close.setAccessibleText(tr("ade.hybrid.close"));
        ControlNames.tip(close, tr("ade.hybrid.close"));
        close.setOnAction(e -> actions.close());
        HBox top = UiZoom.spacing(new HBox(glyph, outcome, state, step, inAde, close), 8);
        top.setAlignment(Pos.CENTER_LEFT);

        steering.setAccessibleText(tr("ade.hybrid.steer"));
        steering.setMinWidth(80);
        HBox.setHgrow(steering, Priority.ALWAYS);
        steering.setOnAction(e -> steer());
        send.setOnAction(e -> steer());
        takeOver.setOnAction(e -> act(actions::takeOver));
        resume.setOnAction(e -> act(actions::resume));
        changes.setOnAction(e -> act(actions::showChanges));
        inAde.setOnAction(e -> act(actions::showInAde));
        ControlNames.tip(takeOver, tr("ade.takeOver.tip"));
        ControlNames.tip(resume, tr("ade.takeOver.resume.tip"));
        ControlNames.tip(inAde, tr("ade.hybrid.inAde.tip"));
        for (Button b : java.util.List.of(send, takeOver, resume, changes, inAde)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.getStyleClass().add("hybrid-action");
        }
        HBox bottom = UiZoom.spacing(new HBox(place, steering, send, takeOver, changes, resume), 8);
        bottom.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(this, 4);
        UiZoom.padding(this, 6, 10, 6, 10);
        getChildren().addAll(top, bottom, note);
    }

    private void act(java.util.function.Consumer<Objective> action) {
        Objective o = shown;
        if (o != null) {
            action.accept(o);
        }
    }

    private void steer() {
        Objective o = shown;
        String text = steering.getText().strip();
        if (o != null && !text.isEmpty() && actions.steer(o, text)) {
            steering.clear();
        }
    }

    /** Shows {@code o}, whose lead works in {@code where}, {@code path} in full. What is being typed stays. */
    void show(Objective o, String where, String path) {
        shown = o;
        outcome.setText(o.outcome());
        ControlNames.tip(outcome, o.outcome());
        String words = AdeObjectiveCard.stateText(o);
        state.setText(words);
        state.getStyleClass().removeAll("needs-you", "working");
        boolean waits = o.state() == ObjectiveState.WAITING_FOR_DECISION || o.state() == ObjectiveState.PAUSED;
        if (waits) {
            state.getStyleClass().add("needs-you");
        } else if (!o.state().terminal()) {
            state.getStyleClass().add("working");
        }
        String at = stepText(o);
        step.setText(at);
        ControlNames.tip(step, at.isEmpty() ? null : at);
        place.setText(where);
        ControlNames.tip(place, path);
        place.setAccessibleText(where + ", " + path);
        boolean ended = o.state().terminal();
        boolean on = o.handover().on();
        boolean ready = o.handover().ready();
        shown(takeOver, !ended && !on);
        shown(changes, ready);
        shown(resume, ready || (!on && o.state() == ObjectiveState.PAUSED));
        resume.getStyleClass().remove("accent");
        if (ready) {
            resume.getStyleClass().add("accent");
        }
        boolean open = !ended && !on;
        steering.setDisable(!open);
        send.setDisable(!open);
        steering.setPromptText(
                tr(open ? "ade.hybrid.steer" : ended ? "ade.hybrid.steer.ended" : "ade.hybrid.steer.taken"));
        String said = noteText(o);
        note.setText(said);
        shown(note, !said.isEmpty());
        setAccessibleText(String.join(", ", o.outcome(), words, where));
    }

    /** What is said under the strip: who has the files while they are taken over, or the question that waits. */
    private static String noteText(Objective o) {
        if (o.state().terminal()) {
            return "";
        }
        if (o.handover().on()) {
            return tr(o.handover().ready() ? "ade.takeOver.on" : "ade.takeOver.taking");
        }
        java.util.List<Decision> waiting = o.pendingDecisions();
        return waiting.isEmpty()
                ? ""
                : tr("ade.hybrid.decision", waiting.getFirst().question());
    }

    /** The step its lead is at, or the next one, with how many are done; empty with no plan. Pure. */
    static String stepText(Objective o) {
        java.util.List<PlanStep> live = o.plan().live();
        if (live.isEmpty()) {
            return "";
        }
        int done = Plan.doneCount(o);
        PlanStep now = live.stream()
                .filter(s -> s.status() == PlanStep.Status.IN_PROGRESS)
                .findFirst()
                .or(() -> live.stream()
                        .filter(s -> Plan.state(s, o) != Plan.StepState.DONE)
                        .findFirst())
                .orElse(null);
        return now == null
                ? tr("ade.hybrid.steps", done, live.size())
                : tr("ade.hybrid.step", done, live.size(), now.text());
    }

    private static void shown(javafx.scene.Node node, boolean on) {
        node.setVisible(on);
        node.setManaged(on);
    }

    /** Puts the keyboard in the steering field, or on Resume while the developer has the files. */
    void enter() {
        (resume.isVisible() && steering.isDisabled() ? resume : steering).requestFocus();
    }

    // --- tests --------------------------------------------------------------------------------------------------

    @Nullable
    Objective objective() {
        return shown;
    }

    TextField steering() {
        return steering;
    }

    Button sendButton() {
        return send;
    }

    Button takeOverButton() {
        return takeOver;
    }

    Button resumeButton() {
        return resume;
    }

    Button changesButton() {
        return changes;
    }

    String placeText() {
        return place.getText();
    }

    String noteShown() {
        return note.isVisible() ? note.getText() : "";
    }
}
