package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.editor.EditorBuffer;
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.lsp.CustomServers;
import com.editora.text.LanguageRegistry;
import com.editora.text.UserLanguages;

/**
 * The user's own languages and language servers, from the config folder's {@code languages.json}, its
 * {@code grammars/} and {@code language-servers.json}: read at start ({@link #loadAtStart}) and again when one of them
 * is saved in an editor tab ({@link WindowManager#userLanguageFileSaved}), and installed where the registries read them.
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

    /**
     * Installs {@code loaded} where the language, grammar and server registries read it, and makes the grammars load
     * again. Off the FX thread: the grammar registry waits for a load in progress.
     */
    static void install(Loaded loaded) {
        UserLanguages.install(loaded.languages());
        CustomServers.install(loaded.servers());
        EditorBuffer.setUserServerLanguages(CustomServers.languages());
        GrammarRegistry.shared().userLanguagesChanged();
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
