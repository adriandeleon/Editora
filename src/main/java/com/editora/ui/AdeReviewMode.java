package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Review mode (P8 of docs/ade-redesign-proposals-2026-12-12.md, decision D4; docs/ade-side-panes.md, "Review mode"):
 * the session's changes over the whole middle column, in place of the transcript and the side pane, with everything
 * between "the agent is done" and "the pull request is open" on one screen.
 *
 * <ul>
 *   <li><b>Top:</b> Back to the session (Esc), the session's title, and the scope switch (Branch, Uncommitted, Since
 *       review, Last turn and its turn box) of the Diff pane.
 *   <li><b>Left:</b> the files, each with its state (new, deleted, changed), its +N −M and a tick once reviewed, with a
 *       filter. Selecting one shows it in the diff.
 *   <li><b>Centre:</b> a wide Diff pane of its own ({@link AdeDiffPane} made wide): the same hunks, Keep and Undo per
 *       hunk, Mark as reviewed, with line numbers, a comment on a line (a double-click, or C on a hunk) and the open
 *       review threads under their lines. Only the rows on screen are built, as in the Diff pane.
 *   <li><b>Right:</b> the agent's summary of the session (its last answer, else its recap), "Send N comments to the
 *       agent", Mark all reviewed, the commit message drafted from the session's title and that answer
 *       ({@link AdeCommit#draft}, editable), then Commit…, Push… and Open PR…: the session's own commands, each asking
 *       first and refusing as it does from the header (a running turn, a flow under way, a pull request already
 *       open).
 * </ul>
 *
 * <p>The Diff pane and review mode share the window's {@link AdeDiffPane.Memory}: a file marked or a comment sent in
 * one is so in the other. The mode reads nothing while it is closed: its pane follows the chat only while it shows
 * ({@link AdePanes#setReview}). FX thread.
 */
final class AdeReviewMode implements AdePane {

    /** What review mode asks of the window. */
    interface Host {
        /** Back to the transcript: Esc, or Back. */
        void close();

        /** Runs the window's command {@code id} (Push, Open PR), which says why when it cannot act. */
        void run(String id);

        /** Why the window's command {@code id} cannot act on the session shown now, or null: its button is grayed. */
        @Nullable
        String unavailable(String id);

        /**
         * Commit… with {@code message} as the drafted message: the session's own Commit, which asks with the files
         * ticked and the message to edit, and refuses while a turn runs.
         */
        void commit(String message);

        AdeWindow.Echo echo();
    }

    /** The left column's width, and the right one's, at 100 % zoom. */
    static final double FILES_WIDTH = 240;

    static final double SIDE_WIDTH = 300;

    /** The most characters of the agent's answer the summary shows. */
    static final int SUMMARY_CHARS = 900;

    private final Host host;
    private final AdeDiffPane diff;
    private final BorderPane root = new BorderPane();

    private final Label title = new Label();
    private final TextField filter = new TextField();
    private final ListView<AdeDiffPane.FileRow> files = new ListView<>();
    private final Label filesCount = new Label();

    private final Label summary = new Label();
    private final Button send = new Button();
    private final Button markAll = new Button(tr("ade.review.markAll"));
    private final TextArea message = new TextArea();
    private final Button redraft = new Button(tr("ade.review.redraft"));
    private final Button commit = new Button(tr("ade.review.commit"));
    private final Button push = new Button(tr("ade.review.push"));
    private final Button openPr = new Button(tr("ade.review.openPr"));
    /** Why Commit, Push or Open PR cannot act now, under them (the first reason); hidden when all can. */
    private final Label why = new Label();

    /** The file rows of the diff, as last listed; {@link #files} shows those the filter keeps. */
    private List<AdeDiffPane.FileRow> listed = List.of();
    /** Set while the list is filled from the diff: its selection is not a pick. */
    private boolean filling;
    /** Set while the draft is written in: not an edit of yours. */
    private boolean drafting;
    /** Whether you edited the message: the draft is then not written over as the session goes on. */
    private boolean edited;

    private @Nullable Context chat;

    AdeReviewMode(Host host, AdeDiffPane.Host diffHost) {
        this.host = host;
        this.diff = new AdeDiffPane(diffHost, true);
        root.getStyleClass().add("ade-review-mode");
        root.setAccessibleRole(AccessibleRole.PARENT);
        root.setAccessibleText(tr("ade.review.accessible"));

        root.setTop(top());
        root.setLeft(fileColumn());
        root.setCenter(diff.view());
        root.setRight(sideColumn());
        root.setMinWidth(0);
        diff.view().setMinWidth(UiZoom.px(320));

        diff.rowsView().addListener((ListChangeListener<AdeDiffPane.Row>) c -> rowsChanged());
        diff.waiting().addListener((o, was, now) -> showSend(now.intValue()));
        diff.setOnTurn(this::refreshActions);
        // Esc goes back to the transcript. A filter, not a handler: the lists take Esc for themselves (a ListView's
        // cancel-edit), so a handler never heard it from the diff or the file list. A text field with something in it
        // keeps its Esc (the filter field empties, the comment field closes); a menu's popup is a window of its own.
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE
                    && !e.isShiftDown()
                    && !e.isControlDown()
                    && !e.isAltDown()
                    && !e.isMetaDown()
                    && !keepsEscape(e.getTarget())) {
                e.consume();
                host.close();
            }
        });
        showSend(0);
        rowsChanged();
    }

    private Node top() {
        Button back = new Button(tr("ade.review.back"));
        back.setGraphic(Icons.chevronLeft());
        back.getStyleClass().addAll("flat", "ade-review-back");
        ControlNames.tip(back, tr("ade.review.back.tip"));
        back.setOnAction(e -> host.close());
        Label head = new Label(tr("ade.review.title"));
        head.getStyleClass().add("ade-review-heading");
        head.setMinWidth(Label.USE_PREF_SIZE);
        title.getStyleClass().add("ade-review-session");
        title.setMinWidth(0);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        // The scope switch is the pane's own, moved up here: Branch, Uncommitted, Since review, Last turn.
        ReviewScopeBar scopes = diff.scopeBar();
        scopes.setMaxWidth(Region.USE_PREF_SIZE);
        HBox row = UiZoom.spacing(new HBox(back, head, title, gap, scopes), 8);
        row.setAlignment(Pos.CENTER_LEFT);
        UiZoom.padding(row, 6, 12, 6, 8);
        row.getStyleClass().add("ade-review-top");
        return row;
    }

    private Node fileColumn() {
        filter.setPromptText(tr("ade.review.filter"));
        filter.setAccessibleText(tr("ade.review.filter"));
        filter.getStyleClass().add("ade-review-filter");
        filter.textProperty().addListener((o, was, now) -> showFiles());
        filter.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && !filter.getText().isEmpty()) {
                e.consume(); // Esc empties the filter first; then it leaves review mode
                filter.clear();
            } else if (e.getCode() == KeyCode.DOWN) {
                e.consume();
                files.requestFocus();
                if (files.getSelectionModel().isEmpty() && !files.getItems().isEmpty()) {
                    files.getSelectionModel().select(0);
                }
            }
        });
        files.getStyleClass().add("ade-review-files");
        files.setAccessibleText(tr("ade.review.files"));
        files.setCellFactory(v -> new FileCell());
        Label none = new Label(tr("ade.review.noFiles"));
        none.getStyleClass().add("ade-placeholder");
        none.setWrapText(true);
        files.setPlaceholder(none);
        files.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (!filling && now != null) {
                diff.selectFile(now.file());
            }
        });
        files.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                e.consume();
                diff.focus(); // the diff, on the file picked
            }
        });
        // A file's right-click menu: the diff's own rows for the file picked (picking it here picks it there).
        RowMenus.install(
                files,
                () -> files.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdeDiffPane.MARK_REVIEWED, Icons.check(), diff::toggleReviewed),
                RowMenus.row(AdeDiffPane.OPEN_IN_IDE, Icons.openInTab(), diff::openSelected));
        VBox.setVgrow(files, Priority.ALWAYS);
        filesCount.getStyleClass().add("ade-review-count");
        VBox column = UiZoom.spacing(UiZoom.padding(new VBox(filter, files, filesCount), 8, 8, 8, 8), 6);
        column.getStyleClass().add("ade-review-files-column");
        column.setPrefWidth(UiZoom.px(FILES_WIDTH));
        column.setMinWidth(UiZoom.px(180));
        return column;
    }

    private Node sideColumn() {
        Label summaryHead = heading("ade.review.summary");
        summary.getStyleClass().add("ade-review-summary");
        summary.setWrapText(true);
        summary.setMinHeight(Region.USE_PREF_SIZE);
        send.getStyleClass().add("ade-review-send");
        send.setMaxWidth(Double.MAX_VALUE);
        send.setOnAction(e -> diff.sendComments());
        markAll.getStyleClass().add("ade-review-mark-all");
        markAll.setMaxWidth(Double.MAX_VALUE);
        markAll.setGraphic(Icons.check());
        ControlNames.tip(markAll, tr("ade.review.markAll.tip"));
        markAll.setOnAction(e -> diff.markAllReviewed());

        Label messageHead = heading("ade.review.message");
        messageHead.setLabelFor(message);
        message.setPrefRowCount(6);
        message.setWrapText(true);
        message.getStyleClass().add("ade-review-message");
        message.setAccessibleText(tr("ade.review.message"));
        message.textProperty().addListener((o, was, now) -> {
            if (!drafting) {
                edited = true;
            }
            refreshActions();
        });
        redraft.getStyleClass().addAll("flat", "small", "ade-review-redraft");
        ControlNames.tip(redraft, tr("ade.review.redraft.tip"));
        redraft.setOnAction(e -> {
            edited = false;
            draft();
        });
        HBox draftRow = new HBox(redraft);
        draftRow.setAlignment(Pos.CENTER_RIGHT);

        commit.getStyleClass().addAll("accent", "ade-review-commit");
        commit.setMaxWidth(Double.MAX_VALUE);
        commit.setOnAction(e -> doCommit());
        push.getStyleClass().add("ade-review-push");
        push.setGraphic(Icons.gitPush());
        push.setMaxWidth(Double.MAX_VALUE);
        push.setOnAction(e -> act(AdeSessions.PUSH));
        openPr.getStyleClass().add("ade-review-open-pr");
        openPr.setMaxWidth(Double.MAX_VALUE);
        openPr.setOnAction(e -> act(AdeSessions.OPEN_PR));
        HBox shipRow = UiZoom.spacing(new HBox(push, openPr), 6);
        HBox.setHgrow(push, Priority.ALWAYS);
        HBox.setHgrow(openPr, Priority.ALWAYS);
        why.getStyleClass().add("ade-review-why");
        why.setWrapText(true);

        VBox column = UiZoom.spacing(
                UiZoom.padding(
                        new VBox(
                                summaryHead,
                                summary,
                                send,
                                markAll,
                                new Separator(),
                                messageHead,
                                message,
                                draftRow,
                                commit,
                                shipRow,
                                why),
                        12,
                        12,
                        12,
                        12),
                8);
        column.getStyleClass().add("ade-review-side");
        column.setFillWidth(true);
        ScrollPane scroll = new ScrollPane(column);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("ade-review-side-scroll");
        scroll.setPrefWidth(UiZoom.px(SIDE_WIDTH));
        scroll.setMinWidth(UiZoom.px(220));
        return scroll;
    }

    /** Whether {@code target} keeps Esc for itself: a text field with text in it, or the comment field. */
    private boolean keepsEscape(@Nullable Object target) {
        if (target == filter) {
            return !filter.getText().isEmpty();
        }
        if (target instanceof javafx.scene.control.TextInputControl field && field != message) {
            return true; // the comment field: Esc closes it
        }
        return false;
    }

    private static Label heading(String key) {
        Label l = new Label(tr(key));
        l.getStyleClass().add("ade-review-side-heading");
        return l;
    }

    // --- AdePane: it follows the chat the panes follow while it shows
    // -------------------------------------------------

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void follow(@Nullable TranscriptModel model) {
        followChat(model == null ? null : Context.of(model));
    }

    @Override
    public void followChat(@Nullable Context next) {
        Context was = chat;
        boolean other = was == null
                || next == null
                || was.transcript() != next.transcript()
                || !java.util.Objects.equals(id(was), id(next));
        chat = next;
        if (other) {
            edited = false; // another session: its own draft
            filter.clear();
        }
        diff.followChat(next);
        SessionRecord r = next == null ? null : next.record();
        title.setText(r == null ? "" : AdeSessionList.titleOf(r));
        showSummary();
        if (!edited) {
            draft();
        }
        refreshActions();
    }

    private static @Nullable String id(Context c) {
        SessionRecord r = c.record();
        return r == null ? null : r.id();
    }

    @Override
    public void filesChanged() {
        diff.filesChanged();
    }

    @Override
    public void focus() {
        diff.focus();
    }

    @Override
    public void dispose() {
        diff.followChat(null);
        chat = null;
    }

    /** Shows the chat's agent changes: turn {@code turn}'s, or every one not kept yet (a turn summary's Review). */
    void review(@Nullable Integer turn) {
        diff.review(turn);
    }

    /**
     * Shows commit {@code hash} of the repository at {@code folder} (short {@code shortHash}, subject {@code subject}),
     * read-only: the PR pane's Enter on a commit (T10 of docs/ade-ide-tools.md).
     */
    void reviewCommit(Path folder, String hash, String shortHash, String subject) {
        diff.reviewCommit(folder, hash, shortHash, subject);
    }

    // --- what the columns show --------------------------------------------------------------------------------------

    /** The diff listed again: the files column, its count and the actions follow. */
    private void rowsChanged() {
        List<AdeDiffPane.FileRow> rows = new ArrayList<>();
        for (AdeDiffPane.Row r : diff.rowsView()) {
            if (r instanceof AdeDiffPane.FileRow f) {
                rows.add(f);
            }
        }
        listed = List.copyOf(rows);
        showFiles();
        int reviewed =
                (int) listed.stream().filter(AdeDiffPane.FileRow::reviewed).count();
        filesCount.setText(listed.isEmpty() ? "" : tr("ade.review.filesCount", listed.size(), reviewed));
        markAll.setDisable(reviewed == listed.size());
        showSummary();
        if (!edited) {
            draft();
        }
        refreshActions();
    }

    /** The files the filter keeps (a part of the path, any case), the selection kept on the same file. */
    private void showFiles() {
        String typed = filter.getText() == null ? "" : filter.getText().strip().toLowerCase(Locale.ROOT);
        AdeDiffPane.FileRow was = files.getSelectionModel().getSelectedItem();
        List<AdeDiffPane.FileRow> kept = new ArrayList<>();
        for (AdeDiffPane.FileRow f : listed) {
            if (typed.isEmpty() || f.name().toLowerCase(Locale.ROOT).contains(typed)) {
                kept.add(f);
            }
        }
        filling = true;
        try {
            files.getItems().setAll(kept);
            if (was != null) {
                for (int i = 0; i < kept.size(); i++) {
                    if (kept.get(i).file().equals(was.file())) {
                        files.getSelectionModel().select(i);
                        break;
                    }
                }
            }
        } finally {
            filling = false;
        }
    }

    /** The agent's last answer as plain text, cut; else the session's recap; else a sentence saying there is none. */
    private void showSummary() {
        String text = summaryText();
        summary.setText(text.isEmpty() ? tr("ade.review.noSummary") : text);
        summary.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("empty"), text.isEmpty());
    }

    /** What the summary column says, from the chat's last answer or its recap; "" for neither. */
    String summaryText() {
        String from = summarySource();
        if (from == null || from.isBlank()) {
            return "";
        }
        String plain = AdeCommit.plain(from);
        return plain.length() <= SUMMARY_CHARS
                ? plain
                : plain.substring(0, SUMMARY_CHARS - 1).stripTrailing() + "…";
    }

    /** The agent's last answer in the chat, else its last recap; null for neither. */
    private @Nullable String summarySource() {
        Context c = chat;
        if (c == null) {
            return null;
        }
        String reply = c.transcript().lastReply();
        if (reply != null && !reply.isBlank()) {
            return reply;
        }
        SessionRecord r = c.record();
        return r == null ? null : r.lastRecap();
    }

    /** Writes the drafted message in the field: the session's title, then the start of the agent's answer. */
    private void draft() {
        Context c = chat;
        SessionRecord r = c == null ? null : c.record();
        String drafted = c == null ? "" : AdeCommit.draft(r == null ? "" : AdeSessionList.titleOf(r), summarySource());
        if (drafted.equals(message.getText())) {
            return;
        }
        drafting = true;
        try {
            message.setText(drafted);
        } finally {
            drafting = false;
        }
    }

    private void showSend(int waiting) {
        send.setText(waiting == 0 ? tr("ade.review.sendNone") : tr("ade.review.send", waiting));
        send.setDisable(waiting == 0);
        send.setAccessibleText(tr("ade.diff.sendSpoken", waiting));
        if (waiting > 0) {
            if (!send.getStyleClass().contains("accent")) {
                send.getStyleClass().add("accent");
            }
        } else {
            send.getStyleClass().remove("accent");
        }
    }

    /**
     * Grays Commit, Push and Open PR that cannot act on the session now, each saying why in its tooltip, and the first
     * reason under them: asked of the window's commands, as their menu rows are (KBD-04). Cheap: no git.
     */
    void refreshActions() {
        String commitWhy = chat == null ? tr("ade.session.noneOpen") : host.unavailable(AdeSessions.COMMIT);
        if (commitWhy == null && message.getText().isBlank()) {
            commitWhy = tr("ade.review.noMessage");
        }
        String pushWhy = chat == null ? tr("ade.session.noneOpen") : host.unavailable(AdeSessions.PUSH);
        String prWhy = chat == null ? tr("ade.session.noneOpen") : host.unavailable(AdeSessions.OPEN_PR);
        gray(commit, commitWhy, "ade.review.commit.tip");
        gray(push, pushWhy, "ade.review.push.tip");
        gray(openPr, prWhy, "ade.review.openPr.tip");
        String first = commitWhy != null ? commitWhy : pushWhy != null ? pushWhy : prWhy;
        why.setText(first == null ? "" : first);
        why.setVisible(first != null);
        why.setManaged(first != null);
    }

    private static void gray(Button b, @Nullable String reason, String tip) {
        b.setDisable(reason != null);
        ControlNames.tip(b, reason == null ? tr(tip) : tr(tip) + "\n" + reason);
    }

    /** Commit…: the session's Commit with the message as it is here, or why it cannot. */
    private void doCommit() {
        refreshActions();
        if (commit.isDisabled()) {
            host.echo().say(why.getText());
            return;
        }
        host.commit(message.getText().strip());
    }

    /** Push… or Open PR…: the window's command, which asks first; or why it cannot act now. */
    private void act(String command) {
        String reason = host.unavailable(command);
        if (reason != null) {
            host.echo().say(reason);
            refreshActions();
            return;
        }
        host.run(command);
    }

    // --- the files column's rows ------------------------------------------------------------------------------------

    /** A file: its state glyph, its path (its folders give way first), +N −M, and a tick once reviewed. */
    private static final class FileCell extends ListCell<AdeDiffPane.FileRow> {
        FileCell() {
            setPrefWidth(0); // as wide as the list, never wider: a long path ellipsizes from its start, its counts stay
        }

        @Override
        protected void updateItem(AdeDiffPane.@Nullable FileRow f, boolean empty) {
            super.updateItem(f, empty);
            setText(null);
            if (empty || f == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            String state = stateOf(f);
            Label glyph = new Label(glyph(state));
            glyph.getStyleClass().addAll("ade-review-file-state", "ade-review-file-" + state);
            glyph.setMinWidth(Label.USE_PREF_SIZE);
            Label name = new Label(f.name());
            name.getStyleClass().add("ade-review-file-name");
            name.setMinWidth(0);
            name.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
            HBox.setHgrow(name, Priority.ALWAYS);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox row = UiZoom.spacing(new HBox(glyph, name), 6);
            for (javafx.scene.Node count : AgentDiffView.counts(f.added(), f.removed())) {
                if (count instanceof Label l) {
                    l.setMinWidth(Label.USE_PREF_SIZE);
                }
                row.getChildren().add(count);
            }
            if (f.reviewed()) {
                Label tick = new Label();
                tick.setGraphic(Icons.check());
                tick.getStyleClass().add("ade-review-file-reviewed");
                row.getChildren().add(tick);
            }
            row.setAlignment(Pos.CENTER_LEFT);
            setGraphic(row);
            setAccessibleText(AdeDiffPane.spoken(f));
        }
    }

    /** A file's state as its row says it: new, deleted or changed. Pure. */
    static String stateOf(AdeDiffPane.FileRow f) {
        String detail = f.detail();
        if (detail.startsWith(tr("agent.diff.new"))) {
            return "new";
        }
        if (detail.startsWith(tr("ade.diff.deleted"))) {
            return "deleted";
        }
        return "changed";
    }

    /** The glyph of a file's state, each of its own shape (ACC-05): + new, − deleted, ● changed. Pure. */
    static String glyph(String state) {
        return switch (state) {
            case "new" -> "+";
            case "deleted" -> "−";
            default -> "●";
        };
    }

    // --- tests ------------------------------------------------------------------------------------------------------

    AdeDiffPane diff() {
        return diff;
    }

    ListView<AdeDiffPane.FileRow> files() {
        return files;
    }

    TextField filter() {
        return filter;
    }

    TextArea message() {
        return message;
    }

    Button sendButton() {
        return send;
    }

    Button markAllButton() {
        return markAll;
    }

    Button commitButton() {
        return commit;
    }

    Button redraftButton() {
        return redraft;
    }

    Button pushButton() {
        return push;
    }

    Button openPrButton() {
        return openPr;
    }

    String summaryShown() {
        return summary.getText();
    }

    String whyShown() {
        return why.isVisible() ? why.getText() : "";
    }

    /** The file shown first in the files column whose path ends with {@code tail}, or null. */
    @Nullable
    Path fileEndingWith(String tail) {
        for (AdeDiffPane.FileRow f : files.getItems()) {
            if (f.name().endsWith(tail)) {
                return f.file();
            }
        }
        return null;
    }
}
