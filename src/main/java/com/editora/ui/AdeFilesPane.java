package com.editora.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.diff.BinaryDiff;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Files pane (docs/ade-side-panes.md): a read-only tree of the folder the shown chat works in, and a
 * read-only viewer of the file selected in it. The files the chat's agent touched ({@link AdeTouchedFiles}) are marked
 * with ✎ and "changed" in words, and a folder that holds one with •, beside their colour (ACC-05). Enter or a
 * double-click on a file opens it in the IDE window on the folder, at the viewer's caret line when the viewer shows it.
 *
 * <p>The tree reads a folder's entries the first time it is expanded, off the FX thread, and keeps no file watcher:
 * a file the agent touches that its folder does not list yet makes that folder read again, and Refresh reads every
 * expanded folder. While on screen it watches the chat's transcript; hidden, it watches nothing.
 *
 * <p>Over the tree, a filter field and a <b>Changed only</b> switch (ADE UI/UX review 2026-12-11, W26): either turns
 * the tree into a flat list of matching files, by their path in the folder. Changed only lists the files the agent
 * changed; a filter walks the whole folder off the FX thread, as the IDE's walks do (ignored folders left out), so a
 * file in a folder past {@link #MAX_ENTRIES} entries can be found. FX thread.
 */
final class AdeFilesPane extends AdeFolderPane {

    /** Most entries a folder lists; the rest are left out, with a row saying so. */
    static final int MAX_ENTRIES = 2000;

    /** Largest file the viewer shows. */
    static final int MAX_VIEW_BYTES = 1024 * 1024;

    /** Names the tree leaves out: Git's own folder. */
    private static final Set<String> HIDDEN = Set.of(".git");

    private final Label summary = new Label();
    private final TreeView<Path> tree = new TreeView<>();
    private final Label viewerTitle = new Label();
    private final TextArea viewer = new TextArea();
    /** The tree over the viewer: shown only while the pane has a folder. */
    private final SplitPane split;

    private final AdeTouchedFiles touched = new AdeTouchedFiles(this::touched);
    /** Every folder of the touched files, up to the root, for the • mark. */
    private final Set<Path> holdsTouched = new HashSet<>();
    /** The loaded folders' items, by path: where a touched file's folder is found. */
    private final Map<Path, Entry> loaded = new HashMap<>();

    /** The file the viewer shows, or null. */
    private @Nullable Path viewing;
    /** Bumped for each file asked for: a read that finishes after another was asked for is dropped. */
    private int viewRequest;

    /** Set while {@link #update} replaces a folder's rows: the selection it moves and puts back views nothing. */
    private boolean quiet;

    /** Most files a filter lists. */
    static final int MAX_MATCHES = 500;

    /** How long typing in the filter must pause before the folder is walked. */
    static final javafx.util.Duration FILTER_QUIET = javafx.util.Duration.millis(150);

    private final javafx.scene.control.TextField filter = new javafx.scene.control.TextField();
    private final javafx.scene.control.ToggleButton changedOnly = new javafx.scene.control.ToggleButton();
    private final javafx.scene.layout.HBox filterRow;
    /** The files that match the filter or Changed only, shown in place of the tree while either is on. */
    private final javafx.scene.control.ListView<Path> matches = new javafx.scene.control.ListView<>();

    private final Label matchesNote = new Label();
    private final javafx.animation.PauseTransition filterQuiet = new javafx.animation.PauseTransition(FILTER_QUIET);
    /** Bumped for each filter asked for: a walk that ends after another was asked for is dropped. */
    private final java.util.concurrent.atomic.AtomicInteger filterRequest =
            new java.util.concurrent.atomic.AtomicInteger();

    /** One file or folder of the tree. A folder reads its entries the first time it is expanded. */
    final class Entry extends TreeItem<Path> {
        final boolean dir;
        boolean read;
        boolean reading;
        /** Entries left out past {@link #MAX_ENTRIES}. */
        int more;

        Entry(Path path, boolean dir) {
            super(path);
            this.dir = dir;
            if (dir) {
                expandedProperty().addListener((o, was, open) -> {
                    if (open && !read) {
                        list(this);
                    }
                });
            }
        }

        @Override
        public boolean isLeaf() {
            return !dir;
        }
    }

    AdeFilesPane(AdePaneHost host) {
        super(host, tr("ade.filesPane.openTip"));
        summary.getStyleClass().addAll("ade-placeholder", "ade-files-summary");
        summary.setWrapText(true);
        // Its wrapped lines, never one cut off: the split below takes what room is left (U14, the summary read
        // "Changed by the agent in this chat: 1 (marked…").
        summary.setMinHeight(Region.USE_PREF_SIZE);
        summary.setFocusTraversable(true); // reachable, so a screen reader reads it (with no folder, all there is)
        summary.setAccessibleRole(AccessibleRole.TEXT);
        tree.setShowRoot(false);
        tree.getStyleClass().add("ade-files-tree");
        tree.setAccessibleText(tr("ade.filesPane.tree"));
        tree.setCellFactory(v -> new Cell());
        tree.getSelectionModel().selectedItemProperty().addListener((o, was, item) -> selected(item));
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && tree.getSelectionModel().getSelectedItem() instanceof Entry entry) {
                if (entry.dir) {
                    entry.setExpanded(!entry.isExpanded());
                } else {
                    openSelected();
                }
                e.consume();
            }
        });
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY
                    && e.getClickCount() == 2
                    && tree.getSelectionModel().getSelectedItem() instanceof Entry entry
                    && !entry.dir) {
                openSelected();
            }
        });
        RowMenus.install(
                tree,
                () -> tree.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.project(), this::openSelected),
                ListRowCommands.enabledWhen(
                        RowMenus.row(AdePanes.OPEN_IN_PREVIEW, Icons.open(), this::openInPreview),
                        () -> selectedHtml() != null,
                        "row.unavailable.notHtml"),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.REFRESH_FILES, null, this::refresh));
        RowMenus.onCopyKey(tree, this::copySelected);
        viewerTitle.getStyleClass().add("ade-files-viewer-title");
        viewer.setEditable(false);
        viewer.getStyleClass().add("ade-file-viewer");
        viewer.setAccessibleText(tr("ade.filesPane.viewerEmpty"));
        VBox.setVgrow(viewer, Priority.ALWAYS);
        VBox viewerBox = UiZoom.spacing(new VBox(viewerTitle, viewer), 4);
        filter.setPromptText(tr("ade.filesPane.filter.prompt"));
        filter.setAccessibleText(tr("ade.filesPane.filter"));
        filter.getStyleClass().add("ade-files-filter");
        filter.setMinWidth(0);
        javafx.scene.layout.HBox.setHgrow(filter, Priority.ALWAYS);
        filter.textProperty().addListener((o, was, now) -> filterQuiet.playFromStart());
        filter.setOnAction(e -> applyFilter()); // Enter: now, not after the pause
        filterQuiet.setOnFinished(e -> applyFilter());
        changedOnly.setText(tr("ade.filesPane.changedOnly"));
        changedOnly.getStyleClass().add("small");
        changedOnly.setMinWidth(Region.USE_PREF_SIZE);
        changedOnly.setFocusTraversable(true);
        com.editora.editor.ControlNames.tip(changedOnly, tr("ade.filesPane.changedOnly.tip"));
        changedOnly.selectedProperty().addListener((o, was, now) -> applyFilter());
        filterRow = UiZoom.spacing(new javafx.scene.layout.HBox(filter, changedOnly), 6);
        filterRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        matches.getStyleClass().add("ade-files-matches");
        matches.setAccessibleText(tr("ade.filesPane.matches"));
        matches.setCellFactory(v -> new MatchCell());
        matchesNote.getStyleClass().add("ade-placeholder");
        matchesNote.setWrapText(true);
        matches.setPlaceholder(matchesNote);
        matches.getSelectionModel().selectedItemProperty().addListener((o, was, file) -> {
            if (file != null) {
                view(file);
            }
        });
        matches.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && matches.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        matches.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        RowMenus.install(
                matches,
                () -> matches.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.project(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(matches, this::copySelected);
        split = new SplitPane(tree, viewerBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.5);
        split.getStyleClass().add("ade-files-split");
        VBox.setVgrow(split, Priority.ALWAYS);
        root.getChildren().addAll(summary, filterRow, split);
        enter();
    }

    /** Whether the filter or Changed only is on: the list of matches shows in place of the tree. */
    boolean filtering() {
        return changedOnly.isSelected() || !filter.getText().isBlank();
    }

    /**
     * Shows the files that match the filter and Changed only, in place of the tree, or the tree again with neither on.
     * Changed only reads the files the agent changed; a filter alone walks the folder off the FX thread.
     */
    void applyFilter() {
        filterQuiet.stop();
        int request = filterRequest.incrementAndGet();
        Path f = folder;
        if (f == null || !filtering()) {
            if (split.getItems().getFirst() != tree) {
                split.getItems().set(0, tree);
            }
            matches.getItems().clear();
            return;
        }
        if (split.getItems().getFirst() != matches) {
            split.getItems().set(0, matches);
        }
        String query = filter.getText().strip().toLowerCase(Locale.ROOT);
        if (changedOnly.isSelected()) {
            List<Path> found = new ArrayList<>();
            for (Path p : touched.files()) {
                if (query.isEmpty() || relative(p).toLowerCase(Locale.ROOT).contains(query)) {
                    found.add(p);
                }
            }
            found.sort(java.util.Comparator.comparing(this::relative));
            showMatches(found, false, query);
            return;
        }
        matchesNote.setText(tr("ade.filesPane.filtering"));
        matches.getItems().clear();
        host.io().execute(() -> {
            List<Path> found = new ArrayList<>();
            com.editora.search.ProjectWalk.Outcome outcome = com.editora.search.ProjectWalk.walk(
                    f,
                    new com.editora.search.ProjectWalk.Options(
                            64,
                            MAX_MATCHES,
                            com.editora.search.GitignoreFilter.load(f),
                            () -> request != filterRequest.get()), // another filter asked for: this walk is stale
                    (file, rel, attrs) -> {
                        if (!rel.toLowerCase(Locale.ROOT).contains(query)) {
                            return com.editora.search.ProjectWalk.Verdict.SKIP;
                        }
                        found.add(file);
                        return com.editora.search.ProjectWalk.Verdict.ACCEPT;
                    });
            found.sort(java.util.Comparator.comparing(p -> p.toString().toLowerCase(Locale.ROOT)));
            Platform.runLater(() -> {
                if (request == filterRequest.get() && f.equals(folder)) {
                    showMatches(found, outcome.capped(), query);
                }
            });
        });
    }

    private void showMatches(List<Path> found, boolean capped, String query) {
        Path selected = matches.getSelectionModel().getSelectedItem();
        matches.getItems().setAll(found);
        if (selected != null && found.contains(selected)) {
            matches.getSelectionModel().select(selected);
        }
        matchesNote.setText(
                changedOnly.isSelected() && query.isEmpty()
                        ? tr("ade.filesPane.noneTouched")
                        : tr("ade.filesPane.noMatch"));
        matches.setAccessibleText(
                capped ? tr("ade.filesPane.matchesCapped", MAX_MATCHES) : tr("ade.filesPane.matches"));
    }

    @Override
    void leave() {
        touched.follow(null, null);
    }

    @Override
    void enter() {
        Path f = folder;
        Path shownRoot = tree.getRoot() == null ? null : tree.getRoot().getValue();
        touched.follow(model, f);
        markTouched();
        if (f == null) {
            tree.setRoot(null);
            loaded.clear();
            view(null);
        } else if (!f.equals(shownRoot)) {
            Entry top = new Entry(f, true);
            loaded.clear();
            tree.setRoot(top);
            view(null);
            top.setExpanded(true); // reads its entries
        } else {
            refresh(); // the same folder shown again: what changed while hidden
        }
        summary.setText(f == null ? emptyText() : summaryText(touched.files().size()));
        shown(split, f != null);
        shown(filterRow, f != null);
        tree.refresh();
        applyFilter(); // the new folder's matches, or the tree
    }

    private static String summaryText(int touchedFiles) {
        return touchedFiles == 0 ? tr("ade.filesPane.noneTouched") : tr("ade.filesPane.touched", touchedFiles);
    }

    /** Reads every folder the tree has read again, and the file the viewer shows. */
    @Override
    void refresh() {
        for (Entry dir : List.copyOf(loaded.values())) {
            list(dir);
        }
        Path shown = viewing;
        if (shown != null) {
            view(shown);
        }
    }

    /** A file was touched (null: the chat was cleared): marks it, lists it, and shows its new text. */
    private void touched(@Nullable Path file) {
        markTouched();
        summary.setText(summaryText(touched.files().size()));
        tree.refresh();
        if (changedOnly.isSelected()) {
            applyFilter(); // the changed files are what it lists
        } else {
            matches.refresh(); // a ✎ mark
        }
        if (file == null) {
            return;
        }
        Entry parent = file.getParent() == null ? null : loaded.get(file.getParent());
        if (parent != null && parent.getChildren().stream().noneMatch(c -> file.equals(c.getValue()))) {
            list(parent); // a new file, or one the folder did not list
        }
        if (file.equals(viewing)) {
            view(file);
        }
    }

    private void markTouched() {
        holdsTouched.clear();
        Path top = folder;
        for (Path file : touched.files()) {
            for (Path p = file.getParent(); p != null && top != null && p.startsWith(top); p = p.getParent()) {
                if (!holdsTouched.add(p)) {
                    break;
                }
            }
        }
    }

    /** Reads {@code dir}'s entries off the FX thread, then shows them, keeping the entries it had. */
    private void list(Entry dir) {
        if (dir.reading) {
            return;
        }
        dir.reading = true;
        Path path = dir.getValue();
        host.io().execute(() -> {
            Listing listing = read(path);
            Platform.runLater(() -> listed(dir, listing));
        });
    }

    /** A folder's entries, folders first, each sorted by name. */
    record Listing(List<Path> dirs, List<Path> files, int more) {}

    static Listing read(Path dir) {
        List<Path> dirs = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        int seen = 0;
        int more = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            for (Path p : entries) {
                Path name = p.getFileName();
                if (name == null || HIDDEN.contains(name.toString())) {
                    continue;
                }
                if (++seen > MAX_ENTRIES) {
                    more++;
                    continue;
                }
                if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
                    dirs.add(p);
                } else {
                    files.add(p);
                }
            }
        } catch (IOException | RuntimeException e) {
            // gone or unreadable: shown empty
        }
        java.util.Comparator<Path> byName = java.util.Comparator.comparing(
                p -> String.valueOf(p.getFileName()).toLowerCase(Locale.ROOT));
        dirs.sort(byName);
        files.sort(byName);
        return new Listing(dirs, files, more);
    }

    private void listed(Entry dir, Listing listing) {
        dir.reading = false;
        if (tree.getRoot() == null || !dir.getValue().startsWith(tree.getRoot().getValue())) {
            return; // another folder is shown now
        }
        dir.read = true;
        dir.more = listing.more();
        loaded.put(dir.getValue(), dir);
        Map<Path, TreeItem<Path>> had = new HashMap<>();
        for (TreeItem<Path> child : dir.getChildren()) {
            had.put(child.getValue(), child);
        }
        List<TreeItem<Path>> next = new ArrayList<>();
        Set<TreeItem<Path>> kept = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Path p : listing.dirs()) {
            TreeItem<Path> keep = had.get(p);
            TreeItem<Path> item = keep instanceof Entry e && e.dir ? keep : new Entry(p, true);
            next.add(item);
            kept.add(item);
        }
        for (Path p : listing.files()) {
            TreeItem<Path> keep = had.get(p);
            TreeItem<Path> item = keep instanceof Entry e && !e.dir ? keep : new Entry(p, false);
            next.add(item);
            kept.add(item);
        }
        for (TreeItem<Path> gone : had.values()) {
            if (!kept.contains(gone)) {
                forget(gone);
            }
        }
        if (!next.equals(dir.getChildren())) {
            update(dir.getChildren(), next, kept);
        }
    }

    /** Most rows a refresh adds or removes one by one; past it, or on a first listing, the folder's rows are set whole. */
    static final int FEW_CHANGES = 32;

    /**
     * Makes {@code children} equal {@code next} (whose items are {@code wanted}). A first listing, or a refresh that
     * moves many rows, sets them in one change ({@code setAll}): a folder of 2,000 entries listed by single inserts
     * fired 2,000 changes, each a pass over the tree, chosen by an O(n²) diff on the FX thread (ADE review 2026-12-10,
     * T8). A refresh that adds or removes a few rows changes only those, which is cheaper than replacing every row. The
     * rows that stay are the same items, so the selected one is selected again; the viewer hears nothing of the change
     * unless the selection ends on another row.
     */
    private void update(
            javafx.collections.ObservableList<TreeItem<Path>> children,
            List<TreeItem<Path>> next,
            Set<TreeItem<Path>> wanted) {
        TreeItem<Path> selected = tree.getSelectionModel().getSelectedItem();
        quiet = true;
        try {
            if (few(children, next, wanted)) {
                children.removeIf(c -> !wanted.contains(c));
                for (int i = 0; i < next.size(); i++) {
                    if (i >= children.size() || children.get(i) != next.get(i)) {
                        children.add(i, next.get(i)); // a new row: the rows that stay are in the same order
                    }
                }
            } else {
                children.setAll(next);
            }
            if (selected != null
                    && tree.getSelectionModel().getSelectedItem() != selected
                    && tree.getRow(selected) >= 0) {
                tree.getSelectionModel().select(selected);
            }
        } finally {
            quiet = false;
        }
        TreeItem<Path> now = tree.getSelectionModel().getSelectedItem();
        if (now != selected) {
            selected(now);
        }
    }

    /**
     * Whether {@code children} becomes {@code next} by at most {@link #FEW_CHANGES} single removes and inserts: it has
     * rows already, and the rows that stay come in the same order in both. O(n).
     */
    static boolean few(List<TreeItem<Path>> children, List<TreeItem<Path>> next, Set<TreeItem<Path>> wanted) {
        if (children.isEmpty()) {
            return false;
        }
        Set<TreeItem<Path>> had = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        had.addAll(children);
        int changes = 0;
        int at = 0; // the next row of children that stays
        for (TreeItem<Path> want : next) {
            if (!had.contains(want)) {
                changes++; // a new row
                continue;
            }
            while (at < children.size() && !wanted.contains(children.get(at))) {
                at++;
                changes++; // a row that goes
            }
            if (at >= children.size() || children.get(at) != want) {
                return false; // the rows that stay changed order
            }
            at++;
        }
        for (; at < children.size(); at++) {
            changes++; // the rows after the last that stays all go
        }
        return changes <= FEW_CHANGES;
    }

    /** Drops {@code item} and what it holds from the loaded folders. */
    private void forget(TreeItem<Path> item) {
        loaded.remove(item.getValue());
        for (TreeItem<Path> child : item.getChildren()) {
            forget(child);
        }
    }

    private void selected(@Nullable TreeItem<Path> item) {
        if (!quiet && item instanceof Entry entry && !entry.dir) {
            view(entry.getValue());
        }
    }

    /** Shows {@code file}'s text in the viewer, read off the FX thread; null empties it. */
    private void view(@Nullable Path file) {
        viewing = file;
        int request = ++viewRequest;
        if (file == null) {
            viewerTitle.setText(tr("ade.filesPane.viewerEmpty"));
            viewer.setText("");
            viewer.setAccessibleText(tr("ade.filesPane.viewerEmpty"));
            return;
        }
        String name = relative(file);
        viewerTitle.setText(touched.contains(file) ? tr("ade.filesPane.viewerTouched", name) : name);
        viewer.setAccessibleText(tr("ade.filesPane.viewer", name));
        host.io().execute(() -> {
            String text = readText(file);
            Platform.runLater(() -> {
                if (request == viewRequest) {
                    int caret = Math.min(viewer.getCaretPosition(), text.length());
                    boolean same = file.equals(viewing) && viewer.getText().length() > 0;
                    viewer.setText(text);
                    if (same) {
                        viewer.positionCaret(caret); // a refresh of the file shown keeps the place
                    }
                }
            });
        });
    }

    /** {@code file}'s text for the viewer: UTF-8, or a sentence saying why it is not shown. */
    static String readText(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                return tr("ade.filesPane.gone");
            }
            if (Files.size(file) > MAX_VIEW_BYTES) {
                return tr("ade.filesPane.tooLarge", MAX_VIEW_BYTES / 1024);
            }
            byte[] bytes;
            try (InputStream in = Files.newInputStream(file)) {
                bytes = in.readNBytes(MAX_VIEW_BYTES + 1);
            }
            if (BinaryDiff.isProbablyBinary(Arrays.copyOf(bytes, Math.min(bytes.length, 8192)))) {
                return tr("ade.filesPane.binary");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return tr("ade.filesPane.unreadable", String.valueOf(e.getMessage()));
        }
    }

    @Override
    public void focus() {
        if (folder == null) {
            summary.requestFocus(); // no folder: the sentence that says why is all there is
            return;
        }
        if (filtering()) {
            matches.requestFocus();
            if (matches.getSelectionModel().isEmpty() && !matches.getItems().isEmpty()) {
                matches.getSelectionModel().selectFirst();
            }
            return;
        }
        tree.requestFocus();
        if (tree.getSelectionModel().isEmpty()
                && tree.getRoot() != null
                && !tree.getRoot().getChildren().isEmpty()) {
            tree.getSelectionModel().select(tree.getRoot().getChildren().getFirst());
        }
    }

    /** The selected file in the IDE, else the IDE window's Project tree on the folder. */
    @Override
    void openInIde() {
        Path f = folder;
        if (f == null) {
            return;
        }
        if (selectedFile() != null) {
            openSelected();
        } else {
            host.showInIde(f, AdePaneHost.PROJECT);
        }
    }

    /** What shows an HTML file of the folder in the Preview pane ({@link #openInPreview}); null: nothing does. */
    private java.util.function.@Nullable BiConsumer<Path, Path> preview;

    /** Sets what shows an HTML file of the folder (its folder, the file) in the ADE's Preview pane (B5). */
    void setPreview(java.util.function.@Nullable BiConsumer<Path, Path> preview) {
        this.preview = preview;
    }

    /** The selected file when it is an HTML page ({@code .html}, {@code .htm}); else null. */
    @Nullable
    Path selectedHtml() {
        if (folder == null
                || preview == null
                || !(tree.getSelectionModel().getSelectedItem() instanceof Entry entry)
                || entry.dir) {
            return null;
        }
        String name = String.valueOf(entry.getValue().getFileName()).toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".html") || name.endsWith(".htm") ? entry.getValue() : null;
    }

    /**
     * Open in Preview: the selected HTML page in the ADE's Preview pane, served from the folder on this computer, so it
     * reloads as the agent changes it (docs/ade-browser.md, "Links to the rest of Editora").
     */
    void openInPreview() {
        Path f = folder;
        Path file = selectedHtml();
        java.util.function.BiConsumer<Path, Path> p = preview;
        if (f != null && file != null && p != null) {
            p.accept(f, file);
        }
    }

    /** The selected file in the IDE window on the folder, at the viewer's caret line when the viewer shows it. */
    @Override
    void openSelected() {
        Path f = folder;
        Path file = selectedFile();
        if (f == null || file == null) {
            return;
        }
        host.openInIde(f, file, file.equals(viewing) ? caretLine() : 0);
    }

    /** The file selected: in the list of matches while filtering, else in the tree; null for a folder or none. */
    private @Nullable Path selectedFile() {
        if (filtering()) {
            return matches.getSelectionModel().getSelectedItem();
        }
        return tree.getSelectionModel().getSelectedItem() instanceof Entry entry && !entry.dir
                ? entry.getValue()
                : null;
    }

    /** The viewer's caret line, 1-based. */
    private int caretLine() {
        String text = viewer.getText();
        int caret = Math.min(viewer.getCaretPosition(), text.length());
        int line = 1;
        for (int i = 0; i < caret; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    @Override
    boolean copySelected() {
        if (filtering()) {
            Path file = matches.getSelectionModel().getSelectedItem();
            return file != null && RowMenus.copy(file.toString());
        }
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        return item != null && RowMenus.copy(item.getValue().toString());
    }

    /** "Main.java, changed by the agent": the row in words. */
    String spoken(Entry entry) {
        Path p = entry.getValue();
        String name = String.valueOf(p.getFileName());
        if (entry.dir) {
            return holdsTouched.contains(p)
                    ? tr("ade.filesPane.row.dirTouched", name)
                    : tr("ade.filesPane.row.dir", name);
        }
        return touched.contains(p) ? tr("ade.filesPane.row.touched", name) : name;
    }

    /** The mark of {@code entry}: ✎ a touched file, • a folder that holds one, "" none. */
    String mark(Entry entry) {
        Path p = entry.getValue();
        if (entry.dir) {
            return holdsTouched.contains(p) ? "•" : "";
        }
        return touched.contains(p) ? "✎" : "";
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    TreeView<Path> tree() {
        return tree;
    }

    AdeTouchedFiles touchedFiles() {
        return touched;
    }

    String summaryText() {
        return summary.getText();
    }

    String viewerText() {
        return viewer.getText();
    }

    TextArea viewer() {
        return viewer;
    }

    @Nullable
    Path viewing() {
        return viewing;
    }

    /** The loaded folder at {@code dir}, or null. */
    @Nullable
    Entry loaded(Path dir) {
        return loaded.get(dir);
    }

    javafx.scene.control.TextField filterField() {
        return filter;
    }

    javafx.scene.control.ToggleButton changedOnlyButton() {
        return changedOnly;
    }

    javafx.scene.control.ListView<Path> matches() {
        return matches;
    }

    /** One file that matches: its path in the folder, marked ✎ when the agent changed it. */
    private final class MatchCell extends javafx.scene.control.ListCell<Path> {
        @Override
        protected void updateItem(@Nullable Path path, boolean empty) {
            super.updateItem(path, empty);
            getStyleClass().remove("ade-file-touched");
            if (empty || path == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String rel = relative(path);
            boolean changed = touched.contains(path);
            setText(changed ? "✎ " + rel : rel);
            setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS); // the name stays, the folders give
            if (changed) {
                getStyleClass().add("ade-file-touched");
            }
            setAccessibleText(changed ? tr("ade.filesPane.row.touched", rel) : rel);
        }
    }

    private final class Cell extends TreeCell<Path> {
        private final Label mark = new Label();

        Cell() {
            mark.getStyleClass().add("ade-file-mark");
            mark.setMinWidth(Label.USE_PREF_SIZE);
        }

        @Override
        protected void updateItem(@Nullable Path path, boolean empty) {
            super.updateItem(path, empty);
            getStyleClass().removeAll("ade-file-touched", "ade-dir-touched");
            if (empty || path == null || !(getTreeItem() instanceof Entry entry)) {
                setText(null);
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            String name = String.valueOf(path.getFileName());
            String m = mark(entry);
            mark.setText(m);
            setGraphic(m.isEmpty() ? null : mark);
            setText(entry.dir && entry.more > 0 ? tr("ade.filesPane.more", name, entry.more) : name);
            if (!m.isEmpty()) {
                getStyleClass().add(entry.dir ? "ade-dir-touched" : "ade-file-touched");
            }
            setAccessibleText(spoken(entry));
        }
    }
}
