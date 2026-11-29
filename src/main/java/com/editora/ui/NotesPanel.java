package com.editora.ui;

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
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import com.editora.command.KeyDispatcher;
import com.editora.config.NoteScope;
import com.editora.config.NoteStatus;
import com.editora.config.PersonalNote;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Personal Notes tool window: every note (across all files, open or closed) grouped by <b>project</b> then
 * by file, in a tree. It always shows the <b>General</b> (no-project) bucket and the <b>current</b> project's
 * bucket plus every other project's bucket (folded by default); a scope toggle can narrow the tree back to
 * General + current. Enter / double-click opens the file and jumps to the note; a
 * right-click menu edits the body, resolves/reopens, or deletes. Reads the persisted notes map directly (so it
 * includes closed files) and routes mutations back through {@link Actions}. Mirrors {@link BookmarksPanel}.
 */
public class NotesPanel extends VBox implements ToolWindowContent {

    /** The cross-project view the panel renders: every bucket, the current project key, and a key→name resolver. */
    public record Scope(
            Map<String, Map<String, List<PersonalNote>>> byProject,
            String currentKey,
            Function<String, String> nameFor) {}

    /**
     * Mutations the panel asks the controller to perform (file key = canonical path in the notes map). Each
     * mutation carries the row's {@code projectKey} — the bucket it lives in ({@code ""} = General) — because the
     * panel shows more than one bucket at once (General + current + others), so the controller must target the
     * right one rather than always the active project's.
     */
    public interface Actions {
        void openAndJump(String projectKey, String fileKey, PersonalNote note);

        void editBody(String projectKey, String fileKey, PersonalNote note);

        void setStatus(String projectKey, String fileKey, PersonalNote note, NoteStatus status);

        void delete(String projectKey, String fileKey, PersonalNote note);

        void deleteAll(String projectKey, String fileKey);
    }

    private sealed interface Row permits ProjectRow, FileRow, NoteRow {}

    private record ProjectRow(String key, String name, boolean current) implements Row {}

    private record FileRow(String projectKey, String fileKey, boolean folder) implements Row {}

    private record NoteRow(String projectKey, String fileKey, PersonalNote note) implements Row {}

    private static final String SCOPE_HINT = tr("notes.scopeTip");

    private final Supplier<Scope> source;
    private final Actions actions;
    private final TextField filterField = new TextField();
    private final ToggleButton showAll = new ToggleButton();
    private final HBox header;
    private final TreeView<Row> tree = new TreeView<>();
    private final StackPane placeholderPane;
    private final StackPane treePane;

    private String currentKey = "";

    public NotesPanel(Supplier<Scope> source, Actions actions) {
        this.source = source;
        this.actions = actions;
        getStyleClass().add("notes-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 4);

        filterField.setPromptText(tr("notes.filterPrompt"));
        filterField.setAccessibleText(tr("notes.filterPrompt"));
        filterField.getStyleClass().add("notes-filter");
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
        // Trailing clear ("✕") button — visible only while the filter has text (mirrors the Project panel).
        Button clear = new Button("✕");
        clear.getStyleClass().add("project-filter-clear");
        clear.setFocusTraversable(false);
        Icons.name(clear, tr("project.filterClear"));
        clear.setOnAction(e -> {
            filterField.clear();
            filterField.requestFocus();
        });
        clear.visibleProperty().bind(filterField.textProperty().isEmpty().not());
        ClearableField.command(filterField, clear);
        clear.managedProperty().bind(clear.visibleProperty());
        HBox.setHgrow(filterField, Priority.ALWAYS);

        // Notes from every project are visible by default. Non-current project groups remain collapsed,
        // matching the Bookmarks panel without expanding unrelated content into the active project view.
        showAll.setGraphic(Icons.project());
        showAll.getStyleClass().addAll("flat", "scope-toggle");
        showAll.setFocusTraversable(false);
        CommandTips.name(showAll, "notes.toggleAllProjects");
        showAll.setSelected(true);
        showAll.selectedProperty().addListener((o, w, n) -> refresh());

        // An info badge explaining that personal notes are scoped per project.
        Label info = new Label("ⓘ");
        info.getStyleClass().add("info-badge");
        Tooltip infoTip = ControlNames.tooltip(SCOPE_HINT);
        infoTip.setWrapText(true);
        UiZoom.follow(info, () -> infoTip.setMaxWidth(UiZoom.px(320)));
        Tooltip.install(info, infoTip);

        header = UiZoom.spacing(new HBox(filterField, clear, showAll, info), 6);
        header.getStyleClass().add("project-filter-bar");
        header.setAlignment(Pos.CENTER_LEFT);

        tree.setShowRoot(false);
        tree.getStyleClass().add("notes-tree");
        tree.setAccessibleText(tr("toolwindow.notes"));
        tree.setCellFactory(t -> new NoteCell());
        RowContextMenu.install(tree); // Menu key / Shift+F10 open the selected row's menu (cells are not focusable)
        // Delete removes the selected entry here, whatever a keymap may bind the key to globally.
        tree.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("delete"));
        VBox.setVgrow(tree, Priority.ALWAYS);
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                activateSelected();
            }
        });
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                activateSelected();
                e.consume();
            } else if (e.getCode() == KeyCode.DELETE
                    && tree.getSelectionModel().getSelectedItem() != null
                    && tree.getSelectionModel().getSelectedItem().getValue() instanceof NoteRow n) {
                // Remove the selected note — the row menu's Delete, which was mouse-only.
                actions.delete(n.projectKey(), n.fileKey(), n.note());
                e.consume();
            }
        });

        Label placeholder = new Label(tr("notes.placeholder"));
        placeholder.getStyleClass().add("tool-window-placeholder");
        placeholder.setWrapText(true);
        placeholderPane = new StackPane(placeholder);
        placeholderPane.setMouseTransparent(true);
        treePane = new StackPane(tree, placeholderPane);
        VBox.setVgrow(treePane, Priority.ALWAYS);

        getChildren().addAll(header, treePane);
        refresh();
    }

    @Override
    public void focusFirstItem() {
        // Land on the filter field so the user can type to filter immediately; Down/Enter move into / open
        // the results (see FilterFieldNav in the constructor).
        filterField.requestFocus();
    }

    /** Show Notes from All Projects — as a click on the toggle (the tree is rebuilt). */
    void toggleAllProjects() {
        showAll.fire();
    }

    /** Rebuilds the tree grouped by project (General, current, and, by default, all others). */
    public void refresh() {
        String filter = filterField.getText() == null
                ? ""
                : filterField.getText().strip().toLowerCase(Locale.ROOT);
        Scope scope = source.get();
        Map<String, Map<String, List<PersonalNote>>> byProject = scope.byProject();
        if (filter.isEmpty()) {
            filterSearch.cancel();
            show(scope, byProject, null);
            return;
        }
        // Matched off the FX thread (PERF-01, Pauta 6.2.0), on a copy of each note's file and text; the tree shown
        // stays until the latest filter's answer lands.
        List<String> files = new ArrayList<>();
        List<PersonalNote> notes = new ArrayList<>();
        byProject
                .values()
                .forEach(bucket -> bucket.forEach((fileKey, list) -> {
                    if (list != null) {
                        for (PersonalNote note : list) {
                            files.add(fileKey);
                            notes.add(note);
                        }
                    }
                }));
        filterSearch.submit(
                () -> {
                    BlockingSites.enter(FILTER_SITE);
                    Set<PersonalNote> kept = Collections.newSetFromMap(new IdentityHashMap<>());
                    for (int i = 0; i < notes.size(); i++) {
                        if (matches(files.get(i), notes.get(i), filter)) {
                            kept.add(notes.get(i));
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

    /** Where the filter is matched against the notes: a picker thread, never the FX thread. */
    static final String FILTER_SITE = "NotesPanel.filter";

    /** The filter in flight: a newer keystroke (or refresh) supersedes it, and only the latest answer is shown. */
    private final LatestOnly filterSearch = PickerSearch.latest();

    /** Enter was pressed in the filter field while its answer was still coming: open the row once it lands. */
    private boolean activateWhenFiltered;

    /** Whether the tree is not yet the latest filter's (a test waits on it). */
    boolean filtering() {
        return filterSearch.pending();
    }

    /** Builds the tree: every note when {@code kept} is null, else the notes the filter kept. */
    private void show(
            Scope scope,
            Map<String, Map<String, List<PersonalNote>>> byProject,
            java.util.@Nullable Set<PersonalNote> kept) {
        currentKey = scope.currentKey() == null ? "" : scope.currentKey();

        List<String> withContent = new ArrayList<>();
        for (Map.Entry<String, Map<String, List<PersonalNote>>> e : byProject.entrySet()) {
            if (hasAnyNote(e.getValue())) {
                withContent.add(e.getKey());
            }
        }
        List<String> visible = ScopeGroups.visibleKeys(withContent, currentKey, showAll.isSelected(), scope.nameFor());

        TreeItem<Row> root = new TreeItem<>();
        for (String key : visible) {
            Map<String, List<PersonalNote>> bucket = byProject.get(key);
            if (bucket == null) {
                continue;
            }
            boolean current = key.equals(currentKey);
            TreeItem<Row> projectNode =
                    new TreeItem<>(new ProjectRow(key, scope.nameFor().apply(key), current));
            // Expand only the current project's group by default; General and every other project start
            // collapsed (in the no-project window, General *is* the current group, so it expands there).
            projectNode.setExpanded(current);
            bucket.forEach((fileKey, notes) -> {
                if (notes == null || notes.isEmpty()) {
                    return;
                }
                List<TreeItem<Row>> kids = new ArrayList<>();
                for (PersonalNote note : notes) {
                    if (kept == null || kept.contains(note)) {
                        kids.add(new TreeItem<>(new NoteRow(key, fileKey, note)));
                    }
                }
                if (!kids.isEmpty()) {
                    boolean folder = notes.stream().anyMatch(note -> note.scope() == NoteScope.FOLDER);
                    TreeItem<Row> fileItem = new TreeItem<>(new FileRow(key, fileKey, folder));
                    fileItem.setExpanded(true);
                    fileItem.getChildren().setAll(kids);
                    projectNode.getChildren().add(fileItem);
                }
            });
            if (!projectNode.getChildren().isEmpty()) {
                root.getChildren().add(projectNode);
            }
        }
        tree.setRoot(root);
        // The empty state describes the current project, not the entire shared notes store. Keep it visible
        // while other projects' folded groups remain available in the tree behind it.
        placeholderPane.setVisible(!hasAnyNote(byProject.get(currentKey)));
        getChildren().setAll(header, treePane);
    }

    private static boolean hasAnyNote(@Nullable Map<String, List<PersonalNote>> bucket) {
        if (bucket == null) {
            return false;
        }
        for (List<PersonalNote> v : bucket.values()) {
            if (v != null && !v.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code note} (in {@code fileKey}) matches {@code filter}, already lower-cased with {@link Locale#ROOT}.
     * Both sides fold the same way whatever the user's locale: in Turkish, the default {@code "INDEX"} lower-cases
     * to a dotless {@code "ındex"}, which a typed {@code "index"} never matched.
     */
    static boolean matches(String fileKey, PersonalNote note, String filter) {
        return fileKey.toLowerCase(Locale.ROOT).contains(filter)
                || note.body().toLowerCase(Locale.ROOT).contains(filter)
                || note.tags().stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(filter));
    }

    private void activateSelected() {
        TreeItem<Row> sel = tree.getSelectionModel().getSelectedItem();
        if (sel == null) {
            return;
        }
        if (sel.getValue() instanceof NoteRow n) {
            actions.openAndJump(n.projectKey(), n.fileKey(), n.note());
        } else {
            sel.setExpanded(!sel.isExpanded());
        }
    }

    private static String fileName(String key) {
        int slash = Math.max(key.lastIndexOf('/'), key.lastIndexOf('\\'));
        return slash >= 0 ? key.substring(slash + 1) : key;
    }

    /** First line of the note body, or a scope/status placeholder. */
    private static String noteLabel(PersonalNote note) {
        String body = note.body().strip();
        String firstLine = body.isEmpty() ? "" : body.lines().findFirst().orElse("");
        String text = firstLine.isEmpty() ? tr("notes.empty") : firstLine;
        if (note.status() == NoteStatus.RESOLVED) {
            text = "✓ " + text;
        } else if (note.status() == NoteStatus.ORPHANED) {
            text = "⚠ " + text;
        }
        return text;
    }

    private final class NoteCell extends TreeCell<Row> {
        @Override
        protected void updateItem(Row item, boolean empty) {
            super.updateItem(item, empty);
            setContextMenu(null);
            setTooltip(null);
            getStyleClass()
                    .removeAll(
                            "note-resolved",
                            "note-orphaned",
                            "notes-file-row",
                            "note-project-row",
                            "note-project-current");
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            if (item instanceof ProjectRow p) {
                setText(p.current() ? tr("scope.currentSuffix", p.name()) : p.name());
                getStyleClass().add("note-project-row");
                if (p.current()) {
                    getStyleClass().add("note-project-current");
                }
                setGraphic(p.key().isEmpty() ? Icons.notes() : Icons.project());
            } else if (item instanceof FileRow f) {
                setText(fileName(f.fileKey()));
                getStyleClass().add("notes-file-row");
                setGraphic(FileIcons.forProjectItem(fileName(f.fileKey()), f.folder()));
                setTooltip(ControlNames.tooltip(f.fileKey()));
                setContextMenu(new ContextMenu(fileMenuRows(f).toArray(MenuItem[]::new)));
            } else if (item instanceof NoteRow n) {
                setText(null);
                HBox row = UiZoom.spacing(new HBox(), 4);
                row.setAlignment(Pos.CENTER_LEFT);
                Text label = new Text(noteLabel(n.note()));
                label.getStyleClass().add("note-label");
                row.getChildren().addAll(Icons.notes(), label);
                if (n.note().scope() != NoteScope.FOLDER) {
                    Text line = new Text(tr("notes.line", n.note().anchor().line() + 1));
                    line.getStyleClass().add("note-line-number");
                    row.getChildren().add(line);
                }
                setGraphic(row);
                if (n.note().status() == NoteStatus.RESOLVED) {
                    getStyleClass().add("note-resolved");
                } else if (n.note().status() == NoteStatus.ORPHANED) {
                    getStyleClass().add("note-orphaned");
                }
                setContextMenu(new ContextMenu(noteMenuRows(n).toArray(MenuItem[]::new)));
            }
        }
    }

    /** A file row's menu: Delete All Notes in File, which {@code notes.deleteAllInSelectedFile} runs too. */
    private List<MenuItem> fileMenuRows(FileRow f) {
        MenuItem deleteAll = new MenuItem(tr("notes.deleteAllInFile"));
        deleteAll.setGraphic(Icons.trash());
        deleteAll.getStyleClass().add("danger"); // a destructive row reads red
        deleteAll.setOnAction(e -> actions.deleteAll(f.projectKey(), f.fileKey()));
        return List.of(MenuChords.tag(deleteAll, "notes.deleteAllInSelectedFile"));
    }

    /** A note's menu: Edit, Resolve / Reopen, Delete, each a command's on the selected note. */
    private List<MenuItem> noteMenuRows(NoteRow n) {
        MenuItem edit = new MenuItem(tr("notes.editBody"));
        edit.setGraphic(Icons.edit());
        edit.setOnAction(e -> actions.editBody(n.projectKey(), n.fileKey(), n.note()));
        boolean resolved = n.note().status() == NoteStatus.RESOLVED;
        MenuItem toggle = new MenuItem(resolved ? tr("notes.reopen") : tr("notes.resolve"));
        toggle.setGraphic(resolved ? Icons.refresh() : Icons.check());
        toggle.setOnAction(e -> actions.setStatus(
                n.projectKey(), n.fileKey(), n.note(), resolved ? NoteStatus.ACTIVE : NoteStatus.RESOLVED));
        MenuItem delete = new MenuItem(tr("notes.delete"));
        delete.setGraphic(Icons.trash());
        delete.getStyleClass().add("danger");
        delete.setOnAction(e -> actions.delete(n.projectKey(), n.fileKey(), n.note()));
        return List.of(
                MenuChords.tag(edit, "notes.editSelected"),
                MenuChords.tag(toggle, "notes.toggleSelectedResolved"),
                new SeparatorMenuItem(),
                MenuChords.tag(delete, "notes.deleteSelected"));
    }

    /**
     * Runs the row of the selected row's menu that command {@code commandId} stands for, as choosing it would
     * ({@link PanelRowCommands}); false when nothing is selected or its menu has no such row.
     */
    boolean runMenuRow(String commandId) {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        Row row = item == null ? null : item.getValue();
        List<MenuItem> rows =
                row instanceof FileRow f ? fileMenuRows(f) : row instanceof NoteRow n ? noteMenuRows(n) : List.of();
        return MenuRows.fire(rows, commandId);
    }
}
