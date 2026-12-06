package com.editora.lsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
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
 * The user's own language servers, from the config folder's {@code language-servers.json}: any program that speaks
 * the Language Server Protocol over stdio, for the editor languages it names (Editora's own, such as {@code markdown},
 * or the user's from {@code languages.json}). Each says its command, its languages, the files that mark a project's
 * root, and what to send it: {@code initializationOptions} at start, and {@code settings}, the answer to its
 * {@code workspace/configuration} requests.
 *
 * <p>A language one of Editora's servers serves stays with that server: its command is changed in Settings → LSP. The
 * servers are one process-wide snapshot, {@link #install}ed at start and when the file changes, which
 * {@link LspServerRegistry} reads after its own. {@link #parse} is pure.
 */
public final class CustomServers {

    private CustomServers() {}

    /** The file in the config folder that lists them. */
    public static final String FILE_NAME = "language-servers.json";

    /** One server. */
    public record Server(
            String id,
            String name,
            List<String> command,
            Set<String> languages,
            List<String> rootMarkers,
            @Nullable Object initializationOptions,
            @Nullable Map<String, Object> settings,
            boolean enabled,
            @Nullable String plugin) {

        /** A server of the user's own ({@code language-servers.json}): no {@link #plugin}. */
        public Server(
                String id,
                String name,
                List<String> command,
                Set<String> languages,
                List<String> rootMarkers,
                @Nullable Object initializationOptions,
                @Nullable Map<String, Object> settings,
                boolean enabled) {
            this(id, name, command, languages, rootMarkers, initializationOptions, settings, enabled, null);
        }

        /**
         * This server as plugin {@code pluginName} brings it, run with {@code command} and serving {@code languages}
         * (its name shown in Doctor and Settings → LSP).
         */
        public Server fromPlugin(String pluginName, List<String> command, Set<String> languages) {
            return new Server(
                    id,
                    name,
                    List.copyOf(command),
                    Set.copyOf(languages),
                    rootMarkers,
                    initializationOptions,
                    settings,
                    enabled,
                    pluginName);
        }
    }

    /** What a file holds: its servers, and why each one it could not read was refused. */
    public record Parsed(List<Server> servers, List<String> problems) {}

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_.-]*");

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS, JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    private static final List<String> DEFAULT_ROOT_MARKERS = List.of(".git");

    private static volatile Map<String, Server> byId = Map.of();
    private static volatile Map<String, Server> byLanguage = Map.of();

    /** Installs {@code servers} as the process's own (replacing the previous set). */
    public static void install(List<Server> servers) {
        Map<String, Server> ids = new LinkedHashMap<>();
        Map<String, Server> languages = new LinkedHashMap<>();
        for (Server s : servers) {
            ids.put(s.id(), s);
            s.languages().forEach(l -> languages.putIfAbsent(l, s));
        }
        // Not Map.copyOf, which forgets the order: ids() is the file's order (Doctor, Settings, the detection loop)
        byId = Collections.unmodifiableMap(ids);
        byLanguage = Collections.unmodifiableMap(languages);
    }

    /** The user's server {@code id}, or null. */
    public static @Nullable Server byId(@Nullable String id) {
        return id == null ? null : byId.get(id);
    }

    /** The user's server for editor language {@code languageId}, or null. */
    public static @Nullable Server forLanguage(@Nullable String languageId) {
        return languageId == null ? null : byLanguage.get(languageId);
    }

    /** Every installed server's id, in file order. */
    public static List<String> ids() {
        return List.copyOf(byId.keySet());
    }

    /** Every editor language an installed server serves. */
    public static Set<String> languages() {
        return Set.copyOf(byLanguage.keySet());
    }

    /**
     * The answer for a {@code workspace/configuration} item of {@code section} from {@code settings}: the whole object
     * for no section, else the value its dotted path reaches ({@code zls}, {@code zls.enable_snippets}). Null when the
     * path reaches nothing. Pure.
     */
    public static @Nullable Object settingsAnswer(@Nullable Map<String, Object> settings, @Nullable String section) {
        if (settings == null) {
            return null;
        }
        if (section == null || section.isBlank()) {
            return settings;
        }
        Object at = settings;
        if (settings.containsKey(section)) {
            return settings.get(section); // a key with dots in it, as VS Code-style flat settings have
        }
        for (String part : section.split("\\.")) {
            if (!(at instanceof Map<?, ?> m) || !m.containsKey(part)) {
                return null;
            }
            at = m.get(part);
        }
        return at;
    }

    /**
     * The servers of {@code text} ({@code {"servers": [...]}} or a bare array). {@code builtInServerIds} and
     * {@code builtInLanguage} (which of Editora's servers serves a language, or null) are Editora's own, which a
     * server may not take.
     */
    public static Parsed parse(
            @Nullable String text, Set<String> builtInServerIds, Function<String, @Nullable String> builtInLanguage) {
        if (text == null || text.isBlank()) {
            return new Parsed(List.of(), List.of());
        }
        Object root;
        try {
            root = MAPPER.readValue(text, Object.class);
        } catch (JsonProcessingException e) {
            return new Parsed(List.of(), List.of(String.valueOf(e.getOriginalMessage())));
        }
        Object list = root instanceof Map<?, ?> m ? m.get("servers") : root;
        if (!(list instanceof List<?> entries)) {
            return new Parsed(List.of(), List.of("no \"servers\" list"));
        }
        return parseEntries(entries, builtInServerIds, builtInLanguage);
    }

    /**
     * The entries of a {@code "servers"} list, read as {@link #parse} reads them: the same schema whether it comes
     * from {@code language-servers.json} or a plugin's {@code plugin.json} ({@code "languageServers"}).
     */
    @SuppressWarnings("unchecked")
    public static Parsed parseEntries(
            List<?> entries, Set<String> builtInServerIds, Function<String, @Nullable String> builtInLanguage) {
        List<Server> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Set<String> claimed = new LinkedHashSet<>();
        for (Object e : entries) {
            if (!(e instanceof Map<?, ?> m)) {
                problems.add("a server that is not an object");
                continue;
            }
            if (!(m.get("id") instanceof String id) || !ID.matcher(id).matches()) {
                problems.add("a server without an \"id\" of lower-case letters, digits and _.-");
                continue;
            }
            if (builtInServerIds.contains(id)) {
                problems.add("\"" + id + "\": the id of one of Editora's own servers");
                continue;
            }
            if (!seen.add(id)) {
                problems.add("\"" + id + "\": named twice");
                continue;
            }
            if (!(m.get("command") instanceof List<?> command)
                    || command.isEmpty()
                    || !command.stream().allMatch(c -> c instanceof String s && !s.isEmpty())) {
                problems.add("\"" + id + "\": \"command\" is a list of strings, the program first");
                continue;
            }
            Set<String> languages = new LinkedHashSet<>();
            if (m.get("languages") instanceof List<?> l) {
                l.forEach(x -> {
                    if (x instanceof String s && !s.isBlank()) {
                        languages.add(s.strip());
                    }
                });
            }
            if (languages.isEmpty()) {
                problems.add("\"" + id + "\": \"languages\" names the editor languages it serves");
                continue;
            }
            String taken = null;
            for (String l : languages) {
                String owner = builtInLanguage.apply(l);
                if (owner != null) {
                    taken = "\"" + id + "\": \"" + l + "\" is served by Editora's " + owner
                            + " server; change its command in Settings → LSP";
                    break;
                }
                if (claimed.contains(l)) {
                    taken = "\"" + id + "\": \"" + l + "\" is served by a server above";
                    break;
                }
            }
            if (taken != null) {
                problems.add(taken);
                continue;
            }
            claimed.addAll(languages);
            List<String> markers = new ArrayList<>();
            if (m.get("rootMarkers") instanceof List<?> r) {
                r.forEach(x -> {
                    if (x instanceof String s && !s.isBlank()) {
                        markers.add(s);
                    }
                });
            }
            List<String> argv = command.stream().map(String::valueOf).toList();
            String name = m.get("name") instanceof String n && !n.isBlank() ? n : id;
            Map<String, Object> settings =
                    m.get("settings") instanceof Map<?, ?> s ? new LinkedHashMap<>((Map<String, Object>) s) : null;
            out.add(new Server(
                    id,
                    name,
                    argv,
                    Set.copyOf(languages),
                    markers.isEmpty() ? DEFAULT_ROOT_MARKERS : List.copyOf(markers),
                    m.get("initializationOptions"),
                    settings,
                    !Boolean.FALSE.equals(m.get("enabled"))));
        }
        return new Parsed(out, problems);
    }

    /** Reads {@code file} (none: no servers). I/O; off the FX thread. */
    public static Parsed load(Path file) {
        String text;
        try {
            text = Files.isRegularFile(file) ? Files.readString(file) : null;
        } catch (IOException e) {
            return new Parsed(List.of(), List.of(String.valueOf(e.getMessage())));
        }
        return parse(text, LspServerRegistry.builtInServerIds(), LspServerRegistry::builtInServerIdFor);
    }

    /** An example file, written when the user first opens theirs. */
    public static final String EXAMPLE = """
            {
              // Language servers of your own: any program that speaks the Language Server Protocol over stdio.
              // "languages" are editor language ids: one of Editora's (status bar → language) or yours, from languages.json.
              "servers": [
                // {
                //   "id": "zls",
                //   "name": "ZLS",
                //   "command": ["zls"],
                //   "languages": ["zig"],
                //   "rootMarkers": ["build.zig", ".git"],     // the nearest folder with one is the project root
                //   "initializationOptions": {},              // sent with initialize
                //   "settings": { "zls": {} }                 // the answers to workspace/configuration, by section
                // }
              ]
            }
            """;
}
