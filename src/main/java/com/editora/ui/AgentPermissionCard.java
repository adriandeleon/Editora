package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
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

        Label question = new Label(tr(isEdit() ? "agent.permission.askEdit" : "agent.permission.ask"));
        question.getStyleClass().add("agent-permission-question");
        Label what = new Label(request.title().isEmpty() ? tr("agent.permissionBody") : request.title());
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
        Label hint = new Label(tr("agent.permission.hint"));
        hint.getStyleClass().add("agent-permission-hint");
        hint.setWrapText(true);
        getChildren().addAll(buttons, hint);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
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
        if (answered) {
            return;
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
        Label done = new Label(tr(key));
        done.getStyleClass().add("agent-permission-outcome");
        buttons.getChildren().clear(); // nothing left to press, by click, Tab or screen reader
        int at = getChildren().indexOf(buttons);
        getChildren().remove(at, getChildren().size());
        getChildren().add(done);
        getStyleClass().add("answered");
    }

    /** The answer buttons, for tests. */
    List<Button> buttons() {
        return buttons.getChildren().stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .toList();
    }
}
