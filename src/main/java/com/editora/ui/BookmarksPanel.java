package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;

import com.editora.command.KeyDispatcher;
import com.editora.config.Bookmark;
import com.editora.config.BookmarkMnemonics;
import com.editora.config.PathDisplay;
import com.editora.config.PathKeys;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Bookmarks tool window: every bookmark (across all files, open or closed) grouped by <b>project</b> then
 * by file, in a tree. It always shows the <b>General</b> (no-project) bucket and the <b>current</b> project's
 * bucket plus every other project's bucket (folded by default); a scope toggle can narrow the tree back to
 * General + current. Enter / double-click opens the file and jumps to the line; a
 * right-click menu edits the note or deletes bookmarks.
 *
 * <p>It reads the persisted bookmark map directly (so it includes files that aren't open) and routes mutations
 * back through {@link Actions}. Reordering (drag / Alt+Up-Down / menu) is confined to the current project's
 * group — the only editable bucket. Marks itself {@code editora.ownsKeys} for local Emacs navigation.
 */
public class BookmarksPanel extends VBox implements ToolWindowContent {

    /** The cross-project view the panel renders: every bucket, the current project key, and a key→name resolver. */
    public record Scope(
            Map<String, Map<String, List<Bookmark>>> byProject, String currentKey, Function<String, String> nameFor) {}

    /**
     * Mutations the panel asks the controller to perform (it knows which files are open). Each mutation carries
     * the row's {@code projectKey} — the bucket it lives in ({@code ""} = General) — because the panel shows more
     * than one bucket at once (General + current + others), so the controller must target the right one rather
     * than always the active project's.
     */
    public interface Actions {
        void openAndJump(String projectKey, Path file, int line);

        void setNote(String projectKey, Path file, int line, String note);

        void delete(String projectKey, Path file, int line);

        void deleteAll(String projectKey, Path file);
        /** Reorder a bookmark within its file (indices into that file's stored list, in the current project). */
        void moveBookmark(Path file, int fromIndex, int toIndex);
        /** Reorder a whole file group among the file headers (indices into the current project's file order). */
        void moveFile(int fromIndex, int toIndex);
    }

    /** Tree row: a project-group header, a file header, or a single bookmark. */
    private sealed interface Row permits ProjectRow, FileRow, MarkRow {}

    private record ProjectRow(String key, String name, boolean current) implements Row {}

    private record FileRow(String projectKey, Path file, boolean folder) implements Row {}

    private record MarkRow(String projectKey, Path file, Bookmark bm) implements Row {}

    private static final String SCOPE_HINT = tr("bookmarks.scopeTip");

    private final Supplier<Scope> source;
    private final Actions actions;
    private final TextField filterField = new TextField();
    private final ToggleButton showAll = new ToggleButton();
    private final HBox header;
    private final TreeView<Row> tree = new TreeView<>();
    private final StackPane placeholderPane;
    private final StackPane treePane;

    /** This window's project key, updated on each {@link #refresh()} — reordering is allowed only within it. */
    private String currentKey = "";

    /** In-scene single-line prompt (injected by MainController) used to edit a bookmark's note. */
    private OverlayInput.@Nullable Prompt prompt;

    /** The row to reselect after the next {@link #refresh()} (set just before a reorder). */
    private @Nullable Path reselectFile;

    private @Nullable Integer reselectLine; // null = reselect the file header row
    /** The tree item currently being dragged (for drag-and-drop reordering). */
    private @Nullable TreeItem<Row> draggedItem;

    public BookmarksPanel(Supplier<Scope> source, Actions actions) {
        this.source = source;
        this.actions = actions;
        getStyleClass().add("bookmarks-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 4);

        filterField.setPromptText(tr("bookmarks.filterPrompt"));
        filterField.setAccessibleText(tr("bookmarks.filterPrompt"));
        filterField.getStyleClass().add("bookmarks-filter");
        filterField.textProperty().addListener((o, w, n) -> {
            activateWhenFiltered = false; // typed on after Enter: the Enter was for the text before
            refresh();
        });
        // Down/Enter → into / open the results; Enter typed before the filter's answer opens the first of the latest
        FilterFieldNav.install(filterField, tree, () -> {
            if (filterSearch.pending()) {
                activateWhenFiltered = true;
            } else {
                activateSelected();
            }
        });
        HBox.setHgrow(filterField, Priority.ALWAYS);

        // Trailing clear ("✕") button — visible only while the filter has text (mirrors the Project/Notes panels).
        Button clearFilter = new Button("✕");
        clearFilter.getStyleClass().add("project-filter-clear");
        clearFilter.setFocusTraversable(false);
        Icons.name(clearFilter, tr("project.filterClear"));
        clearFilter.setOnAction(e -> {
            filterField.clear();
            filterField.requestFocus();
        });
        clearFilter.visibleProperty().bind(filterField.textProperty().isEmpty().not());
        ClearableField.command(filterField, clearFilter);
        clearFilter.managedProperty().bind(clearFilter.visibleProperty());

        // Bookmarks from every project are visible by default. Non-current project groups remain collapsed,
        // so this gives cross-project awareness without expanding their contents into the active project view.
        showAll.setGraphic(Icons.project());
        showAll.getStyleClass().addAll("flat", "scope-toggle");
        showAll.setFocusTraversable(false);
        CommandTips.name(showAll, "bookmarks.toggleAllProjects");
        showAll.setSelected(true);
        showAll.selectedProperty().addListener((o, w, n) -> refresh());

        // An info badge explaining that bookmarks are scoped per project.
        Label info = new Label("ⓘ");
        info.getStyleClass().add("info-badge");
        Tooltip infoTip = ControlNames.tooltip(SCOPE_HINT);
        infoTip.setWrapText(true);
        UiZoom.follow(info, () -> infoTip.setMaxWidth(UiZoom.px(320)));
        Tooltip.install(info, infoTip);
        header = UiZoom.spacing(new HBox(filterField, clearFilter, showAll, info), 6);
        header.getStyleClass().add("project-filter-bar");
        header.setAlignment(Pos.CENTER_LEFT);

        tree.setShowRoot(false);
        tree.getStyleClass().add("bookmarks-tree");
        tree.setAccessibleText(tr("toolwindow.bookmarks"));
        tree.setCellFactory(t -> new BookmarkCell());
        RowContextMenu.install(tree); // Menu key / Shift+F10 open the selected row's menu (cells are not focusable)
        // Delete removes the selected entry here, whatever a keymap may bind the key to globally.
        tree.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("delete"));
        VBox.setVgrow(tree, Priority.ALWAYS);
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                activateSelected();
            }
        });

        Label placeholder = new Label(tr("bookmarks.placeholder"));
        placeholder.getStyleClass().add("tool-window-placeholder");
        placeholder.setWrapText(true);
        placeholderPane = new StackPane(placeholder);
        placeholderPane.setMouseTransparent(true);
        treePane = new StackPane(tree, placeholderPane);
        VBox.setVgrow(treePane, Priority.ALWAYS);

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        refresh();
    }

    /** Bookmarks: Show from All Projects — as a click on the toggle (the tree is rebuilt). */
    void toggleAllProjects() {
        showAll.fire();
    }

    /**
     * Whether a bookmark in {@code fileName} with {@code label} matches {@code query}, already lower-cased with
     * {@link Locale#ROOT}. Both sides fold the same way whatever the user's locale: in Turkish, the default {@code
     * "INDEX"} lower-cases to a dotless {@code "ındex"}, which a typed {@code "index"} never matched.
     */
    static boolean matches(String fileName, String label, String query) {
        return fileName.toLowerCase(Locale.ROOT).contains(query)
                || label.toLowerCase(Locale.ROOT).contains(query);
    }

    /**
     * Rebuilds the tree grouped by project (General, current, and, by default, all others), then by
     * file. Each bucket's file order and each file's bookmark order are preserved verbatim (the user's drag/move
     * order), matching {@link com.editora.ui.MainController#allBookmarkEntries()} so the panel and the {@code M-g b}
     * jump picker agree.
     */
    public void refresh() {
        String query = filterField.getText() == null
                ? ""
                : filterField.getText().strip().toLowerCase(Locale.ROOT);
        Scope scope = source.get();
        Map<String, Map<String, List<Bookmark>>> byProject = scope.byProject();
        if (query.isEmpty()) {
            filterSearch.cancel();
            show(scope, byProject, null);
            return;
        }
        // Matched off the FX thread (PERF-01, Pauta 6.2.0), on a copy of each bookmark's file name and label; the tree
        // shown stays until the latest filter's answer lands.
        List<String> names = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Bookmark> marks = new ArrayList<>();
        byProject
                .values()
                .forEach(bucket -> bucket.forEach((file, list) -> {
                    if (list != null) {
                        for (Bookmark bm : list) {
                            names.add(PathDisplay.fileName(Path.of(file)));
                            labels.add(markLabel(bm));
                            marks.add(bm);
                        }
                    }
                }));
        filterSearch.submit(
                () -> {
                    BlockingSites.enter(FILTER_SITE);
                    Set<Bookmark> kept = Collections.newSetFromMap(new IdentityHashMap<>());
                    for (int i = 0; i < marks.size(); i++) {
                        if (matches(names.get(i), labels.get(i), query)) {
                            kept.add(marks.get(i));
                        }
                    }
                    return kept;
                },
                kept -> {
                    show(scope, byProject, kept);
                    if (activateWhenFiltered) {
                        activateWhenFiltered = false;
                        activateSelected();
                    }
                });
    }

    /** Where the filter is matched against the bookmarks: a picker thread, never the FX thread. */
    static final String FILTER_SITE = "BookmarksPanel.filter";

    /** The filter in flight: a newer keystroke (or refresh) supersedes it, and only the latest answer is shown. */
    private final LatestOnly filterSearch = PickerSearch.latest();

    /** Enter was pressed in the filter field while its answer was still coming: open the row once it lands. */
    private boolean activateWhenFiltered;

    /** Whether the tree is not yet the latest filter's (a test waits on it). */
    boolean filtering() {
        return filterSearch.pending();
    }

    /** Builds the tree: every bookmark when {@code kept} is null, else the bookmarks the filter kept. */
    private void show(
            Scope scope, Map<String, Map<String, List<Bookmark>>> byProject, java.util.@Nullable Set<Bookmark> kept) {
        currentKey = scope.currentKey() == null ? "" : scope.currentKey();

        List<String> withContent = new ArrayList<>();
        for (Map.Entry<String, Map<String, List<Bookmark>>> e : byProject.entrySet()) {
            if (hasAnyBookmark(e.getValue())) {
                withContent.add(e.getKey());
            }
        }
        List<String> visible = ScopeGroups.visibleKeys(withContent, currentKey, showAll.isSelected(), scope.nameFor());

        TreeItem<Row> root = new TreeItem<>();
        for (String key : visible) {
            Map<String, List<Bookmark>> bucket = byProject.get(key);
            if (bucket == null) {
                continue;
            }
            boolean current = key.equals(currentKey);
            TreeItem<Row> projectNode =
                    new TreeItem<>(new ProjectRow(key, scope.nameFor().apply(key), current));
            // Expand only the current project's group by default; General and every other project start
            // collapsed (in the no-project window, General *is* the current group, so it expands there).
            projectNode.setExpanded(current);
            for (Map.Entry<String, List<Bookmark>> e : bucket.entrySet()) {
                if (e.getValue() == null || e.getValue().isEmpty()) {
                    continue;
                }
                Path file = Path.of(e.getKey());
                boolean folder = e.getValue().stream().anyMatch(Bookmark::isFolder);
                TreeItem<Row> fileNode = new TreeItem<>(new FileRow(key, file, folder));
                fileNode.setExpanded(true);
                for (Bookmark bm : e.getValue()) {
                    if (kept == null || kept.contains(bm)) {
                        fileNode.getChildren().add(new TreeItem<>(new MarkRow(key, file, bm)));
                    }
                }
                if (!fileNode.getChildren().isEmpty()) {
                    projectNode.getChildren().add(fileNode);
                }
            }
            if (!projectNode.getChildren().isEmpty()) {
                root.getChildren().add(projectNode);
            }
        }
        tree.setRoot(root);
        // The empty state describes the current project, not the entire shared bookmark store. Keep it when
        // another project has bookmarks, while leaving those collapsed project headers visible behind it.
        placeholderPane.setVisible(!hasAnyBookmark(byProject.get(currentKey)));
        getChildren().setAll(header, treePane);
        applyPendingSelection();
    }

    private static boolean hasAnyBookmark(@Nullable Map<String, List<Bookmark>> bucket) {
        if (bucket == null) {
            return false;
        }
        for (List<Bookmark> v : bucket.values()) {
            if (v != null && !v.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Whether reordering may run now: no filter (so tree indices map to stored ones). Callers also require the
     *  row to be in the current project's group via {@link #inCurrentGroup}. */
    private boolean reorderEnabled() {
        return filterField.getText() == null || filterField.getText().isBlank();
    }

    /** The project-group ancestor of {@code item}, or null. */
    private static TreeItem<Row> projectNodeOf(TreeItem<Row> item) {
        TreeItem<Row> p = item;
        while (p != null && !(p.getValue() instanceof ProjectRow)) {
            p = p.getParent();
        }
        return p;
    }

    /** Whether {@code item} lives under the current project's group (the only bucket reordering can mutate). */
    private boolean inCurrentGroup(TreeItem<Row> item) {
        TreeItem<Row> pn = projectNodeOf(item);
        return pn != null && pn.getValue() instanceof ProjectRow pr && pr.key().equals(currentKey);
    }

    /** Reselects the row remembered before a reorder (so repeated Alt+Up/Down keeps moving the same row). */
    private void applyPendingSelection() {
        if (reselectFile == null) {
            return;
        }
        for (TreeItem<Row> projectNode : tree.getRoot().getChildren()) {
            for (TreeItem<Row> fileNode : projectNode.getChildren()) {
                if (!(fileNode.getValue() instanceof FileRow fr) || !PathKeys.samePath(fr.file(), reselectFile)) {
                    continue;
                }
                TreeItem<Row> target = fileNode;
                if (reselectLine != null) {
                    for (TreeItem<Row> markItem : fileNode.getChildren()) {
                        if (((MarkRow) markItem.getValue()).bm().line() == reselectLine) {
                            target = markItem;
                            break;
                        }
                    }
                }
                int idx = tree.getRow(target);
                if (idx >= 0) {
                    tree.getSelectionModel().select(idx);
                    tree.scrollTo(idx);
                }
                reselectFile = null;
                reselectLine = null;
                return;
            }
        }
        reselectFile = null;
        reselectLine = null;
    }

    /** Moves keyboard focus into the panel (the filter field), for window-switching. */
    public void focusContent() {
        filterField.requestFocus();
    }

    @Override
    public void focusFirstItem() {
        // Land on the filter field so the user can type to filter immediately; Down/Enter move into / open
        // the results (see FilterFieldNav in the constructor).
        filterField.requestFocus();
    }

    // --- keyboard navigation (mirrors StructurePanel) ---

    private void onKey(KeyEvent e) {
        switch (e.getCode()) {
            case DELETE -> {
                // Remove the selected entry — the row menu's Delete, which was mouse-only. Tree only: in the
                // filter field Delete edits text.
                TreeItem<Row> sel = tree.getSelectionModel().getSelectedItem();
                if (e.getTarget() != tree || sel == null) {
                    return;
                }
                if (sel.getValue() instanceof MarkRow m) {
                    deleteMark(m);
                } else if (sel.getValue() instanceof FileRow f) {
                    deleteFile(f); // confirms first, as the menu does
                }
                e.consume();
            }
            case ENTER -> {
                activateSelected();
                e.consume();
            }
            case DOWN -> {
                if (e.isAltDown()) {
                    moveSelected(1);
                } else {
                    move(1);
                }
                e.consume();
            }
            case UP -> {
                if (e.isAltDown()) {
                    moveSelected(-1);
                } else {
                    move(-1);
                }
                e.consume();
            }
            default -> {
                if (!e.isControlDown()) {
                    return;
                }
                switch (e.getCode()) {
                    case N -> {
                        move(1);
                        e.consume();
                    }
                    case P -> {
                        move(-1);
                        e.consume();
                    }
                    case F -> {
                        expandOrDescend();
                        e.consume();
                    }
                    case B -> {
                        collapseOrAscend();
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

    private void move(int delta) {
        int rows = tree.getExpandedItemCount();
        if (rows == 0) {
            return;
        }
        int idx = tree.getSelectionModel().getSelectedIndex();
        int next = idx < 0 ? (delta > 0 ? 0 : rows - 1) : Math.floorMod(idx + delta, rows);
        tree.getSelectionModel().select(next);
        tree.scrollTo(next);
    }

    private void expandOrDescend() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item != null && !item.isLeaf() && !item.isExpanded()) {
            item.setExpanded(true);
        } else {
            move(1);
        }
    }

    private void collapseOrAscend() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null) {
            move(-1);
            return;
        }
        if (!item.isLeaf() && item.isExpanded()) {
            item.setExpanded(false);
        } else if (item.getParent() != null && item.getParent() != tree.getRoot()) {
            tree.getSelectionModel().select(item.getParent());
            tree.scrollTo(tree.getSelectionModel().getSelectedIndex());
        } else {
            move(-1);
        }
    }

    private void activateSelected() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null) {
            return;
        }
        if (item.getValue() instanceof MarkRow m) {
            actions.openAndJump(m.projectKey(), m.file(), m.bm().line());
        } else {
            item.setExpanded(!item.isExpanded()); // a project or file header toggles
        }
    }

    // --- reordering (Alt+Up/Down, context menu, drag-and-drop) — current project group only ---

    /** Moves the selected bookmark within its file, or the selected file group among files, by {@code delta}. */
    private void moveSelected(int delta) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || !reorderEnabled() || !inCurrentGroup(item)) {
            return;
        }
        if (item.getValue() instanceof MarkRow m) {
            TreeItem<Row> parent = item.getParent();
            int from = parent.getChildren().indexOf(item);
            moveMark(
                    m.file(),
                    m.bm().line(),
                    from,
                    from + delta,
                    parent.getChildren().size());
        } else if (item.getValue() instanceof FileRow f) {
            var siblings = item.getParent().getChildren(); // the project group's file headers
            int from = siblings.indexOf(item);
            moveFileGroup(f.file(), from, from + delta, siblings.size());
        }
    }

    private void moveMark(Path file, int line, int from, int to, int count) {
        if (to < 0 || to >= count || from == to) {
            return;
        }
        reselectFile = file; // restore selection on this bookmark after the refresh
        reselectLine = line;
        actions.moveBookmark(file, from, to);
    }

    private void moveFileGroup(Path file, int from, int to, int count) {
        if (to < 0 || to >= count || from == to) {
            return;
        }
        reselectFile = file;
        reselectLine = null;
        actions.moveFile(from, to);
    }

    /** Whether {@code src} may be dropped onto {@code target}: a bookmark onto a sibling, or a file onto a sibling
     *  file — both within the current project's group (the only editable bucket). */
    private boolean canDrop(@Nullable TreeItem<Row> src, TreeItem<Row> target) {
        if (src == null || target == null || src == target || !inCurrentGroup(src) || !inCurrentGroup(target)) {
            return false;
        }
        if (src.getValue() instanceof MarkRow sm && target.getValue() instanceof MarkRow tm) {
            return PathKeys.samePath(sm.file(), tm.file());
        }
        // Two file headers under the same project group.
        return src.getValue() instanceof FileRow
                && target.getValue() instanceof FileRow
                && src.getParent() == target.getParent();
    }

    private void handleDrop(@Nullable TreeItem<Row> src, TreeItem<Row> target, boolean after) {
        if (src == null || !canDrop(src, target) || !reorderEnabled()) {
            return;
        }
        if (src.getValue() instanceof MarkRow sm) {
            var siblings = src.getParent().getChildren();
            int from = siblings.indexOf(src);
            moveMark(
                    sm.file(),
                    sm.bm().line(),
                    from,
                    insertIndex(from, siblings.indexOf(target), after),
                    siblings.size());
        } else if (src.getValue() instanceof FileRow sf) {
            var files = src.getParent().getChildren(); // sibling file headers within the project group
            int from = files.indexOf(src);
            moveFileGroup(sf.file(), from, insertIndex(from, files.indexOf(target), after), files.size());
        }
    }

    /** Index to insert at after removing {@code from}, so the row lands before/after {@code target}. */
    static int insertIndex(int from, int target, boolean after) {
        int t = target > from ? target - 1 : target; // removing 'from' shifts later indices down by one
        return t + (after ? 1 : 0);
    }

    private static void toggleStyle(Node node, String styleClass, boolean on) {
        node.getStyleClass().remove(styleClass);
        if (on) {
            node.getStyleClass().add(styleClass);
        }
    }

    // --- editing ---

    private void editNote(MarkRow m) {
        if (prompt == null) {
            return;
        }
        prompt.show(
                tr("dialog.bookmarkNote.title"),
                tr("dialog.bookmarkNote.content"),
                m.bm().note(),
                note -> actions.setNote(m.projectKey(), m.file(), m.bm().line(), note.strip()));
    }

    /** Injects the in-scene prompt used to edit a bookmark's note (so the panel needs no overlay host). */
    public void setPrompt(OverlayInput.Prompt prompt) {
        this.prompt = prompt;
    }

    /** Removes one bookmark, after asking, as the editor's right-click menu does for the same removal. */
    private void deleteMark(MarkRow m) {
        if (Confirm.ask(
                getScene() == null ? null : getScene().getWindow(),
                BookmarkCoordinator.removeQuestion(m.bm().line()))) {
            actions.delete(m.projectKey(), m.file(), m.bm().line());
        }
    }

    private void deleteFile(FileRow f) {
        if (Confirm.ask(
                getScene() == null ? null : getScene().getWindow(),
                BookmarkCoordinator.deleteFileQuestion(PathDisplay.fileName(f.file())))) {
            actions.deleteAll(f.projectKey(), f.file());
        }
    }

    /**
     * Leaf label for a bookmark: its mnemonic if it has one, then the note, else the captured line text,
     * else "line N".
     *
     * <p>The mnemonic leads because it is the only part of a bookmark that is otherwise invisible — the
     * note and the line text are already on screen in the editor, but a shortcut you cannot see is a
     * shortcut you will not remember you assigned.
     */
    private static String markLabel(Bookmark bm) {
        if (bm.isFolder()) {
            return tr("bookmarks.folder");
        }
        String mnemonic = BookmarkMnemonics.label(bm);
        String prefix = mnemonic.isEmpty() ? "" : mnemonic + " ";
        if (!bm.note().isEmpty()) {
            return prefix + bm.note();
        }
        if (!bm.lineText().isEmpty()) {
            return prefix + bm.lineText();
        }
        return prefix + "line " + (bm.line() + 1);
    }

    /**
     * The menu of {@code item}: a file's Delete All in File, a bookmark's Edit Note and Delete, then Move Up and Move
     * Down (only in the current project's group). Each row is a command's on the selected row
     * ({@link PanelRowCommands}); a right-click selects the row first.
     */
    private List<MenuItem> menuRows(@Nullable TreeItem<Row> item, Row value) {
        List<MenuItem> rows = new ArrayList<>();
        if (value instanceof FileRow f) {
            MenuItem deleteAll = new MenuItem(tr("bookmarks.deleteAllInFile"));
            deleteAll.setGraphic(Icons.trash());
            deleteAll.getStyleClass().add("danger"); // a destructive row reads red
            deleteAll.setOnAction(e -> deleteFile(f));
            rows.add(MenuChords.tag(deleteAll, "bookmarks.deleteAllInSelectedFile"));
        } else if (value instanceof MarkRow m) {
            MenuItem edit = new MenuItem(tr("bookmarks.editNoteItem"));
            edit.setGraphic(Icons.edit());
            edit.setOnAction(e -> editNote(m));
            MenuItem delete = new MenuItem(tr("bookmarks.deleteItem"));
            delete.setGraphic(Icons.trash());
            delete.getStyleClass().add("danger");
            delete.setOnAction(e -> deleteMark(m));
            rows.add(MenuChords.tag(edit, "bookmarks.editSelectedNote"));
            rows.add(MenuChords.tag(delete, "bookmarks.deleteSelected"));
        } else {
            return rows;
        }
        // "Move Up"/"Move Down" act on this row (only for the current project's group).
        String cannot =
                item == null ? "row.unavailable.noSelection" : moveReason(reorderEnabled(), inCurrentGroup(item));
        MenuItem up = new MenuItem(tr("bookmarks.moveUp"));
        up.setGraphic(Icons.arrowUp());
        up.setOnAction(e -> {
            if (item != null) {
                tree.getSelectionModel().select(item);
            }
            moveSelected(-1);
        });
        MenuItem down = new MenuItem(tr("bookmarks.moveDown"));
        down.setGraphic(Icons.arrowDown());
        down.setOnAction(e -> {
            if (item != null) {
                tree.getSelectionModel().select(item);
            }
            moveSelected(1);
        });
        RowReasons.because(up, cannot);
        RowReasons.because(down, cannot);
        rows.add(new SeparatorMenuItem());
        rows.add(MenuChords.tag(up, "bookmarks.moveSelectedUp"));
        rows.add(MenuChords.tag(down, "bookmarks.moveSelectedDown"));
        return rows;
    }

    /**
     * Runs the row of the selected row's menu that command {@code commandId} stands for, as choosing it would
     * ({@link PanelRowCommands}); false when nothing is selected, or its menu has no such row or has it grayed out.
     */
    boolean runMenuRow(String commandId) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        return item != null && item.getValue() != null && MenuRows.fire(menuRows(item, item.getValue()), commandId);
    }

    /** Why the selected row's menu grays the row {@code commandId} stands for, as it says it; null otherwise. */
    @Nullable
    String menuRowReason(String commandId) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        return item == null || item.getValue() == null
                ? null
                : MenuRows.reason(menuRows(item, item.getValue()), commandId);
    }

    private final class BookmarkCell extends TreeCell<Row> {
        BookmarkCell() {
            // Drag-and-drop reordering (mirrors the tab strip's visuals): a translucent ghost follows
            // the cursor, the dragged row dims, and an accent insertion line shows on the target row's
            // top/bottom edge for the side it would drop on.
            setOnDragDetected(e -> {
                if (!reorderEnabled() || getItem() == null || !inCurrentGroup(getTreeItem())) {
                    return; // only current-project rows are reorderable
                }
                draggedItem = getTreeItem();
                Dragboard db = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString("bookmark-row"); // a drag needs a payload, even if unused
                db.setContent(content);
                SnapshotParameters params = new SnapshotParameters();
                params.setFill(Color.TRANSPARENT);
                db.setDragView(snapshot(params, null), e.getX(), e.getY());
                tree.refresh(); // repaint so the dragged row picks up the dimmed style
                e.consume();
            });
            setOnDragOver(e -> {
                if (canDrop(draggedItem, getTreeItem())) {
                    e.acceptTransferModes(TransferMode.MOVE);
                    boolean after = e.getY() > getHeight() / 2;
                    toggleStyle(this, "bookmark-drop-below", after);
                    toggleStyle(this, "bookmark-drop-above", !after);
                }
                e.consume();
            });
            setOnDragExited(e -> clearDropMarkers());
            setOnDragDropped(e -> {
                clearDropMarkers();
                handleDrop(draggedItem, getTreeItem(), e.getY() > getHeight() / 2);
                e.setDropCompleted(true);
                e.consume();
            });
            setOnDragDone(e -> {
                draggedItem = null;
                clearDropMarkers();
                tree.refresh(); // clear the dimmed style
                e.consume();
            });
        }

        private void clearDropMarkers() {
            getStyleClass().removeAll("bookmark-drop-above", "bookmark-drop-below");
        }

        @Override
        protected void updateItem(Row item, boolean empty) {
            super.updateItem(item, empty);
            // Cells are reused as the tree scrolls/rebuilds; never let styling leak onto a reused cell.
            clearDropMarkers();
            getStyleClass().removeAll("bookmark-file-row", "bookmark-project-row", "bookmark-project-current");
            toggleStyle(this, "bookmark-dragging", !empty && item != null && getTreeItem() == draggedItem);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setContextMenu(null);
                setTooltip(null);
                return;
            }
            if (item instanceof ProjectRow p) {
                setText(p.current() ? tr("scope.currentSuffix", p.name()) : p.name());
                getStyleClass().add("bookmark-project-row");
                if (p.current()) {
                    getStyleClass().add("bookmark-project-current");
                }
                setGraphic(p.key().isEmpty() ? Icons.notes() : Icons.project());
                setTooltip(null);
                setContextMenu(null);
            } else if (item instanceof FileRow f) {
                setText(PathDisplay.fileName(f.file()));
                getStyleClass().add("bookmark-file-row");
                setGraphic(FileIcons.forProjectItem(PathDisplay.fileName(f.file()), f.folder()));
                setTooltip(ControlNames.tooltip(f.file().toString()));
                setContextMenu(new ContextMenu(menuRows(getTreeItem(), item).toArray(MenuItem[]::new)));
            } else if (item instanceof MarkRow m) {
                setText(null);
                HBox row = UiZoom.spacing(new HBox(), 4);
                row.setAlignment(Pos.CENTER_LEFT);
                Text label = new Text(markLabel(m.bm()));
                label.getStyleClass().add("bookmark-label");
                row.getChildren().addAll(Icons.bookmark(), label);
                if (!m.bm().isFolder()) {
                    Text line = new Text(tr("bookmarks.line", m.bm().line() + 1));
                    line.getStyleClass().add("bookmark-line-number");
                    row.getChildren().add(line);
                }
                setGraphic(row);
                setTooltip(ControlNames.tooltip(
                        m.bm().isFolder() ? m.file().toString() : m.file() + ":" + (m.bm().line() + 1)));
                setContextMenu(new ContextMenu(menuRows(getTreeItem(), item).toArray(MenuItem[]::new)));
            }
        }
    }

    /**
     * Why Move Up / Move Down cannot move the selected bookmark (the key of its sentence), or null when they can: the
     * list is filtered, or the row is another project's. Pure.
     */
    static @Nullable String moveReason(boolean unfiltered, boolean currentProject) {
        if (!unfiltered) {
            return "row.unavailable.bookmarksFiltered";
        }
        return currentProject ? null : "row.unavailable.otherProjectsBookmark";
    }
}
