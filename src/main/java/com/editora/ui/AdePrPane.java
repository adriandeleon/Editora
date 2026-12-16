package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrFacts;
import com.editora.github.PrReviewSummary;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.github.PrWatchAnswer;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's PR pane (docs/ade-side-panes.md, "The PR pane"): the shown chat's branch and pull request, as the window's
 * {@link AdePrWatch} last read them. With no pull request it shows the branch against its base (commits ahead and
 * behind, whether it is pushed) and Open PR; with one, its title, state, checks and review comments. Enter on a comment
 * opens its file at its line in the IDE; Open in IDE opens the pull request in the IDE's review view.
 *
 * <p>A check's Enter opens its log in the browser, Open in Browser opens the pull request there, and Ask the Agent
 * drafts a prompt about a failed check, with its log, in the session's composer (ADE UI/UX review 2026-12-11, W24,
 * W27). Open in IDE shows only with a pull request to open.
 *
 * <p>With a pull request, an Auto-fix switch sits in the head beside Refresh, and a status line under the checks says
 * what Auto-fix found, why it waits, or why it stopped (docs/ade-autofix.md, "The UI"). When the switch cannot be
 * turned on, that line says why.
 *
 * <p>Under the state, what the pull request's page says of it (docs/ade-side-panes.md, "What the pane shows"): who
 * opened it and when, its size, whether it can merge and what blocks it, its reviews, its labels, assignees and
 * milestone, and its description, rendered as Markdown and folded to a few lines.
 *
 * <p>Under them, the branch's commits ahead of its base, newest first, at most {@link AdePrCommits#MAX} (T10 of
 * docs/ade-ide-tools.md): each with its subject, short hash and time, and the turn of the shown session that made it,
 * a link that scrolls the transcript there, or "not from this session". Enter (or a double-click) opens the commit's
 * diff in Review mode. They are read with one {@code git log} when the pane shows and when the watch reads a new head.
 *
 * <p>It listens to the watch only while it is on screen. The watch follows the shown chat whether or not the pane
 * shows, for the banner over the transcript. FX thread.
 */
final class AdePrPane implements AdePane {

    /** What a commit row does in the window: its turn in the transcript, its diff in Review mode (T10). */
    interface CommitActions {
        /** Scrolls the shown session's transcript to turn {@code turn}; false when the transcript no longer has it. */
        boolean showTurn(int turn);

        /** Opens commit {@code commit} of the repository at {@code folder} in Review mode. */
        void openCommit(Path folder, AdePrCommits.Commit commit);

        /** Says {@code text} in the echo area. */
        void say(String text);

        CommitActions NONE = new CommitActions() {
            @Override
            public boolean showTurn(int turn) {
                return false;
            }

            @Override
            public void openCommit(Path folder, AdePrCommits.Commit commit) {}

            @Override
            public void say(String text) {}
        };
    }

    /** A commit row: the commit, and the turn of the shown session that made it ({@link AdePrCommits#NONE}: none). */
    record CommitRow(AdePrCommits.Commit commit, int turn) {
        boolean fromSession() {
            return turn != AdePrCommits.NONE;
        }
    }

    private final AdePrWatch watch;
    private final AdePrHost host;
    private final Consumer<AdePrWatch.Snapshot> openPr;
    /** Opens an address in the system browser: a check's log, the pull request (W27). */
    private final Consumer<String> openUrl;
    /** Where Ask the Agent puts the prompt it drafts (W24). */
    private Consumer<String> ask = AdeAskAgent.NOWHERE;

    private final @Nullable AdeAutofixSwitch autofix;

    private final VBox root;
    private final Label where = new Label();
    private final Button refresh = new Button();
    private final Button openInIde = new Button();
    private final Button openInBrowser = new Button();
    private final Button open = new Button();
    private final Label title = new Label();
    private final Label state = new Label();
    private final Label branchLine = new Label();
    /** "Opened by ada 2 hours ago · updated 5 minutes ago". */
    private final Label meta = new Label();
    /** "+973 −197 · 11 files changed". */
    private final Label size = new Label();
    /** Whether it can merge, and what blocks it; styled by how it stands. */
    private final Label merge = new Label();
    /** Its review decision, the latest reviews and who is still asked. */
    private final Label reviews = new Label();
    /** Its labels, assignees and milestone. */
    private final Label tags = new Label();

    private final Label descriptionHeading = new Label(tr("ade.pr.description"));
    private final StackPane description = new StackPane();
    private final Hyperlink descriptionToggle = new Hyperlink();
    /** The description as last rendered: a poll that reads the same one does not render it again. */
    private String descriptionBody = "";

    private boolean descriptionExpanded;
    private final Label note = new Label();
    private final SettingSwitch fixSwitch = new SettingSwitch();
    private final Label fixStatus = new Label();
    /** Held: Fix anyway (uncommitted changes only) and Turn off; stopped by itself: Turn on again (D7). */
    private final Button fixAnyway = new Button();

    private final Button fixOff = new Button();
    private final Button fixAgain = new Button();
    private final HBox fixActions = new HBox(fixAnyway, fixOff, fixAgain);
    /** The check row's Ignore for Auto-fix / Watch for Auto-fix. */
    private @Nullable MenuItem ignoreRow;
    /** Set while {@link #draw} sets the switch: that is not the user flipping it. */
    private boolean drawing;

    private final Label checksHeading = new Label(tr("ade.pr.checks"));
    private final ListView<ChecksParser.CheckRun> checks = new ListView<>();
    private final Label commentsHeading = new Label(tr("ade.pr.comments"));
    private final ListView<PrThreads.Thread> comments = new ListView<>();
    private final Label commitsHeading = new Label(tr("ade.pr.commits"));
    private final ListView<CommitRow> commits = new ListView<>();
    private final Label commitsPlaceholder = new Label();
    /** "Showing the newest 200 commits": the branch has more than the pane lists. */
    private final Label commitsMore = new Label();

    private CommitActions commitActions = CommitActions.NONE;
    /** The chat followed: its transcript tells which turn made a commit. */
    private @Nullable TranscriptModel model;
    /** The folder, branch, base and head the commits were read for; null: read on the next snapshot. */
    private @Nullable String commitsKey;
    /** Bumped on every read and on follow: an answer for an earlier read is dropped. */
    private int commitsAsked;
    /** Commit reads asked for (tests). */
    private int commitReads;
    /** Whether the pane follows a chat, on screen: set before the watch's first snapshot arrives. */
    private boolean following;
    /** The clock the commits' times are said against, in epoch seconds (tests set it). */
    private java.util.function.LongSupplier nowSeconds = () -> System.currentTimeMillis() / 1000;

    private @Nullable Runnable unlisten;
    private @Nullable Runnable unlistenFix;
    private AdePrWatch.Snapshot shown = AdePrWatch.Snapshot.NONE;

    /** {@code openPr} runs Open PR for the chat a snapshot shows; no browser, no Auto-fix switch (tests). */
    AdePrPane(AdePrWatch watch, AdePrHost host, Consumer<AdePrWatch.Snapshot> openPr) {
        this(watch, host, openPr, url -> {}, null);
    }

    /** {@code openPr} runs Open PR for the chat a snapshot shows; {@code openUrl} opens an address in the browser. */
    AdePrPane(AdePrWatch watch, AdePrHost host, Consumer<AdePrWatch.Snapshot> openPr, Consumer<String> openUrl) {
        this(watch, host, openPr, openUrl, null);
    }

    /** {@code openPr} runs Open PR for the chat a snapshot shows; {@code autofix}: the window's Auto-fix switches. */
    AdePrPane(
            AdePrWatch watch,
            AdePrHost host,
            Consumer<AdePrWatch.Snapshot> openPr,
            @Nullable AdeAutofixSwitch autofix) {
        this(watch, host, openPr, url -> {}, autofix);
    }

    /**
     * {@code openPr} runs Open PR for the chat a snapshot shows; {@code openUrl} opens an address in the browser;
     * {@code autofix}: the window's Auto-fix switches, or null for none.
     */
    AdePrPane(
            AdePrWatch watch,
            AdePrHost host,
            Consumer<AdePrWatch.Snapshot> openPr,
            Consumer<String> openUrl,
            @Nullable AdeAutofixSwitch autofix) {
        this.watch = watch;
        this.host = host;
        this.openPr = openPr;
        this.openUrl = openUrl;
        this.autofix = autofix;
        where.getStyleClass().add("ade-folder-pane-where");
        where.setMaxWidth(Double.MAX_VALUE);
        where.setMinWidth(0);
        HBox.setHgrow(where, Priority.ALWAYS);
        button(refresh, "ade.pr.refresh", "ade.pr.refresh.tip", watch::refresh);
        button(openInIde, "ade.folderPane.openInIde", "ade.pr.openInIde.tip", this::openInIde);
        button(open, "ade.pr.openPr", "ade.pr.openPr.tip", () -> openPr.accept(shown));
        button(openInBrowser, "ade.pr.openInBrowser", "ade.pr.openInBrowser.tip", this::openInBrowser);
        // The head's buttons keep their words; the folder or PR name gives up the room (M6 Windows smoke W4).
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        openInIde.setMinWidth(Region.USE_PREF_SIZE);
        openInBrowser.setMinWidth(Region.USE_PREF_SIZE);
        open.getStyleClass().add("accent");
        fixSwitch.setText(tr("ade.autofix.switch"));
        fixSwitch.setAccessibleText(tr("ade.autofix.switch"));
        fixSwitch.setMinWidth(Region.USE_PREF_SIZE);
        fixSwitch.getStyleClass().add("ade-autofix-switch");
        fixSwitch.selectedProperty().addListener((o, was, now) -> {
            if (!drawing) {
                flip();
            }
        });
        fixStatus.getStyleClass().add("ade-autofix-status");
        button(fixAnyway, "ade.autofix.fixAnyway", "ade.autofix.fixAnyway.tip", this::fixAnyway);
        button(fixOff, "ade.autofix.turnOff", "ade.autofix.turnOff.tip", this::flip);
        button(fixAgain, "ade.autofix.turnOnAgain", "ade.autofix.turnOnAgain.tip", this::flip);
        UiZoom.spacing(fixActions, 8);
        fixActions.getStyleClass().add("ade-autofix-actions");
        visible(fixActions, false);
        HBox head = UiZoom.spacing(new HBox(where, fixSwitch, refresh, openInBrowser, openInIde), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-folder-pane-head");
        title.getStyleClass().add("ade-pr-title");
        for (Label l : List.of(title, state, meta, size, merge, reviews, tags, fixStatus, branchLine, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // reachable, so a screen reader reads it
            l.setAccessibleRole(AccessibleRole.TEXT);
        }
        state.getStyleClass().add("ade-pr-state");
        meta.getStyleClass().add("ade-pr-state");
        size.getStyleClass().add("ade-pr-size");
        merge.getStyleClass().add("ade-pr-merge");
        reviews.getStyleClass().add("ade-pr-reviews");
        tags.getStyleClass().add("ade-pr-state");
        descriptionHeading.getStyleClass().add("ade-pr-heading");
        description.setAlignment(Pos.TOP_LEFT);
        description.getStyleClass().addAll("pr-review-description", "ade-pr-description");
        descriptionToggle.getStyleClass().add("ade-pr-description-toggle");
        descriptionToggle.setOnAction(e -> {
            descriptionExpanded = !descriptionExpanded;
            renderDescription();
        });
        note.getStyleClass().add("ade-placeholder");
        checksHeading.getStyleClass().add("ade-pr-heading");
        commentsHeading.getStyleClass().add("ade-pr-heading");
        checks.setAccessibleText(tr("ade.pr.checks"));
        checks.setCellFactory(v -> new CheckCell());
        checks.setPrefHeight(140);
        checks.setMinHeight(72); // the comments list takes the slack, not the checks
        comments.setAccessibleText(tr("ade.pr.comments"));
        comments.setCellFactory(v -> new CommentCell());
        comments.setPlaceholder(new Label(tr("ade.pr.comments.none")));
        comments.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && comments.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        comments.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        comments.setPrefHeight(160);
        commitsHeading.getStyleClass().add("ade-pr-heading");
        commits.setAccessibleText(tr("ade.pr.commits"));
        commits.getStyleClass().add("ade-pr-commits");
        commits.setCellFactory(v -> new CommitCell());
        commitsPlaceholder.getStyleClass().add("ade-placeholder");
        commitsPlaceholder.setWrapText(true);
        commits.setPlaceholder(commitsPlaceholder);
        commits.setPrefHeight(160);
        commits.setMinHeight(72);
        commitsMore.getStyleClass().add("ade-placeholder");
        commits.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && commits.getSelectionModel().getSelectedItem() != null) {
                openCommit();
                e.consume();
            }
        });
        commits.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openCommit();
            }
        });
        RowMenus.install(
                commits,
                () -> commits.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openCommit),
                RowMenus.row(AdePanes.SHOW_COMMIT_TURN, null, this::showCommitTurn),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyCommit));
        RowMenus.onCopyKey(commits, this::copyCommit);
        RowMenus.install(
                comments,
                () -> comments.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyComment));
        RowMenus.onCopyKey(comments, this::copyComment);
        RowMenus.install(
                checks,
                () -> checks.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openCheck),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyCheck),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent),
                ignoreRow = RowMenus.row(AdePanes.AUTOFIX_IGNORE_CHECK, Icons.hidden(), this::ignoreCheck));
        checks.getContextMenu().addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWING, e -> nameIgnoreRow());
        RowMenus.onCopyKey(checks, this::copyCheck);
        checks.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && checks.getSelectionModel().getSelectedItem() != null) {
                openCheck(); // its log, where the forge keeps it (W27)
                e.consume();
            }
        });
        checks.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openCheck();
            }
        });
        VBox.setVgrow(comments, Priority.ALWAYS);
        VBox.setVgrow(commits, Priority.ALWAYS);
        root = UiZoom.spacing(
                UiZoom.padding(
                        new VBox(
                                head,
                                note,
                                title,
                                state,
                                meta,
                                size,
                                merge,
                                reviews,
                                tags,
                                fixStatus,
                                fixActions,
                                branchLine,
                                open,
                                descriptionHeading,
                                description,
                                descriptionToggle,
                                checksHeading,
                                checks,
                                commentsHeading,
                                comments,
                                commitsHeading,
                                commits,
                                commitsMore),
                        0,
                        12,
                        12,
                        12),
                8);
        root.getStyleClass().addAll("ade-folder-pane", "ade-pr-pane");
        renderDescription(); // none yet: its heading and toggle hide
        draw(AdePrWatch.Snapshot.NONE);
    }

    private static void button(Button b, String text, String tip, Runnable run) {
        b.setText(tr(text));
        b.getStyleClass().add("flat");
        ControlNames.tip(b, tr(tip));
        b.setAccessibleText(tr(tip));
        b.setOnAction(e -> run.run());
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void follow(@Nullable TranscriptModel model) {
        Runnable stop = unlisten;
        unlisten = null;
        if (stop != null) {
            stop.run();
        }
        Runnable stopFix = unlistenFix;
        unlistenFix = null;
        if (stopFix != null) {
            stopFix.run();
        }
        this.model = model;
        following = model != null;
        commitsKey = null; // shown again, or another chat: its commits are read again
        commitsAsked++;
        commits.getItems().clear();
        if (model == null) {
            draw(AdePrWatch.Snapshot.NONE);
            return;
        }
        AdeAutofixSwitch fix = autofix;
        if (fix != null) {
            unlistenFix = fix.listen(() -> draw(shown));
        }
        unlisten = watch.listen(this::draw);
    }

    @Override
    public void focus() {
        if (!comments.getItems().isEmpty()) {
            comments.requestFocus();
            if (comments.getSelectionModel().isEmpty()) {
                comments.getSelectionModel().selectFirst();
            }
        } else if (open.isVisible()) {
            open.requestFocus();
        } else if (!checks.getItems().isEmpty()) {
            checks.requestFocus();
        } else if (!commits.getItems().isEmpty()) {
            commits.requestFocus();
            if (commits.getSelectionModel().isEmpty()) {
                commits.getSelectionModel().selectFirst();
            }
        } else {
            note.requestFocus();
        }
    }

    /** Whether the pane listens to the watch now (tests). */
    boolean listening() {
        return unlisten != null;
    }

    /** Opens the pull request in the IDE's review view (Open in IDE). */
    void openInIde() {
        Forge forge = shown.forge();
        Path folder = shown.folder();
        int number = shown.number();
        if (forge != null && folder != null && number > 0) {
            host.openPrInIde(folder, forge, number);
        }
    }

    /** Sets where Ask the Agent puts its prompt (W24). */
    void setAsk(Consumer<String> draft) {
        this.ask = draft;
    }

    /** Opens the pull request in the system browser (W27). */
    void openInBrowser() {
        PrViewParser.PrDetail pr = shown.status().pr();
        if (pr != null && !pr.url().isBlank()) {
            openUrl.accept(pr.url());
        }
    }

    /** Opens the selected check's log, where the forge keeps it, in the system browser (Enter on a check, W27). */
    boolean openCheck() {
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        if (r == null || r.link().isBlank()) {
            return false;
        }
        openUrl.accept(r.link());
        return true;
    }

    /**
     * Ask the Agent (W24): the selected check when it failed, else the first that failed, with the end of its log as
     * the forge gives it, drafted in the session's composer as Fix checks drafts the banner's. False with none failed.
     */
    @Override
    public boolean askAgent() {
        AdePrWatch.Snapshot s = shown;
        PrViewParser.PrDetail pr = s.status().pr();
        Forge forge = s.forge();
        Path folder = s.folder();
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        List<ChecksParser.CheckRun> failing = s.status().failing();
        if (r == null || !failing.contains(r)) {
            r = failing.isEmpty() ? null : failing.getFirst();
        }
        if (pr == null || forge == null || folder == null || r == null) {
            return false;
        }
        List<ChecksParser.CheckRun> one = List.of(r);
        host.failedLog(folder, forge, one, log -> {
            if (java.util.Objects.equals(
                    shown.folder(), folder)) { // a log that comes back after another session showed is dropped
                ask.accept(AdePr.fixChecksPrompt(forge, pr.number(), one, log));
            }
        });
        return true;
    }

    /** Opens the selected comment's file at its line in the IDE (Enter). */
    void openSelected() {
        PrThreads.Thread t = comments.getSelectionModel().getSelectedItem();
        Path folder = shown.folder();
        AdePr.Branch b = shown.branch();
        if (t == null || folder == null || t.path().isBlank()) {
            return;
        }
        Path top = b != null && b.top() != null ? b.top() : folder;
        int line = t.line() > 0 ? t.line() : Math.max(1, t.originalLine());
        host.openInIde(folder, top.resolve(t.path()).normalize(), line);
    }

    /** Opens the selected row of the list that has the focus: a check's log, a commit's diff, else a comment's line. */
    void openFocused() {
        if (checks.isFocused()) {
            openCheck();
        } else if (commits.isFocused()) {
            openCommit();
        } else {
            openSelected();
        }
    }

    /** Copies the selected row of the list that has the focus, else the selected comment (Copy). */
    boolean copySelected() {
        if (commits.isFocused()) {
            return copyCommit();
        }
        return checks.isFocused() ? copyCheck() : copyComment();
    }

    /** Sets what a commit row does in the window: its turn, its diff in Review mode (T10). */
    void setCommitActions(CommitActions actions) {
        this.commitActions = actions;
    }

    /** Opens the selected commit's diff in Review mode (Enter, a double-click). False with none selected. */
    boolean openCommit() {
        CommitRow row = commits.getSelectionModel().getSelectedItem();
        Path folder = shown.folder();
        if (row == null || folder == null) {
            return false;
        }
        commitActions.openCommit(folder, row.commit());
        return true;
    }

    /**
     * Scrolls the transcript to the turn that made the selected commit (its link, Show the Commit's Turn), or says
     * why it cannot: the commit is not from this session, or its turn is no longer in the transcript.
     */
    boolean showCommitTurn() {
        CommitRow row = commits.getSelectionModel().getSelectedItem();
        return row != null && showTurn(row);
    }

    private boolean showTurn(CommitRow row) {
        if (!row.fromSession()) {
            commitActions.say(
                    tr("ade.pr.commit.notFromSession.said", row.commit().shortHash()));
            return false;
        }
        if (row.turn() <= 0) {
            commitActions.say(tr("ade.pr.commit.noTurn", row.commit().shortHash()));
            return false;
        }
        if (!commitActions.showTurn(row.turn())) {
            commitActions.say(tr("ade.pr.commit.turnGone", row.turn()));
            return false;
        }
        return true;
    }

    /** Copies the selected commit's full hash (Copy). */
    private boolean copyCommit() {
        CommitRow row = commits.getSelectionModel().getSelectedItem();
        return row != null && RowMenus.copy(row.commit().hash());
    }

    /** The commit rows as listed (tests). */
    List<CommitRow> commitRows() {
        return List.copyOf(commits.getItems());
    }

    /** The commits list (tests). */
    ListView<CommitRow> commitsList() {
        return commits;
    }

    /** The line under the commits saying the branch has more than the pane lists; "" when hidden (tests). */
    String commitsMoreText() {
        return commitsMore.isVisible() ? commitsMore.getText() : "";
    }

    /** How many commit reads the pane asked for (tests). */
    int commitReads() {
        return commitReads;
    }

    /** Sets the clock the commits' times are said against, in epoch seconds (tests). */
    void setNowSeconds(java.util.function.LongSupplier now) {
        this.nowSeconds = now;
    }

    /** The branch moved with no turn ending (the ADE's own Commit…, a merge): the watch reads it again. */
    void branchMoved() {
        if (following) {
            watch.refresh();
        }
    }

    /**
     * The commits ahead of the base for snapshot {@code s}: read when the pane shows and when the branch's head, base
     * or count moved since the last read; hidden for a branch with none, or none known. Only while the pane listens.
     */
    private void drawCommits(AdePrWatch.Snapshot s) {
        AdePr.Branch b = s.branch();
        Path folder = s.folder();
        boolean any = following
                && s.record() != null
                && folder != null
                && b != null
                && b.error().isEmpty()
                && b.named()
                && !b.baseRef().isEmpty()
                && b.ahead() > 0;
        visible(commitsHeading, any);
        visible(commits, any);
        if (!any || b == null || folder == null) {
            // No branch read yet, none ahead, or no chat: nothing to list. A refresh keeps the branch it showed until
            // the new one is read, so the list does not blink away while the watch reads.
            commits.getItems().clear();
            commitsKey = null;
            commitsAsked++;
            show(commitsMore, "");
            return;
        }
        commitsHeading.setText(tr("ade.pr.commits.count", b.ahead()));
        String key = folder + "\n" + b.name() + "\n" + b.baseRef() + "\n" + b.head() + "\n" + b.ahead();
        if (key.equals(commitsKey)) {
            return;
        }
        commitsKey = key;
        int asked = ++commitsAsked;
        commitReads++;
        if (commits.getItems().isEmpty()) {
            commitsPlaceholder.setText(tr("ade.pr.commits.reading"));
        }
        host.commits(folder, b, AdePrCommits.MAX, read -> {
            if (asked == commitsAsked) {
                showCommits(read);
            }
        });
    }

    /** Lists what a read found, each commit with the turn of the shown chat that made it. */
    private void showCommits(AdePrCommits.Read read) {
        TranscriptModel m = model;
        java.util.Map<String, Integer> turns =
                m == null ? java.util.Map.of() : AdePrCommits.turns(m.entries(), m::runCalls, read.commits());
        String selected = commits.getSelectionModel().getSelectedItem() == null
                ? null
                : commits.getSelectionModel().getSelectedItem().commit().hash();
        List<CommitRow> rows = new ArrayList<>();
        for (AdePrCommits.Commit c : read.commits()) {
            rows.add(new CommitRow(c, turns.getOrDefault(c.hash(), AdePrCommits.NONE)));
        }
        commits.getItems().setAll(rows);
        for (CommitRow r : rows) {
            if (r.commit().hash().equals(selected)) {
                commits.getSelectionModel().select(r);
            }
        }
        commitsPlaceholder.setText(
                read.error().isEmpty()
                        ? tr("ade.pr.commits.none")
                        : tr(
                                "ade.pr.commits.failed",
                                read.error().lines().findFirst().orElse("")));
        show(commitsMore, read.more() ? tr("ade.pr.commits.more", AdePrCommits.MAX) : "");
    }

    /** A commit row's second line: its short hash and when it was made. */
    String commitMeta(AdePrCommits.Commit c) {
        String when = GitLogPanel.relativeDate(c.time(), "", nowSeconds.getAsLong());
        return when.isEmpty() ? c.shortHash() : tr("ade.pr.commit.meta", c.shortHash(), when);
    }

    /** What a screen reader says for a commit row: its subject, hash, time and where it came from. */
    String commitSpoken(CommitRow row) {
        String from = row.fromSession() && row.turn() > 0
                ? tr("ade.pr.commit.turn", row.turn())
                : row.fromSession() ? tr("ade.pr.commit.session") : tr("ade.pr.commit.notFromSession");
        return tr("ade.pr.commit.spoken", row.commit().subject(), commitMeta(row.commit()), from);
    }

    private boolean copyComment() {
        PrThreads.Thread t = comments.getSelectionModel().getSelectedItem();
        return t != null && RowMenus.copy(commentText(t));
    }

    private boolean copyCheck() {
        ChecksParser.CheckRun r = checks.getSelectionModel().getSelectedItem();
        return r != null && RowMenus.copy(r.name());
    }

    private void draw(AdePrWatch.Snapshot s) {
        shown = s;
        SessionRecord record = s.record();
        PrViewParser.PrDetail pr = s.status().pr();
        Forge forge = s.forge();
        AdePr.Branch b = s.branch();
        boolean has = pr != null;
        // No session: the head is empty and the note says so; the sentence in the head pressed Refresh and Open in IDE
        // to "…" (W4), as the folder panes' head did (S15).
        where.setText(
                record == null ? "" : pr != null ? tr("ade.pr.where", AdePr.mark(forge, pr.number())) : branchName(b));
        where.setAccessibleText(record == null ? tr("ade.folderPane.noSession") : null);
        visible(openInIde, has); // nothing to open with no pull request (W27)
        visible(openInBrowser, pr != null && !pr.url().isBlank());
        refresh.setDisable(record == null || s.folder() == null);
        show(title, pr != null ? pr.title() : "");
        show(state, pr != null ? stateLine(s, pr) : "");
        drawFacts(forge, pr);
        AdePr.Where w = s.where();
        boolean whereMissing = w != null && !w.ready();
        boolean noRemote = w != null && w.problem() == AdePr.Problem.NO_REMOTE;
        // The note says what the folder lacks (no remote, no forge, …): the branch line does not say it again (S10).
        show(branchLine, branchText(b, noRemote));
        // Offered when the branch has commits to propose (P7: an empty pane offers its next action); a branch not read
        // yet keeps it, and Open PR says what is missing.
        boolean canOpen = record != null
                && s.folder() != null
                && !has
                && record.prNumber() == 0
                && !s.reading()
                && (b == null || b.ahead() > 0);
        open.setVisible(canOpen);
        open.setManaged(canOpen);
        open.setDisable(whereMissing); // it could only say the note's problem again (S10)
        show(note, noteText(s));
        boolean checksShown = has && !s.status().runs().isEmpty();
        checks.getItems().setAll(has ? s.status().runs() : List.of());
        visible(checksHeading, checksShown);
        visible(checks, checksShown);
        PrThreads.Thread selected = comments.getSelectionModel().getSelectedItem();
        List<PrThreads.Thread> threads = has ? unresolvedFirst(s.status().threads()) : List.of();
        comments.getItems().setAll(threads);
        if (selected != null) {
            for (PrThreads.Thread t : threads) {
                if (t.id().equals(selected.id())) {
                    comments.getSelectionModel().select(t);
                }
            }
        }
        visible(commentsHeading, has);
        visible(comments, has);
        drawAutofix(s, "");
        drawCommits(s);
    }

    /**
     * The Auto-fix switch and its status line: shown with a pull request; disabled while it cannot be turned on, the
     * line then saying why ({@code said}: why a flip was refused just now).
     */
    private void drawAutofix(AdePrWatch.Snapshot s, String said) {
        AdeAutofixSwitch fix = autofix;
        SessionRecord record = s.record();
        boolean shownSwitch = fix != null && record != null && s.status().pr() != null;
        visible(fixSwitch, shownSwitch);
        if (fix == null || record == null || !shownSwitch) {
            show(fixStatus, "");
            visible(fixActions, false);
            return;
        }
        boolean on = fix.on(record.id());
        String why = on ? "" : fix.whyNot(s);
        drawing = true;
        try {
            fixSwitch.setSelected(on);
        } finally {
            drawing = false;
        }
        fixSwitch.setDisable(!why.isEmpty());
        String tip = why.isEmpty() ? tr("ade.autofix.tip") : why;
        ControlNames.tip(fixSwitch, tip);
        fixSwitch.setAccessibleHelp(tip);
        String line = fix.statusLine(record);
        if (!said.isEmpty()) {
            line = said;
        } else if (line.isEmpty() && !why.isEmpty() && AdePr.open(s.status().pr())) {
            line = why; // a disabled control shows no tooltip: the line says why it is off
        }
        show(fixStatus, line);
        com.editora.session.AutofixRecord a = record.autofix();
        boolean held = on && a != null && a.state() == com.editora.session.AutofixRecord.State.HELD;
        boolean stopped = !on
                && why.isEmpty()
                && a != null
                && a.state() == com.editora.session.AutofixRecord.State.STOPPED
                && !a.reason().isEmpty();
        visible(fixAnyway, held && a != null && a.reason().equals("ade.autofix.held.dirty"));
        visible(fixOff, held);
        visible(fixAgain, stopped);
        visible(fixActions, held || stopped);
    }

    /** Fix anyway (D7): the shown chat's uncommitted changes do not hold Auto-fix's next turn. */
    boolean fixAnyway() {
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        if (fix == null || r == null || !fix.on(r.id())) {
            return false;
        }
        fix.fixAnyway(r.id());
        return true;
    }

    /** The selected check ignored by the shown chat's Auto-fix, or watched again (D12). */
    boolean ignoreCheck() {
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        ChecksParser.CheckRun c = checks.getSelectionModel().getSelectedItem();
        if (fix == null || r == null || c == null) {
            return false;
        }
        fix.ignoreCheck(r.id(), c.name(), !fix.ignores(r.id(), c.name()));
        return true;
    }

    /** The check row's menu says Ignore or Watch, as the selected check stands. */
    private void nameIgnoreRow() {
        MenuItem row = ignoreRow;
        AdeAutofixSwitch fix = autofix;
        SessionRecord r = shown.record();
        ChecksParser.CheckRun c = checks.getSelectionModel().getSelectedItem();
        if (row != null) {
            boolean ignored = fix != null && r != null && c != null && fix.ignores(r.id(), c.name());
            row.setText(tr(ignored ? "ade.autofix.watchCheck" : "ade.autofix.ignoreCheck"));
        }
    }

    /** The Ignore or Watch row's text as the menu last showed it (tests). */
    String ignoreRowText() {
        nameIgnoreRow();
        MenuItem row = ignoreRow;
        return row == null ? "" : row.getText();
    }

    /** Whether the held or stopped buttons show: Fix anyway, Turn off, Turn on again (tests). */
    List<Boolean> autofixActions() {
        return List.of(fixAnyway.isVisible(), fixOff.isVisible(), fixAgain.isVisible());
    }

    /** Selects check row {@code name} (tests). */
    void selectCheck(String name) {
        for (ChecksParser.CheckRun c : checks.getItems()) {
            if (c.name().equals(name)) {
                checks.getSelectionModel().select(c);
            }
        }
    }

    /** The user flipped the switch: Auto-fix on or off for the shown chat. */
    private void flip() {
        AdeAutofixSwitch fix = autofix;
        if (fix == null) {
            return;
        }
        String why = fix.toggle(shown);
        drawAutofix(shown, why);
    }

    /** The switch (tests). */
    SettingSwitch autofixSwitch() {
        return fixSwitch;
    }

    /** The Auto-fix status line's text (tests). */
    String autofixStatus() {
        return fixStatus.isVisible() ? fixStatus.getText() : "";
    }

    /** What the pull request's page says beyond its title and state; all hidden with no pull request. */
    private void drawFacts(@Nullable Forge forge, PrViewParser.@Nullable PrDetail pr) {
        show(meta, pr == null ? "" : metaText(pr, nowSeconds.getAsLong()));
        show(size, pr == null ? "" : sizeText(forge, pr));
        size.setAccessibleText(pr == null ? null : sizeSpoken(forge, pr));
        merge.getStyleClass().removeIf(c -> c.startsWith("ade-pr-merge-"));
        MergeLine m = pr == null ? MergeLine.NONE : mergeLine(pr);
        show(merge, m.text().isEmpty() ? "" : m.glyph() + "  " + m.text());
        merge.setAccessibleText(m.text().isEmpty() ? null : m.text());
        if (!m.text().isEmpty()) {
            merge.getStyleClass().add("ade-pr-merge-" + m.kind());
        }
        show(reviews, pr == null ? "" : reviewText(forge, pr));
        show(tags, pr == null ? "" : tagsText(pr.facts()));
        String body = pr == null || pr.body() == null ? "" : pr.body().strip();
        if (!body.equals(descriptionBody)) {
            descriptionBody = body;
            descriptionExpanded = false;
            renderDescription();
        }
    }

    /** Renders the description, folded to a few lines with Show more when long; hidden when there is none. */
    private void renderDescription() {
        String body = descriptionBody;
        boolean any = !body.isEmpty();
        visible(descriptionHeading, any);
        visible(description, any);
        boolean folds = any && PrReviewSummary.isLongDescription(body, DESCRIPTION_LINES, DESCRIPTION_CHARS);
        visible(descriptionToggle, folds);
        if (!any) {
            description.getChildren().clear();
            return;
        }
        String shownBody = folds && !descriptionExpanded
                ? PrReviewSummary.collapseDescription(body, DESCRIPTION_LINES, DESCRIPTION_CHARS)
                : body;
        description.getChildren().setAll(PrReviewPane.renderMarkdown(shownBody, openUrl::accept));
        descriptionToggle.setText(tr(descriptionExpanded ? "github.review.showLess" : "github.review.showMore"));
        descriptionToggle.setGraphic(descriptionExpanded ? Icons.arrowUp() : Icons.arrowDown());
    }

    /** A folded description shows at most this many lines, or this many characters. */
    static final int DESCRIPTION_LINES = 6;

    static final int DESCRIPTION_CHARS = 500;

    /** "Opened by ada 2 hours ago · updated 5 minutes ago"; {@code ""} when neither is known. */
    static String metaText(PrViewParser.PrDetail pr, long now) {
        PrFacts f = pr.facts();
        String opened = when(f.createdAt(), now);
        String author = pr.authorLogin() == null ? "" : pr.authorLogin();
        String line = !author.isBlank() && !opened.isEmpty()
                ? tr("ade.pr.meta.opened", author, opened)
                : !author.isBlank()
                        ? tr("ade.pr.meta.openedBy", author)
                        : opened.isEmpty() ? "" : tr("ade.pr.meta.openedAt", opened);
        String updated = when(f.updatedAt(), now);
        if (line.isEmpty() || updated.isEmpty() || f.updatedAt().equals(f.createdAt())) {
            return line;
        }
        return tr("ade.pr.meta.updated", line, updated);
    }

    /** "2 hours ago" for an ISO-8601 time, {@code ""} when there is none or it does not read. */
    private static String when(String iso, long now) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            long at = java.time.OffsetDateTime.parse(iso).toEpochSecond();
            return GitLogPanel.relativeDate(at, "", now);
        } catch (RuntimeException notIso) {
            return "";
        }
    }

    /** Whether the forge counts lines: GitHub does; GitLab's answer has no counts (0 and 0). */
    private static boolean countsLines(@Nullable Forge forge, PrViewParser.PrDetail pr) {
        return forge == Forge.GITHUB || pr.additions() > 0 || pr.deletions() > 0;
    }

    /** "+973 −197 · 11 files changed"; {@code ""} when neither is known. */
    static String sizeText(@Nullable Forge forge, PrViewParser.PrDetail pr) {
        String lines = countsLines(forge, pr) ? tr("ade.pr.size.lines", pr.additions(), pr.deletions()) : "";
        int n = pr.facts().changedFiles();
        String files = n >= 0 ? tr("ade.pr.size.files", n) : "";
        return lines.isEmpty() ? files : files.isEmpty() ? lines : tr("ade.pr.facts.join", lines, files);
    }

    private static @Nullable String sizeSpoken(@Nullable Forge forge, PrViewParser.PrDetail pr) {
        String text = sizeText(forge, pr);
        if (text.isEmpty() || !countsLines(forge, pr)) {
            return null; // the words say it already
        }
        String lines = tr("ade.pr.size.spoken", pr.additions(), pr.deletions());
        int n = pr.facts().changedFiles();
        return n >= 0 ? tr("ade.pr.facts.join", lines, tr("ade.pr.size.files", n)) : lines;
    }

    /**
     * Whether the pull request can merge: its glyph, its words and how it stands ({@code ok}, {@code warn},
     * {@code conflict}, {@code wait}: the style class {@code ade-pr-merge-<kind>}).
     */
    record MergeLine(String glyph, String text, String kind) {
        static final MergeLine NONE = new MergeLine("", "", "");
    }

    /** Whether an open pull request can merge, and what blocks it; {@link MergeLine#NONE} when it is not open. */
    static MergeLine mergeLine(PrViewParser.PrDetail pr) {
        if (!AdePr.open(pr)) {
            return MergeLine.NONE;
        }
        PrFacts f = pr.facts();
        if (!f.known()) {
            return MergeLine.NONE; // read by a forge call that does not ask: nothing to say
        }
        String base = pr.baseRefName();
        MergeLine line;
        if (f.mergeState() == PrFacts.MergeState.DIRTY || f.mergeable() == PrWatchAnswer.Mergeable.CONFLICTING) {
            line = new MergeLine("✗", tr("ade.pr.merge.dirty", base), "conflict");
        } else if (pr.draft() || f.mergeState() == PrFacts.MergeState.DRAFT) {
            line = new MergeLine("○", tr("ade.pr.merge.draft"), "wait");
        } else {
            line = switch (f.mergeState()) {
                case BEHIND -> new MergeLine("!", tr("ade.pr.merge.behind", base), "warn");
                case BLOCKED -> new MergeLine("!", tr("ade.pr.merge.blocked"), "warn");
                case UNSTABLE -> new MergeLine("✓", tr("ade.pr.merge.unstable"), "warn");
                case CLEAN, HAS_HOOKS -> new MergeLine("✓", tr("ade.pr.merge.clean", base), "ok");
                // Mergeable with no state: Auto-fix's poll does not ask for it, so nothing is said of what else
                // may block the merge.
                default ->
                    f.mergeable() == PrWatchAnswer.Mergeable.MERGEABLE
                            ? new MergeLine("✓", tr("ade.pr.merge.noConflicts", base), "ok")
                            : new MergeLine("○", tr("ade.pr.merge.checking"), "wait");
            };
        }
        return f.autoMerge()
                ? new MergeLine(line.glyph(), tr("ade.pr.merge.autoMerge", line.text()), line.kind())
                : line;
    }

    /**
     * "Review required · Approved by ada · Waiting on lin": the decision, each latest review by its verdict, and who
     * is still asked. GitLab's answer has no reviews, so its reviewers are named as such. {@code ""} when the forge
     * answered none of it; "No reviews yet." on GitHub with nothing to say.
     */
    static String reviewText(@Nullable Forge forge, PrViewParser.PrDetail pr) {
        PrFacts f = pr.facts();
        if (!f.known()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        switch (f.reviewDecision()) {
            case APPROVED -> parts.add(tr("ade.pr.review.approved"));
            case CHANGES_REQUESTED -> parts.add(tr("ade.pr.review.changesRequested"));
            case REVIEW_REQUIRED -> parts.add(tr("ade.pr.review.required"));
            case NONE -> {}
        }
        names(parts, f, PrFacts.ReviewState.APPROVED, "ade.pr.review.approvedBy");
        names(parts, f, PrFacts.ReviewState.CHANGES_REQUESTED, "ade.pr.review.changesBy");
        names(parts, f, PrFacts.ReviewState.COMMENTED, "ade.pr.review.commentedBy");
        if (!f.requested().isEmpty()) {
            parts.add(tr(
                    forge == Forge.GITLAB ? "ade.pr.review.reviewers" : "ade.pr.review.waiting",
                    String.join(", ", f.requested())));
        }
        if (parts.isEmpty()) {
            return forge == Forge.GITLAB ? "" : tr("ade.pr.review.none");
        }
        return joined(parts);
    }

    private static void names(List<String> parts, PrFacts f, PrFacts.ReviewState state, String key) {
        List<String> who = new ArrayList<>();
        for (PrFacts.Review r : f.reviews()) {
            if (r.state() == state) {
                who.add(r.author());
            }
        }
        if (!who.isEmpty()) {
            parts.add(tr(key, String.join(", ", who)));
        }
    }

    /** "Labels: ade, bug · Assignees: ada · Milestone: 0.32"; {@code ""} with none of them. */
    static String tagsText(PrFacts f) {
        List<String> parts = new ArrayList<>();
        if (!f.labels().isEmpty()) {
            parts.add(tr("ade.pr.labels", String.join(", ", f.labels())));
        }
        if (!f.assignees().isEmpty()) {
            parts.add(tr("ade.pr.assignees", String.join(", ", f.assignees())));
        }
        if (!f.milestone().isBlank()) {
            parts.add(tr("ade.pr.milestone", f.milestone()));
        }
        return joined(parts);
    }

    private static String joined(List<String> parts) {
        String out = "";
        for (String p : parts) {
            out = out.isEmpty() ? p : tr("ade.pr.facts.join", out, p);
        }
        return out;
    }

    /** The texts of the facts' lines as shown, hidden ones {@code ""}: meta, size, merge, reviews, tags (tests). */
    List<String> factLines() {
        List<String> out = new ArrayList<>();
        for (Label l : List.of(meta, size, merge, reviews, tags)) {
            out.add(l.isVisible() ? l.getText() : "");
        }
        return out;
    }

    /** The description as rendered now, folded or not; {@code ""} when hidden (tests). */
    String descriptionShown() {
        if (!description.isVisible() || descriptionBody.isEmpty()) {
            return "";
        }
        return descriptionToggle.isVisible() && !descriptionExpanded
                ? PrReviewSummary.collapseDescription(descriptionBody, DESCRIPTION_LINES, DESCRIPTION_CHARS)
                : descriptionBody;
    }

    /** Show more / Show less under a long description (tests). */
    Hyperlink descriptionToggle() {
        return descriptionToggle;
    }

    private static List<PrThreads.Thread> unresolvedFirst(List<PrThreads.Thread> threads) {
        List<PrThreads.Thread> out = new ArrayList<>();
        threads.stream().filter(t -> !t.resolved()).forEach(out::add);
        threads.stream().filter(PrThreads.Thread::resolved).forEach(out::add);
        return out;
    }

    private static String branchName(AdePr.@Nullable Branch b) {
        return b == null || b.name().isBlank() ? tr("ade.pr.noBranchYet") : b.name();
    }

    private static String stateLine(AdePrWatch.Snapshot s, PrViewParser.PrDetail pr) {
        String checks = AdePr.checksLine(s.status());
        String word = AdePr.stateWord(pr);
        return checks.isEmpty() ? word : tr("ade.pr.banner.checks", word, checks);
    }

    /** The branch against its base, and whether it is pushed. */
    static String branchText(AdePr.@Nullable Branch b) {
        return branchText(b, false);
    }

    /**
     * {@link #branchText(AdePr.Branch)}, leaving out "no remote to push to" when {@code noRemoteSaid}: the pane's
     * note says the repository has no remote already.
     */
    static String branchText(AdePr.@Nullable Branch b, boolean noRemoteSaid) {
        if (b == null || !b.error().isEmpty() || b.name().isBlank()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (!b.base().isBlank()) {
            parts.add(tr("ade.pr.branch.against", b.name(), b.base(), b.ahead(), b.behind()));
        }
        if (b.upstream().isBlank()) {
            if (!b.remote().isBlank()) {
                parts.add(tr("ade.pr.branch.notPushed", b.remote()));
            } else if (!noRemoteSaid) {
                parts.add(tr("ade.pr.branch.noRemote"));
            }
        } else if (b.unpushed() > 0) {
            parts.add(tr("ade.pr.branch.unpushed", b.unpushed(), b.upstream()));
        } else {
            parts.add(tr("ade.pr.branch.pushed", b.upstream()));
        }
        return String.join("\n", parts);
    }

    private static String noteText(AdePrWatch.Snapshot s) {
        if (s.record() == null) {
            return tr("ade.folderPane.noSession");
        }
        if (s.folder() == null) {
            return tr("ade.folderPane.noFolder");
        }
        if (s.reading() && s.status().pr() == null) {
            return tr("ade.pr.reading");
        }
        AdePr.Branch b = s.branch();
        if (b != null && !b.error().isEmpty()) {
            return b.error();
        }
        AdePr.Where w = s.where();
        if (w != null && !w.ready()) {
            return AdePr.problemText(w);
        }
        if (!s.status().error().isEmpty()) {
            return tr(
                    "ade.pr.statusFailed",
                    s.status().error().lines().findFirst().orElse(""));
        }
        if (s.status().pr() == null && s.record() != null && s.record().prNumber() == 0) {
            return tr("ade.pr.none");
        }
        return "";
    }

    private static void show(Label l, String text) {
        l.setText(text);
        visible(l, !text.isEmpty());
    }

    private static void visible(javafx.scene.Node n, boolean on) {
        n.setVisible(on);
        n.setManaged(on);
    }

    /** A check's glyph: its own shape per state, so colour is never the only signal (ACC-05). */
    static String glyph(@Nullable String bucket) {
        return switch (bucket == null ? "" : bucket.toLowerCase(Locale.ROOT)) {
            case "pass" -> "✓";
            case "fail", "cancel" -> "✗";
            case "pending" -> "○";
            default -> "–";
        };
    }

    static String bucketWord(@Nullable String bucket) {
        return switch (bucket == null ? "" : bucket.toLowerCase(Locale.ROOT)) {
            case "pass" -> tr("ade.pr.check.pass");
            case "fail" -> tr("ade.pr.check.fail");
            case "cancel" -> tr("ade.pr.check.cancel");
            case "pending" -> tr("ade.pr.check.pending");
            default -> tr("ade.pr.check.skipped");
        };
    }

    /** A comment thread in a line: its file and line, then its first comment's author and text. */
    static String commentText(PrThreads.Thread t) {
        PrThreads.Comment first = t.comments().isEmpty() ? null : t.comments().get(0);
        String body =
                first == null ? "" : first.body().strip().lines().findFirst().orElse("");
        String author = first == null ? "" : first.author();
        int line = t.line() > 0 ? t.line() : t.originalLine();
        String head = tr("ade.pr.comment.where", t.path(), line);
        String flags = t.resolved() ? tr("ade.pr.comment.resolved") : t.outdated() ? tr("ade.pr.comment.outdated") : "";
        return tr("ade.pr.comment", head, author, body) + (flags.isEmpty() ? "" : " " + flags);
    }

    private static final class CheckCell extends ListCell<ChecksParser.CheckRun> {
        @Override
        protected void updateItem(ChecksParser.@Nullable CheckRun r, boolean empty) {
            super.updateItem(r, empty);
            getStyleClass().removeIf(c -> c.startsWith("ade-check-"));
            if (empty || r == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            setText(glyph(r.bucket()) + "  " + r.name());
            setAccessibleText(tr("ade.pr.check.spoken", bucketWord(r.bucket()), r.name()));
            getStyleClass()
                    .add("ade-check-"
                            + (r.bucket() == null ? "none" : r.bucket().toLowerCase(Locale.ROOT)));
        }
    }

    private static final class CommentCell extends ListCell<PrThreads.Thread> {
        @Override
        protected void updateItem(PrThreads.@Nullable Thread t, boolean empty) {
            super.updateItem(t, empty);
            if (empty || t == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            setWrapText(true);
            setPrefWidth(0);
            setText(commentText(t));
            setAccessibleText(commentText(t));
        }
    }

    /**
     * A commit: its subject over its short hash and time, and the turn that made it as a link (or "not from this
     * session"). The link scrolls the transcript to that turn; the row menu's Show the Commit's Turn does the same from
     * the keyboard.
     */
    private final class CommitCell extends ListCell<CommitRow> {
        @Override
        protected void updateItem(@Nullable CommitRow row, boolean empty) {
            super.updateItem(row, empty);
            setText(null);
            if (empty || row == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            Label subject = new Label(row.commit().subject());
            subject.getStyleClass().add("ade-pr-commit-subject");
            subject.setMinWidth(0);
            Label meta = new Label(commitMeta(row.commit()));
            meta.getStyleClass().add("ade-pr-commit-meta");
            meta.setMinWidth(Region.USE_PREF_SIZE);
            HBox line = UiZoom.spacing(new HBox(meta), 8);
            line.setAlignment(Pos.CENTER_LEFT);
            if (row.fromSession() && row.turn() > 0) {
                Hyperlink turn = new Hyperlink(tr("ade.pr.commit.turn", row.turn()));
                turn.getStyleClass().add("ade-pr-commit-turn");
                turn.setFocusTraversable(false); // the row menu's Show the Commit's Turn reaches it from the keyboard
                ControlNames.tip(turn, tr("ade.pr.commit.turn.tip"));
                turn.setOnAction(e -> {
                    getListView().getSelectionModel().select(row);
                    showTurn(row);
                });
                line.getChildren().add(turn);
            } else {
                Label from =
                        new Label(row.fromSession() ? tr("ade.pr.commit.session") : tr("ade.pr.commit.notFromSession"));
                from.getStyleClass().add(row.fromSession() ? "ade-pr-commit-session" : "ade-pr-commit-outside");
                line.getChildren().add(from);
            }
            VBox box = new VBox(subject, line);
            box.setMinWidth(0);
            setGraphic(box);
            setAccessibleText(commitSpoken(row));
        }
    }
}
