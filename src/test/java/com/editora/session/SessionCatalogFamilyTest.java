package com.editora.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.editora.session.SessionCatalog.FamilyRefused;
import com.editora.session.SessionCatalog.Refusal;
import com.editora.session.SessionRecord.StartedBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Side sessions in the catalog (docs/ade-side-sessions.md, S1): the links to a parent, the {@code children} and
 * {@code family} queries, and the rules a link keeps — no cycle, at most two levels (D6), no new child of an archived
 * chat, and children kept when their parent is deleted (D9).
 */
class SessionCatalogFamilyTest {

    @TempDir
    Path config;

    /** A chat with id {@code id}, updated at {@code at}: a later one lists first. */
    private static SessionRecord chat(String id, long at) {
        return new SessionRecord(
                id,
                "claude",
                null,
                "/home/u/project",
                null,
                null,
                null,
                "Chat " + id,
                SessionRecord.Status.IDLE,
                null,
                null,
                false,
                false,
                false,
                at,
                at,
                null,
                0,
                null,
                java.util.Map.of(),
                null,
                false,
                null,
                null,
                null,
                StartedBy.USER,
                0L);
    }

    private static SessionRecord child(String id, long at, String parent) {
        return chat(id, at).withParent(parent, StartedBy.USER);
    }

    private static List<String> ids(List<SessionRecord> records) {
        return records.stream().map(SessionRecord::id).toList();
    }

    private Path index() {
        return config.resolve("sessions/index.json");
    }

    /** top ← a (older), b (newer); a ← g; and an unrelated chat u. */
    private SessionCatalog familyOfFour() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(chat("top", 1));
        catalog.add(child("a", 2, "top"));
        catalog.add(child("b", 3, "top").withParent("top", StartedBy.AGENT));
        catalog.add(child("g", 4, "a"));
        catalog.add(chat("u", 5));
        return catalog;
    }

    @Test
    void childrenAreAChatsOwnSideSessionsNewestFirst() {
        SessionCatalog catalog = familyOfFour();

        assertEquals(List.of("b", "a"), ids(catalog.children("top")));
        assertEquals(List.of("g"), ids(catalog.children("a")));
        assertEquals(List.of(), catalog.children("g"));
        assertEquals(List.of(), catalog.children("u"));
        assertEquals(List.of(), catalog.children("missing"));
    }

    @Test
    void aFamilyIsItsTopChatThenEveryoneUnderIt() {
        SessionCatalog catalog = familyOfFour();
        List<String> whole = List.of("top", "b", "a", "g");

        assertEquals(whole, ids(catalog.family("top")));
        assertEquals(whole, ids(catalog.family("a")), "asked from a child");
        assertEquals(whole, ids(catalog.family("g")), "asked from a grandchild");
        assertEquals(List.of("u"), ids(catalog.family("u")), "a chat with no side sessions is its own family");
        assertEquals(List.of(), catalog.family("missing"));
    }

    @Test
    void aCatalogWithNoSideSessionsAnswersFromItsList() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(chat("x", 1));

        assertEquals(List.of("x"), ids(catalog.family("x")));
        assertEquals(List.of(), catalog.children("x"));
        assertEquals(Optional.empty(), catalog.refusalForChildOf("x"));
    }

    @Test
    void anArchivedChatIsStillInItsFamily() {
        SessionCatalog catalog = familyOfFour();
        assertTrue(catalog.archive("a", true));

        assertEquals(List.of("top", "b", "a", "g"), ids(catalog.family("g")));
    }

    @Test
    void aChatCannotBeItsOwnParent() {
        SessionCatalog catalog = new SessionCatalog(config);
        catalog.add(chat("x", 1));

        FamilyRefused added = assertThrows(FamilyRefused.class, () -> catalog.add(child("y", 2, "y")));
        FamilyRefused updated =
                assertThrows(FamilyRefused.class, () -> catalog.update("x", r -> r.withParent("x", StartedBy.USER)));

        assertEquals(Refusal.CYCLE, added.refusal());
        assertEquals(Refusal.CYCLE, updated.refusal());
        assertEquals(List.of("x"), ids(catalog.list()));
        assertNull(catalog.find("x").orElseThrow().parentId());
    }

    @Test
    void aCycleIsRefusedAndNothingIsWritten() throws IOException {
        SessionCatalog catalog = familyOfFour();
        byte[] before = Files.readAllBytes(index());
        List<List<SessionRecord>> heard = new ArrayList<>();
        catalog.observe(heard::add);

        FamilyRefused toGrandchild =
                assertThrows(FamilyRefused.class, () -> catalog.update("top", r -> r.withParent("g", StartedBy.USER)));
        FamilyRefused toChild =
                assertThrows(FamilyRefused.class, () -> catalog.update("a", r -> r.withParent("g", StartedBy.USER)));

        assertEquals(Refusal.CYCLE, toGrandchild.refusal());
        assertEquals(Refusal.CYCLE, toChild.refusal());
        assertTrue(toChild.getMessage().contains("its own ancestor"), toChild.getMessage());
        assertNull(catalog.find("top").orElseThrow().parentId());
        assertArrayEquals(before, Files.readAllBytes(index()), "a refused change writes nothing");
        assertEquals(List.of(), heard, "and tells no one");
    }

    @Test
    void aThirdLevelIsRefused() {
        SessionCatalog catalog = familyOfFour(); // g is a grandchild: two levels below top

        FamilyRefused added = assertThrows(FamilyRefused.class, () -> catalog.add(child("gg", 9, "g")));

        assertEquals(Refusal.TOO_DEEP, added.refusal());
        assertFalse(catalog.find("gg").isPresent());
        assertEquals(Optional.of(Refusal.TOO_DEEP), catalog.refusalForChildOf("g"));
        assertEquals(Optional.empty(), catalog.refusalForChildOf("a"), "a child may start its own (D6)");
        assertEquals(Optional.empty(), catalog.refusalForChildOf("top"));
    }

    @Test
    void movingAChatWithChildrenUnderAnotherCountsItsChildren() {
        SessionCatalog catalog = familyOfFour();
        catalog.add(chat("x", 6));
        catalog.add(child("y", 7, "x"));

        FamilyRefused underChild =
                assertThrows(FamilyRefused.class, () -> catalog.update("x", r -> r.withParent("a", StartedBy.USER)));
        assertEquals(Refusal.TOO_DEEP, underChild.refusal(), "y would be three levels down");

        catalog.update("x", r -> r.withParent("top", StartedBy.USER));
        assertEquals(List.of("x", "b", "a"), ids(catalog.children("top")));
        assertEquals(List.of("top", "x", "y", "b", "a", "g"), ids(catalog.family("y")));
    }

    @Test
    void aChildOfAnArchivedChatIsRefused() {
        SessionCatalog catalog = familyOfFour();
        catalog.add(chat("old", 6));
        assertTrue(catalog.archive("old", true));
        assertTrue(catalog.archive("top", true));

        FamilyRefused added = assertThrows(FamilyRefused.class, () -> catalog.add(child("c", 9, "old")));
        FamilyRefused moved =
                assertThrows(FamilyRefused.class, () -> catalog.update("u", r -> r.withParent("old", StartedBy.USER)));

        assertEquals(Refusal.PARENT_ARCHIVED, added.refusal());
        assertEquals(Refusal.PARENT_ARCHIVED, moved.refusal());
        assertEquals(Optional.of(Refusal.PARENT_ARCHIVED), catalog.refusalForChildOf("old"));
        // The children it had before it was archived keep their link, and change as any chat does.
        assertTrue(catalog.rename("a", "Still a side session"));
        assertEquals("top", catalog.find("a").orElseThrow().parentId());
        assertEquals("top", new SessionCatalog(config).find("b").orElseThrow().parentId(), "and after a reload");
    }

    @Test
    void aParentThatIsNotThereIsRefused() {
        SessionCatalog catalog = new SessionCatalog(config);

        FamilyRefused added = assertThrows(FamilyRefused.class, () -> catalog.add(child("c", 1, "ghost")));

        assertEquals(Refusal.PARENT_MISSING, added.refusal());
        assertEquals(Optional.of(Refusal.PARENT_MISSING), catalog.refusalForChildOf("ghost"));
        assertTrue(catalog.list().isEmpty());
    }

    @Test
    void becomingTopLevelIsNeverRefused() {
        SessionCatalog catalog = familyOfFour();
        catalog.archive("top", true);

        catalog.update("a", r -> r.withParent(null, r.startedBy()));

        assertNull(catalog.find("a").orElseThrow().parentId());
        assertEquals(List.of("a", "g"), ids(catalog.family("g")));
        assertEquals(List.of("b"), ids(catalog.children("top")));
    }

    @Test
    void deletingAParentMakesItsChildrenTopLevel() throws IOException {
        SessionCatalog catalog = familyOfFour();
        Path topLog = Files.writeString(catalog.transcriptFile("top"), "{}\n");
        Path childLog = Files.writeString(catalog.transcriptFile("a"), "{}\n");
        List<List<SessionRecord>> heard = new ArrayList<>();
        catalog.observe(heard::add);

        assertTrue(catalog.delete("top"));

        assertNull(catalog.find("a").orElseThrow().parentId());
        SessionRecord b = catalog.find("b").orElseThrow();
        assertNull(b.parentId());
        assertEquals(StartedBy.AGENT, b.startedBy(), "who started it stays");
        assertEquals("a", catalog.find("g").orElseThrow().parentId(), "a grandchild stays under its parent");
        assertEquals(List.of("a", "g"), ids(catalog.family("g")));
        assertEquals(1, heard.size(), "one change, one write");
        assertFalse(Files.exists(topLog));
        assertTrue(Files.exists(childLog), "a kept child keeps its transcript");
        SessionCatalog reread = new SessionCatalog(config);
        assertEquals(List.of("u", "g", "b", "a"), ids(reread.list()));
        assertNull(reread.find("b").orElseThrow().parentId());
    }

    @Test
    void deletingAParentWithItsChildrenTakesThemAll() throws IOException {
        SessionCatalog catalog = familyOfFour();
        Path grandchildLog = Files.writeString(catalog.transcriptFile("g"), "{}\n");

        assertEquals(3, catalog.deleteAll(List.of("top", "a", "b", "missing")));

        assertEquals(List.of("u", "g"), ids(catalog.list()));
        assertNull(catalog.find("g").orElseThrow().parentId(), "its parent went without it");
        assertTrue(Files.exists(grandchildLog));
        assertEquals(0, catalog.deleteAll(List.of("missing")));
        assertEquals(0, catalog.deleteAll(List.of()));
    }

    @Test
    void theLinksSurviveAReloadAndAreWrittenOnlyWhenSet() throws IOException {
        SessionCatalog catalog = familyOfFour();
        catalog.update("top", r -> r.withNotesSeenAt(1_234L));

        SessionCatalog reread = new SessionCatalog(config);

        assertEquals(catalog.list(), reread.list());
        assertEquals(1_234L, reread.find("top").orElseThrow().notesSeenAt());
        assertEquals(StartedBy.AGENT, reread.find("b").orElseThrow().startedBy());
        String json = Files.readString(index());
        assertTrue(json.contains("\"schemaVersion\" : " + SessionCatalog.SCHEMA_VERSION), json);
        assertEquals(3, count(json, "\"parentId\""), "a, b and g");
        assertEquals(1, count(json, "\"startedBy\""), "only b's: a user start is not written");
        assertEquals(1, count(json, "\"notesSeenAt\""), "only top's");
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    @Test
    void oddLinkValuesReadAsTopLevel() throws IOException {
        Files.createDirectories(index().getParent());
        Files.writeString(index(), """
                { "schemaVersion": 2, "sessions": [
                  { "id": "p", "agentId": "claude" },
                  { "id": "a", "agentId": "claude", "parentId": "  ", "startedBy": "robot", "notesSeenAt": -5 },
                  { "id": "b", "agentId": "claude", "parentId": "../p", "startedBy": "agent" },
                  { "id": "c", "agentId": "claude", "parentId": 7, "notesSeenAt": "soon" }
                ] }
                """);

        SessionCatalog catalog = new SessionCatalog(config);

        assertEquals(4, catalog.list().size());
        for (SessionRecord r : catalog.list()) {
            assertNull(r.parentId(), r.id());
            assertEquals(0L, r.notesSeenAt(), r.id());
        }
        assertEquals(StartedBy.USER, catalog.find("a").orElseThrow().startedBy());
        assertEquals(StartedBy.AGENT, catalog.find("b").orElseThrow().startedBy(), "case-insensitive");
    }

    /** An index edited by hand, or written by a build with a bug: every chat stays, only the bad links go. */
    @Test
    void brokenLinksInTheIndexAreDroppedAndEveryChatKept() throws IOException {
        Files.createDirectories(index().getParent());
        Files.writeString(index(), """
                { "schemaVersion": 2, "sessions": [
                  { "id": "self", "agentId": "claude", "parentId": "self" },
                  { "id": "orphan", "agentId": "claude", "parentId": "ghost" },
                  { "id": "x", "agentId": "claude", "parentId": "y" },
                  { "id": "y", "agentId": "claude", "parentId": "x" },
                  { "id": "c1", "agentId": "claude" },
                  { "id": "c2", "agentId": "claude", "parentId": "c1" },
                  { "id": "c3", "agentId": "claude", "parentId": "c2" },
                  { "id": "c4", "agentId": "claude", "parentId": "c3" },
                  { "id": "c5", "agentId": "claude", "parentId": "c4" },
                  { "id": "z", "agentId": "claude", "parentId": "ring2" },
                  { "id": "ring1", "agentId": "claude", "parentId": "ring2" },
                  { "id": "ring2", "agentId": "claude", "parentId": "ring1" },
                  { "id": "arch", "agentId": "claude", "archived": true },
                  { "id": "kept", "agentId": "claude", "parentId": "arch" }
                ] }
                """);

        SessionCatalog catalog = new SessionCatalog(config);

        assertEquals(14, catalog.list().size(), "no chat is lost");
        assertNull(catalog.find("self").orElseThrow().parentId());
        assertNull(catalog.find("orphan").orElseThrow().parentId());
        assertEquals(
                1,
                (catalog.find("x").orElseThrow().hasParent() ? 1 : 0)
                        + (catalog.find("y").orElseThrow().hasParent() ? 1 : 0),
                "one link of the cycle goes");
        assertEquals(List.of("c1", "c2", "c3"), ids(catalog.family("c3")));
        assertNull(catalog.find("c4").orElseThrow().parentId(), "the first chat three levels down");
        assertEquals("c4", catalog.find("c5").orElseThrow().parentId(), "the chat under it keeps its link");
        assertEquals(3, catalog.family("z").size(), "a chat under a cycle stays under what is left of it");
        assertEquals("arch", catalog.find("kept").orElseThrow().parentId(), "an archived parent keeps its children");
        for (SessionRecord r : catalog.list()) {
            assertTrue(catalog.family(r.id()).contains(r), r.id());
        }
    }

    @Test
    void aRecordNormalisesItsLinkFields() {
        SessionRecord r = new SessionRecord(
                "r",
                "claude",
                null,
                "",
                null,
                null,
                null,
                "",
                SessionRecord.Status.IDLE,
                null,
                null,
                false,
                false,
                false,
                0,
                0,
                null,
                0,
                null,
                null,
                null,
                false,
                null,
                null,
                "not a valid id/",
                null,
                -1L);

        assertNull(r.parentId());
        assertFalse(r.hasParent());
        assertEquals(StartedBy.USER, r.startedBy());
        assertEquals(0L, r.notesSeenAt());
        assertEquals(StartedBy.AGENT, StartedBy.parse(" AGENT "));
        assertEquals(StartedBy.USER, StartedBy.parse(null));
        SessionRecord linked = r.withParent("p", StartedBy.AGENT).withNotesSeenAt(5L);
        assertEquals("p", linked.parentId());
        assertEquals(
                "p", linked.withTitle("t").withArchived(true).withUnread(true).parentId(), "every with… keeps it");
        assertEquals(5L, linked.withMerged(null, null).withPinned(true).notesSeenAt());
    }

    @Test
    void aRefusalSaysWhyInWords() {
        for (Refusal r : Refusal.values()) {
            assertFalse(r.reason().isBlank(), r.name());
        }
    }
}
