package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpQuestions;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The questions of an agent's question request ({@link AcpQuestions}), on its card ({@link AgentPermissionCard}): each
 * question under its header chip, its options as radio buttons (one answer) or check boxes (any number), each with what
 * it means under it, then "Other" with a field for an answer of the user's own. A question whose options have previews
 * shows the preview of the option focused (or picked) under them, in monospace. Answer sends the answers; Decline says
 * the user will not answer.
 *
 * <p>Keys, while one of its controls has the focus: ↑ and ↓ move from option to option, across the questions; Space
 * picks the option focused (or ticks it); Enter picks it too, then answers once every question has an answer, else
 * goes on to the next question without one; Esc declines (in the Other field with text in it, Esc goes back to its
 * option first). It never takes the focus by itself.
 */
final class AgentQuestionForm extends VBox {

    /** One question's controls. */
    private static final class Asked {
        final AcpQuestions.Question question;
        /** The options' controls, then Other's when offered: radio buttons or check boxes. None for a typed one. */
        final List<ButtonBase> choices = new ArrayList<>();

        /** The Other field, or the field a typed question's answer goes in: dots for a secret one. */
        final TextField other;

        final @Nullable Label preview;
        /** Other's choice, when the question offers Other. */
        @Nullable
        ButtonBase otherChoice;

        Asked(AcpQuestions.Question question, @Nullable Label preview) {
            this.question = question;
            this.preview = preview;
            this.other = question.input().secret() ? new javafx.scene.control.PasswordField() : new TextField();
        }

        /** How many options are picked. */
        int picks() {
            int n = 0;
            for (int i = 0; i < question.options().size(); i++) {
                if (selected(choices.get(i))) {
                    n++;
                }
            }
            return n;
        }

        /** The answer: the labels picked, and the Other text when Other is picked; a typed question's text; "". */
        String answer() {
            String typed = other.getText() == null ? "" : other.getText().strip();
            if (question.typed()) {
                return typed;
            }
            List<String> picked = new ArrayList<>();
            for (int i = 0; i < question.options().size(); i++) {
                if (selected(choices.get(i))) {
                    picked.add(question.options().get(i).label());
                }
            }
            ButtonBase o = otherChoice;
            if (o != null && selected(o) && !typed.isEmpty()) {
                picked.add(typed);
            }
            return String.join(AcpQuestions.JOIN, picked);
        }

        /** Whether its answer will do: given, or optional; and within what the question allows. */
        boolean answered() {
            return AcpQuestions.valid(question, answer(), picks());
        }

        /** The controls ↑ and ↓ move through: its options, Other's, then its field when it has one. */
        List<Node> stops() {
            List<Node> out = new ArrayList<>(choices);
            if (question.typed() || otherChoice != null) {
                out.add(other);
            }
            return out;
        }
    }

    private final List<Asked> asked = new ArrayList<>();
    private final Button submit = new Button(tr("agent.question.submit"));
    private final Button decline = new Button(tr("agent.question.decline"));
    private final Consumer<Map<String, String>> onAnswer;
    private final Runnable onDecline;
    /** Answer and Decline, under the questions; the decision dock moves them up into its row ({@link #compact}). */
    private final HBox actions;

    AgentQuestionForm(
            List<AcpQuestions.Question> questions, Consumer<Map<String, String>> onAnswer, Runnable onDecline) {
        this.onAnswer = onAnswer;
        this.onDecline = onDecline;
        getStyleClass().add("agent-question-form");
        UiZoom.spacing(this, 10);
        setAccessibleText(tr("agent.question.answers"));
        for (AcpQuestions.Question q : questions) {
            getChildren().add(questionBox(q));
        }
        submit.getStyleClass().addAll("agent-permission-option", "accent");
        submit.setDefaultButton(false);
        submit.setOnAction(e -> submit());
        decline.getStyleClass().add("agent-permission-option");
        decline.setOnAction(e -> onDecline.run());
        actions = UiZoom.spacing(new HBox(submit, decline), 6);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.getStyleClass().add("agent-question-actions");
        getChildren().add(actions);
        refresh();
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
    }

    /**
     * The decision dock's form (P3, the ADE only): tighter rows, and no Answer and Decline under the questions, as the
     * dock's row holds them. The IDE panel's form never takes this path.
     */
    void compact() {
        getChildren().remove(actions);
        getStyleClass().add("agent-question-form-compact");
        UiZoom.spacing(this, 6);
        for (Node n : getChildren()) {
            if (n instanceof VBox box) {
                UiZoom.spacing(box, 2);
            }
        }
    }

    /** Whether it is the dock's compact form (tests). */
    boolean compacted() {
        return !getChildren().contains(actions);
    }

    private VBox questionBox(AcpQuestions.Question q) {
        VBox box = UiZoom.spacing(new VBox(), 4);
        box.getStyleClass().add("agent-question");
        Label chip = new Label(q.header().isEmpty() ? tr("agent.question.chip") : q.header());
        chip.getStyleClass().add("agent-question-chip");
        chip.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        Label text = new Label(q.question());
        text.getStyleClass().add("agent-question-text");
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox head = UiZoom.spacing(new HBox(chip, text), 6);
        head.setAlignment(Pos.BASELINE_LEFT);
        box.getChildren().add(head);
        String how = howToAnswer(q);
        if (!how.isEmpty()) {
            Label any = new Label(how);
            any.getStyleClass().add("agent-permission-hint");
            any.setWrapText(true);
            box.getChildren().add(any);
        }
        Label preview = null;
        if (q.hasPreviews()) {
            preview = new Label();
            preview.getStyleClass().addAll("agent-tool-output", "agent-question-preview");
            preview.setWrapText(true);
            preview.setMaxWidth(Double.MAX_VALUE);
        }
        Asked a = new Asked(q, preview);
        if (q.typed()) {
            // Typed in a field: text, or a number within its bounds.
            a.other.setPromptText(tr(
                    q.input().kind() == AcpQuestions.Kind.TEXT
                            ? "agent.question.text.prompt"
                            : "agent.question.number.prompt"));
            a.other.setAccessibleText(tr("agent.question.text.accessible", q.question()));
            a.other.getStyleClass().addAll("agent-question-other", "agent-question-field");
            a.other.setText(q.input().initial());
            a.other.textProperty().addListener((obs, was, is) -> refresh());
            box.getChildren().add(a.other);
            asked.add(a);
            return box;
        }
        ToggleGroup group = q.multiSelect() ? null : new ToggleGroup();
        for (AcpQuestions.Option o : q.options()) {
            ButtonBase choice = choice(o.label(), group);
            choice.setAccessibleHelp(o.description().isEmpty() ? null : o.description());
            a.choices.add(choice);
            VBox row = new VBox(choice);
            row.getStyleClass().add("agent-question-option");
            if (!o.description().isEmpty()) {
                Label what = new Label(o.description());
                what.getStyleClass().add("agent-question-description");
                what.setWrapText(true);
                row.getChildren().add(what);
            }
            box.getChildren().add(row);
            choice.focusedProperty().addListener((obs, was, is) -> {
                if (is) {
                    showPreview(a, o);
                }
            });
        }
        if (!q.input().initial().isEmpty()) {
            // The answer it starts with (a form's default): its options picked.
            List<String> initial =
                    com.editora.agent.AcpElicitation.picks(q.input().initial(), q.options());
            for (int i = 0; i < q.options().size(); i++) {
                if (initial.contains(q.options().get(i).label())) {
                    select(a.choices.get(i), true);
                }
            }
        }
        if (!q.other()) {
            for (ButtonBase choice : a.choices) {
                choice.setOnAction(e -> refresh());
            }
            asked.add(a);
            return box;
        }
        ButtonBase other = choice(tr("agent.question.other"), group);
        a.choices.add(other);
        a.otherChoice = other;
        a.other.setPromptText(tr("agent.question.other.prompt"));
        a.other.setAccessibleText(tr("agent.question.other.accessible", q.question()));
        a.other.getStyleClass().add("agent-question-other");
        HBox.setHgrow(a.other, Priority.ALWAYS);
        // Typing an answer of one's own picks Other.
        a.other.textProperty().addListener((obs, was, is) -> {
            if (is != null && !is.isBlank() && !selected(other)) {
                select(other, true);
            }
            refresh();
        });
        HBox otherRow = UiZoom.spacing(new HBox(other, a.other), 6);
        otherRow.setAlignment(Pos.CENTER_LEFT);
        otherRow.getStyleClass().add("agent-question-option");
        box.getChildren().add(otherRow);
        if (preview != null) {
            box.getChildren().add(preview);
            showPreview(a, q.options().getFirst());
        }
        for (ButtonBase choice : a.choices) {
            choice.setOnAction(e -> {
                refresh();
                int at = a.choices.indexOf(choice);
                if (at < q.options().size() && selected(choice)) {
                    showPreview(a, q.options().get(at));
                }
            });
        }
        asked.add(a);
        return box;
    }

    private static ButtonBase choice(String label, @Nullable ToggleGroup group) {
        ButtonBase b;
        if (group == null) {
            b = new CheckBox(label);
        } else {
            RadioButton r = new RadioButton(label);
            r.setToggleGroup(group);
            b = r;
        }
        b.setAccessibleText(label);
        b.getStyleClass().add("agent-question-choice");
        b.setMnemonicParsing(false);
        return b;
    }

    private static boolean selected(ButtonBase b) {
        return b instanceof CheckBox c ? c.isSelected() : b instanceof RadioButton r && r.isSelected();
    }

    private static void select(ButtonBase b, boolean on) {
        if (b instanceof CheckBox c) {
            c.setSelected(on);
        } else if (b instanceof RadioButton r) {
            r.setSelected(on);
        }
    }

    /** Shows the preview of {@code option} under its question, when the question has previews. */
    private static void showPreview(Asked a, AcpQuestions.Option option) {
        Label p = a.preview;
        if (p == null) {
            return;
        }
        String text = option.preview();
        p.setText(text == null ? tr("agent.question.noPreview") : text);
        p.setAccessibleText(tr("agent.question.preview", option.label()));
    }

    /**
     * What to know to answer {@code q}, under it: any number of picks (or how many), optional, a number's bounds, a
     * text's length; "" for a plain pick of one.
     */
    static String howToAnswer(AcpQuestions.Question q) {
        List<String> parts = new ArrayList<>();
        AcpQuestions.Input in = q.input();
        if (q.multiSelect()) {
            parts.add(
                    in.minimum() == null && in.maximum() == null
                            ? tr("agent.question.multi")
                            : tr("agent.question.multiBetween", bound(in.minimum(), "0"), bound(in.maximum(), "∞")));
        }
        if (in.kind() == AcpQuestions.Kind.NUMBER || in.kind() == AcpQuestions.Kind.INTEGER) {
            boolean whole = in.kind() == AcpQuestions.Kind.INTEGER;
            if (in.minimum() != null || in.maximum() != null) {
                parts.add(tr(
                        whole ? "agent.question.betweenWhole" : "agent.question.between",
                        bound(in.minimum(), "−∞"),
                        bound(in.maximum(), "∞")));
            } else if (whole) {
                parts.add(tr("agent.question.whole"));
            }
        }
        if (in.kind() == AcpQuestions.Kind.TEXT && (in.minLength() != null || in.maxLength() != null)) {
            parts.add(tr(
                    "agent.question.length",
                    in.minLength() == null ? "0" : in.minLength().toString(),
                    in.maxLength() == null ? "∞" : in.maxLength().toString()));
        }
        if (q.optional()) {
            parts.add(tr("agent.question.optional"));
        }
        return String.join(" ", parts);
    }

    private static String bound(@Nullable Double v, String none) {
        if (v == null) {
            return none;
        }
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString(v.longValue()) : v.toString();
    }

    /** Answer is offered once every question has an answer that will do; a typed one that will not says so. */
    private void refresh() {
        submit.setDisable(!complete());
        for (Asked a : asked) {
            if (a.question.typed()) {
                boolean bad = !a.answer().isEmpty() && !a.answered();
                a.other.pseudoClassStateChanged(INVALID, bad);
            }
        }
    }

    private static final javafx.css.PseudoClass INVALID = javafx.css.PseudoClass.getPseudoClass("error");

    /** Whether every question has an answer that will do (an optional one may have none). */
    boolean complete() {
        return asked.stream().allMatch(Asked::answered);
    }

    /** The answers picked so far: question text to answer, for the questions that have one. */
    Map<String, String> answers() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Asked a : asked) {
            String answer = a.answer();
            if (!answer.isEmpty()) {
                out.put(a.question.question(), answer);
            }
        }
        return out;
    }

    /** Sends the answers, when every question has one. False when one has none. */
    boolean submit() {
        if (!complete()) {
            return false;
        }
        onAnswer.accept(answers());
        return true;
    }

    /** Every option control and Other field, in the order ↑ and ↓ move through them. */
    private List<Node> stops() {
        List<Node> out = new ArrayList<>();
        for (Asked a : asked) {
            out.addAll(a.stops());
        }
        return out;
    }

    /** The first control of the form, where the keyboard starts on it. */
    @Nullable
    Node firstStop() {
        List<Node> all = stops();
        return all.isEmpty() ? null : all.getFirst();
    }

    private @Nullable Asked askedOf(@Nullable Node n) {
        for (Asked a : asked) {
            if (a.choices.contains(n) || a.other == n) {
                return a;
            }
        }
        return null;
    }

    private void onKey(KeyEvent e) {
        Node focused = getScene() == null ? null : getScene().getFocusOwner();
        List<Node> all = stops();
        int at = all.indexOf(focused);
        switch (e.getCode()) {
            case UP, DOWN -> {
                if (at < 0) {
                    return; // Answer and Decline: Tab and Shift+Tab
                }
                int next = Math.clamp(at + (e.getCode() == KeyCode.UP ? -1 : 1), 0, all.size() - 1);
                all.get(next).requestFocus();
                e.consume();
            }
            case ENTER -> {
                Asked a = askedOf(focused);
                if (a == null) {
                    return; // Answer or Decline focused: the button's own Enter
                }
                if (focused instanceof RadioButton r && !r.isSelected()) {
                    r.setSelected(true);
                    refresh();
                }
                if (!submit()) {
                    nextUnanswered(a);
                }
                e.consume();
            }
            case ESCAPE -> {
                if (focused instanceof TextField field && !field.getText().isBlank()) {
                    Asked a = askedOf(field);
                    if (a != null && a.otherChoice != null) {
                        a.otherChoice.requestFocus(); // keeps what was typed
                        e.consume();
                        return;
                    }
                }
                onDecline.run();
                e.consume();
            }
            default -> {}
        }
    }

    /** Moves the focus to the first option of the first question with no answer yet, from {@code from} on. */
    private void nextUnanswered(Asked from) {
        int start = asked.indexOf(from);
        for (int i = 0; i < asked.size(); i++) {
            Asked a = asked.get((start + i) % asked.size());
            if (!a.answered()) {
                ButtonBase o = a.otherChoice;
                boolean field = a.question.typed() || (a == from && o != null && selected(o));
                (field ? a.other : a.choices.getFirst()).requestFocus();
                return;
            }
        }
    }

    // --- tests ---------------------------------------------------------------------------------------------

    /** The controls of question {@code index}: its options, then Other when it offers Other. */
    List<ButtonBase> choices(int index) {
        return List.copyOf(asked.get(index).choices);
    }

    /** Whether question {@code index}'s field is in the form (a typed question, or one offering Other). */
    boolean fieldShown(int index) {
        return asked.get(index).other.getParent() != null;
    }

    /** Whether question {@code index}'s field is marked as holding an answer it will not take. */
    boolean fieldInvalid(int index) {
        return asked.get(index).other.getPseudoClassStates().contains(INVALID);
    }

    /** The Other field of question {@code index}, or the field a typed question's answer goes in. */
    TextField otherField(int index) {
        return asked.get(index).other;
    }

    /** The preview shown under question {@code index}, or null when it has none. */
    @Nullable
    String previewText(int index) {
        Label p = asked.get(index).preview;
        return p == null ? null : p.getText();
    }

    Button submitButton() {
        return submit;
    }

    Button declineButton() {
        return decline;
    }
}
