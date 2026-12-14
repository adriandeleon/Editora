package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextFlow;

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

    /** The ADE's look (the decision dock's card): an answered card folds to one line; false: the panel's card. */
    private boolean ade;
    /** Where a reason given with Reject goes (the ADE's next prompt); null: no reason field. */
    private @Nullable Consumer<String> onReason;

    /** The questions, for a question request; null for a permission. */
    private final @Nullable AgentQuestionForm questions;

    /** The change previews the card shows, in order: the dock puts them under its row. */
    private final List<Node> previews = new ArrayList<>();
    /** Whether it is the dock's row ({@link #forDock}). */
    private boolean docked;
    /** The dock's muted line under the question: who asks, how many wait. */
    private @Nullable Label dockMeta;
    /** The dock's question line. */
    private @Nullable TextFlow dockQuestion;
    /** The answers in the dock's row, left to right: ← and → move between them. */
    private final List<ButtonBase> dockButtons = new ArrayList<>();
    /** What Allow once answers with in the dock: the first one-time allow, else the first allow; null for none. */
    private AcpJson.@Nullable PermissionOption primary;

    private @Nullable Button dockAllow;
    private @Nullable MenuButton dockMore;
    private @Nullable Button dockReject;

    /**
     * What a question request says above its questions: its title when that is not just its first question (Claude
     * Code's questions are titled so; a form's message is not); null for none.
     */
    static @Nullable String messageOf(AcpJson.PermissionRequest request) {
        String title = request.title().strip();
        if (title.isEmpty()) {
            return null;
        }
        return request.questions().isEmpty()
                        || !title.equals(request.questions().getFirst().question())
                ? title
                : null;
    }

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
                    request.questions().size() <= 1 ? "agent.question.ask" : "agent.question.askMany",
                    request.questions().size()));
            asks.getStyleClass().add("agent-permission-question");
            questions = new AgentQuestionForm(request.questions(), this::answerQuestions, () -> answer("reject_once"));
            Label hint = new Label(tr("agent.question.hint"));
            hint.getStyleClass().add("agent-permission-hint");
            hint.setWrapText(true);
            setAccessibleText(tr("agent.question.accessible", request.title()));
            getChildren().add(asks);
            String message = messageOf(request);
            if (message != null) {
                // A form the agent asks for says what it needs (elicitation): above its fields.
                Label says = new Label(message);
                says.getStyleClass().add("agent-permission-title");
                says.setWrapText(true);
                getChildren().add(says);
            }
            getChildren().addAll(questions, hint);
            return;
        }
        questions = null;
        Label question = new Label(tr(isEdit() ? "agent.permission.askEdit" : "agent.permission.ask"));
        question.getStyleClass().add("agent-permission-question");
        Label what = new Label(request.title().isEmpty() ? tr("agent.permissionBody") : request.title());
        what.getStyleClass().add("agent-permission-title");
        what.setWrapText(true);
        getChildren().addAll(question, what);

        AcpJson.ToolCall call = request.toolCall();
        if (call != null) {
            for (DiffPreview d : call.diffs()) {
                Node p = preview(d, onOpen);
                previews.add(p);
                getChildren().add(p);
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
     * Makes the card the decision dock's row (P3): the question with a muted line under it ({@link #setDockMeta}),
     * Allow once, an Allow… menu with the other answers and Reject; a question's compact form under the row, its Answer
     * and Decline in it. {@code allowChord} (null: unbound) shows beside the answers as a key chip; {@code onReason}
     * is where a reject's reason goes ({@link #rejectWithReason}). The IDE panel's card never takes this path. Returns
     * the card.
     */
    AgentPermissionCard forDock(@Nullable String allowChord, @Nullable Consumer<String> onReason) {
        ade = true;
        docked = true;
        this.onReason = onReason;
        getStyleClass().addAll("ade-permission-card", "ade-dock-card");
        Label meta = new Label();
        meta.getStyleClass().add("ade-dock-meta");
        meta.setWrapText(true);
        meta.managedProperty().bind(meta.visibleProperty());
        meta.setVisible(false);
        dockMeta = meta;
        TextFlow question = dockQuestionFlow();
        question.getStyleClass().add("ade-dock-question");
        dockQuestion = question;
        VBox texts = UiZoom.spacing(new VBox(question, meta), 2);
        texts.setMinWidth(0);
        texts.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox actions = UiZoom.spacing(new HBox(), 8);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.setMinWidth(Region.USE_PREF_SIZE);
        DockRow head = new DockRow(texts, actions);
        head.getStyleClass().add("ade-dock-head");
        AgentQuestionForm form = questions;
        if (form != null) {
            form.compact(); // its Answer and Decline go up into the row
            Button submit = form.submitButton();
            Button decline = form.declineButton();
            submit.getStyleClass().add("ade-dock-primary");
            decline.getStyleClass().add("ade-dock-reject");
            for (Button b : List.of(submit, decline)) {
                b.setMinWidth(Region.USE_PREF_SIZE);
            }
            actions.getChildren().addAll(submit, decline);
            dockButtons.addAll(List.of(submit, decline));
            getChildren().setAll(head, form);
            return this;
        }
        List<AcpJson.PermissionOption> options = request.options();
        AcpJson.PermissionOption allowFirst = optionOf(options, "allow_once");
        if (allowFirst == null) {
            allowFirst = options.stream()
                    .filter(o -> o.kind().startsWith("allow"))
                    .findFirst()
                    .orElse(null);
        }
        primary = allowFirst;
        AcpJson.PermissionOption mainReject = optionOf(options, "reject_once");

        Button allow = new Button(tr("ade.dock.allowOnce"));
        allow.getStyleClass().addAll("accent", "ade-dock-primary");
        Label enter = new Label("⏎"); // Enter in the composer allows once too
        enter.getStyleClass().add("ade-dock-enter");
        allow.setGraphic(enter);
        allow.setContentDisplay(ContentDisplay.RIGHT);
        allow.setAccessibleText(tr("ade.dock.allowOnce"));
        if (allowFirst != null && !allowFirst.name().isBlank()) {
            allow.setAccessibleHelp(allowFirst.name()); // the agent's own words for it
        }
        allow.setDisable(allowFirst == null);
        allow.setOnAction(e -> pressPrimary());

        MenuButton more = new MenuButton(tr("ade.dock.allowMore"));
        more.getStyleClass().add("ade-dock-more");
        String covers = PermissionScopes.hasScopes(request)
                ? tr("agent.scope.covers", PermissionScopes.describe(request))
                : null;
        for (AcpJson.PermissionOption option : options) {
            if (option == allowFirst || option == mainReject) {
                continue;
            }
            MenuItem item = new MenuItem(option.name().isEmpty() ? option.optionId() : option.name());
            item.setMnemonicParsing(false);
            if (option.kind().startsWith("reject")) {
                item.getStyleClass().add("danger"); // a standing reject: picked only by hand (MENU-12)
            }
            item.setOnAction(e -> choose(option));
            more.getItems().add(item);
        }
        if (covers != null) {
            more.setAccessibleHelp(covers); // what a remembered answer covers, read with the menu
            com.editora.editor.ControlNames.tip(more, covers);
        }
        more.setVisible(!more.getItems().isEmpty());
        more.managedProperty().bind(more.visibleProperty());

        Button reject = new Button(tr("ade.dock.reject"));
        reject.getStyleClass().add("ade-dock-reject");
        reject.setOnAction(e -> answer("reject_once"));
        for (Region b : List.of(allow, more, reject)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        actions.getChildren().addAll(allow, more, reject);
        if (allowChord != null) {
            Label chip = new Label(allowChord);
            chip.getStyleClass().addAll("chord-chip", "ade-chord-chip");
            chip.setMinWidth(Region.USE_PREF_SIZE);
            chip.setAccessibleText(tr("ade.dock.chord", allowChord));
            actions.getChildren().add(chip);
        }
        dockAllow = allow;
        dockMore = more;
        dockReject = reject;
        dockButtons.addAll(List.of(allow, more, reject));
        getChildren().setAll(head);
        String command = commandOf(request);
        if (command != null && (command.contains("\n") || command.length() > DOCK_COMMAND)) {
            Label whole = new Label(command); // the row shows its start; the whole of it is read here
            whole.getStyleClass().add("agent-tool-output");
            whole.setWrapText(true);
            getChildren().add(whole);
        }
        getChildren().addAll(previews);
        return this;
    }

    /**
     * The dock's row: the question on the left, its buttons on the right, in one row when the question gets at least
     * {@link #MIN_TEXT} px of it (or all it needs); in a narrow column (the side pane open) the buttons go under the
     * question, so neither is squeezed out of sight.
     */
    static final class DockRow extends Region {

        /** The width the question keeps beside the buttons before they go under it. */
        static final double MIN_TEXT = 240;

        private final Region texts;
        private final Region actions;

        DockRow(Region texts, Region actions) {
            this.texts = texts;
            this.actions = actions;
            getChildren().addAll(texts, actions);
        }

        private double gap() {
            return UiZoom.px(8);
        }

        /** Whether the buttons fit beside the question at {@code width} (the content's). */
        boolean oneRow(double width) {
            double room = width - actions.prefWidth(-1) - gap();
            return room >= Math.min(UiZoom.px(MIN_TEXT), texts.prefWidth(-1));
        }

        private double contentWidth(double width) {
            Insets in = getInsets();
            return width - in.getLeft() - in.getRight();
        }

        @Override
        protected double computePrefWidth(double height) {
            Insets in = getInsets();
            return in.getLeft() + texts.prefWidth(-1) + gap() + actions.prefWidth(-1) + in.getRight();
        }

        @Override
        protected double computeMinWidth(double height) {
            Insets in = getInsets();
            return in.getLeft() + actions.minWidth(-1) + in.getRight();
        }

        @Override
        protected double computePrefHeight(double width) {
            Insets in = getInsets();
            double w = width < 0 ? prefWidth(-1) - in.getLeft() - in.getRight() : contentWidth(width);
            double buttons = actions.prefHeight(-1);
            double h = oneRow(w)
                    ? Math.max(texts.prefHeight(w - actions.prefWidth(-1) - gap()), buttons)
                    : texts.prefHeight(w) + gap() + buttons;
            return in.getTop() + h + in.getBottom();
        }

        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        @Override
        protected void layoutChildren() {
            Insets in = getInsets();
            double x = in.getLeft();
            double y = in.getTop();
            double w = contentWidth(getWidth());
            double aw = Math.min(actions.prefWidth(-1), w);
            double ah = actions.prefHeight(aw);
            if (oneRow(w)) {
                double tw = w - aw - gap();
                double th = texts.prefHeight(tw);
                double h = Math.max(th, ah);
                texts.resizeRelocate(x, y + (h - th) / 2, tw, th);
                actions.resizeRelocate(x + w - aw, y + (h - ah) / 2, aw, ah);
            } else {
                double th = texts.prefHeight(w);
                texts.resizeRelocate(x, y, w, th);
                actions.resizeRelocate(x, y + th + gap(), aw, ah);
            }
        }
    }

    /** Characters of a command the dock's question line shows before it cuts it short. */
    static final int DOCK_COMMAND = 80;

    /** The command a request runs, or null when it runs none. */
    private static @Nullable String commandOf(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        String command = call == null ? null : call.command();
        return command == null || command.isBlank() ? null : command.strip();
    }

    /** The command {@code request} runs as the dock and its line show it ({@link #shortCommand}), or null for none. */
    static @Nullable String shortCommandOf(AcpJson.PermissionRequest request) {
        String command = commandOf(request);
        return command == null ? null : shortCommand(command);
    }

    /** The command as the dock's question line shows it: its first line, at most {@link #DOCK_COMMAND} characters. */
    static String shortCommand(String command) {
        String first = command.strip().lines().findFirst().orElse("");
        boolean cut = first.length() > DOCK_COMMAND || command.strip().contains("\n");
        return cut ? first.substring(0, Math.min(first.length(), DOCK_COMMAND)).strip() + "…" : first;
    }

    /** The dock's question: "Allow {@code mvn test}?", "Allow this change? Edit Foo.java", "The agent has a question". */
    private TextFlow dockQuestionFlow() {
        if (questions != null) {
            // A form the agent asks for: what it says it needs, in the row. Claude Code's questions: how many.
            String message = messageOf(request);
            return AdeDecisionRecord.plain(
                    message != null
                            ? message
                            : tr(
                                    request.questions().size() <= 1 ? "agent.question.ask" : "agent.question.askMany",
                                    request.questions().size()));
        }
        String command = commandOf(request);
        if (command != null) {
            return AdeDecisionRecord.flow(
                    tr("ade.dock.allowCommand", AdeDecisionRecord.SLOT), shortCommand(command), true);
        }
        String title = request.title().isEmpty() ? tr("agent.permissionBody") : request.title();
        return AdeDecisionRecord.flow(
                tr(isEdit() ? "ade.dock.allowEdit" : "ade.dock.allowThis", AdeDecisionRecord.SLOT), title, false);
    }

    /**
     * The outward gate's line for this card ("↗ Outward action: pushes to other branches", H5), or null for any other
     * request: the dock shows it over who asks.
     */
    @Nullable
    String outwardNote() {
        String title = request.title();
        return title.startsWith(com.editora.agent.AgentOutward.MARK) ? title : null;
    }

    /** Sets the dock's muted line under the question ("" hides it): who asks, and "1 of 3 waiting". */
    void setDockMeta(String text) {
        Label meta = dockMeta;
        if (meta != null) {
            meta.setText(text);
            meta.setVisible(!text.isBlank());
        }
    }

    /** The dock's muted line, or "" (tests). */
    String dockMetaText() {
        Label meta = dockMeta;
        return meta == null || !meta.isVisible() ? "" : meta.getText();
    }

    /** The dock's question line as text, or "" off the dock (tests). */
    String dockQuestionText() {
        TextFlow q = dockQuestion;
        return q == null ? "" : AdeDecisionRecord.text(q);
    }

    /**
     * The dock's main answer: Allow once for a permission (Enter in the composer, P3); a question's Answer, when every
     * question has one. False when it could not answer (answered, the grace period, nothing to allow with).
     */
    boolean pressPrimary() {
        AgentQuestionForm form = questions;
        if (form != null) {
            return !answered && armed() && form.submit();
        }
        AcpJson.PermissionOption p = primary;
        return p != null && choose(p);
    }

    /** Whether it is the dock's row. */
    boolean docked() {
        return docked;
    }

    /** The answers of the dock's row, left to right; empty off the dock (tests, and the dock's focus). */
    List<ButtonBase> dockButtons() {
        return List.copyOf(dockButtons);
    }

    /** The dock's Allow once, Allow… and Reject, or null off the dock or on a question (tests). */
    @Nullable
    Button dockAllow() {
        return dockAllow;
    }

    @Nullable
    MenuButton dockMore() {
        return dockMore;
    }

    @Nullable
    Button dockReject() {
        return dockReject;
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
        if (docked) {
            onDockKey(e);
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

    /**
     * The dock's keys, while one of its row's answers has the focus: ← and → move between them, Enter answers with the
     * one focused (Allow… opens its menu), Esc denies. ↑ and ↓ are the dock's: they step through the requests waiting.
     */
    private void onDockKey(KeyEvent e) {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        int at = owner instanceof ButtonBase b ? dockButtons.indexOf(b) : -1;
        switch (e.getCode()) {
            case LEFT, RIGHT -> {
                if (at < 0) {
                    return;
                }
                int step = e.getCode() == KeyCode.LEFT ? -1 : 1;
                for (int i = at + step; i >= 0 && i < dockButtons.size(); i += step) {
                    ButtonBase next = dockButtons.get(i);
                    if (next.isVisible() && !next.isDisabled()) {
                        next.requestFocus();
                        break;
                    }
                }
                e.consume();
            }
            case ENTER -> {
                if (at >= 0) {
                    if (dockButtons.get(at) instanceof MenuButton menu) {
                        menu.show();
                    } else {
                        dockButtons.get(at).fire();
                    }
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
            line = tr("agent.question.answered", AcpQuestions.summary(request, answers));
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
