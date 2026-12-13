package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javafx.event.Event;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Project;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sidebar's traps from the ADE UI/UX review of 2026-12-11: Backspace archived the selected session though the
 * letters typed went to the filter (W10); the archived view hid the sessions waiting on you (W9); a long branch pushed a
 * row's age past the "…" (W12); a first launch folded every project under All projects (V5).
 */
@Tag("fx")
class AdeSidebarTrapsFxTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir"), "ade-traps-test");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Every action the list asks for, as "verb title". */
    private static final class Recorded implements AdeSessionList.Actions {
        final List<String> calls = new ArrayList<>();

        @Override
        public void selected(@Nullable SessionRecord record) {}

        @Override
        public void open(SessionRecord record) {
            calls.add("open " + record.title());
        }

        @Override
        public void rename(SessionRecord record) {}

        @Override
        public void archive(SessionRecord record, boolean archived) {
            calls.add((archived ? "archive " : "unarchive ") + record.title());
        }

        @Override
        public void delete(SessionRecord record) {
            calls.add("delete " + record.title());
        }

        @Override
        public void togglePin(SessionRecord record) {}

        @Override
        public void toggleUnread(SessionRecord record) {}

        @Override
        public void newSession() {}
    }

    private static SessionRecord chat(String folder, String title, long minutesAgo) {
        return SessionRecord.create("claude", folder, title, NOW - minutesAgo * 60_000L);
    }

    private static KeyEvent pressed(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    private static KeyEvent typed(String c) {
        return new KeyEvent(KeyEvent.KEY_TYPED, c, "", KeyCode.UNDEFINED, false, false, false, false);
    }

    private static List<String> titles(AdeSessionList list) {
        return list.shownChats().stream().map(SessionRecord::title).toList();
    }

    /**
     * W10: type "par", Down to the first match, Backspace to fix the filter: the session was archived. Backspace edits
     * the filter while it has text and never archives; Delete still does.
     */
    @Test
    void backspaceInTheListEditsTheFilterAndNeverArchives() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Recorded actions = new Recorded();
            AdeSessionList sidebar = new AdeSessionList(actions, null);
            ListView<AdeSessionList.Row> list = FxTestSupport.field(sidebar, "list");
            TextField filter = FxTestSupport.field(sidebar, "filter");
            sidebar.setRecords(List.of(chat("/src/alpha", "parser", 1), chat("/src/alpha", "party", 2)));
            for (String c : List.of("p", "a", "r")) {
                Event.fireEvent(list, typed(c));
            }
            assertEquals("par", filter.getText());
            sidebar.move(1);
            assertEquals("parser", sidebar.selected().title());

            Event.fireEvent(list, pressed(KeyCode.BACK_SPACE));
            assertEquals(List.of(), actions.calls, "Backspace archived nothing");
            assertEquals("pa", filter.getText(), "it took the filter's last letter");

            filter.clear();
            sidebar.move(1);
            Event.fireEvent(list, pressed(KeyCode.BACK_SPACE));
            assertEquals(List.of(), actions.calls, "nor with the filter empty");

            Event.fireEvent(list, pressed(KeyCode.DELETE));
            assertEquals(1, actions.calls.size(), "Delete archives: " + actions.calls);
            assertTrue(actions.calls.getFirst().startsWith("archive "), actions.calls.toString());
        });
    }

    /**
     * W9 (decision 5): the archived view listed only the archived sessions; those waiting on you went too. Needs you
     * now stays on top in both views.
     */
    @Test
    void theArchivedViewKeepsNeedsYou() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionList sidebar = new AdeSessionList(new Recorded(), null);
            SessionRecord waiting = chat("/src/alpha", "waiting", 1).withStatus(SessionRecord.Status.NEEDS_YOU);
            sidebar.setRecords(List.of(
                    waiting,
                    chat("/src/alpha", "live", 2),
                    chat("/src/alpha", "gone", 3).withArchived(true)));
            assertEquals(List.of("waiting", "live"), titles(sidebar));

            sidebar.toggleArchived();
            assertTrue(sidebar.showsArchived());
            assertEquals(List.of("waiting", "gone"), titles(sidebar), "Needs you, then the archived sessions");
            AdeSessionList.Row first = sidebar.rows().getFirst();
            assertTrue(
                    first instanceof AdeSessionList.Group g && g.kind() == AdeSessionList.Kind.NEEDS_YOU,
                    "Needs you leads: " + first);

            sidebar.toggleArchived();
            assertFalse(sidebar.showsArchived());
            assertEquals(List.of("waiting", "live"), titles(sidebar));
        });
    }

    /**
     * W12, then P6: "Pinned · ⎇ branch · 3 minutes ago · Claude Code" put the age after a long branch, past the "…". A
     * long branch is cut in the middle, its start and end kept, so the age after it shows; pinned is a mark, and the
     * agent is named only while the rows use more than one.
     */
    @Test
    void aLongBranchIsCutInTheMiddleSoTheAgeAfterItShows() {
        String branch = "agent/trim-the-spaces-in-the-cart-totals-and-taxes";
        SessionRecord r = chat("/src/alpha", "t", 3).withPinned(true).withWorktree("/w/a", branch, "main");
        String line = AdeSessionList.detail(r, NOW);
        String age = AgentCoordinator.relativeTimeLabel((NOW - 3 * 60_000L) / 1000, NOW / 1000);
        assertTrue(line.endsWith(" · " + age), "the age after the branch: " + line);
        assertFalse(line.contains(tr("ade.session.pinned")), line);
        assertFalse(line.contains(branch), "the whole branch is in the tooltip, not the line: " + line);
        assertTrue(line.startsWith("agent/trim-t"), "its start: " + line);
        assertTrue(line.contains("-and-taxes"), "its end: " + line);
        assertTrue(line.contains("…"), line);
        assertFalse(line.contains(AcpAgentRegistry.AgentDef.CLAUDE.displayName()), line);
    }

    /**
     * V5: a first launch with IDE projects and no session folded them all under All projects, and the empty state did
     * not point there. While no project has a session, All projects is open; once one has, it folds as before.
     */
    @Test
    void allProjectsIsOpenWhileNoProjectHasASession() {
        Project shop = new Project("id-shop", "shop", ROOT.resolve("shop").toString());
        Project notes = new Project("id-notes", "notes", ROOT.resolve("notes").toString());
        AdeSessionList.Placed none =
                AdeSessionList.place(List.of(), new AdeProjects.Matcher(List.of(shop, notes)), Set.of());
        List<AdeSessionList.Row> rows = AdeSessionList.tree(none, null, false, Set.of(), Set.of(), false);
        AdeSessionList.Group all = (AdeSessionList.Group) rows.getFirst();
        assertEquals(AdeSessionList.Kind.ALL_PROJECTS, all.kind());
        assertFalse(all.collapsed(), "open: the projects are where a session starts");
        assertEquals(3, rows.size(), "both projects listed under it: " + rows);

        AdeSessionList.Placed some = AdeSessionList.place(
                List.of(chat(shop.root(), "work", 1)), new AdeProjects.Matcher(List.of(shop, notes)), Set.of());
        List<AdeSessionList.Row> later = AdeSessionList.tree(some, null, false, Set.of(), Set.of(), false);
        assertTrue(
                later.stream()
                        .anyMatch(r -> r instanceof AdeSessionList.Group g
                                && g.kind() == AdeSessionList.Kind.ALL_PROJECTS
                                && g.collapsed()),
                "a project with a session: the rest fold under All projects again: " + later);
    }
}
