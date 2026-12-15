package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.scene.control.ButtonType;
import javafx.scene.control.Tab;

import com.editora.build.BuildTool;
import com.editora.build.BuildTrust;
import com.editora.config.Breakpoint;
import com.editora.config.ExceptionBreakpoint;
import com.editora.config.MemberBreakpoint;
import com.editora.config.PinnedLine;
import com.editora.config.RunCompound;
import com.editora.config.RunConfiguration;
import com.editora.dap.StepFilter;
import com.editora.dap.TypeRenderer;
import com.editora.editor.EditorBuffer;
import com.editora.run.StackTraceLinks;
import org.jspecify.annotations.Nullable;

/**
 * What {@link DebugCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class DebugOpsHost implements DebugCoordinator.Ops {

    private final MainController mc;

    DebugOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public void installDebugAdapter(String installId) {
        mc.installCoordinator.installSettingsKey(installId);
    }

    @Override
    public void openToolWindow() {
        mc.toolWindows.open(mc.debugToolWindow, false); // never takes focus
    }

    @Override
    public void debugDeployed(RunConfiguration cfg) {
        mc.runCoordinator.debugDeployedConfig(cfg);
    }

    @Override
    public @Nullable String chordFor(String commandId) {
        return mc.keymap.displayChord(commandId);
    }

    @Override
    public void debugHttpRequest() {
        mc.httpClient.debugRequestAtCaret();
    }

    @Override
    public void editConfiguration(String name) {
        mc.runConfigurations.runConfigEditor.accept(name);
    }

    @Override
    public @Nullable List<String> buildExecutable(BuildTool tool, Path root) {
        return mc.buildExecutableFor(tool, root);
    }

    @Override
    public void buildExecutableFacts(BuildTool tool, Path root) {
        RunOpsHost.buildExecutableFacts(mc, tool, root);
    }

    @Override
    public boolean trustBuild(Path root, List<String> items) {
        return trustBuild(mc, root, items);
    }

    /** Asks (once per folder) whether {@code root}'s build files may run: Debug's and Run's CMake and Make builds. */
    static boolean trustBuild(MainController mc, Path root, List<String> items) {
        if (mc.config.getTrustStore().isTrusted(root)) {
            return true;
        }
        TrustPrompts.Prompt prompt =
                TrustPrompts.buildProject(mc.stage, root, new BuildTrust.Summary(root, null, "", items));
        if (Dialogs.showAndWait(prompt.alert()).orElse(ButtonType.CANCEL) != prompt.trust()) {
            return false;
        }
        mc.config.getTrustStore().trust(root);
        mc.saveTrustDecision();
        return true;
    }

    @Override
    public void toggleToolWindow() {
        mc.toolWindows.toggle(mc.debugToolWindow);
    }

    @Override
    public void setToolWindowAvailable(boolean available) {
        mc.toolWindows.setAvailable(mc.debugToolWindow, available);
        // Called on every DapManager state change (including SUSPENDED), which is what the
        // step/evaluate menu items are gated on.
        mc.refreshMenuEnablement();
    }

    @Override
    public void setStatusDebug(@Nullable String text) {
        mc.statusBar.setDebug(text);
    }

    @Override
    public void setStatusDebugLoading(boolean loading) {
        mc.statusBar.setDebugLoading(loading);
    }

    @Override
    public void saveThen(EditorBuffer buffer, Consumer<Boolean> then) {
        mc.fileWorkflows.saveThen(buffer, then); // the write off the FX thread, no nested wait (PERF-01)
    }

    @Override
    public String programArgs(@Nullable Path path) {
        return mc.programArgsFor(path);
    }

    @Override
    public @Nullable Path projectRoot() {
        return mc.windowProjectRoot();
    }

    @Override
    public @Nullable String adeSession() {
        Path root = mc.windowProjectRoot();
        WindowManager wm = mc.windowManager;
        com.editora.project.ProjectServices live =
                root == null || wm == null ? null : wm.projectServices().live(root);
        com.editora.project.FolderDebugger debugger = live == null ? null : live.debuggerIfBuilt();
        com.editora.project.DebugModel session = debugger == null ? null : debugger.focused();
        return session == null ? null : session.label();
    }

    @Override
    public List<RunConfiguration> runConfigurations() {
        return mc.runConfigurations.savedConfigs();
    }

    @Override
    public List<RunCompound> runCompounds() {
        return List.copyOf(mc.config.getWorkspaceState().getRunCompounds());
    }

    /** The compounds' editor, made on first use. */
    private @Nullable DebugCompoundsWindow compoundsWindow;

    @Override
    public void editCompounds(@Nullable String name) {
        DebugCompoundsWindow window = compoundsWindow;
        if (window == null) {
            window = new DebugCompoundsWindow(
                    mc.config, compound -> mc.debugCoordinator.launchJson.debugRunCompound(compound));
            compoundsWindow = window;
        }
        window.show(name, mc.stage);
    }

    @Override
    public String pythonInterpreterChoice() {
        return mc.config.getWorkspaceState().getPythonInterpreter();
    }

    @Override
    public void openLink(StackTraceLinks.Link link) {
        mc.testNavigation.openRunLink(link);
    }

    @Override
    public EditorBuffer openReadOnlyDoc(String title, String content, String language) {
        // As LspOpsHost's library sources: an in-memory, read-only, path-less buffer.
        EditorBuffer buffer = new EditorBuffer();
        buffer.setDisplayName(title);
        buffer.setContentLater(content, () -> {}); // its line endings resolved off the FX thread; jumps wait for it
        buffer.setLanguageOverride(language);
        buffer.setViewMode(true);
        mc.addBuffer(buffer, true);
        return buffer;
    }

    @Override
    public boolean selectBufferTab(EditorBuffer buffer) {
        for (Tab tab : mc.editorArea.tabs()) {
            if (MainController.bufferOf(tab) == buffer) {
                mc.editorArea.select(tab);
                return true;
            }
        }
        return false;
    }

    @Override
    public void openPath(@Nullable Path file) {
        mc.fileWorkflows.openPath(file, true); // no "Already open" echo on every stop and step
    }

    @Override
    public boolean isToolWindowOpen() {
        return mc.toolWindows.isOpen(mc.debugToolWindow);
    }

    @Override
    public @Nullable EditorBuffer bufferForPath(@Nullable Path file) {
        return MainController.bufferOf(mc.tabForPath(file));
    }

    @Override
    public void afterBufferLoad(EditorBuffer buffer, Runnable action) {
        mc.fileWorkflows.afterBufferLoad(buffer, action);
    }

    @Override
    public List<String> debugWatches() {
        return mc.config.getWorkspaceState().getDebugWatches();
    }

    @Override
    public void persistDebugWatches(List<String> watches) {
        mc.config.getWorkspaceState().setDebugWatches(new ArrayList<>(watches));
        mc.config.save();
    }

    @Override
    public List<String> debugPausedWatches() {
        return mc.config.getWorkspaceState().getDebugPausedWatches();
    }

    @Override
    public void persistDebugPausedWatches(List<String> paused) {
        mc.config.getWorkspaceState().setDebugPausedWatches(new ArrayList<>(paused));
    }

    @Override
    public List<String> debugEvaluateHistory() {
        return mc.config.getWorkspaceState().getDebugEvaluateHistory();
    }

    @Override
    public void persistDebugEvaluateHistory(List<String> history) {
        mc.config.getWorkspaceState().setDebugEvaluateHistory(new ArrayList<>(history));
        mc.config.save();
    }

    @Override
    public void openLibraryFrame(Path anchor, String uri, int line0, Consumer<EditorBuffer> opened) {
        mc.lspCoordinator.openLibraryFrame(anchor, uri, line0, opened);
    }

    @Override
    public Map<String, List<String>> debugExceptionFilters() {
        return mc.config.getWorkspaceState().getDebugExceptionFilters();
    }

    @Override
    public void persistDebugExceptionFilters(Map<String, List<String>> filters) {
        mc.config.getWorkspaceState().setDebugExceptionFilters(filters);
        mc.config.save();
    }

    @Override
    public Map<String, Map<String, String>> debugExceptionConditions() {
        return mc.config.getWorkspaceState().getDebugExceptionConditions();
    }

    @Override
    public void persistDebugExceptionConditions(Map<String, Map<String, String>> conditions) {
        mc.config.getWorkspaceState().setDebugExceptionConditions(conditions);
        mc.config.save();
    }

    @Override
    public List<String> debugAttachTargets() {
        return mc.config.getWorkspaceState().getDebugAttachTargets();
    }

    @Override
    public void persistDebugAttachTargets(List<String> targets) {
        mc.config.getWorkspaceState().setDebugAttachTargets(targets);
        mc.config.save();
    }

    @Override
    public List<String> debugBrowserUrls() {
        return mc.config.getWorkspaceState().getDebugBrowserUrls();
    }

    @Override
    public void persistDebugBrowserUrls(List<String> urls) {
        mc.config.getWorkspaceState().setDebugBrowserUrls(urls);
        mc.config.save();
    }

    @Override
    public void servePage(EditorBuffer b, Consumer<HtmlPreviewCoordinator.@Nullable Served> onPage) {
        mc.htmlPreview.serveForDebug(b, onPage);
    }

    @Override
    public boolean debugBreakpointsMuted() {
        return mc.config.getWorkspaceState().isDebugBreakpointsMuted();
    }

    @Override
    public void persistDebugBreakpointsMuted(boolean muted) {
        mc.config.getWorkspaceState().setDebugBreakpointsMuted(muted);
        mc.config.save();
    }

    @Override
    public void persistDebugTypeRenderers(List<TypeRenderer> renderers) {
        mc.config.getSettings().setDebugTypeRenderers(new ArrayList<>(renderers));
        mc.config.save();
    }

    @Override
    public void persistDebugStepFilters(List<StepFilter> filters) {
        mc.config.getSettings().setDebugStepFilterList(new ArrayList<>(filters));
        mc.config.save();
    }

    @Override
    public void persistGoGoroutines(boolean hideRuntime, String filter) {
        mc.config.getSettings().setDebugGoHideRuntimeGoroutines(hideRuntime);
        mc.config.getSettings().setDebugGoGoroutineFilter(filter);
        mc.config.save();
    }

    @Override
    public Map<String, List<Breakpoint>> breakpointMap() {
        return mc.config.getBreakpoints();
    }

    @Override
    public void saveBreakpoints() {
        mc.config.saveBreakpoints();
    }

    @Override
    public List<PinnedLine> pins(String fileKey) {
        return List.copyOf(mc.config.getPins().getOrDefault(fileKey, List.of()));
    }

    @Override
    public void persistPins(String fileKey, List<PinnedLine> pins) {
        if (pins.isEmpty()) {
            if (mc.config.getPins().remove(fileKey) == null) {
                return;
            }
        } else {
            mc.config.getPins().put(fileKey, List.copyOf(pins));
        }
        mc.config.saveBreakpoints();
    }

    @Override
    public List<MemberBreakpoint> memberBreakpoints() {
        return List.copyOf(mc.config.getMemberBreakpoints());
    }

    @Override
    public void persistMemberBreakpoints(List<MemberBreakpoint> breakpoints) {
        List<MemberBreakpoint> stored = mc.config.getMemberBreakpoints();
        stored.clear();
        stored.addAll(breakpoints);
        mc.config.saveBreakpoints();
    }

    @Override
    public List<ExceptionBreakpoint> exceptionBreakpoints() {
        return List.copyOf(mc.config.getExceptionBreakpoints());
    }

    @Override
    public void persistExceptionBreakpoints(List<ExceptionBreakpoint> breakpoints) {
        List<ExceptionBreakpoint> stored = mc.config.getExceptionBreakpoints();
        stored.clear();
        stored.addAll(breakpoints);
        mc.config.saveBreakpoints();
    }

    @Override
    public void breakpointsStored(Map<String, ?> bucket, @Nullable String fileKey) {
        mc.marksStored(MarkMerge.Kind.BREAKPOINTS, bucket, fileKey);
    }
}
