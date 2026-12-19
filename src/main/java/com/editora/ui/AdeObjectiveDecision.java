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
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Decision;
import com.editora.objective.Objective;

import static com.editora.i18n.Messages.tr;

/**
 * One open decision on the objective card (O3, docs/design/ade/objectives.md): the agent's question, what it knows, its
 * options with their trade-offs (the one it recommends marked in words, not only by colour), the risk, what it touches,
 * what waits for it and its time limit (C6), and the developer's answers: an option, their own words, Reject (with the
 * words as the reason), or Defer, keeping what it blocks blocked or letting the agent go on without it. Nothing here
 * answers by itself. The card shows it, and so does Mission Control. FX thread.
 */
final class AdeObjectiveDecision extends VBox {

    static final String STYLE = "ade-objective-decision";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    /** The developer's own answer, or the reason for a rejection. */
    final TextField own = new TextField();

    final Button answer = new Button(tr("ade.objective.decision.answer"));
    final Button reject = new Button(tr("ade.objective.decision.reject"));

    /** Defer, keep blocked (C6): what it blocks waits until it is answered. */
    final Button hold = new Button(tr("ade.objective.decision.hold"));

    /** Defer, go on: the agent goes on with what does not need it. */
    final Button defer = new Button(tr("ade.objective.decision.defer"));

    /** The decision it shows. */
    final String decisionId;

    /** The components it touches, what waits for it and its time limit, a line each (C6). */
    private final java.util.List<Label> facts = new java.util.ArrayList<>();

    /** What the keyboard goes to when a notification opens it: the recommended option, else the first, else Answer. */
    private javafx.scene.control.@org.jspecify.annotations.Nullable Control first;

    /**
     * {@code d} of {@code o}, answered through {@code answered} (the status and the text: the option's label, the developer's own
     * words, or the reason).
     */
    AdeObjectiveDecision(Objective o, Decision d, BiConsumer<Decision.Status, String> answered) {
        getStyleClass().add(STYLE);
        decisionId = d.id();
        if (d.holds()) {
            getStyleClass().add("needs-you"); // it holds the objective: amber, as a wait on you is
        }
        setAccessibleRole(AccessibleRole.TEXT);
        String when = TIME.format(Instant.ofEpochMilli(d.askedAt()).atZone(ZoneId.systemDefault()));
        Label heading = new Label(tr("ade.objective.decision.heading", d.id(), when));
        heading.getStyleClass().add("ade-objective-decision-heading");
        HBox head = UiZoom.spacing(new HBox(heading), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        String aside = switch (d.status()) {
            case DEFERRED -> tr("ade.objective.decision.deferred");
            case HELD -> tr("ade.objective.decision.held");
            case EXPIRED -> tr("ade.objective.decision.expired");
            case PENDING, CHOSEN, REJECTED, ANSWERED -> "";
        };
        if (!aside.isEmpty()) {
            Label deferred = new Label(aside);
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
        if (!d.affects().isEmpty()) {
            fact(tr("ade.objective.decision.affects", String.join(", ", d.affects())));
        }
        if (d.holds()) {
            fact(
                    d.blocks().isEmpty()
                            ? tr("ade.objective.decision.blocksAll")
                            : tr("ade.objective.decision.blocks", stepsText(o, d)));
        }
        if (d.expiresAt() > 0 && d.status() == Decision.Status.PENDING) {
            fact(tr("ade.objective.decision.expires", timeText(d.expiresAt(), d.askedAt())));
        } else if (d.status() == Decision.Status.EXPIRED) {
            fact(tr("ade.objective.decision.expiredAt", timeText(d.expiresAt(), d.askedAt())));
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
        defer.setVisible(d.status() != Decision.Status.DEFERRED);
        defer.setManaged(defer.isVisible());
        hold.setOnAction(e -> answered.accept(Decision.Status.HELD, ""));
        ControlNames.tip(hold, tr("ade.objective.decision.hold.tip"));
        hold.setVisible(d.holds() && d.status() != Decision.Status.HELD); // the agent went on without a deferred one
        hold.setManaged(hold.isVisible());
        for (Button b : new Button[] {answer, reject, hold, defer}) {
            b.getStyleClass().add("ade-objective-action");
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        HBox words = UiZoom.spacing(new HBox(own, answer), 6);
        words.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(words);
        // The other answers wrap under the words: beside them, a narrow column would cut the last one off (C6).
        FlowPane bar = new FlowPane(reject, hold, defer);
        bar.setHgap(UiZoom.px(6));
        bar.setVgap(UiZoom.px(6));
        bar.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(bar);
        UiZoom.spacing(this, 4);
        setAccessibleText(tr("ade.objective.decision.heading", d.id(), when) + ": " + d.question());
    }

    private void fact(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("ade-objective-decision-fact");
        l.setWrapText(true);
        facts.add(l);
        getChildren().add(l);
    }

    /** The plan's steps {@code d} blocks, each its id and text; a step dropped since by its id alone. */
    private static String stepsText(Objective o, Decision d) {
        return d.blocks().stream()
                .map(id -> o.plan()
                        .step(id)
                        .filter(s -> !s.dropped())
                        .map(s -> id + " " + s.text())
                        .orElse(id))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    /** {@code at} as a time of day, with its date when it is another day than {@code from}. */
    static String timeText(long at, long from) {
        java.time.ZonedDateTime when = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        boolean sameDay = when.toLocalDate()
                .equals(Instant.ofEpochMilli(from)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate());
        return (sameDay ? TIME : DAY_TIME).format(when);
    }

    /** What it touches, what waits for it and its time limit, as shown (C6; tests). */
    java.util.List<String> facts() {
        return facts.stream().map(Label::getText).toList();
    }

    /** What the developer is typing: the words, where the caret is, and whether the keyboard is there. */
    record Typed(String text, int caret, boolean typing) {}

    /** What is typed here now: taken before another view of the same decision replaces this one. */
    Typed typed() {
        // the scene's own word, not isFocused: that is false while another app's window is in front
        boolean typing = own.getScene() != null && own.getScene().getFocusOwner() == own;
        return new Typed(own.getText(), own.getCaretPosition(), typing);
    }

    /** Goes on with what was typed in the view this one replaces; call once it is shown. */
    void goOnWith(Typed was) {
        own.setText(was.text());
        if (was.typing()) {
            own.applyCss(); // its skin now: one made after the focus came would take the caret to the start
            own.requestFocus();
        }
        own.positionCaret(was.caret());
    }

    /** Puts the keyboard on its recommended option, else its first, else its own answer (a notification's link, O7). */
    void focusAnswer() {
        javafx.scene.control.Control target = first != null ? first : own;
        target.requestFocus();
    }
}
