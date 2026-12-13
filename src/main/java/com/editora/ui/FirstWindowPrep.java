package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.editor.UiZoom;
import com.editora.editor.spell.TechnicalDictionary;
import com.editora.install.InstallCatalog;
import com.editora.lsp.LspManager;
import com.editora.lsp.XmlBundledSchemas;
import com.editora.markdown.MarkdownEmoji;
import com.editora.mermaid.MermaidService;
import com.editora.process.ConfiguredCommand;
import com.editora.search.Ripgrep;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The disk work a window's set-up would otherwise do on the FX thread, done ahead by the launch on its
 * config-prefetch thread, which {@code App.start} waits for once (PERF-01, Pauta 6.2.0). Each piece leaves its
 * answer where the window looks for it: the user's themes in {@link Themes}, the zoomed stylesheets in
 * {@link com.editora.editor.UiZoom}, the recent files and search history in {@link SharedConfig}, and the
 * probes of the language servers', the debugger's and the configured tools' files in their caches.
 *
 * <p>Every piece is best-effort: one that fails is logged and the window does that work itself, as before.
 */
public final class FirstWindowPrep {

    private static final Logger LOG = Logger.getLogger(FirstWindowPrep.class.getName());

    private FirstWindowPrep() {}

    /**
     * The stylesheets every window's scene is built with, besides the theme's: {@code app.css}, {@code syntax.css},
     * and the ADE window's {@code ade.css} (a launch with {@code --ade} opens that window first).
     */
    static List<String> windowSheets() {
        return List.of(
                WindowManager.class.getResource("/com/editora/styles/app.css").toExternalForm(),
                WindowManager.class
                        .getResource("/com/editora/styles/syntax.css")
                        .toExternalForm(),
                WindowManager.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
    }

    /**
     * Does it all on the calling thread. {@code moreSheets} are the other sheets the first window is built with
     * (the UI font's, which {@code App} owns).
     */
    public static void prepare(SharedConfig shared, List<String> moreSheets) {
        prepareApart(shared.getConfigDir());
        prepareWithSettings(shared, moreSheets);
    }

    /**
     * The pieces that read neither the settings nor the shared config: the bundled tables and the folders Editora
     * keeps in {@code configDir}. The launch does them on a thread of its own while the settings are loaded (and
     * the keychain asked for the AI keys, which may change them): {@code App.loadForFirstWindow}.
     */
    public static void prepareApart(Path configDir) {
        // The user's themes, before any sheet is named: a user theme saved as the active one resolves on launch.
        step("user themes", () -> Themes.loadUserThemes(configDir));
        step("keymaps", KeymapManager::parseAllBundled); // every bundled keymap, for later asks
        step("emoji table", MarkdownEmoji::warm);
        step("technical dictionary", TechnicalDictionary::words);
        step("xml schemas", () -> XmlBundledSchemas.ensure(configDir));
        step(
                "loose-files root",
                () -> LspManager.makeLooseRoot(configDir
                        .resolve(LspCoordinator.LOOSE_ROOT)
                        .toAbsolutePath()
                        .normalize()));
    }

    /** The pieces that read the settings or the shared config; after {@link #prepareApart}. */
    public static void prepareWithSettings(SharedConfig shared, List<String> moreSheets) {
        Settings settings = shared.getSettings();
        Path configDir = shared.getConfigDir();
        step("zoomed stylesheets", () -> {
            List<String> sheets = new ArrayList<>(windowSheets());
            sheets.addAll(moreSheets);
            String theme = Themes.stylesheetFor(settings.getTheme());
            if (theme != null) {
                sheets.add(theme);
            }
            UiZoom.prepare(sheets, settings.getUiZoom());
        });
        // The shared lists every window shows: read once, here, rather than when the window manager is made.
        step("recent files", shared::recentFiles);
        step("search history", shared::searchHistory);
        // What the language servers, the debugger and the configured tools find on disk (their caches).
        step("server copies", () -> LspServerCommands.prepareOwnCopies(settings, configDir));
        step("installed tools", () -> InstallCatalog.lookAtInstalledTools(configDir));
        step("java-debug", () -> DapManager.prepareLocate(settings.getJavaDebugPluginPath()));
        step(
                "tool paths",
                () -> ConfiguredCommand.prepare(Arrays.asList(
                        settings.getGitPath(),
                        settings.getGhPath(),
                        blankOr(settings.getMmdcPath(), MermaidService.DEFAULT_MMDC),
                        blankOr(settings.getMaidPath(), MermaidService.DEFAULT_MAID),
                        settings.getDotPath(),
                        settings.getPlantumlPath(),
                        settings.getTypstPath(),
                        blankOr(settings.getRipgrepCommand(), Ripgrep.DEFAULT_COMMAND),
                        settings.getContainerEngine())));
        step(
                "command paths", // every other configured command line with a space (server and tool commands)
                () -> ConfiguredCommand.prepareAllIn(new ObjectMapper().valueToTree(settings)));
    }

    private static String blankOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    static void step(String what, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Could not prepare " + what + " ahead of the first window", e);
        }
    }
}
