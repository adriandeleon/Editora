package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import com.editora.config.Project;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sessions marked done in the sidebar's tree (G11 of docs/ade-ccd-gaps-2026-12-11.md), its pure part: they sort after
 * their group's other chats, pinned ones still first; Hide done leaves them out unless a filter is typed; and a tree
 * with done marks rebuilds as fast as one without.
 */
@Tag("fx") // AdeSessionList is a VBox: the toolkit is up before its class is loaded
class AdeSessionDoneTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-done-test");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static Project project(String name) {
        return new Project("id-" + name, name, ROOT.resolve(name).toString());
    }

    private static SessionRecord chat(Project p, String title, long minutesAgo) {
        return SessionRecord.create("claude", p.root(), title, NOW - minutesAgo * 60_000L);
    }

    private static AdeSessionList.Placed placed(List<SessionRecord> chats, List<Project> projects) {
        return AdeSessionList.place(chats, new AdeProjects.Matcher(projects), Set.of());
    }

    private static List<String> labels(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .map(row -> switch (row) {
                    case AdeSessionList.Group g -> "# " + g.name() + " (" + g.count() + ")";
                    case AdeSessionList.Item i ->
                        (i.nest().depth() > 0 ? "  " : "")
                                + (i.nest().muted() ? "~" : "")
                                + i.record().title();
                    case AdeSessionList.Proposed q -> "? " + q.proposal().title();
                })
                .toList();
    }

    private static List<String> tree(AdeSessionList.Placed placed, String filter, boolean hideDone) {
        return labels(AdeSessionList.tree(placed, filter, false, Set.of(), Set.of(), false, false, hideDone));
    }

    @Test
    void doneSessionsSortAfterTheOthersAndPinnedOnesStillLead() {
        Project p = project("P");
        List<SessionRecord> chats = List.of(
                chat(p, "newest, done", 1).withMarkedDone(true),
                chat(p, "new", 10),
                chat(p, "old", 50),
                chat(p, "pinned, done", 2).withPinned(true).withMarkedDone(true),
                chat(p, "pinned", 90).withPinned(true));
        assertEquals(
                List.of("# P (5)", "pinned", "pinned, done", "new", "old", "newest, done"),
                tree(placed(chats, List.of(p)), null, false));
    }

    @Test
    void hideDoneLeavesThemOutAndATypedFilterStillFindsThem() {
        Project p = project("P");
        List<SessionRecord> chats = List.of(chat(p, "parser fix", 1).withMarkedDone(true), chat(p, "docs", 2));
        AdeSessionList.Placed placed = placed(chats, List.of(p));
        assertEquals(List.of("# P (1)", "docs"), tree(placed, null, true));
        assertEquals(List.of("# P (1)", "parser fix"), tree(placed, "pars", true), "the filter finds a done session");
        assertEquals(
                List.of("# P (1)", "parser fix"),
                labels(AdeSessionList.tree(
                        AdeSessionList.place(
                                List.of(chats.get(0).withArchived(true)),
                                new AdeProjects.Matcher(List.of(p)),
                                Set.of()),
                        null,
                        true,
                        Set.of(),
                        Set.of(),
                        false,
                        false,
                        true)),
                "the archived view lists its done sessions");
    }

    @Test
    void aDoneTopChatStaysMutedForASideSessionThatIsNotDone() {
        Project p = project("P");
        SessionRecord top = chat(p, "top", 5).withMarkedDone(true);
        SessionRecord child = chat(p, "child", 3).withParent(top.id(), SessionRecord.StartedBy.USER);
        SessionRecord doneChild = chat(p, "done child", 4)
                .withParent(top.id(), SessionRecord.StartedBy.USER)
                .withMarkedDone(true);
        AdeSessionList.Placed placed = placed(List.of(top, child, doneChild), List.of(p));
        assertEquals(List.of("# P (3)", "top", "  child", "  done child"), tree(placed, null, false));
        assertEquals(List.of("# P (2)", "~top", "  child"), tree(placed, null, true));
    }

    /**
     * The perf rule of docs/ade-projects.md, with a third of the chats done and Hide done on and off: the rebuild stays
     * inside a quarter of a frame, as the plain tree's does ({@link AdeSessionListTest}).
     */
    @Test
    void fiftyProjectsAndFiveHundredChatsWithDoneMarksRebuildWithinAFrame() {
        List<Project> projects = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            projects.add(project("project-" + i));
        }
        List<SessionRecord> chats = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            SessionRecord r = chat(projects.get(i % 40), "chat " + i, i);
            chats.add(i % 3 == 0 ? r.withMarkedDone(true) : i % 25 == 1 ? r.withPinned(true) : r);
        }
        AdeSessionList.Placed placed = AdeSessionList.place(
                chats,
                new AdeProjects.Matcher(projects),
                Set.of(projects.get(45).id()));
        long[] runs = new long[41];
        for (int i = 0; i < runs.length; i++) {
            long start = System.nanoTime();
            AdeSessionList.tree(placed, null, false, Set.of(), Set.of(), false, false, i % 2 == 0);
            runs[i] = System.nanoTime() - start;
        }
        Arrays.sort(runs);
        long median = runs[runs.length / 2];
        System.out.printf("PERF-BUDGET ade_sidebar.tree_50x500_done_us=%d%n", median / 1_000);
        assertTrue(median < 4_000_000L, "a rebuild takes " + median / 1_000 + " µs, over a quarter of a frame");
    }
}
