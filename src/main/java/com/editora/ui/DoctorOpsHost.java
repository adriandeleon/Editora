package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.build.BuildTool;
import com.editora.diagram.DiagramService;
import com.editora.editor.EditorBuffer;
import com.editora.install.InstallCatalog;
import com.editora.mermaid.MermaidService;
import com.editora.perf.OffFx;
import com.editora.run.PythonInterpreters;
import com.editora.typst.TypstService;
import org.jspecify.annotations.Nullable;

/**
 * What {@link DoctorCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class DoctorOpsHost implements DoctorCoordinator.Ops {

    private final MainController mc;

    DoctorOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public MermaidService mermaidService() {
        return mc.mermaid.service();
    }

    @Override
    public DiagramService diagramService() {
        return mc.diagram.service();
    }

    @Override
    public TypstService typstService() {
        return mc.typst.service();
    }

    @Override
    public boolean gitFeatureEnabled() {
        return mc.git.isEnabled();
    }

    @Override
    public boolean lspFeatureEnabled() {
        return mc.lspEnabled();
    }

    @Override
    public boolean debugFeatureEnabled() {
        return mc.debugCoordinator != null && mc.debugCoordinator.debugSupportEnabled();
    }

    @Override
    public boolean javaDebugFromServer() {
        return mc.lspManager.javaDebugCommandsAvailable();
    }

    @Override
    public List<String> lspServerIds() {
        return LspServerCommands.allServerIds(); // the user's own servers (language-servers.json) last
    }

    @Override
    public boolean lspServerEnabled(String serverId) {
        return mc.lspCoordinator.serverEnabled(serverId);
    }

    @Override
    public List<String> lspServerArgv(String serverId) {
        return mc.lspCoordinator.serverArgv(serverId);
    }

    @Override
    public LspCoordinator.@Nullable ServerTrouble lspServerFailure(String serverId) {
        return mc.lspCoordinator.serverTrouble(serverId);
    }

    @Override
    public boolean springBootConfig(EditorBuffer buffer) {
        return mc.lspCoordinator.isSpringBootConfig(buffer);
    }

    @Override
    public void installServer(String serverId, boolean update, Consumer<Boolean> onDone) {
        mc.installCoordinator.installServer(serverId, update, onDone);
    }

    @Override
    public void installLang(InstallCatalog.Lang lang, @Nullable String updateStep, Consumer<Boolean> onDone) {
        mc.installCoordinator.installSupport(lang, updateStep, onDone);
    }

    @Override
    public void installTypstCli(Consumer<Boolean> onDone) {
        mc.installCoordinator.installTypstCli(onDone);
    }

    @Override
    public void installTool(String toolId, boolean update, Consumer<Boolean> onDone) {
        mc.installCoordinator.installTools(List.of(toolId), update, onDone);
    }

    @Override
    public String bashTool(String toolId) {
        return mc.lspCoordinator.bashToolCommand(toolId);
    }

    @Override
    public java.nio.file.@Nullable Path projectRoot() {
        return mc.windowProjectRoot();
    }

    @Override
    public java.nio.file.@Nullable Path buildRoot(BuildTool tool) {
        for (BuildCoordinator c : mc.buildCoordinators) {
            if (c.tool() == tool) {
                return c.markerRoot();
            }
        }
        return null;
    }

    @Override
    public @Nullable String buildExecutableSummary(BuildTool tool) {
        for (BuildCoordinator c : mc.buildCoordinators) {
            if (c.tool() == tool) {
                return c.executableSummary();
            }
        }
        return null;
    }

    @Override
    public String pythonInterpreterChoice() {
        return mc.config.getWorkspaceState().getPythonInterpreter();
    }

    @Override
    public void openSettingsFor(String settingsKey) {
        if (DoctorCoordinator.CUSTOM_SERVERS_SETTINGS.equals(settingsKey)) {
            mc.registry.run("lsp.editCustomServers"); // a server of the user's is set in language-servers.json
            return;
        }
        mc.settingsWindow.showDoctorTarget(settingsKey, mc.stage);
    }

    @Override
    public com.editora.plugin.@Nullable PluginManager plugins() {
        return mc.pluginManager;
    }

    @Override
    public com.editora.config.@Nullable PluginStore pluginStore() {
        return mc.config.getPluginStore();
    }

    @Override
    public Supplier<PythonInterpreters.PythonInterpreter> pythonInterpreter() {
        return mc.lspCoordinator.pythonInterpreterForDoctor();
    }

    @Override
    public boolean pythonInterpreterElsewhere() {
        return mc.lspCoordinator.pythonInterpreterElsewhereForDoctor();
    }

    @Override
    public boolean lspServerCommandSet(String serverId) {
        return mc.lspCoordinator.serverCommandSet(serverId);
    }

    @Override
    public void runCommand(String commandId) {
        mc.registry.run(commandId);
    }

    @Override
    public void restartServer(String serverId) {
        if (mc.lspEnabled()) {
            mc.lspCoordinator.restartServer(serverId);
        }
    }

    @Override
    public void reveal(Path path) {
        // whether it is a folder is looked at off the FX thread (PERF-01, Pauta 6.2.0)
        OffFx.then(
                "doctor-reveal",
                () -> Files.isDirectory(path),
                folder -> mc.revealInFileManager(path, folder.or(false), true));
    }
}
