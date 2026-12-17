package com.editora.harness;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.mcp.McpBridge;

/** A window for the Editora Agent's tools: canned language-server answers, search hits and Git state. */
public class FakeBridge implements McpBridge {

    final Map<String, List<Symbol>> symbols = new ConcurrentHashMap<>();
    final Map<String, List<Location>> definitions = new ConcurrentHashMap<>();
    final Map<String, List<Location>> references = new ConcurrentHashMap<>();
    final List<SearchMatch> hits = new CopyOnWriteArrayList<>();
    final List<Diagnostic> diagnostics = new CopyOnWriteArrayList<>();
    final List<String> openedForLsp = new CopyOnWriteArrayList<>();
    final List<String> lookups = new CopyOnWriteArrayList<>();
    volatile int released;
    final Map<String, Long> versions = new ConcurrentHashMap<>();
    final List<String> renames = new CopyOnWriteArrayList<>();
    /** Diagnostics published once the version is read after an edit (a server that answers). */
    volatile List<Diagnostic> afterEdit = null;

    volatile String hoverText = "";
    volatile GitState git = new GitState(false, null, null, null, 0, 0, List.of());

    volatile List<SpringBean> springBeans = List.of();
    volatile List<SpringMapping> springMappings = List.of();
    /** The running app's answer, or null for none running. */
    volatile SpringLive springLive;

    final List<String> springAsked = new CopyOnWriteArrayList<>();

    @Override
    public List<SpringBean> springBeans(String query) {
        springAsked.add("beans " + query);
        return springBeans;
    }

    @Override
    public List<SpringMapping> springMappings(String query) {
        springAsked.add("mappings " + query);
        return springMappings;
    }

    @Override
    public SpringLive springLive(String endpoint, String query) {
        springAsked.add("live " + endpoint + " " + query);
        if (springLive == null) {
            throw new IllegalStateException("No Spring Boot app is running from Editora in this window.");
        }
        return springLive;
    }

    @Override
    public String openForLanguageServer(String path) {
        openedForLsp.add(path);
        return null;
    }

    @Override
    public void releaseLanguageServerFiles() {
        released++;
    }

    @Override
    public long diagnosticsVersion(String path) {
        long v = versions.getOrDefault(path, 0L);
        if (afterEdit != null) {
            diagnostics.clear();
            diagnostics.addAll(afterEdit);
            afterEdit = null;
            versions.put(path, v + 1);
        }
        return v;
    }

    /** The structure tools' calls (docs/mcp-refactor-tools.md), and what the fake answers them with. */
    final List<String> structure = new CopyOnWriteArrayList<>();

    volatile List<HierarchyItem> hierarchy = List.of();
    volatile List<CodeActionInfo> actions = List.of();
    /** What a planned change applies with; "" applies, anything else is refused with it. */
    volatile String applyRefusal = "";

    @Override
    public List<Location> implementations(String path, int line, int column, boolean typeDefinition) {
        structure.add("implementations " + path + ":" + line + ":" + column);
        return definitions.getOrDefault(path + ":" + line, List.of());
    }

    @Override
    public List<HierarchyItem> hierarchy(
            String path, int line, int column, boolean calls, Boolean up, int depth, int cap) {
        structure.add(
                (calls ? "calls " : "types ") + path + ":" + line + ":" + column + " up=" + up + " depth=" + depth);
        return hierarchy;
    }

    @Override
    public List<CodeActionInfo> codeActions(
            String path, int startLine, int startColumn, int endLine, int endColumn, List<String> kinds) {
        structure.add("actions " + path + ":" + startLine + ":" + startColumn + "-" + endLine + ":" + endColumn + " "
                + kinds);
        return actions;
    }

    private PlannedChange planned(String what, String path) {
        return new PlannedChange(
                what, path, List.of(new ChangedFile(path, 1, null, null, "a", "b")), false, null, what);
    }

    @Override
    public PlannedChange planCodeAction(String path, Object handle) {
        structure.add("plan " + handle);
        return planned(String.valueOf(handle), path);
    }

    @Override
    public PlannedChange planFormat(String path, int startLine, int endLine) {
        structure.add("format " + path + " " + startLine + "-" + endLine);
        return planned("Format", path);
    }

    @Override
    public String applyChange(PlannedChange change, List<String> kept, String agent) {
        if (!applyRefusal.isEmpty()) {
            throw new IllegalStateException(applyRefusal);
        }
        structure.add("apply " + change.what());
        return change.what() + ": 1 edit in 1 file.";
    }

    @Override
    public String renameSymbol(String path, int line, int column, String newName) {
        renames.add(path + ":" + line + ":" + column + " -> " + newName);
        return "Renamed to " + newName + ": 3 edits in 2 files.";
    }

    @Override
    public List<Location> navigate(String path, int line, int column, boolean refs) {
        lookups.add((refs ? "references " : "definition ") + path + ":" + line + ":" + column);
        return (refs ? references : definitions).getOrDefault(path + ":" + line, List.of());
    }

    @Override
    public String hover(String path, int line, int column) {
        lookups.add("hover " + path + ":" + line + ":" + column);
        return hoverText;
    }

    @Override
    public List<WorkspaceSymbol> workspaceSymbols(String query) {
        return List.of(new WorkspaceSymbol("Foo", "", "Class", "", 0));
    }

    @Override
    public List<OpenFile> listOpenFiles() {
        return List.of();
    }

    @Override
    public BufferContent readBuffer(String path) {
        return null;
    }

    @Override
    public List<Diagnostic> getDiagnostics(String path) {
        return diagnostics;
    }

    @Override
    public List<SearchMatch> findInFiles(String query, boolean caseSensitive, boolean regex, boolean wholeWord) {
        return new ArrayList<>(hits);
    }

    /** The commands {@link #listCommands} offers (none unless a test adds some). */
    public final List<CommandInfo> commands = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** The commands run, in order. */
    public final List<String> ran = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** "path:line" of each file shown. */
    public final List<String> shown = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** The folders opened as projects. */
    public final List<String> projects = new java.util.concurrent.CopyOnWriteArrayList<>();

    @Override
    public List<CommandInfo> listCommands() {
        return List.copyOf(commands);
    }

    @Override
    public boolean executeCommand(String id) {
        boolean known = commands.stream().anyMatch(c -> c.id().equals(id));
        if (known) {
            ran.add(id);
            debugCommand(id);
            if (id.startsWith("test.run") && nextTestRun != null) {
                testSummary = nextTestRun;
                testStart = System.nanoTime();
            }
        }
        return known;
    }

    // --- a debugger: a debug-test command pauses at the first breakpoint; steps move a line; continue ends ---

    public volatile DebugState debug = new DebugState("INACTIVE", List.of(), -1, List.of());
    public volatile long stops;
    public volatile long starts;
    public final java.util.Set<String> breakpoints = ConcurrentHashMap.newKeySet();
    /** Whether a debug-test command starts a session at all. */
    public volatile boolean debugStarts = true;

    public volatile String evaluated = "42";

    private void pausedAt(String path, int line) {
        debug = new DebugState(
                "SUSPENDED",
                List.of(new Frame(7, "addsUp", path, line, 1), new Frame(8, "main", "", 0, 0)),
                7,
                List.of(new Variable(0, "total", "int", "5"), new Variable(1, "inner", "String", "x")));
        stops++;
    }

    private void debugCommand(String id) {
        switch (id) {
            case "test.debugAtCaret", "test.debugClassAtCaret" -> {
                if (!debugStarts) {
                    return;
                }
                starts++;
                String first = breakpoints.stream().sorted().findFirst().orElse(null);
                if (first == null) {
                    debug = new DebugState("TERMINATED", List.of(), -1, List.of());
                } else {
                    int colon = first.lastIndexOf(':');
                    pausedAt(first.substring(0, colon), Integer.parseInt(first.substring(colon + 1)));
                }
            }
            case "debug.stepOver" -> {
                Frame top = debug.frames().get(0);
                pausedAt(top.path(), top.line() + 1);
            }
            case "debug.continue" -> debug = new DebugState("TERMINATED", List.of(), -1, List.of());
            case "debug.stop" -> debug = new DebugState("INACTIVE", List.of(), -1, List.of());
            default -> {}
        }
    }

    @Override
    public DebugState debugState() {
        return debug;
    }

    /** A bridge with no window (an ADE chat's folder): debugs through startDebugTest and debugControl. */
    public volatile boolean windowless;

    /** What the next debug tool result says of a hot code replace, once (null: nothing). */
    public volatile @org.jspecify.annotations.Nullable String codeReplaceNote;

    @Override
    public @org.jspecify.annotations.Nullable String takeCodeReplaceNote() {
        String note = codeReplaceNote;
        codeReplaceNote = null;
        return note;
    }

    /** The calls the folder's own debugger got: "start path:line", then each action. */
    public final List<String> folderDebugger = new CopyOnWriteArrayList<>();

    @Override
    public boolean hasWindow() {
        return !windowless;
    }

    @Override
    public String startDebugTest(java.nio.file.Path file, int line, boolean wholeClass) {
        if (!windowless) {
            return "This editor debugs tests through its Debug window.";
        }
        if (LIVE.contains(debug.state())) {
            return "A debug session this chat started is still running.";
        }
        folderDebugger.add("start " + file + ":" + line + (wholeClass ? " class" : ""));
        debugCommand("test.debugAtCaret");
        return null;
    }

    @Override
    public String debugControl(String action) {
        if (!windowless) {
            return "This editor steps through its Debug window's commands.";
        }
        folderDebugger.add(action);
        switch (action) {
            case "continue" -> debugCommand("debug.continue");
            case "over" -> debugCommand("debug.stepOver");
            case "stop" -> debugCommand("debug.stop");
            default -> {
                return "not here: " + action;
            }
        }
        return null;
    }

    @Override
    public List<BreakpointInfo> breakpoints(java.nio.file.Path file) {
        List<BreakpointInfo> out = new ArrayList<>();
        for (String bp : breakpoints.stream().sorted().toList()) {
            int colon = bp.lastIndexOf(':');
            String path = bp.substring(0, colon);
            if (file == null || file.toString().equals(path)) {
                out.add(new BreakpointInfo(path, Integer.parseInt(bp.substring(colon + 1)), true, ""));
            }
        }
        return out;
    }

    private static final java.util.Set<String> LIVE = java.util.Set.of("STARTING", "RUNNING", "SUSPENDED");

    @Override
    public long debugStops() {
        return stops;
    }

    @Override
    public long debugStarts() {
        return starts;
    }

    @Override
    public String setBreakpoint(String path, int line) {
        if (path.endsWith(".txt")) {
            return "Breakpoints cannot be set in " + path;
        }
        breakpoints.add(path + ":" + line);
        return null;
    }

    @Override
    public void removeBreakpoint(String path, int line) {
        breakpoints.remove(path + ":" + line);
    }

    @Override
    public boolean hasBreakpoint(String path, int line) {
        return breakpoints.contains(path + ":" + line);
    }

    @Override
    public String evaluate(String expression) {
        if (!"SUSPENDED".equals(debug.state())) {
            throw new IllegalStateException("The program is not paused.");
        }
        return evaluated;
    }

    // --- review comments, proposals, the Map ---------------------------------------------------------------

    public final List<String> reviews = new CopyOnWriteArrayList<>();
    public final List<String> replies = new CopyOnWriteArrayList<>();
    /** What a proposal is answered with; null: it waits until interrupted (then "closed"). */
    public volatile ProposalOutcome proposalAnswer = new ProposalOutcome("accepted", "");

    public final List<String> proposals = new CopyOnWriteArrayList<>();
    public volatile String mapTitle;
    public volatile List<MapStop> mapStops;

    @Override
    public ReviewAdded addReview(
            String path,
            int startLine,
            int endLine,
            String body,
            String suggestion,
            String severity,
            String category,
            String agent) {
        if (path.endsWith(".bin")) {
            return new ReviewAdded(null, "Not in a Git repository.", 0, 0);
        }
        reviews.add(path + ":" + startLine + "-" + endLine + " " + severity + " " + agent + ": " + body);
        return new ReviewAdded("t" + reviews.size(), null, startLine, endLine);
    }

    @Override
    public List<ReviewThreadInfo> listReviews(String path, boolean all) {
        return reviews.isEmpty()
                ? List.of()
                : List.of(new ReviewThreadInfo(
                        "t1",
                        "/p/A.java",
                        3,
                        4,
                        false,
                        "open",
                        null,
                        "minor",
                        null,
                        List.of(new ReviewCommentInfo("c1", "agent", "Editora Agent", "Rename this", null, 0))));
    }

    @Override
    public String replyReview(String threadId, String body, String suggestion, String agent) {
        if (!threadId.equals("t1")) {
            return "No thread " + threadId;
        }
        replies.add("reply " + threadId + ": " + body);
        return null;
    }

    @Override
    public String resolveReview(String threadId, String note, String agent) {
        replies.add("resolve " + threadId + ": " + note);
        return null;
    }

    @Override
    public ProposalOutcome proposeEdit(
            String path,
            String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            String why,
            String agent) {
        proposals.add(path + ": " + oldText + " -> " + newText + " (" + why + ")");
        ProposalOutcome answer = proposalAnswer;
        if (answer != null) {
            return answer;
        }
        try {
            new java.util.concurrent.CountDownLatch(1).await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return new ProposalOutcome("closed", "");
    }

    @Override
    public String showOnMap(String title, List<MapStop> stops) {
        mapTitle = title;
        mapStops = List.copyOf(stops);
        return null;
    }

    /** What a test command's run ends with; null: a test command starts no run. */
    public volatile TestSummary nextTestRun;

    public volatile TestSummary testSummary = new TestSummary(false, false, 0, 0, 0, 0, 0, 0, List.of());
    public volatile long testStart = -1;

    @Override
    public TestSummary testResults(boolean includePassed) {
        return testSummary;
    }

    @Override
    public long lastTestRunStart() {
        return testStart;
    }

    @Override
    public String openFile(String path, int line, int col) {
        shown.add(path + ":" + line);
        return null;
    }

    @Override
    public String openProject(String folder) {
        projects.add(folder);
        return null;
    }

    @Override
    public String editBuffer(String path, String oldText, String newText, boolean replaceAll) {
        return "not here";
    }

    @Override
    public String replaceBuffer(String path, String newText) {
        return "not here";
    }

    @Override
    public String saveBuffer(String path) {
        if (openBuffers.contains(path)) {
            saved.add(path);
            return null;
        }
        return "No open buffer for: " + path;
    }

    /** The files open in the "editor" (saveBuffer saves those). */
    public final List<String> openBuffers = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** The files saved, in order. */
    public final List<String> saved = new java.util.concurrent.CopyOnWriteArrayList<>();

    @Override
    public Selection getSelection() {
        return null;
    }

    @Override
    public List<Symbol> documentSymbols(String path) {
        return symbols.getOrDefault(path, List.of());
    }

    @Override
    public GitState gitStatus() {
        return git;
    }

    @Override
    public List<TabInfo> listTabs() {
        return List.of();
    }

    @Override
    public List<TodoItem> todoScan() {
        return List.of();
    }
}
