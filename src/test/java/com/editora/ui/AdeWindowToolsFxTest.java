package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.mcp.McpChats;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The window tools of an ADE session's agent (docs/ade-side-sessions.md, "As built (G7)"), in a real ADE window, called
 * as the agent's MCP relay or the Editora Agent calls them ({@code AdeSessionTools.forChat}): {@code set_title} renames
 * and says so, and a name the user gave stays; {@code show_pane} shows the pane, leaves the keyboard in the composer,
 * and is refused for a session not on screen; {@code mark_chapter} adds the divider and the header's Chapters list;
 * {@code propose_session} adds the card and the sidebar's Proposed row, and Start starts the side session; the view
 * commands keep the session's view.
 */
@Tag("fx")
class AdeWindowToolsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        Files.writeString(project.resolve("A.java"), "class A {\n  int a;\n  int b;\n}\n");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = () -> {});
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.catalog()
                        .find(id)
                        .map(r -> r.status() != SessionRecord.Status.WORKING)
                        .orElse(false)),
                "the first turn ended");
        return id;
    }

    private static SessionRecord record(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.catalog().find(id).orElseThrow());
    }

    private static boolean hasLine(AdeSessions sessions, String id, String text) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().entries().stream()
                .anyMatch(e -> e instanceof TranscriptEvent.Line l && l.text().equals(text)));
    }

    @Test
    void setTitleRenamesAndSaysSoButANameTheUserGaveStays() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools.forChat(id));

        McpChats.Reply<String> renamed = tools.setTitle("Fix the parser");
        assertEquals("renamed", renamed.value(), String.valueOf(renamed.refusal()));
        Await.until(
                () -> onFx(
                        () -> sessions.catalog().find(id).orElseThrow().title().equals("Fix the parser")),
                "renamed");
        assertTrue(hasLine(sessions, id, tr("ade.title.renamed", "Fix the parser")), "the transcript says so");
        assertFalse(record(sessions, id).titleSetByUser(), "the agent's name is not the user's");
        assertEquals("unchanged", tools.setTitle("Fix the parser").value());

        FxTestSupport.runOnFx(
                () -> sessions.retitle(sessions.catalog().find(id).orElseThrow(), "Mine", true)); // Rename's path
        Await.until(() -> onFx(() -> record(sessions, id).titleSetByUser()), "named by hand");
        McpChats.Reply<String> kept = tools.setTitle("Something else");
        assertNull(kept.value());
        assertTrue(String.valueOf(kept.refusal()).contains("by hand"), kept.refusal());
        assertEquals("Mine", record(sessions, id).title());
        FxTestSupport.runOnFx(() -> sessions.retitle(sessions.catalog().find(id).orElseThrow(), "Agent's", false));
        assertEquals("Mine", record(sessions, id).title(), "the window's own agent path checks too");
    }

    @Test
    void showPaneShowsItKeepsTheKeyboardAndOnlyForTheSessionOnScreen() throws Exception {
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "one");
        McpChats.Sessions firstTools = FxTestSupport.callOnFx(() -> sessions.sessionTools.forChat(first));
        FxTestSupport.runOnFx(() -> sessions.composer().focusInput());
        OnFx.pulses(1);
        Node keys = FxTestSupport.callOnFx(() -> sessions.composer().getScene().getFocusOwner());
        assertNotNull(keys);

        McpChats.Reply<String> shown = firstTools.showPane("files", "A.java", 3);
        assertNotNull(shown.value(), String.valueOf(shown.refusal()));
        AdePanes panes = FxTestSupport.callOnFx(() -> (AdePanes) sessions.panes());
        assertEquals("files", FxTestSupport.callOnFx(panes::shown));
        assertEquals(
                keys,
                FxTestSupport.callOnFx(() -> sessions.composer().getScene().getFocusOwner()),
                "the keyboard stays");

        assertTrue(
                String.valueOf(firstTools.showPane("files", "../outside.txt", 0).refusal())
                        .contains("No such file"));
        assertNotNull(firstTools.showPane("run", null, 0).value());
        assertEquals("runTest", FxTestSupport.callOnFx(panes::shown), "run is the Run pane");

        String second = startChat(sessions, "two"); // now on screen
        assertEquals(second, FxTestSupport.callOnFx(sessions::shownId));
        assertNull(FxTestSupport.callOnFx(panes::shown), "a new session starts with the pane closed (P7)");
        McpChats.Reply<String> elsewhere = firstTools.showPane("diff", null, 0);
        assertNull(elsewhere.value(), "a session not on screen shows nothing");
        assertTrue(String.valueOf(elsewhere.refusal()).contains("another session"), elsewhere.refusal());
        assertNull(FxTestSupport.callOnFx(panes::shown), "still closed: the first session's call showed nothing");
    }

    @Test
    void markChapterAddsADividerAndTheHeadersChaptersList() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools.forChat(id));
        AdeChaptersButton chapters =
                FxTestSupport.callOnFx(() -> sessions.header().chapters());
        assertNotNull(tools.markChapter("Exploring").value());
        assertFalse(FxTestSupport.callOnFx(chapters::isVisible), "one chapter: no list");
        assertNotNull(tools.markChapter("Building").value());
        Await.until(() -> onFx(chapters::isVisible), "two chapters: the list shows");
        assertEquals(2, FxTestSupport.callOnFx(() -> chapters.getItems().size()));
        assertEquals(
                2,
                FxTestSupport.callOnFx(
                        () -> sessions.shownTranscript().chapters().size()));
    }

    @Test
    void proposeAddsACardAndASidebarRowAndStartStartsTheSideSession() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        McpChats.Sessions tools = FxTestSupport.callOnFx(() -> sessions.sessionTools.forChat(id));
        McpChats.Reply<String> proposed = tools.propose(new McpChats.Proposal("Write docs", "Write the docs", false));
        String pid = proposed.value();
        assertNotNull(pid, String.valueOf(proposed.refusal()));
        // The record is written off the FX thread (the session catalog's own): wait for the write, as Dismiss does
        // below.
        Await.until(() -> onFx(() -> record(sessions, id).extras().proposal(pid) != null), "kept in the record");
        assertTrue(FxTestSupport.callOnFx(() -> sessions.catalog().children(id).isEmpty()), "nothing started");
        Await.until(
                () -> onFx(() -> sessions.list().rows().stream()
                        .anyMatch(r -> r instanceof AdeSessionList.Proposed p
                                && p.proposal().id().equals(pid))),
                "a Proposed row under the session");
        assertTrue(FxTestSupport.callOnFx(() -> sessions.shownTranscript().jumpToProposal(pid)), "the card is shown");

        tools.propose(new McpChats.Proposal("Two", "b", false));
        tools.propose(new McpChats.Proposal("Three", "b", false));
        McpChats.Reply<String> fourth = tools.propose(new McpChats.Proposal("Four", "b", false));
        assertNull(fourth.value(), "at most three open");
        assertTrue(String.valueOf(fourth.refusal()).contains("3 proposals"), fourth.refusal());

        FxTestSupport.runOnFx(() -> sessions.proposals.start(id, pid));
        Await.until(
                () -> onFx(() -> sessions.catalog().children(id).stream()
                        .anyMatch(r -> r.title().equals("Write docs"))),
                "Start started a side session of it, with the proposal's title");
        SessionRecord child =
                FxTestSupport.callOnFx(() -> sessions.catalog().children(id).getFirst());
        assertEquals(SessionRecord.StartedBy.USER, child.startedBy(), "started by the user's press");
        Await.until(
                () -> onFx(() -> record(sessions, id).extras().proposal(pid) == null
                        && record(sessions, id).extras().proposals().size() == 2),
                "a started proposal goes from the record; the other two stay");

        // The sidebar's row: selecting it shows its session at the card; its menu has Start and Dismiss.
        FxTestSupport.runOnFx(
                () -> sessions.show(sessions.catalog().find(child.id()).orElseThrow()));
        AdeSessionList.Proposed row = FxTestSupport.callOnFx(() -> sessions.list().rows().stream()
                .filter(AdeSessionList.Proposed.class::isInstance)
                .map(AdeSessionList.Proposed.class::cast)
                .findFirst()
                .orElseThrow());
        FxTestSupport.runOnFx(() -> sessions.list().selectForTest(row));
        assertEquals(id, FxTestSupport.callOnFx(sessions::shownId), "its session shows");
        List<String> rows = FxTestSupport.callOnFx(() -> sessions.list().menu().getItems().stream()
                .map(javafx.scene.control.MenuItem::getText)
                .toList());
        assertEquals(List.of(tr("ade.proposal.start"), tr("ade.proposal.dismiss")), rows);
        FxTestSupport.runOnFx(() -> sessions.list().menu().getItems().get(1).fire());
        // The record is written off the FX thread: wait for the write, not for the next FX pulse.
        Await.until(
                () -> onFx(() -> sessions.catalog()
                                .find(id)
                                .orElseThrow()
                                .extras()
                                .proposal(row.proposal().id())
                        == null),
                "Dismiss on the row drops it");
        Await.until(
                () -> onFx(() -> sessions.list().rows().stream()
                                .filter(AdeSessionList.Proposed.class::isInstance)
                                .count()
                        == 1),
                "its row goes");
    }

    @Test
    void theViewCommandsKeepTheSessionsView() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.VIEW_SUMMARY));
        assertEquals(
                SessionExtras.SUMMARY,
                FxTestSupport.callOnFx(() -> sessions.shownTranscript().view()));
        Await.until(
                () -> onFx(() -> record(sessions, id).extras().transcriptView().equals(SessionExtras.SUMMARY)),
                "kept for the session");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.TRANSCRIPT_VIEW));
        assertEquals(SessionExtras.NORMAL, FxTestSupport.callOnFx(sessions::shownView), "Summary → Normal");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.TRANSCRIPT_VIEW));
        assertEquals(SessionExtras.EVERY_STEP, FxTestSupport.callOnFx(sessions::shownView));
        Path to = dir.resolve("export.md");
        java.util.concurrent.atomic.AtomicReference<String> copied =
                new java.util.concurrent.atomic.AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            sessions.export.chooser = name -> to;
            sessions.export.clipboard = copied::set;
            fx.ade().registry().run(AdeSessions.EXPORT_TRANSCRIPT);
            fx.ade().registry().run(AdeSessions.COPY_TRANSCRIPT_MARKDOWN);
        });
        Await.until(() -> Files.exists(to) && copied.get() != null, "exported and copied, from the session's log");
        String md = Files.readString(to);
        assertTrue(md.contains("### You") && md.contains("hello"), md);
        assertTrue(copied.get().contains("hello"), copied.get());
        assertTrue(
                FxTestSupport.callOnFx(() -> sessions.menuSubmenus().stream()
                        .anyMatch(m -> m.titleKey().equals(AdeSessions.CARDS_MENU)
                                && m.rows()
                                        .containsAll(List.of(
                                                AdeSessions.VIEW_NORMAL,
                                                AdeSessions.VIEW_EVERY_STEP,
                                                AdeSessions.VIEW_SUMMARY,
                                                AdeSessions.EXPORT_TRANSCRIPT,
                                                AdeSessions.COPY_TRANSCRIPT_MARKDOWN)))),
                "Session ▸ Plan and Turn");
        assertFalse(
                FxTestSupport.callOnFx(() -> sessions.menuRows().contains(AdeSessions.EXPORT_TRANSCRIPT)),
                "no new row in the Session menu itself");
    }
}
