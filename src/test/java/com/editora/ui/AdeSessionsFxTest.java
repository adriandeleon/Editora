package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's agent chats (docs/ade-sessions.md, milestone M3): a chat started, run, archived and resumed with only the
 * ADE window open; an agent's write to a closed file kept in Local History first, with no IDE window; and a chat an
 * IDE window runs live shown in the ADE from that window's own session, one agent for both.
 */
@Tag("fx")
class AdeSessionsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AtomicInteger quits = new AtomicInteger();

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
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = quits::incrementAndGet);
    }

    /** Opens the ADE on the project and waits for its chats to be listed. */
    private AdeSessions openAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.windowManager.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Everything {@code transcript} has of the agent's replies, joined. FX thread. */
    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    /** Starts a chat in the project with {@code prompt} through the New session command; returns its record id. */
    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> {
                assertTrue(folders.contains(project), "the window's project is offered: " + folders);
                return Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            };
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    /** The chat's record as the catalog has it; the catalog is thread-safe, so any thread. */
    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    private static void awaitStatus(AdeSessions sessions, String id, SessionRecord.Status status)
            throws InterruptedException {
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == status && r.acpSessionId() != null;
                },
                "the chat is " + status + " in the catalog");
    }

    @Test
    void aChatStartsRunsAndIsRecordedWithOnlyTheAdeOpen() throws Exception {
        start();
        AdeSessions sessions = openAde();
        // Only the ADE: the IDE window closes, and the app goes on.
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));
        assertEquals(0, quits.get());

        String id = startChat(sessions, "hello there #echo");
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("PROMPT[[hello there #echo]]")),
                "the agent's reply shown in the ADE");
        awaitStatus(sessions, id, SessionRecord.Status.DONE);
        SessionRecord r = recordOf(sessions, id);
        assertEquals("hello there #echo", r.title());
        assertEquals(project.toString(), r.projectFolder());
        assertFalse(r.unread(), "the chat was shown as its turn ended");
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    sessions.list().rows().stream()
                            .anyMatch(row -> row instanceof AdeSessionList.Item item
                                    && item.record().id().equals(id)),
                    "the sidebar lists the chat");
            assertEquals(
                    "hello there #echo",
                    fx.windowManager.ade().content().title().get());
            // The IDE's Chats list can resume it too: it is in agent-sessions.json.
            assertTrue(fx.shared.agentSessionsIfRead() != null
                    && fx.shared.agentSessionsIfRead().getList().stream()
                            .anyMatch(e -> e.sessionId().equals(r.acpSessionId())));
        });
    }

    @Test
    void anAgentWriteToAClosedFileIsCopiedToLocalHistoryFirstWithNoIdeWindow() throws Exception {
        start();
        Path file = project.resolve("notes.txt");
        Files.writeString(file, "before\n", StandardCharsets.UTF_8);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));

        startChat(sessions, "#write " + file);
        Await.until(
                () -> {
                    try {
                        return Files.readString(file, StandardCharsets.UTF_8).equals("written by the agent\n");
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the agent's write reached the disk");
        Await.until(
                () -> onFx(() -> {
                    List<HistoryRevision> kept =
                            fx.shared.historyBucket("").getOrDefault(PathKeys.normalizedKey(file), List.of());
                    return kept.stream().anyMatch(rev -> HistoryRevision.REASON_AGENT.equals(rev.reason()));
                }),
                "Local History kept the text the write replaced");
    }

    @Test
    void archiveStopsTheChatAndUndoBringsItBack() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "first #echo");
        awaitStatus(sessions, id, SessionRecord.Status.DONE);
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        FxTestSupport.runOnFx(() -> {
            assertTrue(session.isLive());
            sessions.list().select(id);
            fx.windowManager.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
            assertFalse(session.isLive(), "archiving ends the chat's agent");
            assertEquals("Undo", fx.windowManager.ade().echoActionText());
        });
        Await.until(() -> onFx(() -> recordOf(sessions, id).archived()), "the chat archived in the catalog");
        Await.until(
                () -> onFx(() -> sessions.list().rows().stream()
                        .noneMatch(row -> row instanceof AdeSessionList.Item item
                                && item.record().id().equals(id))),
                "an archived chat leaves the list");
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().fireEchoAction());
        Await.until(() -> onFx(() -> !recordOf(sessions, id).archived()), "Undo brings it back");
    }

    @Test
    void aChatResumesInANewAdeWindowAfterTheFirstClosed() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().close());
        Await.until(() -> onFx(() -> fx.windowManager.ade() == null), "the first ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> {
            assertEquals(id, second.shownId());
            assertTrue(second.chat(id) == null, "selecting a chat starts no agent");
            second.open(recordOf(second, id));
        });
        Await.until(
                () -> onFx(() -> second.chat(id).session != null
                        && second.chat(id).session.isLive()),
                "the chat's agent session resumed");
        FxTestSupport.runOnFx(() -> second.send("again #echo"));
        Await.until(
                () -> onFx(() -> replies(second.chat(id).transcript()).contains("PROMPT[[again #echo]]")),
                "the resumed chat answers");
    }

    @Test
    void aChatLiveInAnIdeWindowIsShownFromThatWindowsOwnSession() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> ide.sendPrompt("from the ide #echo"));
        Await.until(
                () -> onFx(() ->
                        ide.session().isLive() && replies(ide.transcript()).contains("PROMPT[[from the ide #echo]]")),
                "the IDE window's chat answered");
        String acp = FxTestSupport.callOnFx(() -> ide.session().sessionId());

        AdeSessions sessions = openAde();
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    return catalog != null && catalog.findByAcpSessionId(acp).isPresent();
                }),
                "the IDE's chat is in the session catalog");
        String id = FxTestSupport.callOnFx(
                () -> sessions.catalog().findByAcpSessionId(acp).orElseThrow().id());
        Await.until(() -> onFx(() -> sessions.list().select(id)), "the sidebar lists the IDE's chat");
        FxTestSupport.runOnFx(() -> {
            AdeSessions.Chat chat = sessions.chat(id);
            assertNotNull(chat, "a live IDE chat shows at once");
            assertSame(ide, chat.ide, "shown from the IDE window's own session");
            assertSame(ide.transcript(), chat.transcript(), "one transcript for both windows");
            sessions.send("from the ade #echo");
        });
        Await.until(
                () -> onFx(() -> replies(ide.transcript()).contains("PROMPT[[from the ade #echo]]")),
                "a prompt from the ADE runs in the IDE window's agent, and both windows show it");
    }
}
