package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javafx.application.Platform;

import com.editora.config.Project;
import com.editora.io.PathContainment;
import com.editora.mcp.McpBridge;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import org.jspecify.annotations.Nullable;

/**
 * The bridge the MCP server talks to: it sends each call to the window it is about, so an agent never needs the user
 * to open a folder, or close a window, first.
 *
 * <p>The server is one per app, and its {@code home} is the window that started it (another one once that closes).
 * A call that names a file goes to the window that shows it, else to the window whose project folder holds it (the
 * deepest). A call about a repository the client names ({@code root}: {@code git_status}, {@code find_in_files},
 * {@code todo_scan}, {@code list_review_comments} and the review prompts) goes to the window whose project holds that
 * folder, else to its repository's window, opened as below. A call that names neither goes {@code home}, as every call
 * did before, but {@code get_selection}, which goes to the window the user was in last. When no window has the file,
 * {@code open_file} and {@code add_review_comment} open it: the Git repository that holds it becomes a project, in a
 * window of its own that the user sees, as Open Folder or {@code editora DIR} would make it; with Projects switched
 * off, the file opens in the {@code home} window. {@link McpAccess#onDemand} decides what may be opened so: a file of
 * a Git repository, never the home folder, the editor's configuration or version-control metadata. The project's
 * trust is the user's, as for a folder they open: opening it trusts nothing.
 *
 * <p>Every method runs on an MCP worker thread; {@link Windows} reads the windows on the FX thread.
 */
final class McpWindowRouter implements McpBridge {

    /** One window as the router sees it: its bridge, its project folder, and whether a tab of it shows the file. */
    record Route(McpBridge bridge, @Nullable Path projectRoot, boolean showsFile, boolean home) {}

    /** The live windows, and opening a repository as a project. Called on an MCP worker thread. */
    interface Windows {
        /** Where the calls that name no file go. */
        McpBridge home();

        /** The window the user was in last (where they select text); {@code home} when that is unknown. */
        default McpBridge focused() {
            return home();
        }

        /** Every live window, {@code home} first, with whether it shows {@code file} (false for all when null). */
        List<Route> routes(@Nullable Path file);

        /** The editor's configuration directory, which nothing is opened from on a client's behalf. */
        @Nullable
        Path configDirectory();

        /**
         * The window whose project is {@code repo}, built (and shown) or brought forward, once it is ready; null when
         * Projects are switched off, so there is no project to open. Throws {@link IllegalStateException} with the
         * reason when the window could not be opened.
         */
        @Nullable
        McpBridge openProject(Path repo);

        /** Opens {@code file} in the {@code home} window although it is in no project of it; null, or why not. */
        @Nullable
        String openLoose(Path file, int line, int col);

        /**
         * The window {@link #openLoose} opens a file in: {@code home}, except for a client scoped to its folder, whose
         * {@code home} is that folder's ({@link Scoped}) while the file opened in the server's own.
         */
        default McpBridge looseWindow() {
            return home();
        }
    }

    private final Windows windows;

    McpWindowRouter(Windows windows) {
        this.windows = windows;
    }

    /**
     * The window that shows {@code file} ({@code home} when it is one of them), else the one whose project folder
     * holds it (the deepest; {@code home} on a tie); null when none does. Resolves links on disk: not on the FX thread.
     */
    static @Nullable Route pick(List<Route> routes, Path file) {
        Route showing = null;
        for (Route r : routes) {
            if (r.showsFile() && (showing == null || r.home())) {
                showing = r;
            }
        }
        if (showing != null) {
            return showing;
        }
        Route best = null;
        int bestDepth = -1;
        for (Route r : routes) {
            Path root = r.projectRoot();
            if (root == null || !PathContainment.isWithin(root, file)) {
                continue;
            }
            int depth = root.toAbsolutePath().normalize().getNameCount();
            if (depth > bestDepth || (depth == bestDepth && r.home())) {
                best = r;
                bestDepth = depth;
            }
        }
        return best;
    }

    /** The window a call about {@code path} goes to: the one {@link #pick} names, else {@code home}. */
    private McpBridge forPath(@Nullable String path) {
        if (path == null) {
            return windows.home();
        }
        Path file = Path.of(path);
        Route r = pick(windows.routes(file), file);
        return r == null ? windows.home() : r.bridge();
    }

    /**
     * The window a call about the repository at {@code root} goes to (a folder or file of it, an absolute path):
     * {@code home} when null; else the window whose project folder holds it (the deepest, as for a file), else the
     * window of its Git repository, opened as {@code open_file} would open it. Never {@code home} in place of a root it
     * does not hold: that answer would be about another repository. Throws {@link IllegalStateException} with the
     * reason when no window can have it. Not on the FX thread.
     */
    McpBridge forRoot(@Nullable String root) {
        if (root == null || root.isBlank()) {
            return windows.home();
        }
        Path dir;
        try {
            dir = Path.of(root);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Not a path: " + root);
        }
        if (!dir.isAbsolute()) {
            throw new IllegalStateException("root must be an absolute path: " + root);
        }
        Route r = pick(windows.routes(dir), dir);
        if (r != null) {
            return r.bridge();
        }
        if (!Files.exists(dir)) {
            throw new IllegalStateException("No such folder: " + root);
        }
        McpAccess.OnDemand allowed =
                McpAccess.onDemand(dir, windows.configDirectory(), Path.of(System.getProperty("user.home")));
        if (allowed.refusal() != null || allowed.repo() == null) {
            throw new IllegalStateException(allowed.refusal() == null ? "Refused: " + root : allowed.refusal());
        }
        McpBridge window = windows.openProject(allowed.repo()); // its IllegalStateException says why not
        if (window == null) {
            throw new IllegalStateException("No window has " + root + " in its project, and Projects are switched"
                    + " off, so it cannot be opened in one. Ask the user to open it.");
        }
        return window;
    }

    /**
     * Opens {@code file}, which no window has, where {@link McpAccess#onDemand} allows: the window of its repository's
     * project (built when needed), else the {@code home} window. Null when it is open, else why not.
     */
    private OpenedOnDemand openOnDemand(String path, int line, int col) {
        Path file = Path.of(path);
        McpAccess.OnDemand allowed =
                McpAccess.onDemand(file, windows.configDirectory(), Path.of(System.getProperty("user.home")));
        if (allowed.refusal() != null || allowed.repo() == null) {
            return new OpenedOnDemand(null, allowed.refusal());
        }
        if (!Files.exists(file)) {
            return new OpenedOnDemand(null, "No such file: " + path);
        }
        if (Files.isDirectory(file)) {
            return new OpenedOnDemand(null, path + " is a folder: open_file opens a file.");
        }
        McpBridge window;
        try {
            window = windows.openProject(allowed.repo());
        } catch (IllegalStateException e) {
            return new OpenedOnDemand(null, e.getMessage());
        }
        if (window == null) {
            String error = windows.openLoose(file, line, col);
            return new OpenedOnDemand(error == null ? windows.looseWindow() : null, error);
        }
        String error = window.openFile(path, line, col); // the project holds it now: its own rule lets it in
        return new OpenedOnDemand(error == null ? window : null, error);
    }

    /** The window a file was opened in on demand, or why it was not ({@code error}). */
    private record OpenedOnDemand(
            @Nullable McpBridge window, @Nullable String error) {}

    // --- calls that name a file ---------------------------------------------------------------------

    @Override
    public @Nullable String openFile(String path, int line, int col) {
        Path file = Path.of(path);
        Route r = pick(windows.routes(file), file);
        if (r != null) {
            return r.bridge().openFile(path, line, col);
        }
        return openOnDemand(path, line, col).error();
    }

    @Override
    public ReviewAdded addReview(
            String path,
            int startLine,
            int endLine,
            String body,
            @Nullable String suggestion,
            @Nullable String severity,
            @Nullable String category,
            String agent) {
        Path file = Path.of(path);
        Route r = pick(windows.routes(file), file);
        McpBridge window;
        if (r != null) {
            window = r.bridge();
        } else {
            // Shown to the user before the comment is written: never a thread on a file nobody can see.
            OpenedOnDemand opened = openOnDemand(path, 0, 0);
            if (opened.window() == null) {
                return new ReviewAdded(null, opened.error(), 0, 0);
            }
            window = opened.window();
        }
        return window.addReview(path, startLine, endLine, body, suggestion, severity, category, agent);
    }

    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all) {
        return forPath(path).listReviews(path, all);
    }

    /** A file's threads in its window; else those of the repository at {@code root}, in that repository's window. */
    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all, @Nullable String root) {
        return path != null || root == null
                ? listReviews(path, all)
                : forRoot(root).listReviews(null, all, root);
    }

    @Override
    public @Nullable BufferContent readBuffer(@Nullable String path) {
        return forPath(path).readBuffer(path);
    }

    @Override
    public List<Diagnostic> getDiagnostics(@Nullable String path) {
        return forPath(path).getDiagnostics(path);
    }

    @Override
    public @Nullable String editBuffer(@Nullable String path, String oldText, String newText, boolean replaceAll) {
        return forPath(path).editBuffer(path, oldText, newText, replaceAll);
    }

    @Override
    public @Nullable String editBuffer(
            @Nullable String path, String oldText, String newText, boolean replaceAll, @Nullable String agent) {
        return forPath(path).editBuffer(path, oldText, newText, replaceAll, agent);
    }

    @Override
    public @Nullable String replaceBuffer(@Nullable String path, String newText) {
        return forPath(path).replaceBuffer(path, newText);
    }

    @Override
    public @Nullable String replaceBuffer(@Nullable String path, String newText, @Nullable String agent) {
        return forPath(path).replaceBuffer(path, newText, agent);
    }

    @Override
    public @Nullable String saveBuffer(@Nullable String path) {
        return forPath(path).saveBuffer(path);
    }

    @Override
    public ProposalOutcome proposeEdit(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            @Nullable String why,
            String agent) {
        return forPath(path).proposeEdit(path, oldText, newText, replaceAll, wholeBuffer, why, agent);
    }

    @Override
    public ProposalOutcome reviewProposal(@Nullable String path, String newText, @Nullable String why, String agent) {
        return forPath(path).reviewProposal(path, newText, why, agent);
    }

    @Override
    public ProposalOutcome reviewProposal(
            @Nullable String path, String newText, @Nullable String why, String agent, @Nullable String tag) {
        return forPath(path).reviewProposal(path, newText, why, agent, tag);
    }

    @Override
    public List<Location> navigate(@Nullable String path, int line, int column, boolean references) {
        return forPath(path).navigate(path, line, column, references);
    }

    @Override
    public String hover(@Nullable String path, int line, int column) {
        return forPath(path).hover(path, line, column);
    }

    // The structure and refactoring tools (docs/mcp-refactor-tools.md): a planned change goes back to the window that
    // planned it, found by the file it was asked about.

    @Override
    public List<Location> implementations(@Nullable String path, int line, int column, boolean typeDefinition) {
        return forPath(path).implementations(path, line, column, typeDefinition);
    }

    @Override
    public List<HierarchyItem> hierarchy(
            @Nullable String path, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
        return forPath(path).hierarchy(path, line, column, calls, up, depth, cap);
    }

    @Override
    public List<CodeActionInfo> codeActions(
            @Nullable String path,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable List<String> kinds) {
        return forPath(path).codeActions(path, startLine, startColumn, endLine, endColumn, kinds);
    }

    @Override
    public PlannedChange planRename(@Nullable String path, int line, int column, String newName) {
        return forPath(path).planRename(path, line, column, newName);
    }

    @Override
    public PlannedChange planFormat(@Nullable String path, int startLine, int endLine) {
        return forPath(path).planFormat(path, startLine, endLine);
    }

    @Override
    public PlannedChange planCodeAction(@Nullable String path, Object handle) {
        return forPath(path).planCodeAction(path, handle);
    }

    @Override
    public String applyChange(PlannedChange change, @Nullable List<String> kept, String agent) {
        return forPath(change.path()).applyChange(change, kept, agent);
    }

    @Override
    public ChangeReview reviewChange(PlannedChange change, @Nullable String why, String agent) {
        return forPath(change.path()).reviewChange(change, why, agent);
    }

    @Override
    public String renameSymbol(String path, int line, int column, String newName) {
        return forPath(path).renameSymbol(path, line, column, newName);
    }

    @Override
    public List<HistoryEntry> localHistory(String path) {
        return forPath(path).localHistory(path);
    }

    @Override
    public String localHistoryText(String path, int index) {
        return forPath(path).localHistoryText(path, index);
    }

    @Override
    public List<Symbol> documentSymbols(@Nullable String path) {
        return forPath(path).documentSymbols(path);
    }

    /**
     * Whether the calls that name no file reach a window: false for an agent session's folder no window has, and when
     * there is nowhere for them to go ({@link AppWindows} with no IDE window).
     */
    @Override
    public boolean hasWindow() {
        try {
            return windows.home().hasWindow();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /**
     * This router for a client that works in {@code root} (a relay's {@code --root}: an agent session's folder): the
     * calls that name no file go to the route that holds {@code root} (the deepest, as {@link #pick} chooses), not to
     * {@code home}. Calls that name a file route as before.
     */
    @Override
    public McpBridge scopedTo(Path root) {
        return new McpWindowRouter(new Scoped(windows, root));
    }

    /**
     * {@link Windows} whose {@code home} is the route that holds a client's folder: the IDE window whose project holds
     * it, else the windowless bridge of the agent session's folder ({@link LiveWindows#routes}). Never another folder's
     * window in its place: that answer would be about another project. Resolved once, at the first call that needs
     * it (one request's router).
     */
    static final class Scoped implements Windows {

        private final Windows windows;
        private final Path root;
        private volatile @Nullable McpBridge home;

        Scoped(Windows windows, Path root) {
            this.windows = windows;
            this.root = root;
        }

        @Override
        public McpBridge home() {
            McpBridge h = home;
            if (h == null) {
                Route r = pick(windows.routes(root), root);
                if (r == null) {
                    throw new IllegalStateException("No IDE window or agent session in Editora has " + root
                            + " open. Name the file (an absolute path), or ask the user to open the folder.");
                }
                h = r.bridge();
                home = h;
            }
            return h;
        }

        @Override
        public McpBridge focused() {
            return windows.focused(); // the selection is the user's, wherever they were last
        }

        @Override
        public List<Route> routes(@Nullable Path file) {
            return windows.routes(file);
        }

        @Override
        public @Nullable Path configDirectory() {
            return windows.configDirectory();
        }

        @Override
        public @Nullable McpBridge openProject(Path repo) {
            return windows.openProject(repo);
        }

        @Override
        public @Nullable String openLoose(Path file, int line, int col) {
            return windows.openLoose(file, line, col);
        }

        @Override
        public McpBridge looseWindow() {
            return windows.looseWindow(); // the server's own window, where openLoose opened it
        }
    }

    // --- calls about every window -------------------------------------------------------------------

    /** Every window's open files, {@code home}'s first (the only ones marked active); a file once. */
    @Override
    public List<OpenFile> listOpenFiles() {
        List<OpenFile> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Route r : windows.routes(null)) {
            for (OpenFile f : r.bridge().listOpenFiles()) {
                if (f.path() != null && !seen.add(f.path())) {
                    continue;
                }
                out.add(r.home() ? f : new OpenFile(f.path(), f.title(), f.language(), f.dirty(), false));
            }
        }
        return out;
    }

    /** Every window's change stamps, so the resource watch sees a file opened in another window. */
    @Override
    public Map<String, Long> bufferStamps() {
        Map<String, Long> out = new TreeMap<>();
        for (Route r : windows.routes(null)) {
            r.bridge().bufferStamps().forEach(out::putIfAbsent);
        }
        return out;
    }

    /** A thread is answered in the window whose repository has it: {@code home} first, then the others. */
    @Override
    public @Nullable String replyReview(String threadId, String body, @Nullable String suggestion, String agent) {
        return firstThatTakes(b -> b.replyReview(threadId, body, suggestion, agent));
    }

    @Override
    public @Nullable String resolveReview(String threadId, String note, String agent) {
        return firstThatTakes(b -> b.resolveReview(threadId, note, agent));
    }

    /**
     * Runs {@code call} on each window, {@code home} first, until one does it (null); else {@code home}'s answer. A
     * window that refuses changes nothing, so asking the next one is safe.
     */
    private @Nullable String firstThatTakes(java.util.function.Function<McpBridge, @Nullable String> call) {
        String first = null;
        boolean asked = false;
        for (Route r : windows.routes(null)) {
            String answer;
            try {
                answer = call.apply(r.bridge());
            } catch (IllegalStateException e) {
                answer = e.getMessage() == null ? "Refused." : e.getMessage();
            }
            if (answer == null) {
                return null;
            }
            if (!asked) {
                first = answer;
                asked = true;
            }
        }
        return asked ? first : call.apply(windows.home());
    }

    @Override
    public int closeProposals(@Nullable String tag) {
        int closed = 0;
        for (Route r : windows.routes(null)) {
            closed += r.bridge().closeProposals(tag);
        }
        return closed;
    }

    // --- calls about the home window ----------------------------------------------------------------

    @Override
    public List<SearchMatch> findInFiles(String query, boolean caseSensitive, boolean regex, boolean wholeWord) {
        return windows.home().findInFiles(query, caseSensitive, regex, wholeWord);
    }

    @Override
    public List<SearchMatch> findInFiles(
            String query, boolean caseSensitive, boolean regex, boolean wholeWord, @Nullable String root) {
        return root == null
                ? findInFiles(query, caseSensitive, regex, wholeWord)
                : forRoot(root).findInFiles(query, caseSensitive, regex, wholeWord, root);
    }

    @Override
    public List<CommandInfo> listCommands() {
        return windows.home().listCommands();
    }

    @Override
    public boolean executeCommand(String id) {
        return windows.home().executeCommand(id);
    }

    @Override
    public @Nullable String commandDenial(String id, String agent) {
        return windows.home().commandDenial(id, agent);
    }

    @Override
    public @Nullable String commandRefusal(String id) {
        return windows.home().commandRefusal(id);
    }

    @Override
    public boolean editsNeedApproval() {
        return windows.home().editsNeedApproval();
    }

    @Override
    public List<WorkspaceSymbol> workspaceSymbols(String query) {
        return windows.home().workspaceSymbols(query);
    }

    @Override
    public List<SpringBean> springBeans(@Nullable String query) {
        return windows.home().springBeans(query);
    }

    @Override
    public List<SpringMapping> springMappings(@Nullable String query) {
        return windows.home().springMappings(query);
    }

    @Override
    public SpringLive springLive(String endpoint, @Nullable String query) {
        return windows.home().springLive(endpoint, query);
    }

    @Override
    public TestSummary testResults(boolean includePassed) {
        return windows.home().testResults(includePassed);
    }

    @Override
    public long lastTestRunStart() {
        return windows.home().lastTestRunStart();
    }

    @Override
    public DebugState debugState() {
        return windows.home().debugState();
    }

    @Override
    public long debugStops() {
        return windows.home().debugStops();
    }

    @Override
    public long debugStarts() {
        return windows.home().debugStarts();
    }

    @Override
    public @Nullable String setBreakpoint(String path, int line) {
        return windows.home().setBreakpoint(path, line);
    }

    @Override
    public void removeBreakpoint(String path, int line) {
        windows.home().removeBreakpoint(path, line);
    }

    @Override
    public boolean hasBreakpoint(String path, int line) {
        return windows.home().hasBreakpoint(path, line);
    }

    @Override
    public @Nullable String startDebugTest(Path file, int line, boolean wholeClass) {
        return windows.home().startDebugTest(file, line, wholeClass);
    }

    @Override
    public @Nullable String debugControl(String action) {
        return windows.home().debugControl(action);
    }

    @Override
    public @Nullable String takeCodeReplaceNote() {
        return windows.home().takeCodeReplaceNote();
    }

    @Override
    public List<RunningApp> runningApps() {
        return windows.home().runningApps();
    }

    @Override
    public RestartedApp restartApp(long pid) {
        return windows.home().restartApp(pid);
    }

    @Override
    public @Nullable String applyToDebugged(int timeoutSeconds, java.util.function.BooleanSupplier stopped) {
        return windows.home().applyToDebugged(timeoutSeconds, stopped);
    }

    @Override
    public List<BreakpointInfo> breakpoints(@Nullable Path file) {
        return windows.home().breakpoints(file);
    }

    @Override
    public @Nullable String showOnMap(String title, List<MapStop> stops) {
        return windows.home().showOnMap(title, stops);
    }

    @Override
    public String evaluate(String expression) {
        return windows.home().evaluate(expression);
    }

    @Override
    public void agentHookEvent(String event, @Nullable String session, @Nullable String path) {
        windows.home().agentHookEvent(event, session, path);
    }

    /** The selection is the user's: in the window they were in last, which need not be the server's. */
    @Override
    public @Nullable Selection getSelection() {
        return windows.focused().getSelection();
    }

    @Override
    public GitState gitStatus() {
        return windows.home().gitStatus();
    }

    @Override
    public GitState gitStatus(@Nullable String root) {
        return root == null ? gitStatus() : forRoot(root).gitStatus(root);
    }

    @Override
    public List<TabInfo> listTabs() {
        return windows.home().listTabs();
    }

    @Override
    public List<TodoItem> todoScan() {
        return windows.home().todoScan();
    }

    @Override
    public List<TodoItem> todoScan(@Nullable String root) {
        return root == null ? todoScan() : forRoot(root).todoScan(root);
    }

    // --- the app's windows ----------------------------------------------------------------------------

    /** How long opening a repository's window may take before the call gives up (it still opens). */
    static final long OPEN_WINDOW_MILLIS = 30_000;

    /**
     * {@link Windows} of an agent session on a folder (ADE M2 §2a): {@code home} is the folder's windowless bridge,
     * taking part in the depth contest with its folder, and the live windows are the other routes, so a file a window
     * shows still goes to that window's buffer. A repository no route holds is refused: a session never opens a
     * window.
     */
    static final class SessionWindows implements Windows {

        private final WindowlessMcpBridge home;
        private final @Nullable WindowManager windowManager;
        private final @Nullable Path configDirectory;

        SessionWindows(
                WindowlessMcpBridge home, @Nullable WindowManager windowManager, @Nullable Path configDirectory) {
            this.home = home;
            this.windowManager = windowManager;
            this.configDirectory = configDirectory;
        }

        @Override
        public McpBridge home() {
            return home;
        }

        @Override
        public List<Route> routes(@Nullable Path file) {
            List<Route> out = new ArrayList<>();
            out.add(new Route(home, home.root(), false, true));
            WindowManager wm = windowManager;
            if (wm != null) {
                WindowMcpBridge.mcpOnFx(() -> {
                    for (MainController c : wm.liveControllers()) {
                        out.add(new Route(c, c.windowProjectRoot(), file != null && c.mcpBridge.shows(file), false));
                    }
                    return null;
                });
            }
            return out;
        }

        @Override
        public @Nullable Path configDirectory() {
            return configDirectory;
        }

        @Override
        public @Nullable McpBridge openProject(Path repo) {
            throw new IllegalStateException("No IDE window has " + repo + ", and this agent session works in "
                    + home.root() + ": it opens no windows. Ask the user to open it.");
        }

        @Override
        public @Nullable String openLoose(Path file, int line, int col) {
            return WindowlessMcpBridge.NO_WINDOW;
        }
    }

    /**
     * Adds to {@code out} (the windows' routes) one route for each folder an agent session works in that no window has
     * as its project (ADE M2 §2a): a call about a file there is answered from that folder's services, without opening a
     * window. Not on the FX thread (a folder's key reads the disk).
     */
    static void addSessionFolders(List<Route> out, WindowManager wm) {
        List<ProjectServices> sets = wm.projectServices().liveSets();
        if (sets.isEmpty()) {
            return;
        }
        Set<Path> windowFolders = new HashSet<>();
        for (Route r : out) {
            if (r.projectRoot() != null) {
                windowFolders.add(ProjectServicesRegistry.key(r.projectRoot()));
            }
        }
        for (ProjectServices set : sets) {
            if (!windowFolders.contains(set.root())) {
                out.add(new Route(wm.windowlessBridge(set), set.root(), false, false));
            }
        }
    }

    /** What a call that names no file is told when no IDE window is open and its client named no folder. */
    static final String NO_HOME =
            "No IDE window is open in Editora: name the file (an absolute path), or the repository with 'root'.";

    /**
     * {@link Windows} of the app's server while no IDE window owns it: started for an ADE chat with only the ADE open,
     * or kept for the ADE once the last IDE window closed (docs/ade-sessions.md, "Editora's tools"). A call about a file
     * goes to the IDE window that shows it or holds it, else to the folder an agent session works in (windowless). A
     * call that names neither has an IDE window to go to only once one opens (it then takes the server over); until
     * then it says so. Nothing is opened.
     */
    static final class AppWindows implements Windows {

        private final WindowManager wm;
        private final @Nullable Path configDirectory;

        AppWindows(WindowManager wm, @Nullable Path configDirectory) {
            this.wm = wm;
            this.configDirectory = configDirectory;
        }

        @Override
        public McpBridge home() {
            MainController first = WindowMcpBridge.mcpOnFx(() -> {
                List<MainController> live = wm.liveControllers();
                return live.isEmpty() ? null : live.getFirst();
            });
            if (first == null) {
                throw new IllegalStateException(NO_HOME);
            }
            return first;
        }

        @Override
        public List<Route> routes(@Nullable Path file) {
            List<Route> out = new ArrayList<>();
            WindowMcpBridge.mcpOnFx(() -> {
                boolean first = true;
                for (MainController c : wm.liveControllers()) {
                    out.add(new Route(c, c.windowProjectRoot(), file != null && c.mcpBridge.shows(file), first));
                    first = false;
                }
                return null;
            });
            addSessionFolders(out, wm);
            return out;
        }

        @Override
        public @Nullable Path configDirectory() {
            return configDirectory;
        }

        @Override
        public @Nullable McpBridge openProject(Path repo) {
            throw new IllegalStateException("No IDE window has " + repo + " open, and with only the ADE open Editora"
                    + " opens none for a tool. Ask the user to open it.");
        }

        @Override
        public @Nullable String openLoose(Path file, int line, int col) {
            return WindowlessMcpBridge.NO_WINDOW;
        }
    }

    /** {@link Windows} over the app's live windows, {@code home} being the MCP server's owner. */
    static final class LiveWindows implements Windows {

        private final MainController home;

        LiveWindows(MainController home) {
            this.home = home;
        }

        @Override
        public McpBridge home() {
            return home;
        }

        @Override
        public McpBridge focused() {
            MainController last = WindowMcpBridge.mcpOnFx(
                    () -> home.windowManager == null ? null : home.windowManager.lastFocusedController());
            return last == null ? home : last;
        }

        /** The live windows' routes, {@code home} first. */
        private List<Route> windowRoutes(@Nullable Path file) {
            return WindowMcpBridge.mcpOnFx(() -> {
                Map<MainController, Boolean> live = new LinkedHashMap<>();
                live.put(home, true);
                if (home.windowManager != null) {
                    for (MainController c : home.windowManager.liveControllers()) {
                        live.putIfAbsent(c, false);
                    }
                }
                List<Route> out = new ArrayList<>();
                live.forEach((c, isHome) ->
                        out.add(new Route(c, c.windowProjectRoot(), file != null && c.mcpBridge.shows(file), isHome)));
                return out;
            });
        }

        /**
         * The windows' routes, then one for each folder an agent session works in that no window has as its project
         * (ADE M2 §2a): a call about a file there is answered from that folder's services, without opening a window.
         * Not on the FX thread (a folder's key reads the disk).
         */
        @Override
        public List<Route> routes(@Nullable Path file) {
            List<Route> out = new ArrayList<>(windowRoutes(file));
            WindowManager wm = home.windowManager;
            if (wm != null) {
                addSessionFolders(out, wm);
            }
            return out;
        }

        @Override
        public Path configDirectory() {
            return home.config.getConfigDir();
        }

        /**
         * {@inheritDoc} A repository is listed as Open Folder lists it, but a {@linkplain McpAccess#throwaway throwaway
         * checkout} gets a {@linkplain com.editora.config.ProjectManager#createTemporary temporary} project, which goes
         * with its window: agents filled the Projects list with worktrees since removed (GIT-9).
         */
        @Override
        public @Nullable McpBridge openProject(Path repo) {
            boolean throwaway = McpAccess.throwaway(repo);
            CompletableFuture<@Nullable MainController> opened = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    WindowManager wm = home.windowManager;
                    if (wm == null || !home.projectsEnabled()) {
                        opened.complete(null);
                        return;
                    }
                    String name = repo.getFileName() == null
                            ? repo.toString()
                            : repo.getFileName().toString();
                    Project project = throwaway
                            ? home.projects.createTemporary(name, repo)
                            : home.projects.createOrGet(name, repo); // what Open Folder makes of it
                    wm.openProjectWindow(project, window -> {
                        if (window == null) {
                            if (home.projects.isTemporary(project.id())) {
                                home.projects.delete(project.id()); // no window's close will
                            }
                            opened.completeExceptionally(
                                    new IllegalStateException("Could not open a window for " + repo + "."));
                        } else {
                            opened.complete(window);
                        }
                    });
                } catch (RuntimeException e) {
                    opened.completeExceptionally(e);
                }
            });
            try {
                return opened.get(OPEN_WINDOW_MILLIS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("The call was cancelled.", e);
            } catch (TimeoutException e) {
                throw new IllegalStateException(
                        "The window for " + repo + " is still opening; ask again in a moment.", e);
            } catch (ExecutionException e) {
                Throwable why = e.getCause() == null ? e : e.getCause();
                throw new IllegalStateException("Could not open a window for " + repo + ": " + why.getMessage(), why);
            }
        }

        @Override
        public @Nullable String openLoose(Path file, int line, int col) {
            return home.mcpBridge.openUnconfined(file, line, col);
        }
    }
}
