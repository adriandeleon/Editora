package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.config.ReviewThread;
import com.editora.editops.LineEndings;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.perf.OffFx;
import com.editora.review.ReviewKeys;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Diff pane (docs/ade-side-panes.md, "The Diff pane"): what the shown chat changed, file by file and hunk by
 * hunk, with Keep and Undo on each hunk. Its scope switch is the IDE's review switch ({@link ReviewScopeBar}):
 *
 * <ul>
 *   <li><b>Last turn</b>: what the chat's last turn wrote that you have not kept yet (a box beside the switch picks an
 *       older turn; a turn summary's Review opens its turn).
 *   <li><b>Since review</b>: the same for every turn, from the chat's own change sets ({@link
 *       AgentChangeSets#sinceReview}). Keep takes the hunk into what you reviewed; Undo puts the file's lines back.
 *   <li><b>Uncommitted</b>: the chat's folder against its last commit.
 *   <li><b>Branch</b>: for a chat in a worktree of its own, the worktree against where its branch left its base
 *       ({@code git merge-base}), committed and uncommitted. In these two, Keep folds the hunk as kept (for this
 *       window); Undo puts the old lines back in the file.
 *   <li><b>One commit</b> ({@link #reviewCommit}, the PR pane's Enter on a commit, T10 of docs/ade-ide-tools.md): what
 *       that commit changed against its first parent. Read-only: no segment of the switch is lit, and Keep, Undo, Mark
 *       as reviewed and comments say they do not apply to a commit.
 * </ul>
 *
 * <p><b>Mark as reviewed</b> (R) marks a file with the fingerprint of its text as shown ({@link AdeReviewed}), kept in
 * the chat's {@code SessionRecord.reviewedFiles}: its hunks fold away in every scope until its text changes again.
 * <b>Send comments</b> (S) sends every open review comment on the chat's files to its agent as one prompt, grouped by
 * file and line ({@link AdeReviewComments}), through the composer's path, and marks them sent.
 *
 * <p>Undo goes through the chat's put-back ({@link AgentSession#putBack}): an open IDE buffer as one undoable edit, a
 * closed file with a Local History copy first, and only while the file is still as shown. It is offered back in the
 * echo area (CONF-01). Keys in the list: K keeps, U undoes, Alt+↓ / Alt+↑ go to the next / previous hunk, Alt+Shift+↓ /
 * Alt+Shift+↑ to the next / previous file, F lists the files to go to one ({@link #goToFile}), ← folds the file's
 * hunks under its head and → shows them again ({@link #setCollapsed}), Enter opens the line in the IDE.
 *
 * <p>The pane works only while it shows ({@link AdePanes}): hidden, it is attached to no transcript and reads nothing.
 * Shown, it reads again a moment after the chat's turn or tool calls change something, off the FX thread, and drops a
 * reading a newer one replaced (PERF-03). FX thread.
 */
final class AdeDiffPane implements AdePane, TranscriptView {

    /**
     * The chords the hunk list keeps from the keymap ({@link KeyDispatcher#CLAIMED_KEYS}): next and previous hunk, next
     * and previous file.
     */
    static final Set<String> CLAIMED_KEYS = Set.of("M-down", "M-up", "M-S-down", "M-S-up");

    /** What the pane needs from the window. */
    interface Host {
        /** Opens {@code file} in the IDE at {@code line} (1-based). */
        void openInIde(Path file, int line);

        /** The changes of the working tree at {@code folder} against {@code base}, on the FX thread. */
        void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done);

        /**
         * What commit {@code hash} of the repository at {@code folder} changed against its first parent (review mode's
         * One commit scope, T10 of docs/ade-ide-tools.md), on the FX thread. None by default.
         */
        default void commitChanges(Path folder, String hash, Consumer<GitChanges.Result> done) {
            done.accept(GitChanges.Result.UNAVAILABLE);
        }

        /**
         * What differs under {@code folder} between trees {@code from} and {@code to}, empty for the files now (C10), on
         * the FX thread; {@link AdeTimelineTrees#GONE} as the error for one Git no longer has. None by default.
         */
        default void treeChanges(Path folder, String from, String to, Consumer<GitChanges.Result> done) {
            done.accept(GitChanges.Result.UNAVAILABLE);
        }

        /** The window's echo area. */
        AdeWindow.Echo echo();

        /** Changes the chat {@code recordId} in the session catalog, in order with the window's other changes. */
        default void update(String recordId, UnaryOperator<SessionRecord> change) {}

        /**
         * Hands {@code done}, on the FX thread, the repository that holds {@code folder} and its review threads as the
         * IDE keeps them; a null root and no threads when the folder is in no repository.
         */
        default void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
            done.accept(null, List.of());
        }

        /**
         * Sends {@code prompt} to the chat shown, as the composer's Send does (it shows in the transcript). False when
         * it was not sent, and the window has said why.
         */
        default boolean send(String prompt) {
            return false;
        }

        /**
         * What the panes of this window keep about the chats they show, shared by the Diff pane and review mode (P8): a
         * comment sent or a file marked in one is so in the other. Asked once, as a pane is made; a new one by default.
         */
        default Memory memory() {
            return new Memory();
        }

        /** Opens review mode on the chat shown (P8): the Diff pane's Open review. Nothing by default. */
        default void openReview() {}

        /**
         * Adds a review comment of yours, {@code body}, on line {@code line} (1-based) of {@code file}, to the IDE's
         * review threads of the repository that holds {@code folder} (P8, review mode's line comments). {@code done}
         * gets null once it is stored, else why not; on the FX thread.
         */
        default void addComment(Path folder, Path file, int line, String body, Consumer<@Nullable String> done) {
            done.accept(tr("ade.review.comment.noStore"));
        }

        /**
         * Stores an AI review's {@code findings} in {@code folder} as review threads of agent {@code agent}
         * (docs/ade-side-panes.md, "AI review"); {@code done} hears what was stored, on the FX thread. Stores nothing
         * by default.
         */
        default void addFindings(
                Path folder,
                List<com.editora.review.AiReview.Finding> findings,
                String agent,
                Consumer<AdeAiReview.Stored> done) {
            done.accept(AdeAiReview.Stored.failed(tr("ade.review.comment.noStore")));
        }

        /**
         * Dismisses review thread {@code threadId} of the repository that holds {@code folder}: a finding not acted on,
         * which a review does not raise again. {@code done} gets null once it is stored, else why not; FX thread.
         */
        default void dismissThread(Path folder, String threadId, Consumer<@Nullable String> done) {
            done.accept(tr("ade.review.comment.noStore"));
        }

        /** The window's overlay layer, where Go to File's list shows ({@link #goToFile}); null: no list. */
        default @Nullable OverlayHost overlayHost() {
            return null;
        }

        /** Local History for a file's History (T3 of docs/ade-ide-tools.md); none by default. */
        default AdeFileHistory.Store fileHistory() {
            return AdeFileHistory.Store.NONE;
        }

        /**
         * {@code note} goes with the next prompt of the chat {@code session} runs, after a file's History restored a
         * file (decision D3 of docs/ade-ide-tools.md). Nothing by default.
         */
        default void tellAgent(AgentSession session, String note) {}

        /** The turn checkpoints of the chat {@code session} runs (H4), for a file's History; null when none. */
        default @Nullable AdeTurnCheckpoints checkpoints(AgentSession session) {
            return null;
        }
    }

    /**
     * What the Diff pane and review mode of one window keep about the chats they show (P8): the branch hunks folded as
     * kept, the reviewed marks each chat's record seeded, and the review comments sent, by id with the
     * {@code updatedAt} they were sent at. One per window, so the two agree. FX thread.
     */
    static final class Memory {
        final Map<String, Set<String>> keptBranch = new HashMap<>();
        final Map<String, Map<String, String>> reviewed = new HashMap<>();
        final Map<String, Long> sent = new HashMap<>();
        /** The AI reviews running, by chat: one window's, so a review goes on while another chat shows. */
        final AdeAiReview aiReviews = new AdeAiReview();
    }

    /** Command ids of the pane's actions; titles are {@code command.<id>}. Each acts on the pane while it shows. */
    static final String KEEP_HUNK = "ade.diff.keepHunk";

    static final String UNDO_HUNK = "ade.diff.undoHunk";
    static final String NEXT_HUNK = "ade.diff.nextHunk";
    static final String PREVIOUS_HUNK = "ade.diff.previousHunk";
    static final String OPEN_IN_IDE = "ade.diff.openInIde";
    static final String REFRESH = "ade.diff.refresh";
    static final String MARK_REVIEWED = "ade.diff.markReviewed";
    static final String SEND_COMMENTS = "ade.diff.sendComments";
    /** AI Review (docs/ade-side-panes.md, "AI review"): a reviewing agent over the chat's changes; again, Stop. */
    static final String AI_REVIEW = "ade.diff.aiReview";
    /**
     * Keeps every file's changes listed (ADE UI/UX review 2026-12-11, W23): each agent file's hunks taken into what
     * you reviewed, each branch hunk folded as kept.
     */
    static final String KEEP_ALL = "ade.diff.keepAll";
    /** Marks every file listed as reviewed (P8: review mode's Mark all reviewed). */
    static final String MARK_ALL_REVIEWED = "ade.diff.markAllReviewed";
    /** Comments on the selected hunk's first changed line (P8: review mode's line comments; C in its list). */
    static final String COMMENT = "ade.diff.comment";
    /** Lists the files of the diff to go to one (F in the list): a long diff was only scrolled through. */
    static final String GO_TO_FILE = "ade.diff.goToFile";

    /** Opens the selected file's History (H in the list, T3 of docs/ade-ide-tools.md): its versions by turn. */
    static final String FILE_HISTORY = "ade.diff.fileHistory";

    static final String NEXT_FILE = "ade.diff.nextFile";
    /** Folds the selected file's hunks under its head, or shows them again (← and → in the list). */
    static final String TOGGLE_FILE = "ade.diff.toggleFile";

    static final String COLLAPSE_ALL = "ade.diff.collapseAll";
    static final String EXPAND_ALL = "ade.diff.expandAll";
    static final String PREVIOUS_FILE = "ade.diff.previousFile";

    /** The row buttons' tooltips, by their text key, shared by every row (FX thread). */
    private final Map<String, javafx.scene.control.Tooltip> keyTips = new HashMap<>();

    /** Where the pane reads files and works out hunks, off the FX thread. */
    static final String READ_SITE = "AdeDiffPane.read";

    /** How long after the last change of the chat the pane reads again. */
    static final Duration SETTLE = Duration.millis(400);

    /** The most lines one hunk's row shows; the rest is counted. */
    static final int MAX_HUNK_LINES = 120;

    /** The most hunks the pane lists; the rest is counted. */
    static final int MAX_HUNKS = 500;

    /** The largest file whose text is read for its fingerprint; a larger one is known by its size and time. */
    static final long MAX_FINGERPRINT_BYTES = 16L * 1024 * 1024;

    /** What the pane compares. */
    enum Kind {
        /** Every turn's changes not kept yet (Since review). */
        AGENT,
        /** One turn's (Last turn, or an older one). */
        TURN,
        /** The folder against its last commit. */
        UNCOMMITTED,
        /** A worktree against where its branch left its base. */
        BRANCH,
        /** One commit against its first parent (T10): read-only, and on no segment of the switch. */
        COMMIT,
        /** Two points of an objective's timeline, or one and the files now (C10): read-only, as a commit is. */
        COMPARE;

        /** The segment of the switch that shows it. */
        ReviewScope segment() {
            return switch (this) {
                case AGENT -> ReviewScope.SINCE_REVIEW;
                case TURN -> ReviewScope.LAST_TURN;
                case UNCOMMITTED -> ReviewScope.UNCOMMITTED;
                case BRANCH, COMMIT, COMPARE -> ReviewScope.BRANCH; // choose() lights no segment for a read-only one
            };
        }

        /** Whether it compares with Git (Keep folds a hunk) rather than with the agent's change sets. */
        boolean git() {
            return this == UNCOMMITTED || this == BRANCH;
        }

        /** Whether it is only read: nothing to keep, undo, mark or comment on. */
        boolean readOnly() {
            return this == COMMIT || this == COMPARE;
        }
    }

    /**
     * One scope: all agent changes, one turn's ({@code turn}), the uncommitted changes, the branch, one commit
     * ({@code commit}, a full hash, in the repository at {@code folder}), or tree {@code commit} there against tree
     * {@code to}, empty for the files now.
     */
    record Scope(
            Kind kind,
            int turn,
            String label,
            String commit,
            @Nullable Path folder,
            String to) {
        Scope(Kind kind, int turn, String label) {
            this(kind, turn, label, "", null, "");
        }
    }

    /** A row of the list. */
    sealed interface Row permits FileRow, HunkRow, NoteRow {}

    /**
     * A file's head: its name, what changed in it, and which turns wrote it (agent changes); {@code key} names it in
     * the reviewed marks, {@code fingerprint} is its text's as listed, {@code reviewed} whether it is marked with it.
     */
    record FileRow(
            Path file,
            String name,
            int added,
            int removed,
            String detail,
            String key,
            String fingerprint,
            boolean reviewed)
            implements Row {}

    /** A hunk of {@code file}; {@code git} for the Git scopes; {@code kept}: folded as kept. */
    record HunkRow(Path file, AdeHunks.Hunk hunk, boolean git, boolean kept) implements Row {}

    /**
     * A line of text: why there is nothing, or how much was left out; {@code file}: the file it is said of (it folds
     * with the file's hunks), null for the list's own.
     */
    record NoteRow(String text, @Nullable Path file) implements Row {
        NoteRow(String text) {
            this(text, null);
        }
    }

    /**
     * A file's size and time on disk as a reading found them; {@code settled}: changed long enough before that
     * reading for the pair to tell a later change (a file written again within the clock's resolution can keep both,
     * which Git calls "racy").
     */
    record Stamp(long size, long modified, boolean settled) {
        /** How long before a reading a file's last change must be for its size and time to be trusted. */
        static final long RACY_MILLIS = 2_000;

        /** {@code file}'s stamp now; null when it is not a regular file or cannot be read. Off the FX thread. */
        static @Nullable Stamp of(Path file) {
            try {
                BasicFileAttributes a = Files.readAttributes(file, BasicFileAttributes.class);
                if (!a.isRegularFile()) {
                    return null;
                }
                long modified = a.lastModifiedTime().toMillis();
                return new Stamp(a.size(), modified, System.currentTimeMillis() - modified > RACY_MILLIS);
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }

        /** Whether {@code now}, read later, says the file is as it was when this one was read. */
        boolean same(@Nullable Stamp now) {
            return settled && now != null && now.size == size && now.modified == modified;
        }
    }

    /** What an agent-changes reading worked out for a file: compared with {@code base}, as the file stood at {@code stamp}. */
    record AgentRead(@Nullable String base, Stamp stamp, String fingerprint, List<AdeHunks.Hunk> hunks) {}

    /** What a Git-scope reading worked out for a file: its fingerprint, as the file stood at {@code stamp}. */
    record GitRead(Stamp stamp, String fingerprint) {}

    /**
     * What the readings of one chat kept of its files: a file no window has open whose size and time are as they were
     * is not read or diffed again (ADE review 2026-12-10, W12: every settle re-read and re-diffed every changed file,
     * each through an FX round trip, up to 500 of them). {@code reads} counts the files read.
     */
    record Reads(Map<Path, AgentRead> agent, Map<Path, GitRead> git, AtomicInteger reads) {
        Reads() {
            this(new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new AtomicInteger());
        }
    }

    private final Host host;
    private final VBox root;
    private final ReviewScopeBar bar;
    /** Which turn the Last turn scope shows; there only when the chat has more than one. */
    private final ComboBox<Scope> turnBox = new ComboBox<>();
    /** Which commit the One commit scope shows (T10): its short hash and subject; hidden in the other scopes. */
    private final Label commitLine = new Label();

    private final Button send = new Button();
    /** AI Review, or Stop while the chat's review runs. */
    private final Button reviewButton = new Button();
    /** Shown while the chat's AI review runs: a spinner, what it does, and Stop. */
    private final HBox reviewBar;

    private final Label reviewStatus = new Label();
    /** The window's AI reviews ({@link Memory#aiReviews}). */
    private final AdeAiReview aiReviews;
    /** What the AI reviews call as one starts, says what it does, or ends: held here, as they hold it weakly. */
    private final Runnable reviewListener = this::showReview;
    /** Go to File: the files of the diff, to go to one ({@link #goToFile}); shown while the diff lists two or more. */
    private final Button filesButton = new Button();
    /** Go to File's list while it shows (tests read it); null before. */
    @Nullable
    QuickOpen<FileRow> filePicker;
    /** The turn box, the summary, Send and Refresh: shown with the scope switch only while a chat is followed. */
    private final HBox tools;

    private final Label summary = new Label();
    private final ListView<Row> list = new ListView<>();
    /**
     * Every row of the reading, the hunks of folded files included: what Keep, Undo, the marks and the summary act on.
     * The list shows {@link #shown}, these less the folded files' hunks and notes.
     */
    private final javafx.collections.ObservableList<Row> all = javafx.collections.FXCollections.observableArrayList();

    private final javafx.collections.transformation.FilteredList<Row> shown =
            new javafx.collections.transformation.FilteredList<>(all);
    /** The files whose hunks are folded under their head, for the chat shown (cleared for another chat). */
    private final Set<Path> collapsed = new HashSet<>();
    /** Collapse All, or Expand All once every file is folded; shown with Go to File. */
    private final Button foldAll = new Button();

    private final Label placeholder = new Label();
    private final PauseTransition settle = new PauseTransition(SETTLE);
    /**
     * Whether a reading is under way: from a turn's end (or a Git scope's reading) until the rows show. The stripe
     * badges it (TABS-22), and an empty list says it is reading instead of the last reading's "no change" (M6 Windows
     * smoke W3, where a reading took seconds after the turn's change card).
     */
    private final BooleanProperty reading = new SimpleBooleanProperty(this, "reading");

    private @Nullable Context chat;
    private @Nullable Scope current;
    /** Set while {@link #choose} sets the turn box, whose listener then does nothing. */
    private boolean choosing;

    private @Nullable TranscriptModel model;
    private boolean replaying;
    /** Bumped by every reading and every change of chat: an older reading's answer is dropped (PERF-03). */
    private long generation;
    /** How many readings ran (tests: a hidden pane reads nothing). */
    private int readings;
    /**
     * Git hunks you kept, by chat (record id), by {@link #key}. In memory: a fold, not a Git change. The window's
     * {@link Memory}, shared with review mode.
     */
    private final Map<String, Set<String>> keptBranch;

    /** The files marked as reviewed, by chat ({@link #chatKey}): seeded from its record, written back through it. */
    private final Map<String, Map<String, String>> reviewed;

    /** The review threads sent to an agent from this window, by id, with the {@code updatedAt} they were sent at. */
    private final Map<String, Long> sent;

    /** How many review comments wait to be sent for the chat shown (the Send button's count). */
    private int waitingComments;

    /** {@link #waitingComments}, for review mode's "Send N comments to the agent" (P8). */
    private final javafx.beans.property.ReadOnlyIntegerWrapper waiting =
            new javafx.beans.property.ReadOnlyIntegerWrapper(this, "waiting");

    /** What the readings of the chat shown kept of its files; a new one for each chat. */
    private Reads reads = new Reads();

    /**
     * Whether this is review mode's pane (P8): wide, with line numbers, line comments (a double-click on a line, C on a
     * hunk) and the open review threads shown under their lines. The Diff pane is not: it stays the quick glance.
     */
    private final boolean wide;

    /** The open review threads on the chat's files, by file, for the lines they sit under. */
    private Map<Path, List<ReviewThread>> threadsByFile = Map.of();

    /** Where a comment is being written (wide only): the file and its 1-based line; null for none. */
    private @Nullable Path commentFile;

    private int commentLine;
    /** The comment being written: one field, moved under its line by the cell that shows that line. */
    private @Nullable VBox commentEditor;

    private javafx.scene.control.@Nullable TextArea commentText;
    private final Label commentWhere = new Label();
    /** Runs on each of the chat's turns starting or ending (review mode's actions follow). */
    private Runnable onTurn = () -> {};

    /** The Diff pane's Open review (P8): review mode on the chat shown. Not in review mode's own pane (tests). */
    private final Button openReview = new Button();

    /** A file's History (T3), shown in the list's place while open. */
    private final AdeFileHistoryPanel history;

    /** The files the shown chat's turns changed, as its rewind book knows them: their rows get History. */
    private Set<Path> historied = Set.of();

    AdeDiffPane(Host host) {
        this(host, false);
    }

    /** A pane over {@code host}; {@code wide}: review mode's (P8). */
    AdeDiffPane(Host host, boolean wide) {
        this.host = host;
        this.wide = wide;
        Memory memory = host.memory();
        this.keptBranch = memory.keptBranch;
        this.reviewed = memory.reviewed;
        this.sent = memory.sent;
        this.aiReviews = memory.aiReviews;
        bar = new ReviewScopeBar(null, this::pick);
        turnBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(@Nullable Scope s) {
                return s == null ? "" : s.label();
            }

            @Override
            public @Nullable Scope fromString(String text) {
                return null;
            }
        });
        turnBox.setAccessibleText(tr("ade.diff.turnPick"));
        turnBox.valueProperty().addListener((o, was, now) -> {
            if (!choosing && now != null && !Objects.equals(was, now)) {
                choose(now);
            }
        });
        send.getStyleClass().addAll("flat", "small", "ade-diff-send");
        send.setFocusTraversable(false); // S in the list does it
        send.setMinWidth(Button.USE_PREF_SIZE); // drawn whole: the summary and the turn box give way first
        send.setOnAction(e -> sendComments());
        Button refresh = new Button();
        refresh.setGraphic(Icons.refresh());
        refresh.getStyleClass().addAll("flat", "ade-diff-refresh");
        refresh.setFocusTraversable(false);
        Icons.name(refresh, tr("command." + REFRESH));
        refresh.setOnAction(e -> load());
        filesButton.setGraphic(Icons.outline());
        filesButton.getStyleClass().addAll("flat", "ade-diff-go-to-file");
        filesButton.setMinWidth(Button.USE_PREF_SIZE);
        filesButton.setFocusTraversable(false); // F in the list does it
        Icons.name(filesButton, tr("command." + GO_TO_FILE));
        ControlNames.tip(filesButton, tr("ade.diff.goToFile.tip"));
        filesButton.setOnAction(e -> goToFile());
        reviewButton.setGraphic(Icons.review());
        reviewButton.getStyleClass().addAll("flat", "ade-diff-ai-review");
        reviewButton.setMinWidth(Button.USE_PREF_SIZE);
        reviewButton.setFocusTraversable(false); // Diff: AI Review in the palette does it
        Icons.name(reviewButton, tr("ade.aiReview.button"));
        ControlNames.tip(reviewButton, tr("ade.aiReview.tip"));
        reviewButton.setOnAction(e -> aiReview());
        Button stopReview = new Button(tr("ade.aiReview.stop"));
        stopReview.getStyleClass().addAll("flat", "small", "ade-diff-ai-review-stop");
        stopReview.setMinWidth(Button.USE_PREF_SIZE);
        stopReview.setOnAction(e -> stopReview());
        javafx.scene.control.ProgressIndicator spinner = new javafx.scene.control.ProgressIndicator();
        spinner.getStyleClass().add("ade-diff-ai-review-spinner");
        spinner.setPrefSize(14, 14);
        spinner.setMaxSize(14, 14);
        reviewStatus.getStyleClass().add("ade-diff-ai-review-status");
        reviewStatus.setMinWidth(0);
        reviewStatus.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(reviewStatus, Priority.ALWAYS);
        reviewBar = UiZoom.spacing(new HBox(spinner, reviewStatus, stopReview), 6);
        reviewBar.setAlignment(Pos.CENTER_LEFT);
        reviewBar.getStyleClass().add("ade-diff-ai-review-bar");
        foldAll.getStyleClass().addAll("flat", "ade-diff-fold-all");
        foldAll.setMinWidth(Button.USE_PREF_SIZE);
        foldAll.setFocusTraversable(false); // the row menu and the palette reach it
        foldAll.setOnAction(e -> {
            if (allCollapsed()) {
                expandAll();
            } else {
                collapseAll();
            }
        });
        showFoldAll();
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox.setHgrow(summary, Priority.ALWAYS);
        // The switch has the top row to itself: at the default pane width it and Send did not fit on one (M6 S4)
        tools = UiZoom.spacing(new HBox(turnBox, summary, gap, foldAll, filesButton, reviewButton, send, refresh), 6);
        commitLine.getStyleClass().add("ade-diff-commit");
        commitLine.setMinWidth(0); // on a row of its own: beside the count and buttons neither could be read (C10)
        commitLine.setVisible(false);
        commitLine.setManaged(false);
        tools.setAlignment(Pos.CENTER_LEFT);
        if (!wide) {
            // The quick glance's way to the whole review (P8, decision D4): review mode on the chat shown.
            // An icon, named and with a tooltip: as words it cut Send short at the pane's least width.
            openReview.setGraphic(Icons.maximize());
            openReview.setMinWidth(Button.USE_PREF_SIZE);
            openReview.getStyleClass().addAll("flat", "ade-diff-open-review");
            openReview.setFocusTraversable(false); // Session: Review Changes reaches it, with its chord
            Icons.name(openReview, tr("ade.diff.openReview"));
            ControlNames.tip(openReview, tr("ade.diff.openReview.tip"));
            openReview.setOnAction(e -> host.openReview());
            tools.getChildren().add(tools.getChildren().indexOf(refresh), openReview);
        } else {
            // Review mode says what Send does on its own summary column, in words; the pane's count stays for S.
            send.setVisible(false);
            send.setManaged(false);
        }
        bar.setMinWidth(0);
        turnBox.setMinWidth(0);
        summary.setMinWidth(0);
        summary.setMaxWidth(Double.MAX_VALUE);
        summary.getStyleClass().add("ade-diff-summary");
        summary.setWrapText(true);
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setItems(shown);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-diff-list");
        list.setAccessibleText(tr("ade.diff.list"));
        list.setCellFactory(v -> new Cell());
        list.addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        // Alt+Down / Alt+Up are the list's: most keymaps bind them to Move Line, which the window's key dispatcher
        // would otherwise take before the list sees them.
        list.getProperties().put(KeyDispatcher.CLAIMED_KEYS, CLAIMED_KEYS);
        List<javafx.scene.control.MenuItem> rows = new ArrayList<>(List.of(
                RowMenus.row(KEEP_HUNK, Icons.check(), this::keepSelected),
                ListRowCommands.danger(RowMenus.row(UNDO_HUNK, Icons.undo(), this::undoSelected)),
                RowMenus.row(MARK_REVIEWED, Icons.check(), this::toggleReviewed),
                RowMenus.row(KEEP_ALL, Icons.check(), this::keepAll)));
        if (wide) {
            rows.add(RowMenus.row(COMMENT, Icons.review(), this::commentOnSelected));
            rows.add(RowMenus.row(MARK_ALL_REVIEWED, Icons.check(), this::markAllReviewed));
        }
        rows.add(RowMenus.row(SEND_COMMENTS, Icons.send(), this::sendComments));
        rows.add(RowMenus.row(GO_TO_FILE, Icons.outline(), this::goToFile));
        rows.add(RowMenus.row(FILE_HISTORY, Icons.history(), this::historyOfSelected));
        rows.add(RowMenus.row(TOGGLE_FILE, Icons.collapse(), this::toggleSelectedFile));
        rows.add(RowMenus.row(COLLAPSE_ALL, Icons.collapseAll(), this::collapseAll));
        rows.add(RowMenus.row(EXPAND_ALL, Icons.expand(), this::expandAll));
        rows.add(RowMenus.row(OPEN_IN_IDE, Icons.openInTab(), this::openSelected));
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() instanceof HunkRow
                        || list.getSelectionModel().getSelectedItem() instanceof FileRow,
                rows.toArray(javafx.scene.control.MenuItem[]::new));
        VBox.setVgrow(list, Priority.ALWAYS);
        history = new AdeFileHistoryPanel(new AdeFileHistoryPanel.Host() {
            @Override
            public AdeFileHistory.Store store() {
                return host.fileHistory();
            }

            @Override
            public void say(String text) {
                host.echo().say(text);
            }

            @Override
            public void tellAgent(AgentSession session, String note) {
                host.tellAgent(session, note);
            }

            @Override
            public void closed() {
                showHistory(false);
            }

            @Override
            public void restored() {
                load();
            }

            @Override
            public @Nullable AdeTurnCheckpoints checkpoints(AgentSession session) {
                return host.checkpoints(session);
            }
        });
        Region historyView = history.view();
        VBox.setVgrow(historyView, Priority.ALWAYS);
        AdeFolderPane.shown(historyView, false);
        root = UiZoom.spacing(
                UiZoom.padding(new VBox(bar, commitLine, tools, reviewBar, list, historyView), 0, 12, 12, 12), 8);
        aiReviews.listen(reviewListener);
        root.getStyleClass().add("ade-diff-pane");
        if (wide) {
            root.getStyleClass().add("ade-diff-wide");
        }
        settle.setOnFinished(e -> load());
        show(List.of(), tr("ade.diff.noSession"), "");
        showWaiting(0);
        offer(List.of());
        controls(false);
        showReview();
    }

    /**
     * Shows the scope switch and the tools row, or hides them: with no chat the pane shows its empty-state sentence
     * alone. On first launch it was open with an empty switch, an empty box and a disabled Send Comments (ADE review
     * 2026-12-10, U11).
     */
    private void controls(boolean shown) {
        AdeFolderPane.shown(bar, shown);
        AdeFolderPane.shown(tools, shown);
        AdeFolderPane.shown(commitLine, shown && !commitLine.getText().isEmpty());
    }

    /** Adds the pane's commands to the window's registry: each acts on {@code shown}, the Diff pane while it shows. */
    static void register(CommandRegistry registry, Supplier<@Nullable AdeDiffPane> shown) {
        registry.register(Command.of(KEEP_HUNK, () -> on(shown, AdeDiffPane::keepSelected)));
        registry.register(Command.of(UNDO_HUNK, () -> on(shown, AdeDiffPane::undoSelected)));
        registry.register(Command.of(NEXT_HUNK, () -> on(shown, p -> p.moveHunk(1))));
        registry.register(Command.of(PREVIOUS_HUNK, () -> on(shown, p -> p.moveHunk(-1))));
        registry.register(Command.of(NEXT_FILE, () -> on(shown, p -> p.moveFile(1))));
        registry.register(Command.of(PREVIOUS_FILE, () -> on(shown, p -> p.moveFile(-1))));
        registry.register(Command.of(GO_TO_FILE, () -> on(shown, AdeDiffPane::goToFile)));
        registry.register(Command.of(FILE_HISTORY, () -> on(shown, AdeDiffPane::historyOfSelected)));
        registry.register(Command.of(TOGGLE_FILE, () -> on(shown, AdeDiffPane::toggleSelectedFile)));
        registry.register(Command.of(COLLAPSE_ALL, () -> on(shown, AdeDiffPane::collapseAll)));
        registry.register(Command.of(EXPAND_ALL, () -> on(shown, AdeDiffPane::expandAll)));
        registry.register(Command.of(OPEN_IN_IDE, () -> on(shown, AdeDiffPane::openSelected)));
        registry.register(Command.of(REFRESH, () -> on(shown, AdeDiffPane::load)));
        registry.register(Command.of(MARK_REVIEWED, () -> on(shown, AdeDiffPane::toggleReviewed)));
        registry.register(Command.of(SEND_COMMENTS, () -> on(shown, AdeDiffPane::sendComments)));
        registry.register(Command.of(AI_REVIEW, () -> on(shown, AdeDiffPane::aiReview)));
        registry.register(Command.of(MARK_ALL_REVIEWED, () -> on(shown, AdeDiffPane::markAllReviewed)));
        registry.register(Command.of(COMMENT, () -> on(shown, AdeDiffPane::commentOnSelected)));
        registry.register(Command.of(KEEP_ALL, () -> on(shown, AdeDiffPane::keepAll)));
    }

    private static void on(Supplier<@Nullable AdeDiffPane> shown, Consumer<AdeDiffPane> action) {
        AdeDiffPane pane = shown.get();
        if (pane != null) {
            action.accept(pane);
        }
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public void focus() {
        list.requestFocus();
    }

    @Override
    public void follow(@Nullable TranscriptModel next) {
        followChat(next == null ? null : Context.of(next));
    }

    /**
     * Reads again once the writes are quiet ({@link #SETTLE}), as after a tool call: a write the turn's events did not
     * cover still reaches the list (M6 Windows smoke W3; the header heard it, the pane did not).
     */
    @Override
    public void filesChanged() {
        if (chat != null) {
            settle.playFromStart();
        }
    }

    @Override
    public void followChat(@Nullable Context next) {
        listenUntested(next != null);
        if (Objects.equals(next, chat)) {
            return;
        }
        Context left = chat;
        if (next == null || left == null || next.transcript() != left.transcript()) {
            history.close(); // a file's History is of the chat left behind, or the pane hides: it reads nothing more
        }
        TranscriptModel old = model;
        if (old != null) {
            old.detach(this);
        }
        settle.stop();
        generation++; // a reading of the chat left behind is dropped
        reading.set(false);
        Context was = chat;
        boolean sameChat = was != null && next != null && was.transcript() == next.transcript();
        chat = next;
        controls(next != null);
        Scope was0 = current;
        boolean keepCommit = sameChat && was0 != null && was0.kind().readOnly();
        if (!sameChat) {
            reads = new Reads();
            closeComment(); // a comment half written was on the chat left behind's file
            threadsByFile = Map.of();
            // The chat left behind's rows go at once: until the new chat's reading lands, K and U on one of them
            // would act through the new chat's session (ADE review 2026-12-10, W3).
            all.clear();
            collapsed.clear(); // the folds were of the chat left behind's files
            refilter();
            summary.setText("");
            summary.setVisible(false);
            summary.setManaged(false);
            placeholder.setText(tr("ade.diff.reading"));
        }
        SessionRecord seeded = next == null ? null : next.record();
        if (seeded != null) {
            // The record seeds this window's marks once; after that the marks here are the newer (they are written
            // through to the record, which reaches a new context only when the chat is shown again).
            reviewed.computeIfAbsent(seeded.id(), id -> new HashMap<>(seeded.reviewedFiles()));
        }
        model = next == null ? null : next.transcript();
        TranscriptModel now = model;
        if (now != null) {
            replaying = true; // the replay as it attaches is the past: one reading below covers it
            try {
                now.attach(this);
            } finally {
                replaying = false;
            }
        }
        scopes(keepCommit ? was0 : null); // a commit shown stays while its chat does (its record changed, say)
        showReview();
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (replaying) {
            return;
        }
        switch (event) {
            case TranscriptEvent.Busy b -> {
                if (!b.busy()) {
                    settle.playFromStart();
                    startReading(); // the turn's files are read next
                    if (history.isOpen()) {
                        history.reload(); // the turn may have changed the file whose History shows
                    }
                }
                onTurn.run();
            }
            case TranscriptEvent.ToolCall _, TranscriptEvent.TurnSummary _, TranscriptEvent.Cleared _ ->
                settle.playFromStart();
            default -> {} // text, thoughts and labels change no file
        }
    }

    /** Shows the chat's agent changes: turn {@code turn}'s, or every one not kept yet (null). */
    void review(@Nullable Integer turn) {
        scopes(turn == null ? Kind.AGENT : Kind.TURN, turn == null ? 0 : turn);
        list.requestFocus();
    }

    /**
     * Shows what commit {@code hash} (short {@code shortHash}, subject {@code subject}) of the repository at
     * {@code folder} changed, read-only: the PR pane's Enter on a commit (T10 of docs/ade-ide-tools.md).
     */
    void reviewCommit(Path folder, String hash, String shortHash, String subject) {
        choose(new Scope(Kind.COMMIT, 0, tr("ade.diff.scope.commit", shortHash, subject), hash, folder, ""));
        list.requestFocus();
    }

    /**
     * Shows what differs under {@code folder} between trees {@code from} and {@code to}, empty for the files now, named
     * {@code label}, read-only: two points of an objective's timeline (C10).
     */
    void reviewComparison(Path folder, String from, String to, String label) {
        choose(new Scope(Kind.COMPARE, 0, label, from, folder, to));
        list.requestFocus();
    }

    /**
     * Whether the pane shows one commit (T10) or a comparison (C10), where Keep, Undo, Mark as reviewed and comments do not apply; it says
     * so in the echo area when it does.
     */
    private boolean commitShown() {
        Scope s = current;
        if (s != null && s.kind().readOnly()) {
            host.echo().say(tr(s.kind() == Kind.COMMIT ? "ade.diff.commitReadOnly" : "ade.diff.compareReadOnly"));
            return true;
        }
        return false;
    }

    /**
     * Shows the chat's agent changes with {@code file}'s row selected once they are read: a file link in the transcript
     * (ADE UI/UX review 2026-12-11, C4).
     */
    void reviewFile(Path file) {
        wantedFile = file;
        review(null);
    }

    /**
     * Shows the hunk of {@code file} that holds {@code line} (1-based, of its text now) once the changes are read, else
     * the file's row: a Left behind row of the ship track (T8 of docs/ade-ide-tools.md). In the Branch scope when the
     * chat has one, where Left behind reads its lines (committed ones too); else in the agent's changes.
     */
    void reviewLine(Path file, int line) {
        wantedFile = file.toAbsolutePath().normalize();
        wantedLine = line;
        boolean branch = offered().stream().anyMatch(s -> s.kind() == Kind.BRANCH);
        scopes(branch ? Kind.BRANCH : Kind.AGENT, 0);
        list.requestFocus();
    }

    /**
     * Shows {@code file}'s change as an objective's review sees it (O8): in the Branch scope when the chat has one, else
     * against the last commit, where a file its agent's shell wrote shows too; the agent's changes when neither is
     * offered. The hunk at {@code line} is selected, its file for 0.
     */
    void reviewObjectiveFile(Path file, int line) {
        wantedFile = file.toAbsolutePath().normalize();
        wantedLine = line;
        java.util.Set<Kind> kinds = java.util.EnumSet.noneOf(Kind.class);
        offered().forEach(s -> kinds.add(s.kind()));
        scopes(
                kinds.contains(Kind.BRANCH)
                        ? Kind.BRANCH
                        : kinds.contains(Kind.UNCOMMITTED) ? Kind.UNCOMMITTED : Kind.AGENT,
                0);
        list.requestFocus();
    }

    /**
     * Shows what turn {@code turn} changed (C5: the turn that completed a plan step). A turn with nothing to show leaves
     * the first scope offered, and that is said: its changes are not that turn's.
     */
    void reviewTurn(int turn) {
        wantedFile = null;
        wantedLine = 0;
        scopes(Kind.TURN, turn);
        Scope now = current;
        if (now == null || now.kind() != Kind.TURN || now.turn() != turn) {
            host.echo().say(tr("ade.objective.plan.turnNone", turn));
        }
        list.requestFocus();
    }

    // --- A file's history by turn (T3 of docs/ade-ide-tools.md) ----------------------------------------------------

    /**
     * H: opens the selected file's History in the list's place: the session's turns that changed it, the versions
     * changed outside between them, their diff, and Restore This File to Here. Says why when there is none to show.
     */
    void historyOfSelected() {
        if (commitShown()) {
            return;
        }
        FileRow f = selectedFile();
        Context c = chat;
        AgentSession s = c == null ? null : c.session();
        if (f == null) {
            host.echo().say(tr("ade.fileHistory.pickFile"));
            return;
        }
        if (c == null || s == null) {
            host.echo().say(tr("ade.fileHistory.noSession"));
            return;
        }
        if (s.rewinds().touching(f.file()).isEmpty()) {
            host.echo().say(tr("ade.fileHistory.untouched", fileName(f)));
            return;
        }
        showHistory(true);
        history.open(f.file(), c.folder(), s, c.transcript());
    }

    /** Shows the History panel in the list's place, or the list again (focused, on the file's row). */
    private void showHistory(boolean shown) {
        AdeFolderPane.shown(history.view(), shown);
        AdeFolderPane.shown(list, !shown);
        if (!shown) {
            list.requestFocus();
        }
    }

    /** The History panel (tests). */
    AdeFileHistoryPanel history() {
        return history;
    }

    /** Whether {@code file}'s row offers History: a turn of the chat shown changed it (tests). */
    boolean historyOffered(Path file) {
        return historied.contains(file.toAbsolutePath().normalize());
    }

    // --- Untested changes (T2 of docs/ade-ide-tools.md) ------------------------------------------------------------

    /** The lines no test ran by the session's coverage report, by file (normalized absolute): marked in the gutter. */
    private Map<Path, Set<Integer>> untested = Map.of();

    /** Where the untested lines come from (the panes' watch); null: none are marked. */
    private @Nullable AdeUntestedWatch untestedWatch;

    private @Nullable Runnable unlistenUntested;

    /** The tooltip of a line no test ran, shared by every such line. */
    private javafx.scene.control.@Nullable Tooltip untestedTip;

    /** Sets where the lines no test ran come from (T2): heard only while the pane follows a chat. Before it shows. */
    void setUntested(@Nullable AdeUntestedWatch watch) {
        listenUntested(false);
        untestedWatch = watch;
    }

    private void listenUntested(boolean on) {
        AdeUntestedWatch watch = untestedWatch;
        if (on && watch != null && unlistenUntested == null) {
            unlistenUntested = watch.listen(this::untested);
        } else if (!on && unlistenUntested != null) {
            Runnable stop = unlistenUntested;
            unlistenUntested = null;
            stop.run();
            untested(null);
        }
    }

    /** Marks the lines no test ran of {@code result} (null: none), redrawing the rows shown when they changed. */
    void untested(AdeUntestedChanges.@Nullable Result result) {
        Map<Path, Set<Integer>> next = result == null ? Map.of() : result.byFile();
        if (!next.equals(untested)) {
            untested = next;
            list.refresh();
        }
    }

    /** The lines of {@code file} no test ran, none in the One commit scope (its line numbers are the commit's). */
    private Set<Integer> untestedOf(Path file) {
        Scope s = current;
        if (untested.isEmpty() || (s != null && s.kind().readOnly())) {
            return Set.of();
        }
        return untested.getOrDefault(file.toAbsolutePath().normalize(), Set.of());
    }

    /** Marks {@code line} as one no test ran: a red bar in its gutter and a tooltip that says so. */
    private void markUntested(Node line) {
        line.getStyleClass().add("coverage-missed");
        javafx.scene.control.Tooltip tip = untestedTip;
        if (tip == null) {
            tip = ControlNames.tooltip(tr("ade.untested.lineTip"));
            untestedTip = tip;
        }
        javafx.scene.control.Tooltip.install(line, tip);
    }

    /** The lines no test ran that the pane marks, by file (tests). */
    Map<Path, Set<Integer>> untestedMarks() {
        return untested;
    }

    /** The line of {@link #wantedFile} whose hunk the next reading selects; 0 for the file's row. */
    private int wantedLine;

    /**
     * Selects {@code file}'s row: now, when the list shows it and is not being read; else when the next reading shows
     * (a turn footer's file chip, after the turn's Review, P2; review mode's file list, P8).
     */
    void selectFile(Path file) {
        Path wanted = file.toAbsolutePath().normalize();
        if (!reading.get()) {
            List<Row> rows = list.getItems();
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i) instanceof FileRow f && f.file().equals(wanted)) {
                    list.getSelectionModel().select(i);
                    list.scrollTo(i);
                    return;
                }
            }
        }
        wantedFile = wanted;
    }

    /** The file whose row the next reading selects (a transcript's file link), or null. */
    private @Nullable Path wantedFile;

    /** Pure: review mode's line-number gutter, right-aligned in five columns ("" for a removed line's). */
    static String wideGutter(int number) {
        String n = number > 0 ? String.valueOf(number) : "";
        return " ".repeat(Math.max(0, 5 - n.length())) + n + " ";
    }

    /** The rows as listed, read-only: review mode's file list follows them (P8). */
    javafx.collections.ObservableList<Row> rowsView() {
        return rowsView;
    }

    /**
     * {@link #rowsView}'s one wrapper, over every row (a folded file's hunks too), kept: an unmodifiable view listens to the list weakly, so a view made per call
     * and dropped took its listeners with it at the next collection (review mode's file list stopped following).
     */
    private final javafx.collections.ObservableList<Row> rowsView =
            javafx.collections.FXCollections.unmodifiableObservableList(all);

    /** How many review comments wait to be sent for the chat shown: review mode's Send button (P8). */
    javafx.beans.property.ReadOnlyIntegerProperty waiting() {
        return waiting.getReadOnlyProperty();
    }

    /** Runs {@code run} each time a turn of the chat followed starts or ends (review mode's actions follow; P8). */
    void setOnTurn(Runnable run) {
        onTurn = run;
    }

    /** The chat followed, or null (review mode's summary column; P8). */
    @Nullable
    Context chat() {
        return chat;
    }

    /**
     * Mark all reviewed (P8): every file listed that is not marked yet is marked with its text as listed, its hunks fold
     * away, and the marks go to the chat's record in one write. Nothing to mark says so.
     */
    void markAllReviewed() {
        if (commitShown()) {
            return;
        }
        Context c = chat;
        if (c == null) {
            host.echo().say(tr("ade.diff.noFile"));
            return;
        }
        Map<String, String> marks = marks(c);
        Map<String, String> added = new LinkedHashMap<>();
        Set<Path> files = new HashSet<>();
        List<Row> rows = new ArrayList<>();
        for (Row r : all) {
            if (r instanceof FileRow f && !f.reviewed()) {
                added.put(f.key(), f.fingerprint());
                files.add(f.file());
                rows.add(new FileRow(
                        f.file(), f.name(), f.added(), f.removed(), f.detail(), f.key(), f.fingerprint(), true));
            } else if (!(r instanceof HunkRow h && files.contains(h.file()))) {
                rows.add(r);
            }
        }
        if (added.isEmpty()) {
            host.echo().say(tr("ade.review.nothingToMark"));
            return;
        }
        marks.putAll(added);
        SessionRecord r = c.record();
        if (r != null) {
            host.update(r.id(), now -> {
                Map<String, String> next = new HashMap<>(now.reviewedFiles());
                next.putAll(added);
                return now.withReviewedFiles(next);
            });
        }
        all.setAll(rows);
        summary.setText(summaryOf(rows));
        host.echo().say(tr("ade.review.markedAll", added.size()));
        load();
    }

    // --- line comments (review mode, P8) ---------------------------------------------------------------------------

    /** C, or a hunk's Comment: a comment on the selected hunk's first changed line (review mode only). */
    void commentOnSelected() {
        if (!wide || commitShown()) {
            return;
        }
        HunkRow h = selectedHunk();
        if (h == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        openComment(h.file(), h.hunk().firstLine());
    }

    /**
     * Opens the comment field under line {@code line} (1-based) of {@code file}, in the cell that shows it, focused. A
     * field already open on another line moves, keeping what was typed.
     */
    void openComment(Path file, int line) {
        if (!wide || chat == null || commitShown()) {
            return;
        }
        commentEditor();
        commentFile = file;
        commentLine = Math.max(1, line);
        commentWhere.setText(tr("ade.review.comment.on", String.valueOf(file.getFileName()), commentLine));
        list.refresh(); // the cell that shows the line puts the field under it
        javafx.scene.control.TextArea field = commentText;
        if (field != null) {
            // The list lays the field into its cell at its next layout, and a control has no skin until CSS has run on
            // it, so a focus asked for before took nothing: lay the list out now, then ask.
            list.applyCss();
            list.layout();
            field.requestFocus();
        }
    }

    /** Closes the comment field, dropping what was typed. */
    void closeComment() {
        if (commentFile == null) {
            return;
        }
        commentFile = null;
        javafx.scene.control.TextArea field = commentText;
        if (field != null) {
            field.clear();
        }
        list.refresh();
    }

    /**
     * Stores the comment typed as a review thread of yours on its line, through the window ({@link Host#addComment}),
     * then counts the comments waiting again: it is one of the "Send N comments to the agent".
     */
    void submitComment() {
        Context c = chat;
        Path file = commentFile;
        javafx.scene.control.TextArea field = commentText;
        Path folder = c == null ? null : c.folder();
        if (c == null || file == null || field == null || folder == null) {
            return;
        }
        String body = field.getText() == null ? "" : field.getText().strip();
        if (body.isEmpty()) {
            host.echo().say(tr("ade.review.comment.empty"));
            return;
        }
        int line = commentLine;
        host.addComment(folder, file, line, body, failure -> {
            if (failure != null) {
                host.echo().error(failure);
                return;
            }
            if (chat == c && file.equals(commentFile)) {
                closeComment();
            }
            host.echo().say(tr("ade.review.comment.added", String.valueOf(file.getFileName()), line));
            if (chat == c) {
                countComments(c);
                list.requestFocus();
            }
        });
    }

    /** The one comment field, made once: where it is, the text, Comment and Cancel. */
    private VBox commentEditor() {
        VBox made = commentEditor;
        if (made != null) {
            return made;
        }
        javafx.scene.control.TextArea field = new javafx.scene.control.TextArea();
        field.setPrefRowCount(3);
        field.setWrapText(true);
        field.setPromptText(tr("ade.review.comment.prompt"));
        field.setAccessibleText(tr("ade.review.comment.label"));
        field.getStyleClass().add("ade-review-comment-field");
        // Its own keys first: Ctrl+Enter (⌘↩) comments, Esc cancels; neither reaches the list or review mode.
        field.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && e.isShortcutDown()) {
                e.consume();
                submitComment();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                closeComment();
                list.requestFocus();
            }
        });
        Button add = new Button(tr("ade.review.comment.add"));
        add.getStyleClass().addAll("small", "accent", "ade-review-comment-add");
        add.setOnAction(e -> submitComment());
        ControlNames.tip(add, tr("ade.review.comment.add.tip"));
        Button cancel = new Button(tr("dialog.cancel"));
        cancel.getStyleClass().addAll("small", "flat");
        cancel.setOnAction(e -> {
            closeComment();
            list.requestFocus();
        });
        commentWhere.getStyleClass().add("ade-review-comment-where");
        HBox buttons = UiZoom.spacing(new HBox(add, cancel), 6);
        made = UiZoom.spacing(UiZoom.padding(new VBox(commentWhere, field, buttons), 8, 8, 8, 8), 6);
        made.getStyleClass().add("ade-review-comment-editor");
        // A press in the field is the field's: the cell under it would take the focus back to the list.
        made.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, javafx.event.Event::consume);
        made.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, javafx.event.Event::consume);
        commentText = field;
        commentEditor = made;
        return made;
    }

    /** Whether {@code target} is in the comment field: its keys are typing, not the list's K, U, R, S or C. */
    private boolean inComment(@Nullable Object target) {
        VBox editor = commentEditor;
        for (Node n = target instanceof Node node ? node : null; n != null && editor != null; n = n.getParent()) {
            if (n == editor) {
                return true;
            }
        }
        return false;
    }

    /**
     * Keeps the open review threads with a comment on the chat's files, by file: both panes show them under their
     * lines (an AI review's findings land there). Lays the list out again only when they changed.
     */
    private void showThreads(@Nullable Path root, Path folder, List<ReviewThread> all) {
        Map<Path, List<ReviewThread>> by = new HashMap<>();
        if (root != null) {
            Path inside = folder.toAbsolutePath().normalize();
            for (ReviewThread t : all) {
                Path file = ReviewKeys.resolve(root, t.path());
                if (file == null || !t.open() || t.comments().isEmpty()) {
                    continue;
                }
                Path at = file.toAbsolutePath().normalize();
                if (at.startsWith(inside)) {
                    by.computeIfAbsent(at, f -> new ArrayList<>()).add(t);
                }
            }
        }
        if (!by.equals(threadsByFile)) {
            threadsByFile = by;
            list.refresh();
        }
    }

    // --- scopes and readings --------------------------------------------------------------------------------------

    /** Picks the chat's scope, keeping {@code keep} when it is still offered; else the first offered. */
    private void scopes(@Nullable Scope keep) {
        List<Scope> offered = offered();
        offer(offered);
        boolean kept = keep != null && (offered.contains(keep) || keep.kind().readOnly());
        Scope pick = kept ? keep : offered.isEmpty() ? null : offered.get(0);
        choose(pick);
    }

    private void scopes(Kind kind, int turn) {
        for (Scope s : offered()) {
            if (s.kind() == kind && (kind != Kind.TURN || turn == 0 || s.turn() == turn)) {
                scopes(s);
                return;
            }
        }
        scopes(null);
    }

    /** The switch's segments for {@code offered}: Last turn grayed before a turn, Git scopes only when there is Git. */
    private void offer(List<Scope> offered) {
        Set<ReviewScope> shown = java.util.EnumSet.of(ReviewScope.LAST_TURN, ReviewScope.SINCE_REVIEW);
        Set<ReviewScope> enabled = java.util.EnumSet.noneOf(ReviewScope.class);
        for (Scope s : offered) {
            shown.add(s.kind().segment());
            enabled.add(s.kind().segment());
        }
        bar.offer(shown, enabled);
    }

    /** Shows {@code s}: the switch's segment, the turn box in the Last turn scope, then reads it. */
    private void choose(@Nullable Scope s) {
        current = s;
        boolean commit = s != null && s.kind().readOnly();
        bar.select(s == null || commit ? null : s.kind().segment());
        commitLine.setText(s != null && commit ? s.label() : "");
        commitLine.setVisible(commit);
        commitLine.setManaged(commit);
        List<Scope> turns = new ArrayList<>();
        for (Scope o : s == null ? List.<Scope>of() : offered()) {
            if (o.kind() == Kind.TURN) {
                turns.add(o);
            }
        }
        boolean showTurns = s != null && s.kind() == Kind.TURN && turns.size() > 1;
        choosing = true;
        try {
            turnBox.getItems().setAll(turns);
            turnBox.setValue(s != null && s.kind() == Kind.TURN ? s : null);
        } finally {
            choosing = false;
        }
        turnBox.setVisible(showTurns);
        turnBox.setManaged(showTurns);
        load();
    }

    /** A click on the switch: Last turn keeps the turn shown (else the newest), the others their one scope. */
    private void pick(ReviewScope segment) {
        Scope now = current;
        if (segment == ReviewScope.LAST_TURN && now != null && now.kind() == Kind.TURN) {
            choose(now);
            return;
        }
        for (Scope s : offered()) {
            if (s.kind().segment() == segment) {
                choose(s);
                return;
            }
        }
        choose(now); // not offered for this chat: stays as it was
    }

    /**
     * What the pane offers for the chat: the branch first when it has a worktree, the uncommitted changes when its
     * folder is in Git, then all agent changes, then each turn, newest first.
     */
    private List<Scope> offered() {
        Context c = chat;
        List<Scope> out = new ArrayList<>();
        if (c == null) {
            return out;
        }
        SessionRecord r = c.record();
        if (r != null && worktree(r) != null) {
            out.add(new Scope(Kind.BRANCH, 0, tr("ade.diff.scope.branch", r.branch(), base(r))));
        }
        if (c.folder() != null && AdeWorktrees.inGitRepo(c.folder())) {
            out.add(new Scope(Kind.UNCOMMITTED, 0, tr("review.scope.uncommitted")));
        }
        out.add(new Scope(Kind.AGENT, 0, tr("ade.diff.scope.agent")));
        AgentSession s = c.session();
        AgentChangeSets changes = s == null ? null : s.changes();
        if (changes != null) {
            for (AgentChangeSets.Turn t : changes.turns()) {
                out.add(new Scope(
                        Kind.TURN, t.number(), tr("ade.diff.scope.turn", AgentChangeSets.name(t), t.fileCount())));
            }
        }
        return out;
    }

    /** Reads the chosen scope again, off the FX thread; an older reading still running is dropped. */
    void load() {
        settle.stop();
        long asked = ++generation;
        Context c = chat;
        Scope s = current;
        if (c == null) {
            show(List.of(), tr("ade.diff.noSession"), "");
            showWaiting(0);
            return;
        }
        if (s == null) {
            show(List.of(), tr("ade.diff.none"), "");
            return;
        }
        readings++;
        countComments(c);
        Map<String, String> marks = Map.copyOf(marks(c));
        if (s.kind().readOnly()) {
            Path folder = s.folder();
            if (folder == null) {
                show(List.of(), tr("ade.diff.none"), "");
                return;
            }
            startReading();
            boolean compare = s.kind() == Kind.COMPARE;
            Consumer<GitChanges.Result> read = result -> {
                if (asked != generation) {
                    return;
                }
                if (!result.ok()) {
                    String why = AdeTimelineTrees.GONE.equals(result.error())
                            ? tr("ade.timeline.gone")
                            : tr("ade.diff.gitFailed", result.error());
                    show(List.of(), why, "");
                    return;
                }
                List<Row> rows = commitRows(folder, result);
                show(rows, tr(compare ? "ade.diff.compareEmpty" : "ade.diff.commitEmpty"), summaryOf(rows));
            };
            if (compare) {
                host.treeChanges(folder, s.commit(), s.to(), read);
            } else {
                host.commitChanges(folder, s.commit(), read);
            }
            return;
        }
        if (s.kind().git()) {
            SessionRecord r = c.record();
            Path folder = s.kind() == Kind.BRANCH && r != null ? worktree(r) : c.folder();
            if (folder == null) {
                show(List.of(), tr("ade.diff.none"), "");
                return;
            }
            GitService.ChangesBase against = s.kind() == Kind.BRANCH && r != null
                    ? new GitService.ChangesBase(base(r), true, true) // what went back to the base is left out
                    : GitService.ChangesBase.HEAD;
            AgentSession reader = c.session();
            Set<String> kept = Set.copyOf(keptBranch.getOrDefault(chatKey(c), Set.of()));
            Reads known = reads;
            startReading();
            host.changes(folder, against, result -> {
                if (asked != generation) {
                    return;
                }
                if (!result.ok()) {
                    show(List.of(), tr("ade.diff.gitFailed", result.error()), "");
                    return;
                }
                Set<Path> open = openFiles(
                        reader,
                        result.files().stream()
                                .map(f -> folder.resolve(f.path()))
                                .toList());
                OffFx.then(
                        READ_SITE,
                        () -> gitRows(folder, c.folder(), result, kept, marks, reader, open, known),
                        answer -> {
                            if (asked != generation) {
                                return;
                            }
                            List<Row> rows = answer.value();
                            if (rows == null) {
                                show(List.of(), tr("ade.diff.readFailed"), "");
                            } else {
                                dropStale(c, rows);
                                show(
                                        rows,
                                        tr(
                                                s.kind() == Kind.BRANCH
                                                        ? "ade.diff.branchClean"
                                                        : "ade.diff.uncommittedClean"),
                                        summaryOf(rows));
                            }
                        });
            });
            return;
        }
        AgentSession session = c.session();
        AgentChangeSets changes = session == null ? null : session.changes();
        if (session == null || changes == null || changes.turns().isEmpty()) {
            // Nothing changed yet: "No changes yet.", and nothing else (P7), not "No agent change is left to review".
            show(List.of(), tr(nothingKept(c)), "");
            return;
        }
        Map<Path, @Nullable String> since = changes.sinceReview();
        int promptTurn = s.kind() == Kind.TURN ? session.rewinds().promptTurnOf(s.turn()) : 0;
        AdeTurnCheckpoints checkpoints = promptTurn > 0 ? session.turnCheckpoints() : null;
        if (s.kind() == Kind.TURN) {
            AgentChangeSets.Turn turn = changes.turn(s.turn());
            Map<Path, @Nullable String> only = new LinkedHashMap<>();
            if (turn != null) {
                since.forEach((file, base) -> {
                    if (turn.before().containsKey(file)) {
                        only.put(file, base);
                    }
                });
            }
            since = only;
        }
        Map<Path, String> turnsOf = turnsByFile(changes.turns());
        Map<Path, @Nullable String> compared = since;
        Path folder = c.folder();
        Set<Path> open = openFiles(session, compared.keySet());
        Reads known = reads;
        OffFx.then(
                READ_SITE,
                () -> agentRows(
                        session, checkpointed(checkpoints, promptTurn, compared), turnsOf, folder, marks, open, known),
                answer -> {
                    if (asked != generation) {
                        return;
                    }
                    List<Row> rows = answer.value();
                    if (rows == null) {
                        show(List.of(), tr("ade.diff.readFailed"), "");
                    } else {
                        dropStale(c, rows);
                        show(rows, tr("ade.diff.allKept"), summaryOf(rows));
                    }
                });
    }

    /**
     * {@code compared} with the files that changed between prompt turn {@code promptTurn}'s start and end checkpoints
     * and that the change sets do not know (H4: an agent's shell wrote them, or an agent that writes to the disk
     * itself), each compared with its text at the turn's start (null: made in the turn). A file that is not text is
     * left out. {@code compared} alone without both checkpoints. Off the FX thread.
     */
    static Map<Path, @Nullable String> checkpointed(
            @Nullable AdeTurnCheckpoints checkpoints, int promptTurn, Map<Path, @Nullable String> compared) {
        if (checkpoints == null) {
            return compared;
        }
        String start = checkpoints.tree(promptTurn, false);
        String end = checkpoints.tree(promptTurn, true);
        if (start == null || end == null) {
            return compared;
        }
        Map<Path, @Nullable String> all = new LinkedHashMap<>(compared);
        Set<Path> known = new HashSet<>();
        for (Path p : compared.keySet()) {
            known.add(p.toAbsolutePath().normalize());
        }
        for (AdeTurnCheckpoints.Change c : checkpoints.changes(start, end)) {
            if (known.contains(c.file())) {
                continue;
            }
            if (c.kind() == AdeTurnCheckpoints.Kind.ADDED) {
                all.put(c.file(), null);
            } else {
                String before = checkpoints.text(start, c.file());
                if (before != null) {
                    all.put(c.file(), before);
                }
            }
        }
        return all;
    }

    /**
     * Why a chat shows no agent changes: it has no project folder (it read "This session keeps no agent changes.",
     * ADE review 2026-12-10, U14), it is an unopened chat's preview, or its session kept none.
     */
    private static String nothingKept(Context c) {
        if (c.folder() == null) {
            return "ade.diff.noFolder";
        }
        return c.preview() ? "ade.diff.preview" : "ade.diff.noChanges";
    }

    /**
     * Which of {@code files} a window has open, asked on the FX thread once per reading: only those are read through
     * the FX thread (their buffer's text); the others are read from the disk, and only when their size or time moved.
     */
    private static Set<Path> openFiles(@Nullable AgentSession session, Collection<Path> files) {
        if (session == null) {
            return Set.of();
        }
        Set<Path> open = new HashSet<>();
        for (Path file : files) {
            if (session.openBuffer(file) != null) {
                open.add(file);
            }
        }
        return open;
    }

    /**
     * The rows of the agent changes {@code since} (file → the text it is compared with): a file marked as reviewed
     * ({@code marks}, keyed against {@code folder}) with its text as it is now gets its head only. A file in
     * {@code open} is read through its buffer; another is read from the disk unless {@code known} has it at the same
     * size and time, compared with the same text. Off the FX thread.
     */
    static List<Row> agentRows(
            AgentSession session,
            Map<Path, @Nullable String> since,
            Map<Path, String> turnsOf,
            @Nullable Path folder,
            Map<String, String> marks,
            Set<Path> open,
            Reads known)
            throws Exception {
        List<Row> rows = new ArrayList<>();
        int hunks = 0;
        int left = 0;
        for (Map.Entry<Path, @Nullable String> e : since.entrySet()) {
            Path file = e.getKey();
            String base = e.getValue();
            boolean inBuffer = open.contains(file);
            Stamp stamp = inBuffer ? null : Stamp.of(file);
            AgentRead was = known.agent().get(file);
            List<AdeHunks.Hunk> found;
            String fingerprint;
            if (was != null && Objects.equals(was.base(), base) && was.stamp().same(stamp)) {
                found = was.hunks();
                fingerprint = was.fingerprint();
            } else {
                known.reads().incrementAndGet();
                String now = inBuffer ? session.textNow(file) : session.diskText(file);
                String nowText = now == null ? "" : now;
                found = base != null && LineEndings.toLf(base).equals(LineEndings.toLf(nowText))
                        ? List.of() // kept, or put back: nothing left to review
                        : AdeHunks.hunks(base, nowText);
                fingerprint = AdeReviewed.fingerprint(now);
                if (stamp != null) {
                    known.agent().put(file, new AgentRead(base, stamp, fingerprint, found));
                } else {
                    known.agent().remove(file);
                }
            }
            if (found.isEmpty()) {
                continue;
            }
            int added = 0;
            int removed = 0;
            for (AdeHunks.Hunk h : found) {
                added += h.added();
                removed += h.removed();
            }
            String detail = turnsOf.getOrDefault(e.getKey(), "");
            if (base == null) {
                detail = detail.isEmpty() ? tr("agent.diff.new") : tr("agent.diff.new") + " · " + detail;
            }
            String key = AdeReviewed.key(folder, e.getKey());
            boolean done = AdeReviewed.reviewed(marks, key, fingerprint);
            rows.add(new FileRow(
                    e.getKey(),
                    key, // its path in the session's folder, as the Branch scope names it, not its name alone (W22)
                    added,
                    removed,
                    detail,
                    key,
                    fingerprint,
                    done));
            if (done) {
                continue; // reviewed as it is: its hunks fold away
            }
            for (AdeHunks.Hunk h : found) {
                if (hunks == MAX_HUNKS) {
                    left++;
                    continue;
                }
                rows.add(new HunkRow(e.getKey(), h, false, false));
                hunks++;
            }
        }
        if (left > 0) {
            rows.add(new NoteRow(tr("ade.diff.moreHunks", left)));
        }
        return rows;
    }

    /** Which kept turns wrote each file: "Turns 2, 3" (oldest first). Pure. */
    static Map<Path, String> turnsByFile(List<AgentChangeSets.Turn> newestFirst) {
        Map<Path, List<Integer>> by = new LinkedHashMap<>();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            AgentChangeSets.Turn t = newestFirst.get(i);
            for (Path file : t.before().keySet()) {
                by.computeIfAbsent(file, f -> new ArrayList<>()).add(t.number());
            }
        }
        Map<Path, String> out = new HashMap<>();
        by.forEach((file, turns) -> out.put(
                file,
                tr(
                        turns.size() == 1 ? "ade.diff.turn" : "ade.diff.turns",
                        String.join(", ", turns.stream().map(String::valueOf).toList()))));
        return out;
    }

    /**
     * The rows of one commit's diff (T10): each file's head and its hunks, nothing kept or marked, no text read from the
     * disk. Pure.
     */
    static List<Row> commitRows(Path tree, GitChanges.Result result) {
        List<Row> rows = new ArrayList<>();
        int hunks = 0;
        int left = 0;
        for (GitChanges.FileDiff f : result.files()) {
            Path file = tree.resolve(f.path());
            rows.add(new FileRow(file, f.path(), f.added(), f.removed(), statusWord(f), "", "", false));
            if (f.binary() || f.truncated()) {
                rows.add(new NoteRow(tr(f.binary() ? "ade.diff.binary" : "ade.diff.tooLong"), file));
                continue;
            }
            for (AdeHunks.Hunk h : AdeHunks.hunks(f)) {
                if (hunks == MAX_HUNKS) {
                    left++;
                    continue;
                }
                rows.add(new HunkRow(file, h, true, false));
                hunks++;
            }
        }
        if (result.truncated() || left > 0) {
            rows.add(new NoteRow(tr("ade.diff.moreHunks", left)));
        }
        return rows;
    }

    /** As {@link #gitRows(Path, Path, GitChanges.Result, Set, Map, AgentSession, Set, Reads)}, keeping nothing. */
    static List<Row> gitRows(
            Path tree,
            @Nullable Path folder,
            GitChanges.Result result,
            Set<String> kept,
            Map<String, String> marks,
            @Nullable AgentSession reader)
            throws Exception {
        return gitRows(tree, folder, result, kept, marks, reader, Set.of(), new Reads());
    }

    /**
     * The rows of a Git comparison of the working tree at {@code tree}: a file marked as reviewed (keyed against the
     * chat's {@code folder}) with its text as it is now gets its head only; {@code kept} are the hunks folded as kept.
     * Each listed file's text is read for its fingerprint unless {@code known} has it at the same size and time
     * ({@code open} files are always read, through their buffer). Off the FX thread.
     */
    static List<Row> gitRows(
            Path tree,
            @Nullable Path folder,
            GitChanges.Result result,
            Set<String> kept,
            Map<String, String> marks,
            @Nullable AgentSession reader,
            Set<Path> open,
            Reads known)
            throws Exception {
        List<Row> rows = new ArrayList<>();
        int hunks = 0;
        int left = 0;
        for (GitChanges.FileDiff f : result.files()) {
            Path file = tree.resolve(f.path());
            String key = AdeReviewed.key(folder, file);
            String fingerprint = f.status() == 'D' ? AdeReviewed.GONE : fingerprintOf(file, reader, open, known);
            boolean done = AdeReviewed.reviewed(marks, key, fingerprint);
            rows.add(new FileRow(file, f.path(), f.added(), f.removed(), statusWord(f), key, fingerprint, done));
            if (done) {
                continue;
            }
            if (f.binary() || f.truncated()) {
                rows.add(new NoteRow(tr(f.binary() ? "ade.diff.binary" : "ade.diff.tooLong"), file));
                continue;
            }
            List<AdeHunks.Hunk> found = AdeHunks.hunks(f);
            for (AdeHunks.Hunk h : found) {
                if (hunks == MAX_HUNKS) {
                    left++;
                    continue;
                }
                rows.add(new HunkRow(file, h, true, kept.contains(key(file, h))));
                hunks++;
            }
            if (found.size() < f.hunks().size()) {
                // A hunk at a file end with no line end is left out (which side lacks it is not kept): say so, rather
                // than a file row whose counts sit over nothing (round-2 review D3).
                rows.add(new NoteRow(tr("ade.diff.noLineEnd"), file));
            }
        }
        if (result.truncated() || left > 0) {
            rows.add(new NoteRow(tr("ade.diff.moreHunks", left)));
        }
        return rows;
    }

    /**
     * The fingerprint of {@code file} as it is now: through the chat's {@code reader} (its open buffer for a file in
     * {@code open}, else the disk decoded as the editor would), else from the disk; a file over
     * {@link #MAX_FINGERPRINT_BYTES} by its size and time. A file not open that {@code known} has at the same size and
     * time is not read again. Off the FX thread.
     */
    static String fingerprintOf(Path file, @Nullable AgentSession reader, Set<Path> open, Reads known)
            throws Exception {
        Stamp stamp = Stamp.of(file);
        if (stamp == null) {
            return AdeReviewed.GONE;
        }
        if (stamp.size() > MAX_FINGERPRINT_BYTES) {
            return "size:" + stamp.size() + ":" + stamp.modified();
        }
        boolean inBuffer = reader != null && open.contains(file);
        GitRead was = inBuffer ? null : known.git().get(file);
        if (was != null && was.stamp().same(stamp)) {
            return was.fingerprint();
        }
        known.reads().incrementAndGet();
        String fingerprint;
        if (reader != null) {
            fingerprint = AdeReviewed.fingerprint(inBuffer ? reader.textNow(file) : reader.diskText(file));
        } else {
            fingerprint = AdeReviewed.fingerprint(
                    new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8));
        }
        if (!inBuffer) {
            known.git().put(file, new GitRead(stamp, fingerprint));
        }
        return fingerprint;
    }

    private static String statusWord(GitChanges.FileDiff f) {
        return switch (f.status()) {
            case 'A', 'U' -> tr("agent.diff.new");
            case 'D' -> tr("ade.diff.deleted");
            default -> "";
        };
    }

    /** A reading is under way: the stripe badges it, and an empty list says so rather than its last "no change". */
    private void startReading() {
        reading.set(true);
        if (list.getItems().isEmpty()) {
            placeholder.setText(tr("ade.diff.reading"));
        }
    }

    @Override
    public ObservableBooleanValue busy() {
        return reading;
    }

    private void show(List<Row> rows, String empty, String head) {
        reading.set(false);
        Context c = chat;
        AgentSession s = c == null ? null : c.session();
        historied = s == null ? Set.of() : s.rewinds().files();
        Row selected = list.getSelectionModel().getSelectedItem();
        int at = list.getSelectionModel().getSelectedIndex();
        all.setAll(rows);
        placeholder.setText(empty);
        summary.setText(head);
        summary.setVisible(!head.isEmpty());
        summary.setManaged(!head.isEmpty());
        showFilesButton();
        if (rows.isEmpty()) {
            return;
        }
        Path wanted = wantedFile;
        int line = wantedLine;
        wantedLine = 0;
        if (wanted != null) {
            wantedFile = null;
            int hunk = line > 0 ? hunkAt(rows, wanted, line) : -1;
            if (hunk >= 0) {
                setCollapsed(wanted, false); // a line asked for is shown, its file unfolded
                select(rows.get(hunk));
                return;
            }
            for (Row r : rows) {
                if (r instanceof FileRow f && f.file().equals(wanted)) {
                    select(f);
                    return;
                }
            }
        }
        // The same hunk stays selected after a reading; else the row where the selection was.
        int again = selected == null ? -1 : shown.indexOf(selected);
        if (again < 0 && at >= 0 && !shown.isEmpty()) {
            again = Math.min(at, shown.size() - 1);
        }
        if (again >= 0) {
            list.getSelectionModel().select(again);
        }
    }

    /**
     * The index of {@code file}'s hunk row in {@code rows} whose lines of the new text hold {@code line} (1-based), or
     * -1. Pure.
     */
    static int hunkAt(List<Row> rows, Path file, int line) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) instanceof HunkRow h && h.file().equals(file)) {
                int first = h.hunk().newStart() + 1;
                if (line >= first
                        && line < first + Math.max(1, h.hunk().newLines().size())) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** "3 files, 5 hunks" over the list; "" when it has no hunk. Pure. */
    static String summaryOf(List<Row> rows) {
        int files = 0;
        int hunks = 0;
        int kept = 0;
        int done = 0;
        for (Row r : rows) {
            if (r instanceof FileRow f) {
                files++;
                done += f.reviewed() ? 1 : 0;
            } else if (r instanceof HunkRow h) {
                hunks++;
                kept += h.kept() ? 1 : 0;
            }
        }
        if (files > 0 && done == files) {
            return tr("ade.diff.summaryAllReviewed", files);
        }
        if (files == 0 || hunks == 0) {
            return ""; // only binary or too-long files: their rows say so, and no count would read right
        }
        String counts =
                kept == 0 ? tr("ade.diff.summary", files, hunks) : tr("ade.diff.summaryKept", files, hunks, kept);
        return done == 0 ? counts : tr("ade.diff.summaryReviewed", counts, done);
    }

    // --- actions ------------------------------------------------------------------------------------------------

    private @Nullable HunkRow selectedHunk() {
        return list.getSelectionModel().getSelectedItem() instanceof HunkRow h ? h : null;
    }

    private void key(KeyEvent e) {
        if (inComment(e.getTarget())) {
            return; // typing a comment (review mode): its keys are text
        }
        boolean plain = !e.isControlDown() && !e.isAltDown() && !e.isMetaDown() && !e.isShortcutDown();
        if (plain && wide && e.getCode() == KeyCode.C) {
            commentOnSelected();
        } else if (plain && e.getCode() == KeyCode.K) {
            keepSelected();
        } else if (plain && e.getCode() == KeyCode.U) {
            undoSelected();
        } else if (plain && e.getCode() == KeyCode.R) {
            toggleReviewed();
        } else if (plain && e.getCode() == KeyCode.S) {
            sendComments();
        } else if (plain && e.getCode() == KeyCode.F) {
            goToFile();
        } else if (plain && e.getCode() == KeyCode.H) {
            historyOfSelected();
        } else if (!e.isShiftDown() && plain && e.getCode() == KeyCode.LEFT && foldKey(true)) {
            // folded (a hunk's ← folds its file)
        } else if (!e.isShiftDown() && plain && e.getCode() == KeyCode.RIGHT && foldKey(false)) {
            // shown again
        } else if (e.isAltDown() && e.isShiftDown() && e.getCode() == KeyCode.DOWN) {
            moveFile(1);
        } else if (e.isAltDown() && e.isShiftDown() && e.getCode() == KeyCode.UP) {
            moveFile(-1);
        } else if (e.isAltDown() && e.getCode() == KeyCode.DOWN) {
            moveHunk(1);
        } else if (e.isAltDown() && e.getCode() == KeyCode.UP) {
            moveHunk(-1);
        } else if (plain && e.getCode() == KeyCode.ENTER) {
            openSelected();
        } else {
            return;
        }
        e.consume();
    }

    /**
     * ← ({@code fold}) or →: the selected row's file folded or shown again; false, and the key left to the list, when
     * there is no file or nothing would change.
     */
    private boolean foldKey(boolean fold) {
        Row row = list.getSelectionModel().getSelectedItem();
        Path file = row == null ? null : fileOf(List.of(row), 0);
        if (file == null || collapsed.contains(file) == fold) {
            return false;
        }
        setCollapsed(file, fold);
        return true;
    }

    /** Moves the selection to the next ({@code 1}) or previous ({@code -1}) hunk, wrapping at the ends. */
    void moveHunk(int direction) {
        List<Row> rows = list.getItems();
        int n = rows.size();
        if (n == 0) {
            return;
        }
        int from = list.getSelectionModel().getSelectedIndex();
        for (int step = 1; step <= n; step++) {
            int i = Math.floorMod((from < 0 ? (direction > 0 ? -1 : 0) : from) + direction * step, n);
            if (rows.get(i) instanceof HunkRow) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                return;
            }
        }
    }

    /**
     * Moves the selection to the next ({@code 1}) or previous ({@code -1}) file's row, wrapping at the ends, with the
     * row at the top of the list. From a hunk, previous goes to the head of the hunk's own file first.
     */
    void moveFile(int direction) {
        int i = fileIndex(list.getItems(), list.getSelectionModel().getSelectedIndex(), direction);
        if (i >= 0) {
            list.getSelectionModel().select(i);
            list.scrollTo(i);
        }
    }

    /**
     * The index of the file row {@code direction} (1 or -1) from row {@code from} (-1: none selected) in {@code rows},
     * wrapping at the ends; -1 when there is none. Pure.
     */
    static int fileIndex(List<Row> rows, int from, int direction) {
        int n = rows.size();
        for (int step = 1; step <= n; step++) {
            int i = Math.floorMod((from < 0 ? (direction > 0 ? -1 : 0) : from) + direction * step, n);
            if (rows.get(i) instanceof FileRow) {
                return i;
            }
        }
        return -1;
    }

    /** The file rows listed, in order. */
    private List<FileRow> fileRows() {
        List<FileRow> files = new ArrayList<>();
        for (Row r : list.getItems()) {
            if (r instanceof FileRow f) {
                files.add(f);
            }
        }
        return files;
    }

    /**
     * Go to File (F): the files listed, in a list you type into to narrow it (a part of the path); moving in it shows
     * the file in the diff, Enter stays there and Esc goes back to where the selection was. A long diff was only
     * scrolled through (adl, 2026-12-14). In the side pane only: review mode has its files column.
     */
    void goToFile() {
        List<FileRow> files = fileRows();
        OverlayHost layer = host.overlayHost();
        if (files.isEmpty() || layer == null) {
            host.echo().say(tr("ade.diff.noFiles"));
            return;
        }
        int was = list.getSelectionModel().getSelectedIndex();
        @Nullable Path current = was < 0 ? null : fileOf(list.getItems(), was);
        QuickOpen<FileRow> picker = new QuickOpen<>(
                tr("command." + GO_TO_FILE),
                tr("ade.diff.goToFile.prompt", files.size()),
                () -> files,
                AdeDiffPane::fileName,
                AdeDiffPane::fileDetail,
                FileRow::name,
                f -> {
                    if (f != null) {
                        setCollapsed(f.file(), false); // the file gone to is shown whole
                        selectFile(f.file());
                        list.requestFocus();
                    }
                });
        picker.setItemIcon(f -> {
            String state = AdeReviewMode.stateOf(f);
            Label glyph = new Label(AdeReviewMode.glyph(state));
            glyph.getStyleClass().addAll("ade-review-file-state", "ade-review-file-" + state);
            return glyph;
        });
        if (current != null) {
            for (FileRow f : files) {
                if (f.file().equals(current)) {
                    picker.setCurrentItem(() -> f);
                    break;
                }
            }
        }
        picker.setPreview(f -> selectFile(f.file()), () -> {
            if (was >= 0 && was < list.getItems().size()) {
                list.getSelectionModel().select(was);
                list.scrollTo(was);
            }
            list.requestFocus();
        });
        picker.setPlaceholder(tr("ade.diff.noFiles"));
        picker.setOverlayHost(layer);
        filePicker = picker;
        picker.show(root.getScene() == null ? null : root.getScene().getWindow());
    }

    /** The file of row {@code at}: a file row's own, a hunk's or a file's note's; null for the list's own note. Pure. */
    static @Nullable Path fileOf(List<Row> rows, int at) {
        return switch (rows.get(at)) {
            case FileRow f -> f.file();
            case HunkRow h -> h.file();
            case NoteRow n -> n.file();
        };
    }

    /** Go to File's first line for {@code f}: the file's name, without its folders. Pure. */
    static String fileName(FileRow f) {
        String name = f.name();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return slash < 0 ? name : name.substring(slash + 1);
    }

    /** Go to File's second line for {@code f}: its folder, its +N −M, what the head row says, and whether reviewed. */
    static String fileDetail(FileRow f) {
        List<String> parts = new ArrayList<>();
        String name = f.name();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash > 0) {
            parts.add(name.substring(0, slash));
        }
        parts.add("+" + f.added() + " \u2212" + f.removed());
        if (!f.detail().isBlank()) {
            parts.add(f.detail());
        }
        if (f.reviewed()) {
            parts.add(tr("ade.diff.fileReviewed"));
        }
        return String.join(" · ", parts);
    }

    /** Go to File's button shows while the side pane lists two or more files: one needs no going to. */
    private void showFilesButton() {
        int files = 0;
        for (Row r : list.getItems()) {
            files += r instanceof FileRow ? 1 : 0;
        }
        AdeFolderPane.shown(filesButton, !wide && files > 1);
        showFoldAll();
    }

    // --- folding a file's hunks ------------------------------------------------------------------------------------

    /** Whether {@code file}'s hunks are folded under its head. */
    boolean isCollapsed(Path file) {
        return collapsed.contains(file);
    }

    /**
     * Folds {@code file}'s hunks and notes under its head ({@code fold}), or shows them again; the selection stays on
     * the file's head when it was on one of its hunks. Kept for the chat shown across readings; a fold only of the view.
     */
    void setCollapsed(Path file, boolean fold) {
        if (fold ? !collapsed.add(file) : !collapsed.remove(file)) {
            return;
        }
        Row was = list.getSelectionModel().getSelectedItem();
        refilter();
        boolean inFile = was instanceof HunkRow h && h.file().equals(file)
                || was instanceof NoteRow n && file.equals(n.file())
                || was instanceof FileRow f && f.file().equals(file);
        if (inFile) {
            for (Row r : shown) {
                if (r instanceof FileRow f && f.file().equals(file)) {
                    list.getSelectionModel().select(r);
                    break;
                }
            }
        } else if (was != null && shown.contains(was)) {
            list.getSelectionModel().select(was);
        }
        list.refresh(); // the head's chevron turns
        showFoldAll();
    }

    /** ← / → on the selected row's file, or the menu's Collapse / Expand File: its hunks folded or shown again. */
    void toggleSelectedFile() {
        Row row = list.getSelectionModel().getSelectedItem();
        Path file = row == null ? null : fileOf(List.of(row), 0);
        if (file == null) {
            host.echo().say(tr("ade.diff.noFile"));
            return;
        }
        setCollapsed(file, !collapsed.contains(file));
    }

    /** Folds every file's hunks: the list is then its files, one a row. */
    void collapseAll() {
        Row was = list.getSelectionModel().getSelectedItem();
        Path keep = was == null ? null : fileOf(List.of(was), 0);
        for (Row r : all) {
            if (r instanceof FileRow f) {
                collapsed.add(f.file());
            }
        }
        refilter();
        if (keep != null) {
            selectFile(keep);
        }
        list.refresh();
        showFoldAll();
    }

    /** Shows every file's hunks again. */
    void expandAll() {
        Row was = list.getSelectionModel().getSelectedItem();
        collapsed.clear();
        refilter();
        if (was != null) {
            list.getSelectionModel().select(was);
        }
        list.refresh();
        showFoldAll();
    }

    /** Whether every file listed is folded (Collapse All's button then expands). */
    private boolean allCollapsed() {
        boolean any = false;
        for (Row r : all) {
            if (r instanceof FileRow f) {
                any = true;
                if (!collapsed.contains(f.file())) {
                    return false;
                }
            }
        }
        return any;
    }

    /** The list shows {@link #all} less the folded files' hunks and notes: asked again after the folds change. */
    private void refilter() {
        Set<Path> folded = Set.copyOf(collapsed);
        shown.setPredicate(folded.isEmpty() ? null : r -> !hidden(r, folded));
    }

    /** Whether {@code row} is folded away under its file's head, {@code folded} the files folded. Pure. */
    static boolean hidden(Row row, Set<Path> folded) {
        return switch (row) {
            case FileRow f -> false;
            case HunkRow h -> folded.contains(h.file());
            case NoteRow n -> n.file() != null && folded.contains(n.file());
        };
    }

    /** Collapse All's button: shown with Go to File, its glyph and name saying which it does. */
    private void showFoldAll() {
        boolean expand = allCollapsed();
        foldAll.setGraphic(expand ? Icons.expand() : Icons.collapseAll());
        String name = tr("command." + (expand ? EXPAND_ALL : COLLAPSE_ALL));
        Icons.name(foldAll, name);
        ControlNames.tip(foldAll, name);
        AdeFolderPane.shown(foldAll, filesButton.isManaged());
    }

    /** Selects {@code row} and scrolls it into view. */
    private void select(Row row) {
        list.getSelectionModel().select(row);
        int i = list.getSelectionModel().getSelectedIndex();
        if (i >= 0) {
            list.scrollTo(i);
        }
    }

    /** K: keeps the selected hunk (a kept branch hunk is unfolded again), or, on a file row, the file's hunks (W23). */
    void keepSelected() {
        if (commitShown()) {
            return;
        }
        if (list.getSelectionModel().getSelectedItem() instanceof FileRow f) {
            keepFile(f);
            return;
        }
        HunkRow row = selectedHunk();
        Context c = chat;
        if (row == null || c == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        if (row.git()) {
            Set<String> kept = keptBranch.computeIfAbsent(chatKey(c), id -> new HashSet<>());
            String key = key(row.file(), row.hunk());
            if (!kept.remove(key)) {
                kept.add(key);
            }
            int at = all.indexOf(row);
            if (at >= 0) {
                HunkRow now = new HunkRow(row.file(), row.hunk(), true, !row.kept());
                all.set(at, now);
                // By row: its place among every row is not its place in the list while a file above it is folded.
                list.getSelectionModel().select(now);
                summary.setText(summaryOf(all));
            }
            return;
        }
        AgentSession session = c.session();
        AgentChangeSets changes = session == null ? null : session.changes();
        if (changes == null) {
            return;
        }
        Path file = row.file();
        Map<Path, @Nullable String> since = changes.sinceReview();
        if (!since.containsKey(file)) {
            load();
            return;
        }
        String next = AdeHunks.apply(since.get(file) == null ? null : LineEndings.toLf(since.get(file)), row.hunk());
        if (next == null) {
            host.echo().say(tr("ade.diff.changedSince", String.valueOf(file.getFileName())));
        } else {
            changes.keep(file, next);
            moveAfterAction(row);
        }
        load();
    }

    /**
     * U: puts the selected hunk's lines back, or, on a file row, every hunk of the file listed (W23), offering that back
     * in the echo area (CONF-01).
     */
    void undoSelected() {
        if (commitShown()) {
            return;
        }
        if (list.getSelectionModel().getSelectedItem() instanceof FileRow f) {
            undoFile(f);
            return;
        }
        HunkRow row = selectedHunk();
        Context c = chat;
        AgentSession session = c == null ? null : c.session();
        if (row == null || session == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        Path file = row.file();
        long asked = generation;
        OffFx.then(READ_SITE, () -> session.textNow(file), answer -> {
            String now = answer.failure() == null ? answer.value() : null;
            String text = now == null ? "" : now;
            String reverted = AdeHunks.revert(text, row.hunk());
            if (reverted == null || answer.failure() != null) {
                host.echo().say(tr("ade.diff.changedSince", String.valueOf(file.getFileName())));
                load();
                return;
            }
            session.putBack(file, text, reverted).thenAccept(failure -> {
                if (failure != null) {
                    host.echo().error(failure);
                } else {
                    host.echo()
                            .sayWithAction(
                                    tr("ade.diff.undone", String.valueOf(file.getFileName())),
                                    tr("ade.undo"),
                                    () -> session.putBack(file, reverted, text).thenAccept(again -> {
                                        if (again != null) {
                                            host.echo().error(again);
                                        }
                                        load();
                                    }));
                }
                if (asked == generation) {
                    moveAfterAction(row);
                }
                load();
            });
        });
    }

    // --- a whole file, every file (W23) -------------------------------------------------------------------------

    /** The hunks listed for {@code file}, in the list's order. */
    private List<HunkRow> hunksOf(Path file) {
        List<HunkRow> out = new ArrayList<>();
        for (Row r : all) {
            if (r instanceof HunkRow h && h.file().equals(file)) {
                out.add(h);
            }
        }
        return out;
    }

    /** K on a file row: its hunks kept (a branch file's folded; all folded already, unfolded). */
    void keepFile(FileRow f) {
        if (commitShown()) {
            return;
        }
        if (keepFileQuietly(f, true)) {
            host.echo().say(tr("ade.diff.keptFile", f.name()));
        }
        load();
    }

    /** Keep all: every file's hunks listed, kept as K on each file row keeps them; one reading after. */
    void keepAll() {
        if (commitShown()) {
            return;
        }
        int files = 0;
        for (Row r : List.copyOf(all)) {
            if (r instanceof FileRow f && !f.reviewed() && keepFileQuietly(f, false)) {
                files++;
            }
        }
        host.echo().say(files == 0 ? tr("ade.diff.noHunk") : tr("ade.diff.keptFiles", files));
        load();
    }

    /**
     * Keeps {@code f}'s hunks, saying nothing on success; false (said) when it kept nothing. With {@code toggle} a branch
     * file whose hunks are all folded as kept is unfolded, as K on a kept hunk does.
     */
    private boolean keepFileQuietly(FileRow f, boolean toggle) {
        List<HunkRow> hunks = hunksOf(f.file());
        Context c = chat;
        if (hunks.isEmpty() || c == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return false;
        }
        if (hunks.getFirst().git()) {
            Set<String> kept = keptBranch.computeIfAbsent(chatKey(c), id -> new HashSet<>());
            boolean allKept = toggle && hunks.stream().allMatch(HunkRow::kept);
            for (HunkRow h : hunks) {
                String key = key(h.file(), h.hunk());
                if (allKept) {
                    kept.remove(key);
                } else {
                    kept.add(key);
                }
                int at = all.indexOf(h);
                if (at >= 0) {
                    all.set(at, new HunkRow(h.file(), h.hunk(), true, !allKept));
                }
            }
            summary.setText(summaryOf(all));
            return true;
        }
        AgentSession session = c.session();
        AgentChangeSets changes = session == null ? null : session.changes();
        if (changes == null) {
            return false;
        }
        Map<Path, @Nullable String> since = changes.sinceReview();
        if (!since.containsKey(f.file())) {
            return false;
        }
        String base = since.get(f.file());
        String next = AdeHunks.applyAll(
                base == null ? null : LineEndings.toLf(base),
                hunks.stream().map(HunkRow::hunk).toList());
        if (next == null) {
            host.echo().say(tr("ade.diff.changedSince", f.name()));
            return false;
        }
        changes.keep(f.file(), next);
        return true;
    }

    /** U on a file row: every hunk of the file listed put back, read off the FX thread first, with Undo (CONF-01). */
    void undoFile(FileRow f) {
        if (commitShown()) {
            return;
        }
        List<HunkRow> hunks = hunksOf(f.file());
        Context c = chat;
        AgentSession session = c == null ? null : c.session();
        if (hunks.isEmpty() || session == null) {
            host.echo().say(tr("ade.diff.noHunk"));
            return;
        }
        undoHunks(
                host.echo(),
                session,
                f.file(),
                f.name(),
                hunks.stream().map(HunkRow::hunk).toList(),
                this::load);
    }

    /**
     * Puts {@code listed}, hunks of {@code file} (called {@code name}), back: the file's text read off the FX thread,
     * every hunk reverted, then written through {@code session}'s put-back (one undoable edit in an open buffer, else
     * on disk with a Local History copy first), with Undo offered in the echo area (CONF-01). {@code after} runs once
     * it is done or refused, and again after that Undo. The Diff pane's U on a file row and Outside the task's Undo
     * file (H8) both use it. FX thread.
     */
    static void undoHunks(
            AdeWindow.Echo echo,
            AgentSession session,
            Path file,
            String name,
            List<AdeHunks.Hunk> listed,
            Runnable after) {
        OffFx.then(READ_SITE, () -> session.textNow(file), answer -> {
            String now = answer.failure() == null ? answer.value() : null;
            String text = now == null ? "" : now;
            String reverted = AdeHunks.revertAll(text, listed);
            if (reverted == null || answer.failure() != null) {
                echo.say(tr("ade.diff.changedSince", name));
                after.run();
                return;
            }
            session.putBack(file, text, reverted).thenAccept(failure -> {
                if (failure != null) {
                    echo.error(failure);
                } else {
                    echo.sayWithAction(
                            tr("ade.diff.undoneFile", name),
                            tr("ade.undo"),
                            () -> session.putBack(file, reverted, text).thenAccept(again -> {
                                if (again != null) {
                                    echo.error(again);
                                }
                                after.run();
                            }));
                }
                after.run();
            });
        });
    }

    // --- mark as reviewed ------------------------------------------------------------------------------------------

    /** Which chat the in-memory folds and marks belong to: its record, else its transcript. */
    private static String chatKey(Context c) {
        SessionRecord r = c.record();
        return r != null ? r.id() : "transcript@" + System.identityHashCode(c.transcript());
    }

    /** The marks of {@code c}, as this window has them. */
    private Map<String, String> marks(Context c) {
        return reviewed.computeIfAbsent(chatKey(c), k -> new HashMap<>());
    }

    /** The file row of the selected row: itself, or the head of the selected hunk's file. */
    private @Nullable FileRow selectedFile() {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row instanceof FileRow f) {
            return f;
        }
        if (row instanceof HunkRow h) {
            for (Row r : all) {
                if (r instanceof FileRow f && f.file().equals(h.file())) {
                    return f;
                }
            }
        }
        return null;
    }

    /**
     * R: marks the selected file as reviewed with its text as listed (its hunks fold away), or a reviewed one as not
     * reviewed. The mark is written to the chat's record, so it is there when the session is opened again.
     */
    void toggleReviewed() {
        if (commitShown()) {
            return;
        }
        FileRow f = selectedFile();
        Context c = chat;
        if (f == null || c == null) {
            host.echo().say(tr("ade.diff.noFile"));
            return;
        }
        Map<String, String> marks = marks(c);
        boolean mark = !f.reviewed();
        if (mark) {
            marks.put(f.key(), f.fingerprint());
        } else {
            marks.remove(f.key());
        }
        writeMark(c, f.key(), mark ? f.fingerprint() : null);
        host.echo().say(tr(mark ? "ade.diff.markedReviewed" : "ade.diff.unmarkedReviewed", f.name()));
        int at = all.indexOf(f);
        // Redrawn at once (the same file, its hunks folded or back), then read again.
        List<Row> rows = new ArrayList<>(all);
        if (at >= 0) {
            FileRow now =
                    new FileRow(f.file(), f.name(), f.added(), f.removed(), f.detail(), f.key(), f.fingerprint(), mark);
            rows.set(at, now);
            if (mark) {
                rows.removeIf(r -> r instanceof HunkRow h && h.file().equals(f.file()));
            }
            all.setAll(rows);
            list.getSelectionModel().select(now);
            summary.setText(summaryOf(rows));
        }
        load();
    }

    /** Writes one mark of {@code c}'s record ({@code fingerprint} null: removes it). */
    private void writeMark(Context c, String key, @Nullable String fingerprint) {
        SessionRecord r = c.record();
        if (r == null) {
            return; // a chat with no record keeps its marks for this window only
        }
        host.update(r.id(), now -> {
            Map<String, String> next = new HashMap<>(now.reviewedFiles());
            if (fingerprint == null) {
                next.remove(key);
            } else {
                next.put(key, fingerprint);
            }
            return now.withReviewedFiles(next);
        });
    }

    /** Drops the marks of the listed files whose text changed since they were marked: they are to review again. */
    private void dropStale(Context c, List<Row> rows) {
        Map<String, String> marks = marks(c);
        for (Row r : rows) {
            if (r instanceof FileRow f && AdeReviewed.stale(marks, f.key(), f.fingerprint())) {
                marks.remove(f.key());
                writeMark(c, f.key(), null);
            }
        }
    }

    // --- send all review comments -------------------------------------------------------------------------------

    /** Counts the review comments waiting to be sent for {@code c} (the Send button), from memory once loaded. */
    private void countComments(Context c) {
        Path folder = c.folder();
        if (folder == null) {
            showWaiting(0);
            return;
        }
        host.reviewThreads(folder, (root, all) -> {
            if (chat == c) {
                showWaiting(
                        root == null
                                ? 0
                                : AdeReviewComments.waitingIn(root, folder, all, sent)
                                        .size());
                showThreads(root, folder, all);
            }
        });
    }

    // --- AI review (docs/ade-side-panes.md, "AI review") -------------------------------------------------------

    /**
     * AI Review: a reviewing agent of the chat's own kind and model goes over what the pull request would hold — the
     * worktree's branch against its base, else the folder's uncommitted changes — and its findings land under their
     * lines here, each with Fix and Dismiss ({@link AdeAiReview}). While the chat's review runs, it stops it.
     */
    void aiReview() {
        Context c = chat;
        if (c == null) {
            host.echo().say(tr("ade.aiReview.noSession"));
            return;
        }
        String key = chatKey(c);
        if (aiReviews.run(key) != null) {
            stopReview();
            return;
        }
        AgentSession session = c.session();
        if (session == null) {
            host.echo().say(tr("ade.aiReview.noSession"));
            return;
        }
        AdeAiReview.Target target = reviewTarget(c);
        if (target == null) {
            host.echo().say(tr("ade.aiReview.noGit"));
            return;
        }
        AdeAiReview.Services services = new AdeAiReview.Services() {
            @Override
            public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
                host.changes(folder, base, done);
            }

            @Override
            public void reviewThreads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
                host.reviewThreads(folder, done);
            }

            @Override
            public void addFindings(
                    Path folder,
                    List<com.editora.review.AiReview.Finding> findings,
                    String agent,
                    Consumer<AdeAiReview.Stored> done) {
                host.addFindings(folder, findings, agent, done);
            }
        };
        aiReviews.start(
                key, AdeAiReview.Agent.of(session), target, services, (how, said) -> reviewed(c, target, how, said));
    }

    /** Stops the chat's AI review, when one runs. */
    void stopReview() {
        Context c = chat;
        if (c != null) {
            aiReviews.stop(chatKey(c), (how, said) -> host.echo().say(said));
        }
    }

    /**
     * What a review of chat {@code c} is about: the worktree's branch against its base when the chat has one, else its
     * folder's uncommitted changes when the folder is in Git; null otherwise.
     */
    private static AdeAiReview.@Nullable Target reviewTarget(Context c) {
        SessionRecord r = c.record();
        Path tree = r == null ? null : worktree(r);
        if (r != null && tree != null) {
            String branch = r.branch() == null ? "" : r.branch();
            return new AdeAiReview.Target(
                    tree,
                    new GitService.ChangesBase(base(r), true, true),
                    "the commits and uncommitted changes of branch " + branch + " since it left " + base(r),
                    tr("ade.diff.scope.branch", branch, base(r)),
                    true);
        }
        Path folder = c.folder();
        if (folder != null && AdeWorktrees.inGitRepo(folder)) {
            return new AdeAiReview.Target(
                    folder,
                    GitService.ChangesBase.HEAD,
                    "the uncommitted changes (the working tree against HEAD)",
                    tr("review.scope.uncommitted"),
                    false);
        }
        return null;
    }

    /**
     * A review of chat {@code c} ended: the echo area says how, and once its findings are stored the pane shows the
     * scope that was reviewed, so they sit under their lines.
     */
    private void reviewed(Context c, AdeAiReview.Target target, AdeAiReview.End how, String said) {
        if (how == AdeAiReview.End.FAILED) {
            host.echo().error(said);
        } else {
            host.echo().say(said);
        }
        if (chat != c) {
            return;
        }
        if (how == AdeAiReview.End.DONE) {
            scopes(target.branch() ? Kind.BRANCH : Kind.UNCOMMITTED, 0);
        }
        countComments(c);
    }

    /** Shows the chat's review running, or not: the bar under the tools and AI Review's own text. */
    private void showReview() {
        Context c = chat;
        AdeAiReview.Run run = c == null ? null : aiReviews.run(chatKey(c));
        AdeFolderPane.shown(reviewBar, run != null);
        reviewStatus.setText(run == null ? "" : run.status());
        reviewButton.setText(run == null ? tr("ade.aiReview.button") : tr("ade.aiReview.stop"));
        ControlNames.tip(reviewButton, tr(run == null ? "ade.aiReview.tip" : "ade.aiReview.stop.tip"));
        reviewButton.setDisable(c == null || (run == null && c.session() == null));
    }

    /**
     * Fix on a review thread: sends it alone to the chat's agent as its fix prompt, through the composer's path (it
     * shows in the transcript), and marks it sent, as Send comments does for all of them.
     */
    void fix(ReviewThread t) {
        Context c = chat;
        Path folder = c == null ? null : c.folder();
        if (c == null || folder == null) {
            host.echo().say(tr("ade.diff.noComments"));
            return;
        }
        AgentSession reader = c.session();
        host.reviewThreads(folder, (root, all) -> {
            if (chat != c || root == null) {
                return;
            }
            OffFx.then(READ_SITE, () -> items(root, folder, List.of(t), reader), answer -> {
                List<AdeReviewComments.Item> items = answer.value();
                if (chat != c) {
                    return;
                }
                if (items == null || items.isEmpty()) {
                    host.echo().say(tr("ade.diff.commentsUnreadable"));
                    return;
                }
                if (!host.send(items.get(0).prompt())) {
                    return; // the window said why; it is not marked sent
                }
                sent.put(t.id(), t.updatedAt());
                list.refresh(); // the comment under its line says Sent
                host.echo().say(tr("ade.aiReview.fixSent"));
                countComments(c);
            });
        });
    }

    /** Dismiss on an agent's finding: not acted on, and not raised again by a review. */
    void dismiss(ReviewThread t) {
        Context c = chat;
        Path folder = c == null ? null : c.folder();
        if (c == null || folder == null) {
            return;
        }
        host.dismissThread(folder, t.id(), problem -> {
            host.echo().say(problem == null ? tr("ade.aiReview.dismissed") : problem);
            if (chat == c) {
                countComments(c);
            }
        });
    }

    private void showWaiting(int n) {
        waitingComments = n;
        waiting.set(n);
        send.setText(tr("ade.diff.sendCount", n));
        send.setDisable(n == 0);
        send.setAccessibleText(tr("ade.diff.sendSpoken", n));
    }

    /**
     * S: sends every open review comment on the chat's files that was not sent as it is to the chat's agent, as one
     * prompt grouped by file and line, through the composer's path (it shows in the transcript). They are marked sent,
     * not resolved: a thread changed since (a reply, reopened) is sent again.
     */
    void sendComments() {
        Context c = chat;
        Path folder = c == null ? null : c.folder();
        if (c == null || folder == null) {
            host.echo().say(tr("ade.diff.noComments"));
            return;
        }
        AgentSession reader = c.session();
        host.reviewThreads(folder, (root, all) -> {
            if (chat != c) {
                return;
            }
            List<ReviewThread> waiting =
                    root == null ? List.of() : AdeReviewComments.waitingIn(root, folder, all, sent);
            if (root == null || waiting.isEmpty()) {
                host.echo().say(tr("ade.diff.noComments"));
                showWaiting(0);
                return;
            }
            OffFx.then(READ_SITE, () -> items(root, folder, waiting, reader), answer -> {
                List<AdeReviewComments.Item> items = answer.value();
                if (chat != c) {
                    return;
                }
                if (items == null || items.isEmpty()) {
                    host.echo().say(tr("ade.diff.commentsUnreadable"));
                    return;
                }
                if (!host.send(AdeReviewComments.prompt(items))) {
                    return; // the window said why; nothing is marked sent
                }
                for (AdeReviewComments.Item i : items) {
                    sent.put(i.thread().id(), i.thread().updatedAt());
                }
                if (wide) {
                    list.refresh(); // the comments under their lines say Sent
                }
                host.echo().say(tr("ade.diff.commentsSent", items.size()));
                countComments(c);
            });
        });
    }

    /** The items of {@code threads}, each against its file's text now. Off the FX thread. */
    static List<AdeReviewComments.Item> items(
            Path root, Path folder, List<ReviewThread> threads, @Nullable AgentSession reader) throws Exception {
        Map<Path, String> texts = new HashMap<>();
        List<AdeReviewComments.Item> out = new ArrayList<>();
        for (ReviewThread t : threads) {
            Path file = ReviewKeys.resolveWithin(root, t.path());
            if (file == null) {
                continue;
            }
            String text = texts.get(file);
            if (text == null) {
                String read = reader != null ? reader.textNow(file) : readText(file);
                text = read == null ? "" : read;
                texts.put(file, text);
            }
            out.add(AdeReviewComments.item(file, AdeReviewed.key(folder, file), t, text));
        }
        return out;
    }

    private static @Nullable String readText(Path file) {
        try {
            return java.nio.file.Files.isRegularFile(file)
                            && java.nio.file.Files.size(file) <= com.editora.agent.AcpFsGuard.MAX_READ_BYTES
                    ? java.nio.file.Files.readString(file)
                    : null;
        } catch (java.io.IOException | java.io.UncheckedIOException e) {
            return null;
        }
    }

    /** Enter: opens the selected hunk's first changed line, or the selected file, in the IDE. */
    void openSelected() {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row instanceof HunkRow h) {
            host.openInIde(h.file(), h.hunk().firstLine());
        } else if (row instanceof FileRow f) {
            host.openInIde(f.file(), 1);
        } else {
            host.echo().say(tr("ade.diff.noHunk"));
        }
    }

    /** After a Keep or Undo the next hunk is selected, so K K K walks the list. */
    private void moveAfterAction(HunkRow done) {
        int at = list.getItems().indexOf(done);
        if (at >= 0) {
            list.getSelectionModel().select(at);
            moveHunk(1);
        }
    }

    /** What tells a branch hunk from another in the kept fold: its file, place and lines. Pure. */
    static String key(Path file, AdeHunks.Hunk h) {
        return file + "\u0000" + h.oldStart() + "\u0000" + h.newStart() + "\u0000"
                + String.join("", h.oldLines()).hashCode() + "\u0000"
                + String.join("", h.newLines()).hashCode();
    }

    /** The worktree a chat works in, or null for a chat in its project itself. */
    private static @Nullable Path worktree(SessionRecord r) {
        String folder = r.worktreeFolder();
        String base = r.baseBranch();
        if (folder == null || folder.isBlank() || base == null || base.isBlank()) {
            return null;
        }
        try {
            return Path.of(folder);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String base(SessionRecord r) {
        return r.baseBranch() == null ? "" : r.baseBranch();
    }

    // --- the list's rows ------------------------------------------------------------------------------------------

    /** A row: a file's head, a hunk (its head with Keep and Undo, then its lines), or a note. */
    private final class Cell extends ListCell<Row> {
        @Override
        protected void updateItem(@Nullable Row row, boolean empty) {
            super.updateItem(row, empty);
            setText(null);
            if (empty || row == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            switch (row) {
                case FileRow f -> {
                    setGraphic(fileHead(f));
                    setAccessibleText(
                            collapsed.contains(f.file()) ? spoken(f) + " " + tr("ade.diff.fileFolded") : spoken(f));
                }
                case HunkRow h -> {
                    setGraphic(hunk(h));
                    setAccessibleText(spoken(h));
                }
                case NoteRow n -> {
                    Label l = new Label(n.text());
                    l.getStyleClass().add("ade-placeholder");
                    l.setWrapText(true);
                    setGraphic(l);
                    setAccessibleText(n.text());
                }
            }
        }

        /** A file's head, as wide as what shows and in place while the code scrolls ({@link InViewCard}). */
        private Node fileHead(FileRow f) {
            Label name = new Label(f.name());
            name.getStyleClass().add("ade-diff-file");
            name.setMinWidth(0);
            // A deep path gives up its folders first, never its name; the whole path is the tooltip (W22).
            name.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
            ControlNames.tip(name, f.file().toString());
            FileHead head = new FileHead(name);
            if (!f.reviewed()) {
                // The fold (← and → in the list): a reviewed file's hunks are folded away already.
                boolean folded = collapsed.contains(f.file());
                Button fold = new Button();
                Node chevron = Icons.chevronRight();
                chevron.setRotate(folded ? 0 : 90);
                fold.setGraphic(chevron);
                fold.getStyleClass().addAll("flat", "small", "ade-diff-fold");
                fold.setMinWidth(Button.USE_PREF_SIZE); // a long path is cut, not the arrow
                fold.setFocusTraversable(false);
                String what = tr(folded ? "ade.diff.expandFile" : "ade.diff.collapseFile");
                Icons.name(fold, what);
                ControlNames.tip(fold, tr(folded ? "ade.diff.expandFile.tip" : "ade.diff.collapseFile.tip"));
                fold.setOnAction(e -> {
                    list.getSelectionModel().select(f);
                    setCollapsed(f.file(), !folded);
                });
                head.words.getChildren().addFirst(fold);
            }
            for (Node count : AgentDiffView.counts(f.added(), f.removed())) {
                ((Label) count).setMinWidth(Label.USE_PREF_SIZE);
                head.words.getChildren().add(count);
            }
            if (!f.detail().isEmpty()) {
                Label detail = new Label(f.detail());
                detail.getStyleClass().add("ade-diff-detail");
                head.words.getChildren().add(detail);
            }
            if (f.reviewed()) {
                Label done = new Label(tr("ade.diff.reviewed"));
                done.setGraphic(Icons.check());
                done.getStyleClass().add("ade-diff-reviewed");
                done.setMinWidth(Label.USE_PREF_SIZE);
                head.buttons.getChildren().add(done);
            }
            boolean readOnly = current != null && current.kind().readOnly(); // a commit (T10): nothing to act on
            if (readOnly) {
                return new InViewCard(list, head);
            }
            if (!f.reviewed()) {
                // The file's own Keep and Undo (W23): K and U on the file row, said in their tooltips.
                Button keep = keyButton("ade.diff.keep", "ade.diff.keepFile.tip");
                keep.setOnAction(e -> {
                    list.getSelectionModel().select(f);
                    keepSelected();
                });
                Button undo = keyButton("ade.diff.undo", "ade.diff.undoFile.tip");
                undo.setOnAction(e -> {
                    list.getSelectionModel().select(f);
                    undoSelected();
                });
                head.buttons.getChildren().addAll(keep, undo);
            }
            if (historied.contains(f.file().toAbsolutePath().normalize())) {
                // A file's History (T3): its versions by turn, and Restore This File to Here.
                Button past = keyButton("ade.diff.history", "ade.diff.history.tip");
                past.getStyleClass().add("ade-diff-history");
                past.setOnAction(e -> {
                    list.getSelectionModel().select(f);
                    historyOfSelected();
                });
                head.buttons.getChildren().add(past);
            }
            Button mark = keyButton(
                    f.reviewed() ? "ade.diff.unmarkReviewed" : "ade.diff.markReviewed", "ade.diff.markReviewed.tip");
            mark.setOnAction(e -> {
                list.getSelectionModel().select(f);
                toggleReviewed();
            });
            mark.setMinWidth(Button.USE_COMPUTED_SIZE); // the longest: cut if even a line of its own is too short
            head.buttons.getChildren().add(mark);
            if (f.reviewed()) {
                head.getStyleClass().add("ade-diff-file-reviewed");
            }
            return new InViewCard(list, head);
        }

        /** A hunk: its head, in view as a file's is, then its lines, as wide as the longest. */
        private Node hunk(HunkRow h) {
            Label where = new Label(tr("agent.diff.hunk", h.hunk().firstLine()));
            where.getStyleClass().add("ade-diff-hunk-line");
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button keep = keyButton(h.kept() ? "ade.diff.unkeep" : "ade.diff.keep", "ade.diff.keepHunk.tip");
            keep.setOnAction(e -> {
                list.getSelectionModel().select(h);
                keepSelected();
            });
            Button undo = keyButton("ade.diff.undo", "ade.diff.undoHunk.tip");
            undo.setOnAction(e -> {
                list.getSelectionModel().select(h);
                undoSelected();
            });
            HBox head = UiZoom.spacing(new HBox(where, gap), 6);
            if (h.kept()) {
                Label kept = new Label(tr("ade.diff.kept"));
                kept.getStyleClass().add("ade-diff-kept");
                head.getChildren().add(kept);
            }
            if (current != null && current.kind().readOnly()) {
                keep.setVisible(false); // a commit (T10) is read, not kept or undone
                keep.setManaged(false);
                undo.setVisible(false);
                undo.setManaged(false);
            } else if (wide && !h.kept()) {
                // A comment on the hunk's first changed line (C); a double-click on a line comments on that line.
                Button comment = keyButton("ade.review.comment.button", "ade.review.comment.tip");
                comment.setOnAction(e -> {
                    list.getSelectionModel().select(h);
                    openComment(h.file(), h.hunk().firstLine());
                });
                head.getChildren().add(comment);
            }
            head.getChildren().addAll(keep, undo);
            head.setAlignment(Pos.CENTER_LEFT);
            head.getStyleClass().add("ade-diff-hunk-head");
            VBox box = new VBox(new InViewCard(list, head));
            box.getStyleClass().add("agent-diff");
            if (!h.kept()) {
                addLines(box, h.file(), h.hunk());
            }
            return box;
        }

        /**
         * A row's small flat button, out of Tab (its key in the list does what it does), with a tooltip that names the
         * key (W23). Never cut: in a narrow pane the words beside it give way.
         */
        private Button keyButton(String text, String tip) {
            Button b = new Button(tr(text));
            b.getStyleClass().addAll("flat", "small");
            b.setFocusTraversable(false);
            b.setMinWidth(Button.USE_PREF_SIZE);
            // One tooltip per text, shared by every row's button: a cell redraws its buttons on each update, and a
            // Tooltip (a popup window) made per button per redraw would cost the list's scrolling.
            b.setTooltip(keyTips.computeIfAbsent(tip, t -> ControlNames.tooltip(tr(t))));
            return b;
        }

        private void addLines(VBox box, Path file, AdeHunks.Hunk h) {
            List<String> old = h.oldLines();
            List<String> next = h.newLines();
            int head = 0;
            while (head < old.size() && head < next.size() && old.get(head).equals(next.get(head))) {
                head++;
            }
            int tail = 0;
            while (tail < old.size() - head
                    && tail < next.size() - head
                    && old.get(old.size() - 1 - tail).equals(next.get(next.size() - 1 - tail))) {
                tail++;
            }
            List<CodeSnippets.Row> lines = new ArrayList<>();
            // Review mode: each line's number in the new text (0: a removed line) and the line a comment on it goes to.
            List<int[]> numbers = new ArrayList<>();
            int at = h.newStart();
            for (int i = 0; i < head; i++) {
                numbers.add(new int[] {at + i + 1, at + i + 1});
                lines.add(line(' ', old.get(i), at + i + 1));
            }
            for (int i = head; i < old.size() - tail; i++) {
                numbers.add(new int[] {0, Math.max(1, at + head + 1)});
                lines.add(line('-', old.get(i), 0));
            }
            Set<Integer> missed = untestedOf(file);
            for (int i = head; i < next.size() - tail; i++) {
                numbers.add(new int[] {at + i + 1, at + i + 1});
                CodeSnippets.Row added = line('+', next.get(i), at + i + 1);
                if (missed.contains(at + i + 1)) {
                    markUntested(added.node());
                }
                lines.add(added);
            }
            for (int i = next.size() - tail; i < next.size(); i++) {
                numbers.add(new int[] {at + i + 1, at + i + 1});
                lines.add(line(' ', next.get(i), at + i + 1));
            }
            int shown = Math.min(lines.size(), MAX_HUNK_LINES);
            List<CodeSnippets.Row> rows = lines.subList(0, shown);
            if (wide) {
                addWide(box, file, rows, numbers);
            } else {
                List<ReviewThread> threads =
                        threadsByFile.getOrDefault(file.toAbsolutePath().normalize(), List.of());
                for (int i = 0; i < rows.size(); i++) {
                    box.getChildren().add(rows.get(i).node());
                    int number = numbers.get(i)[0];
                    for (ReviewThread t : threads) {
                        if (number > 0 && t.anchor().line() + 1 == number) {
                            box.getChildren().add(bubble(t));
                        }
                    }
                }
            }
            if (lines.size() > shown) {
                Label more = new Label(tr("agent.diff.more", lines.size() - shown));
                more.getStyleClass().add("agent-diff-more");
                box.getChildren().add(more);
            }
            // Coloured by the file's language as the tool cards' changes are, the cell's rows only (the list builds
            // cells for the rows it shows), off the FX thread and kept by content for the next time it is built.
            CodeSnippets.colour(file.toString(), List.copyOf(rows));
        }

        /**
         * One line of a hunk. In review mode its number in the new text ({@code number}, 0 for a removed line) leads its
         * gutter: in the line's own text, not a label beside it, so a line is one node as in the Diff pane and a wide
         * cell costs no more to build than a narrow one.
         */
        private CodeSnippets.Row line(char kind, String text, int number) {
            String body = text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
            CodeSnippets.CodeLine node;
            if (wide) {
                String mark = kind == '+' ? "+ " : kind == '-' ? "- " : "  ";
                node = new CodeSnippets.CodeLine(wideGutter(number) + mark, body, false);
                node.getStyleClass().addAll("agent-diff-line", AgentDiffView.styleOf(kind));
            } else {
                node = AgentDiffView.codeLine(kind, body, false);
            }
            return new CodeSnippets.Row(kind, body, 0, node);
        }

        /**
         * Review mode's lines (P8): each with its number in the new text in a gutter, a double-click comments on it, the
         * open review threads under the line they sit on, and the comment field under the line it is being written
         * on. Only for the cells the list shows, as the lines themselves.
         */
        private void addWide(VBox box, Path file, List<CodeSnippets.Row> rows, List<int[]> numbers) {
            Path key = file.toAbsolutePath().normalize();
            List<ReviewThread> threads = threadsByFile.getOrDefault(key, List.of());
            boolean editing = commentFile != null
                    && commentFile.toAbsolutePath().normalize().equals(key);
            boolean placed = false;
            for (int i = 0; i < rows.size(); i++) {
                int number = numbers.get(i)[0];
                int target = numbers.get(i)[1];
                Node line = rows.get(i).node();
                line.getStyleClass().add("ade-diff-wide-line");
                line.setOnMouseClicked(e -> {
                    if (e.getClickCount() == 2 && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                        e.consume();
                        openComment(file, target);
                    }
                });
                box.getChildren().add(line);
                if (number > 0) {
                    for (ReviewThread t : threads) {
                        if (t.anchor().line() + 1 == number) {
                            box.getChildren().add(bubble(t));
                        }
                    }
                }
                VBox editor = commentEditor;
                if (editing && !placed && editor != null && target == commentLine) {
                    box.getChildren().add(new InViewCard(list, editor));
                    placed = true;
                }
            }
        }

        /**
         * An open review thread under its line: who wrote it, its first comment, how many replies, and Sent. As wide as
         * what shows, not as the hunk's longest line, and in place while the code scrolls ({@link InViewCard}).
         */
        private Node bubble(ReviewThread t) {
            com.editora.config.ReviewComment first = t.comments().get(0);
            String name = first.author().kind() == com.editora.config.ReviewAuthor.Kind.USER
                            || first.author().name().isBlank()
                    ? tr("review.author.you")
                    : first.author().name();
            Label who = new Label(name);
            who.getStyleClass().add("ade-review-comment-author");
            Label body = new Label(first.body());
            body.setWrapText(true);
            body.getStyleClass().add("ade-review-comment-body");
            HBox top = UiZoom.spacing(new HBox(who), 6);
            if (t.comments().size() > 1) {
                Label more =
                        new Label(tr("ade.review.comment.replies", t.comments().size() - 1));
                more.getStyleClass().add("ade-review-comment-meta");
                top.getChildren().add(more);
            }
            if (t.severity() != null) {
                // An agent's finding (an AI review's): how much it matters, and what kind it is.
                String kind = t.category() == null || t.category().isBlank()
                        ? severityWord(t.severity())
                        : tr("ade.aiReview.severityKind", severityWord(t.severity()), t.category());
                Label severity = new Label(kind);
                severity.getStyleClass().addAll("ade-review-comment-severity", severityStyle(t.severity()));
                top.getChildren().add(severity);
            }
            if (Long.valueOf(t.updatedAt()).equals(sent.get(t.id()))) {
                Label was = new Label(tr("ade.review.comment.sent"));
                was.getStyleClass().add("ade-review-comment-meta");
                top.getChildren().add(was);
            }
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            Button fixIt = keyButton("ade.aiReview.fix", "ade.aiReview.fix.tip");
            fixIt.getStyleClass().add("ade-review-comment-fix");
            fixIt.setOnAction(e -> fix(t));
            top.getChildren().addAll(gap, fixIt);
            if (t.severity() != null) {
                Button drop = keyButton("ade.aiReview.dismiss", "ade.aiReview.dismiss.tip");
                drop.getStyleClass().add("ade-review-comment-dismiss");
                drop.setOnAction(e -> dismiss(t));
                top.getChildren().add(drop);
            }
            top.setAlignment(Pos.CENTER_LEFT);
            VBox box = UiZoom.spacing(UiZoom.padding(new VBox(top, body), 6, 8, 6, 8), 2);
            box.getStyleClass().add("ade-review-comment");
            box.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
            box.setAccessibleText(tr("ade.review.comment.spoken", name, first.body()));
            return new InViewCard(list, box);
        }
    }

    /**
     * A file's head: what changed on the left, its buttons at the right end, whole. The path is cut to make room for
     * them; where less than {@link #LEAST_WORDS} would be left (the pane at its least width) the buttons take a second
     * line instead.
     */
    private static final class FileHead extends Region {
        private static final double LEAST_WORDS = 96;

        private final HBox words;
        private final HBox buttons = UiZoom.spacing(new HBox(), 6);

        FileHead(Label name) {
            words = UiZoom.spacing(new HBox(name), 6);
            words.setAlignment(Pos.CENTER_LEFT);
            buttons.setAlignment(Pos.CENTER_RIGHT);
            getChildren().addAll(words, buttons);
        }

        private double gap() {
            return buttons.getChildren().isEmpty() ? 0 : snapSpaceX(UiZoom.px(6));
        }

        private boolean oneLine(double width) {
            return width - buttons.prefWidth(-1) - gap() >= Math.min(words.prefWidth(-1), UiZoom.px(LEAST_WORDS));
        }

        @Override
        protected double computePrefWidth(double height) {
            return words.prefWidth(-1) + gap() + buttons.prefWidth(-1);
        }

        @Override
        protected double computePrefHeight(double width) {
            double first = words.prefHeight(-1);
            double second = buttons.prefHeight(-1);
            return width < 0 || oneLine(width) ? Math.max(first, second) : first + second;
        }

        @Override
        protected void layoutChildren() {
            double width = getWidth();
            double wanted = Math.min(width, buttons.prefWidth(-1));
            if (oneLine(width)) {
                words.resizeRelocate(0, 0, Math.max(0, width - wanted - gap()), getHeight());
                buttons.resizeRelocate(width - wanted, 0, wanted, getHeight());
            } else {
                double first = words.prefHeight(-1);
                words.resizeRelocate(0, 0, width, first);
                buttons.resizeRelocate(width - wanted, first, wanted, Math.max(0, getHeight() - first));
            }
        }
    }

    /** The style class of a finding's severity: a blocker is a problem (red), an important one a warning (amber). */
    static String severityStyle(ReviewThread.Severity severity) {
        return switch (severity) {
            case BLOCKER -> "severity-problem";
            case IMPORTANT -> "severity-warn";
            case MINOR -> "severity-minor";
            case NIT -> "severity-nit";
        };
    }

    /** A finding's severity as the Diff pane names it: "Blocker", "Important", "Minor", "Nit". */
    static String severityWord(ReviewThread.Severity severity) {
        return tr("ade.aiReview.severity." + severity.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** What a screen reader says for a file's head: its counts, whether it is reviewed, and the R key. Pure. */
    static String spoken(FileRow f) {
        return tr(
                f.reviewed() ? "ade.diff.fileSpokenReviewed" : "ade.diff.fileSpoken", f.name(), f.added(), f.removed());
    }

    /** What a screen reader says for a hunk: where, how much, whether kept, and the keys. Pure. */
    static String spoken(HunkRow h) {
        return tr(
                h.kept() ? "ade.diff.hunkSpokenKept" : "ade.diff.hunkSpoken",
                String.valueOf(h.file().getFileName()),
                h.hunk().firstLine(),
                h.hunk().added(),
                h.hunk().removed());
    }

    // --- for tests ----------------------------------------------------------------------------------------------

    /** Every row, a folded file's hunks too. */
    List<Row> rows() {
        return List.copyOf(all);
    }

    ListView<Row> list() {
        return list;
    }

    /** The scope shown, or null. */
    @Nullable
    Scope scope() {
        return current;
    }

    ReviewScopeBar scopeBar() {
        return bar;
    }

    /** Collapse All's button (Expand All once every file is folded). */
    Button foldAllButton() {
        return foldAll;
    }

    /** Go to File's button. */
    Button filesButton() {
        return filesButton;
    }

    /** The Diff pane's Open review button (P8). */
    Button openReviewButton() {
        return openReview;
    }

    /** The comment field while one is open (review mode, P8), else null. */
    javafx.scene.control.@Nullable TextArea commentField() {
        return commentFile == null ? null : commentText;
    }

    /** The 1-based line the open comment field is on, or 0. */
    int commentLine() {
        return commentFile == null ? 0 : commentLine;
    }

    ComboBox<Scope> turnBox() {
        return turnBox;
    }

    Button sendButton() {
        return send;
    }

    /** AI Review's button (Stop while the chat's review runs). */
    Button reviewButton() {
        return reviewButton;
    }

    /** What the bar says while the chat's AI review runs; "" when none does. */
    String reviewStatus() {
        return reviewBar.isVisible() ? reviewStatus.getText() : "";
    }

    int waitingComments() {
        return waitingComments;
    }

    int readings() {
        return readings;
    }

    /** How many files the readings of the chat shown read from the disk or a buffer (tests). */
    int fileReads() {
        return reads.reads().get();
    }

    String placeholderText() {
        return placeholder.getText();
    }

    /** Whether it listens to a chat's transcript (a hidden pane listens to none). */
    boolean listening() {
        return model != null;
    }

    /** Whether a reading is waiting for the chat to settle. */
    boolean settling() {
        return settle.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }
}
