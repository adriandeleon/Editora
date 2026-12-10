package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;

import com.editora.command.KeyDispatcher;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import com.editora.search.SearchEverywhere;
import com.editora.search.SearchEverywhere.Group;
import com.editora.search.SearchEverywhere.Item;
import com.editora.search.SearchEverywhere.Kind;
import com.editora.search.SearchEverywhere.Scope;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One entry point for everything you can look for: a command, a file in the project, or a declaration.
 *
 * <p>Editora had five pickers behind five keystrokes, which asks the user to know in advance which kind of
 * thing they want before they can start typing its name. This asks for the name.
 *
 * <p>Results stay grouped by source rather than interleaved, because the sources differ in size by orders
 * of magnitude and a flat ranking hands the whole list to whichever is biggest — see
 * {@link SearchEverywhere}. A leading {@code >}, {@code #} or {@code @} restricts to one source when the
 * user does already know.
 */
final class SearchEverywherePopup {

    /** Rows are either a group header or a result; headers are skipped by the selection. */
    private sealed interface Row permits HeaderRow, ItemRow {}

    private record HeaderRow(Kind kind) implements Row {}

    private record ItemRow(Item item) implements Row {}

    /** The three sources, searched on a picker thread: nothing in them may touch the FX thread's state. */
    interface Sources {
        List<Item> commands(String query);

        List<Item> files(String query);

        List<Item> symbols(String query);
    }

    /** Where the rows are searched for a query: a picker thread, never the FX thread. */
    static final String SEARCH_SITE = "SearchEverywherePopup.search";

    /** The search in flight: a newer query supersedes it, and only the latest answer is shown. */
    private final LatestOnly search = PickerSearch.latest();

    /** Enter was pressed while the rows for the text in the field were still coming: choose once they land. */
    private boolean acceptWhenLanded;

    /**
     * Where the rows come from. The three sources are searched off the FX thread (PERF-01, Pauta 6.2.0): each search
     * asks {@link #sources} on the FX thread for a copy safe on another thread, and calls its three methods on a
     * picker thread with the sigil already stripped off the query.
     */
    interface Ops extends Sources {
        /**
         * Called on the FX thread for each search: what it searches, as it is now, safe to search on another thread.
         * By default this Ops itself (a test's stub, whose three methods then run off the FX thread).
         */
        default Sources sources() {
            return this;
        }

        /**
         * Ensures the project corpus exists as far as it can, then runs the callback — always, exactly once,
         * possibly later (a walk in flight) and also when there is no corpus to build.
         */
        void ensureIndex(Runnable then);

        /** Acts on the chosen result: run the command, open the file, jump to the symbol. */
        void choose(Item item);

        /**
         * Why {@code item} is listed but cannot be run, or null. Called only for a <em>visible</em>
         * disabled row, so deriving it can be as expensive as the palette's equivalent.
         */
        @Nullable
        String disabledReason(Item item);

        /** Opens {@code item}'s online documentation, if it has any. */
        void openDocs(Item item);

        /**
         * Symbols that arrive later than {@link #symbols} — a language server's answer — delivered to {@code cb}
         * on the FX thread, at most once; none by default.
         */
        default void laterSymbols(String query, Consumer<List<Item>> cb) {}

        /**
         * Show in Map: selects a file row's file — or a symbol row's — on the Project Map,
         * opening its window. False when {@code item} has no file to show; nothing by default.
         */
        default boolean showInMap(Item item) {
            return false;
        }
    }

    private static final double CELL_HEIGHT = 26;
    private static final int MAX_VISIBLE = 16;
    private static final double CARD_WIDTH = 680;

    private final OverlayHost overlayHost;
    private final Ops ops;

    // The card's nodes are made by build(), on the first show(): a window that never searches holds none.
    private TextField input;
    private ListView<Row> list;
    /** The key legend under the list; rebuilt from the live keymap each time the popup is shown. */
    private Label hint;
    /** The raw chord token that opens the highlighted row's docs, or null if the keymap leaves none free. */
    private @Nullable String docsChord;
    /** The chord that shows the highlighted file on the Project Map (E9), or null if the keymap leaves none free. */
    private @Nullable String mapChord;

    private final ObservableList<Row> rows = FXCollections.observableArrayList();
    private Label status;
    /** The highlighted row's longer explanation — one fixed line, so the card cannot jitter. */
    private Label desc;

    private VBox card;

    private boolean built;

    /** Typing is cheap, but a query can trigger the first project walk; debounce so it happens once. */
    private final PauseTransition debounce = new PauseTransition(Duration.millis(120));

    private String currentQuery = "";
    private boolean showing;
    /** The row {@link #selectFirstItem} last put the cursor on; see {@link #reassertCursor}. */
    private int cursorAtOpen = -1;

    SearchEverywherePopup(OverlayHost overlayHost, Ops ops) {
        this.overlayHost = overlayHost;
        this.ops = ops;
        debounce.setOnFinished(e -> refresh());
    }

    /** Builds the card now if nothing has yet: the first show does, and a test that reads the card before one. */
    void ensureBuilt() {
        if (!built) {
            build();
            built = true;
        }
    }

    @Initializer
    private void build() {
        input = new TextField();
        list = new ListView<>();
        hint = new Label();
        status = new Label();
        desc = new Label();
        input.setPromptText(tr("searchEverywhere.prompt"));
        input.setAccessibleText(tr("searchEverywhere.prompt"));
        input.getStyleClass().add("palette-input");
        list.setAccessibleText(tr("command.search.everywhere"));
        input.textProperty().addListener((o, a, b) -> {
            acceptWhenLanded = false; // typed on after Enter: the Enter was for the query before
            debounce.playFromStart();
            if (!FILES_SEED.equals(b)) {
                caretAfterSeed = false; // typed past the sigil: the field is the user's now
            }
        });
        // A TextField selects all its text whenever the scene's focus owner becomes it (TextFieldBehavior), and when
        // its behavior is built while it already has the focus. The open builds the skin before focusing (show), so
        // neither comes after the open's own placing of the caret; any other select-all while the field holds only
        // the seed is undone once it has landed.
        input.selectionProperty().addListener((o, a, now) -> {
            if (caretAfterSeed && now.getLength() > 0) {
                Platform.runLater(() -> {
                    if (caretAfterSeed && input.getSelection().getLength() > 0) {
                        input.deselect();
                        input.end();
                    }
                });
            }
        });
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        TextInputKeymap.installShared(input);

        list.setItems(rows);
        UiZoom.follow(list, () -> list.setFixedCellSize(UiZoom.px(CELL_HEIGHT)));
        list.setCellFactory(v -> new RowCell());
        rows.addListener((ListChangeListener<Row>) c -> resizeList());

        status.getStyleClass().add("fif-status");
        desc.getStyleClass().add("palette-desc");
        desc.setMaxWidth(Double.MAX_VALUE);
        desc.setTextOverrun(OverrunStyle.ELLIPSIS);
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> updateDescription(now));
        hint.getStyleClass().add("palette-hint");

        VBox box = UiZoom.spacing(new VBox(input, list, status, desc, hint), 6);
        box.getStyleClass().addAll("command-palette", "search-everywhere");
        UiZoom.prefWidth(box, CARD_WIDTH);
        UiZoom.maxSize(box, CARD_WIDTH, Region.USE_PREF_SIZE);
        box.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        card = box;
        resizeList();
    }

    private void resizeList() {
        int n = Math.max(1, Math.min(rows.size(), MAX_VISIBLE));
        double h = n * CELL_HEIGHT + 2;
        UiZoom.minHeight(list, h);
        UiZoom.prefHeight(list, h);
        UiZoom.maxHeight(list, h);
    }

    void show(String seed) {
        show(seed, true);
    }

    /**
     * Opens scoped to project files: {@code #} typed in, the caret after it, so the name typed next searches only
     * files. What Go to File (IntelliJ's Ctrl+Shift+N, VS Code's Ctrl+P) opens.
     */
    void showFiles() {
        show(FILES_SEED, false);
    }

    /** What Go to File types in: Search Everywhere's files-only sigil. */
    private static final String FILES_SEED = "#";

    /** Whether the caret stays after the files seed: from {@link #showFiles} until something else is typed. */
    private boolean caretAfterSeed;

    /** Opens with {@code seed} in the query: all of it selected, or ({@code selectSeed} false) the caret after it. */
    private void show(String seed, boolean selectSeed) {
        ensureBuilt();
        var keymap = TextInputKeymap.sharedKeymap();
        docsChord = PickerKeys.freeChord(keymap, "C-h", "f1", "S-f1"); // as the command palette
        mapChord = PickerKeys.freeChord(keymap, "M-enter", "S-enter", "M-m");
        String docs = docsChord;
        String map = mapChord;
        hint.setText(PickerKeys.legend(
                PickerKeys.hint("open", "↵"),
                PickerKeys.hint("showInMap", map == null || keymap == null ? map : keymap.display(map)),
                PickerKeys.hint("docs", docs == null || keymap == null ? docs : keymap.display(docs))));
        input.setText(seed == null ? "" : seed);
        caretAfterSeed = !selectSeed;
        showing = true;
        overlayHost.show(
                card,
                () -> {
                    // The field's skin, and with it the TextFieldBehavior, is made in the first CSS pass after the
                    // card joins the scene. Made after the field has the focus, the behavior selects all of it as it
                    // is built, a pulse after the caret was put after the seed, and the first key typed in that gap
                    // replaced the #. Made now, its select-all comes with requestFocus, before the caret is placed.
                    input.applyCss();
                    input.requestFocus();
                    if (selectSeed) {
                        input.selectAll();
                    } else {
                        input.end(); // and kept there while the field holds only the seed (see build())
                    }
                    // setText(seed) may have armed the query debounce. We refresh synchronously for an open,
                    // so letting that redundant timer fire later can reset a cursor the user has already moved.
                    debounce.stop();
                    refresh();
                    // Re-assert the cursor once the pulse that laid the card out has run. The first
                    // populate happens before the ListView has a skin, so it has no cells: the selection
                    // cannot paint and scrollTo() silently no-ops. Every *later* open was accidentally
                    // getting this for free — setText() only fires the debounce when the text actually
                    // changes, so re-opening with a stale query queued a second populate 120 ms later,
                    // by which time the list was laid out. That is why the first open of a session looked
                    // different from every one after it.
                    Platform.runLater(this::reassertCursor);
                },
                () -> {
                    showing = false;
                    caretAfterSeed = false;
                    acceptWhenLanded = false;
                    debounce.stop();
                    search.cancel();
                });
    }

    /** Whether the rows shown are not yet those for the text in the field (a test waits on it). */
    boolean searching() {
        // A project walk in flight counts: the rows shown lack the files and symbols it brings, so an Enter pressed
        // now waits for them. It acted on the partial list, which was empty on a big project.
        return debounce.getStatus() == Animation.Status.RUNNING || search.pending() || awaitingIndex;
    }

    /**
     * Puts the cursor back on the first runnable row after layout — but only if nothing has moved it
     * since, so a keystroke landing in the intervening pulse is never overridden.
     */
    private void reassertCursor() {
        if (showing && list.getSelectionModel().getSelectedIndex() == cursorAtOpen) {
            selectFirstItem();
        }
    }

    boolean isShown() {
        return showing;
    }

    private void onKey(KeyEvent e) {
        PickerKeys.Action action = PickerKeys.action(e);
        if (action == PickerKeys.Action.ACCEPT) {
            chooseSelected();
        } else if (PickerKeys.navigate(list, action, SearchEverywherePopup::isSelectable)) {
            // Stepped over group headers and rows that are listed but cannot be run, so the cursor never
            // rests somewhere Enter would do nothing.
        } else if (docsChord != null && docsChord.equals(KeyDispatcher.chord(e))) {
            openDocs();
        } else if (mapChord != null && mapChord.equals(KeyDispatcher.chord(e))) {
            showSelectedInMap();
        } else {
            return; // cancel (Esc / the keymap's cancel chord) belongs to the host, as with every overlay
        }
        e.consume();
    }

    private static boolean isSelectable(Row row) {
        return row instanceof ItemRow r && r.item().enabled();
    }

    private void chooseSelected() {
        if (searching()) {
            // The rows shown answer an older query: Enter acts on the rows for what was typed, once they land.
            if (debounce.getStatus() == Animation.Status.RUNNING) {
                debounce.stop();
                refresh();
            }
            acceptWhenLanded = true;
            return;
        }
        chooseRow();
    }

    /** Chooses the highlighted row (a click chooses the row clicked, which is shown and so known). */
    private void chooseRow() {
        if (list.getSelectionModel().getSelectedItem() instanceof ItemRow row
                && row.item().enabled()) {
            overlayHost.hide();
            ops.choose(row.item());
        }
    }

    /** The Show in Map key: the highlighted file (or a symbol's file) selected on the Project Map. */
    private void showSelectedInMap() {
        if (list.getSelectionModel().getSelectedItem() instanceof ItemRow row
                && row.item().kind() != Kind.COMMAND) {
            overlayHost.hide();
            ops.showInMap(row.item());
        }
    }

    /** The docs key: the highlighted row's online documentation, mirroring the command palette. */
    private void openDocs() {
        if (list.getSelectionModel().getSelectedItem() instanceof ItemRow row) {
            overlayHost.hide();
            ops.openDocs(row.item());
        }
    }

    private void updateDescription(@Nullable Row row) {
        String d = row instanceof ItemRow r ? r.item().description() : "";
        desc.setText(d == null || d.isEmpty() ? " " : d); // one line tall always, so the card never jitters
    }

    /** Re-queries every in-scope source and rebuilds the list. */
    private void refresh() {
        Scope scope = SearchEverywhere.scopeOf(input.getText());
        currentQuery = scope.query();
        if (currentQuery.isEmpty() && scope.kind() != null && scope.kind() != Kind.COMMAND) {
            // A file or symbol sigil with nothing typed after it yet: name what it scopes to rather than
            // walking the project on behalf of an empty query.
            rows.clear();
            status.setText(tr("searchEverywhere.scoped", labelFor(scope.kind())));
            updateDescription(null);
            return;
        }
        // An empty query lists every command and touches no corpus. That is what lets this stand in for
        // the command palette: opening it shows the same browsable list rather than a blank box.
        // Otherwise: files and symbols need the corpus, so a command-scoped query must not trigger a walk.
        if (currentQuery.isEmpty() || scope.kind() == Kind.COMMAND || awaitingIndex) {
            populate(scope); // while a walk is in flight: what needs no corpus, now; the rest when it lands
            return;
        }
        boolean[] inline = {true};
        awaitingIndex = true;
        ops.ensureIndex(() -> {
            awaitingIndex = false;
            if (inline[0]) {
                populate(scope);
            } else if (showing) {
                refresh(); // from the live field: the query has usually moved on since this was parked
            }
        });
        if (awaitingIndex) {
            inline[0] = false;
            populate(scope);
        }
    }

    /** True while a {@link Ops#ensureIndex} callback is parked on a project walk that has not landed. */
    private boolean awaitingIndex;

    private void populate(Scope scope) {
        // The corpus sources answer nothing useful for an empty query, and asking would build the index.
        boolean corpus = !scope.query().isEmpty();
        boolean commands = scope.kind() == null || scope.kind() == Kind.COMMAND;
        boolean files = corpus && (scope.kind() == null || scope.kind() == Kind.FILE);
        boolean symbols = corpus && (scope.kind() == null || scope.kind() == Kind.SYMBOL);
        // Searched off the FX thread (PERF-01, Pauta 6.2.0) on a copy of the sources as they are now; the rows shown
        // stay until the latest query's answer lands.
        Sources sources = ops.sources();
        String query = scope.query();
        search.submit(
                () -> {
                    BlockingSites.enter(SEARCH_SITE);
                    List<Item> all = new ArrayList<>();
                    if (commands) {
                        all.addAll(sources.commands(query));
                    }
                    if (files) {
                        all.addAll(sources.files(query));
                    }
                    if (symbols) {
                        all.addAll(sources.symbols(query));
                    }
                    return all;
                },
                all -> landed(scope, all, symbols));
    }

    /** The rows for {@code scope}, searched off the FX thread: shown, then chosen when Enter was waiting for them. */
    private void landed(Scope scope, List<Item> all, boolean symbols) {
        if (!showing) {
            return;
        }
        if (symbols) {
            // The JDK's and the dependencies' classes come from jdtls, after the project's own.
            ops.laterSymbols(scope.query(), later -> {
                if (showing && !later.isEmpty() && scope.query().equals(currentQuery)) {
                    List<Item> more = new ArrayList<>(all);
                    more.addAll(later);
                    show(scope, more, true);
                }
            });
        }
        show(scope, all, false);
        if (acceptWhenLanded && !searching()) {
            acceptWhenLanded = false;
            chooseRow();
        }
    }

    /** Groups and lists {@code all}; {@code keepSelection} keeps the row the user is on when it is still listed. */
    private void show(Scope scope, List<Item> all, boolean keepSelection) {
        boolean corpus = !scope.query().isEmpty();
        Row selected = keepSelection ? list.getSelectionModel().getSelectedItem() : null;
        boolean moved = keepSelection && list.getSelectionModel().getSelectedIndex() != cursorAtOpen;
        // With one source in play there is nothing to drown, so nothing is trimmed: a `>` search must not
        // return fewer commands than the palette would, and the empty query must list them all.
        boolean single = scope.kind() != null || !corpus;
        List<Group> groups = single
                ? SearchEverywhere.merge(all, SearchEverywhere.UNCAPPED, SearchEverywhere.UNCAPPED)
                : SearchEverywhere.merge(all);

        List<Row> built = new ArrayList<>();
        for (Group g : groups) {
            built.add(new HeaderRow(g.kind()));
            for (Item item : g.items()) {
                built.add(new ItemRow(item));
            }
        }
        rows.setAll(built);
        // While the first walk of a project is under way an empty list is not an answer yet: "Nothing found" sent
        // people away from a search that a few seconds later had the file.
        status.setText(
                !built.isEmpty() ? "" : awaitingIndex ? tr("searchEverywhere.indexing") : tr("searchEverywhere.none"));
        int keep = moved && selected instanceof ItemRow was ? indexOfItem(was.item()) : -1;
        if (keep >= 0) {
            list.getSelectionModel().select(keep); // the user moved before the late rows came: stay there
        } else {
            selectFirstItem();
        }
    }

    private int indexOfItem(Item item) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) instanceof ItemRow r && r.item().equals(item)) {
                return i;
            }
        }
        return -1;
    }

    private void selectFirstItem() {
        for (int i = 0; i < rows.size(); i++) {
            if (isSelectable(rows.get(i))) {
                list.getSelectionModel().select(i);
                // Scroll to the top rather than to the row: the first runnable row sits directly under
                // its group header, and scrolling *to* it puts it flush at the top with the header pushed
                // out of sight — so the list opened without the label that says what it is listing.
                list.scrollTo(0);
                cursorAtOpen = i;
                return;
            }
        }
        list.getSelectionModel().clearSelection(); // nothing here can be run
        cursorAtOpen = -1;
        updateDescription(null);
    }

    private static String labelFor(Kind kind) {
        return tr("searchEverywhere.group." + kind.name().toLowerCase(Locale.ROOT));
    }

    private final class RowCell extends ListCell<Row> {
        private final TextFlow label = new TextFlow();
        private final Label detail = new Label();
        private final HBox box = UiZoom.spacing(new HBox(label, spacer(), detail), 10);

        RowCell() {
            box.setAlignment(Pos.CENTER_LEFT);
            detail.getStyleClass().add("keybinding");
            // A grayed row is inert to the mouse too, exactly as in the command palette.
            setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && isSelectable(getItem())) {
                    getListView().getSelectionModel().select(getItem());
                    chooseRow();
                }
            });
        }

        private Region spacer() {
            Region r = new Region();
            HBox.setHgrow(r, Priority.ALWAYS);
            return r;
        }

        @Override
        protected void updateItem(Row item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove("se-header");
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            if (item instanceof HeaderRow h) {
                // A header is not a result: it must not be selectable, and it must not look like one.
                setGraphic(null);
                setText(labelFor(h.kind()));
                getStyleClass().add("se-header");
                setDisable(true);
                return;
            }
            setDisable(false);
            setText(null);
            Item it = ((ItemRow) item).item();
            label.getChildren().setAll(MatchText.runs(it.label(), currentQuery));
            detail.setText(it.detail());
            box.getStyleClass().remove("palette-disabled");
            setTooltip(null); // cells are recycled — never leave a previous row's explanation behind
            if (!it.enabled()) {
                box.getStyleClass().add("palette-disabled");
                // Say why, and which command would fix it: a gray row with no explanation reads as a bug
                // rather than a state, and the explanation is the whole reason it is listed at all.
                String why = ops.disabledReason(it);
                if (why != null && !why.isBlank()) {
                    Tooltip tip = ControlNames.tooltip(why);
                    tip.setWrapText(true);
                    tip.setMaxWidth(UiZoom.px(380));
                    tip.getStyleClass().add("palette-disabled-tooltip");
                    setTooltip(tip);
                }
            }
            setGraphic(CellNames.read(box));
        }
    }
}
