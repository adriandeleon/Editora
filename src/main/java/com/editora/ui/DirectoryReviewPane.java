package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import com.editora.diff.DirectoryDiff;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** A lazily loaded, bounded-cache review of the changed files in two directory trees. */
final class DirectoryReviewPane implements TabContent {

    static final class Entry {
        private final String label;
        private final DirectoryDiff.Kind kind;
        private final long leftSize;
        private final long rightSize;
        private int additions = -1;
        private int deletions = -1;

        Entry(String label, DirectoryDiff.Kind kind, long leftSize, long rightSize) {
            this.label = label;
            this.kind = kind;
            this.leftSize = leftSize;
            this.rightSize = rightSize;
        }

        String label() {
            return label;
        }

        DirectoryDiff.Kind kind() {
            return kind;
        }

        void setStats(int additions, int deletions) {
            this.additions = additions;
            this.deletions = deletions;
        }
    }

    record Loaded(DiffViewerPane pane, int additions, int deletions) {}

    @FunctionalInterface
    interface Loader {
        void load(Entry entry, Consumer<Loaded> onReady);
    }

    private static final int MAX_CACHED_PANES = 32;

    private final String title;
    private final List<Entry> entries;
    private final Loader loader;
    private final BorderPane root = new BorderPane();
    private final SplitPane reviewSplit = new SplitPane();
    private final StackPane content = new StackPane();
    private final ListView<Entry> files = new ListView<>();
    private final Label position = new Label();
    private final Button exitDiffUiButton = new Button();
    private final LinkedHashMap<Entry, DiffViewerPane> cache = new LinkedHashMap<>(16, 0.75f, true);
    private long loadGeneration;
    private @Nullable DiffViewerPane activePane;
    private @Nullable ReviewScopeBar scopeBar;

    DirectoryReviewPane(String title, List<Entry> entries, String summary, Loader loader) {
        this.title = title;
        this.entries = List.copyOf(entries);
        this.loader = loader;
        root.getStyleClass().add("patch-review");
        files.setItems(FXCollections.observableList(this.entries));
        files.getStyleClass().add("patch-file-list");
        files.setAccessibleText(title); // the list of the review's files, named for a screen reader (ACC-01)
        files.setCellFactory(v -> new FileCell());
        UiZoom.prefWidth(files, 275);
        UiZoom.minWidth(files, 185);
        files.getSelectionModel().selectedIndexProperty().addListener((o, old, next) -> show(next.intValue()));

        Button previous = button(Icons.arrowUp(), tr("diff.previousFile"), () -> selectRelative(-1));
        Button next = button(Icons.arrowDown(), tr("diff.nextFile"), () -> selectRelative(1));
        FocusCommands.press(root, "diff.previousFile", previous); // the review's file list, from the keyboard
        FocusCommands.press(root, "diff.nextFile", next);
        exitDiffUiButton.setGraphic(Icons.editora());
        CommandTips.name(exitDiffUiButton, "diff.exitDiffMode");
        exitDiffUiButton.getStyleClass().addAll("flat", "diff-toolbar-button", "diff-ui-exit");
        exitDiffUiButton.setFocusTraversable(false);
        exitDiffUiButton.setVisible(false);
        exitDiffUiButton.setManaged(false);
        position.getStyleClass().add("diff-summary");
        Label scanSummary = new Label(summary);
        scanSummary.getStyleClass().add("diff-summary");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox nav = UiZoom.spacing(new HBox(position, previous, next, spacer, exitDiffUiButton), 3);
        nav.setAlignment(Pos.CENTER_LEFT);
        UiZoom.padding(nav, 4, 6, 2, 6);
        VBox header = new VBox(nav, scanSummary);
        UiZoom.padding(header, 0, 6, 4, 6);
        header.getStyleClass().add("diff-toolbar");
        VBox left = new VBox(header, new Separator(), files);
        VBox.setVgrow(files, Priority.ALWAYS);
        left.getStyleClass().add("patch-review-sidebar");
        reviewSplit.getItems().addAll(left, content);
        SplitPane.setResizableWithParent(left, false);
        root.setCenter(reviewSplit);
        if (!entries.isEmpty()) {
            files.getSelectionModel().select(0);
        } else {
            Label empty = new Label(tr("diff.directory.noDifferences"));
            empty.getStyleClass().add("tool-window-placeholder");
            content.getChildren().setAll(empty);
        }
    }

    /** Puts the scope switch above the review. */
    void setScopeBar(ReviewScopeBar bar) {
        scopeBar = bar;
        root.setTop(bar);
    }

    /** The scope switch above the review, or null. */
    @Nullable
    ReviewScopeBar scopeBar() {
        return scopeBar;
    }

    /**
     * Evicts least-recently-used values until at most {@code max} remain, skipping the {@code pinned} ones,
     * and returns what it removed. {@code removeEldestEntry} only ever looks at the single eldest entry:
     * while that one was pinned nothing was evicted, and afterwards one entry went per insertion, so the
     * cache never came back down to its cap.
     */
    static <K, V> List<V> trim(LinkedHashMap<K, V> cache, int max, Predicate<V> pinned) {
        List<V> evicted = new ArrayList<>();
        var eldestFirst = cache.entrySet().iterator();
        while (cache.size() > max && eldestFirst.hasNext()) {
            V value = eldestFirst.next().getValue();
            if (!pinned.test(value)) {
                eldestFirst.remove();
                evicted.add(value);
            }
        }
        return evicted;
    }

    List<DiffViewerPane> panes() {
        List<DiffViewerPane> panes = new ArrayList<>(cache.values());
        if (activePane != null && !panes.contains(activePane)) {
            panes.add(activePane);
        }
        return panes;
    }

    @Nullable
    DiffViewerPane activePane() {
        return activePane;
    }

    void setExitDiffUiAction(@Nullable Runnable action) {
        boolean visible = action != null;
        exitDiffUiButton.setOnAction(action != null ? event -> action.run() : null);
        exitDiffUiButton.setVisible(visible);
        exitDiffUiButton.setManaged(visible);
    }

    private void selectRelative(int delta) {
        if (entries.isEmpty()) {
            return;
        }
        int current = Math.max(0, files.getSelectionModel().getSelectedIndex());
        int next = Math.max(0, Math.min(entries.size() - 1, current + delta));
        files.getSelectionModel().select(next);
        files.scrollTo(next);
    }

    private void show(int index) {
        long requested = ++loadGeneration;
        activePane = null;
        if (index < 0 || index >= entries.size()) {
            content.getChildren().clear();
            position.setText("");
            return;
        }
        Entry entry = entries.get(index);
        position.setText(tr("diff.filePosition", index + 1, entries.size()));
        DiffViewerPane cached = cache.get(entry);
        if (cached != null) {
            activePane = cached;
            content.getChildren().setAll(cached.node());
            return;
        }
        Label loading = new Label(tr("status.diff.loadingFile", entry.label()));
        loading.getStyleClass().add("tool-window-placeholder");
        content.getChildren().setAll(loading);
        loader.load(entry, loaded -> {
            if (loaded == null) {
                if (requested == loadGeneration) {
                    content.getChildren().setAll(new Label(tr("status.diff.tooLarge")));
                }
                return;
            }
            cache.put(entry, loaded.pane());
            // A cached Result draft is still user-owned even when another file is selected. Keep it until
            // it is applied/reset so cache pressure cannot silently discard review work.
            trim(
                            cache,
                            MAX_CACHED_PANES,
                            pane -> pane == loaded.pane() || pane == activePane || pane.hasUnsavedChanges())
                    .forEach(DiffViewerPane::dispose);
            entry.setStats(loaded.additions(), loaded.deletions());
            files.refresh();
            if (requested == loadGeneration) {
                activePane = loaded.pane();
                content.getChildren().setAll(loaded.pane().node());
            }
        });
    }

    private static Button button(Node icon, String tip, Runnable action) {
        return Icons.toolbarButton(icon, tip, action, "flat", "diff-toolbar-button"); // tooltip + accessible name
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    public Node icon() {
        return Icons.diff();
    }

    @Override
    public boolean hasUnsavedChanges() {
        return panes().stream().anyMatch(DiffViewerPane::hasUnsavedChanges);
    }

    @Override
    public Object unsavedStateToken() {
        return panes().stream().map(DiffViewerPane::unsavedStateToken).toList();
    }

    @Override
    public boolean saveBeforeClose() {
        for (DiffViewerPane pane : panes()) {
            if (pane.hasUnsavedChanges() && !pane.saveBeforeClose()) {
                return false;
            }
        }
        return !hasUnsavedChanges();
    }

    @Override
    public String closeSaveActionKey() {
        return "diff.applyResult";
    }

    private static final class FileCell extends ListCell<Entry> {
        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (empty || entry == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            String kind = switch (entry.kind) {
                case MODIFIED -> "≠";
                case LEFT_ONLY -> "←";
                case RIGHT_ONLY -> "→";
                case UNREADABLE -> "!";
            };
            Label badge = new Label(kind);
            badge.getStyleClass().add("patch-file-status");
            Label name = new Label(entry.label);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            String detail = entry.additions >= 0
                    ? "+" + entry.additions + "  −" + entry.deletions
                    : sizeSummary(entry.leftSize, entry.rightSize);
            Label stat = new Label(detail);
            stat.getStyleClass().add("diff-summary");
            HBox row = UiZoom.spacing(new HBox(badge, name, stat), 8);
            row.setAlignment(Pos.CENTER_LEFT);
            setGraphic(row);
            setText(null);
            setAccessibleText(entry.label + ", " + accessibleKind(entry.kind) + ", " + detail);
        }

        private static String accessibleKind(DirectoryDiff.Kind kind) {
            return tr(
                    switch (kind) {
                        case MODIFIED -> "diff.directory.modified";
                        case LEFT_ONLY -> "diff.directory.leftOnly";
                        case RIGHT_ONLY -> "diff.directory.rightOnly";
                        case UNREADABLE -> "diff.directory.unreadable";
                    });
        }

        private static String sizeSummary(long left, long right) {
            if (left < 0) {
                return formatBytes(right);
            }
            if (right < 0) {
                return formatBytes(left);
            }
            return formatBytes(left) + " / " + formatBytes(right);
        }

        private static String formatBytes(long bytes) {
            if (bytes < 0) {
                return "—";
            }
            if (bytes < 1024) {
                return bytes + " B";
            }
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
    }
}
