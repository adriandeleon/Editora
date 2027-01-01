package com.editora.sync;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.editora.config.migration.ConfigSchema;
import com.editora.macro.Macro;
import com.editora.macro.MacroIds;
import com.editora.macro.MacroStore;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * {@code macros.json} as the sync repository holds it: the macros the user named, and not the recording each
 * computer keeps for "replay last" ({@link MacroStore#placeholder()}), which is this computer's own and may hold
 * whatever was typed last. {@link #local} puts that recording back into a file a sync writes. Pure.
 */
final class MacrosFile {

    /** The file's path, in the config directory and in the repository. */
    static final String PATH = "macros.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final ObjectWriter PRETTY =
            MAPPER.writer(new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n")));

    private MacrosFile() {}

    /** A newer Editora wrote the file. */
    static final class NewerFormatException extends IOException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * The named macros of {@code text}, by id, each as its JSON; in file order. Empty for null or blank text.
     *
     * @throws NewerFormatException when a newer Editora wrote the file
     * @throws IOException when it is not a macro store
     */
    static Map<String, String> entries(@Nullable String text) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        MacroStore store = read(text);
        for (Macro macro : store.macros) {
            if (!store.isPlaceholder(macro)) {
                out.put(macro.id(), MAPPER.writeValueAsString(macro));
            }
        }
        return out;
    }

    /** The repository's file for {@code entries}; null when there are none. */
    static @Nullable String text(Map<String, String> entries) throws IOException {
        if (entries.isEmpty()) {
            return null;
        }
        ObjectNode root = MAPPER.createObjectNode();
        root.put("schemaVersion", MacroStore.SCHEMA_VERSION);
        ArrayNode macros = root.putArray("macros");
        for (String macro : entries.values()) {
            macros.add(MAPPER.readTree(macro));
        }
        return PRETTY.writeValueAsString(root) + "\n";
    }

    /**
     * What this computer's file becomes when a sync writes {@code synced} (null: no named macro is left): those
     * macros and the last recording {@code current} holds. Null when there is neither.
     */
    static @Nullable String local(@Nullable String synced, @Nullable String current) throws IOException {
        Macro last;
        try {
            last = read(current).placeholder();
        } catch (IOException unreadable) {
            last = null; // nothing to keep: the sync has copied the file to its backups
        }
        if (last == null) {
            return synced;
        }
        MacroStore store = read(synced);
        store.lastId = MacroIds.unique(last.id(), store.ids());
        store.macros.add(last.withId(store.lastId));
        return PRETTY.writeValueAsString(store) + "\n";
    }

    /**
     * {@code theirs} with a macro that only happens to have the id of one of {@code mine} moved to an id of its own,
     * so both are kept. Ids come from names and from the one the last recording starts with, so two computers that
     * never synced can give different macros the same one: no earlier sync ({@code base}) knows it, and the names
     * differ.
     */
    static Map<String, String> apart(Map<String, String> base, Map<String, String> mine, Map<String, String> theirs)
            throws IOException {
        Set<String> taken = new HashSet<>(mine.keySet());
        taken.addAll(theirs.keySet());
        taken.addAll(base.keySet());
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : theirs.entrySet()) {
            String id = entry.getKey();
            String here = mine.get(id);
            if (here == null || base.containsKey(id) || label(id, here).equals(label(id, entry.getValue()))) {
                out.put(id, entry.getValue());
                continue;
            }
            String own = MacroIds.unique(id, taken);
            taken.add(own);
            out.put(
                    own,
                    MAPPER.writeValueAsString(
                            MAPPER.readValue(entry.getValue(), Macro.class).withId(own)));
        }
        return out;
    }

    /** How a macro is named in a sync report; {@code entry} is one of {@link #entries}' values. */
    static String label(String id, @Nullable String entry) {
        try {
            String name = entry == null
                    ? ""
                    : MAPPER.readTree(entry).path("name").asText().strip();
            return name.isEmpty() ? id : name;
        } catch (IOException e) {
            return id;
        }
    }

    private static MacroStore read(@Nullable String text) throws IOException {
        if (text == null || text.isBlank()) {
            return new MacroStore();
        }
        JsonNode tree = MAPPER.readTree(text);
        if (tree == null || !tree.isObject() || !(tree.path("macros") instanceof ArrayNode)) {
            throw new IOException("not a macro store");
        }
        int version = tree.path("schemaVersion").asInt(ConfigSchema.MACROS.assumedLegacyVersion());
        if (version > MacroStore.SCHEMA_VERSION) {
            throw new NewerFormatException();
        }
        for (; version < MacroStore.SCHEMA_VERSION; version++) {
            tree = Objects.requireNonNull(ConfigSchema.MACROS.step(version), "macro schema step")
                    .apply(tree);
        }
        MacroStore store = MAPPER.treeToValue(tree, MacroStore.class);
        store.schemaVersion = MacroStore.SCHEMA_VERSION;
        store.sanitize();
        return store;
    }
}
