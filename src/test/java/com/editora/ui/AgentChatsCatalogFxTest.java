package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import com.editora.agent.FakeAcpAgent;
import com.editora.config.AgentSessionHistory;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The IDE's Chats list shows the session catalog the ADE's sidebar shows (docs/ade-sessions.md, decision 6): a chat
 * the ADE adds, renames, archives or deletes shows in an open IDE window's list at once; a rename or a delete in the
 * IDE reaches the catalog; and a row of the catalog resumes in the IDE.
 */
@Tag("fx")
class AgentChatsCatalogFxTest {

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
                fx.controller.agentCoordinator.shutdown();
                com.editora.ade.AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    /** A project window with the agent on (a fake agent) and its Chats list built. */
    private AgentSessionsSidebar start() throws Exception {
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
        });
        project = fx.useProject();
        FxTestSupport.runOnFx(() -> {
            fx.shared.getTrustStore().trust(project);
            fx.controller.applyAgentSupport();
        });
        return FxTestSupport.callOnFx(
                () -> fx.controller.agentCoordinator.panel().chats());
    }

    private SessionCatalog catalog() {
        return SessionCatalogs.of(fx.shared).open().join();
    }

    /** Runs {@code change} on the catalog the way the ADE does (its ordered chain), and waits for it. */
    private void inCatalog(java.util.function.Consumer<SessionCatalog> change) throws Exception {
        SessionCatalogs.of(fx.shared).run(change).get(30, TimeUnit.SECONDS);
    }

    private static SessionRecord chat(String acp, String folder, String title, long updatedMillis) {
        return SessionRecord.create("claude", folder, title, updatedMillis).withAcpSessionId(acp);
    }

    /** The rows the list shows, as {@code id=title}; read on the FX thread. */
    private static List<String> shown(AgentSessionsSidebar chats) {
        try {
            return FxTestSupport.callOnFx(() -> chats.shown().stream()
                    .map(e -> e.sessionId() + "=" + e.label())
                    .toList());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void aChatAddedRenamedArchivedAndDeletedOutsideTheWindowShowsInItsChatsList() throws Exception {
        AgentSessionsSidebar chats = start();
        long now = System.currentTimeMillis();
        SessionRecord ade = chat("acp-ade", project.toString(), "From the ADE", now);
        inCatalog(c -> {
            c.add(ade);
            c.add(chat("acp-other", dir.resolve("elsewhere").toString(), "Another project", now + 1));
            // Made in the ADE, never ran: nothing to resume yet.
            c.add(SessionRecord.create("claude", project.toString(), "Not started", now + 2));
            c.add(chat("acp-old", project.toString(), "Put away", now - 5).withArchived(true));
        });
        Await.until(() -> onFx(() -> !chats.shown().isEmpty()), "the catalog's chat listed");
        assertEquals(List.of("acp-ade=From the ADE"), shown(chats), "this project's, not archived, resumable");

        inCatalog(c -> c.rename(ade.id(), "Renamed in the ADE"));
        Await.until(() -> shown(chats).equals(List.of("acp-ade=Renamed in the ADE")), "the rename shows in the window");

        inCatalog(c -> c.archive(ade.id(), true));
        Await.until(() -> shown(chats).isEmpty(), "an archived chat leaves the list");

        inCatalog(c -> c.archive(ade.id(), false));
        Await.until(() -> shown(chats).size() == 1, "unarchived, it is back");

        inCatalog(c -> c.delete(ade.id()));
        Await.until(() -> shown(chats).isEmpty(), "a deleted chat leaves the list");
    }

    @Test
    void aRenameAndADeleteInTheIdeReachTheCatalog() throws Exception {
        AgentSessionsSidebar chats = start();
        SessionRecord r = chat("acp-1", project.toString(), "First title", System.currentTimeMillis());
        inCatalog(c -> c.add(r));
        Await.until(() -> shown(chats).size() == 1, "listed");
        AgentOpsHost ops = FxTestSupport.callOnFx(() -> new AgentOpsHost(fx.controller));

        FxTestSupport.runOnFx(() -> ops.renameSession("acp-1", "Renamed in the IDE"));
        Await.until(
                () -> catalog()
                        .find(r.id())
                        .map(SessionRecord::title)
                        .orElse("")
                        .equals("Renamed in the IDE"),
                "the catalog (and so the ADE's sidebar) has the new title");
        Await.until(() -> shown(chats).equals(List.of("acp-1=Renamed in the IDE")), "and the window's list");

        FxTestSupport.runOnFx(() -> ops.forgetSession("acp-1"));
        Await.until(() -> catalog().find(r.id()).isEmpty(), "Delete… removes it from the catalog");
        Await.until(() -> shown(chats).isEmpty(), "and from the list");
    }

    @Test
    void aCatalogRowResumesInTheIdeAndStaysOneRecord() throws Exception {
        AgentSessionsSidebar chats = start();
        long updated = 1_700_000_123_456L; // epoch milliseconds in the catalog
        SessionRecord r = chat("acp-resume", project.toString(), "Pick this up", updated);
        inCatalog(c -> c.add(r));
        Await.until(() -> shown(chats).size() == 1, "listed");
        AgentSessionHistory.Entry row =
                FxTestSupport.callOnFx(() -> chats.shown().getFirst());
        assertEquals(updated / 1000, row.updatedAt(), "the row's time is in seconds, as the IDE's resume reads it");
        assertEquals(project.toString(), row.cwd());
        assertEquals("claude", row.agentId());

        FxTestSupport.runOnFx(() -> {
            AgentSessionsSidebar.Actions actions = FxTestSupport.field(chats, "actions");
            actions.open(row);
        });
        AgentSession session = FxTestSupport.callOnFx(() -> fx.controller.agentCoordinator.session());
        Await.until(
                () -> onFx(() -> "acp-resume".equals(session.sessionId()) && session.isLive()),
                "the chat's agent session resumed in the IDE");
        Await.until(
                () -> catalog().find(r.id()).map(SessionRecord::updatedAt).orElse(0L) > updated,
                "the resume touched the chat's record");
        Optional<SessionRecord> only = catalog().findByAcpSessionId("acp-resume");
        assertTrue(only.isPresent());
        assertEquals(
                1,
                catalog().list().stream()
                        .filter(x -> "acp-resume".equals(x.acpSessionId()))
                        .count(),
                "the resume found the record, and added none");
        assertEquals(r.id(), only.get().id());
    }

    /**
     * docs/ade-projects.md, section 5: the Chats column's heading says how many of the project's chats the ADE has,
     * and that link opens the ADE on the project with its newest chat selected.
     */
    @Test
    void theChatsHeadingSaysHowManyAreInTheAdeAndOpensItOnTheProject() throws Exception {
        AgentSessionsSidebar chats = start();
        FxTestSupport.runOnFx(() -> assertFalse(chats.inAdeLink().isVisible(), "none in the ADE: no link"));
        long now = System.currentTimeMillis();
        SessionRecord older = chat("acp-a", project.toString(), "Older", now - 60_000);
        SessionRecord newer = chat("acp-b", project.toString(), "Newer", now);
        inCatalog(c -> {
            c.add(older);
            c.add(newer);
            c.add(chat("acp-c", dir.resolve("elsewhere").toString(), "Another project", now + 1));
        });
        // Each add reaches the FX thread on its own: the link shows with the first, so wait for the last one's count.
        Await.until(
                () -> onFx(() -> chats.inAdeLink().isVisible()
                        && catalog().list().size() == 3
                        && tr("agent.chats.inAde", 2).equals(chats.inAdeLink().getText())),
                "the link shows this project's two");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("agent.chats.inAde", 2), chats.inAdeLink().getText(), "this project's two, not the other");
            assertEquals(tr("agent.chats.inAdeTip", 2), chats.inAdeLink().getAccessibleText());
            chats.inAdeLink().fire();
        });
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.list().selected() != null),
                "the ADE opened, a chat selected");
        FxTestSupport.runOnFx(() -> {
            AdeSessions sessions = (AdeSessions) fx.ade().content();
            assertEquals(newer.id(), sessions.list().selected().id(), "the project's newest chat");
            assertEquals(newer.id(), sessions.shownId(), "shown, as a click shows it");
        });
    }

    /**
     * #2255 review, P3: "N in ADE" counts as the ADE's heading does, from the catalog's chats: one started in the ADE
     * and not run yet (no agent session, so no row in the Chats list) counts; an archived one does not.
     */
    @Test
    void inAdeCountsTheChatsTheAdeListsNotTheChatsColumnsRows() throws Exception {
        AgentSessionsSidebar chats = start();
        long now = System.currentTimeMillis();
        inCatalog(c -> {
            c.add(chat("acp-a", project.toString(), "Ran", now - 60_000));
            c.add(SessionRecord.create("claude", project.toString(), "Not run yet", now));
            c.add(chat("acp-z", project.toString(), "Archived", now - 120_000).withArchived(true));
        });
        Await.until(
                () -> onFx(() -> chats.inAdeLink().isVisible()
                        && chats.inAdeLink().getText().equals(tr("agent.chats.inAde", 2))),
                "the link counts the ran and the not-run chat");
        // The link counts from the catalog itself; the Chats column's rows land only after the git worktree listing
        // the history change starts (AgentCoordinator.refreshWorktrees), so the link can be there first. The three
        // adds' rows reached the FX thread before that listing's answer, so the first rows shown are the last ones.
        Await.until(() -> !shown(chats).isEmpty(), "the Chats column lists its rows");
        assertEquals(List.of("acp-a=Ran"), shown(chats), "the Chats column lists only the one that ran");
    }

    /** The Chats column stays flat: a side session's second line names the chat that started it (S2). */
    @Test
    void aSideSessionsSecondLineNamesItsParent() throws Exception {
        AgentSessionsSidebar chats = start();
        long now = System.currentTimeMillis();
        SessionRecord parent = chat("acp-parent", project.toString(), "Plan", now - 60_000);
        inCatalog(c -> {
            c.add(parent);
            c.add(chat("acp-child", project.toString(), "Port the test", now)
                    .withParent(parent.id(), SessionRecord.StartedBy.USER));
        });
        Await.until(() -> shown(chats).size() == 2, "both listed, flat");
        Await.until(
                () -> onFx(() -> chats.shown().stream()
                        .anyMatch(e -> e.sessionId().equals("acp-child")
                                && chats.detailOf(e).startsWith(tr("agent.chats.sideSessionOf", "Plan") + " · "))),
                "the side session names its parent");
        FxTestSupport.runOnFx(() -> {
            AgentSessionHistory.Entry top = chats.shown().stream()
                    .filter(e -> e.sessionId().equals("acp-parent"))
                    .findFirst()
                    .orElseThrow();
            assertFalse(
                    chats.detailOf(top).contains(tr("agent.chats.sideSessionOf", "Plan")),
                    "a top chat's line names no parent: " + chats.detailOf(top));
        });
    }
}
