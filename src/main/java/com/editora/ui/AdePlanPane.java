package com.editora.ui;

import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Plan pane (docs/ade-side-panes.md): the shown chat's current plan, live. A head line says how far it is
 * ("2 of 5 done") over a progress bar; one row per task shows its status as a glyph of its own shape (☐ ◐ ☑) as well
 * as a colour, and its priority as a word when the agent sent one. A plan is its turn's, as in the transcript: a new
 * prompt empties the pane until the agent sends the next one.
 *
 * <p>It mirrors the transcript's plan card ({@link AdePlanCard}): while a plan waits for approval (a plan request, or a
 * turn that ended in plan mode) the plan shows over the tasks, whole, since an agent like Claude Code sends it as text
 * with no task list; once approved it stays, as "Approved plan, turn 4", until the next plan (ADE review 2026-12-10,
 * U2). Under the tasks, a comment written on the plan goes to the agent as a prompt, about the selected task when one
 * is selected; while a turn runs it goes as the turn ends. A comment not sent stays with its chat (round 2, K3). Enter
 * sends it, as the composer's Enter does, and Shift+Enter starts a new line (ADE UI/UX review 2026-12-11, C24).
 *
 * <p>Under it all, folded, the session's earlier task lists ({@link AdeTasksPane}): the Tasks pane was merged into
 * this one (W19). With nothing to show, the pane is its one sentence: no empty list, no comment field (V9).
 */
final class AdePlanPane implements AdePane, TranscriptView {

    private final VBox root;
    private final Label progressText = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final HBox head;
    private final ListView<AcpJson.PlanEntry> list = new ListView<>();
    /** The sentence the pane shows while it has no tasks and no plan: in place of the list, not inside it (V9). */
    private final Label placeholder = new Label();

    /** The comment field and its Send row: shown only while there is a plan or a task list to comment on (V9). */
    private final VBox commentBox;

    /** The session's Decisions, under the comment field (H9). */
    private final AdeDecisionsView decisions = new AdeDecisionsView();

    /** The session's earlier task lists, folded under the current one (W19). */
    private final AdeTasksPane earlier = new AdeTasksPane();
    /** Whether the chat followed is an unopened chat's preview: the placeholder says to open it. */
    private boolean previewing;

    private @Nullable TranscriptModel model;
    private List<AcpJson.PlanEntry> plan = List.of();
    /** While attaching: the replay's last plan, shown once at its end instead of per replayed event. */
    private boolean replaying;

    private List<AcpJson.PlanEntry> replayed = List.of();

    private final Consumer<String> comments;
    private final VBox waitingBox;
    private final Label waitingHead = new Label(tr("ade.planPane.waiting"));
    private final TextArea waitingText = new TextArea();
    /** The text of the plan that waits, or was approved: shown over the tasks. */
    private String askedPlan = "";
    /** The head over {@link #askedPlan}: waiting, or approved in which turn. */
    private String waitingTitle = tr("ade.planPane.waiting");
    /**
     * The plan the agent wrote in Markdown last ({@code plan_update}), and its id: shown over the tasks while no plan
     * waits or was approved, kept across prompts until the agent rewrites it, takes it back or the chat is cleared.
     */
    private @Nullable String writtenId;

    private String writtenPlan = "";
    /** The plan shown over the tasks was approved (in turn {@link #approvedTurn}), not waiting. */
    private boolean approved;

    private int approvedTurn;
    /** Prompts seen in the chat followed: the turn an approved plan was approved in. */
    private int turn;
    /** Each chat's comment not sent yet, by its model: it is that chat's, never the next one's (K3). */
    private final java.util.Map<TranscriptModel, String> drafts = new java.util.WeakHashMap<>();

    private final TextArea comment = new TextArea();
    private final Button send = new Button(tr("ade.planPane.comment.send"));
    private final Label commentStatus = new Label();
    /** The plan request waiting for an answer, by its id in the model; -1 for none. */
    private long waitingId = -1;

    private boolean busy;

    /** A pane whose comments go nowhere (tests). */
    AdePlanPane() {
        this(prompt -> {});
    }

    /** A pane whose comments, as prompts, go to {@code comments}. */
    AdePlanPane(Consumer<String> comments) {
        this.comments = comments;
        progressText.getStyleClass().add("ade-plan-pane-progress");
        progressText.setMinWidth(Region.USE_PREF_SIZE);
        progress.getStyleClass().add("ade-plan-progress");
        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        head = UiZoom.spacing(new HBox(progressText, progress), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-plan-pane-head");
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        placeholder.setFocusTraversable(true); // reachable, so a screen reader reads why the pane is empty
        placeholder.setAccessibleRole(AccessibleRole.TEXT);
        list.getStyleClass().add("ade-plan-list");
        list.setAccessibleText(tr("ade.planPane.list"));
        list.setCellFactory(v -> new Row(list));
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.COPY_TASK, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.COPY_PLAN, Icons.copy(), this::copyAll));
        RowMenus.onCopyKey(list, this::copySelected);
        VBox.setVgrow(list, Priority.ALWAYS);

        waitingHead.getStyleClass().add("ade-plan-pane-waiting-head");
        waitingHead.setWrapText(true);
        waitingText.setEditable(false);
        waitingText.setWrapText(true);
        waitingText.setPrefRowCount(8);
        waitingText.getStyleClass().add("ade-plan-pane-waiting");
        waitingText.setAccessibleText(tr("ade.planPane.waiting"));
        waitingBox = UiZoom.spacing(new VBox(waitingHead, waitingText), 4);
        waitingBox.setVisible(false);
        waitingBox.setManaged(false);

        comment.setPromptText(tr("ade.planPane.comment.prompt"));
        comment.setAccessibleText(tr("ade.planPane.comment"));
        comment.setWrapText(true);
        comment.setPrefRowCount(2);
        comment.getStyleClass().add("ade-plan-comment");
        comment.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER || e.isAltDown()) {
                return;
            }
            if (e.isShiftDown()) {
                comment.replaceSelection("\n"); // Shift+Enter: a new line, as in the composer
            } else {
                sendComment(); // Enter (and the old Ctrl+Enter) sends, as the composer's Enter does (C24)
            }
            e.consume();
        });
        comment.textProperty().addListener((o, was, now) -> updateSend());
        send.getStyleClass().add("small");
        send.setMinWidth(Region.USE_PREF_SIZE);
        send.setOnAction(e -> sendComment());
        ControlNames.tip(send, tr("ade.planPane.comment.sendTip"));
        commentStatus.getStyleClass().add("ade-placeholder");
        commentStatus.setWrapText(true);
        commentStatus.setMinWidth(0);
        HBox.setHgrow(commentStatus, Priority.ALWAYS);
        commentStatus.setMaxWidth(Double.MAX_VALUE);
        HBox sendRow = UiZoom.spacing(new HBox(commentStatus, send), 8);
        sendRow.setAlignment(Pos.CENTER_RIGHT);
        commentBox = UiZoom.spacing(new VBox(comment, sendRow), 4);
        commentBox.getStyleClass().add("ade-plan-comment-box");

        root = UiZoom.spacing(
                UiZoom.padding(
                        new VBox(head, waitingBox, placeholder, list, commentBox, decisions.view(), earlier.view()),
                        0,
                        12,
                        12,
                        12),
                8);
        root.getStyleClass().add("ade-plan-pane");
        show(List.of());
    }

    @Override
    public Region view() {
        return root;
    }

    /** Shows the session's Decisions from {@code kept} (H9); null shows none. */
    void setDecisions(@Nullable AdeDecisions kept) {
        decisions.setDecisions(kept);
    }

    /** The Decisions shown (tests). */
    AdeDecisionsView decisions() {
        return decisions;
    }

    @Override
    public void dispose() {
        followChat(null);
        decisions.dispose();
    }

    /**
     * An unopened chat's preview has no run to show (M6 Windows smoke W4): it says to open the session, not that none
     * is open while the chat shows (ADE review 2026-12-10, U14), as the Tasks pane does.
     */
    @Override
    public void followChat(@Nullable Context chat) {
        com.editora.session.SessionRecord record = chat == null ? null : chat.record();
        decisions.follow(record == null ? null : record.id()); // a preview's too: they are read from its file
        previewing = chat != null && chat.preview();
        follow(previewing || chat == null ? null : chat.transcript());
        if (model == null) {
            placeholder.setText(tr(emptyKey())); // follow does nothing when it already followed nothing
        }
    }

    /** The placeholder's key while no transcript is followed: a preview's, else no session's. */
    private String emptyKey() {
        return previewing ? "ade.pane.unopened" : "ade.pane.noSession";
    }

    @Override
    public void follow(@Nullable TranscriptModel next) {
        TranscriptModel old = model;
        if (old == next) {
            return;
        }
        if (old != null) {
            old.detach(this);
            String draft = comment.getText();
            if (draft != null && !draft.isBlank()) {
                drafts.put(old, draft);
            } else {
                drafts.remove(old);
            }
        }
        model = next;
        replayed = List.of();
        waitingId = -1;
        askedPlan = "";
        writtenId = null;
        writtenPlan = "";
        approved = false;
        turn = 0;
        busy = false;
        commentStatus.setText("");
        String draft = next == null ? null : drafts.remove(next);
        comment.setText(draft == null ? "" : draft);
        if (next != null) {
            replaying = true;
            try {
                next.attach(this);
            } finally {
                replaying = false;
            }
        }
        earlier.read(next); // the model's kept lists, read once, not per replayed event
        show(replayed);
        replayed = List.of();
        showWaiting();
        updateSend();
    }

    @Override
    public void focus() {
        if (list.isVisible()) {
            list.requestFocus();
        } else if (waitingBox.isVisible()) {
            waitingText.requestFocus();
        } else {
            placeholder.requestFocus(); // the sentence that says why the pane is empty
        }
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (!replaying) {
            earlier.apply(event); // a prompt or a clear: the earlier lists change, once
        }
        List<AcpJson.PlanEntry> next;
        switch (event) {
            case TranscriptEvent.UserPrompt p -> {
                next = List.of(); // a plan is its turn's
                turn = p.turn();
                if (!approved) {
                    waiting(-1, ""); // an approved plan stays while it is carried out
                }
            }
            case TranscriptEvent.Plan p -> next = p.entries();
            case TranscriptEvent.Permission p -> {
                if (AdePlanApproval.isPlanRequest(p.request())) {
                    waiting(p.id(), AdePlanApproval.planText(p.request()));
                }
                return;
            }
            case TranscriptEvent.PlanWait w -> {
                waiting(w.id(), w.text());
                return;
            }
            case TranscriptEvent.PlanText t -> {
                writtenId = t.planId();
                writtenPlan = t.markdown();
                if (!replaying) {
                    showWaiting();
                }
                return;
            }
            case TranscriptEvent.PlanRemoved r -> {
                if (r.planId().equals(writtenId)) {
                    writtenId = null;
                    writtenPlan = "";
                    if (!replaying) {
                        showWaiting();
                    }
                }
                return;
            }
            case TranscriptEvent.PlanAnswered a -> {
                if (a.id() == waitingId && !approved) {
                    answered(a.outcome());
                }
                return;
            }
            case TranscriptEvent.PermissionSettled s -> {
                if (s.id() == waitingId && !approved) {
                    waiting(-1, ""); // a plan answered without a PlanAnswered: rejected or let go
                }
                return;
            }
            case TranscriptEvent.Failure _ -> {
                if (!approved) {
                    waiting(-1, ""); // a failed turn has no plan to approve
                }
                return;
            }
            case TranscriptEvent.Cleared _ -> {
                approved = false;
                writtenId = null;
                writtenPlan = "";
                waiting(-1, "");
                next = List.of();
            }
            case TranscriptEvent.Busy b -> {
                busy = b.busy();
                return;
            }
            default -> {
                return;
            }
        }
        if (replaying) {
            replayed = next;
        } else {
            show(next);
        }
    }

    private void show(List<AcpJson.PlanEntry> entries) {
        plan = entries;
        // An update replaces every row: the task selected stays selected, found by its text, so a comment being
        // written goes to the task it was written about (T9).
        AcpJson.PlanEntry selected = list.getSelectionModel().getSelectedItem();
        list.getItems().setAll(ListCap.head(entries, AgentPanel.MAX_PLAN_ENTRIES));
        if (selected != null) {
            for (int i = 0; i < list.getItems().size(); i++) {
                if (list.getItems().get(i).content().equals(selected.content())) {
                    list.getSelectionModel().select(i);
                    break;
                }
            }
        }
        int done = done(entries);
        int total = entries.size();
        progressText.setText(tr("ade.planPane.progress", done, total));
        progress.setProgress(total == 0 ? 0 : (double) done / total);
        progress.setAccessibleText(progressText.getText());
        head.setVisible(total > 0);
        head.setManaged(total > 0);
        placeholder.setText(tr(model == null ? emptyKey() : "ade.planPane.empty"));
        showParts();
    }

    /**
     * The list and the comment field show only with something in them or to comment on; otherwise the pane is its
     * sentence alone, not a sentence over an empty bordered list and a field for a plan that is not there (V9).
     */
    private void showParts() {
        boolean tasks = !plan.isEmpty();
        boolean planShown = waitingBox.isVisible();
        AdeFolderPane.shown(list, tasks);
        AdeFolderPane.shown(placeholder, !tasks && !planShown);
        AdeFolderPane.shown(commentBox, model != null && (tasks || planShown));
    }

    /** The plan {@code id} waits with {@code text} (-1: none waits). Shown at once unless replaying. */
    private void waiting(long id, String text) {
        waitingId = id;
        approved = false;
        askedPlan = text;
        waitingTitle = tr("ade.planPane.waiting");
        if (!replaying) {
            showWaiting();
        }
    }

    /** The plan that waited was answered with {@code outcome}: an approved one stays, the rest go. */
    private void answered(TranscriptEvent.PlanOutcome outcome) {
        if (outcome == TranscriptEvent.PlanOutcome.IMPLEMENT || outcome == TranscriptEvent.PlanOutcome.APPROVE) {
            approved = true;
            approvedTurn = turn;
            waitingTitle = tr("ade.planPane.approved", approvedTurn);
            if (!replaying) {
                showWaiting();
            }
        } else {
            waiting(-1, "");
        }
    }

    /**
     * Shows over the tasks the plan that waits or was approved, else the plan the agent wrote last, else nothing: one
     * plan at a time, the one that asks something of the user first.
     */
    private void showWaiting() {
        boolean asked = (waitingId >= 0 || approved) && !askedPlan.isBlank();
        String text = asked ? askedPlan : writtenPlan;
        String head = asked ? waitingTitle : tr("ade.planCard.written");
        waitingHead.setText(head);
        waitingText.setAccessibleText(head);
        if (!text.equals(waitingText.getText())) {
            waitingText.setText(text);
        }
        boolean on = !text.isBlank();
        waitingBox.setVisible(on);
        waitingBox.setManaged(on);
        showParts();
    }

    private void updateSend() {
        String text = comment.getText();
        send.setDisable(model == null || text == null || text.isBlank());
    }

    /**
     * Sends the comment written to the agent, as a prompt about the plan, or about the selected task. False when
     * there is no chat or nothing written.
     */
    boolean sendComment() {
        String text = comment.getText() == null ? "" : comment.getText().strip();
        if (model == null || text.isEmpty()) {
            return false;
        }
        AcpJson.PlanEntry task = list.getSelectionModel().getSelectedItem();
        boolean held = busy; // read first: a prompt sent now starts a turn, and this pane hears it at once
        comments.accept(commentPrompt(task, text));
        comment.clear();
        commentStatus.setText(tr(held ? "ade.planPane.comment.queued" : "ade.planPane.comment.sent"));
        return true;
    }

    /** The prompt a comment goes as: about the plan, or about {@code task}. Pure. */
    static String commentPrompt(AcpJson.@Nullable PlanEntry task, String text) {
        return task == null
                ? tr("ade.plan.commentPrompt", text)
                : tr("ade.plan.commentPrompt.task", task.content(), text);
    }

    /** Copies the selected task, as a Markdown checklist line. */
    boolean copySelected() {
        AcpJson.PlanEntry selected = list.getSelectionModel().getSelectedItem();
        return selected != null && RowMenus.copy(markdown(List.of(selected)));
    }

    /** Copies the whole plan, as a Markdown checklist. */
    boolean copyAll() {
        return RowMenus.copy(markdown(plan));
    }

    /** {@code entries} as a Markdown checklist: "- [x] done", "- [ ] to do", priority in parentheses. Pure. */
    static String markdown(List<AcpJson.PlanEntry> entries) {
        StringBuilder out = new StringBuilder();
        for (AcpJson.PlanEntry e : entries) {
            String status = status(e);
            out.append("completed".equals(status) ? "- [x] " : "- [ ] ").append(e.content());
            String priority = priority(e);
            if ("in_progress".equals(status) || priority != null) {
                out.append(" (");
                if ("in_progress".equals(status)) {
                    out.append(tr("ade.plan.status.in_progress"));
                }
                if (priority != null) {
                    out.append("in_progress".equals(status) ? ", " : "").append(priority);
                }
                out.append(')');
            }
            out.append('\n');
        }
        return out.toString();
    }

    /** Tasks done in {@code entries}. Pure. */
    static int done(List<AcpJson.PlanEntry> entries) {
        int n = 0;
        for (AcpJson.PlanEntry e : entries) {
            if ("completed".equals(e.status())) {
                n++;
            }
        }
        return n;
    }

    /** The status a row shows: {@code pending} for none or one the pane does not know. Pure. */
    static String status(AcpJson.PlanEntry entry) {
        String s = entry.status();
        return "completed".equals(s) || "in_progress".equals(s) ? s : "pending";
    }

    /** The priority as a word ("High"), or null when the agent sent none. Pure. */
    static @Nullable String priority(AcpJson.PlanEntry entry) {
        String p = entry.priority().strip();
        return switch (p) {
            case "" -> null;
            case "high", "medium", "low" -> tr("ade.plan.priority." + p);
            default -> p;
        };
    }

    /** What a screen reader says for a row: its status in words, its task, and its priority. Pure. */
    static String spoken(AcpJson.PlanEntry entry) {
        String status = tr("ade.plan.status." + status(entry));
        String priority = priority(entry);
        return priority == null
                ? tr("ade.planPane.row", status, entry.content())
                : tr("ade.planPane.row.priority", status, entry.content(), priority);
    }

    /** The head line's text (tests). */
    String progressText() {
        return head.isVisible() ? progressText.getText() : "";
    }

    /** The plan shown (tests). */
    List<AcpJson.PlanEntry> plan() {
        return plan;
    }

    /** The text the empty pane shows (tests). */
    String placeholderText() {
        return placeholder.getText();
    }

    /** The sentence shown in place of the empty list (tests). */
    Label placeholder() {
        return placeholder;
    }

    /** The comment field and its Send row (tests). */
    VBox commentBox() {
        return commentBox;
    }

    /** The session's earlier task lists, folded under the current one (tests). */
    AdeTasksPane earlier() {
        return earlier;
    }

    ListView<AcpJson.PlanEntry> list() {
        return list;
    }

    /** The waiting (or approved) plan's text, or "" while none shows (tests). */
    String waitingPlan() {
        return waitingBox.isVisible() ? waitingText.getText() : "";
    }

    /** The line over the plan shown: waiting, or approved in which turn (tests). */
    String waitingHeadText() {
        return waitingHead.getText();
    }

    TextArea commentArea() {
        return comment;
    }

    Button sendButton() {
        return send;
    }

    String commentStatus() {
        return commentStatus.getText();
    }

    /** One task: its glyph, its text, and its priority. */
    private static final class Row extends ListCell<AcpJson.PlanEntry> {
        private final Label glyph = new Label();
        private final Label text = new Label();
        private final Label priority = new Label();
        private final HBox box;
        private String statusClass = "";

        Row(ListView<AcpJson.PlanEntry> list) {
            glyph.setMinWidth(Region.USE_PREF_SIZE);
            text.setWrapText(true);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            priority.getStyleClass().add("ade-plan-priority");
            priority.setMinWidth(Region.USE_PREF_SIZE);
            box = UiZoom.spacing(new HBox(glyph, text, priority), 6);
            box.setAlignment(Pos.TOP_LEFT);
            // A row is as wide as the list, so a long task wraps rather than scrolling sideways.
            prefWidthProperty().bind(list.widthProperty().subtract(UiZoom.px(20)));
            setMaxWidth(Region.USE_PREF_SIZE);
            setAccessibleRole(AccessibleRole.LIST_ITEM);
        }

        @Override
        protected void updateItem(AcpJson.@Nullable PlanEntry item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove(statusClass);
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            String status = status(item);
            statusClass = "plan-entry-" + status;
            getStyleClass().add(statusClass);
            glyph.setText(AgentPanel.glyphFor(status));
            glyph.getStyleClass().setAll("label", "ade-plan-glyph", statusClass);
            text.setText(item.content());
            text.getStyleClass().setAll("label", "ade-plan-text", statusClass);
            String word = priority(item);
            priority.setText(word == null ? "" : word);
            priority.setVisible(word != null);
            priority.setManaged(word != null);
            priority.getStyleClass()
                    .setAll(
                            "label",
                            "ade-plan-priority",
                            "ade-plan-priority-" + item.priority().strip());
            setText(null);
            setGraphic(box);
            setAccessibleText(spoken(item));
        }
    }
}
