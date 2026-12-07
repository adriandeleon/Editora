package com.editora.ui;

import java.util.BitSet;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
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

import com.editora.editor.LazyTooltip;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.review.ReviewFileGroups;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** A single review tab for every file section in a unified patch. */
final class PatchReviewPane implements TabContent {

    record Entry(@Nullable String label, String status, int additions, int deletions, DiffViewerPane pane) {
        Entry(String label, int additions, int deletions, DiffViewerPane pane) {
            this(label, "", additions, deletions, pane);
        }
    }

    /** Which files of the review are viewed: in memory by default, kept per repository for a Git review. */
    interface Viewed {
        boolean viewed(int index);

        void set(int index, boolean viewed);
    }

    /** Viewed state for this tab only. */
    static final class TabViewed implements Viewed {
        private final BitSet bits = new BitSet();

        @Override
        public boolean viewed(int index) {
            return bits.get(index);
        }

        @Override
        public void set(int index, boolean viewed) {
            bits.set(index, viewed);
        }
    }

    private Viewed viewed = new TabViewed();
    private final Label progress = new Label();

    private final String title;
    private final List<Entry> entries;
    private final BorderPane root = new BorderPane();
    private final SplitPane reviewSplit = new SplitPane();
    private final StackPane content = new StackPane();
    private final ListView<Entry> files = new ListView<>();
    private final Label position = new Label();
    private final Hyperlink generatedToggle = new Hyperlink();
    private boolean generatedHidden;
    private int generatedCount;
    private @Nullable HBox applyBar;
    private @Nullable ReviewScopeBar scopeBar;

    PatchReviewPane(String title, List<Entry> entries) {
        this.title = title;
        // Source first, then tests, configuration, docs, and generated files last; within the source and the tests,
        // what a file uses comes before it.
        List<Integer> order = ReviewFileGroups.order(
                entries.stream().map(e -> e.label() == null ? "" : e.label()).toList(),
                entries.stream().map(PatchReviewPane::textOf).toList());
        this.entries = order.stream().map(entries::get).toList();
        root.getStyleClass().add("patch-review");
        int generated = (int) this.entries.stream()
                .filter(e -> ReviewFileGroups.classify(labelOf(e)) == ReviewFileGroups.Group.GENERATED)
                .count();
        // Generated files (lock files, built output) are hidden behind one toggle, unless that is all there is.
        generatedHidden = generated > 0 && generated < this.entries.size();
        generatedToggle.getStyleClass().add("patch-generated-toggle");
        generatedToggle.setOnAction(e -> setGeneratedShown(generatedHidden));
        generatedToggle.setVisible(generatedHidden);
        generatedToggle.setManaged(generatedHidden);
        generatedCount = generated;
        refreshGeneratedToggle();
        files.getItems().setAll(shownEntries());
        files.getStyleClass().add("patch-file-list");
        files.setAccessibleText(title); // the list of the review's files, named for a screen reader (ACC-01)
        files.setCellFactory(v -> new FileCell());
        progress.getStyleClass().add("diff-summary");
        UiZoom.prefWidth(files, 245);
        UiZoom.minWidth(files, 170);
        files.getSelectionModel().selectedItemProperty().addListener((o, old, next) -> show(indexOf(next)));

        Button previous = button(Icons.arrowUp(), tr("diff.previousFile"), () -> selectRelative(-1));
        Button next = button(Icons.arrowDown(), tr("diff.nextFile"), () -> selectRelative(1));
        FocusCommands.press(root, "diff.previousFile", previous); // the review's file list, from the keyboard
        FocusCommands.press(root, "diff.nextFile", next);
        FocusCommands.bind(root, "diff.toggleViewed", this::toggleViewedOfShown); // the shown file, viewed or not
        position.getStyleClass().add("diff-summary");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox nav = UiZoom.spacing(new HBox(position, gap, progress, previous, next), 3);
        nav.setAlignment(Pos.CENTER_LEFT);
        UiZoom.padding(nav, 4, 6, 4, 6);
        nav.getStyleClass().add("diff-toolbar");
        VBox left = new VBox(nav, new Separator(), files, generatedToggle);
        VBox.setVgrow(files, Priority.ALWAYS);
        left.getStyleClass().add("patch-review-sidebar");
        reviewSplit.getItems().addAll(left, content);
        SplitPane.setResizableWithParent(left, false);
        root.setCenter(reviewSplit);
        if (!this.entries.isEmpty()) {
            files.getSelectionModel().select(0);
        }
        refreshProgress();
    }

    /** Where the viewed state is kept (a Git review keeps it per repository, so a reopened review remembers it). */
    void setViewed(Viewed keeper) {
        this.viewed = keeper;
        files.refresh();
        refreshProgress();
    }

    /** Whether file {@code index} is marked viewed. */
    boolean isViewed(int index) {
        return viewed.viewed(index);
    }

    /**
     * Marks file {@code index} viewed or not; a file marked viewed while shown moves the review on to the next file
     * not viewed yet, as on GitHub.
     */
    void markViewed(int index, boolean now) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        viewed.set(index, now);
        files.refresh();
        refreshProgress();
        if (now && index == selectedIndex()) {
            List<Entry> shown = files.getItems();
            int at = shown.indexOf(entries.get(index));
            for (int step = 1; step < shown.size(); step++) {
                Entry e = shown.get((at + step) % shown.size());
                if (!viewed.viewed(indexOf(e))) {
                    files.getSelectionModel().select(e);
                    files.scrollTo(e);
                    return;
                }
            }
        }
    }

    /** Toggles the viewed mark of the file shown (the {@code diff.toggleViewed} command). */
    void toggleViewedOfShown() {
        int i = selectedIndex();
        markViewed(i, !viewed.viewed(i));
    }

    private void refreshProgress() {
        int n = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (viewed.viewed(i)) {
                n++;
            }
        }
        progress.setText(entries.isEmpty() ? "" : tr("diff.viewedProgress", n, entries.size()));
    }

    /**
     * Adds the "Apply to Working Tree" / "Apply to Index" pair above the review — for a tab that shows a
     * patch <em>file</em>, inside a repository. The other reviews (staged changes, a stash, a folder) show
     * what git already has and get no such bar.
     */
    void setApplyActions(Runnable toWorkingTree, Runnable toIndex) {
        Button worktree = new Button(tr("diff.patch.applyWorktree"));
        worktree.getStyleClass().add("accent");
        worktree.setOnAction(e -> toWorkingTree.run());
        Button index = new Button(tr("diff.patch.applyIndex"));
        index.setOnAction(e -> toIndex.run());
        FocusCommands.press(root, "diff.applyPatchToWorkingTree", worktree);
        FocusCommands.press(root, "diff.applyPatchToIndex", index);
        applyBar = UiZoom.padding(UiZoom.spacing(new HBox(worktree, index), 8), 6, 8, 6, 8);
        applyBar.setAlignment(Pos.CENTER_LEFT);
        applyBar.getStyleClass().addAll("diff-toolbar", "patch-apply-bar");
        refreshTop();
    }

    /**
     * One action above the review, offered from the keyboard as {@code commandId} while the review has the focus:
     * Revert Turn on an agent's changes.
     */
    void setAction(String label, String commandId, Runnable action) {
        Button button = new Button(label);
        button.getStyleClass().add("accent");
        button.setOnAction(e -> action.run());
        FocusCommands.press(root, commandId, button);
        applyBar = UiZoom.padding(UiZoom.spacing(new HBox(button), 8), 6, 8, 6, 8);
        applyBar.setAlignment(Pos.CENTER_LEFT);
        applyBar.getStyleClass().addAll("diff-toolbar", "patch-apply-bar");
        refreshTop();
    }

    /** Puts the scope switch above the review (and above its action, when it has one). */
    void setScopeBar(ReviewScopeBar bar) {
        scopeBar = bar;
        refreshTop();
    }

    /** The scope switch above the review, or null. */
    @Nullable
    ReviewScopeBar scopeBar() {
        return scopeBar;
    }

    private void refreshTop() {
        root.setTop(scopeBar == null ? applyBar : applyBar == null ? scopeBar : new VBox(scopeBar, applyBar));
    }

    /** The Apply bar's buttons (working tree, then index), or an empty list when there is none. */
    List<Button> applyButtons() {
        return applyBar == null
                ? List.of()
                : applyBar.getChildren().stream().map(Button.class::cast).toList();
    }

    /** The review's files, in the order shown. */
    List<Entry> entries() {
        return entries;
    }

    List<DiffViewerPane> panes() {
        return entries.stream().map(Entry::pane).toList();
    }

    @Nullable
    DiffViewerPane activePane() {
        int selected = selectedIndex();
        return selected >= 0 && selected < entries.size()
                ? entries.get(selected).pane()
                : null;
    }

    /** Whether the generated files are listed (they are hidden behind a toggle at first). */
    boolean generatedShown() {
        return !generatedHidden;
    }

    /** Lists the generated files or hides them again; the file shown stays shown when it can. */
    void setGeneratedShown(boolean shown) {
        if (generatedCount == 0 || generatedCount == entries.size() || shown == !generatedHidden) {
            return;
        }
        Entry selected = files.getSelectionModel().getSelectedItem();
        generatedHidden = !shown;
        files.getItems().setAll(shownEntries());
        refreshGeneratedToggle();
        if (selected != null && files.getItems().contains(selected)) {
            files.getSelectionModel().select(selected);
        } else if (!files.getItems().isEmpty()) {
            files.getSelectionModel().select(0);
        }
    }

    private void refreshGeneratedToggle() {
        generatedToggle.setText(
                generatedHidden ? tr("review.generated.show", generatedCount) : tr("review.generated.hide"));
    }

    private List<Entry> shownEntries() {
        return generatedHidden
                ? entries.stream()
                        .filter(e -> ReviewFileGroups.classify(labelOf(e)) != ReviewFileGroups.Group.GENERATED)
                        .toList()
                : entries;
    }

    /** The index in {@link #entries()} of the file shown, or -1. */
    private int selectedIndex() {
        return indexOf(files.getSelectionModel().getSelectedItem());
    }

    private int indexOf(@Nullable Entry e) {
        if (e == null) {
            return -1;
        }
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) == e) {
                return i;
            }
        }
        return -1;
    }

    private static String labelOf(Entry e) {
        return e.label() == null ? "" : e.label();
    }

    /** The file's text after the change (before, for a deleted file): what the dependency order reads. */
    private static String textOf(Entry e) {
        String right = e.pane().shownRightText();
        return right.isEmpty() ? e.pane().shownLeftText() : right;
    }

    private void selectRelative(int delta) {
        if (files.getItems().isEmpty()) {
            return;
        }
        int current = Math.max(0, files.getSelectionModel().getSelectedIndex());
        int next = Math.max(0, Math.min(files.getItems().size() - 1, current + delta));
        files.getSelectionModel().select(next);
        files.scrollTo(next);
    }

    private void show(int index) {
        if (index < 0 || index >= entries.size()) {
            content.getChildren().clear();
            position.setText("");
            return;
        }
        content.getChildren().setAll(entries.get(index).pane().node());
        position.setText(tr("diff.filePosition", index + 1, entries.size()));
    }

    private ReviewFileGroups.Group groupOf(int index) {
        Entry e = index >= 0 && index < entries.size() ? entries.get(index) : null;
        return ReviewFileGroups.classify(e == null || e.label() == null ? "" : e.label());
    }

    private ReviewFileGroups.Group shownGroupOf(int row) {
        List<Entry> shown = files.getItems();
        return ReviewFileGroups.classify(row >= 0 && row < shown.size() ? labelOf(shown.get(row)) : "");
    }

    /** Whether the files are of more than one kind: a review of one kind has no headings. */
    private boolean groupsShown() {
        List<Entry> shown = files.getItems();
        return !shown.isEmpty() && shownGroupOf(0) != shownGroupOf(shown.size() - 1);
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
        return entries.stream().anyMatch(entry -> entry.pane().hasUnsavedChanges());
    }

    @Override
    public Object unsavedStateToken() {
        return entries.stream().map(entry -> entry.pane().unsavedStateToken()).toList();
    }

    @Override
    public boolean saveBeforeClose() {
        for (Entry entry : entries) {
            if (entry.pane().hasUnsavedChanges() && !entry.pane().saveBeforeClose()) {
                return false;
            }
        }
        return !hasUnsavedChanges();
    }

    @Override
    public String closeSaveActionKey() {
        return "diff.applyResult";
    }

    private final class FileCell extends ListCell<Entry> {
        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (empty || entry == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            Label name = new Label(entry.label());
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            Label stat = new Label("+" + entry.additions() + "  −" + entry.deletions());
            stat.getStyleClass().add("diff-summary");
            Label status = new Label(entry.status());
            status.getStyleClass().add("patch-file-status");
            status.setVisible(!entry.status().isBlank());
            status.setManaged(!entry.status().isBlank());
            int index = indexOf(entry);
            int row0 = getIndex(); // its place in the list as shown (generated files may be hidden)
            CheckBox box = new CheckBox();
            box.getStyleClass().add("patch-file-viewed");
            box.setSelected(viewed.viewed(index));
            box.setAccessibleText(tr("diff.viewedFile", entry.label()));
            box.setOnAction(e -> markViewed(index, box.isSelected()));
            LazyTooltip.install(box, () -> tr("diff.viewed"));
            HBox row = UiZoom.spacing(new HBox(box, status, name, stat), 8);
            if (box.isSelected()) {
                row.getStyleClass().add("patch-file-row-viewed");
            }
            row.setAlignment(Pos.CENTER_LEFT);
            ReviewFileGroups.Group group = groupOf(index);
            if (group == ReviewFileGroups.Group.GENERATED) {
                row.getStyleClass().add("patch-file-generated");
            }
            if (row0 >= 0 && (row0 == 0 || shownGroupOf(row0 - 1) != group) && groupsShown()) {
                Label heading = new Label(tr(group.key()));
                heading.getStyleClass().add("patch-file-group");
                setGraphic(new VBox(heading, row)); // the first file of each kind is headed by the kind
            } else {
                setGraphic(row);
            }
            setText(null);
            setAccessibleText(entry.label()
                    + (entry.status().isBlank() ? "" : ", " + entry.status())
                    + ", plus "
                    + entry.additions()
                    + ", minus "
                    + entry.deletions());
        }
    }
}
