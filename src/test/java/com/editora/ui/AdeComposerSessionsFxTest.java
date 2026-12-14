package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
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

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE composer with a real chat (ADE review 2026-12-10, batches B7–B9): what it attaches reaches the agent, a
 * prompt sent while a turn runs waits in the chat's queue (Send now, Edit, Remove), the agent's usage and slash
 * commands show, and an effort level the agent offers is a chip. The agent is the test's {@link FakeAcpAgent}.
 */
@Tag("fx")
class AdeComposerSessionsFxTest {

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
        Dialogs.answerWith(null);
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

    private void start(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Foo.java"), "class Foo {\n    void bar() {\n    }\n}\n");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            shared.getTrustStore().trust(project);
        });
    }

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

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static void awaitDone(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    return r != null && r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the turn is done");
    }

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    private static List<String> prompts(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .map(e -> ((TranscriptEvent.UserPrompt) e).text())
                .toList();
    }

    private String echo() throws Exception {
        return FxTestSupport.callOnFx(() -> fx.ade().echoText());
    }

    /** Sends {@code text} from the composer, as Enter does. */
    private static void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    /** Before: AdeChatPlace.attachments answered an empty list, so nothing attached ever reached the agent. */
    @Test
    void aFileAttachedInTheComposerReachesTheAgent() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        Path notes = Files.writeString(dir.resolve("notes.txt"), "remember this");
        FxTestSupport.runOnFx(() -> sessions.composer().addMention(AgentMention.upload(notes)));
        submit(sessions, "read it #attached");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> replies(transcript).contains("ATTACHED[[notes.txt]]")), "the agent got the file");
        FxTestSupport.runOnFx(() -> {
            TranscriptEvent.UserPrompt sent = transcript.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p
                            && p.text().contains("#attached"))
                    .map(TranscriptEvent.UserPrompt.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    tr("agent.attached", AgentMention.upload(notes).label()),
                    sent.context(),
                    "the prompt says what went with it");
            assertTrue(sessions.composer().mentions().isEmpty());
        });
    }

    /** Before: the ADE's @ list did not exist. It offers the chat folder's files and symbols, walked off the FX thread. */
    @Test
    void theAtListOffersTheChatFoldersFilesAndSymbols() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("");
            sessions.composer().focusInput();
            sessions.composer().setText("@Fo");
        });
        Await.until(
                () -> onFx(() -> sessions.composer().suggestions().items().stream()
                        .anyMatch(s -> s.title().equals("Foo.java"))),
                "the folder's file is offered");
        FxTestSupport.runOnFx(() -> sessions.composer().setText("@bar"));
        Await.until(
                () -> onFx(() -> sessions.composer().suggestions().items().stream()
                        .anyMatch(s -> s.title().equals("Foo.bar"))),
                "a symbol of the folder is offered");
    }

    /** Before: Send was refused while a turn ran. It queues, and the prompt goes as the turn ends. */
    @Test
    void aPromptSentWhileATurnRunsWaitsAndGoesAsTheTurnEnds() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #gated");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "next #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sessions.chatActions.queued(id).size(), "queued, not sent");
            assertEquals(1, sessions.composer().queueRows().size(), "a row over the field");
            assertEquals(List.of("work #gated"), prompts(transcript));
        });
        assertEquals(tr("ade.queue.queued"), echo());
        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // the turn ends on its own
        Await.until(() -> onFx(() -> replies(transcript).contains("PROMPT[[next #echo]]")), "sent as the turn ended");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.chatActions.queued(id).isEmpty());
            assertTrue(sessions.composer().queueRows().isEmpty());
        });
    }

    /**
     * UI/UX review 2026-12-11, C14 (decision 1). Before: Stop with prompts queued ended the turn and sent the next
     * prompt at once. Stop pauses the queue: the rows stay under "Queue paused" and nothing goes; Send now on a row
     * sends it and the queue goes on after it.
     */
    @Test
    void stopPausesTheQueueAndSendNowGoesOn() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "a #echo");
        submit(sessions, "b #echo");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.STOP)); // as Esc and the Stop button do
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn stopped");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of("work #hang"), prompts(transcript), "nothing went");
            assertEquals(2, sessions.chatActions.queued(id).size(), "both still queued");
            assertTrue(sessions.chatActions.paused(id));
            assertEquals(2, sessions.composer().queueRows().size(), "the rows stay");
            assertEquals(tr("ade.queue.paused"), sessions.composer().queuePausedText());
        });
        FxTestSupport.runOnFx(() -> {
            AdeChat chat = sessions.chat(id);
            sessions.chatActions.sendNow(chat, sessions.chatActions.queued(id).get(1));
        });
        Await.until(
                () -> onFx(() ->
                        prompts(transcript).equals(List.of("work #hang", "b #echo", "a #echo")) && !transcript.busy()),
                "b now, then the queue went on with a");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.chatActions.queued(id).isEmpty());
            assertFalse(sessions.chatActions.paused(id));
            assertEquals("", sessions.composer().queuePausedText());
        });
    }

    /** C14: a prompt sent from the composer while the queue is paused goes, and the queue goes on after it. */
    @Test
    void aPromptSentFromTheComposerResumesAPausedQueue() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> transcript.busy() && replies(transcript).contains("working")), "the turn runs");
        submit(sessions, "a #echo");
        FxTestSupport.runOnFx(sessions::stop);
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn stopped");
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(() -> sessions.chatActions.paused(id)));
        submit(sessions, "c #echo");
        Await.until(
                () -> onFx(() ->
                        prompts(transcript).equals(List.of("work #hang", "c #echo", "a #echo")) && !transcript.busy()),
                "c, then the queue went on with a");
        assertTrue(FxTestSupport.callOnFx(() -> sessions.chatActions.queued(id).isEmpty()));
    }

    /** C14: a turn that failed pauses its queue rather than sending what was queued after it. */
    @Test
    void aFailedTurnPausesTheQueue() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #gatedfail");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> transcript.busy() && replies(transcript).contains("working")), "the turn runs");
        submit(sessions, "a #echo");
        Files.createFile(project.resolve(FakeAcpAgent.GATE)); // now the turn fails
        Await.until(() -> onFx(() -> sessions.chatActions.paused(id)), "the queue paused");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    transcript.entries().stream().anyMatch(e -> e instanceof TranscriptEvent.Failure),
                    "the turn failed");
            assertEquals(List.of("work #gatedfail"), prompts(transcript), "nothing went after it");
            assertEquals(1, sessions.chatActions.queued(id).size());
            assertEquals(tr("ade.queue.paused"), sessions.composer().queuePausedText());
        });
    }

    /** Send now stops the turn and sends that prompt first; the others follow, one turn each, in their order. */
    @Test
    void sendNowStopsTheTurnAndSendsThatPromptFirst() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "a #echo");
        submit(sessions, "b #echo");
        FxTestSupport.runOnFx(() -> {
            AgentPanel.Outgoing b = sessions.chatActions.queued(id).get(1);
            sessions.chatActions.sendNow(sessions.chat(id), b);
        });
        Await.until(
                () -> onFx(() ->
                        prompts(transcript).equals(List.of("work #hang", "b #echo", "a #echo")) && !transcript.busy()),
                "b first, then a");
        assertTrue(FxTestSupport.callOnFx(() -> sessions.chatActions.queued(id).isEmpty()));
    }

    /** Edit takes a queued prompt back to the field; Remove drops one; neither is sent. */
    @Test
    void editAndRemoveTakeAPromptOutOfTheQueue() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "drop me");
        submit(sessions, "change me");
        FxTestSupport.runOnFx(() -> {
            AdeChat chat = sessions.chat(id);
            List<AgentPanel.Outgoing> q = sessions.chatActions.queued(id);
            press(sessions.composer().queueRows().get(0), "ade.queue.remove"); // drop me
            press(sessions.composer().queueRows().get(0), "ade.queue.edit"); // change me
            assertTrue(sessions.chatActions.queued(id).isEmpty());
            // A row pressed twice (its prompt gone meanwhile) does nothing.
            sessions.chatActions.sendNow(chat, q.get(0));
            sessions.chatActions.edit(chat, q.get(0));
            sessions.chatActions.remove(chat, q.get(0));
            assertTrue(sessions.chatActions.queued(id).isEmpty());
            assertEquals("change me", sessions.composer().text());
            assertTrue(sessions.composer().queueRows().isEmpty());
        });
        FxTestSupport.runOnFx(sessions::stop);
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn ended");
        FxTestSupport.runOnFx(() -> assertEquals(List.of("work #hang"), prompts(transcript), "nothing else went"));
    }

    /** Fires the button of queue row {@code row} whose text is {@code key}'s. */
    private static void press(javafx.scene.layout.HBox row, String key) {
        row.getChildren().stream()
                .filter(n -> n instanceof javafx.scene.control.Button b
                        && b.getText().equals(tr(key)))
                .map(javafx.scene.control.Button.class::cast)
                .findFirst()
                .orElseThrow()
                .fire();
    }

    /** A chat archived with prompts queued keeps them for its composer and says so; none goes to its agent. */
    @Test
    void aQueueOfAnArchivedChatIsGivenBackNotSent() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "first #echo");
        submit(sessions, "second #echo");
        Dialogs.answerWith(asked -> asked.answers().stream()
                .filter(a -> a.role() != javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE)
                .findFirst()
                .orElseThrow()); // archiving a working chat may ask first
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(id);
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> onFx(() -> sessions.chatActions.queued(id).isEmpty()), "the queue left the archived chat");
        String title = FxTestSupport.callOnFx(
                () -> sessions.catalog().find(id).map(AdeSessionList::titleOf).orElseThrow());
        assertEquals(tr("ade.plan.notSentHidden", title), echo());
        assertEquals(List.of("work #hang"), prompts(transcript), "none went to its agent");
    }

    /**
     * A queue whose agent ended is kept, never resumed on its own. Send now on its row puts the prompt back in the
     * field and starts the agent again (as any prompt to an ended agent does, H2); Enter then sends it.
     */
    @Test
    void aQueueWhoseAgentEndedWaitsForSendNow() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        submit(sessions, "after #echo");
        FxTestSupport.runOnFx(() -> sessions.chat(id).agentSession().dispose()); // its agent ends mid-turn
        Await.until(() -> onFx(() -> tr("ade.queue.held", 1).equals(fx.ade().echoText())), "held");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sessions.chatActions.queued(id).size(), "still queued");
            assertEquals(List.of("work #hang"), prompts(transcript), "not sent on its own");
            AdeChat chat = sessions.chat(id);
            sessions.chatActions.sendNow(chat, sessions.chatActions.queued(id).getFirst());
            assertTrue(sessions.chatActions.queued(id).isEmpty());
            assertEquals("after #echo", sessions.composer().text(), "back in the field");
        });
        Await.until(
                () -> onFx(() -> {
                    AdeChat chat = sessions.chat(id);
                    AgentSession session = chat == null ? null : chat.agentSession();
                    return session != null
                            && session.isLive()
                            && !chat.transcript().busy();
                }),
                "its agent started again");
        FxTestSupport.runOnFx(() -> sessions.composer().submit());
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("PROMPT[[after #echo]]")),
                "Enter sent it");
    }

    /** Before: no usage in the ADE (U5); and the agent's slash commands reached the session but no list (U4). */
    @Test
    void theAgentsUsageAndSlashCommandsShowInTheComposer() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "count #usage");
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> {
            String meter = sessions.composer().meterText();
            assertTrue(meter.startsWith(tr("ade.context.percent", 90)), meter);
            assertTrue(meter.contains("$0.42"), meter);
            assertTrue(sessions.composer().meterWarns(), "90 % warns");
        });
        submit(sessions, "offer #commands");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> replies(transcript).contains("offered") && !transcript.busy()), "offered");
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("/");
            assertTrue(
                    sessions.composer().suggestions().items().stream()
                            .map(AgentSuggestions.Suggestion::title)
                            .toList()
                            .containsAll(List.of("/compact", "/review")),
                    "the agent's own commands");
        });
    }

    /**
     * UI/UX review 2026-12-11, C15. Before: the ADE's / list had only the agent's commands, and none at all before the
     * agent offered them, saying nothing. Editora's own rows come first and run the window's commands; until the agent
     * offers its commands, a last row says so; once it has, they follow Editora's, a name already taken left out.
     */
    @Test
    void theSlashListOffersEditorasRowsFirstThenTheAgents() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("/");
            List<String> titles = sessions.composer().suggestions().items().stream()
                    .map(AgentSuggestions.Suggestion::title)
                    .toList();
            assertEquals(
                    List.of("/new", "/side", "/model", "/mode", "/review", "/undo", "/rewind", "/copy"),
                    titles.subList(0, AdeChatActions.OWN_SLASH.size()),
                    "Editora's rows first");
            assertEquals(tr("ade.slash.noAgentCommands"), titles.getLast(), "the agent has offered none yet");
        });
        java.util.concurrent.atomic.AtomicBoolean asked = new java.util.concurrent.atomic.AtomicBoolean();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> {
                asked.set(true);
                return Optional.empty();
            };
            sessions.composer().setText("/ne");
            sessions.composer().suggestions().choose();
        });
        assertTrue(asked.get(), "/new runs the window's New Session");
        assertEquals("", FxTestSupport.callOnFx(() -> sessions.composer().text()), "and leaves the field empty");
        submit(sessions, "offer #commands");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> replies(transcript).contains("offered") && !transcript.busy()), "offered");
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("/");
            List<String> titles = sessions.composer().suggestions().items().stream()
                    .map(AgentSuggestions.Suggestion::title)
                    .toList();
            assertEquals("/compact", titles.getLast(), "the agent's own after Editora's");
            assertEquals(1, titles.stream().filter("/review"::equals).count(), "/review once: Editora's");
            assertFalse(titles.contains(tr("ade.slash.noAgentCommands")));
        });
    }

    /** C15: before an agent is up (a closed session, one starting), the / list says its commands come once it is. */
    @Test
    void theSlashNoteSaysTheAgentsCommandsComeOnceItHasStarted() throws Exception {
        start("ok");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).agentSession());
        assertEquals(
                tr("ade.slash.noAgentCommands"),
                FxTestSupport.callOnFx(() -> AdeChatActions.slashNote(session)),
                "up, and none offered yet");
        FxTestSupport.runOnFx(session::dispose);
        Await.until(() -> onFx(() -> !session.isLive()), "its agent ended");
        assertEquals(tr("ade.slash.agentNotStarted"), FxTestSupport.callOnFx(() -> AdeChatActions.slashNote(session)));
    }

    /** Before: no effort or reasoning level (U13). A level the agent offers is a chip, and a pick switches it. */
    @Test
    void anEffortLevelTheAgentOffersIsAChipThatSwitchesIt() throws Exception {
        start("effort");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        awaitDone(sessions, id);
        Await.until(() -> onFx(() -> sessions.composer().effortChip().isVisible()), "the effort chip shows");
        FxTestSupport.runOnFx(() -> {
            AdeChoiceChip chip = sessions.composer().effortChip();
            assertEquals(tr("ade.choice.effort.chip", "Medium"), chip.button.getText());
            chip.button.getItems().stream()
                    .filter(i -> i.getText().startsWith("High"))
                    .findFirst()
                    .orElseThrow()
                    .fire();
        });
        Await.until(
                () -> onFx(() -> tr("ade.choice.effort.chip", "High")
                        .equals(sessions.composer().effortChip().button.getText())),
                "the agent took the level");
        assertEquals(
                "high",
                FxTestSupport.callOnFx(() -> sessions.chat(id).agentSession().effortId()));
    }

    /**
     * G10 (docs/ade-acp-v2.md §6): an agent with models the v1 way and its effort as a config option, whose config
     * answer carries the options alone. Before, picking an effort emptied the model and mode chips.
     */
    @Test
    void pickingAnEffortKeepsTheModelAndModeChipsOfAnAgentThatOffersThemTheV1Way() throws Exception {
        start("mixed");
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello");
        awaitDone(sessions, id);
        Await.until(() -> onFx(() -> sessions.composer().effortChip().isVisible()), "the effort chip shows");
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).agentSession());
        int models = FxTestSupport.callOnFx(() -> session.models().size());
        int modes = FxTestSupport.callOnFx(() -> session.modes().size());
        assertTrue(models > 0 && modes > 0, "the v1 catalogs are offered");
        FxTestSupport.runOnFx(() -> sessions.composer().effortChip().button.getItems().stream()
                .filter(i -> i.getText().startsWith("High"))
                .findFirst()
                .orElseThrow()
                .fire());
        Await.until(() -> onFx(() -> "high".equals(session.effortId())), "the agent took the level");
        FxTestSupport.runOnFx(() -> {
            assertEquals(models, session.models().size(), "the model chip keeps its models");
            assertEquals(modes, session.modes().size(), "and the mode chip its modes");
            assertTrue(sessions.composer().modelChip().isVisible());
            assertTrue(sessions.composer().modeChip().isVisible());
        });
    }
}
