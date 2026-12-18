package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.config.RunConfiguration;
import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapModels;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.mcp.DebugCalls;
import com.editora.mcp.McpBridge;
import com.editora.project.DebugModel;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Debug pane (docs/ade-debugger.md §2e): the debug sessions of the folder the shown chat works in, which the
 * folder's own debugger runs ({@link FolderDebugger}) with no IDE window. The head names each session, who started it
 * and its state, with Continue, the steps and Stop; under it the paused stack, the selected frame's variables (read
 * when expanded), the console with an evaluate field, and the folder's breakpoints. A frame's Ask the Agent drafts
 * "look at this stop" with the stack and variables in the session's composer, never sending it.
 *
 * <p>With an IDE window on the folder, that window owns new starts (§2d): the pane then mirrors the window's session
 * (its state and top frame, with the controls forwarded to the window's commands), unless the ADE still runs a
 * session there.
 *
 * <p>Free when hidden: it reads the folder's debugger only if something built it ({@link
 * ProjectServices#debuggerIfBuilt}), takes no lease and builds nothing; on screen it hears every folder's debugger
 * ({@link FolderDebugger#watchEvery}) and redraws once per pulse. FX thread.
 */
final class AdeDebugPane extends AdeFolderPane {

    /** The breakpoints list's Remove (Delete), a pane command so the menu names its chord. */
    static final String REMOVE_BREAKPOINT = "ade.debugPane.removeBreakpoint";

    /** Most console lines drawn: the session keeps {@link DebugModel#CONSOLE_LINES}. */
    static final int CONSOLE_SHOWN = DebugModel.CONSOLE_LINES;

    /** Frames the stack lists, and that Ask the Agent sends, as the agent's tools do. */
    static final int MAX_FRAMES = DebugCalls.MAX_FRAMES;

    private final Label status = new Label();
    private final FlowPane chips = new FlowPane();
    private final ToggleGroup chipGroup = new ToggleGroup();
    private final Button resume = new Button();
    private final Button stepOver = new Button();
    private final Button stepInto = new Button();
    private final Button stepOut = new Button();
    private final Button stop = new Button();
    private final HBox controls;
    private final ListView<DapModels.StackFrameInfo> frames = new ListView<>();
    private final TreeView<VariableRow> variables = new TreeView<>();
    private final TextArea console = new TextArea();
    private final TextField evaluate = new TextField();
    private final ListView<FolderBreakpoints.Line> breakpoints = new ListView<>();
    private final Label breakpointsEmpty = new Label();
    private final Button askButton = new Button();
    private final VBox body;

    /** The session the pane shows; null for none. Kept by identity while it lives. */
    private @Nullable DebugModel shown;

    /** The stop the variables tree was read at, so a redraw within one stop keeps what the user expanded. */
    private long treeStop = -1;

    private int treeFrame = -1;
    private @Nullable Runnable unwatch;

    /** The empty pane's next actions (§2e): Debug Tests, and Debug App when a configuration can be debugged. */
    private final HBox nextActions;

    private final Button debugTests = new Button();
    private final Button debugApp = new Button();

    /** Apply Code Changes, while the shown Java session has edits it did not take ({@code MANUAL}, §2h). */
    private final Button applyCode = new Button();

    /** Why the last Debug Tests or Debug App did not start, until the next draw that has a session. */
    private final Label startNote = new Label();

    /** The project the shown chat belongs to (its folder may be a worktree of it); null: the folder itself. */
    private @Nullable Path project;

    /** The configuration Debug App debugs, read off the FX thread on entering a folder; null: none. */
    private @Nullable RunConfiguration appConfig;

    /** Bumped on each enter and leave: a read of configurations for an older folder is dropped. */
    private long generation;

    /** What the window's session looks like when the IDE window on the folder owns debugging (§2d), else null. */
    private McpBridge.@Nullable DebugState mirrored;

    AdeDebugPane(AdePaneHost host) {
        super(host, tr("ade.debugPane.openTip"));
        status.getStyleClass().add("ade-debug-status");
        status.setWrapText(true);
        status.setFocusTraversable(true);
        status.setAccessibleRole(AccessibleRole.TEXT);
        chips.setHgap(4);
        chips.setVgap(4);
        chips.getStyleClass().add("ade-debug-chips");
        control(resume, "ade.debugPane.continue", this::resume);
        control(stepOver, "ade.debugPane.stepOver", this::stepOver);
        control(stepInto, "ade.debugPane.stepInto", this::stepInto);
        control(stepOut, "ade.debugPane.stepOut", this::stepOut);
        control(stop, "ade.debugPane.stop", this::stopSession);
        controls = UiZoom.spacing(new HBox(resume, stepOver, stepInto, stepOut, stop), 4);
        controls.setAlignment(Pos.CENTER_LEFT);

        frames.getStyleClass().add("ade-debug-frames");
        frames.setAccessibleText(tr("ade.debugPane.frames"));
        frames.setCellFactory(v -> new FrameCell(this));
        frames.setPrefHeight(140);
        frames.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> {
            DebugModel m = shown;
            if (f != null && m != null && f.id() != m.selectedFrame()) {
                m.selectFrame(f.id());
            }
        });
        frames.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && frames.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        frames.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        RowMenus.install(
                frames,
                () -> frames.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.debug(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent));
        RowMenus.onCopyKey(frames, this::copySelected);

        variables.setShowRoot(false);
        variables.setRoot(new TreeItem<>());
        variables.getStyleClass().add("ade-debug-variables");
        variables.setAccessibleText(tr("ade.debugPane.variables"));
        variables.setCellFactory(v -> new VariableCell());
        variables.setPrefHeight(180);
        RowMenus.install(
                variables,
                () -> variableText() != null,
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyVariable));
        RowMenus.onCopyKey(variables, this::copyVariable);

        console.setEditable(false);
        console.setWrapText(true);
        console.getStyleClass().add("ade-debug-console");
        console.setAccessibleText(tr("ade.debugPane.console"));
        console.setPrefRowCount(6);
        evaluate.setPromptText(tr("ade.debugPane.evaluatePrompt"));
        evaluate.setAccessibleText(tr("ade.debugPane.evaluatePrompt"));
        evaluate.getStyleClass().add("ade-debug-evaluate");
        evaluate.setOnAction(e -> evaluateTyped());

        breakpoints.getStyleClass().add("ade-debug-breakpoints");
        breakpoints.setAccessibleText(tr("ade.debugPane.breakpoints"));
        breakpoints.setCellFactory(v -> new BreakpointCell(this));
        breakpoints.setPrefHeight(100);
        breakpointsEmpty.getStyleClass().add("ade-placeholder");
        breakpointsEmpty.setWrapText(true);
        breakpointsEmpty.setText(tr("ade.debugPane.noBreakpoints"));
        breakpoints.setPlaceholder(breakpointsEmpty);
        RowMenus.install(
                breakpoints,
                () -> breakpoints.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.debug(), this::openBreakpoint),
                RowMenus.row(REMOVE_BREAKPOINT, Icons.remove(), this::removeBreakpoint));
        breakpoints.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                removeBreakpoint();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                openBreakpoint();
                e.consume();
            }
        });

        askButton.setText(tr("ade.ask.button"));
        askButton.getStyleClass().add("small");
        askButton.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(askButton, tr("ade.ask.stop.tip"));
        askButton.setOnAction(e -> askAgent());

        debugTests.setText(tr("ade.debugPane.debugTests"));
        debugTests.getStyleClass().add("accent");
        debugTests.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(debugTests, tr("ade.debugPane.debugTests.tip"));
        debugTests.setOnAction(e -> debugTests());
        debugApp.setText(tr("ade.debugPane.debugApp"));
        debugApp.setMinWidth(Region.USE_PREF_SIZE);
        debugApp.setOnAction(e -> debugApp());
        shown(debugApp, false);
        nextActions = UiZoom.spacing(new HBox(debugTests, debugApp), 6);
        nextActions.setAlignment(Pos.CENTER_LEFT);
        nextActions.getStyleClass().add("ade-next-actions");
        startNote.getStyleClass().add("ade-placeholder");
        startNote.setWrapText(true);
        startNote.setFocusTraversable(true);
        startNote.setAccessibleRole(AccessibleRole.TEXT);
        shown(startNote, false);
        applyCode.setText(tr("ade.debugPane.applyCode"));
        applyCode.getStyleClass().add("small");
        applyCode.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(applyCode, tr("ade.debugPane.applyCode.tip"));
        applyCode.setOnAction(e -> applyCodeChanges());
        shown(applyCode, false);
        controls.getChildren().add(applyCode);

        VBox stackBox = UiZoom.spacing(new VBox(frames, askButton), 4);
        body = UiZoom.spacing(
                new VBox(
                        section("ade.debugPane.stack", stackBox),
                        section("ade.debugPane.variables", variables),
                        section("ade.debugPane.console", UiZoom.spacing(new VBox(console, evaluate), 4))),
                6);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren()
                .addAll(
                        chips,
                        status,
                        nextActions,
                        startNote,
                        controls,
                        body,
                        section("ade.debugPane.breakpoints", breakpoints));
        enter();
    }

    private static TitledPane section(String key, javafx.scene.Node content) {
        TitledPane pane = new TitledPane(tr(key), content);
        pane.setAnimated(false);
        pane.getStyleClass().add("ade-debug-section");
        return pane;
    }

    private static void control(Button b, String key, Runnable action) {
        b.setText(tr(key));
        b.getStyleClass().add("small");
        b.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(b, tr(key + ".tip"));
        b.setOnAction(e -> action.run());
    }

    // --- following a folder ----------------------------------------------------------------------------------------

    @Override
    void leave() {
        Runnable stopWatching = unwatch;
        unwatch = null;
        if (stopWatching != null) {
            stopWatching.run();
        }
        generation++;
        view(null);
        mirrored = null;
        appConfig = null;
        treeStop = -1;
        treeFrame = -1;
    }

    /**
     * Shows {@code next} (null: none): a paused session the pane shows is looked at, so the forgotten-session rule
     * leaves it be (§2b of decision 8, {@link DebugModel#view}).
     */
    private void view(@Nullable DebugModel next) {
        DebugModel was = shown;
        if (was == next) {
            return;
        }
        if (was != null) {
            was.view(false);
        }
        if (next != null) {
            next.view(true);
        }
        shown = next;
    }

    /**
     * Follows {@code chat}, knowing its project too: Debug App debugs the project's configurations in the chat's folder
     * (its worktree, or the project), as the Run pane starts them.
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
            readConfigs(); // the same folder of another project: its configurations
        }
        follow(m, f);
    }

    /** Reads which configuration Debug App debugs, off the FX thread. */
    private void readConfigs() {
        Path f = folder;
        if (f == null) {
            return;
        }
        Path p = project == null ? f : project;
        long gen = generation;
        try {
            host.io().execute(() -> {
                RunConfiguration found;
                try {
                    List<RunConfiguration> saved = host.runConfigurations(p);
                    found = AdeConfigSection.firstDebuggable(saved);
                    if (saved.isEmpty()) {
                        // None saved: the Python run the project's files name, as the Run pane offers it.
                        AdeConfigRuns.Found run = host.projectRun(f);
                        found = run != null && AdeConfigSection.foundDebugs(run.config()) ? run.config() : null;
                    }
                } catch (RuntimeException e) {
                    found = null;
                }
                RunConfiguration result = found;
                Platform.runLater(() -> {
                    if (gen == generation) {
                        appConfig = result;
                        drawStatus();
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            // the window is closing
        }
    }

    /** Debug Tests (§2e): the folder's tests under the debugger, as Run Tests runs them. False with no folder. */
    boolean debugTests() {
        Path f = folder;
        if (f == null) {
            return false;
        }
        shown(startNote, false);
        host.debugTests(f, this::started);
        return true;
    }

    /** Debug App (§2e): the first configuration that can be debugged. False when there is none. */
    boolean debugApp() {
        Path f = folder;
        RunConfiguration cfg = appConfig;
        if (f == null || cfg == null) {
            return false;
        }
        shown(startNote, false);
        host.debugConfiguration(cfg, project == null ? f : project, f, this::started);
        return true;
    }

    /** A start the pane asked for answered: why it did not start, or nothing (the session shows once it does). */
    private void started(@Nullable String why) {
        if (why != null) {
            startNote.setText(why);
            shown(startNote, true);
        }
        refresh();
    }

    /** Apply Code Changes (§2h, {@code MANUAL}): the shown session takes the agent's and your saved Java edits. */
    boolean applyCodeChanges() {
        DebugModel m = shown;
        return m != null && m.applyCodeChanges();
    }

    @Override
    void enter() {
        if (folder != null) {
            unwatch = FolderDebugger.watchEvery(d -> {
                Path f = folder;
                if (f != null && d.root().equals(f)) {
                    refreshSoon();
                }
            });
        }
        refresh();
        readConfigs();
    }

    /** The folder's debugger, if something built it: the pane never builds one (§3a). */
    private @Nullable FolderDebugger debugger() {
        Path f = folder;
        ProjectServices live = f == null ? null : host.liveServices(f);
        return live == null ? null : live.debuggerIfBuilt();
    }

    /** The folder's live sessions, newest first. */
    List<DebugModel> sessions() {
        FolderDebugger d = debugger();
        if (d == null) {
            return List.of();
        }
        List<DebugModel> out = new ArrayList<>(d.sessions());
        java.util.Collections.reverse(out);
        return out;
    }

    @Override
    void refresh() {
        List<DebugModel> live = sessions();
        DebugModel pick = shown != null && live.contains(shown) ? shown : live.isEmpty() ? null : live.get(0);
        view(pick);
        Path f = folder;
        mirrored = pick == null && f != null && host.ideWindowOn(f) ? host.windowDebugState(f) : null;
        drawChips(live);
        drawStatus();
        drawStop();
        drawConsole();
        drawBreakpoints();
    }

    /** Called by the rail and tests: the pane shows {@code model}, one of the folder's sessions. */
    void show(DebugModel model) {
        view(model);
        refresh();
    }

    private void drawChips(List<DebugModel> live) {
        chips.getChildren().clear();
        chipGroup.getToggles().clear();
        shown(chips, live.size() > 1);
        if (live.size() < 2) {
            return;
        }
        for (DebugModel m : live) {
            ToggleButton chip = new ToggleButton(m.label());
            chip.getStyleClass().addAll("small", "ade-debug-chip");
            chip.setToggleGroup(chipGroup);
            chip.setSelected(m == shown);
            chip.setOnAction(e -> show(m));
            chips.getChildren().add(chip);
        }
    }

    private void drawStatus() {
        DebugModel m = shown;
        McpBridge.DebugState window = mirrored;
        String text;
        if (folder == null) {
            text = emptyText();
        } else if (m != null) {
            text = tr(
                    "ade.debugPane.session",
                    m.label(),
                    tr(FolderDebugger.USER.equals(m.starter()) ? "ade.debugPane.byYou" : "ade.debugPane.byAgent"),
                    stateWord(m.state()));
        } else if (window != null && !"INACTIVE".equals(window.state())) {
            String top = topFrame(window);
            text = top.isEmpty()
                    ? tr("ade.debugPane.inIde", stateWord(window.state()))
                    : tr("ade.debugPane.inIdeAt", stateWord(window.state()), top);
        } else {
            Path f = folder;
            text = f != null && host.ideWindowOn(f) ? tr("ade.debugPane.idleIde") : tr("ade.debugPane.idle");
        }
        status.setText(text);
        status.setAccessibleText(text);
        String state = m != null ? m.state() : window != null ? window.state() : "INACTIVE";
        boolean any = m != null || (window != null && !"INACTIVE".equals(window.state()));
        boolean paused = "SUSPENDED".equals(state);
        shown(controls, any);
        shown(nextActions, folder != null && !any);
        if (any) {
            shown(startNote, false);
        }
        RunConfiguration app = appConfig;
        shown(debugApp, app != null);
        if (app != null) {
            ControlNames.tip(debugApp, tr("ade.debugPane.debugApp.tip", app.name()));
        }
        shown(applyCode, m != null && m.codeChangesWaiting());
        resume.setDisable(!paused);
        stepOver.setDisable(!paused);
        stepInto.setDisable(!paused);
        stepOut.setDisable(!paused);
        stop.setDisable(!any);
        shown(body, m != null);
    }

    /** "paused", "running"…, as the pane says a state. */
    static String stateWord(String state) {
        return switch (state) {
            case "SUSPENDED" -> tr("ade.debugPane.state.paused");
            case "RUNNING" -> tr("ade.debugPane.state.running");
            case DebugModel.STARTING -> tr("ade.debugPane.state.starting");
            default -> tr("ade.debugPane.state.ended");
        };
    }

    /** Why it paused, in words: "breakpoint", "step", "exception"… as the adapter named it, else the adapter's word. */
    static String reasonWord(String reason) {
        return switch (reason) {
            case "breakpoint", "function breakpoint", "data breakpoint", "instruction breakpoint" ->
                tr("ade.debugPane.reason.breakpoint");
            case "step" -> tr("ade.debugPane.reason.step");
            case "exception" -> tr("ade.debugPane.reason.exception");
            case "pause" -> tr("ade.debugPane.reason.pause");
            case "entry" -> tr("ade.debugPane.reason.entry");
            default -> reason.isBlank() ? tr("ade.debugPane.reason.pause") : reason;
        };
    }

    /** The top frame of a window's session as "name, file:line", or "" for none. */
    private String topFrame(McpBridge.DebugState s) {
        if (s.frames().isEmpty()) {
            return "";
        }
        McpBridge.Frame top = s.frames().get(0);
        String at = top.path().isEmpty() ? "" : relative(Path.of(top.path())) + ":" + top.line();
        return at.isEmpty() ? top.name() : top.name() + ", " + at;
    }

    private void drawStop() {
        DebugModel m = shown;
        List<DapModels.StackFrameInfo> now = m == null ? List.of() : m.frames();
        List<DapModels.StackFrameInfo> head = now.size() > MAX_FRAMES ? now.subList(0, MAX_FRAMES) : now;
        if (!head.equals(frames.getItems())) {
            frames.getItems().setAll(head);
        }
        int selected = m == null ? -1 : m.selectedFrame();
        for (int i = 0; i < frames.getItems().size(); i++) {
            if (frames.getItems().get(i).id() == selected) {
                if (frames.getSelectionModel().getSelectedIndex() != i) {
                    frames.getSelectionModel().select(i);
                }
                break;
            }
        }
        shown(askButton, !head.isEmpty());
        long stop = m == null ? -1 : m.stopStamp();
        if (m == null || head.isEmpty()) {
            variables.getRoot().getChildren().clear();
            treeStop = -1;
            treeFrame = -1;
        } else if (stop != treeStop || selected != treeFrame) {
            treeStop = stop;
            treeFrame = selected;
            TreeItem<VariableRow> rootItem = new TreeItem<>();
            variables.setRoot(rootItem);
            m.scopes(scopes -> {
                for (DapModels.ScopeInfo s : scopes) {
                    TreeItem<VariableRow> item =
                            new TreeItem<>(new VariableRow(s.name(), "", "", s.variablesReference()));
                    lazy(m, item, s.variablesReference(), !s.expensive());
                    rootItem.getChildren().add(item);
                }
            });
        }
    }

    /** Reads {@code item}'s children when it is first expanded ({@code open}: expand it now). */
    private void lazy(DebugModel m, TreeItem<VariableRow> item, int ref, boolean open) {
        if (ref <= 0) {
            return;
        }
        item.getChildren().add(new TreeItem<>(VariableRow.LOADING));
        boolean[] read = new boolean[1];
        item.expandedProperty().addListener((o, was, now) -> {
            if (now && !read[0]) {
                read[0] = true;
                m.children(ref, vars -> {
                    List<TreeItem<VariableRow>> kids = new ArrayList<>();
                    for (DapModels.VariableInfo v : vars) {
                        TreeItem<VariableRow> kid = new TreeItem<>(new VariableRow(
                                v.name(), Objects.toString(v.value(), ""), Objects.toString(v.type(), ""), 0));
                        lazy(m, kid, v.variablesReference(), false);
                        kids.add(kid);
                    }
                    item.getChildren().setAll(kids);
                });
            }
        });
        item.setExpanded(open);
    }

    private void drawConsole() {
        DebugModel m = shown;
        List<String> lines = new ArrayList<>(m == null ? List.of() : m.console());
        if (m != null) {
            lines.addAll(evaluations.getOrDefault(m, List.of()));
        }
        String text = String.join(
                "\n", lines.size() > CONSOLE_SHOWN ? lines.subList(lines.size() - CONSOLE_SHOWN, lines.size()) : lines);
        if (!text.equals(console.getText())) {
            console.setText(text);
            console.positionCaret(text.length());
        }
        evaluate.setDisable(m == null || !"SUSPENDED".equals(m.state()));
    }

    private void drawBreakpoints() {
        FolderDebugger d = debugger();
        List<FolderBreakpoints.Line> lines =
                d == null ? List.of() : d.breakpoints().list(null);
        if (!lines.equals(breakpoints.getItems())) {
            breakpoints.getItems().setAll(lines);
        }
    }

    /** What the adapter said of a breakpoint's line in the shown session: verified, failed with why, or not yet. */
    DapModels.@Nullable BreakpointStatus statusOf(FolderBreakpoints.Line line) {
        DebugModel m = shown;
        if (m == null) {
            return null;
        }
        for (DapModels.BreakpointStatus s : m.breakpointStatuses().getOrDefault(line.file(), List.of())) {
            if (s.line() == line.line() - 1) {
                return s;
            }
        }
        return null;
    }

    // --- controls
    // -----------------------------------------------------------------------------------------------------

    /** Continue (F9 in the IntelliJ keymap): the shown session runs on; the window's when it owns the folder. */
    boolean resume() {
        return act("continue", DebugModel::resume);
    }

    boolean stepOver() {
        return act("over", DebugModel::stepOver);
    }

    boolean stepInto() {
        return act("into", DebugModel::stepInto);
    }

    boolean stepOut() {
        return act("out", DebugModel::stepOut);
    }

    boolean stopSession() {
        return act("stop", m -> {
            m.stop();
            return true;
        });
    }

    /**
     * Acts on the shown session, which the user then owns (§3c: it outlives its agent), or forwards {@code action} to
     * the IDE window's session the pane mirrors. False when there is none, or it is not paused for a step.
     */
    private boolean act(String action, java.util.function.Predicate<DebugModel> onModel) {
        DebugModel m = shown;
        if (m != null) {
            m.takeOver();
            boolean took = onModel.test(m);
            refreshSoon();
            return took;
        }
        Path f = folder;
        if (mirrored != null && f != null) {
            boolean took = host.windowDebugControl(f, action);
            refreshSoon();
            return took;
        }
        return false;
    }

    /** Whether the shown chat's folder has a paused session: the step keys act only then, never taking the composer's. */
    boolean paused() {
        DebugModel m = shown;
        if (m != null) {
            return "SUSPENDED".equals(m.state());
        }
        McpBridge.DebugState w = mirrored;
        return w != null && "SUSPENDED".equals(w.state());
    }

    private void evaluateTyped() {
        DebugModel m = shown;
        String expression = evaluate.getText().strip();
        if (m == null || expression.isEmpty()) {
            return;
        }
        m.takeOver();
        evaluate.clear();
        m.evaluate(
                expression,
                (ConsoleEvaluation e) -> appendConsole(m, "> " + expression + "\n" + e.text()),
                why -> appendConsole(m, "> " + expression + "\n" + why));
    }

    /** Evaluations the pane ran, shown under the session's own console lines. */
    private final Map<DebugModel, List<String>> evaluations = new LinkedHashMap<>();

    private void appendConsole(DebugModel m, String text) {
        List<String> mine = evaluations.computeIfAbsent(m, k -> new ArrayList<>());
        mine.add(text);
        while (mine.size() > CONSOLE_SHOWN) {
            mine.remove(0);
        }
        evaluations.keySet().removeIf(DebugModel::ended);
        drawConsole();
    }

    // --- rows -----------------------------------------------------------------------------------------------------

    @Override
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.DEBUG);
        }
    }

    /** The selected frame's file, at its line. */
    @Override
    void openSelected() {
        Path f = folder;
        DapModels.StackFrameInfo frame = frames.getSelectionModel().getSelectedItem();
        if (f != null && frame != null && frame.file() != null) {
            host.openInIde(f, frame.file(), frame.line() < 0 ? 0 : frame.line() + 1);
        }
    }

    @Override
    boolean copySelected() {
        DapModels.StackFrameInfo frame = frames.getSelectionModel().getSelectedItem();
        return frame != null && RowMenus.copy(frameText(frame));
    }

    /** The selected variable as "name = value", or null with none (or the loading row) selected. */
    @Nullable
    String variableText() {
        TreeItem<VariableRow> item = variables.getSelectionModel().getSelectedItem();
        VariableRow row = item == null ? null : item.getValue();
        if (row == null || row == VariableRow.LOADING || row.name().isEmpty()) {
            return null;
        }
        return row.value().isEmpty() ? row.name() : row.name() + " = " + row.value();
    }

    private boolean copyVariable() {
        String text = variableText();
        return text != null && RowMenus.copy(text);
    }

    private void openBreakpoint() {
        Path f = folder;
        FolderBreakpoints.Line line = breakpoints.getSelectionModel().getSelectedItem();
        if (f != null && line != null) {
            host.openInIde(f, line.file(), line.line());
        }
    }

    void removeBreakpoint() {
        FolderDebugger d = debugger();
        FolderBreakpoints.Line line = breakpoints.getSelectionModel().getSelectedItem();
        if (d != null && line != null) {
            d.breakpoints().remove(line.file(), line.line());
            refreshSoon();
        }
    }

    /** A variable row in words: "name", "name = value" or "name: type = value". Pure. */
    static String rowText(VariableRow row) {
        return row.value().isEmpty() && row.type().isEmpty()
                ? row.name()
                : row.type().isEmpty()
                        ? row.name() + " = " + row.value()
                        : row.name() + ": " + row.type() + " = " + row.value();
    }

    /** A breakpoint row in words: "src/A.java:12", whether it is off, its condition, and what the shown session said. */
    String breakpointText(FolderBreakpoints.Line line) {
        DapModels.BreakpointStatus s = statusOf(line);
        String where = relative(line.file()) + ":" + line.line();
        String state = s == null
                ? ""
                : s.verified()
                        ? tr("ade.debugPane.bpVerified")
                        : s.failed() && !s.message().isBlank()
                                ? tr("ade.debugPane.bpFailed", s.message())
                                : tr("ade.debugPane.bpPending");
        return where
                + (line.enabled() ? "" : " " + tr("ade.debugPane.bpDisabled"))
                + (line.condition().isBlank() ? "" : " " + tr("ade.debugPane.bpWhen", line.condition()))
                + (state.isEmpty() ? "" : " — " + state);
    }

    /** "name, src/A.java:12", a frame in words. */
    String frameText(DapModels.StackFrameInfo frame) {
        Path file = frame.file();
        if (file == null) {
            return frame.name();
        }
        return tr(
                "ade.debugPane.frame",
                frame.name(),
                relative(file) + (frame.line() < 0 ? "" : ":" + (frame.line() + 1)));
    }

    /**
     * Ask the Agent (W24, §2e): "look at this stop", with the stack (paths relative to the folder), the selected
     * frame's variables and the exception, drafted in the session's composer. False with no stop.
     */
    @Override
    public boolean askAgent() {
        DebugModel m = shown;
        if (m == null || m.frames().isEmpty()) {
            return false;
        }
        ask.accept(AdeAskAgent.stop(stopText(m)));
        return true;
    }

    /** The stop as the agent's debug tools describe it, with the exception when it stopped on one. */
    String stopText(DebugModel m) {
        String described = DebugCalls.describe(m.snapshot(DebugCalls.MAX_VARIABLES), new DebugCalls.Caller() {
            @Override
            public boolean stopped() {
                return false;
            }

            @Override
            public String relative(String path) {
                return AdeDebugPane.this.relative(Path.of(path));
            }

            @Override
            public String testRun(McpBridge.TestSummary run) {
                return "";
            }
        });
        DapModels.ExceptionInfo e = m.exception();
        if (e != null && !e.type().isBlank()) {
            described += "\n\nException: " + e.type() + (e.message().isBlank() ? "" : ": " + e.message());
        }
        return described;
    }

    @Override
    public void focus() {
        if (frames.getItems().isEmpty()) {
            status.requestFocus();
        } else {
            frames.requestFocus();
        }
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    String statusText() {
        return status.getText();
    }

    @Nullable
    DebugModel shownSession() {
        return shown;
    }

    ListView<DapModels.StackFrameInfo> frames() {
        return frames;
    }

    TreeView<VariableRow> variables() {
        return variables;
    }

    ListView<FolderBreakpoints.Line> breakpoints() {
        return breakpoints;
    }

    String consoleText() {
        return console.getText();
    }

    TextField evaluateField() {
        return evaluate;
    }

    Button resumeButton() {
        return resume;
    }

    Button stopButton() {
        return stop;
    }

    boolean controlsShown() {
        return controls.isVisible();
    }

    /** Debug Tests and Debug App, while nothing is debugged (tests). */
    boolean nextActionsShown() {
        return nextActions.isVisible();
    }

    /** Debug App (tests). */
    Button debugAppButton() {
        return debugApp;
    }

    /** Apply Code Changes (tests). */
    Button applyCodeButton() {
        return applyCode;
    }

    /** Why the last Debug Tests or Debug App did not start, or "" (tests). */
    String startNoteText() {
        return startNote.isVisible() ? startNote.getText() : "";
    }

    List<String> chipLabels() {
        return chips.getChildren().stream()
                .map(n -> ((ToggleButton) n).getText())
                .toList();
    }

    /** A row of the variables tree: a scope ({@code ref} &gt; 0 and no value) or a variable. */
    record VariableRow(String name, String value, String type, int ref) {
        static final VariableRow LOADING = new VariableRow("…", "", "", 0);
    }

    private static final class VariableCell extends javafx.scene.control.TreeCell<VariableRow> {
        @Override
        protected void updateItem(@Nullable VariableRow row, boolean empty) {
            super.updateItem(row, empty);
            if (empty || row == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String text = rowText(row);
            setText(text);
            setAccessibleText(text);
        }
    }

    private static final class FrameCell extends ListCell<DapModels.StackFrameInfo> {
        private final AdeDebugPane pane;

        FrameCell(AdeDebugPane pane) {
            this.pane = pane;
        }

        @Override
        protected void updateItem(DapModels.@Nullable StackFrameInfo frame, boolean empty) {
            super.updateItem(frame, empty);
            if (empty || frame == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String text = pane.frameText(frame);
            setText(text);
            setAccessibleText(text);
        }
    }

    private static final class BreakpointCell extends ListCell<FolderBreakpoints.Line> {
        private final AdeDebugPane pane;

        BreakpointCell(AdeDebugPane pane) {
            this.pane = pane;
        }

        @Override
        protected void updateItem(FolderBreakpoints.@Nullable Line line, boolean empty) {
            super.updateItem(line, empty);
            if (empty || line == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String text = pane.breakpointText(line);
            setText(text);
            setAccessibleText(text);
        }
    }
}
