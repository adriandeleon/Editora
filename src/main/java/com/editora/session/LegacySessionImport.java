package com.editora.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Reads the AI Agent's old resume history, {@code agent-sessions.json} ({@code com.editora.config.AgentSessionHistory}),
 * as catalog records. The file is only read, never changed or removed: a build without the catalog still finds it.
 *
 * <p>Both stored shapes are read: schema 2 ({@code {"schemaVersion": 2, "sessions": [ … ]}}) and schema 1, whose
 * entries have no {@code agentId} (they were all Claude Code's, as the config migration assumes). An entry is
 * {@code {sessionId, cwd, label, updatedAt (epoch seconds), agentId}}; one without a {@code sessionId} is skipped.
 *
 * <p>An imported chat's id is derived from its agent session id ({@link #idFor}), so importing the same entry again
 * yields the same record, never a second one.
 */
final class LegacySessionImport {

    /** The agent the schema 1 file's entries belonged to (see {@code ConfigMigrations.addDefaultAgentIdToSessions}). */
    static final String DEFAULT_AGENT_ID = "claude";

    /** What reading the old file gave. */
    sealed interface Result {
        /** There is no old file (a new user, or one who cleared it). */
        record Missing() implements Result {}

        /** The old file could not be read as a history: {@code reason} says why. Nothing is imported. */
        record Unreadable(String reason) implements Result {}

        /** The chats the old file lists, most recent first, and how many of its entries were skipped. */
        record Found(List<SessionRecord> records, int skipped) implements Result {}
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private LegacySessionImport() {}

    static Result read(Path file) {
        if (!Files.exists(file)) {
            return new Result.Missing();
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (JacksonException e) {
            return new Result.Unreadable("not JSON: " + e.getOriginalMessage());
        } catch (IOException e) {
            return new Result.Unreadable("cannot read: " + e.getMessage());
        }
        JsonNode sessions = root == null ? null : root.isArray() ? root : root.get("sessions");
        if (sessions == null || !sessions.isArray()) {
            return new Result.Unreadable("no sessions list");
        }
        List<SessionRecord> records = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int skipped = 0;
        for (JsonNode entry : sessions) {
            SessionRecord r = toRecord(entry);
            if (r == null || !seen.add(r.id())) {
                skipped++;
            } else {
                records.add(r);
            }
        }
        return new Result.Found(records, skipped);
    }

    /** The catalog id of the old entry for agent session {@code acpSessionId}: the same on every import. */
    static String idFor(String acpSessionId) {
        return UUID.nameUUIDFromBytes(("agent-sessions.json\0" + acpSessionId).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    private static @Nullable SessionRecord toRecord(JsonNode entry) {
        if (!entry.isObject()) {
            return null;
        }
        String sessionId = SessionCatalogJson.text(entry, "sessionId");
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        String agentId = SessionCatalogJson.text(entry, "agentId");
        String cwd = SessionCatalogJson.text(entry, "cwd");
        String label = SessionCatalogJson.text(entry, "label");
        long seconds = Math.max(0, entry.path("updatedAt").asLong(0));
        long millis = seconds > Long.MAX_VALUE / 1000 ? Long.MAX_VALUE : seconds * 1000;
        return new SessionRecord(
                idFor(sessionId),
                agentId == null || agentId.isBlank() ? DEFAULT_AGENT_ID : agentId,
                sessionId,
                cwd == null ? "" : cwd,
                null,
                null,
                null,
                label == null ? "" : label.strip(),
                SessionRecord.Status.IDLE,
                null,
                null,
                false,
                false,
                false,
                millis,
                millis,
                null,
                0,
                null,
                java.util.Map.of(),
                null,
                false,
                null,
                null,
                null,
                SessionRecord.StartedBy.USER,
                0L);
    }
}
