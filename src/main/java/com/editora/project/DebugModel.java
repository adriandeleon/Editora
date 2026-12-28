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
        touch(); // a debug tool read it: someone looks at the stop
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
        touch();
        dap.resume();
        return true;
    }

    /** Steps over the line it is paused on. False when it is not paused. */
    public boolean stepOver() {
        if (!suspended()) {
            return false;
        }
        touch();
        dap.stepOver();
        return true;
    }

    /** Steps into the call on the line. False when it is not paused. */
    public boolean stepInto() {
        if (!suspended()) {
            return false;
        }
        touch();
        dap.stepInto();
        return true;
    }

    /** Steps out to the caller. False when it is not paused. */
    public boolean stepOut() {
        if (!suspended()) {
            return false;
        }
        touch();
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
        touch();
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

    // --- who looks at it: the forgotten-session rule (docs/ade-debugger.md, decision 8) -----------------

    /** The time, in nanoseconds, the model reads (tests set their own). */
    private java.util.function.LongSupplier clock = System::nanoTime;

    /** When someone last acted on the session or read it ({@link #clock}). */
    private long lastActive = System.nanoTime();

    /** How many panes show the session now. */
    private int viewers;

    /** Whether it ended because it stayed paused with nobody looking ({@link #forget}). */
    private boolean forgotten;

    /** Sets the clock (tests). */
    void useClock(java.util.function.LongSupplier clock) {
        this.clock = clock;
        this.lastActive = clock.getAsLong();
    }

    /** Someone acted on the session or read it now: a step, an evaluation, a debug tool's read. */
    public void touch() {
        lastActive = clock.getAsLong();
    }

    /** How long ago, in nanoseconds, someone last acted on the session or read it. */
    long idleNanos() {
        return clock.getAsLong() - lastActive;
    }

    /** A pane shows the session ({@code on}) or stopped showing it: a session on screen is looked at. FX thread. */
    public void view(boolean on) {
        viewers = Math.max(0, viewers + (on ? 1 : -1));
        touch();
    }

    /** Whether a pane shows the session now. */
    public boolean viewed() {
        return viewers > 0;
    }

    /** Whether the session ended because it stayed paused with nobody looking. */
    public boolean forgotten() {
        return forgotten;
    }

    /** Ends the session that stayed paused with nobody looking (decision 8): its program and adapter end. FX thread. */
    void forget(String why) {
        if (ended) {
            return;
        }
        forgotten = true;
        line(why);
        endReason = why;
        stop();
    }

    // --- hot code replace of the agent's writes (§2h, decision 10) -----------------------------------

    /** Java files written since the last replace, which the running program does not have yet. */
    private final java.util.Set<Path> unreplaced = new java.util.LinkedHashSet<>();

    /** A replace is under way. */
    private boolean replacing;

    /** An edit came in {@code AUTO} while a replace ran: one more replace follows it. */
    private boolean replaceAgain;

    /** What the last replace did, in a line, until a debug tool reads it ({@link #takeCodeReplaceNote}). */
    private @Nullable String codeReplaceNote;

    /** The files the program took since a debug tool last read {@link #codeReplaceNote}. */
    private final java.util.Set<Path> loadedUnread = new java.util.LinkedHashSet<>();

    /** The files the program refused and has not taken since, and what was said; until a debug tool reads it. */
    private java.util.List<Path> refusedFiles = java.util.List.of();

    private String refusedLine = "";

    /** Files that did not compile: the replace that follows builds them too, and speaks for them. */
    private final java.util.Set<Path> uncompiled = new java.util.LinkedHashSet<>();

    /** Whether this is a running Java program, which can take an edit of its source. FX thread. */
    public boolean takesJavaEdits() {
        return !ended && dap.canReplaceCode();
    }

    /** Whether a replace is under way. FX thread. */
    boolean replacing() {
        return replacing && !ended;
    }

    /** Java files changed after this moment may not be in the program ({@code apply_changes}). */
    private java.time.Instant codeAsOf = java.time.Instant.now();

    /** The moment after which a changed Java file may not be in the program. FX thread. */
    public java.time.Instant codeAsOf() {
        return codeAsOf;
    }

    /**
     * Every Java file changed up to {@code when} was offered to the program. Moves {@link #codeAsOf} there, unless the
     * program refused one or one did not compile: the next look finds those again. FX thread.
     */
    public void offeredUpTo(java.time.Instant when) {
        if (refusedFiles.isEmpty() && uncompiled.isEmpty()) {
            codeAsOf = when;
        }
    }

    /**
     * {@code file} was written through the folder's writer (the agent's edit): a Java session that can take changed
     * code takes it at once in {@code AUTO}, waits for Apply Code Changes in {@code MANUAL}, and keeps the old code in
     * {@code OFF}. Any other session, or file, is left as it runs. FX thread.
     */
    public void sourceWritten(Path file, DapManager.CodeReplaceMode mode) {
        if (ended || !file.toString().endsWith(".java") || !dap.canReplaceCode()) {
            return;
        }
        switch (mode) {
            case OFF -> {
                // the user keeps the running code as it is
            }
            case MANUAL -> {
                unreplaced.add(file);
                codeReplaceNote = "Your edit to " + file.getFileName() + " is not in the running program yet: the user"
                        + " applies code changes by hand (Settings → Debugging → Hot code replace: manual).";
                changed.accept(this);
            }
            case AUTO -> {
                unreplaced.add(file);
                replaceAgain = replacing;
                applyCodeChanges();
            }
        }
    }

    /** Whether written Java edits wait for Apply Code Changes ({@code MANUAL}). */
    public boolean codeChangesWaiting() {
        return !unreplaced.isEmpty() && !replacing && !ended;
    }

    /**
     * Apply Code Changes: has the program load the Java files written since the last replace. The outcome is a console
     * line, and the next debug tool result says it ({@link #takeCodeReplaceNote}). False when there is nothing to
     * apply. FX thread.
     */
    public boolean applyCodeChanges() {
        if (ended || unreplaced.isEmpty() || replacing || !dap.canReplaceCode()) {
            return false;
        }
        uncompiled.addAll(unreplaced);
        java.util.List<Path> files = java.util.List.copyOf(uncompiled);
        uncompiled.clear();
        unreplaced.clear();
        replacing = true;
        changed.accept(this);
        dap.applyCodeChanges(files.get(files.size() - 1), outcome -> {
            replacing = false;
            if (ended) {
                return;
            }
            String said = codeReplaceLine(outcome, files);
            line(said);
            noteReplace(outcome, files, said);
            changed.accept(this);
            if (replaceAgain) {
                replaceAgain = false;
                applyCodeChanges(); // what was written while this one was built
            }
        });
        return true;
    }

    /**
     * Keeps what a replace of {@code files} did, {@code said}, for the agent. Several edits may go by before it asks, so
     * the note covers all it has not read: every file the program took, and in front of them a refusal, as long as the
     * program lacks that edit. "Nothing changed" right after a replace that worked means its build had these files too
     * (two edits at once): the program has them.
     */
    private void noteReplace(DapManager.CodeReplaceOutcome outcome, java.util.List<Path> files, String said) {
        String now = said;
        switch (outcome.result()) {
            case APPLIED -> {
                loadedUnread.addAll(files);
                now = codeReplaceLine(outcome, java.util.List.copyOf(loadedUnread));
                if (files.containsAll(refusedFiles)) {
                    refusedFiles = java.util.List.of();
                    refusedLine = "";
                }
            }
            case NOTHING_CHANGED -> {
                if (!loadedUnread.isEmpty()) {
                    loadedUnread.addAll(files);
                    now = codeReplaceLine(
                            new DapManager.CodeReplaceOutcome(
                                    DapManager.CodeReplaceResult.APPLIED, java.util.List.of(), ""),
                            java.util.List.copyOf(loadedUnread));
                }
            }
            case COMPILE_ERRORS -> uncompiled.addAll(files);
            case FAILED -> {
                refusedFiles = files;
                refusedLine = said;
                files.forEach(loadedUnread::remove); // it has an earlier edit of them, not this one
            }
            default -> {
                // said as it is
            }
        }
        codeReplaceNote = refusedLine.isEmpty() || refusedLine.equals(now) ? now : refusedLine + "\n" + now;
    }

    /** What a replace of {@code files} did, in a line for the console and the agent. Pure. */
    static String codeReplaceLine(DapManager.CodeReplaceOutcome outcome, java.util.List<Path> files) {
        String names = String.join(
                ", ", files.stream().map(f -> String.valueOf(f.getFileName())).toList());
        String more = outcome.message() == null || outcome.message().isBlank() ? "" : " (" + outcome.message() + ")";
        return switch (outcome.result()) {
            case APPLIED ->
                "Hot code replace: the running program now has the edits to " + names + more
                        + ". Methods already running keep their old code until they are called again.";
            case NOTHING_CHANGED ->
                "Hot code replace: nothing the running program runs changed with the edits to " + names + ".";
            case COMPILE_ERRORS ->
                "Hot code replace: " + names + " does not compile, so the running program keeps its old code.";
            case JAVAC_CLASSES ->
                "Hot code replace: the language server cannot build this folder, so the running"
                        + " program keeps its old code. Restart the debug session to run the edits.";
            case NO_SESSION -> "Hot code replace: the session ended before the edits to " + names + " were loaded.";
            default ->
                "Hot code replace: the running program could not take the edits to " + names + more
                        + ". Restart the debug session to run the new code.";
        };
    }

    /** What the last replace did, once: the next debug tool result carries it to the agent. Null when nothing new. */
    public @Nullable String takeCodeReplaceNote() {
        String note = codeReplaceNote;
        codeReplaceNote = null;
        loadedUnread.clear();
        refusedFiles = java.util.List.of();
        refusedLine = "";
        return note;
    }

    /** Why the last stop happened ({@code breakpoint}, {@code step}, {@code exception}…); "" while it runs. */
    public String stopReason() {
        return stopReason;
    }
}
