package com.editora.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.config.migration.ConfigSchema;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Three-way merge of a config store's JSON tree: what this process last knew ({@code base}), what it holds
 * now ({@code mine}) and what another writer has put on disk since ({@code theirs}). Pure.
 *
 * <p>The result is {@code theirs} with this process's own changes applied, so a store is never rewritten with
 * data this process did not itself change:
 *
 * <ul>
 *   <li>a value this process left alone keeps whatever the other writer made of it (including "removed");
 *   <li>a value only this process changed takes this process's value;
 *   <li>objects changed on both sides are merged key by key;
 *   <li>arrays changed on both sides are merged entry by entry when the store says how its entries are told
 *       apart ({@link Keys}); an entry the other writer added or edited survives, an entry this process added,
 *       edited or removed is applied;
 *   <li>anything else changed on both sides (a scalar, an array with no entry identity) is a real conflict
 *       and takes this process's value, the one the user just set here.
 * </ul>
 */
public final class StoreMerge {

    private StoreMerge() {}

    /** How the entries of the array at a given path are identified, or that the array is one opaque value. */
    @FunctionalInterface
    public interface Keys {
        /**
         * The fields that identify an entry of the array at {@code path} (object keys from the root; an empty
         * list means "the entry's own value", for arrays of strings), or {@code null} when the array has no
         * entry identity and is merged as a whole.
         */
        @Nullable
        List<String> entryKey(List<String> path);

        /**
         * Whether two entries of the array at {@code path} may share an identity and still be two entries (they
         * are then told apart by their order among the entries with that identity) instead of making the array
         * one value.
         */
        default boolean repeatsAllowed(List<String> path) {
            return false;
        }

        /** Every array is one opaque value. */
        Keys NONE = path -> null;
    }

    /** The entry identities of {@code schema}'s arrays; {@link Keys#NONE} for a store with none. */
    public static Keys keysFor(ConfigSchema schema) {
        if (schema == null) {
            return Keys.NONE;
        }
        return switch (schema) {
            case PROJECTS ->
                path -> path.equals(List.of("projects"))
                        ? List.of("id")
                        : path.equals(List.of("openProjectIds")) ? List.of() : null;
            case BOOKMARKS -> path -> bucketed(path) ? List.of("line") : null;
            case BREAKPOINTS ->
                path -> bucketed(path)
                        ? List.of("line")
                        : path.size() == 2 && "memberBreakpoints".equals(path.get(0))
                                ? List.of("kind", "className", "member")
                                : path.size() == 3 && "pins".equals(path.get(0)) ? List.of("line") : null;
            case NOTES -> path -> bucketed(path) ? List.of("id") : null;
            // Two revisions of one file can share all three (a label put twice in the same millisecond, a Save As copy
            // merged into a history that had the row under another label): repeats are told apart by their order
            // rather than making the file's list one value, which dropped the other writer's revisions of it.
            case HISTORY ->
                new Keys() {
                    @Override
                    public @Nullable List<String> entryKey(List<String> path) {
                        return bucketed(path) ? List.of("timestamp", "sha256", "reason") : null;
                    }

                    @Override
                    public boolean repeatsAllowed(List<String> path) {
                        return bucketed(path);
                    }
                };
            // A repository's threads, and each thread's comments, by id: two processes (or a teammate's pull of a
            // project's .editora/reviews.json) adding to one repository both keep what they added.
            case REVIEWS ->
                path -> path.size() == 2 && "byRepo".equals(path.get(0))
                                || path.size() == 3
                                        && "prDrafts".equals(path.get(0))
                                        && ("drafts".equals(path.get(2)) || "earlier".equals(path.get(2)))
                        ? List.of("id")
                        : path.size() == 4
                                        && "byRepo".equals(path.get(0))
                                        && "[]".equals(path.get(2))
                                        && "comments".equals(path.get(3))
                                ? List.of("id")
                                : null;
            case CONNECTIONS -> path -> path.equals(List.of("connections")) ? List.of("host", "port", "user") : null;
            case MACROS -> path -> path.equals(List.of("macros")) ? List.of("id") : null;
            case ABBREVIATIONS -> path -> path.equals(List.of("abbreviations")) ? List.of("abbreviation") : null;
            case RECENT -> path -> path.equals(List.of("files")) ? List.of() : null;
            case SEARCH_HISTORY -> path -> path.equals(List.of("queries")) ? List.of() : null;
            case AGENT_SESSIONS -> path -> path.equals(List.of("sessions")) ? List.of("sessionId") : null;
            // the entries of one Run All share their time: their position tells them apart
            case HTTP_HISTORY ->
                path -> path.equals(List.of("responses")) ? List.of("at", "requestIndex", "url") : null;
            default -> Keys.NONE;
        };
    }

    /** {@code byProject / <project key> / <file path>}: the per-file list of a bucketed store. */
    private static boolean bucketed(List<String> path) {
        return path.size() == 3 && "byProject".equals(path.get(0));
    }

    /** Merges three trees; any of them may be {@code null} (absent). Returns {@code null} for "absent". */
    public static @Nullable JsonNode merge(
            @Nullable JsonNode base, @Nullable JsonNode mine, @Nullable JsonNode theirs, Keys keys) {
        return merge(base, mine, theirs, keys == null ? Keys.NONE : keys, new ArrayList<>());
    }

    private static @Nullable JsonNode merge(
            @Nullable JsonNode base, @Nullable JsonNode mine, @Nullable JsonNode theirs, Keys keys, List<String> path) {
        if (same(mine, base)) {
            return theirs; // this process did not touch it
        }
        if (same(theirs, base) || same(theirs, mine)) {
            return mine; // only this process changed it, or both made the same change
        }
        if (mine != null && theirs != null) {
            if (mine.isObject() && theirs.isObject()) {
                return mergeObjects(base != null && base.isObject() ? base : null, mine, theirs, keys, path);
            }
            if (mine.isArray() && theirs.isArray()) {
                List<String> entryKey = keys.entryKey(List.copyOf(path));
                if (entryKey != null) {
                    JsonNode merged = mergeArrays(
                            base != null && base.isArray() ? base : null, mine, theirs, entryKey, keys, path);
                    if (merged != null) {
                        return merged;
                    }
                }
            }
        }
        if (mine == null && theirs != null) {
            JsonNode additions = theirAdditions(base, theirs, keys, path);
            if (additions != null) {
                return additions;
            }
        }
        return mine; // a real conflict: the value set here wins (for a removal here, that is "absent")
    }

    /**
     * What survives of {@code theirs} when this process removed the value while the other writer changed it: the
     * entries the other writer <em>added</em> to an array whose entries can be told apart (and, within an object,
     * to such arrays below it). Everything this process had and removed stays removed. Without this, renaming or
     * purging a file here deleted every revision another process had recorded for it since — from the index and
     * then, unprotected, from the disk. {@code null} when nothing is left.
     */
    private static @Nullable JsonNode theirAdditions(
            @Nullable JsonNode base, JsonNode theirs, Keys keys, List<String> path) {
        if (theirs.isArray() && (base == null || base.isArray())) {
            List<String> entryKey = keys.entryKey(List.copyOf(path));
            if (entryKey == null) {
                return null;
            }
            JsonNode kept = mergeArrays(base, JsonNodeFactory.instance.arrayNode(), theirs, entryKey, keys, path);
            return kept == null || kept.isEmpty() ? null : kept;
        }
        if (theirs.isObject() && (base == null || base.isObject())) {
            JsonNode kept = mergeObjects(base, JsonNodeFactory.instance.objectNode(), theirs, keys, path);
            return kept.isEmpty() ? null : kept;
        }
        return null;
    }

    private static JsonNode mergeObjects(
            @Nullable JsonNode base, JsonNode mine, JsonNode theirs, Keys keys, List<String> path) {
        ObjectNode out = JsonNodeFactory.instance.objectNode();
        Set<String> names = new LinkedHashSet<>();
        mine.fieldNames().forEachRemaining(names::add);
        theirs.fieldNames().forEachRemaining(names::add);
        for (String name : names) {
            path.add(name);
            JsonNode merged = merge(base == null ? null : base.get(name), mine.get(name), theirs.get(name), keys, path);
            path.remove(path.size() - 1);
            if (merged != null) {
                out.set(name, merged);
            }
        }
        return out;
    }

    /**
     * Entry-wise merge, or {@code null} when the entries cannot be told apart (a missing key field, or two
     * entries with the same key) and the array must be treated as one value.
     */
    private static @Nullable JsonNode mergeArrays(
            @Nullable JsonNode base,
            JsonNode mine,
            JsonNode theirs,
            List<String> entryKey,
            Keys keys,
            List<String> path) {
        boolean repeats = keys.repeatsAllowed(List.copyOf(path));
        Map<JsonNode, JsonNode> baseByKey = index(base, entryKey, repeats);
        Map<JsonNode, JsonNode> mineByKey = index(mine, entryKey, repeats);
        Map<JsonNode, JsonNode> theirsByKey = index(theirs, entryKey, repeats);
        if (baseByKey == null || mineByKey == null || theirsByKey == null) {
            return null;
        }
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        path.add("[]");
        // This process's entries first, in its order; then what only the other writer has.
        for (Map.Entry<JsonNode, JsonNode> entry : mineByKey.entrySet()) {
            JsonNode merged =
                    merge(baseByKey.get(entry.getKey()), entry.getValue(), theirsByKey.get(entry.getKey()), keys, path);
            if (merged != null) {
                out.add(merged);
            }
        }
        for (Map.Entry<JsonNode, JsonNode> entry : theirsByKey.entrySet()) {
            if (mineByKey.containsKey(entry.getKey())) {
                continue;
            }
            JsonNode merged = merge(baseByKey.get(entry.getKey()), null, entry.getValue(), keys, path);
            if (merged != null) {
                out.add(merged);
            }
        }
        path.remove(path.size() - 1);
        return out;
    }

    /**
     * {@code array}'s entries by identity in order, or {@code null} when identities are missing or repeat. With
     * {@code repeats}, an identity seen before is told apart by how many times it was (the second entry with it is
     * {@code [identity, 2]}).
     */
    private static @Nullable Map<JsonNode, JsonNode> index(
            @Nullable JsonNode array, List<String> entryKey, boolean repeats) {
        Map<JsonNode, JsonNode> byKey = new LinkedHashMap<>();
        if (array == null) {
            return byKey;
        }
        Map<JsonNode, Integer> seen = new HashMap<>();
        for (JsonNode entry : array) {
            JsonNode key = keyOf(entry, entryKey);
            if (key == null) {
                return null;
            }
            int occurrence = seen.merge(key, 1, Integer::sum);
            JsonNode identity = key;
            if (occurrence > 1) {
                if (!repeats) {
                    return null;
                }
                identity = JsonNodeFactory.instance.arrayNode().add(key).add(occurrence);
            }
            byKey.put(identity, entry);
        }
        return byKey;
    }

    private static @Nullable JsonNode keyOf(JsonNode entry, List<String> entryKey) {
        if (entryKey.isEmpty()) {
            return entry.isValueNode() && !entry.isNull() ? entry : null;
        }
        if (!entry.isObject()) {
            return null;
        }
        ArrayNode key = JsonNodeFactory.instance.arrayNode();
        for (String field : entryKey) {
            JsonNode value = entry.get(field);
            if (value == null || value.isNull() || value.isContainerNode()) {
                return null;
            }
            key.add(value);
        }
        return key;
    }

    private static boolean same(@Nullable JsonNode a, @Nullable JsonNode b) {
        return a == null ? b == null : a.equals(b);
    }
}
