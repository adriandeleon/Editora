package com.editora.ui;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import com.editora.command.TextInputKeymap;
import com.editora.editops.PreserveCase;
import com.editora.editor.ControlNames;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.PreviewFind;
import com.editora.editor.notes.NoteAnchors;
import com.editora.perf.BlockingSites;
import com.editora.text.SearchMatcher;
import com.editora.text.SearchMatches;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

import static com.editora.i18n.Messages.tr;

/**
 * A non-modal find/replace bar operating on the currently active {@link EditorBuffer}. Searches
 * incrementally (as you type, debounced), highlights <b>all</b> matches via the buffer's search
 * overlay, supports case-sensitive / regex / whole-word, and shows a "{n} of {total}" count.
 */
public class FindReplaceBar extends HBox {

    private final Supplier<EditorBuffer> activeBuffer;
    private final Consumer<String> status;

    private final TextField findField = new TextField();
    private final TextField replaceField = new TextField();
    private final CheckBox caseSensitive = new CheckBox("Aa");
    private final CheckBox regex = new CheckBox(".*");
    private final CheckBox wholeWord = new CheckBox("W");
    private final CheckBox preserveCase = new CheckBox("AB");
    private final CheckBox inSelection = new CheckBox(tr("find.inSelection.short"));
    private final Label countLabel = new Label();

    private final PauseTransition debounce = new PauseTransition(Duration.millis(150));
    /** Debounced re-highlight after the buffer is edited while the bar is open (separate from the query
     *  debounce so an edit re-highlights without moving the caret/selection). */
    private final PauseTransition editDebounce = new PauseTransition(Duration.millis(150));
    /** Subscription to the searched buffer's text changes (live while the bar is shown); null when hidden. */
    private @Nullable Subscription textSub;

    /**
     * The matches being shown: all of them for an ordinary result, else the page around the active one (see
     * {@link SearchMatcher#around}) — a query that matches millions of times is never held, or even
     * counted, in full.
     */
    private SearchMatches matches = SearchMatches.EMPTY;

    private int activeIndex = -1;
    /** The document version and query {@link #matches} were found for; null when there are none. */
    private @Nullable SearchKey matchesKey;

    private record SearchKey(long version, SearchMatcher.Query query) {}

    /**
     * This window's bar's one daemon thread, gone after 30 s idle. It was one thread for every window, so a long
     * Replace All in one window held up Find in all the others. A bar's searches and replaces still run in order.
     */
    private final ExecutorService searchPool =
            new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
                Thread thread = new Thread(task, "find-search");
                thread.setDaemon(true);
                return thread;
            });

    /** The thread this bar searches on (tests). */
    ExecutorService searchPool() {
        return searchPool;
    }

    /**
     * Every search, Replace and Replace All runs on {@link #searchPool} over a snapshot of the text and lands
     * on the FX thread (PERF-01, Pauta 6.2.0: no searching of any size there; a search of a 45 MB buffer took a
     * third of a second, again after every edit made with the bar open). The latest request wins; a result is
     * applied only to the document version it was found in.
     */
    private int pageSize = SearchMatcher.DEFAULT_PAGE;

    private LatestOnly searcher = new LatestOnly(searchPool, Platform::runLater);
    /** Replace and Replace All's work: separate from {@link #searcher}, so a search never drops an edit. */
    private LatestOnly replacer = new LatestOnly(searchPool, Platform::runLater);
    /** True while a Replace or Replace All is being worked out: a second press starts nothing. */
    private boolean replacing;
    /** How many times Replace All works its edits out again when the document changed before they landed. */
    static final int REPLACE_TRIES = 3;

    /** {@link com.editora.perf.BlockingSites} names of the bar's work, heard on the thread it runs on. */
    static final String SEARCH_SITE = "FindReplaceBar.search";

    static final String REPLACE_SITE = "FindReplaceBar.replace";
    static final String REPLACE_ALL_SITE = "FindReplaceBar.replaceAll";
    /** The buffer {@link #matches}, the edit subscription and the scope belong to; null while hidden. */
    private @Nullable EditorBuffer boundBuffer;
    /** True when the last search was abandoned part-way (time budget or regex stack depth). */
    private boolean searchIncomplete;
    /** True while {@link #resetScope} switches "Sel" off, so its listener does not re-search. */
    private boolean resettingScope;

    private int searchAnchor; // caret offset when the search started — incremental jumps anchor here
    /** Invoked on Alt+Enter in the find field to turn all matches into carets (wired by MainController). */
    private @Nullable Runnable onSelectAllMatches;

    /**
     * Find-in-selection scope as {@code [scopeStart, scopeEnd)}, or -1/-1 for the whole document. Kept
     * accurate across edits (ours and the user's) by {@link NoteAnchors#shiftRange} in the text-change
     * subscription, so the scope tracks its content rather than freezing to stale offsets.
     */
    private int scopeStart = -1;

    private int scopeEnd = -1;

    public FindReplaceBar(Supplier<EditorBuffer> activeBuffer, Consumer<String> status) {
        this.activeBuffer = activeBuffer;
        this.status = status;
        getStyleClass().add("find-bar");
        setAlignment(Pos.CENTER_LEFT);
        setVisible(false);
        setManaged(false);
        wire();
    }

    /** The fields' and options' own behaviour, which holds from the start; the controls around them come later. */
    private void wire() {
        // The match options act on the find query: off while the Find field is empty (see build).
        BooleanBinding noQuery = findField.textProperty().isEmpty();
        caseSensitive.disableProperty().bind(noQuery);
        regex.disableProperty().bind(noQuery);
        wholeWord.disableProperty().bind(noQuery);
        preserveCase.disableProperty().bind(noQuery);
        // The options' commands are offered from the start, before the controls around them are built.
        PanelCommands.bindFindOptions(this, caseSensitive, regex, wholeWord);
        FocusCommands.bindIf(this, "find.togglePreserveCase", PanelCommands.toggle(preserveCase));
        FocusCommands.bindIf(this, "find.toggleInSelection", PanelCommands.toggle(inSelection));
        findField.setOnAction(e -> findNext());
        findField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                hideBar();
            } else if (e.getCode() == KeyCode.ENTER
                    && e.isShiftDown()
                    && !e.isAltDown()
                    && !e.isControlDown()
                    && !e.isMetaDown()) {
                // Shift+Enter steps back, as Enter steps forward: the field's own action fires on a plain
                // Enter only, so the previous match had no key in the field.
                findPrevious();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER && e.isAltDown() && onSelectAllMatches != null) {
                // Alt+Enter: turn every match into a caret (VS Code selectAllMatches).
                onSelectAllMatches.run();
                e.consume();
            }
        });
        // The configured keymap's caret/editing chords (C-a/C-e/C-k/C-y, Ctrl+V/X/C/Z/A…) act on these
        // fields. The scene-level KeyDispatcher leaves every such chord to a focused text field instead of
        // running it against the document; this is what then handles it. Find's own chords are find.*
        // commands (and C-g is edit.cancel), which stay global, so next/previous/replace/close still work.
        TextInputKeymap.installShared(findField);
        TextInputKeymap.installShared(replaceField);
        // Incremental: re-search (debounced) on query or option changes.
        findField.textProperty().addListener((o, a, b) -> debounce.playFromStart());
        caseSensitive.selectedProperty().addListener((o, a, b) -> recompute());
        regex.selectedProperty().addListener((o, a, b) -> recompute());
        wholeWord.selectedProperty().addListener((o, a, b) -> recompute());
        // Preserve-case only affects the replacement text, so it needs no re-search.
        inSelection.selectedProperty().addListener((o, a, b) -> onInSelectionToggled(b));
        debounce.setOnFinished(e -> recompute());
        // A buffer edit while the bar is open re-runs the search so the highlights track the new text,
        // but without selecting/scrolling to a match (that would fight the user's typing).
        editDebounce.setOnFinished(e -> recomputeHighlightsOnly());
    }

    /** Whether {@link #build} has run: the bar's controls are built on its first {@link #show}, not with the window. */
    private boolean built;

    /**
     * Builds the bar's controls the first time it is shown (startup R3: they were about 20 ms of the first window's
     * build, for a bar that starts hidden). Until then the bar is an empty, hidden box; the fields and options hold
     * their state as before.
     */
    void ensureBuilt() {
        if (!built) {
            built = true;
            build();
        }
    }

    private void build() {
        findField.setPromptText(tr("find.prompt"));
        replaceField.setPromptText(tr("find.replacePrompt"));
        ControlNames.tip(wholeWord, tr("find.wholeWord"));
        ControlNames.tip(preserveCase, tr("find.preserveCase"));
        ControlNames.tip(inSelection, tr("find.inSelection"));
        countLabel.getStyleClass().add("find-count");

        Button next = iconButton(Icons.findNext(), tr("find.next"));
        Button prev = iconButton(Icons.findPrevious(), tr("find.prev"));
        Button replace = new Button(tr("find.replace"));
        Button replaceAll = new Button(tr("find.all"));
        Button close = iconButton(Icons.closeTab(), tr("find.close"));
        // Next and Prev are Find: Next Match and Find: Previous Match: named after them, with their chords.
        CommandTips.name(next, "find.next");
        CommandTips.name(prev, "find.previous");
        // Trailing clear ("✕") buttons inside each text field (shown only while the field has text).
        Button findClear = ClearableField.clearButton(findField);
        Button replaceClear = ClearableField.clearButton(replaceField);

        next.setOnAction(e -> findNext());
        prev.setOnAction(e -> findPrevious());
        replace.setOnAction(e -> replaceCurrent());
        replaceAll.setOnAction(e -> replaceAll());
        close.setOnAction(e -> hideBar());

        // Disable everything that acts on the find query while the Find field is empty — navigation
        // (Prev/Next), replace (Replace/All), and the match-option toggles (case/regex/whole-word) all
        // need something to search for.
        BooleanBinding noQuery = findField.textProperty().isEmpty();
        prev.disableProperty().bind(noQuery);
        next.disableProperty().bind(noQuery);
        replace.disableProperty().bind(noQuery);
        replaceAll.disableProperty().bind(noQuery);
        // "Sel" is a scope control rather than a match option, so it stays usable with an empty query.

        layoutBar(next, prev, replace, replaceAll, close, findClear, replaceClear);
    }

    /**
     * Lays the bar out as three groups — find, replace, options — in a {@link WrapRow}: the two fields
     * share the spare width (instead of sitting at ~160px beside an empty bar), labels and buttons keep
     * their full width in every language, and a narrow window wraps the groups onto a second line rather
     * than ellipsizing them. The option checkboxes stay the state holders; what is shown are compact
     * toggle buttons bound to them, each named by a tooltip and accessible text.
     */
    private void layoutBar(
            Button next,
            Button prev,
            Button replace,
            Button replaceAll,
            Button close,
            Button findClear,
            Button replaceClear) {
        Label findLabel = fixed(new Label(tr("find.label")));
        Label replaceLabel = fixed(new Label(tr("find.replaceLabel")));
        findLabel.setLabelFor(findField);
        replaceLabel.setLabelFor(replaceField);
        fixed(replace);
        fixed(replaceAll);
        fixed(countLabel);
        fixed(findClear);
        fixed(replaceClear);
        for (TextField field : List.of(findField, replaceField)) {
            UiZoom.minWidth(field, FIELD_MIN_WIDTH);
            field.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(field, Priority.ALWAYS);
        }
        HBox findGroup = group(findLabel, findField, findClear, countLabel, prev, next);
        HBox replaceGroup = group(replaceLabel, replaceField, replaceClear, replace, replaceAll);
        HBox options = group(
                OptionToggle.viewOf(caseSensitive, tr("search.caseTip")),
                OptionToggle.viewOf(regex, tr("search.regexTip")),
                OptionToggle.viewOf(wholeWord, tr("find.wholeWord")),
                OptionToggle.viewOf(preserveCase, tr("find.preserveCase")),
                OptionToggle.viewOf(inSelection, tr("find.inSelection")));
        UiZoom.spacing(options, 2);
        options.getStyleClass().add("find-options");
        // AI: Regex from Description, shown while AI actions are on and reachable (setAiAvailable).
        Button aiRegex = iconButton(Icons.aiGenerate(), tr("command.ai.regexFromDescription"));
        CommandTips.name(aiRegex, "ai.regexFromDescription");
        aiRegex.getStyleClass().add("find-bar-ai");
        aiRegex.setOnAction(e -> aiRegexAction.run());
        aiRegex.visibleProperty().bind(aiAvailable);
        aiRegex.managedProperty().bind(aiAvailable);
        options.getChildren().add(aiRegex);
        WrapRow row = new WrapRow(10, 4, WrapRow.setGrow(findGroup), WrapRow.setGrow(replaceGroup), options);
        HBox.setHgrow(row, Priority.ALWAYS);
        VBox closeBox = new VBox(close); // stays top-right when wrapped
        closeBox.setAlignment(Pos.TOP_RIGHT);
        getChildren().addAll(row, closeBox);
    }

    private final javafx.beans.property.BooleanProperty aiAvailable =
            new javafx.beans.property.SimpleBooleanProperty(false);
    private Runnable aiRegexAction = () -> {};

    /** What the bar's AI button runs (AI: Regex from Description), wired once by the window. */
    public void setAiRegexAction(Runnable action) {
        this.aiRegexAction = action;
    }

    /** Shows the AI button while AI actions are on and the provider answers. */
    public void setAiAvailable(boolean available) {
        aiAvailable.set(available);
    }

    /** Narrowest a find/replace field gets before the bar wraps instead. */
    private static final double FIELD_MIN_WIDTH = 140;

    private static HBox group(Node... nodes) {
        HBox box = UiZoom.spacing(new HBox(nodes), 6);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Text that must always be readable in full: its minimum width is its preferred width. */
    private static <T extends Region> T fixed(T node) {
        node.setMinWidth(Region.USE_PREF_SIZE);
        return node;
    }

    /** A compact icon-only action that remains named for tooltips and assistive technology. */
    private static Button iconButton(Node graphic, String accessibleName) {
        Button button = new Button();
        button.setGraphic(graphic);
        Icons.name(button, accessibleName);
        button.getStyleClass().addAll("button-icon", "flat", "find-bar-icon");
        return button;
    }

    public void show(boolean backward) {
        ensureBuilt();
        setVisible(true);
        setManaged(true);
        CodeArea area = area();
        searchAnchor = area == null ? 0 : area.getCaretPosition();
        releaseBoundBuffer();
        boundBuffer = activeBuffer.get();
        captureScope(area); // a multi-line selection becomes the search scope — must run before the
        // seed/recompute below, which replace the selection with the first match
        seedFromSelection(area); // a single-line selection pre-fills the find field
        subscribeToEdits(area); // keep the highlights in sync as the buffer is edited
        findField.requestFocus();
        findField.selectAll();
        recompute();
        if (backward) {
            status.accept(tr("find.reverseSearch"));
        }
    }

    /**
     * Opens the bar on {@code query}, with regular expressions on or off: AI: Regex from Description fills it this
     * way. The text replaces whatever the selection seeded.
     */
    public void showWith(String query, boolean regexOn) {
        show(false);
        regex.setSelected(regexOn);
        findField.setText(query);
        findField.selectAll();
    }

    /**
     * If the editor has a non-empty selection that stays on a single line, use it as the search query —
     * matching the VS Code / browser convention of opening Find on the selected text. A multi-line
     * selection is left alone (it isn't a sensible find term), keeping whatever query was already there.
     */
    private void seedFromSelection(@Nullable CodeArea area) {
        if (area == null) {
            return;
        }
        String sel = area.getSelectedText();
        if (sel == null || sel.isEmpty() || sel.indexOf('\n') >= 0 || sel.indexOf('\r') >= 0) {
            return;
        }
        findField.setText(sel);
    }

    /**
     * Captures a <b>multi-line</b> selection as the find-in-selection scope and switches the "Sel" toggle
     * on — VS Code's {@code editor.find.autoFindInSelection: "multiline"} behaviour.
     *
     * <p>Single-line selections are deliberately left alone: those are seeded into the query instead (see
     * {@link #seedFromSelection}), so the two features never compete for the same gesture. Capturing here
     * rather than when the toggle is clicked is what makes the scope useful at all — by the time the user
     * could click it, {@code recompute()} has already replaced their selection with the first match.
     */
    private void captureScope(@Nullable CodeArea area) {
        clearScope();
        if (area == null) {
            return;
        }
        int start = area.getSelection().getStart();
        int end = area.getSelection().getEnd();
        if (end <= start) {
            return;
        }
        String sel = area.getText(start, end);
        if (sel.indexOf('\n') < 0 && sel.indexOf('\r') < 0) {
            return; // single-line → seeded as the query instead
        }
        scopeStart = start;
        scopeEnd = end;
        inSelection.setSelected(true);
    }

    /**
     * Handles the "Sel" toggle. Turning it on without a captured scope falls back to whatever is selected
     * now; with nothing selected there is no scope to define, so the toggle reverts and says so rather
     * than silently behaving like a whole-document search.
     */
    private void onInSelectionToggled(boolean on) {
        if (resettingScope) {
            return; // reset by hideBar() or a tab switch: nothing to search or select here
        }
        if (!on) {
            clearScope();
            recompute();
            return;
        }
        if (hasScope()) {
            recompute();
            return;
        }
        CodeArea area = area();
        int start = area == null ? 0 : area.getSelection().getStart();
        int end = area == null ? 0 : area.getSelection().getEnd();
        if (area == null || end <= start) {
            status.accept(tr("find.noSelection"));
            inSelection.setSelected(false); // re-enters with on=false, which clears and recomputes
            return;
        }
        scopeStart = start;
        scopeEnd = end;
        recompute();
    }

    private boolean hasScope() {
        return scopeStart >= 0 && scopeEnd > scopeStart;
    }

    private void clearScope() {
        scopeStart = -1;
        scopeEnd = -1;
    }

    /** Drops the scope and switches "Sel" off without the toggle's usual re-search. */
    private void resetScope() {
        resettingScope = true;
        try {
            clearScope();
            inSelection.setSelected(false);
        } finally {
            resettingScope = false;
        }
    }

    public void hideBar() {
        setVisible(false);
        setManaged(false);
        unsubscribeFromEdits();
        // Both debounces: a query typed just before Esc must not re-search (and re-highlight, and move
        // the selection) 150 ms after the bar has gone.
        debounce.stop();
        editDebounce.stop();
        resetScope();
        releaseBoundBuffer(); // the buffer that was searched, which need not be the active one any more
        EditorBuffer buffer = activeBuffer.get();
        if (buffer != null) {
            buffer.clearSearchMatches();
            clearPreviewMarks(buffer);
            buffer.getFocusedArea().requestFocus();
        }
        forgetMatches();
    }

    /** Drops the match list and any search still running for it. */
    private void forgetMatches() {
        searcher.cancel();
        matches = SearchMatches.EMPTY;
        matchesKey = null;
        activeIndex = -1;
    }

    /** Drops the searched buffer's highlights and forgets it. */
    private void releaseBoundBuffer() {
        if (boundBuffer != null) {
            boundBuffer.clearSearchMatches();
            clearPreviewMarks(boundBuffer);
            boundBuffer = null;
        }
    }

    /**
     * Re-targets the open bar at the buffer that is active now. The match list, the edit subscription and
     * the find-in-selection scope all belong to one buffer; after a tab switch they would otherwise be
     * applied — as raw offsets — to a different document, while the old tab kept its highlights. The new
     * buffer is searched and highlighted without moving its caret or selection.
     *
     * <p>Called by the window when the active tab changes, and again before every action that uses the
     * match list, so the bar is correct even where no such notification arrives.
     */
    public void onActiveBufferChanged() {
        EditorBuffer now = activeBuffer.get();
        if (!isVisible() || now == boundBuffer) {
            return;
        }
        releaseBoundBuffer();
        boundBuffer = now;
        debounce.stop();
        editDebounce.stop();
        forgetMatches();
        countLabel.setText("");
        resetScope();
        CodeArea area = area();
        searchAnchor = area == null ? 0 : area.getCaretPosition();
        subscribeToEdits(area);
        recomputeHighlightsOnly();
    }

    /**
     * (Re)subscribes to {@code area}'s text changes so edits re-run the search (debounced) and the
     * find-in-selection scope follows its content.
     *
     * <p>The scope shift happens here rather than in the replace methods on purpose: this fires
     * synchronously for <em>every</em> edit, ours included, so one place keeps the range correct and there
     * is no way to double-apply it.
     */
    private void subscribeToEdits(@Nullable CodeArea area) {
        unsubscribeFromEdits();
        if (area != null) {
            textSub = area.plainTextChanges().subscribe(c -> {
                if (hasScope()) {
                    int[] r = NoteAnchors.shiftRange(
                            scopeStart,
                            scopeEnd,
                            c.getPosition(),
                            c.getRemoved().length(),
                            c.getInserted().length());
                    scopeStart = r[0];
                    scopeEnd = r[1];
                    if (scopeEnd <= scopeStart) {
                        clearScope(); // the scoped text was deleted outright
                    }
                }
                if (isVisible() && !findField.getText().isEmpty()) {
                    editDebounce.playFromStart();
                }
            });
        }
    }

    private void unsubscribeFromEdits() {
        if (textSub != null) {
            textSub.unsubscribe();
            textSub = null;
        }
    }

    public boolean isShown() {
        return isVisible();
    }

    /** The current match ranges for the live query (empty when nothing matches / the bar is closed). */
    public List<int[]> currentMatches() {
        onActiveBufferChanged();
        return matches.toList();
    }

    /**
     * Test seam: where searches and replaces run, where their results are delivered, and how many matches are
     * held. {@code (Runnable::run, Runnable::run, page)} called on the FX thread makes every result land before
     * the call that asked for it returns.
     */
    void searchOn(Executor worker, Executor deliver, int page) {
        searcher.cancel();
        replacer.cancel();
        replacing = false;
        searcher = new LatestOnly(worker, deliver);
        replacer = new LatestOnly(worker, deliver);
        pageSize = page;
    }

    /**
     * Whether a search, Replace or Replace All is still being worked out, or a typed query is waiting for its search:
     * tests, and a macro replay, wait for it.
     */
    boolean busy() {
        return searcher.pending()
                || replacer.pending()
                || debounce.getStatus() == Animation.Status.RUNNING; // a typed query not searched yet
    }

    /** Wires the Alt+Enter "select all matches" action (turns every match into a caret). */
    public void setOnSelectAllMatches(Runnable action) {
        this.onSelectAllMatches = action;
    }

    private @Nullable CodeArea area() {
        EditorBuffer buffer = activeBuffer.get();
        return buffer == null ? null : buffer.getFocusedArea();
    }

    /** Recomputes the full match set for the current query/options, highlights all, and selects the nearest. */
    private void recompute() {
        recompute(searchAnchor);
    }

    /** As {@link #recompute()}, selecting the first match at/after {@code anchor} instead of the open-time caret. */
    private void recompute(int anchor) {
        recompute(anchor, true);
    }

    /**
     * @param announce whether to report "not found" / "too complex" in the status line; Replace All reports
     *     its own count instead, which a search finishing after it must not overwrite
     */
    private void recompute(int anchor, boolean announce) {
        if (!isVisible()) {
            return; // a late debounce or a toggle reset must not search for a bar that is closed
        }
        // This search is for the query as typed: a typed query's debounce still pending would search it again
        // later and select the first match after the open-time caret, undoing a Find Next or Replace made since.
        debounce.stop();
        onActiveBufferChanged();
        EditorBuffer buffer = activeBuffer.get();
        if (searchPreview(buffer, announce)) {
            return;
        }
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        String query = findField.getText();
        if (area == null || query.isEmpty()) {
            forgetMatches();
            if (buffer != null) {
                buffer.clearSearchMatches();
            }
            countLabel.setText("");
            return;
        }
        locate(buffer, query, anchor, true, found -> {
            if (found.badRegex() != null) {
                forgetMatches();
                buffer.clearSearchMatches();
                countLabel.setText("");
                status.accept(tr("find.badRegex", found.badRegex()));
                return;
            }
            if (found.index() < 0) {
                showNoMatches(buffer);
                if (announce) {
                    status.accept(searchIncomplete ? tr("find.tooComplex") : tr("find.notFound", query));
                }
                return;
            }
            activeIndex = found.index();
            applyActive(buffer, area, false);
            if (searchIncomplete && announce) {
                status.accept(tr("find.tooComplex")); // what is highlighted is not every match
            }
        });
    }

    private void showNoMatches(EditorBuffer buffer) {
        activeIndex = -1;
        buffer.clearSearchMatches();
        countLabel.setText("");
    }

    /**
     * Re-runs the search against the (just-edited) buffer and re-highlights all matches at their new
     * offsets, <em>without</em> selecting/scrolling to a match — so the highlights track edits but don't
     * fight the user's typing. Fired (debounced) from the buffer's text-change subscription.
     */
    private void recomputeHighlightsOnly() {
        EditorBuffer buffer = activeBuffer.get();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        String query = findField.getText();
        if (area == null || query.isEmpty()) {
            return;
        }
        // Keep the "active" (boxed) match near the caret, but never move the caret/selection here.
        locate(buffer, query, area.getCaretPosition(), true, found -> {
            if (found.index() < 0) {
                showNoMatches(buffer);
                return;
            }
            activeIndex = found.index();
            buffer.setSearchMatches(matches, activeIndex);
            countLabel.setText(countText());
        });
    }

    /** The live query with its options and the find-in-selection scope, as the matcher takes it. */
    private SearchMatcher.Query query(String text) {
        boolean scoped = hasScope();
        return new SearchMatcher.Query(
                text,
                caseSensitive.isSelected(),
                regex.isSelected(),
                wholeWord.isSelected(),
                scoped ? scopeStart : -1,
                scoped ? scopeEnd : -1);
    }

    /** A search's answer: where to go and the page of matches around it, or why the regex does not compile. */
    private record Found(
            SearchMatcher.Located located, @Nullable String badRegex) {
        int index() {
            return located.index();
        }

        SearchMatches matches() {
            return located.matches();
        }
    }

    /**
     * Finds the match to go to from {@code from} (see {@link SearchMatcher#locate}) together with the page of
     * matches around it, makes that page the current match list and hands the result to {@code then}.
     *
     * <p>The text is the buffer's shared snapshot, not a fresh {@code area.getText()}, and it is searched off the
     * FX thread whatever its size (PERF-01, Pauta 6.2.0), the regex compiled there too: {@code then} runs later,
     * and not at all if the search was superseded by another, the document was edited meanwhile (that edit's own
     * re-search is already on its way) or the bar has moved to another buffer or closed.
     */
    private void locate(EditorBuffer buffer, String query, int from, boolean forward, Consumer<Found> then) {
        SearchMatcher.Query q = query(query);
        String text = buffer.getVisibleContent();
        long version = buffer.docVersion();
        int page = pageSize;
        boolean checkRegex = regex.isSelected();
        searcher.submit(
                () -> {
                    BlockingSites.enter(SEARCH_SITE);
                    String err = checkRegex ? SearchMatcher.regexError(query) : null;
                    return err != null
                            ? new Found(new SearchMatcher.Located(SearchMatches.EMPTY, -1), err)
                            : new Found(SearchMatcher.locate(text, q, from, forward, page), null);
                },
                found -> {
                    if (!isVisible() || boundBuffer != buffer || buffer.docVersion() != version) {
                        return;
                    }
                    if (found.badRegex() == null) {
                        matches = found.matches();
                        matchesKey = new SearchKey(version, q);
                        searchIncomplete = !matches.complete();
                    }
                    then.accept(found);
                });
    }

    /** Whether {@link #matches} were found for {@code buffer} as it is now and for the query as it is now. */
    private boolean matchesCurrent(EditorBuffer buffer, String query) {
        return matchesKey != null
                && buffer == boundBuffer
                && matchesKey.version() == buffer.docVersion()
                && matchesKey.query().equals(query(query));
    }

    /**
     * "{n} of {total}". When the document has more matches than are held, the total is not known — finding
     * it would mean walking them all — so it reads as the number counted so far followed by {@code +}.
     */
    private String countText() {
        long ordinal = matches.ordinal(activeIndex);
        return matches.moreAfter()
                ? tr("find.count", ordinal, NumberFormat.getIntegerInstance().format(matches.counted()) + "+")
                : tr("find.count", ordinal, matches.counted());
    }

    /** True when {@code [start,end)} lies wholly inside an active scope (or there is no scope). */
    private boolean inScope(int start, int end) {
        return !hasScope() || (start >= scopeStart && end <= scopeEnd);
    }

    /** Cycles to the next match (a repeated C-s). */
    public void findNext() {
        navigate(true);
    }

    /** Cycles to the previous match (C-r while the bar is open). */
    public void findPrevious() {
        navigate(false);
    }

    /** Moves focus to the replace field (the bar is already showing the find/replace inputs). */
    public void focusReplace() {
        replaceField.requestFocus();
    }

    /** Replaces the current match (palette command). */
    public void replaceCurrentMatch() {
        replaceCurrent();
    }

    /** Replaces every match (palette command). */
    public void replaceAllMatches() {
        replaceAll();
    }

    /**
     * When only the buffer's rendered preview is showing, the search is over what is rendered — the source is
     * out of sight, and its matches with it. Returns whether that was the case (the search has then run).
     */
    private boolean searchPreview(EditorBuffer buffer, boolean announce) {
        PreviewFind preview = previewOf(buffer);
        if (preview == null) {
            return false;
        }
        forgetMatches();
        buffer.clearSearchMatches();
        String query = findField.getText();
        // The preview's text is searched off the FX thread (PERF-01, Pauta 6.2.0): the count lands with the marks.
        preview.search(query, caseSensitive.isSelected(), regex.isSelected(), wholeWord.isSelected(), found -> {
            countLabel.setText(found == 0 ? "" : tr("find.count", preview.current() + 1, found));
            if (found == 0 && !query.isEmpty() && announce) {
                status.accept(tr("find.notFound", query));
            }
        });
        return true;
    }

    /** The preview search to use for {@code buffer}: only while its preview is all that is showing. */
    private static com.editora.editor.markdown.@Nullable PreviewFind previewOf(EditorBuffer buffer) {
        return buffer != null && buffer.isPreviewOnly() ? buffer.previewFind() : null;
    }

    private static void clearPreviewMarks(EditorBuffer buffer) {
        PreviewFind preview = buffer.previewFind();
        if (preview != null) {
            preview.clear();
        }
    }

    /** Replace needs the text on screen: with only the preview showing it is refused, and says so. */
    private boolean refusedInPreview(EditorBuffer buffer) {
        if (buffer.isPreviewOnly()) {
            status.accept(tr("status.previewCannotEdit"));
            return true;
        }
        return false;
    }

    /** Steps through the preview's matches; false when the editor is what is being searched. */
    private boolean navigatePreview(EditorBuffer buffer, boolean forward) {
        PreviewFind preview = previewOf(buffer);
        if (preview == null) {
            return false;
        }
        if (preview.count() == 0) {
            searchPreview(buffer, true);
        } else {
            preview.step(forward);
            countLabel.setText(tr("find.count", preview.current() + 1, preview.count()));
        }
        return true;
    }

    private void navigate(boolean forward) {
        EditorBuffer buffer = activeBuffer.get();
        if (navigatePreview(buffer, forward)) {
            return;
        }
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (area == null) {
            return;
        }
        onActiveBufferChanged();
        if (matches.isEmpty() && !searcher.pending()) {
            recompute();
            if (matches.isEmpty()) {
                return;
            }
        }
        String query = findField.getText();
        boolean current = matchesCurrent(buffer, query) && !searcher.pending();
        int selStart = area.getSelection().getStart();
        int selEnd = area.getSelection().getEnd();
        // From the active match, step to the one that starts after it: searching from the selection's end
        // would land on a zero-width match (^, $, ^$) again and again, since such a match ends where it
        // starts.
        int from = !forward
                ? selStart
                : current && isActiveMatch(selStart, selEnd) ? matches.start(activeIndex) + 1 : selEnd;
        int index = current ? matches.step(from, forward) : -1;
        if (index >= 0) {
            activeIndex = index;
            applyActive(buffer, area, true);
            return;
        }
        // The target is not among the matches held (a long result is held a page at a time), or they are
        // out of date: search from there.
        locate(buffer, query, from, forward, found -> {
            if (found.index() < 0) {
                showNoMatches(buffer);
                return;
            }
            activeIndex = found.index();
            applyActive(buffer, area, true);
        });
    }

    /** True when {@code [start,end)} is exactly the match the bar currently shows as active. */
    private boolean isActiveMatch(int start, int end) {
        return activeIndex >= 0
                && activeIndex < matches.size()
                && matches.start(activeIndex) == start
                && matches.end(activeIndex) == end;
    }

    /** Selects/scrolls to the active match, refreshes the overlay + count. */
    private void applyActive(EditorBuffer buffer, CodeArea area, boolean focusEditor) {
        int[] m = {matches.start(activeIndex), matches.end(activeIndex)};
        // Reveal a match hidden in a collapsed fold first: selecting hidden text shows nothing, and the
        // selection then spans from the fold header into lines the user cannot see.
        int firstLine = area.offsetToPosition(m[0], TwoDimensional.Bias.Forward).getMajor();
        int lastLine = m[1] == m[0]
                ? firstLine
                : area.offsetToPosition(m[1], TwoDimensional.Bias.Backward).getMajor();
        buffer.getFoldManager().unfoldContaining(firstLine);
        buffer.getFoldManager().unfoldContaining(lastLine);
        area.selectRange(m[0], m[1]);
        area.requestFollowCaret();
        buffer.setSearchMatches(matches, activeIndex);
        countLabel.setText(countText());
        if (focusEditor) {
            // navigation via buttons/Enter keeps the find field focused for further typing
            findField.requestFocus();
        }
    }

    private void replaceCurrent() {
        EditorBuffer buffer = activeBuffer.get();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        if (area == null || !buffer.isEditable() || replacing) {
            return;
        }
        if (refusedInPreview(buffer)) {
            return;
        }
        onActiveBufferChanged();
        int start = area.getSelection().getStart();
        int end = area.getSelection().getEnd();
        // Validate the selection against a fresh match list WITHOUT recompute(): that re-selects the first
        // match after the open-time anchor, and the replace below then rewrote that match instead of this one.
        String query = findField.getText();
        if (query.isEmpty()) {
            recompute(start);
            return;
        }
        // The held page answers when it covers the selection; otherwise the selection is checked, and the
        // replacement worked out, off the FX thread on a snapshot (PERF-01, Pauta 6.2.0).
        Boolean held = matchesCurrent(buffer, query) && matches.covers(start) ? matches.indexOf(start, end) >= 0 : null;
        String text = buffer.getVisibleContent();
        long version = buffer.docVersion();
        SearchMatcher.Query q = query(query);
        boolean scoped = inScope(start, end);
        Single single = new Single(
                query,
                replaceField.getText(),
                regex.isSelected(),
                caseSensitive.isSelected(),
                wholeWord.isSelected(),
                preserveCase.isSelected());
        replacing = true;
        replacer.submit(
                () -> {
                    BlockingSites.enter(REPLACE_SITE);
                    try {
                        boolean match = held != null ? held : SearchMatcher.isMatch(text, q, start, end);
                        // A zero-width match (^, $, a lookahead) is replaceable too: it is an insertion at that spot.
                        if (!scoped || !match) {
                            return Replaced.none();
                        }
                        return Replaced.with(single.replacement(text, start, end));
                    } catch (RuntimeException badReference) {
                        return Replaced.failed(tr("find.badReplacement", describe(badReference)));
                    } catch (StackOverflowError tooDeep) {
                        return Replaced.failed(tr("find.tooComplex"));
                    }
                },
                replaced -> {
                    replacing = false;
                    if (buffer.isDisposed() || activeBuffer.get() != buffer) {
                        return;
                    }
                    if (replaced.failure() != null) {
                        status.accept(replaced.failure());
                        return;
                    }
                    int next = start;
                    String repl = replaced.text();
                    if (repl != null
                            && buffer.docVersion() == version
                            && area.getSelection().getStart() == start
                            && area.getSelection().getEnd() == end) {
                        area.replaceText(start, end, repl); // by range: never whatever happens to be selected by now
                        // Past a zero-width match step one further, or the same assertion is found at the same spot.
                        next = start + repl.length() + (end > start ? 0 : 1);
                    }
                    // Move on to the first match after the replaced text (or, when the selection was not a match,
                    // the first one at/after it) — the next match in document order, not one relative to the stale
                    // anchor. A selection that moved or text typed meanwhile is left alone and searched from.
                    recompute(next);
                });
    }

    /** What one Replace works out off the FX thread: the replacement text, none, or why it could not. */
    private record Replaced(@Nullable String text, @Nullable String failure) {
        static Replaced none() {
            return new Replaced(null, null);
        }

        static Replaced with(String text) {
            return new Replaced(text, null);
        }

        static Replaced failed(String why) {
            return new Replaced(null, why);
        }
    }

    /** The bar's replace options as they were when Replace was pressed, for the work done off the FX thread. */
    private record Single(
            String query,
            String replacement,
            boolean regex,
            boolean caseSensitive,
            boolean wholeWord,
            boolean preserveCase) {

        /**
         * The replacement text for one already-selected match: group references expanded (regex mode) and the
         * result recased (preserve-case mode).
         *
         * <p>Groups are expanded by re-running the pattern from the match's start, which is exact because the
         * selection <em>is</em> one whole match. A pattern that does not match there falls back to the literal
         * replacement rather than guessing, since Replace All handles those correctly via a full-text walk.
         *
         * @throws RuntimeException if the replacement names a group the pattern does not have
         */
        String replacement(String fullText, int start, int end) {
            String expanded = replacement;
            if (regex) {
                Pattern p = SearchMatcher.compileDocumentRegex(query, caseSensitive, wholeWord);
                Matcher matcher = p == null ? null : p.matcher(fullText);
                if (matcher != null && matcher.find(start) && matcher.start() == start && matcher.end() == end) {
                    StringBuffer replacedPrefix = new StringBuffer();
                    matcher.appendReplacement(replacedPrefix, SearchMatcher.regexReplacement(replacement));
                    expanded = replacedPrefix.substring(start);
                }
            }
            return preserveCase ? PreserveCase.apply(fullText.substring(start, end), expanded) : expanded;
        }
    }

    private void replaceAll() {
        replaceAll(REPLACE_TRIES);
    }

    /**
     * Replace All: every match and its replacement are worked out off the FX thread on a snapshot (PERF-01, Pauta
     * 6.2.0) and applied on the FX thread as one undo step, only to the document version they were found in. Text
     * typed meanwhile has the edits worked out again on the new text, up to {@code tries} times.
     */
    private void replaceAll(int tries) {
        EditorBuffer buffer = activeBuffer.get();
        CodeArea area = buffer == null ? null : buffer.getFocusedArea();
        String query = findField.getText();
        if (area == null || query.isEmpty() || !buffer.isEditable() || refusedInPreview(buffer) || replacing) {
            return;
        }
        onActiveBufferChanged();
        String text = buffer.getVisibleContent();
        long version = buffer.docVersion();
        All all = new All(
                query(query),
                replaceField.getText(),
                regex.isSelected(),
                caseSensitive.isSelected(),
                wholeWord.isSelected(),
                preserveCase.isSelected());
        replacing = true;
        replacer.submit(
                () -> {
                    BlockingSites.enter(REPLACE_ALL_SITE);
                    return all.work(text);
                },
                worked -> {
                    replacing = false;
                    if (buffer.isDisposed() || activeBuffer.get() != buffer) {
                        return;
                    }
                    if (worked.failure() != null) {
                        status.accept(worked.failure());
                        return;
                    }
                    if (buffer.docVersion() != version) {
                        if (tries > 1) {
                            replaceAll(tries - 1); // typed into meanwhile: worked out again on the new text
                        } else {
                            status.accept(tr("find.replaced", 0));
                        }
                        return;
                    }
                    int count = worked.count();
                    if (count > 0) {
                        // Splice only the span from the first to the last match, not the whole document: one
                        // ranged edit keeps the untouched remainder out of the undo entry and leaves the caret
                        // where it was.
                        area.replaceText(worked.from(), worked.to(), worked.spliced());
                        recompute(searchAnchor, false);
                    }
                    status.accept(tr("find.replaced", count));
                });
    }

    /** What Replace All works out off the FX thread: the edit as one splice, how many matches it replaces, or why not. */
    private record AllWorked(
            int from,
            int to,
            String spliced,
            int count,
            @Nullable String failure) {
        static AllWorked failed(String why) {
            return new AllWorked(0, 0, "", 0, why);
        }
    }

    /** Replace All's options as they were when it was pressed, for the work done off the FX thread. */
    private record All(
            SearchMatcher.Query query,
            String replacement,
            boolean regex,
            boolean caseSensitive,
            boolean wholeWord,
            boolean preserveCase) {

        AllWorked work(String text) {
            if (regex) {
                String err = SearchMatcher.regexError(query.text());
                if (err != null) {
                    return AllWorked.failed(tr("find.badRegex", err));
                }
            }
            SearchMatches spans;
            List<String> replacements = new ArrayList<>();
            try {
                spans = collect(text, replacements);
            } catch (SearchMatcher.MatchBudgetExceededException timeout) {
                // A valid-but-pathological pattern blew the backtracking budget mid-walk — abandon the whole
                // replace (a half-collected set would splice a corrupt document) rather than run on.
                return AllWorked.failed(tr("find.replaceTimeout"));
            } catch (RuntimeException badReference) {
                // An invalid $-group reference — leave the buffer untouched rather than half-rewrite it.
                return AllWorked.failed(tr("find.badReplacement", describe(badReference)));
            } catch (StackOverflowError tooDeep) {
                // java.util.regex recurses per repetition of a group; a long match ran it out of stack.
                return AllWorked.failed(tr("find.tooComplex"));
            }
            if (spans.isEmpty()) {
                return new AllWorked(0, 0, "", 0, null);
            }
            int from = spans.start(0);
            int to = spans.end(spans.size() - 1);
            StringBuilder sb = new StringBuilder();
            int i = from;
            for (int k = 0; k < spans.size(); k++) {
                sb.append(text, i, spans.start(k)).append(replacements.isEmpty() ? replacement : replacements.get(k));
                i = spans.end(k);
            }
            return new AllWorked(from, to, sb.toString(), spans.size(), null);
        }

        private boolean inScope(int start, int end) {
            return query.scopeStart() < 0 || (start >= query.scopeStart() && end <= query.scopeEnd());
        }

        /**
         * Every in-scope match of the document — not the page the bar happens to be showing — and, in
         * {@code replacements}, the text that should replace each: group references expanded in regex mode, then
         * recased when preserve-case is on. A plain literal replace gives every match the same text, so
         * {@code replacements} is left empty rather than filled with one reference per match.
         *
         * <p>Regex mode walks the pattern over the full document rather than reusing the bar's match list,
         * because expanding {@code $1} needs live {@link Matcher} state. Expansion is delegated to
         * {@link Matcher#appendReplacement} (writing into a scratch buffer we then slice) so the JDK's own
         * {@code $}/{@code \} handling is used verbatim instead of being reimplemented here.
         *
         * @throws RuntimeException from {@code appendReplacement} if the replacement references a missing group
         */
        private SearchMatches collect(String text, List<String> replacements) {
            if (!regex) {
                SearchMatches all = SearchMatcher.all(text, query);
                for (int k = 0; preserveCase && k < all.size(); k++) {
                    replacements.add(PreserveCase.apply(text.substring(all.start(k), all.end(k)), replacement));
                }
                return all;
            }
            // Whole-word wraps the query in a non-capturing group, so user group numbers survive.
            Pattern p = SearchMatcher.compileDocumentRegex(query.text(), caseSensitive, wholeWord);
            if (p == null) {
                return SearchMatches.EMPTY;
            }
            List<int[]> spans = new ArrayList<>();
            // The same wall-clock backtracking budget the incremental search uses, so a pathological-but-valid
            // pattern aborts (via MatchBudgetExceededException). text.substring(...) below still reads the raw
            // String, so offsets are exact.
            Matcher m = p.matcher(SearchMatcher.budgetedSequence(text));
            StringBuffer scratch = new StringBuffer();
            String javaReplacement = SearchMatcher.regexReplacement(replacement); // \n and \t: a newline, a tab
            int lastEnd = 0;
            while (m.find()) {
                // appendReplacement writes text[lastEnd, m.start()) followed by the expansion, so the
                // expansion begins that many characters into what it just appended.
                int insertStart = scratch.length() + (m.start() - lastEnd);
                m.appendReplacement(scratch, javaReplacement);
                lastEnd = m.end();
                if (!inScope(m.start(), m.end())) {
                    continue;
                }
                String expanded = scratch.substring(insertStart);
                spans.add(new int[] {m.start(), m.end()});
                replacements.add(preserveCase ? PreserveCase.apply(m.group(), expanded) : expanded);
            }
            return SearchMatches.ofPairs(spans);
        }
    }

    /** A short, user-facing description of a replacement-expansion failure. */
    private static String describe(RuntimeException e) {
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
