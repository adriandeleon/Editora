package com.editora.ui;

import java.lang.ref.WeakReference;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import javafx.util.StringConverter;

import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.dap.AutoExpressions;
import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.DebugLanguages;
import com.editora.dap.NumberViews;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.run.AnsiText;
import com.editora.run.StackTraceLinks;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "Debug" tool window, styled after IntelliJ's debugger: an icon-only grouped control toolbar
 * (resume / pause / stop / restart | step over / into / out / run to cursor), a thread selector over the
 * suspended thread's call stack (rich {@code name:line, File} cells), a lazily-expanding variables tree
 * with type-colored values, and an always-visible console that streams the debuggee's output and doubles
 * as an evaluate REPL. A {@link ToolWindowContent} modeled on {@link RunPanel}; the controller drives it
 * on the FX thread and handles actions via {@link Actions}.
 */
public final class DebugPanel extends VBox implements ToolWindowContent {

    private static final int MAX_CONSOLE_CHARS = 200_000;

    // --- The exception breakpoints (B10): Caught / Uncaught under one compact toolbar button ------------

    /**
     * Break on caught / uncaught exceptions, as checked items of one icon button: two text toggles took twice the
     * height of the icon buttons, outshone them when on, and read "Cau…" / "Uncau…" at 1000 px.
     */
    private final CheckMenuItem caughtToggle = new CheckMenuItem();

    private final CheckMenuItem uncaughtToggle = new CheckMenuItem();

    private final MenuButton exceptionsButton = new MenuButton();

    private static final PseudoClass EXCEPTIONS_ON = PseudoClass.getPseudoClass("on");

    private MenuButton exceptionsButton() {
        caughtToggle.setText(DebugPanelText.bareTitle(tr("command.debug.exceptions.caught")));
        uncaughtToggle.setText(DebugPanelText.bareTitle(tr("command.debug.exceptions.uncaught")));
        // The coordinator owns the state and writes it back through setExceptionToggles.
        caughtToggle.setOnAction(e -> actions.toggleExceptions(true));
        uncaughtToggle.setOnAction(e -> actions.toggleExceptions(false));
        MenuChords.tag(caughtToggle, "debug.exceptions.caught");
        MenuChords.tag(uncaughtToggle, "debug.exceptions.uncaught");
        exceptionsButton.getItems().setAll(caughtToggle, uncaughtToggle);
        exceptionsButton.setGraphic(Icons.warning());
        exceptionsButton.getStyleClass().addAll("flat", "debug-toolbar-button", "debug-exceptions");
        exceptionsButton.setFocusTraversable(false);
        showExceptionState(); // names the button: what it is and which exceptions stop the program now
        return exceptionsButton;
    }

    /** Shows whether exception breakpoints stop on caught and on uncaught exceptions. */
    public void setExceptionToggles(boolean caught, boolean uncaught) {
        caughtToggle.setSelected(caught);
        uncaughtToggle.setSelected(uncaught);
        showExceptionState();
    }

    private void showExceptionState() {
        boolean caught = caughtToggle.isSelected();
        boolean uncaught = uncaughtToggle.isSelected();
        String tip = DebugPanelText.exceptionsTip(caught, uncaught);
        if (!tip.equals(exceptionsButton.getAccessibleText())) {
            Icons.name(exceptionsButton, tip); // one string: a screen reader says the state the tooltip shows
        }
        exceptionsButton.pseudoClassStateChanged(EXCEPTIONS_ON, caught || uncaught);
    }

    /** Callbacks into the controller / {@link DapManager}. */
    public interface Actions {
        /** Start a debug session when idle, or continue when suspended (the green play button). */
        void start();

        /** Whether a variable's memory can be shown: the session's adapter reads memory. */
        default boolean canViewMemory() {
            return false;
        }

        /** A variable's View Memory: the Memory view at {@code expression}'s value. */
        default void viewMemory(String expression) {}

        /** The call stack's context menu for {@code frame} of {@code frames} (Restart Frame); empty: no menu. */
        default List<MenuItem> stackMenuItems(DapModels.StackFrameInfo frame, List<DapModels.StackFrameInfo> frames) {
            return List.of();
        }

        /** Pause a running program (DAP pause). */
        void pause();

        void stepOver();

        void stepInto();

        void stepOut();

        /** Step Back, where the program can run backward (an adapter on rr, GDB recording). */
        default void stepBack() {}

        /** Reverse Continue: back to the previous breakpoint, or as far as the recording goes. */
        default void reverseContinue() {}

        /** Record Execution, in a GDB session: GDB records from here, so the program can go back over it. */
        default void toggleRecording() {}

        /** Resume and stop at the editor caret's line (temporary breakpoint). */
        void runToCursor();

        void stop();

        void restart();

        /** The user picked another thread in the dropdown: load its call stack. */
        void selectThread(int threadId);

        /** The program's threads, with which are suspended, for the Threads view (to {@code cb}, FX thread). */
        default void threadStatuses(Consumer<List<DapModels.ThreadStatus>> cb) {
            cb.accept(List.of());
        }

        /** Threads view → Pause Thread: suspends {@code threadId} alone. */
        default void pauseThread(int threadId) {}

        /** Threads view → Resume Thread: resumes {@code threadId} alone. */
        default void resumeThread(int threadId) {}

        /** Whether the session's adapter can end one thread ({@code supportsTerminateThreadsRequest}). */
        default boolean canTerminateThreads() {
            return false;
        }

        /** Threads view → Terminate Thread, once confirmed: ends {@code threadId} alone. */
        default void terminateThread(int threadId) {}

        /** Whether the session has data breakpoints on addresses: a data breakpoint stop is then not called a field's. */
        default boolean watchesAddresses() {
            return false;
        }

        /** Thread Dump (Threads view and call stack menus): every thread's stack, in the Thread Dump window. */
        default void threadDump() {}

        /** Parallel Stacks (Threads view and call stack menus): every thread's stack merged into one tree. */
        default void parallelStacks() {}

        /** Go: whether the runtime's own goroutines are left out of the Threads view. */
        default boolean runtimeGoroutinesHidden() {
            return false;
        }

        /** Go, the Threads view's Hide Runtime Goroutines: on or off, for the window and its sessions. */
        default void toggleRuntimeGoroutines() {}

        /** Go, the Threads view's Filter Goroutines…: asks for Delve's goroutine filter. */
        default void filterGoroutines() {}

        /** Threads view → Show Frames: shows suspended thread {@code thread}'s call stack and variables. */
        default void showThread(DapModels.ThreadStatus thread) {
            selectThread(thread.id());
        }

        /** A call-stack frame was selected: jump the editor and load its variables. */
        void selectFrame(DapModels.StackFrameInfo frame);

        /**
         * The frames of the shown thread's stack below the first {@code loaded} (callback on the FX thread; an empty
         * page when there are none or the program moved on).
         */
        default void moreFrames(int loaded, Consumer<DapModels.StackPage> cb) {
            cb.accept(DapModels.StackPage.EMPTY);
        }

        /** Lazily fetch the children of a variables reference (scope or expandable variable). */
        void loadChildren(int variablesReference, Consumer<List<DapModels.VariableInfo>> cb);

        /**
         * Fetch {@code count} indexed children of a container from {@code start} (DAP variable paging), or
         * every named child when {@code indexed} is false. Only asked of a container whose child counts the
         * adapter reported. The default has no paging to offer and fetches everything.
         */
        default void loadChildrenPage(
                int variablesReference,
                boolean indexed,
                int start,
                int count,
                Consumer<List<DapModels.VariableInfo>> cb) {
            loadChildren(variablesReference, cb);
        }

        /** Evaluate {@code expression} in the selected frame ({@code frameId}) and deliver the result. */
        void evaluate(String expression, int frameId, Consumer<ConsoleEvaluation> cb);

        /** Evaluate a watch expression (context "watch") keeping the expandable reference + type. */
        void evaluateWatch(String expression, int frameId, Consumer<DapModels.EvalResult> cb);

        /**
         * The fields of a value shown in the console (see {@link DapManager#consoleVariables}); {@code cb} (FX thread)
         * gets null when they cannot be read any more. {@code source} is an output event's session, or null for a
         * console evaluation's.
         */
        default void consoleVariables(
                DapModels.@Nullable VariablesSource source,
                int ref,
                Consumer<@Nullable List<DapModels.VariableInfo>> cb) {
            cb.accept(null);
        }

        /**
         * Evaluate {@code expression} as code (context "repl": a method call runs) keeping the expandable reference +
         * type — the evaluate field and the Evaluate window. A watch's evaluation by default.
         */
        default void evaluateCode(String expression, int frameId, Consumer<DapModels.EvalResult> cb) {
            evaluateWatch(expression, frameId, cb);
        }

        /** Set a variable's value (DAP setVariable on its container reference); delivers the new value. */
        void setVariable(int parentRef, String name, String value, Consumer<String> cb);

        /**
         * {@link #setVariable(int, String, String, Consumer)}, assigning {@code assignTo = value} in frame {@code
         * frameId} when the adapter cannot set a variable of that type.
         */
        default void setVariable(
                int parentRef, String name, String value, String assignTo, int frameId, Consumer<String> cb) {
            setVariable(parentRef, name, value, cb);
        }

        /**
         * Set Value on a watch: assigns {@code value} to the watch's {@code expression} in frame {@code frameId};
         * {@code variableRef} is the scope holding a variable of that name (0 when none). {@code cb} gets the value
         * it has now.
         */
        default void setExpression(
                String expression, String value, int variableRef, int frameId, Consumer<String> cb) {}

        /** Whether the session can watch a field (Variables → Break When Value Changes). */
        default boolean canWatchField() {
            return false;
        }

        /** A field watchpoint on {@code name}, a variable of container {@code parentRef}, when it is a field. */
        default void watchField(int parentRef, String name) {}

        /** Whether a value's type can be looked up (a language server finds the stopped code's types). */
        default boolean canJumpToType() {
            return false;
        }

        /** Jump to Type Source: opens the declaration of the type a value has ({@code type}, else read from {@code value}). */
        default void jumpToType(String type, String value) {}

        /** Customize Rendering…: the type renderer of a value's type ({@code type}, else read from {@code value}). */
        default void customizeRendering(String type, String value) {}

        /**
         * View as Table: the collection {@code ref} (named {@code name}, given by {@code expression}; {@code named}
         * and {@code indexed} children as its debugger counted them) as a table of its elements and their fields.
         */
        default void viewAsTable(String name, String expression, int ref, int named, int indexed) {}

        /** Whether a value of {@code type} is shown as data: a Python DataFrame, Series or numpy array. */
        default boolean viewsAsData(String type) {
            return false;
        }

        /** View as DataFrame / View as Array: the value {@code expression} (named {@code name}) as a table of rows. */
        default void viewAsData(String name, String expression) {}

        /** Whether type renderers are muted (Mute Renderers): every value as the debugger shows it. */
        default boolean renderersMuted() {
            return false;
        }

        /** Mute Renderers: on or off. */
        default void toggleRenderersMuted() {}

        /** Load a row the stop's time budget left unloaded (a click on it); delivers the loaded row (B201). */
        default void loadValue(DapModels.VariableInfo row, Consumer<DapModels.VariableInfo> cb) {
            cb.accept(row);
        }

        /**
         * Fetch the selected frame's variables, watches and inline values again: a console evaluation or Set Value
         * may have changed them (B205). False when there is nothing to refresh them from.
         */
        default boolean refreshValues() {
            return false;
        }

        /** Send a line typed in the console to the running program's standard input. */
        default void sendInput(String line) {}

        /** End the running program's standard input (end of file). */
        default void endInput() {}

        /**
         * The adapter's completions of {@code text} at 0-based {@code caret} in frame {@code frameId} (DAP
         * {@code completions}); none by default.
         */
        default void complete(String text, int caret, int frameId, Consumer<List<DapModels.CompletionTarget>> cb) {
            cb.accept(List.of());
        }

        /** Turn exception breakpoints on caught ({@code caught}) or uncaught exceptions on or off. */
        default void toggleExceptions(boolean caught) {}

        /**
         * The Debug window went back to frame {@code frame} of earlier stop {@code stop}: the editor shows that stop's
         * line, inline and pinned values (Debug History).
         */
        default void showHistoryFrame(DebugHistory.Stop stop, int frame) {}

        /** Opens {@code text} read-only in a tab titled {@code title}, highlighted as {@code language} (View As). */
        default void openText(String title, String text, String language) {}

        /** The session's language (an editor language id; "" without a session): how its adapter shows strings. */
        default String language() {
            return "";
        }

        /**
         * The text and language of {@code file} as its open tab has them, null when it is not open: the stop's line
         * numbers are the tab's (edits since the launch are mapped), so Autos read its lines there, not on disk.
         */
        default @Nullable OpenText tabText(Path file) {
            return null;
        }

        /**
         * Evaluates one of the Autos (context {@code hover}: an adapter that guards a hover against side effects,
         * as js-debug does, guards these too). Defaults to {@link #evaluateWatch}.
         */
        default void evaluateAuto(String expression, int frameId, Consumer<DapModels.EvalResult> cb) {
            evaluateWatch(expression, frameId, cb);
        }

        /** Says {@code message} on the status line. */
        default void say(String message) {}

        /** The Debug window came back from an earlier stop: the editor shows the live stop again, if any. */
        default void leaveHistory() {}

        /** Show Value History: lists {@code seen} under {@code title}; a pick goes back to that stop. */
        default void pickValueHistory(String title, List<DebugHistory.Seen> seen, IntConsumer go) {}

        /** Whether numbers are shown in hexadecimal. */
        default boolean hexValues() {
            return false;
        }

        /** Show numbers in hexadecimal ({@code on}) or decimal, and fetch the values shown again. */
        default void setHexValues(boolean on) {}

        /**
         * Show Value As: the radix chosen for each value, by its language and expression, kept for the window (every
         * session's panel shares it); null: this panel keeps its own.
         */
        default java.util.@Nullable Map<String, NumberViews.Radix> valueFormats() {
            return null;
        }
    }

    private final Actions actions;
    private final Label status = new Label();
    /** The runtime the debugged program runs under; shown while its session lives (see {@link #setRuntime}). */
    private final Label runtime = RunPanel.runtimeChip();
    /** Spins while a before-launch build prepares, the session starts, or the program runs — not while paused. */
    private final ProgressIndicator busy = RunPanel.busySpinner();

    private final Button start = new Button();
    private final Button pause = new Button();
    private final Button stop = new Button();
    private final Button restart = new Button();
    private final Button stepOver = new Button();
    private final Button stepInto = new Button();
    private final Button stepOut = new Button();
    private final Button runToCursor = new Button();
    private final Button stepBack = new Button();
    private final Button reverseContinue = new Button();
    private final ToggleButton record = new ToggleButton();

    /** The session is GDB's, which records the program when asked (Record Execution). */
    private boolean recordable;

    /** The program can run backward now: its adapter steps back, or GDB records it. */
    private boolean reversible;

    private final ComboBox<DapModels.ThreadInfo> threads = new ComboBox<>();

    /**
     * The Threads view: every thread of the program, suspended or running (IntelliJ's Threads tab, VS Code's threads
     * in its Call Stack), shown in place of the frames while {@link #threadsToggle} is on.
     */
    private final ListView<DapModels.ThreadStatus> threadList = new ListView<>();

    /** Switches the Call Stack area between the frames and the Threads view. */
    private final ToggleButton threadsToggle = new ToggleButton(tr("debugpanel.threadsView"));

    /** The Call Stack area's title: "Call Stack", or "Threads" while the Threads view is shown. */
    private @Nullable Label stackTitle;

    /** Coalesces the thread start/exit events of a busy program into one listing. */
    private final PauseTransition threadsRefresh = new PauseTransition(Duration.millis(250));

    private final ListView<DapModels.StackFrameInfo> stack = new ListView<>();
    private final TreeView<VarRow> variables = new TreeView<>();
    private final CodeArea console = AreaUndo.none(new CodeArea());

    private final ConsoleFindBar consoleFindBar;

    /** Shows the console and opens its find bar, or steps to the next match when it is open ({@code debug.findInConsole}). */
    void openConsoleFind() {
        consoleTab.setSelected(true);
        consoleFindBar.openOrNext(console.getSelectedText());
    }

    private final ConsoleAppender appender = new ConsoleAppender(console, MAX_CONSOLE_CHARS);
    /** The console's openable values, groups and source links (see {@link DebugConsoleTree}). */
    private final DebugConsoleTree consoleTree = new DebugConsoleTree(console, appender, this::openLocation);

    private final TextField evalInput = new TextField();

    /** The evaluate field's history (Up / Down); every evaluate field walks the same expressions. */
    private final DebugPanelText.History history;

    /**
     * The evaluate field at the top of Variables (IntelliJ's): a highlighted code field whose result is the tree's
     * first row, an object's fields opened under it. The console's field below stays the program's input.
     */
    private final DebugExpressionField evalField;

    /** Adds the evaluate field's expression to Watches (IntelliJ's button at the end of its field). */
    private final Button evalToWatches = new Button();

    /** Expands the evaluate field to a code fragment of several lines, or back (Shift+Enter). */
    private final ToggleButton evalExpand = new ToggleButton();

    /** The evaluate field's last expression and its result (null: none), shown as the first row of Variables. */
    private @Nullable String resultExpression;

    private DapModels.@Nullable EvalResult result;

    /** The result row's item, rebuilt with the tree but kept while the stop lasts (its expansion with it). */
    private @Nullable TreeItem<VarRow> resultItem;

    /** Watches paused by the user: listed, not evaluated at each stop (IntelliJ's Pause Watch). */
    private final Set<String> pausedWatches = new LinkedHashSet<>();

    /** Paused watches evaluated once, by Evaluate Once, for the stop shown. */
    private final Set<String> evaluatedOnce = new HashSet<>();

    /** Told when an expression was evaluated in any evaluate field (the history is persisted). */
    private Runnable onHistoryChanged = () -> {};

    private int selectedFrameId = -1;

    /** An open tab's text and language ({@link Actions#tabText}). */
    public record OpenText(String text, String language) {}

    /** One variable row as the panel shows it: how deep it sits (0: a scope), its name, type and value. */
    record VarLine(int depth, String name, String type, String value) {}

    /**
     * What the panel shows now, for an agent to read ({@code debug_state}): the session's state, the call stack,
     * the selected frame, and the variables tree as far as it is expanded (at most {@code maxRows} rows). Reads
     * the panel only: nothing is asked of the debug adapter. FX thread.
     */
    record Snapshot(
            String state, List<DapModels.StackFrameInfo> frames, int selectedFrameId, List<VarLine> variables) {}

    Snapshot snapshot(int maxRows) {
        // While Debug History shows an earlier stop, the panel's stack and tree are that stop's: the live ones, which
        // the state describes, are aside (allFrames, liveRoot), and are what is said.
        boolean history = viewing != null;
        TreeItem<VarRow> root = history ? liveRoot : variables.getRoot();
        List<VarLine> lines = new ArrayList<>();
        for (TreeItem<VarRow> scope : root == null ? List.<TreeItem<VarRow>>of() : root.getChildren()) {
            walk(scope, 0, lines, maxRows);
        }
        List<DapModels.StackFrameInfo> frames = history ? allFrames : stack.getItems();
        return new Snapshot(lastState.name(), List.copyOf(frames), selectedFrameId, lines);
    }

    private static void walk(TreeItem<VarRow> item, int depth, List<VarLine> out, int maxRows) {
        VarRow row = item.getValue();
        if (out.size() >= maxRows || row == null || row.kind() == Kind.MORE || row.kind() == Kind.ADD_WATCH) {
            return;
        }
        out.add(new VarLine(depth, row.name(), row.type(), row.value()));
        if (item.isExpanded()) {
            for (TreeItem<VarRow> child : item.getChildren()) {
                walk(child, depth + 1, out, maxRows);
            }
        }
    }

    /** The frame shown (its variables are), -1 for none. */
    int selectedFrameId() {
        return selectedFrameId;
    }
    /** Guard so programmatically selecting the current thread in the combo doesn't re-fetch its stack. */
    private boolean settingThreads;

    private boolean settingStack; // setCallStack is replacing the stack and reports the top frame itself

    /** The three areas; side by side in a wide (bottom-docked) window, stacked in a narrow (side-docked) one. */
    private final SplitPane areas = new SplitPane();

    /**
     * Name paths of the variables that were expanded, and the selected one, when the tree was last replaced
     * (a step, another frame). Rows of the new tree that match are re-expanded / re-selected as they load, so
     * inspecting {@code obj.inner} across several steps does not mean re-opening it after each one.
     */
    private Set<List<String>> expandWanted = Set.of();

    private @Nullable List<String> selectWanted;
    /** Watch expressions (the "Watches" node merged into the variables tree, IntelliJ-style). */
    private final List<String> watches = new ArrayList<>();

    private Runnable onWatchesChanged = () -> {};
    private OverlayInput.@Nullable Prompt prompt;

    /** The objects marked in this session (Mark Object): their labels show beside their values. */
    private ObjectMarks marks = new ObjectMarks();

    /** Uses the session's marks (shared with the hover popup). */
    void setObjectMarks(ObjectMarks marks) {
        this.marks = marks == null ? new ObjectMarks() : marks;
        variables.refresh();
    }

    ObjectMarks objectMarks() {
        return marks;
    }

    /** The prompt of Add / Edit Watch: as {@link #prompt}, with completion in its field (null: {@link #prompt}). */
    private OverlayInput.@Nullable Prompt expressionPrompt;

    /** Completion in the evaluate field (follow-up 5). */
    private DebugCompletion evalCompletion;
    /** Receives a double-clicked stack-trace location from the console (controller resolves + jumps). */
    private java.util.function.@Nullable Consumer<StackTraceLinks.Link> onLink;

    public void setOnLink(Consumer<StackTraceLinks.Link> onLink) {
        this.onLink = onLink;
    }
    /** File name the current session was started for; shown beside the state so a session left running
     *  on another file is visibly bound to it. Cleared when the session ends. */
    private String sessionFile = "";

    private DapManager.State lastState = DapManager.State.INACTIVE;

    private boolean stoppedOnException;

    /** The state line's key when the program stopped on a method breakpoint or a field watchpoint, else null. */
    private @Nullable String stoppedOnMember;

    /** Which exception the program is stopped on ("IllegalStateException: boom"); empty until it is known. */
    private String stoppedException = "";

    /** Why Restart cannot be used for the session there is, else null — see {@link #setRestartBlocked}. */
    private @Nullable String restartBlocked;

    /** Holds the Restart button: a disabled button gets no mouse events, so its reason is shown from here. */
    private final StackPane restartHolder = new StackPane();

    private @Nullable Tooltip restartBlockedTip;

    /** The "evaluates only while paused" console hint was shown since the program last resumed. */
    private boolean evalHintShown;
    /** The session's program takes typed lines on its standard input (see {@link #setProgramInput}). */
    private boolean programInput;

    /** A before-launch build is in flight — see {@link #setPreparing}. */
    private boolean preparing;

    /** The keymap chord bound to a command id ("" when none), for the toolbar tooltips. */
    private Function<String, String> chordFor = id -> "";

    /** Whether a frame's source can be shown; frames without are drawn muted. */
    private Predicate<DapModels.StackFrameInfo> hasSource = f -> f.file() != null;

    /** The exception of the current exception stop (shown at the top of Variables), or null. */
    private DapModels.@Nullable ExceptionInfo exception;

    /** The exit code of the program of the session that just ended, or null. */
    private @Nullable Integer exitCode;

    /** Mute Breakpoints is on: the state line says so, or a session that never stops would puzzle. */
    private boolean breakpointsMuted;

    /** The thread the program stopped on (named first and marked in the selector), or -1. */
    private int stoppedThreadId = -1;

    /** Said in the call-stack list while there is no session: how to start one. */
    private final Label stackHint = new Label();

    /** Row kinds in the variables tree (watches are merged into it, IntelliJ-style). */
    enum Kind {
        SCOPE,
        VARIABLE,
        WATCH,
        ADD_WATCH,
        /** "Show N more…" under a container with more children than one page. */
        MORE,
        /** The exception of an exception stop and its message. */
        EXCEPTION,
        /** What the evaluate field at the top of Variables evaluated: the first row, until the program moves on. */
        RESULT,
        /** A value of the Autos: an expression of the stop's line or the one before, evaluated (not a watch). */
        AUTO
    }

    /** A variables-tree row; {@code ref > 0} means expandable, {@code parentRef} is the DAP container
     *  reference (for set-variable), and {@code kind} drives rendering + context actions. {@code named} /
     *  {@code indexed} are the child counts the adapter reported (0 = unknown). {@code failed} marks a watch
     *  the adapter could not evaluate: its {@code value} is the adapter's message, drawn as an error.
     *  {@code evaluateName}: the expression the adapter says gives the value ({@code null}: it gave none). */
    record VarRow(
            String name,
            String value,
            String type,
            int ref,
            int parentRef,
            Kind kind,
            int named,
            int indexed,
            boolean failed,
            DapModels.@Nullable ValueNote note,
            @Nullable String evaluateName) {
        VarRow(
                String name,
                String value,
                String type,
                int ref,
                int parentRef,
                Kind kind,
                int named,
                int indexed,
                boolean failed,
                DapModels.@Nullable ValueNote note) {
            this(name, value, type, ref, parentRef, kind, named, indexed, failed, note, null);
        }

        VarRow(String name, String value, String type, int ref, int parentRef, Kind kind) {
            this(name, value, type, ref, parentRef, kind, 0, 0, false);
        }

        VarRow(String name, String value, String type, int ref, int parentRef, Kind kind, int named, int indexed) {
            this(name, value, type, ref, parentRef, kind, named, indexed, false);
        }

        VarRow(
                String name,
                String value,
                String type,
                int ref,
                int parentRef,
                Kind kind,
                int named,
                int indexed,
                boolean failed) {
            this(name, value, type, ref, parentRef, kind, named, indexed, failed, null);
        }

        /** This row with {@code shown} as its value (Show Value As). */
        VarRow withValue(String shown) {
            return new VarRow(name, shown, type, ref, parentRef, kind, named, indexed, failed, note, evaluateName);
        }

        /** Not loaded within the stop's budget: a click (or expanding it) loads it (B201). */
        boolean notLoaded() {
            return note == DapModels.ValueNote.NOT_LOADED;
        }
    }

    /** The "show more" row of a container: activating it loads the next page of that container's children. */
    private static final class MoreItem extends TreeItem<VarRow> {
        private final Runnable load;
        private boolean requested; // a second double-click must not fetch the same page twice

        MoreItem(String label, Runnable load) {
            super(new VarRow(label, "", "", 0, 0, Kind.MORE));
            this.load = load;
        }
    }

    public DebugPanel(Actions actions) {
        this(actions, new DebugPanelText.History());
    }

    /** A panel whose evaluate fields walk {@code shared}'s expressions (every session's panel, the Evaluate windows). */
    DebugPanel(Actions actions, DebugPanelText.History shared) {
        this.actions = actions;
        this.history = new DebugPanelText.History(shared);
        this.evalField = new DebugExpressionField(
                new DebugExpressionField.Owner() {
                    @Override
                    public boolean paused() {
                        return lastState == DapManager.State.SUSPENDED && viewing == null;
                    }

                    @Override
                    public void complete(String text, int caret, Consumer<List<DapModels.CompletionTarget>> cb) {
                        actions.complete(text, caret, selectedFrameId, cb);
                    }

                    @Override
                    public void submit(String expression) {
                        evaluateInVariables(expression);
                    }
                },
                new DebugPanelText.History(history)); // its own place in the one list of expressions
        appender.onTrimmed(this::refreshStatus);
        getStyleClass().add("debug-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 4);
        UiZoom.padding(this, 4);

        status.getStyleClass().add("debug-status");
        restartHolder
                .getChildren()
                .add(btn(restart, DebugPanelText.Control.RESTART, actions::restart, Icons.refresh()));
        // IntelliJ-style grouped, icon-only toolbar; the session state + file sit at the right edge.
        HBox toolbar = UiZoom.spacing(
                new HBox(
                        btn(start, DebugPanelText.Control.START, actions::start, Icons.run()),
                        btn(pause, DebugPanelText.Control.PAUSE, actions::pause, Icons.debugPause()),
                        btn(stop, DebugPanelText.Control.STOP, actions::stop, Icons.debugStop()),
                        restartHolder,
                        groupSeparator(),
                        btn(stepOver, DebugPanelText.Control.STEP_OVER, actions::stepOver, Icons.debugStepOver()),
                        btn(stepInto, DebugPanelText.Control.STEP_INTO, actions::stepInto, Icons.debugStepInto()),
                        btn(stepOut, DebugPanelText.Control.STEP_OUT, actions::stepOut, Icons.debugStepOut()),
                        btn(
                                runToCursor,
                                DebugPanelText.Control.RUN_TO_CURSOR,
                                actions::runToCursor,
                                Icons.debugRunToCursor()),
                        recordButton(),
                        btn(stepBack, DebugPanelText.Control.STEP_BACK, actions::stepBack, Icons.debugStepBack()),
                        btn(
                                reverseContinue,
                                DebugPanelText.Control.REVERSE_CONTINUE,
                                actions::reverseContinue,
                                Icons.debugReverseContinue()),
                        groupSeparator(),
                        exceptionsButton(),
                        groupSeparator(),
                        historyButton(historyBack, "debug.historyBack", this::historyBack, Icons.chevronLeft()),
                        historyButton(
                                historyForward, "debug.historyForward", this::historyForward, Icons.chevronRight()),
                        historyLabel,
                        spacer(),
                        busy,
                        runtime,
                        status),
                2);
        start.getStyleClass().add("debug-start"); // green play accent
        refreshBackward(); // the backward controls only in a session that can have them
        UiZoom.follow(
                busy, () -> HBox.setMargin(busy, UiZoom.insets(0, 4, 0, 0))); // the toolbar packs its buttons 2px apart
        UiZoom.follow(runtime, () -> HBox.setMargin(runtime, UiZoom.insets(0, 6, 0, 0)));
        toolbar.setAlignment(Pos.CENTER_LEFT);
        // gdb-style single-key shortcuts, live only while focus is somewhere in this panel (the eval field
        // is exempt so the REPL types normally). Bare letters aren't bound in any keymap, so the scene
        // KeyDispatcher lets them fall through to this capture-phase filter untouched.
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleDebugKey);

        // Thread selector (IntelliJ's dropdown over the frames list).
        threads.getStyleClass().add("debug-threads");
        threads.setMaxWidth(Double.MAX_VALUE);
        threads.setPromptText(tr("debugpanel.threads"));
        threads.setAccessibleText(tr("debugpanel.threads"));
        FocusCommands.bindIf(
                this,
                "debug.chooseThread",
                () -> { // the session's threads, in the drop-down itself
                    if (threads.getItems().isEmpty()) {
                        return false;
                    }
                    threads.show();
                    return true;
                });
        threads.setConverter(new StringConverter<>() {
            @Override
            public String toString(DapModels.ThreadInfo t) {
                if (t == null) {
                    return "";
                }
                String name = DebugPanelText.threadName(t.name());
                return t.id() == stoppedThreadId ? tr("debugpanel.threadPaused", name) : name;
            }

            @Override
            public DapModels.@Nullable ThreadInfo fromString(String s) {
                return null;
            }
        });
        threads.valueProperty().addListener((o, a, t) -> {
            if (!settingThreads && t != null) {
                actions.selectThread(t.id());
            }
        });
        buildThreadsView();

        // Call stack: rich cells — frame name + muted ":line, File" location.
        stack.getStyleClass().add("debug-stack"); // dense, borderless (Structure/Git panel idiom)
        stack.setAccessibleText(tr("debugpanel.callStack"));
        stack.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(DapModels.StackFrameInfo f, boolean empty) {
                super.updateItem(f, empty);
                setText(null);
                if (empty || f == null) {
                    setGraphic(null);
                    return;
                }
                if (StackFolding.isMore(f)) {
                    // Frames below the ones fetched: one muted row, clicked to list them.
                    Text more = new Text(
                            f.line() > 0 ? tr("debugpanel.moreFrames", f.line()) : tr("debugpanel.moreFramesUnknown"));
                    more.getStyleClass().addAll("debug-frame-name", "debug-frame-nosource", "debug-frame-fold");
                    setGraphic(CellNames.read(new TextFlow(more)));
                    return;
                }
                if (StackFolding.isFold(f)) {
                    // Runtime/library frames folded away: one muted row, clicked to show them.
                    Text fold = new Text(tr("debugpanel.foldedFrames", f.line()));
                    fold.getStyleClass().addAll("debug-frame-name", "debug-frame-nosource", "debug-frame-fold");
                    setGraphic(CellNames.read(new TextFlow(fold)));
                    return;
                }
                Text name = new Text(DebugPanelText.frameName(f.name()));
                name.getStyleClass().add("debug-frame-name");
                TextFlow flow = new TextFlow(name);
                if (DapModels.HINT_LABEL.equals(f.hint())) {
                    name.getStyleClass().addAll("debug-frame-nosource", "debug-frame-fold"); // "await": a label
                    setGraphic(CellNames.read(flow));
                    return;
                }
                if (!hasSource.test(f)) {
                    name.getStyleClass().add("debug-frame-nosource"); // the JDK, a library, a lambda proxy
                }
                if (f.file() != null) {
                    // A native frame has no line (-1): show where it is without inventing a ":0".
                    Text loc = new Text(
                            (f.line() >= 0 ? ":" + (f.line() + 1) : "") + ", " + DebugValues.sourceName(f.file()));
                    loc.getStyleClass().add("debug-frame-loc");
                    flow.getChildren().add(loc);
                }
                setGraphic(CellNames.read(flow));
            }
        });
        stackHint.getStyleClass().add("debug-empty-hint");
        stackHint.setWrapText(true);
        stack.setPlaceholder(stackHint);
        stack.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> {
            if (f != null && !settingStack) {
                DebugHistory.Stop viewed = viewing;
                if (viewed != null) {
                    showHistoryFrame(viewed, viewed.frames.indexOf(f));
                    return;
                }
                if (StackFolding.isFold(f)) {
                    // Shows the folded frames, keeping the frame that was selected selected.
                    Platform.runLater(() -> expandFrames(a));
                    return;
                }
                if (StackFolding.isMore(f)) {
                    // Asks for the frames below, keeping the frame that was selected selected.
                    Platform.runLater(() -> loadMoreFrames(a));
                    return;
                }
                reportFrame(f);
            }
        });
        // A click on the frame that is already selected changes no selection, so the listener stays silent;
        // it is still how the user asks to be taken back to that frame's line (after closing its tab, say).
        DapModels.StackFrameInfo[] pressedOn = {null};
        stack.addEventFilter(
                MouseEvent.MOUSE_PRESSED,
                e -> pressedOn[0] = stack.getSelectionModel().getSelectedItem());
        stack.setOnMouseClicked(e -> {
            DapModels.StackFrameInfo f = stack.getSelectionModel().getSelectedItem();
            if (f != null
                    && f == pressedOn[0]
                    && !StackFolding.isPlaceholder(f)
                    && e.getButton() == MouseButton.PRIMARY) {
                reportFrame(f);
            }
        });
        // Call-stack context menu (Restart Frame), built for the frame it opens on; the keyboard's menu key too.
        ContextMenu stackMenu = new ContextMenu();
        stack.setOnContextMenuRequested(e -> {
            List<MenuItem> items = stackMenuRows();
            stackMenu.getItems().setAll(items);
            if (!items.isEmpty()) {
                // The Menu key / Shift+F10 open it under the selected frame, not in the middle of the list.
                Point2D at = RowContextMenu.menuPoint(stack, e);
                stackMenu.show(stack, at.getX(), at.getY());
            }
            e.consume();
        });

        stack.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.C && e.isShortcutDown() && !allFrames.isEmpty()) {
                copyCallStack();
                e.consume();
            }
        });

        // Variables: rich cells — name, muted " = ", type-colored value, muted type suffix.
        variables.getStyleClass().add("debug-vars"); // dense, borderless (Structure/Git panel idiom)
        variables.setShowRoot(false);
        variables.setAccessibleText(tr("debugpanel.variables"));
        variables.setRoot(idleRoot());
        variables.setCellFactory(v -> new TreeCell<>() {
            @Override
            protected void updateItem(VarRow row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                setGraphic(
                        empty || row == null
                                ? null
                                : renderRow(
                                        shown(getTreeItem(), row),
                                        changed(getTreeItem(), row),
                                        marks.labelOf(row.value())));
            }
        });
        // Watches interactions: double-click "+ Add watch…" adds, double-click a watch edits; the
        // context menu mirrors them (rebuilt per show for the selected row's kind).
        variables.setOnMouseClicked(e -> {
            TreeItem<VarRow> clicked = variables.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 1
                    && clicked != null
                    && clicked.getValue() != null
                    && clicked.getValue().notLoaded()) {
                loadRow(clicked, false); // "click to load" (B201)
                return;
            }
            if (e.getClickCount() != 2) {
                return;
            }
            VarRow row = selectedRow();
            if (row == null) {
                return;
            }
            if (row.kind() == Kind.ADD_WATCH) {
                addWatchPrompt();
            } else if (row.kind() == Kind.MORE) {
                showMore(variables.getSelectionModel().getSelectedItem());
            } else if (row.kind() == Kind.WATCH) {
                editWatchPrompt(row.name());
            } else if (row.kind() == Kind.VARIABLE && row.ref() <= 0 && row.parentRef() > 0) {
                setValuePrompt(); // leaf variable only — expandables keep double-click = expand
            }
        });
        variables.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER
                    && variables.getSelectionModel().getSelectedItem() instanceof MoreItem more) {
                showMore(more);
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER
                    && selectedRow() != null
                    && selectedRow().notLoaded()) {
                loadRow(variables.getSelectionModel().getSelectedItem(), false);
                e.consume();
            } else if (e.getCode() == KeyCode.F2) {
                VarRow row = selectedRow();
                if (row != null && row.kind() == Kind.VARIABLE && row.parentRef() > 0) {
                    setValuePrompt();
                    e.consume();
                }
            } else if (e.getCode() == KeyCode.C && e.isShortcutDown() && selectedRow() != null) {
                copyToClipboard(DebugPanelText.copyValue(shownOf(selectedRow()).value())); // review C7, as shown
                e.consume();
            } else if (e.getCode() == KeyCode.DELETE
                    && selectedRow() != null
                    && selectedRow().kind() == Kind.WATCH) {
                removeWatch(selectedRow().name());
                e.consume();
            } else if (e.getCode() == KeyCode.DELETE
                    && selectedRow() != null
                    && selectedRow().kind() == Kind.RESULT) {
                clearResult();
                e.consume();
            }
        });
        // Built for the row it opens on. ContextMenu.show() returns before ON_SHOWING when it has no items, so an
        // empty menu here never opened at all: a placeholder stands in until the first rebuild.
        ContextMenu varsMenu = new ContextMenu(new MenuItem());
        varsMenu.setOnShowing(e -> rebuildVarsMenu(varsMenu));
        variables.setContextMenu(varsMenu);
        // From the Menu key or Shift+F10 it opens at the selected row, as in the other trees — not in the middle of
        // the tree. A filter, so the control's own handler does not show it there first.
        RowContextMenu.anchor(variables, varsMenu);

        console.setEditable(false);
        // Wrapped: the console is a third of the strip, and a build error or the Attach hint was cut at its edge
        // with no way to read the rest but scrolling sideways.
        console.setWrapText(true);
        console.getStyleClass().addAll("editor-area", "debug-console");
        installLinkClicks(); // click a stack-trace line → jump
        // Tab leaves the read-only console for the evaluate field, Shift+Tab for Variables: the console's own Tab
        // handling kept keyboard focus in it for good.
        console.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown() && !e.isAltDown()) {
                (e.isShiftDown() || evalInput.isDisabled() ? variables : evalInput).requestFocus();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER
                    && !e.isShortcutDown()
                    && !e.isAltDown()
                    && consoleTree.activateLine(console.getCurrentParagraph())) {
                e.consume(); // Enter on a value or group line opens or closes it, as a click does
            }
        });
        ConsoleNav.installShared(console); // configured-keymap scrolling while the console has focus
        evalInput.getStyleClass().add("debug-eval");
        evalInput.setPromptText(tr("debugpanel.evalPrompt"));
        evalInput.setAccessibleText(tr("debugpanel.evalPrompt"));
        evalInput.setOnAction(e -> runEval());
        evalCompletion = DebugCompletion.attach(evalInput, new DebugCompletion.Source() {
            @Override
            public boolean paused() {
                return lastState == DapManager.State.SUSPENDED && !inputMode();
            }

            @Override
            public void complete(String text, int caret, Consumer<List<DapModels.CompletionTarget>> cb) {
                actions.complete(text, caret, selectedFrameId, cb);
            }
        });
        evalInput.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            // Up / Down, the keymap's line motion (Emacs C-p / C-n) and M-p / M-n: a one-line field has no lines to
            // move through, so they walk the history, as in a shell.
            Boolean older = DebugPanelText.historyKey(
                    e.getCode(), e.isControlDown(), e.isAltDown(), e.isMetaDown(), e.isShiftDown(), keymapCommand(e));
            if (older != null) {
                boolean up = older;
                String text = up ? history.up(evalInput.getText()) : history.down();
                if (text != null) {
                    evalInput.setText(text);
                    evalInput.end();
                }
                e.consume();
            }
        });
        // Ctrl+D ends the program's input, as in a terminal — only while the field is the program's input.
        evalInput.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.D
                    && e.isControlDown()
                    && !e.isAltDown()
                    && !e.isMetaDown()
                    && !e.isShiftDown()
                    && inputMode()) {
                e.consume();
                actions.endInput();
            }
        });
        // The configured keymap's motion and editing (Emacs C-a, M-f, C-k…), after the filters above have had theirs.
        TextInputKeymap.installShared(evalInput);
        evalInput.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("M-p", "M-n"));

        // The thread selector shares the header's row: on its own row it took a third of the default strip.
        Label stackLabel = sectionLabel("debugpanel.callStack");
        stackLabel.setMinWidth(Region.USE_PREF_SIZE); // the thread selector shrinks first ("Call St…")
        stackTitle = stackLabel;
        threadsToggle.setMinWidth(Region.USE_PREF_SIZE);
        // The Threads view hides the dropdown but keeps its room: taken out of the row, the row lost the
        // dropdown's height and the toggle jumped up when clicked.
        HBox stackHeader = UiZoom.spacing(new HBox(stackLabel, threads, threadsToggle), 6);
        stackHeader.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(threads, Priority.ALWAYS);
        StackPane stackArea = new StackPane(stack, threadList);
        VBox stackBox = UiZoom.spacing(new VBox(stackHeader, stackArea), 2);
        VBox.setVgrow(stackArea, Priority.ALWAYS);
        Label varsHeader = sectionLabel("debugpanel.variables");
        varsFilter.setPromptText(tr("debugpanel.filterPrompt"));
        varsFilter.setAccessibleText(tr("debugpanel.filterPrompt"));
        varsFilter.setPrefColumnCount(12);
        varsFilter.getStyleClass().addAll("debug-eval", "debug-vars-filter");
        varsFilter.textProperty().addListener((o, was, now) -> applyFilter());
        varsFilter.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && !varsFilter.getText().isEmpty()) {
                varsFilter.clear();
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN) {
                variables.requestFocus();
                if (variables.getSelectionModel().isEmpty()) {
                    variables.getSelectionModel().selectFirst();
                }
                e.consume();
            }
        });
        HBox varsHeaderRow = UiZoom.spacing(new HBox(varsHeader, spacer(), varsFilter), 6);
        varsHeaderRow.setAlignment(Pos.CENTER_LEFT);
        VBox varsBox = UiZoom.spacing(new VBox(varsHeaderRow, evaluateBar(), variables), 2);
        VBox.setVgrow(variables, Priority.ALWAYS);

        // The console under the layer that paints every match of its find bar.
        Node consoleScroll = ConsoleFindBar.withMarks(console, new VirtualizedScrollPane<>(console));
        VBox consoleContent = UiZoom.spacing(new VBox(consoleScroll, evalInput), 2);
        VBox.setVgrow(consoleScroll, Priority.ALWAYS);
        // Console | Disassembly | Memory share the third area, as tabs (VS Code and IntelliJ show them as views).
        ToggleGroup lowLevel = new ToggleGroup();
        for (ToggleButton tab : List.of(consoleTab, disassemblyTab, memoryTab)) {
            tab.setToggleGroup(lowLevel);
            tab.getStyleClass().addAll("debug-threads-toggle", "small", "debug-area-tab");
            tab.setFocusTraversable(false);
        }
        consoleTab.setSelected(true);
        lowLevel.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true); // one of the three is always shown
                return;
            }
            showArea(now == disassemblyTab ? AREA_DISASSEMBLY : now == memoryTab ? AREA_MEMORY : AREA_CONSOLE);
        });
        disassembly.setVisible(false);
        memory.setVisible(false);
        StackPane consoleArea = new StackPane(consoleContent, disassembly, memory);
        consoleContentNode = consoleContent;
        HBox consoleHeader = UiZoom.spacing(new HBox(consoleTab, disassemblyTab, memoryTab), 4);
        consoleHeader.setAlignment(Pos.CENTER_LEFT);
        // The keymap's find chord, pressed in the console, opens a find bar over it (Escape closes it).
        consoleFindBar = ConsoleFindBar.install(console);
        VBox consoleBox = UiZoom.spacing(new VBox(consoleHeader, consoleFindBar, consoleArea), 2);
        VBox.setVgrow(consoleArea, Priority.ALWAYS);
        ContextMenu consoleMenu = new ContextMenu();
        MenuItem clear = clearConsoleRow;
        MenuItem endInput = new MenuItem(tr("debugpanel.endInput"));
        endInput.setOnAction(e -> actions.endInput());
        MenuChords.tag(endInput, "debug.endProgramInput");
        consoleMenu.setOnShowing(e -> RowReasons.when(endInput, inputMode(), "row.unavailable.notReadingInput"));
        consoleMenu.getItems().addAll(clear, endInput);
        console.setContextMenu(consoleMenu);

        // Call stack | variables | console. Stacked on top of each other they shared the height of the
        // bottom strip three ways: at the default tool-window height the call stack had no rows at all.
        for (VBox box : List.of(stackBox, varsBox, consoleBox)) {
            box.getStyleClass().add("debug-area"); // room between a column's content and the dividers
        }
        areas.getItems().addAll(stackBox, varsBox, consoleBox);
        SplitPane main = areas;
        VBox.setVgrow(main, Priority.ALWAYS);
        arrange(true);
        widthProperty().addListener((o, a, w) -> {
            if (w.doubleValue() > 0) { // 0 = not laid out / hidden: says nothing about where it is docked
                arrange(w.doubleValue() >= UiZoom.px(SIDE_BY_SIDE_MIN_WIDTH));
            }
        });

        historyBanner.getStyleClass().add("debug-history-banner");
        historyBanner.setAlignment(Pos.CENTER_LEFT);
        Hyperlink live = new Hyperlink(tr("debugpanel.history.live"));
        live.setOnAction(e -> leaveHistory());
        historyBanner.getChildren().addAll(historyBannerText, spacer(), live);
        showBanner(false);
        getChildren().addAll(toolbar, historyBanner, main);
        setState(DapManager.State.INACTIVE);
    }

    /** The third area's views. */
    static final String AREA_CONSOLE = "console";

    static final String AREA_DISASSEMBLY = "disassembly";
    static final String AREA_MEMORY = "memory";

    private final ToggleButton consoleTab = new ToggleButton(tr("debugpanel.console"));
    private final ToggleButton disassemblyTab = new ToggleButton(tr("debugpanel.disassembly"));
    private final ToggleButton memoryTab = new ToggleButton(tr("debugpanel.memory"));
    private final DebugDisassemblyView disassembly = new DebugDisassemblyView();
    private final DebugMemoryView memory = new DebugMemoryView();
    private javafx.scene.@Nullable Node consoleContentNode;

    /** Told which view of the third area is now shown ({@link #AREA_DISASSEMBLY} …), to fill it. */
    private Consumer<String> onAreaShown = area -> {};

    void setOnAreaShown(Consumer<String> onAreaShown) {
        this.onAreaShown = onAreaShown;
    }

    /** Shows the third area's {@code area} view: the console, the Disassembly or the Memory view. */
    void showArea(String area) {
        ToggleButton tab = switch (area) {
            case AREA_DISASSEMBLY -> disassemblyTab;
            case AREA_MEMORY -> memoryTab;
            default -> consoleTab;
        };
        if (!tab.isSelected()) {
            tab.setSelected(true); // comes back here through the group's listener
            return;
        }
        if (consoleContentNode != null) {
            consoleContentNode.setVisible(tab == consoleTab);
        }
        disassembly.setVisible(tab == disassemblyTab);
        memory.setVisible(tab == memoryTab);
        onAreaShown.accept(area);
    }

    /** Which view of the third area is shown. */
    String shownArea() {
        return disassemblyTab.isSelected() ? AREA_DISASSEMBLY : memoryTab.isSelected() ? AREA_MEMORY : AREA_CONSOLE;
    }

    DebugDisassemblyView disassemblyView() {
        return disassembly;
    }

    DebugMemoryView memoryView() {
        return memory;
    }

    /** Narrower than this (docked at a side), the three areas are stacked instead of laid side by side. */
    static final double SIDE_BY_SIDE_MIN_WIDTH = 640;

    private Orientation arranged;

    private void arrange(boolean sideBySide) {
        Orientation wanted = sideBySide ? Orientation.HORIZONTAL : Orientation.VERTICAL;
        if (arranged == wanted) {
            return; // keep the dividers where the user dragged them
        }
        arranged = wanted;
        areas.setOrientation(wanted);
        // Variables gets the widest column: it is what a stop is read from.
        areas.setDividerPositions(sideBySide ? new double[] {0.24, 0.64} : new double[] {0.25, 0.65});
    }

    private void reportFrame(DapModels.StackFrameInfo frame) {
        if (lastState != DapManager.State.SUSPENDED) {
            return; // the frames of the previous stop: the program has moved on, there is nothing to show
        }
        selectedFrameId = frame.id();
        int index = allFrames.indexOf(frame);
        DebugHistory.Stop live = stopHistory.last();
        recordingFrame = live == null || !historyLive() ? -1 : live.frames.indexOf(frame);
        valueChanges.setFrame(DebugValueChanges.frameKey(
                selectedThreadId(),
                frame.name(),
                frame.file() == null ? null : frame.file().toString(),
                frameDepthKey(index, depthKnown, framesDepth)));
        actions.selectFrame(frame);
    }

    /**
     * Marks the runs drawn in the editor theme's token colours. Those colours are made for the editor's background;
     * on a light UI with a dark editor theme, or the other way round, they can vanish into the panel's own (review
     * 2 C111), so {@link #setPlainValueColours} draws them in the UI's text colour instead.
     */
    static final String TOKEN = "debug-token";

    private static final PseudoClass PLAIN_VALUES = PseudoClass.getPseudoClass("plain-values");

    /** Draws names and values in the UI's text colours instead of the editor theme's (see {@link #TOKEN}). */
    public void setPlainValueColours(boolean plain) {
        pseudoClassStateChanged(PLAIN_VALUES, plain);
        ConsoleColours.apply(console, plain); // the console's own lines too
    }

    /** Whether {@code node} (the Debug window, or the value popup's root) draws values in plain colours. */
    static void setPlainValueColours(Node node, boolean plain) {
        node.pseudoClassStateChanged(PLAIN_VALUES, plain);
    }

    /**
     * Pure: whether the editor theme's token colours need the plain fallback — the UI theme and the editor theme
     * disagree on light vs dark, judged by their backgrounds.
     */
    static boolean themesDisagree(Color uiBackground, Color editorBackground) {
        return (uiBackground.getBrightness() < 0.5) != (editorBackground.getBrightness() < 0.5);
    }

    /** Builds the styled TextFlow for one variables-tree row. */
    static TextFlow renderRow(VarRow row) {
        return renderRow(row, false);
    }

    /** {@link #renderRow(VarRow)}, highlighted when {@code changed}: its value differs from the previous stop's. */
    static TextFlow renderRow(VarRow row, boolean changed) {
        return renderRow(row, changed, null);
    }

    /** {@link #renderRow(VarRow, boolean)}, with {@code mark} — the object's Mark Object label — before its value. */
    static TextFlow renderRow(VarRow row, boolean changed, @Nullable String mark) {
        return CellNames.read(drawRow(row, changed, mark)); // the row reads as what it shows
    }

    private static TextFlow drawRow(VarRow row, boolean changed, @Nullable String mark) {
        TextFlow flow = new TextFlow();
        if (changed) {
            flow.getStyleClass().add("debug-row-changed");
            flow.setAccessibleHelp(tr("debugpanel.valueChanged"));
        }
        switch (row.kind()) {
            case SCOPE -> {
                Text name = new Text(row.name());
                name.getStyleClass().add("debug-scope-row");
                flow.getChildren().add(name);
            }
            case EXCEPTION -> {
                Text text = new Text(row.name());
                text.getStyleClass().add("debug-val-error");
                flow.getChildren().add(text);
            }
            case ADD_WATCH, MORE -> {
                Text add = new Text(row.name());
                add.getStyleClass().add("debug-add-watch");
                flow.getChildren().add(add);
            }
            case VARIABLE, WATCH, RESULT, AUTO -> {
                // Name, value and type in the editor's syntax token colours (.text.<class> from the active
                // editor theme), so a value reads like the code it came from.
                Text name = new Text(row.kind() == Kind.RESULT ? DebugPanelText.oneLine(row.name(), 120) : row.name());
                name.getStyleClass().addAll("text", "variable", TOKEN);
                if (row.kind() == Kind.RESULT) {
                    name.getStyleClass().add("debug-result-name");
                }
                if (row.kind() == Kind.VARIABLE
                        && row.value().isEmpty()
                        && row.ref() > 0
                        && (row.type() == null || row.type().isBlank())) {
                    flow.getChildren().add(name); // a group (debugpy's "special variables"), not "name = "
                    return flow;
                }
                if (row.kind() != Kind.VARIABLE && row.value().isEmpty() && !row.failed()) {
                    flow.getChildren().add(name); // not paused: no value, and no dangling " = "
                    if (row.note() == DapModels.ValueNote.PAUSED) {
                        Text note = new Text("  " + DebugPanelText.valueNote(row.note()));
                        note.getStyleClass().add("debug-val-note");
                        flow.getChildren().add(note);
                    }
                    return flow;
                }
                Text eq = new Text(" = ");
                eq.getStyleClass().add("debug-var-eq");
                flow.getChildren().addAll(name, eq);
                if (mark != null && !row.failed()) {
                    Text label = new Text(tr("debugpanel.markLabel", mark) + " ");
                    label.getStyleClass().add("debug-val-mark");
                    flow.getChildren().add(label);
                }
                if (row.failed()) {
                    // A watch that did not evaluate shows the adapter's message where its value would be: it
                    // must not be coloured as one ("Cannot evaluate…" is not a string or a number).
                    // On one line: wrapped, it drew over the rows below.
                    Text value = new Text(DebugPanelText.oneLine(row.value(), 160));
                    value.getStyleClass().add("debug-val-error");
                    flow.getChildren().add(value);
                } else {
                    for (DebugValues.Run run : DebugValues.runs(DebugValues.display(row.value()))) {
                        Text value = new Text(run.text());
                        value.getStyleClass().add("debug-val");
                        if (run.token() != null) {
                            value.getStyleClass().addAll("text", run.token(), TOKEN);
                        } else {
                            value.getStyleClass().add("debug-val-plain");
                        }
                        flow.getChildren().add(value);
                    }
                }
                if (row.note() != null) {
                    // Why the row shows only Type@id: not loaded yet (a click loads it), or no toString() (B201/B202).
                    Text note = new Text("  " + DebugPanelText.valueNote(row.note()));
                    note.getStyleClass().add("debug-val-note");
                    flow.getChildren().add(note);
                }
                if (row.type() != null && !row.type().isBlank()) {
                    Text type = new Text("  " + row.type());
                    type.getStyleClass().addAll("text", "type", TOKEN);
                    flow.getChildren().add(type);
                }
            }
        }
        flow.setMinWidth(Region.USE_PREF_SIZE); // one line per row; a long value scrolls rather than wraps
        return flow;
    }

    private Label sectionLabel(String key) {
        Label l = new Label(tr(key));
        l.getStyleClass().add("debug-section");
        return l;
    }

    /** An icon-only toolbar button: the command title, its keymap chord and its panel letter are its name,
     *  the tooltip (IntelliJ-style) and the accessible text alike, for a screen reader. */
    private Button btn(Button b, DebugPanelText.Control control, Runnable action, Node icon) {
        b.setGraphic(icon);
        Icons.name(b, toolbarName(control));
        b.getProperties().put(DebugPanelText.Control.class, control);
        b.getStyleClass().addAll("flat", "debug-toolbar-button");
        // Not a Tab stop: a click would then put focus in the panel, where the letters are commands.
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
        return b;
    }

    /**
     * A toolbar button's name: its command's title (Start reads Continue while paused), the chord the keymap
     * binds to it and the panel's own letter — "Step Over  (F10 · in this window: N)".
     */
    private String toolbarName(DebugPanelText.Control c) {
        String id = c == DebugPanelText.Control.START && lastState == DapManager.State.SUSPENDED
                ? "debug.continue"
                : c.commandId;
        return DebugPanelText.tooltip(
                tr("command." + id),
                DebugPanelText.chordOf(chordFor::apply, c.commandId),
                c.keyLabel(),
                tr("debugpanel.inPanel"));
    }

    /** The toolbar's names, tooltip and accessible text as one string, from the keymap and the state. */
    private void refreshTooltips() {
        for (Button b : List.of(
                start, pause, stop, restart, stepOver, stepInto, stepOut, runToCursor, stepBack, reverseContinue)) {
            if (!(b.getProperties().get(DebugPanelText.Control.class) instanceof DebugPanelText.Control c)) {
                continue; // every toolbar button is made by btn(), which records its control
            }
            String name = toolbarName(c);
            if (!name.equals(b.getAccessibleText())) {
                Icons.name(b, name);
            }
        }
        stackHint.setText(lastState == DapManager.State.INACTIVE ? emptyHint() : "");
    }

    /** The name of the ADE's session on this window's folder, or null: the empty stack then says it debugs there. */
    private java.util.function.Supplier<@Nullable String> adeSession = () -> null;

    /** Where the empty stack reads the ADE's session on this folder from (docs/ade-debugger.md §2d). */
    public void setAdeSession(java.util.function.Supplier<@Nullable String> adeSession) {
        this.adeSession = adeSession;
        refreshEmptyHint();
    }

    /** Says again what the empty call stack says: an ADE session on the folder started or ended. */
    public void refreshEmptyHint() {
        stackHint.setText(lastState == DapManager.State.INACTIVE ? emptyHint() : "");
    }

    /** What the empty call stack says while there is no session: how to start one. */
    private String emptyHint() {
        String ade = adeSession.get();
        if (ade != null) {
            return tr("debugpanel.adeHint", ade); // the window starts nothing here while the ADE debugs the folder
        }
        if (preparing) {
            return tr("debugpanel.preparingHint"); // the launch is on its way: Stop cancels it
        }
        String chord = chordFor.apply("debug.start");
        boolean bound = chord != null && !chord.isBlank();
        if (exitCode != null) {
            // The program just ended (the state line says how): how to go again, not how to set a breakpoint
            // beside the ones already set.
            return bound ? tr("debugpanel.endedHintChord", chord) : tr("debugpanel.endedHint");
        }
        return bound ? tr("debugpanel.emptyHintChord", chord) : tr("debugpanel.emptyHint");
    }

    /** The keymap chord of a command id ("" when unbound): the toolbar tooltips name it. */
    public void setChordLookup(Function<String, String> chordFor) {
        this.chordFor = chordFor == null ? id -> "" : chordFor;
        refreshTooltips();
        // A keymap switch names every command button again (CommandTips.refresh); this toolbar's names have
        // a form of their own, so it asks to be told.
        CommandTips.follow(start, this::refreshTooltips);
    }

    /** Whether a frame's source can be shown; frames without are drawn muted. */
    public void setSourceCheck(Predicate<DapModels.StackFrameInfo> hasSource) {
        this.hasSource = hasSource == null ? f -> f.file() != null : hasSource;
        stack.refresh();
    }

    /**
     * gdb/lldb-style single-key control while the Debug panel is focused: c=continue, p=pause, k=kill/stop,
     * r=restart, n=next/step-over, s=step-into, f=finish/step-out, u=until/run-to-cursor. Fires the matching
     * toolbar button (respecting its enabled state) and swallows the key so the stack/variables lists don't
     * treat it as type-ahead. Exempts the evaluate REPL field and any modified chord so normal typing and
     * global chords (e.g. C-x o to leave the panel) still work.
     */
    private void handleDebugKey(KeyEvent e) {
        if (evalInput.isFocused()
                || e.getTarget() == evalInput
                || e.getTarget() instanceof TextField
                || e.getTarget() instanceof CodeArea area && area.isEditable()) {
            return; // typing an expression in the REPL or the evaluate field, or a filter for Variables
        }
        // Modified chords (incl. C-x o focus cycling) go to the global dispatcher; Stop and Restart need Shift.
        DebugPanelText.Control control = DebugPanelText.controlFor(
                e.getCode(),
                e.isShiftDown(),
                e.isControlDown() || e.isAltDown() || e.isMetaDown() || e.isShortcutDown());
        if (control == null) {
            return;
        }
        Button target = switch (control) {
            case START -> start;
            case PAUSE -> pause;
            case STOP -> stop;
            case RESTART -> restart;
            case STEP_OVER -> stepOver;
            case STEP_INTO -> stepInto;
            case STEP_OUT -> stepOut;
            case RUN_TO_CURSOR -> runToCursor;
            case STEP_BACK -> stepBack;
            case REVERSE_CONTINUE -> reverseContinue;
        };
        if (!target.isDisabled()) {
            target.fire();
        } else if (target == restart && restartBlocked != null && lastState != DapManager.State.INACTIVE) {
            actions.restart(); // from the keyboard there is no tooltip to hover: the action says why not
        }
        e.consume(); // reserve these letters in the panel even when the action is currently disabled
    }

    private static Separator groupSeparator() {
        Separator s = new Separator(Orientation.VERTICAL);
        s.getStyleClass().add("debug-toolbar-separator");
        return s;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    // --- Driven by the controller (FX thread) ---------------------------------------------------

    /** Updates the toolbar/status to reflect the session state and enables the right controls. */
    public void setState(DapManager.State state) {
        boolean wasRunning = lastState == DapManager.State.RUNNING;
        if (state != lastState && resultItem != null) {
            clearResult(); // its value and its fields' references were that stop's (or it said "pause first")
        }
        if (state == DapManager.State.SUSPENDED && lastState != DapManager.State.SUSPENDED) {
            valueChanges.newStop(); // this stop's values are compared with the ones shown before it
            historyStopPending = true; // recorded when its call stack arrives
        } else if (state == DapManager.State.STARTING || state == DapManager.State.INACTIVE) {
            valueChanges.reset();
            consoleTree.endSession(); // a group the program left open does not indent what comes next
        }
        if (state == DapManager.State.STARTING && lastState != DapManager.State.STARTING) {
            startStamp = STAMPS.incrementAndGet();
        }
        if (state == DapManager.State.STARTING && lastState == DapManager.State.INACTIVE) {
            stopHistory.reset(); // a new session: the last one's stops were kept until now
        }
        if (viewing != null && state != DapManager.State.INACTIVE) {
            leaveHistory(); // the program ran on, or a new session began: the live state is what to show
        }
        if (state != DapManager.State.SUSPENDED) {
            recordingFrame = -1;
        }
        lastState = state;
        outputTrailing = false;
        if (state == DapManager.State.STARTING) {
            refused = null;
            exitCode = null; // a new session: the last one's outcome is no longer what the status says
            ansiParsers.clear(); // and none of its colours is still on
        }
        if (state != DapManager.State.SUSPENDED) {
            exception = null;
        }
        boolean suspended = state == DapManager.State.SUSPENDED;
        if (suspended || state == DapManager.State.INACTIVE) {
            evalHintShown = false;
        }
        boolean running = state == DapManager.State.RUNNING;
        boolean active = state != DapManager.State.INACTIVE;
        if (!(running && wasRunning)) {
            runToken++; // a continued event while it runs (js-debug stepping through skipped code) is no change
        }
        if (running && !wasRunning) {
            // A step's stop comes within a moment, and the stack stays meanwhile (no flicker). A program still
            // running after that ran on — a Step out of a callback into code it skips — and the old stack,
            // variables and "(paused)" no longer describe it.
            long token = runToken;
            PauseTransition later = new PauseTransition(STALE_STOP_DELAY);
            later.setOnFinished(e -> {
                if (token == runToken && lastState == DapManager.State.RUNNING) {
                    clearStaleStop();
                }
            });
            later.play();
        }
        // Green play = Start when idle, Continue when paused; Pause is its complement while running.
        // A core dump is looked at, never run: its stop has nothing to continue or step.
        boolean drives = suspended && !postMortem;
        start.setDisable(preparing || !(state == DapManager.State.INACTIVE || drives));
        pause.setDisable(!running || postMortem);
        stepOver.setDisable(!drives);
        stepInto.setDisable(!drives);
        stepOut.setDisable(!drives);
        refreshBackward();
        runToCursor.setDisable(!drives);
        stop.setDisable(!active && !preparing);
        restart.setDisable(!active || restartBlocked != null);
        // Usable while the program runs as well as while it is paused (Enter only evaluates when paused):
        // disabling the field on every Step/Continue made JavaFX move focus out of the panel, the next stop
        // then handed focus to the editor, and the expression being typed went into the source file.
        evalInput.setDisable(!(suspended || running));
        evalField.setDisable(!(suspended || running));
        if (!suspended) {
            evaluatedOnce.clear(); // Evaluate Once was for that stop
        }
        if (state == DapManager.State.INACTIVE || state == DapManager.State.STARTING) {
            programInput = false; // the program of the session that ended; the next one says so itself
        }
        refreshInputPrompt();
        threads.setDisable(!suspended);
        if (threadsShown()) {
            refreshThreads(); // which threads are suspended changed with the session's state
        }
        if (!active) {
            sessionFile = "";
            setRuntime(null);
            stack.getItems().clear();
            allFrames = List.of();
            moreFrames = false;
            framesAsked++;
            stoppedIn = "";
            variables.setRoot(idleRoot());
            setThreads(List.of(), -1);
            selectedFrameId = -1;
            DebugHistory.Stop viewed = viewing;
            if (viewed != null) {
                viewing = null;
                viewStop(viewed, viewingFrame); // the session ended while an earlier stop was shown: keep it
            }
        }
        refreshHistoryControls();
        refreshStatus();
        refreshTooltips();
    }

    /**
     * A before-launch build is running for a debug launch: there is no session yet, but Stop must be able to
     * cancel the build and Start must not begin a second one.
     */
    public void setPreparing(boolean preparing) {
        setPreparing(preparing, null);
    }

    /**
     * As {@link #setPreparing(boolean)}, with the state line to show meanwhile ({@code null}: "Building…"). It said
     * "Not debugging", or the last session's "Exited with code 0", beside the spinner.
     */
    public void setPreparing(boolean preparing, @Nullable String text) {
        this.preparing = preparing;
        preparingText = text;
        if (preparing) {
            refused = null;
        }
        boolean active = lastState != DapManager.State.INACTIVE;
        start.setDisable(preparing || !(!active || (lastState == DapManager.State.SUSPENDED && !postMortem)));
        stop.setDisable(!active && !preparing);
        refreshStatus();
        refreshTooltips(); // the call stack's hint: how to cancel, not how to start
    }

    /** The state line while {@link #preparing} with no session yet; null for "Building…". */
    private @Nullable String preparingText;

    /** The runtime the session's program runs under, once its probe answers; {@code null} hides the chip. */
    public void setRuntime(com.editora.run.@Nullable RuntimeVersion version) {
        RunPanel.showRuntime(runtime, version);
    }

    /** The runtime chip's text, or "" while it is hidden. */
    String runtimeText() {
        return runtime.isVisible() ? runtime.getText() : "";
    }

    /** Records the file the session is debugging; shown beside the state while the session lives. */
    public void setSessionFile(String fileName) {
        this.sessionFile = fileName == null ? "" : fileName;
        refreshStatus();
    }

    /**
     * A launch that never started — its build failed — says so in the state line ({@code text}) until the next
     * launch: the last session's "Exited with code 0" stood beside the build's errors.
     */
    public void setLaunchRefused(@Nullable String text) {
        refused = text == null || text.isBlank() ? null : text;
        if (refused != null) {
            sessionFile = "";
        }
        refreshStatus();
    }

    /** The session opened a core dump: nothing runs, so Continue, the steps and Run to Cursor stay disabled. */
    private boolean postMortem;

    /**
     * What the session can do backward, set before {@link #setState}: {@code recordable}, it is GDB's and Record
     * Execution is offered; {@code recording}, GDB is recording; {@code reversible}, Step Back and Reverse Continue
     * work. Their buttons are there only in a session that can have them.
     */
    public void setBackward(boolean recordable, boolean recording, boolean reversible) {
        this.recordable = recordable;
        this.reversible = reversible;
        record.setSelected(recording);
        refreshBackward();
        refreshStatus();
    }

    private void refreshBackward() {
        boolean suspended = lastState == DapManager.State.SUSPENDED;
        boolean shown = recordable || reversible;
        for (ButtonBase b : List.of(stepBack, reverseContinue)) {
            b.setVisible(shown);
            b.setManaged(shown);
        }
        record.setVisible(recordable);
        record.setManaged(recordable);
        stepBack.setDisable(!suspended || !reversible || postMortem);
        reverseContinue.setDisable(!suspended || !reversible || postMortem);
        record.setDisable(!suspended);
    }

    /** Record Execution's toggle: shown in a GDB session, selected while GDB records. */
    private ToggleButton recordButton() {
        record.getStyleClass().addAll("flat", "debug-record");
        record.setGraphic(Icons.debugRecord());
        record.setFocusTraversable(false);
        Icons.name(record, tr("command.debug.toggleRecording"));
        record.setOnAction(e -> {
            record.setSelected(!record.isSelected()); // the session says when it records: setBackward
            actions.toggleRecording();
        });
        record.setVisible(false);
        record.setManaged(false);
        return record;
    }

    /** Whether the session is a core dump's ({@link #postMortem}); set before {@link #setState}. */
    public void setPostMortem(boolean postMortem) {
        this.postMortem = postMortem;
    }

    /** The state line of a launch its build stopped ({@link #setLaunchRefused}); null otherwise. */
    private @Nullable String refused;

    private void refreshStatus() {
        if (refused != null && lastState == DapManager.State.INACTIVE) {
            status.setText(refused);
            RunPanel.showSpinner(busy, preparing);
            return;
        }
        String state = stateText();
        if (breakpointsMuted) {
            state = state + " · " + tr("debugpanel.muted");
        }
        if (record.isVisible() && record.isSelected() && lastState != DapManager.State.INACTIVE) {
            state = state + " · " + tr("debugpanel.recording"); // GDB records: the program can go back over it
        }
        // The console keeps only its last characters; say so, as the Run console does.
        String trimNote = appender.trimmed() ? " " + tr("run.outputTrimmed", MAX_CONSOLE_CHARS) : "";
        status.setText((sessionFile.isEmpty() ? state : state + " — " + sessionFile) + trimNote);
        RunPanel.showSpinner(
                busy, preparing || lastState == DapManager.State.STARTING || lastState == DapManager.State.RUNNING);
    }

    /** The state line's state: how far the session has got, or the launch getting ready for it. */
    private String stateText() {
        boolean idle = lastState == DapManager.State.INACTIVE;
        if (postMortem && lastState == DapManager.State.SUSPENDED) {
            return stoppedException.isEmpty()
                    ? tr("debugpanel.state.core")
                    : tr("debugpanel.state.coreNamed", stoppedException);
        }
        if (stoppedOnException && lastState == DapManager.State.SUSPENDED) {
            return stoppedException.isEmpty()
                    ? tr("debugpanel.state.exception")
                    : tr("debugpanel.state.exceptionNamed", stoppedException);
        }
        if (stoppedOnMember != null && lastState == DapManager.State.SUSPENDED) {
            return tr(stoppedOnMember); // java-debug's own words for these stops: "function"/"data breakpoint"
        }
        if (lastState == DapManager.State.RUNNING && outputTrailing) {
            return tr("debugpanel.state.ending"); // the program has ended; its last output is arriving (choice 27)
        }
        if (idle && preparing) {
            return preparingText != null ? preparingText : tr("debugpanel.state.building"); // review 3, C204
        }
        if (idle && exitCode != null) {
            return tr("debugpanel.state.exited", exitCode);
        }
        if (lastState == DapManager.State.SUSPENDED && !stoppedIn.isEmpty() && !stoppedIn.equals(sessionFile)) {
            return tr("debugpanel.state.suspendedIn", stoppedIn); // a child process or worker, not its file (D109)
        }
        return tr("debugpanel.state." + lastState.name().toLowerCase(Locale.ROOT));
    }

    /**
     * Restart cannot repeat the session there is (it is attached to a build or test run): the button is
     * disabled and {@code reason} explains it on hover. {@code null} makes Restart follow the session state.
     */
    public void setRestartBlocked(@Nullable String reason) {
        String blocked = reason == null || reason.isBlank() ? null : reason;
        if (Objects.equals(blocked, restartBlocked)) {
            return;
        }
        restartBlocked = blocked;
        if (restartBlockedTip != null) {
            Tooltip.uninstall(restartHolder, restartBlockedTip);
            restartBlockedTip = null;
        }
        if (blocked != null) {
            restartBlockedTip = ControlNames.tooltip(blocked);
            Tooltip.install(restartHolder, restartBlockedTip);
        }
        restart.setAccessibleHelp(blocked);
        restart.setDisable(lastState == DapManager.State.INACTIVE || blocked != null);
    }

    /** Names the exception of the current exception stop ("IllegalStateException: boom") in the state line. */
    public void setStoppedException(String summary) {
        stoppedException = summary == null ? "" : summary;
        if (historyLive() && !stoppedException.isEmpty()) {
            stopHistory.recordException(stoppedException);
        }
        refreshStatus();
    }

    /**
     * The exception of the current exception stop, shown as the first row of Variables with its message under it
     *: the state line alone was all an exception stop said.
     */
    public void setExceptionInfo(DapModels.ExceptionInfo info) {
        exception = info == null || info.isEmpty() ? null : info;
        TreeItem<VarRow> root = variables.getRoot();
        if (root == null) {
            return;
        }
        root.getChildren().removeIf(i -> i.getValue() != null && i.getValue().kind() == Kind.EXCEPTION);
        if (exception != null) {
            boolean result = !root.getChildren().isEmpty()
                    && root.getChildren().getFirst().getValue() != null
                    && root.getChildren().getFirst().getValue().kind() == Kind.RESULT;
            root.getChildren().add(result ? 1 : 0, exceptionNode(exception));
        }
    }

    private static TreeItem<VarRow> exceptionNode(DapModels.ExceptionInfo info) {
        String type = info.type().isEmpty() ? tr("debugpanel.exception") : info.type();
        TreeItem<VarRow> node =
                new TreeItem<>(new VarRow(tr("debugpanel.exceptionRow", type), "", "", 0, 0, Kind.EXCEPTION));
        for (String line : info.message().split("\\R")) {
            if (!line.isBlank()) {
                node.getChildren().add(new TreeItem<>(new VarRow(line.strip(), "", "", 0, 0, Kind.EXCEPTION)));
            }
        }
        node.setExpanded(true);
        return node;
    }

    /** Mute Breakpoints turned on or off (the state line says "breakpoints muted" while it is on). */
    public void setBreakpointsMuted(boolean muted) {
        breakpointsMuted = muted;
        refreshStatus();
    }

    /** The program of the session that is ending exited with {@code code}: the state line keeps saying so. */
    public void setExitCode(int code) {
        exitCode = code;
        refreshStatus();
        refreshTooltips();
    }

    /** How long a resumed program runs before the last stop's stack and variables are cleared. */
    static final Duration STALE_STOP_DELAY = Duration.millis(600);

    /** Counts state changes, so a pending stale-stop clear knows it was overtaken. */
    private long runToken;

    /** Counts evaluations asked in the field: only the latest one's answer is shown. */
    private long evaluations;

    /** The program runs on: no stack, the Watches alone, and no thread marked "(paused)". */
    private void clearStaleStop() {
        stack.getItems().clear();
        allFrames = List.of();
        moreFrames = false;
        framesAsked++;
        variables.setRoot(idleRoot());
        selectedFrameId = -1;
        settingThreads = true;
        try {
            stoppedThreadId = -1;
            DapModels.ThreadInfo shown = threads.getValue();
            threads.setValue(null);
            threads.setValue(shown); // redrawn without "(paused)"
        } finally {
            settingThreads = false;
        }
    }

    // --- Threads view -------------------------------------------------------------------------------------

    private void buildThreadsView() {
        threadsToggle.getStyleClass().addAll("debug-threads-toggle", "small");
        threadsToggle.setFocusTraversable(false);
        ControlNames.tip(threadsToggle, tr("debugpanel.threadsViewTip"));
        threadsToggle.selectedProperty().addListener((o, was, on) -> showThreadsView(on));
        // The toggle's command, and the Console tab's (the Disassembly and Memory tabs have theirs).
        FocusCommands.bind(this, "debug.toggleThreadsView", threadsToggle::fire);
        FocusCommands.bind(this, "debug.showConsoleArea", () -> showArea(AREA_CONSOLE));
        threadList.getStyleClass().add("debug-stack");
        threadList.setVisible(false);
        Label empty = new Label(tr("debugpanel.noThreads"));
        empty.getStyleClass().add("debug-empty-hint");
        empty.setWrapText(true);
        threadList.setPlaceholder(empty);
        threadList.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(DapModels.ThreadStatus t, boolean empty) {
                super.updateItem(t, empty);
                setText(null);
                if (empty || t == null) {
                    setGraphic(null);
                    return;
                }
                Text name = new Text((t.shown() ? "▶ " : "") + DebugPanelText.threadName(t.name()));
                name.getStyleClass().add("debug-frame-name");
                if (t.shown()) {
                    name.getStyleClass().add("debug-thread-shown");
                }
                Text state = new Text("  " + tr(DebugPanelText.threadStateKey(t)));
                state.getStyleClass().add(t.paused() ? "debug-thread-paused" : "debug-frame-loc");
                setGraphic(CellNames.read(new TextFlow(name, state)));
            }
        });
        threadList.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                showSelectedThread();
            }
        });
        threadList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                showSelectedThread();
                e.consume();
            }
        });
        ContextMenu menu = new ContextMenu();
        menu.setOnShowing(e -> rebuildThreadMenu(menu));
        threadList.setContextMenu(menu);
        RowContextMenu.anchor(threadList, menu); // the Menu key / Shift+F10: at the selected thread's row
        threadsRefresh.setOnFinished(e -> refreshThreads());
    }

    /** The call stack's menu for the selected frame: its frame actions, then Copy Call Stack, Thread Dump, Parallel Stacks. */
    private List<MenuItem> stackMenuRows() {
        DapModels.StackFrameInfo f = stack.getSelectionModel().getSelectedItem();
        List<MenuItem> items = new ArrayList<>(
                f == null || StackFolding.isPlaceholder(f) ? List.of() : actions.stackMenuItems(f, allFrames));
        if (!allFrames.isEmpty()) {
            if (!items.isEmpty()) {
                items.add(new SeparatorMenuItem());
            }
            MenuItem copy = new MenuItem(tr("debugpanel.copyCallStack"));
            copy.setGraphic(Icons.copy());
            copy.setOnAction(ev -> copyCallStack());
            items.add(MenuChords.tag(copy, "debug.copyCallStack"));
            items.add(threadDumpItem());
            items.add(parallelStacksItem());
        }
        return items;
    }

    /**
     * Runs the row of one of this window's right-click menus (the Variables view's, the Threads view's, the call
     * stack's, the console's) that command {@code commandId} stands for, as choosing it would: the menu is built for
     * the selection as a right-click builds it, so the command does what the row would, and only where the row would
     * be offered. False when it would not be, or would be grayed out.
     */
    boolean runMenuRow(String commandId) {
        if ("debug.historyLive".equals(commandId)) { // the banner's link too, so offered on any row
            if (viewing == null) {
                return false;
            }
            leaveHistory();
            return true;
        }
        return MenuRows.fire(menuRows(), commandId);
    }

    /** The rows of this window's right-click menus as a right-click on the selection would build them now. */
    private List<MenuItem> menuRows() {
        ContextMenu vars = new ContextMenu();
        rebuildVarsMenu(vars);
        ContextMenu threads = new ContextMenu();
        rebuildThreadMenu(threads);
        List<MenuItem> rows = new ArrayList<>(vars.getItems());
        rows.addAll(threads.getItems());
        rows.addAll(stackMenuRows());
        rows.add(clearConsoleRow);
        return rows;
    }

    /**
     * What the status line says when command {@code commandId} did not run its row: the reason its row is grayed
     * for the selection (KBD-04), as the row's tooltip says it, or that the row is not offered here.
     */
    String rowRefusal(String commandId) {
        String title = DebugPanelText.bareTitle(tr("command." + commandId));
        String reason = MenuRows.reason(menuRows(), commandId);
        return reason == null
                ? tr("status.debug.rowNotOffered", title)
                : tr("status.commandUnavailable", title, reason);
    }

    /** The thread menu for the selected row: Show Frames and Resume Thread when it is suspended, else Pause Thread. */
    private void rebuildThreadMenu(ContextMenu menu) {
        menu.getItems().clear();
        DapModels.ThreadStatus t = threadList.getSelectionModel().getSelectedItem();
        if (t == null) {
            menu.getItems().addAll(goroutineItems()); // a Go session's list, even with no thread chosen
            return;
        }
        if (t.paused()) {
            MenuItem show = new MenuItem(tr("debugpanel.showFrames"));
            MenuChords.tag(show, "debug.showSelectedThreadFrames");
            show.setOnAction(e -> showSelectedThread());
            MenuItem resume = new MenuItem(tr("debugpanel.resumeThread"));
            MenuChords.tag(resume, "debug.resumeSelectedThread");
            resume.setGraphic(Icons.run());
            resume.setOnAction(e -> actions.resumeThread(t.id()));
            menu.getItems().addAll(show, resume);
        } else {
            MenuItem pause = new MenuItem(tr("debugpanel.pauseThread"));
            MenuChords.tag(pause, "debug.pauseSelectedThread");
            pause.setGraphic(Icons.debugPause());
            pause.setOnAction(e -> actions.pauseThread(t.id()));
            menu.getItems().add(pause);
        }
        if (actions.canTerminateThreads()) {
            // VS Code's Terminate Thread, where the adapter offers it (CodeLLDB, netcoredbg, js-debug's workers).
            MenuItem terminate = new MenuItem(tr("debugpanel.terminateThread"));
            MenuChords.tag(terminate, "debug.terminateSelectedThread");
            terminate.setGraphic(Icons.debugStop());
            terminate.setOnAction(e -> terminateThread(t));
            menu.getItems().add(terminate);
        }
        menu.getItems().addAll(new SeparatorMenuItem(), threadDumpItem(), parallelStacksItem());
        menu.getItems().addAll(goroutineItems());
    }

    /**
     * A Go session's Hide Runtime Goroutines and Filter Goroutines… (GoLand's and VS Code's goroutine options, through
     * Delve's own), after a separator; none for another language.
     */
    private List<MenuItem> goroutineItems() {
        if (!DebugLanguages.GO.id().equals(actions.language())) {
            return List.of();
        }
        CheckMenuItem hide = new CheckMenuItem(tr("debugpanel.hideRuntimeGoroutines"));
        hide.setSelected(actions.runtimeGoroutinesHidden());
        hide.setOnAction(e -> actions.toggleRuntimeGoroutines());
        MenuChords.tag(hide, "debug.toggleRuntimeGoroutines");
        MenuItem filter = new MenuItem(tr("debugpanel.filterGoroutines"));
        filter.setOnAction(e -> actions.filterGoroutines());
        MenuChords.tag(filter, "debug.filterGoroutines");
        return List.of(new SeparatorMenuItem(), hide, filter);
    }

    /** Terminate Thread: {@code thread} ended, after a question that names it (it cannot be taken back). */
    private void terminateThread(DapModels.ThreadStatus thread) {
        if (Confirm.ask(owner(), terminateThreadQuestion(thread.name()))) {
            actions.terminateThread(thread.id());
        }
    }

    /** The question before thread {@code name} is ended. Pure. */
    static Confirm.Question terminateThreadQuestion(String name) {
        return new Confirm.Question(
                tr("debugpanel.terminateThread.title"),
                null,
                tr("debugpanel.terminateThread.confirm", name),
                tr("confirm.action.terminate"));
    }

    /** Thread Dump…, in the Threads view's menu and the call stack's. */
    private MenuItem threadDumpItem() {
        MenuItem dump = new MenuItem(tr("debugpanel.threadDump"));
        dump.setOnAction(e -> actions.threadDump());
        return MenuChords.tag(dump, "debug.threadDump");
    }

    /** Parallel Stacks…, beside Thread Dump in the Threads view's menu and the call stack's. */
    private MenuItem parallelStacksItem() {
        MenuItem item = new MenuItem(tr("debugpanel.parallelStacks"));
        item.setOnAction(e -> actions.parallelStacks());
        return MenuChords.tag(item, "debug.parallelStacks");
    }

    /** Shows the frames of the selected thread when it is suspended (Enter, a double-click, Show Frames). */
    private void showSelectedThread() {
        DapModels.ThreadStatus t = threadList.getSelectionModel().getSelectedItem();
        if (t == null || !t.paused()) {
            return;
        }
        threadsToggle.setSelected(false);
        if (!t.shown()) {
            actions.showThread(t);
        }
    }

    /** Whether the Threads view is shown in place of the frames. */
    boolean threadsShown() {
        return threadsToggle.isSelected();
    }

    /** Shows the Threads view ({@code true}) or the frames. */
    void showThreadsView(boolean on) {
        if (threadsToggle.isSelected() != on) {
            threadsToggle.setSelected(on); // comes back here through its listener
            return;
        }
        threadList.setVisible(on);
        stack.setVisible(!on);
        threads.setVisible(!on); // still managed: the header row keeps its height (and the toggle its place)
        if (stackTitle != null) {
            stackTitle.setText(tr(on ? "debugpanel.threadsTitle" : "debugpanel.callStack"));
        }
        if (on) {
            refreshThreads();
            threadList.requestFocus();
        } else {
            threadsRefresh.stop();
        }
    }

    /**
     * A thread started or ended: the Threads view, when shown, lists them again (at most every 250 ms). A throttle, not
     * a debounce: a pool that starts and ends threads more often than that would otherwise never be listed again.
     */
    public void threadsChanged() {
        if (threadsShown() && threadsRefresh.getStatus() != Animation.Status.RUNNING) {
            threadsRefresh.playFromStart();
        }
    }

    /** Lists the threads again, keeping the selected one selected. */
    void refreshThreads() {
        if (lastState == DapManager.State.INACTIVE) {
            threadList.getItems().clear();
            return;
        }
        actions.threadStatuses(list -> {
            DapModels.ThreadStatus selected = threadList.getSelectionModel().getSelectedItem();
            List<DapModels.ThreadStatus> shown = DebugPanelText.visibleThreadStatuses(list);
            threadList.getItems().setAll(shown);
            if (selected != null) {
                for (DapModels.ThreadStatus t : shown) {
                    if (t.id() == selected.id()) {
                        threadList.getSelectionModel().select(t);
                        break;
                    }
                }
            }
        });
    }

    /** The Threads view's list (test read). */
    ListView<DapModels.ThreadStatus> threadList() {
        return threadList;
    }

    /** Fills the thread dropdown and selects {@code currentThreadId} without re-fetching its stack. */
    public void setThreads(List<DapModels.ThreadInfo> list, int currentThreadId) {
        settingThreads = true;
        try {
            stoppedThreadId = currentThreadId;
            // The JVM's own housekeeping threads left out, the stopped one first and marked.
            list = DebugPanelText.visibleThreads(list, currentThreadId);
            threads.getItems().setAll(list);
            for (DapModels.ThreadInfo t : list) {
                if (t.id() == currentThreadId) {
                    threads.setValue(t);
                    break;
                }
            }
            if (list.isEmpty()) {
                threads.setValue(null);
            }
        } finally {
            settingThreads = false;
        }
    }

    /**
     * Shows the suspended thread's call stack, selects the top frame and reports it through
     * {@link Actions#selectFrame} — on <em>every</em> call. The report must not ride on the selection
     * listener: a stop whose top frame {@code equals()} the previous one (debugpy reuses frame ids, so a
     * re-hit breakpoint is the identical record) leaves the selected item unchanged, the listener silent, and
     * the variables and execution line on the previous stop's values.
     */
    public void setCallStack(List<DapModels.StackFrameInfo> frames) {
        setCallStack(frames, 0);
    }

    /** As {@link #setCallStack(List)}, selecting frame {@code selected} — the topmost one that has source. */
    public void setCallStack(List<DapModels.StackFrameInfo> frames, int selected) {
        setCallStack(frames, selected, frames.size(), false);
    }

    /**
     * As {@link #setCallStack(List, int)}, for the top {@code frames} of a stack {@code depth} frames deep; {@code more}:
     * the Call Stack lists a row that asks for the frames below them ({@link Actions#moreFrames}).
     */
    public void setCallStack(List<DapModels.StackFrameInfo> frames, int selected, int depth, boolean more) {
        int index = Math.max(0, Math.min(selected, frames.size() - 1));
        framesDepth = Math.max(depth, frames.size());
        // An adapter that sends no totalFrames gives a full page and "more": its depth is only the frames had so far.
        depthKnown = !(more && depth <= frames.size());
        moreFrames = more && !frames.isEmpty();
        framesAsked++;
        if (historyStopPending && lastState == DapManager.State.SUSPENDED) {
            historyStopPending = false;
            stopStamp = STAMPS.incrementAndGet();
            stopHistory.newStop(historyReason, LocalTime.now(), historyThreadId, frames, index, framesDepth);
            refreshHistoryControls();
        }
        allFrames = List.copyOf(frames);
        framesExpanded = false;
        showFrames(index);
        Path at = frames.isEmpty() ? null : frames.get(index).file();
        // DebugValues.sourceName: a jdt:// frame's last segment is a piece of its query.
        String in = at == null ? "" : DebugValues.sourceName(at);
        if (!in.isEmpty()) {
            evalField.setLanguageFile(in); // the evaluate field highlights in the language stopped in
        }
        if (!in.equals(stoppedIn)) {
            stoppedIn = in;
            refreshStatus();
        }
        if (!frames.isEmpty()) {
            reportFrame(frames.get(index));
        }
    }

    /** The file of the frame the program stopped in ("" when none), named when it is not the session's file. */
    private String stoppedIn = "";

    /** Every frame of the stack shown, folded rows included in {@link StackFolding} form or not. */
    private List<DapModels.StackFrameInfo> allFrames = List.of();

    /** How deep the stack shown is: more than {@link #allFrames} while only its top was fetched. */
    private int framesDepth;

    /** Whether {@link #framesDepth} is the stack's real depth at this stop (the adapter said how deep it is). */
    private boolean depthKnown = true;

    /**
     * The depth part of a frame's changed-values key: counted from the bottom when the stack's depth is known (a
     * frame keeps its key from stop to stop as calls come and go above it), else from the top. Counted from the bottom
     * of only the frames fetched, the key moved when more frames were listed, and recursive calls at different real
     * depths shared one. -1 for a frame not listed. Pure.
     */
    static int frameDepthKey(int index, boolean depthKnown, int depth) {
        if (index < 0) {
            return -1;
        }
        return depthKnown ? depth - index : -(index + 2);
    }

    /** Whether the stack shown has frames below {@link #allFrames} that can be asked for. */
    private boolean moreFrames;

    /** Counts the stacks shown, so that frames asked for one are not added to the next. */
    private long framesAsked;

    /** The call stack shown, top first (every frame, folded or not). */
    List<DapModels.StackFrameInfo> callStack() {
        return allFrames;
    }

    /** Selects the listed frame {@code frameId} (reported like a click); false when it is not listed. */
    boolean selectFrameById(int frameId) {
        for (DapModels.StackFrameInfo f : stack.getItems()) {
            if (f.id() == frameId && !StackFolding.isPlaceholder(f)) {
                stack.getSelectionModel().select(f);
                return true;
            }
        }
        return false;
    }

    /** Whether the user unfolded this stack's runtime frames (until the next stop). */
    private boolean framesExpanded;

    /** Lists {@link #allFrames} — folded unless {@link #framesExpanded} — with frame {@code index} selected. */
    private void showFrames(int index) {
        StackFolding.Shown shown = StackFolding.fold(allFrames, index, framesExpanded);
        settingStack = true;
        try {
            if (moreFrames) {
                List<DapModels.StackFrameInfo> rows = new ArrayList<>(shown.rows());
                rows.add(StackFolding.moreRow(framesDepth > allFrames.size() ? framesDepth - allFrames.size() : -1));
                stack.getItems().setAll(rows);
            } else {
                stack.getItems().setAll(shown.rows());
            }
            if (!shown.rows().isEmpty()) {
                int row = shown.selectedRow();
                stack.getSelectionModel().clearAndSelect(row);
                if (row > 0) {
                    stack.scrollTo(row - 1); // the selected frame in view, with the one it was called from
                }
            }
        } finally {
            settingStack = false;
        }
    }

    /**
     * The "more frames" row was chosen: the frames below the ones listed are asked for and listed under them,
     * {@code previous} (the frame selected before) still selected.
     */
    private void loadMoreFrames(DapModels.@Nullable StackFrameInfo previous) {
        loadMoreFrames(previous, null);
    }

    /** As above; {@code then} runs once they are listed (not when another stack is shown meanwhile). */
    private void loadMoreFrames(DapModels.@Nullable StackFrameInfo previous, @Nullable Runnable then) {
        if (!moreFrames) {
            if (then != null) {
                then.run();
            }
            return;
        }
        moreFrames = false; // asked once: the row goes while the answer comes
        long asked = framesAsked;
        int index = previous == null ? 0 : Math.max(0, allFrames.indexOf(previous));
        showFrames(index);
        actions.moreFrames(allFrames.size(), page -> {
            if (asked != framesAsked) {
                return; // another stack is shown now
            }
            if (viewing != null || page == DapModels.StackPage.EMPTY) {
                // An earlier stop is shown (Back to Live lists this stack again), or the adapter could not say: the
                // row comes back, else the stack stayed cut at its first page and Copy Stack copied only that.
                moreFrames = true;
                if (viewing == null) {
                    showFrames(index);
                }
                return;
            }
            DapModels.StackFrameInfo selected = stack.getSelectionModel().getSelectedItem();
            List<DapModels.StackFrameInfo> all = new ArrayList<>(allFrames);
            all.addAll(page.frames());
            allFrames = List.copyOf(all);
            framesDepth = Math.max(page.depth(), allFrames.size());
            moreFrames = page.more() && !page.frames().isEmpty();
            int keep = selected == null || StackFolding.isPlaceholder(selected) ? index : allFrames.indexOf(selected);
            showFrames(Math.max(0, keep));
            if (then != null) {
                then.run();
            }
        });
    }

    /** A fold row was chosen: every frame is listed, {@code previous} (the frame selected before) still selected. */
    private void expandFrames(DapModels.@Nullable StackFrameInfo previous) {
        if (framesExpanded) {
            return;
        }
        framesExpanded = true;
        int index = previous == null ? 0 : Math.max(0, allFrames.indexOf(previous));
        showFrames(index);
    }

    /**
     * Why the program is suspended, as the adapter's stop event named it ({@code null} when it is not). Only an
     * exception stop is called out: it otherwise looks exactly like a breakpoint hit on the same line.
     */
    public void setStopReason(@Nullable String reason) {
        historyReason = reason == null ? "" : reason;
        String member = "function breakpoint".equals(reason)
                ? "debugpanel.state.methodBreakpoint"
                : "data breakpoint".equals(reason)
                        ? (actions.watchesAddresses()
                                ? "debugpanel.state.dataBreakpoint"
                                : "debugpanel.state.fieldWatchpoint")
                        : null;
        if (!Objects.equals(member, stoppedOnMember)) {
            stoppedOnMember = member;
            refreshStatus();
        }
        boolean exception = "exception".equals(reason);
        boolean named = !stoppedException.isEmpty();
        if (!exception) {
            this.exception = null; // the exception row belongs to the exception stop only
        }
        stoppedException = ""; // a new stop (or none): the exception of the previous one is not this one's
        if (exception != stoppedOnException || named) {
            stoppedOnException = exception;
            refreshStatus();
        }
    }

    /** The listed frame selected, by its place in the stack (0: the top); 0 when none is. */
    int selectedFrameIndex() {
        DapModels.StackFrameInfo f = stack.getSelectionModel().getSelectedItem();
        int index = f == null ? -1 : allFrames.indexOf(f);
        return Math.max(0, index);
    }

    /**
     * The adapter said the values shown went stale ({@code invalidated}: a Set Value with side effects, a goroutine
     * relabelled): the selected frame's variables are asked for again, the tree's expansion kept as at a step.
     */
    void valuesInvalidated() {
        DapModels.StackFrameInfo f = stack.getSelectionModel().getSelectedItem();
        if (f != null && viewing == null && lastState == DapManager.State.SUSPENDED && !StackFolding.isPlaceholder(f)) {
            reportFrame(f);
        }
    }

    /** The thread shown in the dropdown, or -1. */
    int selectedThreadId() {
        DapModels.ThreadInfo t = threads.getValue();
        return t == null ? -1 : t.id();
    }

    /** Shows {@code threadId} in the dropdown without reporting a selection (the caller loads its stack). */
    void showThread(int threadId) {
        int stopped = stoppedThreadId;
        setThreads(List.copyOf(threads.getItems()), threadId);
        stoppedThreadId = stopped;
    }

    /** Replaces the variables tree with the Watches node + the selected frame's scopes (each lazily
     *  expandable); watches re-evaluate against the newly selected frame. */
    public void setScopes(List<DapModels.ScopeInfo> scopes) {
        boolean history = viewing != null; // an earlier stop is shown: the live tree is replaced aside, not on screen
        if (!history) {
            scopeRows.clear();
            rememberTreeState();
        }
        TreeItem<VarRow> old = history ? liveRoot : variables.getRoot();
        TreeItem<VarRow> root = new TreeItem<>();
        root.getChildren().add(buildWatchesNode());
        int offset = 1;
        if (exception != null) {
            root.getChildren().addFirst(exceptionNode(exception));
            offset = 2;
        }
        if (resultItem != null) {
            root.getChildren().addFirst(resultItem); // the evaluation stays while the stop lasts (B205's refresh too)
            offset++;
        }
        for (DapModels.ScopeInfo s : scopes) {
            TreeItem<VarRow> item = lazyItem(new VarRow(s.name(), "", "", s.variablesReference(), 0, Kind.SCOPE));
            root.getChildren().add(item);
        }
        if (history) {
            liveRoot = root; // what Back to Live shows: this stop's values as they are now
            for (int i = 0; i < scopes.size(); i++) {
                Boolean was = scopeExpanded(old, scopes.get(i).name());
                root.getChildren()
                        .get(i + offset)
                        .setExpanded(was != null ? was : !scopes.get(i).expensive());
            }
            return;
        }
        variables.setRoot(root);
        // Expanded only once the scope is in the tree: its children load on expansion and restore the
        // remembered rows by their path from the root.
        for (int i = 0; i < scopes.size(); i++) {
            TreeItem<VarRow> item = root.getChildren().get(i + offset);
            Boolean was = scopeExpanded(old, scopes.get(i).name());
            item.setExpanded(was != null ? was : !scopes.get(i).expensive());
            restoreSelection(item);
        }
        loadAutos(root, scopeExpanded(old, tr("debugpanel.autos")));
    }

    /**
     * The Autos of the frame shown ({@link com.editora.dap.AutoExpressions}, as Visual Studio's): its line and the one
     * before are read off the FX thread (PERF-01); a node goes last in the tree — while {@code root} is still the tree
     * shown — and its variables and member chains are evaluated as watches are once it is open, keeping those the
     * adapter could evaluate.
     */
    private void loadAutos(TreeItem<VarRow> root, @Nullable Boolean wasExpanded) {
        DapModels.StackFrameInfo frame = allFrames.stream()
                .filter(f -> f.id() == selectedFrameId)
                .findFirst()
                .orElse(allFrames.isEmpty() ? null : allFrames.getFirst());
        Path file = frame == null ? null : frame.file();
        if (frame == null || file == null || frame.line() < 0 || file.getFileSystem() != FileSystems.getDefault()) {
            return; // code without a file here (a sourceReference, a host's file): no Autos
        }
        int line = frame.line();
        int frameId = frame.id();
        OpenText open = actions.tabText(file);
        String language = open != null && !open.language().isBlank() ? open.language() : actions.language();
        OffFx.then(
                "debug-autos",
                () -> {
                    String text;
                    if (open != null) {
                        text = open.text(); // the tab's lines, which the stop's line number is of
                    } else if (Files.size(file) > AUTOS_MAX_FILE) {
                        return List.<String>of();
                    } else {
                        text = Files.readString(file);
                    }
                    String[] lines = AutoExpressions.linesAround(text, line);
                    return AutoExpressions.of(language, lines[0], lines[1]);
                },
                a -> {
                    List<String> exprs = a.value();
                    if (exprs == null || exprs.isEmpty() || variables.getRoot() != root || viewing != null) {
                        return; // another stop, or an earlier one is shown
                    }
                    TreeItem<VarRow> node =
                            new TreeItem<>(new VarRow(tr("debugpanel.autos"), "", "", 0, 0, Kind.SCOPE));
                    // Last and closed until asked for: its values are evaluated only once it is open (each is an
                    // evaluate request), and it stays open from stop to stop once it is (remembered as a scope is).
                    TreeItem<VarRow> pending = new TreeItem<>(new VarRow("…", "", "", 0, 0, Kind.AUTO));
                    node.getChildren().add(pending);
                    root.getChildren().add(node);
                    Runnable evaluate = () -> evaluateAutos(root, node, pending, exprs, frameId);
                    if (Boolean.TRUE.equals(wasExpanded)) {
                        node.setExpanded(true);
                        evaluate.run();
                    } else {
                        node.expandedProperty().addListener(new ChangeListener<>() {
                            @Override
                            public void changed(ObservableValue<? extends Boolean> o, Boolean was, Boolean now) {
                                if (now) {
                                    node.expandedProperty().removeListener(this);
                                    evaluate.run();
                                }
                            }
                        });
                    }
                });
    }

    /** Evaluates the Autos' {@code exprs} into {@code node}, in their order on the lines, dropping what fails. */
    private void evaluateAutos(
            TreeItem<VarRow> root, TreeItem<VarRow> node, TreeItem<VarRow> pending, List<String> exprs, int frameId) {
        int[] answered = {0};
        for (String expr : exprs) {
            actions.evaluateAuto(expr, frameId, r -> {
                if (variables.getRoot() != root) {
                    return; // another stop
                }
                if (++answered[0] == exprs.size()) {
                    node.getChildren().remove(pending);
                }
                if (r.failed()) {
                    return; // not a value here (a type, a module): left out
                }
                int index = 0; // answers come in any order: each goes where its expression is
                while (index < node.getChildren().size()
                        && node.getChildren().get(index) != pending
                        && exprs.indexOf(
                                        node.getChildren().get(index).getValue().name())
                                < exprs.indexOf(expr)) {
                    index++;
                }
                TreeItem<VarRow> row = lazyItem(new VarRow(
                        expr,
                        r.result(),
                        r.type() == null ? "" : r.type(),
                        r.variablesReference(),
                        0,
                        Kind.AUTO,
                        r.namedVariables(),
                        r.indexedVariables(),
                        false));
                node.getChildren().add(index, row);
                noteValue(row);
                restoreState(row);
            });
        }
    }

    /** A source file larger than this has no Autos (its two lines are not worth reading it whole). */
    private static final long AUTOS_MAX_FILE = 4L * 1024 * 1024;

    /** Whether the scope called {@code name} was expanded in the tree being replaced, or null if not there. */
    private static @Nullable Boolean scopeExpanded(@Nullable TreeItem<VarRow> oldRoot, String name) {
        if (oldRoot != null) {
            for (int i = 0; i < oldRoot.getChildren().size(); i++) {
                TreeItem<VarRow> scope = oldRoot.getChildren().get(i);
                if (scope.getValue() != null
                        && scope.getValue().kind() == Kind.SCOPE
                        && scope.getValue().name().equals(name)) {
                    return scope.isExpanded();
                }
            }
        }
        return null;
    }

    /** The variables tree with only the Watches node: what is shown while nothing is suspended. */
    private TreeItem<VarRow> idleRoot() {
        TreeItem<VarRow> root = new TreeItem<>();
        root.getChildren().add(buildWatchesNode());
        if (resultItem != null) {
            root.getChildren().addFirst(resultItem); // "evaluates only while paused", said where it was asked
        }
        return root;
    }

    // --- expansion + selection carried across a tree replacement -----------------------------------

    /** The row names from the top-level node down to {@code item}. */
    private static List<String> pathOf(TreeItem<VarRow> item) {
        LinkedList<String> path = new LinkedList<>();
        for (TreeItem<VarRow> i = item; i != null && i.getValue() != null; i = i.getParent()) {
            path.addFirst(i.getValue().name());
        }
        return List.copyOf(path);
    }

    private void rememberTreeState() {
        Set<List<String>> expanded = new HashSet<>();
        TreeItem<VarRow> root = variables.getRoot();
        if (root != null) {
            for (TreeItem<VarRow> top : root.getChildren()) {
                collectExpanded(top, expanded);
            }
        }
        TreeItem<VarRow> selected = variables.getSelectionModel().getSelectedItem();
        // An empty tree (a new session's first stop) has nothing to say: keep what the last one remembered.
        if (!expanded.isEmpty() || selected != null) {
            expandWanted = expanded;
            selectWanted = selected == null ? null : pathOf(selected);
        }
    }

    private static void collectExpanded(TreeItem<VarRow> item, Set<List<String>> out) {
        VarRow row = item.getValue();
        if (row == null || !item.isExpanded() || item.isLeaf()) {
            return;
        }
        if (row.kind() == Kind.VARIABLE
                || row.kind() == Kind.WATCH
                || row.kind() == Kind.RESULT
                || row.kind() == Kind.AUTO) {
            out.add(pathOf(item));
        }
        for (TreeItem<VarRow> child : item.getChildren()) {
            collectExpanded(child, out);
        }
    }

    /** Re-expands / re-selects {@code item} if it is one of the rows remembered from the replaced tree. */
    private void restoreState(TreeItem<VarRow> item) {
        if (!item.isLeaf() && !expandWanted.isEmpty() && expandWanted.contains(pathOf(item))) {
            item.setExpanded(true); // loads its children, which restores the level below in turn
        }
        restoreSelection(item);
    }

    private void restoreSelection(TreeItem<VarRow> item) {
        if (selectWanted != null && selectWanted.equals(pathOf(item))) {
            selectWanted = null;
            variables.getSelectionModel().select(item);
        }
    }

    // --- Watches ---------------------------------------------------------------------------------

    /** Injects the in-scene prompt used by the Add/Edit Watch (and Set Value) dialogs. */
    public void setPrompt(OverlayInput.Prompt prompt) {
        this.prompt = prompt;
    }

    /** Injects the Add / Edit Watch prompt whose field completes expressions; null falls back to the plain one. */
    public void setExpressionPrompt(OverlayInput.Prompt prompt) {
        this.expressionPrompt = prompt;
    }

    private OverlayInput.@Nullable Prompt watchPrompt() {
        return expressionPrompt != null ? expressionPrompt : prompt;
    }

    /** The current watch expressions, in display order (persisted by the controller). */
    public List<String> getWatches() {
        return List.copyOf(watches);
    }

    /** Replaces the watch list (session restore / project switch); refreshes the tree if showing. */
    public void setWatches(List<String> list) {
        watches.clear();
        if (list != null) {
            list.stream().filter(w -> w != null && !w.isBlank()).forEach(watches::add);
        }
        pausedWatches.retainAll(watches);
        refreshWatchesNode();
    }

    public void setOnWatchesChanged(Runnable r) {
        this.onWatchesChanged = r == null ? () -> {} : r;
    }

    /** The Watches tree node: one row per expression (evaluated async against the selected frame,
     *  expandable when the result is structured) + the trailing "+ Add watch…" action row. */
    private TreeItem<VarRow> buildWatchesNode() {
        TreeItem<VarRow> node = new TreeItem<>(new VarRow(tr("debugpanel.watches"), "", "", 0, 0, Kind.SCOPE));
        node.setExpanded(true);
        boolean suspended = lastState == DapManager.State.SUSPENDED;
        for (String expr : watches) {
            boolean paused = pausedWatches.contains(expr) && !evaluatedOnce.contains(expr);
            TreeItem<VarRow> item = new TreeItem<>(
                    paused
                            ? new VarRow(expr, "", "", 0, 0, Kind.WATCH, 0, 0, false, DapModels.ValueNote.PAUSED)
                            : new VarRow(expr, suspended ? "…" : "", "", 0, 0, Kind.WATCH));
            node.getChildren().add(item);
            if (suspended && !paused) {
                actions.evaluateWatch(expr, selectedFrameId, r -> {
                    int idx = node.getChildren().indexOf(item);
                    if (idx >= 0) {
                        boolean wasSelected = variables.getSelectionModel().getSelectedItem() == item;
                        TreeItem<VarRow> evaluated = lazyItem(new VarRow(
                                expr,
                                r.result(),
                                r.type() == null ? "" : r.type(),
                                r.variablesReference(),
                                0,
                                Kind.WATCH,
                                r.namedVariables(),
                                r.indexedVariables(),
                                r.failed()));
                        node.getChildren().set(idx, evaluated);
                        noteValue(evaluated);
                        if (wasSelected) {
                            variables.getSelectionModel().select(evaluated);
                        }
                        restoreState(evaluated);
                    }
                });
            }
        }
        node.getChildren().add(new TreeItem<>(new VarRow(tr("debugpanel.addWatch"), "", "", 0, 0, Kind.ADD_WATCH)));
        return node;
    }

    /** Rebuilds just the Watches node in place (after add/edit/remove or a session-restore). */
    private void refreshWatchesNode() {
        // While an earlier stop is shown, the live tree is set aside: it is the one whose watches change.
        TreeItem<VarRow> root = viewing != null ? liveRoot : variables.getRoot();
        if (viewing != null && (root == null || root.getChildren().isEmpty())) {
            return; // the live tree is built again on the way back
        }
        if (root == null || root.getChildren().isEmpty()) {
            variables.setRoot(idleRoot());
            return;
        }
        int watchesAt = 0;
        while (watchesAt < root.getChildren().size() - 1
                && root.getChildren().get(watchesAt).getValue() != null
                && (root.getChildren().get(watchesAt).getValue().kind() == Kind.EXCEPTION
                        || root.getChildren().get(watchesAt).getValue().kind() == Kind.RESULT)) {
            watchesAt++;
        }
        root.getChildren().set(watchesAt, buildWatchesNode());
    }

    private @Nullable VarRow selectedRow() {
        TreeItem<VarRow> sel = variables.getSelectionModel().getSelectedItem();
        return sel == null ? null : sel.getValue();
    }

    /** Rebuilds the variables-tree context menu for the selected row's kind. */
    private void rebuildVarsMenu(ContextMenu menu) {
        menu.getItems().clear();
        VarRow row = selectedRow();
        if (viewing != null) {
            historyVarsMenu(menu, row); // an earlier stop's values: read, copied, followed through the stops
            return;
        }
        if (row != null && row.kind() == Kind.WATCH) {
            MenuItem edit = new MenuItem(tr("debugpanel.editWatch"));
            MenuChords.tag(edit, "debug.editSelectedWatch");
            edit.setGraphic(Icons.edit());
            edit.setOnAction(e -> editWatchPrompt(row.name()));
            MenuItem remove = new MenuItem(tr("debugpanel.removeWatch"));
            MenuChords.tag(remove, "debug.removeSelectedWatch");
            remove.setGraphic(Icons.remove());
            remove.getStyleClass().add("danger"); // a destructive row reads red
            remove.setOnAction(e -> removeWatch(row.name()));
            menu.getItems().addAll(edit, remove);
            // IntelliJ's Pause Watch: kept in the list, not evaluated at each stop (an expensive or side-effecting
            // watch); Evaluate Once gives its value at this stop without resuming it.
            boolean paused = pausedWatches.contains(row.name());
            MenuItem pause = new MenuItem(tr(paused ? "debugpanel.resumeWatch" : "debugpanel.pauseWatch"));
            MenuChords.tag(pause, "debug.pauseSelectedWatch");
            pause.setOnAction(e -> setWatchPaused(row.name(), !paused));
            menu.getItems().add(pause);
            if (paused && lastState == DapManager.State.SUSPENDED && !evaluatedOnce.contains(row.name())) {
                MenuItem once = new MenuItem(tr("debugpanel.evaluateOnce"));
                MenuChords.tag(once, "debug.evaluateSelectedWatchOnce");
                once.setOnAction(e -> evaluateWatchOnce(row.name()));
                menu.getItems().add(once);
            }
            if (settableWatch(row)) {
                MenuItem set = new MenuItem(tr("debugpanel.setValue"));
                set.setGraphic(Icons.edit());
                set.setOnAction(e -> setValuePrompt());
                MenuChords.tag(set, "debug.setValue");
                menu.getItems().add(set);
            }
        }
        if (row != null && row.kind() == Kind.VARIABLE && row.parentRef() > 0) {
            MenuItem set = new MenuItem(tr("debugpanel.setValue"));
            set.setGraphic(Icons.edit());
            set.setOnAction(e -> setValuePrompt());
            MenuChords.tag(set, "debug.setValue");
            menu.getItems().add(set);
        }
        if (row != null
                && (row.kind() == Kind.VARIABLE
                        || row.kind() == Kind.WATCH
                        || row.kind() == Kind.EXCEPTION
                        || row.kind() == Kind.RESULT
                        || row.kind() == Kind.AUTO)) {
            // Review C7: a value could not be copied at all, and Add Watch started from an empty prompt.
            MenuItem copyValue = new MenuItem(tr("debugpanel.copyValue"));
            MenuChords.tag(copyValue, "debug.copySelectedValue");
            VarRow shownRow = shownOf(row);
            copyValue.setOnAction(e -> copyToClipboard(
                    row.kind() == Kind.EXCEPTION ? row.name() : DebugPanelText.copyValue(shownRow.value())));
            menu.getItems().add(copyValue);
            if (row.kind() != Kind.EXCEPTION) {
                MenuItem copyName = new MenuItem(tr("debugpanel.copyName"));
                MenuChords.tag(copyName, "debug.copySelectedName");
                copyName.setOnAction(e -> copyToClipboard(row.name()));
                menu.getItems().add(copyName);
            }
            MenuItem valueHistory = valueHistoryItem();
            if (valueHistory != null && row.kind() != Kind.EXCEPTION && row.kind() != Kind.RESULT) {
                menu.getItems().add(valueHistory);
            }
            if (row.kind() == Kind.RESULT) {
                MenuItem toWatches =
                        new MenuItem(tr("debugpanel.addToWatches", DebugPanelText.oneLine(row.name(), 60)));
                MenuChords.tag(toWatches, "debug.watchSelected");
                toWatches.setGraphic(Icons.newFile());
                toWatches.setOnAction(e -> addWatchExpression(row.name()));
                MenuItem clearResult = new MenuItem(tr("debugpanel.clearResult"));
                MenuChords.tag(clearResult, "debug.clearResult");
                clearResult.setOnAction(e -> clearResult());
                menu.getItems().addAll(toWatches, clearResult);
            }
            if (row.kind() == Kind.VARIABLE) {
                String expression = expression(variables.getSelectionModel().getSelectedItem());
                // VS Code's Copy as Expression: what evaluates to this value in the stopped frame, for a watch,
                // a condition or the console.
                MenuItem copyExpression = new MenuItem(tr("debugpanel.copyExpression"));
                MenuChords.tag(copyExpression, "debug.copySelectedExpression");
                copyExpression.setOnAction(e -> copyToClipboard(expression));
                menu.getItems().add(copyExpression);
                MenuItem toWatches = new MenuItem(tr("debugpanel.addToWatches", expression));
                MenuChords.tag(toWatches, "debug.watchSelected");
                toWatches.setGraphic(Icons.newFile());
                toWatches.setOnAction(e -> addWatchPrompt(expression));
                menu.getItems().add(toWatches);
                if (actions.canViewMemory()) {
                    // VS Code's View Binary Data, Visual Studio's Memory window at a variable.
                    MenuItem viewMemory = new MenuItem(tr("debugpanel.viewMemory"));
                    MenuChords.tag(viewMemory, "debug.viewSelectedMemory");
                    viewMemory.setOnAction(e -> actions.viewMemory(expression));
                    menu.getItems().add(viewMemory);
                }
                if (row.parentRef() > 0 && actions.canWatchField()) {
                    // IntelliJ's and VS Code's "Break When Value Changes": a watchpoint on the field this row is
                    MenuItem watchField = new MenuItem(tr("debugpanel.watchField"));
                    MenuChords.tag(watchField, "debug.watchSelectedField");
                    watchField.setOnAction(e -> actions.watchField(row.parentRef(), row.name()));
                    menu.getItems().add(watchField);
                }
            }
            if (row.kind() != Kind.EXCEPTION
                    && DebugTypeSource.parse(row.type(), row.value()) != null
                    && actions.canJumpToType()) {
                // IntelliJ's Jump to Type Source: the class of the value, which may be a subclass of the declared one.
                MenuItem jumpToType = new MenuItem(tr("debugpanel.jumpToTypeSource"));
                MenuChords.tag(jumpToType, "debug.jumpToSelectedType");
                jumpToType.setOnAction(e -> actions.jumpToType(row.type(), row.value()));
                menu.getItems().add(jumpToType);
            }
            if (row.kind() != Kind.EXCEPTION && DebugTypeSource.parse(row.type(), row.value()) != null) {
                // IntelliJ's Customize Data Views → Java Type Renderers, for this value's type.
                MenuItem customize = new MenuItem(tr("debugpanel.customizeRendering"));
                MenuChords.tag(customize, "debug.customizeSelectedRendering");
                customize.setOnAction(e -> actions.customizeRendering(row.type(), row.value()));
                menu.getItems().add(customize);
            }
            if (row.kind() != Kind.EXCEPTION) {
                menu.getItems().addAll(markItems(row));
                if (StringViews.isString(row.value())) {
                    menu.getItems().add(viewAsMenu(row));
                }
                if (!row.failed()) {
                    menu.getItems().add(showAsMenu(variables.getSelectionModel().getSelectedItem()));
                }
                if (row.ref() > 0
                        && (row.kind() == Kind.VARIABLE
                                || row.kind() == Kind.WATCH
                                || row.kind() == Kind.RESULT
                                || row.kind() == Kind.AUTO)) {
                    // IntelliJ's and Visual Studio's table view of a collection: its elements as rows.
                    String expression = row.kind() == Kind.VARIABLE
                            ? expression(variables.getSelectionModel().getSelectedItem())
                            : row.name();
                    // A DataFrame's rows, not its attributes: PyCharm's View as DataFrame / View as Array.
                    boolean data = !expression.isBlank() && actions.viewsAsData(row.type());
                    MenuItem asTable = new MenuItem(tr(
                            !data
                                    ? "debugpanel.viewAsTable"
                                    : PythonDataTable.frame(row.type())
                                            ? "debugpanel.viewAsDataFrame"
                                            : "debugpanel.viewAsArray"));
                    MenuChords.tag(asTable, "debug.viewSelectedAsTable");
                    asTable.setOnAction(e -> {
                        if (data) {
                            actions.viewAsData(row.name(), expression);
                        } else {
                            actions.viewAsTable(row.name(), expression, row.ref(), row.named(), row.indexed());
                        }
                    });
                    menu.getItems().add(asTable);
                }
            }
            menu.getItems().add(new SeparatorMenuItem());
        }
        TreeItem<VarRow> selectedItem = variables.getSelectionModel().getSelectedItem();
        if (offersGoToIndex(selectedItem)) {
            MenuItem goTo = new MenuItem(tr("debugpanel.goToIndex"));
            MenuChords.tag(goTo, "debug.goToSelectedIndex");
            goTo.setOnAction(e -> goToIndexPrompt(selectedItem));
            menu.getItems().addAll(goTo, new SeparatorMenuItem());
        }
        MenuItem add = new MenuItem(tr("debugpanel.addWatch"));
        add.setGraphic(Icons.newFile());
        add.setOnAction(e -> addWatchPrompt());
        MenuChords.tag(add, "debug.addWatch");
        menu.getItems().add(add);
        boolean onWatches = row != null
                && (row.kind() == Kind.WATCH
                        || row.kind() == Kind.ADD_WATCH
                        || row.kind() == Kind.SCOPE && row.name().equals(tr("debugpanel.watches")));
        if (!watches.isEmpty() && onWatches) {
            MenuItem removeAll = new MenuItem(tr("debugpanel.removeAllWatches"));
            MenuChords.tag(removeAll, "debug.removeAllWatches");
            removeAll.setGraphic(Icons.remove());
            removeAll.getStyleClass().add("danger");
            removeAll.setOnAction(e -> removeAllWatches());
            menu.getItems().add(removeAll);
        }
        if (!marks.isEmpty()) {
            MenuItem unmarkAll = new MenuItem(tr("debugpanel.unmarkAll"));
            MenuChords.tag(unmarkAll, "debug.unmarkAllObjects");
            unmarkAll.setOnAction(e -> unmarkAll());
            menu.getItems().add(unmarkAll);
        }
        CheckMenuItem hex = new CheckMenuItem(tr("debugpanel.hexValues"));
        hex.setSelected(actions.hexValues());
        hex.setOnAction(e -> toggleHexValues());
        MenuChords.tag(hex, "debug.toggleHex");
        CheckMenuItem mute = new CheckMenuItem(tr("debugpanel.muteRenderers"));
        mute.setSelected(actions.renderersMuted());
        mute.setOnAction(e -> actions.toggleRenderersMuted());
        MenuChords.tag(mute, "debug.muteRenderers");
        menu.getItems().addAll(new SeparatorMenuItem(), hex, mute);
    }

    /**
     * Debug: Show Numbers as Hexadecimal — on or off. The values are fetched again; what this stop compares with is
     * forgotten, or every number would read as changed.
     */
    public void toggleHexValues() {
        valueChanges.reset();
        actions.setHexValues(!actions.hexValues());
    }

    private void addWatchPrompt() {
        addWatchPrompt("");
    }

    /** Add Watch, its prompt pre-filled with {@code initial} (a variable's expression). */
    void addWatchPrompt(String initial) {
        if (watchPrompt() == null) {
            return;
        }
        watchPrompt().show(tr("debugpanel.addWatchTitle"), tr("debugpanel.watchExpr"), initial, expr -> {
            if (expr != null && !expr.isBlank()) {
                watches.add(expr.strip());
                onWatchesChanged.run();
                refreshWatchesNode();
            }
        });
    }

    private void editWatchPrompt(String old) {
        if (watchPrompt() == null) {
            return;
        }
        watchPrompt().show(tr("debugpanel.editWatchTitle"), tr("debugpanel.watchExpr"), old, expr -> {
            int idx = watches.indexOf(old);
            if (idx >= 0 && expr != null && !expr.isBlank()) {
                watches.set(idx, expr.strip());
                if (pausedWatches.remove(old)) {
                    pausedWatches.add(expr.strip());
                }
                onWatchesChanged.run();
                refreshWatchesNode();
            }
        });
    }

    /**
     * Removes one watch (its row's menu, Delete on it, the command) with no question: Undo Last Removal puts it back
     * where it was, paused when it was paused.
     */
    private void removeWatch(String expr) {
        int index = watches.indexOf(expr);
        if (index < 0) {
            return;
        }
        boolean paused = pausedWatches.contains(expr);
        watches.remove(index);
        if (!watches.contains(expr)) {
            pausedWatches.remove(expr);
        }
        onWatchesChanged.run();
        refreshWatchesNode();
        RemovalUndo undo = removalUndo;
        if (undo != null) {
            // Weak: the window's removals outlive a closed session, and must not keep its panel.
            WeakReference<DebugPanel> panel = new WeakReference<>(this);
            undo.removed(tr("status.debug.watchRemoved", expr), tr("status.debug.watchRestored", expr), () -> {
                DebugPanel p = panel.get();
                return p != null && p.restoreWatch(expr, index, paused);
            });
        }
    }

    /**
     * Puts a removed watch back at {@code index} (the end, when the list is shorter now), {@code paused} as it was.
     * False, changing nothing, when this panel's session is gone: the window's watches are another panel's by now.
     */
    private boolean restoreWatch(String expr, int index, boolean paused) {
        if (!stillShown.getAsBoolean()) {
            return false;
        }
        watches.add(Math.min(index, watches.size()), expr);
        if (paused) {
            pausedWatches.add(expr);
        }
        onWatchesChanged.run();
        refreshWatchesNode();
        return true;
    }

    /** Where a removed watch records how to come back (null: nowhere, a panel built by a test). */
    private @Nullable RemovalUndo removalUndo;

    /** Whether this panel is still one of the window's (its session was not closed). */
    private BooleanSupplier stillShown = () -> true;

    /**
     * Gives the panel the window's {@link RemovalUndo}; {@code stillShown} says whether the panel is still one of the
     * window's when a removal is taken back.
     */
    void setRemovalUndo(RemovalUndo undo, BooleanSupplier stillShown) {
        this.removalUndo = undo;
        this.stillShown = stillShown;
    }

    /**
     * Remove All Watches (the Variables menu, IntelliJ's): the list emptied in one step, after a question that
     * names how many go.
     */
    void removeAllWatches() {
        if (watches.isEmpty() || !Confirm.ask(owner(), removeAllWatchesQuestion(watches.size()))) {
            return;
        }
        watches.clear();
        pausedWatches.clear();
        onWatchesChanged.run();
        refreshWatchesNode();
    }

    /** The question before every watch is removed, naming how many there are. Pure. */
    static Confirm.Question removeAllWatchesQuestion(int watches) {
        return new Confirm.Question(
                tr("debugpanel.removeAllWatches"),
                null,
                tr("debugpanel.removeAllWatches.confirm", watches),
                tr("confirm.action.remove"));
    }

    /** Unmark All Objects: every label of the session taken off, after a question that names how many go. */
    void unmarkAll() {
        if (marks.isEmpty() || !Confirm.ask(owner(), unmarkAllQuestion(marks.size()))) {
            return;
        }
        marks.clear();
        variables.refresh();
    }

    /** The question before every object's label is taken off, naming how many objects carry one. Pure. */
    static Confirm.Question unmarkAllQuestion(int marked) {
        return new Confirm.Question(
                tr("debugpanel.unmarkAll"),
                null,
                tr("debugpanel.unmarkAll.confirm", marked),
                tr("confirm.action.remove"));
    }

    /** The window a question of this panel belongs to (the main window, or the panel's own when it floats). */
    private javafx.stage.@Nullable Window owner() {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** Adds {@code expression} to Watches as it is (the evaluate field's button, a result row's menu). */
    void addWatchExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            addWatchPrompt();
            return;
        }
        watches.add(expression.strip());
        onWatchesChanged.run();
        refreshWatchesNode();
    }

    /** Pause Watch ({@code paused}) or Resume Watch: a paused watch is listed, not evaluated at each stop. */
    void setWatchPaused(String expression, boolean paused) {
        boolean changed = paused ? pausedWatches.add(expression) : pausedWatches.remove(expression);
        evaluatedOnce.remove(expression);
        if (changed) {
            onWatchesChanged.run();
            refreshWatchesNode();
        }
    }

    /** Evaluate Once: a paused watch's value at this stop, the watch staying paused for the next. */
    void evaluateWatchOnce(String expression) {
        if (pausedWatches.contains(expression) && evaluatedOnce.add(expression)) {
            refreshWatchesNode();
        }
    }

    /** The paused watches (persisted by the controller with the watches). */
    public List<String> getPausedWatches() {
        return List.copyOf(pausedWatches);
    }

    /** Which watches are paused (session restore); those not in the list are ignored. */
    public void setPausedWatches(List<String> paused) {
        pausedWatches.clear();
        if (paused != null) {
            paused.stream().filter(watches::contains).forEach(pausedWatches::add);
        }
        refreshWatchesNode();
    }

    /** Set Value… on the selected variable row: prompt pre-filled with the current value, then DAP
     *  setVariable; the row updates in place and watches re-evaluate (a set can change them). */
    private void setValuePrompt() {
        TreeItem<VarRow> item = variables.getSelectionModel().getSelectedItem();
        VarRow row = item == null ? null : item.getValue();
        if (prompt != null && row != null && settableWatch(row)) {
            setWatchValuePrompt(row);
            return;
        }
        if (prompt == null || row == null || row.kind() != Kind.VARIABLE || row.parentRef() <= 0) {
            return;
        }
        long token = runToken;
        int frameId = selectedFrameId;
        prompt.show(tr("debugpanel.setValueTitle"), row.name(), row.value(), value -> {
            if (value == null) {
                return;
            }
            if (token != runToken || frameId != selectedFrameId) {
                // A step or another frame meanwhile: the row's container is the old stop's, and the adapter may
                // have given its number to another one since (Delve renumbers at every stop).
                actions.say(tr("debugpanel.setValueMovedOn", row.name()));
                return;
            }
            actions.setVariable(row.parentRef(), row.name(), value, expression(item), frameId, newValue -> {
                item.setValue(new VarRow(
                        row.name(),
                        newValue,
                        row.type(),
                        row.ref(),
                        row.parentRef(),
                        Kind.VARIABLE,
                        row.named(),
                        row.indexed(),
                        false,
                        null,
                        row.evaluateName()));
                if (!actions.refreshValues()) { // the inline values and other rows may show it too (B205)
                    refreshWatchesNode();
                }
            });
        });
    }

    /**
     * Whether {@code row} is a watch whose value can be set: one with a value at this stop (not paused, not failed),
     * while the program is paused here.
     */
    private boolean settableWatch(VarRow row) {
        return row.kind() == Kind.WATCH
                && lastState == DapManager.State.SUSPENDED
                && viewing == null
                && !row.failed()
                && row.note() == null
                && !row.value().isEmpty()
                && !"…".equals(row.value());
    }

    /**
     * Set Value… on a watch (IntelliJ's and Visual Studio's): the prompt pre-filled with its value, then the watch's
     * expression is assigned ({@link Actions#setExpression}) and the watches and values shown are evaluated again.
     */
    private void setWatchValuePrompt(VarRow row) {
        String expression = row.name();
        int variableRef = scopeHolding(expression.strip());
        int frameId = selectedFrameId;
        OverlayInput.Prompt ask = prompt;
        if (ask == null) {
            return;
        }
        ask.show(tr("debugpanel.setValueTitle"), expression, row.value(), value -> {
            if (value == null) {
                return;
            }
            actions.setExpression(expression, value, variableRef, frameId, newValue -> {
                if (!actions.refreshValues()) {
                    refreshWatchesNode();
                }
            });
        });
    }

    /** The reference of the scope shown that has a variable called {@code name} (the first); 0 when none does. */
    private int scopeHolding(String name) {
        TreeItem<VarRow> root = variables.getRoot();
        if (root == null) {
            return 0;
        }
        for (TreeItem<VarRow> top : root.getChildren()) {
            for (TreeItem<VarRow> child : top.getChildren()) {
                VarRow v = child.getValue();
                if (v != null
                        && v.kind() == Kind.VARIABLE
                        && v.parentRef() > 0
                        && v.name().equals(name)) {
                    return v.parentRef();
                }
            }
        }
        return 0;
    }

    /** The console menu's Clear Console row, which {@code debug.clearConsole} fires too. */
    private final MenuItem clearConsoleRow = clearConsoleRow();

    private MenuItem clearConsoleRow() {
        MenuItem clear = new MenuItem(tr("debugpanel.clearConsole"));
        clear.setGraphic(Icons.remove());
        clear.setOnAction(e -> clearConsole());
        return MenuChords.tag(clear, "debug.clearConsole");
    }

    // --- Mark Object and View As -----------------------------------------------------------------------------

    /** Mark Object… (or Edit Mark…) and Unmark Object for a row whose value shows an object's identity. */
    private List<MenuItem> markItems(VarRow row) {
        if (ObjectMarks.identity(row.value()) == null) {
            return List.of();
        }
        String current = marks.labelOf(row.value());
        MenuItem mark = new MenuItem(tr(current == null ? "debugpanel.markObject" : "debugpanel.editMark"));
        MenuChords.tag(mark, "debug.markSelectedObject");
        mark.setOnAction(e -> markPrompt(row));
        if (current == null) {
            return List.of(mark);
        }
        MenuItem unmark = new MenuItem(tr("debugpanel.unmarkObject"));
        MenuChords.tag(unmark, "debug.unmarkSelectedObject");
        unmark.setOnAction(e -> {
            marks.mark(row.value(), "");
            variables.refresh();
        });
        return List.of(mark, unmark);
    }

    /** Asks for the label of the object {@code row} shows (its name to start with), then marks it. */
    void markPrompt(VarRow row) {
        if (prompt == null) {
            return;
        }
        String current = marks.labelOf(row.value());
        String start =
                current != null ? current : ObjectMarks.tidy(DebugPanelText.oneLine(row.name(), ObjectMarks.MAX_LABEL));
        prompt.show(tr("debugpanel.markObjectTitle"), tr("debugpanel.markObjectLabel"), start, label -> {
            if (label != null) {
                marks.mark(row.value(), label);
                variables.refresh();
            }
        });
    }

    // --- Show Value As: a number in the radix chosen for it --------------------------------------------

    /** The radixes Show Value As offers, with each one's command. */
    private static final List<NumberViews.Radix> RADIXES = List.of(NumberViews.Radix.values());

    /** Show Value As kept by this panel when the host keeps none ({@link Actions#valueFormats}). */
    private final Map<String, NumberViews.Radix> ownFormats = new HashMap<>();

    private Map<String, NumberViews.Radix> formats() {
        Map<String, NumberViews.Radix> host = actions.valueFormats();
        return host != null ? host : ownFormats;
    }

    /** The command that shows the selected value in {@code radix} ({@code debug.showSelectedAsHex}…). */
    static String showAsCommand(NumberViews.Radix radix) {
        return switch (radix) {
            case DEFAULT -> "debug.showSelectedAsDefault";
            case DECIMAL -> "debug.showSelectedAsDecimal";
            case HEX -> "debug.showSelectedAsHex";
            case BINARY -> "debug.showSelectedAsBinary";
            case OCTAL -> "debug.showSelectedAsOctal";
            case CHARACTER -> "debug.showSelectedAsCharacter";
        };
    }

    /**
     * What a value's radix is kept by: the session's language and the value's expression (a watch's or the evaluate
     * field's text), so the same value keeps it at the next stop and in the next session. Null for a row that is no
     * value.
     */
    private @Nullable String formatKey(@Nullable TreeItem<VarRow> item) {
        if (item == null || item.getValue() == null) {
            return null;
        }
        VarRow r = item.getValue();
        String e = switch (r.kind()) {
            case VARIABLE -> expression(item);
            case WATCH, RESULT, AUTO -> r.name();
            default -> null;
        };
        return e == null || e.isBlank() ? null : actions.language() + "\0" + e;
    }

    /**
     * The radix chosen for {@code item}'s value, or for the nearest value above it: one chosen for an array or an
     * object is its elements' and fields' too, until one of them has its own.
     */
    NumberViews.Radix radixFor(@Nullable TreeItem<VarRow> item) {
        Map<String, NumberViews.Radix> formats = formats();
        if (formats.isEmpty()) {
            return NumberViews.Radix.DEFAULT;
        }
        for (TreeItem<VarRow> i = item; i != null && i.getValue() != null; i = i.getParent()) {
            String key = formatKey(i);
            if (key == null) {
                break;
            }
            NumberViews.Radix r = formats.get(key);
            if (r != null) {
                return r;
            }
        }
        return NumberViews.Radix.DEFAULT;
    }

    /** {@code row} as shown: its value in the radix chosen for it, when it is a whole number. */
    VarRow shown(@Nullable TreeItem<VarRow> item, VarRow row) {
        if (row.failed()
                || (row.kind() != Kind.VARIABLE
                        && row.kind() != Kind.WATCH
                        && row.kind() != Kind.RESULT
                        && row.kind() != Kind.AUTO)) {
            return row;
        }
        NumberViews.Radix radix = radixFor(item);
        if (radix == NumberViews.Radix.DEFAULT) {
            return row;
        }
        String formatted = NumberViews.format(row.value(), row.type(), actions.language(), radix);
        return formatted == null ? row : row.withValue(formatted);
    }

    /** {@code row}, the selected one, as shown. */
    private VarRow shownOf(VarRow row) {
        return shown(variables.getSelectionModel().getSelectedItem(), row);
    }

    /** The selected row as shown (Copy Value copies what is on screen). */
    private @Nullable VarRow shownSelected() {
        TreeItem<VarRow> item = variables.getSelectionModel().getSelectedItem();
        VarRow row = item == null ? null : item.getValue();
        return row == null ? null : shown(item, row);
    }

    /**
     * Show Value As ▸ As the Debugger Shows It, Decimal, Hexadecimal, Binary, Octal, Character: for a whole number,
     * and for an array or object, whose numbers it shows that way. Grayed, saying why, for any other value.
     */
    private Menu showAsMenu(TreeItem<VarRow> item) {
        Menu menu = new Menu(tr("debugpanel.showAs"));
        VarRow row = item == null ? null : item.getValue();
        String key = formatKey(item);
        boolean number = row != null && NumberViews.isNumber(row.value(), row.type(), actions.language());
        NumberViews.Radix current = radixFor(item);
        ToggleGroup group = new ToggleGroup();
        for (NumberViews.Radix radix : RADIXES) {
            RadioMenuItem choice =
                    new RadioMenuItem(tr("debugpanel.showAs." + radix.name().toLowerCase(Locale.ROOT)));
            choice.setToggleGroup(group);
            choice.setSelected(radix == current);
            MenuChords.tag(choice, showAsCommand(radix));
            choice.setOnAction(e -> showAs(key, radix));
            menu.getItems().add(choice);
        }
        boolean offered = key != null && row != null && (number || row.ref() > 0);
        RowReasons.when(menu, offered, "debugpanel.showAs.notANumber");
        for (MenuItem choice : menu.getItems()) {
            RowReasons.when(choice, offered, "debugpanel.showAs.notANumber");
        }
        return menu;
    }

    /** Shows the value kept by {@code key} (and the numbers under it) in {@code radix}, from now on. */
    private void showAs(@Nullable String key, NumberViews.Radix radix) {
        if (key == null) {
            return;
        }
        if (radix == NumberViews.Radix.DEFAULT) {
            formats().remove(key);
        } else {
            formats().put(key, radix);
        }
        variables.refresh();
    }

    /** How View As shows a string. */
    enum ViewAs {
        JSON("json"),
        XML("xml"),
        TEXT("plaintext");

        final String language;

        ViewAs(String language) {
            this.language = language;
        }

        /** The command that opens the selected value this way ({@code debug.viewSelectedAsJson}…). */
        String commandId() {
            return switch (this) {
                case JSON -> "debug.viewSelectedAsJson";
                case XML -> "debug.viewSelectedAsXml";
                case TEXT -> "debug.viewSelectedAsText";
            };
        }
    }

    /** View As ▸ JSON / XML / Text, for a string value. */
    private Menu viewAsMenu(VarRow row) {
        Menu menu = new Menu(tr("debugpanel.viewAs"));
        String expression = row.kind() == Kind.VARIABLE
                ? expression(variables.getSelectionModel().getSelectedItem())
                : row.name();
        for (ViewAs how : ViewAs.values()) {
            MenuItem item = new MenuItem(tr("debugpanel.viewAs." + how.name().toLowerCase(Locale.ROOT)));
            item.setOnAction(e -> viewAs(row, expression, how));
            MenuChords.tag(item, how.commandId());
            menu.getItems().add(item);
        }
        return menu;
    }

    /**
     * Opens {@code row}'s string read-only, laid out as {@code how} says. The whole text is asked for again (the
     * row may hold a shortened one: js-debug cuts a watch at 1,000 characters) while the program is paused; an
     * earlier stop of Debug History shows what it kept.
     */
    void viewAs(VarRow row, String expression, ViewAs how) {
        String title = tr("debugpanel.viewAs.title", DebugPanelText.oneLine(row.name(), 40), how.name());
        if (lastState != DapManager.State.SUSPENDED || expression.isBlank() || viewing() != null) {
            showAs(title, row.value(), how);
            return;
        }
        actions.evaluate(expression, selectedFrameId, ev -> {
            boolean whole = ev != null && !ev.failed() && StringViews.isString(ev.text());
            showAs(title, whole ? ev.text() : row.value(), how);
        });
    }

    private void showAs(String title, String shown, ViewAs how) {
        String text = StringViews.content(shown, actions.language());
        if (how == ViewAs.TEXT) {
            actions.openText(title, text, how.language);
            return;
        }
        // Laid out off the FX thread (PERF-01, Pauta 6.2.0): a debuggee's string may be of any size.
        StringViews.layOutLater(
                text, how == ViewAs.JSON, laidOut -> actions.openText(title, laidOut, how.language), why -> {
                    // Not what it was asked to be: shown as it is, and said why.
                    actions.openText(title, text, ViewAs.TEXT.language);
                    actions.say(tr("status.debug.viewAsFailed", how.name(), why));
                });
    }

    /**
     * The expression that gives {@code item}'s value in the stopped frame: the adapter's own ({@code evaluateName}:
     * {@code list.get(0)}, {@code d['key']}, where a path would read {@code list[0]} or {@code d.key}), else the path
     * of names down to it ({@link #pathExpression}). Pure.
     */
    static String expression(TreeItem<VarRow> item) {
        VarRow row = item == null ? null : item.getValue();
        String given = row == null || row.kind() != Kind.VARIABLE ? null : row.evaluateName();
        return given != null && !given.isBlank() ? given : pathExpression(item);
    }

    /**
     * Pure-ish: an expression naming a variables-tree row from its scope down — {@code names} for a local,
     * {@code obj.field} for a field, {@code arr[3]} for an element (the prompt it pre-fills is editable).
     */
    static String pathExpression(TreeItem<VarRow> item) {
        LinkedList<String> parts = new LinkedList<>();
        for (TreeItem<VarRow> i = item; i != null && i.getValue() != null; i = i.getParent()) {
            VarRow r = i.getValue();
            if (r.kind() != Kind.VARIABLE
                    && r.kind() != Kind.WATCH
                    && r.kind() != Kind.RESULT
                    && r.kind() != Kind.AUTO) {
                break;
            }
            parts.addFirst(r.name());
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (sb.isEmpty()) {
                // A watch or an evaluation is any expression: "a + b" is "(a + b).x" below it, not "a + b.x".
                sb.append(parts.size() > 1 ? DebugPanelText.pathRoot(part) : part);
            } else if (part.chars().allMatch(Character::isDigit)) {
                sb.append('[').append(part).append(']');
            } else {
                sb.append('.').append(part);
            }
        }
        return sb.toString();
    }

    /** Copies the whole call stack shown — folded runtime frames included — to the clipboard. */
    public void copyCallStack() {
        if (allFrames.isEmpty()) {
            return;
        }
        if (moreFrames && viewing == null) {
            // The whole stack, as before a stop fetched only its top: the frames below are asked for first.
            DapModels.StackFrameInfo selected = stack.getSelectionModel().getSelectedItem();
            loadMoreFrames(
                    selected == null || StackFolding.isPlaceholder(selected) ? null : selected, this::copyCallStack);
            return;
        }
        DapModels.ThreadInfo thread = threads.getValue();
        copyToClipboard(DebugPanelText.callStackText(thread == null ? null : thread.name(), allFrames));
    }

    /** Puts {@code text} on the system clipboard. */
    static void copyToClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text == null ? "" : text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /** The Variables tree's selected row, its value copied (the {@code debug.copyValue} command). */
    public void copySelectedValue() {
        VarRow row = shownSelected();
        if (row != null) {
            copyToClipboard(DebugPanelText.copyValue(row.value()));
        }
    }

    // --- the evaluate field at the top of Variables ----------------------------------------------------

    /** The evaluate field, its Expand toggle and its Add to Watches button: one row over the tree. */
    private HBox evaluateBar() {
        evalField.setPromptText(tr("debugpanel.evaluatePrompt"));
        evalField.node().getStyleClass().add("debug-evaluate-field");
        evalField.area().setAccessibleText(tr("debugpanel.evaluatePrompt"));
        evalField.setOnTab(back -> (back ? varsFilter : variables).requestFocus());
        evalExpand.setGraphic(Icons.findNext());
        evalExpand.getStyleClass().addAll("flat", "debug-toolbar-button", "debug-eval-expand");
        evalExpand.setFocusTraversable(false);
        Icons.name(evalExpand, tr("debugpanel.evaluateExpand"));
        evalExpand.setOnAction(e -> {
            evalField.toggleMultiLine();
            evalExpand.setSelected(evalField.isMultiLine());
        });
        evalField.multiLineProperty().addListener((o, was, now) -> evalExpand.setSelected(now));
        evalToWatches.setGraphic(Icons.newFile());
        evalToWatches.getStyleClass().addAll("flat", "debug-toolbar-button", "debug-eval-watch");
        evalToWatches.setFocusTraversable(false);
        CommandTips.name(evalToWatches, "debug.watchEvaluated");
        evalToWatches.setOnAction(e -> watchEvaluated());
        HBox bar = UiZoom.spacing(new HBox(evalField.node(), evalExpand, evalToWatches), 2);
        bar.getStyleClass().add("debug-evaluate-bar");
        bar.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(evalField.node(), Priority.ALWAYS);
        return bar;
    }

    /** {@code debug.watchEvaluated}: the evaluate field's expression (else the one last evaluated) joins Watches. */
    void watchEvaluated() {
        String text =
                evalField.getText().isBlank() && resultExpression != null ? resultExpression : evalField.getText();
        addWatchExpression(text);
    }

    /**
     * Evaluates {@code expression} in the selected frame, as code (DAP context "repl": a method call runs), and
     * shows the result as the first row of Variables — an object's fields under it, Copy Value / Add to Watches /
     * Set Value on its rows. Not paused: the row says so. A side effect shows in the values fetched again after it.
     */
    void evaluateInVariables(String expression) {
        onHistoryChanged.run();
        resultExpression = expression;
        if (lastState != DapManager.State.SUSPENDED || viewing != null) {
            result = DapModels.EvalResult.failure(
                    tr(viewing != null ? "debugpanel.evalInHistory" : "debugpanel.evaluateNeedsPause"));
            showResult();
            return;
        }
        result = null;
        showResult(); // "…" while the adapter evaluates
        long token = runToken;
        long asked = ++evaluations;
        actions.evaluateCode(expression, selectedFrameId, r -> {
            if (token != runToken || asked != evaluations) {
                return; // the program moved on, or another evaluation (the same expression again too) was asked since
            }
            result = r == null ? DapModels.EvalResult.failure(tr("debugpanel.noValue")) : r;
            showResult();
            if (!result.failed() && lastState == DapManager.State.SUSPENDED) {
                actions.refreshValues(); // `list.add(x)` changed what Variables, watches and inline values show (B205)
            }
        });
    }

    /** Puts the evaluation (or its "…" while pending) at the top of Variables, selected and opened. */
    private void showResult() {
        String expression = resultExpression;
        if (expression == null) {
            return;
        }
        DapModels.EvalResult r = result;
        VarRow row = r == null
                ? new VarRow(expression, "…", "", 0, 0, Kind.RESULT)
                : new VarRow(
                        expression,
                        r.result() == null ? "" : r.result(),
                        r.type() == null ? "" : r.type(),
                        r.failed() ? 0 : r.variablesReference(),
                        0,
                        Kind.RESULT,
                        r.namedVariables(),
                        r.indexedVariables(),
                        r.failed());
        TreeItem<VarRow> item = lazyItem(row);
        TreeItem<VarRow> root = variables.getRoot();
        if (root == null) {
            return;
        }
        if (resultItem != null) {
            root.getChildren().remove(resultItem);
        }
        root.getChildren().removeIf(i -> i.getValue() != null && i.getValue().kind() == Kind.RESULT);
        resultItem = item;
        root.getChildren().addFirst(item);
        variables.getSelectionModel().select(item);
        variables.scrollTo(0);
        if (r != null && !item.isLeaf()) {
            item.setExpanded(true); // its fields at once: that is what evaluating an object is for
        }
    }

    /** Takes the evaluation off the top of Variables (Delete on it, its menu, or the program moving on). */
    void clearResult() {
        TreeItem<VarRow> item = resultItem;
        resultExpression = null;
        result = null;
        resultItem = null;
        TreeItem<VarRow> root = variables.getRoot();
        if (item != null && root != null) {
            root.getChildren().remove(item);
        }
    }

    /** Whether {@code item} is the evaluation's row or one of its fields. */
    private boolean underResult(TreeItem<VarRow> item) {
        for (TreeItem<VarRow> i = item; i != null; i = i.getParent()) {
            if (i.getValue() != null && i.getValue().kind() == Kind.RESULT) {
                return true;
            }
        }
        return false;
    }

    /** The command the configured keymap binds {@code e}'s chord to, or null. */
    private static @Nullable String keymapCommand(KeyEvent e) {
        KeymapManager keymap = TextInputKeymap.sharedKeymap();
        if (keymap == null) {
            return null;
        }
        String token = KeyDispatcher.chord(e);
        return token == null ? null : keymap.commandFor(token);
    }

    /** The evaluate field at the top of Variables (tests, and the coordinator's language). */
    DebugExpressionField evaluateField() {
        return evalField;
    }

    /** The source file the evaluate field highlights for ("" for none): the Evaluate window highlights as it does. */
    String expressionLanguageFile() {
        return evalField.languageFile();
    }

    /** The evaluate fields' shared history: a new Evaluate window walks the same expressions. */
    DebugPanelText.History evaluateHistory() {
        return history;
    }

    /** The expressions evaluated, oldest first (persisted by the controller). */
    public List<String> getEvaluateHistory() {
        return history.entries();
    }

    /** The expressions evaluated in an earlier session (restore), oldest first. */
    public void setEvaluateHistory(List<String> entries) {
        if (entries != null) {
            entries.forEach(history::add);
        }
    }

    /** Told after anything was evaluated in an evaluate field (the history changed). */
    public void setOnHistoryChanged(Runnable r) {
        this.onHistoryChanged = r == null ? () -> {} : r;
    }

    /** Palette-command entry points mirroring the panel's own controls. */
    public void addWatch() {
        addWatchPrompt();
    }

    public void setSelectedValue() {
        setValuePrompt(); // no-ops unless a settable leaf variable is selected
    }

    /** Focuses the evaluate field at the top of Variables (enabled only during a session), its text selected. */
    public void focusEvaluate() {
        if (!evalField.isDisabled()) {
            evalField.requestFocus();
            evalField.selectAll();
        }
    }

    /** Focuses the console's input field: the program's standard input while it runs, an evaluate REPL paused. */
    public void focusConsoleInput() {
        if (!evalInput.isDisabled()) {
            evalInput.requestFocus();
        }
    }

    /** Matches the console font to the editor's code-area font (family + effective size). */
    public void setConsoleFont(String family, int size) {
        console.setStyle("-fx-font-family: \"" + family + "\"; -fx-font-size: " + size + "px;");
        evalField.setFont(family, size);
    }

    /** Appends program/console output (trimmed to a cap), auto-scrolling to the bottom. The DAP {@code stderr}
     *  category is tinted ({@code .text.run-stderr}) so error output stands out from normal program output. */
    public void appendOutput(String text, String category) {
        if (text == null) {
            return;
        }
        text = consoleTree.indent(text); // under the open groups
        String style = "stderr".equals(category)
                ? "run-stderr" // the program's stderr in red
                : DapManager.COMMAND_CATEGORY.equals(category) ? "run-command" : null; // Editora's own lines, muted
        if (DapManager.COMMAND_CATEGORY.equals(category) || text.indexOf('\u001b') < 0 && !ansiOpen(category)) {
            text = DebugValues.stripAnsi(text);
            appender.append(text, DebugConsoleStyle.spans(text, style));
            return;
        }
        // The program's colours, drawn as the Run console draws them; the parser keeps a colour
        // that is still on across output events, per stream.
        AnsiText.Chunk chunk = ansiParser(category).feed(text);
        String shown = chunk.text();
        if (shown.indexOf(AnsiText.CLEAR_SCREEN) >= 0) {
            shown = shown.replace(String.valueOf(AnsiText.CLEAR_SCREEN), "");
            appender.append(shown, DebugConsoleStyle.spans(shown, style)); // no colours rather than wrong ones
            return;
        }
        appender.append(shown, DebugConsoleStyle.spans(shown, style, chunk.runs()));
    }

    /**
     * Appends an output event that says more than its text: a value whose fields open in place, the start or end
     * of a group, or the source line that printed it (a link after the text). Null {@code detail}: as {@link
     * #appendOutput(String, String)}.
     */
    public void appendOutput(String text, String category, DapModels.@Nullable OutputDetail detail) {
        if (detail == null || text == null) {
            appendOutput(text, category);
            return;
        }
        String style = "stderr".equals(category) ? "run-stderr" : null;
        DapModels.OutputDetail location = detail.located() ? detail : null;
        if (detail.group() == DapModels.OutputGroup.END) {
            consoleTree.endGroup();
        } else if (detail.group() != null) {
            consoleTree.startGroup(
                    DebugValues.stripAnsi(text),
                    style,
                    detail.group() == DapModels.OutputGroup.START_COLLAPSED,
                    location);
        } else if (detail.variablesReference() > 0) {
            DapModels.VariablesSource source = detail.children();
            consoleTree.appendValue(
                    DebugValues.stripAnsi(text),
                    style,
                    detail.variablesReference(),
                    (ref, cb) -> actions.consoleVariables(source, ref, cb),
                    true,
                    location);
        } else if (location != null && text.endsWith("\n")) {
            appendOutput(text.substring(0, text.length() - 1), category);
            consoleTree.appendLocation(location);
            appendOutput("\n", category);
        } else {
            appendOutput(text, category);
        }
    }

    /** One ANSI parser per output category, so a colour left on in stdout does not tint stderr. */
    private final Map<String, AnsiText.Parser> ansiParsers = new HashMap<>();

    private AnsiText.Parser ansiParser(String category) {
        return ansiParsers.computeIfAbsent(category == null ? "" : category, c -> new AnsiText.Parser());
    }

    /** Whether a colour the program turned on in {@code category} is still on. */
    private boolean ansiOpen(String category) {
        AnsiText.Parser p = ansiParsers.get(category == null ? "" : category);
        return p != null && p.active();
    }

    /**
     * Whether the debugged program can be typed to: Editora started it itself and its input is still open.
     * The one field below the console then does two jobs, told apart by the session state alone — while the
     * program <em>runs</em> a line goes to its standard input, while it is <em>paused</em> the line is an
     * expression to evaluate (a paused program reads nothing; resume it to type to it). The prompt text says
     * which of the two the field is at the moment.
     */
    public void setProgramInput(boolean available) {
        programInput = available;
        refreshInputPrompt();
    }

    /** The field is the program's standard input right now (see {@link #setProgramInput}). */
    private boolean inputMode() {
        return programInput && lastState == DapManager.State.RUNNING;
    }

    private void refreshInputPrompt() {
        evalInput.setPromptText(tr(inputMode() ? "debugpanel.inputPrompt" : "debugpanel.evalPrompt"));
    }

    /** The program's input was ended (end of file): said in the console, where the typed lines are echoed. */
    public void showInputEnded() {
        appendNotice(tr("debugpanel.inputEnded"));
    }

    /**
     * Appends a line of Editora's own to the console, on a line of its own: a program's output often stops
     * short of a newline (a prompt), and the notice must not read as part of it.
     */
    public void appendNotice(String line) {
        appendLine(line, "console");
    }

    private void appendLine(String line, String category) {
        appender.flush(); // the line break below is decided by what the console ends with
        int length = console.getLength();
        boolean midLine = length > 0 && !"\n".equals(console.getText(length - 1, length));
        appendOutput((midLine ? "\n" : "") + line + "\n", category);
    }

    /**
     * The program has ended and its output is still arriving (the program console off, a flood): one muted line says
     * so, and the state line no longer says Running, nor is Pause offered (choice 27).
     */
    public void showOutputTrailing() {
        appendLine(tr("debug.notice.outputTrailing"), DapManager.COMMAND_CATEGORY);
        outputTrailing = true;
        pause.setDisable(true);
        refreshStatus();
    }

    /** {@link #showOutputTrailing} was said for the session there is (reset by the next state change). */
    private boolean outputTrailing;

    private void runEval() {
        String expr = evalInput.getText();
        if (inputMode()) {
            // Standard input: every line counts, an empty one included, and the program does not echo it.
            String line = expr == null ? "" : expr;
            appendOutput(line + "\n", "console");
            evalInput.clear();
            actions.sendInput(line);
            return;
        }
        if (expr == null || expr.isBlank()) {
            return;
        }
        if (lastState != DapManager.State.SUSPENDED) {
            // Nothing to evaluate against while the program runs; the typed text is kept. Say so — once per
            // run, not per Enter: the field is the only input in sight, and a program waiting on its standard
            // input looked as if it had swallowed the line.
            if (!evalHintShown) {
                evalHintShown = true;
                appendOutput(tr("debugpanel.evalNeedsPause") + "\n", "console");
            }
            return;
        }
        history.add(expr);
        onHistoryChanged.run();
        // The echo muted, a failure in red: the evaluate lines looked exactly like the program's output (C20).
        appendOutput("> " + expr + "\n", DapManager.COMMAND_CATEGORY);
        evalInput.clear();
        actions.evaluate(expr, selectedFrameId, result -> {
            String text = result == null ? "" : result.text();
            boolean failed = result != null && result.failed();
            if (result != null && result.variablesReference() > 0) {
                // An object: its fields open below it, as in VS Code's console (they used to be Variables' alone).
                consoleTree.appendValue(
                        text,
                        null,
                        result.variablesReference(),
                        (ref, cb) -> actions.consoleVariables(null, ref, cb),
                        false,
                        null);
            } else {
                appendOutput(text + "\n", failed ? "stderr" : "console");
            }
            if (!failed && lastState == DapManager.State.SUSPENDED) {
                actions.refreshValues(); // `cnt.inc()` changed what Variables, watches and inline values show (B205)
            }
        });
    }

    /** Values shown at earlier stops, to highlight the ones that changed. */
    private final DebugValueChanges valueChanges = new DebugValueChanges();

    /** Whether {@code row} has a real value to compare: not a placeholder, a failed watch or a row not loaded. */
    private static boolean comparable(@Nullable VarRow row) {
        return row != null
                && (row.kind() == Kind.VARIABLE || row.kind() == Kind.WATCH || row.kind() == Kind.AUTO)
                && !row.failed()
                && row.note() == null
                && !row.value().isEmpty()
                && !"…".equals(row.value());
    }

    /**
     * Remembers the value {@code item} shows at this stop — only a row of the tree shown: an answer to the previous
     * stop's request that arrives after this stop began belongs to a tree already replaced, and holds old values.
     */
    private void noteValue(TreeItem<VarRow> item) {
        VarRow row = item.getValue();
        if (underResult(item)) {
            return; // an evaluation's fields are not variables of the stop: not compared, not in Debug History
        }
        if (comparable(row) && lastState == DapManager.State.SUSPENDED && inShownTree(item)) {
            valueChanges.record(pathOf(item), row.value());
            if (recordingFrame >= 0 && viewing == null) {
                stopHistory.record(recordingFrame, pathOf(item), row.value(), row.type(), row.ref() > 0);
            }
        }
    }

    private boolean inShownTree(TreeItem<VarRow> item) {
        TreeItem<VarRow> top = item;
        while (top.getParent() != null) {
            top = top.getParent();
        }
        return top == variables.getRoot();
    }

    /** Whether {@code item}'s value differs from what it showed at an earlier stop in the same frame. */
    boolean changed(@Nullable TreeItem<VarRow> item, VarRow row) {
        DebugHistory.Stop viewed = viewing;
        if (viewed != null) {
            return item != null
                    && comparable(row)
                    && viewingFrame >= 0
                    && stopHistory.changed(viewed, viewingFrame, pathOf(item), row.value());
        }
        return item != null
                && comparable(row)
                && lastState == DapManager.State.SUSPENDED
                && valueChanges.changed(pathOf(item), row.value());
    }

    // --- filter + go to index ------------------------------------------------------------------------

    /** Typed text that narrows each scope to the variables whose name contains it (any case). */
    private final TextField varsFilter = new TextField();

    /** Every row loaded under each scope of the tree shown, filtered out or not (in load order). */
    private final IdentityHashMap<TreeItem<VarRow>, List<TreeItem<VarRow>>> scopeRows = new IdentityHashMap<>();

    /** The Variables filter field (tests, and Find in the Debug window). */
    TextField variablesFilter() {
        return varsFilter;
    }

    private boolean filtering() {
        return !varsFilter.getText().isBlank();
    }

    /** A scope of the tree shown whose rows the filter narrows: not Watches, whose rows the user chose. */
    private boolean filterable(TreeItem<VarRow> item) {
        VarRow row = item.getValue();
        return row != null
                && row.kind() == Kind.SCOPE
                && item.getParent() == variables.getRoot()
                && !item.getChildren().stream()
                        .anyMatch(c -> c.getValue() != null && c.getValue().kind() == Kind.ADD_WATCH);
    }

    private boolean matchesFilter(TreeItem<VarRow> item) {
        VarRow row = item.getValue();
        String text = varsFilter.getText().strip().toLowerCase(Locale.ROOT);
        return text.isEmpty()
                || row != null && row.name().toLowerCase(Locale.ROOT).contains(text);
    }

    /** Shows, under each scope, the rows the filter lets through (all of them when it is empty). */
    private void applyFilter() {
        TreeItem<VarRow> root = variables.getRoot();
        if (root == null) {
            return;
        }
        for (TreeItem<VarRow> scope : root.getChildren()) {
            List<TreeItem<VarRow>> all = scopeRows.get(scope);
            if (all == null) {
                continue; // not loaded yet: its rows are filtered as they arrive
            }
            var children = scope.getChildren();
            TreeItem<VarRow> more =
                    !children.isEmpty() && children.get(children.size() - 1) instanceof MoreItem m ? m : null;
            List<TreeItem<VarRow>> shown = new ArrayList<>();
            for (TreeItem<VarRow> row : all) {
                if (matchesFilter(row)) {
                    shown.add(row);
                }
            }
            if (more != null) {
                shown.add(more);
            }
            children.setAll(shown);
        }
    }

    /** Whether {@code item} is a loaded, expanded container long enough for Go to Index. */
    static boolean offersGoToIndex(@Nullable TreeItem<VarRow> item) {
        if (item == null) {
            return false;
        }
        VarRow row = item.getValue();
        return row != null
                && (row.kind() == Kind.VARIABLE
                        || row.kind() == Kind.WATCH
                        || row.kind() == Kind.RESULT
                        || row.kind() == Kind.AUTO)
                && row.ref() > 0
                && row.indexed() > DebugValues.PAGE_SIZE
                && item.isExpanded()
                && !item.getChildren().isEmpty();
    }

    /** Asks for an index of the selected container and shows its elements from there. */
    private void goToIndexPrompt(TreeItem<VarRow> item) {
        VarRow row = item.getValue();
        OverlayInput.Prompt ask = prompt != null ? prompt : watchPrompt(); // a number, not an expression to complete
        if (ask == null || row == null) {
            return;
        }
        ask.show(
                tr("debugpanel.goToIndexTitle", row.name()),
                tr("debugpanel.goToIndexLabel", row.indexed() - 1),
                "",
                text -> {
                    Integer index = DebugPanelText.parseIndex(text, row.indexed());
                    if (index != null) {
                        goToIndex(item, index);
                    }
                });
    }

    /**
     * Shows {@code item}'s elements from {@code index} on, one page at a time as before; Go to Index 0 goes back to
     * the start. Its named children (a list's fields) are left out of that view.
     */
    void goToIndex(TreeItem<VarRow> item, int index) {
        VarRow row = item.getValue();
        if (row == null || lastState != DapManager.State.SUSPENDED || index < 0 || index >= row.indexed()) {
            return;
        }
        item.getChildren().clear();
        if (DebugValues.fetchedByPage(row.indexed())) {
            requestPage(item, row, index);
        } else {
            actions.loadChildren(row.ref(), all -> showPage(item, row, all, Math.min(index, all.size())));
        }
    }

    /** A tree item whose children are loaded on first expand (when {@code ref > 0}). */
    private TreeItem<VarRow> lazyItem(VarRow row) {
        TreeItem<VarRow> item = new TreeItem<>(row) {
            @Override
            public boolean isLeaf() {
                return row.ref() <= 0;
            }
        };
        if (row.ref() > 0 && row.notLoaded()) {
            // Its one child is the value: expanding it loads the row in place, then shows its fields (B201).
            item.expandedProperty().addListener((o, was, now) -> {
                if (now && lastState == DapManager.State.SUSPENDED) {
                    loadRow(item, true);
                }
            });
        } else if (row.ref() > 0) {
            boolean[] loaded = {false};
            item.expandedProperty().addListener((o, was, now) -> {
                // Only while suspended: a row left over from the previous stop names a reference the adapter
                // has already dropped, and asking for it would leave the row empty for good.
                if (now && !loaded[0] && lastState == DapManager.State.SUSPENDED) {
                    loaded[0] = true;
                    loadChildren(item, row);
                }
            });
        }
        return item;
    }

    /**
     * Loads the children of an expanded container, never more than {@link DebugValues#PAGE_SIZE} rows at a
     * time. When the adapter reported the element count, only that page is <em>requested</em> (DAP {@code
     * start}/{@code count}); otherwise everything is fetched in one response — off the FX thread — and the
     * tree pages through what came back. Either way the rows reach the tree in one {@code addAll}: adding
     * tens of thousands of children one at a time to an expanded, showing item froze the window for seconds.
     */
    private void loadChildren(TreeItem<VarRow> item, VarRow row) {
        if (!DebugValues.fetchedByPage(row.indexed())) {
            actions.loadChildren(row.ref(), all -> showPage(item, row, all, 0));
            return;
        }
        if (row.named() > 0) {
            actions.loadChildrenPage(row.ref(), false, 0, 0, named -> {
                append(item, rows(row, named), false);
                requestPage(item, row, 0);
            });
        } else {
            requestPage(item, row, 0);
        }
    }

    /** Asks the adapter for the indexed children {@code start…} of {@code row} and appends them. */
    private void requestPage(TreeItem<VarRow> item, VarRow row, int start) {
        int count = DebugValues.nextPage(start, row.indexed());
        actions.loadChildrenPage(row.ref(), true, start, count, page -> {
            if (page.size() > count) {
                // The adapter ignored start/count and sent the whole remainder: page through that instead.
                showPage(item, row, page, 0);
                return;
            }
            append(item, rows(row, page), dropMoreRow(item));
            int shown = start + page.size();
            int next = DebugValues.nextPage(shown, row.indexed());
            if (next > 0 && !page.isEmpty()) {
                item.getChildren().add(moreRow(next, row.indexed() - shown, () -> requestPage(item, row, shown)));
            }
        });
    }

    /** Appends the next page of {@code all} — children already fetched — from {@code start}. */
    private void showPage(TreeItem<VarRow> item, VarRow row, List<DapModels.VariableInfo> all, int start) {
        int end = start + DebugValues.nextPage(start, all.size());
        append(item, rows(row, all.subList(start, end)), dropMoreRow(item));
        int next = DebugValues.nextPage(end, all.size());
        if (next > 0) {
            item.getChildren().add(moreRow(next, all.size() - end, () -> showPage(item, row, all, end)));
        }
    }

    /** Adds one page of rows; {@code select} keeps the selection where the "show more" row just was. */
    private void append(TreeItem<VarRow> item, List<TreeItem<VarRow>> children, boolean select) {
        item.getChildren().addAll(children); // one change event, however many rows
        children.forEach(this::noteValue);
        if (filterable(item)) {
            scopeRows.computeIfAbsent(item, k -> new ArrayList<>()).addAll(children);
            if (filtering()) {
                item.getChildren().removeIf(c -> !(c instanceof MoreItem) && !matchesFilter(c));
                children = children.stream().filter(this::matchesFilter).toList();
            }
        }
        children.forEach(this::restoreState);
        if (select && !children.isEmpty()) {
            variables.getSelectionModel().select(children.get(0));
        }
    }

    private List<TreeItem<VarRow>> rows(VarRow parent, List<DapModels.VariableInfo> vars) {
        List<TreeItem<VarRow>> out = new ArrayList<>(vars.size());
        for (DapModels.VariableInfo v : vars) {
            out.add(lazyItem(variableRow(v, parent.ref())));
        }
        return out;
    }

    /** Pure: the tree row of variable {@code v} in container {@code parentRef}. */
    static VarRow variableRow(DapModels.VariableInfo v, int parentRef) {
        // A lazy row still lazy here was not resolved (the budget ran out, or the adapter did not answer): it loads
        // on a click like one the budget left (B201).
        DapModels.ValueNote note = v.note() != null
                ? v.note()
                : v.lazy() && v.variablesReference() > 0 ? DapModels.ValueNote.NOT_LOADED : null;
        return new VarRow(
                v.name(),
                v.value(),
                v.type() == null ? "" : v.type(),
                v.variablesReference(),
                parentRef,
                Kind.VARIABLE,
                v.namedVariables(),
                v.indexedVariables(),
                false,
                note,
                v.evaluateName());
    }

    /**
     * Loads a row the stop's budget left unloaded and puts the loaded row in its place (B201); {@code expand}: then
     * shows its fields. While it loads, the row says so; a tree rebuilt meanwhile is left alone.
     */
    private void loadRow(TreeItem<VarRow> item, boolean expand) {
        VarRow row = item == null ? null : item.getValue();
        if (row == null || !row.notLoaded() || lastState != DapManager.State.SUSPENDED) {
            return;
        }
        item.setValue(new VarRow(
                row.name(),
                row.value(),
                row.type(),
                row.ref(),
                row.parentRef(),
                row.kind(),
                row.named(),
                row.indexed(),
                false,
                DapModels.ValueNote.LOADING,
                row.evaluateName()));
        DapModels.VariableInfo asked = new DapModels.VariableInfo(
                row.name(),
                row.value(),
                row.type(),
                row.ref(),
                row.named(),
                row.indexed(),
                true,
                null,
                row.evaluateName());
        actions.loadValue(asked, v -> {
            TreeItem<VarRow> parent = item.getParent();
            int idx = parent == null ? -1 : parent.getChildren().indexOf(item);
            if (idx < 0) {
                return;
            }
            boolean selected = variables.getSelectionModel().getSelectedItem() == item;
            TreeItem<VarRow> loaded = lazyItem(variableRow(v, row.parentRef()));
            parent.getChildren().set(idx, loaded);
            List<TreeItem<VarRow>> all = scopeRows.get(parent);
            if (all != null && all.indexOf(item) >= 0) {
                all.set(all.indexOf(item), loaded);
            }
            noteValue(loaded);
            if (selected) {
                variables.getSelectionModel().select(loaded);
            }
            if (expand && !loaded.isLeaf() && !loaded.getValue().notLoaded()) {
                loaded.setExpanded(true);
            }
        });
    }

    private static MoreItem moreRow(int next, int remaining, Runnable load) {
        return new MoreItem(tr("debugpanel.showMore", next, remaining), load);
    }

    /** Removes the trailing "show more" row, if any; returns whether it was the selected row. */
    private boolean dropMoreRow(TreeItem<VarRow> item) {
        var children = item.getChildren();
        if (children.isEmpty() || !(children.get(children.size() - 1) instanceof MoreItem more)) {
            return false;
        }
        boolean selected = variables.getSelectionModel().getSelectedItem() == more;
        children.remove(children.size() - 1);
        return selected;
    }

    /** Activates a "show more" row (double-click / Enter): loads the next page of its container. */
    private void showMore(TreeItem<VarRow> selected) {
        if (selected instanceof MoreItem more && !more.requested && lastState == DapManager.State.SUSPENDED) {
            more.requested = true;
            more.load.run();
        }
    }

    /**
     * A click on a stack-trace line ({@code at Main.main(Main.java:22)}, drawn as a link) opens that line; one
     * click, as IntelliJ and VS Code do — it took a double-click before. A drag that selects text is
     * not a click on a link.
     */
    private void installLinkClicks() {
        console.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY
                    || !e.isStillSincePress()
                    || console.getSelection().getLength() > 0) {
                return;
            }
            var hit = console.hit(e.getX(), e.getY());
            if (hit.getCharacterIndex().isPresent()
                    && consoleTree.activate(hit.getCharacterIndex().getAsInt())) {
                return; // a value or group opened or closed, or an output event's source line opened
            }
            if (onLink == null) {
                return;
            }
            int par = console.offsetToPosition(hit.getInsertionIndex(), TwoDimensional.Bias.Forward)
                    .getMajor();
            StackTraceLinks.Link link =
                    StackTraceLinks.parse(console.getParagraph(par).getText());
            if (link != null) {
                onLink.accept(link);
            }
        });
    }

    /** Opens the source line an output event named (its link in the console). */
    private void openLocation(DebugConsoleTree.StackLocation at) {
        if (onLink != null) {
            onLink.accept(new StackTraceLinks.Link(at.file().toString(), at.line()));
        }
    }

    /** Empties the console (its context menu, and each new launch — see {@code DebugCoordinator}). */
    public void clearConsole() {
        appender.discard();
        console.clear();
        consoleTree.reset();
        if (appender.trimmed()) {
            appender.resetTrimmed();
            refreshStatus();
        }
    }

    @Override
    public void focusFirstItem() {
        stack.requestFocus();
    }

    // --- debug history (time travel lite) ------------------------------------------------------------

    /** The stops of this session (and, once it ended, of the last one), as they were shown. */
    private final DebugHistory stopHistory = new DebugHistory();

    /** The earlier stop shown instead of the live one, or null. */
    private DebugHistory.@Nullable Stop viewing;

    /** The frame of {@link #viewing} shown, or -1. */
    private int viewingFrame = -1;

    /** The live variables tree, kept while an earlier stop is shown. */
    private @Nullable TreeItem<VarRow> liveRoot;

    /** The program stopped; the stop is recorded when its call stack arrives. */
    private boolean historyStopPending;

    /**
     * Stamps that only grow, shared by every panel: one is taken when a session starts and when a stop's call stack
     * arrives, so an agent tells a new session or stop from the last by its stamp changing, also across panels.
     */
    private static final java.util.concurrent.atomic.AtomicLong STAMPS = new java.util.concurrent.atomic.AtomicLong();

    private long stopStamp;
    private long startStamp;

    /** The stamp of this panel's last stop shown with its call stack (0: none). FX thread. */
    long stopStamp() {
        return stopStamp;
    }

    /** The stamp of this panel's last session start (0: none). FX thread. */
    long startStamp() {
        return startStamp;
    }

    /** Why the program stopped, and which thread did, for the stop recorded next. */
    private String historyReason = "";

    private int historyThreadId = -1;

    /** The frame of the live stop whose values are being recorded, or -1. */
    private int recordingFrame = -1;

    private final Button historyBack = new Button();
    private final Button historyForward = new Button();
    private final Label historyLabel = new Label();
    private final HBox historyBanner = UiZoom.spacing(new HBox(), 8);
    private final Label historyBannerText = new Label();

    /** The stops recorded (tests, the coordinator's list and settings). */
    DebugHistory history() {
        return stopHistory;
    }

    /** The earlier stop shown, or null while the live one is. */
    DebugHistory.@Nullable Stop viewing() {
        return viewing;
    }

    /** The thread that stopped, for the stop recorded next (the coordinator says it before the call stack). */
    void setStoppedThread(int threadId) {
        historyThreadId = threadId;
    }

    /** Whether the stop being shown is the live one, recorded as its values load. */
    private boolean historyLive() {
        return viewing == null
                && !historyStopPending
                && lastState == DapManager.State.SUSPENDED
                && stopHistory.last() != null;
    }

    /** A Debug History toolbar button, named after the command it runs (title and live chord). */
    private Button historyButton(Button b, String commandId, Runnable action, Node icon) {
        b.setGraphic(icon);
        CommandTips.name(b, commandId);
        b.getStyleClass().addAll("flat", "debug-toolbar-button");
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
        return b;
    }

    /** The live frame's values were painted beside {@code line} of {@code file}: kept with the live stop. */
    void recordInlineValues(DapModels.StackFrameInfo frame, Path file, int line, Map<String, String> values) {
        DebugHistory.Stop live = stopHistory.last();
        if (historyLive() && live != null) {
            stopHistory.recordInline(live.frames.indexOf(frame), file, line, values);
        }
    }

    /** The live stop painted pinned values {@code shown} (by line) in {@code file}; null: none. */
    void recordPins(Path file, java.util.@Nullable Map<Integer, String> shown) {
        if (historyLive()) {
            stopHistory.recordPins(file, shown);
        }
    }

    /** The stop Back goes to: the one before the shown one, or the last one the program has left. */
    private DebugHistory.@Nullable Stop backTarget() {
        DebugHistory.Stop viewed = viewing;
        if (viewed != null) {
            return stopHistory.before(viewed);
        }
        DebugHistory.Stop last = stopHistory.last();
        if (last == null) {
            return null;
        }
        return lastState == DapManager.State.SUSPENDED ? stopHistory.before(last) : last;
    }

    /** Debug: Back (History): the stop before the one shown. */
    void historyBack() {
        DebugHistory.Stop target = backTarget();
        if (target != null) {
            viewStop(target, target.shownFrame);
        }
    }

    /** Debug: Forward (History): the stop after the one shown, and from the last one the live stop. */
    void historyForward() {
        DebugHistory.Stop viewed = viewing;
        if (viewed == null) {
            return;
        }
        DebugHistory.Stop next = stopHistory.after(viewed);
        boolean nextIsLive = next != null && next == stopHistory.last() && lastState == DapManager.State.SUSPENDED;
        if (next == null || nextIsLive) {
            if (lastState == DapManager.State.INACTIVE && next == null) {
                return; // the session's last stop: there is no live one to come back to
            }
            leaveHistory();
        } else {
            viewStop(next, next.shownFrame);
        }
    }

    /** Shows the stop numbered {@code number}, with its frame {@code frame} (-1: the one it selected). */
    boolean viewStop(int number, int frame) {
        DebugHistory.Stop stop = stopHistory.byNumber(number);
        if (stop == null) {
            return false;
        }
        boolean live = stop == stopHistory.last() && lastState == DapManager.State.SUSPENDED;
        if (live) {
            leaveHistory();
        } else {
            viewStop(stop, frame < 0 ? stop.shownFrame : frame);
        }
        return true;
    }

    /** Shows earlier stop {@code stop} read-only: its call stack, frame {@code frame}'s values, the banner. */
    void viewStop(DebugHistory.Stop stop, int frame) {
        if (viewing == null) {
            liveRoot = variables.getRoot();
        }
        viewing = stop;
        settingStack = true;
        try {
            stack.getItems().setAll(stop.frames);
            if (frame >= 0 && frame < stop.frames.size()) {
                stack.getSelectionModel().clearAndSelect(frame);
                stack.scrollTo(Math.max(0, frame - 1));
            }
        } finally {
            settingStack = false;
        }
        historyBannerText.setText(DebugPanelText.historyBanner(stop));
        showBanner(true);
        showHistoryFrame(stop, frame);
        refreshHistoryControls();
    }

    /** Shows frame {@code frame} of the stop gone back to: its values as they were, and its line in the editor. */
    private void showHistoryFrame(DebugHistory.Stop stop, int frame) {
        viewingFrame = frame;
        variables.setRoot(historyTree(stop, frame));
        if (frame >= 0) {
            actions.showHistoryFrame(stop, frame);
        }
    }

    /** Back to the live stop (or, the session over, to nothing): the live stack and values, the editor's too. */
    void leaveHistory() {
        if (viewing == null) {
            return;
        }
        viewing = null;
        viewingFrame = -1;
        showBanner(false);
        if (lastState == DapManager.State.INACTIVE) {
            stack.getItems().clear();
            variables.setRoot(idleRoot());
        } else {
            DapModels.StackFrameInfo selected = allFrames.stream()
                    .filter(f -> f.id() == selectedFrameId)
                    .findFirst()
                    .orElse(null);
            showFrames(selected == null ? 0 : Math.max(0, allFrames.indexOf(selected)));
            TreeItem<VarRow> root = liveRoot;
            variables.setRoot(root != null ? root : idleRoot());
        }
        liveRoot = null;
        actions.leaveHistory();
        refreshHistoryControls();
    }

    private void showBanner(boolean shown) {
        historyBanner.setVisible(shown);
        historyBanner.setManaged(shown);
    }

    /** Back and Forward as there is somewhere to go; the label names the stop shown. */
    private void refreshHistoryControls() {
        historyBack.setDisable(backTarget() == null);
        DebugHistory.Stop viewed = viewing;
        historyForward.setDisable(
                viewed == null || (stopHistory.after(viewed) == null && lastState == DapManager.State.INACTIVE));
        historyLabel.setText(viewed == null ? "" : DebugPanelText.historyLabel(viewed));
        historyLabel.setVisible(viewed != null);
        historyLabel.setManaged(viewed != null);
    }

    /**
     * The values frame {@code frame} of {@code stop} showed, as a tree: each row under the one its path names, the
     * top-level nodes (scopes, Watches) expanded, a row that had children but was not opened marked so.
     */
    private TreeItem<VarRow> historyTree(DebugHistory.Stop stop, int frame) {
        TreeItem<VarRow> root = new TreeItem<>();
        if (frame < 0 || !stop.hasRows(frame)) {
            root.getChildren()
                    .add(new TreeItem<>(new VarRow(tr("debugpanel.history.noValues"), "", "", 0, 0, Kind.MORE)));
            return root;
        }
        String exceptionText = stop.exception();
        if (exceptionText != null && frame == stop.shownFrame) {
            root.getChildren().add(new TreeItem<>(new VarRow(exceptionText, "", "", 0, 0, Kind.EXCEPTION)));
        }
        String watchesName = tr("debugpanel.watches");
        Map<List<String>, TreeItem<VarRow>> items = new HashMap<>();
        for (DebugHistory.Row r : stop.rows(frame)) {
            TreeItem<VarRow> parent = root;
            for (int depth = 1; depth < r.path().size(); depth++) {
                List<String> prefix = r.path().subList(0, depth);
                TreeItem<VarRow> found = items.get(prefix);
                if (found == null) {
                    found = new TreeItem<>(new VarRow(prefix.getLast(), "", "", 0, 0, Kind.SCOPE));
                    found.setExpanded(true);
                    parent.getChildren().add(found);
                    items.put(List.copyOf(prefix), found);
                }
                parent = found;
            }
            boolean watch = r.path().size() == 2 && r.path().getFirst().equals(watchesName);
            TreeItem<VarRow> item = items.get(r.path());
            VarRow row = new VarRow(r.name(), r.value(), r.type(), 0, 0, watch ? Kind.WATCH : Kind.VARIABLE);
            if (item == null) {
                item = new TreeItem<>(row);
                parent.getChildren().add(item);
                items.put(r.path(), item);
            } else {
                item.setValue(row); // created as a parent of an earlier row
            }
        }
        for (DebugHistory.Row r : stop.rows(frame)) {
            TreeItem<VarRow> item = items.get(r.path());
            if (item != null && r.expandable()) {
                if (item.getChildren().isEmpty()) {
                    item.getChildren()
                            .add(new TreeItem<>(
                                    new VarRow(tr("debugpanel.history.notOpened"), "", "", 0, 0, Kind.MORE)));
                } else {
                    item.setExpanded(true);
                }
            }
        }
        return root;
    }

    /** The variables menu at an earlier stop: copy, and Show Value History, as nothing there can be changed. */
    private void historyVarsMenu(ContextMenu menu, @Nullable VarRow row) {
        if (row == null || !(row.kind() == Kind.VARIABLE || row.kind() == Kind.WATCH || row.kind() == Kind.AUTO)) {
            MenuItem live = new MenuItem(tr("debugpanel.history.live"));
            MenuChords.tag(live, "debug.historyLive");
            live.setOnAction(e -> leaveHistory());
            menu.getItems().add(live);
            return;
        }
        MenuItem copyValue = new MenuItem(tr("debugpanel.copyValue"));
        MenuChords.tag(copyValue, "debug.copySelectedValue");
        copyValue.setOnAction(e -> copyToClipboard(DebugPanelText.copyValue(row.value())));
        MenuItem copyName = new MenuItem(tr("debugpanel.copyName"));
        MenuChords.tag(copyName, "debug.copySelectedName");
        copyName.setOnAction(e -> copyToClipboard(row.name()));
        menu.getItems().addAll(copyValue, copyName);
        MenuItem valueHistory = valueHistoryItem();
        if (valueHistory != null) {
            menu.getItems().add(valueHistory);
        }
    }

    /**
     * Show Value History for the selected row: its value at every stop kept where its frame showed it. Null when
     * nothing is recorded for the frame shown.
     */
    private javafx.scene.control.@Nullable MenuItem valueHistoryItem() {
        TreeItem<VarRow> item = variables.getSelectionModel().getSelectedItem();
        String key = shownFrameKey();
        if (item == null || item.getValue() == null || key == null) {
            return null;
        }
        List<String> path = pathOf(item);
        MenuItem show = new MenuItem(tr("debugpanel.history.valueHistory"));
        show.setOnAction(e -> showValueHistory(key, path));
        return MenuChords.tag(show, "debug.selectedValueHistory");
    }

    /** The history key of the frame whose values are shown (an earlier stop's, or the live one's), or null. */
    private @Nullable String shownFrameKey() {
        DebugHistory.Stop viewed = viewing;
        if (viewed != null) {
            return viewingFrame < 0 ? null : viewed.frameKey(viewingFrame);
        }
        DebugHistory.Stop live = stopHistory.last();
        return live == null || recordingFrame < 0 || !historyLive() ? null : live.frameKey(recordingFrame);
    }

    /** Lists {@code path}'s value at each stop its frame {@code key} showed it; a pick goes back to that stop. */
    void showValueHistory(String key, List<String> path) {
        List<DebugHistory.Seen> seen = stopHistory.valueHistory(key, path);
        String name = String.join(".", path.size() > 1 ? path.subList(1, path.size()) : path);
        actions.pickValueHistory(tr("debugpanel.history.valueHistoryTitle", name), seen, number -> {
            DebugHistory.Stop stop = stopHistory.byNumber(number);
            if (stop != null) {
                viewStop(number, stop.frameIndex(key));
            }
        });
    }
}
