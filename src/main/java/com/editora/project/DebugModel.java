package com.editora.project;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * The state of one debug session that no window shows (docs/ade-debugger.md §2b): what {@code DebugPanel} keeps for a
 * window's session, without the panel. It hears its {@link DapManager} as that manager's listener and keeps the
 * session's state, the stop's call stack, the top frame's scopes and variables as far as they were fetched, the
 * exception of an exception stop, a bounded tail of the program's output, the adapter's word on each file's
 * breakpoints, and who started it. {@link #snapshot} answers what {@link McpBridge#debugState} needs, so a windowless
 * bridge and a window's bridge answer the same shape.
 *
 * <p>FX-confined, as its manager's callbacks are: read it on the FX thread.
 */
public final class DebugModel implements DapManager.Listener {

    /** The most output lines a session keeps (its oldest go first). */
    public static final int CONSOLE_LINES = 500;

    /** The most variable rows a stop fetches for the top frame, scope rows included. */
    public static final int VARIABLE_ROWS = 80;

    /** Start and stop stamps for every session of the app: a new one is always larger than any before it. */
    private static final AtomicLong STAMPS = new AtomicLong();

    /** The state {@link #snapshot} reports while the launch prepares (a build that forks a test JVM). */
    public static final String STARTING = "STARTING";

    private final Path folder;
    private final String starter;
    private final String label;
    private final DapManager dap;
    private final Consumer<DebugModel> changed;

    /** The manager's state once it reported one; {@code STARTING} until then. */
    private DapManager.@Nullable State state;

    private final long startStamp = STAMPS.incrementAndGet();
    private long stopStamp;
    private boolean live;
    private boolean ended;
    private @Nullable String endReason;
    private boolean takenOver;
    private int stoppedThread = -1;
    /** Whether the current suspension's stack has arrived (a stopped event can trail the state). */
    private boolean stopArrived;

    private String stopReason = "";
    private List<DapModels.StackFrameInfo> frames = List.of();
    private int selectedFrame = -1;
    private final List<McpBridge.Variable> variables = new ArrayList<>();
    private DapModels.@Nullable ExceptionInfo exception;
    private final Deque<String> console = new ArrayDeque<>();
    private final Map<Path, List<DapModels.BreakpointStatus>> breakpointStatuses = new LinkedHashMap<>();
    /** What ends what the launch started besides the adapter (a build that forked the test JVM); null for none. */
    private @Nullable Runnable stopOwner;

    /**
     * @param folder the folder whose debugger runs it
     * @param starter who started it: {@code "user"}, or the id of the agent's bridge (docs/ade-debugger.md §2g)
     * @param label what the session is called ({@code ShelfTest.java:42})
     * @param dap its own manager; this model becomes its listener
     * @param changed told on the FX thread each time something here changed
     */
    DebugModel(Path folder, String starter, String label, DapManager dap, Consumer<DebugModel> changed) {
        this.folder = folder;
        this.starter = starter;
        this.label = label;
        this.dap = dap;
        this.changed = changed;
    }

    /** The folder whose debugger runs this session. */
    public Path folder() {
        return folder;
    }

    /** Who started it: {@code "user"} or an agent bridge's id. */
    public String starter() {
        return starter;
    }

    /** What the session is called. */
    public String label() {
        return label;
    }

    /** The session's manager (the folder debugger's; tests). */
    DapManager manager() {
        return dap;
    }

    /**
     * The state as {@link McpBridge.DebugState} names it: {@code STARTING} until the manager says otherwise, and
     * {@code RUNNING} while a suspension's stack has not arrived, so a reader that sees {@code SUSPENDED} sees the stop.
     */
    public String state() {
        if (ended) {
            return DapManager.State.TERMINATED.name();
        }
        DapManager.State s = state;
        if (s == DapManager.State.SUSPENDED && !stopArrived) {
            return DapManager.State.RUNNING.name();
        }
        return s == null || s == DapManager.State.INACTIVE ? STARTING : s.name();
    }

    /** Whether the session has ended (stopped, run to the end, failed to start). */
    public boolean ended() {
        return ended;
    }

    /** Why it ended when that was not the program's own end: a launch that failed, an adapter that was lost. */
    public @Nullable String endReason() {
        return endReason;
    }

    /** The stamp of this session's start: larger than any session's before it. */
    public long startStamp() {
        return startStamp;
    }

    /** The stamp of the last stop, once its call stack arrived; 0 before the first. */
    public long stopStamp() {
        return stopStamp;
    }

    /** Whether the user acted on it, which makes it theirs: it then outlives its agent (§3c). */
    public boolean takenOver() {
        return takenOver;
    }

    /** The user acted on the session (in the Debug pane): it is theirs now. */
    public void takeOver() {
        if (!takenOver) {
            takenOver = true;
            changed.accept(this);
        }
    }

    /** The call stack of the last stop, top frame first; empty while it runs. */
    public List<DapModels.StackFrameInfo> frames() {
        return frames;
    }

    /** The exception the program is stopped on, or null. */
    public DapModels.@Nullable ExceptionInfo exception() {
        return exception;
    }

    /** The program's and the adapter's output, oldest first, at most {@link #CONSOLE_LINES} lines. */
    public List<String> console() {
        return List.copyOf(console);
    }

    /** What the adapter last said about each file's breakpoints. */
    public Map<Path, List<DapModels.BreakpointStatus>> breakpointStatuses() {
        return Map.copyOf(breakpointStatuses);
    }

    /**
     * What a debug tool reads: the state, the call stack, the selected frame and at most {@code maxRows} variable rows
     * of it (scopes at depth 0).
     */
    public McpBridge.DebugState snapshot(int maxRows) {
        List<McpBridge.Frame> out = new ArrayList<>();
        for (DapModels.StackFrameInfo f : frames) {
            out.add(new McpBridge.Frame( // the model's lines are 0-based, the bridge's 1-based (DAP's columns are)
                    f.id(),
                    f.name(),
                    f.file() == null ? "" : String.valueOf(f.file()),
                    f.line() < 0 ? 0 : f.line() + 1,
                    f.column()));
        }
        List<McpBridge.Variable> rows =
                variables.size() <= maxRows ? List.copyOf(variables) : List.copyOf(variables.subList(0, maxRows));
        return new McpBridge.DebugState(state(), out, selectedFrame, rows);
    }

    // --- controls ---------------------------------------------------------------------------------

    /** Continue: runs to the next breakpoint or the end. False when it is not paused. */
    public boolean resume() {
        if (!suspended()) {
            return false;
        }
        dap.resume();
        return true;
    }

    /** Steps over the line it is paused on. False when it is not paused. */
    public boolean stepOver() {
        if (!suspended()) {
            return false;
        }
        dap.stepOver();
        return true;
    }

    /** Steps into the call on the line. False when it is not paused. */
    public boolean stepInto() {
        if (!suspended()) {
            return false;
        }
        dap.stepInto();
        return true;
    }

    /** Steps out to the caller. False when it is not paused. */
    public boolean stepOut() {
        if (!suspended()) {
            return false;
        }
        dap.stepOut();
        return true;
    }

    /**
     * Evaluates {@code expression} in the selected frame. {@code answer} gets the manager's evaluation; a session that
     * is not paused is refused with {@code refused} at once.
     */
    public void evaluate(String expression, Consumer<ConsoleEvaluation> answer, Consumer<String> refused) {
        if (!suspended() || selectedFrame < 0) {
            refused.accept("The program is not paused: evaluate needs a paused frame.");
            return;
        }
        dap.evaluate(expression, selectedFrame, "repl", answer);
    }

    /** The frame the variables and evaluations are of: the top frame at a stop, or the one picked since; -1 for none. */
    public int selectedFrame() {
        return selectedFrame;
    }

    /**
     * Picks frame {@code frameId} of the stop: its variables are read again, and evaluations run in it. False when it
     * is not paused or the stop has no such frame. FX thread.
     */
    public boolean selectFrame(int frameId) {
        if (!suspended() || frames.stream().noneMatch(f -> f.id() == frameId)) {
            return false;
        }
        if (frameId != selectedFrame) {
            selectedFrame = frameId;
            variables.clear();
            changed.accept(this);
            fetchVariables(frameId, stopStamp);
        }
        return true;
    }

    /**
     * The selected frame's scopes, for a view that expands them itself (the ADE's Debug pane): {@code answer} hears
     * them on the FX thread, unless a newer stop or the end comes first, when it hears nothing.
     */
    public void scopes(Consumer<List<DapModels.ScopeInfo>> answer) {
        long stop = stopStamp;
        int frame = selectedFrame;
        if (!suspended() || frame < 0) {
            return;
        }
        dap.scopes(frame, scopes -> {
            if (stop == stopStamp && frame == selectedFrame && !ended) {
                answer.accept(scopes);
            }
        });
    }

    /** The children of variable or scope {@code ref} at this stop, as {@link #scopes} answers. */
    public void children(int ref, Consumer<List<DapModels.VariableInfo>> answer) {
        long stop = stopStamp;
        if (!suspended() || ref <= 0) {
            return;
        }
        dap.variables(ref, vars -> {
            if (stop == stopStamp && !ended) {
                answer.accept(vars);
            }
        });
    }

    /** Ends the session: its adapter, its program and what the launch started around it. */
    public void stop() {
        if (ended) {
            return;
        }
        if (state == null) {
            end("Stopped before the program started.");
        }
        dap.stop();
        runStopOwner();
    }

    private boolean suspended() {
        return !ended && state == DapManager.State.SUSPENDED;
    }

    /** Sets what ends what the launch started besides the adapter. */
    void setStopOwner(@Nullable Runnable owner) {
        this.stopOwner = owner;
    }

    private void runStopOwner() {
        Runnable owner = stopOwner;
        stopOwner = null;
        if (owner != null) {
            owner.run();
        }
    }

    /** The launch could not start the session: it ends with {@code why}. FX thread. */
    void launchFailed(String why) {
        if (!ended) {
            line("[error] " + why);
            end(why);
            runStopOwner();
        }
    }

    // --- DapManager.Listener --------------------------------------------------------------------------

    @Override
    public void onState(DapManager.State s) {
        if (ended) {
            return;
        }
        if (s == DapManager.State.STARTING || s == DapManager.State.RUNNING || s == DapManager.State.SUSPENDED) {
            live = true;
            state = s;
            if (s != DapManager.State.SUSPENDED) {
                clearStop();
            }
            changed.accept(this);
            return;
        }
        if (live) { // INACTIVE or TERMINATED after it ran: the session is over
            state = s;
            end(null);
            runStopOwner();
        }
    }

    @Override
    public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> stack) {
        if (ended) {
            return;
        }
        stoppedThread = threadId;
        stopArrived = true;
        stopReason = reason == null ? "" : reason;
        frames = List.copyOf(stack);
        selectedFrame = frames.isEmpty() ? -1 : frames.get(0).id();
        variables.clear();
        if (!"exception".equals(stopReason)) {
            exception = null;
        }
        stopStamp = STAMPS.incrementAndGet();
        changed.accept(this);
        fetchVariables(selectedFrame, stopStamp);
    }

    /** The selected frame's scopes, then each cheap scope's variables, up to {@link #VARIABLE_ROWS} rows. */
    private void fetchVariables(int frameId, long stop) {
        if (frameId < 0) {
            return;
        }
        dap.scopes(frameId, scopes -> {
            if (stop != stopStamp || ended) {
                return; // a newer stop (or the end) came first
            }
            fetchScopes(new ArrayList<>(scopes), stop, new ArrayList<>());
        });
    }

    /**
     * Reads each scope's variables in turn into {@code rows}, and shows them all once the last has come, so a reader
     * never sees a scope without the variables that follow it.
     */
    private void fetchScopes(List<DapModels.ScopeInfo> scopes, long stop, List<McpBridge.Variable> rows) {
        while (!scopes.isEmpty() && rows.size() < VARIABLE_ROWS) {
            DapModels.ScopeInfo scope = scopes.remove(0);
            rows.add(new McpBridge.Variable(0, scope.name(), "", ""));
            if (scope.expensive() || scope.variablesReference() <= 0) {
                continue; // a global scope: listed, not fetched, as the Debug window leaves it collapsed
            }
            dap.variables(scope.variablesReference(), vars -> {
                if (stop != stopStamp || ended) {
                    return;
                }
                for (DapModels.VariableInfo v : vars) {
                    if (rows.size() >= VARIABLE_ROWS) {
                        break;
                    }
                    rows.add(new McpBridge.Variable(
                            1, v.name(), v.type() == null ? "" : v.type(), v.value() == null ? "" : v.value()));
                }
                fetchScopes(scopes, stop, rows);
            });
            return; // the rest follow this scope's answer, so the rows stay in scope order
        }
        variables.clear();
        variables.addAll(rows);
        changed.accept(this);
    }

    @Override
    public void onOutput(String text, String category) {
        if (text == null || text.isEmpty() || "telemetry".equals(category)) {
            return;
        }
        for (String l : text.split("\n", -1)) {
            if (!l.isEmpty()) {
                line(l.endsWith("\r") ? l.substring(0, l.length() - 1) : l);
            }
        }
        changed.accept(this);
    }

    @Override
    public void onError(@Nullable String message) {
        String why = message == null || message.isBlank() ? "The debugger reported an error." : message.strip();
        line("[error] " + why);
        if (!live && !ended) {
            end(why); // refused before it ran: the manager never goes live, so this is its end
            runStopOwner();
            return;
        }
        changed.accept(this);
    }

    @Override
    public void onBreakpointStatus(Path file, List<DapModels.BreakpointStatus> statuses, boolean whole) {
        if (whole) {
            breakpointStatuses.put(file, List.copyOf(statuses));
        } else {
            List<DapModels.BreakpointStatus> now = new ArrayList<>(breakpointStatuses.getOrDefault(file, List.of()));
            for (DapModels.BreakpointStatus s : statuses) {
                now.removeIf(o -> o.line() == s.line());
                now.add(s);
            }
            breakpointStatuses.put(file, List.copyOf(now));
        }
        changed.accept(this);
    }

    @Override
    public void onExceptionInfo(int threadId, DapModels.ExceptionInfo info) {
        if (threadId == stoppedThread) {
            exception = info;
            changed.accept(this);
        }
    }

    @Override
    public void onProgramExit(int code) {
        line("[exit] The program ended with exit code " + code + ".");
        changed.accept(this);
    }

    @Override
    public void onAdapterLost(@Nullable String language, String stderrSuffix) {
        String who = language == null || language.isBlank() ? "The debug adapter" : language + "'s debug adapter";
        endReason = who + " stopped while the program ran.";
        line("[error] " + endReason + (stderrSuffix.isBlank() ? "" : "\n" + stderrSuffix.strip()));
        changed.accept(this);
    }

    @Override
    public void onStatus(String message) {
        if (message != null && !message.isBlank()) {
            line("[status] " + message.strip());
            changed.accept(this);
        }
    }

    @Override
    public void onNotice(String message, boolean error) {
        onStatus(message);
    }

    // --- parts ----------------------------------------------------------------------------------------

    private void clearStop() {
        frames = List.of();
        selectedFrame = -1;
        variables.clear();
        exception = null;
        stoppedThread = -1;
        stopArrived = false;
        stopReason = "";
    }

    private void line(String text) {
        console.addLast(text);
        while (console.size() > CONSOLE_LINES) {
            console.removeFirst();
        }
    }

    private void end(@Nullable String why) {
        ended = true;
        if (why != null && endReason == null) {
            endReason = why;
        }
        clearStop();
        changed.accept(this);
    }

    /** Why the last stop happened ({@code breakpoint}, {@code step}, {@code exception}…); "" while it runs. */
    public String stopReason() {
        return stopReason;
    }
}
