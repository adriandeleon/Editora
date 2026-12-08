package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.LmStudioAgent;
import com.editora.ai.AiProvider;
import com.editora.config.AgentSessionHistory;
import com.editora.config.PathDisplay;
import com.editora.config.PathKeys;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.git.RelativeTime;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.io.StagedExport;
import com.editora.perf.OffFx;
import com.editora.process.PacedDrain;
import com.editora.process.ProcessRunner;
import com.editora.review.AgentPromptBlocks;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.text.EncryptedNames;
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

    /** The default agent command — Claude Code's ACP adapter (npm: {@code @zed-industries/claude-code-acp}). */
    static final String DEFAULT_COMMAND = "claude-code-acp";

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
         * The window as MCP sees it, for the Editora Agent's editor state (active file, caret, selection, open files,
         * debugger); null for a host without a window (a test's), which then sends no editor state.
         */
        default com.editora.mcp.@Nullable McpBridge editorBridge() {
            return null;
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

        /** The persisted resume history, most-recently-used first (backs the resume picker). */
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
    /** What this window's chat has shown; the panel (and any other view of the chat) draws from it. */
    private final TranscriptModel transcript = new TranscriptModel();
    /** Non-null while the chat panel is popped out into its own window; the {@link AgentPanel} node moves
     *  between the docked tool window and this stage's scene (a node lives in one scene only). */
    private @Nullable Stage detachedStage;

    private volatile @Nullable AcpClient client;
    private volatile @Nullable String sessionId;
    private volatile List<AcpJson.ModelInfo> models = List.of();
    private volatile List<AcpJson.ModeInfo> modes = List.of();
    private volatile @Nullable String currentModelId;
    private volatile @Nullable String currentModeId;
    /** The runtime-current agent client (distinct from the persisted default in Settings.agentClient):
     *  changed only by an explicit pick (switchAgentClient) or a cross-agent resume — NOT reset by a mere
     *  session teardown (disposeClient). Lazily initialized from Settings on first use (activeAgent()). */
    private volatile AcpAgentRegistry.@Nullable AgentDef activeAgent;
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
    }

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
            AcpAgentRegistry.AgentDef shown = activeAgent != null
                    ? activeAgent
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
        panel(); // the panel shows the turn, built if it was not yet
        if (!busy) {
            transcript.cancelPermissions(); // nothing waits for an answer once the turn is over
        }
        transcript.add(new TranscriptEvent.Busy(busy));
        host.refreshMenuEnablement();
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
            AcpClient c = client;
            String sid = sessionId;
            if (c != null && sid != null) {
                panel().stopRequested(); // its prompt comes back to the composer when the turn ends
                c.cancel(sid);
            }
        });
    }

    /** {@code agent.selectModel}: opens a picker over the session's available models (shared by the
     *  header label click and the palette command). */
    void pickModel() {
        ifAgent(() -> {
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
                    this::setModel);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** {@code agent.selectMode}: opens a picker over the session's available modes (shared by the header
     *  label click and the palette command). */
    void pickMode() {
        ifAgent(() -> {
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
                    this::setMode);
            picker.setOverlayHost(host.overlayHost());
            picker.show(host.window());
        });
    }

    /** Switches the running session's active model. */
    private void setModel(AcpJson.ModelInfo model) {
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            return;
        }
        c.setModel(sid, model.modelId())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err == null) {
                        currentModelId = model.modelId();
                        transcript.add(new TranscriptEvent.ModelLabel(model.name()));
                    } else {
                        host.setStatus(tr(
                                "status.agent.failed",
                                String.valueOf(rootCause(err).getMessage())));
                    }
                }));
    }

    /** Switches the running session's active mode. */
    private void setMode(AcpJson.ModeInfo mode) {
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            return;
        }
        c.setMode(sid, mode.id())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err == null) {
                        currentModeId = mode.id();
                        transcript.add(new TranscriptEvent.ModeLabel(mode.name()));
                    } else {
                        host.setStatus(tr(
                                "status.agent.failed",
                                String.valueOf(rootCause(err).getMessage())));
                    }
                }));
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
        contextForNextPrompt = withContext;
        // The Editora Agent sends a fuller editor-state block of its own (caret symbol, open files, debugger), so
        // this header would only repeat part of it.
        String context = withContext && !activeAgent().inProcess() ? activeBufferContext() : null;
        String attachedNote = attachedLine(attached);
        transcript.add(new TranscriptEvent.UserPrompt(
                text,
                context == null ? (attachedNote.isEmpty() ? null : attachedNote.strip()) : context + attachedNote,
                false));
        if (transcript.title().isEmpty()) {
            transcript.add(new TranscriptEvent.Title(sessionLabel(text)));
        }
        String composed = context == null ? text : context + "\n\n" + text;
        long now = Instant.now().getEpochSecond();
        AgentChangeSets changes = ops.agentChanges();
        if (changes != null) {
            changes.beginTurn(activeAgent().displayName());
        }
        setTurnBusy(true);
        ops.agentActivity(tr("statusbar.agent.working"), false);
        ensureSession()
                .thenCompose(sid -> {
                    // Persist for resume as soon as the session exists — before the turn completes, so a
                    // crash mid-turn still leaves the session resumable. Title (from the first prompt) is
                    // set once by the store; later prompts only bump ordering/timestamp. rememberSession
                    // mutates an ObservableList, so it must run on the FX thread regardless of which
                    // thread this stage completes on. The folder is the one the session runs in, set as it was
                    // adopted (a private one is made only as the agent starts); null once it was disposed.
                    Path folder = sessionFolder;
                    if (folder != null) {
                        Platform.runLater(() -> ops.rememberSession(
                                sid,
                                folder.toString(),
                                sessionLabel(text),
                                now,
                                activeAgent().id()));
                    }
                    AcpClient c = client; // null when the client was disposed meanwhile
                    if (c == null) {
                        return CompletableFuture.<String>failedFuture(new IOException(tr("status.agent.noSession")));
                    }
                    if (attached.isEmpty()) {
                        return c.prompt(sid, composed);
                    }
                    // Problems, a diff and the like are read from the window and git off the FX thread.
                    boolean images = c.acceptsImages();
                    return CompletableFuture.supplyAsync(
                                    () -> attachments(
                                            attached,
                                            folder,
                                            images,
                                            note -> Platform.runLater(() -> {
                                                transcript.add(new TranscriptEvent.Line(note));
                                                host.setStatus(note);
                                            })),
                                    mentionExec)
                            .thenCompose(blocks -> c.prompt(sid, composed, blocks));
                })
                .whenComplete((stopReason, error) -> Platform.runLater(() -> {
                    drainInbox(); // what the agent wrote before the turn ended is shown before its end
                    setTurnBusy(false);
                    ops.agentActivity(null, false);
                    AgentChangeSets.Turn changed = changes == null ? null : changes.endTurn();
                    if (changed != null) {
                        showTurnSummary(changed);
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
        AcpClient c = client;
        if ((c != null && c.isAlive() && sessionId != null) || projectRoot == null || ops.trustForAgent(projectRoot)) {
            return true;
        }
        host.setStatus(tr("status.agent.untrusted", projectRoot.toString()));
        return false;
    }

    /** The running client's session, starting the agent + a session on first use (off the FX thread). */
    private CompletableFuture<String> ensureSession() {
        AcpClient c = client;
        String sid = sessionId;
        if (c != null && c.isAlive() && sid != null) {
            return CompletableFuture.completedFuture(sid);
        }
        Path cwd = startFolder(); // null: a private folder, made as the agent starts
        List<AcpJson.McpServer> tools = ops.editoraTools(); // on the FX thread: it reads settings
        return openSession(cwd, (fresh, folder) -> fresh.newSession(folder, tools));
    }

    /**
     * Spawns an agent in {@code cwd} (null: a private folder of its own), initializes it and opens a session on it
     * with {@code open} (given that folder), then adopts it. An agent whose initialize or session request fails is
     * stopped: it used to be dropped still running (a refused {@code session/new} or {@code session/resume} left its
     * process for good, even past {@link #shutdown}, and on Windows its working folder could not be deleted).
     */
    private CompletableFuture<String> openSession(
            @Nullable Path cwd, BiFunction<AcpClient, Path, CompletableFuture<AcpJson.SessionInfo>> open) {
        long asked = generation.get(); // FX thread: a session that is still starting when this changes is not adopted
        Path project = ops.projectRoot(); // what the session is for: another project later ends it (finding 26)
        return spawnClient(cwd).thenCompose(spawned -> {
            AcpClient fresh = spawned.client();
            return fresh.initialize()
                    .thenCompose(init -> open.apply(fresh, spawned.folder()))
                    .thenApply(info -> adoptSession(fresh, info, asked, spawned.folder(), project))
                    .whenComplete((sid, error) -> {
                        if (error != null && client != fresh) {
                            release(fresh);
                        }
                    });
        });
    }

    /** A started agent and the folder it runs in. */
    private record Spawned(AcpClient client, Path folder) {}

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

    /** Each started agent's private folder ({@link #makePrivateFolder}), deleted when it is {@link #release}d. */
    private final Map<AcpClient, Path> privateFolders = new ConcurrentHashMap<>();

    /** Stops {@code agent}, then, once its process has ended, deletes its private folder if it has one. Any thread. */
    private void release(AcpClient agent) {
        agent.dispose();
        Path folder = privateFolders.remove(agent);
        if (folder != null) {
            agent.ended()
                    .orTimeout(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                    .whenComplete((done, late) -> StagedExport.deleteTree(folder)); // never follows a link
        }
    }

    /** Spawns + starts a fresh ACP process in {@code cwd}, else in a private folder (off the FX thread, on
     *  {@link #lifecycleExec}); completes exceptionally with {@code status.agent.startFailed} if the process won't
     *  start. Shared by the fresh-session ({@link #ensureSession}) and resume ({@link #resumeSession}) paths. */
    private CompletableFuture<Spawned> spawnClient(@Nullable Path cwd) {
        List<String> command = commandTokens();
        Map<String, String> environment;
        // The Editora Agent runs in-process: its settings are read here, on the FX thread, like the commands are.
        com.editora.agent.@Nullable AcpTransport inProcess = activeAgent().inProcess()
                ? editoraAgentTransport(cwd)
                : activeAgent().claudeCli() ? claudeCliTransport(command) : null;
        try {
            var settings = host.settings();
            environment = activeAgent() == AcpAgentRegistry.AgentDef.LMSTUDIO
                    ? LmStudioAgent.environment(
                            settings.getAiLmStudioEndpoint(),
                            settings.getAiLmStudioModel(),
                            settings.getApiKeyFor(AiProvider.LMSTUDIO))
                    : Map.of();
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(e);
        }
        return CompletableFuture.supplyAsync(
                () -> {
                    Path folder = cwd;
                    Path made = null;
                    if (folder == null) {
                        try {
                            made = makePrivateFolder();
                        } catch (IOException e) {
                            throw new CompletionException(
                                    new IOException(tr("status.agent.privateFolderFailed", e.getMessage()), e));
                        }
                        folder = made;
                    }
                    AcpClient fresh = inProcess != null
                            ? new AcpClient(inProcess, folder, this)
                            : new AcpClient(command, folder, this, environment);
                    if (made != null) {
                        privateFolders.put(fresh, made);
                    }
                    if (!fresh.start()) {
                        release(fresh);
                        throw new CompletionException(new IOException(
                                activeAgent() == AcpAgentRegistry.AgentDef.CODEX
                                        ? tr("status.ai.codexSetup")
                                        : tr("status.agent.startFailed", command.get(0))));
                    }
                    return new Spawned(fresh, folder);
                },
                lifecycleExec);
    }

    /** The Editora Agent for a new chat, configured from Settings now; its editor state is this window's. */
    private com.editora.agent.AcpTransport editoraAgentTransport(@Nullable Path cwd) {
        var settings = host.settings();
        com.editora.mcp.@Nullable McpBridge bridge = ops.editorBridge();
        com.editora.harness.AgentConfig config = com.editora.harness.AgentConfig.of(
                settings.getAgentProvider(),
                settings.getAgentEndpoint(),
                settings.getAgentModel(),
                settings.getAgentApiKey(),
                settings.getAgentCostCapUsd(),
                // Read at each prompt: "Include editor context in prompts" governs this agent too.
                () -> bridge == null || !settings.isAgentIncludeContext() || !contextForNextPrompt
                        ? com.editora.harness.EditorState.NONE
                        : com.editora.harness.EditorState.capture(bridge, cwd),
                bridge);
        Path configDir = host.configDir();
        if (configDir != null) {
            config = config.withChats(configDir.resolve(com.editora.harness.EditoraAgent.CHATS_FOLDER));
        }
        // The editor's other API keys are hidden from this agent's model like any secret it might read.
        java.util.Set<String> keys = new java.util.HashSet<>();
        List<String> known = new ArrayList<>(List.of(
                settings.getAiApiKey(),
                settings.getAiApiKeyOpenai(),
                settings.getApiKeyFor(com.editora.ai.AiProvider.LMSTUDIO)));
        for (var p : com.editora.ai.AgentProviders.all()) {
            known.add(settings.getAgentApiKey(p.id())); // the agent's keys for its other providers too
        }
        for (String key : known) {
            if (key != null && !key.isBlank()) {
                keys.add(key);
            }
        }
        config = config.withSecrets(keys);
        return new com.editora.agent.InProcessAcpTransport("editora", com.editora.harness.EditoraAgent.server(config));
    }

    /**
     * The Claude Code CLI agent for a new chat: the {@code claude} program from the command setting ({@code command},
     * its first word, found by {@link com.editora.claudecli.ClaudeCli#locate} at each start, off the FX thread), the
     * model the CLI picks, and {@link #beforeClaudeWrite} before each file it changes. FX thread.
     */
    private com.editora.agent.AcpTransport claudeCliTransport(List<String> command) {
        List<String> extra = command.size() > 1 ? List.copyOf(command.subList(1, command.size())) : List.of();
        com.editora.claudecli.ClaudeCodeAgent.Config config = new com.editora.claudecli.ClaudeCodeAgent.Config(
                () -> locateClaude(command),
                extra,
                "",
                this::beforeClaudeWrite,
                this::afterClaudeWrite,
                com.editora.claudecli.ClaudeCodeAgent::startScrubbed,
                com.editora.Os.isWindows(),
                claudeTranscripts());
        return new com.editora.agent.InProcessAcpTransport(
                "claude-cli", com.editora.claudecli.ClaudeCodeAgent.server(config));
    }

    /** Where the Claude Code CLI's chats are kept to be shown again ({@code claude-cli-chats}); null with no config. */
    private com.editora.claudecli.@Nullable ClaudeTranscript claudeTranscripts() {
        Path configDir = host.configDir();
        return configDir == null
                ? null
                : new com.editora.claudecli.ClaudeTranscript(
                        configDir.resolve(com.editora.claudecli.ClaudeTranscript.FOLDER),
                        new com.fasterxml.jackson.databind.ObjectMapper());
    }

    /** Where the {@code claude} program of {@code command} is (the setting's first word; "claude" when blank). */
    static @Nullable Path locateClaude(List<String> command) {
        String home = System.getProperty("user.home");
        return com.editora.claudecli.ClaudeCli.locate(
                command,
                com.editora.process.ProcessRunner.augmentedPath(),
                System.getenv(),
                home == null || home.isBlank() ? null : Path.of(home),
                com.editora.Os.isWindows(),
                p -> Files.isRegularFile(p));
    }

    /**
     * Before the Claude Code CLI changes {@code file} with one of its own tools (they write the disk, not a buffer):
     * the change is refused for an encrypted file, the editor's configuration, version-control metadata, a project's
     * {@code .editora} folder, and a file whose buffer holds unsaved text; otherwise the file's text goes to Local
     * History first (refused if that fails) and joins the turn's change set, so Review and Revert see it. Returns why
     * it is refused, or null. The CLI's reader side, never the FX thread.
     */
    private @Nullable String beforeClaudeWrite(Path file) {
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            return ENCRYPTED;
        }
        Path protectedDir = writeProtectedDir;
        if (protectedDir != null && com.editora.io.PathContainment.isWithin(protectedDir, file)) {
            return "Refused: " + file + " is inside the editor's configuration directory.";
        }
        if (com.editora.agent.AcpFsGuard.isVcsMetadata(file) || com.editora.agent.AcpFsGuard.isProjectConfig(file)) {
            return "Refused: " + file + " is version-control metadata or a project's .editora folder, which the editor"
                    + " does not let an agent change.";
        }
        try {
            Boolean dirty = fxCall(() -> {
                EditorBuffer open = openBuffer(file);
                return open != null && open.isDirty();
            });
            if (Boolean.TRUE.equals(dirty)) {
                return tr("agent.claudeCli.unsavedBuffer", file.toString());
            }
            String previous = null;
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                AgentFileWrites.Plan plan = AgentFileWrites.plan(file, "", ops.editorConfigCharset(file));
                previous = plan.existing() != null ? plan.previousText() : null;
                recordBeforeWrite(file, previous);
            }
            AgentChangeSets changes = ops.agentChanges();
            if (changes != null) {
                changes.beforeAgentWrite(file, previous, false);
            }
            return null;
        } catch (IOException e) {
            return e.getMessage() != null ? e.getMessage() : tr("agent.claudeCli.noHistoryCopy", file.toString());
        } catch (Exception e) {
            java.util.logging.Logger.getLogger(AgentCoordinator.class.getName())
                    .log(java.util.logging.Level.WARNING, "Claude Code CLI: the copy before a write failed", e);
            return tr("agent.claudeCli.noHistoryCopy", file.toString());
        }
    }

    /**
     * After the Claude Code CLI changed {@code file} with one of its edit tools: its open buffer, if unmodified, is
     * reloaded now. The CLI's reader side, never the FX thread.
     */
    private void afterClaudeWrite(Path file) {
        Platform.runLater(() -> ops.reloadUnmodified(file));
    }

    /** Adopts a freshly-initialized session: validates the id, promotes {@code fresh} to the live
     *  {@link #client}, stores the model/mode catalogs, and refreshes the header. Disposes {@code fresh}
     *  and throws {@code status.agent.noSession} if the info carries no session id. Returns the session id.
     *  Shared by {@link #ensureSession} and {@link #resumeSession}. */
    private String adoptSession(
            AcpClient fresh, AcpJson.SessionInfo info, long asked, Path folder, @Nullable Path project) {
        if (asked != generation.get()) {
            // Asked for before the window closed, AI was turned off, or New Session / another agent was picked:
            // its prompt must not run in a session nobody sees (MCP review 2026-11-29, finding 2).
            release(fresh);
            throw new CompletionException(new Abandoned());
        }
        if (info.sessionId() == null) {
            release(fresh);
            throw new CompletionException(new IOException(tr("status.agent.noSession")));
        }
        sessionFolder = folder;
        sessionProject = project;
        client = fresh;
        sessionId = info.sessionId();
        models = info.models();
        modes = info.modes();
        currentModelId = info.currentModelId();
        currentModeId = info.currentModeId();
        Platform.runLater(this::refreshPanelHeader);
        return info.sessionId();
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

    /** Whether a reopened chat's transcript is being replayed: its prompts are shown then. FX thread. */
    private boolean replaying;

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
            Path cwd;
            try {
                cwd = Path.of(e.cwd()).toAbsolutePath().normalize();
            } catch (RuntimeException ex) {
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
        if (entry.sessionId().equals(sessionId)) {
            host.setStatus(tr("status.agent.resumed", displayLabel(entry)));
            if (then != null) {
                then.run();
            }
            return;
        }
        // Resume must relaunch the SAME agent that created the session. If that differs from the current
        // runtime client, switch the runtime selection (and header) — but do NOT persist it: resuming an old
        // conversation is a one-off, the user's chosen default (Settings.agentClient) is unchanged.
        AcpAgentRegistry.AgentDef entryAgent = AcpAgentRegistry.from(entry.agentId());
        if (entryAgent != activeAgent()) {
            activeAgent = entryAgent;
            transcript.add(new TranscriptEvent.AgentLabel(entryAgent.displayName()));
        }
        Path cwd = Path.of(entry.cwd());
        if (!mayStartIn(cwd.equals(ops.projectRoot()) ? cwd : null)) {
            return;
        }
        disposeClient();
        transcript.clear();
        transcript.add(new TranscriptEvent.Title(entry.label()));
        setTurnBusy(true);
        replaying = true;
        List<AcpJson.McpServer> tools = ops.editoraTools();
        // A session that ran in a private folder resumes in a new one: that folder went with it.
        openSession(
                        isPrivateFolder(cwd) ? null : cwd,
                        (fresh, folder) -> fresh.resumeSession(entry.sessionId(), folder, tools))
                .whenComplete((sid, error) -> post((Runnable) () -> {
                    replaying = false; // after the replayed updates, which the inbox applies first
                    setTurnBusy(false);
                    if (error != null && rootCause(error) instanceof Abandoned) {
                        return; // a later choice replaced it: the session that is current now stays
                    }
                    if (error != null) {
                        disposeClient();
                        host.setStatus(tr(
                                "status.agent.failed",
                                String.valueOf(rootCause(error).getMessage())));
                    } else {
                        Path folder = sessionFolder; // a new private folder when it ran in one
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
                    }
                }));
    }

    /** A non-blank display title for an entry (falls back to the "Untitled session" placeholder). Pure. */
    static String displayLabel(AgentSessionHistory.Entry entry) {
        return entry.label() == null || entry.label().isBlank() ? tr("agent.untitledSession") : entry.label();
    }

    /** Pure: the picker's secondary line for a session — "<relative time> · <home-collapsed cwd>". */
    static String sessionDetail(AgentSessionHistory.Entry entry, long nowSeconds) {
        return relativeTimeLabel(entry.updatedAt(), nowSeconds) + " · " + homeCollapsed(entry.cwd());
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

    /** This repository's agent worktrees ({@code agent/…} branches) by folder, as last listed. FX thread. */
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
        ops.worktrees(root, trees -> {
            agentTrees = agentWorktrees(trees);
            refreshChats();
        });
    }

    /** The linked work trees on an {@code agent/…} branch, by their folder. Pure. */
    static Map<Path, com.editora.git.GitWorktrees.Worktree> agentWorktrees(
            List<com.editora.git.GitWorktrees.Worktree> trees) {
        Map<Path, com.editora.git.GitWorktrees.Worktree> out = new java.util.LinkedHashMap<>();
        for (com.editora.git.GitWorktrees.Worktree t : trees) {
            if (!t.main() && AgentWorktrees.isAgentBranch(t.branch())) {
                try {
                    out.put(Path.of(t.path()).toAbsolutePath().normalize(), t);
                } catch (RuntimeException notAPath) {
                    // left out
                }
            }
        }
        return out;
    }

    /** The agent worktree chat {@code entry} ran in; null for a chat of this folder's own. */
    private com.editora.git.GitWorktrees.@Nullable Worktree treeOf(AgentSessionHistory.Entry entry) {
        try {
            return agentTrees.get(Path.of(entry.cwd()).toAbsolutePath().normalize());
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
            String sid = sessionId;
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
                    if (sid.equals(sessionId)) {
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

    /** Gives the panel's Chats column its rows, its actions, and keeps it current as chats are used. FX thread. */
    private void wireChats(AgentSessionsSidebar chats) {
        chats.setDetail(e -> {
            String base = sessionDetailShort(e, Instant.now().getEpochSecond());
            com.editora.git.GitWorktrees.Worktree tree = treeOf(e);
            return tree == null ? base : worktreeDetail(tree.branch(), AgentActivity.of(Path.of(tree.path())), base);
        });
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
        panel.chats()
                .setEntries(history == null ? List.of() : chatsFor(history, ops.projectRoot(), agentTrees.keySet()));
        panel.chats().setCurrent(sessionId);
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
                Path at = Path.of(e.cwd()).toAbsolutePath().normalize();
                if (at.equals(want) || trees.contains(at)) {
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
            if (entry.sessionId().equals(sessionId)) {
                transcript.add(new TranscriptEvent.Title(title));
            }
        });
    }

    /**
     * Delete…: after the user confirms, the chat leaves the list and, for the Editora Agent, its saved copy goes
     * too. Deleting the open chat starts a new one. FX thread.
     */
    private void deleteChat(AgentSessionHistory.Entry entry) {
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
                    if (entry.sessionId().equals(sessionId)) {
                        disposeClient();
                        transcript.clear();
                    }
                    ops.forgetSession(entry.sessionId());
                    com.editora.claudecli.ClaudeTranscript transcripts =
                            AcpAgentRegistry.from(entry.agentId()).claudeCli() ? claudeTranscripts() : null;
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

    /** Pushes the current agent/model/mode display state to the panel header (after a fresh session starts). */
    private void refreshPanelHeader() {
        refreshChats();
        transcript.add(new TranscriptEvent.AgentLabel(activeAgent().displayName()));
        transcript.add(new TranscriptEvent.ModelLabel(modelDisplayName(models, currentModelId)));
        transcript.add(new TranscriptEvent.ModeLabel(modeDisplayName(modes, currentModeId)));
    }

    /** The runtime-current agent client, lazily initialized from the persisted default on first use. */
    private AcpAgentRegistry.AgentDef activeAgent() {
        AcpAgentRegistry.AgentDef a = activeAgent;
        if (a == null) {
            a = AcpAgentRegistry.from(host.settings().getAgentClient());
            activeAgent = a;
        }
        return a;
    }

    /** The active agent client's command tokens: its per-client Settings override if set, else its
     *  registry default (quote-aware; a fully-blank resolution falls back to DEFAULT_COMMAND — never
     *  actually reached in practice, since activeAgent() always resolves to a real, defaulted AgentDef). */
    private List<String> commandTokens() {
        AcpAgentRegistry.AgentDef agent = activeAgent();
        List<String> tokens = AcpAgentRegistry.commandFor(agent.id(), agentCommandOverrides());
        return tokens.isEmpty() ? List.of(DEFAULT_COMMAND) : tokens;
    }

    /** agentId -> the user's per-client command override (blank where unset). Read live from Settings. */
    private Map<String, String> agentCommandOverrides() {
        var s = host.settings();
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
        List<String> command = AcpAgentRegistry.commandFor(agentId, agentCommandOverrides());
        boolean claudeCli = AcpAgentRegistry.from(agentId).claudeCli();
        lifecycleExec.submit(() -> {
            boolean ok = claudeCli ? locateClaude(command) != null : agentAvailable(command);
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
        activeAgent = def;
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
        Path live = sessionFolder;
        if (live != null && client != null) {
            return live; // not the active file's folder now: context is named as the agent sees it (finding 26)
        }
        Path start = startFolder();
        return start != null ? start : Path.of(System.getProperty("user.home"));
    }

    /**
     * The folder a new session starts in: the project root, else the active file's folder; null with neither (it
     * then gets a private, empty folder of its own, never the home folder: finding 27). FX thread.
     */
    private @Nullable Path startFolder() {
        Path root = ops.projectRoot();
        if (root != null) {
            return root;
        }
        EditorBuffer b = host.activeBuffer();
        Path path = b == null ? null : b.getPath();
        return b != null && path != null && host.isLocalBuffer(b) && path.getParent() != null
                ? path.toAbsolutePath().getParent()
                : null;
    }

    /** The folder the live session runs in, or null without one. */
    private volatile @Nullable Path sessionFolder;

    /** This window's project when the live session was asked for (null: none). */
    private volatile @Nullable Path sessionProject;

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
        if (client == null || Objects.equals(sessionProject, ops.projectRoot())) {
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
     * Ends the turn with its summary bar: Review and Undo at once, each file's line counts once worked out. An open
     * file is counted as its buffer is now (unsaved edits included); a closed one as it is on disk.
     */
    private void showTurnSummary(AgentChangeSets.Turn turn) {
        AgentChangeSets changes = ops.agentChanges();
        Runnable gone = () -> host.setStatus(tr("status.agent.turnGone"));
        long summary = transcript.turnSummary(
                turn.fileCount(),
                new TranscriptEvent.TurnActions(
                        turnAction(changes, turn, ops::keepTurn, gone),
                        turnAction(changes, turn, ops::reviewTurn, gone),
                        turnAction(changes, turn, ops::revertTurn, gone),
                        turnAction(changes, turn, ops::saveTurn, gone)));
        Map<Path, String> open = new java.util.HashMap<>();
        for (Path file : turn.before().keySet()) {
            EditorBuffer b = openBuffer(file);
            if (b != null) {
                open.put(file, b.getContent());
            }
        }
        OffFx.then(SUMMARY_SITE, () -> fileChanges(turn.before(), open), answer -> {
            List<AgentTurnSummary.FileChange> files = answer.value();
            if (files != null) {
                transcript.turnFiles(
                        summary,
                        files.stream()
                                .map(c -> new TranscriptEvent.FileChange(c.file(), c.created(), c.added(), c.removed()))
                                .toList());
            }
        });
    }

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

    /** Whether the editor's state goes with the prompt being sent (the context chip's choice). */
    private volatile boolean contextForNextPrompt = true;

    /** The commands the session's agent offers ({@code available_commands_update}). FX thread. */
    private List<AcpJson.AvailableCommand> agentCommands = List.of();

    /** Works out attachments (problems, a diff) off the FX thread; one at a time, a prompt's worth each. */
    private final ExecutorService mentionExec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "agent-attachments");
        t.setDaemon(true);
        return t;
    });

    /** Most characters an attached diff or problem list sends. */
    static final int MAX_ATTACHMENT_CHARS = 100_000;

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
        AcpAgentRegistry.AgentDef agent =
                activeAgent != null ? activeAgent : AcpAgentRegistry.from(settings.getAgentClient());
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
        List<AcpJson.Attachment> out = new ArrayList<>();
        com.editora.mcp.@Nullable McpBridge bridge = ops.editorBridge();
        for (AgentMention m : mentions) {
            Path path = m.path();
            String name = path == null ? m.label() : relativeName(path, folder);
            switch (m.kind()) {
                case FILE -> {
                    if (path != null) {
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
                case GIT_DIFF -> {
                    Path root = ops.projectRoot() != null ? ops.projectRoot() : folder;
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
                    AgentChangeSets changes = ops.agentChanges();
                    AgentChangeSets.Turn last = changes == null ? null : changes.latest();
                    if (last != null) {
                        ops.reviewTurn(last);
                    } else {
                        host.setStatus(tr("status.agent.noChanges"));
                    }
                }),
                new AgentPanel.SlashCommand("undo", tr("agent.slash.undo"), () -> {
                    AgentChangeSets changes = ops.agentChanges();
                    AgentChangeSets.Turn last = changes == null ? null : changes.latest();
                    if (last != null) {
                        ops.revertTurn(last);
                    } else {
                        host.setStatus(tr("status.agent.noChanges"));
                    }
                }),
                new AgentPanel.SlashCommand("copy", tr("agent.slash.copy"), this::copyLastAnswer)));
        for (AcpJson.AvailableCommand c : agentCommands) {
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
        return sessionFolder != null ? sessionFolder : ops.projectRoot();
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

    // --- AcpClient.Host (reader/request threads — marshal to FX here) --------------------------------

    /**
     * What the agent has sent that the FX thread has not applied yet, in arrival order: session updates
     * ({@link AcpJson.Update}) and config changes ({@link Runnable}). A reply streams as hundreds of small
     * chunks; each used to be its own task on the FX queue. They are now collected and applied by one task
     * per batch, which also joins neighbouring text chunks into a single append.
     */
    private final Queue<Object> inbox = new ConcurrentLinkedQueue<>();

    /** Applies the inbox a frame apart at most: a reply written fast does not own the FX thread. */
    private final PacedDrain inboxDrain = new PacedDrain(this::drainInbox);

    private void post(Object event) {
        inbox.add(event);
        inboxDrain.request();
    }

    private int inboxDrains;

    /** FX tasks that have applied agent events — lets a test show a burst of chunks shares one. */
    int inboxDrains() {
        return inboxDrains;
    }

    /** FX thread: applies everything received so far, in order. */
    private void drainInbox() {
        inboxDrains++;
        // A run of reply chunks, or of thought chunks, is applied as one: a reasoning model's thinking streamed one
        // FX update (and one re-set of the open thought's whole text) per chunk (AGENTUI-12).
        StringBuilder text = null;
        AcpJson.UpdateKind textKind = null;
        for (Object event = inbox.poll(); event != null; event = inbox.poll()) {
            if (event instanceof AcpJson.Update update
                    && (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE
                            || update.kind() == AcpJson.UpdateKind.AGENT_THOUGHT)) {
                if (text != null && textKind != update.kind()) {
                    flushText(textKind, text);
                    text = null;
                }
                text = (text == null ? new StringBuilder() : text).append(update.text());
                textKind = update.kind();
                continue;
            }
            if (text != null) {
                flushText(textKind, text);
                text = null;
            }
            if (event instanceof Runnable action) {
                action.run();
            } else {
                applyUpdate((AcpJson.Update) event);
            }
        }
        if (text != null) {
            flushText(textKind, text);
        }
    }

    private void flushText(AcpJson.@Nullable UpdateKind kind, StringBuilder text) {
        if (kind == AcpJson.UpdateKind.AGENT_THOUGHT) {
            transcript.add(new TranscriptEvent.Thought(text.toString()));
        } else {
            transcript.add(new TranscriptEvent.AgentText(text.toString()));
        }
    }

    @Override
    public void onUsage(String updatedSessionId, AcpJson.Usage usage) {
        post((Runnable) () -> {
            if (Objects.equals(sessionId, updatedSessionId)) {
                transcript.add(new TranscriptEvent.Usage(usageText(usage)));
                transcript.add(new TranscriptEvent.ContextUse(usage.used(), usage.size()));
            }
        });
    }

    @Override
    public void onAvailableCommands(String updatedSessionId, List<AcpJson.AvailableCommand> commands) {
        post((Runnable) () -> {
            if (Objects.equals(sessionId, updatedSessionId)) {
                agentCommands = List.copyOf(commands);
            }
        });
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
        post((Runnable) () -> {
            if (!Objects.equals(sessionId, updatedSessionId)) {
                return;
            }
            models = info.models();
            modes = info.modes();
            currentModelId = info.currentModelId();
            currentModeId = info.currentModeId();
            refreshPanelHeader();
        });
    }

    @Override
    public void onUpdate(AcpJson.Update update) {
        post(update);
    }

    private void applyUpdate(AcpJson.Update update) {
        switch (update.kind()) {
            case AGENT_MESSAGE -> transcript.add(new TranscriptEvent.AgentText(update.text()));
            case TOOL_CALL -> {
                if (update.toolCall() != null) {
                    transcript.add(new TranscriptEvent.ToolCall(update.toolCall()));
                    String step = update.toolCall().title();
                    if (step != null && !step.isBlank() && transcript.busy()) {
                        ops.agentActivity(
                                tr(
                                        "statusbar.agent.step",
                                        step.lines().findFirst().orElse(step)),
                                false);
                    }
                } else {
                    transcript.add(new TranscriptEvent.ToolLine(
                            update.text())); // an agent that names no call id gets a plain line
                }
            }
            case TOOL_CALL_UPDATE -> {
                if (update.toolCall() != null) {
                    transcript.add(new TranscriptEvent.ToolCall(update.toolCall()));
                } else if ("failed".equals(update.text())) {
                    transcript.add(new TranscriptEvent.Line("⚙ ✗ " + tr("agent.toolFailed")));
                }
            }
            case AGENT_THOUGHT -> transcript.add(new TranscriptEvent.Thought(update.text()));
            case USER_MESSAGE -> {
                // Only a chat being reopened replays prompts; an agent that echoes the one just sent is not shown
                // twice.
                if (replaying && !update.text().isBlank()) {
                    // Up recalls a reopened chat's prompts too.
                    transcript.add(new TranscriptEvent.UserPrompt(update.text(), null, true));
                }
            }
            case PLAN -> transcript.add(new TranscriptEvent.Plan(update.planEntries()));
            case MODE_CHANGED -> {
                currentModeId = update.text();
                transcript.add(new TranscriptEvent.ModeLabel(modeDisplayName(modes, update.text())));
            }
            case OTHER -> {
                // unknown updates are ignored (forward-compatible)
            }
        }
    }

    @Override
    public void onExit(int code) {
        Platform.runLater(() -> {
            drainInbox(); // the last of what it wrote, before the line that says it stopped
            AcpClient ended = client;
            client = null;
            sessionId = null;
            sessionFolder = null;
            sessionProject = null;
            // The next process has read nothing: what this one read must not let it replace a buffer (MCP review
            // 2026-11-29, finding 30).
            served.clear();
            if (ended != null && !ended.isAlive()) {
                release(ended); // its private folder, if it had one (not a process started since, still running)
            }
            if (panel != null) {
                setTurnBusy(false);
                transcript.add(new TranscriptEvent.Line(tr("agent.exited", code)));
            }
        });
    }

    /** How long an fs request waits for the FX thread; a request that never started by then is cancelled. */
    static final long FX_TIMEOUT_MILLIS = 10_000;

    /** What this session's agent was last shown of each file (by {@link PathKeys#key}); see {@link ServedText}. */
    private final ServedText served = new ServedText();

    /** Orders closed-file writes when the window supplies no app-wide sequencer (tests). */
    private final DocumentWriteSequencer localWrites = new DocumentWriteSequencer();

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

    /** FX thread: the buffer holding {@code file} — in this window, else in any other — or null. */
    private @Nullable EditorBuffer openBuffer(Path file) {
        EditorBuffer here = ops.bufferForPath(file.toString());
        return here != null ? here : ops.bufferInAnotherWindow(file);
    }

    /** Why an agent may not read or write an encrypted file (ADR 0017). */
    static final String ENCRYPTED = "This is an encrypted file; Editora does not share it with agents.";

    @Override
    public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception {
        Path file = sessionPath(path);
        String key = PathKeys.key(file);
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            throw new IOException(ENCRYPTED); // ADR 0017: neither the decrypted text nor the ciphertext
        }
        String text = fxCall(() -> {
            EditorBuffer open = openBuffer(file);
            if (open == null) {
                return null;
            }
            if (open.encryption().isEncrypted()) {
                throw new IllegalStateException(ENCRYPTED);
            }
            String live = open.getContent();
            served.served(key, live); // in the same FX turn as the read: nothing can be typed in between
            return live;
        });
        if (text == null) {
            // Decoded the way the editor opens the file, so a write can put the same encoding back.
            text = AgentFileWrites.decode(Files.readAllBytes(file), ops.editorConfigCharset(file));
            served.served(key, text);
        }
        return slice(text, line, limit);
    }

    @Override
    public void writeTextFile(String path, @Nullable String content) throws Exception {
        Path file = sessionPath(path);
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            throw new IOException(ENCRYPTED); // an agent's text would land in an encrypted file's name, unencrypted
        }
        String key = PathKeys.key(file);
        String body = content == null ? "" : content;
        // null = no buffer holds the file; "" = applied to its buffer; anything else = why it was refused. The span
        // that differs is worked out here, on the agent's thread, against the buffer's text at a version, and
        // applied on the FX thread only to that version (PERF-01, Pauta 6.2.0); worked out again when typed into.
        String refusal = null;
        String bodyLf = LineEndings.toLf(body); // what the buffer holds once it is applied
        EditorBuffer.PreparedEdit.Base base = fxCall(() -> baseOf(openBuffer(file)));
        for (int tries = 3; base != null; tries--) {
            EditorBuffer.PreparedEdit prepared = base.to(bodyLf);
            long version = base.version();
            OpenWrite attempt = fxCall(() -> {
                EditorBuffer open = openBuffer(file);
                if (open == null) {
                    return new OpenWrite(null, null);
                }
                if (open.docVersion() != version) {
                    return new OpenWrite(null, baseOf(open));
                }
                return new OpenWrite(applyToOpenBuffer(open, key, bodyLf, path, prepared), null);
            });
            refusal = attempt.refusal();
            base = attempt.again();
            if (base != null && tries <= 1) {
                refusal = "The buffer for " + path + " kept changing while the edit was applied; read it and retry.";
                break;
            }
        }
        if (refusal == null) {
            writeClosedFile(file, key, body);
        } else if (!refusal.isEmpty()) {
            throw new IOException(refusal);
        }
    }

    /**
     * FX thread: replaces the whole document of {@code open} with the agent's text — in whichever window the
     * buffer lives. Undoable and review-first: the buffer goes dirty and the user saves (one undo reverts the
     * edit); nothing is written to disk. Returns {@code ""} when applied, else the reason it was refused.
     *
     * <p>This is the one place an ACP write replaces a buffer's text.
     */
    private @Nullable String applyToOpenBuffer(
            EditorBuffer open, String key, String body, String path, EditorBuffer.PreparedEdit prepared) {
        if (!open.isEditable()) {
            return "Cannot apply an agent edit to read-only buffer " + path;
        }
        // The agent sends the whole file as it believes it to be. Text typed since it last read the buffer —
        // or unsaved text it never read at all — would be replaced without notice.
        String stale = served.check(key, open.getContent(), open.isDirty()).refusal(path, "fs/read_text_file");
        if (stale != null) {
            return stale;
        }
        // A buffer without undo (large-file mode) keeps a Local History copy first, or refuses.
        NoUndoGuard.Verdict verdict = NoUndoGuard.check(open, tr("noUndo.op.agent"));
        if (!verdict.allowed()) {
            return verdict.message();
        }
        String was = open.getContent();
        // The agent read getContent() (the whole file), so widen a narrowed buffer rather than nest the file in it.
        // The version was checked by the caller. In a Live Collab session the write is the agent's: a participant of
        // its own, named after the agent picked here.
        if (com.editora.editor.collab.BufferCollab.of(open) == null) {
            open.applyPreparedWholeText(prepared, body);
        } else {
            com.editora.editor.collab.BufferCollab.byAgent(
                    open, activeAgent().displayName(), () -> open.applyPreparedWholeText(prepared, body));
        }
        AgentChangeSets changes = ops.agentChanges();
        if (changes != null && open.getPath() != null) {
            changes.beforeAgentWrite(open.getPath(), was, true); // the turn's change set: what it was, once applied
        }
        served.served(key, body); // its own write (LF, as the buffer holds it) is text it knows
        host.setStatus(tr("status.agent.editedBuffer", open.getTitle()));
        return "";
    }

    /**
     * Agent request thread: replaces (or creates) a file no window has open. There is no undo and no review
     * step on this path, so the previous text goes to Local File History before anything is written, the
     * bytes keep the file's own encoding, byte-order mark and line endings, and the replacement is
     * conditional on the file still being what was snapshotted and on no buffer having opened it meanwhile.
     */
    private void writeClosedFile(Path file, String key, String body) throws Exception {
        AgentFileWrites.Plan plan = AgentFileWrites.plan(file, body, ops.editorConfigCharset(file));
        if (plan.existing() != null) {
            String stale = served.check(key, plan.currentText(), false).refusal(file.toString(), "fs/read_text_file");
            if (stale != null) {
                throw new IOException(stale);
            }
            recordBeforeWrite(file, plan.previousText());
        } else if (file.getParent() != null) {
            documentFiles.createDirectories(file.getParent());
        }
        BooleanSupplier stillClosed = () -> {
            try {
                return fxCall(() -> openBuffer(file) == null);
            } catch (Exception e) {
                return false;
            }
        };
        DocumentWriteSequencer.Ticket shared = ops.beginDocumentWrite(file);
        boolean written;
        try (DocumentWriteSequencer.Ticket ticket = shared != null ? shared : localWrites.begin(file)) {
            var outcome = ticket.runIfCurrent(() -> plan.existing() != null
                    ? AtomicFileWrite.replaceIfUnchanged(
                            file,
                            plan.existing(),
                            plan.replacement(),
                            () -> ticket.isCurrent() && stillClosed.getAsBoolean(),
                            documentFiles)
                    : AtomicFileWrite.writeIf(
                            file,
                            plan.replacement(),
                            () -> ticket.isCurrent()
                                    && !documentFiles.exists(file, LinkOption.NOFOLLOW_LINKS)
                                    && stillClosed.getAsBoolean(),
                            documentFiles));
            written = outcome.executed() && Boolean.TRUE.equals(outcome.value());
        }
        if (!written) {
            throw new IOException("Refused: " + file + " changed, or was opened in the editor, while this write"
                    + " was being applied. Read it again and retry.");
        }
        // Kept in the turn once written: a refused or failed write changed nothing, and a new file it refused was
        // reported by Revert as created (MCP review 2026-11-29, finding 29).
        AgentChangeSets changes = ops.agentChanges();
        if (changes != null) {
            changes.beforeAgentWrite(file, plan.existing() != null ? plan.previousText() : null, false);
        }
        served.served(key, plan.replacementText());
        // No buffer held this path (a brand-new file, or one with no tab) — open it as a background tab so
        // the user actually sees what the agent wrote, instead of it only landing on disk with no visible tab.
        Platform.runLater(() -> {
            ops.refreshProjectTree();
            ops.openBackgroundBuffer(file);
        });
    }

    /** Agent request thread: the previous text is in Local File History, durably, or the write does not happen. */
    private void recordBeforeWrite(Path file, @Nullable String previousText) throws IOException {
        CompletableFuture<Boolean> durable = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ops.recordHistory(file, previousText, durable::complete);
            } catch (RuntimeException failure) {
                durable.complete(false);
            }
        });
        boolean kept;
        try {
            kept = Boolean.TRUE.equals(durable.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            kept = false;
        } catch (ExecutionException | TimeoutException e) {
            kept = false;
        }
        if (!kept) {
            throw new IOException("Refused: could not keep a Local History copy of " + file
                    + " before replacing it, so it was left untouched.");
        }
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
        return requestPermission(new AcpJson.PermissionRequest(title == null ? "" : title, options, null));
    }

    /**
     * Asks in the transcript, not in a dialog: the window stays usable while the request waits, and the keys the user
     * is typing go on to where they were typing. The panel opens, without taking the focus, so the request is seen,
     * and the status line says one waits.
     */
    @Override
    public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
        CompletableFuture<String> f = new CompletableFuture<>();
        Platform.runLater(() -> {
            drainInbox(); // the request is asked after the text that led up to it
            ops.openToolWindow(false); // make sure the user sees what the request belongs to
            panel(); // the request is asked where the chat shows, built if it was not yet
            transcript.askPermission(request, answer -> {
                f.complete(answer);
                if (transcript.busy()) {
                    ops.agentActivity(tr("statusbar.agent.working"), false);
                }
                if (transcript.pendingPermissions() == 0) {
                    host.setStatus(null); // "answer in the AI Agent panel" is answered (AGENTUI-11)
                }
            });
            host.setStatus(tr("status.agent.permissionWaiting"));
            ops.agentActivity(tr("statusbar.agent.waiting"), true);
        });
        return f;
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

    /** FX thread: what a whole-document write to {@code open} is worked out against; null without a buffer. */
    private static EditorBuffer.PreparedEdit.@Nullable Base baseOf(@Nullable EditorBuffer open) {
        return open == null ? null : new EditorBuffer.PreparedEdit.Base(open.docVersion(), open.getContent());
    }

    /** One try at writing to an open buffer: the refusal ({@code ""} applied, null no buffer), or a newer base. */
    private record OpenWrite(@Nullable String refusal, EditorBuffer.PreparedEdit.@Nullable Base again) {}

    /**
     * Runs {@code task} on the FX thread and blocks (with a timeout) for its result — for the fs bridge, which
     * the agent calls on its own request threads. A task the FX thread has not started when the wait ends is
     * cancelled, so a request answered with a timeout is not applied afterwards (see {@link FxCall}).
     */
    private static <T> T fxCall(Supplier<T> task) throws Exception {
        return FxCall.call(task, FX_TIMEOUT_MILLIS);
    }

    private static Throwable rootCause(Throwable t) {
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

    /**
     * Counts the sessions given up ({@link #disposeClient}): a session that was still starting when it moved on is
     * stopped instead of adopted ({@link #adoptSession}). Written on the FX thread; read where a session starts.
     */
    private final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();

    /** Why a session that finished starting after it was given up was stopped: nothing to tell the user. */
    static final class Abandoned extends java.util.concurrent.CancellationException {
        private static final long serialVersionUID = 1L;

        Abandoned() {
            super("The session was given up while it started.");
        }
    }

    private void disposeClient() {
        agentCommands = List.of();
        ops.agentActivity(null, false);
        generation.incrementAndGet();
        AcpClient c = client;
        client = null;
        sessionId = null;
        sessionFolder = null;
        sessionProject = null;
        served.clear(); // the next agent process has read nothing yet
        models = List.of();
        modes = List.of();
        currentModelId = null;
        currentModeId = null;
        // activeAgent intentionally NOT reset here — it's a longer-lived runtime selection that outlives a
        // session teardown; only switchAgentClient / a cross-agent resume changes it.
        if (c != null) {
            release(c); // its private folder goes with it
        }
        if (panel != null) {
            setTurnBusy(false);
            transcript.add(new TranscriptEvent.ModelLabel(null));
            transcript.add(new TranscriptEvent.ModeLabel(null));
            transcript.add(new TranscriptEvent.Usage(null));
            // Keep showing which agent is selected.
            transcript.add(new TranscriptEvent.AgentLabel(activeAgent().displayName()));
            transcript.add(new TranscriptEvent.Plan(List.of()));
        }
    }

    /** Window close / feature off: kill the agent process tree. */
    void shutdown() {
        disposeClient();
        lifecycleExec.shutdownNow();
    }
}
