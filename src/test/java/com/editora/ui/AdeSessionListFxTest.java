package com.editora.ui;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.editora.agent.AcpAgentRegistry;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE sidebar's rows (docs/ade-sessions.md, "The sidebar"): chats grouped by project folder, the group used last
 * first, pinned chats first in a group, the filter, the archived view, a distinct glyph per state and the second line.
 * Its pure parts; {@link AdeSessionsFxTest} drives the list itself.
 */
@Tag("fx") // AdeSessionList is a VBox: the toolkit is up before its class is loaded
class AdeSessionListFxTest {

    private static final long NOW = 1_800_000_000_000L;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static List<String> labels(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .map(row -> switch (row) {
                    case AdeSessionList.Group g -> "# " + g.name();
                    case AdeSessionList.Item i -> i.record().title();
                })
                .toList();
    }

    @Test
    void chatsAreGroupedByFolderTheGroupUsedLastFirstAndPinnedFirstInAGroup() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "old alpha", 50),
                chat("/src/beta", "beta", 5),
                chat("/src/alpha", "new alpha", 10),
                chat("/src/alpha", "pinned alpha", 90).withPinned(true));
        assertEquals(
                List.of("# beta", "beta", "# alpha", "pinned alpha", "new alpha", "old alpha"),
                labels(AdeSessionList.rows(all, null, false)));
    }

    @Test
    void theFilterMatchesTitleFolderOrBranchInAnyCase() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "Fix the parser", 1),
                chat("/src/beta", "docs", 2),
                chat("/src/gamma", "other", 3).withWorktree("/w/g", "feat/Parser-speed", "master"));
        assertEquals(
                List.of("# alpha", "Fix the parser", "# gamma", "other"),
                labels(AdeSessionList.rows(all, "  PARSER ", false)));
        assertEquals(List.of("# beta", "docs"), labels(AdeSessionList.rows(all, "beta", false)));
        assertTrue(AdeSessionList.rows(all, "nothing like it", false).isEmpty());
    }

    @Test
    void archivedChatsShowOnlyInTheArchivedView() {
        List<SessionRecord> all = List.of(
                chat("/src/alpha", "live", 1), chat("/src/alpha", "gone", 2).withArchived(true));
        assertEquals(List.of("# alpha", "live"), labels(AdeSessionList.rows(all, null, false)));
        assertEquals(List.of("# alpha", "gone"), labels(AdeSessionList.rows(all, null, true)));
    }

    @Test
    void aChatWithNoFolderIsUnderItsOwnHeading() {
        List<AdeSessionList.Row> rows = AdeSessionList.rows(List.of(chat("", "scratch", 1)), null, false);
        AdeSessionList.Group heading = (AdeSessionList.Group) rows.get(0);
        assertEquals("", heading.folder());
        assertFalse(heading.name().isBlank());
        assertEquals("alpha", AdeSessionList.folderName("/src/alpha"));
    }

    @Test
    void eachBusyStateHasItsOwnGlyph() {
        Set<String> seen = new HashSet<>();
        for (SessionRecord.Status s : EnumSet.complementOf(EnumSet.of(SessionRecord.Status.IDLE))) {
            String glyph = AdeSessionList.glyph(s);
            assertFalse(glyph.isEmpty(), s + " shows a glyph");
            assertTrue(seen.add(glyph), s + " has a glyph of its own, not colour alone");
        }
        assertEquals("", AdeSessionList.glyph(SessionRecord.Status.IDLE));
    }

    @Test
    void theSecondLineSaysPinnedBranchAgeAndAgent() {
        SessionRecord r = chat("/src/alpha", "t", 3).withPinned(true).withWorktree("/w/a", "feat/x", "master");
        String line = AdeSessionList.detail(r, NOW);
        assertTrue(line.contains("⎇ feat/x"), line);
        assertTrue(line.endsWith(AcpAgentRegistry.AgentDef.CLAUDE.displayName()), line);
        String plain = AdeSessionList.detail(chat("/src/alpha", "t", 3), NOW);
        assertFalse(plain.contains("⎇"), plain);
        assertTrue(line.length() > plain.length(), "pinned and the branch add to the line");
    }
}
