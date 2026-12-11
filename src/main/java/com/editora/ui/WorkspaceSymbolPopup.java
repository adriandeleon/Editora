package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import com.editora.command.TextInputKeymap;
import com.editora.editor.UiZoom;
import com.editora.lsp.LspManager.WorkspaceSymbolMatch;
import com.editora.search.FuzzyMatch;

import static com.editora.i18n.Messages.tr;

/**
 * An in-scene "Go to Symbol in Workspace" popup: a query field over a live-updating list of project-wide
 * symbols. Typing re-runs {@code workspace/symbol} on the active file's language server (debounced), and
 * Enter jumps to the selected symbol's definition — the IDE "Go to Symbol" gesture (VS Code {@code Ctrl-T} /
 * IntelliJ {@code Ctrl-N}). Modeled on {@link SearchInFilesPopup}: shown through the shared {@link OverlayHost},
 * {@code editora.ownsKeys} so its nav chords aren't hijacked, {@code Esc}/{@code C-g} dismiss (host-handled).
 */
final class WorkspaceSymbolPopup {

    /** Window hooks: run the async server query, resolve a picked symbol, and open a symbol's location. */
    interface Ops {
        /**
         * Runs {@code workspace/symbol} for {@code text}. While a server streams its answer, {@code partial} gets
         * every match so far; {@code done} then gets them all. Both are delivered on the FX thread. The returned
         * {@code Runnable} cancels the request (a newer query, or the picker closing).
         */
        Runnable query(
                String text, Consumer<List<WorkspaceSymbolMatch>> partial, Consumer<List<WorkspaceSymbolMatch>> done);

        /**
         * {@code match} with its real position, for a server that sent it without one
         * ({@code workspaceSymbol/resolve}); {@code match} itself otherwise.
         */
        default void resolve(WorkspaceSymbolMatch match, Consumer<WorkspaceSymbolMatch> cb) {
            cb.accept(match);
        }

        /** Opens the symbol's file (or its library source) at its 0-based line/character, focusing the editor. */
        void open(WorkspaceSymbolMatch match);
    }

    private static final double CELL_HEIGHT = 26;
    private static final int MAX_VISIBLE = 14;
    private static final double CARD_WIDTH = 620;

    private final OverlayHost overlayHost;
    private final Ops ops;

    private final TextField query = new TextField();
    private final ListView<WorkspaceSymbolMatch> list = new ListView<>();
    /** The key legend under the list; rebuilt from the live keymap each time the popup is shown. */
    private final Label hint = new Label();

    private final ObservableList<WorkspaceSymbolMatch> rows = FXCollections.observableArrayList();
    private final Label status = new Label();
    private final VBox content;

    private final PauseTransition debounce = new PauseTransition(Duration.millis(150));
    private long queryGen; // drops stale async replies (fast typing)
    private Runnable cancelQuery = () -> {}; // the request in flight, cancelled when a newer one replaces it
    private boolean showing;

    WorkspaceSymbolPopup(OverlayHost overlayHost, Ops ops) {
        this.overlayHost = overlayHost;
        this.ops = ops;
        this.content = build();
        debounce.setOnFinished(e -> runQuery());
    }

    private VBox build() {
        query.setPromptText(tr("lsp.workspaceSymbols.prompt"));
        query.setAccessibleText(tr("lsp.workspaceSymbols.prompt"));
        list.setAccessibleText(tr("lsp.workspaceSymbols.prompt"));
        query.textProperty().addListener((o, a, b) -> debounce.playFromStart());
        query.addEventFilter(KeyEvent.KEY_PRESSED, this::onQueryKey);
        // Emacs caret movement + basic editing (registered after onQueryKey so its list navigation wins).
        TextInputKeymap.installShared(query);

        list.setItems(rows);
        UiZoom.follow(list, () -> list.setFixedCellSize(UiZoom.px(CELL_HEIGHT)));
        list.setCellFactory(v -> new SymbolCell());
        rows.addListener((ListChangeListener<WorkspaceSymbolMatch>) c -> resizeList());

        status.getStyleClass().add("fif-status");
        Label title = new Label(tr("lsp.workspaceSymbols.title"));
        title.getStyleClass().add("palette-title");
        hint.getStyleClass().add("palette-hint");

        VBox card = UiZoom.spacing(new VBox(title, query, list, status, hint), 6);
        card.getStyleClass().addAll("command-palette", "fif-popup");
        UiZoom.prefWidth(card, CARD_WIDTH);
        UiZoom.maxSize(card, CARD_WIDTH, Region.USE_PREF_SIZE);
        card.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        resizeList();
        return card;
    }

    private void resizeList() {
        int n = Math.max(1, Math.min(rows.size(), MAX_VISIBLE));
        double h = n * CELL_HEIGHT + 2;
        UiZoom.minHeight(list, h);
        UiZoom.prefHeight(list, h);
        UiZoom.maxHeight(list, h);
    }

    /** Shows the popup, seeding the query with {@code seed} (e.g. the selected text) when non-blank. */
    void show(String seed) {
        hint.setText(PickerKeys.legend(PickerKeys.hint("open", "↵")));
        if (seed != null && !seed.isBlank()) {
            query.setText(seed);
        }
        showing = true;
        overlayHost.show(
                content,
                () -> {
                    if (!showing) {
                        return; // closed before the card came up: ask nothing
                    }
                    query.requestFocus();
                    query.selectAll();
                    runQuery();
                },
                () -> {
                    showing = false;
                    debounce.stop(); // text typed just before closing asks nothing once closed
                    cancelInFlight();
                });
    }

    private void onQueryKey(KeyEvent e) {
        PickerKeys.Action action = PickerKeys.action(e);
        if (action == PickerKeys.Action.ACCEPT) {
            openSelected();
        } else if (!PickerKeys.navigate(list, action)) {
            return; // cancel (Esc / the keymap's cancel chord) is handled by the OverlayHost
        }
        e.consume();
    }

    private void openSelected() {
        WorkspaceSymbolMatch m = list.getSelectionModel().getSelectedItem();
        if (m == null) {
            return;
        }
        overlayHost.hide();
        ops.resolve(m, ops::open); // a range-less symbol is resolved only now that it is picked
    }

    private void cancelInFlight() {
        Runnable cancel = cancelQuery;
        cancelQuery = () -> {};
        cancel.run();
    }

    /** The query the in-flight request was issued for, so its results can be ranked when they land. */
    private String lastQuery = "";

    /**
     * Asks the server for the query's symbols now, replacing the request in flight. It also stops the typing
     * debounce: the seed {@link #show} sets starts it, and the card's first query ran at once beside it, so 150 ms
     * later the same text was asked a second time (after the picker closed, too).
     */
    private void runQuery() {
        debounce.stop();
        String q = query.getText() == null ? "" : query.getText().trim();
        lastQuery = q;
        cancelInFlight();
        long gen = ++queryGen;
        if (q.isEmpty()) {
            rows.clear();
            status.setText("");
            return;
        }
        status.setText(tr("lsp.workspaceSymbols.searching"));
        cancelQuery = ops.query(
                q,
                soFar -> {
                    if (gen == queryGen) { // a newer query supersedes this one's batches
                        populate(soFar, false);
                    }
                },
                matches -> {
                    if (gen == queryGen) {
                        cancelQuery = () -> {};
                        populate(matches, true);
                    }
                });
    }

    /**
     * Orders the server's results by how well each symbol <em>name</em> matches the query.
     *
     * <p>{@code workspace/symbol} decides what matches, and servers differ wildly in what order they hand
     * it back — jdtls in particular returns something close to index order, so an exact name can sit below
     * a dozen incidental hits. An exact name comes first, and a library class nested in another last. This does not re-filter (a symbol the server chose to return is kept even
     * if the name alone doesn't match — the server may have matched on the container), it only sorts;
     * anything unmatched keeps its server order at the end. Between equally good names, the project's own
     * symbol comes before a JDK or library one.
     */
    static List<WorkspaceSymbolMatch> rankByName(List<WorkspaceSymbolMatch> matches, String query) {
        if (query == null || query.isBlank() || matches.size() < 2) {
            return matches;
        }
        record Scored(WorkspaceSymbolMatch match, int score, int index) {}
        List<Scored> scored = new ArrayList<>(matches.size());
        for (int i = 0; i < matches.size(); i++) {
            int score = SymbolRanking.score(matches.get(i), query); // exact name first, nested library last (EN2)
            scored.add(new Scored(matches.get(i), score == FuzzyMatch.NO_SCORE ? Integer.MIN_VALUE : score, i));
        }
        scored.sort(Comparator.comparingInt((Scored s) -> s.score())
                .reversed()
                .thenComparing((Scored s) -> s.match().isLibrary())
                .thenComparing(Scored::match, SymbolRanking.TIE_BREAK)
                .thenComparingInt(Scored::index));
        return scored.stream().map(Scored::match).toList();
    }

    /**
     * Shows {@code matches}, ranked. Streamed batches land here one coalesced update at a time ({@code done}
     * false, the status still "searching"); a row the user moved to stays selected as more arrive.
     */
    private void populate(List<WorkspaceSymbolMatch> matches, boolean done) {
        WorkspaceSymbolMatch selected = list.getSelectionModel().getSelectedItem();
        boolean moved = list.getSelectionModel().getSelectedIndex() > 0;
        rows.setAll(rankByName(matches, lastQuery));
        if (!rows.isEmpty()) {
            int keep = moved && selected != null ? rows.indexOf(selected) : -1;
            list.getSelectionModel().select(Math.max(0, keep));
        }
        if (done) {
            status.setText(
                    matches.isEmpty()
                            ? tr("lsp.workspaceSymbols.none")
                            : tr("lsp.workspaceSymbols.count", matches.size()));
        }
    }

    private final class SymbolCell extends ListCell<WorkspaceSymbolMatch> {
        private final Label name = new Label();
        private final Label detail = new Label();
        private final Label location = new Label();
        private final Region spacer = new Region();
        private final HBox row = UiZoom.spacing(new HBox(name, detail, spacer, location), 8);

        SymbolCell() {
            row.setAlignment(Pos.CENTER_LEFT);
            name.getStyleClass().add("ws-symbol-name");
            detail.getStyleClass().add("ws-symbol-detail");
            location.getStyleClass().add("ws-symbol-detail");
            HBox.setHgrow(spacer, Priority.ALWAYS);
            setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && !isEmpty() && getItem() != null) {
                    getListView().getSelectionModel().select(getItem());
                    openSelected();
                }
            });
        }

        @Override
        protected void updateItem(WorkspaceSymbolMatch item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            name.setText(item.name());
            name.setGraphic(StructureIcons.forKind(item.kind()));
            String container = item.container() == null ? "" : item.container();
            detail.setText(container.isBlank() ? "" : container);
            location.setText(item.locationLabel());
            setGraphic(row);
        }
    }
}
