package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javafx.application.Platform;

import com.editora.config.ProjectSettings;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DebugAdapterLocator;
import com.editora.install.InstallCatalog;
import com.editora.lsp.BashIdeConfig;
import com.editora.lsp.LspManager;
import com.editora.lsp.XmlServerSettings;
import com.editora.project.HeadlessLsp;
import com.editora.project.ProjectDiagnostics;

/**
 * Configures the language-server manager of a folder no window has open (ADE M2 §1a) from the same settings a
 * window's {@link LspCoordinator} applies, so a server it starts is the one a window joining it later expects:
 * the same commands (a trusted folder's own overrides laid over them), jdtls's workspace base, Lombok and the
 * java-debug bundle, the Java, XML, Bash and TypeScript settings. What it leaves out is the window's: dialogs (a
 * server's question is refused), focus (never focused), the Problems scope (open documents only) and the
 * per-buffer gates. Settings changed later reach it when the set is built again (after its idle close).
 */
final class HeadlessLspSetup implements HeadlessLsp {

    private final SharedConfig shared;

    HeadlessLspSetup(SharedConfig shared) {
        this.shared = shared;
    }

    @Override
    public LspManager build(Path root, ProjectDiagnostics diagnostics) {
        Settings s = shared.getSettings();
        Path configDir = shared.getConfigDir();
        boolean trusted = shared.getTrustStore().isTrusted(root);
        Map<String, String> commands = launchCommands(s, configDir, root, trusted);
        LspManager manager = new LspManager(diagnostics::accept, (type, message) -> {});
        manager.setFolderTrust(folder -> shared.getTrustStore().isTrusted(folder));
        manager.setJdtlsWorkspaceBase(configDir.resolve("jdtls-workspaces"));
        manager.setLombokDir(configDir.resolve(InstallCatalog.LOMBOK_SUBPATH));
        manager.setJavaCleanups(s.getJavaCleanups());
        manager.setJavaFilteredTypes(s.getJavaExcludedTypes());
        manager.setJavaOnTypeFormatting(s.isLspOnTypeFormatting());
        String jdk = s.getMavenJdkHome();
        manager.setJavaDefaultJdk(jdk == null ? "" : jdk);
        manager.setMavenCentralIndex(s.isMavenPomCentralIndex());
        manager.setJavaDownloadSources(s.isJavaDownloadSources());
        manager.setDebugBundles(debugBundles(s)); // before jdtls starts: a window joining it can still debug
        manager.setXmlSettings(XmlServerSettings.of(s, configDir));
        BashIdeConfig user = LspCoordinator.userBashIde(s, configDir);
        manager.setBashIde(BashIdeConfig.perRoot(user, user, root));
        manager.setTypeScriptStart(s.isTypescriptTypeAcquisition(), s.getNodePath(), s.getTypescriptMaxMemory());
        manager.setTypeScriptSettings(s.isInlayHints(), s.isCodeLens());
        manager.setLooseRoot(configDir.resolve(LspCoordinator.LOOSE_ROOT));
        manager.setOwnTypeScriptConfigDir(configDir);
        manager.setOpenDocumentDiagnosticsOnly(true);
        manager.configure(s.isLspSupport(), commands);
        return manager;
    }

    @Override
    public void close(LspManager manager) {
        if (Platform.isFxApplicationThread()) {
            manager.close();
            return;
        }
        try {
            Platform.runLater(manager::close); // the manager's session table is the FX thread's, as a window's
        } catch (IllegalStateException toolkitGone) {
            manager.close(); // app exit after the toolkit stopped: nothing else touches it now
        }
    }

    /**
     * Every server's launch command for {@code root}: the user's, with Editora's own copies filled in, and the
     * folder's {@code .editora/settings.json} overrides when it is trusted, as {@code LspCoordinator.launchCommand}.
     * Off the FX thread (file lookups).
     */
    static Map<String, String> launchCommands(Settings s, Path configDir, Path root, boolean trusted) {
        ProjectSettings project = ProjectSettings.load(root);
        Map<String, String> commands = LspServerCommands.commandsForAllServers(s);
        String jdk = s.getMavenJdkHome();
        commands.replaceAll((serverId, global) -> {
            String command = project.commandFor(serverId, global, trusted);
            return com.editora.lsp.CustomServers.byId(serverId) != null
                    ? ""
                    : LspServerCommands.withOwnCopy(serverId, command, configDir, jdk);
        });
        return commands;
    }

    /** The java-debug bundle jdtls loads, as {@code DebugCoordinator} hands it to a window's manager. */
    private static List<String> debugBundles(Settings s) {
        if (!s.isDebugSupport() || !s.isLspSupport()) {
            return List.of();
        }
        return DebugAdapterLocator.locate(s.getJavaDebugPluginPath(), Path.of(System.getProperty("user.home", "")))
                .map(p -> List.of(p.toString()))
                .orElse(List.of());
    }
}
