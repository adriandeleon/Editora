package com.editora.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.collections.ObservableList;

import com.editora.session.CatalogChats;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Chats list's rows from the session catalog ({@link CatalogChats}, {@link SessionCatalogs#chats}). In the config
 * package for {@link SharedConfig#setFxThreadForTest}.
 */
class CatalogChatsTest {

    @TempDir
    Path dir;

    private static SessionRecord chat(String acp, String folder, String title, long millis) {
        return SessionRecord.create("codex", folder, title, millis).withAcpSessionId(acp);
    }

    @Test
    void aRecordIsTheRowTheIdeResumes() {
        SessionRecord r = chat("acp-1", "/work/p", "Fix it", 1_700_000_999_999L);
        AgentSessionHistory.Entry e = CatalogChats.entryOf(r);
        assertEquals(new AgentSessionHistory.Entry("acp-1", "/work/p", "Fix it", 1_700_000_999L, "codex"), e);
        assertEquals(
                "/work/p-agent-x",
                CatalogChats.entryOf(r.withWorktree("/work/p-agent-x", "agent/x", "main"))
                        .cwd(),
                "a chat in its own worktree runs there");
        assertEquals("", CatalogChats.entryOf(chat("acp-2", "", "Private", 1)).cwd(), "a private folder's: none");
        assertNull(CatalogChats.entryOf(SessionRecord.create("codex", "/work/p", "Never ran", 1)));
    }

    @Test
    void archivedChatsAndOnesThatNeverRanAreNotListed() {
        List<SessionRecord> records = List.of(
                chat("b", "/p", "B", 300),
                chat("a", "/p", "A", 200).withArchived(true),
                SessionRecord.create("codex", "/p", "Not started", 250),
                chat("c", "/p", "C", 100));
        assertEquals(
                List.of("b", "c"),
                CatalogChats.entriesOf(records).stream()
                        .map(AgentSessionHistory.Entry::sessionId)
                        .toList(),
                "in the catalog's order");
    }

    @Test
    void theListFollowsTheCatalogAndIsOneForEveryWindow() throws Exception {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        shared.setFxThreadForTest(Runnable::run);
        Path folder = Files.createDirectories(dir.resolve("p"));
        try {
            List<ObservableList<AgentSessionHistory.Entry>> got = new ArrayList<>();
            SessionCatalogs.of(shared).chats(got::add);
            SessionCatalogs.of(shared).chats(got::add); // asked again while it is listed: in order, the same list
            Await.until(() -> got.size() == 2, "listed");
            assertSame(got.get(0), got.get(1));
            assertSame(got.get(0), SessionCatalogs.of(shared).chatsIfListed());
            ObservableList<AgentSessionHistory.Entry> list = got.get(0);
            assertTrue(list.isEmpty());

            SessionRecord r = chat("acp-1", folder.toString(), "Hello", System.currentTimeMillis());
            SessionCatalogs.of(shared).run(c -> c.add(r)).get(30, TimeUnit.SECONDS);
            assertEquals(List.of("acp-1"), list.stream().map(e -> e.sessionId()).toList());

            int[] events = {0};
            list.addListener((javafx.beans.InvalidationListener) obs -> events[0]++);
            SessionCatalogs.of(shared)
                    .run(c -> c.update(
                            r.id(),
                            x -> x.withStatus(SessionRecord.Status.WORKING).withUnread(true)))
                    .get(30, TimeUnit.SECONDS);
            assertEquals(0, events[0], "a status or unread change is not a change of the list");
            SessionCatalogs.of(shared).run(c -> c.archive(r.id(), true)).get(30, TimeUnit.SECONDS);
            assertTrue(list.isEmpty(), "archived");
            assertEquals(1, events[0]);
        } finally {
            assertTrue(shared.shutdown());
        }
    }
}
