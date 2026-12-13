package com.editora.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.session.SessionRecord.StartedBy;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The old {@code agent-sessions.json} comes into the catalog once, and is left as it was. And the catalog's own
 * schema 1 → 2 (side sessions): every chat stays, top-level, and a downgrade and back loses neither chats nor links.
 */
class SessionCatalogMigrationTest {

    @TempDir
    Path config;

    private static final String SCHEMA_2 = """
            { "schemaVersion": 2, "sessions": [
              { "sessionId": "s-new", "cwd": "/home/u/a", "label": "Newest chat", "updatedAt": 1700000200,
                "agentId": "gemini" },
              { "sessionId": "s-old", "cwd": "/home/u/b", "label": "  Older chat ", "updatedAt": 1700000100,
                "agentId": "claude" }
            ] }
            """;

    private Path legacy(String json) throws IOException {
        return Files.writeString(config.resolve("agent-sessions.json"), json);
    }

    private Path index() {
        return config.resolve("sessions/index.json");
    }

    @Test
    void importsEveryChatAndKeepsTheOldFile() throws IOException {
        Path old = legacy(SCHEMA_2);

        SessionCatalog catalog = SessionCatalog.open(config);

        List<SessionRecord> list = catalog.list();
        assertEquals(2, list.size());
        SessionRecord newest = list.getFirst();
        assertEquals("s-new", newest.acpSessionId());
        assertEquals("gemini", newest.agentId());
        assertEquals("/home/u/a", newest.projectFolder());
        assertEquals("Newest chat", newest.title());
        assertEquals(1_700_000_200_000L, newest.updatedAt(), "epoch seconds become milliseconds");
        assertEquals(newest.updatedAt(), newest.createdAt());
        assertEquals(SessionRecord.Status.IDLE, newest.status());
        assertFalse(newest.archived());
        assertEquals("Older chat", list.get(1).title());
        assertEquals(SCHEMA_2, Files.readString(old), "the old file stays for a downgrade");
        assertTrue(new SessionCatalog(config).legacyImported(), "the index remembers the import");
    }

    @Test
    void runningItAgainChangesNothing() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog.open(config);
        byte[] first = Files.readAllBytes(index());

        SessionCatalog again = new SessionCatalog(config);
        assertEquals(0, again.importLegacy());
        assertEquals(0, SessionCatalog.open(config).importLegacy());

        assertTrue(java.util.Arrays.equals(first, Files.readAllBytes(index())), "not even rewritten");
    }

    @Test
    void anImportedChatThatWasDeletedDoesNotComeBack() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog catalog = SessionCatalog.open(config);
        catalog.delete(catalog.findByAcpSessionId("s-old").orElseThrow().id());

        assertEquals(1, SessionCatalog.open(config).list().size());
    }

    @Test
    void aReimportAfterALostIndexAddsNoDuplicates() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog catalog = SessionCatalog.open(config);
        catalog.rename(catalog.findByAcpSessionId("s-new").orElseThrow().id(), "Kept title");
        // An index written before the flag existed, or by a write that lost it: the import runs again.
        Files.writeString(
                index(), Files.readString(index()).replace("\"legacyImported\" : true", "\"legacyImported\" : false"));

        SessionCatalog reopened = SessionCatalog.open(config);

        assertEquals(2, reopened.list().size(), "the same ids, so nothing doubles");
        assertEquals(
                "Kept title", reopened.findByAcpSessionId("s-new").orElseThrow().title());
    }

    @Test
    void aChatAlreadyInTheCatalogUnderItsAgentIdIsNotImported() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/home/u/b", "Mine", 5L).withAcpSessionId("s-old"));

        assertEquals(1, catalog.importLegacy());
        assertEquals(2, catalog.list().size());
    }

    @Test
    void readsSchema1EntriesWithoutAnAgent() throws IOException {
        legacy("""
                { "schemaVersion": 1, "sessions": [ { "sessionId": "s1", "cwd": "/w", "label": "t", "updatedAt": 5 } ] }
                """);

        SessionRecord r = SessionCatalog.open(config).list().getFirst();

        assertEquals("claude", r.agentId(), "schema 1 chats were all Claude Code's");
        assertEquals(5_000L, r.updatedAt());
    }

    @Test
    void skipsBadEntriesAndImportsTheRest() throws IOException {
        legacy("""
                { "schemaVersion": 2, "sessions": [
                  null, 7, "text", {}, { "sessionId": "  " }, { "sessionId": 12 },
                  { "sessionId": "ok", "cwd": 3, "label": null, "updatedAt": "soon" },
                  { "sessionId": "ok", "label": "duplicate" }
                ] }
                """);

        List<SessionRecord> list = SessionCatalog.open(config).list();

        assertEquals(1, list.size());
        SessionRecord r = list.getFirst();
        assertEquals("ok", r.acpSessionId());
        assertEquals("", r.projectFolder());
        assertEquals("", r.title());
        assertEquals(0L, r.updatedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "null", "42", "\"text\"", "{", "{ \"sessions\": 3 }", "[1, 2", "\u0000\u0001"})
    void aMalformedOldFileImportsNothingAndIsKept(String content) throws IOException {
        Path old = legacy(content);

        SessionCatalog catalog = SessionCatalog.open(config);

        assertTrue(catalog.list().isEmpty());
        assertFalse(catalog.legacyImported(), "tried again next time, in case the file is repaired");
        assertFalse(Files.exists(index()), "nothing to write");
        assertEquals(content, Files.readString(old));
    }

    @Test
    void noOldFileIsNotAnError() {
        SessionCatalog catalog = SessionCatalog.open(config);

        assertEquals(0, catalog.importLegacy());
        assertTrue(catalog.list().isEmpty());
        assertFalse(Files.exists(index()));
    }

    @Test
    void aBareArrayIsReadToo() throws IOException {
        legacy("[ { \"sessionId\": \"a\", \"cwd\": \"/x\", \"label\": \"A\", \"updatedAt\": 1 } ]");

        assertEquals(1, SessionCatalog.open(config).list().size());
    }

    @Test
    void aChatAnOlderBuildMadeAfterTheImportComesInWhenThisBuildRunsAgain() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog catalog = SessionCatalog.open(config);
        catalog.delete(catalog.findByAcpSessionId("s-old").orElseThrow().id());
        long indexAt = 1_700_000_500_000L;
        Files.setLastModifiedTime(index(), java.nio.file.attribute.FileTime.fromMillis(indexAt));
        // A downgrade: the older build knows only agent-sessions.json. It starts a chat, after the index was written.
        Path old = legacy("""
                { "schemaVersion": 2, "sessions": [
                  { "sessionId": "s-0310", "cwd": "/home/u/c", "label": "Made in 0.31.0", "updatedAt": 1700000600,
                    "agentId": "claude" },
                  { "sessionId": "s-new", "cwd": "/home/u/a", "label": "Newest chat", "updatedAt": 1700000200,
                    "agentId": "gemini" },
                  { "sessionId": "s-old", "cwd": "/home/u/b", "label": "Older chat", "updatedAt": 1700000100,
                    "agentId": "claude" }
                ] }
                """);
        Files.setLastModifiedTime(old, java.nio.file.attribute.FileTime.fromMillis(1_700_000_600_000L));

        SessionCatalog back = SessionCatalog.open(config);

        assertTrue(back.findByAcpSessionId("s-0310").isPresent(), "the older build's chat is listed again");
        assertEquals(
                "Made in 0.31.0",
                back.findByAcpSessionId("s-0310").orElseThrow().title());
        assertTrue(back.findByAcpSessionId("s-old").isEmpty(), "a chat deleted here, not used since, stays deleted");
        assertEquals(2, back.list().size());
        assertEquals(0, SessionCatalog.open(config).importLegacy(), "and only once");
    }

    @Test
    void aMirrorWrittenAfterTheIndexAddsNothingAndRewritesNothing() throws IOException {
        legacy(SCHEMA_2);
        SessionCatalog.open(config);
        Files.setLastModifiedTime(index(), java.nio.file.attribute.FileTime.fromMillis(1_700_000_500_000L));
        byte[] before = Files.readAllBytes(index());
        // This build wrote the mirror after the index (a prompt's remember): every entry is known here.
        Files.setLastModifiedTime(
                config.resolve("agent-sessions.json"), java.nio.file.attribute.FileTime.fromMillis(1_700_000_900_000L));

        assertEquals(0, SessionCatalog.open(config).importLegacy());
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(index())), "not rewritten");
    }

    // ---- the catalog's own schema: 1 → 2 ----

    private static final String CATALOG_SCHEMA_1 = """
            { "schemaVersion" : 1, "legacyImported" : true, "sessions" : [
              { "id" : "p", "agentId" : "claude", "projectFolder" : "/w", "title" : "Plan", "status" : "DONE",
                "pinned" : true, "archived" : false, "unread" : false, "createdAt" : 1, "updatedAt" : 30,
                "reviewedFiles" : { "A.java" : "f00d" }, "baseTyped" : true, "merged" : "squash" },
              { "id" : "q", "agentId" : "editora", "projectFolder" : "/w", "title" : "Port", "status" : "IDLE",
                "pinned" : false, "archived" : true, "unread" : true, "createdAt" : 2, "updatedAt" : 20 },
              { "id" : "r", "agentId" : "gemini", "projectFolder" : "/v", "title" : "Check", "status" : "FAILED",
                "pinned" : false, "archived" : false, "unread" : false, "createdAt" : 3, "updatedAt" : 10,
                "prNumber" : 7, "forge" : "github" }
            ] }
            """;

    /** The copy an older build keeps of this build's index. */
    private static final String COPY = "index.json.v" + SessionCatalog.SCHEMA_VERSION + ".bak";

    private Path writeIndex(String json) throws IOException {
        Files.createDirectories(index().getParent());
        return Files.writeString(index(), json);
    }

    @Test
    void schema1To2KeepsEveryChatAllTopLevel() throws IOException {
        writeIndex(CATALOG_SCHEMA_1);

        SessionCatalog catalog = new SessionCatalog(config);

        assertEquals(
                List.of("p", "q", "r"),
                catalog.list().stream().map(SessionRecord::id).toList());
        for (SessionRecord r : catalog.list()) {
            assertNull(r.parentId(), r.id());
            assertEquals(StartedBy.USER, r.startedBy(), r.id());
            assertEquals(0L, r.notesSeenAt(), r.id());
            assertEquals(List.of(r), catalog.family(r.id()), "its own family");
        }
        SessionRecord p = catalog.find("p").orElseThrow();
        assertEquals(java.util.Map.of("A.java", "f00d"), p.reviewedFiles(), "the other fields come as they were");
        assertTrue(p.pinned() && p.baseTyped());
        assertTrue(catalog.find("q").orElseThrow().archived());
        assertEquals(7, catalog.find("r").orElseThrow().prNumber());
        assertTrue(catalog.legacyImported());
        assertEquals(CATALOG_SCHEMA_1, Files.readString(index()), "reading does not rewrite it");

        assertTrue(catalog.rename("r", "Checked"));

        String written = Files.readString(index());
        assertTrue(written.contains("\"schemaVersion\" : " + SessionCatalog.SCHEMA_VERSION), written);
        assertFalse(
                written.contains("parentId") || written.contains("startedBy") || written.contains("notesSeenAt"),
                "no side sessions, so only the schema number is new");
        SessionCatalog reread = new SessionCatalog(config);
        assertEquals(3, reread.list().size());
        assertEquals(catalog.list(), reread.list());
    }

    /**
     * What a build that only knows schema 1 does with this build's index ({@code SessionCatalog.keepNewer} there): it
     * copies the index to {@code index.json.v<schema>.bak} ({@link #COPY}) when no such copy exists, reads every chat (fields it does not
     * know are ignored), and at its next change writes them back as schema 1 without the links.
     */
    private void downgradeAndChange(java.util.function.Consumer<com.fasterxml.jackson.databind.node.ArrayNode> change)
            throws IOException {
        downgradeWithoutChange();
        ObjectMapper json = new ObjectMapper();
        ObjectNode root = (ObjectNode) json.readTree(index().toFile());
        root.put("schemaVersion", 1);
        com.fasterxml.jackson.databind.node.ArrayNode sessions =
                (com.fasterxml.jackson.databind.node.ArrayNode) root.get("sessions");
        for (var entry : sessions) {
            ((ObjectNode) entry).remove(List.of("parentId", "startedBy", "notesSeenAt", "markedDone"));
        }
        change.accept(sessions);
        Files.writeString(index(), json.writerWithDefaultPrettyPrinter().writeValueAsString(root));
    }

    /** The older build started and closed with no change: it made its copy, only if none was there. */
    private void downgradeWithoutChange() throws IOException {
        Path backup = index().resolveSibling(COPY);
        if (!Files.exists(backup)) {
            Files.copy(index(), backup);
        }
    }

    private Path stale() {
        return index().resolveSibling(COPY + ".stale");
    }

    @Test
    void aDowngradeAndBackLosesNoChatAndNoLink() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/w", "Plan", 1L).withNotesSeenAt(77L));
        String top = catalog.list().getFirst().id();
        SessionRecord child = SessionRecord.create("claude", "/w", "Port", 2L).withParent(top, StartedBy.AGENT);
        SessionRecord gone = SessionRecord.create("claude", "/w", "Deleted while downgraded", 3L)
                .withParent(top, StartedBy.USER);
        catalog.add(child);
        catalog.add(gone);

        // The older build deletes one side session and adds a chat of its own.
        downgradeAndChange(sessions -> {
            for (int i = 0; i < sessions.size(); i++) {
                if (gone.id().equals(sessions.get(i).path("id").asText())) {
                    sessions.remove(i);
                    break;
                }
            }
            sessions.addObject().put("id", "new-old").put("agentId", "claude").put("title", "Made by the old build");
        });
        assertEquals(
                3, new ObjectMapper().readTree(index().toFile()).get("sessions").size(), "as the older build left it");

        SessionCatalog back = new SessionCatalog(config);

        assertEquals(3, back.list().size());
        assertEquals(top, back.find(child.id()).orElseThrow().parentId(), "the link is back");
        assertEquals(StartedBy.AGENT, back.find(child.id()).orElseThrow().startedBy());
        assertEquals(77L, back.find(top).orElseThrow().notesSeenAt());
        assertFalse(back.find(gone.id()).isPresent(), "a chat the older build deleted stays deleted");
        assertNull(back.find("new-old").orElseThrow().parentId());
        assertEquals(
                List.of(child.id()),
                back.children(top).stream().map(SessionRecord::id).toList());
        assertTrue(
                Files.readString(index()).contains("\"schemaVersion\" : " + SessionCatalog.SCHEMA_VERSION),
                "written at once");
        assertFalse(Files.exists(index().resolveSibling(COPY)), "so a later downgrade keeps a new copy");
        assertTrue(Files.exists(index().resolveSibling(COPY + ".restored")));
        assertEquals(back.list(), new SessionCatalog(config).list(), "and it holds");
    }

    @Test
    void aRestoredLinkWhoseParentWentIsDropped() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/w", "Plan", 1L));
        String top = catalog.list().getFirst().id();
        SessionRecord child = SessionRecord.create("claude", "/w", "Port", 2L).withParent(top, StartedBy.AGENT);
        catalog.add(child);
        downgradeAndChange(sessions -> {
            for (int i = 0; i < sessions.size(); i++) {
                if (top.equals(sessions.get(i).path("id").asText())) {
                    sessions.remove(i);
                    break;
                }
            }
        });

        SessionCatalog back = new SessionCatalog(config);

        assertEquals(1, back.list().size());
        SessionRecord kept = back.find(child.id()).orElseThrow();
        assertNull(kept.parentId(), "its parent was deleted while downgraded: top-level, as D9 says");
        assertEquals(StartedBy.AGENT, kept.startedBy());
    }

    @Test
    void anUnreadableBackupRestoresNothingAndIsRetiredAtTheFirstWrite() throws IOException {
        writeIndex(CATALOG_SCHEMA_1);
        Path backup = Files.writeString(index().resolveSibling(COPY), "{ not json");

        SessionCatalog catalog = new SessionCatalog(config);

        assertEquals(3, catalog.list().size());
        assertEquals("{ not json", Files.readString(backup), "reading leaves it");
        assertEquals(CATALOG_SCHEMA_1, Files.readString(index()));
        assertTrue(catalog.rename("r", "Checked"));
        assertFalse(Files.exists(backup));
        assertEquals("{ not json", Files.readString(stale()), "kept aside, never read again");
    }

    @Test
    void aBackupWithNoLinksOrBesideASchema2IndexIsLeftUntilTheFirstWrite() throws IOException {
        writeIndex(CATALOG_SCHEMA_1);
        Path backup = Files.writeString(index().resolveSibling(COPY), CATALOG_SCHEMA_1);

        SessionCatalog first = new SessionCatalog(config);
        assertEquals(CATALOG_SCHEMA_1, Files.readString(index()), "nothing to restore, nothing written");
        assertTrue(Files.exists(backup), "the index has not changed since the copy: it may stay");
        assertTrue(first.rename("r", "Checked"));
        assertFalse(Files.exists(backup), "written: the copy lacks what comes next, so it goes");
        assertEquals(CATALOG_SCHEMA_1, Files.readString(stale()));

        writeIndex(CATALOG_SCHEMA_1.replace(
                "\"schemaVersion\" : 1", "\"schemaVersion\" : " + SessionCatalog.SCHEMA_VERSION));
        Files.writeString(backup, "[]");
        SessionCatalog second = new SessionCatalog(config);
        assertEquals(3, second.list().size());
        assertEquals("[]", Files.readString(backup), "only a schema-1 index looks at the copy");
        assertTrue(second.rename("r", "Checked again"));
        assertFalse(Files.exists(backup));
        assertEquals("[]", Files.readString(stale()), "the newer copy replaces the older one aside");
    }

    /**
     * Review of #2287, scenario A: an older build ran once before any side session existed and left a copy with no
     * links. Side sessions made since must survive the next downgrade and back.
     */
    @Test
    void aCopyFromBeforeAnyLinkDoesNotHideTheLinksOfALaterDowngrade() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/w", "Plan", 1L));
        String top = catalog.list().getFirst().id();
        downgradeAndChange(sessions -> {}); // a link-less copy, and a schema-1 index
        SessionCatalog back = new SessionCatalog(config);
        assertTrue(Files.exists(index().resolveSibling(COPY)), "nothing restored, not written yet");

        SessionRecord child = SessionRecord.create("claude", "/w", "Port", 2L).withParent(top, StartedBy.USER);
        back.add(child); // the first write retires the old copy
        downgradeAndChange(sessions -> {});

        SessionCatalog again = new SessionCatalog(config);
        assertEquals(
                top, again.find(child.id()).orElseThrow().parentId(), "the link made after the first trip is back");
    }

    /**
     * Review of #2287, scenario B: an older build started, copied the index and changed nothing, so the index came
     * back still schema 2. Links made afterwards must survive the next downgrade and back.
     */
    @Test
    void aCopyLeftBesideAnUnchangedIndexDoesNotHideLaterLinks() throws IOException {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(SessionRecord.create("claude", "/w", "Plan", 1L));
        String top = catalog.list().getFirst().id();
        downgradeWithoutChange();
        SessionCatalog back = new SessionCatalog(config);

        SessionRecord child = SessionRecord.create("claude", "/w", "Port", 2L).withParent(top, StartedBy.AGENT);
        back.add(child);
        assertTrue(Files.exists(stale()), "the copy without the link is aside");
        downgradeAndChange(sessions -> {});

        SessionCatalog again = new SessionCatalog(config);
        SessionRecord kept = again.find(child.id()).orElseThrow();
        assertEquals(top, kept.parentId());
        assertEquals(StartedBy.AGENT, kept.startedBy());
    }
}
