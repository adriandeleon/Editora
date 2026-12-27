package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.editorconfig.EditorConfig;
import com.editora.io.DocumentWriteSequencer;
import com.editora.mcp.McpBridge;
import com.editora.mcp.McpChats;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Where an ADE chat runs: an {@link AgentSession.Place} with no IDE window behind it (docs/ade-sessions.md). The
 * chat's agent works in its folder and reads and writes the disk there, with the rules every chat has: a file an
 * IDE window shows is read from and written to that window's buffer, and a closed file is copied to Local History
 * ({@link AdeHistoryRecorder}) before it changes. The chat keeps its own change sets ({@link AgentSession#changes}):
 * a turn summary's Keep All, Undo and Save All work here ({@link AdeTurnActions}), and Review shows the Diff pane.
 * What only a window has — tabs, the project tree, the editor's state — is absent; the
 * Editora Agent's tools reach the folder through its windowless bridge (ADE M2, {@link Owner#folderBridge}), and every
 * other agent gets Editora's MCP server, as the IDE's AI Agent panel gives it ({@link Ops#editoraTools}).
 *
 * <p>Its {@link Owner} is the ADE window's {@link AdeChatOwner}, which passes what the chat reports on to the session
 * list: that shows the chat and keeps the catalog. FX thread unless said.
 */
final class AdeChatPlace implements AgentSession.Place {

    /** What a chat's place needs from the ADE around it. */
    interface Owner {
        Settings settings();

        @Nullable
        Path configDir();

        /** The ADE window, owner of the dialogs a chat asks. */
        @Nullable
        Window window();

        /** Says {@code text} in the echo area (null clears it). */
        void status(@Nullable String text);

        /**
         * Says {@code text} in the echo area for the chat of {@code from}: the line goes when that chat is no longer
         * shown (ADE re-check 2026-12-11, observation 1).
         */
        default void status(AdeChatPlace from, @Nullable String text) {
            status(text);
        }

        /** Where agent processes start: one thread for every chat of the window. */
        ExecutorService lifecycle();

        AdeHistoryRecorder history();

        /** The buffer an IDE window holds {@code file} in, or null. */
        @Nullable
        EditorBuffer openBuffer(Path file);

        /** {@code file} changed on disk: a clean IDE buffer of it reloads. */
        void reloadUnmodified(Path file);

        /**
         * The agent of a chat in {@code folder} changed {@code file} on disk without Editora's MCP tools, whose own
         * writer says so itself: the folder's running Java program takes the edit (docs/ade-debugger.md §2h). FX thread.
         */
        default void agentWrote(Path folder, Path file) {}

        /** Opens {@code file} in an IDE window, at {@code line} (1-based, 0 for none). */
        void openInIde(Path file, int line);

        /** Orders writes of {@code file} with every other writer in the app. */
        DocumentWriteSequencer.@Nullable Ticket beginDocumentWrite(Path file);

        /** Asks whether the agent may work in {@code folder} once; true when it is trusted. */
        boolean trust(Path folder);

        void openUrl(String url);

        /** Asks for a line of text in a dialog over the ADE window; {@code onAccept} gets it when given. */
        void promptText(String title, String label, String initial, Consumer<String> onAccept);

        boolean shown(AgentSession session);

        void show(AgentSession session, boolean ask);

        void busyChanged(AgentSession session);

        /** What {@code session}'s agent runs with no prompt's turn changed ({@link AgentSession.Place#backgroundChanged}). */
        default void backgroundChanged(AgentSession session, AcpJson.Background was) {}

        void started(AgentSession session);

        void activity(AgentSession session, @Nullable String text, boolean needsYou);

        /** A live tool call update of {@code session}'s turn ({@link AgentSession.Place#toolCall}): the loop watch. */
        default void toolCall(AgentSession session, AcpJson.Update update) {}

        /** {@code session}'s mode or model changed ({@link AgentSession.Place#choicesChanged}). */
        default void choicesChanged(AgentSession session) {}

        /** {@code session}'s agent refused mode {@code modeId} ({@link AgentSession.Place#modeRefused}). */
        default void modeRefused(AgentSession session, String modeId) {}

        /**
         * The bridge a chat's agent in {@code folder} talks to (ADE M2 §2a): the folder's services, held until
         * {@link FolderBridge#close} (the agent ended). Null when there is none.
         */
        default @Nullable FolderBridge folderBridge(Path folder, String holder) {
            return null;
        }

        /**
         * What chat {@code chatId}'s agent may do with side sessions through Editora's MCP tools (docs/ade-side-sessions.md,
         * S3); null: none.
         */
        default McpChats.@Nullable Sessions sessionTools(String chatId) {
            return null;
        }

        /** Chat {@code chatId}'s extra folders that are trusted, for its agent's next start (G16). None by default. */
        default List<String> extraFolders(String chatId) {
            return List.of();
        }

        /** Whether {@code folder} is the worktree chat {@code chatId}'s record names as its own. False by default. */
        default boolean ownWorktree(String chatId, Path folder) {
            return false;
        }

        /**
         * Makes sure the app's MCP server runs for a chat's agent, started for the ADE when no IDE window runs it;
         * false when neither the MCP setting nor Give the agent Editora's tools is on, so the agent gets no Editora
         * tools (docs/ade-sessions.md, "Editora's tools"; docs/ade-harness-wants.md, H1).
         */
        default boolean editoraMcp() {
            return false;
        }

        /**
         * Shows the Diff pane on {@code session}'s agent changes: those of {@code turn}, or every one you have not
         * kept (null).
         */
        default void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn) {}

        /** Saves {@code buffer} in the IDE window that holds it; completes with whether it was written. */
        default CompletableFuture<Boolean> saveInIde(EditorBuffer buffer) {
            return CompletableFuture.completedFuture(false);
        }

        /** The chat's agent session {@code acpSessionId} exists: the catalog records it. */
        void remember(AgentSession session, String acpSessionId, String cwd, String label, String agentId);

        /**
         * Chat {@code chatId}'s own branch, which its agent may push without asking (H5, D4): its worktree's branch;
         * null for a chat with no worktree of its own. FX thread.
         */
        default @Nullable String ownBranch(String chatId) {
            return null;
        }

        /**
         * Saves the shared settings: an "Always allow in this project" answer changed them. With only the ADE open
         * nothing else would write them (ADE review round 2, P7).
         */
        void saveSettings();
    }

    /** A folder's bridge and what releases the folder's services when the chat's agent ends. */
    record FolderBridge(
            McpBridge bridge, Runnable release, @Nullable String debugStarter) {
        FolderBridge(McpBridge bridge, Runnable release) {
            this(bridge, release, null);
        }

        void close() {
            release.run();
        }
    }

    /**
     * Who the chat's agent's debug sessions are started by on the folder's debugger ({@code FolderDebugger#startedBy}):
     * its folder bridge's; null before its agent asked for the folder, or with no folder. FX thread.
     */
    @Nullable
    String debugStarter() {
        FolderBridge held = bridge;
        return held == null ? null : held.debugStarter();
    }

    private final Owner owner;
    private final @Nullable Path folder;

    /**
     * The chat's record id, which its agent's MCP relay stands for through its token: the chat's browser tools and its
     * side-session tools. Null in some tests.
     */
    private final @Nullable String chatId;

    /** The folder's bridge while the chat's agent runs; made when the agent starts. Set on the FX thread. */
    private volatile @Nullable FolderBridge bridge;

    private final Host host;
    private final Ops ops;
    private @Nullable AgentSession session;

    /** A place for a chat in {@code folder} (null: a private folder made for it as its agent starts). */
    AdeChatPlace(Owner owner, @Nullable Path folder) {
        this(owner, folder, null);
    }

    /** A place for chat {@code chatId} in {@code folder}: its agent gets the chat's browser and side-session tools. */
    AdeChatPlace(Owner owner, @Nullable Path folder, @Nullable String chatId) {
        this.owner = owner;
        this.folder = folder;
        this.chatId = chatId;
        this.host = new Host(); // after owner: Host reads it as it is made
        this.ops = new Ops();
    }

    /**
     * The token the chat's agent's relay holds ({@link McpChats}): its side-session tools answer while it is
     * registered; null while the agent runs none. FX thread.
     */
    private @Nullable String chatToken;

    /** The chat's token, held while its agent runs (tests); null for none. */
    @Nullable
    String chatTokenForTest() {
        return chatToken;
    }

    /** The chat this place is for; set once, as the session is made. */
    AgentSession bind(AgentSession chat) {
        this.session = chat;
        return chat;
    }

    /** The folder the chat works in, or null for a private one. */
    @Nullable
    Path folder() {
        return folder;
    }

    /** The chat's turn checkpoints, made on first use; null in tests with no chat id. */
    private @Nullable AdeTurnCheckpoints checkpoints;

    /**
     * The chat's turn checkpoints (docs/ade-harness-wants.md, H4), made the first time a turn starts: none for a
     * private folder, which is in no repository of the user's. A folder in no Git repository gets an object that
     * keeps nothing. FX thread.
     */
    @Nullable
    AdeTurnCheckpoints turnCheckpoints() {
        if (checkpoints == null && folder != null && chatId != null) {
            checkpoints = new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, folder, chatId);
        }
        return checkpoints;
    }

    @Override
    public CoordinatorHost host() {
        return host;
    }

    @Override
    public AgentCoordinator.Ops ops() {
        return ops;
    }

    @Override
    public @Nullable String chatId() {
        return chatId;
    }

    @Override
    public ExecutorService lifecycle() {
        return owner.lifecycle();
    }

    @Override
    public @Nullable Path writeProtectedDir() {
        return owner.configDir();
    }

    /**
     * Every ADE chat is gated on outward actions (H5 of docs/ade-harness-wants.md, D4), in every mode: its own branch
     * (its worktree's) may be pushed, anything else outward asks unless the project allows that class.
     */
    @Override
    public com.editora.agent.AgentOutward.Gate outwardGate() {
        String id = chatId;
        return new com.editora.agent.AgentOutward.Gate(id == null ? null : owner.ownBranch(id));
    }

    /**
     * What the composer attached, read as the IDE panel reads it ({@link AgentCoordinator#readAttachments}): a file
     * or a symbol as a link, a file the user picked, pasted or dropped as its text or image, the Git changes of the
     * chat's folder. Off the FX thread, one prompt at a time for every chat of the app (ADE review 2026-12-10, U4).
     */
    @Override
    public CompletableFuture<List<AcpJson.Attachment>> attachments(
            List<AgentMention> mentions, @Nullable Path folder, boolean images, Consumer<String> skipped) {
        FolderBridge held = bridge; // only one made already: a new one is made on the FX thread
        McpBridge reads = held == null ? null : held.bridge();
        Path root = this.folder != null ? this.folder : folder;
        return CompletableFuture.supplyAsync(
                () -> AgentCoordinator.readAttachments(mentions, folder, images, skipped, reads, root), ATTACHMENTS);
    }

    /** Reads what ADE prompts attach, off the FX thread: one daemon thread for the app, a prompt's worth at a time. */
    private static final ExecutorService ATTACHMENTS = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ade-attachments");
        t.setDaemon(true);
        return t;
    });

    @Override
    public boolean shown(AgentSession s) {
        return owner.shown(s);
    }

    @Override
    public void show(AgentSession s, boolean ask) {
        owner.show(s, ask);
    }

    @Override
    public void busyChanged(AgentSession s) {
        owner.busyChanged(s);
    }

    @Override
    public void backgroundChanged(AgentSession s, AcpJson.Background was) {
        owner.backgroundChanged(s, was);
    }

    @Override
    public void started(AgentSession s) {
        owner.started(s);
    }

    @Override
    public void activity(AgentSession s, @Nullable String text, boolean needsYou) {
        owner.activity(s, text, needsYou);
    }

    @Override
    public void toolCall(AgentSession s, AcpJson.Update update) {
        owner.toolCall(s, update);
    }

    @Override
    public void choicesChanged(AgentSession s) {
        owner.choicesChanged(s);
    }

    @Override
    public void modeRefused(AgentSession s, String modeId) {
        owner.modeRefused(s, modeId);
    }

    /** The ADE has no AI Agent panel: the question is the decision dock's card over the composer (M6 smoke S3, P3). */
    @Override
    public String permissionWaiting() {
        return tr("ade.status.permissionWaiting");
    }

    @Override
    public void ended(AgentSession s) {
        McpChats.unregister(chatToken); // the agent's relay ends with it: its calls are no one's
        chatToken = null;
        FolderBridge held = bridge;
        bridge = null;
        if (held != null) {
            held.close(); // the folder's services close after a while, unless a window or chat holds them
        }
    }

    /** The folder's bridge, made the first time the chat's agent asks (it starts). FX thread. */
    private @Nullable McpBridge folderBridge() {
        if (bridge == null && folder != null) {
            AgentSession s = session;
            bridge = owner.folderBridge(
                    folder, "ade:" + (s == null ? "chat" : Integer.toHexString(System.identityHashCode(s))));
        }
        FolderBridge held = bridge;
        return held == null ? null : held.bridge();
    }

    /** The window services a chat's agent uses: settings, the echo area, dialogs. No editor, no tabs. */
    private final class Host implements CoordinatorHost {

        private final RemovalUndo removalUndo = new RemovalUndo(owner::status);

        @Override
        public Settings settings() {
            return owner.settings();
        }

        @Override
        public @Nullable Path configDir() {
            return owner.configDir();
        }

        @Override
        public @Nullable Path projectRoot() {
            return folder;
        }

        @Override
        public boolean simpleModeActive() {
            return false;
        }

        @Override
        public boolean appThemeDark() {
            return Themes.isDark(owner.settings().getTheme());
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {}

        @Override
        public @Nullable EditorBuffer activeBuffer() {
            return null;
        }

        @Override
        public boolean isLocalBuffer(EditorBuffer buffer) {
            Path path = buffer.getPath();
            return path != null && Vfs.isLocal(path);
        }

        @Override
        public void setStatus(@Nullable String message) {
            owner.status(AdeChatPlace.this, message);
        }

        @Override
        public RemovalUndo removalUndo() {
            return removalUndo;
        }

        @Override
        public void setError(@Nullable String message) {
            owner.status(AdeChatPlace.this, message);
        }

        @Override
        public AutoCloseable startBackgroundTask(String label) {
            return () -> {};
        }

        @Override
        public long fileSize(Path file) {
            try {
                return Files.size(file);
            } catch (java.io.IOException e) {
                return -1;
            }
        }

        @Override
        public String bufferBaseName(EditorBuffer buffer) {
            return buffer.getTitle();
        }

        @Override
        public void requestSave() {}

        @Override
        public void save() {
            owner.saveSettings(); // an "Always" answer's rule (AgentPermissionGrants.answered)
        }

        @Override
        public void syncSettingsWindow() {}

        @Override
        public void applyAutocomplete() {}

        @Override
        public void ensurePreviewControls(EditorBuffer buffer) {}

        @Override
        public void restoreMarkdownMode(EditorBuffer buffer) {}

        @Override
        public void openExternalUrl(String url) {
            owner.openUrl(url);
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            owner.promptText(title, label, initial, onAccept);
        }

        @Override
        public OverlayHost overlayHost() {
            throw new UnsupportedOperationException("the ADE window has no editor overlays");
        }

        @Override
        public Window window() {
            Window w = owner.window();
            if (w == null) {
                throw new IllegalStateException("the ADE window is not open");
            }
            return w;
        }
    }

    /** The agent services a chat's agent uses, with no IDE window: the disk, Local History, the IDE's buffers. */
    private final class Ops implements AgentCoordinator.Ops {

        @Override
        public @Nullable Path projectRoot() {
            return folder;
        }

        @Override
        public boolean trustForAgent(Path root) {
            return owner.trust(root);
        }

        @Override
        public List<String> extraFolders() {
            String id = chatId;
            return id == null || folder == null ? List.of() : owner.extraFolders(id);
        }

        @Override
        public boolean ownWorktree() {
            String id = chatId;
            Path f = folder;
            return id != null && f != null && owner.ownWorktree(id, f);
        }

        @Override
        public @Nullable EditorBuffer bufferForPath(String path) {
            return null; // the ADE holds no buffers: bufferInAnotherWindow finds an IDE window's
        }

        @Override
        public @Nullable EditorBuffer bufferInAnotherWindow(Path file) {
            return owner.openBuffer(file);
        }

        @Override
        public void recordHistory(Path file, @Nullable String content, Consumer<Boolean> completion) {
            owner.history().recordDurably(file, content, folder, completion);
        }

        @Override
        public @Nullable String editorConfigCharset(Path file) {
            return owner.settings().isEditorConfigSupport() && Vfs.isLocal(file)
                    ? EditorConfig.resolveFor(file).charset()
                    : null;
        }

        @Override
        public DocumentWriteSequencer.@Nullable Ticket beginDocumentWrite(Path file) {
            return owner.beginDocumentWrite(file);
        }

        @Override
        public void reloadUnmodified(Path file) {
            owner.reloadUnmodified(file);
            Path in = folder;
            if (in != null) {
                owner.agentWrote(in, file);
            }
        }

        @Override
        public @Nullable McpBridge editorBridge() {
            return folderBridge(); // the folder's services, with no window (ADE M2)
        }

        /**
         * Editora's MCP server for the chat's agent: while the {@code agentEditoraTools} setting is on, started here
         * if no IDE window runs it. With the MCP setting off it is open to the ADE's chats alone, each through its own
         * token (docs/ade-harness-wants.md, H1); the chats run only in trusted folders or private ones Editora made. Its
         * {@code --root} is the chat's folder, and its token pins its calls to that folder; the chat holds the
         * folder's services while its agent runs, so the server finds the folder with no window. None for the Editora
         * Agent, whose tools are in-process (it ignores the server), and none for a private folder's chat beyond the
         * server itself. FX thread, as the session starts.
         */
        @Override
        public List<AcpJson.McpServer> editoraTools() {
            AgentSession s = session;
            Path configDir = owner.configDir();
            if (configDir == null
                    || !owner.settings().isAgentEditoraTools()
                    || (s != null && s.agent().inProcess())
                    || !owner.editoraMcp()) {
                return List.of();
            }
            folderBridge(); // the lease: the server's calls about the folder are answered from its services
            AcpJson.McpServer server = AgentOpsHost.editoraServer(configDir, folder);
            String id = chatId;
            if (id != null) {
                // The chat's browser tools on its own tab (docs/ade-browser.md, B3) and its side-session tools
                // (docs/ade-side-sessions.md, S3), through a token in the relay's environment: never its command line,
                // which any local user can read, and no other program can name the chat.
                McpChats.unregister(chatToken); // a new agent session: the old relay's token ends
                String token = McpChats.register(id, owner.sessionTools(id), folder); // its calls stay in it (H1)
                chatToken = token;
                server = server.withEnv(McpChats.TOKEN_ENV, token);
            }
            return List.of(server);
        }

        @Override
        public @Nullable AdeTurnCheckpoints turnCheckpoints() {
            return AdeChatPlace.this.turnCheckpoints();
        }

        /**
         * The user's and the project's standing instructions for the chat's agent (docs/ade-harness-wants.md, H2):
         * {@value com.editora.agent.StandingInstructions#FILE} in Editora's config folder and
         * {@value com.editora.agent.StandingInstructions#PROJECT_FILE} in the session's folder, and, for the Claude Code
         * CLI, which reads {@code CLAUDE.md} but not {@code AGENTS.md}, a pointer to the latter. Read off the FX thread
         * as the session opens. FX thread.
         */
        @Override
        public java.util.function.Function<Path, @Nullable String> standingInstructions() {
            Path configDir = owner.configDir();
            AgentSession s = session;
            boolean cli = s != null && s.agent().claudeCli();
            return f -> com.editora.agent.StandingInstructions.read(configDir, f, cli);
        }

        /**
         * The chat's side-session tools for the Editora Agent, which takes no MCP: the same service its relay's token
         * stands for with the other agents ({@link #editoraTools}), held by the agent itself, which ends with the chat's
         * place (docs/ade-side-sessions.md, S4). None for a place with no chat.
         */
        @Override
        public McpChats.@Nullable Sessions sideSessions() {
            String id = chatId;
            return id == null ? null : owner.sessionTools(id);
        }

        @Override
        public void toggleToolWindow() {}

        @Override
        public void openToolWindow(boolean focus) {}

        @Override
        public void closeToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public void refreshProjectTree() {}

        @Override
        public void openBackgroundBuffer(Path target) {} // no tabs here: the IDE shows the file when asked

        @Override
        public void openPath(Path file) {
            owner.openInIde(file, 0);
        }

        @Override
        public void openPathAt(Path file, int line) {
            owner.openInIde(file, line + 1); // the agent's line is 0-based here; the IDE's open takes it 1-based
        }

        @Override
        public void agentActivity(@Nullable String text, boolean needsYou) {
            AgentSession s = session;
            if (s != null) {
                owner.activity(s, text, needsYou);
            }
        }

        @Override
        public void rememberSession(
                String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId) {
            AgentSession s = session;
            if (s != null) {
                owner.remember(s, sessionId, cwd, candidateLabel, agentId);
            }
        }

        // A turn summary's buttons: the chat's own change sets, with no diff viewer (docs/ade-worktrees.md).

        @Override
        public void keepTurn(AgentChangeSets.Turn turn) {
            AgentSession s = session;
            if (s != null) {
                AdeTurnActions.keep(s, turn, owner::status);
            }
        }

        @Override
        public void revertTurn(AgentChangeSets.Turn turn) {
            AgentSession s = session;
            if (s != null) {
                AdeTurnActions.revert(s, turn, owner.window(), owner::status);
            }
        }

        @Override
        public void saveTurn(AgentChangeSets.Turn turn) {
            AdeTurnActions.save(turn, owner::openBuffer, owner::saveInIde, owner::status);
        }

        @Override
        public void reviewTurn(AgentChangeSets.Turn turn) {
            AgentSession s = session;
            if (s != null) {
                owner.reviewChanges(s, turn);
            }
        }

        @Override
        public void reviewFile(Path file) {
            AgentSession s = session;
            if (s != null) {
                owner.reviewChanges(s, null);
            }
        }

        @Override
        public ObservableList<AgentSessionHistory.Entry> sessionHistory() {
            return FXCollections.observableArrayList(); // the ADE lists its chats from the session catalog
        }
    }
}
