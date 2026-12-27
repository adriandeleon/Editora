package com.editora.ui;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.config.Project;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.editor.EditorBuffer;
import com.editora.history.HistoryRevision;
import com.editora.io.DocumentWriteSequencer;
import com.editora.io.PathKeys;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import org.jspecify.annotations.Nullable;

/**
 * What every chat an ADE window runs asks of the window ({@link AdeChatPlace.Owner}): the settings, the dialogs'
 * owner, the IDE's buffers, trust, the folder's tools, and the thread that starts and stops agents. One per window,
 * shared by all its chats. What a chat reports back (busy, started, needs you, …) goes on to {@link Events}, the
 * window's session list.
 *
 * <p>Also the window-service glue the session list's flows share: a folder's changes, unsaved files under a folder,
 * the ways back's push, the New session dialog's folders, and Local History for a rewind. FX thread unless said.
 */
final class AdeChatOwner implements AdeChatPlace.Owner {

    /** What a chat reports to the window's session list; each is the {@link AdeChatPlace.Owner} method of its name. */
    interface Events {
        boolean shown(AgentSession session);

        void show(AgentSession session, boolean ask);

        void busyChanged(AgentSession session);

        void started(AgentSession session);

        void activity(AgentSession session, @Nullable String text, boolean needsYou);

        /** A live tool call update of {@code session}'s turn: the loop watch reads it (H7). */
        default void toolCall(AgentSession session, AcpJson.Update update) {}

        /** What {@code session}'s agent runs with no prompt's turn changed from {@code was}. */
        default void backgroundChanged(AgentSession session, AcpJson.Background was) {}

        void remember(AgentSession session, String acpSessionId, String cwd, String label, String agentId);

        void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn);

        void choicesChanged(AgentSession session);

        /** {@code session}'s agent refused mode {@code modeId}. */
        default void modeRefused(AgentSession session, String modeId) {}

        /** Chat {@code chatId}'s side-session tools ({@link AdeChatPlace.Owner#sessionTools}); null: none. */
        default com.editora.mcp.McpChats.@Nullable Sessions sessionTools(String chatId) {
            return null;
        }

        /** Chat {@code chatId}'s extra folders ({@link AdeChatPlace.Owner#extraFolders}). None by default. */
        default java.util.List<String> extraFolders(String chatId) {
            return java.util.List.of();
        }

        /** Chat {@code chatId}'s worktree, as its record names it; null for a chat with none. */
        default @Nullable String worktreeFolder(String chatId) {
            return null;
        }
    }

    private final WindowManager windows;
    private final SharedConfig shared;

    /** The window's project, as it is now: a refocus on another project moves it (ADE review 2026-12, L7). */
    private final Supplier<@Nullable Path> project;

    private final Supplier<@Nullable Window> window;
    private final Supplier<AdeWindow.Echo> echo;
    private final Events events;

    private final AdeHistoryRecorder history;
    private final ExecutorService lifecycle = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ade-agent-lifecycle");
        t.setDaemon(true);
        return t;
    });

    AdeChatOwner(
            WindowManager windows,
            SharedConfig shared,
            Supplier<@Nullable Path> project,
            Supplier<@Nullable Window> window,
            Supplier<AdeWindow.Echo> echo,
            Events events) {
        this.windows = windows;
        this.shared = shared;
        this.project = project;
        this.window = window;
        this.echo = echo;
        this.events = events;
        this.history = new AdeHistoryRecorder(shared, () -> Platform.runLater(windows::localHistoryChangedFromAde));
    }

    /** Stops the agents' start and stop thread, as the window closes. */
    void shutdown() {
        lifecycle.shutdown();
    }

    // --- AdeChatPlace.Owner: the window ----------------------------------------------------------------------------

    @Override
    public void saveSettings() {
        shared.saveSettings();
    }

    /**
     * Chat {@code chatId}'s own branch for the outward gate (H5): its worktree's branch, as the catalog records it;
     * null for a chat in the project folder, or while the catalog is not open. FX thread; reads no disk.
     */
    @Override
    public @Nullable String ownBranch(String chatId) {
        com.editora.session.SessionCatalog catalog =
                com.editora.session.SessionCatalogs.of(shared).ifOpen();
        if (catalog == null) {
            return null;
        }
        com.editora.session.SessionRecord r = catalog.find(chatId).orElse(null);
        String branch = r == null || r.worktreeFolder() == null ? null : r.branch();
        return branch == null || branch.isBlank() ? null : branch;
    }

    @Override
    public AdeChatPlace.FolderBridge folderBridge(Path folder, String holder) {
        // A lease: nothing is built until a tool asks, and the folder's services outlive the chat for a while.
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, holder);
        WindowlessMcpBridge home = windows.windowlessBridgeOf(lease.services());
        return new AdeChatPlace.FolderBridge(
                windows.sessionBridge(home),
                () -> {
                    home.close();
                    lease.close();
                },
                home.debugStarter());
    }

    @Override
    public com.editora.mcp.McpChats.@Nullable Sessions sessionTools(String chatId) {
        return events.sessionTools(chatId);
    }

    @Override
    public boolean ownWorktree(String chatId, Path folder) {
        return sameFolder(events.worktreeFolder(chatId), folder);
    }

    /** Whether {@code named}, a record's folder, is {@code folder}. */
    static boolean sameFolder(@Nullable String named, Path folder) {
        if (named == null || named.isBlank()) {
            return false;
        }
        try {
            return Path.of(named)
                    .toAbsolutePath()
                    .normalize()
                    .equals(folder.toAbsolutePath().normalize());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The chat's extra folders that are trusted: one that is not is asked about now, as the main folder is (G16). */
    @Override
    public java.util.List<String> extraFolders(String chatId) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String f : events.extraFolders(chatId)) {
            if (trust(Path.of(f))) {
                out.add(f);
            }
        }
        return out;
    }

    @Override
    public boolean editoraMcp() {
        return WindowMcpSupport.ensureForAde(windows, shared::getSettings);
    }

    @Override
    public CompletableFuture<Boolean> saveInIde(EditorBuffer buffer) {
        MainController owner = windows.ownerOf(buffer);
        return owner == null
                ? CompletableFuture.completedFuture(false)
                : owner.fileWorkflows.saveReportingOutcome(buffer);
    }

    @Override
    public Settings settings() {
        return shared.getSettings();
    }

    @Override
    public @Nullable Path configDir() {
        return shared.getConfigDir();
    }

    @Override
    public @Nullable Window window() {
        return window.get();
    }

    @Override
    public void status(@Nullable String text) {
        echo.get().say(text);
        chatSaid = null;
    }

    /** The chat place whose line the echo area says, and the line; null when the last line was not a chat's. */
    private @Nullable AdeChatPlace chatSaidBy;

    private @Nullable String chatSaid;

    @Override
    public void status(AdeChatPlace from, @Nullable String text) {
        echo.get().say(text);
        chatSaidBy = from;
        chatSaid = text;
    }

    /** Takes {@code text} from the echo area if it is still the line {@code from} said last. FX thread. */
    void unsay(AdeChatPlace from, String text) {
        if (from == chatSaidBy && text.equals(chatSaid)) {
            echo.get().unsay(text);
            chatSaidBy = null;
            chatSaid = null;
        }
    }

    /**
     * The chats shown changed: a chat's line goes from the echo area once {@code shown} says its chat is not shown on
     * either side, unless a line was said since (ADE re-check 2026-12-11, observation 1). FX thread.
     */
    void chatsShown(java.util.function.Predicate<AdeChatPlace> shown) {
        AdeChatPlace by = chatSaidBy;
        String text = chatSaid;
        if (by != null && text != null && !shown.test(by)) {
            echo.get().unsay(text);
            chatSaidBy = null;
            chatSaid = null;
        }
    }

    @Override
    public ExecutorService lifecycle() {
        return lifecycle;
    }

    @Override
    public AdeHistoryRecorder history() {
        return history;
    }

    @Override
    public @Nullable EditorBuffer openBuffer(Path file) {
        return windows.bufferAnywhere(file);
    }

    @Override
    public void reloadUnmodified(Path file) {
        windows.reloadUnmodifiedAnywhere(file);
    }

    @Override
    public void agentWrote(Path folder, Path file) {
        ProjectServices live = windows.projectServices().live(folder);
        if (live != null) { // a Java program running under the folder's debugger takes the edit as Settings say
            live.javaSourceWritten(
                    file,
                    DapManager.CodeReplaceMode.of(shared.getSettings().getDebugHotCodeReplace()),
                    at -> settings().isEditorConfigSupport()
                            ? com.editora.editorconfig.EditorConfig.resolveFor(at)
                                    .charset()
                            : null);
        }
    }

    @Override
    public void openInIde(Path file, int line) {
        windows.openInIde(file, line);
    }

    @Override
    public DocumentWriteSequencer.@Nullable Ticket beginDocumentWrite(Path file) {
        return shared.documentWrites().begin(file);
    }

    @Override
    public boolean trust(Path folder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        TrustPrompts.Prompt prompt = TrustPrompts.agentFolder(window(), folder);
        if (Dialogs.showAndWait(prompt.alert()).orElse(ButtonType.CANCEL) != prompt.trust()) {
            return false;
        }
        shared.getTrustStore().trust(folder);
        shared.saveTrust();
        windows.broadcastTrustChanged();
        return true;
    }

    @Override
    public void openUrl(String url) {
        windows.openUrlFromAde(url);
    }

    @Override
    public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
        TextInputDialog dialog = Dialogs.styled(new TextInputDialog(initial));
        Window w = window();
        if (w != null) {
            dialog.initOwner(w);
        }
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(label);
        Dialogs.showAndWait(dialog).ifPresent(onAccept);
    }

    // --- AdeChatPlace.Owner: what a chat reports, to the session list ---------------------------------------------

    @Override
    public boolean shown(AgentSession session) {
        return events.shown(session);
    }

    @Override
    public void show(AgentSession session, boolean ask) {
        events.show(session, ask);
    }

    @Override
    public void busyChanged(AgentSession session) {
        events.busyChanged(session);
    }

    @Override
    public void started(AgentSession session) {
        events.started(session);
    }

    @Override
    public void activity(AgentSession session, @Nullable String text, boolean needsYou) {
        events.activity(session, text, needsYou);
    }

    @Override
    public void toolCall(AgentSession session, AcpJson.Update update) {
        events.toolCall(session, update);
    }

    @Override
    public void backgroundChanged(AgentSession session, AcpJson.Background was) {
        events.backgroundChanged(session, was);
    }

    @Override
    public void remember(AgentSession session, String acpSessionId, String cwd, String label, String agentId) {
        events.remember(session, acpSessionId, cwd, label, agentId);
    }

    @Override
    public void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn) {
        events.reviewChanges(session, turn);
    }

    @Override
    public void choicesChanged(AgentSession session) {
        events.choicesChanged(session);
    }

    @Override
    public void modeRefused(AgentSession session, String modeId) {
        events.modeRefused(session, modeId);
    }

    // --- the window's services, for the session list's flows -------------------------------------------------------

    /** The folders the New session dialog offers: the window's project, the IDE's open projects, then known ones. */
    List<Path> suggestedFolders() {
        Set<Path> out = new LinkedHashSet<>();
        Path windowProject = project.get();
        if (windowProject != null) {
            out.add(windowProject);
        }
        for (MainController mc : windows.liveControllers()) {
            Path root = mc.windowProjectRoot();
            if (root != null) {
                out.add(root);
            }
        }
        for (Project p : shared.projects().list()) {
            Path root = p.rootPath();
            if (root != null) {
                out.add(root);
            }
        }
        return List.copyOf(out);
    }

    /** Local History's version of a file from before a turn, from {@code folder}'s project bucket. FX thread. */
    AdeRewind.History localHistory(@Nullable Path folder) {
        return (file, startedAt, endedAt, answer) -> {
            List<HistoryRevision> revisions = shared.historyBucket(history.bucketKey(folder))
                    .getOrDefault(PathKeys.normalizedKey(file), List.of());
            HistoryRevision picked = AdeRewind.pick(revisions, startedAt, endedAt);
            if (picked == null) {
                answer.accept(null);
                return;
            }
            shared.historyService()
                    .content(
                            picked,
                            text -> answer.accept(
                                    text == null ? null : new AdeRewind.Version(text, picked.timestamp())));
        };
    }

    /**
     * Local History for a file's History in the Diff pane (T3 of docs/ade-ide-tools.md): the copies of one file in
     * {@code folder}'s project bucket, read only when asked, and the copy filed before a restore. FX thread.
     */
    AdeFileHistory.Store fileHistory() {
        return new AdeFileHistory.Store() {
            @Override
            public List<HistoryRevision> revisions(@Nullable Path folder, Path file) {
                return List.copyOf(shared.historyBucket(history.bucketKey(folder))
                        .getOrDefault(PathKeys.normalizedKey(file), List.of()));
            }

            @Override
            public java.util.concurrent.CompletableFuture<@Nullable String> text(HistoryRevision revision) {
                java.util.concurrent.CompletableFuture<@Nullable String> text =
                        new java.util.concurrent.CompletableFuture<>();
                shared.historyService().content(revision, text::complete);
                return text;
            }

            @Override
            public void copy(@Nullable Path folder, Path file, String text, java.util.function.Consumer<Boolean> done) {
                // A copy written answers on the config writer's thread: the restore that waits on it is FX work.
                history.recordDurably(file, text, folder, HistoryRevision.REASON_RESTORE, kept -> {
                    if (Platform.isFxApplicationThread()) {
                        done.accept(kept);
                    } else {
                        Platform.runLater(() -> done.accept(kept));
                    }
                });
            }
        };
    }

    /** How many files IDE windows hold unsaved under {@code folder}. */
    int unsavedUnder(Path folder) {
        Path root = folder.toAbsolutePath().normalize();
        int n = 0;
        for (MainController mc : windows.liveControllers()) {
            for (javafx.scene.control.Tab tab : mc.editorArea.tabs()) {
                EditorBuffer buffer = MainController.bufferOf(tab);
                Path file = buffer == null ? null : buffer.getPath();
                if (buffer != null
                        && buffer.isDirty()
                        && file != null
                        && file.toAbsolutePath().normalize().startsWith(root)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** What the ways back ask of the window: the echo area, the dialogs' owner, and a push with the folder's Git. */
    AdeWaysBackFlow.Host waysBackHost() {
        return new AdeWaysBackFlow.Host() {
            @Override
            public AdeWindow.Echo echo() {
                return echo.get();
            }

            @Override
            public @Nullable Window window() {
                return window.get();
            }

            @Override
            public void push(
                    Path top,
                    String branch,
                    String upstream,
                    String remote,
                    java.util.function.Consumer<com.editora.process.ProcessRunner.Result> done) {
                ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(top, "ade:push");
                lease.services()
                        .git()
                        .runNetwork(
                                top,
                                r -> {
                                    lease.close();
                                    done.accept(r);
                                },
                                com.editora.git.GitService.pushArgs(branch, upstream, remote));
            }

            @Override
            public String branchPrefix() {
                return AgentWorktrees.prefixOf(shared.getSettings());
            }

            @Override
            public java.util.Set<String> sessionBranches() {
                return AdeChatOwner.sessionBranches(shared);
            }

            @Override
            public void mutate(
                    Path top,
                    String[] args,
                    java.util.function.Consumer<com.editora.process.ProcessRunner.Result> done) {
                // The folder's Git, as the IDE's Commit: hooks on, and in line with the folder's other Git work.
                ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(top, "ade:commit");
                lease.services()
                        .git()
                        .runWorktreeMutation(
                                top,
                                r -> {
                                    lease.close();
                                    done.accept(r);
                                },
                                args);
            }
        };
    }

    /**
     * The branches the session catalog's records name as their sessions' own: how the ADE knows a session's branch,
     * whatever prefix it was made with (G14). Empty while the catalog is not open. FX thread; reads no disk.
     */
    static java.util.Set<String> sessionBranches(SharedConfig shared) {
        com.editora.session.SessionCatalog catalog =
                com.editora.session.SessionCatalogs.of(shared).ifOpen();
        java.util.Set<String> out = new java.util.HashSet<>();
        if (catalog != null) {
            for (com.editora.session.SessionRecord r : catalog.list()) {
                String b = r.branch();
                if (b != null && !b.isBlank()) {
                    out.add(b);
                }
            }
        }
        return out;
    }

    /**
     * What commit {@code hash} of the repository at {@code folder} changed, through the folder's own {@code GitService}
     * under a lease held for the read: review mode's One commit scope (T10 of docs/ade-ide-tools.md).
     */
    void commitChanges(Path folder, String hash, java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade:diff");
        lease.services().git().commitChanges(folder, hash, result -> {
            lease.close();
            done.accept(result);
        });
    }

    /**
     * What differs under {@code folder} between trees {@code from} and {@code to}, empty for the files now, read first
     * (C10): through the folder's own {@code GitService}, as {@link #commitChanges}. FX thread.
     */
    void treeChanges(
            Path folder, String from, String to, java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
        if (to.isEmpty()) {
            com.editora.perf.OffFx.then(
                    "AdeChatOwner.filesNow", () -> new AdeTimelineTrees(AdeWorktrees.SYSTEM).now(folder), answer -> {
                        String now = answer.value();
                        if (now == null) {
                            done.accept(new com.editora.git.GitChanges.Result(
                                    List.of(), false, String.valueOf(answer.failure())));
                        } else {
                            treeChanges(folder, from, now, done);
                        }
                    });
            return;
        }
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade:diff");
        lease.services().git().treeChanges(folder, from, to, AdeTimelineTrees.GONE, result -> {
            lease.close();
            done.accept(result);
        });
    }

    /** The changes in {@code folder} since it left {@code base}, with the folder's own Git, off the FX thread. */
    void folderChanges(
            Path folder,
            com.editora.git.GitService.ChangesBase base,
            java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade:diff");
        lease.services().git().workingChanges(folder, base, result -> {
            lease.close();
            done.accept(result);
        });
    }
}
