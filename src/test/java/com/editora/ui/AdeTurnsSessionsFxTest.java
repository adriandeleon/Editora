package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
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
 * A prompt sent during a turn (G4), a rewind of the agent's conversation and a fork (G6) in a real ADE window, its
 * agent the test's {@link FakeAcpAgent} in its {@code steer} scenario: it says Editora's {@code steer}, {@code rewind}
 * and {@code fork} as the Claude Code CLI agent does, so the ADE treats it as it treats that agent.
 */
@Tag("fx")
class AdeTurnsSessionsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AtomicLong now = new AtomicLong(1_000_000);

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

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("steer"));
            shared.getTrustStore().trust(project);
        });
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
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.idleForTest(now::get, 1_000, 6));
        return sessions;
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

    private static String replies(TranscriptModel transcript) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.AgentText text) {
                out.append(text.text());
            }
        }
        return out.toString();
    }

    private static List<TranscriptEvent.UserPrompt> prompts(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .map(TranscriptEvent.UserPrompt.class::cast)
                .toList();
    }

    /** What the fake agent wrote to {@code file}, once it has written it whole. */
    private static String written(Path file) throws InterruptedException {
        return Await.value(
                () -> {
                    try {
                        String text = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
                        return text.isEmpty() ? null : text;
                    } catch (java.io.IOException halfWritten) {
                        return null;
                    }
                },
                "what the agent wrote to " + file.getFileName());
    }

    private static void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    private static void awaitIdle(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && onFx(() -> !sessions.chat(id).transcript().busy());
                },
                "the turn is done");
    }

    /**
     * G4: Send during turn on a queued row writes the prompt into the turn that runs, under the uuid the transcript
     * shows it with, marked "sent during the turn"; the turn goes on with it. With the Enter setting, Send itself does.
     */
    @Test
    void aQueuedPromptSentDuringTheTurnGoesIntoItAndEnterCanDoItToo() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> transcript.busy() && replies(transcript).contains("working")), "the turn runs");

        submit(sessions, "and the tests");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, sessions.chatActions.queued(id).size(), "queued: the setting is Queue by default");
            List<String> labels = sessions.composer().queueRows().getFirst().getChildren().stream()
                    .filter(Button.class::isInstance)
                    .map(n -> ((Button) n).getText())
                    .toList();
            assertEquals(tr("ade.queue.sendDuringTurn"), labels.getFirst(), labels.toString());
            fx.ade().registry().run(AdeSessions.SEND_DURING_TURN); // the row's button, from the palette
            assertTrue(sessions.chatActions.queued(id).isEmpty(), "off the queue");
        });
        Await.until(() -> onFx(() -> replies(transcript).contains("STEERED[[and the tests|")), "the agent took it");
        FxTestSupport.runOnFx(() -> {
            TranscriptEvent.UserPrompt during = prompts(transcript).get(1);
            assertTrue(during.duringTurn());
            assertEquals(1, during.turn(), "it joined turn 1");
            assertNotNull(during.messageId());
            assertTrue(
                    replies(transcript).contains("STEERED[[and the tests|" + during.messageId() + "]]"),
                    "the agent got it under the uuid the transcript shows: " + replies(transcript));
            assertEquals(1, transcript.turn());
        });
        awaitIdle(sessions, id);

        // The setting: Enter sends into the turn.
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setAdeEnterDuringTurn(Settings.ADE_ENTER_STEER));
        submit(sessions, "again #hang");
        Await.until(() -> onFx(() -> transcript.busy() && transcript.turn() == 2), "turn 2 runs");
        Await.until(() -> onFx(() -> sessions.chat(id).session.canSteer()), "the agent can take a prompt");
        submit(sessions, "steer it");
        FxTestSupport.runOnFx(
                () -> assertTrue(sessions.chatActions.queued(id).isEmpty(), "not queued: sent into the turn"));
        Await.until(() -> onFx(() -> replies(transcript).contains("STEERED[[steer it|")), "Enter sent it into turn 2");
        FxTestSupport.runOnFx(() -> assertTrue(prompts(transcript).getLast().duringTurn()));
    }

    /** G4: a prompt sent into a turn that has ended (no turn runs) stays queued and says why. */
    @Test
    void aPromptThatCannotGoIntoTheTurnStaysQueued() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work #hang");
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.SEND_DURING_TURN);
            assertEquals(tr("ade.queue.empty"), fx.ade().echoText(), "nothing queued");
        });
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(
                () -> onFx(() -> transcript.busy() && replies(transcript).contains("working")),
                "the turn runs"); // its cancel needs the agent's session
        AgentPanel.Outgoing later = new AgentPanel.Outgoing("later", List.of(), false);
        FxTestSupport.runOnFx(() -> {
            sessions.chatActions.queue(sessions.chat(id), later);
            fx.ade().registry().run(AdeSessions.STOP); // stops the turn and pauses the queue: "later" stays
        });
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn stopped");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of(later), sessions.chatActions.queued(id), "paused by Stop");
            sessions.chatActions.sendDuringTurn(sessions.chat(id), later); // no turn runs to take it
            assertEquals(List.of(later), sessions.chatActions.queued(id), "kept, first in the queue");
            assertEquals(tr("ade.queue.cannotSteer"), fx.ade().echoText());
        });
    }

    /**
     * G6: Files and Conversation rewinds the agent too, at the last message before the rewound prompt; a released
     * session is rewound as it resumes.
     */
    @Test
    void filesAndConversationRewindsTheAgentAtTheMessageBeforeThePrompt() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "one");
        awaitIdle(sessions, id);
        submit(sessions, "two");
        TranscriptModel transcript =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        Await.until(() -> onFx(() -> transcript.turn() == 2), "turn 2 started");
        awaitIdle(sessions, id);
        String before = FxTestSupport.callOnFx(() -> transcript.resumePoint(2));
        assertNotNull(before, "turn 1's reply was named");
        assertFalse(before.isEmpty());
        String prompt = FxTestSupport.callOnFx(() -> prompts(transcript).get(1).messageId());
        assertNotNull(prompt);

        Dialogs.answerWith(asked -> asked.answer(tr("ade.rewind.scope.conversation")));
        FxTestSupport.runOnFx(() -> sessions.chatActions.rewind(sessions.chat(id), 2));
        Path rewound = project.resolve(FakeAcpAgent.REWOUND);
        assertEquals("rewind:" + before + "|" + prompt, written(rewound));
        Await.until(
                () -> onFx(() -> transcript.entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.Line l
                                && l.text().equals(tr("ade.rewind.conversation.done")))),
                "the transcript says so");
        FxTestSupport.runOnFx(() -> assertEquals(null, sessions.chat(id).rewindNote, "no note: it forgot"));
        Files.delete(rewound);

        // Released, then rewound to its first prompt: the rewind goes with the resume.
        String other = startChat(sessions, "other"); // the first chat is no longer shown
        awaitIdle(sessions, other);
        FxTestSupport.runOnFx(() -> {
            now.addAndGet(1_000_000);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(id));
            AgentSession released = sessions.chat(id).session;
            assertTrue(released.rewindsConversation(), "known from the agent it ran");
            released.rewindConversation(1).thenAccept(done -> assertFalse(done, "waits for the resume"));
            assertTrue(released.rewindWaits());
            sessions.show(sessions.catalog().find(id).orElseThrow());
            sessions.send("three");
        });
        String first =
                FxTestSupport.callOnFx(() -> prompts(transcript).getFirst().messageId());
        assertNotNull(first);
        assertEquals("resume:|" + first, written(rewound), "the resume carried the rewind, to before the first");
        Await.until(() -> onFx(() -> !sessions.chat(id).session.rewindWaits()), "done once resumed");
    }

    /** G6: a side session asked to start with the parent's conversation starts its agent as a fork of it. */
    @Test
    void aSideSessionStartedWithTheConversationForksTheParentsSession() throws Exception {
        AdeSessions sessions = openAde();
        String parent = startChat(sessions, "hi");
        awaitIdle(sessions, parent);
        String parentAcp = FxTestSupport.callOnFx(
                () -> sessions.catalog().find(parent).orElseThrow().acpSessionId());
        assertNotNull(parentAcp);
        FxTestSupport.runOnFx(() -> {
            sessions.askSideSession = offer -> Optional.of(new AdeNewSessionDialog.Request(
                    project, offer.agent(), "child", false, "", "", null, null, parentAcp));
            fx.ade().registry().run(AdeSessions.NEW_SIDE_SESSION);
        });
        String child = FxTestSupport.callOnFx(sessions::shownId);
        assertFalse(parent.equals(child));
        Path forked = project.resolve(FakeAcpAgent.FORKED);
        assertEquals(parentAcp, written(forked), "the child's agent was asked to fork the parent's session");
        String title = FxTestSupport.callOnFx(
                () -> AdeSessionList.titleOf(sessions.catalog().find(parent).orElseThrow()));
        FxTestSupport.runOnFx(() -> assertTrue(sessions.chat(child).transcript().entries().stream()
                .anyMatch(e -> e instanceof TranscriptEvent.Line l
                        && l.text().equals(tr("ade.newSideSession.forked", title)))));
    }
}
