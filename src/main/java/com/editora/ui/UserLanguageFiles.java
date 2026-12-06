package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.editor.EditorBuffer;
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.lsp.CustomServers;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginLanguages;
import com.editora.plugin.PluginManager;
import com.editora.text.LanguageRegistry;
import com.editora.text.UserLanguages;
import org.jspecify.annotations.Nullable;

/**
 * The user's own languages and language servers, from the config folder's {@code languages.json}, its
 * {@code grammars/} and {@code language-servers.json}: read at start ({@link #loadAtStart}) and again when one of them
 * is saved in an editor tab ({@link WindowManager#userLanguageFileSaved}), and installed where the registries read them,
 * together with those the enabled plugins bring ({@link #installPlugins}; {@link PluginLanguages#merge} says whose
 * wins).
 */
public final class UserLanguageFiles {

    private static final Logger LOG = Logger.getLogger(UserLanguageFiles.class.getName());

    private UserLanguageFiles() {}

    /** What the files hold, and why each entry that could not be used was refused. */
    record Loaded(List<UserLanguages.Language> languages, List<CustomServers.Server> servers, List<String> problems) {}

    /** Reads the files of {@code configDir}. I/O; off the FX thread. */
    static Loaded read(Path configDir) {
        UserLanguages.Parsed languages = UserLanguages.load(configDir, LanguageRegistry.builtInNames());
        List<UserLanguages.Language> usable = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        languages.problems().forEach(p -> problems.add(UserLanguages.FILE_NAME + ": " + p));
        for (UserLanguages.Language l : languages.languages()) {
            String scope = l.scopeName();
            if (scope != null && GrammarRegistry.shared().isBundledScope(scope)) {
                problems.add(UserLanguages.FILE_NAME + ": \"" + l.id() + "\": its grammar's scope " + scope
                        + " is one of Editora's own grammars");
                continue;
            }
            usable.add(l);
        }
        CustomServers.Parsed servers = CustomServers.load(configDir.resolve(CustomServers.FILE_NAME));
        servers.problems().forEach(p -> problems.add(CustomServers.FILE_NAME + ": " + p));
        return new Loaded(List.copyOf(usable), servers.servers(), List.copyOf(problems));
    }

    private static final Loaded NOTHING = new Loaded(List.of(), List.of(), List.of());

    /** The user's own files as last read: installed with the plugins' ({@link #installPlugins}). */
    private static Loaded user = NOTHING;

    /** What the enabled plugins bring, as last read ({@link #installPlugins}). */
    private static List<PluginLanguages.Contribution> plugins = List.of();

    /** Plugin id → why some of its languages or servers could not be used (only the plugins that have problems). */
    private static volatile Map<String, List<String>> pluginProblems = Map.of();

    /**
     * Installs the user's {@code loaded} files, with what the plugins bring, where the language, grammar and server
     * registries read them, and makes the grammars load again. Off the FX thread: the grammar registry waits for a
     * load in progress.
     */
    static synchronized void install(Loaded loaded) {
        user = loaded;
        apply();
    }

    /**
     * Installs what the enabled plugins bring ({@code contributions}), beside the user's own files, as
     * {@link #install} does. Nothing is done when they bring what is installed already. Off the FX thread.
     *
     * @return whether anything changed (the windows then take their files' languages again)
     */
    public static synchronized boolean installPlugins(List<PluginLanguages.Contribution> contributions) {
        List<PluginLanguages.Contribution> now =
                contributions.stream().filter(c -> !c.isEmpty()).toList();
        if (now.equals(plugins)) {
            return false;
        }
        plugins = now;
        apply();
        return true;
    }

    private static void apply() {
        PluginLanguages.Merged merged = PluginLanguages.merge(user.languages(), user.servers(), plugins);
        pluginProblems = merged.problems();
        UserLanguages.install(merged.languages());
        CustomServers.install(merged.servers());
        EditorBuffer.setUserServerLanguages(CustomServers.languages());
        GrammarRegistry.shared().userLanguagesChanged();
    }

    /** Why some of plugin {@code pluginId}'s languages or language servers could not be used (empty: none). */
    public static List<String> pluginProblems(String pluginId) {
        return pluginProblems.getOrDefault(pluginId, List.of());
    }

    /** Every plugin's problems, as {@link #pluginProblems(String)} gives them one by one. */
    static Map<String, List<String>> allPluginProblems() {
        return pluginProblems;
    }

    /**
     * What the enabled plugins of {@code manager} bring: each one {@link PluginManager#languageSources} lists, read
     * from its folder. I/O; off the FX thread.
     */
    public static List<PluginLanguages.Contribution> readPlugins(@Nullable PluginManager manager) {
        if (manager == null) {
            return List.of();
        }
        List<PluginLanguages.Contribution> out = new ArrayList<>();
        for (PluginDescriptor d : manager.languageSources()) {
            out.add(PluginLanguages.read(d, GrammarRegistry.shared()::isBundledScope));
        }
        return out;
    }

    /** Reads and installs the files before the first window opens a file. Blocking; a start-up step. */
    public static void loadAtStart(Path configDir) {
        Path servers = configDir.resolve(CustomServers.FILE_NAME);
        if (!Files.exists(configDir.resolve(UserLanguages.FILE_NAME))
                && !Files.isDirectory(configDir.resolve(UserLanguages.GRAMMAR_DIR))
                && !Files.exists(servers)) {
            return; // nothing configured: no registry touched at start
        }
        Loaded loaded = read(configDir);
        install(loaded);
        if (!loaded.problems().isEmpty()) {
            LOG.log(Level.WARNING, "Your languages and language servers: {0}", String.join("; ", loaded.problems()));
        }
    }

    /** Whether {@code file} is one {@link #read} reads: the two files, or a grammar in {@code grammars/}. */
    static boolean isUserLanguageFile(Path configDir, Path file) {
        if (file.getFileSystem() != FileSystems.getDefault() || configDir.getFileSystem() != file.getFileSystem()) {
            return false;
        }
        Path f = file.toAbsolutePath().normalize();
        Path dir = configDir.toAbsolutePath().normalize();
        return f.equals(dir.resolve(UserLanguages.FILE_NAME))
                || f.equals(dir.resolve(CustomServers.FILE_NAME))
                || (dir.resolve(UserLanguages.GRAMMAR_DIR).equals(f.getParent())
                        && f.getFileName().toString().endsWith(".json"));
    }

    /** {@code file}, written with {@code example} when there is none yet. */
    static Path ensure(Path file, String example) throws IOException {
        if (!Files.exists(file)) {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, example);
        }
        return file;
    }
}
