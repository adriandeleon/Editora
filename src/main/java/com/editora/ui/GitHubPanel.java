package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.github.Forge;
import com.editora.github.GitHubItemFilter;
import com.editora.github.GitHubListQuery;
import com.editora.github.IssueListParser.Issue;
import com.editora.github.NotificationListParser;
import com.editora.github.NotificationListParser.Notification;
import com.editora.github.PrListParser.PullRequest;
import com.editora.github.RunListParser.RunState;
import com.editora.github.RunListParser.WorkflowRun;
import org.jspecify.annotations.Nullable;

/**
 * The GitHub tool window: a segmented <b>Pull Requests | Issues | Runs | Notifications</b> list (Notifications,
 * the repository's notification threads, on GitHub only). Selecting a segment asks the controller (via
 * {@link Actions}) to fetch that list lazily; double-click / Enter reviews a PR's diff, opens an issue on
 * GitHub, or — for a <em>failed</em> workflow run — dumps its failure log into the shared Build Output console
 * (where the stack frames are clickable); a notification opens what it is about and is marked read. A row's context
 * menu offers check-out / review-diff for a PR, view-log / rerun / rerun-failed / cancel for a run and mark-as-read
 * for a notification, plus open-on-GitHub / copy-URL. Purely a view — the controller (through
 * {@code GitHubCoordinator}) runs {@code gh}. Registered default-hidden and available only inside a GitHub repo
 * that has open PRs/issues or workflow runs.
 *
 * <p>All the segments share one filter field and one keyboard flow (the {@link GitLogPanel} shape): typing
 * narrows the visible rows via {@link GitHubItemFilter}, {@code C-n}/{@code C-p} (and bare {@code n}/{@code p},
 * which are free — the list holds no text input) move the selection, and Enter activates.
 *
 * <p>A context row under the toolbar says what the rows belong to ({@link Context}): the URL of the repository
 * {@code gh} resolved for the folder (with a fork that is the upstream repository, where every row action
 * then runs), the branch checked out, and the account {@code gh} is signed in with. The toolbar carries the
 * server-side filter: a state (open / closed / merged / all) and "mine". A list longer than its limit ends in a "load more" row instead of stopping
 * silently. A row's menu opens from the keyboard too (Menu key / Shift+F10), and the run actions are palette
 * commands that act on the selected row ({@link #rowAnswer}).
 */
public final class GitHubPanel extends VBox implements ToolWindowContent {

    /** Which segment is showing (a boolean can't hold four states). */
    public enum Mode {
        PRS,
        ISSUES,
        RUNS,
        /** The repository's GitHub notifications; the segment is not shown for GitLab. */
        NOTIFICATIONS
    }

    /** Operations the panel asks the controller to perform. */
    public interface Actions {
        void refresh();

        /** Opens the same create-pull-request form as the {@code github.createPr} palette command. */
        void createPr();

        void showPrs();

        void showIssues();

        void showRuns();

        void checkoutPr(int number);

        void reviewPr(int number);

        /** Dumps a failed run's log into the shared Output console. */
        void viewRunLog(long runId, String workflowName);

        /** Re-runs a workflow run; {@code failedOnly} re-runs just the failed jobs. */
        void rerunRun(long runId, boolean failedOnly);

        void cancelRun(long runId);

        /** Lists the repository's notifications (the Notifications segment, GitHub's). */
        default void showNotifications() {}

        /** Mark as Read: notification thread {@code threadId}, said on the status line. */
        default void markNotificationRead(String threadId) {}

        /** A notification was opened: it is marked read on GitHub too, quietly. */
        default void notificationOpened(String threadId) {}

        /** Whether a run can be drilled into here: its jobs and its artifacts (GitHub's runs, GitLab's pipelines). */
        default boolean supportsRunJobs() {
            return false;
        }

        /** Show Jobs…: the run's jobs, each one's log a pick away. */
        default void showRunJobs(long runId, String workflowName) {}

        /** Download Artifacts…: the run's artifacts, one downloaded into a chosen folder. */
        default void downloadRunArtifacts(long runId, String workflowName) {}

        void openUrl(String url);

        void copyUrl(String url);
    }

    /**
     * The last row of a list {@code gh} had more of: "showing the first N — load more". Activating it asks
     * for the next page (by raising the limit; {@code gh} has no offset).
     */
    record MoreRow(int shown) {}

    /**
     * The row offered when the filter box matches none of the rows listed but {@code gh} has more: activating it
     * asks GitHub to search all of them for {@code text} ({@code #123} opens that pull request directly).
     */
    record SearchRow(String text) {}

    /** A palette command that acts on the selected row. */
    public enum RowAction {
        RERUN,
        RERUN_FAILED,
        CANCEL,
        COPY_URL,
        /** Open in Browser: the selected pull request's, issue's or run's page. */
        OPEN_URL,
        /** View Failure Log of the selected failed run. */
        VIEW_LOG,
        /** Check Out the selected pull request's branch. */
        CHECKOUT_PR,
        /** Review the selected pull request's changes. */
        REVIEW_PR,
        /** Mark the selected notification read. */
        MARK_READ,
        /** Show Jobs… of the selected run. */
        JOBS,
        /** Download Artifacts… of the selected run. */
        ARTIFACTS
    }

    /** Whether a {@link RowAction} can run on the selection, or why not ({@link #messageKey}). */
    public enum RowAnswer {
        RUN(""),
        /** The window is closed, so its selection is not something the user can see: open it and ask. */
        OPEN_AND_ASK("status.github.row.choose"),
        NO_SELECTION("status.github.row.none"),
        NOT_A_RUN("status.github.row.notARun"),
        NOT_A_PR("status.github.row.notAPr"),
        NOT_FAILED("status.github.row.onlyFailed"),
        NOT_ACTIVE("status.github.row.notActive"),
        STILL_ACTIVE("status.github.row.stillActive"),
        /** The run waits for approval on GitHub: there is nothing to re-run here. */
        AWAITING_APPROVAL("status.github.row.awaitingApproval"),
        NO_URL("status.github.noUrl"),
        NOT_A_NOTIFICATION("status.notifications.row.notANotification"),
        ALREADY_READ("status.notifications.row.alreadyRead");

        private final String messageKey;

        RowAnswer(String messageKey) {
            this.messageKey = messageKey;
        }

        /** The catalog key of the status message for an answer other than {@link #RUN}. */
        public String messageKey() {
            return messageKey;
        }
    }

    /**
     * Decides a row command. It never acts on a selection the user cannot see: with the window closed the
     * answer is to open it. The run rules are the context menu's — only a failed run has failed jobs to
     * re-run, only a finished one can be re-run, only a queued or running one cancelled. Pure.
     */
    static RowAnswer decide(RowAction action, boolean windowOpen, Object selected) {
        if (!windowOpen) {
            return RowAnswer.OPEN_AND_ASK;
        }
        if (selected == null || selected instanceof MoreRow || selected instanceof SearchRow) {
            return RowAnswer.NO_SELECTION;
        }
        if (action == RowAction.COPY_URL || action == RowAction.OPEN_URL) {
            return urlOf(selected).isBlank() ? RowAnswer.NO_URL : RowAnswer.RUN;
        }
        if (action == RowAction.CHECKOUT_PR || action == RowAction.REVIEW_PR) {
            return selected instanceof PullRequest ? RowAnswer.RUN : RowAnswer.NOT_A_PR;
        }
        if (action == RowAction.MARK_READ) {
            if (!(selected instanceof Notification n)) {
                return RowAnswer.NOT_A_NOTIFICATION;
            }
            return n.unread() ? RowAnswer.RUN : RowAnswer.ALREADY_READ;
        }
        if (!(selected instanceof WorkflowRun run)) {
            return RowAnswer.NOT_A_RUN;
        }
        RunState state = run.state();
        return switch (action) {
            case RERUN ->
                state.active()
                        ? RowAnswer.STILL_ACTIVE
                        : state.awaitingApproval() ? RowAnswer.AWAITING_APPROVAL : RowAnswer.RUN;
            case RERUN_FAILED, VIEW_LOG -> state.failed() ? RowAnswer.RUN : RowAnswer.NOT_FAILED;
            case CANCEL -> state.active() ? RowAnswer.RUN : RowAnswer.NOT_ACTIVE;
            case COPY_URL, OPEN_URL, CHECKOUT_PR, REVIEW_PR, MARK_READ, JOBS, ARTIFACTS -> RowAnswer.RUN;
        };
    }

    private static String urlOf(Object item) {
        String url = switch (item) {
            case PullRequest pr -> pr.url();
            case Issue issue -> issue.url();
            case WorkflowRun run -> run.url();
            case Notification n -> n.htmlUrl();
            default -> "";
        };
        return url == null ? "" : url;
    }

    private final Actions actions;
    private final ToggleButton prsToggle = new ToggleButton();
    private final ToggleButton issuesToggle = new ToggleButton();
    private final ToggleButton runsToggle = new ToggleButton();
    private final ToggleButton notificationsToggle = new ToggleButton();
    private final TextField filterField = new TextField();
    /**
     * Unfiltered rows for the showing segment; {@link #list} renders a {@link FilteredList} view over this,
     * so filtering keeps object identity (a selected row survives re-filtering while it still matches).
     */
    private final ObservableList<Object> allItems = FXCollections.observableArrayList();

    private final FilteredList<Object> visibleItems = new FilteredList<>(allItems, i -> true);
    private final ListView<Object> list = new ListView<>();
    private final Label placeholder = new Label();
    private final VBox loading;

    /**
     * What the rows belong to; each part is {@code ""} while unknown.
     *
     * @param repository {@code owner/name} of the repository {@code gh} resolved
     * @param url that repository's URL on GitHub
     * @param branch the branch checked out in the working copy
     * @param account the login {@code gh} is signed in with on the repository's host
     */
    public record Context(String repository, String url, String branch, String account) {
        public static final Context UNKNOWN = new Context("", "", "", "");

        public Context {
            repository = repository == null ? "" : repository;
            url = url == null ? "" : url;
            branch = branch == null ? "" : branch;
            account = account == null ? "" : account;
        }

        /** The repository as the row shows it: its URL, else {@code owner/name}. */
        String repositoryText() {
            return url.isBlank() ? repository : url;
        }
    }

    private Context context = Context.UNKNOWN;
    /** The repository {@code gh} resolved: its URL, which opens it on GitHub; hidden until known. */
    private final Hyperlink repository = new Hyperlink();

    private final Label branch = new Label();
    private final Label account = new Label();
    private final HBox contextRow = UiZoom.spacing(new HBox(repository, branch, account), 14);

    private final ChoiceBox<GitHubListQuery.State> stateFilter = new ChoiceBox<>();
    private final ToggleButton mineToggle = new ToggleButton();
    private final ProgressIndicator busy = new ProgressIndicator();

    /** The state filter and the row limit of each segment; "mine" is shared by pull requests and issues. */
    private final Map<Mode, GitHubListQuery.State> states = new EnumMap<>(Mode.class);

    private final Map<Mode, Integer> limits = new EnumMap<>(Mode.class);
    /** Set while the filter controls are being synchronized to a segment, so that is not taken for a choice. */
    private boolean syncingFilter;
    /** The segment the state filter's choices are for: the notifications' are named Unread / All. */
    private Mode filterMode = Mode.PRS;
    /** After "load more": the index of the first new row, selected when the longer list arrives. */
    private int selectAfterLoad = -1;

    /**
     * The segment whose fetch is in flight. Each {@code gh} call takes seconds, so switching segments twice
     * can land the first response after the second — this drops a result whose segment is no longer wanted.
     */
    private Mode requested = Mode.PRS;

    /** The forge this window lists: its words, and the ids of its commands. */
    private final Forge forge;

    public GitHubPanel(Actions actions) {
        this(Forge.GITHUB, actions);
    }

    public GitHubPanel(Forge forge, Actions actions) {
        this.forge = forge;
        this.actions = actions;
        prsToggle.setText(forge.tr("github.panel.prs"));
        issuesToggle.setText(forge.tr("github.panel.issues"));
        runsToggle.setText(forge.tr("github.panel.runs"));
        notificationsToggle.setText(forge.tr("notifications.panel.segment"));
        placeholder.setText(forge.tr("github.panel.noPrs"));
        mineToggle.setText(forge.tr("github.panel.mine"));
        this.loading = buildLoading();
        getStyleClass().add("git-log-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 4);
        UiZoom.padding(this, 4);

        ToggleGroup group = new ToggleGroup();
        prsToggle.setToggleGroup(group);
        issuesToggle.setToggleGroup(group);
        runsToggle.setToggleGroup(group);
        notificationsToggle.setToggleGroup(group);
        prsToggle.setSelected(true);
        // GitHub's notifications; GitLab's To-Dos are not wired, so its window has no such segment.
        boolean notifications = forge == Forge.GITHUB;
        notificationsToggle.setVisible(notifications);
        notificationsToggle.setManaged(notifications);
        for (ToggleButton t : List.of(prsToggle, issuesToggle, runsToggle, notificationsToggle)) {
            t.getStyleClass().add("github-tab");
            // Reachable with Tab (and Space selects): the segments were mouse-only, with a palette command
            // for Runs alone, so Issues could not be reached from the keyboard at all.
            t.setFocusTraversable(true);
        }
        // A toggle group lets a selected button be re-clicked to deselect; keep exactly one selected.
        prsToggle.setOnAction(e -> {
            selectSegment(Mode.PRS);
            actions.showPrs();
        });
        issuesToggle.setOnAction(e -> {
            selectSegment(Mode.ISSUES);
            actions.showIssues();
        });
        runsToggle.setOnAction(e -> {
            selectSegment(Mode.RUNS);
            actions.showRuns();
        });
        notificationsToggle.setOnAction(e -> {
            selectSegment(Mode.NOTIFICATIONS);
            actions.showNotifications();
        });

        Button createPr = commandButton(Icons.newFile(), forge.cmd("createPr"), actions::createPr);
        Button refresh = commandButton(Icons.refresh(), forge.cmd("refreshList"), this::refreshList);
        repository.getStyleClass().add("github-repository");
        repository.setGraphic(forgeIcon());
        repository.setMinWidth(0);
        repository.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
        ControlNames.tip(repository, forge.tr("github.panel.repositoryTip"));
        repository.setOnAction(e -> {
            repository.setVisited(false);
            repositoryAction(true);
        });
        repository.setContextMenu(new ContextMenu(
                item(
                        forge.tr("github.panel.menu.open"),
                        forgeIcon(),
                        () -> actions.openUrl(context.url()),
                        forge.cmd("openRepository")),
                item(
                        forge.tr("github.panel.menu.copyUrl"),
                        Icons.copy(),
                        () -> actions.copyUrl(context.url()),
                        forge.cmd("copyRepositoryUrl"))));
        branch.setGraphic(Icons.git());
        ControlNames.tip(branch, forge.tr("github.panel.branchTip"));
        branch.setMinWidth(Region.USE_PREF_SIZE);
        account.setGraphic(Icons.account());
        ControlNames.tip(account, forge.tr("github.panel.accountTip"));
        account.setMinWidth(Region.USE_PREF_SIZE);
        contextRow.getStyleClass().add("github-context");
        contextRow.setAlignment(Pos.CENTER_LEFT);
        setContext(Context.UNKNOWN);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        stateFilter.setConverter(new StringConverter<>() {
            @Override
            public String toString(GitHubListQuery.State state) {
                if (state == null) {
                    return "";
                }
                if (filterMode == Mode.NOTIFICATIONS && state == GitHubListQuery.State.OPEN) {
                    return forge.tr("notifications.panel.unread"); // the notifications' "open" is "unread"
                }
                return forge.tr("github.panel.state." + state.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public GitHubListQuery.@Nullable State fromString(String text) {
                return null;
            }
        });
        stateFilter.setAccessibleText(forge.tr("github.panel.stateTip"));
        FocusCommands.bind(this, forge.cmd("filterByState"), stateFilter::show); // the choices, in the drop-down itself
        ControlNames.tip(stateFilter, forge.tr("github.panel.stateTip"));
        stateFilter.getStyleClass().add("github-state-filter");
        // A fixed width: sized from its items it shrank below its own label when the segment's items changed.
        UiZoom.prefWidth(stateFilter, 112);
        stateFilter.setMinWidth(Region.USE_PREF_SIZE);
        stateFilter.valueProperty().addListener((o, was, now) -> {
            if (!syncingFilter && now != null) {
                states.put(mode(), now);
                filterChanged();
            }
        });
        mineToggle.getStyleClass().add("github-tab");
        ControlNames.tip(mineToggle, forge.tr("github.panel.mineTip"));
        mineToggle.setOnAction(e -> filterChanged());
        FocusCommands.bind(this, forge.cmd("toggleMine"), mineToggle::fire);
        FocusCommands.bindIf(this, forge.cmd("loadMore"), () -> {
            for (Object item : list.getItems()) {
                if (item instanceof MoreRow more) {
                    loadMore(more);
                    return true;
                }
            }
            return false;
        });
        UiZoom.prefSize(busy, 14, 14);
        UiZoom.maxSize(busy, 14, 14);
        busy.setVisible(false);
        busy.setManaged(false);
        UiZoom.follow(stateFilter, () -> HBox.setMargin(stateFilter, UiZoom.insets(0, 6, 0, 0)));
        UiZoom.follow(mineToggle, () -> HBox.setMargin(mineToggle, UiZoom.insets(0, 6, 0, 0)));
        UiZoom.follow(busy, () -> HBox.setMargin(busy, UiZoom.insets(0, 8, 0, 0)));
        syncFilterControls(Mode.PRS);

        HBox toolbar = UiZoom.spacing(
                new HBox(
                        prsToggle,
                        issuesToggle,
                        runsToggle,
                        notificationsToggle,
                        spacer,
                        busy,
                        stateFilter,
                        mineToggle,
                        createPr,
                        refresh),
                2);
        toolbar.getStyleClass().add("git-toolbar");
        toolbar.setAlignment(Pos.CENTER_LEFT);

        // Filter row: narrows the showing segment's rows as you type, with a trailing clear ("✕") button.
        // Typing here can't clash with the list's bare n/p nav — that handler is on the ListView, not the field.
        filterField.setPromptText(forge.tr("github.panel.filterPrompt"));
        filterField.setAccessibleText(forge.tr("github.panel.filterPrompt"));
        filterField.getStyleClass().add("git-log-filter");
        filterField.textProperty().addListener((o, w, n) -> applyFilter(n));
        HBox.setHgrow(filterField, Priority.ALWAYS);
        Button clearFilter = ClearableField.clearButton(filterField);
        HBox filterRow = UiZoom.spacing(new HBox(filterField, clearFilter), 4);
        filterRow.getStyleClass().add("project-filter-bar");
        filterRow.setAlignment(Pos.CENTER_LEFT);
        FilterFieldNav.install(filterField, list, this::activateSelected);

        list.getStyleClass().add("git-tree");
        list.setAccessibleText(forge.tr("toolwindow.github"));
        list.setItems(visibleItems);
        list.setCellFactory(v -> new ItemCell());
        list.setPlaceholder(placeholder);
        placeholder.getStyleClass().add("tool-window-placeholder");
        placeholder.setWrapText(true);
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                activateSelected();
            }
        });
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                activateSelected();
                e.consume();
            }
        });
        installListNav(list);
        // The rows' menus are set on the cells; the Menu key / Shift+F10 arrive at the list, which owns the focus.
        RowContextMenu.install(list);
        VBox.setVgrow(list, Priority.ALWAYS);

        getChildren().setAll(toolbar, contextRow, filterRow, list);
    }

    /**
     * The text GitHub was asked to search for ({@code ""}: none): the rows on screen are its answer, so the filter
     * box, which still holds that text, does not filter them again (a search also matches the description).
     */
    private String serverSearch = "";

    /** Applies the filter box to the showing segment's rows. */
    private void applyFilter(String query) {
        String q = query == null ? "" : query.strip();
        if (!serverSearch.isEmpty() && !serverSearch.equals(q)) {
            // The filter moved away from what GitHub searched for: back to the plain list.
            serverSearch = "";
            allItems.removeIf(i -> i instanceof SearchRow);
            filterChanged();
        }
        if (!serverSearch.isEmpty()) {
            visibleItems.setPredicate(item -> !(item instanceof SearchRow));
            return;
        }
        // The "load more" row is not an item to filter: it stays, so a filtered list still says it is partial.
        visibleItems.setPredicate(item -> item instanceof MoreRow
                || (item instanceof SearchRow s && s.text().equals(q))
                || GitHubItemFilter.matches(item, query)
                || (item instanceof Notification n && wordsMatch(n, q)));
        offerSearch(q);
    }

    /**
     * When the filter matches none of the listed rows and {@code gh} has more, offers to search GitHub for it — a
     * row above "load more". Runs have no search in {@code gh}, and a list still loading has nothing to judge.
     */
    private void offerSearch(String q) {
        boolean more = allItems.stream().anyMatch(i -> i instanceof MoreRow);
        boolean anyMatch = visibleItems.stream().anyMatch(i -> !(i instanceof MoreRow) && !(i instanceof SearchRow));
        boolean offer = !q.isEmpty() && more && !anyMatch && searchable(mode());
        boolean offered = allItems.stream()
                .anyMatch(i -> i instanceof SearchRow s && s.text().equals(q));
        if (offer == offered
                && allItems.stream().filter(i -> i instanceof SearchRow).count() <= 1) {
            return;
        }
        allItems.removeIf(i -> i instanceof SearchRow);
        if (offer) {
            allItems.add(0, new SearchRow(q));
        }
    }

    /** The search row: {@code #123} on the pull requests opens that one; anything else is searched for on GitHub. */
    private void search(SearchRow row) {
        int number = GitHubListQuery.itemNumber(row.text());
        if (number > 0 && mode() == Mode.PRS) {
            actions.reviewPr(number);
            return;
        }
        Mode mode = mode();
        serverSearch = row.text();
        visibleItems.setPredicate(item -> !(item instanceof SearchRow)); // GitHub's answer is shown as it is
        limits.remove(mode);
        refetch(mode);
    }

    // --- the server-side filter (state / mine / limit) -------------------------------------------

    private static int defaultLimit(Mode mode) {
        return switch (mode) {
            case RUNS -> GitHubListQuery.DEFAULT_RUN_LIMIT;
            case NOTIFICATIONS -> NotificationListParser.PAGE_SIZE; // a page of GitHub's
            case PRS, ISSUES -> GitHubListQuery.DEFAULT_LIMIT;
        };
    }

    /** Whether GitHub can be searched for {@code mode}'s items: pull requests and issues only. */
    private static boolean searchable(Mode mode) {
        return mode == Mode.PRS || mode == Mode.ISSUES;
    }

    /** What {@code mode}'s list asks {@code gh} for — the controller passes it to the fetch. */
    public GitHubListQuery query(Mode mode) {
        return new GitHubListQuery(
                states.getOrDefault(mode, GitHubListQuery.State.OPEN),
                searchable(mode) && mineToggle.isSelected(),
                limits.getOrDefault(mode, defaultLimit(mode)),
                searchable(mode) ? serverSearch : "");
    }

    /**
     * Shows the filter controls that apply to {@code mode}: runs have neither a state nor "mine" here, and
     * notifications a state (unread or all) but no "mine".
     */
    private void syncFilterControls(Mode mode) {
        syncingFilter = true;
        try {
            filterMode = mode;
            boolean filterable = mode != Mode.RUNS;
            stateFilter.setVisible(filterable);
            stateFilter.setManaged(filterable);
            mineToggle.setVisible(searchable(mode));
            mineToggle.setManaged(searchable(mode));
            if (filterable) {
                stateFilter.setValue(null); // the same value under another name (Open / Unread) is still relabelled
                stateFilter
                        .getItems()
                        .setAll(
                                switch (mode) {
                                    case PRS -> List.of(GitHubListQuery.State.values());
                                    case NOTIFICATIONS ->
                                        List.of(GitHubListQuery.State.OPEN, GitHubListQuery.State.ALL);
                                    case ISSUES, RUNS ->
                                        List.of(
                                                GitHubListQuery.State.OPEN,
                                                GitHubListQuery.State.CLOSED,
                                                GitHubListQuery.State.ALL);
                                });
                stateFilter.setValue(states.getOrDefault(mode, GitHubListQuery.State.OPEN));
            }
        } finally {
            syncingFilter = false;
        }
    }

    /** The state or "mine" was changed: a different list, so back to its first page. */
    private void filterChanged() {
        Mode mode = mode();
        limits.remove(mode);
        refetch(mode);
    }

    /** The "load more" row: the same list, one page longer; its first new row is selected on arrival. */
    private void loadMore(MoreRow row) {
        Mode mode = mode();
        limits.put(mode, limits.getOrDefault(mode, defaultLimit(mode)) + defaultLimit(mode));
        selectAfterLoad = row.shown();
        refetch(mode);
    }

    private void refetch(Mode mode) {
        beginLoading(mode);
        switch (mode) {
            case PRS -> actions.showPrs();
            case ISSUES -> actions.showIssues();
            case RUNS -> actions.showRuns();
            case NOTIFICATIONS -> actions.showNotifications();
        }
    }

    /** The empty-list text of {@code mode} under its current filter. */
    private String emptyText(Mode mode) {
        GitHubListQuery q = query(mode);
        if (mode == Mode.NOTIFICATIONS) {
            return forge.tr(
                    q.state() == GitHubListQuery.State.ALL
                            ? "notifications.panel.none"
                            : "notifications.panel.noUnread");
        }
        if (mode != Mode.RUNS
                && (q.state() != GitHubListQuery.State.OPEN
                        || q.mine()
                        || !q.search().isEmpty())) {
            return forge.tr("github.panel.noMatches");
        }
        return forge.tr(
                switch (mode) {
                    case PRS -> "github.panel.noPrs";
                    case ISSUES -> "github.panel.noIssues";
                    case RUNS -> "github.panel.noRuns";
                    case NOTIFICATIONS -> "notifications.panel.noUnread"; // answered above
                });
    }

    /** Says what the rows belong to; a part that is not known is left out, and the row with all of them. */
    public void setContext(Context now) {
        context = now == null ? Context.UNKNOWN : now;
        show(repository, context.repositoryText());
        repository.setDisable(context.url().isBlank()); // owner/name alone is nothing to open
        show(branch, context.branch());
        show(account, context.account());
        boolean any = repository.isVisible() || branch.isVisible() || account.isVisible();
        contextRow.setVisible(any);
        contextRow.setManaged(any);
    }

    private static void show(Labeled part, String text) {
        part.setText(text);
        part.setVisible(!text.isBlank());
        part.setManaged(!text.isBlank());
    }

    /** What the context row shows. For tests. */
    Context context() {
        return context;
    }

    /** The context row's texts, left to right, without the parts that are hidden. For tests. */
    List<String> contextTexts() {
        return contextRow.getChildren().stream()
                .filter(Node::isVisible)
                .map(n -> ((Labeled) n).getText())
                .toList();
    }

    /**
     * Shows or hides the toolbar's activity indicator. HOOK for the "gh calls in flight" signal of
     * {@code GitHubService}: the panel only draws it; whoever knows that gh is running calls this.
     */
    public void setBusy(boolean running) {
        busy.setVisible(running);
        busy.setManaged(running);
    }

    // --- palette commands on the selected row ----------------------------------------------------

    /** Whether {@code action} can run on the selected row; {@code windowOpen} is the tool window's state. */
    public RowAnswer rowAnswer(RowAction action, boolean windowOpen) {
        return decide(action, windowOpen, list.getSelectionModel().getSelectedItem());
    }

    /** Runs {@code action} on the selected row, when {@link #rowAnswer} allows it. */
    public void perform(RowAction action) {
        Object sel = list.getSelectionModel().getSelectedItem();
        if (decide(action, true, sel) != RowAnswer.RUN) {
            return;
        }
        if (action == RowAction.COPY_URL) {
            actions.copyUrl(urlOf(sel));
        } else if (action == RowAction.OPEN_URL) {
            actions.openUrl(urlOf(sel));
            if (sel instanceof Notification n && n.unread()) {
                actions.notificationOpened(n.id());
            }
        } else if (action == RowAction.MARK_READ && sel instanceof Notification n) {
            actions.markNotificationRead(n.id());
        } else if (sel instanceof PullRequest pr) {
            if (action == RowAction.CHECKOUT_PR) {
                actions.checkoutPr(pr.number());
            } else if (action == RowAction.REVIEW_PR) {
                actions.reviewPr(pr.number());
            }
        } else if (sel instanceof WorkflowRun run) {
            switch (action) {
                case RERUN -> actions.rerunRun(run.databaseId(), false);
                case RERUN_FAILED -> actions.rerunRun(run.databaseId(), true);
                case CANCEL -> actions.cancelRun(run.databaseId());
                case VIEW_LOG -> actions.viewRunLog(run.databaseId(), run.workflowName());
                case JOBS -> actions.showRunJobs(run.databaseId(), run.workflowName());
                case ARTIFACTS -> actions.downloadRunArtifacts(run.databaseId(), run.workflowName());
                case COPY_URL, OPEN_URL, CHECKOUT_PR, REVIEW_PR, MARK_READ -> {}
            }
        }
    }

    /**
     * Open on GitHub / Copy URL of the repository the window shows ({@code github.openRepository},
     * {@code github.copyRepositoryUrl}), as its link and the link's menu do; false when it shows none.
     */
    boolean repositoryAction(boolean open) {
        String url = context.url();
        if (url == null || url.isBlank()) {
            return false;
        }
        if (open) {
            actions.openUrl(url);
        } else {
            actions.copyUrl(url);
        }
        return true;
    }

    /** Types {@code text} into the filter box. For tests. */
    void typeFilter(String text) {
        filterField.setText(text);
    }

    /** Activates the selected row, as Enter does. For tests. */
    void activate() {
        activateSelected();
    }

    /** Selects the row at {@code index} of the visible list. For tests. */
    void selectRow(int index) {
        list.getSelectionModel().clearAndSelect(index);
    }

    /** The visible rows. For tests. */
    List<Object> rows() {
        return List.copyOf(list.getItems());
    }

    // --- times -----------------------------------------------------------------------------------

    /**
     * {@code gh}'s ISO-8601 UTC timestamp as "3 days ago · 4 Oct 2026, 09:15" — relative, then the local date
     * and time — instead of the raw {@code 2026-10-04T07:15:00Z}. An unparsable value is returned as it is.
     */
    static String when(String iso, Instant now, ZoneId zone, Locale locale) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            Instant at = Instant.parse(iso.strip());
            String local = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(locale)
                    .withZone(zone)
                    .format(at);
            return GitBlameCoordinator.relativeTimeLabel(at.getEpochSecond(), now.getEpochSecond()) + " · " + local;
        } catch (RuntimeException notATimestamp) {
            return iso;
        }
    }

    private static String when(String iso) {
        return when(iso, Instant.now(), ZoneId.systemDefault(), Locale.getDefault(Locale.Category.FORMAT));
    }

    /**
     * Emacs-style {@code n}/{@code p} (bare, and with Control) move the selection — the list holds no text
     * input, so the bare letters are free. Arrow keys keep working via the ListView's own behavior.
     */
    private static void installListNav(ListView<?> list) {
        list.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.isAltDown() || e.isMetaDown() || e.isShiftDown()) {
                return;
            }
            int delta = switch (e.getCode()) {
                case N -> 1;
                case P -> -1;
                default -> 0;
            };
            if (delta == 0) {
                return;
            }
            int size = list.getItems().size();
            if (size > 0) {
                int i = Math.clamp(list.getSelectionModel().getSelectedIndex() + delta, 0, size - 1);
                list.getSelectionModel().clearAndSelect(i);
                list.scrollTo(i);
            }
            e.consume();
        });
    }

    private static Button iconButton(Node icon, String tip, Runnable action) {
        return Icons.toolbarButton(icon, tip, action, "flat", "git-toolbar-button"); // tooltip + accessible name
    }

    /** A toolbar button that runs {@code commandId}: named after the command, with its live chord. */
    private static Button commandButton(Node icon, String commandId, Runnable action) {
        return CommandTips.name(iconButton(icon, CommandTips.title(commandId), action), commandId);
    }

    /** Fetches the shown segment's list again (the refresh button, {@code github.refreshList}). */
    void refreshList() {
        actions.refresh();
    }

    /** The forge's mark: on the repository link and the rows' "Open on …". */
    private Node forgeIcon() {
        return forge == Forge.GITLAB ? Icons.gitlab() : Icons.github();
    }

    private VBox buildLoading() {
        ProgressIndicator spinner = new ProgressIndicator();
        UiZoom.prefSize(spinner, 28, 28);
        UiZoom.maxSize(spinner, 28, 28);
        Label label = new Label(forge.tr("github.panel.loading"));
        label.getStyleClass().add("tool-window-placeholder");
        VBox box = UiZoom.spacing(new VBox(spinner, label), 8);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    /**
     * Switches segments: selects the toggle, resets the empty-list text, and drops any filter — a query
     * typed against pull requests is meaningless for runs, and leaving it applied would silently hide the
     * rows that just arrived.
     */
    private void selectSegment(Mode mode) {
        switch (mode) {
            case PRS -> prsToggle.setSelected(true);
            case ISSUES -> issuesToggle.setSelected(true);
            case RUNS -> runsToggle.setSelected(true);
            case NOTIFICATIONS -> notificationsToggle.setSelected(true);
        }
        syncFilterControls(mode);
        serverSearch = ""; // a search of the previous segment's items is no search of these
        placeholder.setText(emptyText(mode));
        filterField.clear(); // also resets the predicate, via the text listener
        beginLoading(mode);
    }

    /**
     * Clears the stale list and shows a spinner while {@code gh} runs — a {@code gh pr list} round-trip takes
     * seconds, and leaving the previous segment's rows on screen reads as a frozen window. Keeps the filter:
     * a plain refresh re-fetches what the user is already looking at.
     */
    private void beginLoading(Mode mode) {
        requested = mode;
        allItems.clear();
        list.setPlaceholder(loading);
    }

    /** Applies a fetch result only when its segment is still the one the user wants. */
    private boolean accept(Mode mode) {
        if (requested != mode) {
            return false;
        }
        list.setPlaceholder(placeholder);
        return true;
    }

    /** Which segment is showing — the controller re-fetches that one on refresh. */
    public Mode mode() {
        if (issuesToggle.isSelected()) {
            return Mode.ISSUES;
        }
        if (notificationsToggle.isSelected()) {
            return Mode.NOTIFICATIONS;
        }
        return runsToggle.isSelected() ? Mode.RUNS : Mode.PRS;
    }

    /** Selects the Runs segment (used by the {@code github.showRuns} command). */
    public void selectRuns() {
        selectSegment(Mode.RUNS);
    }

    /** Selects {@code mode}'s segment (the {@code github.showPrs} / {@code showIssues} / {@code showRuns} commands). */
    public void select(Mode mode) {
        selectSegment(mode);
    }

    /** Shows the spinner for the segment currently selected — used by a refresh that isn't a segment switch. */
    public void showLoading() {
        beginLoading(mode());
    }

    /**
     * Ends the loading state of {@code mode}'s fetch with {@code message} in place of the rows — a failed
     * {@code gh} call must not read as "no open pull requests", nor leave the spinner up forever.
     */
    public void showError(Mode mode, String message) {
        if (!accept(mode)) {
            return;
        }
        allItems.clear();
        placeholder.setText(message);
    }

    /** The text shown in place of the rows (the empty-list note, or a failure message). For tests. */
    @Nullable
    String placeholderText() {
        return list.getPlaceholder() == placeholder ? placeholder.getText() : null;
    }

    /** Replaces the list with pull requests. */
    public void setPrs(List<PullRequest> prs) {
        setPrs(prs, false);
    }

    /** Replaces the list with pull requests; {@code more} adds the "load more" row. */
    public void setPrs(List<PullRequest> prs, boolean more) {
        if (accept(Mode.PRS)) {
            prsToggle.setSelected(true);
            setRows(Mode.PRS, prs, more);
        }
    }

    /** Replaces the list with issues. */
    public void setIssues(List<Issue> issues) {
        setIssues(issues, false);
    }

    /** Replaces the list with issues; {@code more} adds the "load more" row. */
    public void setIssues(List<Issue> issues, boolean more) {
        if (accept(Mode.ISSUES)) {
            issuesToggle.setSelected(true);
            setRows(Mode.ISSUES, issues, more);
        }
    }

    /** Replaces the list with workflow runs. */
    public void setRuns(List<WorkflowRun> runs) {
        setRuns(runs, false);
    }

    /** Replaces the list with workflow runs; {@code more} adds the "load more" row. */
    public void setRuns(List<WorkflowRun> runs, boolean more) {
        if (accept(Mode.RUNS)) {
            runsToggle.setSelected(true);
            setRows(Mode.RUNS, runs, more);
        }
    }

    /** Replaces the list with the repository's notifications; {@code more} adds the "load more" row. */
    public void setNotifications(List<Notification> notifications, boolean more) {
        if (accept(Mode.NOTIFICATIONS)) {
            notificationsToggle.setSelected(true);
            setRows(Mode.NOTIFICATIONS, notifications, more);
        }
    }

    /**
     * Shows notification thread {@code threadId} read, once GitHub has marked it so. The row stays where it is,
     * selected if it was, until the list is fetched again: a row that vanished under the caret would be a surprise.
     */
    public void notificationRead(String threadId) {
        for (int i = 0; i < allItems.size(); i++) {
            if (allItems.get(i) instanceof Notification n && n.id().equals(threadId) && n.unread()) {
                Object selected = list.getSelectionModel().getSelectedItem();
                Notification read = n.read();
                allItems.set(i, read);
                if (selected == n) {
                    list.getSelectionModel().select(read);
                }
                return;
            }
        }
    }

    private void setRows(Mode mode, List<?> rows, boolean more) {
        placeholder.setText(emptyText(mode)); // may still hold an earlier failure's message
        List<Object> all = new ArrayList<>(rows);
        if (more) {
            all.add(new MoreRow(rows.size()));
        }
        allItems.setAll(all);
        if (serverSearch.isEmpty()) {
            offerSearch(
                    filterField.getText() == null ? "" : filterField.getText().strip());
        }
        int select = selectAfterLoad;
        selectAfterLoad = -1;
        if (select >= 0 && select < list.getItems().size()) {
            list.getSelectionModel().clearAndSelect(select);
            list.scrollTo(Math.max(0, select - 1));
        }
    }

    private void activateSelected() {
        Object sel = list.getSelectionModel().getSelectedItem();
        if (sel instanceof MoreRow more) {
            loadMore(more);
        } else if (sel instanceof SearchRow row) {
            search(row);
        } else if (sel instanceof PullRequest pr) {
            actions.reviewPr(pr.number());
        } else if (sel instanceof Issue issue) {
            actions.openUrl(issue.url());
        } else if (sel instanceof WorkflowRun run) {
            // The failure log is the whole point for a failed run; anything else has nothing local to show.
            if (run.state().failed()) {
                actions.viewRunLog(run.databaseId(), run.workflowName());
            } else {
                actions.openUrl(run.url());
            }
        } else if (sel instanceof Notification n) {
            openNotification(n);
        }
    }

    /**
     * Opens what a notification is about: a pull request as its row in Pull Requests does (its review tab), anything
     * else on GitHub (an issue, as its row in Issues does). Opening it marks it read on GitHub.
     */
    private void openNotification(Notification n) {
        int number = n.number();
        if (n.isPullRequest() && number > 0) {
            actions.reviewPr(number);
        } else {
            actions.openUrl(n.htmlUrl());
        }
        if (n.unread()) {
            actions.notificationOpened(n.id());
        }
    }

    /**
     * Opens with focus in the filter field — the same flow as the Project / Structure / Bookmarks / Notes
     * windows — with row 0 pre-selected so {@code C-n}/Down/Enter act on something straight away.
     */
    @Override
    public void focusFirstItem() {
        if (!list.getItems().isEmpty() && list.getSelectionModel().isEmpty()) {
            list.getSelectionModel().select(0);
            list.scrollTo(0);
        }
        filterField.requestFocus();
    }

    /**
     * One pull request, issue or workflow run, on one line: a key column (number / workflow), then the title,
     * which takes the remaining width and ellipsizes. An {@code HBox} of labels: the {@code TextFlow} these
     * rows used could not ellipsize and made the list as wide as its longest title. {@code prefWidth 0} makes
     * the list size the cell to its viewport. The one-line row height is CSS
     * ({@code .git-log-panel .git-tree .list-cell}).
     */
    private final class ItemCell extends ListCell<Object> {
        ItemCell() {
            setPrefWidth(0);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        }

        /** {@code lead…} at their natural width, then {@code title} growing and ellipsizing. */
        private void setRow(Label title, Label... lead) {
            title.getStyleClass().add("git-log-subject");
            title.setMinWidth(0);
            title.setPrefWidth(0);
            title.setMaxWidth(Double.MAX_VALUE);
            title.setTextOverrun(OverrunStyle.ELLIPSIS);
            HBox.setHgrow(title, Priority.ALWAYS);
            HBox row = UiZoom.spacing(new HBox(), 8);
            row.setAlignment(Pos.CENTER_LEFT);
            for (Label l : lead) {
                l.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(l);
            }
            row.getChildren().add(title);
            setGraphic(row);
        }

        @Override
        protected void updateItem(Object item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setTooltip(null);
                setContextMenu(null);
                return;
            }
            setText(null);
            setTooltip(null);
            setContextMenu(null);
            if (item instanceof MoreRow more) {
                Label text = new Label(forge.tr("github.panel.more", more.shown()));
                text.getStyleClass().add("github-more-row");
                text.setMaxWidth(Double.MAX_VALUE);
                text.setOnMouseClicked(e -> loadMore(more)); // one click, like the link it reads as
                setGraphic(text);
            } else if (item instanceof SearchRow row) {
                int number = GitHubListQuery.itemNumber(row.text());
                Label text = new Label(
                        number > 0 && mode() == Mode.PRS
                                ? forge.tr("github.panel.openNumber", number)
                                : forge.tr("github.panel.search", row.text()));
                text.getStyleClass().add("github-more-row");
                text.setMaxWidth(Double.MAX_VALUE);
                text.setOnMouseClicked(e -> search(row));
                setGraphic(text);
            } else if (item instanceof PullRequest pr) {
                renderPr(pr);
            } else if (item instanceof Issue issue) {
                renderIssue(issue);
            } else if (item instanceof WorkflowRun run) {
                renderRun(run);
            } else if (item instanceof Notification n) {
                renderNotification(n);
            }
        }

        /**
         * A notification: its unread mark, its kind, its title, then why it was sent and how long ago — those two on
         * the right, at their own width, as the title ellipsizes.
         */
        private void renderNotification(Notification n) {
            Label mark = new Label(n.unread() ? "●" : " ");
            mark.getStyleClass().add("github-unread");
            mark.setAccessibleText(n.unread() ? forge.tr("notifications.panel.unread") : "");
            Label kind = new Label(typeWord(n.type()));
            kind.getStyleClass().add("git-log-hash");
            String ago = relative(n.updatedAt());
            Label meta = new Label(ago.isEmpty() ? reasonWord(n.reason()) : reasonWord(n.reason()) + " · " + ago);
            meta.getStyleClass().add("github-notification-meta");
            meta.setMinWidth(Region.USE_PREF_SIZE);
            Label title = new Label(n.title());
            if (n.unread()) {
                title.getStyleClass().add("github-unread-title");
            }
            setRow(title, mark, kind);
            ((HBox) getGraphic()).getChildren().add(meta);
            setTooltip(ControlNames.tooltip(n.title() + "\n" + reasonWord(n.reason()) + " · " + when(n.updatedAt())));

            List<MenuItem> items = new ArrayList<>();
            if (n.unread()) {
                items.add(item(
                        forge.tr("notifications.menu.markRead"),
                        Icons.check(),
                        () -> actions.markNotificationRead(n.id()),
                        forge.cmd("markNotificationRead")));
            }
            items.add(item(
                    forge.tr("github.panel.menu.open"),
                    forgeIcon(),
                    () -> {
                        actions.openUrl(n.htmlUrl());
                        if (n.unread()) {
                            actions.notificationOpened(n.id());
                        }
                    },
                    forge.cmd("openSelected")));
            items.add(item(
                    forge.tr("github.panel.menu.copyUrl"),
                    Icons.copy(),
                    () -> actions.copyUrl(n.htmlUrl()),
                    forge.cmd("copyUrl")));
            setContextMenu(new ContextMenu(items.toArray(new MenuItem[0])));
        }

        private void renderRun(WorkflowRun run) {
            RunState state = run.state();
            Label glyph = new Label(state.glyph());
            glyph.getStyleClass().add(state.cssClass());
            Label workflow = new Label(run.workflowName());
            workflow.getStyleClass().add("git-log-hash"); // the "key" column, like #123 for a PR
            setRow(new Label(run.displayTitle()), glyph, workflow);
            setTooltip(ControlNames.tooltip(run.event() + " · " + run.headBranch() + "\n" + when(run.createdAt())));

            List<MenuItem> items = new ArrayList<>();
            if (state.failed()) {
                items.add(item(
                        forge.tr("github.panel.menu.viewLog"),
                        Icons.terminal(),
                        () -> actions.viewRunLog(run.databaseId(), run.workflowName()),
                        forge.cmd("viewSelectedRunLog")));
                items.add(item(
                        forge.tr("github.panel.menu.rerunFailed"),
                        Icons.refresh(),
                        () -> actions.rerunRun(run.databaseId(), true),
                        forge.cmd("rerunFailedJobs")));
            }
            if (actions.supportsRunJobs()) {
                items.add(item(
                        forge.tr("runJobs.menu.jobs"),
                        Icons.terminal(),
                        () -> actions.showRunJobs(run.databaseId(), run.workflowName()),
                        forge.cmd("showRunJobs")));
                items.add(item(
                        forge.tr("runJobs.menu.artifacts"),
                        Icons.arrowDown(),
                        () -> actions.downloadRunArtifacts(run.databaseId(), run.workflowName()),
                        forge.cmd("downloadRunArtifacts")));
            }
            // A run awaiting approval is approved on GitHub, not here: its page (Open, below) is its one action.
            if (!state.active() && !state.awaitingApproval()) {
                items.add(item(
                        forge.tr("github.panel.menu.rerun"),
                        Icons.refresh(),
                        () -> actions.rerunRun(run.databaseId(), false),
                        forge.cmd("rerunRun")));
            } else if (state.active()) {
                items.add(item(
                        forge.tr("github.panel.menu.cancel"),
                        Icons.stopSquare(),
                        () -> actions.cancelRun(run.databaseId()),
                        forge.cmd("cancelRun")));
            }
            items.add(item(
                    forge.tr("github.panel.menu.open"),
                    forgeIcon(),
                    () -> actions.openUrl(run.url()),
                    forge.cmd("openSelected")));
            items.add(item(
                    forge.tr("github.panel.menu.copyUrl"),
                    Icons.copy(),
                    () -> actions.copyUrl(run.url()),
                    forge.cmd("copyUrl")));
            setContextMenu(new ContextMenu(items.toArray(new MenuItem[0])));
        }

        private void renderPr(PullRequest pr) {
            Label number = new Label("#" + pr.number());
            number.getStyleClass().add("git-log-hash");
            String title = pr.draft() ? pr.title() + "  " + forge.tr("github.draft") : pr.title();
            // With a state filter other than "open" the rows are of mixed states: say which.
            String state = pr.state() == null ? "" : pr.state().toLowerCase(Locale.ROOT);
            if (!state.isEmpty() && !state.equals("open")) {
                title += "  [" + stateWord(state) + "]";
            }
            setRow(new Label(title), number);
            setTooltip(ControlNames.tooltip(pr.authorLogin() + " · " + pr.headRefName() + " → " + pr.baseRefName()
                    + "\n" + when(pr.updatedAt())));
            MenuItem checkout = item(
                    forge.tr("github.panel.menu.checkout"),
                    Icons.git(),
                    () -> actions.checkoutPr(pr.number()),
                    forge.cmd("checkoutSelectedPr"));
            MenuItem review = item(
                    forge.tr("github.panel.menu.review"),
                    Icons.diff(),
                    () -> actions.reviewPr(pr.number()),
                    forge.cmd("reviewSelectedPr"));
            MenuItem open = item(
                    forge.tr("github.panel.menu.open"),
                    forgeIcon(),
                    () -> actions.openUrl(pr.url()),
                    forge.cmd("openSelected"));
            MenuItem copy = item(
                    forge.tr("github.panel.menu.copyUrl"),
                    Icons.copy(),
                    () -> actions.copyUrl(pr.url()),
                    forge.cmd("copyUrl"));
            setContextMenu(new ContextMenu(checkout, review, open, copy));
        }

        private void renderIssue(Issue issue) {
            Label number = new Label("#" + issue.number());
            number.getStyleClass().add("git-log-hash");
            String labels = issue.labels().isEmpty() ? "" : "  [" + String.join(", ", issue.labels()) + "]";
            String state = issue.state() == null ? "" : issue.state().toLowerCase(Locale.ROOT);
            String closed = !state.isEmpty() && !state.equals("open") ? "  [" + stateWord(state) + "]" : "";
            setRow(new Label(issue.title() + labels + closed), number);
            setTooltip(ControlNames.tooltip(
                    issue.authorLogin() + " · " + stateWord(state) + "\n" + when(issue.updatedAt())));
            MenuItem open = item(
                    forge.tr("github.panel.menu.open"),
                    forgeIcon(),
                    () -> actions.openUrl(issue.url()),
                    forge.cmd("openSelected"));
            MenuItem copy = item(
                    forge.tr("github.panel.menu.copyUrl"),
                    Icons.copy(),
                    () -> actions.copyUrl(issue.url()),
                    forge.cmd("copyUrl"));
            setContextMenu(new ContextMenu(open, copy));
        }
    }

    /** GitHub's name for a notification's type or reason: a word, which a catalog key can be made from. */
    private static final java.util.regex.Pattern WORD = java.util.regex.Pattern.compile("\\w+");

    /**
     * A notification subject's type in words ({@code PullRequest} → "pull request"); a type GitHub adds later is shown
     * as GitHub writes it. The key is made from GitHub's own name for the type.
     */
    String typeWord(String type) {
        String key = "notifications.type." + type;
        return WORD.matcher(type).matches() && com.editora.i18n.Messages.has(key) ? forge.tr(key) : type;
    }

    /** Why a notification was sent, in words ({@code review_requested} → "review requested"); an unknown one as is. */
    String reasonWord(String reason) {
        String key = "notifications.reason." + reason;
        return WORD.matcher(reason).matches() && com.editora.i18n.Messages.has(key) ? forge.tr(key) : reason;
    }

    /** Whether the filter text {@code q} is in the words a notification's row shows for its type or reason. */
    private boolean wordsMatch(Notification n, String q) {
        String lower = q.toLowerCase(Locale.ROOT);
        return !lower.isEmpty()
                && (typeWord(n.type()).toLowerCase(Locale.ROOT).contains(lower)
                        || reasonWord(n.reason()).toLowerCase(Locale.ROOT).contains(lower));
    }

    /** {@code iso} as "3 days ago"; {@code ""} when it is no timestamp. */
    private static String relative(String iso) {
        try {
            long at = Instant.parse(iso.strip()).getEpochSecond();
            return GitBlameCoordinator.relativeTimeLabel(at, Instant.now().getEpochSecond());
        } catch (RuntimeException notATimestamp) {
            return "";
        }
    }

    /** The localized word for {@code gh}'s lower-cased item state; an unknown one is shown as it is. */
    private String stateWord(String state) {
        return switch (state) {
            case "open", "closed", "merged" -> forge.tr("github.panel.state." + state);
            default -> state;
        };
    }

    private static MenuItem item(String label, Node icon, Runnable run) {
        MenuItem m = new MenuItem(label);
        if (icon != null) {
            m.setGraphic(icon);
        }
        m.setOnAction(e -> run.run());
        return m;
    }

    /** A row that does what command {@code commandId} does: it shows that command's chord ({@link MenuChords}). */
    private static MenuItem item(String label, Node icon, Runnable run, String commandId) {
        return MenuChords.tag(item(label, icon, run), commandId);
    }
}
