package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import com.editora.config.PathDisplay;
import com.editora.config.Project;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's project tree, its pure part (docs/ade-projects.md, section 1, decisions 1–4): the order of the
 * groups, the order and counts of their chats, the folds and the filter; and what a rebuild costs with 50 projects and
 * 500 chats. {@link AdeSessionListFxTest} drives the list itself.
 */
@Tag("fx") // AdeSessionList is a VBox: the toolkit is up before its class is loaded
class AdeSessionListTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-tree-test");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static Project project(String name) {
        return new Project("id-" + name, name, ROOT.resolve(name).toString());
    }

    private static SessionRecord chat(Project p, String title, long minutesAgo) {
        return chat(p.root(), title, minutesAgo);
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static AdeSessionList.Placed placed(List<SessionRecord> chats, List<Project> projects, String... open) {
        return AdeSessionList.place(chats, new AdeProjects.Matcher(projects), Set.of(open));
    }

    private static List<AdeSessionList.Row> tree(AdeSessionList.Placed placed) {
        return AdeSessionList.tree(placed, null, false, Set.of(), Set.of(), false);
    }

    /** Headings as "# name (count)" with "▸" when folded and "  " when nested; chats as their titles. */
    private static List<String> labels(List<AdeSessionList.Row> rows) {
        return rows.stream()
                .map(row -> switch (row) {
                    case AdeSessionList.Group g ->
                        (g.nested() ? "  " : "") + (g.collapsed() ? "▸ " : "# ") + g.name() + " (" + g.count() + ")";
                    case AdeSessionList.Item i ->
                        i.place() == null ? i.record().title() : i.record().title() + " @ " + i.place();
                    case AdeSessionList.Proposed p ->
                        "  proposed " + p.proposal().title();
                })
                .toList();
    }

    @Test
    void projectsInUseComeFirstThenAllProjectsThenOtherFoldersThenNoProject() {
        Project editora = project("Editora");
        Project torrenta = project("Torrenta");
        Project idle = project("Idle");
        Project zeta = project("Zeta");
        String scratch = ROOT.resolve("scratch").toString();
        List<SessionRecord> chats = List.of(
                chat(torrenta, "bump gradle", 30),
                chat(editora, "catalog wording", 5),
                chat(editora, "rewind wording", 50),
                chat(editora.root() + "/docs", "a subfolder", 60),
                chat(scratch, "demo", 1),
                chat("", "ask about jpms", 2));
        List<AdeSessionList.Row> rows = tree(placed(chats, List.of(zeta, torrenta, editora, idle)));
        assertEquals(
                List.of(
                        "# Editora (3)",
                        "catalog wording",
                        "rewind wording",
                        "a subfolder",
                        "# Torrenta (1)",
                        "bump gradle",
                        "▸ " + tr("ade.sessions.allProjects", 2) + " (2)",
                        "# " + tr("ade.sessions.otherFolders") + " (1)",
                        "# " + PathDisplay.collapseHome(scratch) + " (1)",
                        "demo",
                        "# " + tr("ade.sessions.noProject") + " (1)",
                        "ask about jpms"),
                labels(rows));
        AdeSessionList.Group editoraHeading = (AdeSessionList.Group) rows.getFirst();
        assertEquals(AdeSessionList.Kind.PROJECT, editoraHeading.kind());
        assertEquals(editora.id(), editoraHeading.projectId());
        assertEquals(editora.root(), editoraHeading.folder());
        assertEquals("p:" + editora.id(), editoraHeading.key());
    }

    @Test
    void allProjectsListsTheRestByNameWhenOpenedAndAnOpenProjectIsInUse() {
        Project editora = project("Editora");
        Project beta = project("beta");
        Project alpha = project("Alpha");
        Project open = project("Open");
        AdeSessionList.Placed placed =
                placed(List.of(chat(editora, "work", 1)), List.of(editora, beta, open, alpha), open.id());
        assertEquals(
                List.of(
                        "# Editora (1)",
                        "work",
                        "# Open (0)",
                        "# " + tr("ade.sessions.allProjects", 2) + " (2)",
                        "  # Alpha (0)",
                        "  # beta (0)"),
                labels(AdeSessionList.tree(placed, null, false, Set.of(), Set.of(), true)),
                "decision 1: a project with an open IDE window shows; the rest wait under All projects, by name");
    }

    @Test
    void theNewestActivityLeadsAndAnOpenProjectWinsATie() {
        Project a = project("A");
        Project b = project("B");
        Project c = project("C");
        Project d = project("D");
        List<SessionRecord> chats = List.of(chat(a, "a", 10), chat(b, "b", 10), chat(c, "c", 1));
        assertEquals(
                List.of("# C (1)", "c", "# B (1)", "b", "# A (1)", "a", "# D (0)"),
                labels(tree(placed(chats, List.of(a, b, c, d), b.id(), d.id()))));
    }

    @Test
    void aChatWaitingOnYouIsLiftedIntoNeedsYouNamingItsProjectAndStillCounts() {
        Project editora = project("Editora");
        Project torrenta = project("Torrenta");
        SessionRecord waiting = chat(editora, "fix the flaky test", 3).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord failed = chat(torrenta, "bump gradle", 1)
                .withStatus(SessionRecord.Status.FAILED)
                .withUnread(true);
        SessionRecord asking = chat(ROOT.resolve("untrusted").toString(), "new one", 2);
        SessionRecord done = chat(editora, "catalog wording", 5).withStatus(SessionRecord.Status.DONE);
        AdeSessionList.Placed placed = placed(List.of(waiting, failed, asking, done), List.of(editora, torrenta));
        List<AdeSessionList.Row> rows = AdeSessionList.tree(
                placed, null, false, Set.of(asking.id()), Set.of("p:" + editora.id(), "p:" + torrenta.id()), false);
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.needsYou") + " (3)",
                        "bump gradle @ Torrenta",
                        "new one @ untrusted",
                        "fix the flaky test @ Editora",
                        "▸ Torrenta (1)",
                        "▸ Editora (2)",
                        "# " + tr("ade.sessions.otherFolders") + " (1)",
                        "# "
                                + PathDisplay.collapseHome(
                                        ROOT.resolve("untrusted").toString()) + " (1)"),
                labels(rows),
                "decision 3: Needs you sits on top while its chats' projects are folded; the counts keep them");
    }

    /**
     * #2255 review, P2: a failed chat waits on you until it is seen; once shown (no longer unread) it lists under its
     * project with its glyph, so an old failure does not sit on top for good.
     */
    @Test
    void aFailedChatOnceShownListsUnderItsProject() {
        Project torrenta = project("Torrenta");
        SessionRecord unseen = chat(torrenta, "unseen failure", 1)
                .withStatus(SessionRecord.Status.FAILED)
                .withUnread(true);
        SessionRecord seen = chat(torrenta, "seen failure", 2).withStatus(SessionRecord.Status.FAILED);
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.needsYou") + " (1)",
                        "unseen failure @ Torrenta",
                        "# Torrenta (2)",
                        "seen failure"),
                labels(tree(placed(List.of(unseen, seen), List.of(torrenta)))));
        assertFalse(AdeSessionList.wantsYou(seen, Set.of()));
        assertTrue(AdeSessionList.wantsYou(unseen, Set.of()));
    }

    /**
     * #2255 review, P1: a remote project ({@code sftp://} root) is no heading, not even under All projects: the ADE runs
     * no chat on a remote host, and its root is no local path.
     */
    @Test
    void aRemoteProjectIsNoHeading() {
        Project editora = project("Editora");
        Project remote = new Project("id-remote", "Remote", "sftp://dev@example.invalid:22/srv/app");
        List<AdeSessionList.Row> rows = AdeSessionList.tree(
                placed(List.of(chat(editora, "work", 1)), List.of(remote, editora), remote.id()),
                null,
                false,
                Set.of(),
                Set.of(),
                true);
        assertEquals(List.of("# Editora (1)", "work"), labels(rows), "no Remote, and no All projects for it");
    }

    @Test
    void pinnedChatsLeadTheirProjectThenTheNewest() {
        Project p = project("P");
        List<SessionRecord> chats = List.of(
                chat(p, "old", 50),
                chat(p, "new", 10),
                chat(p, "pinned old", 90).withPinned(true));
        assertEquals(List.of("# P (3)", "pinned old", "new", "old"), labels(tree(placed(chats, List.of(p)))));
    }

    @Test
    void aFoldedHeadingKeepsItsCountAndATypedFilterOpensIt() {
        Project p = project("Editora");
        List<SessionRecord> chats = List.of(chat(p, "parser", 1), chat(p, "docs", 2));
        AdeSessionList.Placed placed = placed(chats, List.of(p));
        Set<String> folded = Set.of("p:" + p.id());
        assertEquals(
                List.of("▸ Editora (2)"), labels(AdeSessionList.tree(placed, null, false, Set.of(), folded, false)));
        assertEquals(
                List.of("# Editora (1)", "parser"),
                labels(AdeSessionList.tree(placed, "PARS", false, Set.of(), folded, false)),
                "a match is never hidden by a fold");
    }

    @Test
    void theFilterMatchesAProjectsNameAndShowsAllItsChats() {
        Project editora = project("Editora");
        Project torrenta = project("Torrenta");
        Project quiet = project("Quietude");
        List<SessionRecord> chats =
                List.of(chat(editora, "parser", 1), chat(editora, "docs", 2), chat(torrenta, "editor colours", 3));
        AdeSessionList.Placed placed = placed(chats, List.of(editora, torrenta, quiet));
        assertEquals(
                List.of("# Editora (2)", "parser", "docs", "# Torrenta (1)", "editor colours"),
                labels(AdeSessionList.tree(placed, "edito", false, Set.of(), Set.of(), false)));
        assertEquals(
                List.of("# " + tr("ade.sessions.allProjects", 1) + " (1)", "  # Quietude (0)"),
                labels(AdeSessionList.tree(placed, "quiet", false, Set.of(), Set.of(), false)),
                "the filter searches All projects too, and opens it");
    }

    @Test
    void theArchivedViewHasNoNeedsYouAndNoProjectWithoutArchivedChats() {
        Project p = project("Editora");
        Project open = project("Open");
        SessionRecord gone = chat(p, "gone", 1).withArchived(true).withStatus(SessionRecord.Status.FAILED);
        AdeSessionList.Placed placed = placed(List.of(gone, chat(p, "live", 2)), List.of(p, open), open.id());
        assertEquals(
                List.of("# Editora (1)", "gone"),
                labels(AdeSessionList.tree(placed, null, true, Set.of(), Set.of(), false)));
    }

    @Test
    void decision4ARemovedProjectsChatsStayUnderOtherFolders() {
        Project p = project("Editora");
        List<SessionRecord> chats = List.of(chat(p, "history", 1));
        assertEquals(List.of("# Editora (1)", "history"), labels(tree(placed(chats, List.of(p)))));
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.otherFolders") + " (1)",
                        "# " + PathDisplay.collapseHome(p.root()) + " (1)",
                        "history"),
                labels(tree(placed(chats, List.of()))),
                "nothing archived, nothing written: the chat only changes heading");
    }

    @Test
    void upAndDownStopAtChatsAndAtHeadingsThatShowNoChat() {
        Project a = project("A");
        Project b = project("B");
        Project c = project("C");
        SessionRecord waiting = chat(c, "waiting", 1).withStatus(SessionRecord.Status.NEEDS_YOU);
        List<AdeSessionList.Row> rows = AdeSessionList.tree(
                placed(List.of(chat(a, "a", 2), chat(b, "b", 3), waiting), List.of(a, b, c)),
                null,
                false,
                Set.of(),
                Set.of("p:" + b.id()),
                false);
        // Needs you, waiting, C (its only chat lifted), A, a, B (folded)
        List<Boolean> stops = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            stops.add(AdeSessionList.isStop(rows, i));
        }
        assertEquals(
                List.of(
                        "# " + tr("ade.sessions.needsYou") + " (1)",
                        "waiting @ C",
                        "# C (1)",
                        "# A (1)",
                        "a",
                        "▸ B (1)"),
                labels(rows));
        assertEquals(List.of(false, true, true, false, true, true), stops);
    }

    /**
     * The perf rule of docs/ade-projects.md: with 50 projects and 500 chats a rebuild of the tree stays well inside a
     * frame (16 ms), and the chats are placed once per change, not per rebuild. Times on a shared runner wobble, so the
     * budget is the median of many runs and a quarter of the frame.
     */
    @Test
    void fiftyProjectsAndFiveHundredChatsRebuildWithinAFrame() {
        List<Project> projects = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            projects.add(project("project-" + i));
        }
        List<SessionRecord> chats = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            Project p = projects.get(i % 40); // ten projects without chats wait under All projects
            SessionRecord r = chat(i % 7 == 0 ? p.root() + "/sub" : p.root(), "chat " + i, i);
            chats.add(i % 25 == 0 ? r.withStatus(SessionRecord.Status.NEEDS_YOU) : r);
        }
        AdeProjects.Matcher matcher = new AdeProjects.Matcher(projects);
        long placeStart = System.nanoTime();
        AdeSessionList.Placed placed =
                AdeSessionList.place(chats, matcher, Set.of(projects.get(45).id()));
        long placeNanos = System.nanoTime() - placeStart;
        assertTrue(matcher.resolved() <= 80, "each folder resolved once: " + matcher.resolved());

        long[] runs = new long[41];
        List<AdeSessionList.Row> rows = List.of();
        for (int i = 0; i < runs.length; i++) {
            long start = System.nanoTime();
            rows = AdeSessionList.tree(placed, i % 2 == 0 ? null : "chat 4", false, Set.of(), Set.of(), false);
            runs[i] = System.nanoTime() - start;
        }
        Arrays.sort(runs);
        long median = runs[runs.length / 2];
        System.out.printf(
                "PERF-BUDGET ade_sidebar.tree_50x500_us=%d place_us=%d%n", median / 1_000, placeNanos / 1_000);
        assertTrue(median < 4_000_000L, "a rebuild takes " + median / 1_000 + " µs, over a quarter of a frame");
        assertFalse(rows.isEmpty());

        // A second place on an unchanged project list looks up no folder again.
        int before = matcher.resolved();
        AdeSessionList.place(chats, matcher, Set.of());
        assertEquals(before, matcher.resolved(), "the matcher kept every folder it had placed");
    }
}
