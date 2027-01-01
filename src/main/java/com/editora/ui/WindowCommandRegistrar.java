package com.editora.ui;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import javafx.geometry.Orientation;
import javafx.scene.control.Tab;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.ai.AiProvider;
import com.editora.build.BuildTool;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.config.BookmarkMnemonics;
import com.editora.config.ConfigManager;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.download.Downloads;
import com.editora.editops.EmacsEdits;
import com.editora.editops.KillRing;
import com.editora.editops.LineOps;
import com.editora.editops.LineTransforms;
import com.editora.editops.Rectangle;
import com.editora.editops.SexpNav;
import com.editora.editops.StringCase;
import com.editora.editops.TextCodecs;
import com.editora.editops.TextNav;
import com.editora.editops.Transposer;
import com.editora.editor.EditorBuffer;
import com.editora.git.GitPullMode;
import com.editora.github.Forge;
import com.editora.install.InstallCatalog;
import com.editora.lsp.CustomServers;
import com.editora.lsp.LspServerRegistry;
import com.editora.markdown.MarkdownTable;
import com.editora.process.Relaunch;
import com.editora.snippet.SnippetManager;
import com.editora.text.HtmlElements;
import com.editora.text.UserLanguages;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.NavigationActions.SelectionPolicy;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Registers window commands in stable palette order and supplies their feature gates. */
final class WindowCommandRegistrar {
    /** The Editora Agent's settings as palette commands: provider, endpoint, model and cost cap. */
    private void registerEditoraAgentSettings() {
        host.registry()
                .register(Command.of(
                        "agent.setEditoraProvider",
                        () -> host.editorSettings()
                                .chooseSetting(
                                        "agent.setEditoraProvider",
                                        () -> com.editora.ai.AgentProviders.all().stream()
                                                .map(com.editora.ai.AgentProviders.Provider::id)
                                                .toList(),
                                        SettingsAiPages::agentProviderLabel,
                                        () -> host.config().getSettings().getAgentProvider(),
                                        id -> {
                                            host.config().getSettings().setAgentProvider(id);
                                            host.requestSave();
                                            if (host.settingsWindow() != null) {
                                                host.settingsWindow().syncAll();
                                            }
                                            host.setStatus(tr(
                                                    "status.settingChanged",
                                                    host.editorSettings().commandTitle("agent.setEditoraProvider"),
                                                    SettingsAiPages.agentProviderLabel(id)));
                                        })));
        host.registry()
                .register(Command.of(
                        "agent.setEditoraEndpoint",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "agent.setEditoraEndpoint",
                                        () -> host.config().getSettings().getAgentEndpoint(),
                                        v -> host.config().getSettings().setAgentEndpoint(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "agent.setEditoraModel",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "agent.setEditoraModel",
                                        () -> host.config().getSettings().getAgentModel(),
                                        v -> host.config().getSettings().setAgentModel(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "agent.setEditoraCostCap",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "agent.setEditoraCostCap",
                                        () -> String.format(
                                                java.util.Locale.ROOT,
                                                "%.2f",
                                                host.config().getSettings().getAgentCostCapUsd()),
                                        v -> {
                                            Double cap = SettingsAiPages.parseCostCap(v);
                                            if (cap != null) {
                                                host.config().getSettings().setAgentCostCapUsd(cap);
                                            }
                                        },
                                        null,
                                        v -> SettingsAiPages.parseCostCap(v) == null
                                                ? tr("settings.agent.editora.costCapInvalid")
                                                : null)));
    }

    private AiProvider aiProvider() {
        return AiProvider.from(host.config().getSettings().getAiProvider());
    }

    /** Prints or exports the Project Map through its own buttons' handlers, when the map is on screen. */
    private void projectMapOutput(boolean print) {
        ProjectPanel panel = host.projectPanel();
        if (panel == null || !panel.isMapOutputAvailable()) {
            host.setStatus(tr("status.projectMap.notShowing"));
        } else if (print) {
            panel.printMap();
        } else {
            panel.exportMapPdf();
        }
    }

    /** Steps ({@code ±1}) or closes ({@code 0}) the Project Map's playing trail; says so when none plays. */
    private void projectMapTrail(int delta) {
        ProjectPanel panel = host.projectPanel();
        if (panel == null || !panel.mapTrailCommand(delta)) {
            host.setStatus(tr("status.projectMap.noTrail"));
        }
    }

    interface Host {
        WindowChromeCoordinator chrome();

        GitWindowCoordinator gitWindows();

        NavigationCoordinator navigation();

        PreviewCoordinator previews();

        Stage stage();

        ConfigManager config();

        void editKeyRules();

        CommandRegistry registry();

        MacroCoordinator macroCoordinator();

        StatusBar statusBar();

        RemovalUndo removalUndo();

        SettingsWindow settingsWindow();

        SnippetManager snippets();

        PluginCoordinator pluginCoordinator();

        /** The Project panel if it has been built (its window opened), else {@code null}; opening the
         *  Project tool window builds it. */
        ProjectPanel projectPanel();

        /** The Project panel, built now if it has not been — without opening the Project tool window. */
        ProjectPanel builtProjectPanel();

        @Nullable
        WindowManager windowManager();

        /** This window's project folder, or {@code null} (no project, or Projects off): the ADE opens on it. */
        @Nullable
        Path windowProjectRoot();

        QuickOpen<Project> projectPicker();

        ToolWindowManager toolWindows();

        ToolWindow projectToolWindow();

        ToolWindow structureToolWindow();

        /** The Structure panel, built on first use (its narrowing commands act on the attached buffer). */
        StructurePanel structurePanel();

        ToolWindow bookmarksToolWindow();

        ToolWindow notesToolWindow();

        ToolWindow reviewsToolWindow();

        ToolWindow fileInfoToolWindow();

        ToolWindow undoHistoryToolWindow();

        UndoHistoryPanel undoHistoryPanel();

        BuildOutput buildOutputPanel();

        ToolWindow fileHistoryToolWindow();

        BookmarkCoordinator bookmarkCoordinator();

        ToolWindow searchToolWindow();

        ToolWindow markdownLintToolWindow();

        RemoteCoordinator remoteCoordinator();

        ContainerCoordinator containerCoordinator();

        ToolWindow problemsToolWindow();

        ToolWindow referencesToolWindow();

        ToolWindow hierarchyToolWindow();

        ToolWindow runToolWindow();

        ToolWindow externalToolToolWindow();

        ToolWindow buildOutputToolWindow();

        ToolWindow testResultsToolWindow();

        ToolWindow remoteToolWindow();

        /** The debug manager of the session the window shows (the focused one). */
        DapManager dapManager();

        ToolWindow debugToolWindow();

        DebugCoordinator debugCoordinator();

        InstallCoordinator installCoordinator();

        ToolchainCommands toolchainCommands();

        ToolWindow commitToolWindow();

        GitLogPanel.Actions gitLogOps();

        GitHubPanel githubPanel();

        ToolWindow githubToolWindow();

        /** {@code forge}'s coordinator; a host without GitLab answers GitHub's (its commands are then not added). */
        default GitHubCoordinator forge(Forge forge) {
            return github();
        }

        /** {@code forge}'s tool-window panel. */
        default GitHubPanel forgePanel(Forge forge) {
            return githubPanel();
        }

        /** {@code forge}'s tool window. */
        default ToolWindow forgeToolWindow(Forge forge) {
            return githubToolWindow();
        }

        HistoryCoordinator historyCoordinator();

        ToolbarCoordinator toolbarCoordinator();

        Switcher switcher();

        void checkForUpdatesNow();

        void openUpdateDownloadPage();

        /** Help: Update Editora — the release's notes and how to update this install. */
        void showUpdate();

        void showDoctor();

        /** {@code view.activity}: opens or selects the window's Activity tab. */
        default void showActivity() {}

        void showWelcome();

        boolean projectsEnabled();

        /** The system's folder dialog, opening the folder picked as a project (the toolbar button, a click). */
        void openFolderDialog();

        void applyProjectSupport();

        void closeProject();

        void deleteProject();

        void deleteProject(Project p);

        void startAceJump();

        void startAceJumpLine();

        void startAceJumpWord();

        void applyMathSupport();

        EditingCoordinator editing();

        TemplateCoordinator templateActions();

        EditorSettingsCoordinator editorSettings();

        RunConfigurationCoordinator runConfigurations();

        DeploymentCoordinator deployments();

        GitCoordinator git();

        DiffCoordinator diffCoordinator();

        GitHubCoordinator github();

        MermaidCoordinator mermaid();

        DiagramCoordinator diagram();

        TypstCoordinator typst();

        ExportCoordinator exports();

        HtmlPreviewCoordinator htmlPreview();

        LogViewerCoordinator logViewer();

        MavenProjectCoordinator mavenProjectCoordinator();

        ExternalToolCoordinator externalToolCoordinator();

        List<BuildCoordinator> buildCoordinators();

        void refreshBuildTools();

        IndexCoordinator indexCoordinator();

        TodoCoordinator todoCoordinator();

        SpringBootCoordinator springBoot();

        SpringInitializrCoordinator springInitializr();

        SpringStartersCoordinator springStarters();

        TerminalCoordinator terminalCoordinator();

        CsvCoordinator csvCoordinator();

        SearchCoordinator searchCoordinator();

        RunCoordinator runCoordinator();

        TestRunCoordinator testRunCoordinator();

        LspCoordinator lspCoordinator();

        NotesCoordinator notesCoordinator();

        ReviewCoordinator reviewCoordinator();

        /** Code intelligence on a diff's file side. */
        DiffCodeIntel diffIntel();

        HttpClientCoordinator httpClient();

        AgentCoordinator agentCoordinator();

        /** {@code view.agentLayout}: the AI Agent window takes the whole window, or hands the room back. */
        void toggleAgentLayout();

        /** {@code agent.focusChat}: the AI Agent's prompt has the keyboard; in the agent layout the chat is alone. */
        void focusAgentChat();

        void applyAgentSupport();

        AiCoordinator aiCoordinator();

        void showTrustedFolders();

        void revokeTrustForActiveRoot();

        void ifMcp(Runnable action);

        void toggleMcpSupport();

        void copyMcpEndpoint();

        /** Claude Code's IDE trial: the setting changed, and an @-mention of the selection. */
        void applyClaudeIde();

        void sendSelectionToClaude();

        void copyMcpHttpEndpoint();

        void ifLsp(Runnable action);

        /** Whether LSP support is on in this window (the setting, and not Simple mode). */
        boolean lspEnabled();

        void toggleLsp();

        void runTestsWithCoverage();

        void runTestsForContext();

        void runTestAtCaret(boolean classLevel, boolean debug);

        void applyTestRunner();

        void findNextMatch();

        void findPreviousMatch();

        void findReplaceCurrentMatch();

        void findReplaceAllMatches();

        void openDocumentation();

        void openOnlineDocumentation();

        void onSplitVertical();

        void onSplitHorizontal();

        void unsplit();

        void splitEditorGroup(Orientation orientation);

        void moveTabToNextGroup();

        void focusNextEditorGroup();

        void unsplitEditorGroups();

        void setStatus(String message);

        @Nullable
        EditorBuffer activeBuffer();

        void onNew();

        /** Live Collab: Mirror into New Window (live collaboration's test bed, see {@code CollabMirror}). */
        void mirrorActiveIntoNewWindow();

        /** Live collaboration over the network, for this window. */
        CollabCoordinator collab();

        void onOpen();

        void openActiveAsText();

        void openActiveAsHex();

        void onClearRecent();

        void onSave();

        void onSaveAsAdmin();

        void applyAdminSaveSupport();

        void saveAsPrompt(@Nullable EditorBuffer buffer);

        void applyAutoSave();

        /** Buffer: Reopen with Encoding… / Save with Encoding… and the status bar's encoding chooser. */
        EncodingCommands encodings();

        /** Encrypted files: decrypt on open, encrypt on save, recipients, signing. */
        EncryptionCoordinator encryption();

        /** Emacs registers. */
        RegisterCommands registers();

        /** File: Save All. */
        void saveAll();

        /** File: Revert File. */
        void revertFile();

        /** Buffer: Reopen Closed Tab. */
        void reopenClosedTab();

        void toggleAutoSave();

        void onCloseTab();

        Tab activeTab();

        void closeOtherTabs(Tab keep);

        void closeAllTabs();

        void closeUnmodifiedTabs();

        void closeTabsToLeft(Tab pivot);

        void closeTabsToRight(Tab pivot);

        void copyPath(@Nullable EditorBuffer buffer);

        void revealActiveBuffer();

        void openTerminalForActiveBuffer();

        void togglePin(Tab tab);

        void renameFile(@Nullable EditorBuffer buffer, Tab tab);

        /** Quits after the usual questions; false when the user cancelled. */
        boolean onQuit();

        void requestSave();

        /** Re-applies the settings to every window, as the Settings window does after one of its rows changes. */
        void settingsApplied();

        /** Opens Vim mode's vimrc, writing a starting one when there is none. */
        void editVimrc();

        /** Reads Vim mode's vimrc again. */
        void reloadVimrc();

        /** Gives one of Vim mode's Control keys to Vim or to the keymap, from a picker. */
        void chooseVimControlKey();

        void nextBuffer();

        void previousBuffer();

        void findShowOrNext();

        void findShowOrPrevious();

        void showReplace();

        void updateBufferToolWindows();

        void maybeOfferInstall(@Nullable EditorBuffer buffer);

        void onPalette();

        void onSettings();

        void onAbout();

        void showSplitToolWindowPalette();

        void toggleFloatingToolWindow();

        void toggleMaximizedToolWindow();

        void toggleToolStripe();

        void withMultiCaret(Consumer<EditorBuffer> action);

        void selectAllOccurrences();

        void selectAllFindMatches();

        void chooseInstallServer();

        void toggleReadOnly();

        void textZoom(int direction);

        void uiZoom(int direction);

        SnippetCoordinator snippetCoordinator();

        void editProjectSettings();

        void showDebugLog();

        void showReportProblem();

        void showPauta();

        void openPautaRules();

        /** Languages: Edit Your Languages / LSP: Edit Language Servers / Languages: Reload Your Languages. */
        void editUserLanguageFile(String fileName, String example);

        void reloadUserLanguages();

        /** Code coverage: the window's coordinator (marks, the status bar, Reload, Next Uncovered Line). */
        CoverageCoordinator coverage();

        void openPautaDocs();

        void copyPautaConformance();

        void exportConfig();

        void importConfig();

        void cancel();

        SelectionPolicy selPolicy();
    }

    private final Host host;

    WindowCommandRegistrar(Host host) {
        this.host = host;
    }

    void registerCommands() {
        // Every invocation path (chord, palette, menu, toolbar, macro) runs through the registry, so this is
        // the one place an editing command's caret is scrolled back into view.
        host.registry().setRunScope(host.editing()::revealCaretAfterEdit);
        host.registry().register(Command.of("file.new", host::onNew));
        host.registry().register(Command.of("window.new", () -> {
            if (host.windowManager() != null) {
                host.windowManager().newWindow();
            }
        }));
        // The ADE window (docs/ade-launch.md): opened on this window's project, or brought to the front.
        host.registry().register(Command.of("window.openAde", () -> {
            if (host.windowManager() != null) {
                host.windowManager().openAde(host.windowProjectRoot());
            }
        }));
        host.registry().register(Command.of("collab.mirrorToNewWindow", host::mirrorActiveIntoNewWindow));
        host.registry().register(Command.of("collab.share", () -> host.collab().share()));
        host.registry()
                .register(Command.of("collab.shareProject", () -> host.collab().shareProject()));
        host.registry()
                .register(
                        Command.of("collab.shareProjectSsh", () -> host.collab().shareProjectThroughSsh()));
        host.registry()
                .register(Command.of("tool.collaboration", () -> host.collab().toggleToolWindow()));
        host.registry().register(Command.of("collab.join", () -> host.collab().join()));
        host.registry()
                .register(Command.of("collab.copyInvite", () -> host.collab().copyInvite()));
        host.registry().register(Command.of("collab.stop", () -> host.collab().stop()));
        host.registry().register(Command.of("file.open", host::onOpen));
        host.registry()
                .register(Command.of(
                        "file.find", () -> host.navigation().fileFinder.show(host.stage())));
        // --- Keyboard macros ---
        host.macroCoordinator().registerCommands(); // macro.* + one macro.run.<slug> per persisted macro
        // --- External Tools ---
        host.mavenProjectCoordinator().registerCommands(host.registry());
        host.registry()
                .register(Command.of(
                        "maven.setArchetypeCatalogUrl",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "maven.setArchetypeCatalogUrl",
                                        () -> host.config().getSettings().getMavenArchetypeCatalogUrl(),
                                        v -> host.config().getSettings().setMavenArchetypeCatalogUrl(v),
                                        () -> {})));
        host.externalToolCoordinator()
                .registerCommands(host.registry()); // externalTool.run/clearOutput/rerunLast + per-tool run.<slug>
        // Project commands no-op when project support is disabled (fully gated).
        host.registry().register(Command.of("project.open", () -> {
            FileFinder folderFinder = host.navigation().folderFinder;
            if (host.projectsEnabled() && folderFinder != null) {
                folderFinder.show(host.stage());
            }
        }));
        // The same, through the system's folder dialog: what a click runs (the toolbar button, the Welcome page's and
        // the empty editor's Open Folder), as File: Open… is for a file. Keys and the palette keep the finder.
        host.registry().register(Command.of("project.openDialog", () -> {
            if (host.projectsEnabled()) {
                host.openFolderDialog();
            }
        }));
        host.registry().register(Command.of("project.switch", () -> {
            if (host.projectsEnabled()) {
                host.projectPicker().show(host.stage());
            }
        }));
        host.registry().register(Command.of("project.close", () -> {
            if (host.projectsEnabled()) {
                host.closeProject();
            }
        }));
        host.registry().register(Command.of("project.delete", () -> {
            if (host.projectsEnabled()) {
                host.deleteProject();
            }
        }));
        // The Project Map's own window: opened (or brought forward), or closed when it is the window in use.
        host.registry().register(Command.of("project.toggleMapView", () -> {
            if (!host.projectsEnabled()) {
                host.setStatus(projectsOff()); // a key bound to it says why nothing opens
                return;
            }
            ProjectPanel panel = host.builtProjectPanel(); // the Map's window needs no Project tool window
            if (panel.isMapShowing() || panel.getRoot() != null) {
                panel.toggleMapView();
            } else {
                host.setStatus(tr("status.projectMap.noProject"));
            }
        }));
        // Opens (or raises) the Map window and selects the file being edited on it.
        host.registry().register(Command.of("projectMap.revealActiveFile", () -> {
            if (!host.projectsEnabled()) {
                host.setStatus(projectsOff());
                return;
            }
            if (host.diffIntel().fromFile(() -> host.registry().run("projectMap.revealActiveFile"))) {
                return; // a diff's file side: that file
            }
            ProjectPanel panel = host.builtProjectPanel();
            if (panel.isMapShowing() || panel.getRoot() != null) {
                panel.revealActiveFileInMap();
            } else {
                host.setStatus(tr("status.projectMap.noProject"));
            }
        }));
        host.registry().register(Command.of("file.save", host::onSave));
        host.registry().register(Command.of("file.saveAll", host::saveAll));
        host.registry().register(Command.of("file.revert", host::revertFile));
        // Palette / keybinding Save As is keyboard-first: prompt for the path in-scene (the toolbar button's
        // FXML onAction still opens the native file chooser).
        host.registry().register(Command.of("file.saveAs", () -> host.saveAsPrompt(host.activeBuffer())));
        host.registry().register(Command.of("file.saveAsAdmin", host::onSaveAsAdmin));
        host.registry().register(Command.of("buffer.close", host::onCloseTab));
        host.registry().register(Command.of("buffer.closeOthers", () -> host.closeOtherTabs(host.activeTab())));
        host.registry().register(Command.of("buffer.closeAll", host::closeAllTabs));
        host.registry().register(Command.of("buffer.reopenClosed", host::reopenClosedTab));
        host.registry().register(Command.of("buffer.closeUnmodified", host::closeUnmodifiedTabs));
        host.registry().register(Command.of("buffer.closeLeft", () -> host.closeTabsToLeft(host.activeTab())));
        host.registry().register(Command.of("buffer.closeRight", () -> host.closeTabsToRight(host.activeTab())));
        host.registry().register(Command.of("buffer.copyPath", () -> host.copyPath(host.activeBuffer())));
        host.registry().register(Command.of("buffer.togglePin", () -> host.togglePin(host.activeTab())));
        host.registry()
                .register(Command.of("buffer.rename", () -> host.renameFile(host.activeBuffer(), host.activeTab())));
        host.registry().register(Command.of("file.revealInFileManager", host::revealActiveBuffer));
        host.registry().register(Command.of("file.openTerminal", host::openTerminalForActiveBuffer));
        host.registry().register(Command.of("buffer.next", host::nextBuffer));
        host.registry().register(Command.of("buffer.previous", host::previousBuffer));
        host.registry().register(Command.of("app.quit", host::onQuit));
        // Quit and start again (a setting that applies at startup). A cancelled quit (unsaved files) cancels it.
        host.registry().register(Command.of("app.restart", () -> {
            if (Relaunch.arm() && !host.onQuit()) {
                Relaunch.disarm();
            }
        }));
        host.registry().register(Command.of("palette.show", host::onPalette));
        host.registry().register(Command.of("view.settings", host::onSettings));
        host.registry().register(Command.of("keymap.select", host.editorSettings()::chooseKeymap));
        host.registry().register(Command.of("keymap.editRules", host::editKeyRules));
        // Vim mode: Vim's modal editing over the active keymap (VimSupport); its Control chords in Settings.
        host.registry()
                .register(Command.of(
                        "vim.toggleVimMode",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "vim.toggleVimMode",
                                        () -> host.config().getSettings().isVimMode(),
                                        v -> host.config().getSettings().setVimMode(v),
                                        host::settingsApplied)));
        host.registry()
                .register(Command.of("vim.settings", () -> host.settingsWindow().showKeymaps(host.stage())));
        host.registry().register(Command.of("vim.editVimrc", host::editVimrc));
        host.registry().register(Command.of("vim.reloadVimrc", host::reloadVimrc));
        host.registry().register(Command.of("vim.setControlKey", host::chooseVimControlKey));
        host.registry().register(Command.of("theme.setAppTheme", host.editorSettings()::chooseAppTheme));
        host.registry().register(Command.of("theme.setEditorTheme", host.editorSettings()::chooseEditorTheme));
        host.registry().register(Command.of("theme.reloadUserThemes", host.editorSettings()::reloadUserThemes));
        // Settings palette commands — a command-palette equivalent for every Settings-window control.
        host.registry().register(Command.of("appearance.setFont", host.editorSettings()::chooseFont));
        host.registry()
                .register(Command.of(
                        "appearance.setFontSize",
                        () -> host.editorSettings()
                                .promptIntSetting(
                                        "appearance.setFontSize",
                                        () -> host.config().getSettings().getFontSize(),
                                        Settings.MIN_FONT_SIZE,
                                        Settings.MAX_FONT_SIZE,
                                        v -> host.config().getSettings().setFontSize(v),
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry().register(Command.of("appearance.setUiLanguage", host.editorSettings()::chooseUiLanguage));
        host.registry().register(Command.of("editor.setPdfPageSize", host.editorSettings()::choosePdfPageSize));
        host.registry()
                .register(Command.of(
                        "view.togglePdfLineNumbers",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePdfLineNumbers",
                                        () -> host.config().getSettings().isPdfLineNumbers(),
                                        v -> host.config().getSettings().setPdfLineNumbers(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "view.togglePdfSyntaxHighlighting",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePdfSyntaxHighlighting",
                                        () -> host.config().getSettings().isPdfSyntaxHighlighting(),
                                        v -> host.config().getSettings().setPdfSyntaxHighlighting(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "view.togglePageFooter",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePageFooter",
                                        () -> host.config().getSettings().isPdfPageFooter(),
                                        v -> host.config().getSettings().setPdfPageFooter(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "view.toggleEditorConfig",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleEditorConfig",
                                        () -> host.config().getSettings().isEditorConfigSupport(),
                                        v -> host.config().getSettings().setEditorConfigSupport(v),
                                        host.editorSettings()::applyEditorConfigSupport)));
        host.registry().register(Command.of("editorConfig.openActive", host.editorSettings()::openActiveEditorConfig));
        host.registry()
                .register(Command.of(
                        "view.toggleProjectHidden",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleProjectHidden",
                                        () -> host.config().getSettings().isProjectShowHidden(),
                                        v -> host.config().getSettings().setProjectShowHidden(v),
                                        () -> {
                                            ProjectPanel panel = host.projectPanel();
                                            if (panel != null) { // else applied when it is built
                                                panel.setShowHidden(host.config()
                                                        .getSettings()
                                                        .isProjectShowHidden());
                                            }
                                        })));
        host.registry()
                .register(Command.of(
                        "view.toggleNoteIndicators",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleNoteIndicators",
                                        () -> host.config().getSettings().isShowNoteIndicators(),
                                        v -> host.config().getSettings().setShowNoteIndicators(v),
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleCompletionDoc",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleCompletionDoc",
                                        () -> host.config().getSettings().isCompletionDoc(),
                                        v -> host.config().getSettings().setCompletionDoc(v),
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleProjects",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleProjects",
                                        () -> host.config().getSettings().isProjectSupport(),
                                        v -> host.config().getSettings().setProjectSupport(v),
                                        host::applyProjectSupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleNotes",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleNotes",
                                        () -> host.config().getSettings().isNotesSupport(),
                                        v -> host.config().getSettings().setNotesSupport(v),
                                        host.notesCoordinator()::applySupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleLocalHistory",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleLocalHistory",
                                        () -> host.config().getSettings().isLocalHistory(),
                                        v -> host.config().getSettings().setLocalHistory(v),
                                        host.historyCoordinator()::applySupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleGit",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleGit",
                                        () -> host.config().getSettings().isGitSupport(),
                                        v -> host.config().getSettings().setGitSupport(v),
                                        host.git()::applySupport)));
        host.registry()
                .register(Command.of(
                        "git.setCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "git.setCommand",
                                        () -> host.config().getSettings().getGitPath(),
                                        v -> host.config().getSettings().setGitPath(v),
                                        () -> {
                                            host.git().applySupport(); // pushes the command + re-probes availability
                                            host.git().refresh();
                                        })));
        host.registry()
                .register(Command.of(
                        "view.toggleMermaid",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleMermaid",
                                        () -> host.config().getSettings().isMermaidSupport(),
                                        v -> host.config().getSettings().setMermaidSupport(v),
                                        host.mermaid()::applySupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleHttpClient",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleHttpClient",
                                        () -> host.config().getSettings().isHttpClientSupport(),
                                        v -> host.config().getSettings().setHttpClientSupport(v),
                                        host.httpClient()::applySupport)));
        host.registry()
                .register(Command.of(
                        "http.toggleInlineResults",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "http.toggleInlineResults",
                                        () -> host.config().getSettings().isHttpInlineResults(),
                                        v -> host.config().getSettings().setHttpInlineResults(v),
                                        host.httpClient()::applySupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleDebug",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleDebug",
                                        () -> host.config().getSettings().isDebugSupport(),
                                        v -> host.config().getSettings().setDebugSupport(v),
                                        host.debugCoordinator()::applySupport)));
        host.registry()
                .register(Command.of(
                        "file.setAutoSaveDelay",
                        () -> host.editorSettings()
                                .promptIntSetting(
                                        "file.setAutoSaveDelay",
                                        () -> Math.max(1, (int) Math.round(
                                                host.config().getSettings().getAutoSaveDelayMillis() / 1000.0)),
                                        Settings.MIN_AUTO_SAVE_DELAY_SECONDS,
                                        Settings.MAX_AUTO_SAVE_DELAY_SECONDS,
                                        v -> host.config().getSettings().setAutoSaveDelayMillis(v * 1000),
                                        host::applyAutoSave)));
        host.registry()
                .register(Command.of(
                        "app.setAuthorName",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "app.setAuthorName",
                                        () -> host.config().getSettings().getAuthorNameRaw(),
                                        v -> host.config().getSettings().setAuthorName(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "history.setMaxPerFile",
                        () -> host.editorSettings()
                                .promptIntValue(
                                        "history.setMaxPerFile",
                                        () -> host.config().getSettings().getHistoryMaxPerFile(),
                                        1,
                                        Settings.MAX_HISTORY_PER_FILE,
                                        // not written directly: a lower limit deletes revisions, so it asks first
                                        v -> host.historyCoordinator()
                                                .changeLimit(
                                                        host.editorSettings().titleOf("history.setMaxPerFile"),
                                                        HistoryCoordinator.Limit.MAX_PER_FILE,
                                                        v))));
        host.registry()
                .register(Command.of(
                        "history.setMaxAgeDays",
                        () -> host.editorSettings()
                                .promptIntValue(
                                        "history.setMaxAgeDays",
                                        () -> host.config().getSettings().getHistoryMaxAgeDays(),
                                        0, // 0 = keep revisions whatever their age, as the Settings spinner allows
                                        Settings.MAX_HISTORY_AGE_DAYS,
                                        // not written directly: a lower limit deletes revisions, so it asks first
                                        v -> host.historyCoordinator()
                                                .changeLimit(
                                                        host.editorSettings().titleOf("history.setMaxAgeDays"),
                                                        HistoryCoordinator.Limit.MAX_AGE_DAYS,
                                                        v))));
        host.registry()
                .register(Command.of(
                        "history.setMaxTotalMb",
                        () -> host.editorSettings()
                                .promptIntValue(
                                        "history.setMaxTotalMb",
                                        () -> host.config().getSettings().getHistoryMaxTotalMb(),
                                        1,
                                        Settings.MAX_HISTORY_TOTAL_MB,
                                        // not written directly: a lower limit deletes revisions, so it asks first
                                        v -> host.historyCoordinator()
                                                .changeLimit(
                                                        host.editorSettings().titleOf("history.setMaxTotalMb"),
                                                        HistoryCoordinator.Limit.MAX_TOTAL_MB,
                                                        v))));
        host.registry()
                .register(Command.of(
                        "editor.setLargeFileThreshold",
                        () -> host.editorSettings()
                                .promptIntSetting(
                                        "editor.setLargeFileThreshold",
                                        () -> host.config().getSettings().getLargeFileThreshold(),
                                        0,
                                        Settings.MAX_LARGE_FILE_THRESHOLD,
                                        v -> host.config().getSettings().setLargeFileThreshold(v),
                                        null))); // applies to newly opened files
        host.registry().register(Command.of("view.toggleLargeFileMode", host.editorSettings()::toggleLargeFileMode));
        host.registry()
                .register(Command.of(
                        "view.toggleRipgrep",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleRipgrep",
                                        () -> host.config().getSettings().isRipgrepSearch(),
                                        v -> host.config().getSettings().setRipgrepSearch(v),
                                        host.searchCoordinator()::applyRipgrepSupport)));
        host.registry()
                .register(Command.of(
                        "search.setRipgrepCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "search.setRipgrepCommand",
                                        () -> host.config().getSettings().getRipgrepCommand(),
                                        v -> host.config().getSettings().setRipgrepCommand(v),
                                        host.searchCoordinator()::applyRipgrepSupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleSearchGitignore",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleSearchGitignore",
                                        () -> host.config().getSettings().isSearchRespectGitignore(),
                                        v -> host.config().getSettings().setSearchRespectGitignore(v),
                                        host.searchCoordinator()::applyRipgrepSupport)));
        host.registry()
                .register(Command.of(
                        "mermaid.setMmdcCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "mermaid.setMmdcCommand",
                                        () -> host.config().getSettings().getMmdcPath(),
                                        v -> host.config().getSettings().setMmdcPath(v),
                                        host.mermaid()::applySupport)));
        host.registry()
                .register(Command.of(
                        "mermaid.setMaidCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "mermaid.setMaidCommand",
                                        () -> host.config().getSettings().getMaidPath(),
                                        v -> host.config().getSettings().setMaidPath(v),
                                        host.mermaid()::applySupport)));
        host.registry()
                .register(Command.of(
                        "plugins.toggleRequireSignature",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "plugins.toggleRequireSignature",
                                        () -> host.config().getSettings().isPluginRequireSignature(),
                                        v -> host.config().getSettings().setPluginRequireSignature(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "plugins.setRegistryUrl",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "plugins.setRegistryUrl",
                                        () -> host.config().getSettings().getPluginRegistryUrl(),
                                        v -> host.config().getSettings().setPluginRegistryUrl(v),
                                        null,
                                        v -> v.isEmpty() || Downloads.isHttps(v)
                                                ? null // blank goes back to the built-in registry
                                                : tr("settings.plugins.registryNotHttps"))));
        host.registry().register(Command.of("lsp.toggleServer", host.lspCoordinator()::chooseServerToggle));
        host.registry().register(Command.of("lsp.setServerCommand", host.lspCoordinator()::chooseServerCommand));
        host.registry().register(Command.of("lsp.trustProjectSettings", host.lspCoordinator()::trustProjectSettings));
        host.registry().register(Command.of("debug.toggleAdapter", host.debugCoordinator()::chooseAdapterToggle));
        host.registry().register(Command.of("debug.setAdapterPath", host.debugCoordinator()::chooseAdapterPath));
        host.registry().register(Command.of("debug.showAdapterLog", host.debugCoordinator()::showAdapterLog));
        host.registry()
                .register(Command.of(
                        "install.javaSupport",
                        () -> host.installCoordinator().installSupport(InstallCatalog.Lang.JAVA)));
        host.registry()
                .register(Command.of(
                        "install.pythonSupport",
                        () -> host.installCoordinator().installSupport(InstallCatalog.Lang.PYTHON)));
        host.registry()
                .register(Command.of(
                        "install.jsSupport",
                        () -> host.installCoordinator().installSupport(InstallCatalog.Lang.JAVASCRIPT)));
        host.registry()
                .register(Command.of(
                        "install.mermaidSupport",
                        () -> host.installCoordinator().installSupport(InstallCatalog.Lang.MERMAID)));
        host.registry()
                .register(Command.of(
                        "install.typstCli", () -> host.installCoordinator().installTypstCli()));
        host.registry()
                .register(Command.of(
                        "install.shellTools", () -> host.installCoordinator().installShellTools()));
        host.registry().register(Command.of("install.languageServer", host::chooseInstallServer));
        host.registry()
                .register(Command.of(
                        "install.cancel", () -> host.installCoordinator().cancelInstall()));
        // The project's JDK, Maven, Gradle, sbt and GraalVM (jkit.toml, .sdkmanrc, .editora/settings.json), and every
        // jkit command (jkit-project.dev).
        host.registry()
                .register(Command.of(
                        "toolchain.installProjectTools",
                        () -> host.toolchainCommands().installProjectTools()));
        host.registry()
                .register(Command.of(
                        "toolchain.setProjectJdk",
                        () -> host.toolchainCommands().setProjectTool("jdk")));
        host.registry()
                .register(Command.of(
                        "toolchain.setProjectMaven",
                        () -> host.toolchainCommands().setProjectTool("maven")));
        host.registry()
                .register(Command.of(
                        "toolchain.setProjectGradle",
                        () -> host.toolchainCommands().setProjectTool("gradle")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installJdk",
                        () -> host.toolchainCommands().installWithJkit("jdk")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installMaven",
                        () -> host.toolchainCommands().installWithJkit("maven")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installGradle",
                        () -> host.toolchainCommands().installWithJkit("gradle")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.upgrade", () -> host.toolchainCommands().upgradeJkit()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.setDefault",
                        () -> host.toolchainCommands().setJkitDefault()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.remove", () -> host.toolchainCommands().removeJkitInstall()));
        host.registry()
                .register(Command.of(
                        "toolchain.setProjectSbt",
                        () -> host.toolchainCommands().setProjectTool("sbt")));
        host.registry()
                .register(Command.of(
                        "toolchain.setProjectGraalvm",
                        () -> host.toolchainCommands().setProjectTool("graalvm")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installSbt",
                        () -> host.toolchainCommands().installWithJkit("sbt")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installGraalvm",
                        () -> host.toolchainCommands().installWithJkit("graalvm")));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.sync", () -> host.toolchainCommands().syncProject()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.status", () -> host.toolchainCommands().showStatus()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.doctor", () -> host.toolchainCommands().doctor(false)));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.doctorNetwork",
                        () -> host.toolchainCommands().doctor(true)));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.prune", () -> host.toolchainCommands().prune()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.selfUpdate",
                        () -> host.toolchainCommands().selfUpdate()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.setJdkVendor",
                        () -> host.toolchainCommands().setDefaultVendor(false)));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.setGraalvmVendor",
                        () -> host.toolchainCommands().setDefaultVendor(true)));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.toggleAutoSwitch",
                        () -> host.toolchainCommands().toggleAutoSwitch()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installHook",
                        () -> host.toolchainCommands().installShellHook()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.installs",
                        () -> host.toolchainCommands().showInstalls()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.settings",
                        () -> host.toolchainCommands().openSettings()));
        host.registry()
                .register(Command.of(
                        "toolchain.jkit.website", () -> host.toolchainCommands().openWebsite()));
        host.registry().register(Command.of("view.toggleColumnRuler", host.editorSettings()::toggleColumnRuler));
        host.registry().register(Command.of("editor.setRulers", host.editorSettings()::promptRulers));
        host.registry().register(Command.of("editor.setLanguageRulers", host.editorSettings()::promptLanguageRulers));
        host.registry()
                .register(Command.of(
                        "view.toggleIndentGuides",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleIndentGuides",
                                        () -> host.config().getSettings().isShowIndentGuides(),
                                        host.config().getSettings()::setShowIndentGuides,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry().register(Command.of("view.toggleToolStripe", host::toggleToolStripe));
        host.registry().register(Command.of("view.maximizeToolWindow", host::toggleMaximizedToolWindow));
        host.registry().register(Command.of("view.closeFocusedToolWindow", () -> {
            if (host.toolWindows().keyboardClose(host::setStatus)) {
                EditorBuffer buffer = host.activeBuffer();
                if (buffer != null) {
                    buffer.getFocusedArea().requestFocus();
                }
            }
        }));
        host.registry()
                .register(Command.of(
                        "view.resizeBottomToolWindow", () -> host.toolWindows().keyboardResizeBottom(host::setStatus)));
        host.registry()
                .register(Command.of(
                        "view.resizeHorizontalToolWindowGreater",
                        () -> host.toolWindows().keyboardResizeHorizontal(true, host::setStatus)));
        host.registry()
                .register(Command.of(
                        "view.resizeHorizontalToolWindowLess",
                        () -> host.toolWindows().keyboardResizeHorizontal(false, host::setStatus)));
        host.registry().register(Command.of("view.splitToolWindow", host::showSplitToolWindowPalette));
        host.registry().register(Command.of("view.floatToolWindow", host::toggleFloatingToolWindow));
        host.registry().register(Command.of("view.toggleSimpleMode", host.chrome()::toggleSimpleMode));
        host.registry()
                .register(Command.of(
                        "view.customizeToolbar", () -> host.settingsWindow().showToolbar(host.stage())));
        host.registry()
                .register(Command.of(
                        "toolbar.restoreDefault",
                        () -> host.toolbarCoordinator().restoreDefault()));
        host.registry()
                .register(Command.of(
                        "view.toggleInstallPrompts",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleInstallPrompts",
                                        () -> host.config().getSettings().isLspInstallPrompts(),
                                        v -> host.config().getSettings().setLspInstallPrompts(v),
                                        () -> host.maybeOfferInstall(host.activeBuffer()))));
        host.registry().register(Command.of("view.togglePlugins", host.pluginCoordinator()::toggleSupport));
        host.registry().register(Command.of("plugins.browse", host.pluginCoordinator()::browse));
        host.registry().register(Command.of("plugins.installFromDisk", host.pluginCoordinator()::installFromDisk));
        host.registry()
                .register(Command.of(
                        "plugins.enablePlugin",
                        () -> host.pluginCoordinator().pickInstalled(PluginCoordinator.InstalledAction.ENABLE)));
        host.registry()
                .register(Command.of(
                        "plugins.disablePlugin",
                        () -> host.pluginCoordinator().pickInstalled(PluginCoordinator.InstalledAction.DISABLE)));
        host.registry()
                .register(Command.of(
                        "plugins.removePlugin",
                        () -> host.pluginCoordinator().pickInstalled(PluginCoordinator.InstalledAction.REMOVE)));
        host.registry().register(Command.of("workspace.manageTrust", host::showTrustedFolders));
        host.registry().register(Command.of("workspace.revokeTrust", host::revokeTrustForActiveRoot));
        host.lspCoordinator().xmlTrust().broadcast = () -> {
            WindowManager windows = host.windowManager();
            if (windows != null) {
                windows.broadcastTrustChanged();
            } else {
                host.lspCoordinator().reloadProjectSettings();
            }
        };
        host.registry()
                .register(
                        Command.of(XmlFolderTrust.COMMAND, host.lspCoordinator().xmlTrust()::trustFolder));
        host.registry().register(Command.of("config.export", host::exportConfig));
        host.registry().register(Command.of("config.import", host::importConfig));
        // Settings sync is one service for the whole process; each window's Settings window holds it.
        host.registry()
                .register(Command.of("sync.setup", () -> host.settingsWindow().showSync(host.stage())));
        host.registry().register(Command.of("sync.now", () -> {
            SettingsSync sync = host.settingsWindow().settingsSync();
            if (sync != null) {
                sync.syncNow();
            }
        }));
        host.registry()
                .register(Command.of(
                        "sync.toggleAuto",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "sync.toggleAuto",
                                        () -> host.config().getSettings().isSyncAuto(),
                                        v -> host.config().getSettings().setSyncAuto(v),
                                        () -> {
                                            SettingsSync sync =
                                                    host.settingsWindow().settingsSync();
                                            if (sync != null) {
                                                sync.settingsChanged();
                                            }
                                        })));
        host.registry().register(Command.of("editor.setIndentStyle", host.editorSettings()::chooseIndentStyle));
        host.exports().registerCommands(host.registry());
        host.exports().csvShown = host.csvCoordinator()::shownFor;
        // The Project Map's two toolbar buttons as commands, so the palette and the keymaps reach them.
        host.registry().register(Command.of("projectMap.print", () -> projectMapOutput(true)));
        host.registry().register(Command.of("projectMap.exportPdf", () -> projectMapOutput(false)));
        // A playing trail's stops; on the map, Shortcut+→ / Shortcut+← and Escape do the same.
        host.registry().register(Command.of("projectMap.trailNext", () -> projectMapTrail(1)));
        host.registry().register(Command.of("projectMap.trailPrevious", () -> projectMapTrail(-1)));
        host.registry().register(Command.of("projectMap.trailClose", () -> projectMapTrail(0)));
        // What a declaration calls, as cards (Map code navigation): typed in a card or on a declaration row the Map
        // runs it there; from the palette it asks the card or row the Map's keyboard was last on.
        host.registry().register(Command.of(MapCardLinks.CALLEES_COMMAND, () -> {
            ProjectPanel panel = host.projectPanel();
            if (panel == null || !panel.mapNavigationCommand(MapCardLinks.CALLEES_COMMAND)) {
                host.setStatus(tr("status.projectMap.calleesWhere"));
            }
        }));
        host.registry().register(Command.of("markwhen.toggleView", host.previews()::toggleMarkwhenView));
        host.registry().register(Command.of("structured.toggleView", host.previews()::toggleStructuredView));
        // Two file-type-agnostic view-mode toggles replace the former per-type view.toggle*Preview palette
        // commands (Structured/SVG/Crontab/Fstab/Systemd/SshConfig/Dockerfile/GitHubActions): one flips
        // Editor ⇄ full Preview, the other Editor ⇄ Split (editor+preview). Those preview types can still be
        // enabled/disabled per-type via Settings → Editor.
        host.registry()
                .register(Command.of(
                        "view.togglePreview",
                        () -> host.previews().togglePreviewMode(EditorBuffer.MarkdownViewMode.PREVIEW)));
        host.registry()
                .register(Command.of(
                        "view.toggleSplitPreview",
                        () -> host.previews().togglePreviewMode(EditorBuffer.MarkdownViewMode.SPLIT)));
        host.registry().register(Command.of("mermaid.export", host.mermaid()::export));
        host.registry().register(Command.of("diagram.export", host.diagram()::export));
        host.registry()
                .register(Command.of(
                        "view.toggleDiagramSupport",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleDiagramSupport",
                                        () -> host.config().getSettings().isDiagramSupport(),
                                        v -> host.config().getSettings().setDiagramSupport(v),
                                        host.diagram()::applySupport)));
        host.registry()
                .register(Command.of(
                        "diagram.setDotCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "diagram.setDotCommand",
                                        () -> host.config().getSettings().getDotPath(),
                                        v -> host.config().getSettings().setDotPath(v),
                                        host.diagram()::applySupport)));
        host.registry()
                .register(Command.of(
                        "diagram.setPlantumlCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "diagram.setPlantumlCommand",
                                        () -> host.config().getSettings().getPlantumlPath(),
                                        v -> host.config().getSettings().setPlantumlPath(v),
                                        host.diagram()::applySupport)));
        host.registry().register(Command.of("typst.export", host.typst()::export));
        host.registry()
                .register(Command.of(
                        "view.toggleTypstSupport",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleTypstSupport",
                                        () -> host.config().getSettings().isTypstSupport(),
                                        v -> host.config().getSettings().setTypstSupport(v),
                                        () -> {
                                            host.typst().applySupport();
                                            host.editorSettings()
                                                    .applyViewSettingsToAllBuffers(
                                                            host.config().getSettings());
                                        })));
        host.registry()
                .register(Command.of(
                        "typst.setCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "typst.setCommand",
                                        () -> host.config().getSettings().getTypstPath(),
                                        v -> host.config().getSettings().setTypstPath(v),
                                        host.typst()::applySupport)));
        host.registry().register(Command.of("htmlPreview.open", host.htmlPreview()::open));
        host.registry().register(Command.of("htmlPreview.openIn", host.htmlPreview()::openIn));
        host.registry().register(Command.of("view.toggleHtmlPreview", host.htmlPreview()::toggle));
        host.registry().register(Command.of("log.toggleFollow", host.logViewer()::toggleFollowCommand));
        host.registry().register(Command.of("log.viewAsLog", host.logViewer()::viewAsLog));
        host.registry().register(Command.of("log.setLevelFilter", host.logViewer()::setLevelFilter));
        host.registry().register(Command.of("log.setRegexFilter", host.logViewer()::setRegexFilter));
        host.registry().register(Command.of("log.setHideFilter", host.logViewer()::setHideFilter));
        host.registry().register(Command.of("log.focusFilter", host.logViewer()::focusFilter));
        host.registry().register(Command.of("log.clearFilter", host.logViewer()::clearFilter));
        host.registry().register(Command.of("log.goToTime", host.logViewer()::goToTime));
        host.registry().register(Command.of("log.setTimeRange", host.logViewer()::setTimeRange));
        host.registry()
                .register(Command.of("log.showFromCaret", () -> host.logViewer().timeRangeAtCaret(true)));
        host.registry()
                .register(Command.of("log.showUpToCaret", () -> host.logViewer().timeRangeAtCaret(false)));
        host.registry().register(Command.of("log.clearTimeRange", host.logViewer()::clearTimeRange));
        host.registry().register(Command.of("log.openStream", host.logViewer()::openLogStream));
        host.registry().register(Command.of("log.summarize", host.logViewer()::summarize));
        host.registry().register(Command.of("log.mergeLogs", host.logViewer()::mergeLogs));
        host.registry().register(Command.of("log.nextError", host.logViewer()::jumpToNextError));
        host.registry().register(Command.of("log.previousError", host.logViewer()::jumpToPreviousError));
        host.registry().register(Command.of("view.toggleLogViewer", host.logViewer()::toggleViewer));
        host.registry()
                .register(Command.of(
                        "view.toggleCsvGrid",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleCsvGrid",
                                        () -> host.config().getSettings().isCsvPreview(),
                                        host.config().getSettings()::setCsvPreview,
                                        () -> {
                                            host.csvCoordinator()
                                                    .applySupport(); // (de)attach the in-editor grid on every CSV
                                            // buffer
                                            host.updateBufferToolWindows();
                                        })));
        // The structured-data preview had a Settings checkbox but no palette command, against the
        // every-setting-is-a-command convention — and once structured.* is gated on it, the palette would
        // otherwise have no way to switch it back on.
        host.registry()
                .register(Command.of(
                        "view.toggleStructuredPreview",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleStructuredPreview",
                                        () -> host.config().getSettings().isStructuredPreview(),
                                        host.config().getSettings()::setStructuredPreview,
                                        () -> {
                                            host.editorSettings()
                                                    .applyViewSettingsToAllBuffers(
                                                            host.config().getSettings());
                                            host.settingsWindow().syncAll();
                                        })));
        host.registry()
                .register(Command.of(
                        "view.toggleStickyScroll",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleStickyScroll",
                                        () -> host.config().getSettings().isStickyScroll(),
                                        host.config().getSettings()::setStickyScroll,
                                        () -> {
                                            host.editorSettings()
                                                    .applyViewSettingsToAllBuffers(
                                                            host.config().getSettings());
                                            host.settingsWindow().syncAll();
                                        })));
        host.registry()
                .register(Command.of(
                        "view.toggleExtendedWindow",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleExtendedWindow",
                                        () -> host.config().getSettings().isExtendedWindow(),
                                        host.config().getSettings()::setExtendedWindow,
                                        () -> {
                                            host.settingsWindow().syncAll();
                                            // Nothing to re-apply live: a stage's style is fixed once it has been
                                            // shown.
                                            host.setStatus(tr("status.extendedWindow.restart"));
                                        })));
        host.registry().register(Command.of("pom.toggleView", host.previews()::togglePomView));
        host.registry()
                .register(Command.of(
                        "view.togglePomPreview",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePomPreview",
                                        () -> host.config().getSettings().isPomPreview(),
                                        host.config().getSettings()::setPomPreview,
                                        () -> {
                                            host.editorSettings()
                                                    .applyViewSettingsToAllBuffers(
                                                            host.config().getSettings());
                                            host.settingsWindow().syncAll();
                                        })));
        host.registry()
                .register(Command.of(
                        "view.toggleBracketColors",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleBracketColors",
                                        () -> host.config().getSettings().isBracketColors(),
                                        host.config().getSettings()::setBracketColors,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleCsvRainbow",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleCsvRainbow",
                                        () -> host.config().getSettings().isCsvRainbow(),
                                        host.config().getSettings()::setCsvRainbow,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleAutoRenameTag",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAutoRenameTag",
                                        () -> host.config().getSettings().isAutoRenameTag(),
                                        host.config().getSettings()::setAutoRenameTag,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleAutoFill",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAutoFill",
                                        () -> host.config().getSettings().isAutoFill(),
                                        host.config().getSettings()::setAutoFill,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleAbbrevMode",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAbbrevMode",
                                        () -> host.config().getSettings().isAbbrevMode(),
                                        host.config().getSettings()::setAbbrevMode,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry().register(Command.of("edit.expandAbbrev", host.editing()::expandAbbrev));
        host.registry().register(Command.of("edit.defineAbbrev", host.editing()::defineAbbrev));
        host.registry()
                .register(
                        Command.of("abbrev.manage", () -> host.settingsWindow().showAbbreviations(host.stage())));
        host.registry()
                .register(Command.of(
                        "view.toggleAutoCloseTags",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAutoCloseTags",
                                        () -> host.config().getSettings().isAutoCloseTags(),
                                        host.config().getSettings()::setAutoCloseTags,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry().register(Command.of("mcp.copyEndpoint", () -> host.ifMcp(host::copyMcpEndpoint)));
        host.registry().register(Command.of("mcp.copyHttpEndpoint", () -> host.ifMcp(host::copyMcpHttpEndpoint)));
        host.registry().register(Command.of("view.toggleMcp", host::toggleMcpSupport));
        // Experimental: Claude Code's IDE connection (lock file + WebSocket), and an @-mention over it.
        host.registry()
                .register(Command.of(
                        "claudeIde.toggleTrial",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "claudeIde.toggleTrial",
                                        () -> host.config().getSettings().isClaudeIdeTrial(),
                                        v -> host.config().getSettings().setClaudeIdeTrial(v),
                                        host::applyClaudeIde)));
        host.registry().register(Command.of("claudeIde.sendSelection", () -> host.ifMcp(host::sendSelectionToClaude)));
        host.registry()
                .register(Command.of(
                        "view.toggleAiEnabled",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAiEnabled",
                                        () -> host.config().getSettings().isAiEnabled(),
                                        v -> host.config().getSettings().setAiEnabled(v),
                                        () -> {
                                            host.applyAgentSupport();
                                            host.aiCoordinator().applySupport();
                                        })));
        host.registry().register(Command.of("tool.agent", host.agentCoordinator()::toggleToolWindow));
        host.registry().register(Command.of("view.agentLayout", host::toggleAgentLayout));
        host.registry().register(Command.of("agent.focusChat", host::focusAgentChat));
        host.registry().register(Command.of("agent.newSession", host.agentCoordinator()::newSession));
        // Whether the AI Agent's next session gets Editora's own MCP tools (while the MCP server is on).
        host.registry()
                .register(Command.of(
                        "agent.toggleEditoraTools",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "agent.toggleEditoraTools",
                                        () -> host.config().getSettings().isAgentEditoraTools(),
                                        v -> host.config().getSettings().setAgentEditoraTools(v),
                                        () -> {})));
        // Whether the Claude Code CLI agent is asked, in its system prompt, to prefer those tools
        // (docs/ade-sessions.md).
        host.registry()
                .register(Command.of(
                        "agent.togglePreferEditoraTools",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "agent.togglePreferEditoraTools",
                                        () -> host.config().getSettings().isAgentPreferEditoraTools(),
                                        v -> host.config().getSettings().setAgentPreferEditoraTools(v),
                                        () -> {})));
        // A desktop notification when another window's AI Agent waits for you or finishes its turn.
        host.registry()
                .register(Command.of(
                        "agent.toggleNotify",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "agent.toggleNotify",
                                        () -> host.config().getSettings().isAgentNotify(),
                                        v -> host.config().getSettings().setAgentNotify(v),
                                        () -> {})));
        host.registry().register(Command.of("agent.addSelection", host.agentCoordinator()::addSelectionToPrompt));
        host.registry().register(Command.of("agent.copyLastAnswer", host.agentCoordinator()::copyLastAnswer));
        host.registry().register(Command.of("agent.fixProblemAtCaret", host.agentCoordinator()::fixProblemAtCaret));
        host.registry()
                .register(Command.of(
                        "agent.permission.allow", () -> host.agentCoordinator().answerPermission("allow_once")));
        host.registry()
                .register(Command.of(
                        "agent.permission.allowAlways",
                        () -> host.agentCoordinator().answerPermission("allow_always")));
        host.registry()
                .register(Command.of(
                        "agent.permission.reject", () -> host.agentCoordinator().answerPermission("reject_once")));
        host.registry().register(Command.of("agent.stop", host.agentCoordinator()::stopTurn));
        host.registry().register(Command.of("agent.selectModel", host.agentCoordinator()::pickModel));
        host.registry().register(Command.of("agent.selectMode", host.agentCoordinator()::pickMode));
        host.registry().register(Command.of("agent.selectClient", host.agentCoordinator()::pickAgentClient));
        host.registry().register(Command.of("agent.resumeSession", host.agentCoordinator()::resumeSessionPicker));
        host.registry().register(Command.of("agent.toggleChats", host.agentCoordinator()::toggleChats));
        host.registry()
                .register(Command.of(
                        "agent.nextChat", () -> host.agentCoordinator().stepChat(1)));
        host.registry()
                .register(Command.of(
                        "agent.previousChat", () -> host.agentCoordinator().stepChat(-1)));
        host.registry().register(Command.of("agent.toggleStepDetail", host.agentCoordinator()::toggleStepDetail));
        host.registry().register(Command.of("agent.newChatInWorktree", host.agentCoordinator()::newChatInWorktree));
        host.registry().register(Command.of("agent.moveChatToWorktree", host.agentCoordinator()::moveChatToWorktree));
        host.registry()
                .register(Command.of(
                        "view.toggleAgent",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAgent",
                                        () -> host.config().getSettings().isAgentSupport(),
                                        v -> host.config().getSettings().setAgentSupport(v),
                                        host::applyAgentSupport)));
        host.registry()
                .register(Command.of(
                        "agent.setCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "agent.setCommand",
                                        () -> host.config().getSettings().getAgentCommand(),
                                        v -> host.config().getSettings().setAgentCommand(v),
                                        host::applyAgentSupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleAgentContext",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAgentContext",
                                        () -> host.config().getSettings().isAgentIncludeContext(),
                                        v -> host.config().getSettings().setAgentIncludeContext(v),
                                        null))); // read fresh on the next sendPrompt call — nothing cached to re-push
        host.registry().register(Command.of("ai.generateCommitMessage", host.aiCoordinator()::generateCommitMessage));
        host.registry().register(Command.of("ai.explainSelection", host.aiCoordinator()::explainSelection));
        host.registry().register(Command.of("ai.rewriteSelection", host.aiCoordinator()::rewriteSelection));
        host.registry().register(Command.of("ai.fixSelection", host.aiCoordinator()::fixSelection));
        host.registry().register(Command.of("ai.simplifySelection", host.aiCoordinator()::simplifySelection));
        host.registry().register(Command.of("ai.addTypes", host.aiCoordinator()::addTypes));
        host.registry().register(Command.of("ai.convertSelection", host.aiCoordinator()::convertSelection));
        host.registry().register(Command.of("ai.addDocs", host.aiCoordinator()::addDocs));
        host.registry().register(Command.of("ai.generateTests", host.aiCoordinator()::generateTests));
        host.registry().register(Command.of("ai.reviewSelection", host.aiCoordinator()::reviewSelection));
        host.registry().register(Command.of("ai.explainError", host.aiCoordinator()::explainError));
        host.registry().register(Command.of("ai.suggestName", host.aiCoordinator()::suggestName));
        host.registry().register(Command.of("ai.regexFromDescription", host.aiCoordinator()::regexFromDescription));
        host.registry()
                .register(Command.of(
                        "ai.shellCommandFromDescription", host.aiCoordinator()::shellCommandFromDescription));
        host.registry().register(Command.of("ai.generatePrDescription", host.aiCoordinator()::generatePrDescription));
        host.registry().register(Command.of("ai.cancel", host.aiCoordinator()::cancel));
        host.registry()
                .register(Command.of(
                        "view.toggleAi",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAi",
                                        () -> host.config().getSettings().isAiSupport(),
                                        v -> host.config().getSettings().setAiSupport(v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "ai.setModel",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "ai.setModel",
                                        () -> host.config().getSettings().getAiModelFor(aiProvider()),
                                        v -> host.config().getSettings().setAiModelFor(aiProvider(), v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "view.toggleAiCompletion",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAiCompletion",
                                        () -> host.config().getSettings().isAiInlineCompletion(),
                                        v -> host.config().getSettings().setAiInlineCompletion(v),
                                        host.editorSettings()::applyAutocomplete)));
        host.registry()
                .register(Command.of(
                        "ai.setCompletionModel",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "ai.setCompletionModel",
                                        () -> host.config().getSettings().getAiCompletionModelFor(aiProvider()),
                                        v -> host.config().getSettings().setAiCompletionModelFor(aiProvider(), v),
                                        null)));
        host.registry()
                .register(Command.of(
                        "ai.setProvider",
                        () -> host.editorSettings()
                                .chooseSetting(
                                        "ai.setProvider",
                                        AiProvider::ids,
                                        id -> tr("settings.ai.provider." + id),
                                        id -> {
                                            host.config().getSettings().setAiProvider(id);
                                            host.aiCoordinator().applySupport();
                                            host.requestSave();
                                            host.editorSettings()
                                                    .applyAutocomplete(); // re-gate inline completion (key requirement
                                            // changed)
                                            if (host.settingsWindow() != null) {
                                                host.settingsWindow().syncAll();
                                            }
                                            host.setStatus(tr(
                                                    "status.settingChanged",
                                                    host.editorSettings().commandTitle("ai.setProvider"),
                                                    tr("settings.ai.provider." + id)));
                                        })));
        host.registry()
                .register(Command.of(
                        "ai.setEndpoint",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "ai.setEndpoint",
                                        () -> host.config().getSettings().getAiEndpointFor(aiProvider()),
                                        v -> host.config().getSettings().setAiEndpointFor(aiProvider(), v),
                                        null)));
        host.registry().register(Command.of("ai.testConnection", host.aiCoordinator()::testConnection));
        registerEditoraAgentSettings();
        host.registry()
                .register(Command.of(
                        "agent.setLmstudioCommand",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "agent.setLmstudioCommand",
                                        () -> host.config().getSettings().getLmstudioAgentCommand(),
                                        value -> host.config().getSettings().setLmstudioAgentCommand(value),
                                        () -> {
                                            host.agentCoordinator().invalidateDetection();
                                            host.applyAgentSupport();
                                        })));
        host.registry().register(Command.of("view.toggleLineHighlight", host.editorSettings()::toggleLineHighlight));
        host.registry().register(Command.of("view.toggleLineNumbers", host.editorSettings()::toggleLineNumbers));
        host.registry().register(Command.of("view.toggleMinimap", host.editorSettings()::toggleMinimap));
        host.registry().register(Command.of("view.toggleWordWrap", host.editorSettings()::toggleWordWrap));
        host.registry()
                .register(Command.of(
                        "view.toggleAdminSave",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleAdminSave",
                                        () -> host.config().getSettings().isAdminSave(),
                                        v -> host.config().getSettings().setAdminSave(v),
                                        host::applyAdminSaveSupport)));
        host.registry().register(Command.of("view.toggleWhitespace", host.editorSettings()::toggleWhitespace));
        host.registry().register(Command.of("view.toggleSpellCheck", host.editorSettings()::toggleSpellCheck));
        host.registry().register(Command.of("view.toggleAutocomplete", host.editorSettings()::toggleAutocomplete));
        host.registry()
                .register(Command.of("view.toggleAutocompleteProse", host.editorSettings()::toggleAutocompleteProse));
        host.registry()
                .register(Command.of(
                        "view.toggleAutocompleteSnippets", host.editorSettings()::toggleAutocompleteSnippets));
        host.registry()
                .register(
                        Command.of("view.toggleAutocompleteMermaid", host.editorSettings()::toggleAutocompleteMermaid));
        host.registry().register(Command.of("view.toggleMultiCaret", host.editorSettings()::toggleMultiCaret));
        host.registry()
                .register(Command.of(
                        "view.toggleCopyLineWhenNoSelection",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleCopyLineWhenNoSelection",
                                        () -> host.config().getSettings().isCopyLineWhenNoSelection(),
                                        host.config().getSettings()::setCopyLineWhenNoSelection,
                                        null)));
        host.registry().register(Command.of("edit.copyWithHighlighting", host.editing()::copyWithHighlighting));
        host.registry()
                .register(Command.of(
                        "view.toggleCopyWithHighlighting",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleCopyWithHighlighting",
                                        () -> host.config().getSettings().isCopyWithSyntaxHighlighting(),
                                        host.config().getSettings()::setCopyWithSyntaxHighlighting,
                                        null)));
        host.registry()
                .register(Command.of(
                        "edit.addCaretNextOccurrence",
                        () -> host.withMultiCaret(EditorBuffer::addCaretNextOccurrence)));
        host.registry().register(Command.of("edit.splitSelectionIntoLines", () -> splitIntoLines(false)));
        host.registry().register(Command.of("edit.addCaretsToLineEnds", () -> splitIntoLines(true)));
        host.registry()
                .register(Command.of(
                        "edit.skipOccurrence",
                        () -> host.withMultiCaret(b -> b.skipOccurrence(
                                moved -> { // searched off the FX thread
                                    if (!moved) {
                                        host.setStatus(tr("status.multiCaret.noOtherOccurrence"));
                                    }
                                }))));
        host.registry()
                .register(Command.of(
                        "edit.undoLastCaret",
                        () -> host.withMultiCaret(b -> {
                            if (!b.undoLastCaret()) {
                                host.setStatus(tr("status.multiCaret.single"));
                            }
                        })));
        host.registry()
                .register(Command.of("edit.addCaretAbove", () -> host.withMultiCaret(EditorBuffer::addCaretAbove)));
        host.registry()
                .register(Command.of("edit.addCaretBelow", () -> host.withMultiCaret(EditorBuffer::addCaretBelow)));
        host.registry()
                .register(Command.of("edit.collapseCarets", () -> host.withMultiCaret(EditorBuffer::collapseCarets)));
        host.registry().register(Command.of("file.newFileOfType", host.templateActions()::newFileOfTypePicker));
        host.registry()
                .register(
                        Command.of("template.new", () -> host.templateActions().newFromTemplate(null)));
        host.registry()
                .register(Command.of(
                        "template.newInFolder",
                        () -> host.templateActions()
                                .newFromTemplate(host.templateActions().defaultNewDir())));
        host.registry().register(Command.of("project.newFromTemplate", host.templateActions()::newProjectFromTemplate));
        host.registry().register(Command.of("project.editSettings", host::editProjectSettings));
        host.registry().register(Command.of("template.reload", host.templateActions()::reloadTemplates));
        host.registry().register(Command.of("template.editUser", host.templateActions()::editUserTemplates));
        host.registry()
                .register(Command.of(
                        "template.manage", () -> host.settingsWindow().showTemplates(host.stage())));
        SpellCoordinator spell = host.editorSettings().spell();
        host.registry().register(Command.of("spell.setLanguage", spell::chooseLanguage));
        host.registry().register(Command.of("spell.nextMisspelling", spell::nextMisspelling));
        host.registry().register(Command.of("spell.previousMisspelling", spell::previousMisspelling));
        host.registry().register(Command.of("spell.correctWord", spell::correctWord));
        host.registry().register(Command.of("spell.addWord", spell::addWordToDictionary));
        host.registry().register(Command.of("spell.ignoreWord", spell::ignoreWord));
        host.registry().register(Command.of("spell.toggleForLanguage", spell::toggleForLanguage));
        host.registry().register(Command.of("spell.reloadDictionary", spell::reloadDictionary));
        host.registry()
                .register(Command.of(
                        "spell.manageDictionary", () -> host.settingsWindow().showSpellCheck(host.stage())));
        host.registry()
                .register(Command.of("view.togglePersonalDictionary", host.editorSettings()::togglePersonalDictionary));
        host.registry()
                .register(
                        Command.of("view.toggleTechnicalDictionary", host.editorSettings()::toggleTechnicalDictionary));
        host.registry().register(Command.of("view.toggleToolbar", host.chrome()::toggleToolbar));
        host.registry().register(Command.of("view.toggleStatusBar", host.chrome()::toggleStatusBar));
        host.registry().register(Command.of("view.toggleTabBar", host.chrome()::toggleTabBar));
        host.registry().register(Command.of("view.toggleBreadcrumb", host.chrome()::toggleBreadcrumb));
        host.registry().register(Command.of("view.toggleZen", host.chrome()::toggleZen));
        host.registry().register(Command.of("view.toggleExpert", host.chrome()::toggleExpert));
        host.registry().register(Command.of("view.toggleReadOnly", host::toggleReadOnly));
        host.registry().register(Command.of("file.toggleAutoSave", host::toggleAutoSave));
        host.registry()
                .register(Command.of(
                        "recent.jump", () -> host.navigation().recentPalette.show(host.stage())));
        host.registry()
                .register(Command.of(
                        "structure.jump",
                        () -> host.navigation().structurePalette.show(host.stage())));
        host.registry()
                .register(Command.of(
                        "buffer.jump", () -> host.navigation().openFilesPalette.show(host.stage())));
        host.registry()
                .register(Command.of(
                        "tool.jump", () -> host.navigation().toolWindowPalette.show(host.stage())));
        host.registry()
                .register(Command.of(
                        "undoHistory.jump",
                        () -> host.navigation().undoHistoryPalette.show(host.stage())));
        host.registry().register(Command.of("bookmarks.toggle", host.bookmarkCoordinator()::toggleAtCaret));
        host.registry().register(Command.of("bookmarks.editNote", host.bookmarkCoordinator()::editNoteAtCaret));
        host.registry()
                .register(Command.of(
                        "bookmarks.next", () -> host.bookmarkCoordinator().jump(true)));
        host.registry()
                .register(Command.of(
                        "bookmarks.previous", () -> host.bookmarkCoordinator().jump(false)));
        host.registry().register(Command.of("bookmarks.jump", host.bookmarkCoordinator()::openJumpPalette));
        host.registry().register(Command.of("bookmarks.clearFile", host.bookmarkCoordinator()::clearInFile));
        host.registry().register(Command.of("bookmarks.setMnemonic", host.bookmarkCoordinator()::setMnemonicAtCaret));
        // One command per digit, so each is a single chord rather than a chord plus a prompt — which is
        // the entire point of a mnemonic. Each has its own command.<id> and command.<id>.desc key, like every
        // built-in command, so the palette shows a description and the title follows the UI language.
        for (char digit : BookmarkMnemonics.DIGITS.toCharArray()) {
            String key = String.valueOf(digit);
            host.registry()
                    .register(Command.of(
                            "bookmarks.gotoMnemonic" + key,
                            () -> host.bookmarkCoordinator().gotoMnemonic(key)));
        }
        host.registry()
                .register(Command.of(
                        "notes.add", () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::addNoteAtCaret)));
        host.registry()
                .register(Command.of(
                        "notes.editNote",
                        () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::editNoteAtCaret)));
        host.registry()
                .register(Command.of(
                        "notes.toggleResolved",
                        () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::toggleResolvedAtCaret)));
        host.registry()
                .register(Command.of(
                        "notes.next",
                        () -> host.notesCoordinator()
                                .ifEnabled(() -> host.notesCoordinator().jumpNote(true))));
        host.registry()
                .register(Command.of(
                        "notes.previous",
                        () -> host.notesCoordinator()
                                .ifEnabled(() -> host.notesCoordinator().jumpNote(false))));
        host.registry()
                .register(Command.of(
                        "notes.jump",
                        () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::openJumpPalette)));
        host.registry()
                .register(Command.of(
                        "notes.search", () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::searchNotes)));
        host.registry()
                .register(Command.of(
                        "notes.delete",
                        () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::deleteNoteAtCaret)));
        host.registry()
                .register(Command.of(
                        "notes.export", () -> host.notesCoordinator().ifEnabled(host.notesCoordinator()::exportNotes)));
        host.registry()
                .register(Command.of(
                        "snippets.insert", () -> host.snippetCoordinator().showPicker()));
        host.registry()
                .register(Command.of(
                        "snippets.surround", () -> host.snippetCoordinator().surround()));
        host.registry()
                .register(Command.of(
                        "emmet.expandAbbreviation",
                        () -> host.snippetCoordinator().expandEmmet()));
        // A user file that does not parse loads as "no snippets"; reload says so rather than claim success.
        host.registry()
                .register(Command.of(
                        "snippets.reload", () -> host.snippetCoordinator().reload()));
        host.registry()
                .register(Command.of(
                        "snippets.endSession", () -> host.snippetCoordinator().endSession()));
        host.registry()
                .register(Command.of(
                        "view.toggleSnippetTabExpansion",
                        () -> host.snippetCoordinator().toggleTabExpansion()));
        host.registry()
                .register(Command.of(
                        "snippets.editUser", () -> host.snippetCoordinator().editUserSnippets()));
        host.registry()
                .register(Command.of(
                        "snippets.manage", () -> host.settingsWindow().showSnippets(host.stage())));
        host.registry()
                .register(Command.of(
                        "view.toggleMenuBar",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleMenuBar",
                                        () -> host.config().getSettings().isShowMenuBar(),
                                        host.config().getSettings()::setShowMenuBar,
                                        host.chrome()::applyChromeVisibility)));
        host.registry().register(Command.of("view.splitVertical", host::onSplitVertical));
        host.registry().register(Command.of("view.splitHorizontal", host::onSplitHorizontal));
        host.registry().register(Command.of("view.unsplit", host::unsplit));
        // Editor *groups* — a different axis from the two commands above, which split the active buffer into
        // two views of the same document. These move a tab into its own group so two different files show
        // side by side.
        host.registry()
                .register(Command.of("view.splitEditorRight", () -> host.splitEditorGroup(Orientation.HORIZONTAL)));
        host.registry().register(Command.of("view.splitEditorDown", () -> host.splitEditorGroup(Orientation.VERTICAL)));
        host.registry().register(Command.of("view.moveToNextGroup", host::moveTabToNextGroup));
        host.registry().register(Command.of("view.focusNextGroup", host::focusNextEditorGroup));
        host.registry().register(Command.of("view.unsplitEditorGroups", host::unsplitEditorGroups));
        host.registry()
                .register(Command.of(
                        "view.markdownEditor",
                        () -> host.previews().setActiveMarkdownMode(EditorBuffer.MarkdownViewMode.EDITOR)));
        host.registry()
                .register(Command.of(
                        "view.markdownSplit",
                        () -> host.previews().setActiveMarkdownMode(EditorBuffer.MarkdownViewMode.SPLIT)));
        host.registry()
                .register(Command.of(
                        "view.markdownPreview",
                        () -> host.previews().setActiveMarkdownMode(EditorBuffer.MarkdownViewMode.PREVIEW)));
        host.registry()
                .register(
                        Command.of("view.markdownZoomIn", () -> host.previews().markdownZoom(1)));
        host.registry()
                .register(
                        Command.of("view.markdownZoomOut", () -> host.previews().markdownZoom(-1)));
        host.registry()
                .register(Command.of(
                        "view.markdownZoomReset", () -> host.previews().markdownZoom(0)));
        host.registry()
                .register(Command.of("view.toggleMarkdownPreviewTheme", host.previews()::toggleMarkdownPreviewTheme));
        host.registry()
                .register(Command.of(
                        "view.markdownPreviewToSide", () -> host.previews().openPreviewTab(true)));
        host.registry()
                .register(Command.of(
                        "view.markdownPreviewTab", () -> host.previews().openPreviewTab(false)));
        host.registry().register(Command.of("view.toggleMarkdownPreviewLock", host.previews()::togglePreviewLock));
        // Markdown editing (markdown buffers only; no-op with a status elsewhere).
        host.registry()
                .register(Command.of("markdown.bold", () -> host.previews().markdownInline("**")));
        host.registry()
                .register(Command.of("markdown.italic", () -> host.previews().markdownInline("*")));
        host.registry()
                .register(Command.of(
                        "markdown.strikethrough", () -> host.previews().markdownInline("~~")));
        host.registry()
                .register(Command.of("markdown.code", () -> host.previews().markdownInline("`")));
        host.registry()
                .register(Command.of(
                        "markdown.link", () -> host.previews().withMarkdown(EditorBuffer::formatLinkFromClipboard)));
        host.registry()
                .register(Command.of(
                        "markdown.bulletList", () -> host.previews().withMarkdown(EditorBuffer::formatBulletList)));
        host.registry()
                .register(Command.of(
                        "markdown.taskList", () -> host.previews().withMarkdown(EditorBuffer::formatTaskList)));
        host.registry().register(Command.of("markdown.insertTable", host.previews()::markdownInsertTableViaText));
        host.registry()
                .register(Command.of(
                        "markdown.tableAddRow",
                        () -> host.previews().markdownTable(b -> b.tableAddRow(), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableDeleteRow",
                        () -> host.previews()
                                .markdownTable(b -> b.tableDeleteRow(), "status.markdown.tableHeaderRow")));
        host.registry()
                .register(Command.of(
                        "markdown.tableAddColumn",
                        () -> host.previews().markdownTable(b -> b.tableAddColumn(), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableDeleteColumn",
                        () -> host.previews()
                                .markdownTable(b -> b.tableDeleteColumn(), "status.markdown.tableLastColumn")));
        host.registry()
                .register(Command.of(
                        "markdown.tableAlignLeft",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.tableSetAlignment(MarkdownTable.Align.LEFT),
                                        "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableAlignCenter",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.tableSetAlignment(MarkdownTable.Align.CENTER),
                                        "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableAlignRight",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.tableSetAlignment(MarkdownTable.Align.RIGHT),
                                        "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.headingPromote", () -> host.previews().withMarkdown(b -> b.formatHeading(-1))));
        host.registry()
                .register(Command.of(
                        "markdown.headingDemote", () -> host.previews().withMarkdown(b -> b.formatHeading(1))));
        host.registry().register(Command.of("markdown.openLink", host.previews()::markdownOpenLink));
        // Typst markup formatting (mirrors the markdown.* set; Typst uses *bold*, _emph_, `raw`, = headings).
        host.registry().register(Command.of("typst.bold", () -> host.previews().withTypst(b -> b.formatInline("*"))));
        host.registry().register(Command.of("typst.emph", () -> host.previews().withTypst(b -> b.formatInline("_"))));
        host.registry().register(Command.of("typst.raw", () -> host.previews().withTypst(b -> b.formatInline("`"))));
        host.registry()
                .register(Command.of(
                        "typst.link", () -> host.previews().withTypst(EditorBuffer::formatLinkFromClipboard)));
        host.registry()
                .register(Command.of(
                        "typst.bulletList", () -> host.previews().withTypst(EditorBuffer::formatBulletList)));
        host.registry()
                .register(
                        Command.of("typst.headingPromote", () -> host.previews().withTypst(b -> b.formatHeading(-1))));
        host.registry()
                .register(
                        Command.of("typst.headingDemote", () -> host.previews().withTypst(b -> b.formatHeading(1))));
        host.registry()
                .register(Command.of(
                        "typst.insertTable",
                        () -> host.previews().withTypst(EditorBuffer::insertTypstTableInteractive)));
        host.registry()
                .register(
                        Command.of("typst.outline", () -> host.previews().withTypst(EditorBuffer::insertTypstOutline)));
        host.registry()
                .register(Command.of(
                        "typst.insertImage", () -> host.previews().withTypst(host.editing()::insertImageFromChooser)));
        host.registry().register(Command.of("typst.exportPng", host.typst()::exportPng));
        host.registry().register(Command.of("typst.exportSvg", host.typst()::exportSvg));
        host.registry().register(Command.of("markdown.reflowTable", host.previews()::markdownReflowTable));
        host.registry().register(Command.of("markdown.toc", host.previews()::markdownToc));
        host.registry().register(Command.of("markdown.tableFromCsv", host.previews()::markdownTableFromCsv));
        host.registry().register(Command.of("markdown.tableToCsv", host.previews()::markdownTableToCsv));
        host.registry()
                .register(Command.of(
                        "markdown.tableExportCsv", () -> host.previews().markdownTableExport("csv")));
        host.registry()
                .register(Command.of(
                        "markdown.tableExportExcel", () -> host.previews().markdownTableExport("xlsx")));
        host.registry()
                .register(Command.of(
                        "markdown.tableExportOds", () -> host.previews().markdownTableExport("ods")));
        host.registry().register(Command.of("csv.copyAsMarkdownTable", host.previews()::csvCopyAsMarkdownTable));
        host.registry().register(Command.of("csv.align", host.previews()::csvAlign));
        host.registry().register(Command.of("csv.shrink", host.previews()::csvShrink));
        host.registry().register(Command.of("markdown.toggleFormatBar", host.previews()::toggleMarkdownFormatBar));
        // Markdown: more line, block, link and table commands (palette, right-click menu, format bar; unbound).
        host.registry()
                .register(Command.of(
                        "markdown.orderedList",
                        () -> host.previews().withMarkdown(b -> b.markdown().formatOrderedList())));
        host.registry()
                .register(Command.of(
                        "markdown.blockquote",
                        () -> host.previews().withMarkdown(b -> b.markdown().formatBlockquote())));
        host.registry()
                .register(Command.of(
                        "markdown.codeFence",
                        () -> host.previews().withMarkdown(b -> b.markdown().formatCodeFence())));
        host.registry()
                .register(Command.of(
                        "markdown.toggleTaskDone",
                        () -> host.previews()
                                .markdownOr(b -> b.markdown().toggleTaskDone(), "status.markdown.noTask")));
        host.registry()
                .register(Command.of(
                        "markdown.insertFootnote",
                        () -> host.previews().withMarkdown(b -> b.markdown().insertFootnote())));
        host.registry()
                .register(Command.of(
                        "markdown.insertDate",
                        () -> host.previews().withMarkdown(b -> b.markdown().insertDate())));
        host.registry()
                .register(Command.of(
                        "markdown.insertHorizontalRule",
                        () -> host.previews().withMarkdown(b -> b.markdown().insertHorizontalRule())));
        host.registry()
                .register(Command.of(
                        "markdown.renumberList",
                        () -> host.previews()
                                .markdownOr(
                                        b -> b.markdown().renumberList(false), "status.markdown.noListToRenumber")));
        host.registry().register(Command.of("markdown.pasteAsMarkdown", host.previews()::markdownPasteAsMarkdown));
        host.registry().register(Command.of("markdown.editLink", host.previews()::markdownEditLink));
        host.registry().register(Command.of("markdown.convertWikiLink", host.previews()::markdownConvertWikiLink));
        host.registry()
                .register(Command.of(
                        "markdown.removeLink",
                        () -> host.previews()
                                .markdownOrLater(
                                        (b, done) -> b.markdown().removeLink(done), "status.markdown.noLink")));
        host.registry()
                .register(Command.of(
                        "markdown.linkToReference", () -> host.previews().markdownConvertLink(false)));
        host.registry()
                .register(Command.of(
                        "markdown.linkToInline", () -> host.previews().markdownConvertLink(true)));
        host.registry()
                .register(Command.of(
                        "markdown.insertImage",
                        () -> host.previews().withMarkdown(host.editing()::insertImageFromChooser)));
        host.registry()
                .register(Command.of(
                        "markdown.tableAddRowAbove",
                        () -> host.previews()
                                .markdownTable(b -> b.markdown().tableAddRowAbove(), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableAddColumnLeft",
                        () -> host.previews()
                                .markdownTable(b -> b.markdown().tableAddColumnLeft(), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableMoveRowUp",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.markdown().tableMoveRow(true), "status.markdown.tableCannotMove")));
        host.registry()
                .register(Command.of(
                        "markdown.tableMoveRowDown",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.markdown().tableMoveRow(false), "status.markdown.tableCannotMove")));
        host.registry()
                .register(Command.of(
                        "markdown.tableMoveColumnLeft",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.markdown().tableMoveColumn(true), "status.markdown.tableCannotMove")));
        host.registry()
                .register(Command.of(
                        "markdown.tableMoveColumnRight",
                        () -> host.previews()
                                .markdownTable(
                                        b -> b.markdown().tableMoveColumn(false), "status.markdown.tableCannotMove")));
        host.registry()
                .register(Command.of(
                        "markdown.tableSortAscending",
                        () -> host.previews()
                                .markdownTable(b -> b.markdown().tableSort(true), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableSortDescending",
                        () -> host.previews()
                                .markdownTable(b -> b.markdown().tableSort(false), "status.markdown.notTable")));
        host.registry()
                .register(Command.of(
                        "markdown.tableDelete",
                        () -> host.previews()
                                .markdownTable(b -> b.markdown().tableDelete(), "status.markdown.notTable")));
        host.registry().register(Command.of("view.textZoomIn", () -> host.textZoom(1)));
        host.registry().register(Command.of("view.textZoomOut", () -> host.textZoom(-1)));
        host.registry().register(Command.of("view.textZoomReset", () -> host.textZoom(0)));
        // The UI zoom: the whole interface, menus and status bar included. Three commands of its own, since
        // the keymaps give Ctrl/Cmd with =, - and 0 to the text zoom above.
        host.registry().register(Command.of("view.uiZoomIn", () -> host.uiZoom(1)));
        host.registry().register(Command.of("view.uiZoomOut", () -> host.uiZoom(-1)));
        host.registry().register(Command.of("view.uiZoomReset", () -> host.uiZoom(0)));
        host.registry().register(Command.of("view.foldAll", host.navigation()::foldAll));
        host.registry().register(Command.of("view.unfoldAll", host.navigation()::unfoldAll));
        host.registry().register(Command.of("view.fold", host.navigation()::foldAtCaret));
        host.registry().register(Command.of("view.unfold", host.navigation()::unfoldAtCaret));
        host.registry().register(Command.of("view.toggleFold", host.navigation()::toggleFoldAtCaret));
        host.registry().register(Command.of("view.foldRecursively", host.navigation()::foldRecursively));
        host.registry().register(Command.of("view.unfoldRecursively", host.navigation()::unfoldRecursively));
        host.registry().register(Command.of("view.gotoParentFold", host.navigation()::gotoParentFold));
        host.registry().register(Command.of("view.gotoNextFold", host.navigation()::gotoNextFold));
        host.registry().register(Command.of("view.gotoPreviousFold", host.navigation()::gotoPreviousFold));
        for (int level = 1; level <= 7; level++) {
            int lvl = level;
            host.registry()
                    .register(Command.of(
                            "view.foldLevel" + lvl, () -> host.navigation().foldLevel(lvl)));
        }
        host.registry()
                .register(Command.of("view.createFoldFromSelection", host.navigation()::createFoldFromSelection));
        host.registry().register(Command.of("view.removeManualFolds", host.navigation()::removeManualFolds));
        host.registry().register(Command.of("view.foldAllExcept", host.navigation()::foldAllExcept));
        host.registry().register(Command.of("view.unfoldAllExcept", host.navigation()::unfoldAllExcept));
        host.registry().register(Command.of("view.foldAllBlockComments", host.navigation()::foldAllBlockComments));
        host.registry().register(Command.of("view.foldAllMarkerRegions", host.navigation()::foldAllMarkerRegions));
        host.registry().register(Command.of("view.unfoldAllMarkerRegions", host.navigation()::unfoldAllMarkerRegions));
        host.registry().register(Command.of("nav.goToLine", host.navigation()::goToLine));
        host.registry().register(Command.of("buffer.setLanguage", host.editorSettings()::chooseLanguage));
        host.registry().register(Command.of("buffer.setTabSize", host.editorSettings()::chooseTabSize));
        host.registry().register(Command.of("buffer.convertLineEndings", host.editorSettings()::chooseLineEndings));
        host.registry()
                .register(Command.of(
                        EncodingCommands.REOPEN, () -> host.encodings().reopen()));
        host.registry()
                .register(
                        Command.of(EncodingCommands.SAVE, () -> host.encodings().save()));
        host.registry()
                .register(Command.of(
                        EncodingCommands.CHOOSE, () -> host.encodings().choose()));
        registerEncryptionCommands();
        host.registry().register(Command.of("window.other", host.chrome()::otherWindow));
        host.registry().register(Command.of("window.otherReverse", host.chrome()::otherWindowReverse));
        // Cross-platform via JavaFX Stage (handles the per-OS window manager specifics on macOS/Linux/Windows).
        host.registry()
                .register(Command.of(
                        "window.maximize",
                        () -> host.stage().setMaximized(!host.stage().isMaximized())));
        host.registry()
                .register(Command.of(
                        "window.fullScreen",
                        () -> host.stage().setFullScreen(!host.stage().isFullScreen())));
        host.registry().register(Command.of("file.clearRecent", host::onClearRecent));
        host.registry().register(Command.of("help.about", host::onAbout));
        host.registry().register(Command.of("help.documentation", host::openDocumentation));
        host.registry().register(Command.of("help.onlineDocumentation", host::openOnlineDocumentation));
        host.registry().register(Command.of("help.checkForUpdates", host::checkForUpdatesNow));
        host.registry().register(Command.of("update.openDownloadPage", host::openUpdateDownloadPage));
        host.registry().register(Command.of("help.updateEditora", host::showUpdate));
        host.registry()
                .register(Command.of(
                        "view.toggleUpdateCheck",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleUpdateCheck",
                                        () -> host.config().getSettings().isUpdateCheck(),
                                        host.config().getSettings()::chooseUpdateCheck, // an answer: not asked again
                                        null)));
        host.registry().register(Command.of("view.welcome", host::showWelcome));
        host.registry().register(Command.of("view.doctor", host::showDoctor));
        host.registry().register(Command.of("view.activity", host::showActivity));
        host.registry().register(Command.of("view.messageLog", host.statusBar()::showMessageLog));
        host.registry().register(Command.of("messageLog.clear", host.statusBar()::clearMessageLog));
        // The Output console's Save Output and Previous Run buttons, as commands on the console that is showing.
        host.registry().register(Command.of("buildOutput.saveOutput", () -> {
            if (!host.buildOutputPanel().saveShownOutput()) {
                host.setStatus(tr("status.output.noConsole"));
            }
        }));
        host.registry().register(Command.of("buildOutput.previousRun", () -> {
            if (!host.buildOutputPanel().toggleShownPreviousRun()) {
                host.setStatus(tr("status.output.noPreviousRun"));
            }
        }));
        host.registry().register(Command.of("view.debugLog", host::showDebugLog));
        registerRowCommands(host);
        host.registry().register(Command.of("help.reportProblem", host::showReportProblem));
        // Pauta (pauta-project.dev): the conformance window, and the pages its links and About's open.
        host.registry().register(Command.of("help.pauta", host::showPauta));
        host.registry().register(Command.of("help.pautaRules", host::openPautaRules));
        host.registry().register(Command.of("help.pautaDocs", host::openPautaDocs));
        host.registry().register(Command.of("help.copyPauta", host::copyPautaConformance));
        host.registry().register(Command.of("view.openAsHex", host::openActiveAsHex));
        host.registry().register(Command.of("view.openAsText", host::openActiveAsText));
        host.registry().register(Command.of("tool.project", () -> {
            if (host.projectsEnabled()) {
                host.toolWindows().toggle(host.projectToolWindow());
            }
        }));
        host.registry()
                .register(Command.of("tool.structure", () -> host.toolWindows().toggle(host.structureToolWindow())));
        host.registry()
                .register(Command.of("tool.bookmarks", () -> host.toolWindows().toggle(host.bookmarksToolWindow())));
        host.registry()
                .register(
                        Command.of("tool.undoHistory", () -> host.toolWindows().toggle(host.undoHistoryToolWindow())));
        host.registry()
                .register(Command.of("tool.reviews", () -> host.toolWindows().toggle(host.reviewsToolWindow())));
        host.registry()
                .register(Command.of(
                        "review.addComment", () -> host.reviewCoordinator().addComment()));
        host.registry()
                .register(Command.of(
                        "review.suggestChange", () -> host.reviewCoordinator().suggestChange()));
        host.registry()
                .register(Command.of(
                        "review.showThread", () -> host.reviewCoordinator().showThreadAtCaret()));
        host.registry()
                .register(
                        Command.of("review.next", () -> host.reviewCoordinator().jump(true)));
        host.registry()
                .register(Command.of(
                        "review.previous", () -> host.reviewCoordinator().jump(false)));
        host.registry()
                .register(Command.of(
                        "review.toggleShowClosed",
                        () -> host.reviewCoordinator().panel().toggleShowClosed()));
        host.registry()
                .register(Command.of(
                        "review.toggleFindings",
                        () -> host.reviewCoordinator().panel().toggleFindings()));
        host.registry()
                .register(Command.of(
                        "review.fixWithAgent", () -> host.reviewCoordinator().fixAtCaret(false)));
        host.registry()
                .register(Command.of(
                        "review.copyFixPrompt", () -> host.reviewCoordinator().fixAtCaret(true)));
        host.registry()
                .register(Command.of(
                        "review.addToAgentPrompt",
                        () -> host.reviewCoordinator().addAtCaretToAgentPrompt()));
        host.registry()
                .register(Command.of(
                        "review.sendWaitingToAgent",
                        () -> host.reviewCoordinator().sendWaitingToAgent()));
        host.registry()
                .register(Command.of(
                        "tool.notes",
                        () -> host.notesCoordinator()
                                .ifEnabled(() -> host.toolWindows().toggle(host.notesToolWindow()))));
        host.registry()
                .register(Command.of(
                        "tool.fileInformation", () -> host.toolWindows().toggle(host.fileInfoToolWindow())));
        host.registry().register(Command.of("tool.remote", () -> {
            host.remoteCoordinator().refreshPanel();
            host.toolWindows().toggle(host.remoteToolWindow());
        }));
        host.registry()
                .register(Command.of("tool.search", () -> host.toolWindows().toggle(host.searchToolWindow())));
        host.registry().register(Command.of("search.inFiles", host.searchCoordinator()::openToggle));
        host.registry().register(Command.of("search.inFilesPopup", host.searchCoordinator()::showFindInFilesPopup));
        host.todoCoordinator().registerCommands(host.registry()); // tool.todo + todo.refresh + todo.addPattern
        host.springBoot().registerCommands(host.registry()); // tool.springBoot, springBoot.refresh, the conversions
        host.springInitializr().registerCommands(host.registry()); // springBoot.newProject
        host.springStarters().registerCommands(host.registry()); // springBoot.addStarters
        host.registry()
                .register(Command.of(
                        "springBoot.setInitializrUrl",
                        () -> host.editorSettings()
                                .promptStringSetting(
                                        "springBoot.setInitializrUrl",
                                        () -> host.config().getSettings().getSpringInitializrUrl(),
                                        v -> host.config().getSettings().setSpringInitializrUrl(v),
                                        () -> {},
                                        v -> Settings.isAcceptableInitializrUrl(v)
                                                ? null
                                                : tr("settings.springBoot.initializrUrl.refused"))));
        host.terminalCoordinator().registerCommands(host.registry()); // tool.terminal + terminal.new/close
        host.csvCoordinator().registerCommands(host.registry()); // csv.exportPdf/print/exportExcel/exportOds
        for (BuildCoordinator c : host.buildCoordinators()) {
            c.registerCommands(host.registry()); // tool.<id> + <id>.showActions/runCustom/stop/rerunLast/refresh
            BuildTool tool = c.tool();
            host.registry()
                    .register(Command.of(
                            tool.toggleCommandId(), // e.g. view.toggleMavenSupport / view.toggleNpmSupport
                            () -> host.editorSettings()
                                    .toggleSetting(
                                            tool.toggleCommandId(),
                                            () -> tool.enabledIn(host.config().getSettings()),
                                            v -> tool.setEnabledIn(host.config().getSettings(), v),
                                            () -> {
                                                host.refreshBuildTools();
                                                if (host.settingsWindow() != null) {
                                                    host.settingsWindow().refreshDetectionStatus();
                                                }
                                            })));
        }
        host.registry()
                .register(
                        Command.of("tool.buildOutput", () -> host.toolWindows().toggle(host.buildOutputToolWindow())));
        host.registry()
                .register(Command.of(
                        "view.toggleTodoHighlight",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleTodoHighlight",
                                        () -> host.config().getSettings().isTodoHighlight(),
                                        v -> host.config().getSettings().setTodoHighlight(v),
                                        host.todoCoordinator()::applyHighlight)));
        host.registry().register(Command.of("todo.setPartColor", host.editorSettings()::chooseTodoPartColor));
        host.registry().register(Command.of("tool.markdownLint", host.previews()::toggleMarkdownLintWindow));
        host.registry().register(Command.of("markdownLint.refresh", () -> {
            if (!host.toolWindows().isOpen(host.markdownLintToolWindow())) {
                host.toolWindows().toggle(host.markdownLintToolWindow());
            }
            host.previews().runMarkdownLintScan();
        }));
        host.registry()
                .register(Command.of(
                        "view.toggleMarkdownLint",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleMarkdownLint",
                                        () -> host.config().getSettings().isMarkdownLint(),
                                        v -> host.config().getSettings().setMarkdownLint(v),
                                        host.previews()::applyMarkdownLint)));
        host.registry().register(Command.of("markdownLint.fix", host.previews()::fixMarkdownLint));
        host.registry().register(Command.of("markdownLint.toggleRule", host.previews()::chooseMarkdownLintRule));
        host.registry()
                .register(Command.of(
                        "markdownLint.fixSelection",
                        () -> host.previews().lint().fixSelection()));
        host.registry()
                .register(Command.of(
                        "markdownLint.disableFile", () -> host.previews().lint().disableFileAtCaret()));
        host.registry()
                .register(Command.of(
                        "markdownLint.disableProject",
                        () -> host.previews().lint().disableProjectAtCaret()));
        host.registry()
                .register(Command.of(
                        "markdownLint.lintProject", () -> host.previews().lint().lintProject()));
        host.registry()
                .register(Command.of(
                        "markdownLint.next", () -> host.previews().lint().go(1)));
        host.registry()
                .register(Command.of(
                        "markdownLint.previous", () -> host.previews().lint().go(-1)));
        host.registry()
                .register(Command.of(
                        "markdownLint.fixAtCaret", () -> host.previews().lint().fixAtCaret()));
        host.registry()
                .register(Command.of(
                        "markdownLint.disableLine", () -> host.previews().lint().disableLineAtCaret()));
        host.registry()
                .register(Command.of(
                        "markdownLint.disableRule", () -> host.previews().lint().disableRuleAtCaret()));
        host.registry()
                .register(Command.of(
                        "markdownLint.ruleHelp", () -> host.previews().lint().ruleHelpAtCaret()));
        host.registry()
                .register(Command.of(
                        "view.toggleMath",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleMath",
                                        () -> host.config().getSettings().isMathSupport(),
                                        v -> host.config().getSettings().setMathSupport(v),
                                        host::applyMathSupport)));
        host.registry()
                .register(Command.of(
                        "view.toggleMarkdownRemoteImages", host.editorSettings()::toggleMarkdownRemoteImages));
        host.registry()
                .register(Command.of("markdown.setAssetsFolder", host.editorSettings()::promptMarkdownAssetsFolder));
        host.registry()
                .register(Command.of(
                        "markdown.setTocMinLevel", () -> host.editorSettings().promptMarkdownTocLevel(false)));
        host.registry()
                .register(Command.of(
                        "markdown.setTocMaxLevel", () -> host.editorSettings().promptMarkdownTocLevel(true)));
        MarkdownSettingCommands.register(
                host.registry(), host.editorSettings(), () -> host.config().getSettings());
        // The rest of the Settings rows' settings (SET-06, Pauta 6.2.0), one command per page or setting.
        SettingCommands.register(
                host.registry(), host.editorSettings(), () -> host.config().getSettings(), host::settingsApplied);
        MarkdownSourceCommands.register(host);
        host.registry().register(Command.of("nav.aceJump", host::startAceJump));
        host.registry().register(Command.of("nav.aceJumpLine", host::startAceJumpLine));
        host.registry().register(Command.of("nav.aceJumpWord", host::startAceJumpWord));
        // Run a Java 25 compact source file (also surfaced as the toolbar Run button when one is active).
        host.registry().register(Command.of("file.run", host.runCoordinator()::runActiveFile));
        host.registry().register(Command.of("file.runWithArgs", host.runCoordinator()::runActiveFileWithArgs));
        host.registry().register(Command.of("run.trace", host.runCoordinator()::runActiveFileWithTrace));
        host.registry().register(Command.of("run.mainClass", host.runCoordinator()::runMainClass));
        host.registry().register(Command.of("run.config", host.runConfigurations()::runSavedConfig));
        // Under `debug.` so Chrome's feature rule gates it with the rest of debugging, exactly like the
        // per-configuration debug.config.<slug> commands below.
        host.registry().register(Command.of("debug.config", host.runConfigurations()::debugSavedConfig));
        host.registry().register(Command.of("run.saveConfig", host.runConfigurations()::saveRunConfig));
        host.registry().register(Command.of("run.deleteConfig", host.runConfigurations()::deleteRunConfig));
        host.registry().register(Command.of("run.editConfigs", host.runConfigurations()::editRunConfigs));
        host.registry().register(Command.of("run.exportConfigs", host.runConfigurations()::exportRunConfigs));
        host.registry().register(Command.of("run.importConfigs", host.runConfigurations()::importRunConfigs));
        host.registry().register(Command.of("deploy.now", host.deployments()::deployNow));
        host.registry().register(Command.of("deploy.edit", host.deployments()::editDeployments));
        host.registry().register(Command.of("deploy.compare", host.deployments()::compareWithDeployed));
        host.registry().register(Command.of("deploy.terminal", host.deployments()::openTerminal));
        host.registry().register(Command.of("run.rerun", host.runCoordinator()::rerunLast));
        host.registry().register(Command.of("run.stop", host.runCoordinator()::stopRun));
        // The toolbar's Run and Debug buttons beside the configuration box, as commands.
        host.registry().register(Command.of("run.selectedConfig", host.runConfigurations()::runSelectedConfig));
        host.registry().register(Command.of("debug.selectedConfig", host.runConfigurations()::debugSelectedConfig));
        host.registry().register(Command.of("run.clear", host.runCoordinator()::clearConsole));
        host.registry().register(Command.of("run.endInput", host.runCoordinator()::endInput));
        host.registry().register(Command.of("tool.run", () -> host.toolWindows().toggle(host.runToolWindow())));
        // Test Results (IntelliJ-style test runner): intercepts a build tool's `test` run. Gated by the
        // "Enable Test Results" setting (default on) + suppressed in Simple UI mode.
        host.registry().register(Command.of("test.run", host::runTestsForContext));
        host.registry().register(Command.of("test.runWithCoverage", host::runTestsWithCoverage));
        host.registry().register(Command.of("test.runAtCaret", () -> host.runTestAtCaret(false, false)));
        // IntelliJ's Run Context Configuration (Ctrl+Shift+F10): the test at the caret, else the file (fourth
        // review E1). The chord started Maven's Rerun Last.
        host.registry().register(Command.of("run.context", () -> {
            EditorBuffer active = host.activeBuffer();
            if (active != null) {
                active.whenRunScanned(() -> runContext(active)); // the load's scan runs off FX: decide once it lands
            } else {
                runContext(null);
            }
        }));
        host.registry().register(Command.of("test.runClassAtCaret", () -> host.runTestAtCaret(true, false)));
        host.registry().register(Command.of("test.debugAtCaret", () -> host.runTestAtCaret(false, true)));
        host.registry().register(Command.of("test.debugClassAtCaret", () -> host.runTestAtCaret(true, true)));
        if (host.debugCoordinator() != null) { // Debug ▶ in a JUnit file debugs its test
            host.debugCoordinator().fileLaunch.setTestDebugger(classLevel -> host.runTestAtCaret(classLevel, true));
        }
        host.registry().register(Command.of("test.rerun", host.testRunCoordinator()::rerun));
        host.registry().register(Command.of("test.rerunFailed", host.testRunCoordinator()::rerunFailed));
        host.registry().register(Command.of("test.stop", host.testRunCoordinator()::stop));
        host.registry().register(Command.of("test.showOnlyFailed", host.testRunCoordinator()::showOnlyFailed));
        host.registry().register(Command.of("test.showAllTests", host.testRunCoordinator()::showAllTests));
        host.registry().register(Command.of("test.filterTests", host.testRunCoordinator()::focusFilter));
        host.registry()
                .register(
                        Command.of("tool.testResults", () -> host.toolWindows().toggle(host.testResultsToolWindow())));
        host.registry()
                .register(Command.of(
                        "view.toggleTestRunner",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleTestRunner",
                                        host.config().getSettings()::isTestRunner,
                                        host.config().getSettings()::setTestRunner,
                                        host::applyTestRunner)));
        host.registry()
                .register(Command.of(
                        "tool.externalTools", () -> host.toolWindows().toggle(host.externalToolToolWindow())));
        // HTTP Client (.http/.rest, the built-in JDK client). Gated by the "Enable HTTP Client" setting (on by
        // default) and Simple UI mode; the palette also needs a .http buffer (Import cURL excepted).
        host.registry().register(Command.of("http.runRequest", host.httpClient()::runRequestAtCaret));
        host.registry().register(Command.of("http.runFile", host.httpClient()::runFile));
        host.registry().register(Command.of("http.debugRequest", host.httpClient()::debugRequestAtCaret));
        host.registry().register(Command.of("http.cancelRequest", host.httpClient()::cancelActiveRequest));
        host.registry().register(Command.of("http.selectEnvironment", host.httpClient()::selectEnvironment));
        host.registry().register(Command.of("http.importCurl", host.httpClient()::importCurl));
        host.registry().register(Command.of("http.copyAsCurl", host.httpClient()::copyActiveAsCurl));
        host.registry().register(Command.of("http.openResponseInTab", host.httpClient()::openActiveResponseInTab));
        // Debugging (DAP). Gated by the "Enable Java debugging" setting (default off).
        host.registry()
                .register(Command.of(
                        "debug.start", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::debugStart)));
        host.registry()
                .register(Command.of(
                        "debug.mainClass",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().javaLaunch::debugMainClass)));
        host.registry()
                .register(Command.of(
                        "debug.viaBuild",
                        () -> host.debugCoordinator().ifDebug(host.runConfigurations()::debugViaBuild)));
        host.registry()
                .register(
                        Command.of("debug.stop", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::stop)));
        host.registry()
                .register(Command.of(
                        "debug.stopAll", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::stopAll)));
        host.registry()
                .register(Command.of(
                        "debug.startCompound",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().launchJson::startCompound)));
        host.registry()
                .register(Command.of(
                        "debug.editCompounds",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().launchJson::editCompounds)));
        host.registry()
                .register(Command.of(
                        "debug.restart", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::restart)));
        host.registry()
                .register(Command.of(
                        "debug.attach",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().attach::debugAttach)));
        host.registry()
                .register(Command.of(
                        "debug.continue", () -> host.debugCoordinator().ifDebug(host.dapManager()::resume)));
        host.registry()
                .register(
                        Command.of("debug.pause", () -> host.debugCoordinator().ifDebug(host.dapManager()::pause)));
        host.registry()
                .register(Command.of(
                        "debug.runToCursor",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::debugRunToCursor)));
        host.registry()
                .register(Command.of(
                        "debug.forceRunToCursor",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::debugForceRunToCursor)));
        host.registry()
                .register(Command.of(
                        "debug.attachRemote",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().remote::attach)));
        host.registry()
                .register(Command.of(
                        "debug.attachRemoteGo",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().delve::attach)));
        host.registry()
                .register(Command.of(
                        "debug.attachToProcess",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().attach::debugAttachToProcess)));
        host.registry()
                .register(Command.of(
                        "debug.browser",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().browser::debugInBrowser)));
        host.registry()
                .register(Command.of(
                        "debug.attachBrowser",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().browser::debugAttachToBrowser)));
        host.registry()
                .register(Command.of(
                        "debug.openCoreDump",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().attach::debugOpenCoreDump)));
        host.registry()
                .register(Command.of(
                        "debug.listenXdebug",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().php::listen)));
        host.registry()
                .register(Command.of(
                        "debug.reattach",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().attach::debugReattach)));
        host.registry()
                .register(Command.of(
                        "debug.toggleHex", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleHex)));
        host.registry()
                .register(Command.of(
                        "debug.muteRenderers",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleRenderersMuted)));
        host.registry()
                .register(Command.of(
                        "debug.jumpToLine",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::debugJumpToLine)));
        // Debugger data inspection (parity with the Debug panel's own controls).
        host.registry()
                .register(Command.of(
                        "debug.threads", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::showThreads)));
        // What the editor menu's Debug File, Debug Main Class and Add to Watches rows do, at the caret.
        host.registry()
                .register(Command.of(
                        "debug.debugFile",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::debugActiveFile)));
        host.registry()
                .register(Command.of(
                        "debug.mainClassAtCaret",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::debugMainClassAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.addWatchAtCaret",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::addWatchAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.threadDump",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().stacks::threadDump)));
        host.registry()
                .register(Command.of(
                        "debug.stepBack", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::stepBack)));
        host.registry()
                .register(Command.of(
                        "debug.reverseContinue",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::reverseContinue)));
        host.registry()
                .register(Command.of(
                        "debug.toggleRecording",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleRecording)));
        host.registry()
                .register(Command.of(
                        "debug.parallelStacks",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().stacks::parallelStacks)));
        host.registry()
                .register(Command.of(
                        "debug.showException",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().execLine::showException)));
        host.registry()
                .register(Command.of(
                        "debug.pinValue",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::togglePinAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.unpinLine", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::unpinLine)));
        host.registry()
                .register(Command.of(
                        "debug.evaluate",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().valueWindows::evaluateExpression)));
        host.registry()
                .register(Command.of(
                        "debug.focusEvaluate",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().valueWindows::focusEvaluate)));
        host.registry()
                .register(Command.of(
                        "debug.endProgramInput",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::endProgramInput)));
        host.registry()
                .register(Command.of(
                        "debug.toggleProgramConsole",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "debug.toggleProgramConsole",
                                        () -> host.config().getSettings().isDebugProgramConsole(),
                                        v -> host.config().getSettings().setDebugProgramConsole(v),
                                        host.debugCoordinator()::applySupport)));
        // Fixer B: the Caught / Uncaught exception-breakpoint toggles (checked in the Run menu).
        host.registry()
                .register(Command.toggle(
                        "debug.exceptions.caught",
                        () -> host.debugCoordinator().exceptionToggleOn(true),
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.debugCoordinator().toggleExceptionKind(true))));
        host.registry()
                .register(Command.toggle(
                        "debug.exceptions.uncaught",
                        () -> host.debugCoordinator().exceptionToggleOn(false),
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.debugCoordinator().toggleExceptionKind(false))));
        host.registry()
                .register(Command.of(
                        "debug.addWatch", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::addWatch)));
        host.registry()
                .register(Command.of(
                        "debug.setValue",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::setSelectedValue)));
        host.registry()
                .register(Command.of(
                        "debug.stepOver",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().lowLevel::stepOver)));
        host.registry()
                .register(Command.of(
                        "debug.stepInto",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().lowLevel::stepInto)));
        host.registry()
                .register(Command.of(
                        "debug.stepOut", () -> host.debugCoordinator().ifDebug(host.dapManager()::stepOut)));
        host.registry()
                .register(Command.of(
                        "debug.startConfiguration",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().launchJson::startLaunchConfiguration)));
        host.registry()
                .register(Command.of(
                        "debug.historyBack",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::historyBack)));
        host.registry()
                .register(Command.of(
                        "debug.historyForward",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::historyForward)));
        host.registry()
                .register(Command.of(
                        "debug.showHistory",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::showHistory)));
        host.registry()
                .register(Command.of(
                        "debug.editCustomAdapters",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().launchJson::editCustomAdapters)));
        host.registry()
                .register(Command.of(
                        "debug.stepOverInstruction",
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.debugCoordinator().lowLevel.stepInstruction(false))));
        host.registry()
                .register(Command.of(
                        "debug.stepIntoInstruction",
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.debugCoordinator().lowLevel.stepInstruction(true))));
        host.registry()
                .register(Command.of(
                        "debug.showDisassembly",
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.debugCoordinator()
                                        .lowLevel
                                        .showLowLevelView(DebugPanel.AREA_DISASSEMBLY))));
        host.registry()
                .register(Command.of(
                        "debug.showMemory",
                        () -> host.debugCoordinator()
                                .ifDebug(() ->
                                        host.debugCoordinator().lowLevel.showLowLevelView(DebugPanel.AREA_MEMORY))));
        host.registry()
                .register(Command.of(
                        "debug.toggleBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().caretBreakpoints::toggleBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleRecordingBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleRecordingBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.addTriggeredBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().caretBreakpoints::addTriggeredBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleTemporaryBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleTemporaryBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleLambdaBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleLambdaBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleInlineBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleInlineBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleMethodBreakpoint",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleMethodBreakpoint)));
        host.registry()
                .register(Command.of(
                        "debug.toggleFieldWatchpoint",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleFieldWatchpoint)));
        host.registry()
                .register(Command.of(
                        "debug.addLogpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().caretBreakpoints::addLogpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.editBreakpoint",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().caretBreakpoints::editBreakpointAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleExceptionBreakpoints",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::toggleExceptionBreakpoints)));
        host.registry()
                .register(Command.of(
                        "debug.exceptionFilterCondition",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::editExceptionFilterCondition)));
        host.registry()
                .register(Command.of(
                        "debug.addExceptionBreakpoint",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::addExceptionBreakpoint)));
        // Java code changes and frame control: hot code replace, restart frame, smart step into.
        host.registry()
                .register(Command.of(
                        "debug.applyCodeChanges",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().javaCode::applyCodeChanges)));
        host.registry()
                .register(Command.of(
                        "debug.restartFrame",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().javaCode::restartFrame)));
        host.registry()
                .register(Command.of(
                        "debug.dontStepIntoFrame",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().javaCode::dontStepIntoFrame)));
        host.registry()
                .register(Command.of(
                        "debug.smartStepInto",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator().javaCode::smartStepInto)));
        host.registry()
                .register(Command.of(
                        "tool.debug",
                        () -> host.debugCoordinator()
                                .ifDebug(() -> host.toolWindows().toggle(host.debugToolWindow()))));
        // Review C: the breakpoints list, Mute, Enable/Disable at the caret, Show Value at Caret, and F11 of the
        // CUA / Sublime keymaps (Step Into while paused, Full Screen otherwise — VS Code's F11).
        host.registry()
                .register(Command.of(
                        "debug.breakpoints",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::showBreakpoints)));
        host.registry()
                .register(Command.of(
                        "debug.moveBreakpointToGroup",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::moveBreakpointToGroupAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.toggleBreakpointGroup",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleBreakpointGroup)));
        host.registry()
                .register(Command.of(
                        "debug.exportBreakpoints",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::exportBreakpoints)));
        host.registry()
                .register(Command.of(
                        "debug.importBreakpoints",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::importBreakpoints)));
        host.registry()
                .register(Command.of(
                        "debug.loadedSources",
                        () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::showLoadedSources)));
        host.registry()
                .register(Command.of(
                        "debug.modules", () -> host.debugCoordinator().ifDebug(host.debugCoordinator()::showModules)));
        host.registry()
                .register(Command.toggle( // checked in the Run menu while muted
                        "debug.muteBreakpoints",
                        () -> host.debugCoordinator().breakpointsMuted(),
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleMuteBreakpoints)));
        host.registry()
                .register(Command.of(
                        "debug.toggleBreakpointEnabled",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::toggleBreakpointEnabledAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.showValue",
                        () -> host.debugCoordinator()
                                .ifDebug(host.debugCoordinator().breakpointMenus::showValueAtCaret)));
        host.registry()
                .register(Command.of(
                        "debug.stepIntoOrFullScreen",
                        () -> host.debugCoordinator()
                                .breakpointMenus
                                .stepIntoOrElse(() -> host.registry().run("window.fullScreen"))));
        // LSP. Gated by the "Enable LSP" setting (default off); commands no-op with a status when off.
        host.registry()
                .register(Command.of(
                        "tool.problems",
                        () -> host.ifLsp(() -> host.toolWindows().toggle(host.problemsToolWindow()))));
        host.registry()
                .register(Command.of(
                        "tool.references",
                        () -> host.ifLsp(() -> host.toolWindows().toggle(host.referencesToolWindow()))));
        host.registry()
                .register(Command.of(
                        "tool.hierarchy",
                        () -> host.ifLsp(() -> host.toolWindows().toggle(host.hierarchyToolWindow()))));
        host.registry().register(Command.of("search.everywhere", host.navigation()::showSearchEverywhere));
        host.registry()
                .register(Command.of(
                        "nav.gotoFile",
                        () -> host.navigation().gotoFile(() -> host.registry().run("file.find"))));
        host.registry()
                .register(Command.of(
                        "view.togglePaletteSearchEverywhere",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePaletteSearchEverywhere",
                                        () -> host.config().getSettings().isPaletteUsesSearchEverywhere(),
                                        host.config().getSettings()::setPaletteUsesSearchEverywhere,
                                        null))); // nothing to re-apply: onPalette() reads the setting when it runs
        host.registry().register(Command.of("index.gotoSymbol", host.indexCoordinator()::gotoSymbol));
        host.registry().register(Command.of("index.rebuild", host.indexCoordinator()::rebuild));
        host.registry()
                .register(Command.of(
                        "view.toggleSymbolIndex",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleSymbolIndex",
                                        () -> host.config().getSettings().isSymbolIndex(),
                                        host.config().getSettings()::setSymbolIndex,
                                        () -> {
                                            host.indexCoordinator().applySupport();
                                            host.settingsWindow().syncAll();
                                        })));
        host.registry().register(Command.of("lsp.gotoDefinition", () -> {
            if (host.diffIntel().definition(() -> host.registry().run("lsp.gotoDefinition"))) {
                return; // in a diff of a file: from the file at the same place, or the revision's own
            }
            // A server's answer first; without one (LSP off, no server for the file, nothing found) an HTML
            // page's href/src opens its file, else the server-free symbol index answers for
            // the languages it reads.
            HtmlLinkFollow links = host.lspCoordinator().html.links;
            BooleanSupplier fallback =
                    () -> links.followAtCaret() || host.indexCoordinator().gotoDefinitionAtCaret();
            if (host.lspEnabled()) {
                host.lspCoordinator().gotoDefinition(null, fallback);
            } else if (!fallback.getAsBoolean()) {
                host.ifLsp(() -> {}); // nothing followed: "LSP is off" (after a link, not over it: HTML review 2, C110)
            }
        }));
        host.registry()
                .register(Command.of("lsp.peekDefinition", () -> host.ifLsp(host.lspCoordinator()::peekDefinition)));
        host.registry()
                .register(Command.of(
                        "lsp.gotoDefinitionInSplit", () -> host.ifLsp(host.navigation()::gotoDefinitionInSplit)));
        host.registry()
                .register(Command.of(
                        "lsp.findReferences",
                        () -> host.ifLsp(() -> {
                            if (!host.diffIntel().fromFile(() -> host.registry().run("lsp.findReferences"))) {
                                host.lspCoordinator().findReferences();
                            }
                        })));
        host.registry()
                .register(Command.of(
                        "lsp.gotoImplementation", () -> host.ifLsp(host.lspCoordinator()::gotoImplementation)));
        host.registry()
                .register(Command.of(
                        "lsp.gotoTypeDefinition", () -> host.ifLsp(host.lspCoordinator()::gotoTypeDefinition)));
        host.registry()
                .register(Command.of("lsp.gotoDeclaration", () -> host.ifLsp(host.lspCoordinator()::gotoDeclaration)));
        host.registry()
                .register(Command.of("lsp.gotoSuperMethod", () -> host.ifLsp(host.lspCoordinator()::gotoSuperMethod)));
        host.registry()
                .register(Command.of("lsp.gotoSymbol", () -> host.ifLsp(host.lspCoordinator()::gotoSymbolInWorkspace)));
        host.registry()
                .register(Command.of(
                        "lsp.hover",
                        () -> host.ifLsp(() -> {
                            if (!host.diffIntel().hover()) { // a diff's file side: answered over the diff
                                host.lspCoordinator().showHover();
                            }
                        })));
        host.registry()
                .register(Command.of("lsp.pickColor", () -> host.ifLsp(host.lspCoordinator()::pickColorAtCaret)));
        host.registry()
                .register(Command.of("lsp.restartServers", () -> host.ifLsp(host.lspCoordinator()::restartServers)));
        host.registry()
                .register(
                        Command.of("lsp.restartServer", () -> host.ifLsp(host.lspCoordinator()::chooseServerRestart)));
        host.registry()
                .register(Command.of("lsp.showServerLog", () -> host.ifLsp(host.lspCoordinator()::chooseServerLog)));
        // The user's own servers (language-servers.json) and languages (languages.json, grammars/).
        host.registry()
                .register(Command.of(
                        "lsp.editCustomServers",
                        () -> host.editUserLanguageFile(CustomServers.FILE_NAME, CustomServers.EXAMPLE)));
        host.registry()
                .register(Command.of(
                        "languages.editUserLanguages",
                        () -> host.editUserLanguageFile(UserLanguages.FILE_NAME, UserLanguages.EXAMPLE)));
        host.registry().register(Command.of("languages.reloadUserLanguages", host::reloadUserLanguages));
        host.registry()
                .register(Command.toggle(
                        "coverage.toggle",
                        () -> host.config().getSettings().isCoverage(),
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "coverage.toggle",
                                        () -> host.config().getSettings().isCoverage(),
                                        v -> host.config().getSettings().setCoverage(v),
                                        host.coverage()::settingsChanged)));
        host.registry()
                .register(Command.of("coverage.reload", () -> host.coverage().reload()));
        host.registry()
                .register(Command.of(
                        "coverage.nextUncoveredLine", () -> host.coverage().nextUncoveredLine()));
        host.registry()
                .register(Command.of(
                        "lsp.toggleFormatOnSaveForLanguage",
                        () -> host.ifLsp(host.lspCoordinator()::toggleFormatOnSaveForLanguage)));
        host.registry()
                .register(Command.of("lsp.buildWorkspace", () -> host.ifLsp(host.lspCoordinator()::buildWorkspace)));
        host.registry()
                .register(Command.of("lsp.organizeImports", () -> host.ifLsp(host.lspCoordinator()::organizeImports)));
        host.registry().register(Command.of("lsp.cleanUp", () -> host.ifLsp(host.lspCoordinator()::cleanUpFile)));
        // lemminx's own commands: revalidate after a schema changed, bind to a grammar.
        host.registry()
                .register(Command.of(
                        "lsp.xmlValidateFile",
                        () -> host.ifLsp(() -> host.lspCoordinator().xml().validateCurrent())));
        host.registry()
                .register(Command.of(
                        "lsp.xmlValidateAllFiles",
                        () -> host.ifLsp(() -> host.lspCoordinator().xml().validateAll())));
        host.registry()
                .register(Command.of(
                        "lsp.xmlBindGrammar",
                        () -> host.ifLsp(() -> host.lspCoordinator().xml().bindGrammar())));
        host.registry()
                .register(Command.of(
                        "lsp.xmlGenerateGrammar",
                        () -> host.ifLsp(() -> host.lspCoordinator().xml().generateGrammar())));
        host.registry()
                .register(Command.of("lsp.undoRefactoring", () -> host.ifLsp(host.lspCoordinator()::undoRefactoring)));
        host.registry().register(Command.of("lsp.generate", () -> host.ifLsp(host.lspCoordinator()::generateActions)));
        host.registry()
                .register(Command.of("lsp.refactorThis", () -> host.ifLsp(host.lspCoordinator()::refactorActions)));
        // One command per refactoring, by its code-action kind, so each has a chord (IntelliJ's Ctrl+Alt+V…).
        for (String[] r : new String[][] {
            {"lsp.extractVariable", "refactor.extract.variable"},
            {"lsp.extractConstant", "refactor.extract.constant"},
            {"lsp.extractField", "refactor.extract.field"},
            {"lsp.extractMethod", "refactor.extract.function"},
            {"lsp.introduceParameter", "refactor.introduce.parameter"},
            {"lsp.inline", "refactor.inline"},
            {"lsp.move", "refactor.move"},
            {"lsp.changeSignature", "refactor.change.signature"},
            {"lsp.overrideMethods", "source.overrideMethods"}
        }) {
            String id = r[0];
            String kind = r[1];
            host.registry()
                    .register(Command.of(
                            id, () -> host.ifLsp(() -> host.lspCoordinator().refactoring(kind, id))));
        }
        host.registry().register(Command.of("lsp.nextProblem", () -> {
            if (!host.logViewer().stepProblemInLog(true)) {
                host.ifLsp(() -> host.lspCoordinator().gotoProblem(true));
            }
        }));
        host.registry().register(Command.of("lsp.previousProblem", () -> {
            if (!host.logViewer().stepProblemInLog(false)) {
                host.ifLsp(() -> host.lspCoordinator().gotoProblem(false));
            }
        }));
        host.registry()
                .register(Command.of("lsp.problemAtCaret", () -> host.ifLsp(host.lspCoordinator()::problemAtCaret)));
        host.registry()
                .register(Command.of(
                        "lsp.cleanJavaWorkspace", () -> host.ifLsp(host.lspCoordinator()::cleanJavaWorkspace)));
        host.registry()
                .register(Command.of(
                        "lsp.copyQualifiedName", () -> host.ifLsp(host.lspCoordinator()::copyQualifiedName)));
        host.registry()
                .register(Command.of("lsp.reloadProject", () -> host.ifLsp(host.lspCoordinator()::reloadProject)));
        host.registry()
                .register(Command.of(
                        "lsp.downloadLibrarySources",
                        () -> host.ifLsp(() -> host.lspCoordinator().librarySources(false))));
        host.registry()
                .register(Command.of(
                        "lsp.attachLibrarySources",
                        () -> host.ifLsp(() -> host.lspCoordinator().librarySources(true))));
        host.registry()
                .register(Command.of(
                        "view.toggleJavaDownloadSources",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleJavaDownloadSources",
                                        () -> host.config().getSettings().isJavaDownloadSources(),
                                        v -> host.config().getSettings().setJavaDownloadSources(v),
                                        () -> host.lspCoordinator().applyOnTypeFormatting())));
        // Not behind ifLsp: the caches stay on disk after LSP is turned off.
        host.registry().register(Command.of("lsp.clearJavaIndexCaches", host.lspCoordinator()::clearJavaIndexCaches));
        // Not behind ifLsp either: Run and Debug follow the picked interpreter too.
        host.registry()
                .register(Command.of("python.selectInterpreter", host.lspCoordinator()::selectPythonInterpreter));
        host.registry()
                .register(Command.of(
                        "lsp.toggleProjectProblems",
                        () -> host.ifLsp(() -> host.lspCoordinator()
                                .setProjectWideProblems(!host.lspCoordinator().isProjectWideProblems()))));
        host.registry().register(Command.of("lsp.formatDocument", () -> {
            // Python: Ruff/Black, XML: the built-in formatter, unless a language server formats it — LSP off too.
            EditorBuffer active = host.activeBuffer();
            if (host.lspCoordinator().formatPythonExternally()) {
                return;
            }
            if (active != null
                    && (!LspServerRegistry.isSupported(active.getLanguage())
                            || HtmlElements.TEMPLATE_LANGUAGE.equals(active.getLanguage()))) {
                // No server would (an HTML Template's is never asked: TemplateMask): not "LSP is off" (C110)
                host.setStatus(tr("status.lsp.formatUnavailable"));
            } else {
                host.ifLsp(host.lspCoordinator()::formatDocument);
            }
        }));
        // ESLint's automatic fixes for a JS/TS file: not behind ifLsp, the project's ESLint needs no server (JS F)
        host.registry().register(Command.of("eslint.fixAll", host.lspCoordinator().eslint::fixAllActive));
        // In a .http file the code actions are the {{variable}} fixes ("Use environment dev"), which need no server.
        host.registry().register(Command.of("lsp.codeActions", () -> {
            EditorBuffer active = host.activeBuffer();
            if (active != null && active.isHttpFile() && host.httpClient().isEnabled()) {
                if (!active.showHttpVariableFixes()) {
                    host.setStatus(tr("status.lsp.noCodeActions"));
                }
                return;
            }
            host.ifLsp(host.lspCoordinator()::codeActions);
        }));
        host.registry()
                .register(Command.of(
                        "lsp.signatureHelp",
                        () -> host.ifLsp(() -> host.lspCoordinator().signatureHelp(true))));
        host.registry()
                .register(Command.of(
                        "lsp.nextSignature", () -> host.lspCoordinator().moveSignature(1)));
        host.registry()
                .register(Command.of(
                        "lsp.previousSignature", () -> host.lspCoordinator().moveSignature(-1)));
        host.registry().register(Command.of("lsp.rename", () -> host.ifLsp(host.lspCoordinator()::rename)));
        host.registry()
                .register(Command.of("lsp.callHierarchy", () -> host.ifLsp(host.lspCoordinator()::callHierarchy)));
        host.registry()
                .register(Command.of("lsp.typeHierarchy", () -> host.ifLsp(host.lspCoordinator()::typeHierarchy)));
        host.registry().register(Command.of("view.toggleLsp", host::toggleLsp));
        host.registry().register(Command.of("view.toggleSemanticHighlight", () -> {
            host.editorSettings()
                    .toggleSetting(
                            "view.toggleSemanticHighlight",
                            () -> host.config().getSettings().isSemanticHighlight(),
                            host.config().getSettings()::setSemanticHighlight,
                            host.lspCoordinator()::applySemanticHighlight);
            host.editorSettings()
                    .noteMissingFeature(
                            LspFeatureNotice.Feature.SEMANTIC_TOKENS,
                            host.config().getSettings().isSemanticHighlight());
        }));
        host.registry()
                .register(Command.of(
                        "view.toggleOnTypeFormatting",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleOnTypeFormatting",
                                        () -> host.config().getSettings().isLspOnTypeFormatting(),
                                        host.config().getSettings()::setLspOnTypeFormatting,
                                        () -> {
                                            host.editorSettings()
                                                    .applyViewSettingsToAllBuffers(
                                                            host.config().getSettings());
                                            host.lspCoordinator().applyOnTypeFormatting(); // jdtls gates on it
                                        })));
        host.registry()
                .register(Command.of(
                        "view.togglePasteImports",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.togglePasteImports",
                                        () -> host.config().getSettings().isLspPasteImports(),
                                        host.config().getSettings()::setLspPasteImports,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleSmartSemicolon",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleSmartSemicolon",
                                        () -> host.config().getSettings().isLspSmartSemicolon(),
                                        host.config().getSettings()::setLspSmartSemicolon,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry()
                .register(Command.of(
                        "view.toggleInlineCompletion",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "view.toggleInlineCompletion",
                                        () -> host.config().getSettings().isLspInlineCompletion(),
                                        host.config().getSettings()::setLspInlineCompletion,
                                        () -> host.editorSettings()
                                                .applyViewSettingsToAllBuffers(
                                                        host.config().getSettings()))));
        host.registry().register(Command.of("view.toggleInlayHints", () -> {
            host.editorSettings()
                    .toggleSetting(
                            "view.toggleInlayHints",
                            () -> host.config().getSettings().isInlayHints(),
                            host.config().getSettings()::setInlayHints,
                            host.lspCoordinator()::applyInlayHints);
            host.editorSettings()
                    .noteMissingFeature(
                            LspFeatureNotice.Feature.INLAY_HINTS,
                            host.config().getSettings().isInlayHints());
        }));
        host.registry().register(Command.of("view.toggleCodeLens", () -> {
            host.editorSettings()
                    .toggleSetting(
                            "view.toggleCodeLens",
                            () -> host.config().getSettings().isCodeLens(),
                            host.config().getSettings()::setCodeLens,
                            host.lspCoordinator()::applyInlayHints);
            host.editorSettings()
                    .noteMissingFeature(
                            LspFeatureNotice.Feature.CODE_LENS,
                            host.config().getSettings().isCodeLens());
        }));
        host.registry().register(Command.of("lsp.setInlayHintMode", host.editorSettings()::chooseInlayHintMode));
        host.registry()
                .register(Command.of(
                        "tool.commit",
                        () -> host.git().ifEnabled(() -> host.toolWindows().toggle(host.commitToolWindow()))));
        // Git (native CLI). Gated by the "Enable Git" setting (on by default); also a no-op when Git is
        // absent / not in a repo. The ifEnabled wrapper disables the commands + keybindings when Git is off.
        host.registry().register(Command.of("remote.connect", host.remoteCoordinator()::connect));
        host.registry().register(Command.of("remote.openFile", host.remoteCoordinator()::openFile));
        host.registry().register(Command.of("remote.manageConnections", host.remoteCoordinator()::manageConnections));
        host.registry()
                .register(Command.of(
                        "remote.settings", () -> host.settingsWindow().showRemote(host.stage())));
        host.registry().register(Command.of("remote.disconnect", host.remoteCoordinator()::disconnect));
        host.registry().register(Command.of("remote.toggleExecution", host.remoteCoordinator()::toggleExecution));
        host.registry()
                .register(Command.of(
                        "container.attach", () -> host.containerCoordinator().attach()));
        host.registry()
                .register(Command.of(
                        "container.detach", () -> host.containerCoordinator().detach()));
        host.registry().register(Command.of("git.clone", () -> host.git().ifEnabled(host.git()::cloneRepo)));
        host.registry().register(Command.of("git.init", () -> host.git().ifEnabled(host.git()::initRepo)));
        host.registry().register(Command.of("git.commit", () -> host.git().ifEnabled(host.git()::gitCommitFocus)));
        host.registry()
                .register(Command.of("git.stageFile", () -> host.git().ifEnabled(host.git()::gitStageActiveFile)));
        host.registry()
                .register(Command.of("git.unstageFile", () -> host.git().ifEnabled(host.git()::gitUnstageActiveFile)));
        host.registry()
                .register(Command.of("git.discardFile", () -> host.git().ifEnabled(host.git()::gitDiscardActiveFile)));
        // What the Commit window's Stage All button does: unsaved files saved and leftover conflict markers asked
        // about first (KBD-01: the button and the command are one).
        host.registry().register(Command.of("git.stageAll", () -> host.git().ifEnabled(host.git()::gitStageAll)));
        host.registry()
                .register(Command.of(
                        "git.addToGitignore", () -> host.git().ifEnabled(host.gitWindows()::addActiveFileToGitignore)));
        host.registry()
                .register(Command.of(
                        "git.stageSelected",
                        () -> host.git().ifEnabled(() -> host.gitWindows().stageSelectedInCommitWindow(true))));
        host.registry()
                .register(Command.of(
                        "git.unstageSelected",
                        () -> host.git().ifEnabled(() -> host.gitWindows().stageSelectedInCommitWindow(false))));
        host.registry()
                .register(Command.of("git.switchBranch", () -> host.git().ifEnabled(host.gitWindows()::chooseBranch)));
        host.registry().register(Command.of("git.newBranch", () -> host.git().ifEnabled(host.git()::newBranch)));
        registerGitBranchCommands();
        // No ifEnabled: a clone runs with no repository at all.
        host.registry().register(Command.of("git.cancel", () -> host.git().cancelNetworkCommand()));
        host.registry().register(Command.of("git.fetch", () -> host.git().ifEnabled(host.gitWindows()::fetch)));
        host.registry().register(Command.of("git.pull", () -> host.git().ifEnabled(host.gitWindows()::pull)));
        // The two ways out of a diverged branch, whatever the "Pull mode" setting says.
        host.registry()
                .register(Command.of(
                        "git.pullRebase",
                        () -> host.git().ifEnabled(() -> host.git().gitPull(GitPullMode.REBASE))));
        host.registry()
                .register(Command.of(
                        "git.pullMerge",
                        () -> host.git().ifEnabled(() -> host.git().gitPull(GitPullMode.MERGE))));
        host.registry()
                .register(Command.of(
                        "git.setPullMode",
                        () -> host.editorSettings()
                                .chooseSetting(
                                        "git.setPullMode",
                                        () -> Arrays.stream(GitPullMode.values())
                                                .map(GitPullMode::id)
                                                .toList(),
                                        id -> GitCoordinator.pullModeLabel(GitPullMode.of(id)),
                                        () -> host.git().pullMode().id(),
                                        host.git()::setPullMode)));
        // "Fetch automatically" and its interval; the timer is re-read through applySupport.
        host.registry()
                .register(Command.of(
                        "git.toggleAutoFetch",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "git.toggleAutoFetch",
                                        () -> host.config().getSettings().isGitAutoFetch(),
                                        v -> host.config().getSettings().setGitAutoFetch(v),
                                        host.git()::applySupport)));
        // Whether an MCP agent's edits are proposed for approval (a diff to accept or reject) or applied at once.
        host.registry()
                .register(Command.of(
                        "mcp.toggleEditApproval",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "mcp.toggleEditApproval",
                                        () -> host.config().getSettings().isMcpEditsNeedApproval(),
                                        v -> host.config().getSettings().setMcpEditsNeedApproval(v),
                                        () -> {})));
        // Whether each command an MCP agent runs is asked about first (Run, Always Allow, Don't Run).
        host.registry()
                .register(Command.of(
                        "mcp.toggleCommandApproval",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "mcp.toggleCommandApproval",
                                        () -> host.config().getSettings().isMcpCommandsNeedApproval(),
                                        v -> host.config().getSettings().setMcpCommandsNeedApproval(v),
                                        () -> {})));
        // The commands answered "Always Allow" are asked about again.
        host.registry().register(Command.of("mcp.forgetAllowedCommands", () -> {
            int forgotten = host.config().getSettings().getMcpAllowedCommands().size();
            host.config().getSettings().getMcpAllowedCommands().clear();
            host.requestSave();
            host.setStatus(tr("status.mcp.allowedCommandsForgotten", forgotten));
        }));
        // Where review threads are kept: the config folder, or each repository's .editora/reviews.json.
        host.registry()
                .register(Command.of(
                        "review.toggleKeepInProject",
                        () -> host.editorSettings()
                                .toggleSetting(
                                        "review.toggleKeepInProject",
                                        () -> host.config().getSettings().isReviewsInProject(),
                                        v -> host.config().getSettings().setReviewsInProject(v),
                                        host.reviewCoordinator()::storeChanged)));
        host.registry()
                .register(Command.of(
                        "git.setAutoFetchInterval",
                        () -> host.editorSettings()
                                .promptIntSetting(
                                        "git.setAutoFetchInterval",
                                        () -> host.config().getSettings().getGitAutoFetchMinutes(),
                                        1,
                                        Settings.MAX_GIT_AUTO_FETCH_MINUTES,
                                        v -> host.config().getSettings().setGitAutoFetchMinutes(v),
                                        host.git()::applySupport)));
        // An automatic fetch only runs where the user has vouched for the folder (or fetched there by hand).
        host.git().autoFetch().setTrust(root -> host.config().getTrustStore().isTrusted(root));
        // The Commit window's options, as commands.
        GitCommitCoordinator commits = host.git().commits();
        host.registry().register(Command.of("git.commitAmend", () -> host.git().ifEnabled(commits::toggleAmend)));
        host.registry()
                .register(Command.of("git.commitAndPush", () -> host.git().ifEnabled(commits::commitAndPush)));
        host.registry()
                .register(Command.of("git.undoLastCommit", () -> host.git().ifEnabled(commits::undoLastCommit)));
        host.registry()
                .register(
                        Command.of("git.commitMessageHistory", () -> host.git().ifEnabled(commits::pickRecentMessage)));
        host.registry().register(Command.of("git.unstageAll", () -> host.git().ifEnabled(host.git()::gitUnstageAll)));
        host.registry().register(Command.of("git.discardAll", () -> host.git().ifEnabled(host.git()::gitDiscardAll)));
        // A merge, rebase, cherry-pick or revert that stopped (on a conflict): the Commit window's banner
        // buttons, as commands. Each reports "nothing in progress" when there is no such operation.
        host.registry()
                .register(
                        Command.of("git.continueOperation", () -> host.git().ifEnabled(host.git()::continueOperation)));
        host.registry()
                .register(Command.of("git.skipOperation", () -> host.git().ifEnabled(host.git()::skipOperation)));
        host.registry()
                .register(Command.of("git.abortOperation", () -> host.git().ifEnabled(host.git()::abortOperation)));
        host.registry().register(Command.of("git.push", () -> host.git().ifEnabled(host.git()::gitPush)));
        // Git Log: act on the commit selected in the Git Log tool window (parity with its right-click menu).
        // withSelectedCommit never runs on a hidden log: it opens and focuses it and asks for a commit.
        host.registry()
                .register(Command.of(
                        "git.log.checkout", () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::checkout)));
        host.registry()
                .register(Command.of(
                        "git.log.newBranch", () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::newBranch)));
        host.registry()
                .register(Command.of(
                        "git.log.revert", () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::revert)));
        host.registry()
                .register(Command.of(
                        "git.log.createPatch",
                        () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::createPatch)));
        host.registry()
                .register(Command.of(
                        "git.log.cherryPick",
                        () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::cherryPick)));
        host.registry()
                .register(Command.of(
                        "git.log.interactiveRebase",
                        () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::interactiveRebase)));
        host.registry()
                .register(Command.of(
                        "git.interactiveRebase", () -> host.gitWindows().chooseInteractiveRebase()));
        host.registry()
                .register(Command.of(
                        "git.log.reset",
                        () -> host.gitWindows().withSelectedCommit(host.gitWindows()::promptGitReset)));
        host.registry()
                .register(Command.of(
                        "git.log.copyHash", () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::copyHash)));
        host.registry()
                .register(Command.of(
                        "git.log.reviewCommit",
                        () -> host.gitWindows().withSelectedCommit(host.gitLogOps()::reviewCommit)));
        host.registry().register(Command.of("git.log.compareSelected", host.gitWindows()::compareSelectedCommits));
        host.registry()
                .register(Command.of(
                        "git.log.toggleAllBranches", () -> host.git().ifEnabled(host.gitWindows()::toggleAllBranches)));
        host.registry()
                .register(
                        Command.of("git.log.search", () -> host.git().ifEnabled(host.gitWindows()::focusGitLogSearch)));
        host.registry()
                .register(
                        Command.of("git.log.loadMore", () -> host.git().ifEnabled(host.gitWindows()::loadMoreCommand)));
        // Tags: at the commit selected in the visible log (else HEAD), or picked from the repository's tags.
        host.registry()
                .register(
                        Command.of("git.tag.create", () -> host.git().ifEnabled(host.gitWindows()::createTagCommand)));
        host.registry()
                .register(Command.of(
                        "git.tag.delete",
                        () -> host.git()
                                .ifEnabled(() -> host.gitWindows()
                                        .pickTagThen("dialog.deleteTag.title", host.gitWindows()::deleteTagIn))));
        host.registry()
                .register(Command.of(
                        "git.tag.push",
                        () -> host.git()
                                .ifEnabled(() -> host.gitWindows()
                                        .pickTagThen("dialog.pushTag.title", host.gitWindows()::pushTagIn))));
        host.registry()
                .register(Command.of(
                        "git.tag.checkout",
                        () -> host.git()
                                .ifEnabled(() -> host.gitWindows()
                                        .pickTagThen("dialog.checkoutTag.title", host.gitWindows()::checkoutTagIn))));
        host.registry()
                .register(Command.of(
                        "git.refresh",
                        () -> host.git().ifEnabled(() -> {
                            host.git().invalidateCaches();
                            host.git().afterMutation();
                        })));
        // GitHub (native `gh` CLI) and GitLab (`glab`, an alpha): one set of commands per forge, each gated by its
        // setting. Each flow reports the precise reason when the client isn't usable / not that forge's repository.
        registerForgeCommands(Forge.GITHUB);
        if (host.forge(Forge.GITLAB) != host.github()) {
            registerForgeCommands(Forge.GITLAB);
        }
        // History / Log, blame, and stash (Core-trio parity with IntelliJ/VSCode).
        host.registry()
                .register(Command.of("tool.gitLog", () -> host.git().ifEnabled(host.gitWindows()::toggleGitLog)));
        // Toggles, as every other tool-window command does. Only the command closes: the Project tree, the tab
        // menu and Recent Changes go through the coordinator and always end with the window open.
        host.registry()
                .register(Command.of(
                        "tool.fileHistory",
                        () -> toggleLocalHistory(
                                host.toolWindows().isOpen(host.fileHistoryToolWindow()),
                                () -> host.toolWindows().close(host.fileHistoryToolWindow()),
                                host.historyCoordinator()::showActive)));
        // Opens the window on the active file and leaves it open: what a tab's Show Local History row does to its tab.
        host.registry().register(Command.of("history.showActiveFile", host.historyCoordinator()::showActive));
        host.registry().register(Command.of("history.putLabel", host.historyCoordinator()::putLabel));
        host.registry().register(Command.of("history.recentChanges", host.historyCoordinator()::showRecentChanges));
        // Deliberately outside the feature-gated "history." prefix: turning Local History off must not gray
        // out the commands that delete what it already stored.
        host.registry().register(Command.of("localHistory.purgeFile", host.historyCoordinator()::purgeActiveFile));
        host.registry().register(Command.of("localHistory.purgeProject", host.historyCoordinator()::purgeProject));
        host.registry()
                .register(
                        Command.of("git.fileHistory", () -> host.git().ifEnabled(host.gitWindows()::showFileHistory)));
        host.registry().register(Command.of("git.toggleBlame", host.git()::toggleBlame));
        // Turns blame on for the active file (never off): what a tab's Annotate row does to its tab.
        host.registry().register(Command.of("git.annotate", () -> host.git().ifEnabled(host.git()::annotateActive)));
        host.registry()
                .register(Command.of("git.copyPermalink", () -> host.git().ifEnabled(host.git()::copyPermalink)));
        host.registry()
                .register(Command.of("git.blameShowCommit", () -> host.git().ifEnabled(host.git()::blameShowCommit)));
        // The active file's changes, worked on in the editor (GitHunkCoordinator).
        host.registry()
                .register(Command.of(
                        "git.nextChange",
                        () -> host.git()
                                .ifEnabled(() -> host.diffCoordinator().hunks().nextChange())));
        host.registry()
                .register(Command.of(
                        "git.previousChange",
                        () -> host.git()
                                .ifEnabled(() -> host.diffCoordinator().hunks().previousChange())));
        host.registry()
                .register(Command.of(
                        "git.peekChange",
                        () -> host.git()
                                .ifEnabled(() -> host.diffCoordinator().hunks().peekChange())));
        host.registry()
                .register(Command.of(
                        "git.revertHunk",
                        () -> host.git()
                                .ifEnabled(() -> host.diffCoordinator().hunks().revertHunk())));
        host.registry()
                .register(Command.of(
                        "git.stageHunk",
                        () -> host.git()
                                .ifEnabled(() -> host.diffCoordinator().hunks().stageHunk())));
        host.registry()
                .register(Command.of(
                        "git.blamePreviousRevision",
                        () -> host.git().ifEnabled(host.git().blame()::annotatePreviousRevision)));
        host.registry()
                .register(Command.of("git.blame.ignoreWhitespace", host.git().blame()::toggleIgnoreWhitespace));
        host.registry().register(Command.of("git.blame.detectMoves", host.git().blame()::toggleDetectMoves));
        host.registry()
                .register(Command.of(
                        "git.stashes", () -> host.git().ifEnabled(host.git().stashes()::showList)));
        host.registry().register(Command.of("git.stash", () -> host.git().ifEnabled(host.git()::gitStash)));
        host.registry().register(Command.of("git.stashPop", () -> host.git().ifEnabled(host.git()::gitStashPop)));
        host.registry().register(Command.of("git.unstash", () -> host.git().ifEnabled(host.git()::gitUnstash)));
        host.registry().register(Command.of("git.stashDrop", () -> host.git().ifEnabled(host.git()::gitStashDrop)));
        host.registry()
                .register(Command.of(
                        "git.applyPatch", () -> host.git().ifEnabled(host.git().patches()::applyPatchCommand)));
        host.registry()
                .register(Command.of(
                        "git.createPatch", () -> host.git().ifEnabled(host.git().patches()::createPatchCommand)));
        // Diff viewer + merge. The git-backed diffs are ifGit-gated; "Compare With…" and "Resolve
        // Conflicts" work on any file (no repo needed), so they are not gated.
        host.registry()
                .register(Command.of(
                        "diff.vsHead", () -> host.git().ifEnabled(host.diffCoordinator()::diffActiveVsHead)));
        host.registry()
                .register(Command.of(
                        "diff.reviewUnstaged",
                        () -> host.git().ifEnabled(() -> host.diffCoordinator().reviewGitChanges(false))));
        host.registry()
                .register(Command.of(
                        "diff.reviewStaged",
                        () -> host.git().ifEnabled(() -> host.diffCoordinator().reviewGitChanges(true))));
        // Diff viewer toolbar actions (act on the active diff tab).
        host.registry()
                .register(Command.of(
                        "diff.toggleView",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::toggleViewMode)));
        host.registry()
                .register(Command.of(
                        "diff.applyAll", () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::applyAllChanges)));
        host.registry()
                .register(Command.of(
                        "diff.editResult",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::toggleResultEditing)));
        host.registry()
                .register(Command.of(
                        "diff.swapSides",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::swapComparisonSides)));
        host.registry()
                .register(Command.of(
                        "diff.toggleIgnoreCase",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::toggleIgnoreCase)));
        host.registry()
                .register(Command.of(
                        "diff.toggleSmartAlignment",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::toggleSmartAlignment)));
        host.registry()
                .register(Command.of(
                        "diff.nextChange", () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::goNextChange)));
        host.registry()
                .register(Command.of(
                        "diff.previousChange",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::goPreviousChange)));
        host.registry()
                .register(Command.of(
                        "diff.stageHunk",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::stageCurrentHunk)));
        host.registry()
                .register(Command.of(
                        "diff.unstageHunk",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::unstageCurrentHunk)));
        host.registry()
                .register(Command.of(
                        "diff.revertHunk",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::revertCurrentHunk)));
        host.registry()
                .register(Command.of(
                        "diff.copyHunk", () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::copyCurrentHunk)));
        host.registry()
                .register(Command.of(
                        "diff.openChange",
                        () -> host.diffCoordinator().withActiveDiff(DiffViewerPane::openCurrentChange)));
        // The diff menu's line rows, for the line at the caret of the side the keyboard is in.
        diffLine(host, "diff.stageLine", DiffViewerPane.GitHunkAction.STAGE);
        diffLine(host, "diff.unstageLine", DiffViewerPane.GitHunkAction.UNSTAGE);
        diffLine(host, "diff.revertLine", DiffViewerPane.GitHunkAction.REVERT);
        diffLine(host, "diff.openLineInEditor", DiffViewerPane.GitHunkAction.OPEN);
        host.registry().register(Command.of("diff.compareWith", host.diffCoordinator()::compareActiveWithFile));
        host.registry()
                .register(Command.of("diff.compareClipboard", host.diffCoordinator()::compareActiveWithClipboard));
        host.registry().register(Command.of("diff.compareBlank", host.diffCoordinator()::compareActiveWithBlank));
        host.registry().register(Command.of("diff.compareDirectories", host.diffCoordinator()::compareDirectories));
        host.registry()
                .register(Command.of(
                        "diff.openPatchFile", () -> host.diffCoordinator().openPatchFile(host.activeBuffer())));
        host.registry()
                .register(Command.of(
                        "diff.vsBranch", () -> host.git().ifEnabled(host.gitWindows()::compareActiveWithBranch)));
        host.registry()
                .register(
                        Command.of("diff.vsTag", () -> host.git().ifEnabled(host.gitWindows()::compareActiveWithTag)));
        host.registry()
                .register(Command.of(
                        "diff.vsCommit", () -> host.git().ifEnabled(host.diffCoordinator()::diffActiveVsCommit)));
        host.registry().register(Command.of("merge.resolve", host.diffCoordinator()::resolveConflicts));
        host.registry()
                .register(Command.of("switcher.show", () -> host.switcher().show(host.stage(), false)));
        host.registry()
                .register(
                        Command.of("switcher.showReverse", () -> host.switcher().show(host.stage(), true)));
        host.registry().register(Command.of("find.show", host::findShowOrNext));
        host.registry().register(Command.of("find.showBackward", host::findShowOrPrevious));
        host.registry().register(Command.of("find.replace", host::showReplace));
        // In a console's find bar the keyboard is in, its own Next / Previous (FocusCommands); the editor's otherwise.
        host.registry().register(Command.of("find.next", () -> barOr(host, "find.next", host::findNextMatch)));
        host.registry()
                .register(Command.of("find.previous", () -> barOr(host, "find.previous", host::findPreviousMatch)));
        host.registry().register(Command.of("find.replaceCurrent", host::findReplaceCurrentMatch));
        host.registry().register(Command.of("find.replaceAll", host::findReplaceAllMatches));
        host.registry().register(Command.of("find.selectAllMatches", host::selectAllFindMatches));
        host.registry().register(Command.of("edit.selectAllOccurrences", host::selectAllOccurrences));
        host.registry().register(Command.of("edit.cut", host.editing()::onCut));
        // In a read-only view (a console, a diff, the hex viewer) Copy is that view's, as its menu row's is.
        host.registry().register(Command.of("edit.copy", () -> {
            if (!ConsoleContextMenu.runInFocusedView(true)) {
                host.editing().onCopy();
            }
        }));
        host.registry().register(Command.of("edit.paste", host.editing()::onPaste));
        host.registry().register(Command.of("edit.yankPop", host.editing()::yankPop));
        host.registry().register(Command.of("edit.yankFromRing", host.editing()::showKillRingPicker));
        host.registry().register(Command.of("edit.killRectangle", host.editing()::killRectangle));
        host.registry().register(Command.of("edit.copyRectangle", host.editing()::copyRectangle));
        host.registry().register(Command.of("edit.yankRectangle", host.editing()::yankRectangle));
        host.registry()
                .register(
                        Command.of("edit.deleteRectangle", () -> host.editing().rectangleEdit(Rectangle::delete)));
        host.registry()
                .register(Command.of("edit.clearRectangle", () -> host.editing().rectangleEdit(Rectangle::clear)));
        host.registry()
                .register(Command.of("edit.openRectangle", () -> host.editing().rectangleEdit(Rectangle::open)));
        host.registry().register(Command.of("edit.stringRectangle", host.editing()::stringRectangle));
        host.registry().register(Command.of("edit.numberRectangle", host.editing()::numberRectangle));
        host.registry().register(Command.of("edit.narrowToRegion", host.editing()::narrowToRegion));
        host.registry().register(Command.of("edit.narrowToDefun", host.editing()::narrowToDefun));
        host.registry().register(Command.of("edit.narrowToFoldRegion", host.editing()::narrowToFoldRegion));
        host.registry().register(Command.of("edit.widen", host.editing()::widenBuffer));
        // The Structure window's narrow-to-fold toggle as a command, so every keymap can bind it (the window's own
        // key is f while its tree has focus; the Emacs chords above act at the caret instead).
        host.registry()
                .register(Command.of(
                        "structure.narrowFold", () -> host.structurePanel().toggleFoldCommand()));
        host.registry().register(Command.of("edit.queryReplace", host.editing()::queryReplace));
        host.registry().register(Command.of("edit.queryReplaceRegexp", host.editing()::queryReplaceRegexp));
        host.registry().register(Command.of("edit.undo", host.editing()::onUndo));
        host.registry().register(Command.of("edit.redo", host.editing()::onRedo));
        // The small removals that ask nothing (a watch, a breakpoint with a condition, a key binding): the newest back.
        host.registry().register(Command.of(RemovalUndo.COMMAND, host.removalUndo()::undoLast));
        // A console's or the terminal's find bar the keyboard is in closes on it, as the editor's does.
        host.registry().register(Command.of("edit.cancel", () -> barOr(host, "edit.cancel", host::cancel)));
        host.registry().register(Command.of("edit.completion", host.editing()::triggerCompletion));
        host.registry().register(Command.of("edit.inlineCompletion", host.editing()::triggerInlineCompletion));
        host.registry()
                .register(Command.of(
                        "edit.inlineCompletion.next", () -> host.editing().cycleInlineCompletion(1)));
        host.registry()
                .register(Command.of(
                        "edit.inlineCompletion.previous", () -> host.editing().cycleInlineCompletion(-1)));
        host.registry()
                .register(Command.of("edit.inlineCompletion.acceptWord", host.editing()::acceptInlineCompletionWord));
        host.registry()
                .register(Command.of(
                        "lsp.smartTypeCompletion", () -> host.ifLsp(host.lspCoordinator()::smartTypeCompletion)));
        host.registry().register(Command.of("edit.completionDoc", host.editing()::toggleCompletionDoc));
        host.registry().register(Command.of("edit.toggleComment", host.editing()::toggleComment));
        host.registry()
                .register(
                        Command.of("edit.transposeChars", () -> host.editing().transpose(Transposer::transposeChars)));
        host.registry()
                .register(
                        Command.of("edit.transposeWords", () -> host.editing().transpose(Transposer::transposeWords)));
        host.registry()
                .register(
                        Command.of("edit.transposeLines", () -> host.editing().transpose(Transposer::transposeLines)));
        host.registry().register(Command.of("edit.selectAll", () -> {
            if (!ConsoleContextMenu.runInFocusedView(false)) {
                host.editing().selectAll();
            }
        }));
        host.registry().register(Command.of("edit.completeStatement", host.editing()::completeStatement));
        for (var line : Map.of(
                        "edit.insertLineBelow", EditorBuffer.LineCommand.INSERT_BELOW,
                        "edit.insertLineAbove", EditorBuffer.LineCommand.INSERT_ABOVE,
                        "edit.deleteLine", EditorBuffer.LineCommand.DELETE,
                        "edit.selectLine", EditorBuffer.LineCommand.SELECT,
                        "edit.indentLines", EditorBuffer.LineCommand.INDENT,
                        "edit.outdentLines", EditorBuffer.LineCommand.OUTDENT)
                .entrySet()) {
            host.registry()
                    .register(Command.of(line.getKey(), () -> host.editing().lineCommand(line.getValue())));
        }
        host.registry()
                .register(Command.of(
                        "edit.duplicateLine",
                        () -> host.editing().lineOp(LineOps::duplicateLine, LineOps::duplicateLines)));
        host.registry()
                .register(Command.of(
                        "edit.moveLineUp", () -> host.editing().moveLines(LineOps::moveLineUp, LineOps::moveLinesUp)));
        host.registry()
                .register(Command.of(
                        "edit.moveLineDown",
                        () -> host.editing().moveLines(LineOps::moveLineDown, LineOps::moveLinesDown)));
        // Emacs fill commands: re-wrap paragraphs to the fill column (M-q / fill-region / set-fill-column).
        host.registry().register(Command.of("edit.fillParagraph", host.editing()::fillParagraph));
        host.registry().register(Command.of("edit.fillRegion", host.editing()::fillRegion));
        host.registry().register(Command.of("edit.reindentLines", host.editing()::reindentLines));
        host.registry().register(Command.of("edit.setFillColumn", host.editing()::setFillColumn));
        // String manipulation (the String-Manipulation-plugin family): case-style conversions on the
        // selection/token at the caret + whole-line sorts/filters, all also reachable via one picker.
        host.registry().register(Command.of("edit.stringOps", host.editing()::stringOpsPicker));
        host.registry().register(Command.of("edit.case.cycle", () -> {
            var b = host.activeBuffer();
            String language = b == null ? null : b.getLanguage();
            host.editing().caseOp(s -> StringCase.cycle(s, language));
        }));
        host.registry()
                .register(Command.of(
                        "edit.case.camel", () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.CAMEL, s))));
        host.registry()
                .register(Command.of(
                        "edit.case.pascal",
                        () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.PASCAL, s))));
        host.registry()
                .register(Command.of(
                        "edit.case.snake", () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.SNAKE, s))));
        host.registry()
                .register(Command.of(
                        "edit.case.screamingSnake",
                        () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.SCREAMING_SNAKE, s))));
        host.registry()
                .register(Command.of(
                        "edit.case.kebab", () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.KEBAB, s))));
        host.registry()
                .register(Command.of(
                        "edit.case.dot", () -> host.editing().caseOp(s -> StringCase.to(StringCase.Style.DOT, s))));
        host.registry()
                .register(Command.of("edit.case.swap", () -> host.editing().caseOp(StringCase::swapCase)));
        host.registry()
                .register(Command.of(
                        "edit.sortLinesAsc", () -> host.editing().lineTransform(LineTransforms::sortAscending)));
        host.registry()
                .register(Command.of(
                        "edit.sortLinesDesc", () -> host.editing().lineTransform(LineTransforms::sortDescending)));
        host.registry()
                .register(Command.of(
                        "edit.sortLinesByLength", () -> host.editing().lineTransform(LineTransforms::sortByLength)));
        host.registry()
                .register(Command.of("edit.reverseLines", () -> host.editing().lineTransform(LineTransforms::reverse)));
        host.registry()
                .register(Command.of(
                        "edit.shuffleLines",
                        () -> host.editing().lineTransform(t -> LineTransforms.shuffle(t, new Random()))));
        host.registry()
                .register(Command.of(
                        "edit.removeDuplicateLines",
                        () -> host.editing().lineTransform(LineTransforms::removeDuplicates)));
        host.registry()
                .register(Command.of(
                        "edit.removeEmptyLines", () -> host.editing().lineTransform(LineTransforms::removeEmpty)));
        host.registry()
                .register(Command.of(
                        "edit.trimTrailingWhitespace",
                        () -> host.editing().lineTransform(LineTransforms::trimTrailing)));
        host.registry()
                .register(
                        Command.of("edit.copyToRegister", () -> host.registers().copyToRegister()));
        host.registry()
                .register(
                        Command.of("edit.insertRegister", () -> host.registers().insertRegister()));
        host.registry()
                .register(Command.of(
                        "edit.pointToRegister", () -> host.registers().pointToRegister()));
        host.registry()
                .register(
                        Command.of("edit.jumpToRegister", () -> host.registers().jumpToRegister()));
        host.registry()
                .register(
                        Command.of("edit.viewRegisters", () -> host.registers().viewRegisters()));
        host.registry()
                .register(Command.of(
                        "edit.sortLinesCaseSensitive",
                        () -> host.editing().lineTransform(LineTransforms::sortCaseSensitive)));
        host.registry()
                .register(Command.of(
                        "edit.sortLinesUnique", () -> host.editing().lineTransform(LineTransforms::sortUnique)));
        host.registry()
                .register(Command.of("edit.keepLines", () -> host.editing().filterLines(true)));
        host.registry()
                .register(Command.of("edit.removeLines", () -> host.editing().filterLines(false)));
        for (var codec : Map.<String, UnaryOperator<String>>of(
                        "edit.encode.base64", TextCodecs::base64Encode,
                        "edit.decode.base64", TextCodecs::base64Decode,
                        "edit.encode.url", TextCodecs::urlEncode,
                        "edit.decode.url", TextCodecs::urlDecode,
                        "edit.escape.json", TextCodecs::jsonEscape,
                        "edit.unescape.json", TextCodecs::jsonUnescape,
                        "edit.escape.html", TextCodecs::htmlEscape,
                        "edit.unescape.html", TextCodecs::htmlUnescape,
                        "edit.escape.unicode", TextCodecs::unicodeEscape,
                        "edit.unescape.unicode", TextCodecs::unicodeUnescape)
                .entrySet()) {
            host.registry()
                    .register(Command.of(codec.getKey(), () -> host.editing().selectionCodec(codec.getValue())));
        }
        host.registry()
                .register(
                        Command.of("edit.incrementNumber", () -> host.editing().changeNumber(1)));
        host.registry()
                .register(
                        Command.of("edit.decrementNumber", () -> host.editing().changeNumber(-1)));
        host.registry().register(Command.of("edit.tabify", host.editing()::tabifyRegion));
        host.registry().register(Command.of("edit.untabify", host.editing()::untabifyRegion));
        host.registry()
                .register(Command.of(
                        "edit.indentationToSpaces", () -> host.editing().convertIndentation(true)));
        host.registry()
                .register(Command.of(
                        "edit.indentationToTabs", () -> host.editing().convertIndentation(false)));
        host.registry().register(Command.of("edit.alignRegexp", host.editing()::alignRegexpRegion));
        host.registry().register(Command.of("edit.occur", host.editing()::occur));
        // C-a: smart line start — first press to the beginning of the line's text (first non-whitespace),
        // a second press toggles to the true line start (column 0).
        host.registry().register(Command.of("nav.lineStart", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveLineBoundary(false, host.editing().markActive()))) {
                return;
            }
            host.editing()
                    .moveAndFollow(
                            a -> a.moveTo(TextNav.smartLineStart(a.getText(), a.getCaretPosition()), host.selPolicy()));
        }));
        host.registry().register(Command.of("nav.lineEnd", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveLineBoundary(true, host.editing().markActive()))) {
                return;
            }
            // The end of the logical line, like C-a and C-k (and Emacs' own default): RichTextFX's lineEnd is
            // the end of the visual row, so with word wrap on C-e stopped mid-paragraph and a following C-k
            // killed the rest of it. The two are the same position when the line is not wrapped.
            host.editing().moveAndFollow(a -> a.paragraphEnd(host.selPolicy()));
        }));
        host.registry().register(Command.of("nav.docStart", () -> {
            if (host.previews().scrollActivePreview(Double.NEGATIVE_INFINITY)) {
                return;
            }
            host.editing().moveAndFollow(a -> {
                host.editing().collapseCarets(); // one place in the document: one caret
                a.start(host.selPolicy());
            });
        }));
        host.registry().register(Command.of("nav.docEnd", () -> {
            if (host.previews().scrollActivePreview(Double.POSITIVE_INFINITY)) {
                return;
            }
            host.editing().moveAndFollow(a -> {
                host.editing().collapseCarets();
                a.end(host.selPolicy());
            });
        }));
        host.registry().register(Command.of("nav.charForward", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveHorizontal(1, false, host.editing().markActive()))) {
                return;
            }
            // The area's own motion steps a whole code point; caret + 1 stopped inside a surrogate pair.
            host.editing().moveAndFollow(a -> a.nextChar(host.selPolicy()));
        }));
        host.registry().register(Command.of("nav.charBackward", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveHorizontal(-1, false, host.editing().markActive()))) {
                return;
            }
            host.editing().moveAndFollow(a -> a.previousChar(host.selPolicy()));
        }));
        host.registry().register(Command.of("nav.lineDown", () -> {
            if (!host.previews().scrollActivePreview(PreviewCoordinator.PREVIEW_LINE)) {
                host.editing().moveLine(1);
            }
        }));
        host.registry().register(Command.of("nav.lineUp", () -> {
            if (!host.previews().scrollActivePreview(-PreviewCoordinator.PREVIEW_LINE)) {
                host.editing().moveLine(-1);
            }
        }));
        host.registry().register(Command.of("nav.wordForward", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveHorizontal(1, true, host.editing().markActive()))) {
                return;
            }
            host.editing()
                    .moveAndFollow(a -> a.moveTo(
                            host.editing().nextWordBoundary(a.getText(), a.getCaretPosition()), host.selPolicy()));
        }));
        host.registry().register(Command.of("nav.wordBackward", () -> {
            if (host.editing()
                    .multiCaretMove(
                            b -> b.multiMoveHorizontal(-1, true, host.editing().markActive()))) {
                return;
            }
            host.editing()
                    .moveAndFollow(a -> a.moveTo(
                            host.editing().prevWordBoundary(a.getText(), a.getCaretPosition()), host.selPolicy()));
        }));
        host.registry()
                .register(Command.of(
                        "nav.subwordForward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.nextSubwordBoundary(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "nav.subwordBackward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.prevSubwordBoundary(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "edit.deleteSubwordForward", () -> host.editing().deleteSubword(true)));
        host.registry()
                .register(Command.of(
                        "edit.deleteSubwordBackward", () -> host.editing().deleteSubword(false)));
        host.registry().register(Command.of("nav.pageDown", () -> {
            if (!host.previews().pageActivePreview(true)) {
                host.editing().moveAndFollow(a -> a.nextPage(host.selPolicy()));
            }
        }));
        host.registry().register(Command.of("nav.pageUp", () -> {
            if (!host.previews().pageActivePreview(false)) {
                host.editing().moveAndFollow(a -> a.prevPage(host.selPolicy()));
            }
        }));
        host.registry()
                .register(Command.of(
                        "nav.backToIndentation",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.backToIndentation(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "nav.paragraphForward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.forwardParagraph(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "nav.paragraphBackward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.backwardParagraph(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "nav.sentenceForward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.forwardSentence(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry()
                .register(Command.of(
                        "nav.sentenceBackward",
                        () -> host.editing()
                                .moveAndFollow(a -> a.moveTo(
                                        TextNav.backwardSentence(a.getText(), a.getCaretPosition()),
                                        host.selPolicy()))));
        host.registry().register(Command.of("nav.recenter", host.editing()::recenterCaret));
        host.registry().register(Command.of("edit.setMark", host.editing()::setMark));
        host.registry().register(Command.of("edit.exchangePointAndMark", host.editing()::exchangePointAndMark));
        host.registry().register(Command.of("edit.popMark", host.editing()::popMark));
        host.registry().register(Command.of(KeyDispatcher.UNIVERSAL_ARGUMENT, () -> {}));
        host.registry()
                .register(Command.of("edit.deleteChar", () -> host.editing().withArea(CodeArea::deleteNextChar)));
        host.registry()
                .register(Command.of(
                        "edit.killWord",
                        () -> host.editing()
                                .emacsKill(
                                        (text, caret) -> {
                                            int end = host.editing().nextWordBoundary(text, caret);
                                            return end > caret ? new EmacsEdits.Edit(caret, end, "", caret) : null;
                                        },
                                        KillRing.Direction.FORWARD)));
        host.registry()
                .register(Command.of(
                        "edit.killLine",
                        () -> host.editing().emacsKill(EditingCoordinator::killLineEdit, KillRing.Direction.FORWARD)));
        host.registry()
                .register(Command.of(
                        "edit.backwardKillWord",
                        () -> host.editing().emacsKill(EmacsEdits::backwardKillWord, KillRing.Direction.BACKWARD)));
        host.registry()
                .register(Command.of("edit.upcaseWord", () -> host.editing().emacsEdit(EmacsEdits::upcaseWord)));
        host.registry()
                .register(Command.of("edit.downcaseWord", () -> host.editing().emacsEdit(EmacsEdits::downcaseWord)));
        host.registry()
                .register(
                        Command.of("edit.capitalizeWord", () -> host.editing().emacsEdit(EmacsEdits::capitalizeWord)));
        host.registry()
                .register(Command.of("edit.upcaseRegion", () -> host.editing().emacsCaseRegion(true)));
        host.registry()
                .register(Command.of("edit.downcaseRegion", () -> host.editing().emacsCaseRegion(false)));
        host.registry()
                .register(Command.of(
                        "edit.deleteIndentation", () -> host.editing().emacsEdit(EmacsEdits::deleteIndentation)));
        host.registry()
                .register(Command.of(
                        "edit.deleteHorizontalSpace",
                        () -> host.editing().emacsEdit(EmacsEdits::deleteHorizontalSpace)));
        host.registry()
                .register(Command.of("edit.justOneSpace", () -> host.editing().emacsEdit(EmacsEdits::justOneSpace)));
        host.registry()
                .register(Command.of(
                        "edit.deleteBlankLines", () -> host.editing().emacsEdit(EmacsEdits::deleteBlankLines)));
        host.registry()
                .register(Command.of("edit.openLine", () -> host.editing().emacsEdit(EmacsEdits::openLine)));
        host.registry()
                .register(Command.of(
                        "edit.killWholeLine",
                        () -> host.editing()
                                .renumberingList(() -> host.editing()
                                        .emacsKill(EmacsEdits::killWholeLine, KillRing.Direction.FORWARD))));
        host.registry().register(Command.of("edit.zapToChar", host.editing()::zapToChar));
        host.registry().register(Command.of("edit.killSexp", host.editing()::killSexp));
        host.registry().register(Command.of("edit.markSexp", host.editing()::markSexp));
        host.registry().register(Command.of("edit.markParagraph", host.editing()::markParagraph));
        host.registry().register(Command.of("edit.expandSelection", host.editing()::expandSelection));
        host.registry().register(Command.of("edit.shrinkSelection", host.editing()::shrinkSelection));
        host.registry()
                .register(Command.of("nav.forwardSexp", () -> host.editing().sexpMove(SexpNav::forward)));
        host.registry()
                .register(Command.of("nav.backwardSexp", () -> host.editing().sexpMove(SexpNav::backward)));
        host.registry().register(Command.of("nav.matchingBracket", host.editing()::jumpToMatchingBracket));
        host.registry().register(Command.of("edit.selectToBracket", host.editing()::selectToBracket));
        host.registry().register(Command.of("nav.back", host.navigation()::navBack));
        host.registry().register(Command.of("nav.forward", host.navigation()::navForward));
        host.registry().register(Command.of("nav.recentLocations", host.navigation()::showRecentLocations));
        host.registry().register(Command.of("nav.relatedFile", host.navigation()::gotoRelatedFile));
        host.registry()
                .register(
                        Command.of("nav.beginningOfDefun", () -> host.editing().defunMove(false)));
        host.registry()
                .register(Command.of("nav.endOfDefun", () -> host.editing().defunMove(true)));
        host.registry().register(Command.of("nav.moveToWindowLine", host.editing()::moveToWindowLine));
    }

    /**
     * The {@code tool.fileHistory} command: closes the Local History tool window when it is open, otherwise
     * shows it for the active file. {@code show} is the coordinator's own entry point, so a window that
     * cannot be shown (feature off, no local file) still reports why instead of opening empty.
     */
    static void toggleLocalHistory(boolean open, Runnable close, Runnable show) {
        (open ? close : show).run();
    }

    /**
     * The ids of the projects Open in New Window created for a work tree in this session (every window's): those
     * are dropped when Editora removes or prunes the work tree. A project the user made, or one from an earlier
     * session, is never touched.
     */
    private static final Set<String> WORKTREE_PROJECTS = ConcurrentHashMap.newKeySet();

    /** Branch, push-variant, remote and work-tree commands ({@link GitBranchCoordinator}); all Git-gated. */
    private void registerGitBranchCommands() {
        GitBranchCoordinator branches = host.gitWindows().branches;
        // A work tree opens as a project in its own window, like any other folder.
        branches.setWindowOpener(folder -> {
            WindowManager windows = host.windowManager(); // null only before the window is placed
            if (windows != null) {
                ProjectManager projects = host.config().projects();
                boolean known = projects.find(folder) != null;
                Project project = projects.createOrGet(
                        folder.getFileName() == null
                                ? folder.toString()
                                : folder.getFileName().toString(),
                        folder);
                if (!known) {
                    WORKTREE_PROJECTS.add(project.id()); // made for the work tree: it goes when the work tree does
                }
                windows.openOrFocus(project);
            }
        });
        // A work tree Editora removed or pruned takes the project entry opening it made with it — never one the user
        // had already, and never one whose window is open.
        branches.setWorktreeGone(folder -> {
            ProjectManager projects = host.config().projects();
            Project project = projects.find(folder);
            if (project == null || !WORKTREE_PROJECTS.contains(project.id()) || projects.isOpen(project.id())) {
                return;
            }
            WORKTREE_PROJECTS.remove(project.id());
            host.config().shared().cancelPendingWrite(projects.stateFile(project));
            projects.delete(project.id());
            projects.save();
        });
        Map<String, Runnable> commands = new LinkedHashMap<>();
        commands.put("git.newBranchFrom", branches::newBranchFrom);
        commands.put("git.checkoutRevision", branches::checkoutRevision);
        commands.put("git.renameBranch", branches::renameBranch);
        commands.put("git.deleteBranch", branches::deleteBranch);
        commands.put("git.deleteRemoteBranch", branches::deleteRemoteBranch);
        commands.put("git.mergeBranch", branches::mergeBranch);
        commands.put("git.rebaseOnto", branches::rebaseOnto);
        commands.put("git.compareBranch", branches::compareWithCurrent);
        commands.put("git.setUpstream", branches::setUpstream);
        commands.put("git.unsetUpstream", branches::unsetUpstream);
        commands.put("git.pushTo", branches::pushTo);
        commands.put("git.pushTags", branches::pushTags);
        commands.put("git.fetchRemote", branches::fetchRemote);
        commands.put("git.remotes", branches::manageRemotes);
        commands.put("git.worktrees", branches::manageWorktrees);
        // The remotes and work-trees managers' buttons and menu rows: the selected row while one is up, else a picker.
        commands.put("git.addRemote", branches::addRemoteCommand);
        commands.put("git.renameRemote", branches::renameRemoteCommand);
        commands.put("git.setRemoteUrl", branches::setRemoteUrlCommand);
        commands.put("git.pruneRemote", branches::pruneRemoteCommand);
        commands.put("git.removeRemote", branches::removeRemoteCommand);
        commands.put("git.addWorktree", branches::addWorktreeCommand);
        commands.put("git.openWorktree", branches::openWorktreeCommand);
        commands.put("git.pruneWorktrees", branches::pruneWorktreesCommand);
        commands.put("git.removeWorktree", branches::removeWorktreeCommand);
        commands.forEach((id, action) ->
                host.registry().register(Command.of(id, () -> host.git().ifEnabled(action))));
    }

    /**
     * {@code forge}'s commands: {@code github.*} or {@code gitlab.*}, its tool window's {@code tool.<forge>} and its
     * {@code view.toggle<Forge>}.
     */
    private void registerForgeCommands(Forge f) {
        GitHubCoordinator c = host.forge(f);
        host.registry().register(Command.of(f.cmd("checkoutPr"), c::checkoutPr));
        host.registry().register(Command.of(f.cmd("viewPrDiff"), c::viewPrDiff));
        host.registry().register(Command.of(f.cmd("createPr"), c::createPr));
        host.registry().register(Command.of(f.cmd("submitReview"), c::submitReviewPicked));
        host.registry().register(Command.of(openOnForgeId(f), c::openOnGitHub));
        host.registry().register(Command.of(f.cmd("showPrs"), () -> showForgeSegment(f, GitHubPanel.Mode.PRS)));
        host.registry().register(Command.of(f.cmd("showIssues"), () -> showForgeSegment(f, GitHubPanel.Mode.ISSUES)));
        host.registry().register(Command.of(f.cmd("showRuns"), () -> showForgeSegment(f, GitHubPanel.Mode.RUNS)));
        host.registry().register(Command.of(f.cmd("viewRunLog"), c::viewRunLogPicked));
        // The run actions of the tool window's row menu, on the selected row (never on a hidden selection).
        host.registry().register(Command.of(f.cmd("rerunRun"), () -> onForgeRow(f, GitHubPanel.RowAction.RERUN)));
        host.registry()
                .register(
                        Command.of(f.cmd("rerunFailedJobs"), () -> onForgeRow(f, GitHubPanel.RowAction.RERUN_FAILED)));
        host.registry().register(Command.of(f.cmd("cancelRun"), () -> onForgeRow(f, GitHubPanel.RowAction.CANCEL)));
        host.registry().register(Command.of(f.cmd("copyUrl"), () -> onForgeRow(f, GitHubPanel.RowAction.COPY_URL)));
        // The repository's notifications: GitHub's notifications, GitLab's To-Dos.
        host.registry()
                .register(Command.of(
                        f.cmd("showNotifications"), () -> showForgeSegment(f, GitHubPanel.Mode.NOTIFICATIONS)));
        host.registry()
                .register(Command.of(
                        f.cmd("markNotificationRead"), () -> onForgeRow(f, GitHubPanel.RowAction.MARK_READ)));
        host.registry().register(Command.of(f.cmd("markAllNotificationsRead"), c::markAllNotificationsRead));
        // A run's (a pipeline's) jobs and artifacts.
        host.registry().register(Command.of(f.cmd("showRunJobs"), () -> onForgeRow(f, GitHubPanel.RowAction.JOBS)));
        host.registry()
                .register(Command.of(
                        f.cmd("downloadRunArtifacts"), () -> onForgeRow(f, GitHubPanel.RowAction.ARTIFACTS)));
        // The rest of the list's right-click rows, on the selected row as those are.
        host.registry()
                .register(Command.of(f.cmd("openSelected"), () -> onForgeRow(f, GitHubPanel.RowAction.OPEN_URL)));
        host.registry()
                .register(Command.of(f.cmd("viewSelectedRunLog"), () -> onForgeRow(f, GitHubPanel.RowAction.VIEW_LOG)));
        host.registry()
                .register(Command.of(
                        f.cmd("checkoutSelectedPr"), () -> onForgeRow(f, GitHubPanel.RowAction.CHECKOUT_PR)));
        host.registry()
                .register(Command.of(f.cmd("reviewSelectedPr"), () -> onForgeRow(f, GitHubPanel.RowAction.REVIEW_PR)));
        // The repository link at the top of the window, and its menu.
        host.registry().register(Command.of(f.cmd("openRepository"), () -> forgeRepository(f, true)));
        host.registry().register(Command.of(f.cmd("copyRepositoryUrl"), () -> forgeRepository(f, false)));
        host.registry().register(Command.of(f.cmd("showChecks"), c::showChecks));
        host.registry().register(Command.of(f.cmd("refresh"), c::refresh));
        host.registry().register(Command.of(toggleForgeId(f), c::toggleSupport));
        host.registry()
                .register(Command.of(
                        "tool." + f.id(),
                        () -> c.ifEnabled(() -> host.toolWindows().toggle(host.forgeToolWindow(f)))));
    }

    /** {@code forge}'s Open on GitHub / Open on GitLab command id. */
    static String openOnForgeId(Forge forge) {
        return forge == Forge.GITLAB ? "gitlab.openOnGitLab" : "github.openOnGitHub";
    }

    /** {@code forge}'s enable toggle: {@code view.toggleGithub} / {@code view.toggleGitlab}. */
    static String toggleForgeId(Forge forge) {
        return forge == Forge.GITLAB ? "view.toggleGitlab" : "view.toggleGithub";
    }

    /** Opens {@code forge}'s tool window on {@code mode}'s segment (the {@code <forge>.show*} commands). */
    private void showForgeSegment(Forge f, GitHubPanel.Mode mode) {
        host.forge(f).ifEnabled(() -> {
            host.toolWindows().open(host.forgeToolWindow(f), true);
            host.forgePanel(f).select(mode);
            host.gitWindows().fetchForge(f, mode);
        });
    }

    /**
     * Runs a palette command on the GitHub tool window's selected row. With the window closed it is opened
     * instead and the user asked to choose — a command must not act on a selection nobody can see.
     */
    private void onForgeRow(Forge f, GitHubPanel.RowAction action) {
        host.forge(f).ifEnabled(() -> {
            GitHubPanel panel = host.forgePanel(f);
            GitHubPanel.RowAnswer answer =
                    panel.rowAnswer(action, host.toolWindows().isOpen(host.forgeToolWindow(f)));
            if (answer == GitHubPanel.RowAnswer.RUN) {
                panel.perform(action);
                return;
            }
            host.toolWindows().open(host.forgeToolWindow(f), true); // opening it loads the list
            host.setStatus(f.tr(answer.messageKey()));
        });
    }

    /** Opens or copies the URL of the repository the GitHub window shows; says so when it shows none. */
    private void forgeRepository(Forge f, boolean open) {
        host.forge(f).ifEnabled(() -> {
            if (!host.forgePanel(f).repositoryAction(open)) {
                host.setStatus(f.tr("status.github.noRepository"));
            }
        });
    }

    /** Split into Lines ({@code atLineEnds} false) / Add Carets to Line Ends (true), with a status either way. */
    private void splitIntoLines(boolean atLineEnds) {
        host.withMultiCaret(b -> {
            b.splitSelectionIntoLines(
                    atLineEnds,
                    placed -> host.setStatus( // worked out off the FX thread
                            placed == 0
                                    ? tr("status.multiCaret.noSelection")
                                    : tr("status.multiCaret.placed", placed)));
        });
    }

    /** Tools ▸ Encryption: encrypted files (ADR 0017). */
    private void registerEncryptionCommands() {
        EncryptionCoordinator e = host.encryption();
        host.registry().register(Command.of(EncryptionCoordinator.ENCRYPT_FILE, e::encryptFile));
        host.registry().register(Command.of(EncryptionCoordinator.CHANGE_RECIPIENTS, e::changeRecipients));
        host.registry().register(Command.of(EncryptionCoordinator.REMOVE_ENCRYPTION, e::removeEncryption));
        host.registry().register(Command.of(EncryptionCoordinator.LOCK_FILE, e::lockFile));
        host.registry().register(Command.of(EncryptionCoordinator.SHOW_INFO, e::showInfo));
        host.registry().register(Command.of(EncryptionCoordinator.ENCRYPT_SELECTION, e::encryptSelection));
        host.registry().register(Command.of(EncryptionCoordinator.DECRYPT_BLOCK, e::decryptBlock));
        host.registry().register(Command.of(EncryptionCoordinator.IMPORT_KEY, () -> e.importPublicKey(null)));
        host.registry().register(Command.of(EncryptionCoordinator.DECRYPT_TO_FILE, e::decryptToFile));
        host.registry().register(Command.of(EncryptionCoordinator.CLEAR_SIGN, e::clearSign));
        host.registry().register(Command.of(EncryptionCoordinator.SIGN_DETACHED, e::signDetached));
        host.registry().register(Command.of(EncryptionCoordinator.VERIFY, e::verifySignature));
    }

    /**
     * The commands behind the right-click rows of the lists and trees that only the mouse and Enter reached:
     * each acts on the row selected in its panel, and says so when none is.
     */
    private static void registerRowCommands(Host host) {
        LspNavigation lsp = host.lspCoordinator().navigation;
        row(
                host,
                "references.openSelected",
                "toolwindow.references",
                () -> lsp.referencesPanel().openSelected());
        row(
                host,
                "references.copySelected",
                "toolwindow.references",
                () -> lsp.referencesPanel().copySelected());
        row(
                host,
                "hierarchy.openSelected",
                "toolwindow.hierarchy",
                () -> lsp.hierarchyPanel().openSelected());
        row(
                host,
                "hierarchy.copySelected",
                "toolwindow.hierarchy",
                () -> lsp.hierarchyPanel().copySelected());
        row(
                host,
                "searchResults.openSelected",
                "toolwindow.search",
                () -> host.searchCoordinator().panel().openSelectedMatch());
        row(
                host,
                "searchResults.copySelected",
                "toolwindow.search",
                () -> host.searchCoordinator().panel().copySelected());
        row(
                host,
                "searchResults.leaveOut",
                "toolwindow.search",
                () -> host.searchCoordinator().panel().toggleLeftOut());
        host.registry().register(Command.of("searchResults.next", () -> stepMatch(host, 1)));
        host.registry().register(Command.of("searchResults.previous", () -> stepMatch(host, -1)));
        row(
                host,
                "undoHistory.restoreSelected",
                "toolwindow.undoHistory",
                () -> host.undoHistoryPanel().restoreSelected());
        row(host, "messageLog.copySelected", "messagelog.title", host.statusBar()::copySelectedMessages);
    }

    /** Registers {@code id}: {@code action} on the line at the caret of the active diff, or says there is none. */
    private static void diffLine(Host host, String id, DiffViewerPane.GitHunkAction action) {
        host.registry()
                .register(Command.of(
                        id,
                        () -> host.diffCoordinator().withActiveDiff(dp -> {
                            if (!dp.caretLineAction(action)) {
                                host.setStatus(tr("status.diff.noChangedLineAtCaret"));
                            }
                        })));
    }

    /** Registers {@code id}: {@code action} on a panel's selected row, which answers false when it has none. */
    private static void stepMatch(Host host, int delta) {
        if (!host.searchCoordinator().panel().stepMatch(delta)) {
            host.setStatus(tr("search.none"));
        }
    }

    private static void row(Host host, String id, String panelNameKey, BooleanSupplier action) {
        host.registry().register(Command.of(id, () -> {
            if (!action.getAsBoolean()) {
                host.setStatus(tr("status.rows.selectFirst", tr(panelNameKey)));
            }
        }));
    }

    /** Runs {@code id}'s button in the find bar the keyboard is in ({@link FocusCommands}), else {@code otherwise}. */
    private static void barOr(Host host, String id, Runnable otherwise) {
        if (!FocusCommands.runWhereFocused(id, host::setStatus, Window.getWindows())) {
            otherwise.run();
        }
    }

    /** The palette's "this feature is turned off" line, naming the command that turns Project support on. */
    private static String projectsOff() {
        return tr("palette.disabled.featureOff", tr("command.view.toggleProjects"));
    }

    /** Run Context Configuration, once the buffer's Run scan has landed. */
    private void runContext(@Nullable EditorBuffer b) {
        var main = b == null ? null : b.mainTargetAtCaret();
        if (b != null && b.testTargetAtCaret(false) != null) {
            host.runTestAtCaret(false, false);
        } else if (main != null) {
            // A project class's main, as its ▶ runs it: Run File knows only single files
            host.runCoordinator().runMainClassNamed(main.fqn());
        } else if (b != null && b.testClassTarget() != null) {
            // a test class's imports or package line: its tests, not a single-file compile
            host.runTestAtCaret(true, false);
        } else if (b != null && b.getPath() != null && "java".equals(b.getLanguage()) && !b.isRunnable()) {
            host.setStatus(tr("status.run.noContext", b.getPath().getFileName().toString())); // EV7
        } else {
            host.runCoordinator().runActiveFile();
        }
    }
}
