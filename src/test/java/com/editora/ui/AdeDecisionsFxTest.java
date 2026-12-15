package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionContinuity;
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
 * H9 of docs/ade-harness-wants.md end to end, with the fake ACP agent: a message pinned from its hover row joins the
 * session's Decisions; the agent's compaction is a divider in the transcript; the next prompt carries the Decisions
 * once, and says so under it; the one after does not; the Plan pane lists them; the file beside the log keeps them. A
 * queued prompt is kept too: a window closed and opened again shows it paused, never sent by itself.
 */
@Tag("fx")
class AdeDecisionsFxTest {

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

    private void closeAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE window closed");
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

    private static void awaitDone(AdeSessions sessions, String id, int turns) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && chat != null
                            && !chat.transcript().busy()
                            && prompts(chat.transcript()).size() == turns;
                }),
                "turn " + turns + " is done");
    }

    private static List<TranscriptEvent.UserPrompt> prompts(TranscriptModel transcript) {
        return transcript.entries().stream()
                .filter(TranscriptEvent.UserPrompt.class::isInstance)
                .map(TranscriptEvent.UserPrompt.class::cast)
                .toList();
    }

    private static String lastReply(TranscriptModel transcript) {
        String reply = transcript.lastReply();
        return reply == null ? "" : reply;
    }

    private static void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    private Path continuityOf(String id) {
        return dir.resolve("config").resolve("sessions").resolve(id + SessionCatalog.CONTINUITY_SUFFIX);
    }

    @Test
    void aPinnedMessageGoesToTheAgentOnceAfterACompactionAndThePlanPaneListsIt() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "Use Postgres, never MySQL #echo");
        awaitDone(sessions, id, 1);

        // Pin on the prompt's hover row.
        FxTestSupport.runOnFx(() -> {
            // The flow lays out its cells a pulse later, and only those in view: the prompt's node, built if none is.
            AdeTranscript shown = sessions.shownTranscript();
            AdeTranscriptEntry prompt = shown.entries().stream()
                    .filter(AdeTranscriptEntry.Prompt.class::isInstance)
                    .findFirst()
                    .orElseThrow();
            Node pin = shown.nodeFor(prompt).lookup(".ade-prompt-pin");
            assertTrue(pin instanceof Button, "the prompt's hover row offers Pin");
            ((Button) pin).fire();
            assertEquals(tr("ade.decisions.pinned"), fx.ade().echoText());
            ((Button) pin).fire();
            assertEquals(tr("ade.decisions.alreadyPinned"), fx.ade().echoText(), "pinned once");
            assertTrue(sessions.decisions().pinned(id, "Use Postgres, never MySQL #echo"));
        });
        Await.until(
                () -> SessionContinuity.read(continuityOf(id))
                        .has(SessionContinuity.Kind.PINNED, "Use Postgres, never MySQL #echo"),
                "the file beside the log keeps it");

        // The agent compacts its context: a divider, and the next prompt carries the Decisions once.
        submit(sessions, "#compact");
        awaitDone(sessions, id, 2);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            assertTrue(
                    t.entries().stream()
                            .anyMatch(e -> e instanceof TranscriptEvent.Compacted c
                                    && c.trigger().equals("auto")
                                    && c.preTokens() == 120_000),
                    "the transcript holds the compaction");
            assertTrue(
                    sessions.shownTranscript().entries().stream()
                            .anyMatch(AdeTranscriptEntry.Compacted.class::isInstance),
                    "drawn as a divider");
        });

        submit(sessions, "next step #echo");
        awaitDone(sessions, id, 3);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel t = sessions.chat(id).transcript();
            String reply = lastReply(t);
            assertTrue(reply.contains("PROMPT[[<decisions>⏎"), reply);
            assertTrue(reply.contains("- [Pinned] Use Postgres, never MySQL #echo⏎</decisions>"), reply);
            assertTrue(reply.endsWith("next step #echo]]"), "the user's prompt after it: " + reply);
            TranscriptEvent.UserPrompt shown = prompts(t).getLast();
            assertEquals("next step #echo", shown.text(), "the prompt shows as typed");
            assertEquals(tr("ade.decisions.sent"), shown.context(), "a line under it says the Decisions went");
        });

        submit(sessions, "and then #echo");
        awaitDone(sessions, id, 4);
        FxTestSupport.runOnFx(() -> assertTrue(
                lastReply(sessions.chat(id).transcript()).contains("PROMPT[[and then #echo]]"),
                "once: the next prompt goes alone"));

        // The Plan pane lists them; × takes one out.
        FxTestSupport.runOnFx(() -> {
            AdePlanPane plan = new AdePlanPane();
            plan.setDecisions(sessions.decisions());
            plan.followChat(
                    sessions.chat(id).context(sessions.catalog().find(id).orElseThrow()));
            assertEquals(1, plan.decisions().shown().size());
            assertTrue(plan.decisions().view().isVisible());
            Node remove = plan.view().lookup(".ade-decision-remove");
            assertTrue(remove instanceof Button);
            ((Button) remove).fire();
            assertTrue(plan.decisions().shown().isEmpty());
            assertFalse(plan.decisions().view().isVisible(), "no decisions: the part hides");
            plan.dispose();
        });
    }

    @Test
    void aQueuedPromptIsKeptAndShownPausedWhenTheChatIsOpenedAgain() throws Exception {
        start();
        AdeSessions first = openAde();
        String id = startChat(first, "work #hang");
        TranscriptModel transcript = FxTestSupport.callOnFx(() -> first.chat(id).transcript());
        Await.until(() -> onFx(transcript::busy), "the turn runs");
        submit(first, "then the docs #echo");
        FxTestSupport.runOnFx(() -> assertEquals(1, first.chatActions.queued(id).size(), "queued"));
        FxTestSupport.runOnFx(first::stop); // the queue pauses
        Await.until(() -> onFx(() -> !transcript.busy()), "the turn stopped");
        Await.until(
                () -> SessionContinuity.read(continuityOf(id)).queue().stream()
                        .anyMatch(q -> q.text().equals("then the docs #echo")),
                "the queue is kept beside the log");
        closeAde();

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.OPEN_SESSION));
        Await.until(
                () -> onFx(() ->
                        second.chat(id) != null && second.chatActions.queued(id).size() == 1),
                "the kept queue is back");
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    "then the docs #echo",
                    second.chatActions.queued(id).getFirst().text());
            assertTrue(second.chatActions.paused(id), "paused: it waits for Send now");
            assertTrue(
                    prompts(second.chat(id).transcript()).stream()
                            .noneMatch(p -> p.text().contains("the docs")),
                    "never sent by itself");
            assertTrue(second.composer().history().contains("work #hang"), "Up recalls the chat's prompts");
        });
    }
}
