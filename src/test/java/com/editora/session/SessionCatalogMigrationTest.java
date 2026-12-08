package com.editora.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The old {@code agent-sessions.json} comes into the catalog once, and is left as it was. */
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
}
