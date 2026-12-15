package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The two cards of a turn in the ADE transcript (docs/ade-transcript.md, "The task list and the wrap-up card"), and
 * the state behind both:
 *
 * <ul>
 *   <li>The <b>task list</b> ({@link #taskCard()}), pinned above the transcript's scrolling list: the turn's live plan,
 *       "Tasks · 2 of 4", a progress bar and one row per task (☐ ◐ ☑, each with its status colour too), open while
 *       tasks are left and folded to its line when the turn ends. It shows only while the turn has a task list.
 *   <li>The <b>plan card</b> ({@link AdePlanCard}), an entry of the transcript, while the agent's plan waits for the
 *       user ({@link AdePlanApproval}): the plan to read. Its actions, Implement, Approve only, Reject (with an
 *       optional comment for the agent), Open plan and, for an agent that asks in a permission request, its own
 *       answers under More, wait in the decision dock over the composer ({@link #planActionsView()}, P3), the one
 *       control for that decision (ADE review 2026-12-10, U2); once answered the card stays, saying how.
 *   <li>The <b>recap</b> ({@link #recapBox()}), in the footer of the turn that ended last (P2,
 *       docs/ade-transcript.md, "Turns"): what the footer does not say itself (that the turn failed, its tasks done,
 *       how its plan was answered) and at most one question and two buttons ({@link Asker}). The footer shows the
 *       files the turn changed with Review and Undo, so a recap button that is the turn's own Review or Undo is not
 *       drawn twice; the recap commands still press it. It goes as the next turn starts. When the agent's reply
 *       claims a success the turn's evidence does not show (H6, {@link AdeTurnEvidence}), the recap also offers
 *       <b>Ask the Agent to verify</b>, which drafts a message in the composer and never sends it (decision D5).
 * </ul>
 *
 * <p>Neither does work for the transcript's reply and thought chunks, and while the task list is folded or hidden a
 * new plan only updates its head line: the task rows are built when they show ({@link #rowBuilds()}). FX thread.
 */
final class AdeTurnCards {

    private static final PseudoClass DONE_ALL = PseudoClass.getPseudoClass("complete");
    private static final PseudoClass FAILED = PseudoClass.getPseudoClass("failed");
    /** A recap button that cannot act now: drawn grayed, still a button, so its tooltip says why. */
    private static final PseudoClass BLOCKED = PseudoClass.getPseudoClass("blocked");

    /** What the turn's cards show: no card, the task list working, a plan waiting, or the turn's wrap-up. */
    enum State {
        HIDDEN,
        WORKING,
        PLAN,
        DONE
    }

    /**
     * One recap button: its label and what it does. A null {@code run} is shown as text, not as a button: what the
     * agent offered that Editora will not run ({@link AdeRecapAsker}). {@code help} is its accessible help, or null.
     * {@code blocked}, when not null, says why the button cannot act now (null: it can), asked as the card shows and
     * again as the pointer comes to its buttons: a button it gives a reason is drawn grayed, the reason its tooltip and
     * accessible help. It stays a button, so the tooltip shows and the keyboard reaches it; {@code run} says why.
     */
    record Action(
            String label,
            @Nullable Runnable run,
            @Nullable String help,
            @Nullable Supplier<@Nullable String> blocked) {
        Action(String label, Runnable run) {
            this(label, run, null);
        }

        Action(String label, @Nullable Runnable run, @Nullable String help) {
            this(label, run, help, null);
        }

        /** Shown as text, never run, with {@code help} saying why. */
        static Action text(String label, String help) {
            return new Action(label, null, help);
        }
    }

    /** What the recap asks and offers: at most one question, at most two buttons, the first the main one. */
    record Ask(@Nullable String question, List<Action> actions) {
        static final Ask NONE = new Ask(null, List.of());

        Ask {
            actions = List.copyOf(actions);
            if (actions.size() > 2) {
                throw new IllegalArgumentException("a recap offers at most two buttons");
            }
        }
    }

    /**
     * What a turn that ended did, for the recap line and for the {@link Asker}: whether it failed, its tasks done of
     * all, the files it changed with their lines added and removed (0 until counted), what the wrap-up's actions do
     * (null when it changed no file), and a note about the plan the user answered (null for none).
     */
    record Recap(
            boolean failed,
            int tasksDone,
            int tasks,
            int files,
            int added,
            int removed,
            TranscriptEvent.@Nullable TurnActions actions,
            @Nullable String note) {}

    /**
     * The question and buttons of a recap: the hook M5 fills (docs/ade-plan.md, item 8 of the UX comparison). It is
     * asked once per recap that changes, never per transcript event.
     */
    interface Asker {
        Ask ask(Recap recap);
    }

    /** Until M5: Review and Undo when the turn changed files (the wrap-up card's own two), no question. */
    static final Asker WRAP_UP = recap -> {
        TranscriptEvent.TurnActions a = recap.actions();
        return a == null
                ? Ask.NONE
                : new Ask(
                        null,
                        List.of(
                                new Action(tr("agent.summary.review"), a.review()),
                                new Action(tr("agent.summary.undo"), a.undo())));
    };

    /** What the plan actions do to the chat's agent; the ADE gives one per chat it shows. */
    interface PlanHost {
        /** Gives the composer the keyboard: an answered plan's actions, which had it, are gone (T15). */
        default void focusComposer() {}

        /** The modes the agent offers (empty: none). */
        List<AcpJson.ModeInfo> modes();

        /** The mode the agent is in, or null when unknown. */
        @Nullable
        String modeId();

        /** Switches the agent to {@code mode}, then runs {@code then} once the agent took it (not when it refused). */
        void switchMode(AcpJson.ModeInfo mode, Runnable then);

        /** Sends {@code prompt} to the agent: now, or as the turn that runs ends. */
        void sendAfterTurn(String prompt);

        /** Stops the turn that runs. */
        void stopTurn();

        /** Shows the Plan pane. */
        void openPlan();

        /** A host with no agent behind it: no modes, and every action does nothing. */
        PlanHost NONE = new PlanHost() {
            @Override
            public List<AcpJson.ModeInfo> modes() {
                return List.of();
            }

            @Override
            public @Nullable String modeId() {
                return null;
            }

            @Override
            public void switchMode(AcpJson.ModeInfo mode, Runnable then) {}

            @Override
            public void sendAfterTurn(String prompt) {}

            @Override
            public void stopTurn() {}

            @Override
            public void openPlan() {}
        };
    }

    private final TranscriptModel model;
    private final Supplier<PlanHost> host;
    private final LongSupplier clock;
    private Asker asker = WRAP_UP;

    // The task list, pinned above the transcript.
    private final VBox taskCard = new VBox();
    private final PressableBox toggle = new PressableBox(() -> {});
    private final Label chevron = new Label();
    private final Label glyph = new Label();
    private final Label title = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final VBox rows = new VBox();
    private final Button implement = new Button(tr("ade.plan.implement"));
    private final Button approveOnly = new Button(tr("ade.plan.approveOnly"));
    private final Button reject = new Button(tr("ade.plan.reject"));
    private final Button openPlan = new Button(tr("ade.plan.openPlan"));
    /** The agent's own answers to a plan request, under More (decision 2). */
    private final MenuButton more = new MenuButton(tr("ade.planCard.more"));

    private final FlowPane planActions = new FlowPane();
    private final Label whyDisabled = new Label();
    private final TextField comment = new TextField();
    private final Button rejectSend = new Button(tr("ade.plan.rejectSend"));
    private final Button rejectCancel = new Button(tr("dialog.cancel"));
    private final HBox rejectRow;

    // The wrap-up card, the transcript's last entry once the turn ended.
    private final VBox recapBox = new VBox();
    private final Label recapLine = new Label();
    private final Label question = new Label();
    private final HBox askButtons = new HBox();
    /** Ask the Agent to verify (H6): drafts a message asking the agent to run its checks; never sends it. */
    private final Button verify = new Button(tr("ade.evidence.verify"));
    /** What grays each recap button that can be blocked, by its reason now ({@link #grayBlocked}). */
    private final List<Runnable> grays = new ArrayList<>();

    private List<AcpJson.PlanEntry> plan = List.of();
    private boolean busy;
    /** A turn began in what this saw (a prompt), so a recap has something to say. */
    private boolean turnSeen;

    private boolean failed;
    private AdePlanApproval.@Nullable Waiting waiting;
    /** When the plan began to wait here ({@link #clock}): an action before the grace period is a stray click. */
    private long waitingSince;
    /** The card of the plan that waits, holding its actions; null while none waits. */
    private @Nullable AdePlanCard current;
    /** The card of the plan answered last, and its id: an answer said more exactly a moment later updates it. */
    private @Nullable AdePlanCard lastCard;

    private long lastCardId = -1;
    /** What a link in a plan does. */
    private @Nullable Consumer<String> onLink;

    /** The user pressed Reject: the comment field shows. */
    private boolean rejecting;

    private @Nullable String note;
    private long summaryId = -1;
    private int fileCount;
    private TranscriptEvent.@Nullable TurnActions summaryActions;
    private List<TranscriptEvent.FileChange> changed = List.of();
    /** The user opened (true) or folded (false) the task list; null: it follows its state. Held until that changes. */
    private @Nullable Boolean userOpen;

    /** The state last shown: a new state folds or opens the task list as that state does, whatever was chosen. */
    private State shownState = State.HIDDEN;
    /** The task rows no longer show {@link #plan}: rebuilt when they next show. */
    private boolean rowsStale = true;

    private @Nullable Recap askedFor;
    /** What the wrap-up card's buttons run, in order: what the recap commands press (KBD-01). */
    private List<Runnable> askRuns = List.of();
    /** Why each of {@link #askRuns} cannot act now, for the recap commands' gray (null: never blocked). */
    private List<@Nullable Supplier<@Nullable String>> askBlocked = List.of();
    /** The last turn's evidence (H6), or null for no chip. */
    private com.editora.session.TurnEvidence.@Nullable Verdict evidence;
    /** What a drafted message goes to: the composer, unsent; null until the ADE sets it (no offer then). */
    private @Nullable Consumer<String> onDraft;
    /** Runs after each {@link #refresh}: the transcript tells the window its card commands may have changed. */
    private Runnable onChange = () -> {};

    private int rowBuilds;
    private int asks;

    AdeTurnCards(TranscriptModel model, Supplier<PlanHost> host, LongSupplier clock) {
        this.model = model;
        this.host = host;
        this.clock = clock;

        taskCard.getStyleClass().addAll("ade-box", "ade-task-card");
        UiZoom.spacing(taskCard, 4);
        taskCard.setAccessibleRole(AccessibleRole.PARENT);
        taskCard.setAccessibleText(tr("ade.tasks.name"));
        head(toggle, chevron, glyph, title);
        progress.getStyleClass().add("ade-plan-progress");
        UiZoom.prefWidth(progress, 120);
        progress.setMinWidth(Region.USE_PREF_SIZE);
        toggle.getChildren().add(progress);
        toggle.setAction(this::toggleOpen);

        rows.getStyleClass().add("ade-box-rows");
        UiZoom.spacing(rows, 2);

        implement.getStyleClass().addAll("small", "accent");
        implement.setOnAction(e -> implement());
        approveOnly.getStyleClass().add("small");
        approveOnly.setOnAction(e -> approveOnly());
        reject.getStyleClass().add("small");
        reject.setOnAction(e -> startReject());
        openPlan.getStyleClass().addAll("small", "flat");
        openPlan.setOnAction(e -> openPlan());
        // The chords too, read from the keymap (decision 2: the four actions with chords).
        CommandTips.name(implement, AdeSessions.IMPLEMENT_PLAN, () -> tr("ade.plan.implement"));
        CommandTips.name(approveOnly, AdeSessions.APPROVE_PLAN, () -> tr("ade.plan.approveOnly"));
        CommandTips.name(reject, AdeSessions.REJECT_PLAN, () -> tr("ade.plan.reject"));
        CommandTips.name(openPlan, AdeSessions.OPEN_PLAN, () -> tr("ade.plan.openPlan"));
        more.getStyleClass().addAll("small", "flat", "ade-plan-more");
        more.setAccessibleHelp(tr("ade.planCard.more.help"));
        for (Region b : List.of(implement, approveOnly, reject, openPlan, more)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        whyDisabled.getStyleClass().add("ade-box-why");
        whyDisabled.setWrapText(true);
        planActions.getChildren().addAll(implement, approveOnly, reject, openPlan, more, whyDisabled);
        planActions.setHgap(UiZoom.px(6));
        planActions.setVgap(UiZoom.px(4));
        planActions.getStyleClass().add("ade-box-actions");

        comment.setPromptText(tr("ade.plan.rejectComment"));
        comment.setAccessibleText(tr("ade.plan.rejectComment"));
        HBox.setHgrow(comment, Priority.ALWAYS);
        comment.setOnAction(e -> reject(comment.getText())); // Enter
        comment.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                cancelReject();
                e.consume();
            }
        });
        rejectSend.getStyleClass().addAll("small", "danger");
        rejectSend.setOnAction(e -> reject(comment.getText()));
        rejectCancel.getStyleClass().add("small");
        rejectCancel.setOnAction(e -> cancelReject());
        rejectSend.setMinWidth(Region.USE_PREF_SIZE);
        rejectCancel.setMinWidth(Region.USE_PREF_SIZE);
        rejectRow = UiZoom.spacing(new HBox(comment, rejectSend, rejectCancel), 6);
        rejectRow.setAlignment(Pos.CENTER_LEFT);
        taskCard.getChildren().addAll(toggle, rows);

        recapBox.getStyleClass().add("ade-recap");
        UiZoom.spacing(recapBox, 4);
        recapBox.setAccessibleRole(AccessibleRole.PARENT);
        recapBox.setAccessibleText(tr("ade.wrapUp.name"));
        recapLine.getStyleClass().add("ade-recap-line");
        recapLine.setWrapText(true);
        recapLine.setMinWidth(0);
        question.getStyleClass().add("ade-box-question");
        question.setWrapText(true);
        question.setMinWidth(0);
        askButtons.getStyleClass().add("ade-box-ask");
        askButtons.setOnMouseEntered(e -> grayBlocked()); // a reason may have come or gone since the card showed
        askButtons.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(askButtons, 6);
        verify.getStyleClass().addAll("small", "ade-evidence-verify");
        verify.setMinWidth(Region.USE_PREF_SIZE);
        verify.setOnAction(e -> askToVerify());
        CommandTips.name(
                verify,
                AdeSessions.ASK_TO_VERIFY,
                () -> tr("ade.evidence.verify"),
                () -> tr("ade.evidence.verify.help"));
        verify.setAccessibleHelp(tr("ade.evidence.verify.help"));
        recapBox.getChildren().addAll(recapLine, askButtons, verify);

        refresh();
    }

    /** Lays out a card's head: the chevron, the state's glyph and the title, as one button that folds the card. */
    private static void head(PressableBox head, Label chevron, Label glyph, Label title) {
        chevron.getStyleClass().add("agent-tool-chevron");
        chevron.setMinWidth(Region.USE_PREF_SIZE);
        glyph.getStyleClass().add("ade-box-glyph");
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        title.getStyleClass().add("ade-box-title");
        title.setMinWidth(0);
        head.getChildren().addAll(chevron, glyph, title);
        head.getStyleClass().add("ade-box-head");
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMinWidth(0);
        head.setMaxWidth(Double.MAX_VALUE);
        UiZoom.spacing(head, 6);
    }

    /** The task list, pinned above the transcript; not managed while it has nothing to show. */
    VBox taskCard() {
        return taskCard;
    }

    /**
     * The recap, which the transcript puts in the footer of the turn that ended last (P2): its line and its question and
     * buttons; empty while no turn ended.
     */
    VBox recapBox() {
        return recapBox;
    }

    /** Sets what runs after the cards show a change: what their commands can act on may have changed. */
    void setOnChange(Runnable r) {
        this.onChange = r;
    }

    /** Sets what a link in a plan card does. */
    void setOnLink(@Nullable Consumer<String> onLink) {
        this.onLink = onLink;
    }

    /** Sets where Ask the Agent to verify puts its message: the composer, unsent. Null: the recap offers none. */
    void setOnDraft(@Nullable Consumer<String> onDraft) {
        this.onDraft = onDraft;
        refresh();
    }

    /** The turn that ended has {@code verdict} for evidence (H6; null: no chip). Told once per finished turn. */
    void evidence(com.editora.session.TurnEvidence.@Nullable Verdict verdict) {
        evidence = verdict;
        refresh();
    }

    /** The last turn's evidence, or null (tests). */
    com.editora.session.TurnEvidence.@Nullable Verdict evidence() {
        return evidence;
    }

    /**
     * Whether the recap offers Ask the Agent to verify: a turn ended whose reply claims a success its evidence does not
     * show, and there is a composer to draft into.
     */
    boolean verifyOffered() {
        com.editora.session.TurnEvidence.Verdict v = evidence;
        return onDraft != null && v != null && v.attention() && wrapUpShown();
    }

    /** Ask the Agent to verify: drafts the message in the composer, never sends it. False when it is not offered. */
    boolean askToVerify() {
        com.editora.session.TurnEvidence.Verdict v = evidence;
        Consumer<String> draft = onDraft;
        if (!verifyOffered() || v == null || draft == null) {
            return false;
        }
        draft.accept(AdeTurnEvidence.draft(v));
        return true;
    }

    /** Replaces the hook that gives a recap its question and buttons (M5). */
    void setAsker(Asker asker) {
        this.asker = asker;
        askedFor = null;
        refresh();
    }

    // --- what the transcript tells it ------------------------------------------------------------------------

    /** A prompt started a turn: the last turn's plan, wrap-up and answer go. */
    void turnStarted() {
        plan = List.of();
        turnSeen = true;
        failed = false;
        if (waiting != null) {
            answeredCard(null); // a prompt answered it in its own words
        }
        waiting = null;
        rejecting = false;
        note = null;
        summaryId = -1;
        fileCount = 0;
        summaryActions = null;
        changed = List.of();
        evidence = null;
        userOpen = null;
        rowsStale = true;
        refresh();
    }

    /** The turn's plan, a full replacement of the one before (empty: none). */
    void setPlan(List<AcpJson.PlanEntry> entries) {
        if (entries.isEmpty() || plan.isEmpty()) {
            userOpen = null; // a new plan follows its state again
        }
        plan = List.copyOf(entries);
        rowsStale = true;
        refresh();
    }

    /**
     * A turn started or ended. Whether a plan waits once it ended is the model's ({@link TranscriptEvent.PlanWait}):
     * the agent's modes are not read here, so a plan still waits after the agent was released while idle (L3), and a
     * rejected plan does not come back as the chat is shown again (T5).
     */
    void setBusy(boolean on) {
        busy = on;
        if (on) {
            // A new turn's recap is asked for afresh at its end, even when its counts equal the last one's: the
            // agent's offer is in its reply, which the recap does not hold.
            askedFor = null;
        }
        refresh();
    }

    /** The turn ended in plan mode: its plan waits ({@code event}), unless the turn failed. */
    void planWaited(TranscriptEvent.PlanWait event) {
        if (failed || waiting != null) {
            return;
        }
        startWaiting(AdePlanApproval.InPlanMode.of(event));
        refresh();
    }

    /** Plan {@code id} was answered with {@code outcome}, here or in another view. */
    void planAnswered(long id, TranscriptEvent.PlanOutcome outcome) {
        AdePlanApproval.Waiting w = waiting;
        if (w != null && AdePlanApproval.idOf(w) == id) {
            waiting = null;
            rejecting = false;
            note = noteFor(outcome);
            answeredCard(outcome);
            lastCardId = id;
            refresh();
        } else if (id == lastCardId && lastCard != null) {
            note = noteFor(outcome);
            lastCard.answered(outcome); // said more exactly: Approve only, after its request was allowed
            refresh();
        }
    }

    /** What the wrap-up says of a plan answered with {@code outcome}, or null for nothing. */
    private static @Nullable String noteFor(TranscriptEvent.PlanOutcome outcome) {
        return switch (outcome) {
            case APPROVE -> tr("ade.box.approved");
            case REJECT -> tr("ade.box.rejected");
            case IMPLEMENT, LEFT -> null;
        };
    }

    /** Permission request {@code id} came: a request to leave plan mode makes the plan wait. */
    void permission(long id, AcpJson.PermissionRequest request) {
        if (AdePlanApproval.isPlanRequest(request)) {
            startWaiting(new AdePlanApproval.Asked(id, request));
            refresh();
        }
    }

    /** Permission request {@code id} was answered with {@code optionId}, here or anywhere, or ended unanswered. */
    void permissionSettled(long id, @Nullable String optionId) {
        if (waiting instanceof AdePlanApproval.Asked asked && asked.id() == id) {
            waiting = null;
            rejecting = false;
            AcpJson.PermissionOption chosen = null;
            for (AcpJson.PermissionOption o : asked.request().options()) {
                if (o.optionId().equals(optionId)) {
                    chosen = o;
                }
            }
            answeredCard(chosen == null ? null : AdePlanApproval.outcomeOf(chosen));
            lastCardId = id;
            refresh();
        }
    }

    /**
     * The card of a plan in the transcript (its id {@code id}, its text {@code text}): the live one, holding the
     * actions, while that plan waits; else a card that says how it was answered ({@code outcome}; null with
     * {@code answered}: it ended unanswered).
     */
    Node planCard(long id, String text, boolean answered, TranscriptEvent.@Nullable PlanOutcome outcome) {
        AdePlanApproval.Waiting w = waiting;
        AdePlanCard live = current;
        if (w != null && live != null && AdePlanApproval.idOf(w) == id) {
            return live;
        }
        AdePlanCard past = new AdePlanCard(text, tr("ade.box.planReady"), onLink);
        past.answered(answered ? outcome : null);
        return past;
    }

    /** The card of a plan the agent wrote in Markdown ({@link AdePlanCard#written}); {@code removed}: taken back. */
    AdePlanCard writtenPlanCard(String text, boolean removed) {
        return AdePlanCard.written(text, removed, onLink);
    }

    /** The card of the plan that waits, or null (tests). */
    @Nullable
    AdePlanCard currentPlanCard() {
        return current;
    }

    /** The card of the plan that waited until now says how it was answered and lets go of the actions. */
    private void answeredCard(TranscriptEvent.@Nullable PlanOutcome outcome) {
        AdePlanCard card = current;
        if (card == null) {
            return;
        }
        // The actions are in the decision dock (P3): the focus may have been on one of them.
        boolean hadFocus = focusInside(card) || focusInside(planActions) || focusInside(rejectRow);
        card.answered(outcome);
        lastCard = card;
        current = null;
        if (hadFocus) {
            host.get().focusComposer(); // the focus was on a control just taken away (T15)
        }
    }

    private static boolean focusInside(Node card) {
        Node focus = card.getScene() == null ? null : card.getScene().getFocusOwner();
        for (Node n = focus; n != null; n = n.getParent()) {
            if (n == card) {
                return true;
            }
        }
        return false;
    }

    /**
     * The turn failed. Live, its end comes first and, in plan mode, its plan's wait ({@link #planWaited}): a failed
     * turn has no plan to approve, so that wait is dropped (review round 2, A3).
     */
    void failed() {
        failed = true;
        if (waiting instanceof AdePlanApproval.InPlanMode) {
            waiting = null;
            rejecting = false;
            answeredCard(null);
        }
        refresh();
    }

    /** The turn changed {@code count} files; {@code actions} are the wrap-up's. */
    void summary(long id, int count, TranscriptEvent.TurnActions actions) {
        summaryId = id;
        fileCount = count;
        summaryActions = actions == AdeChatLogs.LOGGED ? null : actions; // a closed session's turn: nothing to do (C12)
        changed = List.of();
        refresh();
    }

    /** The per-file line counts of summary {@code id}, once worked out. */
    void files(long id, List<TranscriptEvent.FileChange> files) {
        if (id != summaryId) {
            return;
        }
        changed = List.copyOf(files);
        refresh();
    }

    /** The chat was emptied. */
    void clear() {
        turnStarted();
        turnSeen = false;
        busy = false;
        refresh();
    }

    private void startWaiting(AdePlanApproval.Waiting w) {
        waiting = w;
        waitingSince = clock.getAsLong();
        rejecting = false;
        userOpen = null;
        String text = w instanceof AdePlanApproval.Asked ? AdePlanApproval.textOf(w) : "";
        AdePlanCard card = new AdePlanCard(text, planTitle(), onLink);
        // The actions wait in the decision dock over the composer (P3), not on the card: planActionsView().
        current = card;
        fillMore(w);
    }

    /** The plan's actions (Implement, Approve only, Reject, Open plan, More), which the decision dock shows (P3). */
    Region planActionsView() {
        return planActions;
    }

    /** The plan's reject comment row (the comment, Reject and send, Cancel), under its actions in the dock. */
    Region rejectRowView() {
        return rejectRow;
    }

    /** What the dock's head says of the plan that waits: "Plan ready for review", with its task count. */
    String dockPlanTitle() {
        return planTitle();
    }

    /** The model's id of the plan that waits (its request's or its plan wait's), or -1 while none waits. */
    long waitingId() {
        AdePlanApproval.Waiting w = waiting;
        return w == null ? -1 : AdePlanApproval.idOf(w);
    }

    /** The plan card's head while it waits: "Plan ready for review", with its task count when it has tasks. */
    private String planTitle() {
        return plan.isEmpty() ? tr("ade.box.planReady") : tr("ade.box.planReady.tasks", plan.size());
    }

    /** More: the agent's own answers to its plan request, in its own words; none for a plan mode. */
    private void fillMore(AdePlanApproval.Waiting w) {
        more.getItems().clear();
        if (w instanceof AdePlanApproval.Asked asked) {
            for (AcpJson.PermissionOption o : asked.request().options()) {
                MenuItem item = new MenuItem(o.name().isEmpty() ? o.optionId() : o.name());
                item.setOnAction(e -> answerWith(o));
                more.getItems().add(item);
            }
        }
        boolean any = !more.getItems().isEmpty();
        more.setVisible(any);
        more.setManaged(any);
    }

    /** Answers the plan request that waits with the agent's own {@code option} (More). False when it cannot. */
    boolean answerWith(AcpJson.PermissionOption option) {
        if (!(waiting instanceof AdePlanApproval.Asked asked) || !armed()) {
            return false;
        }
        model.answerPlan(asked.id(), AdePlanApproval.outcomeOf(option));
        return model.settlePermission(asked.id(), option.optionId());
    }
    // --- the plan actions --------------------------------------------------------------------------------------

    /**
     * Implement: approves the plan and has the agent carry it out, in its implementing mode. A request is answered
     * with its allow option; a plan mode is left for {@link AdePlanApproval#implementMode} and "Implement the plan."
     * is sent. False when no plan waits, there is nothing to switch to, or the plan has shown too briefly.
     */
    boolean implement() {
        AdePlanApproval.Waiting w = waiting;
        if (w == null || !armed()) {
            return false;
        }
        switch (w) {
            case AdePlanApproval.Asked asked -> {
                AcpJson.PermissionOption allow =
                        AdePlanApproval.approveOption(asked.request().options());
                if (allow == null) {
                    return false;
                }
                model.answerPlan(asked.id(), TranscriptEvent.PlanOutcome.IMPLEMENT);
                return model.settlePermission(asked.id(), allow.optionId());
            }
            case AdePlanApproval.InPlanMode inPlan -> {
                AcpJson.ModeInfo to = inPlan.implement();
                if (to == null || !reachable(to)) {
                    return false;
                }
                PlanHost h = host.get();
                model.answerPlan(inPlan.id(), TranscriptEvent.PlanOutcome.IMPLEMENT);
                h.switchMode(to, () -> h.sendAfterTurn(tr("ade.plan.implementPrompt")));
                return true;
            }
        }
    }

    /**
     * Whether the agent can be switched to {@code mode} now: it is live and offers it. When it is not, the switch is
     * still asked for, so the user hears why nothing happens, and the plan keeps waiting with its actions.
     */
    private boolean reachable(AcpJson.ModeInfo mode) {
        PlanHost h = host.get();
        for (AcpJson.ModeInfo m : h.modes()) {
            if (m.id().equals(mode.id())) {
                return true;
            }
        }
        h.switchMode(mode, () -> {}); // says the agent is not running
        return false;
    }

    /**
     * Approve only: approves the plan without starting the work. A plan mode is left for the implementing mode and
     * nothing is sent. A request is answered with its allow option and the turn is then stopped, since an agent that
     * asks mid-turn goes on with the work as soon as it is allowed.
     */
    boolean approveOnly() {
        AdePlanApproval.Waiting w = waiting;
        if (w == null || !armed()) {
            return false;
        }
        switch (w) {
            case AdePlanApproval.Asked asked -> {
                AcpJson.PermissionOption allow =
                        AdePlanApproval.approveOption(asked.request().options());
                if (allow == null) {
                    return false;
                }
                model.answerPlan(asked.id(), TranscriptEvent.PlanOutcome.APPROVE);
                if (!model.settlePermission(asked.id(), allow.optionId())) {
                    return false;
                }
                host.get().stopTurn();
                refresh();
                return true;
            }
            case AdePlanApproval.InPlanMode inPlan -> {
                AcpJson.ModeInfo to = inPlan.implement();
                if (to == null || !reachable(to)) {
                    return false;
                }
                model.answerPlan(inPlan.id(), TranscriptEvent.PlanOutcome.APPROVE);
                host.get().switchMode(to, () -> {});
                return true;
            }
        }
    }

    /** Reject: shows the field for an optional comment, focused. */
    void startReject() {
        if (waiting == null) {
            return;
        }
        rejecting = true;
        refresh();
        focusWhenShown(comment);
    }

    /**
     * Focuses {@code field} now, or, when its card is not in the scene yet (Reject run in the pulse its plan arrived
     * in, before the transcript laid the card out), just after the pulse that shows it, while the comment is still
     * wanted.
     */
    private void focusWhenShown(javafx.scene.Node field) {
        if (field.getScene() != null) {
            field.requestFocus();
            return;
        }
        field.sceneProperty().addListener(new javafx.beans.value.ChangeListener<javafx.scene.Scene>() {
            @Override
            public void changed(
                    javafx.beans.value.ObservableValue<? extends javafx.scene.Scene> o,
                    javafx.scene.@Nullable Scene was,
                    javafx.scene.@Nullable Scene now) {
                if (now != null) {
                    field.sceneProperty().removeListener(this);
                    // Attached in the middle of the transcript's layout, where the field cannot take the focus yet
                    // (not tree-visible, no skin): after this pulse, it can.
                    javafx.application.Platform.runLater(() -> {
                        if (rejecting && field.getScene() != null) {
                            field.requestFocus();
                        }
                    });
                }
            }
        });
    }

    private void cancelReject() {
        rejecting = false;
        comment.clear();
        refresh();
        reject.requestFocus();
    }

    /**
     * Rejects the plan: the agent keeps planning. A request is answered with its reject option; a plan mode is kept.
     * A comment that is not blank goes to the agent as a prompt, as soon as the turn running ends.
     */
    boolean reject(String text) {
        AdePlanApproval.Waiting w = waiting;
        if (w == null || !armed()) {
            return false;
        }
        String said = text.strip();
        switch (w) {
            case AdePlanApproval.Asked asked -> {
                AcpJson.PermissionOption no =
                        AdePlanApproval.rejectOption(asked.request().options());
                if (no == null) {
                    return false;
                }
                model.answerPlan(asked.id(), TranscriptEvent.PlanOutcome.REJECT);
                if (!model.settlePermission(asked.id(), no.optionId())) {
                    return false;
                }
            }
            case AdePlanApproval.InPlanMode inPlan -> model.answerPlan(inPlan.id(), TranscriptEvent.PlanOutcome.REJECT);
        }
        rejecting = false;
        comment.clear();
        if (!said.isEmpty()) {
            host.get().sendAfterTurn(tr("ade.plan.rejectPrompt", said));
        }
        refresh();
        return true;
    }

    /** Open plan: shows the Plan pane. */
    void openPlan() {
        host.get().openPlan();
    }

    // --- the cards' commands (KBD-01: every button is a command too, docs/ade-transcript.md) ---------------------

    /** Whether a plan waits for the user: what Implement, Approve only, Reject and Open plan act on. */
    boolean planWaits() {
        return waiting != null;
    }

    /** The Reject command: shows the comment field, focused, as the button does. False when no plan waits. */
    boolean rejectFromCommand() {
        if (waiting == null) {
            return false;
        }
        startReject();
        return true;
    }

    /** What the last turn's Review and Undo do, or null while no turn ended or it changed no file. */
    TranscriptEvent.@Nullable TurnActions turnActions() {
        return wrapUpShown() ? summaryActions : null;
    }

    /**
     * How many buttons the recap offers now: what the recap commands can press. The turn's own Review and Undo are among
     * them, though its footer draws them, not the recap.
     */
    int recapButtons() {
        return wrapUpShown() ? askRuns.size() : 0;
    }

    /** Why the recap's button {@code index} cannot act now, or null (it can, or it has none there). */
    @Nullable
    String recapButtonBlocked(int index) {
        if (index < 0 || index >= recapButtons()) {
            return null;
        }
        Supplier<@Nullable String> blocked = askBlocked.get(index);
        return blocked == null ? null : blocked.get();
    }

    /** Presses the recap's button {@code index} (0 the first); false when it has none there. */
    boolean pressRecapButton(int index) {
        if (index < 0 || index >= recapButtons()) {
            return false;
        }
        askRuns.get(index).run();
        return true;
    }

    /** Whether the plan has shown long enough for an action on it to count (as the permission card's grace). */
    private boolean armed() {
        return clock.getAsLong() - waitingSince > AgentCoordinator.PERMISSION_GRACE_NANOS;
    }

    // --- showing it --------------------------------------------------------------------------------------------

    /** What the cards show now. */
    State state() {
        if (waiting != null) {
            return State.PLAN;
        }
        if (busy) {
            return plan.isEmpty() ? State.HIDDEN : State.WORKING;
        }
        return turnSeen || !plan.isEmpty() ? State.DONE : State.HIDDEN;
    }

    /** Whether the task list shows: the turn has one. A plan that waits is the plan card's. */
    boolean taskCardShown() {
        return !plan.isEmpty();
    }

    /** Whether the recap shows: a turn ended and no plan waits. */
    boolean wrapUpShown() {
        return state() == State.DONE;
    }

    /** Whether the task list's rows show. */
    boolean open() {
        if (plan.isEmpty()) {
            return false;
        }
        if (userOpen != null) {
            return userOpen;
        }
        return switch (state()) {
            case WORKING -> done() < plan.size();
            case PLAN -> true;
            case DONE, HIDDEN -> false; // done: its line
        };
    }

    private void toggleOpen() {
        if (!plan.isEmpty()) {
            userOpen = !open();
            refresh();
        }
    }

    private int done() {
        return AdePlanPane.done(plan);
    }

    private void refresh() {
        State state = state();
        if (state != shownState) {
            shownState = state;
            userOpen = null;
        }
        showTaskCard(state);
        showPlanCard(state);
        showRecap(state == State.DONE);
        onChange.run();
    }

    private void showTaskCard(State state) {
        boolean show = taskCardShown();
        taskCard.setVisible(show);
        taskCard.setManaged(show);
        if (!show) {
            return; // hidden: nothing else is worked out
        }
        int total = plan.size();
        int done = done();
        boolean open = open();
        boolean planShown = state == State.PLAN;
        title.setText(tr("ade.plan.title", done, total));
        glyph.setText(total > 0 && done == total ? "☑" : "◐");
        taskCard.pseudoClassStateChanged(DONE_ALL, !planShown && state == State.DONE);
        boolean showProgress = total > 0;
        progress.setVisible(showProgress);
        progress.setManaged(showProgress);
        progress.setProgress(total == 0 ? 0 : (double) done / total);
        chevron.setText(total > 0 ? (open ? "▾" : "▸") : "");
        toggle.setAccessibleText(title.getText());
        toggle.setAccessibleHelp(total > 0 ? tr(open ? "ade.box.fold" : "ade.box.unfold") : null);

        rows.setVisible(open);
        rows.setManaged(open);
        if (open && rowsStale) {
            buildRows();
        }
    }

    /** The plan card's actions, as the plan that waits allows them. */
    private void showPlanCard(State state) {
        boolean planShown = state == State.PLAN;
        planActions.setVisible(planShown && !rejecting);
        planActions.setManaged(planShown && !rejecting);
        rejectRow.setVisible(planShown && rejecting);
        rejectRow.setManaged(planShown && rejecting);
        AdePlanCard card = current;
        if (planShown && card != null) {
            card.setWaitingTitle(planTitle());
            showPlanActions();
        }
    }

    private void showRecap(boolean show) {
        if (!show) {
            recapLine.setText("");
            showAsk(null);
            verify.setVisible(false);
            verify.setManaged(false);
            recapBox.setVisible(false);
            recapBox.setManaged(false);
            return; // no turn ended: nothing else is worked out
        }
        int total = plan.size();
        int done = done();
        String line = recapText(done, total);
        recapLine.setText(line);
        recapLine.setVisible(!line.isEmpty());
        recapLine.setManaged(!line.isEmpty());
        recapLine.pseudoClassStateChanged(FAILED, failed);
        showAsk(recap(done, total));
        boolean offer = verifyOffered();
        verify.setVisible(offer);
        verify.setManaged(offer);
        boolean any = !line.isEmpty() || askButtons.isManaged() || offer;
        recapBox.setVisible(any);
        recapBox.setManaged(any);
    }

    /**
     * The recap's line: what the footer does not say itself. "Failed", the tasks done ("Tasks · 2 of 4"), how the plan
     * was answered; "" when there is nothing of that (the footer says the files and how long it took).
     */
    private String recapText(int done, int total) {
        List<String> parts = new ArrayList<>();
        if (failed) {
            parts.add(tr("ade.box.failed"));
        }
        if (total > 0) {
            parts.add(tr("ade.box.tasks", done, total));
        }
        if (note != null) {
            parts.add(note);
        }
        return String.join(" · ", parts);
    }

    private void buildRows() {
        rowsStale = false;
        rowBuilds++;
        rows.getChildren().clear();
        for (AcpJson.PlanEntry e : ListCap.head(plan, AgentPanel.MAX_PLAN_ENTRIES)) {
            String status = AdePlanPane.status(e);
            Label row = new Label(AgentPanel.glyphFor(status) + " " + e.content());
            row.getStyleClass().addAll("ade-plan-row", "plan-entry-" + status);
            row.setWrapText(true);
            row.setAccessibleText(AdePlanPane.spoken(e));
            rows.getChildren().add(row);
        }
        Label more = ListCap.label(plan.size(), AgentPanel.MAX_PLAN_ENTRIES, "plan-entry-more");
        if (more != null) {
            rows.getChildren().add(more);
        }
    }

    private void showPlanActions() {
        AdePlanApproval.Waiting w = waiting;
        boolean canApprove;
        boolean canReject;
        switch (w) {
            case AdePlanApproval.Asked asked -> {
                canApprove = AdePlanApproval.approveOption(asked.request().options()) != null;
                canReject = AdePlanApproval.rejectOption(asked.request().options()) != null;
            }
            case AdePlanApproval.InPlanMode inPlan -> {
                canApprove = inPlan.implement() != null;
                canReject = true;
            }
            case null -> {
                canApprove = false;
                canReject = false;
            }
        }
        implement.setDisable(!canApprove);
        approveOnly.setDisable(!canApprove);
        reject.setDisable(!canReject);
        // A disabled button hears no hover, so the reason is a line beside the buttons as well as their help (KBD-04).
        String reason = canApprove ? null : tr("ade.box.noImplementMode");
        implement.setAccessibleHelp(reason);
        approveOnly.setAccessibleHelp(reason);
        whyDisabled.setText(reason == null ? "" : reason);
        whyDisabled.setVisible(reason != null);
        whyDisabled.setManaged(reason != null);
    }

    private Recap recap(int done, int total) {
        int added = 0;
        int removed = 0;
        for (TranscriptEvent.FileChange c : changed) {
            added += c.added();
            removed += c.removed();
        }
        return new Recap(failed, done, total, fileCount, added, removed, summaryActions, note);
    }

    /** Shows {@code recap}'s question and buttons, asking the {@link Asker} only when the recap changed. */
    private void showAsk(@Nullable Recap recap) {
        if (recap == null) {
            askedFor = null;
            askRuns = List.of();
            askBlocked = List.of();
            grays.clear();
            askButtons.getChildren().clear();
            askButtons.setVisible(false);
            askButtons.setManaged(false);
            return;
        }
        if (recap.equals(askedFor)) {
            return;
        }
        askedFor = recap;
        asks++;
        Ask ask = asker.ask(recap);
        grays.clear();
        List<Node> nodes = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        List<@Nullable Supplier<@Nullable String>> blocks = new ArrayList<>();
        String q = ask.question();
        if (q != null && !q.isBlank()) {
            question.setText(q);
            nodes.add(question);
        }
        boolean first = true;
        TranscriptEvent.TurnActions own = recap.actions();
        for (Action a : ask.actions()) {
            Runnable run = a.run();
            if (run != null && own != null && (run == own.review() || run == own.undo())) {
                runs.add(run); // the footer draws the turn's own Review and Undo; the recap commands still press them
                blocks.add(a.blocked());
                continue;
            }
            if (run == null) { // offered, not run: its label as text, with why
                Label text = new Label(a.label());
                text.getStyleClass().add("ade-box-offered");
                if (a.help() != null) {
                    text.setAccessibleHelp(a.help());
                    ControlNames.tip(text, a.help());
                }
                nodes.add(text);
                continue;
            }
            Button b = new Button(a.label());
            b.getStyleClass().add("small");
            if (first) {
                b.getStyleClass().add("accent");
                first = false;
            }
            b.setMinWidth(Region.USE_PREF_SIZE);
            if (a.help() != null) {
                b.setAccessibleHelp(a.help());
                ControlNames.tip(b, a.help()); // what it sends or runs, seen before it is pressed (C22)
            }
            Supplier<@Nullable String> blocked = a.blocked();
            if (blocked != null) {
                String help = a.help();
                Runnable gray = () -> {
                    String why = blocked.get();
                    String said = why == null ? help : tr("ade.recap.blocked", a.label(), why);
                    b.pseudoClassStateChanged(BLOCKED, why != null);
                    b.setAccessibleHelp(said);
                    ControlNames.tip(b, said);
                };
                gray.run();
                grays.add(gray);
                b.focusedProperty().addListener((o, was, now) -> {
                    if (now) {
                        gray.run();
                    }
                });
            }
            b.setOnAction(e -> run.run());
            nodes.add(b);
            runs.add(run);
            blocks.add(blocked);
        }
        askRuns = List.copyOf(runs);
        askBlocked = blocks;
        askButtons.getChildren().setAll(nodes);
        // A question wraps on a narrow column; the buttons keep their width.
        HBox.setHgrow(question, Priority.SOMETIMES);
        askButtons.setVisible(!nodes.isEmpty());
        askButtons.setManaged(!nodes.isEmpty());
    }

    /**
     * Asks each recap button that can be blocked again whether it can act now, and grays it, or not, with why: the
     * pointer came to the buttons, a button took the focus, or the window's commands may have changed. FX thread.
     */
    void grayBlocked() {
        for (Runnable gray : grays) {
            gray.run();
        }
    }

    // --- tests ------------------------------------------------------------------------------------------------

    /** The task list's head line (tests). */
    String titleText() {
        return title.getText();
    }

    /** The head line of the plan card that waits, or "" for none (tests). */
    String planTitleText() {
        AdePlanCard card = current;
        return card == null ? "" : card.titleText();
    }

    MenuButton moreButton() {
        return more;
    }

    /** The recap's line, "" for none (tests). */
    String recapText() {
        return recapLine.getText();
    }

    /** Times the task rows were built (tests: none while folded or hidden). */
    int rowBuilds() {
        return rowBuilds;
    }

    /** Times the {@link Asker} was asked (tests). */
    int asks() {
        return asks;
    }

    /** The task rows' texts, as last built (tests). */
    List<String> rowTexts() {
        List<String> out = new ArrayList<>();
        for (Node n : rows.getChildren()) {
            if (n instanceof Label l) {
                out.add(l.getText());
            }
        }
        return out;
    }

    /** Ask the Agent to verify (tests). */
    Button verifyButton() {
        return verify;
    }

    /** The recap buttons shown (tests). */
    List<Button> askButtons() {
        List<Button> out = new ArrayList<>();
        for (Node n : askButtons.getChildren()) {
            if (n instanceof Button b) {
                out.add(b);
            }
        }
        return out;
    }

    /** The recap items shown as text, not as buttons: offered, not run (tests). */
    List<String> askOffered() {
        List<String> out = new ArrayList<>();
        for (Node n : askButtons.getChildren()) {
            if (n instanceof Label l && n != question) {
                out.add(l.getText());
            }
        }
        return out;
    }

    /** The question shown, or null (tests). */
    @Nullable
    String questionText() {
        return askButtons.getChildren().contains(question) ? question.getText() : null;
    }

    AdePlanApproval.@Nullable Waiting waiting() {
        return waiting;
    }

    PressableBox toggle() {
        return toggle;
    }

    Button implementButton() {
        return implement;
    }

    Button approveOnlyButton() {
        return approveOnly;
    }

    Button rejectButton() {
        return reject;
    }

    Button openPlanButton() {
        return openPlan;
    }

    TextField commentField() {
        return comment;
    }

    boolean rejecting() {
        return rejecting;
    }
}
