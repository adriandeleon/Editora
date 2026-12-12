package com.editora.ui;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.agent.DiffPreview;
import com.editora.agent.PermissionScopes;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An agent's request for permission, in the transcript where it was asked rather than in a dialog over the window:
 * what it wants to do, the change it would make (when the agent sent one, its first lines with a link to the rest),
 * and a list of answers. When an answer may be remembered ({@link PermissionScopes#withScopes}) the list is the scope
 * menu, Allow once, Allow for this session and Always allow in this project, then the rejects, under a line saying
 * what a remembered answer covers ("commands starting with “git status”").
 *
 * <p>It never takes the keyboard focus, so the keys the user is typing in the editor go on to the editor. Its answers
 * are in the Tab order of the panel; once one has the focus, ↑ and ↓ move between them, Enter answers with the one
 * focused and Esc denies. The commands {@code agent.permission.allow}, {@code .allowAlways} (this session) and
 * {@code .reject} answer it from anywhere; none answers "Always", which is only ever picked by hand. A click, key or
 * command within {@link AgentCoordinator#PERMISSION_GRACE_NANOS} of it appearing does nothing: a click already on its
 * way to where the card appeared is not an answer.
 *
 * <p>In the ADE ({@link #forAde}) the card is quieter (ADE review 2026-12-10, U9): Reject is a plain button, with a
 * way to reject with a reason that goes to the agent as the next prompt; a command shows once; the hint names the
 * chords; and an answered card folds to one line, "✓ Allowed once: git status".
 *
 * <p>A request that asks questions ({@link AcpJson.PermissionRequest#isQuestion}, Claude Code's
 * {@code AskUserQuestion}) is the question card: the same card, waiting on the user the same way, with the questions
 * ({@link AgentQuestionForm}) in place of the answers. It settles with the answers ({@link AcpQuestions#answered}) or
 * declined (Esc, or the reject command), and folds to one line saying what was chosen, in the panel too.
 */
final class AgentPermissionCard extends VBox {

    private final AcpJson.PermissionRequest request;
    private final LongSupplier clock;
    private final long shownAt;
    private final Consumer<@Nullable String> onAnswer;
    /** The answers, one under another: ↑ and ↓ move between them. */
    private final VBox buttons = new VBox();

    /** Lines of a change shown before "Show the whole change". */
    static final int PREVIEW_LINES = 12;

    private @Nullable String answeredKind;
    private boolean answered;

    private final Label what;
    private final Label hint;
    private @Nullable Label commandLabel;
    /** The ADE's look: answered cards fold to one line (null: the panel's, which keeps the card). */
    private boolean ade;
    /** Where a reason given with Reject goes (the ADE's next prompt); null: no reason field. */
    private @Nullable Consumer<String> onReason;

    private @Nullable HBox reasonRow;
    private @Nullable TextField reasonField;
    /** The questions, for a question request; null for a permission. */
    private final @Nullable AgentQuestionForm questions;

    AgentPermissionCard(
            AcpJson.PermissionRequest request,
            LongSupplier clock,
            Consumer<AcpJson.Location> onOpen,
            Consumer<@Nullable String> onAnswer) {
        this.request = request;
        this.clock = clock;
        this.shownAt = clock.getAsLong();
        this.onAnswer = onAnswer;
        getStyleClass().add("agent-permission");
        UiZoom.spacing(this, 6);

        if (request.isQuestion()) {
            getStyleClass().add("agent-question-card");
            Label asks = new Label(tr(
                    request.questions().size() == 1 ? "agent.question.ask" : "agent.question.askMany",
                    request.questions().size()));
            asks.getStyleClass().add("agent-permission-question");
            what = new Label(request.title());
            questions = new AgentQuestionForm(
                    request.questions(), this::answerQuestions, () -> answer("reject_once"));
            hint = new Label(tr("agent.question.hint"));
            hint.getStyleClass().add("agent-permission-hint");
            hint.setWrapText(true);
            setAccessibleText(tr("agent.question.accessible", request.title()));
            getChildren().addAll(asks, questions, hint);
            return;
        }
        questions = null;
        Label question = new Label(tr(isEdit() ? "agent.permission.askEdit" : "agent.permission.ask"));
        question.getStyleClass().add("agent-permission-question");
        what = new Label(request.title().isEmpty() ? tr("agent.permissionBody") : request.title());
        what.getStyleClass().add("agent-permission-title");
        what.setWrapText(true);
        getChildren().addAll(question, what);

        AcpJson.ToolCall call = request.toolCall();
        if (call != null) {
            for (DiffPreview d : call.diffs()) {
                getChildren().add(preview(d, onOpen));
            }
            if (call.command() != null) {
                Label cmd = new Label(call.command());
                cmd.getStyleClass().add("agent-tool-output");
                cmd.setWrapText(true);
                commandLabel = cmd;
                getChildren().add(cmd);
            }
        }

        boolean scoped = PermissionScopes.hasScopes(request);
        String covers = scoped ? tr("agent.scope.covers", PermissionScopes.describe(request)) : null;
        if (covers != null) {
            Label rule = new Label(covers);
            rule.getStyleClass().add("agent-permission-rule");
            rule.setWrapText(true);
            getChildren().add(rule);
        }

        buttons.getStyleClass().add("agent-permission-buttons");
        UiZoom.spacing(buttons, 4);
        for (AcpJson.PermissionOption option : request.options()) {
            Button b = new Button(option.name().isEmpty() ? option.optionId() : option.name());
            b.getStyleClass().add("agent-permission-option");
            b.setMaxWidth(Double.MAX_VALUE);
            // One-time Allow is the button to look for; a standing allow stays plain, a reject is red.
            if ("allow_once".equals(option.kind())) {
                b.getStyleClass().add("accent");
            } else if (option.kind().startsWith("reject")) {
                b.getStyleClass().add("danger");
            }
            if (covers != null
                    && (option.optionId().equals(PermissionScopes.SESSION_OPTION)
                            || option.optionId().equals(PermissionScopes.ALWAYS_OPTION))) {
                b.setAccessibleHelp(covers); // what the remembered answer covers, read with the answer
            }
            b.setDefaultButton(false);
            b.setOnAction(e -> choose(option));
            buttons.getChildren().add(b);
        }
        buttons.setAccessibleText(tr("agent.permission.answers"));
        hint = new Label(tr("agent.permission.hint"));
        hint.getStyleClass().add("agent-permission-hint");
        hint.setWrapText(true);
        getChildren().addAll(buttons, hint);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
    }

    /**
     * Gives the card the ADE's look (U9): Reject is quiet, a command shows once, the hint names {@code allowChord} and
     * {@code rejectChord} (each null when unbound), an answered card folds to one line, and with {@code onReason} a
     * Reject can carry a reason, which goes to it as the next prompt's text. Returns the card.
     */
    AgentPermissionCard forAde(
            @Nullable String allowChord, @Nullable String rejectChord, @Nullable Consumer<String> onReason) {
        ade = true;
        getStyleClass().add("ade-permission-card");
        if (questions != null) {
            return this; // its own answers and hint; no reason to give for a decline
        }
        this.onReason = onReason;
        for (Button b : buttons()) {
            if (b.getStyleClass().remove("danger")) {
                b.getStyleClass().add("ade-permission-reject"); // as heavy as Allow once was too loud
            }
        }
        Label cmd = commandLabel;
        if (cmd != null && sameText(request.title(), cmd.getText())) {
            getChildren().remove(what); // the command is the title: shown once, as code
        }
        hint.setText(
                allowChord == null || rejectChord == null
                        ? tr("agent.permission.hint")
                        : tr("ade.permission.hint", allowChord, rejectChord));
        if (onReason != null && !answered) {
            addReasonRow();
        }
        return this;
    }

    /** Whether a title says no more than its command: equal, or the command with a word or quotes around it. */
    static boolean sameText(String title, @Nullable String command) {
        if (command == null) {
            return false;
        }
        String t = title.strip();
        String c = command.strip();
        return !c.isEmpty() && (t.equals(c) || (t.contains(c) && t.length() <= c.length() + 12));
    }

    /** "Reject with a reason…": a field whose text goes to the agent after a one-time reject. */
    private void addReasonRow() {
        PressableLabel open = new PressableLabel(() -> {});
        open.setText(tr("ade.permission.reason"));
        open.setAccessibleText(tr("ade.permission.reason"));
        open.getStyleClass().addAll("agent-tool-location", "ade-permission-reason-link");
        TextField field = new TextField();
        field.setPromptText(tr("ade.permission.reason.prompt"));
        field.setAccessibleText(tr("ade.permission.reason.prompt"));
        HBox.setHgrow(field, Priority.ALWAYS);
        Button send = new Button(tr("ade.permission.reason.send"));
        send.getStyleClass().add("small");
        send.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = UiZoom.spacing(new HBox(field, send), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-permission-reason");
        row.setVisible(false);
        row.setManaged(false);
        open.setAction(() -> {
            row.setVisible(true);
            row.setManaged(true);
            open.setVisible(false);
            open.setManaged(false);
            field.requestFocus();
        });
        field.setOnAction(e -> rejectWithReason(field.getText()));
        send.setOnAction(e -> rejectWithReason(field.getText()));
        field.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) { // closes the field; Esc on an answer still denies
                row.setVisible(false);
                row.setManaged(false);
                open.setVisible(true);
                open.setManaged(true);
                e.consume();
            }
        });
        reasonRow = row;
        reasonField = field;
        int at = getChildren().indexOf(buttons) + 1;
        getChildren().addAll(at, List.of(open, row));
    }

    /**
     * Rejects once and sends {@code reason} to the agent as the next prompt (a blank reason only rejects). False when
     * the card could not be answered (answered already, or within the grace period).
     */
    boolean rejectWithReason(String reason) {
        Consumer<String> sink = onReason;
        if (!answer("reject_once")) {
            return false;
        }
        String said = reason.strip();
        if (sink != null && !said.isEmpty()) {
            sink.accept(said);
        }
        return true;
    }

    /** The reason field, or null without one (tests). */
    @Nullable
    TextField reasonField() {
        return reasonField;
    }

    /** The hint under the answers (tests). */
    String hintText() {
        return hint.getText();
    }

    /** Whether the title shows apart from the command (tests). */
    boolean titleShown() {
        return getChildren().contains(what);
    }

    /**
     * {@code diff} as the card shows it: whole when it is short, else its first {@link #PREVIEW_LINES} lines with a
     * link that shows the whole change in their place. The rows wrap: the change is read before it is allowed.
     */
    private static Node preview(DiffPreview diff, Consumer<AcpJson.Location> onOpen) {
        if (diff.lines().size() <= PREVIEW_LINES) {
            return AgentDiffView.wrapped(diff, onOpen);
        }
        VBox box = new VBox(AgentDiffView.wrapped(diff, onOpen, PREVIEW_LINES));
        PressableLabel all = new PressableLabel(() -> {});
        all.setText(tr("agent.permission.showWholeChange"));
        all.setAccessibleText(tr("agent.permission.showWholeChange"));
        all.getStyleClass().addAll("agent-tool-location", "agent-permission-whole");
        all.setAction(() -> box.getChildren().setAll(AgentDiffView.wrapped(diff, onOpen)));
        box.getChildren().add(all);
        return box;
    }

    /**
     * The card's keys, while one of its answers has the focus: ↑ and ↓ move between the answers, Enter answers with
     * the one focused, Esc denies (the agent's one-time reject; never a standing one).
     */
    private void onKey(KeyEvent e) {
        if (answered || inReasonRow(e.getTarget())) {
            return; // the reason field's own keys: Esc closes it, Enter sends it
        }
        List<Button> all = buttons();
        int at = all.indexOf(focusedButton());
        switch (e.getCode()) {
            case UP, DOWN -> {
                if (at < 0) {
                    return;
                }
                int next = Math.clamp(at + (e.getCode() == KeyCode.UP ? -1 : 1), 0, all.size() - 1);
                all.get(next).requestFocus();
                e.consume();
            }
            case ENTER -> {
                if (at >= 0) {
                    all.get(at).fire();
                    e.consume();
                }
            }
            case ESCAPE -> {
                answer("reject_once");
                e.consume();
            }
            default -> {}
        }
    }

    /** Whether {@code target} is in the reason row, whose keys are its own. */
    private boolean inReasonRow(@Nullable Object target) {
        HBox row = reasonRow;
        for (Node n = target instanceof Node node ? node : null; row != null && n != null; n = n.getParent()) {
            if (n == row) {
                return true;
            }
        }
        return false;
    }

    private @Nullable Button focusedButton() {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        return owner instanceof Button b && buttons.getChildren().contains(b) ? b : null;
    }

    private boolean isEdit() {
        return PermissionScopes.isEdit(request);
    }

    /** Whether the grace period has passed, so an answer counts. */
    boolean armed() {
        return clock.getAsLong() - shownAt > AgentCoordinator.PERMISSION_GRACE_NANOS;
    }

    boolean answered() {
        return answered;
    }

    /**
     * Answers with the first option of {@code kind} ({@code allow_once}, {@code allow_always} — on the scope menu,
     * "Allow for this session" — or {@code reject_once}). A reject with no one-time reject offered ends the request
     * unanswered rather than sending the agent's standing one: a deny is remembered only when the user picks it. False
     * when there is no such option, it is answered already, or it was asked too recently.
     */
    boolean answer(String kind) {
        if (questions != null) {
            // Only a decline answers a question from outside its form: the answers are the user's to pick.
            if (!"reject_once".equals(kind) || answered || !armed()) {
                return false;
            }
            settleQuestion(AcpQuestions.DECLINE_OPTION);
            answeredKind = "reject_once";
            onAnswer.accept(AcpQuestions.DECLINE_OPTION);
            return true;
        }
        AcpJson.PermissionOption option = optionOf(request.options(), kind);
        if (option == null && "reject_once".equals(kind)) {
            if (answered || !armed()) {
                return false;
            }
            settle("agent.permission.rejected");
            answeredKind = "reject_once";
            onAnswer.accept(null);
            return true;
        }
        return option != null && choose(option);
    }

    /** Whether a command of {@code kind} can answer it: any for a permission, only a reject for a question. */
    boolean answersTo(String kind) {
        return questions == null || "reject_once".equals(kind);
    }

    /** The form sent {@code answers}: the card settles with them, unless it was answered or shown too recently. */
    private void answerQuestions(Map<String, String> answers) {
        if (answered || !armed()) {
            return;
        }
        String optionId = AcpQuestions.answered(answers);
        settleQuestion(optionId);
        answeredKind = "allow_once";
        onAnswer.accept(optionId);
    }

    /** The question form, or null on a permission card (tests). */
    @Nullable
    AgentQuestionForm questionForm() {
        return questions;
    }

    /**
     * Folds a question card to one line: what was answered ("✓ Color: Blue · Tests: Unit, FX"), that it was declined,
     * or that the turn ended first ({@code optionId} null).
     */
    private void settleQuestion(@Nullable String optionId) {
        answered = true;
        Map<String, String> answers = AcpQuestions.answersOf(optionId);
        String line;
        if (answers != null) {
            line = tr("agent.question.answered", AcpQuestions.summary(request.questions(), answers));
        } else if (AcpQuestions.DECLINE_OPTION.equals(optionId)) {
            line = tr("agent.question.declined", request.title());
        } else {
            line = tr("agent.question.unanswered", request.title());
        }
        Label folded = new Label(line);
        folded.getStyleClass().addAll("agent-permission-outcome", "ade-permission-folded", "agent-question-folded");
        folded.setWrapText(true);
        getChildren().setAll(folded);
        getStyleClass().add("answered");
        setAccessibleText(line);
    }

    static AcpJson.@Nullable PermissionOption optionOf(List<AcpJson.PermissionOption> options, String kind) {
        return PermissionScopes.optionOf(options, kind);
    }

    private boolean choose(AcpJson.PermissionOption option) {
        if (answered || !armed()) {
            return false;
        }
        settle(outcomeKey(option));
        answeredKind = option.kind();
        onAnswer.accept(option.optionId());
        return true;
    }

    /**
     * Shows it answered in another view of the same chat with {@code optionId} (null: it ended unanswered). The
     * grace period does not apply: the answer was given where the user saw it.
     */
    void settledElsewhere(@Nullable String optionId) {
        if (answered) {
            return;
        }
        if (questions != null) {
            settleQuestion(optionId);
            answeredKind = AcpQuestions.answersOf(optionId) != null
                    ? "allow_once"
                    : AcpQuestions.DECLINE_OPTION.equals(optionId) ? "reject_once" : null;
            onAnswer.accept(optionId);
            return;
        }
        AcpJson.PermissionOption option = null;
        for (AcpJson.PermissionOption o : request.options()) {
            if (o.optionId().equals(optionId)) {
                option = o;
            }
        }
        if (option == null) {
            cancel();
            return;
        }
        settle(outcomeKey(option));
        answeredKind = option.kind();
        onAnswer.accept(option.optionId());
    }

    /** What the card says once answered with {@code option}: allowed (once, this session, always) or rejected. */
    private static String outcomeKey(AcpJson.PermissionOption option) {
        if (option.optionId().equals(PermissionScopes.SESSION_OPTION)) {
            return "agent.permission.allowedSession";
        }
        if (option.optionId().equals(PermissionScopes.ALWAYS_OPTION)) {
            return "agent.permission.allowedAlways";
        }
        return option.kind().startsWith("allow") ? "agent.permission.allowed" : "agent.permission.rejected";
    }

    /** Closes it unanswered (the turn ended or was stopped): the agent hears "cancelled". */
    void cancel() {
        if (!answered && questions != null) {
            settleQuestion(null);
            onAnswer.accept(null);
            return;
        }
        if (!answered) {
            settle("agent.permission.unanswered");
            onAnswer.accept(null);
        }
    }

    @Nullable
    String answeredKind() {
        return answeredKind;
    }

    private void settle(String key) {
        answered = true;
        buttons.getChildren().clear(); // nothing left to press, by click, Tab or screen reader
        if (ade) {
            // One line: how it was answered, and what it was (U9). The card stays a record, not a form.
            String outcome = tr("agent.permission.allowed".equals(key) ? "ade.permission.allowedOnce" : key);
            boolean allowed = key.startsWith("agent.permission.allowed");
            Label line = new Label(tr(
                    "ade.permission.folded",
                    allowed ? "✓" : "agent.permission.unanswered".equals(key) ? "·" : "✗",
                    outcome,
                    request.title().isEmpty() ? tr("agent.permissionBody") : request.title()));
            line.getStyleClass().addAll("agent-permission-outcome", "ade-permission-folded");
            line.setWrapText(true);
            getChildren().setAll(line);
            reasonRow = null;
            reasonField = null;
            getStyleClass().add("answered");
            return;
        }
        Label done = new Label(tr(key));
        done.getStyleClass().add("agent-permission-outcome");
        int at = getChildren().indexOf(buttons);
        getChildren().remove(at, getChildren().size());
        getChildren().add(done);
        getStyleClass().add("answered");
    }

    /** The answered card's one line in the ADE, or "" (tests). */
    String foldedText() {
        if (!ade || !answered || getChildren().isEmpty() || !(getChildren().getFirst() instanceof Label l)) {
            return "";
        }
        return l.getText();
    }

    /** The answer buttons, for tests. */
    List<Button> buttons() {
        return buttons.getChildren().stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .toList();
    }
}
