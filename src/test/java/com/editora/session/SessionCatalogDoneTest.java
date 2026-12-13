package com.editora.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.editora.session.SessionRecord.StartedBy;
import com.editora.session.SessionRecord.Status;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chat marked done (G11 of docs/ade-ccd-gaps-2026-12-11.md): kept in the record, written only when set, cleared by
 * new activity, and back after a downgrade to a build that does not know it (catalog schema 2 → 3).
 */
class SessionCatalogDoneTest {

    @TempDir
    Path config;

    private Path index() {
        return config.resolve(SessionCatalog.DIRECTORY_NAME).resolve(SessionCatalog.INDEX_FILE_NAME);
    }

    private static final String COPY = "index.json.v" + SessionCatalog.SCHEMA_VERSION + ".bak";

    @Test
    void theSchemaIsThree() {
        assertEquals(3, SessionCatalog.SCHEMA_VERSION);
    }

    @Test
    void aTurnStartingOrAQuestionClearsDoneAndNothingElseDoes() {
        SessionRecord done = SessionRecord.create("claude", "/w", "Plan", 1L).withMarkedDone(true);
        assertTrue(done.markedDone());
        assertFalse(done.withStatus(Status.WORKING).markedDone(), "a turn starts");
        assertFalse(done.withStatus(Status.NEEDS_YOU).markedDone(), "it waits on you");
        for (Status s : List.of(Status.IDLE, Status.DONE, Status.FAILED)) {
            assertTrue(done.withStatus(s).markedDone(), s.name());
        }
        assertTrue(done.withPinned(true)
                .withTitle("x")
                .withUnread(true)
                .withUpdatedAt(9L)
                .markedDone());
        assertTrue(done.withArchived(true).withArchived(false).markedDone(), "done is not archived");
        assertFalse(done.withMarkedDone(false).markedDone());
        assertSame(done, done.withMarkedDone(true), "no change, no copy");
    }

    @Test
    void doneSurvivesAReloadAndIsWrittenOnlyWhenSet() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord a = SessionRecord.create("claude", "/w", "A", 1L);
        SessionRecord b = SessionRecord.create("claude", "/w", "B", 2L);
        catalog.add(a);
        catalog.add(b);
        catalog.update(a.id(), r -> r.withMarkedDone(true));

        String json = Files.readString(index());
        assertEquals(1, json.split("\"markedDone\"", -1).length - 1, json);
        assertTrue(json.contains("\"schemaVersion\" : 3"), json);
        SessionCatalog reread = new SessionCatalog(config);
        assertTrue(reread.find(a.id()).orElseThrow().markedDone());
        assertFalse(reread.find(b.id()).orElseThrow().markedDone());
    }

    @Test
    void aChatStoredWorkingIsCutOffButKeepsNoDoneMarkItCouldNotHave() throws IOException {
        Files.createDirectories(index().getParent());
        Files.writeString(index(), """
                { "schemaVersion" : 3, "sessions" : [
                  { "id" : "a", "agentId" : "claude", "projectFolder" : "/w", "title" : "A", "status" : "DONE",
                    "markedDone" : true, "updatedAt" : 5 },
                  { "id" : "b", "agentId" : "claude", "projectFolder" : "/w", "title" : "B", "status" : "IDLE",
                    "markedDone" : "yes", "updatedAt" : 4 }
                ] }
                """);
        SessionCatalog catalog = new SessionCatalog(config);
        assertTrue(catalog.find("a").orElseThrow().markedDone());
        assertFalse(catalog.find("b").orElseThrow().markedDone(), "not a boolean: not done");
    }

    /**
     * What today's schema-2 build does with this build's index: copies it to {@code index.json.v3.bak} when no copy is
     * there, reads every chat, and at its next change writes them as schema 2 without the done marks (it keeps links).
     */
    private void downgradeAndChange(Consumer<ArrayNode> change) throws IOException {
        Path backup = index().resolveSibling(COPY);
        if (!Files.exists(backup)) {
            Files.copy(index(), backup);
        }
        ObjectMapper json = new ObjectMapper();
        ObjectNode root = (ObjectNode) json.readTree(index().toFile());
        root.put("schemaVersion", 2);
        ArrayNode sessions = (ArrayNode) root.get("sessions");
        for (var entry : sessions) {
            ((ObjectNode) entry).remove("markedDone");
        }
        change.accept(sessions);
        Files.writeString(index(), json.writerWithDefaultPrettyPrinter().writeValueAsString(root));
    }

    private static ObjectNode entry(ArrayNode sessions, String id) {
        for (var e : sessions) {
            if (id.equals(e.path("id").asText())) {
                return (ObjectNode) e;
            }
        }
        throw new AssertionError(id);
    }

    @Test
    void aDowngradeAndBackKeepsTheDoneMarksOfChatsWithNoActivitySince() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord quiet = SessionRecord.create("claude", "/w", "Quiet", 10L);
        SessionRecord busy = SessionRecord.create("claude", "/w", "Busy", 20L);
        SessionRecord never = SessionRecord.create("claude", "/w", "Never done", 30L);
        catalog.add(quiet);
        catalog.add(busy);
        catalog.add(never);
        catalog.update(quiet.id(), r -> r.withMarkedDone(true));
        catalog.update(busy.id(), r -> r.withMarkedDone(true));

        // The older build runs a turn in Busy: its updatedAt moves on.
        downgradeAndChange(sessions -> entry(sessions, busy.id()).put("updatedAt", 99L));
        assertFalse(Files.readString(index()).contains("markedDone"), "as the older build left it");

        SessionCatalog back = new SessionCatalog(config);

        assertTrue(back.find(quiet.id()).orElseThrow().markedDone(), "back from the copy");
        assertFalse(back.find(busy.id()).orElseThrow().markedDone(), "it had a turn since: new activity clears it");
        assertFalse(back.find(never.id()).orElseThrow().markedDone());
        String written = Files.readString(index());
        assertTrue(written.contains("\"schemaVersion\" : 3"), "written at once");
        assertFalse(Files.exists(index().resolveSibling(COPY)), "so a later downgrade keeps a new copy");
        assertTrue(Files.exists(index().resolveSibling(COPY + ".restored")));
        assertEquals(back.list(), new SessionCatalog(config).list(), "and it holds");
    }

    @Test
    void aChatTheOlderBuildDeletedStaysDeleted() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        SessionRecord gone = SessionRecord.create("claude", "/w", "Gone", 10L);
        catalog.add(gone);
        catalog.update(gone.id(), r -> r.withMarkedDone(true));
        downgradeAndChange(sessions -> sessions.remove(0));

        SessionCatalog back = new SessionCatalog(config);

        assertTrue(back.list().isEmpty());
        assertTrue(Files.exists(index().resolveSibling(COPY)), "nothing restored, not written yet");
    }

    /**
     * A copy left by an earlier trip, schema 2 → 1 ({@code index.json.v2.bak}), before this build: its links still come
     * back, and both copies are retired at the first write.
     */
    @Test
    void anOlderSchema2CopyStillGivesItsLinksBack() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/w", "Plan", 1L));
        String top = catalog.list().getFirst().id();
        SessionRecord child = SessionRecord.create("claude", "/w", "Port", 2L).withParent(top, StartedBy.AGENT);
        catalog.add(child);
        Path old = Files.copy(index(), index().resolveSibling("index.json.v2.bak"));
        // A schema-1 build wrote the index without the links.
        ObjectMapper json = new ObjectMapper();
        ObjectNode root = (ObjectNode) json.readTree(index().toFile());
        root.put("schemaVersion", 1);
        for (var e : root.get("sessions")) {
            ((ObjectNode) e).remove(List.of("parentId", "startedBy", "notesSeenAt"));
        }
        Files.writeString(index(), json.writeValueAsString(root));
        Path stale = Files.writeString(index().resolveSibling(COPY), "{ \"sessions\" : [] }");

        SessionCatalog back = new SessionCatalog(config);

        assertEquals(top, back.find(child.id()).orElseThrow().parentId());
        assertFalse(Files.exists(old));
        assertTrue(Files.exists(old.resolveSibling("index.json.v2.bak.restored")));
        assertFalse(Files.exists(stale), "the copy that gave nothing back is retired too");
        assertTrue(Files.exists(stale.resolveSibling(COPY + ".stale")));
        assertNull(back.find(top).orElseThrow().parentId());
    }
}
