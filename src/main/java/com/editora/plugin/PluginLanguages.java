package com.editora.plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.editora.lsp.CustomServers;
import com.editora.lsp.LspServerRegistry;
import com.editora.text.LanguageRegistry;
import com.editora.text.UserLanguages;
import org.jspecify.annotations.Nullable;

/**
 * The languages and language servers a plugin brings in its {@code plugin.json} ({@link PluginManifest#languages},
 * {@link PluginManifest#languageServers}): the same schemas as the config folder's {@code languages.json} and
 * {@code language-servers.json}, read by the same parsers ({@link UserLanguages#parseEntries},
 * {@link CustomServers#parseEntries}).
 *
 * <p>What a plugin may not do: name a grammar or a server program outside its own folder ({@code ..}, an absolute
 * path, a link that leaves it), replace one of Editora's languages (a built-in id, a bundled grammar's scope, an
 * extension or file name Editora gives another language) or one of its servers. {@link #merge} puts the plugins'
 * languages beside the user's own: the user's entry for an id, an extension, a file name or a server wins over a
 * plugin's, and of two plugins the first by id wins, the other's entry being a problem on its row.
 *
 * <p>{@link #declaredLanguages} and {@link #declaredServers} read the manifest alone, with no disk: what the consent
 * dialog lists and its fingerprint ({@link PluginDescriptor#digest}) covers. {@link #read} reads the plugin's folder
 * (its grammars' headers, the links on the way to them); off the FX thread. {@link #merge} is pure.
 */
public final class PluginLanguages {

    private PluginLanguages() {}

    /** A language as the manifest declares it, before anything is checked: for the consent and its fingerprint. */
    public record DeclaredLanguage(
            String id, String name, String grammar, List<String> extensions, List<String> fileNames) {}

    /** A language server as the manifest declares it: for the consent and its fingerprint. */
    public record DeclaredServer(String id, String name, List<String> command, List<String> languages) {}

    /** The languages {@code m} declares, as written (an entry that is not an object, or has no id, left out). Pure. */
    public static List<DeclaredLanguage> declaredLanguages(PluginManifest m) {
        List<DeclaredLanguage> out = new ArrayList<>();
        if (m.languages instanceof List<?> entries) {
            for (Object e : entries) {
                if (e instanceof Map<?, ?> map && map.get("id") instanceof String id) {
                    out.add(new DeclaredLanguage(
                            id,
                            text(map.get("name"), id),
                            text(map.get("grammar"), ""),
                            texts(map.get("extensions")),
                            texts(map.get("fileNames"))));
                }
            }
        }
        return List.copyOf(out);
    }

    /** The language servers {@code m} declares, as written. Pure. */
    public static List<DeclaredServer> declaredServers(PluginManifest m) {
        List<DeclaredServer> out = new ArrayList<>();
        if (m.languageServers instanceof List<?> entries) {
            for (Object e : entries) {
                if (e instanceof Map<?, ?> map && map.get("id") instanceof String id) {
                    out.add(new DeclaredServer(
                            id, text(map.get("name"), id), texts(map.get("command")), texts(map.get("languages"))));
                }
            }
        }
        return List.copyOf(out);
    }

    private static String text(@Nullable Object value, String otherwise) {
        return value instanceof String s && !s.isBlank() ? s : otherwise;
    }

    private static List<String> texts(@Nullable Object value) {
        List<String> out = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s) {
                    out.add(s);
                }
            }
        }
        return List.copyOf(out);
    }

    // --- Reading a plugin's folder -----------------------------------------------------------------------------------

    /**
     * What one plugin brings, as read from its folder: its usable languages and servers (each marked with the
     * plugin's name) and why each entry that could not be used was refused.
     */
    public record Contribution(
            String pluginId,
            String pluginName,
            List<UserLanguages.Language> languages,
            List<CustomServers.Server> servers,
            List<String> problems) {

        public Contribution {
            languages = List.copyOf(languages);
            servers = List.copyOf(servers);
            problems = List.copyOf(problems);
        }

        /** Whether it brings anything, or has anything to say. */
        public boolean isEmpty() {
            return languages.isEmpty() && servers.isEmpty() && problems.isEmpty();
        }
    }

    /** Whether {@code m} names any language or language server (the lists, even empty or malformed, being there). */
    public static boolean declaresAny(PluginManifest m) {
        return m.languages != null || m.languageServers != null;
    }

    /**
     * Reads what plugin {@code d} brings. {@code bundledScope} says whether a scope is one of Editora's grammars. I/O
     * (the grammars' headers, the links on the way to them); off the FX thread. Never throws: a plugin whose entries
     * cannot be read brings nothing and says why.
     */
    public static Contribution read(PluginDescriptor d, Predicate<String> bundledScope) {
        return read(d.id(), d.displayName(), d.dir(), d.manifest(), bundledScope);
    }

    /** {@link #read(PluginDescriptor, Predicate)} for a plugin in {@code dir} with manifest {@code m}. */
    static Contribution read(
            String pluginId, String pluginName, Path dir, PluginManifest m, Predicate<String> bundledScope) {
        List<String> problems = new ArrayList<>();
        List<UserLanguages.Language> languages = new ArrayList<>();
        List<CustomServers.Server> servers = new ArrayList<>();
        try {
            readLanguages(pluginName, dir, m.languages, bundledScope, languages, problems);
            readServers(pluginName, dir, m.languageServers, servers, problems);
        } catch (RuntimeException e) {
            // One plugin's odd manifest never stops the others' languages, nor the plugin's other contributions.
            languages.clear();
            servers.clear();
            problems.add(String.valueOf(e));
        }
        return new Contribution(pluginId, pluginName, languages, servers, problems);
    }

    private static void readLanguages(
            String pluginName,
            Path dir,
            @Nullable Object raw,
            Predicate<String> bundledScope,
            List<UserLanguages.Language> out,
            List<String> problems) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof List<?> entries)) {
            problems.add("\"languages\" is not a list");
            return;
        }
        List<Object> inside = new ArrayList<>();
        for (Object e : entries) {
            if (e instanceof Map<?, ?> map && map.get("grammar") instanceof String g && !g.isBlank()) {
                String why = outside(dir, g);
                if (why != null) {
                    problems.add("\"" + map.get("id") + "\": its grammar " + g + " " + why);
                    continue;
                }
            }
            inside.add(e);
        }
        Set<String> builtIn = LanguageRegistry.builtInNames();
        UserLanguages.Parsed parsed = UserLanguages.parseEntries(inside, dir, builtIn, PluginLanguages::scopeOf);
        problems.addAll(parsed.problems());
        for (UserLanguages.Language l : parsed.languages()) {
            Path grammar = l.grammar();
            String scope = l.scopeName();
            if (grammar != null && !Files.isRegularFile(grammar)) {
                problems.add("\"" + l.id() + "\": no grammar file " + dir.relativize(grammar));
                continue;
            }
            if (scope != null && bundledScope.test(scope)) {
                problems.add("\"" + l.id() + "\": its grammar's scope " + scope + " is one of Editora's own grammars");
                continue;
            }
            // An extension or a file name Editora gives another of its languages stays that language's: a plugin
            // adds languages, it does not take Editora's files from them (yours, in languages.json, may).
            List<String> extensions = new ArrayList<>();
            for (String ext : l.extensions()) {
                String taken = LanguageRegistry.builtInLanguageFor("file." + ext);
                if (taken != null && !taken.equals(l.id())) {
                    problems.add("\"" + l.id() + "\": ." + ext + " files are Editora's " + taken);
                } else {
                    extensions.add(ext);
                }
            }
            List<String> fileNames = new ArrayList<>();
            for (String name : l.fileNames()) {
                String taken = LanguageRegistry.builtInLanguageFor(name);
                if (taken != null && !taken.equals(l.id())) {
                    problems.add("\"" + l.id() + "\": " + name + " is Editora's " + taken);
                } else {
                    fileNames.add(name);
                }
            }
            if (!l.hasGrammar() && extensions.isEmpty() && fileNames.isEmpty()) {
                continue; // an association left with nothing to add
            }
            out.add(l.withNames(extensions, fileNames).fromPlugin(pluginName));
        }
    }

    private static void readServers(
            String pluginName, Path dir, @Nullable Object raw, List<CustomServers.Server> out, List<String> problems) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof List<?> entries)) {
            problems.add("\"languageServers\" is not a list");
            return;
        }
        List<Object> resolved = new ArrayList<>();
        for (Object e : entries) {
            if (e instanceof Map<?, ?> map
                    && map.get("command") instanceof List<?> command
                    && !command.isEmpty()
                    && command.getFirst() instanceof String program
                    && isRelativePath(program)) {
                // A program the plugin ships ("bin/my-ls"): run from its folder, and only from inside it.
                String why = outside(dir, program);
                if (why != null) {
                    problems.add("\"" + map.get("id") + "\": its program " + program + " " + why);
                    continue;
                }
                Map<Object, Object> copy = new LinkedHashMap<>(map);
                List<Object> argv = new ArrayList<>(command);
                argv.set(0, dir.resolve(program).normalize().toString());
                copy.put("command", argv);
                resolved.add(copy);
                continue;
            }
            resolved.add(e);
        }
        CustomServers.Parsed parsed = CustomServers.parseEntries(
                resolved, LspServerRegistry.builtInServerIds(), LspServerRegistry::builtInServerIdFor);
        problems.addAll(parsed.problems());
        for (CustomServers.Server s : parsed.servers()) {
            out.add(s.fromPlugin(pluginName, s.command(), s.languages()));
        }
    }

    /** Whether {@code program} is a path relative to the plugin ({@code bin/ls}, {@code ./ls}), not a bare name. */
    static boolean isRelativePath(String program) {
        boolean hasSeparator = program.indexOf('/') >= 0 || program.indexOf('\\') >= 0;
        return hasSeparator && !isAbsolute(program);
    }

    private static boolean isAbsolute(String path) {
        if (path.startsWith("/") || path.startsWith("\\") || path.startsWith("~")) {
            return true;
        }
        if (path.length() >= 2 && path.charAt(1) == ':' && Character.isLetter(path.charAt(0))) {
            return true; // C:\ or C: on any platform
        }
        try {
            return Path.of(path).isAbsolute();
        } catch (InvalidPathException e) {
            return true; // not a path this platform reads: not one inside the folder either
        }
    }

    /**
     * Why {@code relative} is not a file inside plugin folder {@code dir}, or null when it is: an absolute path, a
     * {@code ..} part, or a symbolic link on the way that leads out of the folder. Reads the disk for the links.
     */
    static @Nullable String outside(Path dir, String relative) {
        if (isAbsolute(relative)) {
            return "is not a path inside the plugin's folder";
        }
        for (String part : relative.split("[/\\\\]")) {
            if (part.equals("..")) {
                return "is not a path inside the plugin's folder";
            }
        }
        Path base = dir.toAbsolutePath().normalize();
        Path file;
        try {
            file = base.resolve(relative).normalize();
        } catch (InvalidPathException e) {
            return "is not a path inside the plugin's folder";
        }
        if (!file.startsWith(base)) {
            return "is not a path inside the plugin's folder";
        }
        if (Files.exists(file)) {
            try {
                if (!file.toRealPath().startsWith(base.toRealPath())) {
                    return "is a link that leaves the plugin's folder";
                }
            } catch (IOException | RuntimeException e) {
                return "cannot be read";
            }
        }
        return null;
    }

    private static @Nullable String scopeOf(Path grammar) {
        try {
            if (!Files.isRegularFile(grammar)) {
                return null;
            }
            UserLanguages.GrammarHeader h = UserLanguages.header(Files.readString(grammar));
            return h == null ? null : h.scopeName();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    // --- Merging with the user's own --------------------------------------------------------------------------------

    /**
     * The languages and servers to install, and the problems of each plugin ({@code pluginId → problems}, only the
     * plugins that have some). {@code languages} lists the plugins' first and the user's after, so a name both map
     * is the user's in {@link UserLanguages#install}; {@code servers} lists the user's first.
     */
    public record Merged(
            List<UserLanguages.Language> languages,
            List<CustomServers.Server> servers,
            Map<String, List<String>> problems) {}

    /**
     * Puts the plugins' languages and servers beside the user's own. The user's entry wins: a language of theirs
     * with a grammar, an extension or file name they map, a server id or a language their server serves leave the
     * plugin's out, without a word (as their snippets win over a plugin's). Of two plugins the first by id wins a
     * language id, an extension, a file name, a server id or a server's language, and the other's entry is a problem
     * on its row. A grammar's scope is one language's: a plugin language whose scope the user's or an earlier
     * plugin's grammar has is left out, as a problem on its row. Pure.
     */
    public static Merged merge(
            List<UserLanguages.Language> userLanguages,
            List<CustomServers.Server> userServers,
            List<Contribution> plugins) {
        Set<String> userGrammarIds = new LinkedHashSet<>();
        Map<String, String> userScopes = new HashMap<>(); // scope → the user's language with that grammar
        Set<String> userExtensions = new LinkedHashSet<>();
        Set<String> userFileNames = new LinkedHashSet<>();
        for (UserLanguages.Language l : userLanguages) {
            if (l.hasGrammar()) {
                userGrammarIds.add(l.id());
                String scope = l.scopeName();
                if (scope != null) {
                    userScopes.putIfAbsent(scope, l.id());
                }
            }
            userExtensions.addAll(l.extensions());
            userFileNames.addAll(l.fileNames());
        }
        Set<String> userServerIds = new LinkedHashSet<>();
        Set<String> userServed = new LinkedHashSet<>();
        for (CustomServers.Server s : userServers) {
            userServerIds.add(s.id());
            userServed.addAll(s.languages());
        }

        List<Contribution> ordered = new ArrayList<>(plugins);
        ordered.sort(Comparator.comparing(Contribution::pluginId));
        Map<String, String> idOwner = new HashMap<>();
        Map<String, String> scopeOwner = new HashMap<>();
        Map<String, String> extensionOwner = new HashMap<>();
        Map<String, String> fileNameOwner = new HashMap<>();
        Map<String, String> serverOwner = new HashMap<>();
        Map<String, String> servedBy = new HashMap<>();
        List<UserLanguages.Language> languages = new ArrayList<>();
        List<CustomServers.Server> servers = new ArrayList<>(userServers);
        Map<String, List<String>> problemsByPlugin = new LinkedHashMap<>();
        for (Contribution c : ordered) {
            List<String> problems = new ArrayList<>(c.problems());
            String me = c.pluginName();
            for (UserLanguages.Language l : c.languages()) {
                if (l.hasGrammar()) {
                    if (userGrammarIds.contains(l.id())) {
                        continue; // yours, in languages.json or grammars/, is the one
                    }
                    String owner = idOwner.get(l.id());
                    if (owner != null) {
                        problems.add("\"" + l.id() + "\": the plugin " + owner + " brings this language");
                        continue;
                    }
                    // One grammar per scope: the highlighter finds a grammar by its scope, so a second one would
                    // highlight the first one's files, or be highlighted by them (EDIT-5).
                    String scope = l.scopeName();
                    String yours = scope == null ? null : userScopes.get(scope);
                    if (yours != null) {
                        problems.add("\"" + l.id() + "\": your language \"" + yours + "\" has the grammar " + scope);
                        continue;
                    }
                    String scopeTaken = scope == null ? null : scopeOwner.get(scope);
                    if (scopeTaken != null) {
                        problems.add("\"" + l.id() + "\": the plugin " + scopeTaken + " brings the grammar " + scope);
                        continue;
                    }
                }
                List<String> extensions = new ArrayList<>();
                for (String ext : l.extensions()) {
                    if (userExtensions.contains(ext)) {
                        continue;
                    }
                    String owner = extensionOwner.putIfAbsent(ext, me);
                    if (owner != null) {
                        problems.add("\"" + l.id() + "\": ." + ext + " files are the plugin " + owner + "'s");
                    } else {
                        extensions.add(ext);
                    }
                }
                List<String> fileNames = new ArrayList<>();
                for (String name : l.fileNames()) {
                    if (userFileNames.contains(name)) {
                        continue;
                    }
                    String owner = fileNameOwner.putIfAbsent(name, me);
                    if (owner != null) {
                        problems.add("\"" + l.id() + "\": " + name + " is the plugin " + owner + "'s");
                    } else {
                        fileNames.add(name);
                    }
                }
                if (l.hasGrammar()) {
                    idOwner.put(l.id(), me);
                    String scope = l.scopeName();
                    if (scope != null) {
                        scopeOwner.put(scope, me);
                    }
                } else if (extensions.isEmpty() && fileNames.isEmpty()) {
                    continue;
                }
                languages.add(l.withNames(extensions, fileNames));
            }
            for (CustomServers.Server s : c.servers()) {
                if (userServerIds.contains(s.id())) {
                    continue; // yours, in language-servers.json, is the one
                }
                String owner = serverOwner.get(s.id());
                if (owner != null) {
                    problems.add("\"" + s.id() + "\": the plugin " + owner + " brings a server of this id");
                    continue;
                }
                Set<String> serves = new LinkedHashSet<>();
                String taken = null;
                for (String language : s.languages().stream().sorted().toList()) {
                    if (userServed.contains(language)) {
                        continue; // your server for it is the one
                    }
                    String by = servedBy.get(language);
                    if (by != null) {
                        taken = "\"" + s.id() + "\": \"" + language + "\" is served by the plugin " + by + "'s server";
                        break;
                    }
                    serves.add(language);
                }
                if (taken != null) {
                    problems.add(taken);
                    continue;
                }
                if (serves.isEmpty()) {
                    continue;
                }
                serverOwner.put(s.id(), me);
                serves.forEach(language -> servedBy.put(language, me));
                servers.add(s.fromPlugin(me, s.command(), serves));
            }
            if (!problems.isEmpty()) {
                problemsByPlugin.put(c.pluginId(), List.copyOf(problems));
            }
        }
        languages.addAll(userLanguages); // after the plugins': a name both map is the user's
        return new Merged(List.copyOf(languages), List.copyOf(servers), Map.copyOf(problemsByPlugin));
    }
}
