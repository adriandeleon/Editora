package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import javafx.animation.PauseTransition;
import javafx.beans.binding.BooleanBinding;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.search.FileResult;
import com.editora.search.LineMatch;
import com.editora.search.MultiFileSearch;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "Find in Files" results tool window: a query + replace box with case/regex/word toggles, and a
 * tree of matches grouped by file (Enter / double-click jumps to a match). Mirrors {@code GitPanel}
 * ({@link ToolWindowContent}); all work is routed back to the controller via {@link Actions}.
 */
public final class SearchPanel extends VBox implements ToolWindowContent {

    /** Controller callbacks. */
    public interface Actions {
        void search(SearchQuery query, String includeGlobs, String excludeGlobs);

        /**
         * Opens a match. {@code focusEditor} = true activates it (move focus into the editor — double-click /
         * Enter); false is a preview (jump there but keep focus in the results, so the user can keep
         * arrowing through results — single click / keyboard selection), mirroring the Structure tool window.
         */
        void openMatch(Path file, int line, int col, boolean focusEditor);

        /**
         * Replace All over {@code files}, the shown result set. The live query and globs are passed so the
         * controller can tell whether they still describe the search those results came from. The matches in
         * {@code leftOut}, by file, stay as they are.
         */
        void replaceAll(
                SearchQuery query,
                String includeGlobs,
                String excludeGlobs,
                String replacement,
                List<Path> files,
                Map<Path, List<LineMatch>> leftOut);

        /** Records an executed query into the persistent search history. */
        void recordSearch(String query);
    }

    /** A tree row: a file header ({@code match == null}) or a single match under it. */
    private record Row(Path file, @Nullable LineMatch match) {}

    private final Actions actions;
    private final ComboBox<String> queryCombo = new ComboBox<>();
    private final TextField replaceField = new TextField();
    private final TextField includeField = new TextField();
    private final TextField excludeField = new TextField();
    private final CheckBox caseBox = new CheckBox("Aa");
    private final CheckBox regexBox = new CheckBox(".*");
    private final CheckBox wordBox = new CheckBox("W");
    private final Label summary = new Label();
    /** Shown only when ripgrep is the effective Find-in-Files backend (set by the controller). */
    private final Label backendBadge = new Label("ripgrep");
    /** The folder being searched (project root, or the current file's folder), set by the controller. */
    private final Label scopeLabel = new Label();

    private final TreeView<Row> tree = new TreeView<>();
    private List<FileResult> results = List.of();
    /** The matches Replace All leaves alone, by file; a new search starts without any. */
    private final Map<Path, Set<LineMatch>> leftOut = new HashMap<>();
    /** The query the results are for. */
    private SearchQuery searched = new SearchQuery("", false, false, false);
    /** What each match becomes with the replacement typed now; empty while there is none. */
    private Map<LineMatch, String> previews = Map.of();

    private int previewGeneration;
    private final PauseTransition previewPause = new PauseTransition(Duration.millis(150));
    /** True while {@link #setResults} rebuilds the tree, so the selection listener doesn't auto-open. */
    private boolean suppressNavigation;

    public SearchPanel(Actions actions) {
        this.actions = actions;
        getStyleClass().add("search-panel");
        tree.setAccessibleText(tr("toolwindow.search"));
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 6);
        build();
    }

    private void build() {
        queryCombo.setEditable(true);
        queryCombo.setPromptText(tr("search.queryPrompt"));
        queryCombo.setVisibleRowCount(12);
        replaceField.setPromptText(tr("search.replacePrompt"));
        replaceField.setAccessibleText(tr("search.replacePrompt"));
        ControlNames.tip(caseBox, tr("search.caseTip"));
        ControlNames.tip(regexBox, tr("search.regexTip"));
        ControlNames.tip(wordBox, tr("find.wholeWord"));
        HBox.setHgrow(queryCombo, Priority.ALWAYS);
        queryCombo.setMaxWidth(Double.MAX_VALUE);

        Button searchBtn = new Button(tr("search.run"));
        searchBtn.setDefaultButton(false);
        searchBtn.setOnAction(e -> runSearch());
        FocusCommands.press(this, "search.run", searchBtn);
        PanelCommands.bindFindOptions(this, caseBox, regexBox, wordBox);
        Button replaceBtn = new Button(tr("search.replaceAll"));
        replaceBtn.setOnAction(e -> runReplace());
        FocusCommands.press(this, "search.replaceAll", replaceBtn);

        // Disable the search controls (case/regex/word toggles + Search) while the query is empty, and the
        // Replace All button while the replacement field is empty — nothing useful can run in those states.
        BooleanBinding queryEmpty = queryCombo.getEditor().textProperty().isEmpty();
        searchBtn.disableProperty().bind(queryEmpty);
        caseBox.disableProperty().bind(queryEmpty);
        regexBox.disableProperty().bind(queryEmpty);
        wordBox.disableProperty().bind(queryEmpty);
        replaceBtn.disableProperty().bind(replaceField.textProperty().isEmpty());
        // Clearing the query empties the results (nothing to show without a search term).
        queryCombo.getEditor().textProperty().addListener((o, old, now) -> {
            if (now == null || now.isEmpty()) {
                clearResults();
            }
        });

        replaceField.textProperty().addListener((o, old, now) -> previewPause.playFromStart());
        previewPause.setOnFinished(e -> updatePreviews());

        queryCombo.setOnAction(e -> runSearch());
        // Trailing clear ("✕") buttons on each field (shown only while the field has text).
        Button queryClear = ClearableField.clearButton(queryCombo.getEditor());
        // The query gets the panel's full width: sharing one row with the options and the Search button
        // left it ~8 characters at the default dock width (and just the dropdown arrow in German).
        UiZoom.minWidth(queryCombo, 120);
        queryCombo.setAccessibleText(tr("search.queryPrompt"));
        HBox queryRow = UiZoom.spacing(new HBox(queryCombo, queryClear), 6);
        queryRow.setAlignment(Pos.CENTER_LEFT);
        Region optionsSpacer = new Region();
        HBox.setHgrow(optionsSpacer, Priority.ALWAYS);
        searchBtn.setMinWidth(Region.USE_PREF_SIZE);
        replaceBtn.setMinWidth(Region.USE_PREF_SIZE);
        HBox optionsRow = UiZoom.spacing(
                new HBox(
                        OptionToggle.viewOf(caseBox, tr("search.caseTip")),
                        OptionToggle.viewOf(regexBox, tr("search.regexTip")),
                        OptionToggle.viewOf(wordBox, tr("find.wholeWord")),
                        optionsSpacer,
                        searchBtn),
                2);
        optionsRow.setAlignment(Pos.CENTER_LEFT);
        Button replaceClear = ClearableField.clearButton(replaceField);
        // Field + button side by side while they fit; a narrow panel drops the button to its own line
        // instead of ellipsizing it.
        WrapRow replaceRow = new WrapRow(6, 6, WrapRow.setGrow(fieldGroup(replaceField, replaceClear)), replaceBtn);

        includeField.setPromptText(tr("search.includePrompt"));
        excludeField.setPromptText(tr("search.excludePrompt"));
        ControlNames.tip(includeField, tr("search.globsTip"));
        ControlNames.tip(excludeField, tr("search.globsTip"));
        includeField.setOnAction(e -> runSearch());
        excludeField.setOnAction(e -> runSearch());
        includeField.setAccessibleText(tr("search.includePrompt"));
        excludeField.setAccessibleText(tr("search.excludePrompt"));
        Button includeClear = ClearableField.clearButton(includeField);
        Button excludeClear = ClearableField.clearButton(excludeField);
        // Side by side when the panel is wide; stacked when each would be too narrow to show its prompt.
        WrapRow globsRow = new WrapRow(
                6,
                6,
                WrapRow.setGrow(fieldGroup(includeField, includeClear)),
                WrapRow.setGrow(fieldGroup(excludeField, excludeClear)));

        summary.getStyleClass().add("search-summary");
        backendBadge.getStyleClass().add("search-backend-badge");
        ControlNames.tip(backendBadge, tr("search.backendRipgrepTip"));
        backendBadge.setVisible(false);
        backendBadge.setManaged(false);
        Region summarySpacer = new Region();
        HBox.setHgrow(summarySpacer, Priority.ALWAYS);
        HBox summaryRow = UiZoom.spacing(new HBox(summary, summarySpacer, backendBadge), 6);
        summaryRow.setAlignment(Pos.CENTER_LEFT);

        // The folder being searched (project root, or the current file's folder) — shown explicitly so the
        // user always knows the scope. Set by the controller via setScope; ellipsized with a full-path tooltip.
        Label scopePrefix = new Label(tr("search.scopeLabel"));
        scopePrefix.getStyleClass().add("search-scope-prefix");
        scopeLabel.getStyleClass().add("search-scope-path");
        scopeLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(scopeLabel, Priority.ALWAYS);
        HBox scopeRow = UiZoom.spacing(new HBox(scopePrefix, scopeLabel), 6);
        scopeRow.setAlignment(Pos.CENTER_LEFT);
        scopeRow.getStyleClass().add("search-scope-row");

        tree.setShowRoot(false);
        tree.setRoot(new TreeItem<>());
        tree.setCellFactory(t -> new RowCell());
        // Open the match as soon as the selection changes (single click, or keyboard nav) — but as a
        // preview that keeps focus in the results so the user can keep arrowing — mirroring the Structure
        // tool window. Suppressed while the tree is rebuilt so a programmatic selection change can't fire.
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, now) -> {
            if (!suppressNavigation) {
                openSelected(false);
            }
        });
        // A double-click activates: open and move focus into the editor.
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                activateSelected();
            }
        });
        // The row's menu: each row is a command's, so the palette and a key binding reach it too.
        RowMenus.install(
                tree,
                () -> tree.getSelectionModel().getSelectedItem() != null,
                RowMenus.row("searchResults.openSelected", Icons.openInTab(), this::openSelectedMatch),
                RowMenus.row("searchResults.leaveOut", null, this::toggleLeftOut),
                RowMenus.row("searchResults.copySelected", "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(tree, this::copySelected);
        VBox.setVgrow(tree, Priority.ALWAYS);
        // Standard Emacs-style navigation within the panel (mirrors the other tool windows). Native
        // arrow keys also work in the tree; text fields keep their own keys.
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);

        getChildren().addAll(scopeRow, queryRow, optionsRow, replaceRow, globsRow, summaryRow, tree);
    }

    /** Narrowest a replace / glob field gets before its row wraps (wide enough to read the prompt). */
    private static final double FIELD_MIN_WIDTH = 170;

    /** A text field that fills its group, with its clear button beside it. */
    private static HBox fieldGroup(TextField field, Button clear) {
        UiZoom.minWidth(field, FIELD_MIN_WIDTH);
        field.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox group = UiZoom.spacing(new HBox(field, clear), 6);
        group.setAlignment(Pos.CENTER_LEFT);
        return group;
    }

    /** Sets the displayed search-scope folder. {@code display} is a friendly label (e.g. {@code ~/proj});
     *  {@code fullPath} (nullable) is the hover tooltip with the absolute path. */
    public void setScope(String display, @Nullable String fullPath) {
        scopeLabel.setText(display == null ? "" : display);
        scopeLabel.setTooltip(fullPath == null || fullPath.isBlank() ? null : ControlNames.tooltip(fullPath));
    }

    /** Show/hide the "ripgrep" backend badge (the controller calls this from applyRipgrepSupport). */
    public void setBackendActive(boolean ripgrep) {
        backendBadge.setVisible(ripgrep);
        backendBadge.setManaged(ripgrep);
    }

    private void onKey(KeyEvent e) {
        if (e.getTarget() instanceof TextInputControl) {
            return; // typing in the query/replace fields
        }
        switch (e.getCode()) {
            case ENTER -> {
                activateSelected();
                e.consume();
            }
            case DOWN -> {
                moveSelection(1);
                e.consume();
            }
            case UP -> {
                moveSelection(-1);
                e.consume();
            }
            case DELETE, BACK_SPACE -> {
                toggleLeftOut();
                e.consume();
            }
            default -> {
                if (!e.isControlDown()) {
                    return;
                }
                switch (e.getCode()) {
                    case N -> {
                        moveSelection(1);
                        e.consume();
                    }
                    case P -> {
                        moveSelection(-1);
                        e.consume();
                    }
                    case F -> {
                        expandSelection(true);
                        e.consume();
                    }
                    case B -> {
                        expandSelection(false);
                        e.consume();
                    }
                    case M -> {
                        activateSelected();
                        e.consume();
                    }
                    default -> {}
                }
            }
        }
    }

    private void moveSelection(int delta) {
        int rows = tree.getExpandedItemCount();
        if (rows == 0) {
            return;
        }
        int i = tree.getSelectionModel().getSelectedIndex();
        int next = Math.max(0, Math.min(rows - 1, (i < 0 ? 0 : i) + delta));
        tree.getSelectionModel().select(next);
        tree.scrollTo(next);
    }

    private void expandSelection(boolean expand) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item != null && !item.isLeaf()) {
            item.setExpanded(expand);
        }
    }

    /** The current query text (the editable combo's editor — not its committed value). */
    private String queryText() {
        String t = queryCombo.getEditor().getText();
        return t == null ? "" : t;
    }

    private SearchQuery currentQuery() {
        return new SearchQuery(queryText(), caseBox.isSelected(), regexBox.isSelected(), wordBox.isSelected());
    }

    private void runSearch() {
        String text = queryText();
        if (!text.isEmpty()) {
            actions.recordSearch(text);
            searched = currentQuery();
            actions.search(currentQuery(), includeField.getText(), excludeField.getText());
        }
    }

    private void runReplace() {
        List<Path> files = new ArrayList<>();
        Map<Path, List<LineMatch>> spared = new HashMap<>();
        for (FileResult result : results) {
            Set<LineMatch> out = leftOut.getOrDefault(result.file(), Set.of());
            if (out.size() == result.matches().size()) {
                continue; // nothing of this file is left to replace
            }
            files.add(result.file());
            if (!out.isEmpty()) {
                spared.put(result.file(), List.copyOf(out));
            }
        }
        if (!queryText().isEmpty() && !files.isEmpty()) {
            actions.replaceAll(
                    currentQuery(),
                    includeField.getText(),
                    excludeField.getText(),
                    replaceField.getText(),
                    files,
                    spared);
        }
    }

    /**
     * Leaves the selected match, or every match of the selected file, out of Replace All, or takes it back in;
     * false when no row is selected.
     */
    boolean toggleLeftOut() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == null) {
            return false;
        }
        Row row = item.getValue();
        Set<LineMatch> out = leftOut.computeIfAbsent(row.file(), f -> new HashSet<>());
        List<LineMatch> targets = row.match() != null
                ? List.of(row.match())
                : item.getChildren().stream()
                        .map(child -> child.getValue().match())
                        .filter(Objects::nonNull)
                        .toList();
        if (out.containsAll(targets)) {
            targets.forEach(out::remove);
        } else {
            out.addAll(targets);
        }
        tree.refresh();
        showSummary();
        return true;
    }

    private boolean isLeftOut(Row row, @Nullable TreeItem<Row> item) {
        Set<LineMatch> out = leftOut.getOrDefault(row.file(), Set.of());
        return row.match() != null
                ? out.contains(row.match())
                : item != null
                        && !out.isEmpty()
                        && out.size() == item.getChildren().size();
    }

    /** Works out what each match becomes, off the FX thread, and shows it in the rows. */
    private void updatePreviews() {
        int generation = ++previewGeneration;
        String replacement = replaceField.getText();
        if (replacement == null || replacement.isEmpty() || results.isEmpty()) {
            if (!previews.isEmpty()) {
                previews = Map.of();
                tree.refresh();
            }
            return;
        }
        SearchQuery query = searched;
        List<LineMatch> matches =
                results.stream().flatMap(f -> f.matches().stream()).toList();
        OffFx.then(PREVIEW_SITE, () -> MultiFileSearch.replacements(matches, query, replacement), answer -> {
            Map<LineMatch, String> worked = answer.value();
            if (generation == previewGeneration && worked != null) {
                previews = worked;
                tree.refresh();
            }
        });
    }

    /** {@link com.editora.perf.BlockingSites} name of the replacement previews' work. */
    static final String PREVIEW_SITE = "SearchPanel.previews";

    /**
     * Selects the next ({@code delta} 1) or the previous (-1) match, going round at the ends, and opens it with the
     * keyboard in the editor; false when there are no results.
     */
    boolean stepMatch(int delta) {
        List<TreeItem<Row>> matches = new ArrayList<>();
        int from = -1;
        TreeItem<Row> selected = tree.getSelectionModel().getSelectedItem();
        for (TreeItem<Row> file : tree.getRoot().getChildren()) {
            if (file == selected) {
                from = delta > 0 ? matches.size() - 1 : matches.size();
            }
            for (TreeItem<Row> match : file.getChildren()) {
                if (match == selected) {
                    from = matches.size();
                }
                matches.add(match);
            }
        }
        if (matches.isEmpty()) {
            return false;
        }
        int next =
                selected == null ? (delta > 0 ? 0 : matches.size() - 1) : Math.floorMod(from + delta, matches.size());
        TreeItem<Row> item = matches.get(next);
        TreeItem<Row> parent = item.getParent();
        suppressNavigation = true; // opened once, below
        if (parent != null) {
            parent.setExpanded(true);
        }
        tree.getSelectionModel().select(item);
        suppressNavigation = false;
        tree.scrollTo(Math.max(0, tree.getRow(item) - 3));
        return openSelectedMatch();
    }

    /** Binds the query combo's dropdown to the persistent search-history list (most-recent first). */
    public void setHistory(ObservableList<String> history) {
        queryCombo.setItems(history);
    }

    /** Double-click / Enter: open the selected match and move focus into the editor (else toggle a header). */
    private void activateSelected() {
        openSelectedMatch();
    }

    /**
     * Opens the selected match and moves the keyboard into the editor (a file's heading folds or unfolds);
     * false when no row is selected.
     */
    boolean openSelectedMatch() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null) {
            return false;
        }
        Row row = item.getValue();
        if (row.match() != null) {
            actions.openMatch(row.file(), row.match().line(), row.match().col(), true);
        } else {
            item.setExpanded(!item.isExpanded());
        }
        return true;
    }

    /** Copies the selected match's line, or a file heading's path; false when no row is selected. */
    boolean copySelected() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        Row row = item == null ? null : item.getValue();
        if (row == null) {
            return false;
        }
        LineMatch match = row.match();
        String line = match == null ? "" : match.lineText().strip();
        return RowMenus.copy(match == null || line.isEmpty() ? String.valueOf(row.file()) : line);
    }

    /** Single click / keyboard selection: preview the selected match (jump there, keep focus in the panel). */
    private void openSelected(boolean focusEditor) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == null) {
            return;
        }
        Row row = item.getValue();
        if (row.match() != null) {
            actions.openMatch(row.file(), row.match().line(), row.match().col(), focusEditor);
        }
    }

    /** Populates the tree from a search outcome (called on the FX thread by the controller). */
    public void setResults(SearchService.Outcome outcome) {
        TreeItem<Row> root = new TreeItem<>();
        for (FileResult fr : outcome.files()) {
            TreeItem<Row> fileItem = new TreeItem<>(new Row(fr.file(), null));
            fileItem.setExpanded(true);
            for (LineMatch m : fr.matches()) {
                fileItem.getChildren().add(new TreeItem<>(new Row(fr.file(), m)));
            }
            root.getChildren().add(fileItem);
        }
        results = List.copyOf(outcome.files());
        leftOut.clear();
        previews = Map.of();
        suppressNavigation = true; // swapping the root clears the selection — don't let that auto-open
        tree.setRoot(root);
        suppressNavigation = false;
        found = outcome.totalMatches() == 0
                ? tr("search.none")
                : tr(
                        outcome.truncated() ? "search.summaryTruncated" : "search.summary",
                        outcome.totalMatches(),
                        outcome.fileCount());
        showSummary();
        updatePreviews();
    }

    /** What the last search found, in words. */
    private String found = "";

    private void showSummary() {
        int out = leftOut.values().stream().mapToInt(Set::size).sum();
        summary.setText(out == 0 ? found : tr("search.summaryLeftOut", found, out));
    }

    /** Empties the results and shows {@code message} where the summary goes (an invalid regex). */
    public void showError(String message) {
        clearResults();
        summary.setText(message);
    }

    /** Empties the results tree + summary (e.g. when the query is cleared). */
    private void clearResults() {
        results = List.of();
        leftOut.clear();
        previews = Map.of();
        previewGeneration++;
        suppressNavigation = true; // the root swap clears the selection — don't let that auto-open
        tree.setRoot(new TreeItem<>());
        suppressNavigation = false;
        summary.setText("");
    }

    /** Re-runs the current search (e.g. after a replace) if there is a query. */
    public void refresh() {
        runSearch();
    }

    /** Pre-fills the search field (e.g. from the editor's single-line selection) and runs the search. */
    public void setQuery(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        queryCombo.getEditor().setText(text);
        runSearch();
    }

    /** Returns focus to the results tree (after a preview-open, so keyboard nav keeps working there). */
    public void focusResults() {
        tree.requestFocus();
    }

    @Override
    public void focusFirstItem() {
        queryCombo.getEditor().requestFocus();
        queryCombo.getEditor().selectAll();
    }

    private static final PseudoClass LEFT_OUT = PseudoClass.getPseudoClass("left-out");

    /** How much of a line is shown before a match whose replacement is shown. */
    private static final int BEFORE_SHOWN = 40;

    /**
     * Renders a file header (name + match count) or a match line (line number + trimmed preview); with a
     * replacement typed, the match struck through and what it becomes after it.
     */
    private final class RowCell extends TreeCell<Row> {
        @Override
        protected void updateItem(Row row, boolean empty) {
            super.updateItem(row, empty);
            setGraphic(null);
            setAccessibleText(null);
            if (empty || row == null) {
                setText(null);
                getStyleClass().remove("search-file-row");
                pseudoClassStateChanged(LEFT_OUT, false);
                return;
            }
            boolean out = isLeftOut(row, getTreeItem());
            pseudoClassStateChanged(LEFT_OUT, out);
            LineMatch match = row.match();
            if (match == null) {
                int count =
                        getTreeItem() == null ? 0 : getTreeItem().getChildren().size();
                setText(row.file().getFileName() + "  (" + count + ")");
                if (!getStyleClass().contains("search-file-row")) {
                    getStyleClass().add("search-file-row");
                }
                return;
            }
            getStyleClass().remove("search-file-row");
            String becomes = out ? null : previews.get(match);
            if (becomes != null) {
                showReplacement(match, becomes);
                return;
            }
            String preview = match.lineText().strip();
            setText(match.line() + ":  " + cut(preview));
        }

        private void showReplacement(LineMatch match, String becomes) {
            String line = match.lineText();
            int start = Math.clamp(match.col() - 1, 0, line.length());
            int end = Math.min(start + match.length(), line.length());
            String before = line.substring(0, start).stripLeading();
            if (before.length() > BEFORE_SHOWN) {
                before = "…" + before.substring(before.length() - BEFORE_SHOWN);
            }
            String old = cut(line.substring(start, end));
            String now = cut(becomes.replace("\n", "⏎").replace('\t', ' '));
            setText(null);
            setGraphic(new HBox(
                    piece(match.line() + ":  " + before, null),
                    piece(old, "search-replaced"),
                    piece(now, "search-replacement"),
                    piece(cut(line.substring(end).stripTrailing()), null)));
            setAccessibleText(match.line() + ":  " + before + old + " → " + now);
        }

        private static Label piece(String text, @Nullable String style) {
            Label label = new Label(text);
            label.setMinWidth(Region.USE_PREF_SIZE);
            if (style != null) {
                label.getStyleClass().add(style);
            }
            return label;
        }

        private static String cut(String text) {
            return text.length() > 200 ? text.substring(0, 200) + "…" : text;
        }
    }
}
