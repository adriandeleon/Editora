package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.util.Duration;

import com.editora.base.PathDisplay;
import com.editora.editor.EditorBuffer;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.perf.AfterFirstPaint;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.search.Globs;
import com.editora.search.LineMatch;
import com.editora.search.MultiFileSearch;
import com.editora.search.Ripgrep;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import com.editora.text.EncryptedNames;
import com.editora.text.SearchMatcher;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Find-in-Files feature (the multi-file search tool window + replace-in-files + the ripgrep/walker backend
 * selection), extracted from {@link MainController} via the {@link CoordinatorHost} pattern. Owns the
 * {@link SearchService} + the {@link SearchPanel}; {@code MainController} keeps the {@code ToolWindow}
 * (built with {@link #panel()}), the search history store, and the {@code search.*}/ripgrep command
 * registrations (which route their apply through {@link #applyRipgrepSupport()} / their action through
 * {@link #openToggle()}).
 */
final class SearchCoordinator {

    @FunctionalInterface
    interface ReplaceConfirmation {

        boolean confirm(int fileCount);
    }

    /** Window hooks beyond {@link CoordinatorHost} (project root, open-in-editor, the Search tool window). */
    interface Ops {
        /** This window's project root, or {@code null} for the no-project window (current-folder fallback). */
        Path projectRoot();

        /** Opens {@code file} and jumps to {@code line}/{@code col}; keeps focus in the results on a preview. */
        void openMatch(Path file, int line, int col, boolean focusEditor);

        boolean isToolWindowOpen();

        void openToolWindow();

        void closeToolWindow();

        /** The open buffer for {@code file}, or {@code null} if it isn't open (replace then rewrites disk). */
        @Nullable
        EditorBuffer bufferForPath(Path file);

        /** True while {@code buffer}'s real content is still being loaded. */
        default boolean isBufferLoading(EditorBuffer buffer) {
            return false;
        }

        /** Captures local history before a closed file is rewritten. */
        default void recordHistory(Path file, String content, Consumer<Boolean> completion) {
            completion.accept(true);
        }

        /** Orders this rewrite with saves from every window. */
        DocumentWriteSequencer.Ticket beginDocumentWrite(Path file);

        /** Records a run query into the persistent search history. */
        void recordSearch(String query);

        /** The current persistent search-history entries (most-recent-first), for the query dropdown. */
        ObservableList<String> searchHistory();

        /** Updates the Settings → Search found/not-found status row after an rg probe. */
        void syncRipgrepStatus(boolean found);
    }

    @FunctionalInterface
    interface MatchOpener {
        void open(Path file, int line, int col, boolean focusEditor);
    }

    @FunctionalInterface
    interface HistoryRecorder {
        void record(Path file, String content, Consumer<Boolean> completion);
    }

    record Navigation(
            Supplier<Path> projectRoot,
            MatchOpener openMatch,
            BooleanSupplier toolWindowOpen,
            Runnable openToolWindow,
            Runnable closeToolWindow) {}

    record ReplaceSupport(
            Function<Path, @Nullable EditorBuffer> bufferForPath,
            Predicate<EditorBuffer> bufferLoading,
            HistoryRecorder recordHistory,
            Function<Path, DocumentWriteSequencer.Ticket> beginDocumentWrite) {}

    record Persistence(
            Consumer<String> recordSearch,
            Supplier<ObservableList<String>> searchHistory,
            Consumer<Boolean> syncRipgrepStatus) {}

    /** Builds the production adapter without another long anonymous class in {@link MainController}. */
    static Ops ops(Navigation navigation, ReplaceSupport replace, Persistence persistence) {
        return new Ops() {
            @Override
            public Path projectRoot() {
                return navigation.projectRoot().get();
            }

            @Override
            public void openMatch(Path file, int line, int col, boolean focusEditor) {
                navigation.openMatch().open(file, line, col, focusEditor);
            }

            @Override
            public boolean isToolWindowOpen() {
                return navigation.toolWindowOpen().getAsBoolean();
            }

            @Override
            public void openToolWindow() {
                navigation.openToolWindow().run();
            }

            @Override
            public void closeToolWindow() {
                navigation.closeToolWindow().run();
            }

            @Override
            public @Nullable EditorBuffer bufferForPath(Path file) {
                return replace.bufferForPath().apply(file);
            }

            @Override
            public boolean isBufferLoading(EditorBuffer buffer) {
                return replace.bufferLoading().test(buffer);
            }

            @Override
            public void recordHistory(Path file, String content, Consumer<Boolean> completion) {
                replace.recordHistory().record(file, content, completion);
            }

            @Override
            public DocumentWriteSequencer.Ticket beginDocumentWrite(Path file) {
                return replace.beginDocumentWrite().apply(file);
            }

            @Override
            public void recordSearch(String query) {
                persistence.recordSearch().accept(query);
            }

            @Override
            public ObservableList<String> searchHistory() {
                return persistence.searchHistory().get();
            }

            @Override
            public void syncRipgrepStatus(boolean found) {
                persistence.syncRipgrepStatus().accept(found);
            }
        };
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final SearchService service = new SearchService();
    private final ExecutorService replaceExecutor;
    private final ReplaceConfirmation replaceConfirmation;
    private final AtomicBoolean shutdown = new AtomicBoolean();
    private final Set<ReplaceJob> queuedReplaces = ConcurrentHashMap.newKeySet();
    /** The Find in Files panel, built on its first use (the tool window's first open, or a search). */
    private @Nullable SearchPanel panel;

    private final SearchPanel.Actions panelActions;
    /**
     * This window's copy of the shared search history, the list the query combo is bound to. The combo is
     * bound to a copy rather than to the shared list because that list outlives the window and is changed by
     * every window: this way the control only ever listens to a list its own window owns, and other windows'
     * changes arrive through one explicit step, {@link #refreshHistory()}, which replaces the copy as a whole
     * and only when it differs.
     */
    private final ObservableList<String> historyView = FXCollections.observableArrayList();

    private @Nullable SearchInFilesPopup popup; // lazily built on first use of the popup command

    /** The popup's own line of searches, so it and the tool window never supersede each other. */
    private final SearchService.Channel popupChannel = service.newChannel();

    private static ExecutorService newReplaceExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "replace-in-files");
            t.setDaemon(true);
            return t;
        });
    }

    private @Nullable List<String> ripgrepProbedCommand = null;
    /** The command a probe is queued or running for (FX thread); {@code null} when none is. */
    private @Nullable List<String> ripgrepProbeInFlight = null;

    private volatile boolean ripgrepAvailable = false;
    private boolean backendRipgrep = false; // effective backend, pushed to the panel + the popup's badge

    SearchCoordinator(CoordinatorHost host, Ops ops) {
        this(host, ops, newReplaceExecutor(), count -> showReplaceConfirmation(host, count));
    }

    SearchCoordinator(
            CoordinatorHost host, Ops ops, ExecutorService replaceExecutor, ReplaceConfirmation replaceConfirmation) {
        this.host = host;
        this.ops = ops;
        this.replaceExecutor = Objects.requireNonNull(replaceExecutor, "replaceExecutor");
        this.replaceConfirmation = Objects.requireNonNull(replaceConfirmation, "replaceConfirmation");
        this.panelActions = new SearchPanel.Actions() {
            @Override
            public void search(SearchQuery query, String includeGlobs, String excludeGlobs) {
                runFileSearch(query, includeGlobs, excludeGlobs);
            }

            @Override
            public void openMatch(Path file, int line, int col, boolean focusEditor) {
                ops.openMatch(file, line, col, focusEditor);
            }

            @Override
            public void replaceAll(
                    SearchQuery query,
                    String includeGlobs,
                    String excludeGlobs,
                    String replacement,
                    List<Path> files,
                    Map<Path, List<LineMatch>> leftOut) {
                replaceShownResults(query, includeGlobs, excludeGlobs, replacement, files, leftOut);
            }

            @Override
            public void recordSearch(String query) {
                ops.recordSearch(query);
                refreshHistory();
            }
        };
    }

    SearchPanel panel() {
        if (panel == null) {
            panel = new SearchPanel(panelActions);
            panel.focusWithinProperty().addListener((o, was, is) -> {
                if (is) {
                    stopFocusRetry(); // the cursor landed: nothing left to ask for (focusQuery)
                }
            });
            panel.setHistory(historyView);
            panel.setBackendActive(backendRipgrep);
            refreshScope();
        }
        return panel;
    }

    /** The off-thread multi-file search service (also used by the MCP {@code findInFiles} bridge). */
    SearchService service() {
        return service;
    }

    /**
     * Brings the query dropdown up to date with the shared search history: at startup, after this window
     * records a query, and when another window does (see {@code WindowManager}). A no-op when nothing changed.
     */
    void refreshHistory() {
        List<String> shared = ops.searchHistory();
        if (!historyView.equals(shared)) {
            historyView.setAll(shared);
        }
    }

    /** Snapshots every open buffer's live text keyed by absolute path (unsaved edits win over disk). */
    private Map<Path, String> collectOpenBuffers() {
        Map<Path, String> open = new HashMap<>();
        host.forEachBuffer(b -> {
            if (b.getPath() != null) {
                open.put(b.getPath().toAbsolutePath().normalize(), b.getContent());
            }
        });
        return open;
    }

    /**
     * Opens the keyboard-first Find-in-Files popup overlay (the {@code search.inFilesPopup} command). Built
     * lazily; the root field is re-seeded to the current scope on each show, and the query is pre-filled from
     * a single-line editor selection. Reuses the same {@link SearchService} as the tool window.
     */
    void showFindInFilesPopup() {
        showFindInFilesPopup(null);
    }

    /**
     * A folder's Find in Folder… (the Project tree's and the Project Map's row menu): the
     * popup, with its search-root field set to {@code folder}.
     */
    void findInFolder(Path folder) {
        showFindInFilesPopup(folder);
    }

    /** The Project Map's text search's own line of searches: a newer one drops this one's answer, and only this one's. */
    private final SearchService.Channel mapChannel = service.newChannel();

    /**
     * The Project Map's text search ({@code %text}, Map code browser gap 10): {@code query} under {@code folder}, as
     * Find in Files searches (the window's backend, its open buffers' unsaved text), the outcome given once on the
     * FX thread; a superseded search gives nothing.
     */
    void mapTextSearch(SearchQuery query, Path folder, Consumer<SearchService.@Nullable Outcome> answer) {
        service.search(mapChannel, query, folder, collectOpenBuffers(), List.of(), List.of(), answer::accept, null);
    }

    private void showFindInFilesPopup(@Nullable Path folder) {
        if (host.overlayHost() == null) {
            return;
        }
        if (popup == null) {
            popup = new SearchInFilesPopup(host.overlayHost(), new SearchInFilesPopup.Ops() {
                @Override
                public @Nullable Path defaultRoot() {
                    return searchScopeRoot();
                }

                @Override
                public void search(
                        SearchQuery query,
                        @Nullable Path root,
                        String includeGlobs,
                        String excludeGlobs,
                        Consumer<SearchService.Outcome> onResult) {
                    service.search(
                            popupChannel,
                            query,
                            root,
                            collectOpenBuffers(),
                            Globs.split(includeGlobs),
                            Globs.split(excludeGlobs),
                            onResult,
                            null);
                }

                @Override
                public void openMatch(Path file, int line, int col) {
                    ops.openMatch(file, line, col, true);
                }

                @Override
                public void recordSearch(String query) {
                    ops.recordSearch(query);
                    refreshHistory();
                }
            });
        }
        popup.setBackendActive(backendRipgrep);
        popup.show(selectedLineForSearch(), folder);
    }

    /** Runs a multi-file search: open buffers (in-memory) + the active project root, results to the panel. */
    private void runFileSearch(SearchQuery query, String includeGlobs, String excludeGlobs) {
        runFileSearch(query, includeGlobs, excludeGlobs, false);
    }

    /** {@code forStaleReplace}: this is the refresh a Replace All forced, and its status must say so. */
    private void runFileSearch(SearchQuery query, String includeGlobs, String excludeGlobs, boolean forStaleReplace) {
        Map<Path, String> open = collectOpenBuffers();
        // Scope to THIS window's project root, else the active file's folder ("Current Folder").
        Path root = searchScopeRoot();
        refreshScope(); // keep the toolbar's "searching in" label in step with what we search
        String badRegex = query.regex() ? SearchMatcher.regexError(query.text()) : null;
        if (badRegex != null) {
            // Neither backend can run it (ripgrep's hits are re-matched in Java), and "No results" for a
            // pattern that never ran sends the user looking for a typo in the wrong place.
            shown = null;
            panel().showError(badRegex);
            host.setError(badRegex);
            return;
        }
        if (RemoteReadFailure.connectionClosed(root)) {
            // The walk would fail folder by folder and report "No results" for files it never read.
            shown = null;
            panel().showError(RemoteReadFailure.unreadable(root));
            host.setError(RemoteReadFailure.unreadable(root));
            return;
        }
        host.setStatus(tr("search.searching"));
        List<String> include = Globs.split(includeGlobs);
        List<String> exclude = Globs.split(excludeGlobs);
        // Registered so a sweep over a large tree reads as running work rather than going quiet (#770).
        AutoCloseable task = host.startBackgroundTask(tr("search.searching"));
        SearchSnapshot snapshot = new SearchSnapshot(query, include, exclude);
        try {
            submitFileSearch(query, root, open, include, exclude, task, snapshot, forStaleReplace);
        } catch (RuntimeException failed) {
            closeQuietly(task); // never leave "Searching…" counting for a search that was not started
            throw failed;
        }
    }

    private void submitFileSearch(
            SearchQuery query,
            @Nullable Path root,
            Map<Path, String> open,
            List<String> include,
            List<String> exclude,
            AutoCloseable task,
            SearchSnapshot snapshot,
            boolean forStaleReplace) {
        service.search(
                query,
                root,
                open,
                include,
                exclude,
                outcome -> {
                    closeQuietly(task);
                    shown = snapshot; // what the result tree now shows, and so what Replace All may act on
                    panel().setResults(outcome);
                    String summary = outcome.totalMatches() == 0
                            ? tr("search.none")
                            : tr("search.summary", outcome.totalMatches(), outcome.fileCount());
                    host.setStatus(forStaleReplace ? tr("search.replaceStale", summary) : summary);
                },
                // A superseded search never reaches the callback above (the generation guard drops it), so
                // its handle is closed here — otherwise "Searching… (N)" counted up until the window closed.
                () -> closeQuietly(task));
    }

    /** The query and globs a result set was produced by — the only thing Replace All may be applied with. */
    record SearchSnapshot(SearchQuery query, List<String> include, List<String> exclude) {

        SearchSnapshot {
            include = List.copyOf(include);
            exclude = List.copyOf(exclude);
        }

        /** Whether the panel's live fields still describe the search these results came from. */
        boolean matches(SearchQuery liveQuery, String includeGlobs, String excludeGlobs) {
            return query.equals(liveQuery)
                    && include.equals(Globs.split(includeGlobs))
                    && exclude.equals(Globs.split(excludeGlobs));
        }
    }

    /** The search behind the results currently in the panel; null until one has landed. */
    private @Nullable SearchSnapshot shown;

    /**
     * Replace All from the panel. The file list is the <em>shown</em> result set, so it is replaced with the
     * query that produced it — never with whatever the fields say now. If the fields were edited since
     * (text, {@code .*}/{@code Aa}/{@code W}, or the globs) nothing is replaced: the search is re-run with
     * the new fields and the status says so, leaving a preview that matches what a second press will change.
     * Rewriting the old files under the new semantics changed things the preview never showed.
     */
    CompletableFuture<ReplaceResult> replaceShownResults(
            SearchQuery liveQuery, String includeGlobs, String excludeGlobs, String replacement, List<Path> files) {
        return replaceShownResults(liveQuery, includeGlobs, excludeGlobs, replacement, files, Map.of());
    }

    /** As above, leaving alone the matches in {@code leftOut}, which the user took out of the results. */
    CompletableFuture<ReplaceResult> replaceShownResults(
            SearchQuery liveQuery,
            String includeGlobs,
            String excludeGlobs,
            String replacement,
            List<Path> files,
            Map<Path, List<LineMatch>> leftOut) {
        if (shown == null || !shown.matches(liveQuery, includeGlobs, excludeGlobs)) {
            runFileSearch(liveQuery, includeGlobs, excludeGlobs, true);
            return CompletableFuture.completedFuture(new ReplaceResult(0, 0, List.of(), true));
        }
        return replaceInFiles(new Change(shown.query(), replacement, leftOut), files);
    }

    /** Closes a background-task handle; a bookkeeping slip must never break the callback around it. */
    private static void closeQuietly(AutoCloseable task) {
        try {
            task.close();
        } catch (Exception ignored) {
            // The handle only removes a map entry — nothing here is worth failing a search over.
        }
    }

    /**
     * The folder Find in Files searches on disk: this window's project root when a project is open, else the
     * active file's parent folder ("Current Folder"). {@code null} (no project, no saved file) ⇒ only the
     * open buffers are searched.
     */
    private @Nullable Path searchScopeRoot() {
        Path root = ops.projectRoot();
        if (root != null) {
            return root;
        }
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.getPath() != null) {
            return b.getPath().toAbsolutePath().normalize().getParent();
        }
        return null;
    }

    /** Pushes the current search scope folder to the panel's "searching in" label (home-collapsed + tooltip). */
    void refreshScope() {
        if (panel == null) {
            return; // applied when the panel is built
        }
        Path root = searchScopeRoot();
        if (root == null) {
            panel.setScope(tr("search.scopeOpenFiles"), null);
            return;
        }
        String full = root.toString();
        panel.setScope(homeCollapsed(full), full);
    }

    /** Home-collapses an absolute folder path for a scope label (e.g. {@code ~/proj}). */
    private static String homeCollapsed(String full) {
        return PathDisplay.collapseHome(full);
    }

    /**
     * {@code search.inFiles} (the toolbar icon, {@code C-S-f}): puts the cursor in Find in Files' query field, opening
     * the tool window when it is closed; pressed again from inside the window, closes it. It used to close an open
     * window from anywhere, and opening it left the cursor in the editor, so a query typed after Ctrl+Shift+F went into
     * the file. Toolbar buttons take no focus, so a click on the icon right after a search
     * still closes the window.
     */
    void openToggle() {
        boolean open = ops.isToolWindowOpen();
        if (open && panelHasFocus()) {
            stopFocusRetry();
            ops.closeToolWindow();
            return;
        }
        if (!open) {
            refreshScope(); // show the folder we'll search before the first query
            String selection = selectedLineForSearch();
            if (selection != null) {
                panel().setQuery(selection); // pre-fill (and run) from the editor selection
            }
            ops.openToolWindow();
        }
        focusQuery(panel(), FOCUS_TRIES);
    }

    /** How many times, {@link #FOCUS_RETRY} apart, the query field is asked for the cursor before giving up. */
    private static final int FOCUS_TRIES = 10;

    private static final Duration FOCUS_RETRY = Duration.millis(50);

    /** The re-ask {@link #focusQuery} has queued, or {@code null}; stopped once the panel has the cursor. */
    private @Nullable PauseTransition focusRetry;

    /**
     * Puts the cursor in the query field, and asks again a moment later while it is not there. On macOS a window just
     * opened is laid out a pulse or two later, and the editor kept the focus over a request made before that: the
     * shortcut left the cursor in the file. Stops once the panel has it, or after {@code tries}.
     *
     * <p>It asks again only while the panel has not had the cursor since this request: a re-ask still queued once the
     * cursor had landed took it back from wherever the user, or a file's navigation, moved it next (and a second
     * {@code C-S-f} then found it inside and closed the window). The panel's focus listener ({@link #panel()}) stops
     * the queued one when the cursor lands later.
     */
    private void focusQuery(SearchPanel p, int tries) {
        stopFocusRetry();
        p.focusFirstItem();
        if (tries <= 0 || p.isFocusWithin()) {
            return;
        }
        PauseTransition again = new PauseTransition(FOCUS_RETRY);
        again.setOnFinished(e -> {
            if (focusRetry == again) {
                focusRetry = null;
                focusQuery(p, tries - 1);
            }
        });
        focusRetry = again;
        again.play();
    }

    private void stopFocusRetry() {
        PauseTransition r = focusRetry;
        focusRetry = null;
        if (r != null) {
            r.stop();
        }
    }

    /** Whether the keyboard focus is in the Find in Files window. */
    private boolean panelHasFocus() {
        SearchPanel p = panel;
        return p != null && p.isFocusWithin();
    }

    /**
     * The active buffer's selection when it is non-empty and stays on a single line, else {@code null}.
     * Used to pre-fill the find-in-files query from the selected text (the VS Code convention); a
     * multi-line selection isn't a sensible search term, so it returns {@code null} and the query is left
     * untouched.
     */
    private @Nullable String selectedLineForSearch() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return null;
        }
        var area = buffer.getFocusedArea();
        if (area == null) {
            return null;
        }
        String sel = area.getSelectedText();
        if (sel == null || sel.isEmpty() || sel.indexOf('\n') >= 0 || sel.indexOf('\r') >= 0) {
            return null;
        }
        return sel;
    }

    /**
     * Replaces every match of {@code query} with {@code replacement} across {@code files}. Open buffers
     * are edited in-memory (undoable); closed files are rewritten on disk (UTF-8, line endings kept as
     * they live in the text). Asks for confirmation, then re-runs the search to refresh the panel.
     *
     * <p>Nothing is searched on the FX thread (PERF-01, Pauta 6.2.0): the replacement is checked off it before the
     * question, and an open buffer's edits are worked out on the replace worker from a snapshot of its text, then
     * applied on the FX thread as one undo step only to the version they were found in (worked out again, up to
     * {@link #OPEN_REPLACE_TRIES} times, when it was typed into meanwhile).
     */
    CompletableFuture<ReplaceResult> replaceInFiles(SearchQuery query, String replacement, List<Path> files) {
        return replaceInFiles(new Change(query, replacement, Map.of()), files);
    }

    /** What a Replace All does to each file: the matches of {@code query} but {@code leftOut} become the replacement. */
    record Change(SearchQuery query, String replacement, Map<Path, List<LineMatch>> leftOut) {

        /** {@code file}'s text with the matches replaced; null when one to leave alone is not where it was. */
        MultiFileSearch.@Nullable ReplaceResult of(Path file, String text) {
            MultiFileSearch.ReplaceResult result = MultiFileSearch.replaceAllBut(
                    text, query, replacement, MultiFileSearch.UNICODE_CLASSES, leftOut.getOrDefault(file, List.of()));
            return result.count() == MultiFileSearch.MOVED ? null : result;
        }
    }

    private CompletableFuture<ReplaceResult> replaceInFiles(Change change, List<Path> files) {
        SearchQuery query = change.query();
        String replacement = change.replacement();
        if (query == null || query.text() == null || query.text().isEmpty() || files.isEmpty()) {
            return CompletableFuture.completedFuture(new ReplaceResult(0, 0, List.of(), false));
        }
        CompletableFuture<ReplaceResult> completion = new CompletableFuture<>();
        OffFx.then(
                REPLACEMENT_CHECK_SITE,
                () -> Optional.ofNullable(MultiFileSearch.replacementError(query, replacement)),
                checked -> {
                    String badReplacement = checked.ok() && checked.value() != null
                            ? checked.value().orElse(null)
                            : checked.why();
                    if (badReplacement != null) {
                        // Before any file is touched: every file would answer "nothing replaced", which read as
                        // success.
                        host.setError(tr("find.badReplacement", badReplacement));
                        completion.complete(new ReplaceResult(0, 0, List.of(), true));
                        return;
                    }
                    if (!replaceConfirmation.confirm(files.size())) {
                        completion.complete(new ReplaceResult(0, 0, List.of(), true));
                        return;
                    }
                    startReplace(change, files, completion);
                });
        return completion;
    }

    /** {@link com.editora.perf.BlockingSites} names of Replace in Files' work, heard on the thread it runs on. */
    static final String REPLACEMENT_CHECK_SITE = "SearchCoordinator.replacementError";

    static final String OPEN_REPLACE_SITE = "SearchCoordinator.replaceOpenBuffer";

    /** How many times an open buffer's edits are worked out again when it was typed into before they landed. */
    static final int OPEN_REPLACE_TRIES = 3;

    /** Sorts the files into open buffers (snapshotted here, on the FX thread) and closed files, then queues the job. */
    private void startReplace(Change change, List<Path> files, CompletableFuture<ReplaceResult> completion) {
        List<Path> failedFiles = new ArrayList<>();
        List<OpenSnapshot> open = new ArrayList<>();
        List<Path> closed = new ArrayList<>();
        for (Path file : files) {
            try {
                EditorBuffer buffer = ops.bufferForPath(file);
                if (buffer == null) {
                    closed.add(file);
                    continue;
                }
                OpenSnapshot snapshot = OpenSnapshot.of(file, buffer, ops.isBufferLoading(buffer));
                if (snapshot == null) {
                    failedFiles.add(file);
                } else {
                    open.add(snapshot);
                }
            } catch (RuntimeException e) {
                failedFiles.add(file);
            }
        }
        if (open.isEmpty() && closed.isEmpty()) {
            completion.complete(finishReplace(0, 0, failedFiles));
            return;
        }
        ReplaceJob job = new ReplaceJob(change, open, closed, failedFiles, completion);
        queuedReplaces.add(job);
        try {
            replaceExecutor.execute(job);
        } catch (RejectedExecutionException rejected) {
            queuedReplaces.remove(job);
            completeReplace(completion, 0, 0, job.allFailed());
        }
    }

    /**
     * An open buffer's text as Replace in Files found it on the FX thread: the edits are worked out from it off the
     * thread and applied only while the buffer is still at {@code version}.
     */
    record OpenSnapshot(Path file, EditorBuffer buffer, String text, long version) {

        /** Null when the buffer cannot be replaced in (loading, read-only, a truncated load): reported as failed. */
        static @Nullable OpenSnapshot of(Path file, EditorBuffer buffer, boolean loading) {
            if (buffer == null || loading || !buffer.isEditable() || buffer.isTruncatedLoad()) {
                return null;
            }
            return new OpenSnapshot(file, buffer, buffer.getContent(), buffer.docVersion());
        }
    }

    private final class ReplaceJob implements Runnable {

        private final Change change;
        private final List<OpenSnapshot> open;
        private final List<Path> closed;
        private final List<Path> openFailed;
        private final CompletableFuture<ReplaceResult> completion;

        private ReplaceJob(
                Change change,
                List<OpenSnapshot> open,
                List<Path> closed,
                List<Path> openFailed,
                CompletableFuture<ReplaceResult> completion) {
            this.change = change;
            this.open = List.copyOf(open);
            this.closed = List.copyOf(closed);
            this.openFailed = List.copyOf(openFailed);
            this.completion = completion;
        }

        @Override
        public void run() {
            if (!queuedReplaces.remove(this)) {
                return;
            }
            int openTotal = 0;
            int openChanged = 0;
            List<Path> failed = new ArrayList<>(openFailed);
            for (OpenSnapshot snapshot : open) {
                ClosedReplace result =
                        shutdown.get() ? new ClosedReplace(0, false, true) : replaceOpenOffFx(snapshot, change);
                openTotal += result.count();
                if (result.changed()) {
                    openChanged++;
                }
                if (result.failed()) {
                    failed.add(snapshot.file());
                }
            }
            runClosedReplacements(change, closed, openTotal, openChanged, failed, completion);
        }

        /** Every file of the job, as failed: what a job that never ran reports. */
        private List<Path> allFailed() {
            List<Path> failed = new ArrayList<>(openFailed);
            open.forEach(snapshot -> failed.add(snapshot.file()));
            failed.addAll(closed);
            return failed;
        }

        private void abandon() {
            if (!queuedReplaces.remove(this)) {
                return;
            }
            completion.complete(new ReplaceResult(0, 0, allFailed(), false));
        }
    }

    /**
     * On the replace worker: works out an open buffer's edits from {@code snapshot}, then applies them on the FX
     * thread if the buffer is still at that version; if it was typed into meanwhile, takes a new snapshot there and
     * works them out again, up to {@link #OPEN_REPLACE_TRIES} times, then reports the file as failed.
     */
    private static ClosedReplace replaceOpenOffFx(OpenSnapshot snapshot, Change change) {
        OpenSnapshot current = snapshot;
        try {
            for (int tries = OPEN_REPLACE_TRIES; tries > 0 && current != null; tries--) {
                BlockingSites.enter(OPEN_REPLACE_SITE);
                MultiFileSearch.ReplaceResult worked = change.of(current.file(), current.text());
                if (worked == null) {
                    break; // a match to leave alone moved: nothing in this file is replaced
                }
                OpenSnapshot asked = current;
                // The span that differs, worked out here too: the FX thread only applies it.
                EditorBuffer.PreparedEdit prepared =
                        EditorBuffer.PreparedEdit.between(asked.version(), asked.text(), worked.text());
                OpenApplied applied = callOnFx(() -> applyOpen(asked, worked, prepared));
                if (applied.result() != null) {
                    return applied.result();
                }
                current = applied.again();
            }
        } catch (IOException | RuntimeException e) {
            // reported as failed below
        }
        return new ClosedReplace(0, false, true);
    }

    /** What applying on the FX thread came to: a result, or a new snapshot to work the edits out again from. */
    private record OpenApplied(
            @Nullable ClosedReplace result, @Nullable OpenSnapshot again) {}

    /** On the FX thread: applies {@code worked} to the buffer if it is still at the snapshot's version. */
    private static OpenApplied applyOpen(
            OpenSnapshot snapshot, MultiFileSearch.ReplaceResult worked, EditorBuffer.PreparedEdit prepared) {
        EditorBuffer buffer = snapshot.buffer();
        if (buffer.isDisposed()) {
            return new OpenApplied(new ClosedReplace(0, false, true), null);
        }
        if (buffer.docVersion() != snapshot.version()) {
            OpenSnapshot again = OpenSnapshot.of(snapshot.file(), buffer, false);
            return again == null
                    ? new OpenApplied(new ClosedReplace(0, false, true), null)
                    : new OpenApplied(null, again);
        }
        return new OpenApplied(applyOpenEdits(buffer, worked, prepared), null);
    }

    /** Applies edits worked out off the FX thread to an open buffer, as one undo step. */
    private static ClosedReplace applyOpenEdits(
            EditorBuffer buffer, MultiFileSearch.ReplaceResult result, EditorBuffer.PreparedEdit prepared) {
        if (result.count() == 0) {
            return new ClosedReplace(0, false, false);
        }
        // A large-file buffer has no undo: its text goes to Local History first, or the file is left alone
        // and reported with the ones that failed.
        if (!NoUndoGuard.allow(buffer, tr("noUndo.op.replaceInFiles"))) {
            return new ClosedReplace(0, false, true);
        }
        if (!buffer.applyPreparedWholeText(prepared, result.text())) {
            return new ClosedReplace(0, false, true); // the guard's safety copy moved it: not expected, reported
        }
        return new ClosedReplace(result.count(), true, false);
    }

    /**
     * The words of the question before Replace All changes {@code fileCount} files. Its answer: Replace All (0).
     * It has no title of its own: the dialog keeps the one JavaFX gives a confirmation.
     */
    static Confirm.Choice replaceInFilesQuestion(int fileCount) {
        return Confirm.choice(null, null, tr("search.replaceConfirm", fileCount), tr("search.replaceAll"));
    }

    private static boolean showReplaceConfirmation(CoordinatorHost host, int fileCount) {
        Confirm.Choice words = replaceInFilesQuestion(fileCount);
        ButtonType replace = Dialogs.action(words.answer(0));
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, words.message(), replace, cancel));
        confirm.initOwner(host.window());
        confirm.setHeaderText(words.header());
        Dialogs.destructive(confirm, replace);
        return Dialogs.showAndWait(confirm).orElse(cancel) == replace;
    }

    private void runClosedReplacements(
            Change change,
            List<Path> closed,
            int openTotal,
            int openChanged,
            List<Path> openFailed,
            CompletableFuture<ReplaceResult> completion) {
        int diskTotal = 0;
        int diskChanged = 0;
        List<Path> diskFailed = new ArrayList<>();
        for (Path file : closed) {
            if (shutdown.get()) {
                diskFailed.add(file);
                continue;
            }
            ClosedReplace result = replaceClosedCandidate(file, change);
            diskTotal += result.count();
            if (result.changed()) {
                diskChanged++;
            }
            if (result.failed()) {
                diskFailed.add(file);
            }
        }
        int finalTotal = openTotal + diskTotal;
        int finalChanged = openChanged + diskChanged;
        List<Path> finalFailed = new ArrayList<>(openFailed);
        finalFailed.addAll(diskFailed);
        completeReplace(completion, finalTotal, finalChanged, finalFailed);
    }

    private ClosedReplace replaceClosedCandidate(Path file, Change change) {
        try {
            // A file opened since the files were sorted: replaced in its buffer, worked out here (off the FX thread).
            OpenCheck newlyOpened = callOnFx(() -> {
                EditorBuffer buffer = ops.bufferForPath(file);
                return buffer == null
                        ? new OpenCheck(false, null)
                        : new OpenCheck(true, OpenSnapshot.of(file, buffer, ops.isBufferLoading(buffer)));
            });
            if (newlyOpened.open()) {
                OpenSnapshot snapshot = newlyOpened.snapshot();
                return snapshot == null ? new ClosedReplace(0, false, true) : replaceOpenOffFx(snapshot, change);
            }
            try (DocumentWriteSequencer.Ticket ticket = ops.beginDocumentWrite(file)) {
                var outcome = ticket.runIfCurrent(() -> replaceClosedFile(
                        file,
                        change,
                        original -> recordBeforeWrite(file, original),
                        () -> ticket.isCurrent() && noOpenBuffer(file)));
                ClosedReplace replaced = outcome.value(); // set whenever the write ran
                return outcome.executed() && replaced != null ? replaced : new ClosedReplace(0, false, true);
            }
        } catch (IOException | RuntimeException e) {
            return new ClosedReplace(0, false, true);
        }
    }

    private boolean noOpenBuffer(Path file) {
        try {
            return callOnFx(() -> ops.bufferForPath(file) == null);
        } catch (IOException e) {
            return false;
        }
    }

    private static <T> T callOnFx(Supplier<T> task) throws IOException {
        if (Platform.isFxApplicationThread()) {
            return task.get();
        }
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(task.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        try {
            return result.get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while checking open buffers", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IOException("Failed while checking open buffers", cause);
        } catch (TimeoutException e) {
            throw new IOException("Timed out while checking open buffers", e);
        }
    }

    private void completeReplace(
            CompletableFuture<ReplaceResult> completion, int total, int changedFiles, List<Path> failedFiles) {
        Runnable finish = () -> completion.complete(finishReplace(total, changedFiles, failedFiles));
        if (Platform.isFxApplicationThread()) {
            finish.run();
        } else {
            Platform.runLater(finish);
        }
    }

    private void recordBeforeWrite(Path file, String original) {
        CountDownLatch accepted = new CountDownLatch(1);
        AtomicBoolean durable = new AtomicBoolean();
        Platform.runLater(() -> {
            try {
                ops.recordHistory(file, original, success -> {
                    durable.set(Boolean.TRUE.equals(success));
                    accepted.countDown();
                });
            } catch (RuntimeException failure) {
                accepted.countDown();
            }
        });
        try {
            if (!accepted.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out while recording pre-replace history");
            }
            if (!durable.get()) {
                throw new IllegalStateException("Could not make pre-replace history durable");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while recording pre-replace history", e);
        }
    }

    private ReplaceResult finishReplace(int total, int changedFiles, List<Path> failedFiles) {
        if (failedFiles.isEmpty()) {
            host.setStatus(tr("search.replaced", total, changedFiles));
        } else {
            String paths = failedFiles.stream().limit(8).map(Path::toString).collect(Collectors.joining(", "));
            if (failedFiles.size() > 8) {
                paths += ", …";
            }
            host.setError(tr("search.replacePartial", total, changedFiles, failedFiles.size()) + ": " + paths);
        }
        if (panel != null) {
            panel.refresh();
        }
        return new ReplaceResult(total, changedFiles, failedFiles, false);
    }

    record ReplaceResult(int count, int changedFiles, List<Path> failedFiles, boolean cancelled) {

        ReplaceResult {
            failedFiles = List.copyOf(failedFiles);
        }
    }

    record ClosedReplace(int count, boolean changed, boolean failed) {}

    /** Whether a file is open now, and its snapshot when it can be replaced in. */
    private record OpenCheck(boolean open, @Nullable OpenSnapshot snapshot) {}

    /**
     * One open buffer replaced where it is called, the edits worked out in place: the tests' way to drive the
     * apply half. The command never calls it on the FX thread; it works the edits out on the replace worker.
     */
    static ClosedReplace replaceOpenBuffer(
            EditorBuffer buffer, SearchQuery query, String replacement, boolean loading) {
        Path file = buffer.getPath();
        OpenSnapshot snapshot = OpenSnapshot.of(file != null ? file : Path.of(buffer.getTitle()), buffer, loading);
        if (snapshot == null) {
            return new ClosedReplace(0, false, true);
        }
        MultiFileSearch.ReplaceResult worked =
                MultiFileSearch.replaceAll(snapshot.text(), query, replacement, MultiFileSearch.UNICODE_CLASSES);
        return applyOpenEdits(
                buffer, worked, EditorBuffer.PreparedEdit.between(snapshot.version(), snapshot.text(), worked.text()));
    }

    static ClosedReplace replaceClosedFile(
            Path file, SearchQuery query, String replacement, Consumer<String> beforeWrite) {
        return replaceClosedFile(file, query, replacement, beforeWrite, () -> true);
    }

    static ClosedReplace replaceClosedFile(
            Path file, SearchQuery query, String replacement, Consumer<String> beforeWrite, BooleanSupplier commit) {
        return replaceClosedFile(file, new Change(query, replacement, Map.of()), beforeWrite, commit);
    }

    private static ClosedReplace replaceClosedFile(
            Path file, Change change, Consumer<String> beforeWrite, BooleanSupplier commit) {
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            // Its text on disk is ciphertext (or a key's armor): a rewrite would corrupt it, never edit it.
            return new ClosedReplace(0, false, true);
        }
        try {
            String original = Files.readString(file);
            MultiFileSearch.ReplaceResult result = change.of(file, original);
            if (result == null) {
                return new ClosedReplace(0, false, true); // a match to leave alone moved
            }
            if (result.count() == 0) {
                return new ClosedReplace(0, false, false);
            }
            if (!Files.isWritable(file)) {
                // The rewrite is a rename over the target, which the target's own permission bits do not
                // stop. A file the editor would open in View mode is reported, as an open one is — not
                // rewritten because no tab happened to be open.
                return new ClosedReplace(0, false, true);
            }
            beforeWrite.accept(original);
            if (!AtomicFileWrite.replaceIfUnchanged(
                    file,
                    original.getBytes(StandardCharsets.UTF_8),
                    result.text().getBytes(StandardCharsets.UTF_8),
                    commit)) {
                return new ClosedReplace(0, false, true);
            }
            return new ClosedReplace(result.count(), true, false);
        } catch (IOException | RuntimeException e) {
            return new ClosedReplace(0, false, true);
        }
    }

    /**
     * Configures the Find-in-Files backend: ripgrep when the setting is on AND rg is detected on PATH, else
     * the built-in Java walker. Detection runs off the FX thread (it spawns {@code rg --version}); cached per
     * command, and only when the setting is on — with ripgrep off the walker is used without a probe (the
     * Settings page probes for its own status row when it opens). At startup the probe waits for the first
     * painted frame. Run at init + on every settings apply.
     */
    void applyRipgrepSupport() {
        var s = host.settings();
        List<String> cmd = Ripgrep.command(s.getRipgrepCommand());
        boolean enabled = s.isRipgrepSearch();
        if (!enabled || cmd.equals(ripgrepProbedCommand)) {
            boolean effective = enabled && ripgrepAvailable;
            service.setBackend(effective, cmd, s.isSearchRespectGitignore(), enabled);
            applyBackendBadge(effective);
            return;
        }
        if (cmd.equals(ripgrepProbeInFlight)) {
            return; // init and a settings apply before the first paint: one probe answers both
        }
        ripgrepProbeInFlight = cmd;
        AfterFirstPaint.run(() -> {
            Thread t = new Thread(
                    () -> {
                        boolean ok = Ripgrep.detect(cmd);
                        Platform.runLater(() -> {
                            if (cmd.equals(ripgrepProbeInFlight)) {
                                ripgrepProbeInFlight = null;
                            }
                            ripgrepProbedCommand = cmd;
                            ripgrepAvailable = ok;
                            boolean effective = s.isRipgrepSearch() && ok;
                            service.setBackend(effective, cmd, s.isSearchRespectGitignore(), s.isRipgrepSearch());
                            applyBackendBadge(effective); // records it for the popup too, not just the panel
                            ops.syncRipgrepStatus(ok);
                        });
                    },
                    "rg-detect");
            t.setDaemon(true);
            t.start();
        });
    }

    /** Records the effective backend and pushes the "ripgrep" badge to the panel + the popup (if built). */
    private void applyBackendBadge(boolean effective) {
        backendRipgrep = effective;
        if (panel != null) {
            panel.setBackendActive(effective); // else applied when the panel is built
        }
        if (popup != null) {
            popup.setBackendActive(effective);
        }
    }

    /** Probe rg availability off-thread for the current command, delivering the result on the FX thread. */
    void probeRipgrep(Consumer<Boolean> onResult) {
        List<String> cmd = Ripgrep.command(host.settings().getRipgrepCommand());
        Thread t = new Thread(
                () -> {
                    boolean ok = Ripgrep.detect(cmd);
                    Platform.runLater(() -> onResult.accept(ok));
                },
                "rg-detect");
        t.setDaemon(true);
        t.start();
    }

    void shutdown() {
        shutdown.set(true);
        service.shutdown();
        replaceExecutor.shutdownNow();
        for (ReplaceJob queued : List.copyOf(queuedReplaces)) {
            queued.abandon();
        }
    }
}
