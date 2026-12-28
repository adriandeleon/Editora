package com.editora.mcp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

/**
 * The seam between the off-FX MCP server thread and the FX-thread editor state. Implemented by
 * {@code MainController}, so the {@code mcp} package never imports {@code ui} internals. Each method
 * is called from an HTTP worker thread and is responsible for marshaling its reads onto the JavaFX
 * thread (the controller does this with a blocking {@code Platform.runLater} helper).
 *
 * <p>The nested records are plain data carriers; {@link McpTools} maps them to JSON by hand (it never
 * reflects on these types), so no {@code module-info} {@code opens} is needed for the {@code mcp}
 * package.
 */
public interface McpBridge {

    /** One open tab/buffer. {@code path} is null for an unsaved (untitled) buffer. */
    record OpenFile(@Nullable String path, String title, String language, boolean dirty, boolean active) {}

    /** One tab in the strip — including non-editor tabs. {@code type} is {@code editor}/{@code image}/
     *  {@code hex}/{@code diff}/{@code merge}/{@code welcome}/{@code other}; {@code path} is null when the
     *  tab has no file (Welcome, an untitled buffer). */
    record TabInfo(String type, String title, @Nullable String path, boolean active) {}

    /** One scanned TODO/highlight match (1-based line/col). {@code keyword}/{@code tag}/{@code priority}
     *  are the parsed comment structure ({@code null} when absent). */
    record TodoItem(
            String file,
            int line,
            int col,
            String keyword,
            @Nullable String tag,
            @Nullable String priority,
            String text) {}

    /** A buffer's live (possibly unsaved) text plus identity. */
    record BufferContent(@Nullable String path, String title, String language, boolean dirty, String text) {}

    /** A flattened LSP diagnostic (1-based line/col for human/agent consumption). */
    record Diagnostic(int line, int col, int endLine, int endCol, String severity, String message, String origin) {
        /** A diagnostic at one place (its end where it starts). */
        public Diagnostic(int line, int col, String severity, String message, String origin) {
            this(line, col, line, col, severity, message, origin);
        }
    }

    /** One find-in-files hit (1-based line/col). */
    record SearchMatch(String file, int line, int col, String lineText) {}

    /** A registered command the agent can run via {@code execute_command}. */
    record CommandInfo(String id, String title, String description) {}

    /** The active buffer's caret + selection (1-based lines/cols; with no selection the range collapses
     *  to the caret and {@code selectedText} is empty). */
    record Selection(
            @Nullable String path,
            String title,
            int caretLine,
            int caretCol,
            int selStartLine,
            int selStartCol,
            int selEndLine,
            int selEndCol,
            String selectedText) {}

    /** One node of a file's LSP symbol outline (1-based lines for agent consumption). */
    record Symbol(String name, String detail, String kind, int line, int endLine, List<Symbol> children) {}

    /** One changed file from {@code git status} (porcelain-v2 index/worktree letters as 1-char strings). */
    record GitFileState(
            @Nullable String path,
            String index,
            String worktree,
            @Nullable String origPath) {}

    /** The Git status for the window's context; {@code repo} false when Git is off or there is no repo. */
    record GitState(
            boolean repo,
            @Nullable String root,
            @Nullable String branch,
            @Nullable String upstream,
            int ahead,
            int behind,
            List<GitFileState> files) {}

    /**
     * Bound to true while a tool call runs as an MCP task ({@link McpTasks}): no request is held open meanwhile, so a
     * proposal may wait {@link #TASK_PROPOSAL_WAIT_MILLIS} for the user instead of the plain call's few minutes.
     */
    ScopedValue<Boolean> IN_TASK = ScopedValue.newInstance();

    /** How long a proposal made in an MCP task waits for the user. */
    long TASK_PROPOSAL_WAIT_MILLIS = 30 * 60_000L;

    /** Whether the calling thread runs a tool call as an MCP task. */
    static boolean inTask() {
        return IN_TASK.isBound() && IN_TASK.get();
    }

    /** The tool call the calling thread runs, which the client may cancel ({@link McpCall}); unbound otherwise. */
    ScopedValue<McpCall> CALL = ScopedValue.newInstance();

    /**
     * The point of no return of the calling thread's tool call, asked just before it changes what the user approved
     * (an accepted proposal, a command the user let run): true to go on, after which the client can no longer cancel
     * it; false when the client cancelled it first, and nothing may change. A thread that runs no cancellable call
     * goes on unless it was interrupted.
     */
    static boolean commit() {
        return CALL.isBound() ? CALL.get().commit() : !Thread.currentThread().isInterrupted();
    }

    /**
     * What the user decided about a proposed edit: {@code accepted} (applied, undoable), {@code accepted_with_changes}
     * (the user changed the proposal before accepting: {@code finalText} is what was applied), {@code rejected} (with the
     * user's {@code reason}, may be empty), {@code timeout} (no answer in time; nothing applied), or {@code refused}
     * (the proposal could not be made or applied; {@code reason} says why).
     */
    record ProposalOutcome(
            String outcome, String reason, @Nullable String finalText) {
        public ProposalOutcome(String outcome, String reason) {
            this(outcome, reason, null);
        }
    }

    /**
     * Shows the user an edit of the open buffer for {@code path} (the active one when null) as a diff to accept or
     * reject, and waits for the answer. The edit is {@code oldText} → {@code newText} as {@code edit_buffer} makes it
     * ({@code replaceAll}), or the whole text when {@code wholeBuffer}. {@code why} is shown with it. Default: refused.
     */
    default ProposalOutcome proposeEdit(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            @Nullable String why,
            String agent) {
        return new ProposalOutcome("refused", "Proposed edits are not available.");
    }

    /**
     * As {@link #proposeEdit} for the whole text of {@code path}, but only asks: {@code accepted} applies nothing,
     * because the agent writes the file itself once told (Claude Code's IDE {@code openDiff}: it writes after the
     * answer, so an editor that applied the change too wrote it twice). Default: refused.
     */
    default ProposalOutcome reviewProposal(@Nullable String path, String newText, @Nullable String why, String agent) {
        return new ProposalOutcome("refused", "Proposed edits are not available.");
    }

    /**
     * As {@link #reviewProposal(String, String, String, String)}, named {@code tag} so {@link #closeProposals} can
     * close it; a file that is not open (or does not exist yet) is shown from disk when it is in the project. The
     * outcome is {@code closed} when the agent closed it.
     */
    default ProposalOutcome reviewProposal(
            @Nullable String path, String newText, @Nullable String why, String agent, @Nullable String tag) {
        return reviewProposal(path, newText, why, agent);
    }

    /** Closes the proposals still waiting that are named {@code tag} (every one for null); how many. */
    default int closeProposals(@Nullable String tag) {
        return 0;
    }

    /** Whether the user wants every agent edit proposed for approval (the {@code mcpEditsNeedApproval} setting). */
    default boolean editsNeedApproval() {
        return false;
    }

    // --- code intelligence and history (read-only) --------------------------------------------------

    /** A place in a file: an absolute path, a 1-based line and a 1-based column; or a library {@code uri}. */
    record Location(String path, int line, int column) {}

    /**
     * A workspace symbol: name, its container ("" for none), kind, and where it is (path "" for a library one; a
     * 1-based line, 0 when the server did not say and it was not resolved).
     */
    record WorkspaceSymbol(String name, String container, String kind, String path, int line) {}

    /** One Local History revision of a file, newest first: when ({@code epoch} ms), why, its label and size. */
    record HistoryEntry(int index, long epochMillis, String reason, String label, long size) {}

    /**
     * Where the symbol at 1-based {@code line}:{@code column} of open file {@code path} (the active buffer when null)
     * is defined, or ({@code references}) every place it is used. Throws {@link IllegalStateException} with the
     * reason when there is no server, the file is not open, or the server fails.
     */
    default List<Location> navigate(@Nullable String path, int line, int column, boolean references) {
        throw new IllegalStateException("Code intelligence is not available.");
    }

    /** The hover text (Markdown) at a place of an open file; "" when the server has none. Throws as {@link #navigate}. */
    default String hover(@Nullable String path, int line, int column) {
        throw new IllegalStateException("Code intelligence is not available.");
    }

    /** The project's symbols matching {@code query}, as the language servers of its open files answer. */
    default List<WorkspaceSymbol> workspaceSymbols(String query) {
        throw new IllegalStateException("Code intelligence is not available.");
    }

    // --- structure and refactoring (docs/mcp-refactor-tools.md) ---------------------------------------------------

    /**
     * Where the symbol at a place of an open file is implemented ({@code implementations}: the classes that implement
     * an interface, the methods that override one) or, else, where its type is declared. Throws as {@link #navigate}.
     */
    default List<Location> implementations(@Nullable String path, int line, int column, boolean typeDefinition) {
        throw new IllegalStateException("Code intelligence is not available.");
    }

    /**
     * One node of a call or type hierarchy, in walk order: {@code depth} 0 is the symbol asked about, 1 its callers
     * (callees, supertypes, subtypes), 2 theirs. {@code path} is absolute, or a library {@code jdt://} URI; 1-based
     * {@code line} and {@code column}. {@code more} counts the children left out at the node cap.
     */
    record HierarchyItem(
            int depth, String name, String detail, String kind, String path, int line, int column, int more) {}

    /**
     * The call hierarchy ({@code calls}: {@code up} = callers, else callees) or type hierarchy ({@code up} =
     * supertypes, else subtypes) of the symbol at a place of an open file, {@code depth} levels deep, at most {@code
     * cap} nodes; {@code up} null takes the Hierarchy window's direction (callers; subtypes of an interface, else
     * supertypes). Throws as {@link #navigate}, and when the server has no such hierarchy.
     */
    default List<HierarchyItem> hierarchy(
            @Nullable String path, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
        throw new IllegalStateException("Code intelligence is not available.");
    }

    /**
     * A code action the server offers: its title, its kind ("" when the server gave none), whether it is the
     * preferred fix, and the editor's own handle for it, which only {@link #planCodeAction} reads.
     */
    record CodeActionInfo(String title, String kind, boolean preferred, Object handle) {}

    /**
     * The code actions of an open file over 1-based {@code startLine}:{@code startColumn} to {@code endLine}:{@code
     * endColumn}, preferred first; only those of {@code kinds} (prefixes such as {@code quickfix}) when given. The
     * actions that need the user's choices in a dialog are left out. Throws as {@link #navigate}.
     */
    default List<CodeActionInfo> codeActions(
            @Nullable String path,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable List<String> kinds) {
        throw new IllegalStateException("Code actions are not available here.");
    }

    /**
     * One file of a {@link PlannedChange}: its absolute path, how many text edits it gets, where it moves ({@code
     * movesTo}, null when it stays), what it loses that undo may not bring back ({@code loss}: "deleted", "folder
     * deleted" or "replaced"; null for nothing), and its text before and after (equal when only moved or deleted).
     */
    record ChangedFile(
            String path,
            int edits,
            @Nullable String movesTo,
            @Nullable String loss,
            String before,
            String after) {}

    /**
     * A change a language server worked out and nothing has applied yet: what it is ("Rename to total"), its files,
     * whether it moves, creates or deletes files, the server command that also runs when it is applied ({@code
     * command}: its title; null for none: what a command changes is known only once it runs), and the bridge's own
     * handle, which only {@link #applyChange} reads. {@code path} is the file it was asked about, by which a router
     * finds the bridge that made it.
     */
    record PlannedChange(
            String what,
            String path,
            List<ChangedFile> files,
            boolean movesFiles,
            @Nullable String command,
            Object handle) {
        public PlannedChange {
            files = List.copyOf(files);
        }

        /** Every file's text edits. */
        public int edits() {
            int n = 0;
            for (ChangedFile f : files) {
                n += f.edits();
            }
            return n;
        }

        /** Whether applying it would change nothing: no edit, no move, no loss, no command. */
        public boolean empty() {
            if (command != null || movesFiles) {
                return false;
            }
            for (ChangedFile f : files) {
                if (!f.before().equals(f.after()) || f.movesTo() != null || f.loss() != null) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * The rename of the symbol at a place of an open file to {@code newName}, worked out and not applied. Throws
     * {@link IllegalStateException} with the reason when the server cannot rename there.
     */
    default PlannedChange planRename(@Nullable String path, int line, int column, String newName) {
        throw new IllegalStateException("Rename is not available here.");
    }

    /**
     * Formatting an open file by its language server, lines {@code startLine} to {@code endLine} (1-based, inclusive)
     * or the whole file when {@code startLine} is 0; worked out and not applied. Throws with the reason when it cannot.
     */
    default PlannedChange planFormat(@Nullable String path, int startLine, int endLine) {
        throw new IllegalStateException("Formatting is not available here.");
    }

    /** Code action {@code handle} (from {@link #codeActions} on {@code path}), resolved and not applied. */
    default PlannedChange planCodeAction(@Nullable String path, Object handle) {
        throw new IllegalStateException("Code actions are not available here.");
    }

    /**
     * Applies {@code change} (only the files of {@code kept} when given: the user unticked the others) as one
     * undoable change; returns a one-line summary that says how to undo it. Throws {@link IllegalStateException}
     * with the reason when it was not applied (a file changed since it was planned, or could not be written).
     */
    default String applyChange(PlannedChange change, @Nullable List<String> kept, String agent) {
        throw new IllegalStateException("Changes are not available here.");
    }

    /**
     * What the user answered about a planned change: {@code accepted} (with the files they kept, null for all),
     * {@code rejected}, {@code timeout}, {@code closed} (cancelled), or {@code refused} with the reason.
     */
    record ChangeReview(String outcome, @Nullable List<String> kept, String reason) {}

    /**
     * Asks the user whether {@code change} may be applied, as the editor's own refactoring preview does (the files
     * listed, each ticked), and waits up to the proposal wait. Only answers; {@link #applyChange} applies.
     */
    default ChangeReview reviewChange(PlannedChange change, @Nullable String why, String agent) {
        return new ChangeReview("refused", null, "There is no window to ask in.");
    }

    // --- Spring Boot (read-only) --------------------------------------------------------------------------------

    /** What a Spring bean injects: the field or parameter's name, its type, and the beans it is wired to. */
    record SpringInjection(String name, String type, List<String> beans) {}

    /**
     * A bean of the project's Spring Boot index, read from the source: its name, type, stereotype
     * ({@code controller}, {@code service}, {@code repository}, {@code configuration}, {@code component}), where it is
     * declared (an absolute path, "" for none; a 1-based line), what it injects, the beans that inject it, and its
     * request mappings ({@code GET /orders/{id}}).
     */
    record SpringBean(
            String name,
            String type,
            String stereotype,
            String path,
            int line,
            List<SpringInjection> injects,
            List<String> injectedInto,
            List<String> mappings) {}

    /**
     * A request mapping of the project, read from the source: its HTTP methods ("" for any), its path, the handler
     * method's signature, the bean that declares it, and where (an absolute path; a 1-based line).
     */
    record SpringMapping(String methods, String path, String handler, String bean, String file, int line) {}

    /**
     * The most request mappings {@code spring_mappings} lists; past it, how many more there are and that a query
     * narrows them (Spring Boot review finding 13: a large app's list filled the agent's context).
     */
    int MAX_SPRING_MAPPINGS = 300;

    /** The running Spring Boot app's live data: its project folder, pid, the endpoint read and its rows. */
    record SpringLive(String project, long pid, String endpoint, List<String> rows) {}

    /**
     * The beans of the Spring Boot project of the active file (else the window's), from the Spring Boot language
     * server's index; {@code query} (null for all) keeps those whose name or type contains it, ignoring case. Throws
     * with the reason when there is no Spring Boot project or server.
     */
    default List<SpringBean> springBeans(@Nullable String query) {
        throw new IllegalStateException("Spring Boot support is not available.");
    }

    /** The request mappings of that project, as {@link #springBeans}; {@code query} matches the path or handler. */
    default List<SpringMapping> springMappings(@Nullable String query) {
        throw new IllegalStateException("Spring Boot support is not available.");
    }

    /**
     * Live data of the Spring Boot app Editora runs in this window, through its actuator: {@code endpoint} is
     * {@code mappings}, {@code beans} or {@code properties}; {@code query} keeps the rows containing it. Throws with
     * the reason when no app runs or it cannot be read.
     */
    default SpringLive springLive(String endpoint, @Nullable String query) {
        throw new IllegalStateException("Spring Boot support is not available.");
    }

    /** The Local History revisions of open file {@code path}, newest first. Throws with the reason it cannot. */
    default List<HistoryEntry> localHistory(String path) {
        throw new IllegalStateException("Local History is not available.");
    }

    /** The text of revision {@code index} (0: the newest) of open file {@code path}. Throws with the reason. */
    default String localHistoryText(String path, int index) {
        throw new IllegalStateException("Local History is not available.");
    }

    /**
     * One test of the last run, as the Test Results window shows it: its suite (or class), name, status
     * ({@code PASSED}, {@code FAILED}, {@code ERROR}, {@code SKIPPED}, {@code RUNNING}…), time, and for a failure its
     * message, stack trace and where it is (file "" and line 0 when not known).
     */
    record TestCase(
            String suite,
            String name,
            String status,
            long millis,
            String message,
            String stackTrace,
            String file,
            int line) {}

    /** The last test run: whether there is one, whether it still runs, its exit code, counts, and its tests. */
    record TestSummary(
            boolean ran,
            boolean running,
            int exitCode,
            int total,
            int passed,
            int failed,
            int errored,
            int skipped,
            List<TestCase> tests) {}

    /** The window's last test run ({@code includePassed}: its passing tests too, else the others only). */
    default TestSummary testResults(boolean includePassed) {
        throw new IllegalStateException("Test results are not available.");
    }

    /**
     * When the window's last test run started (epoch milliseconds), or -1 when there is none: tells a run just
     * started from the one before it.
     */
    default long lastTestRunStart() {
        return -1;
    }

    /**
     * Starts tests with no window (ADE M2, step 3): the test at {@code line} (1-based) of {@code file}, its whole
     * class with {@code wholeClass}, or every test with {@code file} null. Returns null once the run started (it then
     * shows in {@link #lastTestRunStart} and {@link #testResults}), else why not. A window runs its tests through
     * its commands ({@code test.runAtCaret}) instead, so it refuses here.
     */
    default @Nullable String startTests(@Nullable Path file, int line, boolean wholeClass) {
        return "This editor runs tests through its Tests window.";
    }

    /** Stops the tests {@link #startTests} started. */
    default void stopTests() {}

    /** A frame of the call stack: its id, name, file ("" for none) and 1-based line and column. */
    record Frame(int id, String name, String path, int line, int column) {}

    /** A variable row as the Debug window shows it: depth (0: a scope), name, type, value. */
    record Variable(int depth, String name, String type, String value) {}

    /**
     * The focused debug session: its state ({@code INACTIVE}, {@code RUNNING}, {@code SUSPENDED}…), the call stack,
     * the selected frame's id (-1 for none), and its variables as far as the Debug window has them expanded.
     */
    record DebugState(String state, List<Frame> frames, int selectedFrame, List<Variable> variables) {}

    default DebugState debugState() {
        throw new IllegalStateException("The debugger is not available.");
    }

    /**
     * A stamp of the focused debug session's last stop, taken once its call stack arrived; it changes with each new
     * stop (a breakpoint hit, a step ended). -1 when there is no debugger.
     */
    default long debugStops() {
        return -1;
    }

    /** A stamp of the focused debug session's last start; it changes with each new session. -1: no debugger. */
    default long debugStarts() {
        return -1;
    }

    /**
     * Sets a line breakpoint at {@code line} (1-based) of {@code path}; nothing when one is there. Null when it is
     * set (it may land a moment later: a blank or comment line is checked first), else why not.
     */
    default @Nullable String setBreakpoint(String path, int line) {
        return "Breakpoints are not available.";
    }

    /** Removes the line breakpoint at {@code line} (1-based) of {@code path}, if there is one. */
    default void removeBreakpoint(String path, int line) {}

    /** Whether a breakpoint is set at {@code line} (1-based) of {@code path}. */
    default boolean hasBreakpoint(String path, int line) {
        return false;
    }

    /** A line breakpoint as {@link #breakpoints} lists it: its file, 1-based line, whether it is on, its condition. */
    record BreakpointInfo(String path, int line, boolean enabled, String condition) {}

    /**
     * Debugs a test with no window (docs/ade-debugger.md §2g): the test at {@code line} (1-based) of {@code file}, or
     * its whole class with {@code wholeClass}, in Java (Maven, Gradle), Python or Node. Returns null once the session
     * is starting (it then shows in {@link #debugStarts} and {@link #debugState}), else why not. A window debugs its
     * tests through its commands ({@code test.debugAtCaret}) instead, so it refuses here.
     */
    default @Nullable String startDebugTest(Path file, int line, boolean wholeClass) {
        return "This editor debugs tests through its Debug window.";
    }

    /**
     * Acts on the debug session with no window: {@code continue}, {@code over}, {@code into}, {@code out} or {@code
     * stop}. Null once the session took it, else why not. A window steps through its commands ({@code debug.stepOver}),
     * so it refuses here.
     */
    default @Nullable String debugControl(String action) {
        return "This editor steps through its Debug window's commands.";
    }

    /**
     * What the last hot code replace of the agent's edits did, once (docs/ade-debugger.md §2h, decision 10): the next
     * debug tool result carries it, so the agent knows whether the running program has its edit. Null when nothing new,
     * the default.
     */
    default @Nullable String takeCodeReplaceNote() {
        return null;
    }

    // --- running apps (docs/ade-apply-changes.md) ----------------------------------------------------------

    /**
     * An app that runs from the folder, as the ADE's Run pane lists it: its process, name and ports, where it came from
     * in words, whether Editora can restart it, whether it takes changed sources by itself, and how many source files
     * changed since it started (with the latest few names; 0 when none did or it is not known).
     */
    record RunningApp(
            long pid,
            String name,
            String from,
            List<Integer> ports,
            boolean restartable,
            boolean reloads,
            int changed,
            List<String> latest) {
        public RunningApp {
            ports = List.copyOf(ports);
            latest = List.copyOf(latest);
        }
    }

    /**
     * How a restarted app is doing: still starting (a build before it runs), or ended (with its exit code when known),
     * or running as {@code pid} on {@code ports}; where its output goes, in words, and the end of that output.
     */
    record AppRun(
            boolean starting,
            boolean ended,
            long pid,
            @Nullable Integer exit,
            List<Integer> ports,
            String where,
            String tail) {
        public AppRun {
            ports = List.copyOf(ports);
        }
    }

    /** An app {@link #restartApp} started again: each {@link #look} says how it is doing now. Blocking. */
    interface RestartedApp {
        AppRun look();
    }

    /** The apps that run from the folder now. Blocking. */
    default List<RunningApp> runningApps() {
        throw new IllegalStateException("Running apps are not known here.");
    }

    /**
     * Ends the app of process {@code pid} (one of {@link #runningApps}) with all it started, and starts it again the
     * same way. Returns once it was started; throws {@link IllegalStateException} with why it was not. Blocking.
     */
    default RestartedApp restartApp(long pid) {
        throw new IllegalStateException("Editora cannot restart an app here.");
    }

    /**
     * Has the program under the debugger load the Java files changed since it last did, waits up to {@code
     * timeoutSeconds} (or until {@code stopped}), and says what came of it; null when nothing is debugged. Blocking.
     */
    default @Nullable String applyToDebugged(int timeoutSeconds, java.util.function.BooleanSupplier stopped) {
        return null;
    }

    /** The line breakpoints of {@code file}, or of the whole folder with null, by file then line. */
    default List<BreakpointInfo> breakpoints(@Nullable Path file) {
        return List.of();
    }

    /**
     * Evaluates {@code expression} in the paused frame shown, as the Debug window's evaluate field does. The value as
     * text; throws {@link IllegalStateException} with why when it cannot (not paused, the adapter's error).
     */
    default String evaluate(String expression) {
        throw new IllegalStateException("The debugger is not available.");
    }

    /**
     * One stop of a tour of the code on the Project Map: an absolute {@code path}, its lines (1-based, inclusive; 0
     * for the whole file), what the stop is called and the note shown with it.
     */
    record MapStop(String path, int startLine, int endLine, String title, String note) {}

    /**
     * Opens the Project Map and plays {@code stops} there as a tour named {@code title}: each stop's card at its
     * lines, its note beside it, stepped with the trail bar. Nothing is saved. Null when it plays, else why not.
     */
    default @Nullable String showOnMap(String title, List<MapStop> stops) {
        return "The Project Map is not available.";
    }

    /**
     * A Claude Code hook in a terminal session ({@code editora hook}): {@code pre} before it writes {@code path}, so
     * the file as it is now joins that session's change set; {@code stop} when its turn ends. {@code session} keeps
     * concurrent sessions apart. Default: ignored.
     */
    default void agentHookEvent(String event, @Nullable String session, @Nullable String path) {}

    /** One comment of a review thread, as an agent reads it. {@code authorKind}: {@code user}, {@code agent}, {@code github}. */
    record ReviewCommentInfo(
            String id,
            String authorKind,
            String author,
            String body,
            @Nullable String suggestion,
            long createdAt) {}

    /**
     * A review thread as an agent reads it: its file (absolute), its lines where they are now (1-based, inclusive;
     * the last known ones when {@code outdated}), its state ({@code open}, {@code resolved}, {@code dismissed}) and
     * why, an agent finding's severity and category, and its comments, oldest first.
     */
    record ReviewThreadInfo(
            String id,
            String path,
            int startLine,
            int endLine,
            boolean outdated,
            String state,
            @Nullable String stateNote,
            @Nullable String severity,
            @Nullable String category,
            List<ReviewCommentInfo> comments) {}

    /** A thread an agent started: its id and lines, or why it was refused ({@code error} set, {@code id} null). */
    record ReviewAdded(@Nullable String id, @Nullable String error, int startLine, int endLine) {}

    /**
     * The review threads of the window's repository (of {@code path}'s, when given, only those on that file), open
     * ones only unless {@code all}. Default: none (a bridge without review comments).
     */
    default List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all) {
        return List.of();
    }

    /**
     * Starts a review thread on lines {@code startLine..endLine} (1-based) of {@code path}, written by {@code agent}.
     * Refused (an {@code error}) for a file in no Git repository, one this client may not open, or lines the file
     * has not.
     */
    default ReviewAdded addReview(
            String path,
            int startLine,
            int endLine,
            String body,
            @Nullable String suggestion,
            @Nullable String severity,
            @Nullable String category,
            String agent) {
        return new ReviewAdded(null, "Review comments are not available.", 0, 0);
    }

    /** Replies to thread {@code threadId}; null when done, else why not. */
    default @Nullable String replyReview(String threadId, String body, @Nullable String suggestion, String agent) {
        return "Review comments are not available.";
    }

    /** Resolves thread {@code threadId} with {@code note} (what fixed it); null when done, else why not. */
    default @Nullable String resolveReview(String threadId, String note, String agent) {
        return "Review comments are not available.";
    }

    /**
     * Each open file's change stamp, by path: a number that changes whenever its text does (a buffer's document
     * version). Cheap — no text is copied — so the server can poll it while an agent watches resources. Default: the
     * open files with stamp 0 (a bridge that can't tell changes only reports files opening and closing).
     */
    default Map<String, Long> bufferStamps() {
        Map<String, Long> out = new TreeMap<>();
        for (OpenFile f : listOpenFiles()) {
            if (f.path() != null) {
                out.put(f.path(), 0L);
            }
        }
        return out;
    }

    /**
     * Whether an IDE window answers this bridge: false for a folder no window has open (ADE M2), where the tools that
     * need a window's tabs, caret, commands, proposals or debugger are hidden from agents. Default: true.
     */
    default boolean hasWindow() {
        return true;
    }

    /**
     * This bridge for a client that works in {@code root} (an absolute folder): the calls that name no file answer
     * about that folder, not about the server's own window. A relay started with {@code --root} asks for it (an agent
     * session's {@code editora mcp}: docs/ade-sessions.md, "Editora's tools"). Default: this bridge, unchanged.
     */
    default McpBridge scopedTo(java.nio.file.Path root) {
        return this;
    }

    /** All open buffers, with which one is active. */
    List<OpenFile> listOpenFiles();

    /** The live text of the open buffer for {@code path}, or the active buffer when {@code path} is null;
     *  null when there is no such buffer. */
    @Nullable
    BufferContent readBuffer(@Nullable String path);

    /** LSP diagnostics for {@code path} (or the active buffer's file when null); empty when none. */
    List<Diagnostic> getDiagnostics(@Nullable String path);

    /** Runs a multi-file search over the active project root + open buffers (unsaved text respected). */
    List<SearchMatch> findInFiles(String query, boolean caseSensitive, boolean regex, boolean wholeWord);

    /**
     * Opens {@code folder} as a project in a window of its own (or brings its window to front), leaving this window
     * and its agent session as they are. Null when it opens, else why not. Default: not available.
     */
    default @Nullable String openProject(String folder) {
        return "Opening a project is not available here.";
    }

    /** Every registered command (id + localized title + description). */
    List<CommandInfo> listCommands();

    /** Runs the command with {@code id} on the FX thread; false when no such command exists. */
    boolean executeCommand(String id);

    /**
     * Why command {@code id} is not run for agent {@code agent} after all, or null to run it: the user is asked
     * first unless they turned that off or always allow it (the {@code mcpCommandsNeedApproval} setting), and this
     * waits for the answer. An unknown command answers null, so the run reports it. Default: run.
     */
    default @Nullable String commandDenial(String id, String agent) {
        return null;
    }

    /**
     * Why a client may not run command {@code id} (and does not see it in {@link #listCommands}), or null. Default:
     * none refused.
     */
    default @Nullable String commandRefusal(String id) {

        return null;
    }

    /**
     * Opens {@code path} in the editor and, when {@code line > 0}, moves the caret to the 1-based
     * {@code line}/{@code col}. Returns null when the file is open, else a human-readable error: the file
     * does not exist, or it is one this client may not bring into the editor (in no Git repository and no
     * window's project).
     */
    @Nullable
    String openFile(String path, int line, int col);

    /**
     * Replaces {@code oldText} — never null or empty — in the open buffer for {@code path} (or the active
     * buffer when null) with {@code newText}. {@code oldText} must occur exactly once in the <em>whole
     * document</em> (also when the buffer is narrowed) unless {@code replaceAll}. Returns null on success,
     * else a human-readable error.
     */
    @Nullable
    String editBuffer(@Nullable String path, String oldText, String newText, boolean replaceAll);

    /**
     * As {@link #editBuffer(String, String, String, boolean)}, made by MCP client {@code agent} (its name): in a Live
     * Collab session the others see the edit as that agent's, a participant of its own.
     */
    default @Nullable String editBuffer(
            @Nullable String path, String oldText, String newText, boolean replaceAll, @Nullable String agent) {
        return editBuffer(path, oldText, newText, replaceAll);
    }

    /**
     * Replaces the entire text of the open buffer for {@code path} (or the active buffer when null) with
     * {@code newText}. Only ever called for an explicit {@code replace_whole_buffer} request; refused when
     * the buffer changed since the caller last read it. Returns null on success, else a human-readable error.
     */
    @Nullable
    String replaceBuffer(@Nullable String path, String newText);

    /** As {@link #replaceBuffer(String, String)}, made by MCP client {@code agent} (see the five-argument editBuffer). */
    default @Nullable String replaceBuffer(@Nullable String path, String newText, @Nullable String agent) {
        return replaceBuffer(path, newText);
    }

    /**
     * Saves the open buffer for {@code path} (or the active buffer when null) to its file and waits for the
     * write. Returns null only when the bytes are on disk; else a human-readable error (untitled buffers
     * can't be saved over MCP).
     */
    @Nullable
    String saveBuffer(@Nullable String path);

    /** The active buffer's caret + selection, or null when there is no active buffer. */
    @Nullable
    Selection getSelection();

    /** The LSP symbol outline for {@code path} (or the active buffer's file when null); empty when the
     *  file isn't served by a ready language server. */
    List<Symbol> documentSymbols(@Nullable String path);

    /** The Git status for this window's context (branch, ahead/behind, changed files). */
    GitState gitStatus();

    /** Every open tab in the strip, including non-editor tabs (Welcome, image, hex, diff), with which one
     *  is active. */
    List<TabInfo> listTabs();

    /** Scans the window's project tree (plus open buffers' unsaved text) for the configured TODO/highlight
     *  patterns; empty when TODO highlighting is off. */
    List<TodoItem> todoScan();

    // --- calls about a repository a client names ({@code root}) ------------------------------------------------------

    /*
     * The calls that name no file take an optional root: an absolute path of the repository (or of a folder or file
     * in it) the client is working in, so an agent reviewing a worktree gets that worktree's answer whichever window
     * the server belongs to. Null means "the window's own", as before. The defaults suit a bridge of one window,
     * which has one repository; the app's router sends each to the window of that repository.
     */

    /** {@link #gitStatus()} of the repository that holds {@code root}; of the window's context when null. */
    default GitState gitStatus(@Nullable String root) {
        return gitStatus();
    }

    /**
     * {@link #listReviews(String, boolean)} of the repository that holds {@code root} (when {@code path} is null; a
     * path names its own repository).
     */
    default List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all, @Nullable String root) {
        return listReviews(path, all);
    }

    /**
     * Opens {@code path} on its language server without showing it: a background tab when it has none, so the
     * Editora Agent's outline, definition and reference lookups never take the user's active tab. Confined to the
     * window's project like {@link #openFile}. Null when the file is open on its server now, else why not.
     */
    default @Nullable String openForLanguageServer(String path) {
        return "Language-server lookups are not available here.";
    }

    /** Closes the background tabs {@link #openForLanguageServer} opened, except any the user has changed since. */
    default void releaseLanguageServerFiles() {}

    /**
     * How many times the language server has published diagnostics for {@code path}: a caller that changed the file
     * waits for this to move before it reads {@link #getDiagnostics}. -1 when unknown.
     */
    default long diagnosticsVersion(String path) {
        return -1;
    }

    /**
     * Renames the symbol at {@code line}:{@code column} (1-based) to {@code newName} through the language server,
     * across every file it names, as one undoable refactoring (Undo Last Refactoring). Returns a one-line summary;
     * throws {@link IllegalStateException} with the reason when it cannot.
     */
    default String renameSymbol(String path, int line, int column, String newName) {
        throw new IllegalStateException("Rename is not available here.");
    }

    /** {@link #findInFiles(String, boolean, boolean, boolean)}, only the matches under {@code root} when given. */
    default List<SearchMatch> findInFiles(
            String query, boolean caseSensitive, boolean regex, boolean wholeWord, @Nullable String root) {
        Predicate<String> under = under(root);
        return findInFiles(query, caseSensitive, regex, wholeWord).stream()
                .filter(h -> under.test(h.file()))
                .toList();
    }

    /** {@link #todoScan()}, only the matches under {@code root} when given. */
    default List<TodoItem> todoScan(@Nullable String root) {
        Predicate<String> under = under(root);
        return todoScan().stream().filter(t -> under.test(t.file())).toList();
    }

    /**
     * Whether a file is {@code root} or below it (every file when root is null): by its path, against root as given
     * and with its links resolved, so a match under a linked project folder is kept.
     */
    static Predicate<String> under(@Nullable String root) {
        if (root == null) {
            return f -> true;
        }
        List<Path> roots = new ArrayList<>();
        try {
            Path given = Path.of(root).toAbsolutePath().normalize();
            roots.add(given);
            if (Files.exists(given)) {
                roots.add(given.toRealPath());
            }
        } catch (IOException | RuntimeException e) {
            // an unreadable root keeps the form it was given in
        }
        return f -> {
            try {
                Path p = Path.of(f).toAbsolutePath().normalize();
                return roots.stream().anyMatch(p::startsWith);
            } catch (RuntimeException e) {
                return false;
            }
        };
    }
}
