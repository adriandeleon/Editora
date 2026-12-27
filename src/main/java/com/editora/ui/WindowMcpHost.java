package com.editora.ui;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Tab;

import com.editora.command.CommandRegistry;
import com.editora.diff.DiffModels;
import com.editora.editor.EditorBuffer;
import com.editora.history.HistoryService;
import com.editora.lsp.LspManager;
import org.jspecify.annotations.Nullable;

/**
 * What {@link WindowMcpBridge} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class WindowMcpHost implements WindowMcpBridge.Host {

    private final MainController mc;

    WindowMcpHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public @Nullable AdeAppCalls apps() {
        WindowManager windows = mc.windowManager;
        return windows == null ? null : windows.appCalls;
    }

    @Override
    public OverlayHost overlayHost() {
        return mc.overlayHost;
    }

    @Override
    public @org.jspecify.annotations.Nullable EditorBuffer openBackgroundBuffer(java.nio.file.Path file) {
        return mc.openBackgroundBuffer(file);
    }

    @Override
    public com.editora.dap.@org.jspecify.annotations.Nullable DapManager debugManager() {
        return mc.debugCoordinator == null
                ? null
                : mc.debugCoordinator.sessions().focused().dap;
    }

    @Override
    public boolean breakpointsOn(java.nio.file.Path file) {
        return mc.debugCoordinator != null && mc.debugCoordinator.mapFollow.cardBreakpointsOn(file);
    }

    @Override
    public java.util.Set<Integer> breakpointLines(java.nio.file.Path file) {
        return mc.debugCoordinator == null
                ? java.util.Set.of()
                : java.util.Set.copyOf(
                        mc.debugCoordinator.mapFollow.cardBreakpoints(file).keySet());
    }

    @Override
    public java.util.List<com.editora.mcp.McpBridge.BreakpointInfo> breakpointList(
            java.nio.file.@org.jspecify.annotations.Nullable Path file) {
        java.nio.file.Path root = mc.projectRoot();
        if (root == null) {
            return java.util.List.of();
        }
        // The window's project's bucket, read as the ADE's folder debugger reads it: the one store both share.
        StoreBreakpoints store = new StoreBreakpoints(root, mc.config.shared(), change -> {}, listener -> () -> {});
        java.util.List<com.editora.mcp.McpBridge.BreakpointInfo> out = new java.util.ArrayList<>();
        for (com.editora.project.FolderBreakpoints.Line l : store.list(file)) {
            out.add(new com.editora.mcp.McpBridge.BreakpointInfo(
                    l.file().toString(), l.line(), l.enabled(), l.condition()));
        }
        return out;
    }

    @Override
    public void toggleBreakpoint(java.nio.file.Path file, int line, String text) {
        if (mc.debugCoordinator != null) {
            mc.debugCoordinator.mapFollow.toggleCardBreakpoint(file, line, text);
        }
    }

    @Override
    public @org.jspecify.annotations.Nullable String showMapTour(
            String title, java.util.List<com.editora.mcp.McpBridge.MapStop> stops) {
        java.nio.file.Path root = mc.projectRoot();
        if (root == null) {
            return "No project is open: the Project Map shows a project.";
        }
        java.nio.file.Path base = root.toAbsolutePath().normalize();
        java.util.List<com.editora.config.MapTrails.Stop> made = new java.util.ArrayList<>();
        for (com.editora.mcp.McpBridge.MapStop s : stops) {
            java.nio.file.Path file =
                    java.nio.file.Path.of(s.path()).toAbsolutePath().normalize();
            if (!file.startsWith(base)) {
                return s.path() + " is outside the project.";
            }
            made.add(new com.editora.config.MapTrails.Stop(
                    base.relativize(file).toString(), "", s.startLine(), s.endLine(), s.title(), s.note()));
        }
        mc.projectPanel.openMapWindow(true);
        boolean plays = mc.projectPanel
                .mapView()
                .trails
                .playUnsaved(new com.editora.config.MapTrails.Trail(com.editora.config.MapTrails.VERSION, title, made));
        return plays ? null : "The Project Map could not show it (it shows local project folders only).";
    }

    @Override
    public void revealEditor() {
        mc.revealEditorBesideAgent();
    }

    @Override
    public void closeBackgroundBuffer(EditorBuffer buffer) {
        javafx.scene.control.Tab tab = mc.tabFor(buffer);
        if (tab != null && !buffer.isDirty()) {
            mc.editorArea.remove(tab);
        }
    }

    @Override
    public void status(String message) {
        mc.setStatus(message);
    }

    @Override
    public AgentChangeSets agentChanges() {
        return mc.agentChanges;
    }

    @Override
    public boolean editsNeedApproval() {
        return mc.config.getSettings().isMcpEditsNeedApproval();
    }

    @Override
    public @Nullable String openProjectWindow(java.nio.file.Path folder) {
        if (!mc.projectsEnabled() || mc.windowManager == null) {
            return "Projects are turned off in Editora's settings: there is no project window to open.";
        }
        String name = folder.getFileName() == null
                ? folder.toString()
                : folder.getFileName().toString();
        com.editora.config.Project project = mc.projects.createOrGet(name, folder);
        mc.projects.save();
        mc.windowManager.openOrFocus(project); // its own window: this one, and its agent session, stay as they are
        return null;
    }

    @Override
    public boolean mayRunUnasked(String id) {
        return mc.config.getSettings().mcpMayRunUnasked(id);
    }

    @Override
    public Runnable askToRun(
            String id, String title, String agent, CompletableFuture<WindowMcpBridge.CommandAnswer> answered) {
        return McpCommandPrompt.ask(mc.stage, id, title, agent, answered);
    }

    @Override
    public void allowAlways(String id) {
        mc.config.getSettings().allowMcpCommand(id);
        mc.requestSave();
    }

    @Override
    public void openProposal(
            String title,
            @Nullable Path file,
            String before,
            String after,
            DiffModels.DiffModel model,
            @Nullable String why,
            String agent,
            CompletableFuture<ProposalPane.Decision> decided) {
        ProposalPane pane =
                ProposalTabs.build(title, file, before, after, model, why, agent, decided, mc.config.getSettings());
        Tab tab = mc.addContentTab(pane, true);
        ProposalTabs.closeWhenDecided(tab, pane, mc.editorArea::contains, mc::closeTab);
    }

    @Override
    public HistoryCoordinator historyCoordinator() {
        return mc.historyCoordinator;
    }

    @Override
    public SpringBootCoordinator springBoot() {
        return mc.springBoot;
    }

    @Override
    public HistoryService historyService() {
        return mc.config.shared().historyService();
    }

    @Override
    public com.editora.test.@Nullable TestRun lastTestRun() {
        return mc.testRunCoordinator.lastRun();
    }

    @Override
    public @Nullable DebugPanel debugPanel() {
        return mc.debugCoordinator == null
                ? null
                : mc.debugCoordinator.sessions().focused().panel;
    }

    @Override
    public ReviewCoordinator reviewCoordinator() {
        return mc.reviewCoordinator;
    }

    @Override
    public WindowSessionCoordinator sessions() {
        return mc.sessions;
    }

    @Override
    public FileWorkflowCoordinator fileWorkflows() {
        return mc.fileWorkflows;
    }

    @Override
    public EditorArea editorArea() {
        return mc.editorArea;
    }

    @Override
    public CommandRegistry registry() {
        return mc.registry;
    }

    @Override
    public @Nullable Path projectRoot() {
        return mc.windowProjectRoot();
    }

    @Override
    public LspManager lspManager() {
        return mc.lspManager;
    }

    @Override
    public NavigationCoordinator navigation() {
        return mc.navigation;
    }

    @Override
    public GitCoordinator git() {
        return mc.git;
    }

    @Override
    public TodoCoordinator todoCoordinator() {
        return mc.todoCoordinator;
    }

    @Override
    public SearchCoordinator searchCoordinator() {
        return mc.searchCoordinator;
    }

    @Override
    public LspCoordinator lspCoordinator() {
        return mc.lspCoordinator;
    }

    @Override
    public boolean lspEnabled() {
        return mc.lspEnabled();
    }

    @Override
    public @Nullable EditorBuffer activeBuffer() {
        return mc.activeBuffer();
    }

    @Override
    public @Nullable ImageViewerPane imagePaneOf(Tab tab) {
        return mc.imagePaneOf(tab);
    }

    @Override
    public @Nullable HexViewerPane hexPaneOf(Tab tab) {
        return mc.hexPaneOf(tab);
    }

    @Override
    public @Nullable PdfViewerPane pdfPaneOf(Tab tab) {
        return mc.pdfPaneOf(tab);
    }

    @Override
    public @Nullable EditorBuffer bufferOf(@Nullable Tab tab) {
        return mc.bufferOf(tab);
    }

    @Override
    public @Nullable EditorBuffer ensureBuffer(Tab tab) {
        return mc.ensureBuffer(tab);
    }

    @Override
    public @Nullable Path tabPath(Tab tab) {
        return mc.tabPath(tab);
    }

    @Override
    public Path canonicalPath(Path p) {
        return mc.canonicalPath(p);
    }

    @Override
    public Path configDirectory() {
        return mc.config.getConfigDir();
    }
}
