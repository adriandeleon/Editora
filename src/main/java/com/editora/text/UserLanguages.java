package com.editora.text;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.jspecify.annotations.Nullable;

/**
 * The user's own languages: TextMate grammars in the config folder's {@code grammars/} and the entries of its
 * {@code languages.json}. A grammar dropped into {@code grammars/} is a language by itself, named and given its file
 * types by the grammar's own {@code name}, {@code scopeName} and {@code fileTypes}; an entry in {@code languages.json}
 * names its grammar, extensions, file names, comment tokens and indentation, and wins over a dropped grammar of the same
 * id. An entry whose id is one of Editora's own languages and that names no grammar only adds extensions or file names to
 * that language ({@code "groovy"} for {@code Jenkinsfile}).
 *
 * <p>The tables {@link LanguageRegistry} and the grammar registry read hold one process-wide snapshot,
 * {@link #install}ed at start and again when the file changes; a file name the user maps wins over Editora's own
 * mapping, as VS Code's {@code files.associations} does. {@link #parse} and {@link #fromGrammar} are pure;
 * {@link #load} reads the files.
 */
public final class UserLanguages {

    private UserLanguages() {}

    /** The file in the config folder that lists the user's languages. */
    public static final String FILE_NAME = "languages.json";

    /** The config folder's directory of grammars. */
    public static final String GRAMMAR_DIR = "grammars";

    /** How a language indents on Enter and what it folds. */
    public enum Indentation {
        /** Indents after an open brace and folds on matched braces, as C does. */
        BRACES,
        /** Keeps the line's indentation and folds by it, as for Python or Haskell. */
        INDENT,
        /** Keeps the line's indentation and folds nothing. */
        NONE
    }

    /**
     * One language. {@code grammar} null: an association, which only adds {@code extensions} and {@code fileNames} to
     * the language {@code id} (one of Editora's own, or another user language).
     */
    public record Language(
            String id,
            String name,
            @Nullable Path grammar,
            @Nullable String scopeName,
            List<String> extensions,
            List<String> fileNames,
            @Nullable String lineComment,
            @Nullable String blockStart,
            @Nullable String blockEnd,
            Indentation indentation,
            @Nullable String plugin) {

        /** A language of the user's own ({@code languages.json} or {@code grammars/}): no {@link #plugin}. */
        public Language(
                String id,
                String name,
                @Nullable Path grammar,
                @Nullable String scopeName,
                List<String> extensions,
                List<String> fileNames,
                @Nullable String lineComment,
                @Nullable String blockStart,
                @Nullable String blockEnd,
                Indentation indentation) {
            this(
                    id,
                    name,
                    grammar,
                    scopeName,
                    extensions,
                    fileNames,
                    lineComment,
                    blockStart,
                    blockEnd,
                    indentation,
                    null);
        }

        /** Whether this entry brings a grammar of its own rather than only adding file names to a language. */
        public boolean hasGrammar() {
            return grammar != null && scopeName != null;
        }

        /** This language as plugin {@code pluginName} brings it (its name shown wherever the language is listed). */
        public Language fromPlugin(String pluginName) {
            return new Language(
                    id,
                    name,
                    grammar,
                    scopeName,
                    extensions,
                    fileNames,
                    lineComment,
                    blockStart,
                    blockEnd,
                    indentation,
                    pluginName);
        }

        /** This entry with only {@code extensions} and {@code fileNames} (the rest taken by another source). */
        public Language withNames(List<String> extensions, List<String> fileNames) {
            return new Language(
                    id,
                    name,
                    grammar,
                    scopeName,
                    List.copyOf(extensions),
                    List.copyOf(fileNames),
                    lineComment,
                    blockStart,
                    blockEnd,
                    indentation,
                    plugin);
        }
    }

    /** What the files hold: the languages, and why each one that could not be read was refused. */
    public record Parsed(List<Language> languages, List<String> problems) {}

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_+#.-]*");

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS, JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    /** The installed languages, looked up by id, extension and exact file name. */
    private record Snapshot(
            List<Language> all,
            Map<String, Language> byId,
            Map<String, String> byExtension,
            Map<String, String> byFileName) {}

    private static volatile Snapshot current = snapshot(List.of());

    /** Installs {@code languages} as the process's user languages (replacing the previous set). */
    public static void install(List<Language> languages) {
        current = snapshot(languages);
    }

    private static Snapshot snapshot(List<Language> languages) {
        Map<String, Language> byId = new LinkedHashMap<>();
        Map<String, String> byExtension = new HashMap<>();
        Map<String, String> byFileName = new HashMap<>();
        for (Language l : languages) {
            if (l.hasGrammar()) {
                byId.put(l.id(), l);
            }
            l.extensions().forEach(e -> byExtension.put(e, l.id()));
            l.fileNames().forEach(n -> byFileName.put(n, l.id()));
        }
        // byId keeps the list's order: of two grammars with one scope, the first is the one (Map.copyOf's order is
        // unspecified, so which one highlighted changed from run to run: EDIT-5).
        return new Snapshot(
                List.copyOf(languages),
                Collections.unmodifiableMap(byId),
                Map.copyOf(byExtension),
                Map.copyOf(byFileName));
    }

    /** Every installed entry, associations included, in file order. */
    public static List<Language> all() {
        return current.all();
    }

    /** The installed languages that bring a grammar of their own. */
    public static Collection<Language> withGrammars() {
        return current.byId().values();
    }

    /** The user language {@code id} that brings a grammar, or null (an association or one of Editora's own). */
    public static @Nullable Language byId(@Nullable String id) {
        return id == null ? null : current.byId().get(id);
    }

    /**
     * The language id the user maps {@code baseName} to, by its exact name and then its extension (lower case), or
     * null when the user maps it to nothing. Pure over the installed snapshot.
     */
    public static @Nullable String languageFor(@Nullable String baseName) {
        if (baseName == null || baseName.isEmpty()) {
            return null;
        }
        Snapshot s = current;
        if (s.all().isEmpty()) {
            return null; // the common case: nothing configured, so no lookups on the open-file path
        }
        String byName = s.byFileName().get(baseName);
        if (byName != null) {
            return byName;
        }
        int dot = baseName.lastIndexOf('.');
        if (dot < 0 || dot == baseName.length() - 1) {
            return null;
        }
        return s.byExtension().get(baseName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    // --- Reading ---------------------------------------------------------------------------------------------------

    /**
     * The entries of a {@code languages.json} ({@code {"languages": [...]}} or a bare array), a grammar path resolved
     * against {@code configDir}. {@code builtIn}: Editora's own language ids, which an entry may extend but not
     * replace. {@code scopes} gives a grammar file's {@code scopeName} when the entry names none (null: unreadable).
     */
    public static Parsed parse(
            @Nullable String text, Path configDir, Set<String> builtIn, Function<Path, @Nullable String> scopes) {
        if (text == null || text.isBlank()) {
            return new Parsed(List.of(), List.of());
        }
        Object root;
        try {
            root = MAPPER.readValue(text, Object.class);
        } catch (JsonProcessingException e) {
            return new Parsed(List.of(), List.of(FILE_NAME + ": " + e.getOriginalMessage()));
        }
        Object list = root instanceof Map<?, ?> m ? m.get("languages") : root;
        if (!(list instanceof List<?> entries)) {
            return new Parsed(List.of(), List.of(FILE_NAME + ": no \"languages\" list"));
        }
        return parseEntries(entries, configDir, builtIn, scopes);
    }

    /**
     * The entries of a {@code "languages"} list, read as {@link #parse} reads them: the same schema whether it comes
     * from {@code languages.json} or a plugin's {@code plugin.json}. A grammar path resolves against {@code baseDir}.
     */
    public static Parsed parseEntries(
            List<?> entries, Path baseDir, Set<String> builtIn, Function<Path, @Nullable String> scopes) {
        List<Language> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Object e : entries) {
            if (!(e instanceof Map<?, ?> m)) {
                problems.add("a language that is not an object");
                continue;
            }
            if (!(m.get("id") instanceof String id) || !ID.matcher(id).matches()) {
                problems.add("a language without an \"id\" of lower-case letters, digits and _+#.-");
                continue;
            }
            if (!seen.add(id)) {
                problems.add("\"" + id + "\": listed twice");
                continue;
            }
            List<String> extensions = strings(m.get("extensions"), true);
            List<String> fileNames = strings(m.get("fileNames"), false);
            String grammarName = m.get("grammar") instanceof String g && !g.isBlank() ? g : null;
            if (grammarName == null) {
                if (extensions.isEmpty() && fileNames.isEmpty()) {
                    problems.add("\"" + id + "\": neither a \"grammar\" nor \"extensions\" or \"fileNames\"");
                    continue;
                }
                // An association: these names open as language id, whoever brings its grammar.
                out.add(new Language(id, id, null, null, extensions, fileNames, null, null, null, Indentation.BRACES));
                continue;
            }
            if (builtIn.contains(id)) {
                problems.add("\"" + id + "\": one of Editora's own languages; give yours another id");
                continue;
            }
            Path grammar = baseDir.resolve(grammarName).normalize();
            String scope = m.get("scopeName") instanceof String s && !s.isBlank() ? s : scopes.apply(grammar);
            if (scope == null) {
                problems.add("\"" + id + "\": cannot read a \"scopeName\" from " + grammarName);
                continue;
            }
            String name = m.get("name") instanceof String n && !n.isBlank() ? n : id;
            String line = m.get("lineComment") instanceof String lc && !lc.isBlank() ? lc : null;
            String blockStart = null;
            String blockEnd = null;
            if (m.get("blockComment") instanceof List<?> b && b.size() == 2) {
                blockStart = String.valueOf(b.get(0));
                blockEnd = String.valueOf(b.get(1));
            }
            Indentation indentation = indentation(m.get("indentation"));
            if (indentation == null) {
                problems.add("\"" + id + "\": \"indentation\" is braces, indent or none");
                continue;
            }
            out.add(new Language(
                    id, name, grammar, scope, extensions, fileNames, line, blockStart, blockEnd, indentation));
        }
        return new Parsed(out, problems);
    }

    private static @Nullable Indentation indentation(@Nullable Object value) {
        if (value == null) {
            return Indentation.BRACES;
        }
        return switch (String.valueOf(value).toLowerCase(Locale.ROOT)) {
            case "braces" -> Indentation.BRACES;
            case "indent" -> Indentation.INDENT;
            case "none" -> Indentation.NONE;
            default -> null;
        };
    }

    private static List<String> strings(@Nullable Object value, boolean extensions) {
        List<String> out = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s && !s.isBlank()) {
                    String v = s.strip();
                    if (extensions) {
                        v = (v.startsWith(".") ? v.substring(1) : v).toLowerCase(Locale.ROOT);
                    }
                    if (!v.isEmpty() && !out.contains(v)) {
                        out.add(v);
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** What a {@code .tmLanguage.json} declares: its {@code scopeName}, {@code name} and {@code fileTypes}. */
    public record GrammarHeader(String scopeName, @Nullable String name, List<String> fileTypes) {}

    /** The header of grammar {@code text}, or null when it is not a JSON grammar with a {@code scopeName}. Pure. */
    public static @Nullable GrammarHeader header(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            Object root = MAPPER.readValue(text, Object.class);
            if (root instanceof Map<?, ?> m && m.get("scopeName") instanceof String scope && !scope.isBlank()) {
                String name = m.get("name") instanceof String n && !n.isBlank() ? n : null;
                return new GrammarHeader(scope, name, strings(m.get("fileTypes"), false)); // a name keeps its case
            }
        } catch (JsonProcessingException e) {
            // not a JSON grammar
        }
        return null;
    }

    /**
     * The language a grammar dropped into {@code grammars/} makes by itself, from its {@code header}: its id the last
     * part of its scope ({@code source.zig} → {@code zig}), its name the grammar's, its extensions its
     * {@code fileTypes}. Null when that id is not usable or is one of Editora's own. Pure.
     */
    public static @Nullable Language fromGrammar(Path grammar, GrammarHeader header, Set<String> builtIn) {
        String scope = header.scopeName();
        String id = scope.substring(scope.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!ID.matcher(id).matches()
                || builtIn.contains(id)
                || header.fileTypes().isEmpty()) {
            return null;
        }
        List<String> extensions = new ArrayList<>();
        List<String> fileNames = new ArrayList<>();
        for (String type : header.fileTypes()) {
            // fileTypes lists bare extensions ("zig", ".zig") and, for a few grammars, whole names ("build.zig.zon")
            String t = type.startsWith(".") ? type.substring(1) : type;
            if (t.contains(".")) {
                fileNames.add(t);
            } else if (!t.isEmpty()) {
                extensions.add(t.toLowerCase(Locale.ROOT));
            }
        }
        return new Language(
                id,
                header.name() == null ? id : header.name(),
                grammar,
                scope,
                List.copyOf(extensions),
                List.copyOf(fileNames),
                null,
                null,
                null,
                Indentation.BRACES);
    }

    /**
     * Reads {@code configDir}'s {@code languages.json} and the JSON grammars in its {@code grammars/}: the entries of
     * the file, then a language for each grammar no entry names. I/O; off the FX thread.
     */
    public static Parsed load(Path configDir, Set<String> builtIn) {
        Path dir = configDir.resolve(GRAMMAR_DIR);
        Map<Path, GrammarHeader> headers = new LinkedHashMap<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.json")) {
                for (Path f : files) {
                    GrammarHeader h = header(readOrNull(f));
                    if (h != null) {
                        headers.put(f.normalize(), h);
                    }
                }
            } catch (IOException e) {
                // no grammars to add
            }
        }
        Path file = configDir.resolve(FILE_NAME);
        Parsed listed = parse(readOrNull(file), configDir, builtIn, p -> {
            GrammarHeader h = headers.containsKey(p) ? headers.get(p) : header(readOrNull(p));
            return h == null ? null : h.scopeName();
        });
        List<Language> out = new ArrayList<>(listed.languages());
        List<String> problems = new ArrayList<>(listed.problems());
        Set<String> ids = new LinkedHashSet<>();
        Set<Path> named = new LinkedHashSet<>();
        for (Language l : out) {
            ids.add(l.id());
            if (l.grammar() != null) {
                named.add(l.grammar());
                if (!Files.isRegularFile(l.grammar())) {
                    problems.add("\"" + l.id() + "\": no grammar file " + l.grammar());
                }
            }
        }
        headers.forEach((path, header) -> {
            if (named.contains(path)) {
                return;
            }
            Language l = fromGrammar(path, header, builtIn);
            if (l != null && ids.add(l.id())) {
                out.add(l);
            }
        });
        return new Parsed(out, problems);
    }

    private static @Nullable String readOrNull(Path p) {
        try {
            return Files.isRegularFile(p) ? Files.readString(p) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** An example file, written when the user first opens theirs. */
    public static final String EXAMPLE = """
            {
              // Languages of your own. Put a TextMate grammar (.tmLanguage.json) in the grammars folder beside this file;
              // one whose "fileTypes" name its extensions needs no entry here at all.
              "languages": [
                // {
                //   "id": "zig",                              // lower case; the id a language server names in language-servers.json
                //   "name": "Zig",
                //   "grammar": "grammars/zig.tmLanguage.json",
                //   "extensions": ["zig", "zon"],
                //   "fileNames": [],
                //   "lineComment": "//",
                //   "blockComment": ["/*", "*/"],
                //   "indentation": "braces"                   // or "indent" (folds by indentation), or "none"
                // },
                // Only extensions or file names, no grammar: they open as one of Editora's languages.
                // { "id": "groovy", "fileNames": ["Jenkinsfile"] }
              ]
            }
            """;
}
