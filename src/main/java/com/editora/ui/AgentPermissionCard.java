package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An agent's request for permission, in the transcript where it was asked rather than in a dialog over the window:
 * what it wants to do, the change it would make (when the agent sent one), and a button per answer.
 *
 * <p>It never takes the keyboard focus, so the keys the user is typing in the editor go on to the editor. Its buttons
 * are in the Tab order of the panel, and the commands {@code agent.permission.allow}, {@code .allowAlways} and
 * {@code .reject} answer it from anywhere. A click or command within {@link AgentCoordinator#PERMISSION_GRACE_NANOS}
 * of it appearing does nothing: a click already on its way to where the card appeared is not an answer.
 */
final class AgentPermissionCard extends VBox {

    private final AcpJson.PermissionRequest request;
    private final LongSupplier clock;
    private final long shownAt;
    private final Consumer<@Nullable String> onAnswer;
    private final FlowPane buttons = new FlowPane();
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
                getChildren().add(AgentDiffView.wrapped(d, onOpen));
            }
            if (call.command() != null) {
                Label cmd = new Label(call.command());
                cmd.getStyleClass().add("agent-tool-output");
                cmd.setWrapText(true);
                getChildren().add(cmd);
            }
        }

        buttons.getStyleClass().add("agent-permission-buttons");
        buttons.setHgap(6);
        buttons.setVgap(4);
        buttons.setAlignment(Pos.CENTER_LEFT);
        for (AcpJson.PermissionOption option : request.options()) {
            Button b = new Button(option.name().isEmpty() ? option.optionId() : option.name());
            // One-time Allow is the button to look for; a standing allow stays plain, a reject is red.
            if ("allow_once".equals(option.kind())) {
                b.getStyleClass().add("accent");
            } else if (option.kind().startsWith("reject")) {
                b.getStyleClass().add("danger");
            }
            b.setDefaultButton(false);
            b.setOnAction(e -> choose(option));
            buttons.getChildren().add(b);
        }
        Label hint = new Label(tr("agent.permission.hint"));
        hint.getStyleClass().add("agent-permission-hint");
        hint.setWrapText(true);
        getChildren().addAll(buttons, hint);
    }

    private boolean isEdit() {
        AcpJson.ToolCall call = request.toolCall();
        return call != null && ("edit".equals(call.kind()) || !call.diffs().isEmpty());
    }

    /** Whether the grace period has passed, so an answer counts. */
    boolean armed() {
        return clock.getAsLong() - shownAt > AgentCoordinator.PERMISSION_GRACE_NANOS;
    }

    boolean answered() {
        return answered;
    }

    /**
     * Answers with the first option of {@code kind} ({@code allow_once}, {@code allow_always}, {@code reject_once});
     * {@code allow_always} falls back to nothing, {@code reject_once} to {@code reject_always}. False when there is
     * no such option, it is answered already, or it was asked too recently.
     */
    boolean answer(String kind) {
        AcpJson.PermissionOption option = optionOf(request.options(), kind);
        if (option == null && "reject_once".equals(kind)) {
            option = optionOf(request.options(), "reject_always");
        }
        return option != null && choose(option);
    }

    static AcpJson.@Nullable PermissionOption optionOf(List<AcpJson.PermissionOption> options, String kind) {
        for (AcpJson.PermissionOption o : options) {
            if (kind.equals(o.kind())) {
                return o;
            }
        }
        return null;
    }

    private boolean choose(AcpJson.PermissionOption option) {
        if (answered || !armed()) {
            return false;
        }
        settle(option.kind().startsWith("allow") ? "agent.permission.allowed" : "agent.permission.rejected");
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
        settle(option.kind().startsWith("allow") ? "agent.permission.allowed" : "agent.permission.rejected");
        answeredKind = option.kind();
        onAnswer.accept(option.optionId());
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
