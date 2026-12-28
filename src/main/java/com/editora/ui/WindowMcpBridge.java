package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.scene.control.Tab;

import com.editora.agent.AcpFsGuard;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.ProjectReviewFile;
import com.editora.config.ReviewComment;
import com.editora.config.ReviewThread;
import com.editora.config.TextAnchor;
import com.editora.dap.DapModels;
import com.editora.diff.DiffEngine;
import com.editora.diff.DiffModels;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.history.HistoryRevision;
import com.editora.history.HistoryService;
import com.editora.io.PathKeys;
import com.editora.lsp.LspManager;
import com.editora.lsp.SpringBootLive;
import com.editora.lsp.SymbolNode;
import com.editora.mcp.McpBridge;
import com.editora.project.ServedText;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewKeys;
import com.editora.search.FileResult;
import com.editora.search.LineMatch;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import com.editora.test.TestCounts;
import com.editora.test.TestNode;
import com.editora.test.TestNodeKind;
import com.editora.test.TestRun;
import com.editora.test.TestStatus;
import com.editora.text.LanguageRegistry;
import com.editora.text.LspDiagnostic;
import com.editora.todo.TodoComment;
import com.editora.todo.TodoMatch;
import com.editora.todo.TodoService;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Adapts MCP operations to the owning window. */
final class WindowMcpBridge implements McpBridge {
    interface Host {
        WindowSessionCoordinator sessions();

        FileWorkflowCoordinator fileWorkflows();

        EditorArea editorArea();

        CommandRegistry registry();

        /** This window's project root, or null when it has no project open. */
        @Nullable
        Path projectRoot();

        LspManager lspManager();

        NavigationCoordinator navigation();

        GitCoordinator git();

        TodoCoordinator todoCoordinator();

        SearchCoordinator searchCoordinator();

        LspCoordinator lspCoordinator();

        boolean lspEnabled();

        @Nullable
        EditorBuffer activeBuffer();

        @Nullable
        ImageViewerPane imagePaneOf(Tab tab);

        @Nullable
        HexViewerPane hexPaneOf(Tab tab);

        @Nullable
        PdfViewerPane pdfPaneOf(Tab tab);

        @Nullable
        EditorBuffer bufferOf(Tab tab);

        /** {@link #bufferOf}, building the editor of a restored tab the session restore has not reached yet. */
        @Nullable
        EditorBuffer ensureBuffer(Tab tab);

        @Nullable
        Path tabPath(Tab tab);

        Path canonicalPath(Path p);

        /** The app's running apps, for {@code apply_changes}; null when there is no window manager. */
        default @Nullable AdeAppCalls apps() {
            return null;
        }

        /** Opens {@code file} in a background (non-selected) tab; null when it cannot be opened. FX thread. */
        default @Nullable EditorBuffer openBackgroundBuffer(Path file) {
            return null;
        }

        /** Closes {@code buffer}'s tab when it has nothing unsaved. FX thread. */
        default void closeBackgroundBuffer(EditorBuffer buffer) {}

        /** The editor's configuration directory, which no MCP write may land in. */
        Path configDirectory();

        /** The window's review threads. */
        ReviewCoordinator reviewCoordinator();

        /** The last test run; null before any (or for a host without tests). */
        default com.editora.test.@Nullable TestRun lastTestRun() {
            return null;
        }

        /** Opens the Project Map and plays {@code stops} as an unsaved tour; null when it plays, else why not. */
        default @Nullable String showMapTour(String title, List<MapStop> stops) {
            return "The Project Map is not available.";
        }

        /** The focused debug session's manager, for an evaluation; null without a debugger. FX thread. */
        default com.editora.dap.@Nullable DapManager debugManager() {
            return null;
        }

        /** Whether a breakpoint may be set in {@code file} (a debuggable language, a place it runs). FX thread. */
        default boolean breakpointsOn(Path file) {
            return false;
        }

        /** {@code file}'s breakpoint lines, 0-based (an open tab's, else the stored ones). FX thread. */
        default java.util.Set<Integer> breakpointLines(Path file) {
            return java.util.Set.of();
        }

        /** The stored breakpoints of the window's project in {@code file}, or in every file with null. FX thread. */
        default List<BreakpointInfo> breakpointList(@Nullable Path file) {
            return List.of();
        }

        /** Toggles the breakpoint at 0-based {@code line} of {@code file}, whose text is {@code text}. FX thread. */
        default void toggleBreakpoint(Path file, int line, String text) {}

        /** The focused debug session's panel, or null when there is none. */
        default @Nullable DebugPanel debugPanel() {
            return null;
        }

        /** Says {@code message} in the window's status bar (FX thread). */
        default void status(String message) {}

        /** A file is being shown for the user: in the agent layout, the editor comes back beside the chat. */
        default void revealEditor() {}

        /** What agents changed, turn by turn. */
        default @Nullable AgentChangeSets agentChanges() {
            return null;
        }

        /** Whether agent edits are proposed for approval rather than applied (a setting, on by default). */
        boolean editsNeedApproval();

        /** The window's overlay host, where an agent's planned change is shown for approval; null in a test. */
        default @Nullable OverlayHost overlayHost() {
            return null;
        }

        /** Opens {@code folder} as a project in its own window; null when it opens, else why not. FX thread. */
        default @Nullable String openProjectWindow(Path folder) {
            return "Opening a project is not available here.";
        }

        /** Whether an agent may run command {@code id} without asking (asking off, or "Always Allow" given). */
        default boolean mayRunUnasked(String id) {
            return true;
        }

        /**
         * Asks whether {@code agent} may run the command {@code title} ({@code id}); {@code answered} hears the
         * answer. Returns what closes the question when it is answered too late.
         */
        default Runnable askToRun(String id, String title, String agent, CompletableFuture<CommandAnswer> answered) {
            answered.complete(CommandAnswer.RUN);
            return () -> {};
        }

        /** Remembers "Always Allow" for command {@code id}. */
        default void allowAlways(String id) {}

        /** Opens a proposed edit of {@code buffer} for the user to accept or reject; {@code decided} hears which. */
        void openProposal(
                String title,
                @Nullable Path file,
                String before,
                String after,
                DiffModels.DiffModel model,
                @Nullable String why,
                String agent,
                CompletableFuture<ProposalPane.Decision> decided);

        /** The window's Local History; null for a host without one (a test's). */
        default @Nullable HistoryCoordinator historyCoordinator() {
            return null;
        }

        /** The window's Spring Boot support; null for a host without one (a test's). */
        default @Nullable SpringBootCoordinator springBoot() {
            return null;
        }

        /** Where revision bodies are read; null for a host without one. */
        default com.editora.history.@Nullable HistoryService historyService() {
            return null;
        }
    }

    private final Host host;

    WindowMcpBridge(Host host) {
        this.host = host;
    }

    /** How long an MCP call waits for the FX thread; a call that never started by then is cancelled. */
    static final long FX_TIMEOUT_MILLIS = 5_000;

    /** How long {@code save_buffer} waits for the write itself (it may be behind a conflict prompt). */
    static final long SAVE_TIMEOUT_MILLIS = 30_000;

    /**
     * What MCP clients were last shown of each buffer by {@code read_buffer}, keyed by the buffer itself (an
     * untitled buffer has no path); see {@link ServedText}. One record per window, not per client: MCP
     * requests carry no client identity here.
     */
    private final ServedText served = new ServedText(new WeakHashMap<>());

    /** Why an MCP client may not read or edit an encrypted file's buffer. */
    static final String ENCRYPTED =
            "This buffer is an encrypted file; Editora does not share its decrypted text with MCP clients.";

    /**
     * Runs {@code task} on the FX thread and blocks (with a timeout) for its result. A task the FX thread has
     * not started when the wait ends is cancelled — a call answered with a timeout is not applied afterwards
     * — and the failure says which of the two it was (see {@link FxCall}).
     */
    static <T> T mcpOnFx(Supplier<T> task) {
        try {
            return FxCall.call(task, FX_TIMEOUT_MILLIS);
        } catch (RuntimeException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the call was cancelled; the task did not run (see FxCall)
            throw new IllegalStateException("The call was cancelled.", e);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    @Override
    public List<OpenFile> listOpenFiles() {
        return mcpOnFx(() -> {
            EditorBuffer active = host.activeBuffer();
            List<OpenFile> out = new ArrayList<>();
            for (Tab tab : host.editorArea().tabs()) {
                EditorBuffer b = host.bufferOf(tab);
                if (b == null) {
                    RestorePlaceholder placeholder = RestorePlaceholder.of(tab);
                    if (placeholder != null) {
                        // A restored tab whose editor is not built yet is an open, clean file.
                        out.add(new OpenFile(
                                placeholder.path().toString(),
                                placeholder.title(),
                                LanguageRegistry.forFileName(placeholder.path().toString()),
                                false,
                                false));
                    }
                    continue;
                }
                out.add(new OpenFile(
                        b.getPath() == null ? null : b.getPath().toString(),
                        b.getTitle(),
                        b.getLanguage(),
                        b.isDirty(),
                        b == active));
            }
            return out;
        });
    }

    @Override
    public Map<String, Long> bufferStamps() {
        return mcpOnFx(() -> {
            Map<String, Long> out = new TreeMap<>();
            for (Tab tab : host.editorArea().tabs()) {
                EditorBuffer b = host.bufferOf(tab);
                if (b == null) {
                    RestorePlaceholder placeholder = RestorePlaceholder.of(tab);
                    if (placeholder != null) {
                        out.put(placeholder.path().toString(), 0L); // not built yet: unchanged since opened
                    }
                } else if (b.getPath() != null) {
                    // An encrypted file's edits are its own business: its stamp never moves (ADR 0017).
                    out.put(b.getPath().toString(), b.encryption().isEncrypted() ? 0L : b.docVersion());
                }
            }
            return out;
        });
    }

    @Override
    public BufferContent readBuffer(@Nullable String path) {
        return mcpOnFx(() -> {
            EditorBuffer b = path == null ? host.activeBuffer() : openBufferForPath(path);
            if (b == null) {
                return null;
            }
            if (b.encryption().isEncrypted()) {
                throw new IllegalStateException(ENCRYPTED); // ADR 0017: its text stays in Editora
            }
            String text = b.getContent();
            served.served(b, text);
            return new BufferContent(
                    b.getPath() == null ? null : b.getPath().toString(),
                    b.getTitle(),
                    b.getLanguage(),
                    b.isDirty(),
                    text);
        });
    }

    @Override
    public List<Diagnostic> getDiagnostics(@Nullable String path) {
        return mcpOnFx(() -> {
            Path target = path != null
                    ? Path.of(path)
                    : (host.activeBuffer() == null ? null : host.activeBuffer().getPath());
            if (target == null) {
                return List.<Diagnostic>of();
            }
            Path key = host.canonicalPath(target);
            List<Diagnostic> out = new ArrayList<>();
            for (var e : host.lspCoordinator().problems().entrySet()) {
                if (!PathKeys.samePath(host.canonicalPath(e.getKey()), key)) {
                    continue;
                }
                for (LspDiagnostic d : e.getValue()) {
                    out.add(new Diagnostic(
                            d.startLine() + 1,
                            d.startCol() + 1,
                            d.endLine() + 1,
                            d.endCol() + 1,
                            d.severity().name(),
                            d.message(),
                            d.origin()));
                }
            }
            return out;
        });
    }

    @Override
    public List<SearchMatch> findInFiles(String query, boolean caseSensitive, boolean regex, boolean wholeWord) {
        return findInFiles(query, caseSensitive, regex, wholeWord, null);
    }

    /** Searches {@code root}, a folder of this window's project, instead of the whole project when given. */
    @Override
    public List<SearchMatch> findInFiles(
            String query, boolean caseSensitive, boolean regex, boolean wholeWord, @Nullable String root) {
        Path folder = folderOfProject(root);
        SearchQuery q = new SearchQuery(query, caseSensitive, regex, wholeWord);
        CompletableFuture<SearchService.Outcome> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            Map<Path, String> open = new HashMap<>();
            for (Tab tab : host.editorArea().tabs()) {
                EditorBuffer b = host.bufferOf(tab);
                if (b != null && b.getPath() != null && !b.encryption().isEncrypted()) {
                    open.put(b.getPath().toAbsolutePath().normalize(), b.getContent()); // never decrypted text
                }
            }
            // This window's project, as its todo_scan and its own Find in Files use: the ProjectManager's
            // "active" project is whichever window was focused last.
            Path scope = folder != null ? folder : host.projectRoot();
            // Detached: an MCP call must neither drop the user's own search nor be dropped by it (or by a
            // second, parallel MCP call) and then wait out the timeout for an answer nobody will send.
            host.searchCoordinator().service().searchDetached(q, scope, open, fut::complete, () -> fut.cancel(false));
        });
        SearchService.Outcome outcome;
        try {
            outcome = fut.get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        List<SearchMatch> out = new ArrayList<>();
        for (FileResult fr : outcome.files()) {
            for (LineMatch lm : fr.matches()) {
                out.add(new SearchMatch(fr.file().toString(), lm.line(), lm.col(), lm.lineText()));
            }
        }
        return out;
    }

    @Override
    public List<CommandInfo> listCommands() {
        return mcpOnFx(() -> {
            List<CommandInfo> out = new ArrayList<>();
            for (Command c : host.registry().all()) {
                if (McpAccess.commandRefusal(c.id()) == null) {
                    out.add(new CommandInfo(c.id(), c.title(), c.description()));
                }
            }
            return out;
        });
    }

    @Override
    public boolean executeCommand(String id) {
        if (McpAccess.commandRefusal(id) != null) {
            return false; // McpTools asks commandRefusal first; this is the backstop
        }
        return mcpOnFx(() -> host.registry().run(id));
    }

    @Override
    public @Nullable String openProject(String folder) {
        Path dir;
        try {
            dir = Path.of(folder).toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            return "Not a folder path: " + folder;
        }
        if (!java.nio.file.Files.isDirectory(dir)) {
            return "No such folder: " + dir;
        }
        Path target = dir;
        return mcpOnFx(() -> host.openProjectWindow(target));
    }

    @Override
    public @Nullable String commandRefusal(String id) {
        return McpAccess.commandRefusal(id);
    }

    /** The user's answer to an agent's command. */
    enum CommandAnswer {
        RUN,
        ALWAYS,
        DECLINE
    }

    /**
     * Asks the user before command {@code id} runs for {@code agent} (HN dry run, 2026-11-27: {@code execute_command}
     * ran anything but plugin and trust commands unasked, Run, build and git push included), and waits for the
     * answer as a proposed edit does.
     */
    @Override
    public @Nullable String commandDenial(String id, String agent) {
        String title = mcpOnFx(() -> host.mayRunUnasked(id)
                ? null
                : host.registry().get(id).map(c -> c.title()).orElse(null));
        if (title == null) {
            return null; // asked for nothing, or no such command: the run says which
        }
        CompletableFuture<CommandAnswer> answered = new CompletableFuture<>();
        Runnable close = mcpOnFx(() -> host.askToRun(id, title, agent, answered));
        CommandAnswer answer;
        try {
            answer = answered.get(proposalWaitMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            mcpOnFx(() -> {
                close.run();
                return null;
            });
            return "The user did not answer in time; " + id + " did not run.";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Interrupted while waiting for the user; " + id + " did not run.";
        } catch (ExecutionException e) {
            return id + " did not run: " + e.getCause();
        }
        if (answer != CommandAnswer.DECLINE && !McpBridge.commit()) {
            return "The agent cancelled the call; " + id + " did not run."; // the cancel came before the answer acted
        }
        return switch (answer) {
            case RUN -> null;
            case ALWAYS -> {
                mcpOnFx(() -> {
                    host.allowAlways(id);
                    return null;
                });
                yield null;
            }
            case DECLINE -> "The user chose not to run " + id + ".";
        };
    }

    @Override
    public @Nullable String openFile(String path, int line, int col) {
        Path file = Path.of(path);
        // What the window has, read on the FX thread; the containment check itself resolves links on disk
        // and stays here, on the MCP worker.
        record Scope(@Nullable Path root, boolean alreadyOpen) {}
        Scope scope = mcpOnFx(() -> new Scope(host.projectRoot(), tabShowing(file)));
        String refusal = McpAccess.openRefusal(scope.root(), file, scope.alreadyOpen());
        if (refusal != null) {
            return refusal; // before the existence check: "no such file" would say what is on the disk
        }
        if (!Files.exists(file)) {
            return "No such file: " + path;
        }
        return openUnconfined(file, line, col);
    }

    /**
     * Opens {@code file} with no project rule: for {@link McpWindowRouter}, once {@link McpAccess#onDemand} allowed
     * it (Projects switched off, so there is no project to open it in). Null, or why not.
     */
    @Nullable
    String openUnconfined(Path file, int line, int col) {
        return mcpOnFx(() -> {
            host.revealEditor();
            host.fileWorkflows().openPath(file);
            // Navigate only for text buffers — an image/hex/binary tab has no caret to move.
            if (line > 0 && openBufferForPath(file.toString()) != null) {
                host.sessions().gotoInFile(file, line, Math.max(col, 1));
            }
            return null;
        });
    }

    @Override
    public @Nullable String editBuffer(@Nullable String path, String oldText, String newText, boolean replaceAll) {
        return editBuffer(path, oldText, newText, replaceAll, null);
    }

    @Override
    public @Nullable String editBuffer(
            @Nullable String path, String oldText, String newText, boolean replaceAll, @Nullable String agent) {
        if (oldText == null || oldText.isEmpty()) {
            // Never "then replace everything": that takes replaceBuffer, which the client must ask for by name.
            return "old_text is required for a targeted edit.";
        }
        // The area never holds a \r: the replacement is made \n-only as the whole-buffer path makes its text, also for
        // the targeted replaceText below, which put a raw \r in (MCP review 2026-11-29, finding 22).
        String replacement = LineEndings.toLf(newText == null ? "" : newText);
        // The match is searched for here, on the MCP thread, in the text taken on the FX thread at a version; the
        // FX thread applies the edit only to that version, else it is searched for again (PERF-01, Pauta 6.2.0).
        for (int tries = EDIT_TRIES; tries > 0; tries--) {
            Taken taken = mcpOnFx(() -> take(path));
            if (taken.refusal() != null) {
                return taken.refusal();
            }
            String protectedFile = protectedFile(taken);
            if (protectedFile != null) {
                return protectedFile;
            }
            // read_buffer serves the whole file, so the match is made against the whole file — also when the
            // buffer is narrowed: matching the accessible region only made "exactly once" and replace_all
            // mean something else than the text the client had read.
            String text = taken.text();
            boolean known = served.knows(taken.buffer(), text);
            int first = text.indexOf(oldText);
            if (first < 0) {
                return "old_text not found in the buffer.";
            }
            if (!replaceAll && text.indexOf(oldText, first + 1) >= 0) {
                return "old_text occurs more than once; pass replace_all or a longer, unique old_text.";
            }
            String next = replaceAll
                    ? text.replace(oldText, replacement)
                    : text.substring(0, first) + replacement + text.substring(first + oldText.length());
            String nextLf = LineEndings.toLf(next);
            EditorBuffer.PreparedEdit prepared = EditorBuffer.PreparedEdit.between(taken.version(), text, nextLf);
            Applied applied = mcpOnFx(() -> {
                EditorBuffer b = taken.buffer();
                if (taken.movedOn()) {
                    return Applied.AGAIN;
                }
                // A buffer without undo (large-file mode) keeps a Local History copy first, or refuses.
                NoUndoGuard.Verdict verdict = NoUndoGuard.check(b, tr("noUndo.op.agent"));
                if (!verdict.allowed()) {
                    return new Applied(verdict.message());
                }
                recordChange(b, text);
                CodeArea area = b.getArea();
                int at = first - b.narrowStart();
                // In a Live Collab session, the agent's edit is the agent's, a participant of its own.
                BufferCollab.byAgent(b, agent, () -> {
                    if (!replaceAll && at >= 0 && at + oldText.length() <= area.getLength()) {
                        area.replaceText(at, at + oldText.length(), replacement); // inside the accessible text
                    } else {
                        // replace_all, or in the part narrowing holds aside (or across its edge): the whole document.
                        b.applyPreparedWholeText(prepared, nextLf);
                    }
                });
                if (known) {
                    served.served(b, nextLf); // the client knows its own edit of text it had read
                }
                return Applied.DONE;
            });
            if (applied != Applied.AGAIN) {
                return applied.refusal();
            }
        }
        return "The buffer kept changing while the edit was applied; read it again and retry.";
    }

    /** Keeps what {@code b} was ({@code before}) in the MCP agent's change set, before an edit lands. FX thread. */
    private void recordChange(EditorBuffer b, String before) {
        AgentChangeSets changes = host.agentChanges();
        if (changes != null && b.getPath() != null) {
            changes.beforeMcpEdit(tr("agent.changes.mcpAgent"), b.getPath(), before);
        }
    }

    /**
     * How long a proposed edit waits for the user before the tool answers {@code timeout} (within the relay's 5 min). A
     * proposal made in an MCP task waits {@link McpBridge#TASK_PROPOSAL_WAIT_MILLIS} (as {@link #reviewWaitMillis}).
     */
    static final long PROPOSAL_WAIT_MILLIS = 240_000;

    /** {@link #PROPOSAL_WAIT_MILLIS}, shorter in tests. */
    private volatile long proposalWaitMillis = PROPOSAL_WAIT_MILLIS;

    /** {@link #IDE_PROPOSAL_WAIT_MILLIS}, shorter in tests. */
    private volatile long reviewWaitMillis = IDE_PROPOSAL_WAIT_MILLIS;

    /** Both waits, for a test (its reset leaves them at {@link #PROPOSAL_WAIT_MILLIS}: long enough for any test). */
    void setProposalWaitMillisForTest(long millis) {
        proposalWaitMillis = millis;
        reviewWaitMillis = millis;
    }

    /**
     * How long a proposal from Claude Code's IDE connection waits: Claude Code waits on its side for as long as its
     * prompt is up (there is no relay with a 5 minute limit in between), so this only reclaims a forgotten tab.
     */
    static final long IDE_PROPOSAL_WAIT_MILLIS = 30 * 60_000;

    @Override
    public boolean editsNeedApproval() {
        return mcpOnFx(host::editsNeedApproval);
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
        return propose(path, oldText, newText, replaceAll, wholeBuffer, why, agent, true);
    }

    @Override
    public ProposalOutcome reviewProposal(@Nullable String path, String newText, @Nullable String why, String agent) {
        return reviewProposal(path, newText, why, agent, null);
    }

    @Override
    public ProposalOutcome reviewProposal(
            @Nullable String path, String newText, @Nullable String why, String agent, @Nullable String tag) {
        return propose(path, null, newText, false, true, why, agent, false, tag);
    }

    /** The proposals still waiting for the user, by the tag the agent named them with (Claude Code's tab name). */
    private final Map<String, CompletableFuture<ProposalPane.Decision>> taggedProposals = new ConcurrentHashMap<>();

    @Override
    public int closeProposals(@Nullable String tag) {
        int closed = 0;
        for (var e : List.copyOf(taggedProposals.entrySet())) {
            if ((tag == null || tag.equals(e.getKey())) && e.getValue().complete(ProposalPane.Decision.agentClosed())) {
                closed++;
            }
        }
        return closed;
    }

    /**
     * What a review-only proposal of a file that is not open compares against: the file on disk (empty for one the
     * agent creates), when it is in the window's project; else why not. MCP thread (reads the disk).
     */
    private record OnDisk(
            String title, Path file, String text, @Nullable String refusal) {}

    private OnDisk onDisk(@Nullable String path) {
        if (path == null || path.isBlank()) {
            return new OnDisk("", Path.of(""), "", "No active buffer.");
        }
        Path file = Path.of(path).toAbsolutePath().normalize();
        record Where(@Nullable Path root, @Nullable Path configDir) {}
        Where where = mcpOnFx(() -> new Where(host.projectRoot(), host.configDirectory()));
        String refusal = McpAccess.openRefusal(where.root(), file, false);
        if (refusal == null) {
            // A file the agent creates or rewrites is held to the rules of an open one: not the configuration
            // directory, version-control metadata or a project's .editora folder (MCP review 2026-11-29, finding 23).
            refusal = McpAccess.writeRefusal(where.configDir(), file);
        }
        if (refusal != null) {
            return new OnDisk("", file, "", refusal);
        }
        try {
            String text = Files.isRegularFile(file) ? LineEndings.toLf(Files.readString(file)) : "";
            return new OnDisk(String.valueOf(file.getFileName()), file, text, null);
        } catch (IOException | java.io.UncheckedIOException e) {
            return new OnDisk("", file, "", "Could not read " + file + ": " + e.getMessage());
        }
    }

    /** A proposal, shown and waited for; {@code apply}: an accepted one is applied here, else the agent writes it. */
    private ProposalOutcome propose(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            @Nullable String why,
            String agent,
            boolean apply) {
        return propose(path, oldText, newText, replaceAll, wholeBuffer, why, agent, apply, null);
    }

    private ProposalOutcome propose(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean wholeBuffer,
            @Nullable String why,
            String agent,
            boolean apply,
            @Nullable String tag) {
        Taken taken = mcpOnFx(() -> take(path));
        OnDisk disk = null;
        if (taken.refusal() != null) {
            // A review only asks, so a file that is not open (or one the agent is creating) is shown from disk.
            if (apply || taken.buffer != null || !taken.refusal().startsWith("No open buffer")) {
                return new ProposalOutcome("refused", taken.refusal());
            }
            disk = onDisk(path);
            if (disk.refusal() != null) {
                return new ProposalOutcome("refused", disk.refusal());
            }
        } else {
            String protectedFile = protectedFile(taken); // here, not on the FX thread (MCP review 2026-11-29, 24)
            if (protectedFile != null) {
                return new ProposalOutcome("refused", protectedFile);
            }
        }
        String text = disk != null ? disk.text() : taken.text();
        String replacement = LineEndings.toLf(newText == null ? "" : newText);
        String next;
        if (wholeBuffer) {
            next = LineEndings.toLf(replacement);
        } else {
            if (oldText == null || oldText.isEmpty()) {
                return new ProposalOutcome("refused", "old_text is required unless replace_whole_buffer is true.");
            }
            int first = text.indexOf(oldText);
            if (first < 0) {
                return new ProposalOutcome("refused", "old_text not found in the buffer.");
            }
            if (!replaceAll && text.indexOf(oldText, first + 1) >= 0) {
                return new ProposalOutcome(
                        "refused", "old_text occurs more than once; pass replace_all or a longer, unique old_text.");
            }
            next = LineEndings.toLf(
                    replaceAll
                            ? text.replace(oldText, replacement)
                            : text.substring(0, first) + replacement + text.substring(first + oldText.length()));
        }
        if (next.equals(text)) {
            return new ProposalOutcome(
                    "refused", "The proposed text is the buffer's text: there is nothing to change.");
        }
        CompletableFuture<ProposalPane.Decision> decided = new CompletableFuture<>();
        String proposed = next;
        // The diff is worked out here, off the FX thread (PERF-01); the FX thread only builds the tab.
        DiffModels.DiffModel model = DiffEngine.compute(text, proposed, DiffEngine.DiffOptions.DEFAULT);
        String title = disk != null ? disk.title() : taken.buffer().getTitle();
        Path file = disk != null ? disk.file() : taken.buffer().getPath();
        if (Thread.currentThread().isInterrupted()) {
            return new ProposalOutcome("closed", ""); // cancelled while the diff was worked out: no tab
        }
        try {
            mcpOnFx(() -> {
                host.openProposal(title, file, text, proposed, model, why, agent, decided);
                return null;
            });
        } catch (IllegalStateException e) {
            if (e.getCause() instanceof InterruptedException) {
                return new ProposalOutcome("closed", ""); // cancelled before the tab was built: none is
            }
            throw e;
        }
        if (tag != null && !tag.isBlank()) {
            CompletableFuture<ProposalPane.Decision> before = taggedProposals.put(tag, decided);
            if (before != null) {
                before.complete(ProposalPane.Decision.agentClosed()); // the same tab name again: it replaces it
            }
            decided.whenComplete((d, err) -> taggedProposals.remove(tag, decided));
        }
        ProposalPane.Decision d;
        try {
            d = decided.get(
                    apply && !McpBridge.inTask() ? proposalWaitMillis : reviewWaitMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            d = settle(decided, ProposalPane.Decision.timeout()); // closes the tab, unless the user just answered
            if (d.timedOut()) {
                return new ProposalOutcome("timeout", "The user did not answer in time; nothing was changed.");
            }
        } catch (InterruptedException e) {
            // The agent cancelled the call (an MCP task's tasks/cancel): its tab goes, and nothing changes.
            Thread.currentThread().interrupt();
            d = settle(decided, ProposalPane.Decision.agentClosed());
            if (d.accepted() && apply) {
                return new ProposalOutcome("closed", ""); // answered as it was cancelled: the cancel wins, unapplied
            }
        } catch (ExecutionException e) {
            return new ProposalOutcome("refused", String.valueOf(e.getCause()));
        }
        if (d.closedByAgent()) {
            return new ProposalOutcome("closed", "");
        }
        if (!d.accepted()) {
            return new ProposalOutcome(d.timedOut() ? "timeout" : "rejected", d.reason());
        }
        String edited = d.edited() == null ? null : LineEndings.toLf(d.edited());
        if (!apply) {
            // The agent writes it (applying it here too wrote it twice): with the user's text, when changed.
            return edited == null
                    ? new ProposalOutcome("accepted", "")
                    : new ProposalOutcome("accepted_with_changes", "", edited);
        }
        String result = edited == null ? proposed : edited;
        if (result.equals(text)) {
            return new ProposalOutcome(
                    "accepted_with_changes", "", result); // changed back to what it was: nothing to do
        }
        if (!McpBridge.commit()) {
            // The client cancelled the call before the user's Accept was acted on: nothing changes, and it is told
            // so. From here on a cancel is refused, so an edit applied is never reported as cancelled.
            return new ProposalOutcome("closed", "");
        }
        EditorBuffer.PreparedEdit prepared = EditorBuffer.PreparedEdit.between(taken.version(), text, result);
        Applied applied = mcpOnFx(() -> {
            EditorBuffer b = taken.buffer();
            if (taken.movedOn()) {
                return new Applied("The buffer changed while the user looked at the proposal; nothing was applied."
                        + " Read it again and propose again.");
            }
            NoUndoGuard.Verdict verdict = NoUndoGuard.check(b, tr("noUndo.op.agent"));
            if (!verdict.allowed()) {
                return new Applied(verdict.message());
            }
            recordChange(b, text); // an accepted proposal is the MCP agent's change too
            // one undo step for the span that differs; in a Live Collab session, the agent's
            BufferCollab.byAgent(b, agent, () -> b.applyPreparedWholeText(prepared, result));
            served.served(b, result);
            return Applied.DONE;
        });
        if (applied.refusal() != null) {
            return new ProposalOutcome("refused", applied.refusal());
        }
        return edited == null
                ? new ProposalOutcome("accepted", "")
                : new ProposalOutcome("accepted_with_changes", "", result);
    }

    /**
     * The decision of a proposal whose wait ended without one ({@code fallback}: no answer in time, or the call was
     * cancelled): {@code fallback} closes the tab, unless the user decided in that very moment, whose decision then
     * stands. The timeout used to win regardless, so an Accept clicked at the deadline closed the tab as accepted
     * and applied nothing (MCP review 2026-11-29, finding 3).
     */
    static ProposalPane.Decision settle(
            CompletableFuture<ProposalPane.Decision> decided, ProposalPane.Decision fallback) {
        return decided.complete(fallback) ? fallback : decided.join();
    }

    // --- code intelligence and Local History (read-only) ---------------------------------------------

    /** How long a read waits for a language server. */
    private static final long LSP_WAIT_SECONDS = 10;

    /** FX thread: the open buffer a read names (the active one for null) and its server's path, or why not. */
    private record Readable(
            @Nullable EditorBuffer buffer,
            @Nullable Path lspPath,
            @Nullable String refusal) {}

    private Readable readable(@Nullable String path, boolean needsServer) {
        EditorBuffer b = path == null ? host.activeBuffer() : openBufferForPath(path);
        if (b == null) {
            return new Readable(null, null, path == null ? "No active buffer." : "No open buffer for: " + path);
        }
        if (b.encryption().isEncrypted()) {
            return new Readable(null, null, ENCRYPTED);
        }
        if (!needsServer) {
            return new Readable(b, b.getPath(), null);
        }
        Path lsp = host.lspCoordinator().lspPath(b);
        if (!host.lspEnabled() || lsp == null || !host.lspManager().isManaged(lsp)) {
            return new Readable(null, null, "No language server serves this file.");
        }
        LspCoordinator.syncText(host.lspManager(), b, lsp); // the server answers for the text as it is now
        return new Readable(b, lsp, null);
    }

    private static <T> T await(CompletableFuture<T> f, String what) {
        try {
            return f.get(LSP_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException("The language server did not answer " + what + " in time.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        }
    }

    @Override
    public List<Location> navigate(@Nullable String path, int line, int column, boolean references) {
        CompletableFuture<List<LspManager.Target>> f = new CompletableFuture<>();
        Readable r = mcpOnFx(() -> readable(path, true));
        if (r.refusal() != null) {
            throw new IllegalStateException(r.refusal());
        }
        Path lsp = Objects.requireNonNull(r.lspPath());
        mcpOnFx(() -> {
            Consumer<String> failed = why -> f.completeExceptionally(new IllegalStateException(why));
            if (references) {
                host.lspManager().references(lsp, line - 1, Math.max(0, column - 1), f::complete, failed);
            } else {
                host.lspManager().definition(lsp, line - 1, Math.max(0, column - 1), f::complete, failed);
            }
            return null;
        });
        List<Location> out = new ArrayList<>();
        for (LspManager.Target t : await(f, references ? "references" : "the definition")) {
            if (t.file() != null) {
                out.add(new Location(t.file().toString(), t.line() + 1, t.character() + 1));
            } else if (t.classFileUri() != null) {
                out.add(new Location(t.classFileUri(), t.line() + 1, t.character() + 1));
            }
        }
        return out;
    }

    @Override
    public String hover(@Nullable String path, int line, int column) {
        CompletableFuture<String> f = new CompletableFuture<>();
        Readable r = mcpOnFx(() -> readable(path, true));
        if (r.refusal() != null) {
            throw new IllegalStateException(r.refusal());
        }
        Path lsp = Objects.requireNonNull(r.lspPath());
        mcpOnFx(() -> {
            host.lspManager()
                    .hoverAt(
                            lsp,
                            null,
                            line - 1,
                            Math.max(0, column - 1),
                            text -> f.complete(text == null ? "" : text),
                            why -> f.completeExceptionally(new IllegalStateException(why)));
            return null;
        });
        return await(f, "the hover");
    }

    @Override
    public List<WorkspaceSymbol> workspaceSymbols(String query) {
        CompletableFuture<List<LspManager.WorkspaceSymbolMatch>> f = new CompletableFuture<>();
        Readable r = mcpOnFx(() -> readable(null, true)); // the active file's server answers for its workspace
        if (r.refusal() != null) {
            throw new IllegalStateException(
                    "workspace_symbols asks the language server of the active file: " + r.refusal());
        }
        Path lsp = Objects.requireNonNull(r.lspPath());
        mcpOnFx(() -> {
            // A symbol sent without its line (workspaceSymbol/resolve on offer) is resolved, the first
            // MCP_RESOLVE_LIMIT of them: the rest are reported without a line rather than costing a request each.
            host.lspManager().workspaceSymbols(lsp, query, ms -> {
                int head = Math.min(ms.size(), MCP_RESOLVE_LIMIT);
                host.lspManager().resolveWorkspaceSymbols(ms.subList(0, head), resolved -> {
                    List<LspManager.WorkspaceSymbolMatch> all = new ArrayList<>(resolved);
                    all.addAll(ms.subList(head, ms.size()));
                    f.complete(all);
                });
            });
            return null;
        });
        List<WorkspaceSymbol> out = new ArrayList<>();
        for (LspManager.WorkspaceSymbolMatch s : await(f, "the symbols")) {
            out.add(new WorkspaceSymbol(
                    s.name(),
                    s.container(),
                    s.kind(),
                    s.file() == null ? "" : s.file().toString(),
                    s.needsResolve() ? 0 : s.line() + 1)); // 0: the line is not known
        }
        return out;
    }

    /** How long a Spring Boot read waits: the first one starts the server and indexes the project. */
    static final long SPRING_WAIT_SECONDS = 90;

    @Override
    public List<SpringBean> springBeans(@Nullable String query) {
        return SpringBootMcp.beans(springIndex().beans(), query);
    }

    @Override
    public List<SpringMapping> springMappings(@Nullable String query) {
        return SpringBootMcp.mappings(springIndex().beans(), query);
    }

    /** The bean index of the active file's Spring Boot project (else the window's), the server started if need be. */
    private SpringBootCoordinator.Index springIndex() {
        SpringBootCoordinator spring = host.springBoot();
        if (spring == null) {
            throw new IllegalStateException("Spring Boot support is not available in this window.");
        }
        CompletableFuture<SpringBootCoordinator.Index> f = new CompletableFuture<>();
        mcpOnFx(() -> {
            EditorBuffer active = host.activeBuffer();
            spring.index(active == null ? null : active.getPath(), true, f::complete);
            return null;
        });
        SpringBootCoordinator.Index index = awaitSpring(f);
        if (index.problem() != null) {
            throw new IllegalStateException(index.problem());
        }
        return index;
    }

    @Override
    public SpringLive springLive(String endpoint, @Nullable String query) {
        SpringBootLive.Endpoint which = null;
        for (SpringBootLive.Endpoint e : SpringBootLive.Endpoint.values()) {
            if (e.id.equalsIgnoreCase(endpoint.strip())) {
                which = e;
            }
        }
        if (which == null) {
            throw new IllegalStateException(
                    "Unknown endpoint \"" + endpoint + "\": use mappings, beans or properties.");
        }
        SpringBootCoordinator spring = host.springBoot();
        if (spring == null) {
            throw new IllegalStateException("Spring Boot support is not available in this window.");
        }
        SpringBootLive.Endpoint asked = which;
        CompletableFuture<SpringBootCoordinator.LiveRows> f = new CompletableFuture<>();
        mcpOnFx(() -> {
            spring.liveData(asked, f::complete, why -> f.completeExceptionally(new IllegalStateException(why)));
            return null;
        });
        return SpringBootMcp.live(awaitSpring(f), asked.id, query);
    }

    private static <T> T awaitSpring(CompletableFuture<T> f) {
        try {
            return f.get(SPRING_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException(
                    "The Spring Boot language server did not answer in time; it may still be indexing the project.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        }
    }

    /** At most this many workspace symbols a server sent without their lines are resolved for one MCP answer. */
    static final int MCP_RESOLVE_LIMIT = 100;

    /** FX thread: {@code path}'s Local History revisions, or why they cannot be read. */
    private List<HistoryRevision> revisions(String path) {
        Readable r = readable(path, false);
        if (r.refusal() != null) {
            throw new IllegalStateException(r.refusal());
        }
        HistoryCoordinator history = host.historyCoordinator();
        Path file = r.lspPath();
        if (history == null || file == null) {
            throw new IllegalStateException("Local History is not available.");
        }
        return history.revisionsFor(file);
    }

    @Override
    public List<HistoryEntry> localHistory(String path) {
        List<HistoryRevision> revs = mcpOnFx(() -> revisions(path));
        List<HistoryEntry> out = new ArrayList<>();
        for (int i = 0; i < revs.size(); i++) {
            HistoryRevision rev = revs.get(i);
            out.add(new HistoryEntry(i, rev.timestamp(), rev.reason(), rev.label(), rev.sizeBytes()));
        }
        return out;
    }

    @Override
    public String localHistoryText(String path, int index) {
        List<HistoryRevision> revs = mcpOnFx(() -> revisions(path));
        if (index < 0 || index >= revs.size()) {
            throw new IllegalStateException("No revision " + index + ": the file has " + revs.size() + ".");
        }
        HistoryService service = host.historyService();
        if (service == null) {
            throw new IllegalStateException("Local History is not available.");
        }
        CompletableFuture<String> f = new CompletableFuture<>();
        mcpOnFx(() -> {
            service.content(revs.get(index), text -> f.complete(text == null ? "" : text));
            return null;
        });
        try {
            return f.get(LSP_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("The revision could not be read.");
        }
    }

    // --- test results and debug state (read-only) -------------------------------------------------------

    /** How many characters of a failure's stack trace and message an agent gets. */
    static final int TEST_TEXT_LIMIT = 4_000;

    /** How many tests, and how many variable rows, one answer lists. */
    static final int READ_ROWS = 500;

    @Override
    public TestSummary testResults(boolean includePassed) {
        return mcpOnFx(() -> summary(host.lastTestRun(), includePassed));
    }

    /** What {@code test_results} says about {@code run} (null: none yet). On the thread that owns its tree. */
    static TestSummary summary(@Nullable TestRun run, boolean includePassed) {
        if (run == null) {
            return new TestSummary(false, false, 0, 0, 0, 0, 0, 0, List.of());
        }
        List<TestCase> tests = new ArrayList<>();
        collectTests(run.root(), "", includePassed, tests);
        TestCounts c = run.counts();
        return new TestSummary(
                true,
                run.isRunning(),
                run.exitCode(),
                c.total(),
                c.passed(),
                c.failed(),
                c.errored(),
                c.skipped(),
                tests);
    }

    @Override
    public long lastTestRunStart() {
        return mcpOnFx(() -> {
            TestRun run = host.lastTestRun();
            return run == null ? -1L : run.startedAtMillis();
        });
    }

    /** FX thread: the tests under {@code node} (whose suite is {@code suite}), at most {@link #READ_ROWS}. */
    private static void collectTests(TestNode node, String suite, boolean includePassed, List<TestCase> out) {
        for (TestNode child : node.children()) {
            if (out.size() >= READ_ROWS) {
                return;
            }
            String name = child.displayName() == null ? String.valueOf(child.id()) : child.displayName();
            if (child.kind() != TestNodeKind.TEST) {
                collectTests(child, name, includePassed, out);
                continue;
            }
            if (!includePassed && child.status() == TestStatus.PASSED) {
                continue;
            }
            out.add(new TestCase(
                    suite,
                    name,
                    child.status().name(),
                    child.durationMs(),
                    cut(child.failureMessage()),
                    cut(child.stackTrace()),
                    child.sourceFileHint() == null ? "" : child.sourceFileHint(),
                    Math.max(0, child.sourceLineHint())));
        }
    }

    private static String cut(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= TEST_TEXT_LIMIT ? text : text.substring(0, TEST_TEXT_LIMIT) + "\n…";
    }

    @Override
    public DebugState debugState() {
        return mcpOnFx(() -> {
            DebugPanel panel = host.debugPanel();
            if (panel == null) {
                return new DebugState("INACTIVE", List.of(), -1, List.of());
            }
            DebugPanel.Snapshot s = panel.snapshot(READ_ROWS);
            List<Frame> frames = new ArrayList<>();
            for (DapModels.StackFrameInfo f : s.frames()) {
                // A frame keeps its line 0-based (DapClient); a Frame's is 1-based, as the Debug window shows it.
                int line = f.line() < 0 ? 0 : f.line() + 1;
                frames.add(new Frame(
                        f.id(), f.name(), f.file() == null ? "" : f.file().toString(), line, f.column()));
            }
            List<Variable> vars = new ArrayList<>();
            for (DebugPanel.VarLine v : s.variables()) {
                vars.add(new Variable(v.depth(), v.name(), v.type(), v.value()));
            }
            return new DebugState(s.state(), frames, s.selectedFrameId(), vars);
        });
    }

    @Override
    public long debugStops() {
        return mcpOnFx(() -> {
            DebugPanel panel = host.debugPanel();
            return panel == null ? 0L : panel.stopStamp();
        });
    }

    /**
     * Debugs the test at {@code line} as the Tests window's Debug does: the file is opened at the line and the window's
     * debug-at-caret command runs. What an ADE chat's agent uses when this window owns its folder ({@code
     * docs/ade-debugger.md} §2d), and an MCP client's {@code debug_test}.
     */
    @Override
    public @Nullable String startDebugTest(Path file, int line, boolean wholeClass) {
        String state = debugState().state();
        if (com.editora.mcp.DebugCalls.LIVE.contains(state)) {
            return "A debug session is already running in the IDE window (" + state.toLowerCase(java.util.Locale.ROOT)
                    + "). Read it with debug_state, or end it with debug_stop first.";
        }
        String failed = openFile(file.toString(), line, 1);
        if (failed != null) {
            return failed;
        }
        String command = wholeClass ? "test.debugClassAtCaret" : "test.debugAtCaret";
        return executeCommand(command) ? null : "The editor did not start the debugger (" + command + ").";
    }

    /** Continues, steps or stops the window's session through the Debug window's commands. */
    @Override
    public @Nullable String debugControl(String action) {
        String command = switch (action) {
            case "continue" -> "debug.continue";
            case "over" -> "debug.stepOver";
            case "into" -> "debug.stepInto";
            case "out" -> "debug.stepOut";
            case "stop" -> "debug.stop";
            default -> null;
        };
        if (command == null) {
            return "The action is continue, over, into, out or stop.";
        }
        String state = debugState().state();
        if (action.equals("stop") ? !com.editora.mcp.DebugCalls.LIVE.contains(state) : !"SUSPENDED".equals(state)) {
            return action.equals("stop")
                    ? "No debug session is running."
                    : "The program is not paused. debug_state says where it is.";
        }
        return executeCommand(command) ? null : "The debugger did not take " + action + ".";
    }

    // --- running apps (docs/ade-apply-changes.md) ----------------------------------------------------------

    /** The app's running apps; throws when this window has none to tell of. */
    private AdeAppCalls apps() {
        AdeAppCalls apps = host.apps();
        if (apps == null) {
            throw new IllegalStateException("Running apps are not known here.");
        }
        return apps;
    }

    private Path appFolder() {
        Path root = mcpOnFx(host::projectRoot);
        if (root == null) {
            throw new IllegalStateException("No project is open in this window.");
        }
        return root.toAbsolutePath().normalize();
    }

    @Override
    public List<RunningApp> runningApps() {
        return apps().running(appFolder());
    }

    @Override
    public RestartedApp restartApp(long pid) {
        return apps().restart(appFolder(), pid);
    }

    /** This window's debugger loads Java edits as files are saved in it, so a call only says so. */
    @Override
    public @Nullable String applyToDebugged(int timeoutSeconds, java.util.function.BooleanSupplier stopped) {
        return com.editora.mcp.DebugCalls.LIVE.contains(debugState().state())
                ? "The program debugged in the IDE window takes a Java edit when the file is saved there, as its"
                        + " settings say. For any other edit, end it with debug_stop and debug it again."
                : null;
    }

    @Override
    public List<BreakpointInfo> breakpoints(@Nullable Path file) {
        Path f = file == null ? null : file.toAbsolutePath().normalize();
        return mcpOnFx(() -> host.breakpointList(f));
    }

    @Override
    public long debugStarts() {
        return mcpOnFx(() -> {
            DebugPanel panel = host.debugPanel();
            return panel == null ? 0L : panel.startStamp();
        });
    }

    @Override
    public @Nullable String setBreakpoint(String path, int line) {
        Path file;
        try {
            file = Path.of(path).toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            return "Not a file path: " + path;
        }
        if (!Files.isRegularFile(file)) {
            return "No such file: " + path;
        }
        String text;
        try {
            text = LineEndings.toLf(Files.readString(file));
        } catch (IOException | java.io.UncheckedIOException e) {
            return "Could not read " + path + ".";
        }
        if (line < 1 || line > text.split("\n", -1).length) {
            return "Line " + line + " is outside " + file.getFileName() + ".";
        }
        String body = text;
        return mcpOnFx(() -> {
            if (!host.breakpointsOn(file)) {
                return "Breakpoints cannot be set in " + file.getFileName()
                        + " (not a language the debugger runs here, or debugging is off).";
            }
            if (!host.breakpointLines(file).contains(line - 1)) {
                host.toggleBreakpoint(file, line - 1, body);
            }
            return null;
        });
    }

    @Override
    public void removeBreakpoint(String path, int line) {
        Path file = Path.of(path).toAbsolutePath().normalize();
        mcpOnFx(() -> {
            if (host.breakpointLines(file).contains(line - 1)) {
                host.toggleBreakpoint(file, line - 1, "");
            }
            return null;
        });
    }

    @Override
    public boolean hasBreakpoint(String path, int line) {
        Path file = Path.of(path).toAbsolutePath().normalize();
        return mcpOnFx(() -> host.breakpointLines(file).contains(line - 1));
    }

    @Override
    public @Nullable String showOnMap(String title, List<MapStop> stops) {
        if (stops.isEmpty()) {
            return "No stops to show.";
        }
        return mcpOnFx(() -> host.showMapTour(title, stops));
    }

    /** How long an evaluation may take before the agent is told it did not answer. */
    static final long EVALUATE_MILLIS = 10_000;

    @Override
    public String evaluate(String expression) {
        java.util.concurrent.CompletableFuture<com.editora.dap.ConsoleEvaluation> answer =
                new java.util.concurrent.CompletableFuture<>();
        String refused = mcpOnFx(() -> {
            com.editora.dap.DapManager dap = host.debugManager();
            DebugPanel panel = host.debugPanel();
            if (dap == null || panel == null || dap.state() != com.editora.dap.DapManager.State.SUSPENDED) {
                return "The program is not paused: evaluate needs a paused frame.";
            }
            dap.evaluate(expression, panel.selectedFrameId(), "repl", answer::complete);
            return null;
        });
        if (refused != null) {
            throw new IllegalStateException(refused);
        }
        try {
            com.editora.dap.ConsoleEvaluation e =
                    answer.get(EVALUATE_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (e.failed()) {
                throw new IllegalStateException(e.text().isBlank() ? "The evaluation failed." : e.text());
            }
            return e.text();
        } catch (java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException("The debugger did not answer within " + EVALUATE_MILLIS / 1000 + " s.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        }
    }

    /** The largest file a terminal Claude Code's change keeps the text of (a turn holds it in memory). */
    static final long HOOK_FILE_LIMIT = 16L * 1024 * 1024;

    /**
     * A terminal Claude Code's hook ({@code editora hook}): before it writes a file, the file as it is on disk now
     * joins that session's turn (none when it does not exist: it is created); when the turn ends, the window says
     * how many files it changed. HTTP thread: the file is read here, the turn kept under its own lock.
     */
    @Override
    public void agentHookEvent(String event, @Nullable String session, @Nullable String path) {
        AgentChangeSets changes = host.agentChanges();
        if (changes == null) {
            return;
        }
        String key = session == null ? "" : session;
        if ("pre".equals(event) && path != null && !path.isBlank()) {
            Path file = Path.of(path).toAbsolutePath().normalize();
            String text;
            try {
                if (Files.isRegularFile(file) && Files.size(file) > HOOK_FILE_LIMIT) {
                    return; // too large to keep a copy of: left out of the turn
                }
                text = Files.isRegularFile(file) ? LineEndings.toLf(Files.readString(file)) : null;
            } catch (IOException | java.io.UncheckedIOException e) {
                return; // unreadable, or not text: nothing to compare later
            }
            changes.beforeTerminalWrite(tr("agent.changes.terminalAgent"), key, file, text);
        } else if ("stop".equals(event)) {
            AgentChangeSets.Turn done = changes.endTerminalTurn(key);
            if (done != null) {
                Platform.runLater(() -> host.status(tr("status.agent.turnChanged", done.fileCount())));
            }
        }
    }

    /** How many times an edit is searched for again when the buffer changed before it was applied. */
    private static final int EDIT_TRIES = 3;

    /**
     * A buffer's whole text at a version, and its file and the editor's configuration directory then, taken on the
     * FX thread for an edit; or why it may not be edited. Whether that file may be written ({@link #protectedFile})
     * is asked afterwards, on the MCP thread.
     */
    private record Taken(
            @Nullable EditorBuffer buffer,
            String text,
            long version,
            @Nullable Path file,
            @Nullable Path configDir,
            @Nullable String refusal) {

        static Taken refused(String why) {
            return new Taken(null, "", -1, null, null, why);
        }

        @Override
        public EditorBuffer buffer() {
            return Objects.requireNonNull(buffer);
        }

        /**
         * FX thread: whether the buffer is no longer what was taken — gone, edited since, or saved under another file
         * (whose write check was not the one made).
         */
        boolean movedOn() {
            EditorBuffer b = buffer();
            return b.isDisposed() || b.docVersion() != version || !Objects.equals(b.getPath(), file);
        }
    }

    /**
     * MCP thread: why {@code taken}'s file may not be written for a client ({@link McpAccess#writeRefusal}), or null.
     * It resolves links on disk, so it is asked here and not on the FX thread for every edit and save (MCP review
     * 2026-11-29, finding 24); the FX thread applies the edit only while the buffer still has that file
     * ({@link Taken#movedOn}).
     */
    private static @Nullable String protectedFile(Taken taken) {
        return McpAccess.writeRefusal(taken.configDir(), taken.file());
    }

    /** What applying on the FX thread came to: {@code refusal} null when it went through. */
    private record Applied(@Nullable String refusal) {
        static final Applied DONE = new Applied(null);
        static final Applied AGAIN = new Applied("again");
    }

    /** FX thread: the buffer an edit names, and its whole text, or why it may not be edited. No search. */
    private Taken take(@Nullable String path) {
        EditorBuffer b = path == null ? host.activeBuffer() : openBufferForPath(path);
        if (b == null) {
            return Taken.refused(path == null ? "No active buffer." : "No open buffer for: " + path);
        }
        if (!b.isEditable()) {
            return Taken.refused("Buffer is read-only.");
        }
        if (b.encryption().isEncrypted()) {
            return Taken.refused(ENCRYPTED); // a match would tell the client what the text says
        }
        return new Taken(b, b.getContent(), b.docVersion(), b.getPath(), host.configDirectory(), null);
    }

    @Override
    public @Nullable String replaceBuffer(@Nullable String path, String newText) {
        return replaceBuffer(path, newText, null);
    }

    @Override
    public @Nullable String replaceBuffer(@Nullable String path, String newText, @Nullable String agent) {
        String nextLf = LineEndings.toLf(newText == null ? "" : newText);
        for (int tries = EDIT_TRIES; tries > 0; tries--) {
            Taken taken = mcpOnFx(() -> take(path));
            if (taken.refusal() != null) {
                return taken.refusal();
            }
            String protectedFile = protectedFile(taken);
            if (protectedFile != null) {
                return protectedFile;
            }
            // The client sends the whole text as it believes it to be. What was typed since its read_buffer —
            // or unsaved text it never read — would be replaced without notice.
            EditorBuffer.PreparedEdit prepared =
                    EditorBuffer.PreparedEdit.between(taken.version(), taken.text(), nextLf);
            Applied applied = mcpOnFx(() -> {
                EditorBuffer b = taken.buffer();
                if (taken.movedOn()) {
                    return Applied.AGAIN;
                }
                String stale = served.check(b, taken.text(), b.isDirty())
                        .refusal(path == null ? "The active buffer" : path, "read_buffer");
                if (stale != null) {
                    return new Applied(stale);
                }
                NoUndoGuard.Verdict verdict = NoUndoGuard.check(b, tr("noUndo.op.agent"));
                if (!verdict.allowed()) {
                    return new Applied(verdict.message());
                }
                recordChange(b, taken.text());
                // Widens first, then one undo step that records only the span that differs; the agent's in a session.
                BufferCollab.byAgent(b, agent, () -> b.applyPreparedWholeText(prepared, nextLf));
                served.served(b, nextLf);
                return Applied.DONE;
            });
            if (applied != Applied.AGAIN) {
                return applied.refusal();
            }
        }
        return "The buffer kept changing while the text was applied; read it again and retry.";
    }

    @Override
    public @Nullable String saveBuffer(@Nullable String path) {
        // FX thread: the buffer and its file. MCP thread: whether that file may be written (it resolves links on
        // disk: MCP review 2026-11-29, finding 24). FX thread: start the save, while the buffer still has that file.
        // The write itself runs on the save executor, so its outcome is awaited here, on the MCP worker — "accepted
        // for writing" is not "saved".
        record ToSave(
                @Nullable EditorBuffer buffer,
                @Nullable Path file,
                @Nullable Path configDir,
                String refusal) {}
        CompletableFuture<Boolean> written = null;
        for (int tries = EDIT_TRIES; tries > 0 && written == null; tries--) {
            ToSave target = mcpOnFx(() -> {
                EditorBuffer b = path == null ? host.activeBuffer() : openBufferForPath(path);
                if (b == null) {
                    return new ToSave(
                            null, null, null, path == null ? "No active buffer." : "No open buffer for: " + path);
                }
                if (b.getPath() == null) {
                    // save() would open a Save-As dialog — never pop UI from an agent call.
                    return new ToSave(
                            null, null, null, "Untitled buffer has no file path; Save As must be done in the editor.");
                }
                return new ToSave(b, b.getPath(), host.configDirectory(), "");
            });
            EditorBuffer b = target.buffer();
            if (b == null) {
                return target.refusal();
            }
            String protectedFile = McpAccess.writeRefusal(target.configDir(), target.file());
            if (protectedFile != null) {
                return protectedFile; // also for text the user typed there: theirs to save, not the client's
            }
            written = mcpOnFx(() -> b.isDisposed() || !Objects.equals(b.getPath(), target.file())
                    ? null // closed, or saved under another name, since: asked again
                    : host.fileWorkflows().saveReportingOutcome(b));
        }
        if (written == null) {
            return "The buffer's file kept changing while it was saved; check list_open_files and retry.";
        }
        try {
            return Boolean.TRUE.equals(written.get(SAVE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS))
                    ? null
                    : "Not saved: the buffer is still unsaved and the file on disk was not updated (the file"
                            + " changed on disk, is not writable without elevation, or the write failed).";
        } catch (TimeoutException pending) {
            return "The save has not finished after " + (SAVE_TIMEOUT_MILLIS / 1000) + " s (the editor may be"
                    + " waiting for the user to resolve a conflict). Its outcome is unknown: check 'dirty' in"
                    + " list_open_files before relying on the file.";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Interrupted while waiting for the save; its outcome is unknown.";
        } catch (ExecutionException e) {
            return "Not saved: " + e.getCause();
        }
    }

    @Override
    public Selection getSelection() {
        return mcpOnFx(() -> {
            EditorBuffer b = host.activeBuffer();
            return b == null ? null : selectionOf(b);
        });
    }

    /**
     * {@code b}'s caret and selection, 1-based. FX thread. An encrypted buffer's selected text is never given
     * (ADR 0017): {@code get_selection}, the {@code explain_selection} prompt and the Claude Code connection's
     * {@code selection_changed} all come here (MCP review 2026-11-29, finding 8).
     */
    static Selection selectionOf(EditorBuffer b) {
        {
            CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
            var fwd = TwoDimensional.Bias.Forward;
            var sel = area.getSelection();
            var sp = area.offsetToPosition(sel.getStart(), fwd);
            var ep = area.offsetToPosition(sel.getEnd(), fwd);
            return new Selection(
                    b.getPath() == null ? null : b.getPath().toString(),
                    b.getTitle(),
                    area.getCurrentParagraph() + 1,
                    area.getCaretColumn() + 1,
                    sp.getMajor() + 1,
                    sp.getMinor() + 1,
                    ep.getMajor() + 1,
                    ep.getMinor() + 1,
                    b.encryption().isEncrypted() ? "" : area.getSelectedText());
        }
    }

    @Override
    public List<Symbol> documentSymbols(@Nullable String path) {
        CompletableFuture<List<SymbolNode>> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            Path target = path != null
                    ? Path.of(path)
                    : (host.activeBuffer() == null ? null : host.activeBuffer().getPath());
            if (target == null
                    || !host.lspEnabled()
                    || !host.lspManager().isManaged(target)
                    || !host.lspManager().supportsDocumentSymbols(target)) {
                fut.complete(List.of());
                return;
            }
            host.lspManager().documentSymbols(target, fut::complete);
        });
        try {
            return mapMcpSymbols(fut.get(10, TimeUnit.SECONDS));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Maps the LSP outline to the bridge's neutral records, shifting lines to 1-based. */
    static List<Symbol> mapMcpSymbols(List<SymbolNode> in) {
        List<Symbol> out = new ArrayList<>(in.size());
        for (SymbolNode n : in) {
            out.add(new Symbol(
                    n.name(), n.detail(), n.kind(), n.line() + 1, n.endLine() + 1, mapMcpSymbols(n.children())));
        }
        return out;
    }

    @Override
    public GitState gitStatus() {
        return gitStatus(null);
    }

    /** The status of the repository that holds {@code root}, else of the window's context (its active file's). */
    @Override
    public GitState gitStatus(@Nullable String root) {
        CompletableFuture<GitService.RepoState> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            Path context = !host.git().isEnabled()
                    ? null
                    : root != null ? Path.of(root) : host.git().contextPath();
            if (context == null) {
                fut.complete(GitService.RepoState.NONE);
                return;
            }
            host.git().service().status(context, fut::complete);
        });
        GitService.RepoState state;
        try {
            state = fut.get(15, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        Path repo = state.root(); // set for a repo
        if (!state.isRepo() || repo == null) {
            return new GitState(false, null, null, null, 0, 0, List.of());
        }
        GitStatus st = state.status();
        List<GitFileState> files = new ArrayList<>();
        for (GitStatus.FileEntry f : st.files()) {
            files.add(
                    new GitFileState(f.path(), String.valueOf(f.index()), String.valueOf(f.worktree()), f.origPath()));
        }
        return new GitState(true, repo.toString(), st.branch(), st.upstream(), st.ahead(), st.behind(), files);
    }

    @Override
    public List<TabInfo> listTabs() {
        return mcpOnFx(() -> {
            Tab active = host.editorArea().selectedTab();
            List<TabInfo> out = new ArrayList<>();
            for (Tab tab : host.editorArea().tabs()) {
                Path p = host.tabPath(tab);
                out.add(new TabInfo(
                        tabType(tab),
                        host.navigation().bufferTitle(tab),
                        p == null ? null : p.toString(),
                        tab == active));
            }
            return out;
        });
    }

    @Override
    public List<TodoItem> todoScan() {
        return todoScan(null);
    }

    /** Scans {@code root}, a folder of this window's project, instead of the whole project when given. */
    @Override
    public List<TodoItem> todoScan(@Nullable String root) {
        Path folder = folderOfProject(root);
        CompletableFuture<TodoService.Outcome> fut = new CompletableFuture<>();
        Platform.runLater(() -> host.todoCoordinator().scanForMcp(folder, fut::complete));
        TodoService.Outcome outcome;
        try {
            outcome = fut.get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        List<TodoItem> out = new ArrayList<>();
        for (TodoService.FileTodos ft : outcome.files()) {
            String file = ft.file().toString();
            for (TodoMatch m : ft.matches()) {
                TodoComment c = m.parsed();
                out.add(new TodoItem(
                        file,
                        m.line(), // a TodoMatch is 1-based already, unlike an LSP position
                        m.col(),
                        c == null ? m.patternName() : c.keyword(),
                        c == null ? null : c.tag(),
                        c == null ? null : c.priority(),
                        m.lineText()));
            }
        }
        return out;
    }

    /** The MCP {@code type} label for a tab: {@code editor}/{@code image}/{@code hex}/{@code diff}/
     *  {@code merge}/{@code welcome}/{@code other}. */
    String tabType(Tab tab) {
        if (host.bufferOf(tab) != null || RestorePlaceholder.of(tab) != null) {
            return "editor"; // a restored tab not built yet is an editor tab whose text is on disk
        }
        if (host.imagePaneOf(tab) != null) {
            return "image";
        }
        if (host.pdfPaneOf(tab) != null) {
            return "pdf";
        }
        if (host.hexPaneOf(tab) != null) {
            return "hex";
        }
        Object data = tab == null ? null : tab.getUserData();
        if (data instanceof DiffViewerPane) {
            return "diff";
        }
        if (data instanceof MergeViewerPane) {
            return "merge";
        }
        if (data instanceof WelcomePane) {
            return "welcome";
        }
        if (data instanceof DoctorPane) {
            return "doctor";
        }
        return "other";
    }

    /** Whether a tab of this window — an editor or a viewer — shows {@code file}. FX thread. */
    boolean shows(Path file) {
        return tabShowing(file);
    }

    /** The buffers {@link #openForLanguageServer} opened in background tabs, to close at the end of a turn. */
    private final java.util.Set<EditorBuffer> openedForLanguageServer =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public @Nullable String openForLanguageServer(String path) {
        Path file = Path.of(path);
        record Scope(@Nullable Path root, boolean alreadyOpen) {}
        Scope scope = mcpOnFx(() -> new Scope(host.projectRoot(), tabShowing(file)));
        String refusal = McpAccess.openRefusal(scope.root(), file, scope.alreadyOpen());
        if (refusal != null) {
            return refusal;
        }
        if (!Files.isRegularFile(file)) {
            return "No such file: " + path;
        }
        return mcpOnFx(() -> {
            EditorBuffer b = openBufferForPath(path);
            if (b == null) {
                b = host.openBackgroundBuffer(file);
                if (b == null) {
                    return "Could not open: " + path;
                }
                openedForLanguageServer.add(b);
            }
            if (b.encryption().isEncrypted()) {
                return ENCRYPTED;
            }
            host.lspCoordinator().syncShared(b); // a background tab's server start is deferred: start it now
            return null;
        });
    }

    @Override
    public long diagnosticsVersion(String path) {
        return host.lspCoordinator().diagnosticsVersion(Path.of(path));
    }

    @Override
    public String renameSymbol(String path, int line, int column, String newName) {
        // The native agent's rename_symbol: the MCP tool's plan, applied at once (its approval is the harness's own).
        return applyChange(planRename(path, line, column, newName), null, "");
    }

    // --- structure and refactoring (docs/mcp-refactor-tools.md) ------------------------------------------------------

    /** The language server's path of an open file (the active buffer when null), synced; else why not, thrown. */
    private Path servedFile(@Nullable String path) {
        if (path != null) {
            String refusal = openForLanguageServer(path); // a file of the project no tab shows opens in the background
            if (refusal != null) {
                throw new IllegalStateException(refusal);
            }
        }
        Readable r = mcpOnFx(() -> readable(path, true));
        if (r.refusal() != null) {
            throw new IllegalStateException(r.refusal());
        }
        return Objects.requireNonNull(r.lspPath());
    }

    @Override
    public List<Location> implementations(@Nullable String path, int line, int column, boolean typeDefinition) {
        return McpCodeCalls.implementations(host.lspManager(), servedFile(path), line, column, typeDefinition);
    }

    @Override
    public List<HierarchyItem> hierarchy(
            @Nullable String path, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
        return McpCodeCalls.hierarchy(host.lspManager(), servedFile(path), line, column, calls, up, depth, cap);
    }

    @Override
    public List<CodeActionInfo> codeActions(
            @Nullable String path,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable List<String> kinds) {
        return McpCodeCalls.codeActions(
                host.lspManager(), servedFile(path), startLine, startColumn, endLine, endColumn, kinds);
    }

    /**
     * The window's handle of a planned change: a workspace edit (a rename, a code action's edit), a code action to
     * apply as resolved, or a formatting of one buffer from the text it was asked for.
     */
    private record WindowPlan(
            Path lspPath,
            com.editora.lsp.WorkspaceEditMapper.@Nullable Mapped mapped,
            LspManager.@Nullable CodeActionItem action,
            @Nullable EditorBuffer buffer,
            @Nullable String snapshot,
            List<com.editora.text.LspTextEdit> formatEdits) {}

    /** A file's text now: its open buffer's, else the disk's; null when neither can be read. */
    private @Nullable String currentText(Path file) {
        String open = mcpOnFx(() -> {
            EditorBuffer b = openBufferForPath(file.toString());
            return b == null ? null : b.getContent();
        });
        return open != null ? open : McpCodeCalls.diskText(file);
    }

    @Override
    public PlannedChange planRename(@Nullable String path, int line, int column, String newName) {
        Path lsp = servedFile(path);
        CompletableFuture<com.editora.lsp.WorkspaceEditMapper.Mapped> preview = new CompletableFuture<>();
        mcpOnFx(() -> {
            host.lspManager().previewRename(lsp, line - 1, Math.max(0, column - 1), newName, (mapped, why) -> {
                if (mapped == null) {
                    preview.completeExceptionally(new IllegalStateException(
                            why == null || why.isBlank() ? "The language server cannot rename there." : why));
                } else {
                    preview.complete(mapped);
                }
            });
            return null;
        });
        com.editora.lsp.WorkspaceEditMapper.Mapped mapped = await(preview, "the rename");
        if (mapped.edits().isEmpty() && mapped.renames().isEmpty()) {
            throw new IllegalStateException("The language server found nothing to rename there.");
        }
        return new PlannedChange(
                "Rename to " + newName,
                lsp.toString(),
                McpCodeCalls.files(mapped, this::currentText),
                McpCodeCalls.movesFiles(mapped),
                null,
                new WindowPlan(lsp, mapped, null, null, null, List.of()));
    }

    @Override
    public PlannedChange planFormat(@Nullable String path, int startLine, int endLine) {
        Path lsp = servedFile(path);
        record Formatting(EditorBuffer buffer, String text, com.editora.lsp.FormattingIndent indent) {}
        Formatting f = mcpOnFx(() -> {
            EditorBuffer b = path == null ? host.activeBuffer() : openBufferForPath(path);
            if (b == null) {
                throw new IllegalStateException("No open buffer for: " + path);
            }
            return new Formatting(b, b.getContent(), host.lspCoordinator().formatRequestIndent(b));
        });
        List<com.editora.text.LspTextEdit> edits =
                McpCodeCalls.formatEdits(host.lspManager(), lsp, f.indent(), f.text(), startLine, endLine);
        int unplaceable = mcpOnFx(() -> f.buffer().unplaceableLspEdits(edits));
        if (unplaceable > 0) {
            throw new IllegalStateException("The language server's formatting does not fit the file (" + unplaceable
                    + " edits out of range); nothing was changed.");
        }
        Path shown = f.buffer().getPath() == null ? lsp : f.buffer().getPath();
        return new PlannedChange(
                "Format " + shown.getFileName(),
                lsp.toString(),
                McpCodeCalls.formatted(shown, f.text(), edits),
                false,
                null,
                new WindowPlan(lsp, null, null, f.buffer(), f.text(), edits));
    }

    @Override
    public PlannedChange planCodeAction(@Nullable String path, Object handle) {
        if (!(handle instanceof LspManager.CodeActionItem item)) {
            throw new IllegalStateException("That code action was not listed by this window.");
        }
        Path lsp = servedFile(path);
        McpCodeCalls.Resolved r = McpCodeCalls.resolve(host.lspManager(), lsp, item);
        com.editora.lsp.WorkspaceEditMapper.Mapped mapped = r.mapped();
        return new PlannedChange(
                item.title(),
                lsp.toString(),
                mapped == null ? List.of() : McpCodeCalls.files(mapped, this::currentText),
                mapped != null && McpCodeCalls.movesFiles(mapped),
                r.command(),
                new WindowPlan(lsp, mapped, r.item(), null, null, List.of()));
    }

    @Override
    public String applyChange(PlannedChange change, @Nullable List<String> kept, String agent) {
        if (!(change.handle() instanceof WindowPlan plan)) {
            throw new IllegalStateException("That change was not planned in this window.");
        }
        EditorBuffer formatBuffer = plan.buffer();
        if (formatBuffer != null) {
            String error = mcpOnFx(() -> {
                if (!formatBuffer.getContent().equals(plan.snapshot())) {
                    return "The file changed since it was formatted; nothing was applied. Format it again.";
                }
                formatBuffer.applyLspEdits(plan.formatEdits());
                return null;
            });
            if (error != null) {
                throw new IllegalStateException(error);
            }
            return change.what() + ": " + plan.formatEdits().size() + " edits. Undo reverts it.";
        }
        boolean partial = kept != null && kept.size() < change.files().size();
        LspManager.CodeActionItem action = plan.action();
        CompletableFuture<Boolean> applied = new CompletableFuture<>();
        if (action != null && !partial) {
            mcpOnFx(() -> {
                host.lspManager().applyCodeAction(plan.lspPath(), action, applied::complete);
                return null;
            });
        } else {
            com.editora.lsp.WorkspaceEditMapper.Mapped mapped = plan.mapped();
            if (mapped == null || (partial && change.command() != null)) {
                throw new IllegalStateException("This code action also runs a command on the language server: apply"
                        + " all of its files or none.");
            }
            com.editora.lsp.WorkspaceEditMapper.Mapped kept2 = McpCodeCalls.keep(mapped, kept);
            mcpOnFx(() -> {
                host.lspCoordinator().applyWorkspaceEditsAsync(kept2, applied::complete);
                return null;
            });
        }
        if (!Boolean.TRUE.equals(await(applied, "the change to apply"))) {
            String why = action == null ? null : mcpOnFx(() -> host.lspManager().lastCodeActionFailure());
            throw new IllegalStateException("The change was not applied"
                    + (why == null ? " (a file changed since it was planned, or could not be written)." : ": " + why));
        }
        return McpCodeCalls.summary(change, kept) + " Undo Last Refactoring reverts it.";
    }

    @Override
    public ChangeReview reviewChange(PlannedChange change, @Nullable String why, String agent) {
        OverlayHost overlay = host.overlayHost();
        if (overlay == null) {
            return new ChangeReview("refused", null, "This window has nowhere to show the change.");
        }
        CompletableFuture<ChangeReview> answer = new CompletableFuture<>();
        String command = change.command();
        mcpOnFx(() -> {
            List<MultiSelectPicker.Item<String>> rows = new ArrayList<>();
            for (ChangedFile f : change.files()) {
                rows.add(new MultiSelectPicker.Item<>(changeRow(f), true, f.path()));
            }
            if (command != null) {
                rows.add(new MultiSelectPicker.Item<>(
                        com.editora.i18n.Messages.tr("mcp.change.runsCommand", command), true, RUNS_COMMAND));
            }
            String what = agent + ": " + change.what() + (why == null || why.isBlank() ? "" : " (" + why.strip() + ")");
            MultiSelectPicker.show(
                    overlay,
                    com.editora.i18n.Messages.tr(
                            "lsp.refactor.previewTitle",
                            what,
                            change.edits(),
                            change.files().size()),
                    rows,
                    com.editora.i18n.Messages.tr("picker.hint.apply"),
                    chosen -> answer.complete(McpCodeCalls.reviewed(change, chosen, RUNS_COMMAND)),
                    () -> answer.complete(new ChangeReview("rejected", null, "")));
            return null;
        });
        try {
            return answer.get(McpBridge.inTask() ? reviewWaitMillis : proposalWaitMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return new ChangeReview("timeout", null, "The user did not answer in time; nothing was changed.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ChangeReview("closed", null, "");
        } catch (ExecutionException e) {
            return new ChangeReview("refused", null, String.valueOf(e.getCause()));
        }
    }

    /** The row of the change list that stands for the server command a code action runs. */
    static final String RUNS_COMMAND = "\u0000command";

    /** One file's row in the change list: its path, then what happens to it, as the rename preview words it. */
    private String changeRow(ChangedFile f) {
        Path file = Path.of(f.path());
        Path root = host.projectRoot();
        String label = root != null && file.startsWith(root) && !file.equals(root)
                ? root.relativize(file).toString()
                : f.path();
        if (f.edits() > 0) {
            label += "  ·  " + com.editora.i18n.Messages.tr("lsp.rename.editCount", f.edits());
        }
        if (f.movesTo() != null) {
            label += "  ·  " + com.editora.i18n.Messages.tr("lsp.rename.movesTo", f.movesTo());
        }
        if ("replaced".equals(f.loss())) {
            label += "  ·  " + com.editora.i18n.Messages.tr("lsp.rename.overwrites");
        } else if ("deleted".equals(f.loss())) {
            label += "  ·  " + com.editora.i18n.Messages.tr("lsp.rename.deletesFile");
        } else if ("folder deleted".equals(f.loss())) {
            label += "  ·  " + com.editora.i18n.Messages.tr("lsp.rename.deletesFolder");
        }
        return label;
    }

    @Override
    public void releaseLanguageServerFiles() {
        if (openedForLanguageServer.isEmpty()) {
            return;
        }
        List<EditorBuffer> opened = List.copyOf(openedForLanguageServer);
        openedForLanguageServer.clear();
        mcpOnFx(() -> {
            for (EditorBuffer b : opened) {
                if (!b.isDirty() && b != host.activeBuffer()) {
                    host.closeBackgroundBuffer(b); // the user may have opened it meanwhile: then it is theirs
                }
            }
            return null;
        });
    }

    private boolean tabShowing(Path file) {
        Path key = host.canonicalPath(file);
        for (Tab tab : host.editorArea().tabs()) {
            Path shown = host.tabPath(tab);
            if (shown != null && PathKeys.samePath(host.canonicalPath(shown), key)) {
                return true;
            }
        }
        return false;
    }

    /** Finds the open buffer whose file matches {@code path} (by canonical path), or null. */
    @Nullable
    EditorBuffer openBufferForPath(String path) {
        Path key = host.canonicalPath(Path.of(path));
        for (Tab tab : host.editorArea().tabs()) {
            Path shown = host.tabPath(tab);
            if (shown != null
                    && PathKeys.samePath(host.canonicalPath(shown), key)
                    && (host.bufferOf(tab) != null || RestorePlaceholder.of(tab) != null)) {
                return host.ensureBuffer(tab); // a restored tab not built yet: the caller asked for its buffer
            }
        }
        return null;
    }

    // --- review comments --------------------------------------------------------------------------
    // The window's repository is the one its Git follows (the active file's, or the project's). Paths are made
    // canonical, and files read, here on the MCP worker; only the threads and the open buffers are read on FX.

    /**
     * The review place of {@code file}: its path in the Git repository that holds it, whichever repository the
     * window's Git follows. For no file, the window's repository alone.
     */
    private ReviewCoordinator.Place reviewPlace(@Nullable Path file) {
        record Git(boolean on, @Nullable Path root) {}
        Git git = mcpOnFx(() -> new Git(host.git().isEnabled(), host.git().repoRoot()));
        // A local file's own repository; else (a remote file, or none found) the one the window's Git follows.
        Path own = git.on() && file != null ? repositoryOf(file) : null;
        Path root = own != null ? own : git.on() ? git.root() : null;
        if (root == null) {
            throw new IllegalStateException(
                    file == null
                            ? "The window has no Git repository: review comments are kept per repository."
                            : "Not a file of a Git repository: review comments are kept per repository: " + file);
        }
        return loadedPlace(root, file);
    }

    /** The whole repository that holds {@code folder} (a folder or file in it), for its threads; loaded if need be. */
    private ReviewCoordinator.Place repositoryPlace(Path folder) {
        Path root = mcpOnFx(() -> host.git().isEnabled()) ? repositoryOf(folder) : null;
        if (root == null) {
            throw new IllegalStateException(
                    "Not in a Git repository: review comments are kept per repository: " + folder);
        }
        return loadedPlace(root, null);
    }

    /** {@code root}'s place ({@code file}'s within it when given), its threads read from disk the first time. */
    private ReviewCoordinator.Place loadedPlace(Path root, @Nullable Path file) {
        String rel = "";
        if (file != null) {
            String r = ReviewKeys.relativePath(root, file);
            if (r == null) {
                throw new IllegalStateException("Not a file of the repository " + root + ": " + file);
            }
            rel = r;
        }
        ReviewCoordinator.Place place = new ReviewCoordinator.Place(root, ReviewKeys.repoKey(root), rel);
        ReviewCoordinator reviews = host.reviewCoordinator();
        if (!mcpOnFx(() -> reviews.isLoaded(place))) {
            List<ReviewThread> read = ProjectReviewFile.read(root);
            mcpOnFx(() -> {
                reviews.loaded(place, read);
                return null;
            });
        }
        return place;
    }

    /**
     * {@code root} as a folder to search or scan: null when not given; refused unless it is this window's project
     * folder or inside it, so a client's root never widens what the window would search anyway. A file names its
     * folder. MCP worker: reads the disk.
     */
    private @Nullable Path folderOfProject(@Nullable String root) {
        if (root == null) {
            return null;
        }
        Path folder = Path.of(root).toAbsolutePath().normalize();
        if (!Files.isDirectory(folder) && folder.getParent() != null) {
            folder = folder.getParent();
        }
        Path project = mcpOnFx(host::projectRoot);
        if (!com.editora.io.PathContainment.isWithin(project, folder)) {
            throw new IllegalStateException("Refused: " + root + " is not in this window's project"
                    + (project == null ? "." : " " + project + "."));
        }
        return folder;
    }

    /** The Git repository that holds {@code file}, links resolved (MCP worker: reads the disk); null for none. */
    private static @Nullable Path repositoryOf(Path file) {
        if (!com.editora.vfs.Vfs.isLocal(file)) {
            return null;
        }
        try {
            return McpAccess.nearestRepository(com.editora.io.PathContainment.realOrNearest(
                    file.toAbsolutePath().normalize()));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** {@code file}'s text as the editor has it (an open buffer, unsaved changes included), else as on disk. */
    private @Nullable String reviewText(Path file) {
        record Open(boolean open, @Nullable String text) {}
        Open open = mcpOnFx(() -> {
            EditorBuffer b = openBufferForPath(file.toString());
            if (b == null) {
                return new Open(false, null);
            }
            if (b.encryption().isEncrypted()) {
                throw new IllegalStateException(ENCRYPTED);
            }
            return new Open(true, b.getContent());
        });
        if (open.open()) {
            return open.text();
        }
        try {
            // A regular file of a size an agent is served anyway (AcpFsGuard's cap): a thread's file is named by
            // reviews.json, which a clone or an agent can write (MCP review 2026-11-29, finding 21).
            return Files.isRegularFile(file) && Files.size(file) <= AcpFsGuard.MAX_READ_BYTES
                    ? Files.readString(file)
                    : null;
        } catch (IOException | UncheckedIOException e) {
            return null;
        }
    }

    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all) {
        return listReviews(path, all, null);
    }

    /** A file's threads, else those of the repository that holds {@code root}, else of the window's repository. */
    @Override
    public List<ReviewThreadInfo> listReviews(@Nullable String path, boolean all, @Nullable String root) {
        Path file = path == null ? null : Path.of(path);
        ReviewCoordinator.Place place =
                file != null || root == null ? reviewPlace(file) : repositoryPlace(Path.of(root));
        String only = file == null ? null : place.path();
        List<ReviewThread> threads = mcpOnFx(() -> host.reviewCoordinator().threadsOf(place.repoKey()));
        Map<String, String> texts = new HashMap<>();
        Map<String, Optional<Path>> files = new HashMap<>();
        List<ReviewThreadInfo> out = new ArrayList<>();
        for (ReviewThread t : threads) {
            if ((only != null && !only.equals(t.path())) || (!all && !t.open())) {
                continue;
            }
            // A thread whose path leaves the repository (absolute, "..", or a link out of it) is skipped: its file
            // is neither read nor told about, "outdated" included (MCP review 2026-11-29, finding 21).
            Path abs = files.computeIfAbsent(
                            t.path(), k -> Optional.ofNullable(ReviewKeys.resolveWithin(place.root(), k)))
                    .orElse(null);
            if (abs == null) {
                continue;
            }
            String text = texts.computeIfAbsent(t.path(), k -> {
                String read = reviewText(abs);
                return read == null ? "" : read;
            });
            var at = ReviewAnchors.locate(t, text);
            List<ReviewCommentInfo> comments = new ArrayList<>();
            for (ReviewComment c : t.comments()) {
                comments.add(new ReviewCommentInfo(
                        c.id(),
                        c.author().kind().name().toLowerCase(Locale.ROOT),
                        c.author().name(),
                        c.body(),
                        c.suggestion(),
                        c.createdAt()));
            }
            out.add(new ReviewThreadInfo(
                    t.id(),
                    abs.toString(),
                    at.startLine() + 1,
                    at.endLine() + 1,
                    at.outdated(),
                    t.state().name().toLowerCase(Locale.ROOT),
                    t.stateNote(),
                    t.severity() == null ? null : t.severity().name().toLowerCase(Locale.ROOT),
                    t.category(),
                    comments));
        }
        return out;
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
        record Scope(@Nullable Path root, boolean alreadyOpen) {}
        Scope scope = mcpOnFx(() -> new Scope(host.projectRoot(), tabShowing(file)));
        String refusal = McpAccess.openRefusal(scope.root(), file, scope.alreadyOpen());
        if (refusal != null) {
            return new ReviewAdded(null, refusal, 0, 0);
        }
        ReviewThread.Severity level = null;
        if (severity != null) {
            try {
                level = ReviewThread.Severity.valueOf(severity.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return new ReviewAdded(null, "severity must be one of blocker, important, minor, nit.", 0, 0);
            }
        }
        ReviewCoordinator.Place place = reviewPlace(file);
        String text = reviewText(file);
        if (text == null) {
            return new ReviewAdded(null, "Cannot read " + path, 0, 0);
        }
        int lines = text.split("\n", -1).length;
        int last = endLine <= 0 ? startLine : endLine;
        if (startLine < 1 || last < startLine || last > lines) {
            return new ReviewAdded(
                    null, "Lines " + startLine + "-" + last + " are not in the file (it has " + lines + ").", 0, 0);
        }
        TextAnchor anchor = ReviewAnchors.capture(text, startLine - 1, last - 1);
        ReviewThread.Severity sev = level;
        if (sev != null) {
            String dismissed = mcpOnFx(() -> host.reviewCoordinator().dismissedOn(place, anchor));
            if (dismissed != null) {
                return new ReviewAdded(null, dismissed, 0, 0);
            }
        }
        String id = mcpOnFx(
                () -> host.reviewCoordinator().agentStart(place, anchor, body, suggestion, sev, category, agent));
        return new ReviewAdded(id, null, startLine, last);
    }

    @Override
    public @Nullable String replyReview(String threadId, String body, @Nullable String suggestion, String agent) {
        ReviewCoordinator.Place place = reviewPlace(null);
        return mcpOnFx(() -> host.reviewCoordinator().agentReply(place, threadId, body, suggestion, agent));
    }

    @Override
    public @Nullable String resolveReview(String threadId, String note, String agent) {
        ReviewCoordinator.Place place = reviewPlace(null);
        return mcpOnFx(() -> host.reviewCoordinator().agentResolve(place, threadId, note, agent));
    }
}
