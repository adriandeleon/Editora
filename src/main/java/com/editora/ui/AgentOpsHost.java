package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import com.editora.config.AgentSessionHistory;
import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import com.editora.editor.EditorBuffer;
import com.editora.io.DocumentWriteSequencer;
import com.editora.session.SessionCatalogs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What {@link AgentCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class AgentOpsHost implements AgentCoordinator.Ops {

    @Override
    public java.util.List<com.editora.agent.AcpJson.McpServer> editoraTools() {
        if (!mc.config.getSettings().isAgentEditoraTools() || !mc.mcpSupport.mcpEnabled()) {
            return java.util.List.of();
        }
        // --root: the calls that name no file answer about this window's project, not the server's own window's.
        return java.util.List.of(editoraServer(mc.config.getConfigDir(), mc.windowProjectRoot()));
    }

    /**
     * Editora's MCP server as an agent starts it: {@code editora mcp} for this Editora's config folder, with
     * {@code --root} when the agent works in a folder ({@link com.editora.mcp.McpConnectCommand#relayCommand}). The AI
     * Agent panel's and the ADE's chats offer the same one.
     */
    static com.editora.agent.AcpJson.McpServer editoraServer(Path configDir, @Nullable Path root) {
        java.util.List<String> cmd = com.editora.mcp.McpConnectCommand.relayCommand(configDir, root);
        return new com.editora.agent.AcpJson.McpServer(
                com.editora.claudecli.ClaudeCodeAgent.EDITORA_SERVER,
                cmd.get(0),
                java.util.List.copyOf(cmd.subList(1, cmd.size())));
    }

    @Override
    public com.editora.mcp.McpBridge editorBridge() {
        return mc.mcpBridge;
    }

    @Override
    public AgentChangeSets agentChanges() {
        return mc.agentChanges;
    }

    private final MainController mc;

    AgentOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public boolean trustForAgent(Path root) {
        if (mc.config.getTrustStore().isTrusted(root)) {
            return true;
        }
        TrustPrompts.Prompt prompt = TrustPrompts.agentFolder(mc.stage, root);
        if (Dialogs.showAndWait(prompt.alert()).orElse(javafx.scene.control.ButtonType.CANCEL) != prompt.trust()) {
            return false;
        }
        mc.config.getTrustStore().trust(root);
        mc.saveTrustDecision();
        return true;
    }

    @Override
    public @Nullable Path projectRoot() {
        // This window's project, not the ProjectManager's active one (the window opened last): it is the
        // folder the agent works in and the boundary of what it may read and write.
        return mc.windowProjectRoot();
    }

    @Override
    public @Nullable EditorBuffer bufferForPath(String path) {
        return mc.mcpBridge.openBufferForPath(path);
    }

    @Override
    public @Nullable EditorBuffer bufferInAnotherWindow(Path file) {
        if (mc.windowManager != null) {
            Path key = MainController.canonicalPath(file);
            for (EditorBuffer other : mc.windowManager.buffersAtOrUnder(file)) {
                if (other.getPath() != null && PathKeys.samePath(MainController.canonicalPath(other.getPath()), key)) {
                    return other;
                }
            }
        }
        return null;
    }

    @Override
    public void reloadUnmodified(Path file) {
        EditorBuffer buffer = bufferForPath(file.toString());
        if (buffer == null) {
            buffer = bufferInAnotherWindow(file);
        }
        if (buffer == null || buffer.isDisposed() || buffer.isDirty()) {
            return; // not open, or unsaved text: the external-change check asks, as for any other change
        }
        MainController owner = mc.windowManager == null ? mc : mc.windowManager.ownerOf(buffer, mc);
        owner.fileWorkflows.reloadFromDisk(owner.tabFor(buffer), buffer, HistoryRevision.REASON_AGENT, applied -> {});
    }

    @Override
    public void recordHistory(Path file, @Nullable String content, Consumer<Boolean> completion) {
        mc.historyCoordinator.recordDurably(file, content, HistoryRevision.REASON_AGENT, completion);
    }

    @Override
    public @Nullable String editorConfigCharset(Path file) {
        return mc.editorConfigCharsetFor(file);
    }

    @Override
    public DocumentWriteSequencer.Ticket beginDocumentWrite(Path file) {
        return mc.config.shared().documentWrites().begin(file);
    }

    @Override
    public void toggleToolWindow() {
        mc.toolWindows.toggle(mc.agentToolWindow);
    }

    @Override
    public void openToolWindow(boolean focus) {
        if (focus) {
            mc.toolWindows.open(mc.agentToolWindow, true);
        } else {
            mc.toolWindows.open(mc.agentToolWindow);
        }
    }

    @Override
    public boolean toolWindowFloating() {
        return mc.toolWindows.isFloating(mc.agentToolWindow);
    }

    @Override
    public void dockToolWindow() {
        if (mc.toolWindows.isFloating(mc.agentToolWindow)) {
            mc.toolWindows.toggleFloating(mc.agentToolWindow);
        }
    }

    @Override
    public void openToolWindowDocked(boolean focus) {
        mc.toolWindows.openDocked(mc.agentToolWindow, focus);
    }

    @Override
    public void closeToolWindow() {
        mc.toolWindows.close(mc.agentToolWindow);
    }

    @Override
    public void setToolWindowAvailable(boolean available) {
        mc.toolWindows.setAvailable(mc.agentToolWindow, available);
    }

    @Override
    public void showToolWindow() {
        if (mc.agentToolWindow != null) {
            mc.toolWindows.setVisible(mc.agentToolWindow, true);
        }
    }

    @Override
    public void refreshProjectTree() {
        mc.refreshProjectTreeIfBuilt();
    }

    @Override
    public void openBackgroundBuffer(Path target) {
        mc.openBackgroundBufferAsync(target, opened -> {});
    }

    @Override
    public void openPath(@Nullable Path file) {
        mc.revealEditorBesideAgent();
        mc.fileWorkflows.openPath(file);
    }

    @Override
    public void openAgentSettings() {
        mc.settingsWindow.showAgent(mc.stage);
    }

    /** When this window's agent is worth a desktop notification. */
    private final AgentAttention attention = new AgentAttention();

    /** Posts a desktop notification (title, body); a test swaps it to see what would be posted. */
    static java.util.function.BiConsumer<String, String> poster = com.editora.terminal.DesktopNotifier::post;

    @Override
    public void agentActivity(@Nullable String text, boolean needsYou) {
        AgentActivity.@Nullable State state = text == null || text.isBlank()
                ? null
                : needsYou ? AgentActivity.State.NEEDS_YOU : AgentActivity.State.WORKING;
        Runnable publish = () -> {
            AgentActivity.set(mc.windowProjectRoot(), state);
            KeepAwake.set(this, state == AgentActivity.State.WORKING); // the IDE window's turn holds it awake too
            notifyIfAway(state);
        };
        if (javafx.application.Platform.isFxApplicationThread()) {
            publish.run();
        } else {
            javafx.application.Platform.runLater(publish);
        }
        if (javafx.application.Platform.isFxApplicationThread()) {
            mc.statusBar.setAgentActivity(text, needsYou);
        } else {
            javafx.application.Platform.runLater(() -> mc.statusBar.setAgentActivity(text, needsYou));
        }
    }

    /**
     * A desktop notification when this window's agent asks you something or ends its turn while you are in another
     * window (the {@code agentNotify} setting).
     */
    private void notifyIfAway(AgentActivity.@Nullable State state) {
        notifyIfAway(state, mc.stage == null || mc.stage.isFocused() || mc.agentCoordinator.detachedFocused());
    }

    /** {@link #notifyIfAway(AgentActivity.State)} with the window's focus given (tests). */
    void notifyIfAway(AgentActivity.@Nullable State state, boolean focused) {
        AgentAttention.Notice notice = attention.next(state, focused);
        if (notice == null || !mc.config.getSettings().isAgentNotify()) {
            return;
        }
        Path root = mc.windowProjectRoot();
        String where = root == null || root.getFileName() == null
                ? tr("agent.notify.titleNoProject")
                : tr("agent.notify.title", root.getFileName().toString());
        poster.accept(
                where, tr(notice == AgentAttention.Notice.NEEDS_YOU ? "agent.notify.needsYou" : "agent.notify.done"));
    }

    @Override
    public void openCodeTab(String code, String language) {
        com.editora.editor.EditorBuffer buffer = new com.editora.editor.EditorBuffer();
        buffer.setDisplayName(AgentCoordinator.snippetName(language));
        buffer.getArea().replaceText(code);
        mc.revealEditorBesideAgent();
        mc.addBuffer(buffer, true);
    }

    @Override
    public IndexCoordinator.@Nullable Corpus searchCorpus() {
        return mc.indexCoordinator.corpus();
    }

    @Override
    public void saveTurn(AgentChangeSets.Turn turn) {
        AgentTurnSaves.save(
                turn.before().keySet(), mc::openBufferFor, mc.fileWorkflows::saveReportingOutcome, mc::setStatus);
    }

    @Override
    public void keepTurn(AgentChangeSets.Turn turn) {
        mc.agentReview().keepFiles(turn.before().keySet());
    }

    @Override
    public void reviewFile(java.nio.file.Path file) {
        java.nio.file.Path wanted = file.toAbsolutePath().normalize();
        java.util.Map<java.nio.file.Path, @org.jspecify.annotations.Nullable String> one = new java.util.HashMap<>();
        mc.agentChanges.sinceReview().forEach((path, was) -> {
            if (path.toAbsolutePath().normalize().equals(wanted)) {
                one.put(path, was);
            }
        });
        if (one.isEmpty()) {
            openPath(file); // reviewed already, or not the agent's: the file itself, beside the chat
            return;
        }
        mc.revealEditorBesideAgent();
        mc.diffCoordinator.openAgentChangesSinceReview(one);
    }

    @Override
    public void reviewTurn(AgentChangeSets.Turn turn) {
        mc.revealEditorBesideAgent();
        mc.diffCoordinator.openAgentChanges(turn);
    }

    @Override
    public void revertTurn(AgentChangeSets.Turn turn) {
        mc.diffCoordinator.revertTurn(turn);
    }

    @Override
    public void openPathAt(Path file, int line) {
        mc.revealEditorBesideAgent();
        mc.openAndNavigate(file, line);
    }

    @Override
    public void worktrees(Path root, java.util.function.Consumer<List<com.editora.git.GitWorktrees.Worktree>> found) {
        if (!mc.git.isEnabled()) {
            found.accept(List.of());
            return;
        }
        mc.git.service().worktrees(root, found);
    }

    @Override
    public void startWorktreeChat(Path root, AgentWorktrees.Place place, String task) {
        GitBranchCoordinator branches = mc.gitWindows.branches;
        branches.addWorktree(root, place.folder().toString(), place.branch(), true, () -> {
            // A checkout of a trusted project's own repository is trusted with it: no second question.
            if (mc.config.getTrustStore().isTrusted(root)) {
                mc.config.getTrustStore().trust(place.folder());
                mc.saveTrustDecision();
            }
            branches.openWorktree(place.folder().toString());
            WindowManager windows = mc.windowManager;
            if (windows != null) {
                windows.applyAgentLaunch(place.folder(), true, task, false);
            }
            mc.setStatus(tr("status.agent.worktreeStarted", place.branch()));
        });
    }

    @Override
    public void countInAde(Path root, java.util.function.IntConsumer then) {
        com.editora.config.SharedConfig shared = mc.config.shared();
        List<com.editora.config.Project> projects = shared.projects().list();
        SessionCatalogs.of(shared).run(catalog -> {
            int n = AdeProjects.countIn(new AdeProjects.Matcher(projects), root, catalog.list());
            javafx.application.Platform.runLater(() -> then.accept(n));
        });
    }

    @Override
    public void sessionWorktrees(java.util.function.Consumer<java.util.Set<Path>> found) {
        SessionCatalogs.of(mc.config.shared())
                .run(catalog -> {
                    java.util.Set<Path> out = new java.util.HashSet<>();
                    for (com.editora.session.SessionRecord r : catalog.list()) {
                        String tree = r.worktreeFolder();
                        if (tree != null && !tree.isBlank()) {
                            try {
                                out.add(Path.of(tree).toAbsolutePath().normalize());
                            } catch (RuntimeException notAPath) {
                                // a record written on another OS names no folder here
                            }
                        }
                    }
                    javafx.application.Platform.runLater(() -> found.accept(out));
                })
                .whenComplete((done, failure) -> {
                    if (failure
                            != null) { // no catalog: only the IDE's own worktree chats are listed, never none at all
                        javafx.application.Platform.runLater(() -> found.accept(java.util.Set.of()));
                    }
                });
    }

    @Override
    public void sideSessionParents(java.util.function.Consumer<java.util.Map<String, String>> then) {
        SessionCatalogs.of(mc.config.shared()).run(catalog -> {
            java.util.Map<String, String> parents = new java.util.HashMap<>();
            for (com.editora.session.SessionRecord r : catalog.list()) {
                String acp = r.acpSessionId();
                String parentId = r.parentId();
                if (acp != null && parentId != null) {
                    // Its title as the ADE's sidebar shows it, without loading the sidebar's class in the IDE.
                    catalog.find(parentId)
                            .ifPresent(p ->
                                    parents.put(acp, p.title().isBlank() ? tr("ade.session.untitled") : p.title()));
                }
            }
            javafx.application.Platform.runLater(() -> then.accept(parents));
        });
    }

    @Override
    public void openAde() {
        WindowManager windows = mc.windowManager;
        if (windows != null) {
            windows.openAde(mc.windowProjectRoot()); // as Window > Open ADE: on this window's project
        }
    }

    @Override
    public void openWorktreeChat(Path folder) {
        mc.gitWindows.branches.openWorktree(folder.toString());
        WindowManager windows = mc.windowManager;
        if (windows != null) {
            windows.applyAgentLaunch(folder, true, null, true);
        }
    }

    @Override
    public void moveChatToWorktree(Path root, AgentWorktrees.Place place, Runnable moved) {
        GitBranchCoordinator branches = mc.gitWindows.branches;
        branches.moveChangesToNewWorktree(root, place.folder(), place.branch(), () -> {
            // A checkout of a trusted project's own repository is trusted with it: no second question.
            if (mc.config.getTrustStore().isTrusted(root)) {
                mc.config.getTrustStore().trust(place.folder());
                mc.saveTrustDecision();
            }
            moved.run();
            branches.openWorktree(place.folder().toString());
            WindowManager windows = mc.windowManager;
            if (windows != null) {
                windows.applyAgentLaunch(place.folder(), true, null, true);
            }
        });
    }

    @Override
    public int unsavedFiles() {
        int n = 0;
        for (javafx.scene.control.Tab tab : mc.editorArea.tabs()) {
            com.editora.editor.EditorBuffer buffer = MainController.bufferOf(tab);
            if (buffer != null && buffer.isDirty() && buffer.getPath() != null) {
                n++;
            }
        }
        return n;
    }

    @Override
    public int unsavedFilesIn(Path folder) {
        WindowManager windows = mc.windowManager;
        MainController there = windows == null ? null : windows.controllerFor(folder);
        if (there == null) {
            return 0;
        }
        int n = 0;
        for (javafx.scene.control.Tab tab : there.editorArea.tabs()) {
            com.editora.editor.EditorBuffer buffer = MainController.bufferOf(tab);
            if (buffer != null && buffer.isDirty() && buffer.getPath() != null) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void localBranches(Path root, java.util.function.Consumer<java.util.Set<String>> found) {
        if (!mc.git.isEnabled()) {
            found.accept(java.util.Set.of());
            return;
        }
        mc.git.service().branches(root, b -> {
            java.util.Set<String> names = new java.util.HashSet<>();
            b.local().forEach(info -> names.add(info.name()));
            found.accept(names);
        });
    }

    @Override
    public void mergeWorktreeChat(Path root, com.editora.git.GitWorktrees.Worktree tree, String message) {
        mc.gitWindows.branches.commitThenMerge(root, currentBranch(), Path.of(tree.path()), tree.branch(), message);
    }

    @Override
    public void removeWorktreeChat(Path root, com.editora.git.GitWorktrees.Worktree tree) {
        WindowManager windows = mc.windowManager;
        if (windows != null && !windows.closeWindowFor(Path.of(tree.path()))) {
            return; // its window asked about unsaved work, and the user kept it open
        }
        mc.gitWindows.branches.removeWorktree(root, tree, () -> mc.agentCoordinator.refreshWorktrees());
    }

    @Override
    public String currentBranch() {
        return mc.gitWindows.branches.currentBranch();
    }

    @Override
    public boolean showLiveChatElsewhere(String sessionId) {
        WindowManager windows = mc.windowManager;
        return windows != null && windows.showLiveChatElsewhere(sessionId, mc);
    }

    @Override
    public void renameSession(String sessionId, String label) {
        // agent-sessions.json is kept as a mirror for a build without the catalog (docs/ade-sessions.md).
        mc.config.shared().agentSessions(history -> history.rename(sessionId, label));
        renameInCatalog(mc.config.shared(), sessionId, label);
    }

    @Override
    public void forgetSession(String sessionId) {
        mc.config.shared().agentSessions(history -> history.remove(sessionId));
        forgetInCatalog(mc.config.shared(), sessionId);
    }

    @Override
    public void rememberSession(String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId) {
        // The history's first read runs on a thread of its own (PERF-01, Pauta 6.2.0); the entry lands after it.
        mc.config
                .shared()
                .agentSessions(history -> history.remember(sessionId, cwd, candidateLabel, updatedAt, agentId));
        rememberInCatalog(mc.config.shared(), sessionId, cwd, candidateLabel, agentId);
    }

    /**
     * Records an IDE chat in the session catalog, which the Chats list and the ADE's sidebar show
     * (docs/ade-sessions.md): its record is found by its agent session id and touched, or added. A chat remembered
     * in another folder than its record's (moved into a worktree) now works there. One task on the catalog's
     * ordered chain, so a second remember of the same chat (a resume, then its first prompt) finds the first one's
     * record. Off the FX thread; the catalog opens on the first chat remembered, never at startup.
     */
    static void rememberInCatalog(
            com.editora.config.SharedConfig shared, String sessionId, String cwd, String label, String agentId) {
        long now = System.currentTimeMillis();
        String folder = AgentCoordinator.isPrivateFolder(Path.of(cwd)) ? "" : cwd;
        SessionCatalogs.of(shared).run(catalog -> {
            var known = catalog.findByAcpSessionId(sessionId);
            if (known.isPresent()) {
                catalog.update(known.get().id(), r -> {
                    var touched = r.withUpdatedAt(now);
                    return movedTo(r, folder) ? touched.withWorktree(folder, r.branch(), r.baseBranch()) : touched;
                });
            } else {
                catalog.add(com.editora.session.SessionRecord.create(agentId, folder, label, now)
                        .withAcpSessionId(sessionId));
            }
        });
    }

    /** Whether {@code record} was remembered in {@code folder}, another real folder than the one it works in. Pure. */
    static boolean movedTo(com.editora.session.SessionRecord record, String folder) {
        if (folder.isEmpty()) {
            return false; // a private folder: resumed in a new one, the chat stays where it was
        }
        String was = com.editora.session.CatalogChats.folderOf(record);
        try {
            return was.isEmpty()
                    || !Path.of(was)
                            .toAbsolutePath()
                            .normalize()
                            .equals(Path.of(folder).toAbsolutePath().normalize());
        } catch (RuntimeException notAPath) {
            return true;
        }
    }

    /** Gives the catalog's record of agent session {@code sessionId} the title {@code label}. Off the FX thread. */
    static void renameInCatalog(com.editora.config.SharedConfig shared, String sessionId, String label) {
        SessionCatalogs.of(shared)
                .run(catalog -> catalog.findByAcpSessionId(sessionId).ifPresent(r -> catalog.rename(r.id(), label)));
    }

    /** Deletes the catalog's record of agent session {@code sessionId} (Delete… in the Chats list). Off FX. */
    static void forgetInCatalog(com.editora.config.SharedConfig shared, String sessionId) {
        SessionCatalogs.of(shared)
                .run(catalog -> catalog.findByAcpSessionId(sessionId).ifPresent(r -> catalog.delete(r.id())));
    }

    @Override
    public ObservableList<AgentSessionHistory.Entry> sessionHistory() {
        ObservableList<AgentSessionHistory.Entry> chats =
                SessionCatalogs.of(mc.config.shared()).chatsIfListed();
        if (chats != null) {
            return chats;
        }
        // Not listed yet: empty for now, never a read here. The listing starts; withSessionHistory waits for it.
        SessionCatalogs.of(mc.config.shared()).chats(listed -> {});
        return FXCollections.observableArrayList();
    }

    @Override
    public void withSessionHistory(Consumer<ObservableList<AgentSessionHistory.Entry>> then) {
        SessionCatalogs.of(mc.config.shared()).chats(then);
    }
}
