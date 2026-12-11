package com.editora.session;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The JSON form of {@code sessions/index.json}, read field by field with Jackson's tree model rather than by
 * reflection: a record with one bad value is skipped, not the whole index, and fields a newer build added are
 * ignored. Absent optional fields are left out when writing.
 *
 * <pre>{@code
 * { "schemaVersion": 2, "legacyImported": true, "sessions": [ { "id": "…", "agentId": "claude", … } ] }
 * }</pre>
 *
 * <p>Schema 2 added a side session's link to its parent: {@code parentId}, {@code startedBy} ({@code AGENT}; absent
 * for the user) and {@code notesSeenAt}. A schema-1 index has none of them, so every chat in it reads as top-level.
 */
final class SessionCatalogJson {

    /** What an index file held. */
    record Parsed(int schemaVersion, boolean legacyImported, List<SessionRecord> records, int skipped) {}

    private SessionCatalogJson() {}

    static ObjectNode write(int schemaVersion, boolean legacyImported, List<SessionRecord> records) {
        ObjectNode root = JsonNodeFactory.instance.objectNode();
        root.put("schemaVersion", schemaVersion);
        root.put("legacyImported", legacyImported);
        ArrayNode sessions = root.putArray("sessions");
        for (SessionRecord r : records) {
            sessions.add(writeRecord(r));
        }
        return root;
    }

    static ObjectNode writeRecord(SessionRecord r) {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        o.put("id", r.id());
        o.put("agentId", r.agentId());
        putIfPresent(o, "acpSessionId", r.acpSessionId());
        o.put("projectFolder", r.projectFolder());
        putIfPresent(o, "worktreeFolder", r.worktreeFolder());
        putIfPresent(o, "branch", r.branch());
        putIfPresent(o, "baseBranch", r.baseBranch());
        o.put("title", r.title());
        o.put("status", r.status().name());
        putIfPresent(o, "model", r.model());
        putIfPresent(o, "mode", r.mode());
        o.put("pinned", r.pinned());
        o.put("archived", r.archived());
        o.put("unread", r.unread());
        o.put("createdAt", r.createdAt());
        o.put("updatedAt", r.updatedAt());
        putIfPresent(o, "lastRecap", r.lastRecap());
        if (r.prNumber() > 0) {
            o.put("prNumber", r.prNumber());
        }
        putIfPresent(o, "forge", r.forge());
        if (!r.reviewedFiles().isEmpty()) {
            ObjectNode reviewed = o.putObject("reviewedFiles");
            new java.util.TreeMap<>(r.reviewedFiles()).forEach(reviewed::put); // sorted: a stable file
        }
        putIfPresent(o, "worktreeSnapshot", r.worktreeSnapshot());
        if (r.baseTyped()) {
            o.put("baseTyped", true);
        }
        putIfPresent(o, "merged", r.merged());
        putIfPresent(o, "mergedHead", r.mergedHead());
        // Schema 2: written only when set, so a catalog with no side sessions changes only its schema number.
        putIfPresent(o, "parentId", r.parentId());
        if (r.startedBy() != SessionRecord.StartedBy.USER) {
            o.put("startedBy", r.startedBy().name());
        }
        if (r.notesSeenAt() > 0) {
            o.put("notesSeenAt", r.notesSeenAt());
        }
        return o;
    }

    /**
     * Reads an index file's tree. Entries that are not objects, lack an id or an agent, or repeat an earlier id are
     * skipped and counted; anything else is read as far as it goes.
     */
    static Parsed read(JsonNode root) {
        int version = root.path("schemaVersion").asInt(0);
        boolean legacyImported = root.path("legacyImported").asBoolean(false);
        List<SessionRecord> records = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        int skipped = 0;
        JsonNode sessions = root.get("sessions");
        if (sessions != null && sessions.isArray()) {
            for (JsonNode entry : sessions) {
                SessionRecord r = readRecord(entry);
                if (r == null || !ids.add(r.id())) {
                    skipped++;
                } else {
                    records.add(r);
                }
            }
        }
        return new Parsed(version, legacyImported, records, skipped);
    }

    /** One record, or null when {@code node} is not one. */
    static @Nullable SessionRecord readRecord(JsonNode node) {
        if (!node.isObject()) {
            return null;
        }
        String id = text(node, "id");
        String agentId = text(node, "agentId");
        if (id == null || !SessionRecord.isValidId(id) || agentId == null || agentId.isBlank()) {
            return null;
        }
        return new SessionRecord(
                id,
                agentId,
                text(node, "acpSessionId"),
                orEmpty(text(node, "projectFolder")),
                text(node, "worktreeFolder"),
                text(node, "branch"),
                text(node, "baseBranch"),
                orEmpty(text(node, "title")),
                SessionRecord.Status.parse(text(node, "status")),
                text(node, "model"),
                text(node, "mode"),
                node.path("pinned").asBoolean(false),
                node.path("archived").asBoolean(false),
                node.path("unread").asBoolean(false),
                Math.max(0, node.path("createdAt").asLong(0)),
                Math.max(0, node.path("updatedAt").asLong(0)),
                text(node, "lastRecap"),
                node.path("prNumber").asInt(0),
                text(node, "forge"),
                reviewed(node.get("reviewedFiles")),
                text(node, "worktreeSnapshot"),
                node.path("baseTyped").asBoolean(false),
                text(node, "merged"),
                text(node, "mergedHead"),
                text(node, "parentId"),
                SessionRecord.StartedBy.parse(text(node, "startedBy")),
                node.path("notesSeenAt").asLong(0));
    }

    /** The {@code reviewedFiles} object's text values, by path; entries of another type are skipped. */
    private static java.util.Map<String, String> reviewed(@Nullable JsonNode node) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(e -> {
                if (!e.getKey().isBlank() && e.getValue().isTextual()) {
                    out.put(e.getKey(), e.getValue().asText());
                }
            });
        }
        return out;
    }

    /** The text value of {@code field}, or null when it is absent or not a string. */
    static @Nullable String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    private static void putIfPresent(ObjectNode o, String field, @Nullable String value) {
        if (value != null) {
            o.put(field, value);
        }
    }
}
