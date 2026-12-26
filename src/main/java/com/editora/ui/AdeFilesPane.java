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
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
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
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.editor.highlight.TextMateHighlighter;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpans;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Files pane (docs/ade-side-panes.md): a read-only tree of the folder the shown chat works in, and a
 * read-only viewer of the file selected in it. The files the chat's agent touched ({@link AdeTouchedFiles}) are marked
 * with ✎ and "changed" in words, and a folder that holds one with •, beside their colour (ACC-05). Enter or a
 * double-click on a file opens it in the IDE window on the folder, at the viewer's caret line when the viewer shows it.
 * Each row carries its type's glyph, as the IDE's Project tree does ({@link FileIcons}), and the viewer colours the
 * file by its language with the editor's grammar and theme, tokenized off the FX thread with the read.
 *
 * <p>The tree reads a folder's entries the first time it is expanded, off the FX thread, and keeps no file watcher:
 * a file the agent touches that its folder does not list yet makes that folder read again, and Refresh reads every
 * expanded folder. While on screen it watches the chat's transcript; hidden, it watches nothing.
 *
 * <p>Over the tree, a filter field and a <b>Changed only</b> switch (ADE UI/UX review 2026-12-11, W26): either turns
 * the tree into a flat list of matching files, by their path in the folder. Changed only lists the files the agent
 * changed; a filter walks the whole folder off the FX thread, as the IDE's walks do (ignored folders left out), so a
 * file in a folder past {@link #MAX_ENTRIES} entries can be found.
 *
 * <p>The viewer stays read-only, with code navigation ({@link AdeFilesNavigation}, T4 of docs/ade-ide-tools.md): line
 * numbers, an outline strip, hover, Ctrl+click to the definition with Back, references under it, and Quote in Composer
 * (Ctrl+L). Its language server is reached only while it shows a file one serves. FX thread.
 */
final class AdeFilesPane extends AdeFolderPane {

    /** Most entries a folder lists; the rest are left out, with a row saying so. */
    static final int MAX_ENTRIES = 2000;

    /** Largest file the viewer shows. */
    static final int MAX_VIEW_BYTES = 1024 * 1024;

    /** Past this many characters the viewer shows a file plain: as the Project Map's card, colours cost too much. */
    static final int MAX_HIGHLIGHT_CHARS = 160_000;

    /** Names the tree leaves out: Git's own folder. */
    private static final Set<String> HIDDEN = Set.of(".git");

    private final Label summary = new Label();
    private final TreeView<Path> tree = new TreeView<>();
    private final Label viewerTitle = new Label();
    /** The file's text, read-only, in the editor's code view: its token classes take the editor theme's colours. */
    private final CodeArea viewer = AreaUndo.none(new CodeArea());
    /** The tree over the viewer: shown only while the pane has a folder. */
    private final SplitPane split;
    /** The viewer's outline, hover, definition, references and Quote in Composer (T4 of docs/ade-ide-tools.md). */
    private final AdeFilesNavigation nav;
    /** The gutter's breakpoint column (docs/ade-debugger.md §2c, phase 5): dots, the paused arrow, click to toggle. */
    private final AdeViewerBreakpoints breakpoints;
    /** The file the viewer shows as text (not a sentence saying why it cannot), which the column follows. */
    private @Nullable Path shownText;

    private final AdeTouchedFiles touched = new AdeTouchedFiles(this::touched);
    /** Every folder of the touched files, up to the root, for the • mark. */
    private final Set<Path> holdsTouched = new HashSet<>();
    /** The loaded folders' items, by path: where a touched file's folder is found. */
    private final Map<Path, Entry> loaded = new HashMap<>();

    /** The file the viewer shows, or null. */
    private @Nullable Path viewing;

    /** The file {@link #reveal} asked for and the 1-based line to show it at, until it is shown. */
    private @Nullable Path revealing;

    private int revealLine;

    /** The 1-based column and the length of the words {@link #reveal} marks on its line (Jump To…, T5), or 0. */
    private int revealColumn;

    private int revealLength;
    /**
     * Bumped for each file asked for: a read that finishes after another was asked for is dropped, and a big file's
     * colours are not worked out once another is asked for (read off the FX thread).
     */
    private final java.util.concurrent.atomic.AtomicInteger viewRequest =
            new java.util.concurrent.atomic.AtomicInteger();
    /** The file whose text the viewer holds, or null: a read of the same file again keeps the caret and the scroll. */
    private @Nullable Path shownFile;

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
        this(host, null);
    }

    /** {@code objectives}: runs the commands that pin a file for an objective or leave it out (C11); null for none. */
    AdeFilesPane(AdePaneHost host, com.editora.command.@Nullable CommandRegistry objectives) {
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
        List<javafx.scene.control.MenuItem> rows = new ArrayList<>(List.of(
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.project(), this::openSelected),
                ListRowCommands.enabledWhen(
                        RowMenus.row(AdePanes.OPEN_IN_PREVIEW, Icons.open(), this::openInPreview),
                        () -> selectedHtml() != null,
                        "row.unavailable.notHtml"),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected)));
        if (objectives != null) {
            rows.add(ListRowCommands.enabledWhen(
                    RowMenus.row(AdeObjectives.PIN_FILE, null, () -> objectives.run(AdeObjectives.PIN_FILE)),
                    () -> selectedFile() != null,
                    "ade.objective.refused.contextFolder"));
            rows.add(RowMenus.row(
                    AdeObjectives.LEAVE_OUT_FILE, null, () -> objectives.run(AdeObjectives.LEAVE_OUT_FILE)));
        }
        rows.add(RowMenus.row(AdePanes.REFRESH_FILES, Icons.refresh(), this::refresh));
        RowMenus.install(
                tree,
                () -> tree.getSelectionModel().getSelectedItem() != null,
                rows.toArray(javafx.scene.control.MenuItem[]::new));
        RowMenus.onCopyKey(tree, this::copySelected);
        viewerTitle.getStyleClass().add("ade-files-viewer-title");
        viewer.setEditable(false);
        viewer.setFocusTraversable(true); // read-only, still reachable: the caret line is where Enter opens the file
        viewer.getStyleClass().addAll("editor-area", "ade-file-viewer");
        viewer.setAccessibleText(tr("ade.filesPane.viewerEmpty"));
        javafx.scene.layout.StackPane viewerFrame =
                new javafx.scene.layout.StackPane(new VirtualizedScrollPane<>(viewer));
        viewerFrame.getStyleClass().add("ade-file-viewer-frame");
        VBox.setVgrow(viewerFrame, Priority.ALWAYS);
        nav = new AdeFilesNavigation(host, viewer, new AdeFilesNavigation.Pane() {
            @Override
            public @Nullable Path folder() {
                return folder;
            }

            @Override
            public String relative(Path file) {
                return AdeFilesPane.this.relative(file);
            }

            @Override
            public void show(Path file, int line, int column) {
                reveal(file, line, column, 0);
            }

            @Override
            public void ask(String prompt) {
                ask.accept(prompt);
            }
        });
        breakpoints = new AdeViewerBreakpoints(host, nav.gutter()::redraw, nav::say);
        nav.gutter().add(breakpoints::cell); // after the line numbers, as an IDE window's breakpoint strip
        VBox viewerBox = UiZoom.spacing(new VBox(viewerTitle, nav.strip(), viewerFrame, nav.references()), 4);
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
        nav.leave(); // its lease, its document on the server, its Back
        breakpoints.leave(); // hidden: it watches no store and no session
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
        breakpoints.show(f, f == null ? null : shownText); // shown again: the column watches again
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

    /**
     * Shows {@code file} in the viewer at {@code line} (1-based; 0: its top) with {@code length} characters from
     * {@code column} (1-based) selected, the words found: a file or a line of code chosen in the ADE's Jump To… (T5 of
     * docs/ade-ide-tools.md). The keyboard stays where it is.
     */
    void reveal(Path file, int line, int column, int length) {
        revealing = file;
        revealLine = Math.max(0, line);
        revealColumn = Math.max(0, column);
        revealLength = Math.max(0, length);
        if (file.equals(shownFile) && file.equals(viewing) && viewer.getLength() > 0) {
            revealShown(); // the file is shown already: no read, only the line
            return;
        }
        view(file);
    }

    /**
     * Shows {@code file} in the viewer at {@code line} (1-based; 0: its top), for the agent's {@code show_pane}
     * (docs/ade-ccd-gaps-2026-12-11.md, G7). The keyboard stays where it is.
     */
    void reveal(Path file, int line) {
        reveal(file, line, 0, 0);
    }

    /** Shows {@code file}'s text in the viewer, read off the FX thread; null empties it. */
    private void view(@Nullable Path file) {
        viewing = file;
        int request = viewRequest.incrementAndGet();
        if (file == null) {
            viewerTitle.setText(tr("ade.filesPane.viewerEmpty"));
            shownFile = null;
            viewer.replaceText("");
            viewer.setAccessibleText(tr("ade.filesPane.viewerEmpty"));
            nav.cleared();
            shownText = null;
            breakpoints.show(folder, null);
            return;
        }
        String name = relative(file);
        viewerTitle.setText(touched.contains(file) ? tr("ade.filesPane.viewerTouched", name) : name);
        viewer.setAccessibleText(tr("ade.filesPane.viewer", name));
        host.io().execute(() -> {
            String text = readText(file);
            if (text == null) {
                Platform.runLater(() -> show(request, file, new Shown(readProblem(file), null), false));
            } else if (text.length() <= COLOUR_BEFORE_SHOWN) {
                Platform.runLater(() -> show(request, file, new Shown(text, colours(file, text)), true));
            } else {
                // A big file is shown plain at once and coloured after: its tokens take a few hundred ms.
                Platform.runLater(() -> show(request, file, new Shown(text, null), true));
                host.io().execute(() -> {
                    if (request != viewRequest.get()) {
                        return; // another file asked for: these colours would be thrown away
                    }
                    StyleSpans<Collection<String>> spans = colours(file, text);
                    if (spans != null) {
                        Platform.runLater(() -> {
                            if (request == viewRequest.get() && viewer.getText().equals(text)) {
                                viewer.setStyleSpans(0, spans);
                            }
                        });
                    }
                });
            }
        });
    }

    /** Most characters a file has for its colours to be worked out before it is shown, so it never flashes plain. */
    static final int COLOUR_BEFORE_SHOWN = 32_000;

    /**
     * Puts {@code shown} in the viewer when {@code request} is still the last file asked for; {@code read} says it is
     * the file's text, not a sentence saying why it is not shown. FX thread.
     */
    private void show(int request, Path file, Shown shown, boolean read) {
        if (request != viewRequest.get()) {
            return;
        }
        String text = shown.text();
        boolean same = file.equals(shownFile) && viewer.getLength() > 0;
        int caret = Math.min(viewer.getCaretPosition(), text.length());
        double scroll = viewer.getEstimatedScrollY();
        shownFile = file;
        viewer.replaceText(text);
        StyleSpans<Collection<String>> spans = shown.spans();
        if (spans != null && spans.length() == viewer.getLength()) {
            viewer.setStyleSpans(0, spans);
        }
        if (file.equals(revealing)) {
            revealShown(); // the agent's show_pane, or Jump To…: the file at its line
        } else if (same) {
            viewer.moveTo(caret); // a refresh of the file shown keeps the place
            viewer.estimatedScrollYProperty().setValue(scroll);
        } else {
            viewer.moveTo(0); // another file starts at its top
            viewer.requestFollowCaret();
        }
        nav.shown(file, read ? text : null);
        shownText = read ? file : null;
        breakpoints.show(folder, shownText);
    }

    /** Puts the viewer's caret on the line {@link #reveal} asked for, its words selected when it named them. */
    private void revealShown() {
        revealing = null;
        int paragraph =
                Math.max(0, Math.min(revealLine - 1, viewer.getParagraphs().size() - 1));
        int columns = viewer.getParagraphLength(paragraph);
        int from = Math.min(Math.max(0, revealColumn - 1), columns);
        int to = Math.min(from + revealLength, columns);
        if (to > from) {
            viewer.selectRange(paragraph, from, paragraph, to); // the words found, marked as a find marks them
        } else {
            viewer.moveTo(paragraph, from); // a definition or reference: the caret on its name (T4)
        }
        viewer.requestFollowCaret();
    }

    /**
     * What the viewer shows of a file: its text and, when its language is known and it is not past
     * {@link #MAX_HIGHLIGHT_CHARS}, the editor's token classes over it; a sentence saying why it is not shown has none.
     */
    record Shown(String text, @Nullable StyleSpans<Collection<String>> spans) {}

    /** {@code file} for the viewer, read and coloured. Off the FX thread. */
    static Shown readShown(Path file) {
        String text = readText(file);
        if (text == null) {
            return new Shown(readProblem(file), null);
        }
        return new Shown(text, colours(file, text));
    }

    /** {@code file}'s text as UTF-8; null when it is gone, too large, binary or unreadable. */
    private static @Nullable String readText(Path file) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_VIEW_BYTES) {
                return null;
            }
            byte[] bytes;
            try (InputStream in = Files.newInputStream(file)) {
                bytes = in.readNBytes(MAX_VIEW_BYTES + 1);
            }
            if (bytes.length > MAX_VIEW_BYTES
                    || BinaryDiff.isProbablyBinary(Arrays.copyOf(bytes, Math.min(bytes.length, 8192)))) {
                return null;
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The sentence the viewer shows for a file {@link #readText} did not read: why. */
    private static String readProblem(Path file) {
        try {
            if (!Files.isRegularFile(file)) {
                return tr("ade.filesPane.gone");
            }
            if (Files.size(file) > MAX_VIEW_BYTES) {
                return tr("ade.filesPane.tooLarge", MAX_VIEW_BYTES / 1024);
            }
            byte[] head;
            try (InputStream in = Files.newInputStream(file)) {
                head = in.readNBytes(8192);
            }
            if (BinaryDiff.isProbablyBinary(head)) {
                return tr("ade.filesPane.binary");
            }
            return tr("ade.filesPane.tooLarge", MAX_VIEW_BYTES / 1024); // it grew past the cap while read
        } catch (IOException | RuntimeException e) {
            return tr("ade.filesPane.unreadable", String.valueOf(e.getMessage()));
        }
    }

    /**
     * The editor's token classes over {@code text}, by {@code file}'s name ({@link GrammarRegistry#forFileName}); null
     * when no grammar is bundled for it, the text is empty or past {@link #MAX_HIGHLIGHT_CHARS}, or the grammar
     * fails. Off the FX thread: it may load the grammar.
     */
    static @Nullable StyleSpans<Collection<String>> colours(Path file, String text) {
        Path name = file.getFileName();
        if (name == null || text.isEmpty() || text.length() > MAX_HIGHLIGHT_CHARS) {
            return null;
        }
        try {
            IGrammar grammar = GrammarRegistry.shared().forFileName(name.toString());
            return grammar == null ? null : TextMateHighlighter.compute(text, grammar);
        } catch (RuntimeException | LinkageError e) {
            return null; // a grammar that fails leaves the file plain, never unshown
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
        if (nav.refsFocused()) {
            nav.openRefInIde(); // a reference listed under the viewer, at its line
            return;
        }
        Path f = folder;
        Path file = selectedFile();
        if (f == null || file == null) {
            return;
        }
        host.openInIde(f, file, file.equals(viewing) ? caretLine() : 0);
    }

    /** The file or folder selected, in the list of matches or the tree; null for none (C11). */
    @Nullable
    Path selectedPath() {
        if (filtering()) {
            return matches.getSelectionModel().getSelectedItem();
        }
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue();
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
        if (nav.refsFocused()) {
            return nav.copyRef();
        }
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

    CodeArea viewer() {
        return viewer;
    }

    AdeFilesNavigation navigation() {
        return nav;
    }

    /** The viewer's breakpoint column. */
    AdeViewerBreakpoints breakpoints() {
        return breakpoints;
    }

    /**
     * {@code debug.toggleBreakpoint} in the ADE window: toggles the breakpoint on the viewer's caret line, as the key
     * does in an IDE window's editor. Only while the viewer has the focus; false otherwise, or when the column does not
     * show for the file. The focus is the scene's focus owner: {@code isFocused()} is false while the window itself is
     * not the active one.
     */
    boolean toggleBreakpointAtCaret() {
        return ownsFocus() && breakpoints.toggleAtCaret(viewer);
    }

    /** Whether the viewer is its scene's focus owner, whether or not the window is the active one. */
    boolean ownsFocus() {
        Scene scene = viewer.getScene();
        return scene != null && scene.getFocusOwner() == viewer;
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

    /**
     * What a row's glyph is made for: the folder glyph, or a file's icon key ({@link FileIcons#iconKeyFor}) with the
     * lock an encrypted file of a known type wears ({@link FileIcons#forProjectItem}). A cell whose next row has the
     * same key keeps its glyph node: scrolling builds no new ones.
     */
    static String glyphKey(String name, boolean dir) {
        if (dir) {
            return "/";
        }
        return FileIcons.iconKeyFor(name) + (FileIcons.isEncryptedWithInnerType(name) ? "+lock" : "");
    }

    /** A row's glyph: the IDE Project tree's, by the file's type, or its folder glyph. */
    static Node glyph(String name, boolean dir) {
        Node glyph = FileIcons.forProjectItem(name, dir);
        glyph.getStyleClass().add(dir ? "ade-folder-icon" : "ade-file-icon");
        return glyph;
    }

    /** One file that matches: its glyph, and its path in the folder, marked ✎ when the agent changed it. */
    private final class MatchCell extends javafx.scene.control.ListCell<Path> {
        private @Nullable String glyphKey;

        @Override
        protected void updateItem(@Nullable Path path, boolean empty) {
            super.updateItem(path, empty);
            getStyleClass().remove("ade-file-touched");
            if (empty || path == null) {
                setText(null);
                setGraphic(null);
                glyphKey = null;
                setAccessibleText(null);
                return;
            }
            String fileName = String.valueOf(path.getFileName());
            String key = glyphKey(fileName, false);
            if (!key.equals(glyphKey) || getGraphic() == null) {
                glyphKey = key;
                setGraphic(glyph(fileName, false));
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
        private final javafx.scene.layout.HBox graphic = UiZoom.spacing(new javafx.scene.layout.HBox(), 3);
        /** The icon key {@link #graphic}'s glyph was made for: a row that shows the same kind keeps its node. */
        private @Nullable String glyphKey;

        Cell() {
            mark.getStyleClass().add("ade-file-mark");
            mark.setMinWidth(Label.USE_PREF_SIZE);
            graphic.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            graphic.setMouseTransparent(true);
        }

        @Override
        protected void updateItem(@Nullable Path path, boolean empty) {
            super.updateItem(path, empty);
            getStyleClass().removeAll("ade-file-touched", "ade-dir-touched");
            if (empty || path == null || !(getTreeItem() instanceof Entry entry)) {
                setText(null);
                setGraphic(null);
                glyphKey = null;
                graphic.getChildren().clear();
                setAccessibleText(null);
                return;
            }
            String name = String.valueOf(path.getFileName());
            String m = mark(entry);
            mark.setText(m);
            String key = glyphKey(name, entry.dir);
            if (!key.equals(glyphKey)) {
                glyphKey = key;
                graphic.getChildren().setAll(glyph(name, entry.dir));
            }
            if (m.isEmpty()) {
                graphic.getChildren().remove(mark);
            } else if (!graphic.getChildren().contains(mark)) {
                graphic.getChildren().add(mark);
            }
            setGraphic(graphic);
            setText(entry.dir && entry.more > 0 ? tr("ade.filesPane.more", name, entry.more) : name);
            if (!m.isEmpty()) {
                getStyleClass().add(entry.dir ? "ade-dir-touched" : "ade-file-touched");
            }
            setAccessibleText(spoken(entry));
        }
    }
}
