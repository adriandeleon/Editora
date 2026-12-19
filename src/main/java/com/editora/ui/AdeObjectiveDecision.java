package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.BiConsumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Decision;

import static com.editora.i18n.Messages.tr;

/**
 * One open decision on the objective card (O3, docs/design/ade/objectives.md): the agent's question, what it knows, its
 * options with their trade-offs (the one it recommends marked in words, not only by colour), the risk, and the
 * developer's answers: an option, their own words, Reject (with the words as the reason) or Defer. Nothing here answers
 * by itself. FX thread.
 */
final class AdeObjectiveDecision extends VBox {

    static final String STYLE = "ade-objective-decision";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    /** The developer's own answer, or the reason for a rejection. */
    final TextField own = new TextField();

    final Button answer = new Button(tr("ade.objective.decision.answer"));
    final Button reject = new Button(tr("ade.objective.decision.reject"));
    final Button defer = new Button(tr("ade.objective.decision.defer"));

    /** The decision it shows. */
    final String decisionId;

    /** What the keyboard goes to when a notification opens it: the recommended option, else the first, else Answer. */
    private javafx.scene.control.@org.jspecify.annotations.Nullable Control first;

    /**
     * {@code d}, answered through {@code answered} (the status and the text: the option's label, the developer's own
     * words, or the reason).
     */
    AdeObjectiveDecision(Decision d, BiConsumer<Decision.Status, String> answered) {
        getStyleClass().add(STYLE);
        decisionId = d.id();
        if (d.pending()) {
            getStyleClass().add("needs-you"); // it holds the objective: amber, as a wait on you is
        }
        setAccessibleRole(AccessibleRole.TEXT);
        String when = TIME.format(Instant.ofEpochMilli(d.askedAt()).atZone(ZoneId.systemDefault()));
        Label heading = new Label(tr("ade.objective.decision.heading", d.id(), when));
        heading.getStyleClass().add("ade-objective-decision-heading");
        HBox head = UiZoom.spacing(new HBox(heading), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        if (d.status() == Decision.Status.DEFERRED) {
            Label deferred = new Label(tr("ade.objective.decision.deferred"));
            deferred.getStyleClass().add("ade-objective-decision-deferred");
            head.getChildren().add(deferred);
        }
        Label question = new Label(d.question());
        question.getStyleClass().add("ade-objective-decision-question");
        question.setWrapText(true);
        getChildren().addAll(head, question);
        if (!d.context().isEmpty()) {
            Label context = new Label(d.context());
            context.getStyleClass().add("ade-objective-decision-context");
            context.setWrapText(true);
            getChildren().add(context);
        }
        for (int i = 0; i < d.options().size(); i++) {
            Decision.Option option = d.options().get(i);
            boolean recommended = i == d.recommended();
            Button choose = new Button(option.label());
            choose.getStyleClass().add("ade-objective-decision-option");
            if (first == null || recommended) {
                first = choose;
            }
            if (recommended) {
                choose.getStyleClass().add("accent");
            }
            choose.setMinWidth(Region.USE_PREF_SIZE);
            choose.setAccessibleText(tr("ade.objective.decision.choose", option.label()));
            choose.setOnAction(e -> answered.accept(Decision.Status.CHOSEN, option.label()));
            HBox row = UiZoom.spacing(new HBox(choose), 8);
            row.setAlignment(Pos.CENTER_LEFT);
            if (recommended) {
                Label tag = new Label(tr("ade.objective.decision.recommended"));
                tag.getStyleClass().add("ade-objective-decision-recommended");
                tag.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(tag);
            }
            if (!option.tradeoffs().isEmpty()) {
                Label tradeoffs = new Label(option.tradeoffs());
                tradeoffs.getStyleClass().add("ade-objective-decision-tradeoffs");
                tradeoffs.setWrapText(true);
                tradeoffs.setMinWidth(0);
                HBox.setHgrow(tradeoffs, Priority.ALWAYS);
                row.getChildren().add(tradeoffs);
            }
            getChildren().add(row);
        }
        if (!d.risk().isEmpty()) {
            Label risk = new Label(tr("ade.objective.decision.risk", d.risk()));
            risk.getStyleClass().add("ade-objective-decision-risk");
            risk.setWrapText(true);
            getChildren().add(risk);
        }
        own.setPromptText(tr("ade.objective.decision.ownAnswer"));
        own.setAccessibleText(tr("ade.objective.decision.ownAnswer"));
        own.getStyleClass().add("ade-objective-decision-own");
        HBox.setHgrow(own, Priority.ALWAYS);
        own.setMinWidth(UiZoom.px(80)); // a narrow column (a side pane open) narrows the field, never cuts Defer off
        own.setPrefColumnCount(8);
        answer.disableProperty().bind(own.textProperty().isEmpty());
        answer.setOnAction(e -> answered.accept(Decision.Status.ANSWERED, own.getText()));
        own.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !own.getText().isBlank()) {
                e.consume();
                answered.accept(Decision.Status.ANSWERED, own.getText());
            }
        });
        reject.setOnAction(e -> answered.accept(Decision.Status.REJECTED, own.getText()));
        ControlNames.tip(reject, tr("ade.objective.decision.reject.tip"));
        defer.setOnAction(e -> answered.accept(Decision.Status.DEFERRED, ""));
        ControlNames.tip(defer, tr("ade.objective.decision.defer.tip"));
        boolean deferred = d.status() == Decision.Status.DEFERRED;
        defer.setVisible(!deferred);
        defer.setManaged(!deferred);
        for (Button b : new Button[] {answer, reject, defer}) {
            b.getStyleClass().add("ade-objective-action");
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        HBox bar = UiZoom.spacing(new HBox(own, answer, reject, defer), 6);
        bar.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(bar);
        UiZoom.spacing(this, 4);
        setAccessibleText(tr("ade.objective.decision.heading", d.id(), when) + ": " + d.question());
    }

    /** Puts the keyboard on its recommended option, else its first, else its own answer (a notification's link, O7). */
    void focusAnswer() {
        javafx.scene.control.Control target = first != null ? first : own;
        target.requestFocus();
    }
}
