package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AgentSessionHistory;
import com.editora.session.SessionCatalog;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression (ADE review 2026-12, O1): an IDE window could resume a chat the ADE runs live, from its Chats list, the
 * resume picker or {@code --resume}, and start a second agent on the same agent session: two writers on one session
 * log, and two windows showing different transcripts. The place that runs it comes forward instead, and nothing
 * starts. The reverse of {@code AdeSessionsFxTest.aChatLiveInAnIdeWindowIsShownFromThatWindowsOwnSession}.
 */
@Tag("fx")
class AdeChatResumedFromIdeFxTest {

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
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit(); // ends its chats' agents without asking
                    ade.stage().close();
                }
                fx.controller.agentCoordinator.shutdown();
            });
            fx.dispose();
        }
    }

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    private AdeSessions openAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.windowManager.ade() != null
                        && fx.windowManager.ade().isBuilt()
                        && fx.windowManager.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    /** Starts a chat in the ADE on the project, runs its first turn, and returns its catalog record once done. */
    private SessionRecord runChatInAde(AdeSessions sessions) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hi #echo"));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionRecord r = record(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the ADE's chat ran its first turn");
        return record(sessions, id);
    }

    private static SessionRecord record(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void resumingFromTheIdeAChatTheAdeRunsShowsItInTheAdeAndStartsNoSecondAgent() throws Exception {
        start();
        AdeSessions sessions = openAde();
        SessionRecord r = runChatInAde(sessions);
        String acp = r.acpSessionId();
        AgentSession adeSession = FxTestSupport.callOnFx(() -> sessions.chat(r.id()).session);
        assertNotNull(adeSession);

        AgentCoordinator ide = fx.controller.agentCoordinator;
        AgentSessionsSidebar chats = FxTestSupport.callOnFx(() -> ide.panel().chats());
        Await.until(
                () -> onFx(
                        () -> chats.shown().stream().anyMatch(e -> e.sessionId().equals(acp))),
                "the IDE's Chats list shows the ADE's chat");
        // A second chat is shown in the ADE meanwhile, so the resume has to bring this one back.
        SessionRecord other = runChatInAde(sessions);
        assertEquals(other.id(), FxTestSupport.callOnFx(sessions::shownId));

        FxTestSupport.runOnFx(() -> {
            AgentSessionHistory.Entry row = chats.shown().stream()
                    .filter(e -> e.sessionId().equals(acp))
                    .findFirst()
                    .orElseThrow();
            AgentSessionsSidebar.Actions actions = FxTestSupport.field(chats, "actions");
            actions.open(row); // the Chats list's resume
            ide.resumeLatest(project, null); // --resume
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertFalse(ide.transcript().busy(), "no resume under way in the IDE: it would start a second agent");
            assertFalse(ide.session().isLive(), "the IDE started no agent");
            assertNull(ide.session().sessionId());
            assertSame(adeSession, sessions.chat(r.id()).session, "the ADE's chat keeps its own session");
            assertTrue(adeSession.isLive());
            assertEquals(acp, adeSession.sessionId());
            assertEquals(r.id(), sessions.shownId(), "the ADE shows the chat");
        });
        assertEquals(
                tr("status.agent.runsElsewhere", r.title()),
                SaveDecisionsFxTest.lastMessage(fx),
                "the IDE says where it runs");
    }

    /**
     * ADE full review 2026-12-10, L1: Delete… in an IDE window's Chats list removed the record of a chat the ADE runs,
     * and its agent ran on with nothing showing it. The delete is refused and the ADE shows the chat.
     */
    @Test
    void deletingFromTheIdeAChatTheAdeRunsIsRefusedAndShowsItInTheAde() throws Exception {
        start();
        AdeSessions sessions = openAde();
        SessionRecord r = runChatInAde(sessions);
        String acp = r.acpSessionId();
        AgentSession adeSession = FxTestSupport.callOnFx(() -> sessions.chat(r.id()).session);
        assertNotNull(adeSession);
        SessionRecord other = runChatInAde(sessions);
        assertEquals(other.id(), FxTestSupport.callOnFx(sessions::shownId));

        AgentCoordinator ide = fx.controller.agentCoordinator;
        AgentSessionsSidebar chats = FxTestSupport.callOnFx(() -> ide.panel().chats());
        Await.until(
                () -> onFx(
                        () -> chats.shown().stream().anyMatch(e -> e.sessionId().equals(acp))),
                "the IDE's Chats list shows the ADE's chat");
        FxTestSupport.runOnFx(() -> {
            AgentSessionHistory.Entry row = chats.shown().stream()
                    .filter(e -> e.sessionId().equals(acp))
                    .findFirst()
                    .orElseThrow();
            AgentSessionsSidebar.Actions actions = FxTestSupport.field(chats, "actions");
            actions.delete(row);
        });
        FxTestSupport.drainFx();
        assertEquals(tr("status.agent.chatDeleteRunsElsewhere", r.title()), SaveDecisionsFxTest.lastMessage(fx));
        FxTestSupport.runOnFx(() -> {
            assertTrue(adeSession.isLive(), "the ADE's agent runs on");
            assertEquals(r.id(), sessions.shownId(), "the ADE shows the chat");
        });
        assertTrue(sessions.catalog().find(r.id()).isPresent(), "the record is kept");
    }

    /**
     * ADE full review 2026-12-10, L1: a chat whose record is deleted elsewhere is let go here: its agent stops and
     * it leaves the middle column.
     */
    @Test
    void aChatDeletedElsewhereIsLetGoAndItsAgentStops() throws Exception {
        start();
        AdeSessions sessions = openAde();
        SessionRecord r = runChatInAde(sessions);
        AgentSession adeSession = FxTestSupport.callOnFx(() -> sessions.chat(r.id()).session);
        assertNotNull(adeSession);
        SessionRecord other = runChatInAde(sessions);
        AgentSession otherSession = FxTestSupport.callOnFx(() -> sessions.chat(other.id()).session);

        assertTrue(sessions.catalog().delete(r.id()));
        Await.until(() -> onFx(() -> sessions.chat(r.id()) == null), "the deleted chat let go");
        FxTestSupport.runOnFx(() -> {
            assertFalse(adeSession.isLive(), "its agent stopped");
            assertEquals(other.id(), sessions.shownId(), "the chat shown stays");
            assertSame(otherSession, sessions.chat(other.id()).session);
            assertTrue(otherSession.isLive(), "the other chat runs on");
        });
    }

    @Test
    void aChatAnotherIdeWindowRunsIsFoundThereButNotByThatWindowItself() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> ide.sendPrompt("from the ide #echo"));
        Await.until(() -> onFx(() -> ide.session().isLive()), "the IDE window's chat runs");
        String acp = FxTestSupport.callOnFx(() -> ide.session().sessionId());
        FxTestSupport.runOnFx(() -> {
            assertFalse(
                    fx.windowManager.showLiveChatElsewhere(acp, fx.controller),
                    "the window that runs it resumes its own chat as before");
            assertTrue(fx.windowManager.showLiveChatElsewhere(acp, null), "any other window finds it there");
            assertFalse(fx.windowManager.showLiveChatElsewhere("not-running", null));
        });
    }
}
