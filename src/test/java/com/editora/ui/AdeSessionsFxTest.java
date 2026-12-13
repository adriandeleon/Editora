package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.HistoryRevision;
import com.editora.config.PathKeys;
import com.editora.io.AtomicFileWrite;
import com.editora.mcp.McpBridge;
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
import static org.junit.jupiter.api.Assertions.assertNull;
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
        Dialogs.answerWith(null);
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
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
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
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
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    /** The chat's record as the catalog has it; the catalog is thread-safe, so any thread. */
    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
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
            assertEquals("hello there #echo", fx.ade().content().title().get());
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
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
            assertFalse(session.isLive(), "archiving ends the chat's agent");
            assertEquals("Undo", fx.ade().echoActionText());
        });
        Await.until(() -> onFx(() -> recordOf(sessions, id).archived()), "the chat archived in the catalog");
        Await.until(
                () -> onFx(() -> sessions.list().rows().stream()
                        .noneMatch(row -> row instanceof AdeSessionList.Item item
                                && item.record().id().equals(id))),
                "an archived chat leaves the list");
        FxTestSupport.runOnFx(() -> fx.ade().fireEchoAction());
        Await.until(() -> onFx(() -> !recordOf(sessions, id).archived()), "Undo brings it back");
    }

    @Test
    void aChatResumesInANewAdeWindowAfterTheFirstClosed() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> {
            assertEquals(id, second.shownId());
            assertTrue(second.chat(id) == null, "selecting a chat starts no agent");
            second.open(recordOf(second, id));
        });
        Await.until(
                // Live is not resumed: the resume ends (busy off) after the session is adopted, and send refuses a
                // prompt while it runs. Waiting only for isLive() raced it (as AdeModePickerFxTest's resume did).
                () -> onFx(() -> second.chat(id).session != null
                        && second.chat(id).session.isLive()
                        && !second.chat(id).transcript().busy()),
                "the chat's agent session resumed");
        FxTestSupport.runOnFx(() -> second.send("again #echo"));
        Await.until(
                () -> onFx(() -> replies(second.chat(id).transcript()).contains("PROMPT[[again #echo]]")),
                "the resumed chat answers");
    }

    /** ADE review 2026-12, finding S1: opening a chat resumed its agent even with the AI Agent switched off. */
    @Test
    void openingAChatStartsNoAgentWhileTheAgentIsSwitchedOff() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setAgentSupport(false);
            second.open(recordOf(second, id));
            // A resume marks the chat busy in the same FX turn, as it spawns the agent: nothing of that may happen.
            AdeChat chat = second.chat(id);
            assertNotNull(chat);
            assertNotNull(chat.session);
            assertFalse(chat.session.transcript().busy(), "no agent is resumed while the AI Agent is off");
            assertFalse(chat.session.isLive());
            assertEquals(id, second.shownId(), "the chat is still shown");
        });
    }

    /** ADE review 2026-12, R1: a chat with no folder resumed in the app's working directory, not a private folder. */
    @Test
    void aChatWithNoFolderResumesInANewPrivateFolder() throws Exception {
        start();
        AdeSessions first = openAde();
        FxTestSupport.runOnFx(() -> {
            first.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(null, AcpAgentRegistry.AgentDef.CLAUDE, "hi #echo"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(first::shownId);
        awaitStatus(first, id, SessionRecord.Status.DONE);
        assertEquals("", recordOf(first, id).projectFolder(), "a private folder is not kept");
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> second.open(recordOf(second, id)));
        Await.until(
                () -> onFx(() -> second.chat(id).session != null
                        && second.chat(id).session.isLive()),
                "the chat's agent session resumed");
        FxTestSupport.runOnFx(() -> {
            Path folder = second.chat(id).session.folder();
            assertNotNull(folder);
            assertTrue(
                    AgentCoordinator.isPrivateFolder(folder),
                    "resumed in a private folder, not the app's working directory: " + folder);
        });
    }

    /** ADE review 2026-12, H2: after a failed resume, Open did nothing and the next prompt replaced the session. */
    @Test
    void aFailedResumeIsTriedAgainAndNeverReplacedByANewSession() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        String acp = recordOf(first, id).acpSessionId();
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail"));
        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> second.open(recordOf(second, id)));
        Await.until(() -> recordOf(second, id).status() == SessionRecord.Status.FAILED, "the resume failed");
        Await.until(() -> onFx(() -> !second.chat(id).session.transcript().busy()), "the failed resume settled");

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("ok"));
        FxTestSupport.runOnFx(() -> second.send("again #echo"));
        Await.until(
                () -> onFx(() -> second.chat(id).session.isLive()),
                "the prompt resumes the chat's agent session rather than starting a new one");
        assertEquals(acp, FxTestSupport.callOnFx(() -> second.chat(id).session.sessionId()));
        FxTestSupport.runOnFx(
                () -> assertEquals("again #echo", second.composer().text(), "the prompt waits"));
        FxTestSupport.runOnFx(() -> second.send(second.composer().text()));
        Await.until(
                () -> onFx(() -> replies(second.chat(id).transcript()).contains("PROMPT[[again #echo]]")),
                "the resumed chat answers");
        assertEquals(acp, recordOf(second, id).acpSessionId(), "the catalog keeps the chat's agent session");
    }

    /**
     * ADE review 2026-12 round 2, A2: a chat whose agent here was gone (a failed resume) was resumed a second time by
     * Open after an IDE window had resumed it: two agents on one session.
     */
    @Test
    void aChatAnIdeWindowResumedIsShownFromThereAndNotResumedAgain() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        String acp = recordOf(first, id).acpSessionId();
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail"));
        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> second.open(recordOf(second, id)));
        Await.until(() -> recordOf(second, id).status() == SessionRecord.Status.FAILED, "the resume failed");
        Await.until(() -> onFx(() -> !second.chat(id).session.transcript().busy()), "the failed resume settled");
        AgentSession dead = FxTestSupport.callOnFx(() -> second.chat(id).session);

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("ok"));
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> ide.resumeLatest(project, null));
        Await.until(
                () -> onFx(
                        () -> ide.session().isLive() && acp.equals(ide.session().sessionId())),
                "the IDE window resumed the chat");
        FxTestSupport.runOnFx(() -> {
            second.open(recordOf(second, id));
            assertSame(ide, second.chat(id).ide, "shown from the IDE window that runs it");
            assertTrue(second.chat(id).transcript() == ide.transcript());
        });
        assertFalse(
                Await.holdsWithin(
                        () -> onFx(() -> dead.isLive() || dead.transcript().busy()), java.time.Duration.ofSeconds(1)),
                "no second agent on the chat's session");
    }

    /**
     * ADE review 2026-12 round 2, A2: while the ADE's resume was starting, an IDE window's resume of the same chat saw
     * nothing live and started a second agent.
     */
    @Test
    void aChatTheAdeIsResumingCountsAsLiveForAnIdeWindow() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitStatus(first, id, SessionRecord.Status.DONE);
        String acp = recordOf(first, id).acpSessionId();
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> {
            second.open(recordOf(second, id));
            assertFalse(second.chat(id).session.isLive(), "still starting");
            assertTrue(
                    fx.windowManager.showLiveChatElsewhere(acp, fx.controller),
                    "the ADE's starting resume is where the chat runs");
        });
        Await.until(() -> onFx(() -> second.chat(id).session.isLive()), "the resume ended");
    }

    /** ADE review 2026-12, M1: archiving a working chat recorded it as failed and hid the Undo link. */
    @Test
    void archivingAWorkingChatLeavesItIdleWithUndo() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "#hang");
        Await.until(
                () -> onFx(() -> sessions.working() == 1
                        && replies(sessions.chat(id).transcript()).contains("working")),
                "the turn running");
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            Confirm.answerWith(q -> true); // archiving a working chat asks first (L6)
            try {
                fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
            } finally {
                Confirm.answerWith(null);
            }
        });
        Await.until(
                () -> {
                    SessionRecord.Status s = recordOf(sessions, id).status();
                    return recordOf(sessions, id).archived()
                            && (s == SessionRecord.Status.IDLE || s == SessionRecord.Status.FAILED);
                },
                "the given-up turn settled in the catalog");
        FxTestSupport.runOnFx(() -> {}); // the turn's end, posted as its agent stopped, has run
        awaitCatalogWrites(sessions);
        SessionRecord r = recordOf(sessions, id);
        assertEquals(SessionRecord.Status.IDLE, r.status(), "a chat given up on purpose did not fail");
        assertFalse(r.unread());
        FxTestSupport.runOnFx(() -> assertEquals("Undo", fx.ade().echoActionText()));
    }

    /** Waits until every catalog write queued so far has run. */
    private static void awaitCatalogWrites(AdeSessions sessions) throws Exception {
        java.util.concurrent.CompletableFuture<Void> done = new java.util.concurrent.CompletableFuture<>();
        FxTestSupport.runOnFx(() -> sessions.afterWrites(() -> done.complete(null)));
        done.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** ADE review 2026-12, H1: a chat shown from an IDE window kept receiving prompts after the IDE moved on. */
    @Test
    void anIdeChatTheWindowNoLongerRunsGetsNoPromptFromTheAde() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        String id = showIdeChat(ide);
        FxTestSupport.runOnFx(ide::newSession); // the IDE window moves on to a new chat
        FxTestSupport.runOnFx(() -> {
            AdeSessions sessions = (AdeSessions) fx.ade().content();
            sessions.send("meant for the old chat #echo");
            // Kept in that chat's composer: it shows now read-only from its log, with the composer under it, where a
            // Send resumes it here (ADE review 2026-12-10, U17).
            assertEquals("meant for the old chat #echo", sessions.composer().text(), "the prompt is kept");
            assertNull(sessions.draftOf(id));
            assertNull(sessions.chat(id), "the chat is no longer shown from the IDE window");
        });
        assertFalse(
                Await.holdsWithin(
                        () -> onFx(() -> replies(ide.transcript()).contains("meant for the old chat")),
                        java.time.Duration.ofSeconds(1)),
                "the IDE window's new chat never got the old chat's prompt");
    }

    /**
     * ADE review 2026-12 round 2, A1: Open on a chat shown from an IDE window that had moved on made the chat here but
     * left the transcript, Stop and the plan on the IDE window's model ("already shown" compared ids).
     */
    @Test
    void openingAChatTheIdeWindowMovedOnFromShowsItsOwnTranscript() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        String id = showIdeChat(ide);
        FxTestSupport.runOnFx(() -> {
            AdeSessions sessions = (AdeSessions) fx.ade().content();
            int shownViews = ide.transcript().viewCount(); // the IDE window's and the ADE's
            ide.newSession(); // the IDE window moves on to a new chat
            sessions.open(recordOf(sessions, id));
            AdeChat own = sessions.chat(id);
            assertNotNull(own);
            assertNull(own.ide, "run here now");
            assertTrue(own.transcript().viewCount() > 0, "the chat's own transcript is on screen");
            assertEquals(
                    // What moved; the chat's own transcript also has its log writer (ADE review 2026-12-10, U17).
                    shownViews - (own.transcript().viewCount() - 1),
                    ide.transcript().viewCount(),
                    "the ADE's views moved off the IDE window's transcript");
        });
    }

    /** ADE review 2026-12, M2: the composer's Send/Stop did not follow the turns of a chat an IDE window runs. */
    @Test
    void theComposerFollowsTheTurnsOfAnIdeChat() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        showIdeChat(ide);
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> assertFalse(sessions.composer().busy()));
        FxTestSupport.runOnFx(() -> ide.sendPrompt("#hang"));
        Await.until(() -> onFx(() -> sessions.composer().busy()), "the IDE's turn shows Stop in the ADE");
        FxTestSupport.runOnFx(ide::stopTurn);
        Await.until(() -> onFx(() -> !sessions.composer().busy()), "its end shows Send again");
    }

    /** Runs a turn in the IDE window's chat, then shows that chat in the ADE; returns its record id. */
    private String showIdeChat(AgentCoordinator ide) throws Exception {
        FxTestSupport.runOnFx(() -> ide.sendPrompt("from the ide #echo"));
        Await.until(
                () -> onFx(() ->
                        ide.session().isLive() && replies(ide.transcript()).contains("PROMPT[[from the ide #echo]]")),
                "the IDE window's chat answered");
        String acp = FxTestSupport.callOnFx(() -> ide.session().sessionId());
        AdeSessions sessions = openAde();
        Await.until(
                () -> onFx(() -> sessions.catalog().findByAcpSessionId(acp).isPresent()),
                "the IDE's chat is in the session catalog");
        String id = FxTestSupport.callOnFx(
                () -> sessions.catalog().findByAcpSessionId(acp).orElseThrow().id());
        Await.until(() -> onFx(() -> sessions.list().select(id)), "the sidebar lists the IDE's chat");
        FxTestSupport.runOnFx(() -> assertSame(ide, sessions.chat(id).ide, "shown from the IDE window"));
        return id;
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
            AdeChat chat = sessions.chat(id);
            assertNotNull(chat, "a live IDE chat shows at once");
            assertSame(ide, chat.ide, "shown from the IDE window's own session");
            assertSame(ide.transcript(), chat.transcript(), "one transcript for both windows");
            sessions.send("from the ade #echo");
        });
        Await.until(
                () -> onFx(() -> replies(ide.transcript()).contains("PROMPT[[from the ade #echo]]")),
                "a prompt from the ADE runs in the IDE window's agent, and both windows show it");
    }

    /** Answers a question with its action (the first answer that is not Cancel). */
    private static Dialogs.Answer yes(Dialogs.Asked asked) {
        return asked.answers().stream()
                .filter(a -> a.role() != ButtonBar.ButtonData.CANCEL_CLOSE)
                .findFirst()
                .orElseThrow();
    }

    /** Runs {@code command} in the ADE window, as its keys or menu would. FX thread. */
    private void run(String command) {
        fx.ade().registry().run(command);
    }

    private String echo() throws Exception {
        return FxTestSupport.callOnFx(() -> fx.ade().echoText());
    }

    @Test
    void theSessionCommandsWorkOnTheChatSelected() throws Exception {
        start();
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            run(AdeSessions.TOGGLE_PIN); // nothing selected yet
            run(AdeSessions.ALLOW); // nothing to answer
        });
        assertFalse(echo().isBlank(), "a command with nothing to act on says so");

        String id = startChat(sessions, "commands #echo");
        awaitStatus(sessions, id, SessionRecord.Status.DONE);
        String other = startChat(sessions, "another #echo");
        awaitStatus(sessions, other, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(id));
            run(AdeSessions.TOGGLE_PIN);
            run(AdeSessions.TOGGLE_UNREAD);
        });
        Await.until(
                () -> recordOf(sessions, id).pinned() && recordOf(sessions, id).unread(), "pinned and unread");

        Dialogs.answerWith(asked -> {
            ((TextInputDialog) asked.dialog()).getEditor().setText("  Renamed chat ");
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            run(AdeSessions.RENAME_SESSION);
        });
        Await.until(() -> recordOf(sessions, id).title().equals("Renamed chat"), "renamed, trimmed");
        String acpId = recordOf(sessions, id).acpSessionId();
        Await.until(
                () -> "Renamed chat".equals(mirrorLabel(acpId)),
                "the agent-sessions.json mirror an older build reads has the new name too");

        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            run(AdeSessions.NEXT_CHAT);
            assertEquals(other, sessions.shownId(), "the next chat");
            run(AdeSessions.PREVIOUS_CHAT);
            assertEquals(id, sessions.shownId());
            run(AdeSessions.FOCUS_CHAT);
            run(AdeSessions.STOP); // nothing running: nothing to stop
            run(AdeSessions.REJECT);
            run(AdeSessions.OPEN_SESSION); // already live: shown as it is
            assertEquals(id, sessions.shownId());
        });

        // Delete a live chat: its agent ends with it (it used to keep running, out of every list).
        AgentSession live = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        Dialogs.answerWith(AdeSessionsFxTest::yes);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            run(AdeSessions.DELETE_SESSION);
            assertFalse(live.isLive(), "deleting a live chat ends its agent");
            assertNull(sessions.chat(id));
            assertNull(sessions.shownId(), "the deleted chat is no longer shown");
        });
        Await.until(() -> sessions.catalog().find(id).isEmpty(), "the chat gone from the catalog");
        Await.until(() -> mirrorLabel(acpId) == null, "and from the mirror, so an older build does not offer it");

        // A question answered No deletes nothing.
        Dialogs.answerWith(asked -> null);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(other);
            run(AdeSessions.DELETE_SESSION);
        });
        FxTestSupport.runOnFx(() -> sessions.afterWrites(() -> {}));
        assertTrue(sessions.catalog().find(other).isPresent());
    }

    @Test
    void newSessionAsksForTheFolderAgentAndFirstPrompt() throws Exception {
        // The dialog is New Session with All Options… since the start screen (P5) took New Session.
        start();
        AdeSessions sessions = openAde();
        Dialogs.answerWith(asked -> null); // Cancel: no chat
        FxTestSupport.runOnFx(() -> run(AdeSessions.NEW_SESSION_DIALOG));
        FxTestSupport.runOnFx(() -> assertNull(sessions.shownId()));

        String[] offered = new String[1];
        Dialogs.answerWith(asked -> {
            offered[0] = asked.content();
            TextArea prompt = (TextArea) asked.dialog().getDialogPane().lookup(".text-area");
            prompt.setText("from the dialog #echo");
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        FxTestSupport.runOnFx(() -> run(AdeSessions.NEW_SESSION_DIALOG));
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id, "Start makes the chat and shows it");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("PROMPT[[from the dialog #echo]]")),
                "the first prompt sent");
        assertEquals(project.toString(), recordOf(sessions, id).projectFolder(), "the window's project, preselected");
        assertNull(AdeNewSessionDialog.folderOf("  "));
        assertNull(AdeNewSessionDialog.folderOf(dir.resolve("missing").toString()));
        assertEquals(project, AdeNewSessionDialog.folderOf(project.toString()));
    }

    @Test
    void closingWithATurnRunningAsksFirstAndStopEndsTheTurn() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "#hang");
        // The agent has started and is in its turn: a cancel needs the agent's session (as in the IDE).
        Await.until(
                () -> onFx(() -> sessions.working() == 1
                        && replies(sessions.chat(id).transcript()).contains("working")),
                "the turn running");
        Dialogs.answerWith(asked -> null);
        FxTestSupport.runOnFx(() -> assertFalse(sessions.mayClose(), "No keeps the window open"));
        Dialogs.answerWith(AdeSessionsFxTest::yes);
        FxTestSupport.runOnFx(() -> assertTrue(sessions.mayClose(), "Close closes it"));
        FxTestSupport.runOnFx(() -> run(AdeSessions.STOP));
        Await.until(() -> onFx(() -> sessions.working() == 0), "Stop ends the turn");
        awaitStatus(sessions, id, SessionRecord.Status.IDLE);
        FxTestSupport.runOnFx(() -> assertTrue(sessions.mayClose(), "nothing running: no question"));
    }

    @Test
    void aWindowlessChatsPlaceLendsTheAdeWindowAndReachesFilesThroughIdeWindows() throws Exception {
        start();
        AdeSessions sessions = openAde();
        Path open = Files.writeString(project.resolve("open.txt"), "in a tab\n");
        Path closed = Files.writeString(project.resolve("closed.txt"), "on disk\n");
        Files.writeString(project.resolve(".editorconfig"), "root = true\n[*.txt]\ncharset = latin1\n");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(open, 0));
        Await.until(() -> onFx(() -> fx.windowManager.bufferAnywhere(open) != null), "the file open in the IDE");
        FxTestSupport.runOnFx(() -> {
            AdeChatPlace place = new AdeChatPlace(sessions.chatOwner(), project);
            assertEquals(project, place.folder());
            assertEquals(fx.shared.getConfigDir(), place.writeProtectedDir());
            CoordinatorHost host = place.host();
            assertSame(fx.shared.getSettings(), host.settings());
            assertEquals(project, host.projectRoot());
            assertSame(fx.ade().stage(), host.window());
            assertNull(host.activeBuffer());
            assertFalse(host.simpleModeActive());
            assertEquals(Files.exists(closed) ? 8L : -1L, host.fileSize(closed));
            assertEquals(-1L, host.fileSize(project.resolve("missing")));
            host.setStatus("from the agent");
            assertEquals("from the agent", fx.ade().echoText(), "the agent's status is the ADE's");
            host.setError("went wrong");
            assertEquals("went wrong", fx.ade().echoText());
            assertNotNull(host.removalUndo());
            try {
                host.overlayHost();
                throw new AssertionError("the ADE has no editor overlays");
            } catch (UnsupportedOperationException expected) {
                // as documented
            }
            host.appThemeDark();
            host.forEachBuffer(b -> {
                throw new AssertionError("the ADE holds no buffers");
            });
            try (AutoCloseable task = host.startBackgroundTask("x")) {
                assertNotNull(task);
            } catch (Exception e) {
                throw new AssertionError(e);
            }

            AgentCoordinator.Ops ops = place.ops();
            assertEquals(project, ops.projectRoot());
            assertNull(ops.bufferForPath(closed.toString()), "the ADE holds no buffers of its own");
            assertSame(
                    fx.windowManager.bufferAnywhere(open),
                    ops.bufferInAnotherWindow(open),
                    "a file open in an IDE window is that window's buffer");
            assertNull(ops.bufferInAnotherWindow(closed), "a closed file is read from disk");
            assertEquals("latin1", ops.editorConfigCharset(closed), ".editorconfig applies, as the IDE reads it");
            assertTrue(ops.trustForAgent(project), "the project is trusted");
            assertTrue(ops.sessionHistory().isEmpty(), "the ADE lists its chats from the catalog");
            ops.reloadUnmodified(open);
            ops.toggleToolWindow();
            ops.openToolWindow(true);
            ops.closeToolWindow();
            ops.setToolWindowAvailable(true);
            ops.refreshProjectTree();
            ops.openBackgroundBuffer(closed);
        });
    }

    @Test
    void aChatsAgentReachesItsFolderThroughTheFoldersServicesAndLetsThemGoWhenItEnds() throws Exception {
        start();
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            var registry = fx.windowManager.projectServices();
            int before = registry.leaseCount(project);
            AdeChatPlace place = new AdeChatPlace(sessions.chatOwner(), project);
            AgentSession chat = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));

            // ADE M2: the Editora Agent's tools reach the folder through its windowless bridge.
            McpBridge bridge = place.ops().editorBridge();
            assertNotNull(bridge, "a chat in a folder has the folder's bridge");
            assertFalse(bridge.hasWindow(), "so the model is offered no window-only tool");
            assertEquals(before + 1, registry.leaseCount(project), "the chat holds the folder's services");
            assertSame(bridge, place.ops().editorBridge(), "one bridge, one lease, for the chat's agent");
            assertNotNull(registry.live(project));

            chat.dispose(); // Stop, archive, or a new agent: the chat's agent ended
            assertEquals(before, registry.leaseCount(project), "its lease is gone; the set closes after a while");
            assertNotNull(place.ops().editorBridge(), "a new agent takes a new lease");
            assertEquals(before + 1, registry.leaseCount(project));
            chat.dispose();
            assertEquals(before, registry.leaseCount(project));

            AdeChatPlace privateFolder = new AdeChatPlace(sessions.chatOwner(), null);
            privateFolder.bind(new AgentSession(privateFolder, AtomicFileWrite.systemFileOperations()));
            assertNull(privateFolder.ops().editorBridge(), "a chat in a private folder has no folder services");
        });
    }

    @Test
    void anIdeChatIsAddedToTheCatalogOnceAndTheSidebarMenuActsOnIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        AgentOpsHost.rememberInCatalog(fx.shared, "acp-from-ide", project.toString(), "from the IDE", "claude");
        Await.until(() -> sessions.catalog().findByAcpSessionId("acp-from-ide").isPresent(), "the IDE's chat recorded");
        AgentOpsHost.rememberInCatalog(fx.shared, "acp-from-ide", project.toString(), "from the IDE", "claude");
        String id = sessions.catalog()
                .findByAcpSessionId("acp-from-ide")
                .orElseThrow()
                .id();
        Await.until(() -> onFx(() -> sessions.list().select(id)), "listed in the sidebar");
        FxTestSupport.runOnFx(() -> sessions.afterWrites(() -> {}));
        assertEquals(
                1,
                sessions.catalog().list().stream()
                        .filter(r -> "acp-from-ide".equals(r.acpSessionId()))
                        .count(),
                "a second start of the same chat touches it, adds none");

        // The sidebar's right-click rows act on the chat through the window's own actions.
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            javafx.scene.control.ListView<?> list = FxTestSupport.field(sessions.list(), "list");
            javafx.scene.control.ContextMenu menu = list.getContextMenu();
            menu.getOnShowing().handle(new javafx.stage.WindowEvent(menu, javafx.stage.WindowEvent.WINDOW_SHOWING));
            for (javafx.scene.control.MenuItem item : menu.getItems()) {
                String command = com.editora.editor.MenuChords.commandOf(item);
                if (AdeSessions.TOGGLE_PIN.equals(command) || AdeSessions.TOGGLE_UNREAD.equals(command)) {
                    item.fire();
                }
            }
        });
        Await.until(
                () -> recordOf(sessions, id).pinned() && recordOf(sessions, id).unread(), "pinned and unread");
        Dialogs.answerWith(asked -> null); // the rename is cancelled: nothing changes
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.ListView<?> list = FxTestSupport.field(sessions.list(), "list");
            javafx.scene.control.ContextMenu menu = list.getContextMenu();
            menu.getOnShowing().handle(new javafx.stage.WindowEvent(menu, javafx.stage.WindowEvent.WINDOW_SHOWING));
            for (javafx.scene.control.MenuItem item : menu.getItems()) {
                String command = com.editora.editor.MenuChords.commandOf(item);
                if (AdeSessions.RENAME_SESSION.equals(command) || AdeSessions.ARCHIVE_SESSION.equals(command)) {
                    item.fire();
                }
            }
        });
        Await.until(() -> recordOf(sessions, id).archived(), "archived from the menu");
        assertEquals("from the IDE", recordOf(sessions, id).title());
    }

    @Test
    void anUntrustedFolderAsksFirstAndAFailedTurnIsMarkedFailed() throws Exception {
        start();
        Path other = Files.createDirectories(dir.resolve("untrusted"));
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(other, AcpAgentRegistry.AgentDef.CLAUDE, ""));
            run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id, "a chat with no first prompt is made and shown");

        // While the question is open the chat waits on you; it sat under Done (M6 check S9).
        List<SessionRecord.Status> whileAsked = new ArrayList<>();
        Dialogs.answerWith(asked -> {
            sessions.list().shownChats().stream()
                    .filter(r -> r.id().equals(id))
                    .forEach(r -> whileAsked.add(sessions.list().shownStatus(r)));
            return null; // the trust question, answered Cancel: nothing is sent
        });
        FxTestSupport.runOnFx(() -> sessions.send("first #echo"));
        assertEquals(List.of(SessionRecord.Status.NEEDS_YOU), whileAsked);
        FxTestSupport.runOnFx(() -> {
            SessionRecord now = sessions.list().shownChats().stream()
                    .filter(r -> r.id().equals(id))
                    .findFirst()
                    .orElseThrow();
            assertEquals(now.status(), sessions.list().shownStatus(now), "answered: the chat shows what it is");
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals("first #echo", sessions.composer().text(), "the prompt is kept to send again");
            assertFalse(fx.shared.getTrustStore().isTrusted(other));
            assertTrue(sessions.chat(id).transcript().entries().isEmpty());
        });

        Dialogs.answerWith(asked -> asked.answer(ButtonBar.ButtonData.OK_DONE)); // Trust
        FxTestSupport.runOnFx(() -> sessions.send("now #fail"));
        assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getTrustStore().isTrusted(other)), "trusted from here on");
        awaitStatus(sessions, id, SessionRecord.Status.FAILED);
        FxTestSupport.runOnFx(() -> assertTrue(
                sessions.chat(id).transcript().entries().stream().anyMatch(e -> e instanceof TranscriptEvent.Failure),
                "the failure is in the transcript, with Retry"));
    }

    /** ADE review 2026-12, L1: Retry on an old failure sent a second prompt while a turn ran. */
    @Test
    void aRetryWhileATurnRunsSendsNoSecondPrompt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "#hang");
        Await.until(() -> onFx(() -> sessions.chat(id).transcript().busy()), "the turn runs");
        FxTestSupport.runOnFx(() -> {
            sessions.send("again #echo"); // what a Failure card's Retry calls, past the composer
            long prompts = sessions.chat(id).transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .count();
            assertEquals(1, prompts, "no second prompt while the turn runs");
        });
        assertEquals(com.editora.i18n.Messages.tr("ade.session.turnRunning"), echo());
        FxTestSupport.runOnFx(sessions::stop);
    }

    /** ADE review 2026-12, L3: archiving or deleting a chat an IDE window runs left its agent running. */
    @Test
    void aChatAnIdeWindowRunsIsNotArchivedOrDeletedFromTheAde() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        String id = showIdeChat(ide);
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        Dialogs.answerWith(asked -> asked.answer(ButtonBar.ButtonData.OK_DONE)); // a delete would be confirmed
        FxTestSupport.runOnFx(() -> {
            run(AdeSessions.ARCHIVE_SESSION);
            run(AdeSessions.DELETE_SESSION);
        });
        awaitCatalogWrites(sessions);
        SessionRecord r = recordOf(sessions, id);
        assertFalse(r.archived(), "an IDE window's chat stays");
        FxTestSupport.runOnFx(() -> {
            assertTrue(ide.session().isLive(), "its agent runs on, in the IDE window");
            assertSame(ide, sessions.chat(id).ide);
        });
        assertTrue(echo().contains(r.title()), echo());
    }

    /** ADE review 2026-12, L4: "Untitled" was stored in the language of the day and blocked the retitle. */
    @Test
    void aChatStartedWithNoPromptIsStoredUntitledAndNamedByItsFirstPrompt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "");
        awaitCatalogWrites(sessions);
        assertEquals("", recordOf(sessions, id).title(), "blank, not a word in today's language");
        FxTestSupport.runOnFx(() -> sessions.send("name it #echo"));
        Await.until(() -> "name it #echo".equals(recordOf(sessions, id).title()), "the first prompt names it");
    }

    /**
     * ADE review 2026-12, L5: a mistyped folder started the chat in a private folder without a word. The combo lists
     * projects now (docs/ade-projects.md, section 3), and a project whose folder is gone is the same case.
     */
    @Test
    @SuppressWarnings("unchecked")
    void aProjectWhoseFolderIsGoneStartsNoChat() throws Exception {
        start();
        AdeSessions sessions = openAde();
        Path file = Files.writeString(dir.resolve("not-a-folder.txt"), "x");
        boolean[] startDisabled = new boolean[1];
        String[] said = new String[1];
        Dialogs.answerWith(asked -> {
            ComboBox<AdeNewSessionDialog.Choice> folder = (ComboBox<AdeNewSessionDialog.Choice>)
                    asked.dialog().getDialogPane().lookup(".combo-box");
            AdeNewSessionDialog.Choice gone = new AdeNewSessionDialog.Choice("gone", file, true);
            folder.getItems().add(gone);
            folder.setValue(gone);
            startDisabled[0] = asked.dialog()
                    .getDialogPane()
                    .lookupButton(
                            asked.dialog().getDialogPane().getButtonTypes().getFirst())
                    .isDisable();
            said[0] = Dialogs.asked(asked.dialog()).content();
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        FxTestSupport.runOnFx(() -> run(AdeSessions.NEW_SESSION_DIALOG));
        FxTestSupport.runOnFx(() -> assertNull(sessions.shownId(), "no chat starts"));
        assertTrue(startDisabled[0], "Start waits for a folder");
        assertTrue(
                said[0].contains(com.editora.config.PathDisplay.collapseHome(file.toString())),
                "the dialog says what is wrong: " + said[0]);
        Dialogs.answerWith(asked -> {
            ComboBox<AdeNewSessionDialog.Choice> folder = (ComboBox<AdeNewSessionDialog.Choice>)
                    asked.dialog().getDialogPane().lookup(".combo-box");
            folder.setValue(folder.getItems().stream()
                    .filter(c -> c.folder() == null)
                    .findFirst()
                    .orElseThrow());
            return asked.answer(ButtonBar.ButtonData.OK_DONE);
        });
        FxTestSupport.runOnFx(() -> run(AdeSessions.NEW_SESSION_DIALOG));
        FxTestSupport.runOnFx(() -> assertNotNull(sessions.shownId(), "no project is allowed"));
    }

    /** ADE review 2026-12, L7: New Session offered the window's first project after a refocus on another. */
    @Test
    void newSessionOffersTheProjectTheWindowWasRefocusedOn() throws Exception {
        start();
        AdeSessions sessions = openAde();
        Path other = Files.createDirectories(dir.resolve("other"));
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(other)); // brings the open window to the front, on other
        FxTestSupport.runOnFx(
                () -> assertEquals(other, sessions.suggestedFolders().getFirst()));
    }

    /**
     * ADE review 2026-12 round 2, A4: a plan comment held for the turn's end, when that turn died, resumed the chat's
     * agent unasked (chat shown). It now waits in the composer, and nothing starts.
     */
    @Test
    void aCommentHeldForATurnThatDiedWaitsInTheComposerAndResumesNothing() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "first #echo");
        awaitStatus(sessions, id, SessionRecord.Status.DONE);
        AgentSession agent = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        FxTestSupport.runOnFx(() -> {
            sessions.send("now #die");
            assertTrue(sessions.chat(id).transcript().busy(), "the turn runs");
            sessions.sendAfterTurn(sessions.chat(id), "Held for later");
        });
        Await.until(() -> onFx(() -> "Held for later".equals(sessions.composer().text())), "the comment came back");
        assertFalse(
                Await.holdsWithin(
                        () -> onFx(() -> agent.isLive() || agent.transcript().busy()), java.time.Duration.ofSeconds(1)),
                "no agent was resumed for it");
    }

    /** Round 2, A4: a comment held for a hidden chat's turn, when that turn died, was lost. */
    @Test
    void aCommentHeldForAHiddenChatsDeadTurnWaitsForThatChat() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "first #echo");
        awaitStatus(sessions, first, SessionRecord.Status.DONE);
        String second = startChat(sessions, "second #echo");
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        Await.until(() -> onFx(() -> sessions.list().select(first)), "the first chat shown");
        AgentSession agent = FxTestSupport.callOnFx(() -> sessions.chat(first).session);
        FxTestSupport.runOnFx(() -> {
            assertEquals(first, sessions.shownId());
            sessions.send("now #die");
            sessions.sendAfterTurn(sessions.chat(first), "Held for later");
            assertTrue(sessions.list().select(second));
            assertEquals(second, sessions.shownId(), "the user moved on");
        });
        Await.until(() -> onFx(() -> !agent.transcript().busy()), "the first chat's turn died");
        FxTestSupport.runOnFx(() -> {}); // the held comment's runLater has run
        FxTestSupport.runOnFx(() -> assertEquals("", sessions.composer().text(), "not in the other chat's composer"));
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(first)));
        FxTestSupport.runOnFx(() ->
                assertEquals("Held for later", sessions.composer().text(), "it waits in its own chat's composer"));
        assertFalse(
                Await.holdsWithin(
                        () -> onFx(() -> agent.isLive() || agent.transcript().busy()), java.time.Duration.ofSeconds(1)),
                "and nothing resumed on its own");
    }

    /**
     * ADE review 2026-12 round 2, K6: when an IDE window closed, the chats the ADE showed from it went, but the
     * Terminal pane kept the shell of a folder only those chats worked in until the next chat switch.
     */
    @Test
    void closingTheIdeWindowEndsThePaneTerminalOfAFolderOnlyItsChatWorkedIn() throws Exception {
        start();
        Path ideRoot = fx.useProject();
        fx.shared.getTrustStore().trust(ideRoot);
        Path ideFolder = ideRoot.toAbsolutePath().normalize();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        String id = showIdeChat(ide);
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        assertEquals(ideRoot.toString(), recordOf(sessions, id).projectFolder(), "the IDE's chat works in its project");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run("tool.adeTerminal"));
        AdeTerminalPane terminal = FxTestSupport.callOnFx(
                () -> (AdeTerminalPane) sessions.sidePanes().pane("terminal"));
        Await.until(() -> onFx(() -> terminal.terminals().containsKey(ideFolder)), "a shell in the IDE chat's folder");
        startChat(sessions, "here #echo");
        Await.until(
                () -> onFx(() -> terminal.terminals()
                        .containsKey(project.toAbsolutePath().normalize())),
                "a shell in the new chat's folder");
        FxTestSupport.runOnFx(() -> {
            assertTrue(terminal.terminals().containsKey(ideFolder), "kept while the IDE's chat is shown here");
            assertTrue(fx.windowManager.requestClose(fx.controller));
        });
        Await.until(
                () -> onFx(() -> !fx.windowManager.liveControllers().contains(fx.controller)), "the IDE window closed");
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(id));
            assertFalse(terminal.terminals().containsKey(ideFolder), "its folder's shell ended with it");
        });
    }

    /** ADE review 2026-12, L13: a closed IDE window stayed reachable from the ADE until another chat was shown. */
    @Test
    void closingTheIdeWindowLetsGoOfTheChatTheAdeShowedFromIt() throws Exception {
        start();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        String id = showIdeChat(ide);
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> {
            assertNotNull(sessions.view());
            assertTrue(fx.windowManager.requestClose(fx.controller));
        });
        Await.until(
                () -> onFx(() -> !fx.windowManager.liveControllers().contains(fx.controller)), "the IDE window closed");
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(id), "no chat is kept from the closed window");
            assertNull(sessions.view(), "no view is left on the closed window's transcript");
            assertEquals(id, sessions.shownId(), "the chat is still the one shown, as it now is");
        });
    }

    /** Smoke F4: a first launch with the ADE alone never asked which keymap, and Emacs was the default. */
    @Test
    void anAdeOnlyFirstLaunchAsksWhichKeysAndTheAnswerIsTheAppsKeymap() throws Exception {
        start();
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setKeymapChosen(false));
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            assertNotNull(sessions.center().lookup(".ade-keymap-card"), "the empty state asks which keys");
            javafx.scene.control.Button intellij = sessions.center().lookupAll(".welcome-keymap-choice").stream()
                    .map(javafx.scene.control.Button.class::cast)
                    .filter(b -> "intellij".equals(b.getUserData()))
                    .findFirst()
                    .orElseThrow();
            intellij.fire();
        });
        Await.until(
                () -> onFx(() -> "intellij".equals(fx.shared.getSettings().getKeymap())
                        && fx.shared.getSettings().isKeymapChosen()),
                "the choice is the app's keymap, and it is not asked again");
        Await.until(
                () -> onFx(() -> sessions.center().lookup(".ade-keymap-card") == null),
                "the question goes once answered");
    }

    /** Chat {@code acpId}'s title in {@code agent-sessions.json} (the downgrade mirror), or null when it is not there. */
    private @org.jspecify.annotations.Nullable String mirrorLabel(String acpId) {
        try {
            return FxTestSupport.callOnFx(() -> {
                var history = fx.shared.agentSessionsIfRead();
                return history == null
                        ? null
                        : history.getList().stream()
                                .filter(e -> e.sessionId().equals(acpId))
                                .map(com.editora.config.AgentSessionHistory.Entry::label)
                                .findFirst()
                                .orElse(null);
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
