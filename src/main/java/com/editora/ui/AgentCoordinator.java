package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.base.PathDisplay;
import com.editora.config.AgentSessionHistory;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.git.RelativeTime;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.io.PathKeys;
import com.editora.perf.OffFx;
import com.editora.process.ProcessRunner;
import com.editora.review.AgentPromptBlocks;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Owns the embedded AI-agent feature (an <a href="https://agentclientprotocol.com">ACP</a> agent such as
 * Claude Code driven over stdio — the {@code CoordinatorHost} feature-coordinator pattern): the
 * {@link AcpClient} lifecycle (spawn on first prompt, one session per window), the {@link AgentPanel}
 * chat tool window, the {@code session/update} → transcript routing, the agent's fs bridge (reads serve
 * an open buffer's <em>live</em> text; writes to a buffer open in any window are an <em>undoable</em>
 * whole-document edit that is refused when the text changed since the agent read it; a file with no buffer
 * is snapshotted to Local History and rewritten in its own encoding), and the
 * {@code session/request_permission} dialog.
 * {@code MainController} keeps the {@code ToolWindow} registration + the {@code agent.*} command
 * registrations and delegates the logic here.
 */
final class AgentCoordinator implements AcpClient.Host {

    /** The default agent command — Claude Code's ACP adapter (npm: {@code @agentclientprotocol/claude-agent-acp}). */
    static final String DEFAULT_COMMAND = "claude-agent-acp";

    /** The agent-specific window services beyond {@link CoordinatorHost}. */
    interface Ops {
        /** This window's project root, or null (no project). */
        @Nullable
        Path projectRoot();

        /**
         * Whether an agent may start in project folder {@code root}: it is trusted, or the user trusts it now (asked
         * on the FX thread). An agent may load the folder's own settings as it starts (Claude Code runs the hooks
         * of its {@code .claude/settings.json}), which is what folder trust is for (MCP review 2026-11-29,
         * finding 12).
         */
        boolean trustForAgent(Path root);

        /** The open buffer in <em>this window</em> whose file matches {@code path} (canonical), or null. */
        @Nullable
        EditorBuffer bufferForPath(String path);

        /**
         * The buffer another window has open for {@code file}, or null. An agent write must go through it: a
         * write to disk underneath a buffer — dirty or not — leaves that window holding text the file no
         * longer has. FX-thread only.
         */
        default @Nullable EditorBuffer bufferInAnotherWindow(Path file) {
            return null;
        }

        /**
         * Records {@code content} — the text of {@code file} about to be replaced — in Local File History and
         * reports once it is durable ({@code true} also when the feature is off: there is then nothing to
         * wait for). FX-thread only.
         */
        default void recordHistory(Path file, @Nullable String content, Consumer<Boolean> completion) {
            completion.accept(true);
        }

        /** The {@code .editorconfig} charset the editor would read {@code file} with, or null. Any thread. */
        default @Nullable String editorConfigCharset(Path file) {
            return null;
        }

        /** Takes this file's place in the app-wide document-write order; null = no shared sequencer (tests). */
        default DocumentWriteSequencer.@Nullable Ticket beginDocumentWrite(Path file) {
            return null;
        }

        /** Toggles the AI Agent tool window. */
        void toggleToolWindow();

        /**
         * Editora's own MCP tools for the agent: {@code editora mcp}, run by the agent, while the MCP server is on
         * and the {@code agentEditoraTools} setting is; none otherwise.
         */
        default List<AcpJson.McpServer> editoraTools() {
            return List.of();
        }

        /**
         * The user's standing instructions for an agent working in a folder (docs/ade-harness-wants.md, H2), read when
         * its session opens or resumes: called off the FX thread with the session's folder, it answers the text or
         * null. Asked for on the FX thread. None by default (the IDE window's panel).
         */
        default java.util.function.Function<java.nio.file.Path, @org.jspecify.annotations.Nullable String>
                standingInstructions() {
            return folder -> null;
        }

        /**
         * The chat's turn checkpoints (docs/ade-harness-wants.md, H4): its repository snapshotted as each turn starts
         * and ends, for Rewind and the Diff pane. None by default (the IDE window's panel). FX thread.
         */
        default @org.jspecify.annotations.Nullable AdeTurnCheckpoints turnCheckpoints() {
            return null;
        }

        /**
         * More folders the agent works in beside {@link #projectRoot} (absolute; an ADE session's extra folders, G16),
         * each trusted: sent as the session's {@code additionalDirectories}. None by default. FX thread.
         */
        default List<String> extraFolders() {
            return List.of();
        }

        /**
         * What the Editora Agent's chat may do with side sessions (docs/ade-side-sessions.md, S4): an ADE chat's, the
         * service its other agents reach over MCP through {@link #editoraTools}; null (the AI Agent panel, D11): the
         * agent offers no session tools. FX thread, as the agent starts.
         */
        default com.editora.mcp.McpChats.@Nullable Sessions sideSessions() {
            return null;
        }

        /**
         * The window as MCP sees it, for the Editora Agent's editor state (active file, caret, selection, open files,
         * debugger); null for a host without a window (a test's), which then sends no editor state.
         */
        default com.editora.mcp.@Nullable McpBridge editorBridge() {
            return null;
        }

        /**
         * Whether the chat works in its session's own Git worktree, made for it (docs/ade-acp-v2.md §2, layer 4, decision
         * D4): then a file changed with nothing announced is the agent's. Never for an IDE window's panel, whose folder
         * is yours. FX thread.
         */
        default boolean ownWorktree() {
            return false;
        }

        /** Where the window keeps what agents changed, turn by turn; null for a host without one (a test's). */
        default @Nullable AgentChangeSets agentChanges() {
            return null;
        }

        /** Opens the AI Agent tool window (optionally focusing the prompt input). */
        void openToolWindow(boolean focus);

        /** Closes (undocks) the AI Agent tool window — used when popping the panel out into its own window. */
        void closeToolWindow();

        /**
         * Whether the AI Agent tool window floats in the tool-window manager's own stage (View: Float Tool Window,
         * or restored floating) rather than in this coordinator's detached window.
         */
        default boolean toolWindowFloating() {
            return false;
        }

        /** Puts the AI Agent tool window back on its side from the tool-window manager's floating stage. */
        default void dockToolWindow() {}

        /**
         * Opens the AI Agent tool window docked on its side, whatever presentation it was last left in: the redock
         * from the detached window, which a remembered "floating" must not send straight back out.
         */
        default void openToolWindowDocked(boolean focus) {
            openToolWindow(focus);
        }

        /** Shows/hides the AI Agent stripe button (hidden while the panel is detached into its own window). */
        void setToolWindowAvailable(boolean available);

        /**
         * Turns the AI Agent tool window on (its Settings → Tool Windows "Show" choice), for the moment the
         * user enables the AI Agent — otherwise the stripe button stays off and the window is only reachable
         * from the command. A transient availability change never does this: it must not clobber the user's
         * own hide choice.
         */
        default void showToolWindow() {}

        /** Refreshes the Project tree after the agent wrote a file the editor doesn't have open. */
        void refreshProjectTree();

        /** Opens {@code target} as a new, unfocused background tab (creating the {@link EditorBuffer} and
         *  loading its just-written content) — so a brand-new file the agent created is immediately
         *  visible, without stealing focus from the chat. FX-thread only; the file is read off it, so the
         *  tab appears once the read lands. */
        void openBackgroundBuffer(Path target);

        /**
         * Reloads the open buffer of {@code file} (in any window) from disk when it has no unsaved text, after an
         * agent that writes the disk itself changed it, instead of leaving it to the external-change check. FX thread.
         */
        default void reloadUnmodified(Path file) {}

        /** Opens (and focuses) {@code file} as a normal tab — already-open switches to it. FX-thread only. */
        void openPath(Path file);

        /** Opens what an agent changed in {@code file} since you last reviewed it, in the diff viewer. FX thread. */
        default void reviewFile(Path file) {}

        /** Opens what {@code turn} changed, before the turn against now, in one review tab. FX-thread only. */
        default void reviewTurn(AgentChangeSets.Turn turn) {}

        /** Keeps every change {@code turn} made: what you have reviewed takes its files as they are now. FX thread. */
        default void keepTurn(AgentChangeSets.Turn turn) {}

        /** Saves the open files {@code turn} changed (their edits stay unsaved until then). FX thread. */
        default void saveTurn(AgentChangeSets.Turn turn) {}

        /** Puts back what {@code turn} changed, after asking. FX-thread only. */
        default void revertTurn(AgentChangeSets.Turn turn) {}

        /** Opens Settings on the AI Agent page. FX thread. */
        default void openAgentSettings() {}

        /** Shows what the agent is doing on the status bar (null hides it); {@code needsYou}: it waits for an answer. */
        default void agentActivity(@Nullable String text, boolean needsYou) {}

        /** Opens {@code code} in a new unsaved tab named for its fence's {@code language}. FX thread. */
        default void openCodeTab(String code, String language) {}

        /** The project index as it is now, to search for the @ list off the FX thread; null without one. FX thread. */
        default IndexCoordinator.@Nullable Corpus searchCorpus() {
            return null;
        }

        /** Opens {@code file} with the caret on 0-based {@code line}. FX-thread only. */
        default void openPathAt(Path file, int line) {
            openPath(file);
        }

        /** Records a prompt in {@code sessionId} in the persisted resume history (title + agentId set once
         *  from {@code candidateLabel}/{@code agentId}; position/timestamp bumped on every call). FX-thread only. */
        void rememberSession(String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId);

        /**
         * The chats to resume, most-recently-used first: the Chats list, the resume picker and {@code --resume} read
         * it. In an IDE window, the session catalog's chats that are not archived (docs/ade-sessions.md).
         */
        ObservableList<AgentSessionHistory.Entry> sessionHistory();

        /** The work trees of the repository at {@code root} ({@code git worktree list}), on the FX thread. */
        default void worktrees(Path root, Consumer<List<com.editora.git.GitWorktrees.Worktree>> found) {
            found.accept(List.of());
        }

        /**
         * Adds a worktree at {@code place} (a new branch from the one checked out at {@code root}), opens it in a
         * window of its own in the agent layout and sends {@code task} there as the first prompt. A Git failure is
         * said where Git's are. FX thread.
         */
        default void startWorktreeChat(Path root, AgentWorktrees.Place place, String task) {}

        /** Opens the worktree at {@code folder} in its window (or brings it forward) and reopens its last chat. */
        default void openWorktreeChat(Path folder) {}

        /** Opens the ADE window, or brings it forward, on this window's project (the Chats column's "N in ADE"). */
        default void openAde() {}

        /**
         * Hands {@code then}, on the FX thread, how many chats the ADE lists under the project of {@code root}: the
         * catalog's chats not archived, placed as the ADE's sidebar places them (#2255 review, P3). Counted off the FX
         * thread; asked only once the catalog is listed. None by default.
         */
        default void countInAde(Path root, java.util.function.IntConsumer then) {
            then.accept(0);
        }

        /**
         * Hands {@code then}, on the FX thread, the side sessions among the catalog's chats: by agent session id, the
         * title of the chat that started each (docs/ade-side-sessions.md, "The sidebar": the Chats column's second
         * line). Read off the FX thread; none by default.
         */
        default void sideSessionParents(Consumer<java.util.Map<String, String>> then) {
            then.accept(java.util.Map.of());
        }

        /**
         * Moves this window's chat into a new worktree at {@code place} (a new branch from the one checked out at
         * {@code root}): adds the worktree, carries the uncommitted changes over to it (they leave {@code root}),
         * runs {@code moved} (the chat now belongs there), then opens the worktree in its window, which reopens the
         * chat. A Git failure is said where Git's are and stops it before {@code moved}. FX thread.
         */
        default void moveChatToWorktree(Path root, AgentWorktrees.Place place, Runnable moved) {}

        /** How many files open in this window have changes not saved yet. FX thread. */
        default int unsavedFiles() {
            return 0;
        }

        /** How many files open in the window of the project at {@code folder} (if one is open) are not saved. FX. */
        default int unsavedFilesIn(Path folder) {
            return 0;
        }

        /**
         * Hands {@code found} (on the FX thread) the names of the local branches of the repository at {@code root},
         * read off the FX thread; none when Git is off or fails.
         */
        default void localBranches(Path root, java.util.function.Consumer<java.util.Set<String>> found) {
            found.accept(java.util.Set.of());
        }

        /** Commits a worktree chat's changes as {@code message} and merges its branch into the one at {@code root}. */
        default void mergeWorktreeChat(Path root, com.editora.git.GitWorktrees.Worktree tree, String message) {}

        /** Closes the worktree's window (if open) and removes the worktree, asking first. */
        default void removeWorktreeChat(Path root, com.editora.git.GitWorktrees.Worktree tree) {}

        /** The branch checked out in this window's repository ("" when unknown). */
        default String currentBranch() {
            return "";
        }

        /**
         * The worktree folders of the ADE's sessions, as the session catalog records them, normalized: a session's
         * worktree on any branch prefix counts as an agent worktree here (G14). {@code found} gets them on the FX
         * thread; none by default.
         */
        default void sessionWorktrees(java.util.function.Consumer<java.util.Set<Path>> found) {
            found.accept(java.util.Set.of());
        }

        /**
         * Brings forward the place that already runs chat {@code sessionId} live, another window or the ADE, and
         * returns true; false when nothing else runs it. FX thread.
         */
        default boolean showLiveChatElsewhere(String sessionId) {
            return false;
        }

        /** Gives chat {@code sessionId} the title {@code label} in the history. FX thread. */
        default void renameSession(String sessionId, String label) {}

        /** Forgets chat {@code sessionId} from the history. FX thread. */
        default void forgetSession(String sessionId) {}

        /** Hands {@link #sessionHistory()} to {@code then} on the FX thread once it is read (it may be read late). */
        default void withSessionHistory(Consumer<ObservableList<AgentSessionHistory.Entry>> then) {
            then.accept(sessionHistory());
        }
    }

    private final CoordinatorHost host;
    private final Ops ops;
    /** Where agent file writes are always refused — the editor's config directory ({@link #protectDirectory}). */
    private volatile @Nullable Path writeProtectedDir;

    private final AtomicFileWrite.FileOperations documentFiles;
    /** Spawning the agent runs a login-shell PATH probe + process start — keep it off the FX thread. */
    private final ExecutorService lifecycleExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "acp-agent-lifecycle");
        t.setDaemon(true);
        return t;
    });

    private @Nullable AgentPanel panel;
    /** This window's chat: its agent, transcript and file rules. The panel is a view of its transcript. */
    private final AgentSession session;
    /** What this window's chat has shown ({@link AgentSession#transcript}). */
    private final TranscriptModel transcript;
    /** The other chats running in this window, shown elsewhere (the ADE window, M3); ended with it. */
    private final List<AgentSession> others = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Non-null while the chat panel is popped out into its own window; the {@link AgentPanel} node moves
     *  between the docked tool window and this stage's scene (a node lives in one scene only). */
    private @Nullable Stage detachedStage;

    /** agentId -> last PATH-availability probe (Settings status rows). Mirrors LspManager.availableCache;
     *  invalidated when a client's command override changes (see detect / invalidateDetection). */
    private final Map<String, Boolean> agentAvailableCache = new ConcurrentHashMap<>();

    AgentCoordinator(CoordinatorHost host, Ops ops) {
        this(host, ops, AtomicFileWrite.systemFileOperations());
    }

    /** Filesystem boundary for deterministic document-write failures; production uses the JDK-backed implementation. */
    AgentCoordinator(CoordinatorHost host, Ops ops, AtomicFileWrite.FileOperations documentFiles) {
        this.host = host;
        this.ops = ops;
        this.documentFiles = Objects.requireNonNull(documentFiles, "documentFiles");
        // The panel's chat records its turns in the window's change sets, which MCP edits, terminal turns and the
        // gutter review share; every other chat has its own (docs/subsystems/ai.md, "Change sets per chat").
        this.session = new AgentSession(place, documentFiles, ops.agentChanges());
        this.transcript = session.transcript();
    }

    /**
     * Starts another chat in this window, shown by none of its panels. It shares this window's buffers, file rules and
     * agent settings, and ends with the window ({@link #shutdown}). Only tests use it: the ADE runs its chats on its
     * own places (ADE review 2026-12, L12). FX thread.
     */
    AgentSession startSession() {
        AgentSession other = new AgentSession(place, documentFiles);
        others.add(other);
        return other;
    }

    /** This window's own chat (the one its AI Agent panel shows). */
    AgentSession session() {
        return session;
    }

    /** What a chat in this window needs from it; the panel and the status bar follow the window's own chat only. */
    private final AgentSession.Place place = new AgentSession.Place() {
        @Override
        public CoordinatorHost host() {
            return host;
        }

        @Override
        public Ops ops() {
            return ops;
        }

        @Override
        public ExecutorService lifecycle() {
            return lifecycleExec;
        }

        @Override
        public @Nullable Path writeProtectedDir() {
            return writeProtectedDir;
        }

        @Override
        public CompletableFuture<List<AcpJson.Attachment>> attachments(
                List<AgentMention> mentions, @Nullable Path folder, boolean images, Consumer<String> skipped) {
            return CompletableFuture.supplyAsync(
                    () -> AgentCoordinator.this.attachments(mentions, folder, images, skipped), mentionExec);
        }

        @Override
        public boolean shown(AgentSession s) {
            return s != session || panel != null;
        }

        @Override
        public void show(AgentSession s, boolean ask) {
            if (s == session) {
                if (ask) {
                    ops.openToolWindow(false); // make sure the user sees what the request belongs to
                }
                panel(); // the chat shows where its panel is, built if it was not yet
            }
        }

        @Override
        public void busyChanged(AgentSession s) {
            if (s == session) {
                host.refreshMenuEnablement();
            }
        }

        @Override
        public void started(AgentSession s) {
            if (s == session) {
                refreshChats();
            }
        }

        @Override
        public void activity(AgentSession s, @Nullable String text, boolean needsYou) {
            if (s == session) {
                ops.agentActivity(text, needsYou);
            }
        }
    };

    /** Whether the AI Agent is enabled (the master AI kill switch + the feature's own setting,
     *  suppressed in Simple UI mode). */
    boolean isEnabled() {
        return host.settings().isAiEnabled() && host.settings().isAgentSupport() && !host.simpleModeActive();
    }

    /** The chat panel when it has been built, else null (nothing builds it for asking). */
    @Nullable
    AgentPanel panelIfBuilt() {
        return panel;
    }

    /** What this window's chat has shown, for another view of it (the ADE window). FX thread. */
    TranscriptModel transcript() {
        return transcript;
    }

    /** The chat tool window's content (built lazily; {@code MainController} wraps it in a {@code ToolWindow}). */
    AgentPanel panel() {
        if (panel == null) {
            panel = new AgentPanel(
                    this::stopTurn,
                    this::newSession,
                    this::pickModel,
                    this::pickMode,
                    this::pickAgentClient,
                    this::resumeSessionPicker,
                    this::openPathCandidate);
            panel.setOnSend(this::sendPrompt);
            panel.setOnOpenLink(host::openExternalUrl);
            panel.setOnDetach(this::toggleDetach);
            panel.setOnOpenLocation(this::openLocation);
            panel.setOnShowInAde(ops::openAde); // a subagent's steps (docs/ade-side-sessions.md, D1)
            panel.setOnStopSubagent(run -> session.cancelSubagent(run));
            panel.setOnReviewDiff(path -> {
                try {
                    ops.reviewFile(Path.of(path));
                } catch (java.nio.file.InvalidPathException e) {
                    host.setStatus(tr("status.agent.noChanges"));
                }
            });
            panel.setPermissionClock(() -> permissionClock.getAsLong());
            panel.setMentionSource(this::searchMentions);
            panel.setSlashSource(this::slashCommands);
            panel.setOnComposerFocus(this::refreshContextChip);
            panel.setOnInsertCode(this::insertCode);
            panel.setOnCodeToTab(ops::openCodeTab);
            panel.setPictureSaver(AgentCoordinator::savePicture);
            wireChats(panel.chats());
            // Which agent the first prompt goes to shows before any chat starts (a session then says the rest).
            // Read, not activeAgent(): that would pin the choice before a session starts, and a setting changed since
            // would be ignored.
            AcpAgentRegistry.AgentDef chosen = session.agentIfChosen();
            AcpAgentRegistry.AgentDef shown = chosen != null
                    ? chosen
                    : AcpAgentRegistry.from(host.settings().getAgentClient());
            transcript.attach(new AgentPanelView(panel, transcript));
            transcript.add(new TranscriptEvent.AgentLabel(shown.displayName()));
            // The model setting is the Editora Agent's; another agent says its model once its session starts.
            String model =
                    shown == AcpAgentRegistry.AgentDef.EDITORA ? host.settings().getAgentModel() : null;
            transcript.add(new TranscriptEvent.ModelLabel(model == null || model.isBlank() ? null : model));
            transcript.add(new TranscriptEvent.ModeLabel(null));
            refreshContextChip();
            applyPanelFont();
        }
        return panel;
    }

    /** Whether the panel's own window (detached) has the focus. */
    boolean detachedFocused() {
        return detachedStage != null && detachedStage.isFocused();
    }

    /** Whether the chat panel is currently popped out into its own window. */
    boolean isDetached() {
        return detachedStage != null;
    }

    /**
     * The detach button toggles: dock ⇢ pop out; floating ⇢ dock (closing the window redocks via onHidden). Floating
     * in the tool-window manager's own stage counts as floating too: the button docks it, rather than popping the
     * panel out into a second kind of window that then reopened floating, with no way back to the dock.
     */
    void toggleDetach() {
        if (detachedStage != null) {
            detachedStage.hide(); // → setOnHidden → redock
        } else if (ops.toolWindowFloating()) {
            ops.dockToolWindow();
            refreshDetached();
        } else {
            detach();
        }
    }

    /** The tool window floated out or came back (the manager's own float): the detach button says which way it goes. */
    void toolWindowFloatingChanged() {
        refreshDetached();
    }

    private void refreshDetached() {
        if (panel != null) {
            panel.setDetached(detachedStage != null || ops.toolWindowFloating());
        }
    }

    /**
     * Pops the chat panel out of the tool-window stripe into its own resizable window. The <b>same</b>
     * {@link AgentPanel} node is moved (so the live transcript survives) and the agent session — which lives
     * in this coordinator, not the node — is untouched. The stripe is hidden while floating so the panel
     * can't be pulled back into the dock behind the window; closing the window redocks it.
     */
    private void detach() {
        if (detachedStage != null) {
            detachedStage.toFront();
            return;
        }
        AgentPanel p = panel();
        ops.closeToolWindow(); // free the panel node from the docked slot
        ops.setToolWindowAvailable(false); // hide the stripe while floating
        BorderPane holder = new BorderPane(p);
        Scene scene = new Scene(holder, UiZoom.px(480), UiZoom.px(640));
        addAppStylesheets(scene);
        Stage stage = new Stage();
        stage.setTitle(tr("toolwindow.agent"));
        Window owner = host.window();
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setScene(scene);
        WindowPlacement.centerOnOwner(stage, owner, scene.getWidth(), scene.getHeight());
        stage.setOnHidden(e -> redockFromHolder(holder));
        detachedStage = stage;
        p.setDetached(true);
        stage.show();
    }

    /** Moves the panel back into the dock when the floating window closes (or is hidden for a redock). */
    private void redockFromHolder(BorderPane holder) {
        if (detachedStage == null) {
            return; // already redocked (reentrancy guard)
        }
        detachedStage = null;
        holder.setCenter(null); // detach the panel node from the closing scene
        if (panel != null) {
            panel.setDetached(false);
        }
        // Don't re-dock into a tearing-down scene when the whole window is closing (the owned floating stage
        // hides as part of that shutdown) — only redock while the owner window is still alive.
        Window owner = host.window();
        boolean redock = isEnabled() && owner != null && owner.isShowing();
        ops.setToolWindowAvailable(redock);
        if (redock) {
            // Docked, whatever it was last left as: a remembered "floating" would float it straight back out.
            ops.openToolWindowDocked(true); // re-dock (ToolWindowPanel re-parents the panel) + focus
        }
    }

    private void addAppStylesheets(Scene scene) {
        for (String css : new String[] {"/com/editora/styles/app.css", "/com/editora/styles/syntax.css"}) {
            var url = getClass().getResource(css);
            if (url != null) {
                scene.getStylesheets().add(UiZoom.sheet(url.toExternalForm()));
            }
        }
    }

    /** Reconciles the feature with its setting (startup + every settings apply): font + teardown when off. */
    void applySupport() {
        refreshContextChip(); // a key or a context setting may have changed
        applyPanelFont();
        if (!isEnabled()) {
            disposeClient();
        } else {
            projectChanged(); // Projects switched off or on: this window's project is another one now
        }
    }

    private void applyPanelFont() {
        if (panel != null) {
            var s = host.settings();
            panel.setPanelFont(s.getFontFamily(), Math.max(1, (int) Math.round(s.getFontSize() * s.getFontZoom())));
        }
    }

    // --- commands -----------------------------------------------------------------------------------

    /** {@code tool.agent}: toggle the chat tool window (or bring the floating window forward while detached). */
    void toggleToolWindow() {
        ifAgent(() -> {
            if (detachedStage != null) {
                detachedStage.toFront();
                detachedStage.requestFocus();
            } else {
                ops.toggleToolWindow();
            }
        });
    }

    /** Turns the AI Agent tool window on, as enabling the AI Agent does (its Settings → Tool Windows "Show"). */
    void showToolWindow() {
        ops.showToolWindow();
    }

    /** {@code agent.newSession}: dispose the current conversation (killing its process tree) and start
     *  fresh on the next prompt. Reuses {@link #disposeClient()} for a clean teardown — this both fixes
     *  a process leak (New Session used to only fire {@code session/cancel} and never dispose the old
     *  {@code AcpClient}/OS process, so it was silently orphaned) and shares one teardown path with resume. */
    void newSession() {
        ifAgent(() -> {
            disposeClient();
            transcript.clear();
            host.setStatus(tr("status.agent.newSession"));
        });
    }

    /** Shows a turn running or ended in the panel, and has the menu's Stop row follow. */
    private void setTurnBusy(boolean busy) {
        session.busy(busy);
    }

    /** Whether the agent is working on a prompt, for {@code agent.stop}'s row; false before the panel exists. */
    boolean turnRunning() {
        return panel != null && transcript.busy();
    }

    /** Whether the transcript shows an answer to copy, for {@code agent.copyLastAnswer}'s row. */
    boolean hasAnswer() {
        AgentPanel p = panel;
        String md = p == null ? null : p.lastAnswer();
        return md != null && !md.isEmpty();
    }

    /** {@code agent.stop}: cancel the in-flight prompt turn (the session survives). */
    void stopTurn() {
        ifAgent(() -> {
            // cancel() also stops a turn whose agent is still starting (#2288): its prompt is then never sent.
            if (session.cancel()) {
                panel().stopRequested(); // its prompt comes back to the composer when the turn ends
            }
        });
    }

    /** {@code agent.selectModel}: opens a picker over the session's available models (shared by the
     *  header label click and the palette command). */
    void pickModel() {
        ifAgent(() -> {
            List<AcpJson.ModelInfo> models = session.models();
            if (models.isEmpty()) {
                host.setStatus(tr("status.agent.noModels"));
                return;
            }
            QuickOpen<AcpJson.ModelInfo> picker = new QuickOpen<>(
                    tr("command.agent.selectModel"),
                    tr("palette.agent.selectModelPrompt"),
                    () -> models,
                    AcpJson.ModelInfo::name,
                    AcpJson.ModelInfo::description,
                    session::setModel);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** {@code agent.selectMode}: opens a picker over the session's available modes (shared by the header
     *  label click and the palette command). */
    void pickMode() {
        ifAgent(() -> {
            List<AcpJson.ModeInfo> modes = session.modes();
            if (modes.isEmpty()) {
                host.setStatus(tr("status.agent.noModes"));
                return;
            }
            QuickOpen<AcpJson.ModeInfo> picker = new QuickOpen<>(
                    tr("command.agent.selectMode"),
                    tr("palette.agent.selectModePrompt"),
                    () -> modes,
                    AcpJson.ModeInfo::name,
                    AcpJson.ModeInfo::description,
                    session::setMode);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** Max chars of quoted selection text included in the context header (bounds token cost). */
    private static final int SELECTION_PREVIEW_LIMIT = 200;

    /** Max chars of the first prompt kept as a session's title in the resume history. */
    private static final int SESSION_LABEL_LIMIT = 80;

    /**
     * Sends one prompt turn (the panel blocks re-entry while a turn is running). When
     * {@code Settings.agentIncludeContext} is on, the active buffer's path/cursor/selection is prefixed
     * to what's actually sent to the agent (never merged into the echoed transcript line) so the common
     * "explain this line" case works without the agent having to ask which file.
     */
    void addToPrompt(String block) {
        if (!isEnabled()) {
            host.setStatus(tr("status.agent.disabled"));
            return;
        }
        if (detachedStage != null) {
            detachedStage.toFront();
        } else {
            ops.openToolWindow(true);
        }
        panel().addToPrompt(block);
        host.setStatus(tr("status.agent.addedToPrompt"));
    }

    /**
     * {@code agent.addSelection}: the active editor's selection (the caret's line when nothing is selected) with its
     * file and lines, added to the prompt.
     */
    void addSelectionToPrompt() {
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            host.setStatus(tr("status.agent.noFile"));
            return;
        }
        var area = b.getArea();
        var sel = area.getSelection();
        int startPar;
        int endPar;
        String text;
        if (sel.getLength() == 0) {
            startPar = area.getCurrentParagraph();
            endPar = startPar;
            text = area.getParagraph(startPar).getText();
        } else {
            startPar = area.offsetToPosition(sel.getStart(), TwoDimensional.Bias.Forward)
                    .getMajor();
            endPar = area.offsetToPosition(sel.getEnd(), TwoDimensional.Bias.Backward)
                    .getMajor();
            text = area.getSelectedText();
        }
        // A narrowed buffer shows part of the file: its lines are counted from where that part starts.
        int offset = 0;
        if (b.narrowStart() > 0) {
            String whole = b.getContent();
            for (int i = 0; i < b.narrowStart() && i < whole.length(); i++) {
                if (whole.charAt(i) == '\n') {
                    offset++;
                }
            }
        }
        Path path = b.getPath();
        int firstLine = startPar + 1 + offset;
        int lastLine = endPar + 1 + offset;
        addToPrompt(
                AgentPromptBlocks.selection(path == null ? b.getTitle() : path.toString(), firstLine, lastLine, text));
    }

    /**
     * Sends {@code text} with {@code attached} as if sent from the panel's composer (the ADE's composer, for a chat
     * this window runs): read by the panel's own attachments path. FX thread.
     */
    void sendPrompt(String text, List<AgentMention> attached) {
        if (attached.isEmpty()) {
            sendPrompt(text);
        } else {
            panel().submit(text, attached);
        }
    }

    void sendPrompt(String text) {
        if (!isEnabled()) {
            host.setStatus(tr("status.agent.disabled"));
            giveBackRefused(text);
            return;
        }
        projectChanged(); // before the trust check: a session ended here is started again in the new project
        if (!mayStartIn(ops.projectRoot())) {
            giveBackRefused(text);
            return;
        }
        AgentPanel.Outgoing out = panel().takeOutgoing();
        boolean withContext = host.settings().isAgentIncludeContext() && (out == null || out.context());
        List<AgentMention> attached = out == null ? List.of() : out.mentions();
        panel().turnStarted(out != null ? out : new AgentPanel.Outgoing(text, List.of(), true));
        // Read by the Editora Agent's editor-state supplier when this prompt reaches it.
        session.contextForNextPrompt(withContext);
        // The Editora Agent sends a fuller editor-state block of its own (caret symbol, open files, debugger), so
        // this header would only repeat part of it.
        String context = withContext && !activeAgent().inProcess() ? activeBufferContext() : null;
        String attachedNote = attachedLine(attached);
        transcript.add(new TranscriptEvent.UserPrompt(
                        text,
                        context == null
                                ? (attachedNote.isEmpty() ? null : attachedNote.strip())
                                : context + attachedNote,
                        false)
                .withImages(attachedImages(attached)));
        if (transcript.title().isEmpty()) {
            transcript.add(new TranscriptEvent.Title(sessionLabel(text)));
        }
        String composed = context == null ? text : context + "\n\n" + text;
        session.beginTurn();
        setTurnBusy(true);
        ops.agentActivity(tr("statusbar.agent.working"), false);
        session.send(sessionLabel(text), composed, attached)
                .whenComplete((stopReason, error) -> Platform.runLater(() -> {
                    session.drainInbox(); // what the agent wrote before the turn ended is shown before its end
                    setTurnBusy(false);
                    ops.agentActivity(null, false);
                    AgentChangeSets.Turn changed = session.endTurn(); // its summary goes in the transcript
                    if (changed != null) {
                        host.setStatus(tr("status.agent.turnChanged", changed.fileCount()));
                    }
                    if (error != null && rootCause(error) instanceof Abandoned) {
                        return; // given up on purpose (New Session, another agent, AI off, window closed)
                    }
                    if (error != null) {
                        String message = String.valueOf(rootCause(error).getMessage());
                        transcript.add(new TranscriptEvent.Failure(message, () -> panel().submit(text, attached)));
                        host.setStatus(tr("status.agent.failed", message));
                    } else if ("cancelled".equals(stopReason)) {
                        transcript.add(new TranscriptEvent.Line(tr("agent.turnCancelled")));
                    }
                }));
    }

    /** Pure: a session's one-line resume-history title from its first prompt — trimmed, newlines
     *  flattened to spaces, truncated to {@link #SESSION_LABEL_LIMIT} with an ellipsis. */
    static String sessionLabel(String firstPrompt) {
        if (firstPrompt == null) {
            return "";
        }
        String flat = firstPrompt.strip().replaceAll("\\s+", " ");
        return flat.length() > SESSION_LABEL_LIMIT ? flat.substring(0, SESSION_LABEL_LIMIT) + "…" : flat;
    }

    /** The active buffer's context header, or null if there is no active editor buffer (e.g. the Welcome
     *  tab). Recomputed on every call — the active buffer/caret can change between turns in one session. */
    private @Nullable String activeBufferContext() {
        EditorBuffer b = host.activeBuffer();
        if (b == null) {
            return null;
        }
        CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
        // An encrypted file's selection is its decrypted text: the agent hears which file and line, not that.
        String selection = b.encryption().isEncrypted() ? "" : area.getSelectedText();
        return formatContext(bufferLabel(b), area.getCurrentParagraph() + 1, selection);
    }

    /** The path shown to the agent: relativized against {@link #sessionCwd()} (the same frame of
     *  reference the agent's own tools use) when possible, else the absolute path, else the buffer's
     *  title (an untitled or remote buffer, where a cwd-relative path would be meaningless). */
    private String bufferLabel(EditorBuffer b) {
        Path path = b.getPath();
        if (path == null || !host.isLocalBuffer(b)) {
            return b.getTitle();
        }
        try {
            Path rel = sessionCwd().toAbsolutePath().relativize(path.toAbsolutePath());
            if (!rel.startsWith("..")) {
                return rel.toString();
            }
        } catch (IllegalArgumentException ignored) {
            // different filesystem roots (e.g. Windows drive letters) — fall through to the absolute path
        }
        return path.toString();
    }

    /** Pure: builds the one-line context header. Package-private + static so it's directly unit-tested
     *  (the {@link #slice} idiom), even though it resolves through {@code tr(...)}. */
    static String formatContext(String label, int line, String selectedText) {
        StringBuilder sb = new StringBuilder(tr("agent.context.header", label, line));
        if (selectedText != null && !selectedText.isEmpty()) {
            String preview = selectedText.length() > SELECTION_PREVIEW_LIMIT
                    ? selectedText.substring(0, SELECTION_PREVIEW_LIMIT) + "…"
                    : selectedText;
            sb.append(tr("agent.context.selected", preview.replace("\n", "\\n")));
        }
        return sb.toString();
    }

    /**
     * A prompt that was not sent goes back to the composer with what was attached, so it is not lost (AGENTUI-4): one
     * typed there, or one a starter, Fix with AI Agent or Test Results sent for you.
     */
    private void giveBackRefused(String text) {
        AgentPanel p = panel;
        if (p == null) {
            return;
        }
        AgentPanel.Outgoing out = p.takeOutgoing();
        p.refused(out != null ? out : new AgentPanel.Outgoing(text, List.of(), true));
    }

    /**
     * Whether a prompt may go on: a session runs already, or {@code projectRoot} (null: no project) is trusted or
     * the user trusts it now. Says why not on the status bar. FX thread.
     */
    private boolean mayStartIn(@Nullable Path projectRoot) {
        if (session.isLive() || projectRoot == null || ops.trustForAgent(projectRoot)) {
            return true;
        }
        host.setStatus(tr("status.agent.untrusted", projectRoot.toString()));
        return false;
    }

    /** What a private agent folder's name starts with ({@link #makePrivateFolder}). */
    static final String PRIVATE_FOLDER_PREFIX = "editora-agent-";

    /**
     * A new, empty folder only you may open (POSIX {@code rwx------}; on Windows the temp folder is your profile's),
     * for an agent started with no project and no file. It used to start in the home folder, its file requests
     * confined to all of it ({@code ~/.ssh}, {@code ~/.bashrc}): MCP review 2026-11-29, finding 27. Any thread.
     */
    static Path makePrivateFolder() throws IOException {
        try {
            return Files.createTempDirectory(
                    PRIVATE_FOLDER_PREFIX,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        } catch (UnsupportedOperationException notPosix) {
            return Files.createTempDirectory(PRIVATE_FOLDER_PREFIX);
        }
    }

    /** Whether {@code folder} is named as {@link #makePrivateFolder} names one: its session is gone with it. Pure. */
    static boolean isPrivateFolder(Path folder) {
        Path parent = folder.toAbsolutePath().normalize().getParent();
        Path name = folder.getFileName();
        return parent != null
                && name != null
                && name.toString().startsWith(PRIVATE_FOLDER_PREFIX)
                && parent.equals(Path.of(System.getProperty("java.io.tmpdir"))
                        .toAbsolutePath()
                        .normalize());
    }

    /** Where the {@code claude} program of {@code command} is (the setting's first word; "claude" when blank). */
    static @Nullable Path locateClaude(List<String> command) {
        String home = System.getProperty("user.home");
        return com.editora.claudecli.ClaudeCli.locate(
                command,
                com.editora.process.ProcessRunner.augmentedPath(),
                System.getenv(),
                home == null || home.isBlank() ? null : Path.of(home),
                com.editora.base.Os.isWindows(),
                p -> Files.isRegularFile(p));
    }

    /** {@code agent.resumeSession}: opens a picker over the persisted session history to reopen a past
     *  chat. Palette-gated like {@link #pickModel}/{@link #pickMode}. */
    void resumeSessionPicker() {
        ifAgent(() -> ops.withSessionHistory(history -> {
            if (history.isEmpty()) {
                host.setStatus(tr("status.agent.noHistory"));
                return;
            }
            QuickOpen<AgentSessionHistory.Entry> picker = new QuickOpen<>(
                    tr("command.agent.resumeSession"),
                    tr("palette.agent.resumeSessionPrompt"),
                    () -> ops.sessionHistory(),
                    AgentCoordinator::displayLabel,
                    e -> sessionDetail(e, Instant.now().getEpochSecond()),
                    this::resumeSession);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        }));
    }

    /** Reopens a past chat: tears down the current session, spawns a fresh process, and drives
     *  {@code session/resume}. An agent that replays the chat as updates (the Editora Agent does) refills the
     *  transcript, prompts included; for one that does not, it starts empty, and the agent keeps its full context
     *  internally, so the next prompt works normally. */
    private void resumeSession(AgentSessionHistory.Entry entry) {
        resumeSession(entry, null);
    }

    /**
     * Reopens the newest chat kept for the project at {@code root} ({@code --resume}), then runs {@code then} (a
     * launch's first prompt); with none kept, says so and runs {@code then} in a new chat. FX thread.
     */
    void resumeLatest(@Nullable Path root, @Nullable Runnable then) {
        ifAgent(() -> ops.withSessionHistory(history -> {
            AgentSessionHistory.Entry latest = latestFor(history, root);
            if (latest == null) {
                host.setStatus(tr("status.agent.noChatHere"));
                if (then != null) {
                    then.run();
                }
                return;
            }
            resumeSession(latest, then);
        }));
    }

    /** The most recently used chat that ran in {@code root}; null when none did (or there is no root). Pure. */
    static AgentSessionHistory.@Nullable Entry latestFor(List<AgentSessionHistory.Entry> history, @Nullable Path root) {
        if (root == null) {
            return null;
        }
        Path want = root.toAbsolutePath().normalize();
        AgentSessionHistory.Entry best = null;
        for (AgentSessionHistory.Entry e : history) {
            Path cwd = folderOf(e);
            if (cwd == null) {
                continue;
            }
            if (cwd.equals(want) && (best == null || e.updatedAt() > best.updatedAt())) {
                best = e;
            }
        }
        return best;
    }

    private void resumeSession(AgentSessionHistory.Entry entry, @Nullable Runnable then) {
        if (entry == null) {
            return;
        }
        if (entry.sessionId().equals(session.sessionId())) {
            host.setStatus(tr("status.agent.resumed", displayLabel(entry)));
            if (then != null) {
                then.run();
            }
            return;
        }
        // Another window or the ADE runs it live: a second agent on one session would write its log twice and show
        // two transcripts. That place comes forward instead (ADE review 2026-12, O1).
        if (ops.showLiveChatElsewhere(entry.sessionId())) {
            host.setStatus(tr("status.agent.runsElsewhere", displayLabel(entry)));
            return;
        }
        // Resume must relaunch the SAME agent that created the session. If that differs from the current
        // runtime client, switch the runtime selection (and header) — but do NOT persist it: resuming an old
        // conversation is a one-off, the user's chosen default (Settings.agentClient) is unchanged.
        AcpAgentRegistry.AgentDef entryAgent = AcpAgentRegistry.from(entry.agentId());
        if (entryAgent != activeAgent()) {
            session.setAgent(entryAgent);
            transcript.add(new TranscriptEvent.AgentLabel(entryAgent.displayName()));
        }
        Path cwd = Path.of(entry.cwd());
        if (!mayStartIn(cwd.equals(ops.projectRoot()) ? cwd : null)) {
            return;
        }
        session.resume(entry, error -> {
            if (error != null) {
                host.setStatus(tr(
                        "status.agent.failed", String.valueOf(rootCause(error).getMessage())));
                return;
            }
            Path folder = session.folder(); // a new private folder when it ran in one
            ops.rememberSession(
                    entry.sessionId(),
                    folder != null ? folder.toString() : entry.cwd(),
                    entry.label(),
                    Instant.now().getEpochSecond(),
                    entryAgent.id());
            host.setStatus(tr("status.agent.resumed", displayLabel(entry)));
            if (then != null) {
                then.run();
            }
        });
    }

    /** A non-blank display title for an entry (falls back to the "Untitled session" placeholder). Pure. */
    static String displayLabel(AgentSessionHistory.Entry entry) {
        return entry.label() == null || entry.label().isBlank() ? tr("agent.untitledSession") : entry.label();
    }

    /** Pure: the picker's secondary line for a session — "<relative time> · <home-collapsed cwd>". */
    static String sessionDetail(AgentSessionHistory.Entry entry, long nowSeconds) {
        String when = relativeTimeLabel(entry.updatedAt(), nowSeconds);
        return entry.cwd().isBlank() ? when : when + " · " + homeCollapsed(entry.cwd());
    }

    /** Pure: localizes a {@link RelativeTime} bucket to an {@code agent.time.*} string. */
    static String relativeTimeLabel(long epochSeconds, long nowSeconds) {
        RelativeTime.Span span = RelativeTime.of(epochSeconds, nowSeconds);
        long v = span.value();
        return switch (span.unit()) {
            case NOW -> tr("agent.time.now");
            case MINUTES -> tr("agent.time.minutesAgo", v);
            case HOURS -> tr("agent.time.hoursAgo", v);
            case DAYS -> tr("agent.time.daysAgo", v);
            case WEEKS -> tr("agent.time.weeksAgo", v);
            case MONTHS -> tr("agent.time.monthsAgo", v);
            case YEARS -> tr("agent.time.yearsAgo", v);
        };
    }

    /** Pure: home-collapses an absolute path for compact display (mirrors the identical private helper
     *  already duplicated in {@code MainController}/{@code SearchCoordinator}). */
    static String homeCollapsed(String full) {
        return PathDisplay.collapseHome(full);
    }

    // --- the Chats column ---------------------------------------------------------------------------------

    /**
     * This repository's agent worktrees by folder, as last listed: the IDE's worktree chats ({@code agent/…} branches)
     * and the ADE's sessions' (by the catalog's records, any prefix). FX thread.
     */
    private Map<Path, com.editora.git.GitWorktrees.Worktree> agentTrees = Map.of();

    /** Re-shows the Chats column when an agent in any window starts or stops working (held: see AgentActivity). */
    private final javafx.beans.InvalidationListener activityListener = obs -> refreshChats();

    /** Lists this repository's agent worktrees again, then the Chats column. FX thread. */
    void refreshWorktrees() {
        Path root = ops.projectRoot();
        if (root == null) {
            agentTrees = Map.of();
            refreshChats();
            return;
        }
        ops.worktrees(
                root,
                trees -> ops.sessionWorktrees(sessions -> {
                    agentTrees = agentWorktrees(trees, sessions);
                    refreshChats();
                }));
    }

    /** The linked work trees on an {@code agent/…} branch, by their folder. Pure. */
    static Map<Path, com.editora.git.GitWorktrees.Worktree> agentWorktrees(
            List<com.editora.git.GitWorktrees.Worktree> trees) {
        return agentWorktrees(trees, java.util.Set.of());
    }

    /**
     * The linked work trees that are agent worktrees, by their folder: an IDE worktree chat's (an {@code agent/…}
     * branch), or an ADE session's, found by the folder its record names ({@code sessions}, normalized), whatever
     * branch prefix made it (G14). Pure.
     */
    static Map<Path, com.editora.git.GitWorktrees.Worktree> agentWorktrees(
            List<com.editora.git.GitWorktrees.Worktree> trees, java.util.Set<Path> sessions) {
        Map<Path, com.editora.git.GitWorktrees.Worktree> out = new java.util.LinkedHashMap<>();
        for (com.editora.git.GitWorktrees.Worktree t : trees) {
            if (t.main()) {
                continue;
            }
            try {
                Path at = Path.of(t.path()).toAbsolutePath().normalize();
                if (AgentWorktrees.isAgentBranch(t.branch()) || sessions.contains(at)) {
                    out.put(at, t);
                }
            } catch (RuntimeException notAPath) {
                // left out
            }
        }
        return out;
    }

    /** The agent worktree chat {@code entry} ran in; null for a chat of this folder's own. */
    private com.editora.git.GitWorktrees.@Nullable Worktree treeOf(AgentSessionHistory.Entry entry) {
        Path at = folderOf(entry);
        return at == null ? null : agentTrees.get(at);
    }

    /**
     * The folder chat {@code entry} ran in, absolute; null for one with none: a chat that ran in a private folder is
     * kept with no folder (""), which must not be read as the current directory, and a malformed one. Pure.
     */
    static @Nullable Path folderOf(AgentSessionHistory.Entry entry) {
        if (entry.cwd() == null || entry.cwd().isBlank()) {
            return null;
        }
        try {
            return Path.of(entry.cwd()).toAbsolutePath().normalize();
        } catch (RuntimeException notAPath) {
            return null;
        }
    }

    /**
     * {@code agent.newChatInWorktree}: asks what the agent should do, then starts that chat in a worktree of its own
     * (branch {@code agent/<task>}, beside the repository), in its own window. FX thread.
     */
    void newChatInWorktree() {
        ifAgent(() -> {
            Path root = ops.projectRoot();
            if (root == null) {
                host.setStatus(tr("status.agent.worktreeNeedsProject"));
                return;
            }
            host.promptText(tr("agent.worktree.title"), tr("agent.worktree.label"), "", value -> {
                String task = value == null ? "" : value.strip();
                if (task.isEmpty()) {
                    return;
                }
                placeFor(root, task, place -> ops.startWorktreeChat(root, place, task));
            });
        });
    }

    /**
     * {@code agent.moveChatToWorktree}: moves the open Editora Agent chat, with the uncommitted changes, into a
     * worktree of its own (branch {@code agent/<title>}, beside the repository) and reopens it there, in its own
     * window; this window starts a new chat. Refused while a turn runs, while files are unsaved, for an agent that
     * cannot reopen a chat in another folder, and in a chat's worktree already. FX thread.
     */
    void moveChatToWorktree() {
        ifAgent(() -> {
            Path root = ops.projectRoot();
            String sid = session.sessionId();
            if (root == null) {
                host.setStatus(tr("status.agent.worktreeNeedsProject"));
                return;
            }
            if (sid == null) {
                host.setStatus(tr("status.agent.moveNoChat"));
                return;
            }
            if (!activeAgent().inProcess()) {
                host.setStatus(tr("status.agent.moveOnlyEditora", activeAgent().displayName()));
                return;
            }
            if (turnRunning()) {
                host.setStatus(tr("status.agent.moveBusy"));
                return;
            }
            if (AgentWorktrees.isAgentBranch(ops.currentBranch())) {
                host.setStatus(tr("status.agent.moveAlready", ops.currentBranch()));
                return;
            }
            int unsaved = ops.unsavedFiles();
            if (unsaved > 0) {
                host.setStatus(tr("status.agent.moveUnsaved", String.valueOf(unsaved)));
                return;
            }
            String title = transcript.title();
            String label = title == null || title.isBlank() ? tr("agent.untitledSession") : title;
            placeFor(root, label, place -> confirmMove(root, sid, label, place));
        });
    }

    /**
     * Hands {@code use} the free place for a worktree named for {@code task}: no worktree folder there, and no
     * branch of that name, an agent worktree's or one left behind (Remove Worktree keeps the branch), so
     * {@code git worktree add -b} never meets one that exists. FX thread.
     */
    private void placeFor(Path root, String task, java.util.function.Consumer<AgentWorktrees.Place> use) {
        ops.localBranches(root, local -> {
            java.util.Set<Path> trees = new java.util.HashSet<>(agentTrees.keySet());
            java.util.Set<String> branches = new java.util.HashSet<>(local);
            agentTrees.values().forEach(t -> branches.add(t.branch()));
            use.accept(AgentWorktrees.place(
                    root,
                    task,
                    p -> trees.contains(p.folder()) || branches.contains(p.branch()) || Files.exists(p.folder())));
        });
    }

    /** Asks before moving chat {@code sid} to {@code place}, then moves it. FX thread. */
    private void confirmMove(Path root, String sid, String label, AgentWorktrees.Place place) {
        javafx.scene.control.Label question = new javafx.scene.control.Label(
                tr("agent.move.confirm", label, place.branch(), place.folder().toString()));
        question.setWrapText(true);
        OverlayInput.show(
                host.overlayHost(),
                tr("agent.move.title"),
                question,
                null,
                tr("agent.move.ok"),
                null,
                () -> ops.moveChatToWorktree(root, place, () -> {
                    if (sid.equals(session.sessionId())) {
                        disposeClient(); // the worktree's window reopens it: one agent writes the chat
                        transcript.clear();
                    }
                    // The chat's history now points at the worktree: that window's resume finds it there.
                    ops.rememberSession(
                            sid,
                            place.folder().toString(),
                            label,
                            Instant.now().getEpochSecond(),
                            activeAgent().id());
                    host.setStatus(tr("status.agent.moved", label, place.branch()));
                }),
                null,
                false);
    }

    /** The history the Chats column lists, once read; null before. FX thread. */
    private @Nullable ObservableList<AgentSessionHistory.Entry> chatHistory;

    /**
     * By agent session id, the title of the chat that started each side session in the ADE's catalog
     * (docs/ade-side-sessions.md: the Chats column stays flat, a side session's second line names its parent). FX
     * thread.
     */
    private java.util.Map<String, String> sideSessionParents = java.util.Map.of();

    /** A chat row's second line: the chat that started it when it is a side session, its worktree, when it ran. */
    private String chatDetail(AgentSessionHistory.Entry e) {
        String base = sessionDetailShort(e, Instant.now().getEpochSecond());
        com.editora.git.GitWorktrees.Worktree tree = treeOf(e);
        String detail =
                tree == null ? base : worktreeDetail(tree.branch(), AgentActivity.of(Path.of(tree.path())), base);
        String parent = sideSessionParents.get(e.sessionId());
        return parent == null ? detail : tr("agent.chats.sideSessionOf", parent) + " · " + detail;
    }

    /** Gives the panel's Chats column its rows, its actions, and keeps it current as chats are used. FX thread. */
    private void wireChats(AgentSessionsSidebar chats) {
        chats.setDetail(this::chatDetail);
        // Weak: the map outlives windows, and must not keep a closed one's coordinator.
        AgentActivity.addListener(new javafx.beans.WeakInvalidationListener(activityListener));
        chats.setActions(new AgentSessionsSidebar.Actions() {
            @Override
            public void open(AgentSessionHistory.Entry entry) {
                com.editora.git.GitWorktrees.Worktree tree = treeOf(entry);
                if (tree != null && !Path.of(tree.path()).equals(ops.projectRoot())) {
                    ops.openWorktreeChat(Path.of(tree.path())); // its own window, where it runs
                } else {
                    resumeSession(entry);
                }
            }

            @Override
            public boolean inWorktree(AgentSessionHistory.Entry entry) {
                com.editora.git.GitWorktrees.Worktree tree = treeOf(entry);
                return tree != null && !Path.of(tree.path()).equals(ops.projectRoot());
            }

            @Override
            public String mergeLabel(AgentSessionHistory.Entry entry) {
                String into = ops.currentBranch();
                return into.isBlank() ? tr("agent.chats.mergeHere") : tr("agent.chats.merge", into);
            }

            @Override
            public void merge(AgentSessionHistory.Entry entry) {
                com.editora.git.GitWorktrees.Worktree tree = treeOf(entry);
                Path root = ops.projectRoot();
                if (tree == null || root == null) {
                    return;
                }
                if (AgentActivity.of(Path.of(tree.path())) != null) {
                    host.setStatus(tr("status.agent.worktreeBusy", tree.branch()));
                    return;
                }
                // The commit takes what is on disk: edits still unsaved in the worktree's window would be left out.
                int unsaved = ops.unsavedFilesIn(Path.of(tree.path()));
                if (unsaved > 0) {
                    host.setStatus(tr("status.agent.mergeUnsaved", tree.branch(), String.valueOf(unsaved)));
                    return;
                }
                String into = ops.currentBranch();
                javafx.scene.control.Label question = new javafx.scene.control.Label(
                        tr("agent.merge.confirm", tree.branch(), into.isBlank() ? tr("agent.merge.thisBranch") : into));
                question.setWrapText(true);
                String message = displayLabel(entry);
                OverlayInput.show(
                        host.overlayHost(),
                        tr("agent.merge.title"),
                        question,
                        null,
                        tr("agent.merge.ok"),
                        null,
                        () -> ops.mergeWorktreeChat(root, tree, message),
                        null,
                        false);
            }

            @Override
            public void removeWorktree(AgentSessionHistory.Entry entry) {
                com.editora.git.GitWorktrees.Worktree tree = treeOf(entry);
                Path root = ops.projectRoot();
                if (tree != null && root != null) {
                    ops.removeWorktreeChat(root, tree);
                }
            }

            @Override
            public void newInWorktree() {
                newChatInWorktree();
            }

            @Override
            public void openInAde() {
                ops.openAde();
            }

            @Override
            public void rename(AgentSessionHistory.Entry entry) {
                renameChat(entry);
            }

            @Override
            public void delete(AgentSessionHistory.Entry entry) {
                deleteChat(entry);
            }

            @Override
            public void allChats() {
                resumeSessionPicker();
            }
        });
        ops.withSessionHistory(history -> {
            chatHistory = history;
            // A chat started (perhaps in a new worktree's window): list the worktrees again too.
            history.addListener((javafx.beans.InvalidationListener) obs -> refreshWorktrees());
            refreshWorktrees();
        });
    }

    /** Lists this project's chats in the Chats column and marks the one open. FX thread. */
    void refreshChats() {
        if (panel == null) {
            return;
        }
        ObservableList<AgentSessionHistory.Entry> history = chatHistory;
        Path root = ops.projectRoot();
        List<AgentSessionHistory.Entry> ours =
                history == null ? List.of() : chatsFor(history, root, agentTrees.keySet());
        panel.chats().setEntries(ours);
        panel.chats().setCurrent(session.sessionId());
        // The catalog is the ADE's: counted as its sidebar counts the project's heading, all the project's chats not
        // archived, one started there and not run yet too (#2255 review, P3). Only once the catalog is listed: an
        // IDE-only start opens no catalog for this.
        if (root == null || history == null) {
            panel.chats().setInAde(0);
        } else {
            AgentPanel shown = panel;
            ops.countInAde(root, n -> {
                if (panel == shown) {
                    shown.chats().setInAde(n);
                }
            });
            // The list stays flat: a side session's second line names the chat that started it.
            ops.sideSessionParents(parents -> {
                if (panel == shown && !parents.equals(sideSessionParents)) {
                    sideSessionParents = parents;
                    shown.chats().setDetail(this::chatDetail); // drawn again
                }
            });
        }
    }

    /** The chats that ran in {@code root} (every chat when there is no project). Pure. */
    static List<AgentSessionHistory.Entry> chatsFor(List<AgentSessionHistory.Entry> history, @Nullable Path root) {
        return chatsFor(history, root, java.util.Set.of());
    }

    /** As above, with the chats that ran in one of {@code trees} (this repository's agent worktrees). Pure. */
    static List<AgentSessionHistory.Entry> chatsFor(
            List<AgentSessionHistory.Entry> history, @Nullable Path root, java.util.Set<Path> trees) {
        if (root == null) {
            return List.copyOf(history);
        }
        Path want = root.toAbsolutePath().normalize();
        List<AgentSessionHistory.Entry> out = new ArrayList<>();
        for (AgentSessionHistory.Entry e : history) {
            try {
                Path at = folderOf(e);
                if (at != null && (at.equals(want) || trees.contains(at))) {
                    out.add(e);
                }
            } catch (RuntimeException notAPath) {
                // a malformed entry is left out
            }
        }
        return out;
    }

    /** A worktree chat's second line: its branch, then working or waiting when it is, else {@code base}. Pure. */
    static String worktreeDetail(String branch, AgentActivity.@Nullable State state, String base) {
        String now = state == null
                ? base
                : tr(state == AgentActivity.State.WORKING ? "agent.chats.working" : "agent.chats.waiting");
        return "⎇ " + branch + " · " + now;
    }

    /** A Chats row's second line: how long ago it was used, and which agent ran it. Pure. */
    static String sessionDetailShort(AgentSessionHistory.Entry entry, long nowSeconds) {
        return relativeTimeLabel(entry.updatedAt(), nowSeconds) + " · "
                + AcpAgentRegistry.from(entry.agentId()).displayName();
    }

    /** {@code agent.toggleChats}: shows or hides the Chats column, opening the chat window when it is closed. */
    void toggleChats() {
        ifAgent(() -> {
            if (detachedStage == null) {
                ops.openToolWindow(false);
            }
            panel().toggleChats();
        });
    }

    /** Agent: Show Every Step: every step of the transcript open, or each back as it was; says which. */
    void toggleStepDetail() {
        ifAgent(() -> {
            AgentPanel p = panel();
            p.setStepDetail(!p.stepDetail());
            host.setStatus(tr(p.stepDetail() ? "status.agent.stepDetailOn" : "status.agent.stepDetailOff"));
        });
    }

    /**
     * Agent: Next Chat / Previous Chat: the chat below or above the open one in the Chats column (a worktree chat's
     * window comes to the front). The column need not show: the header names the chat that opened.
     */
    void stepChat(int delta) {
        ifAgent(() -> {
            if (detachedStage == null) {
                ops.openToolWindow(false);
            }
            if (!panel().chats().step(delta)) {
                host.setStatus(tr(delta > 0 ? "status.agent.noNextChat" : "status.agent.noPreviousChat"));
            }
        });
    }

    /** Rename…: a new title for a chat, in its row and, when it is the open one, the panel's header. FX thread. */
    private void renameChat(AgentSessionHistory.Entry entry) {
        host.promptText(tr("agent.chats.renameTitle"), tr("agent.chats.renameLabel"), displayLabel(entry), value -> {
            String title = value == null ? "" : value.strip();
            if (title.isEmpty()) {
                return;
            }
            ops.renameSession(entry.sessionId(), title);
            if (entry.sessionId().equals(session.sessionId())) {
                transcript.add(new TranscriptEvent.Title(title));
            }
        });
    }

    /**
     * Whether chat {@code entry} runs live in another window or the ADE, which is then shown and the delete refused:
     * its agent would run on there with no record (ADE full review 2026-12-10, L1). Says so.
     */
    private boolean runsElsewhere(AgentSessionHistory.Entry entry) {
        if (entry.sessionId().equals(session.sessionId()) || !ops.showLiveChatElsewhere(entry.sessionId())) {
            return false;
        }
        host.setStatus(tr("status.agent.chatDeleteRunsElsewhere", displayLabel(entry)));
        return true;
    }

    /**
     * Delete…: after the user confirms, the chat leaves the list and, for the Editora Agent, its saved copy goes
     * too. Deleting the open chat starts a new one. FX thread.
     */
    private void deleteChat(AgentSessionHistory.Entry entry) {
        if (runsElsewhere(entry)) {
            return;
        }
        javafx.scene.control.Label question =
                new javafx.scene.control.Label(tr("agent.chats.deleteConfirm", displayLabel(entry)));
        question.setWrapText(true);
        OverlayInput.show(
                host.overlayHost(),
                tr("agent.chats.deleteTitle"),
                question,
                null,
                tr("agent.chats.deleteOk"),
                null,
                () -> {
                    if (runsElsewhere(entry)) {
                        return; // it was opened elsewhere while the question showed
                    }
                    if (entry.sessionId().equals(session.sessionId())) {
                        disposeClient();
                        transcript.clear();
                    }
                    ops.forgetSession(entry.sessionId());
                    com.editora.claudecli.ClaudeTranscript transcripts =
                            AcpAgentRegistry.from(entry.agentId()).claudeCli() ? session.claudeTranscripts() : null;
                    if (transcripts != null) {
                        OffFx.run(
                                "AgentCoordinator.deleteChat", () -> transcripts.delete(entry.sessionId()), failed -> {
                                    if (failed != null) {
                                        host.setStatus(tr(
                                                "status.agent.chatDeleteFailed", String.valueOf(failed.getMessage())));
                                    }
                                });
                    }
                    if (AcpAgentRegistry.from(entry.agentId()).inProcess()) {
                        java.nio.file.Path configDir = host.configDir();
                        if (configDir != null) {
                            java.nio.file.Path chats = configDir.resolve(com.editora.harness.EditoraAgent.CHATS_FOLDER);
                            OffFx.run(
                                    "AgentCoordinator.deleteChat",
                                    () -> com.editora.harness.EditoraAgent.deleteChat(chats, entry.sessionId()),
                                    failed -> {
                                        if (failed != null) {
                                            host.setStatus(tr(
                                                    "status.agent.chatDeleteFailed",
                                                    String.valueOf(failed.getMessage())));
                                        }
                                    });
                        }
                    }
                    host.setStatus(tr("status.agent.chatDeleted", displayLabel(entry)));
                },
                null,
                false);
    }

    /** The agent this window's chat talks to, read from Settings on first use. */
    private AcpAgentRegistry.AgentDef activeAgent() {
        return session.agent();
    }

    /** agentId -> the user's per-client command override (blank where unset). Read live from Settings. */
    private Map<String, String> agentCommandOverrides() {
        return commandOverrides(host.settings());
    }

    /** agentId -> the per-client command override in {@code s} (blank where unset). */
    static Map<String, String> commandOverrides(com.editora.config.Settings s) {
        return Map.of(
                "claude", s.getAgentCommand(),
                "gemini", s.getGeminiAgentCommand(),
                "copilot", s.getCopilotAgentCommand(),
                "codex", s.getCodexAgentCommand(),
                "qwen", s.getQwenAgentCommand(),
                "opencode", s.getOpencodeAgentCommand(),
                "lmstudio", s.getLmstudioAgentCommand(),
                "claude-cli", s.getClaudeCliAgentCommand());
    }

    /** Probes whether {@code agentId}'s resolved command is on PATH; cached, off-thread, result on the FX
     *  thread. Mirrors LspManager.detect — backs the Settings page's per-client status rows. */
    void detect(String agentId, Consumer<Boolean> onResult) {
        if (AcpAgentRegistry.from(agentId).inProcess()
                && AcpAgentRegistry.from(agentId).id().equals(agentId)) {
            Platform.runLater(() -> onResult.accept(true)); // built in: nothing to install
            return;
        }
        Boolean hit = agentAvailableCache.get(agentId);
        if (hit != null) {
            Platform.runLater(() -> onResult.accept(hit));
            return;
        }
        Map<String, String> overrides = agentCommandOverrides();
        List<String> command = AcpAgentRegistry.commandFor(agentId, overrides);
        boolean claudeCli = AcpAgentRegistry.from(agentId).claudeCli();
        lifecycleExec.submit(() -> {
            // Claude Code's old adapter counts while it is the only one installed: it is what a chat runs then.
            boolean ok = claudeCli
                    ? locateClaude(command) != null
                    : agentAvailable(
                            AcpAgentRegistry.launchCommand(agentId, overrides, AgentCoordinator::agentAvailable));
            agentAvailableCache.put(agentId, ok);
            Platform.runLater(() -> onResult.accept(ok));
        });
    }

    /** Clears the cached availability probes so the next detect re-probes (a command override changed). */
    void invalidateDetection() {
        agentAvailableCache.clear();
    }

    /** True if the command's executable resolves (absolute path exists, or bare name found on PATH).
     *  Mirrors LspManager.available. Package-private + static so it's directly unit-tested. */
    static boolean agentAvailable(List<String> command) {
        if (command == null || command.isEmpty()) {
            return false;
        }
        String exe = command.get(0);
        if (exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0) {
            return Files.isExecutable(Path.of(exe));
        }
        return !ProcessRunner.resolveExecutable(command).get(0).equals(exe);
    }

    /** {@code agent.selectClient}: opens a picker over the known ACP agents (shared by the header label
     *  click and the palette command). Detail line = the resolved command for each agent. */
    void pickAgentClient() {
        ifAgent(() -> {
            QuickOpen<AcpAgentRegistry.AgentDef> picker = new QuickOpen<>(
                    tr("command.agent.selectClient"),
                    tr("palette.agent.selectClientPrompt"),
                    AcpAgentRegistry::all,
                    AcpAgentRegistry.AgentDef::displayName,
                    def -> String.join(" ", AcpAgentRegistry.commandFor(def.id(), agentCommandOverrides())),
                    this::switchAgentClient);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** Switches the active ACP agent: persists it as the new default, tears down the current session (a
     *  running agent process can't be handed off), clears the transcript, updates the header, and reports.
     *  The SINGLE switch code path — the Settings combo and the header picker both call here (so runtime
     *  activeAgent and Settings.agentClient can never drift apart). Idempotent for the current agent.
     *  Deliberately not gated by ifAgent/isEnabled(): the Settings page lets you pre-configure the active
     *  client even while the feature is off, same as other Settings rows. */
    void switchAgentClient(AcpAgentRegistry.AgentDef def) {
        if (def == null || def == activeAgent()) {
            return;
        }
        host.settings().setAgentClient(def.id());
        host.requestSave(); // coalesced off-thread save — the frequent-path convention (mirrors other coordinators)
        session.setAgent(def);
        disposeClient();
        transcript.clear();
        transcript.add(new TranscriptEvent.AgentLabel(def.displayName()));
        host.setStatus(tr("status.agent.switched", def.displayName()));
    }

    /**
     * The folder paths are relative to: the live session's (where it runs, and what its file requests are confined
     * to), else the one a new session would start in, else the home folder. FX thread.
     */
    private Path sessionCwd() {
        Path live = session.liveFolder();
        if (live != null) {
            return live; // not the active file's folder now: context is named as the agent sees it (finding 26)
        }
        Path start = session.startFolder();
        return start != null ? start : Path.of(System.getProperty("user.home"));
    }

    /**
     * Ends the live session when this window's project is no longer the one it was started for, and says so: its
     * working folder and file confinement were the old project's while its context was named against the new one
     * (MCP review 2026-11-29, finding 26). The next prompt starts a new session, after the folder-trust question.
     * FX thread: at every settings apply ({@link #applySupport}) and before every prompt.
     */
    void projectChanged() {
        if (Platform.isFxApplicationThread()) {
            refreshWorktrees(); // another project's chats
        }
        if (!session.hasClient() || Objects.equals(session.project(), ops.projectRoot())) {
            return;
        }
        disposeClient();
        String message = tr("status.agent.projectChanged");
        if (panel != null) {
            transcript.add(new TranscriptEvent.Line(message));
        }
        host.setStatus(message);
    }

    /**
     * Opens a tool call's file at its line (1-based; none opens it where it was). A relative path is resolved
     * against {@link #sessionCwd()}; whether it exists is asked off the FX thread.
     */
    private void openLocation(AcpJson.Location location) {
        Path resolved = PathKeys.resolveUserInput(location.path(), sessionCwd(), System.getProperty("user.home"));
        ExternalLinks.looked(
                "agent-path-look", () -> resolved != null && Files.isRegularFile(resolved) ? resolved : null, found -> {
                    if (found == null) {
                        host.setStatus(tr("status.agent.pathNotFound", location.path()));
                    } else if (location.line() != null && location.line() > 0) {
                        ops.openPathAt(found, location.line() - 1);
                    } else {
                        ops.openPath(found);
                    }
                });
    }

    /**
     * A turn summary's button: {@code action} on the turn as {@code changes} keeps it when pressed, or {@code gone}
     * once it was dropped. It holds the turn's number, not the turn: the files' texts before it stayed alive in every
     * summary of the transcript after the change sets let them go, outside both of their budgets (AGENTUI-13). Without
     * change sets it holds the turn itself.
     */
    static Runnable turnAction(
            @Nullable AgentChangeSets changes,
            AgentChangeSets.Turn turn,
            Consumer<AgentChangeSets.Turn> action,
            Runnable gone) {
        if (changes == null) {
            return () -> action.accept(turn);
        }
        int number = turn.number();
        return () -> {
            AgentChangeSets.Turn now = changes.turn(number);
            if (now == null) {
                gone.run();
            } else {
                action.accept(now);
            }
        };
    }

    /** The name the turn summary's line counts are worked out under, off the JavaFX thread. */
    static final String SUMMARY_SITE = "AgentCoordinator.turnSummary";

    /**
     * Pure but for reading closed files: each file's lines added and removed between its text before the turn and
     * now ({@code open} has the texts of the files open in the editor). A file gone since counts as all removed.
     */
    static List<AgentTurnSummary.FileChange> fileChanges(Map<Path, @Nullable String> before, Map<Path, String> open) {
        List<AgentTurnSummary.FileChange> out = new ArrayList<>();
        for (Map.Entry<Path, @Nullable String> e : before.entrySet()) {
            String now = open.get(e.getKey());
            if (now == null) {
                try {
                    now = Files.isRegularFile(e.getKey()) ? Files.readString(e.getKey()) : "";
                } catch (IOException | RuntimeException ex) {
                    now = "";
                }
            }
            com.editora.agent.DiffPreview d =
                    com.editora.agent.DiffPreview.of(e.getKey().toString(), e.getValue(), now);
            out.add(new AgentTurnSummary.FileChange(e.getKey(), e.getValue() == null, d.added(), d.removed()));
        }
        return out;
    }

    // --- the composer: context chip, @ mentions, / commands ---------------------------------------

    /** Works out attachments (problems, a diff) off the FX thread; one at a time, a prompt's worth each. */
    private final ExecutorService mentionExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "agent-attachments");
        t.setDaemon(true);
        return t;
    });

    /** Most characters an attached diff or problem list sends. */
    static final int MAX_ATTACHMENT_CHARS = 100_000;

    /** {@code text}, cut to {@link #MAX_ATTACHMENT_CHARS}. Pure. */
    static String capped(String text) {
        return text.length() > MAX_ATTACHMENT_CHARS ? text.substring(0, MAX_ATTACHMENT_CHARS) : text;
    }

    /** Rows each kind adds to the @ list. */
    static final int MENTION_ROWS = 8;

    /** Names the editor context the next prompt takes on the context chip; none when context is off. FX thread. */
    void refreshContextChip() {
        if (panel == null) {
            return;
        }
        refreshEmptyState();
        EditorBuffer b = host.activeBuffer();
        if (b == null || !host.settings().isAgentIncludeContext()) {
            panel.setContextLabel(null);
            return;
        }
        CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
        String name = b.getPath() != null && b.getPath().getFileName() != null
                ? b.getPath().getFileName().toString()
                : b.getTitle();
        panel.setContextLabel(contextChipText(
                name,
                area.getCurrentParagraph() + 1,
                area.getSelection().getLength() == 0
                        ? 0
                        : area.offsetToPosition(
                                                area.getSelection().getStart(),
                                                org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                                        .getMajor()
                                + 1,
                area.getSelection().getLength() == 0
                        ? 0
                        : area.offsetToPosition(
                                                area.getSelection().getEnd(),
                                                org.fxmisc.richtext.model.TwoDimensional.Bias.Backward)
                                        .getMajor()
                                + 1));
    }

    /** "Foo.java:42", or "Foo.java:12–20" for a selection over lines 12 to 20. Pure. */
    static String contextChipText(String name, int caretLine, int selectionFrom, int selectionTo) {
        if (selectionFrom > 0 && selectionTo > selectionFrom) {
            return name + ":" + selectionFrom + "–" + selectionTo;
        }
        return name + ":" + (selectionFrom > 0 ? selectionFrom : caretLine);
    }

    /** The tab change the window reports: the context chip names the new active file. */
    void activeBufferChanged() {
        refreshContextChip();
    }

    /**
     * The empty transcript's offers: with no API key for the Editora Agent, a card that opens its Settings page;
     * else ways to start that fit the active file (explain it, fix its problems) and the project (review the Git
     * changes). FX thread.
     */
    void refreshEmptyState() {
        if (panel == null) {
            return;
        }
        var settings = host.settings();
        com.editora.ai.AgentProviders.Provider provider =
                com.editora.ai.AgentProviders.from(settings.getAgentProvider());
        // Not activeAgent(): that caches its first answer, and this runs before any prompt picks the agent.
        AcpAgentRegistry.AgentDef agent = session.agentIfChosen() != null
                ? session.agentIfChosen()
                : AcpAgentRegistry.from(settings.getAgentClient());
        boolean noKey = agent.inProcess()
                && provider.needsKey()
                && (settings.getAgentApiKey() == null
                        || settings.getAgentApiKey().isBlank());
        panel.setSetupNeeded(noKey ? tr("agent.empty.noKey", provider.name()) : null, ops::openAgentSettings);
        List<AgentPanel.Starter> starters = new ArrayList<>();
        EditorBuffer b = host.activeBuffer();
        Path file = b != null && host.isLocalBuffer(b) ? b.getPath() : null;
        if (file != null && file.getFileName() != null) {
            String name = file.getFileName().toString();
            AgentMention mention = new AgentMention(AgentMention.Kind.FILE, name, "", file, 0, null);
            starters.add(new AgentPanel.Starter(
                    tr("agent.starter.explain", name), tr("agent.starter.explainPrompt", name), List.of(mention)));
            starters.add(new AgentPanel.Starter(
                    tr("agent.starter.fix", name),
                    tr("agent.starter.fixPrompt", name),
                    List.of(
                            mention,
                            new AgentMention(
                                    AgentMention.Kind.PROBLEMS_FILE,
                                    tr("agent.mention.problemsIn", name),
                                    "",
                                    file,
                                    0,
                                    null))));
        }
        if (ops.projectRoot() != null) {
            starters.add(new AgentPanel.Starter(
                    tr("agent.starter.review"),
                    tr("agent.starter.reviewPrompt"),
                    List.of(new AgentMention(
                            AgentMention.Kind.GIT_DIFF, tr("agent.mention.gitChanges"), "", null, 0, null))));
        }
        panel.setStarters(starters);
    }

    /**
     * The pictures among {@code attached} (an uploaded file with a picture's extension), as the prompt card shows them
     * (docs/ade-transcript.md, "Images"). Reads nothing: each is read off the FX thread when it is shown or logged.
     */
    static List<com.editora.agent.TranscriptImage> attachedImages(List<AgentMention> attached) {
        List<com.editora.agent.TranscriptImage> out = new ArrayList<>();
        for (AgentMention m : attached) {
            Path file = m.path();
            if (m.kind() == AgentMention.Kind.UPLOAD && file != null && AgentMention.isImage(file)) {
                String name = file.getFileName() == null
                        ? file.toString()
                        : file.getFileName().toString();
                out.add(com.editora.agent.TranscriptImage.ofFile(file, name, mimeOf(name)));
            }
        }
        return out;
    }

    /** "\nAttached: Foo.java, Problems in open files" under the echoed prompt, or "" for none. Pure. */
    static String attachedLine(List<AgentMention> attached) {
        if (attached.isEmpty()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (AgentMention m : attached) {
            names.add(m.label());
        }
        return "\n" + tr("agent.attached", String.join(", ", names));
    }

    /**
     * What the @ list offers for {@code query}: the selection, the problems and the Git changes when their names
     * match, then project files and symbols from the index (searched off the FX thread). Answers on the FX thread.
     */
    void searchMentions(String query, Consumer<List<AgentMention>> then) {
        String q = query.toLowerCase(java.util.Locale.ROOT);
        List<AgentMention> fixed = new ArrayList<>();
        EditorBuffer b = host.activeBuffer();
        Path active = b != null && host.isLocalBuffer(b) ? b.getPath() : null;
        if (b != null && !b.encryption().isEncrypted()) {
            CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
            String selected = area.getSelectedText();
            if (!selected.isEmpty()) {
                int line = area.offsetToPosition(
                                        area.getSelection().getStart(),
                                        org.fxmisc.richtext.model.TwoDimensional.Bias.Forward)
                                .getMajor()
                        + 1;
                fixed.add(new AgentMention(
                        AgentMention.Kind.SELECTION,
                        tr("agent.mention.selection"),
                        bufferLabel(b) + ":" + line,
                        active,
                        line,
                        selected.length() > MAX_ATTACHMENT_CHARS
                                ? selected.substring(0, MAX_ATTACHMENT_CHARS)
                                : selected));
            }
        }
        if (active != null) {
            fixed.add(new AgentMention(
                    AgentMention.Kind.PROBLEMS_FILE,
                    tr("agent.mention.problemsIn", active.getFileName()),
                    tr("agent.mention.problemsDetail"),
                    active,
                    0,
                    null));
        }
        fixed.add(new AgentMention(
                AgentMention.Kind.PROBLEMS_PROJECT,
                tr("agent.mention.problemsOpen"),
                tr("agent.mention.problemsDetail"),
                null,
                0,
                null));
        if (ops.projectRoot() != null) {
            fixed.add(new AgentMention(
                    AgentMention.Kind.GIT_DIFF,
                    tr("agent.mention.gitChanges"),
                    tr("agent.mention.gitChangesDetail"),
                    null,
                    0,
                    null));
        }
        fixed.removeIf(m ->
                !q.isEmpty() && !m.label().toLowerCase(java.util.Locale.ROOT).contains(q));
        IndexCoordinator.Corpus corpus = ops.searchCorpus();
        if (corpus == null) {
            then.accept(fixed);
            return;
        }
        OffFx.then(MENTION_SITE, () -> indexMentions(corpus, query), answer -> {
            List<AgentMention> all = new ArrayList<>(fixed);
            if (answer.value() != null) {
                all.addAll(answer.value());
            }
            then.accept(all);
        });
    }

    /** The name the @ list's index search runs under, off the FX thread. */
    static final String MENTION_SITE = "AgentCoordinator.mentions";

    /** Files, then (for a query) symbols, from the project index. */
    static List<AgentMention> indexMentions(IndexCoordinator.Corpus corpus, String query) {
        List<AgentMention> out = new ArrayList<>();
        for (IndexCoordinator.FileHit hit : corpus.searchFiles(query, MENTION_ROWS)) {
            Path file = hit.file();
            Path parent = Path.of(hit.relativePath()).getParent();
            out.add(new AgentMention(
                    AgentMention.Kind.FILE,
                    file.getFileName() == null
                            ? hit.relativePath()
                            : file.getFileName().toString(),
                    parent == null ? "" : parent.toString(),
                    file,
                    0,
                    null));
        }
        if (!query.isBlank()) {
            for (com.editora.index.SymbolIndex.Hit hit : corpus.searchSymbols(query, MENTION_ROWS)) {
                var sym = hit.symbol();
                String where = hit.file().getFileName() + ":" + sym.line();
                out.add(new AgentMention(
                        AgentMention.Kind.SYMBOL,
                        sym.container().isEmpty() ? sym.name() : sym.container() + "." + sym.name(),
                        sym.kind().toString().toLowerCase(java.util.Locale.ROOT) + " · " + where,
                        hit.file(),
                        sym.line(),
                        null));
            }
        }
        return out;
    }

    /**
     * What each mention sends (off the FX thread): a file or a symbol as a link the agent reads; the selection, the
     * problems and the Git changes as text. {@code folder} is the session's, for the diff and for relative names.
     */
    List<AcpJson.Attachment> attachments(List<AgentMention> mentions, @Nullable Path folder) {
        return attachments(mentions, folder, true, note -> {});
    }

    /** Most bytes of a text file the user attached that are sent. */
    static final int MAX_UPLOAD_BYTES = 256 * 1024;

    /** Most bytes of an image the user attached. */
    static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    /**
     * As {@link #attachments(List, Path)}, for an agent that takes images or not ({@code images}); {@code skipped}
     * hears why a file the user attached was not sent (too large, not text, an image the agent cannot take).
     */
    List<AcpJson.Attachment> attachments(
            List<AgentMention> mentions, @Nullable Path folder, boolean images, Consumer<String> skipped) {
        return readAttachments(mentions, folder, images, skipped, ops.editorBridge(), ops.projectRoot());
    }

    /**
     * What each mention sends, read with {@code bridge} (the problems; null: none reported) and {@code projectRoot}
     * (the Git changes; null: {@code folder}'s). The IDE panel's and the ADE's composer's ({@link AdeChatPlace}), off
     * the FX thread.
     */
    static List<AcpJson.Attachment> readAttachments(
            List<AgentMention> mentions,
            @Nullable Path folder,
            boolean images,
            Consumer<String> skipped,
            com.editora.mcp.@Nullable McpBridge bridge,
            @Nullable Path projectRoot) {
        List<AcpJson.Attachment> out = new ArrayList<>();
        for (AgentMention m : mentions) {
            Path path = m.path();
            String name = path == null ? m.label() : relativeName(path, folder);
            switch (m.kind()) {
                case FILE -> {
                    if (path != null && m.line() > 0) { // a line of a file: the ADE's Jump To… (T5)
                        out.add(new AcpJson.Attachment(path.toUri() + "#L" + m.line(), name + ":" + m.line(), null));
                    } else if (path != null) {
                        out.add(new AcpJson.Attachment(path.toUri().toString(), name, null));
                    }
                }
                case SYMBOL -> {
                    if (path != null) {
                        out.add(new AcpJson.Attachment(
                                path.toUri() + "#L" + m.line(), m.label() + " (" + name + ":" + m.line() + ")", null));
                    }
                }
                case SELECTION ->
                    out.add(new AcpJson.Attachment(
                            path == null ? "editora:selection" : path.toUri() + "#L" + m.line(),
                            tr("agent.mention.selection") + " (" + m.detail() + ")",
                            m.text() == null ? "" : m.text()));
                case PROBLEMS_FILE ->
                    out.add(new AcpJson.Attachment(
                            "editora:problems/" + name,
                            m.label(),
                            problemsText(bridge, path == null ? List.of() : List.of(path))));
                case PROBLEMS_PROJECT ->
                    out.add(new AcpJson.Attachment(
                            "editora:problems", m.label(), problemsText(bridge, openFiles(bridge))));
                case UPLOAD -> {
                    if (path != null) {
                        AcpJson.Attachment a = upload(path, images, skipped);
                        if (a != null) {
                            out.add(a);
                        }
                    }
                }
                case TERMINAL ->
                    out.add(new AcpJson.Attachment(
                            "editora:terminal", m.label(), capped(m.text() == null ? "" : m.text())));
                case ISSUE ->
                    // Third-party text: sent marked as the issue's, not the user's instructions (round-2 idea 10).
                    out.add(new AcpJson.Attachment(
                            m.detail().isBlank() ? "editora:issue/" + m.line() : m.detail(),
                            m.label(),
                            capped(AdeIssues.sent(m))));
                case GIT_DIFF -> {
                    Path root = projectRoot != null ? projectRoot : folder;
                    String diff =
                            root == null ? "" : com.editora.git.GitService.workingDiffText(root, MAX_ATTACHMENT_CHARS);
                    out.add(new AcpJson.Attachment(
                            "editora:git/diff", m.label(), diff.isEmpty() ? tr("agent.mention.noGitChanges") : diff));
                }
            }
        }
        return out;
    }

    /**
     * What a file the user attached sends: an image as an image (when the agent takes them), any other file as its
     * text. Null, with the reason to {@code skipped}, for a file that is gone, too large, not text, or an image the
     * agent cannot take. Off the FX thread.
     */
    static AcpJson.@Nullable Attachment upload(Path file, boolean images, Consumer<String> skipped) {
        String name = file.getFileName() == null
                ? file.toString()
                : file.getFileName().toString();
        try {
            if (!Files.isRegularFile(file)) {
                skipped.accept(tr("agent.upload.gone", name));
                return null;
            }
            long size = Files.size(file);
            if (AgentMention.isImage(file)) {
                if (!images) {
                    skipped.accept(tr("agent.upload.noImages", name));
                    return null;
                }
                if (size > MAX_IMAGE_BYTES) {
                    skipped.accept(tr("agent.upload.tooLarge", name));
                    return null;
                }
                String mime = mimeOf(name);
                return AcpJson.Attachment.image(
                        file.toUri().toString(),
                        name,
                        mime,
                        java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(file)));
            }
            if (size > MAX_UPLOAD_BYTES) {
                skipped.accept(tr("agent.upload.tooLarge", name));
                return null;
            }
            byte[] bytes = Files.readAllBytes(file);
            if (looksBinary(bytes)) {
                skipped.accept(tr("agent.upload.notText", name));
                return null;
            }
            return new AcpJson.Attachment(
                    file.toUri().toString(), name, new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            skipped.accept(tr("agent.upload.gone", name));
            return null;
        }
    }

    /** Whether {@code bytes} look like a binary file: a NUL byte in their first 8 KiB. Pure. */
    static boolean looksBinary(byte[] bytes) {
        for (int i = 0; i < Math.min(bytes.length, 8192); i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    /** The MIME type of an image file name. Pure. */
    static String mimeOf(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (n.endsWith(".gif")) {
            return "image/gif";
        }
        if (n.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    /**
     * Saves a picture dropped as its own bytes (a web browser's) as a file of its own, its bytes as they are, in a
     * folder only this user can open, deleted when Editora exits; {@code then} hears its file (null: it could not be
     * saved), on the FX thread.
     */
    static void saveDroppedPicture(AgentPromptAssist.DroppedPicture picture, Consumer<@Nullable Path> then) {
        byte[] bytes = picture.bytes();
        OffFx.then(
                PICTURE_SITE,
                () -> {
                    Path dir = Files.createTempDirectory("editora-pasted-");
                    dir.toFile().deleteOnExit();
                    Path file = dir.resolve("dropped-" + System.currentTimeMillis() + "." + picture.extension());
                    Files.write(file, bytes);
                    file.toFile().deleteOnExit();
                    return file;
                },
                answer -> then.accept(answer.value()));
    }

    /**
     * Saves a picture pasted into the prompt as a PNG of its own, in a folder only this user can open, deleted when
     * Editora exits; {@code then} hears its file (null: it could not be saved), on the FX thread.
     */
    static void savePicture(javafx.scene.image.Image image, Consumer<@Nullable Path> then) {
        // The pixels copied here, on the FX thread (an Image is the toolkit's); encoded and written off it.
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage pixels = new java.awt.image.BufferedImage(
                Math.max(1, w), Math.max(1, h), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        javafx.scene.image.PixelReader reader = image.getPixelReader();
        if (reader != null && w > 0 && h > 0) {
            int[] argb = new int[w * h];
            reader.getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), argb, 0, w);
            pixels.setRGB(0, 0, w, h, argb, 0, w);
        }
        OffFx.then(
                PICTURE_SITE,
                () -> {
                    Path dir = Files.createTempDirectory("editora-pasted-");
                    dir.toFile().deleteOnExit();
                    Path file = dir.resolve("pasted-" + System.currentTimeMillis() + ".png");
                    javax.imageio.ImageIO.write(pixels, "png", file.toFile());
                    file.toFile().deleteOnExit();
                    return file;
                },
                answer -> then.accept(answer.value()));
    }

    /** The name a pasted picture is saved under, off the JavaFX thread. */
    static final String PICTURE_SITE = "AgentCoordinator.pastedPicture";

    private static String relativeName(Path path, @Nullable Path folder) {
        try {
            if (folder != null && path.toAbsolutePath().startsWith(folder.toAbsolutePath())) {
                return folder.toAbsolutePath().relativize(path.toAbsolutePath()).toString();
            }
        } catch (IllegalArgumentException ignored) {
            // another root: the absolute path
        }
        return path.toString();
    }

    private static List<Path> openFiles(com.editora.mcp.@Nullable McpBridge bridge) {
        List<Path> out = new ArrayList<>();
        if (bridge != null) {
            for (com.editora.mcp.McpBridge.OpenFile f : bridge.listOpenFiles()) {
                if (f.path() != null) {
                    out.add(Path.of(f.path()));
                }
            }
        }
        return out;
    }

    /** Each file's errors and warnings as "path:line:col severity: message" lines, at most a prompt's worth. */
    static String problemsText(com.editora.mcp.@Nullable McpBridge bridge, List<Path> files) {
        if (bridge == null) {
            return tr("agent.mention.noProblems");
        }
        StringBuilder sb = new StringBuilder();
        for (Path file : files) {
            for (com.editora.mcp.McpBridge.Diagnostic d : bridge.getDiagnostics(file.toString())) {
                if (sb.length() > MAX_ATTACHMENT_CHARS) {
                    return sb.append("…").toString();
                }
                sb.append(file)
                        .append(':')
                        .append(d.line())
                        .append(':')
                        .append(d.col())
                        .append(' ')
                        .append(d.severity().toLowerCase(java.util.Locale.ROOT))
                        .append(": ")
                        .append(d.message().strip())
                        .append('\n');
            }
        }
        return sb.isEmpty() ? tr("agent.mention.noProblems") : sb.toString().strip();
    }

    /** The / list: the panel's own commands, then the ones the agent offers. */
    List<AgentPanel.SlashCommand> slashCommands() {
        List<AgentPanel.SlashCommand> out = new ArrayList<>(List.of(
                new AgentPanel.SlashCommand("new", tr("agent.slash.new"), this::newSession),
                new AgentPanel.SlashCommand("model", tr("agent.slash.model"), this::pickModel),
                new AgentPanel.SlashCommand("mode", tr("agent.slash.mode"), this::pickMode),
                new AgentPanel.SlashCommand("agent", tr("agent.slash.agent"), this::pickAgentClient),
                new AgentPanel.SlashCommand("history", tr("agent.slash.history"), this::resumeSessionPicker),
                new AgentPanel.SlashCommand("review", tr("agent.slash.review"), () -> {
                    AgentChangeSets changes = session.changes();
                    AgentChangeSets.Turn last = changes == null ? null : changes.latest();
                    if (last != null) {
                        ops.reviewTurn(last);
                    } else {
                        host.setStatus(tr("status.agent.noChanges"));
                    }
                }),
                new AgentPanel.SlashCommand("undo", tr("agent.slash.undo"), () -> {
                    AgentChangeSets changes = session.changes();
                    AgentChangeSets.Turn last = changes == null ? null : changes.latest();
                    if (last != null) {
                        ops.revertTurn(last);
                    } else {
                        host.setStatus(tr("status.agent.noChanges"));
                    }
                }),
                new AgentPanel.SlashCommand("copy", tr("agent.slash.copy"), this::copyLastAnswer)));
        for (AcpJson.AvailableCommand c : session.agentCommands()) {
            if (out.stream().noneMatch(o -> o.name().equals(c.name()))) {
                out.add(new AgentPanel.SlashCommand(c.name(), c.description(), null));
            }
        }
        return out;
    }

    // --- asking the agent from elsewhere in the IDE ----------------------------------------------

    /**
     * Asks the agent {@code prompt} with {@code attached}, from somewhere else in the window (a problem, a failing
     * test, a review comment): the panel opens with the focus, and the prompt is sent, or waits for the turn that
     * runs. False, with the reason on the status line, when the agent is off.
     */
    boolean ask(String prompt, List<AgentMention> attached) {
        if (!isEnabled()) {
            host.setStatus(tr("status.agent.disabled"));
            return false;
        }
        ops.openToolWindow(true);
        panel().submit(prompt, attached);
        return true;
    }

    /** "Fix with AI Agent" on a diagnostic of {@code file} (0-based lines, as the language server sends them). */
    void fixProblem(Path file, com.editora.text.LspDiagnostic d) {
        String code =
                d.code() == null || d.code().isBlank() ? "" : " [" + d.code().strip() + "]";
        ask(
                tr(
                        "agent.ask.fixProblem",
                        relativeName(file, sessionFolderOrProject()),
                        d.startLine() + 1,
                        severityWord(d.severity()),
                        d.message().strip() + code),
                List.of(new AgentMention(
                        AgentMention.Kind.FILE,
                        file.getFileName() == null
                                ? file.toString()
                                : file.getFileName().toString(),
                        "",
                        file,
                        0,
                        null)));
    }

    /** {@code agent.fixProblemAtCaret}: the active file's problems on the caret's line, sent to the agent to fix. */
    void fixProblemAtCaret() {
        EditorBuffer b = host.activeBuffer();
        Path file = b == null || !host.isLocalBuffer(b) ? null : b.getPath();
        if (b == null || file == null) {
            host.setStatus(tr("status.agent.noProblemAtCaret"));
            return;
        }
        CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
        List<com.editora.text.LspDiagnostic> here = b.lspDiagnosticsOnLine(area.getCurrentParagraph());
        if (here.isEmpty()) {
            host.setStatus(tr("status.agent.noProblemAtCaret"));
            return;
        }
        fixProblem(file, here.get(0));
    }

    /** Most characters of a failing test's stack trace sent to the agent. */
    static final int MAX_TRACE_CHARS = 6_000;

    /** "Ask AI Agent About This Failure" on a failed test: its name, failure and stack trace. */
    void askAboutTest(com.editora.test.TestNode test) {
        ask(testPrompt(test), List.of());
    }

    /** Pure but for {@code tr}: what the agent is asked about a failed test. */
    static String testPrompt(com.editora.test.TestNode test) {
        StringBuilder sb = new StringBuilder(tr(
                "agent.ask.testFailure",
                test.className() == null ? "" : test.className(),
                test.displayName() == null ? String.valueOf(test.id()) : test.displayName()));
        String type = test.failureType();
        String message = test.failureMessage();
        if ((type != null && !type.isBlank()) || (message != null && !message.isBlank())) {
            sb.append("\n\n").append(type == null ? "" : type.strip());
            if (message != null && !message.isBlank()) {
                sb.append(type == null || type.isBlank() ? "" : ": ").append(message.strip());
            }
        }
        String trace = test.stackTrace();
        if (trace != null && !trace.isBlank()) {
            String cut = trace.length() > MAX_TRACE_CHARS ? trace.substring(0, MAX_TRACE_CHARS) + "\n…" : trace;
            sb.append("\n\n```\n").append(cut.strip()).append("\n```");
        }
        return sb.toString();
    }

    private @Nullable Path sessionFolderOrProject() {
        Path folder = session.folder();
        return folder != null ? folder : ops.projectRoot();
    }

    private static String severityWord(com.editora.text.LspDiagnostic.Severity s) {
        return tr("agent.severity." + s.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Puts {@code code} at the caret of the active editor, replacing its selection, as one undoable edit. */
    void insertCode(String code) {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.isEditable()) {
            host.setStatus(tr("status.agent.noEditorToInsert"));
            return;
        }
        CodeArea area = b.getFocusedArea() != null ? b.getFocusedArea() : b.getArea();
        area.replaceSelection(code);
        area.requestFocus();
        host.setStatus(tr("status.agent.codeInserted", code.lines().count(), b.getTitle()));
    }

    /** Pure: the name a code block's new tab gets from its fence's language, so the tab is highlighted as it. */
    static String snippetName(String language) {
        String ext = switch (language.toLowerCase(java.util.Locale.ROOT)) {
            case "python", "py" -> "py";
            case "javascript", "js", "jsx" -> "js";
            case "typescript", "ts", "tsx" -> "ts";
            case "bash", "sh", "shell", "zsh", "console" -> "sh";
            case "kotlin", "kt" -> "kt";
            case "rust", "rs" -> "rs";
            case "ruby", "rb" -> "rb";
            case "csharp", "c#", "cs" -> "cs";
            case "cpp", "c++", "cxx" -> "cpp";
            case "golang", "go" -> "go";
            case "yaml", "yml" -> "yaml";
            case "markdown", "md" -> "md";
            case "powershell", "ps1" -> "ps1";
            case "" -> "txt";
            default -> language.matches("[A-Za-z0-9]{1,10}") ? language.toLowerCase(java.util.Locale.ROOT) : "txt";
        };
        return tr("agent.code.snippetName") + "." + ext;
    }

    /** Agent: Copy Last Answer. */
    void copyLastAnswer() {
        host.setStatus(tr(panel().copyLastAnswer() ? "status.agent.answerCopied" : "status.agent.noAnswer"));
    }

    /** {@link AgentPanel}'s inline-code-path click handler: resolves a clicked span's raw text to a file
     *  (relative paths against {@link #sessionCwd()}, {@code ~} expands to the user's home — reusing
     *  {@link PathKeys#resolveUserInput}, the same resolver the Save-As prompt uses) and opens it if it
     *  exists; reports a clear status instead of silently doing nothing when it doesn't resolve to a real
     *  file (the syntactic pre-filter in {@code AgentPanel.looksLikePath} can't know that without disk I/O). */
    private void openPathCandidate(String text) {
        Path resolved = PathKeys.resolveUserInput(text, sessionCwd(), System.getProperty("user.home"));
        // Whether it exists is asked off the FX thread (PERF-01, Pauta 6.2.0).
        ExternalLinks.looked(
                "agent-path-look", () -> resolved != null && Files.exists(resolved) ? resolved : null, found -> {
                    if (found != null) {
                        ops.openPath(found);
                    } else {
                        host.setStatus(tr("status.agent.pathNotFound", text));
                    }
                });
    }

    // --- AcpClient.Host: this window's chat answers what its agent asks ------------------------------

    /** FX tasks that have applied agent events — lets a test show a burst of chunks shares one. */
    int inboxDrains() {
        return session.inboxDrains();
    }

    @Override
    public void onUsage(String updatedSessionId, AcpJson.Usage usage) {
        session.onUsage(updatedSessionId, usage);
    }

    @Override
    public void onAvailableCommands(String updatedSessionId, List<AcpJson.AvailableCommand> commands) {
        session.onAvailableCommands(updatedSessionId, commands);
    }

    @Override
    public void beforeEdits(@Nullable String sessionId, com.editora.agent.AcpEdits.Hint hint) {
        session.beforeEdits(sessionId, hint);
    }
    /** "$0.0123 · 12k / 128k tokens", or the tokens alone when the cost is unknown. Pure. */
    static String usageText(AcpJson.Usage usage) {
        String tokens = usage.size() > 0
                ? tr("agent.usage.tokensOf", compactCount(usage.used()), compactCount(usage.size()))
                : tr("agent.usage.tokens", compactCount(usage.used()));
        if (usage.costAmount() == null) {
            return tokens;
        }
        double amount = usage.costAmount();
        String money = "USD".equalsIgnoreCase(usage.currency())
                ? String.format(java.util.Locale.ROOT, amount < 0.01 ? "$%.4f" : "$%.2f", amount)
                : String.format(java.util.Locale.ROOT, "%.4f %s", amount, usage.currency());
        return money + " · " + tokens;
    }

    /** 950, 12k, 1.2M. Pure. */
    static String compactCount(long n) {
        if (n < 1_000) {
            return Long.toString(n);
        }
        if (n < 1_000_000) {
            return n < 10_000 ? String.format(java.util.Locale.ROOT, "%.1fk", n / 1_000.0) : (n / 1_000) + "k";
        }
        return String.format(java.util.Locale.ROOT, "%.1fM", n / 1_000_000.0);
    }

    @Override
    public void onSessionConfig(String updatedSessionId, AcpJson.SessionInfo info) {
        session.onSessionConfig(updatedSessionId, info);
    }

    @Override
    public void onUpdate(AcpJson.Update update) {
        session.onUpdate(update);
    }

    @Override
    public void onExit(int code) {
        session.onExit(code);
    }

    /** How long an fs request waits for the FX thread; a request that never started by then is cancelled. */
    static final long FX_TIMEOUT_MILLIS = 10_000;

    /**
     * The file an fs request names. {@link AcpClient} hands over the absolute path {@link
     * com.editora.agent.AcpFsGuard} resolved inside the session folder; anything else is refused here rather
     * than resolved against the editor's own working directory, which is not the project.
     */
    static Path sessionPath(String path) throws IOException {
        Path file;
        try {
            file = path == null || path.isBlank() ? null : Path.of(path);
        } catch (RuntimeException e) {
            file = null;
        }
        if (file == null || !file.isAbsolute()) {
            throw new IOException("Refused: not an absolute path inside the session folder: " + path);
        }
        return file.normalize();
    }

    /** Why an agent may not read or write an encrypted file (ADR 0017). */
    static final String ENCRYPTED = "This is an encrypted file; Editora does not share it with agents.";

    @Override
    public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception {
        return session.readTextFile(path, line, limit);
    }

    @Override
    public void writeTextFile(String path, @Nullable String content) throws Exception {
        session.writeTextFile(path, content);
    }

    /** The agent may edit the project, never the editor's own settings/keymaps/plugins (which can run code). */
    @Override
    public @Nullable Path writeProtectedDirectory() {
        return writeProtectedDir;
    }

    /** Sets the directory agent file writes are refused under (the editor's configuration directory). */
    void protectDirectory(Path dir) {
        this.writeProtectedDir = dir;
    }

    /**
     * How long after a permission request appears in the transcript an answer to it is ignored. It appears at no
     * moment the user chose, so a click already on its way to where it lands, or a chord pressed for something else,
     * is not an answer.
     */
    static final long PERMISSION_GRACE_NANOS = TimeUnit.MILLISECONDS.toNanos(700);

    /** The clock the grace period is measured on (a test seam). */
    LongSupplier permissionClock = System::nanoTime;

    @Override
    public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
        return session.requestPermission(title, options);
    }

    /** Asks in this window's chat (see {@link AgentSession#requestPermission(AcpJson.PermissionRequest)}). */
    @Override
    public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
        return session.requestPermission(request);
    }

    /** {@code agent.permission.allow} / {@code .allowAlways} / {@code .reject}: answers the request waiting. */
    void answerPermission(String kind) {
        if (panel == null || !panel.permissionPending()) {
            host.setStatus(tr("status.agent.noPermissionWaiting"));
        } else if (!panel.answerPermission(kind)) {
            host.setStatus(tr("status.agent.permissionNotOffered"));
        }
    }

    // --- helpers --------------------------------------------------------------------------------------

    /** The 1-based {@code line}/{@code limit} slice of {@code text} an ACP fs read may ask for (pure). */
    static String slice(String text, @Nullable Integer line, @Nullable Integer limit) {
        if (text == null) {
            return "";
        }
        if ((line == null || line <= 1) && limit == null) {
            return text;
        }
        String[] lines = text.split("\n", -1);
        int from = line == null ? 0 : Math.max(0, Math.min(lines.length, line - 1));
        int to = limit == null ? lines.length : Math.min(lines.length, from + Math.max(0, limit));
        return String.join("\n", Arrays.copyOfRange(lines, from, to));
    }

    /** The display name for {@code modelId} (falls back to the bare id if not found, empty if null). Pure. */
    static String modelDisplayName(List<AcpJson.ModelInfo> models, @Nullable String modelId) {
        if (modelId == null) {
            return "";
        }
        for (AcpJson.ModelInfo m : models) {
            if (m.modelId().equals(modelId)) {
                return m.name();
            }
        }
        return modelId;
    }

    /** The display name for {@code modeId} (falls back to the bare id if not found, empty if null). Pure. */
    static String modeDisplayName(List<AcpJson.ModeInfo> modes, @Nullable String modeId) {
        if (modeId == null) {
            return "";
        }
        for (AcpJson.ModeInfo mo : modes) {
            if (mo.id().equals(modeId)) {
                return mo.name();
            }
        }
        return modeId;
    }

    static Throwable rootCause(Throwable t) {
        while (t.getCause() != null && t != t.getCause()) {
            t = t.getCause();
        }
        return t;
    }

    private void ifAgent(Runnable action) {
        if (isEnabled()) {
            action.run();
        } else {
            host.setStatus(tr("status.agent.disabled"));
        }
    }

    /** Why a session that finished starting after it was given up was stopped: nothing to tell the user. */
    static final class Abandoned extends java.util.concurrent.CancellationException {
        private static final long serialVersionUID = 1L;

        Abandoned() {
            super("The session was given up while it started.");
        }
    }

    private void disposeClient() {
        session.dispose();
    }

    /** Window close / feature off: kill the agent process tree. */
    void shutdown() {
        disposeClient();
        for (AgentSession other : others) {
            other.dispose();
        }
        others.clear();
        lifecycleExec.shutdownNow();
    }
}
