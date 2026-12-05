package com.editora.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.LazyTooltip;
import com.editora.editor.MenuChords;
import com.editora.editor.UiZoom;
import com.editora.run.StackTraceLinks;
import com.editora.test.TestCounts;
import com.editora.test.TestFilter;
import com.editora.test.TestFilter.Bucket;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.test.TestRun;
import com.editora.test.TestStatus;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "Test Results" tool window — an IntelliJ-style test runner. A header (spinner while running + status +
 * progress bar + pass/fail/
 * skip counts + elapsed timer) and a small icon toolbar (rerun / rerun-failed / stop / show-passed) sit above a
 * {@link SplitPane}: a {@link TreeView} of suites → tests (status icon + name + muted duration) on the left, a
 * read-only detail console on the right showing the selected test's failure message / stack trace (with
 * clickable frames, via {@link RunPanel#installLinkClicks}) and captured output. The coordinator drives it on
 * the FX thread; tree updates reuse the same {@link TestNode} instances and only repaint visible cells
 * ({@link TreeView#refresh()}), so a live run stays cheap and keeps expansion + selection.
 *
 * <p><b>Filtering.</b> The three count chips double as status toggles and a filter field narrows by name,
 * both folded into one pure {@link TestFilter}. A suite whose tests are all filtered out is hidden with
 * them — that, not the chips, is what makes a single failure findable in a four-thousand-test run; the old
 * show-passed toggle hid the leaves but left every class row on screen. The tree is reconciled
 * <em>minimally</em> against the filtered model (append what's new, remove what's gone) rather than rebuilt,
 * so a live run never drops the row the user has selected or collapses what they expanded.
 */
final class TestRunnerPanel extends VBox implements ToolWindowContent {

    /** Spins from {@link #startRun} to {@link #finishRun}: the bar sits at zero while a build compiles first. */
    private final ProgressIndicator busy = RunPanel.busySpinner();

    private final Label status = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final ToggleButton passedChip = chip("test-chip-pass", "test.togglePassed");
    private final ToggleButton failedChip = chip("test-chip-fail", "test.toggleFailed");
    private final ToggleButton skippedChip = chip("test-chip-skip", "test.toggleSkipped");
    private final Label elapsed = new Label();
    private final TextField filterField = new TextField();

    private final Button rerunButton = commandButton(Icons.run(), "test.rerun");
    private final Button rerunFailedButton = commandButton(Icons.testFailed(), "test.rerunFailed");
    private final Button stopButton = commandButton(Icons.stopSquare(), "test.stop");
    private final ToggleButton followToggle = new ToggleButton();

    private final TreeItem<TestNode> rootItem = new TreeItem<>(null);
    private final TreeView<TestNode> tree = new TreeView<>(rootItem);
    private final CodeArea detail = AreaUndo.none(new CodeArea());

    private final ConsoleFindBar findBar;

    /** Opens the find bar over the test's output, or steps to the next match when it is open ({@code test.findInOutput}). */
    void openFind() {
        findBar.openOrNext(detail.getSelectedText());
    }

    /** Same-instance {@link TestNode} → its tree item, so live updates never rebuild or duplicate the tree. */
    private final Map<TestNode, TreeItem<TestNode>> items = new IdentityHashMap<>();

    /**
     * The tree's cells, redrawn in place after a live update: a node's status changes inside the same object, so
     * the tree cannot see it, and {@code tree.refresh()} threw every visible cell away and built it again — new
     * rows, labels and tooltips up to 60 times a second. Weak: the tree owns its cells.
     */
    private final Set<TestTreeCell> cells = Collections.newSetFromMap(new WeakHashMap<>());

    private @Nullable TestNode lastRoot;
    private @Nullable TestRun lastRun; // for the no-selection run summary in the detail pane
    private TestCounts lastCounts = TestCounts.ZERO; // drives the chip-visibility rule on a filter change
    private String runLabel = "";
    private Runnable onRerun;
    private @Nullable Runnable onRerunFailed;
    private @Nullable Runnable onStop;
    private @Nullable Consumer<TestNode> onActivate;
    private @Nullable Consumer<TestNode> onRerunOne;
    private @Nullable Consumer<TestNode> onDebugOne;
    private BooleanSupplier debugAvailable = () -> false;
    private @Nullable Consumer<StackTraceLinks.Link> onLink;

    TestRunnerPanel() {
        getStyleClass().add("test-runner");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 6);

        status.getStyleClass().add("test-status");
        progress.getStyleClass().add("test-progress");
        elapsed.getStyleClass().add("test-elapsed");

        rerunButton.setOnAction(e -> run(onRerun));
        rerunFailedButton.setOnAction(e -> run(onRerunFailed));
        stopButton.setOnAction(e -> run(onStop));
        // "Track running test": keep the newest result scrolled into view so a long run reads as live
        // progress. Auto-disabled the moment the user selects a row (they're inspecting — don't yank the view).
        followToggle.setGraphic(Icons.arrowDown());
        followToggle.getStyleClass().add("toolbar-restore");
        followToggle.setSelected(true);
        followToggle.setFocusTraversable(false); // test.toggleFollow reaches it
        CommandTips.name(followToggle, "test.toggleFollow");

        HBox toolbar = UiZoom.spacing(new HBox(rerunButton, rerunFailedButton, stopButton, followToggle), 2);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        HBox header = UiZoom.spacing(
                new HBox(busy, status, progress, passedChip, failedChip, skippedChip, spacer(), elapsed, toolbar), 10);
        header.setAlignment(Pos.CENTER_LEFT);

        filterField.setPromptText(tr("testrunner.filterPrompt"));
        filterField.setAccessibleText(tr("testrunner.filterPrompt"));
        filterField.getStyleClass().add("bookmarks-filter");
        HBox.setHgrow(filterField, Priority.ALWAYS);
        filterField.textProperty().addListener((obs, old, q) -> rebuild());
        HBox filterBar = UiZoom.spacing(new HBox(filterField, ClearableField.clearButton(filterField)), 4);
        filterBar.getStyleClass().add("project-filter-bar");
        filterBar.setAlignment(Pos.CENTER_LEFT);

        tree.getStyleClass().add("test-tree");
        tree.setAccessibleText(tr("toolwindow.testResults"));
        tree.setShowRoot(false);
        rootItem.setExpanded(true);
        tree.setCellFactory(t -> {
            TestTreeCell cell = new TestTreeCell();
            cells.add(cell);
            return cell;
        });
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, sel) -> {
            showDetail(sel == null ? null : sel.getValue());
            if (sel != null) {
                // Selection only ever changes by user action here (we never select programmatically), so this
                // means "I'm reading this one" — stop auto-scrolling out from under them.
                followToggle.setSelected(false);
            }
        });
        tree.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                activateSelected();
            }
        });
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                activateSelected();
            }
        });
        installContextMenu();
        // Same keyboard flow as the other filterable tool windows: Down enters the tree, Enter activates,
        // C-n/C-p move the selection without leaving the field.
        FilterFieldNav.install(filterField, tree, this::activateSelected);

        detail.setEditable(false);
        detail.setWrapText(false);
        detail.getStyleClass().addAll("editor-area", "test-detail");
        RunPanel.installLinkClicks(detail, () -> onLink);
        ConsoleNav.installShared(detail); // the keymap's Copy and Select All, as in the other consoles
        ConsoleContextMenu.install(detail); // right-click Select All / Copy

        // The keymap's find chord, pressed in the output, opens a find bar over it (Escape closes it).
        // The output under the layer that paints every match of its find bar.
        Node detailScroll = ConsoleFindBar.withMarks(detail, new VirtualizedScrollPane<>(detail));
        findBar = ConsoleFindBar.install(detail);
        VBox detailBox = new VBox(findBar, detailScroll);
        VBox.setVgrow(detailScroll, Priority.ALWAYS);
        SplitPane split = new SplitPane(tree, detailBox);
        split.setDividerPositions(0.5);
        VBox.setVgrow(split, Priority.ALWAYS);
        getChildren().addAll(header, filterBar, split);
        idle();
    }

    void setOnRerun(Runnable r) {
        this.onRerun = r;
    }

    void setOnRerunFailed(Runnable r) {
        this.onRerunFailed = r;
    }

    void setOnStop(Runnable r) {
        this.onStop = r;
    }

    void setOnActivate(Consumer<TestNode> c) {
        this.onActivate = c;
    }

    void setOnRerunOne(Consumer<TestNode> c) {
        this.onRerunOne = c;
    }

    private Consumer<TestNode> onAskAgent = n -> {};
    private java.util.function.BooleanSupplier agentAvailable = () -> false;

    /** A failed test's "Ask AI Agent About This Failure", offered while {@code available} says the agent is on. */
    void setOnAskAgent(Consumer<TestNode> ask, java.util.function.BooleanSupplier available) {
        this.onAskAgent = ask;
        this.agentAvailable = available;
    }

    void setOnDebugOne(Consumer<TestNode> c) {
        this.onDebugOne = c;
    }

    /** Whether "Debug Test" is offered (Java debugging configured + a JVM build tool). */
    void setDebugAvailable(BooleanSupplier available) {
        this.debugAvailable = available == null ? () -> false : available;
    }

    void setOnLink(Consumer<StackTraceLinks.Link> c) {
        this.onLink = c;
    }

    // --- filtering ---------------------------------------------------------------------------------

    /** The live filter: the three chips' states plus the filter field's text. */
    TestFilter filter() {
        TestFilter f = TestFilter.ALL
                .with(Bucket.PASSED, passedChip.isSelected())
                .with(Bucket.FAILED, failedChip.isSelected())
                .with(Bucket.SKIPPED, skippedChip.isSelected());
        return f.withQuery(filterField.getText());
    }

    /** Applies a filter to the chips + field (which re-renders the tree through their own listeners). */
    void setFilter(TestFilter f) {
        passedChip.setSelected(f.shows(Bucket.PASSED));
        failedChip.setSelected(f.shows(Bucket.FAILED));
        skippedChip.setSelected(f.shows(Bucket.SKIPPED));
        filterField.setText(f.query()); // fires the text listener → rebuild() when it actually changes
        rebuild();
    }

    /** {@code test.showOnlyFailed}: the one-click "where is the failure" filter. */
    void showOnlyFailed() {
        setFilter(TestFilter.failedOnly());
    }

    /** {@code test.showAllTests}: back to everything, query cleared. */
    void clearFilter() {
        setFilter(TestFilter.ALL);
    }

    /** {@code test.togglePassed} / {@code toggleFailed} / {@code toggleSkipped}: a click on that count chip. */
    void toggleBucket(Bucket bucket) {
        ToggleButton chip = switch (bucket) {
            case PASSED -> passedChip;
            case FAILED -> failedChip;
            case SKIPPED -> skippedChip;
        };
        chip.fire();
    }

    /** {@code test.toggleFollow}: a click on the follow button. */
    void toggleFollow() {
        followToggle.fire();
    }

    /** {@code test.filterTests}: put the caret in the filter field. */
    void focusFilter() {
        filterField.requestFocus();
        filterField.selectAll();
    }

    /**
     * A count chip is hidden when it is both zero and switched on (the pre-filter behaviour: no failures ⇒
     * no "0 failed" noise). A switched-<em>off</em> chip always stays visible, or the only control that
     * could bring those tests back would be the one the filter just hid.
     */
    private void updateFilterState() {
        setChipVisible(failedChip, lastCounts.failedOrErrored() > 0);
        setChipVisible(skippedChip, lastCounts.skipped() > 0);
    }

    private static void setChipVisible(ToggleButton chip, boolean hasAny) {
        boolean show = hasAny || !chip.isSelected();
        chip.setVisible(show);
        chip.setManaged(show);
    }

    /** Matches the detail console font to the editor's code-area font (family + effective size). */
    void setOutputFont(String family, int size) {
        detail.setStyle("-fx-font-family: \"" + family + "\"; -fx-font-size: " + size + "px;");
    }

    /** No run yet / cleared. */
    void idle() {
        status.setText(tr("testrunner.idle"));
        progress.setProgress(0);
        setChips(TestCounts.ZERO);
        elapsed.setText("");
        rerunButton.setDisable(onRerun == null);
        rerunFailedButton.setDisable(true);
        stopButton.setDisable(true);
        RunPanel.showSpinner(busy, false);
    }

    /** A run started: reset the tree/detail/counts and show the running state. */
    void startRun(@Nullable String label) {
        items.clear();
        rootItem.getChildren().clear();
        lastRoot = null;
        lastRun = null;
        runLabel = label == null ? "" : label;
        status.setText(tr("testrunner.running", runLabel));
        setChips(TestCounts.ZERO);
        progress.setProgress(0);
        progress.getStyleClass().remove("test-progress-failed");
        rerunButton.setDisable(true);
        rerunFailedButton.setDisable(true);
        stopButton.setDisable(false);
        RunPanel.showSpinner(busy, true);
        followToggle.setSelected(true); // a fresh run tracks again, even if the last one was pinned by a click
        showRunSummary(); // the detail pane shows the run header until a test is selected
    }

    /**
     * Replaces the header's "Running <argv>…" with what the run is really doing — Debug Test waiting for the
     * suspended test JVM (review D14: the status bar's version was overwritten at once, and the header showed
     * a 180-character argv instead).
     */
    void setRunNote(String note) {
        status.setText(note == null ? tr("testrunner.running", runLabel) : note);
    }

    /** Live update: sync the tree from the (mutated-in-place) root and refresh the header counts/progress. */
    void update(TestRun run) {
        update(run, null);
    }

    /**
     * As {@link #update(TestRun)}, plus {@code follow} — the test whose result just arrived (the run's
     * frontier). While the run is live and "track running test" is on, it is scrolled into view so the user
     * watches progress in real time.
     */
    void update(TestRun run, @Nullable TestNode follow) {
        update0(run);
        revealFollow(run, follow);
    }

    private void update0(TestRun run) {
        lastRun = run;
        sync(run.root());
        TestCounts counts = run.counts();
        setChips(counts);
        int total = counts.total();
        progress.setProgress(total == 0 ? 0 : (double) counts.finished() / total);
        setProgressFailed(counts.anyFailed());
        if (tree.getSelectionModel().getSelectedItem() == null) {
            showRunSummary(counts); // keep the run summary live while nothing is selected
        }
    }

    /**
     * Scrolls the run's newest result into view (JavaFX only moves the viewport when the row isn't already
     * fully visible, so a steady run doesn't jitter). No-op once the run finishes, when the user turned
     * tracking off, or when the row is filtered out by "show passed".
     */
    private void revealFollow(TestRun run, @Nullable TestNode follow) {
        if (follow == null || !followToggle.isSelected() || !run.isRunning()) {
            return;
        }
        TreeItem<TestNode> item = items.get(follow);
        if (item == null) {
            return;
        }
        for (TreeItem<TestNode> p = item.getParent(); p != null; p = p.getParent()) {
            p.setExpanded(true);
        }
        int row = tree.getRow(item);
        if (row >= 0) {
            tree.scrollTo(row);
        }
    }

    void setElapsed(long ms) {
        elapsed.setText(formatElapsed(ms));
    }

    /**
     * The run finished: final header + enable rerun / rerun-failed, disable stop. A non-zero {@code exitCode}
     * with no failed test (a compile error, a crashed test JVM, a later module failing, Stop) is a failed run
     * too — the leaves alone would read "N of N passed" — so it gets its own header and the failed style.
     */
    void finishRun(TestRun run, int exitCode) {
        finishRun(run, exitCode, false);
    }

    /**
     * As {@link #finishRun(TestRun, int)}; {@code stopped} when the user ended the run: the
     * header then reads "Stopped" with what had been counted so far — neither a pass nor "Run failed (exit
     * code 143)", which is SIGTERM's code and not a verdict — and the bar is not painted as failed unless a
     * test had already failed.
     */
    void finishRun(TestRun run, int exitCode, boolean stopped) {
        update(run);
        TestCounts counts = run.counts();
        setElapsed(run.elapsedMillis(0)); // finished → elapsedMillis ignores the arg and uses the stored finish time
        boolean aborted = exitCode != 0 && !counts.anyFailed();
        if (stopped) {
            status.setText(tr("testrunner.finishedStopped", counts.passed(), counts.failedOrErrored()));
            setProgressFailed(counts.anyFailed());
        } else if (aborted) {
            status.setText(tr("testrunner.finishedAborted", exitCode));
            progress.setProgress(1); // an empty bar cannot show the failed colour (0 tests reported)
            setProgressFailed(true);
        } else {
            status.setText(
                    counts.anyFailed()
                            ? tr("testrunner.finishedFailed", counts.failedOrErrored(), counts.total())
                            : tr("testrunner.finishedOk", counts.passed(), counts.total()));
        }
        rerunButton.setDisable(onRerun == null);
        rerunFailedButton.setDisable(!counts.anyFailed() || onRerunFailed == null);
        stopButton.setDisable(true);
        RunPanel.showSpinner(busy, false);
        refreshDetail(); // a selected node's header flips from Running to its settled status
    }

    private void refreshDetail() {
        TreeItem<TestNode> sel = tree.getSelectionModel().getSelectedItem();
        showDetail(sel == null ? null : sel.getValue());
    }

    // --- tree sync ---------------------------------------------------------------------------------

    private void sync(TestNode root) {
        if (root == null) {
            return;
        }
        lastRoot = root;
        TestFilter f = filter();
        List<TreeItem<TestNode>> suiteItems = new ArrayList<>();
        for (TestNode suite : root.children()) {
            if (!f.acceptsSuite(suite)) {
                continue; // every test filtered out → the class row goes with them
            }
            TreeItem<TestNode> suiteItem = items.get(suite);
            if (suiteItem == null) {
                suiteItem = new TreeItem<>(suite);
                suiteItem.setExpanded(true);
                items.put(suite, suiteItem);
            }
            List<TreeItem<TestNode>> tests = new ArrayList<>();
            for (TestNode test : suite.children()) {
                if (!f.acceptsTest(test)) {
                    continue;
                }
                TreeItem<TestNode> testItem = items.get(test);
                if (testItem == null) {
                    testItem = new TreeItem<>(test);
                    items.put(test, testItem);
                }
                tests.add(testItem);
            }
            reconcile(suiteItem.getChildren(), tests);
            suiteItems.add(suiteItem);
        }
        reconcile(rootItem.getChildren(), suiteItems);
        redrawCells();
    }

    /** Redraws the cells showing a node, in place: a status, a duration or a name that changed in the node. */
    private void redrawCells() {
        for (TestTreeCell cell : cells) {
            TestNode node = cell.getItem();
            if (node != null && !cell.isEmpty()) {
                cell.render(node);
            }
        }
    }

    /**
     * Makes {@code current} equal {@code desired} with the fewest list mutations — the steady live-run case
     * (nothing structural changed, only statuses) costs one walk and no mutation at all. A wholesale
     * {@code setAll} would be simpler but drops the TreeView's selection on every pulse, so a user reading a
     * failure mid-run would keep losing it.
     */
    private static void reconcile(List<TreeItem<TestNode>> current, List<TreeItem<TestNode>> desired) {
        if (sameOrder(current, desired)) {
            return;
        }
        Set<TreeItem<TestNode>> wanted = Collections.newSetFromMap(new IdentityHashMap<>(desired.size() * 2));
        wanted.addAll(desired);
        current.removeIf(item -> !wanted.contains(item)); // an identity set: not a scan of desired per row (P9)
        for (int i = 0; i < desired.size(); i++) {
            TreeItem<TestNode> want = desired.get(i);
            if (i >= current.size()) {
                current.add(want);
            } else if (current.get(i) != want) {
                current.add(i, want);
            }
        }
    }

    private static boolean sameOrder(List<TreeItem<TestNode>> a, List<TreeItem<TestNode>> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    /** Re-applies the filter to the current tree (chip toggled, filter text typed, filter set by command). */
    private void rebuild() {
        if (lastRoot != null) {
            sync(lastRoot);
        }
        updateFilterState();
    }

    /**
     * Right-click a test/class row: jump to its source, rerun just it, or debug it. Rebuilt per request so the
     * items reflect the clicked node (and so "Debug" is only offered when Java debugging is actually usable).
     */
    private void installContextMenu() {
        ContextMenu menu = new ContextMenu();
        tree.setOnContextMenuRequested(e -> {
            List<MenuItem> rows = menuRows();
            if (rows.isEmpty()) {
                menu.hide();
                return;
            }
            menu.getItems().setAll(rows);
            // The Menu key / Shift+F10 open it under the selected row (scrolled into view first), not mid-tree.
            Point2D at = RowContextMenu.menuPoint(tree, e);
            menu.show(tree, at.getX(), at.getY());
            e.consume();
        });
    }

    /**
     * Runs the row of the selected test's menu that command {@code commandId} stands for, as choosing it would
     * ({@link PanelRowCommands}); false when no test or class is selected, or its menu has no such row.
     */
    boolean runMenuRow(String commandId) {
        return MenuRows.fire(menuRows(), commandId);
    }

    /** The selected test's or class's menu: Go to, Rerun and (when debugging is on) Debug it; empty for no test. */
    private List<MenuItem> menuRows() {
        TreeItem<TestNode> sel = tree.getSelectionModel().getSelectedItem();
        TestNode node = sel == null ? null : sel.getValue();
        if (node == null || node.className() == null) {
            return List.of();
        }
        boolean isTest = node.kind() == TestNodeKind.TEST;
        List<MenuItem> rows = new ArrayList<>();
        MenuItem goTo = new MenuItem(isTest ? tr("testrunner.menu.goToTest") : tr("testrunner.menu.goToClass"));
        goTo.setGraphic(Icons.find());
        goTo.setOnAction(a -> {
            if (onActivate != null) {
                onActivate.accept(node);
            }
        });

        MenuItem rerun = new MenuItem(isTest ? tr("testrunner.menu.rerunTest") : tr("testrunner.menu.rerunClass"));
        rerun.setGraphic(Icons.run());
        rerun.setOnAction(a -> {
            if (onRerunOne != null) {
                onRerunOne.accept(node);
            }
        });

        rows.add(MenuChords.tag(goTo, "test.goToSelected"));
        rows.add(MenuChords.tag(rerun, "test.rerunSelected"));
        if (debugAvailable.getAsBoolean()) {
            MenuItem debug = new MenuItem(isTest ? tr("testrunner.menu.debugTest") : tr("testrunner.menu.debugClass"));
            debug.setGraphic(Icons.debug());
            debug.setOnAction(a -> {
                if (onDebugOne != null) {
                    onDebugOne.accept(node);
                }
            });
            rows.add(MenuChords.tag(debug, "test.debugSelected"));
        }
        if (isTest
                && (node.status() == com.editora.test.TestStatus.FAILED
                        || node.status() == com.editora.test.TestStatus.ERROR)
                && agentAvailable.getAsBoolean()) {
            MenuItem ask = new MenuItem(tr("testrunner.menu.askAgent"));
            ask.setGraphic(Icons.agent());
            ask.setOnAction(a -> onAskAgent.accept(node));
            rows.add(MenuChords.tag(ask, "test.askAgentAboutSelected"));
        }
        return rows;
    }

    private void activateSelected() {
        TreeItem<TestNode> sel = tree.getSelectionModel().getSelectedItem();
        if (sel != null && sel.getValue() != null && sel.getValue().kind() == TestNodeKind.TEST && onActivate != null) {
            onActivate.accept(sel.getValue());
        }
    }

    // --- detail ------------------------------------------------------------------------------------

    private void showDetail(@Nullable TestNode node) {
        if (node == null) {
            showRunSummary();
            return;
        }
        StringBuilder sb = new StringBuilder();
        // Fully-qualified name first: a bare method name isn't enough to know *which* test you're looking at.
        String fq = node.className() == null || node.methodName() == null
                ? node.displayName()
                : node.className() + "." + node.methodName();
        sb.append(fq).append('\n').append(statusLabel(node.status()));
        if (node.durationMs() > 0) {
            sb.append(" (").append(node.durationMs()).append(" ms)");
        }
        if (node.retries() > 0) {
            sb.append(" — ").append(tr(node.isFlaky() ? "testrunner.flaky" : "testrunner.retried", node.retries()));
        }
        sb.append('\n');
        if (node.kind() != TestNodeKind.TEST) {
            TestCounts c = node.tally();
            sb.append(tr("testrunner.detail.suiteSummary", c.total(), c.passed(), c.failedOrErrored(), c.skipped()))
                    .append('\n');
        }
        sb.append('\n');
        if (node.failureType() != null || node.failureMessage() != null) {
            if (node.failureType() != null) {
                sb.append(node.failureType());
                if (node.failureMessage() != null) {
                    sb.append(": ");
                }
            }
            if (node.failureMessage() != null) {
                sb.append(node.failureMessage());
            }
            sb.append("\n\n");
        }
        if (node.stackTrace() != null && !node.stackTrace().equals(node.failureMessage())) {
            sb.append(node.stackTrace()).append("\n");
        }
        boolean hadOutput = hasText(node.stdout()) || hasText(node.stderr());
        appendSection(sb, tr("testrunner.detail.stdout"), node.stdout());
        appendSection(sb, tr("testrunner.detail.stderr"), node.stderr());
        // A passing JVM test usually has no per-test capture (Surefire writes system-out at the CLASS level),
        // which used to leave the pane showing just "Passed" — fall back to the class's captured output.
        if (!hadOutput && node.kind() == TestNodeKind.TEST && node.parent() != null) {
            TestNode suite = node.parent();
            boolean classOut = hasText(suite.stdout()) || hasText(suite.stderr());
            if (classOut) {
                appendSection(sb, tr("testrunner.detail.classOutput"), suite.stdout());
                appendSection(sb, tr("testrunner.detail.classErrOutput"), suite.stderr());
            } else if (!hasText(node.failureMessage()) && !hasText(node.stackTrace())) {
                sb.append('\n').append(tr("testrunner.detail.noOutput")).append('\n');
            }
        }
        detail.replaceText(sb.toString().strip());
        detail.moveTo(0);
    }

    private static boolean hasText(@Nullable String s) {
        return s != null && !s.isBlank();
    }

    private static void appendSection(StringBuilder sb, String title, @Nullable String body) {
        if (body != null && !body.isBlank()) {
            sb.append("\n--- ").append(title).append(" ---\n").append(body).append("\n");
        }
    }

    /** The detail pane when no node is selected: the run command + counts + elapsed. */
    private void showRunSummary() {
        showRunSummary(lastRun == null ? null : lastRun.counts());
    }

    /** As {@link #showRunSummary()} with the run's counts already taken (one tree walk per update, not two). */
    private void showRunSummary(@Nullable TestCounts c) {
        if (lastRun == null || c == null) {
            detail.replaceText(runLabel.isBlank() ? "" : tr("testrunner.detail.runHeader", runLabel));
            detail.moveTo(0);
            return;
        }
        String text = tr("testrunner.detail.runHeader", runLabel) + "\n"
                + tr("testrunner.detail.suiteSummary", c.total(), c.passed(), c.failedOrErrored(), c.skipped()) + "\n"
                + tr("testrunner.detail.elapsed", formatElapsed(lastRun.elapsedMillis(System.currentTimeMillis())));
        detail.replaceText(text);
        detail.moveTo(0);
    }

    private static String statusLabel(TestStatus status) {
        return switch (status) {
            case PASSED -> tr("testrunner.detail.status.passed");
            case FAILED -> tr("testrunner.detail.status.failed");
            case ERROR -> tr("testrunner.detail.status.error");
            case SKIPPED -> tr("testrunner.detail.status.skipped");
            case RUNNING -> tr("testrunner.detail.status.running");
        };
    }

    // --- header helpers ----------------------------------------------------------------------------

    private void setChips(TestCounts counts) {
        lastCounts = counts;
        passedChip.setText(tr("testrunner.chip.passed", counts.passed()));
        failedChip.setText(tr("testrunner.chip.failed", counts.failedOrErrored()));
        skippedChip.setText(tr("testrunner.chip.skipped", counts.skipped()));
        updateFilterState();
    }

    private void setProgressFailed(boolean failed) {
        if (failed) {
            if (!progress.getStyleClass().contains("test-progress-failed")) {
                progress.getStyleClass().add("test-progress-failed");
            }
        } else {
            progress.getStyleClass().remove("test-progress-failed");
        }
    }

    private static String formatElapsed(long ms) {
        long seconds = ms / 1000;
        if (seconds < 60) {
            return String.format("%.1f s", ms / 1000.0);
        }
        return (seconds / 60) + "m " + (seconds % 60) + "s";
    }

    /**
     * A header count chip that is also its status filter: click to hide/show that bucket. A deselected chip
     * dims (the {@code .test-chip:!selected} rule) so the tree's state is readable from the header. It is named
     * after {@code commandId}, the command that does the same.
     */
    private ToggleButton chip(String colorClass, String commandId) {
        ToggleButton b = new ToggleButton();
        b.getStyleClass().addAll("test-chip", colorClass);
        b.setSelected(true);
        b.setFocusTraversable(false);
        CommandTips.name(b, commandId);
        b.setOnAction(e -> rebuild());
        return b;
    }

    /**
     * A header toolbar button that runs {@code commandId}: named after the command (title and live chord) and
     * out of the Tab order, where the command reaches the action instead.
     */
    private static Button commandButton(Node graphic, String commandId) {
        Button b = Icons.button(
                graphic, CommandTips.title(commandId), null, "toolbar-restore"); // the flat floating-button look
        b.setFocusTraversable(false);
        return CommandTips.name(b, commandId);
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private void run(@Nullable Runnable r) {
        if (r != null) {
            r.run();
        }
    }

    /**
     * Focus lands on the filter field, like the other filterable tool windows — and deliberately selects
     * nothing: selecting row 0 here would trip the "user is reading a row" listener and silently turn off
     * run tracking every time the window was opened mid-run.
     */
    @Override
    public void focusFirstItem() {
        filterField.requestFocus();
    }

    /**
     * Renders a node as a status icon + name + (for a test) a muted duration. One row, its labels and one icon per
     * status are built once per cell and reused; an update only sets their text and swaps the icon.
     */
    static final class TestTreeCell extends TreeCell<TestNode> {
        private final Label name = new Label();
        private final Label duration = new Label();
        private final Label retries = new Label();
        private final HBox row = UiZoom.spacing(new HBox(), 6);
        private final EnumMap<TestStatus, Node> icons = new EnumMap<>(TestStatus.class);

        TestTreeCell() {
            duration.getStyleClass().add("test-duration");
            retries.getStyleClass().add("test-duration");
            row.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(TestNode node, boolean empty) {
            super.updateItem(node, empty);
            setText(null);
            if (empty || node == null) {
                setGraphic(null);
                return;
            }
            render(node);
            setGraphic(row);
        }

        /** Shows {@code node} as it is now, touching only what changed. */
        void render(TestNode node) {
            name.setText(node.displayName());
            boolean test = node.kind() == TestNodeKind.TEST;
            boolean showDuration = test && node.durationMs() > 0;
            if (showDuration) {
                duration.setText(node.durationMs() + " ms");
            }
            boolean showRetries = test && node.retries() > 0;
            if (showRetries) {
                // Surefire re-ran it: passed in the end (flaky) or failed every try.
                retries.setText(tr(node.isFlaky() ? "testrunner.flaky" : "testrunner.retried", node.retries()));
            }
            TestStatus status = node.status();
            Node icon = icons.computeIfAbsent(status, TestTreeCell::statusIcon);
            List<Node> want = new ArrayList<>(4);
            want.add(icon);
            want.add(name);
            if (showDuration) {
                want.add(duration);
            }
            if (showRetries) {
                want.add(retries);
            }
            if (!row.getChildren().equals(want)) {
                row.getChildren().setAll(want);
            }
        }

        private static Node statusIcon(TestStatus status) {
            Node icon = switch (status) {
                case PASSED -> Icons.testPassed();
                case FAILED, ERROR -> Icons.testFailed();
                case SKIPPED -> Icons.testSkipped();
                case RUNNING -> Icons.testRunning();
            };
            // Each row's status glyph is icon-only — a tooltip says what it means (Passed / Failed / …).
            LazyTooltip.install(icon, () -> statusLabel(status));
            return icon;
        }
    }
}
