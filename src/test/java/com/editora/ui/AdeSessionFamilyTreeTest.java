package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import com.editora.config.Project;
import com.editora.session.SessionRecord;
import com.editora.session.SessionRecord.StartedBy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's families of side sessions, the pure part of the tree (docs/ade-side-sessions.md, "The sidebar"): a
 * side session lists one indent under the chat that heads its family, folds with it, lifts into Needs you naming its
 * parent, and leads the filter to its top chat; and what a rebuild costs with 500 chats in 100 families.
 * {@link AdeSideSessionsFxTest} drives the list itself.
 */
@Tag("fx") // AdeSessionList is a VBox: the toolkit is up before its class is loaded
class AdeSessionFamilyTreeTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-family-test");
    private static final Project EDITORA =
            new Project("id-Editora", "Editora", ROOT.resolve("Editora").toString());

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SessionRecord chat(String title, long minutesAgo) {
        return SessionRecord.create("claude", EDITORA.root(), title, NOW - minutesAgo * 60_000L);
    }

    private static SessionRecord child(SessionRecord parent, String title, long minutesAgo) {
        return chat(title, minutesAgo).withParent(parent.id(), StartedBy.USER);
    }

    private static List<AdeSessionList.Row> tree(List<SessionRecord> chats, String filter, Set<String> collapsed) {
        AdeSessionList.Placed placed = AdeSessionList.place(chats, new AdeProjects.Matcher(List.of(EDITORA)), Set.of());
        return AdeSessionList.tree(placed, filter, false, Set.of(), collapsed, false);
    }

    /** Chats as their titles, indented per depth; a family's head as "▾ title ⑂N" ("▸" when folded). */
    private static List<String> labels(List<AdeSessionList.Row> rows) {
        List<String> out = new ArrayList<>();
        for (AdeSessionList.Row row : rows) {
            if (row instanceof AdeSessionList.Item i) {
                AdeSessionList.Nest n = i.nest();
                String title = n.lifted()
                        ? n.parent() + " › " + i.record().title()
                        : i.record().title();
                if (n.heads()) {
                    title = (n.folded() ? "▸ " : "▾ ") + title + " ⑂" + n.children();
                }
                if (!n.lifted() && n.parent() != null) {
                    title = title + " (from " + n.parent() + ")";
                }
                out.add("  ".repeat(n.depth()) + title);
            } else {
                out.add("# " + ((AdeSessionList.Group) row).name());
            }
        }
        return out;
    }

    private static AdeSessionList.Item item(List<AdeSessionList.Row> rows, String title) {
        for (AdeSessionList.Row row : rows) {
            if (row instanceof AdeSessionList.Item i && i.record().title().equals(title)) {
                return i;
            }
        }
        throw new AssertionError("no row " + title);
    }

    @Test
    void sideSessionsListOneIndentUnderTheirTopChatNewestFirstWithGrandchildrenUnderTheirParent() {
        SessionRecord top = chat("refactor parser", 30);
        SessionRecord older = child(top, "write tests", 20);
        SessionRecord newer = child(top, "update docs", 5);
        SessionRecord grand = child(older, "fix one test", 10);
        SessionRecord alone = chat("other chat", 8);
        List<AdeSessionList.Row> rows = tree(List.of(top, older, newer, grand, alone), null, Set.of());
        assertEquals(
                List.of(
                        "# Editora",
                        "▾ refactor parser ⑂3",
                        "  update docs",
                        "  write tests",
                        "  fix one test",
                        "other chat"),
                labels(rows),
                "the family leads: its newest member is newer than the other chat; one indent for every member");
        assertEquals(5, ((AdeSessionList.Group) rows.get(0)).count(), "the heading counts every chat");
    }

    @Test
    void aFoldedFamilyHidesItsSideSessionsAndShowsTheMostUrgentDot() {
        SessionRecord top = chat("top", 30);
        SessionRecord working = child(top, "busy", 5).withStatus(SessionRecord.Status.WORKING);
        SessionRecord idle = child(top, "idle", 6);
        Set<String> folded = Set.of(AdeSessionList.familyKey(top.id()));
        List<AdeSessionList.Row> rows = tree(List.of(top, working, idle), null, folded);
        assertEquals(List.of("# Editora", "▸ top ⑂2"), labels(rows));
        AdeSessionList.Nest n = item(rows, "top").nest();
        assertEquals(1, n.working());
        assertEquals(AdeRowMarks.Dot.WORKING, n.urgent(), "a folded family with a working member shows working");

        List<AdeSessionList.Row> open = tree(List.of(top, working, idle), null, Set.of());
        assertNull(item(open, "top").nest().urgent(), "unfolded, each row shows its own dot");
    }

    @Test
    void aSideSessionWaitingOnYouLiftsIntoNeedsYouNamingItsParentAndStillCountsInTheBadge() {
        SessionRecord top = chat("parent chat", 30);
        SessionRecord waiting = child(top, "needs approval", 5).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord quiet = child(top, "quiet", 6);
        List<AdeSessionList.Row> rows = tree(List.of(top, waiting, quiet), null, Set.of());
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.needsYou"),
                        "parent chat › needs approval",
                        "# Editora",
                        "▾ parent chat ⑂2",
                        "  quiet"),
                labels(rows));
        assertEquals("Editora", item(rows, "needs approval").place(), "the lifted row names its project too");

        List<AdeSessionList.Row> folded =
                tree(List.of(top, waiting, quiet), null, Set.of(AdeSessionList.familyKey(top.id())));
        assertEquals(
                AdeRowMarks.Dot.NEEDS_YOU, item(folded, "parent chat").nest().urgent(), "waiting beats working");
    }

    @Test
    void aTopChatInNeedsYouLeavesItsSideSessionsListedUnderItsProjectSayingWhose() {
        SessionRecord top = chat("asks you", 30).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord kid = child(top, "kid", 5);
        List<AdeSessionList.Row> rows = tree(List.of(top, kid), null, Set.of());
        assertEquals(
                List.of("# " + tr("ade.sessions.needsYou"), "asks you", "# Editora", "kid (from asks you)"),
                labels(rows));
    }

    @Test
    void theFilterShowsAMatchingSideSessionUnderItsMutedTopChatAndOpensAFoldedFamily() {
        SessionRecord top = chat("refactor parser", 30);
        SessionRecord hit = child(top, "lexer tokens", 5);
        SessionRecord miss = child(top, "docs", 6);
        Set<String> folded = Set.of(AdeSessionList.familyKey(top.id()));
        List<AdeSessionList.Row> rows = tree(List.of(top, hit, miss), "lexer", folded);
        assertEquals(List.of("# Editora", "▾ refactor parser ⑂1", "  lexer tokens"), labels(rows));
        assertTrue(item(rows, "refactor parser").nest().muted(), "shown only for its side session");

        List<AdeSessionList.Row> self = tree(List.of(top, hit, miss), "parser", folded);
        assertEquals(
                List.of("# Editora", "▾ refactor parser ⑂2", "  lexer tokens", "  docs"),
                labels(self),
                "a top chat that matches shows its whole family, unfolded while filtering");
        assertFalse(item(self, "refactor parser").nest().muted());
    }

    @Test
    void aSideSessionOfAnArchivedChatListsAtTheTopSayingWhose() {
        SessionRecord top = chat("old parent", 30).withArchived(true);
        SessionRecord kid = child(top, "still going", 5);
        List<AdeSessionList.Row> rows = tree(List.of(top, kid), null, Set.of());
        assertEquals(List.of("# Editora", "still going (from old parent)"), labels(rows));
    }

    @Test
    void aChatWithNoFamilyIsDrawnAsBefore() {
        List<AdeSessionList.Row> rows = tree(List.of(chat("plain", 1)), null, Set.of());
        assertEquals(AdeSessionList.Nest.NONE, item(rows, "plain").nest());
        assertFalse(AdeSessionList.Nest.NONE.heads());
    }

    /**
     * The perf rule of docs/ade-side-sessions.md: with 50 projects and 500 chats, 100 of them heading a family of
     * four, a rebuild of the tree stays inside a quarter of a frame, as it does with no family (AdeSessionListTest).
     */
    @Test
    void fiveHundredChatsInAHundredFamiliesRebuildWithinAFrame() {
        List<Project> projects = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            projects.add(new Project(
                    "id-p" + i, "project-" + i, ROOT.resolve("project-" + i).toString()));
        }
        List<SessionRecord> chats = new ArrayList<>();
        SessionRecord top = null;
        for (int i = 0; i < 500; i++) {
            Project p = projects.get(i % 40);
            SessionRecord r = SessionRecord.create("claude", p.root(), "chat " + i, NOW - i * 60_000L);
            if (i % 5 == 0) {
                top = r;
            } else if (top != null && i % 5 <= 3) {
                r = r.withParent(top.id(), StartedBy.USER);
            }
            chats.add(i % 25 == 1 ? r.withStatus(SessionRecord.Status.NEEDS_YOU) : r);
        }
        AdeProjects.Matcher matcher = new AdeProjects.Matcher(projects);
        AdeSessionList.Placed placed =
                AdeSessionList.place(chats, matcher, Set.of(projects.get(45).id()));
        long[] runs = new long[41];
        List<AdeSessionList.Row> rows = List.of();
        for (int i = 0; i < runs.length; i++) {
            long start = System.nanoTime();
            rows = AdeSessionList.tree(placed, i % 2 == 0 ? null : "chat 4", false, Set.of(), Set.of(), false);
            runs[i] = System.nanoTime() - start;
        }
        Arrays.sort(runs);
        long median = runs[runs.length / 2];
        System.out.printf("PERF-BUDGET ade_sidebar.tree_50x500_families_us=%d%n", median / 1_000);
        assertTrue(median < 4_000_000L, "a rebuild takes " + median / 1_000 + " µs, over a quarter of a frame");
        assertFalse(rows.isEmpty());
    }
}
