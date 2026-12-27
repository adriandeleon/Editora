package com.editora.ui;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.RunConfiguration;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.session.TranscriptModel;
import com.editora.test.TestCounts;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.test.TestRun;
import com.editora.test.TestStatus;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Run pane (docs/ade-side-panes.md). At the top, the apps that run from the shown chat's folder ({@link
 * AdeRunningSection}): what the agent started from its shell, what the IDE runs there, and what listens on a port from
 * the folder otherwise, each with Open, Show Log, Restart and Stop. Under it, the last test run in the folder, from the folder's
 * windowless runs ({@link TestRunTracker}, ADE M2) — the runs the agent starts with {@code run_tests} when no IDE window
 * has the folder. A head line says how it went, in words and a glyph of its own shape; one row per test, failures
 * first, each with its status as a glyph and a word; the selected failure's message and stack under the list.
 *
 * <p>The agent's runs show live: the pane watches the folder's runs ({@link ProjectServices#watchTests}) while it is
 * on screen and redraws once per pulse. Hidden, it holds no watcher and no lease. Enter opens the selected test's
 * source in the IDE when the run named it; Open in IDE shows the IDE window's Test Results.
 *
 * <p><b>Run Tests</b> starts the folder's tests windowlessly, as the agent's {@code run_tests} does, and <b>Ask the
 * Agent</b> drafts a prompt about the selected failure, with its message and stack, in the session's composer (ADE
 * UI/UX review 2026-12-11, W24). With no run yet the pane says so in one line, with no empty list under it (V9). FX
 * thread.
 */
final class AdeRunTestPane extends AdeFolderPane {

    /** Most rows the list shows; a run of more says how many it left out. */
    static final int MAX_ROWS = 1000;

    /** One test of the run, read under the runs' lock. */
    record Row(
            String name,
            TestStatus status,
            long durationMs,
            @Nullable String message,
            @Nullable String stack,
            @Nullable String source,
            int line) {}

    /** The last run as the pane draws it. */
    record Snapshot(String task, boolean running, int exitCode, TestCounts counts, List<Row> rows, int total) {}

    /** The apps that run from the folder, above the test run. */
    private final AdeRunningSection apps;

    /** The project's run configurations with Start (G13), between the apps and the test run. */
    private final AdeConfigSection configs;

    /**
     * Untested changes (T2 of docs/ade-ide-tools.md): the session's changed lines its folder's coverage report has no
     * hits for, between the configurations and the test run; hidden until the panes give it their watch.
     */
    private final AdeUntestedSection untested = new AdeUntestedSection();

    /** The project the shown chat belongs to (its folder may be a worktree of it); null: the folder itself. */
    private @Nullable Path project;

    /** The test run's heading, under the apps. */
    private final Label testsHeading = new Label();

    /** The heading's row: the heading, then Run Tests. */
    private final HBox testsRow;

    /** Run Tests: the folder's tests, windowlessly, as the agent's {@code run_tests} runs them (W24). */
    private final Button runTests = new Button();

    /**
     * The empty pane's next actions (P7 of docs/ade-redesign-proposals-2026-12-12.md): with no test run yet, Run Tests
     * and, when the project has a configuration the ADE starts, Run App, in place of the heading's small Run Tests.
     */
    private final HBox nextActions;

    private final Button runTestsNow = new Button();
    private final Button runApp = new Button();

    /** Why Run Tests did not start a run (the test runner is off, no build…), until the next run is drawn. */
    private final Label runNote = new Label();

    /** Ask the Agent about the selected failure (W24), under its detail. */
    private final Button askButton = new Button();

    /** Debug the selected failure (docs/ade-debugger.md §2f), beside Ask the Agent. */
    private final Button debugButton = new Button();

    /** The Run pane's Debug on a test; its title is {@code command.<id>}. */
    static final String DEBUG_TEST = "ade.run.debugTest";

    /** What shows the Debug pane once a session is starting; nothing until the panes set it. */
    private Runnable showDebug = () -> {};

    private final Label summary = new Label();
    private final Label task = new Label();
    private final ListView<Row> list = new ListView<>();
    private final Label placeholder = new Label();
    private final TextArea detail = new TextArea();

    private ProjectServicesRegistry.@Nullable Lease lease;
    private @Nullable Runnable unwatch;
    private @Nullable Snapshot shown;
    /** Whether the run it shows is still running: the stripe badges it (TABS-22). */
    private final BooleanProperty running = new SimpleBooleanProperty(this, "running");

    /** The least time between two draws of a run under way. */
    static final java.time.Duration THROTTLE = java.time.Duration.ofMillis(250);

    /** Draws a change heard within {@link #THROTTLE} of the last draw, once that interval ends. */
    private final PauseTransition throttle = new PauseTransition();

    /** The time, in nanoseconds, the pane reads (tests set their own). */
    private LongSupplier clock = System::nanoTime;

    /** When the run was last drawn ({@link #clock}); 0 before the first draw. */
    private long lastDraw;

    /** How many times the run was drawn (tests). */
    private int draws;

    AdeRunTestPane(AdePaneHost host) {
        super(host, tr("ade.runTestPane.openTip"));
        apps = new AdeRunningSection(host);
        apps.limitTo(root.heightProperty());
        apps.setAsk(prompt -> ask.accept(prompt)); // the pane's, set by the panes after this
        configs = new AdeConfigSection(host);
        configs.setOnStarted(apps::tick); // the app shows under Running at once
        testsHeading.setText(tr("ade.runTestPane.testsHeading"));
        testsHeading.getStyleClass().add("ade-running-heading");
        testsHeading.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(testsHeading, Priority.ALWAYS);
        runTests.setText(tr("ade.runTestPane.runTests"));
        runTests.getStyleClass().addAll("flat", "small");
        runTests.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(runTests, tr("ade.runTestPane.runTests.tip"));
        runTests.setOnAction(e -> runTests());
        runTests.disableProperty().bind(running);
        testsRow = UiZoom.spacing(new HBox(testsHeading, runTests), 8);
        testsRow.setAlignment(Pos.CENTER_LEFT);
        runTestsNow.setText(tr("ade.runTestPane.runTests"));
        runTestsNow.getStyleClass().add("accent");
        runTestsNow.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(runTestsNow, tr("ade.runTestPane.runTests.tip"));
        runTestsNow.setOnAction(e -> runTests());
        runApp.setText(tr("ade.runTestPane.runApp"));
        runApp.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(runApp, tr("ade.runTestPane.runApp.tip"));
        runApp.setOnAction(e -> configs.startFirst());
        runApp.visibleProperty().bind(configs.startable);
        runApp.managedProperty().bind(configs.startable);
        nextActions = new HBox(runTestsNow, runApp);
        nextActions.setAlignment(Pos.CENTER_LEFT);
        nextActions.getStyleClass().add("ade-next-actions");
        shown(nextActions, false);
        runNote.getStyleClass().add("ade-placeholder");
        runNote.setWrapText(true);
        runNote.setFocusTraversable(true); // reachable, so a screen reader reads why nothing ran
        runNote.setAccessibleRole(AccessibleRole.TEXT);
        shown(runNote, false);
        askButton.setText(tr("ade.ask.button"));
        askButton.getStyleClass().add("small");
        askButton.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(askButton, tr("ade.ask.test.tip"));
        askButton.setOnAction(e -> askAgent());
        shown(askButton, false);
        debugButton.setText(tr("ade.runTestPane.debug"));
        debugButton.getStyleClass().add("small");
        debugButton.setMinWidth(Region.USE_PREF_SIZE);
        CommandTips.name(debugButton, DEBUG_TEST, () -> tr("ade.runTestPane.debug.tip"));
        debugButton.setOnAction(e -> debugSelected());
        shown(debugButton, false);
        summary.getStyleClass().add("ade-run-summary");
        summary.setWrapText(true);
        summary.setFocusTraversable(true); // reachable, so a screen reader reads how the run went
        summary.setAccessibleRole(AccessibleRole.TEXT);
        task.getStyleClass().addAll("ade-placeholder", "ade-run-task");
        task.setWrapText(true);
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-run-list");
        list.setAccessibleText(tr("ade.runTestPane.list"));
        list.setCellFactory(v -> new Cell());
        list.getSelectionModel().selectedItemProperty().addListener((o, was, row) -> showDetail(row));
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && list.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.run(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(DEBUG_TEST, Icons.debug(), this::debugSelected),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent));
        RowMenus.onCopyKey(list, this::copySelected);
        detail.setEditable(false);
        detail.setWrapText(true);
        detail.setPrefRowCount(6);
        detail.getStyleClass().add("ade-run-detail");
        VBox.setVgrow(list, Priority.ALWAYS);
        root.getChildren()
                .addAll(
                        apps.view,
                        configs.view,
                        untested.view,
                        testsRow,
                        runNote,
                        summary,
                        nextActions,
                        task,
                        list,
                        detail,
                        UiZoom.spacing(new HBox(askButton, debugButton), 6));
        throttle.setOnFinished(e -> drawNow());
        enter();
    }

    @Override
    void leave() {
        apps.stop();
        configs.stop();
        untested.stop();
        throttle.stop();
        Runnable stop = unwatch;
        unwatch = null;
        if (stop != null) {
            stop.run();
        }
        ProjectServicesRegistry.Lease held = lease;
        lease = null;
        if (held != null) {
            held.close();
        }
    }

    @Override
    void enter() {
        Path f = folder;
        if (f != null) {
            ProjectServicesRegistry.Lease taken = host.lease(f);
            lease = taken;
            if (taken != null) {
                unwatch = taken.services().watchTests(this::refreshSoon);
            }
            showNote(host.ideWindowOn(f) ? tr("ade.runTestPane.ideNote") : "");
            apps.start(model, f);
            Path p = project;
            configs.start(p == null ? f : p, f);
            untested.start();
        } else {
            showNote("");
        }
        shown(apps.view, f != null);
        shown(testsRow, f != null);
        shown(runNote, false);
        drawNow();
    }

    /**
     * Draws the run again, at most once per {@link #THROTTLE}: a run of 1,000 tests was rebuilt and redrawn whole
     * every pulse while it went (ADE review 2026-12-10, T13). A change heard sooner is drawn when the interval ends,
     * from the run as it is then, so the last state of a run is never lost; {@link #enter} draws at once.
     */
    @Override
    void refresh() {
        long now = clock.getAsLong();
        long wait = lastDraw + THROTTLE.toNanos() - now;
        if (lastDraw != 0 && wait > 0) {
            if (throttle.getStatus() != Animation.Status.RUNNING) {
                throttle.setDuration(javafx.util.Duration.millis(Math.max(1.0, wait / 1e6)));
                throttle.playFromStart();
            }
            return;
        }
        drawNow();
    }

    /** Reads the run and draws it now. */
    private void drawNow() {
        throttle.stop();
        lastDraw = Math.max(1, clock.getAsLong());
        ProjectServicesRegistry.Lease held = lease;
        TestRunTracker runs = held == null ? null : held.services().testsIfBuilt();
        draw(runs == null ? null : runs.read(AdeRunTestPane::snapshot));
    }

    /** The run as rows, failures first; under the runs' lock, so quick. */
    static Snapshot snapshot(TestRun run) {
        List<Row> rows = new ArrayList<>();
        collect(run.root(), rows);
        rows.sort(Comparator.comparingInt(r -> order(r.status())));
        int total = rows.size();
        com.editora.build.BuildTool buildTool = run.tool();
        String tool = buildTool == null ? "" : buildTool.displayName();
        String args = String.join(" ", run.taskArgs());
        return new Snapshot(
                tool.isEmpty() ? args : tool + " · " + args,
                run.isRunning(),
                run.exitCode(),
                run.counts(),
                List.copyOf(ListCap.head(rows, MAX_ROWS)),
                total);
    }

    private static void collect(TestNode node, List<Row> out) {
        if (node.kind() == TestNodeKind.TEST || (node.isLeaf() && node.kind() != TestNodeKind.ROOT)) {
            String cls = node.className();
            String method = node.methodName();
            String display = node.displayName();
            String id = node.id();
            String name = display != null ? display : id == null ? "?" : id;
            if (cls != null && !cls.isBlank() && method != null) {
                name = simpleName(cls) + "." + method;
            }
            out.add(new Row(
                    name,
                    node.status(),
                    node.durationMs(),
                    node.failureMessage(),
                    node.stackTrace(),
                    node.sourceFileHint(),
                    node.sourceLineHint()));
            return;
        }
        for (TestNode child : node.children()) {
            collect(child, out);
        }
    }

    private static String simpleName(String cls) {
        int dot = cls.lastIndexOf('.');
        return dot < 0 ? cls : cls.substring(dot + 1);
    }

    /** Failures first, then what still runs, then passes and skips. */
    private static int order(TestStatus status) {
        return switch (status) {
            case ERROR, FAILED -> 0;
            case RUNNING -> 1;
            case PASSED -> 2;
            case SKIPPED -> 3;
        };
    }

    @Override
    public ObservableBooleanValue busy() {
        return running;
    }

    private void draw(@Nullable Snapshot run) {
        if (run != null && run.equals(shown)) {
            return; // nothing changed since the last draw
        }
        draws++;
        shown = run;
        running.set(run != null && run.running());
        shown(list, run != null); // no run: the summary's one line, no empty list under it (V9)
        // No run yet: the next actions, Run Tests and Run App, in place of the heading's small Run Tests (P7).
        shown(nextActions, run == null && folder != null);
        shown(runTests, run != null);
        summary.getStyleClass().removeAll("ade-run-running", "ade-run-passed", "ade-run-failed", "ade-run-none");
        if (run == null) {
            summary.getStyleClass().add("ade-run-none"); // plain text, not a run's bold result line (re-check F5)
            summary.setText(folder == null ? emptyText() : tr("ade.runTestPane.none"));
            summary.setAccessibleText(summary.getText());
            task.setText("");
            task.setVisible(false);
            list.getItems().clear();
            placeholder.setText(""); // no run yet: the summary says so; "reported no tests" is a run's (M6 smoke S10)
            showDetail(null);
            return;
        }
        TestCounts c = run.counts();
        int failed = c.failed() + c.errored();
        String state;
        String glyph;
        String style;
        if (run.running()) {
            state = tr("ade.runTestPane.state.running");
            glyph = "◐";
            style = "ade-run-running";
        } else if (failed > 0 || run.exitCode() != 0) {
            state = tr("ade.runTestPane.state.failed");
            glyph = "✖";
            style = "ade-run-failed";
        } else {
            state = tr("ade.runTestPane.state.passed");
            glyph = "✔";
            style = "ade-run-passed";
        }
        String counts = tr("ade.runTestPane.counts", c.passed(), failed, c.skipped());
        // Patterns, not glued in code, so a language can put the parts in its own order (W15).
        String said = tr("ade.runTestPane.summary", state, counts);
        if (!run.running() && failed == 0 && run.exitCode() != 0) {
            said = tr("ade.runTestPane.withExit", said, tr("ade.runTestPane.exit", run.exitCode()));
        }
        summary.setText(tr("ade.runTestPane.shown", glyph, said));
        summary.setAccessibleText(said);
        summary.getStyleClass().add(style);
        task.setText(run.task());
        task.setVisible(!run.task().isEmpty());
        Row selected = list.getSelectionModel().getSelectedItem();
        List<Row> rows = run.rows();
        if (!rows.equals(list.getItems())) {
            list.getItems().setAll(rows); // only the counts or the state changed: the rows stay as drawn
        }
        if (selected != null) {
            for (Row r : rows) {
                if (r.name().equals(selected.name())) {
                    list.getSelectionModel().select(r);
                    break;
                }
            }
        }
        placeholder.setText(tr(run.running() ? "ade.runTestPane.waiting" : "ade.runTestPane.noTests"));
        list.setAccessibleText(
                run.total() > rows.size()
                        ? tr("ade.runTestPane.listCapped", rows.size(), run.total())
                        : tr("ade.runTestPane.list"));
        showDetail(list.getSelectionModel().getSelectedItem());
    }

    private void showDetail(@Nullable Row row) {
        String text = row == null ? "" : detailText(row);
        detail.setText(text);
        detail.setVisible(!text.isEmpty());
        detail.setManaged(!text.isEmpty());
        detail.setAccessibleText(row == null ? "" : tr("ade.runTestPane.detail", row.name()));
        boolean failure = row != null && failed(row.status());
        shown(askButton, failure);
        Path f = folder;
        shown(debugButton, row != null && failure && f != null && sourceOf(row, f) != null);
    }

    /**
     * Debug on a test (docs/ade-debugger.md §2f): the selected test, else the first that failed, at its source's line,
     * in the IDE window that owns the folder's debugging or on the folder's own debugger; the Debug pane shows it. False
     * when there is no test with a source to debug. A start that is refused says why under the heading.
     */
    boolean debugSelected() {
        Path f = folder;
        if (f == null) {
            return false;
        }
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null) {
            row = list.getItems().stream()
                    .filter(r -> failed(r.status()))
                    .findFirst()
                    .orElse(null);
        }
        Path source = row == null ? null : sourceOf(row, f);
        if (row == null || source == null) {
            runNote.setText(tr("ade.runTestPane.debugNoSource"));
            shown(runNote, true);
            return false;
        }
        shown(runNote, false);
        host.debugTest(f, source, Math.max(1, row.line()), why -> {
            if (!f.equals(folder)) {
                return;
            }
            if (why != null) {
                runNote.setText(why);
                shown(runNote, true);
                return;
            }
            showDebug.run();
        });
        return true;
    }

    /** Sets what shows the Debug pane once a session is starting (the panes' own show). */
    void setShowDebug(Runnable show) {
        this.showDebug = show;
        configs.setOnDebugging(show);
    }

    private static boolean failed(TestStatus status) {
        return status == TestStatus.FAILED || status == TestStatus.ERROR;
    }

    /**
     * Ask the Agent (W24): the exception of the app output the keyboard is in (T9); else the selected test, else the
     * first that failed, with its message, its stack and where its source is; else the last exception of the app output
     * shown. Drafted in the session's composer. False when there is none of these.
     */
    @Override
    public boolean askAgent() {
        AdeRunLog inLog = apps.focusedLog();
        if (inLog != null) {
            return inLog.askAgent();
        }
        if (untested.focused()) {
            return untested.askAgent(); // T2: the keyboard is in Untested changes
        }
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null || !failed(row.status())) {
            row = list.getItems().stream()
                    .filter(r -> failed(r.status()))
                    .findFirst()
                    .orElse(null);
        }
        Path f = folder;
        if (row == null || f == null) {
            AdeRunLog shownLog = apps.log();
            return shownLog != null && shownLog.askAgent() || untested.askAgent();
        }
        Path source = sourceOf(row, f);
        String where = source == null ? null : relative(source) + (row.line() > 0 ? ":" + row.line() : "");
        ask.accept(AdeAskAgent.test(row.name(), where, row.message(), row.stack()));
        return true;
    }

    /**
     * Gives Untested changes (T2) the panes' watch, where a line shows (the Diff pane at its hunk) and where Ask the
     * Agent drafts; before the pane shows.
     */
    void setUntested(@Nullable AdeUntestedWatch watch, java.util.function.BiConsumer<Path, Integer> review) {
        untested.setWatch(watch);
        untested.setActions(review, prompt -> ask.accept(prompt));
        if (folder != null) {
            untested.start();
        }
    }

    /** The Untested changes section (tests). */
    AdeUntestedSection untested() {
        return untested;
    }

    /** The empty pane's Run Tests and Run App, while they show (tests). */
    List<Button> nextActions() {
        return nextActions.isManaged() ? List.of(runTestsNow, runApp) : List.of();
    }

    /**
     * Run Tests (W24): every test of the folder, through its windowless runs, off the FX thread (the run reads the
     * build files). The run shows here as it goes; a run that did not start says why under the heading.
     */
    void runTests() {
        Path f = folder;
        ProjectServicesRegistry.Lease held = lease;
        if (f == null || held == null) {
            return;
        }
        ProjectServices services = held.services();
        shown(runNote, false);
        host.io().execute(() -> {
            String why;
            try {
                why = services.tests().run(null, 0, false);
            } catch (RuntimeException e) {
                why = String.valueOf(e.getMessage());
            }
            String said = why;
            javafx.application.Platform.runLater(() -> {
                if (said != null && f.equals(folder)) {
                    runNote.setText(said);
                    shown(runNote, true);
                }
                refreshSoon(); // a run that started was heard; one built just now had no watcher yet
            });
        });
    }

    private static String detailText(Row row) {
        StringBuilder out = new StringBuilder();
        String message = row.message();
        String stack = row.stack();
        if (message != null && !message.isBlank()) {
            out.append(message.strip());
        }
        if (stack != null && !stack.isBlank()) {
            if (!out.isEmpty()) {
                out.append("\n\n");
            }
            out.append(stack.strip());
        }
        return out.toString();
    }

    @Override
    public void focus() {
        if (apps.focus()) {
            return; // the first app that runs
        }
        if (list.getItems().isEmpty()) {
            summary.requestFocus();
        } else {
            list.requestFocus();
            if (list.getSelectionModel().isEmpty()) {
                list.getSelectionModel().selectFirst();
            }
        }
    }

    @Override
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.TEST_RESULTS);
        }
    }

    /**
     * The source of the app output's line the keyboard is in (T9); else the selected test's source at its line when the
     * run named it, else the IDE's Test Results.
     */
    @Override
    void openSelected() {
        AdeRunLog inLog = apps.focusedLog();
        if (inLog != null) {
            inLog.openSelected();
            return;
        }
        Path f = folder;
        Row row = list.getSelectionModel().getSelectedItem();
        if (f != null && row != null) {
            Path source = sourceOf(row, f);
            if (source != null) {
                host.openInIde(f, source, Math.max(0, row.line()));
                return;
            }
        }
        openInIde();
    }

    static @Nullable Path sourceOf(Row row, Path folder) {
        String hint = row.source();
        if (hint == null || hint.isBlank()) {
            return null;
        }
        try {
            Path p = Path.of(hint);
            return (p.isAbsolute() ? p : folder.resolve(p)).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
    }

    @Override
    boolean copySelected() {
        AdeRunLog inLog = apps.focusedLog();
        if (inLog != null) {
            return inLog.copySelected();
        }
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null) {
            return false;
        }
        String head = tr("ade.runTestPane.row", statusWord(row.status()), row.name());
        String more = detailText(row);
        return RowMenus.copy(more.isEmpty() ? head : head + "\n" + more);
    }

    static String glyph(TestStatus status) {
        return switch (status) {
            case RUNNING -> "◐";
            case PASSED -> "✔";
            case FAILED, ERROR -> "✖";
            case SKIPPED -> "⊘";
        };
    }

    static String statusWord(TestStatus status) {
        return tr("ade.runTestPane.status." + status.name().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Follows {@code chat}, knowing its project too: the run configurations are the project's, run in the chat's folder
     * (its worktree, or the project).
     */
    @Override
    public void followChat(@Nullable Context chat) {
        com.editora.session.SessionRecord r = chat == null ? null : chat.record();
        Path next =
                r == null ? null : Path.of(r.projectFolder()).toAbsolutePath().normalize();
        boolean moved = !java.util.Objects.equals(next, project);
        project = next;
        Path f = chat == null ? null : chat.folder();
        TranscriptModel m = chat == null ? null : chat.transcript();
        if (moved && m == model && java.util.Objects.equals(f, folder) && f != null) {
            configs.start(next == null ? f : next, f); // the same folder of another project: its configurations
        }
        follow(m, f);
    }

    /**
     * Registers the Running section's commands: each acts on the app the keyboard is in, else the first one, in the Run
     * pane on screen ({@code shown}).
     */
    static void register(CommandRegistry registry, Supplier<@Nullable AdeRunTestPane> shown) {
        registry.register(Command.of(AdeConfigSection.START, () -> {
            AdeRunTestPane pane = shown.get();
            if (pane != null) {
                pane.configs.startConfig(pane.configs.target());
            }
        }));
        registry.register(Command.of(AdeConfigSection.DEBUG, () -> {
            AdeRunTestPane pane = shown.get();
            if (pane != null) {
                RunConfiguration target = pane.configs.target();
                pane.configs.debugConfig(
                        target != null && AdeConfigRuns.debuggable(target) ? target : pane.configs.firstDebuggable());
            }
        }));
        registry.register(Command.of(DEBUG_TEST, () -> {
            AdeRunTestPane pane = shown.get();
            if (pane != null) {
                pane.debugSelected();
            }
        }));
        registry.register(Command.of(AdeRunningSection.OPEN, () -> on(shown, s -> s.open(s.target()))));
        registry.register(Command.of(
                AdeRunningSection.OPEN_IN_BROWSER, () -> on(shown, s -> s.openInBrowser(s.target()))));
        registry.register(Command.of(AdeRunningSection.SHOW_LOG, () -> on(shown, s -> s.showLog(s.target()))));
        registry.register(Command.of(AdeRunningSection.RESTART, () -> on(shown, s -> s.restartApp(s.target()))));
        registry.register(Command.of(AdeRunningSection.STOP, () -> on(shown, s -> s.stopApp(s.target()))));
    }

    private static void on(Supplier<@Nullable AdeRunTestPane> shown, Consumer<AdeRunningSection> action) {
        AdeRunTestPane pane = shown.get();
        if (pane != null) {
            action.accept(pane.apps);
        }
    }

    /** Sets what shows a file of the folder at a line in the Files pane, for a frame of an app's output (T9). */
    void setViewFile(java.util.function.@Nullable BiConsumer<Path, Integer> viewFile) {
        apps.setViewFile(viewFile);
    }

    /** Sets what shows an address in the ADE's Preview pane, for the Running section's Open. */
    void setPreview(@Nullable Consumer<String> preview) {
        apps.setPreview(preview);
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The Running section. */
    AdeRunningSection apps() {
        return apps;
    }

    /** The run configurations section. */
    AdeConfigSection configs() {
        return configs;
    }

    String summaryText() {
        return summary.getText();
    }

    List<Row> rows() {
        return List.copyOf(list.getItems());
    }

    ListView<Row> list() {
        return list;
    }

    String detailText() {
        return detail.getText();
    }

    String noteText() {
        return note.getText();
    }

    /** Why Run Tests started nothing, or "" (tests). */
    String runNoteText() {
        return runNote.isVisible() ? runNote.getText() : "";
    }

    Button runTestsButton() {
        return runTests;
    }

    Button askButton() {
        return askButton;
    }

    /** Debug, under a failed test's detail (tests). */
    Button debugButton() {
        return debugButton;
    }

    /** Draws {@code run} as if the folder's runs had it (tests). */
    void drawForTest(Snapshot run) {
        draw(run);
    }

    /** What the empty list says (tests). */
    String placeholderText() {
        return placeholder.getText();
    }

    @Nullable
    Snapshot shown() {
        return shown;
    }

    /** How many times a run was drawn (tests). */
    int draws() {
        return draws;
    }

    /** Has the pane read the time from {@code next} (tests). */
    void clock(LongSupplier next) {
        clock = next;
    }

    /** Whether a draw waits for the throttle's interval to end (tests). */
    boolean drawWaiting() {
        return throttle.getStatus() == Animation.Status.RUNNING;
    }

    private static final class Cell extends ListCell<Row> {
        private final Label glyph = new Label();
        private final Label name = new Label();
        private final Label time = new Label();
        private final HBox box;

        Cell() {
            glyph.getStyleClass().add("ade-test-glyph");
            glyph.setMinWidth(Label.USE_PREF_SIZE);
            name.setMaxWidth(Double.MAX_VALUE);
            name.setMinWidth(0);
            HBox.setHgrow(name, Priority.ALWAYS);
            time.getStyleClass().add("ade-placeholder");
            time.setMinWidth(Label.USE_PREF_SIZE);
            box = UiZoom.spacing(new HBox(glyph, name, time), 6);
            box.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(@Nullable Row row, boolean empty) {
            super.updateItem(row, empty);
            getStyleClass().removeIf(s -> s.startsWith("ade-test-") && !s.equals("ade-test-glyph"));
            if (empty || row == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            glyph.setText(glyph(row.status()));
            name.setText(row.name());
            time.setText(row.durationMs() > 0 ? tr("ade.runTestPane.ms", row.durationMs()) : "");
            getStyleClass().add("ade-test-" + row.status().name().toLowerCase(java.util.Locale.ROOT));
            setText(null);
            setGraphic(box);
            setAccessibleText(tr("ade.runTestPane.row", statusWord(row.status()), row.name()));
        }
    }
}
