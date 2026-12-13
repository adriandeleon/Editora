package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SubagentRun;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE chat whose agent runs subagents (docs/ade-side-sessions.md, A1): {@link FakeAcpAgent}'s {@code #subagents}
 * turn announces two child sessions, sends each its own text and calls, and asks permission on one of them. The chat
 * keeps each child as a {@link SubagentRun} of its transcript, never as its own words, and the permission card names
 * the subagent that asks.
 */
@Tag("fx")
class AdeSubagentRunsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Opens the ADE, starts a chat on the fake agent with the {@code #subagents} turn, and waits for its request. */
    private AdeChat startSubagents() throws Exception {
        return start("Split the work #subagents");
    }

    /** Opens the ADE, starts a chat on the fake agent with {@code prompt}, and waits for a request of its turn. */
    private AdeChat start(String prompt) throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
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
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && sessions.chat(id).transcript().pendingPermissions() > 0),
                "a subagent asks to run the tests");
        return FxTestSupport.callOnFx(() -> sessions.chat(id));
    }

    private static List<String> chatText(TranscriptModel t) {
        return t.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.AgentText)
                .map(e -> ((TranscriptEvent.AgentText) e).text())
                .toList();
    }

    @Test
    void eachSubagentIsARunOfTheChatAndItsRequestNamesIt() throws Exception {
        AdeChat chat = startSubagents();
        TranscriptModel t = FxTestSupport.callOnFx(chat::transcript);

        List<SubagentRun> runs = FxTestSupport.callOnFx(t::runs);
        assertEquals(
                List.of("Explore the code", "Check the tests"),
                runs.stream().map(SubagentRun::title).toList());
        SubagentRun a = runs.get(0);
        SubagentRun b = runs.get(1);
        assertEquals("task-a", a.toolCallId(), "linked after it was announced");
        assertEquals("task-b", b.toolCallId(), "linked before it was announced");
        assertEquals(2, (int) FxTestSupport.callOnFx(t::activeRuns));
        assertEquals(
                SubagentRun.REQUIRES_ACTION,
                FxTestSupport.callOnFx(() -> t.run(b.id())).state(),
                "waiting on its request");

        // A's own steps: its text joined, its call ended, its thought.
        List<TranscriptEvent> texts = FxTestSupport.callOnFx(() -> t.runTexts(a.id()));
        assertTrue(texts.contains(new TranscriptEvent.AgentText("Reading the code.")), texts.toString());
        assertTrue(texts.contains(new TranscriptEvent.Thought("hmm")), texts.toString());
        List<AcpJson.ToolCall> calls = FxTestSupport.callOnFx(() -> t.runCalls(a.id()));
        assertEquals(1, calls.size());
        assertEquals("completed", calls.get(0).status());

        // None of it is the chat's own.
        List<String> own = FxTestSupport.callOnFx(() -> chatText(t));
        assertFalse(own.stream().anyMatch(s -> s.contains("Reading")), own.toString());
        assertTrue(FxTestSupport.callOnFx(() -> t.entries().stream()
                .noneMatch(e -> e instanceof TranscriptEvent.ToolCall c
                        && ("read-1".equals(c.call().id())
                                || "run-1".equals(c.call().id())))));

        // The card says which subagent asks.
        TranscriptEvent.Permission card = FxTestSupport.callOnFx(() -> t.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Permission)
                .map(e -> (TranscriptEvent.Permission) e)
                .reduce((x, y) -> y)
                .orElseThrow());
        assertTrue(
                card.request().title().contains("Check the tests"),
                card.request().title());
        assertTrue(card.request().title().contains("mvn test"), card.request().title());
        assertEquals(b.id(), card.request().sessionId());

        // Allowed: both end, and so does the turn.
        FxTestSupport.runOnFx(() -> t.settlePermission(card.id(), "once"));
        Await.until(
                () -> onFx(() -> chatText(t).stream().anyMatch(s -> s.contains("SUBAGENTS-DONE:once"))),
                "the agent heard the answer");
        assertEquals(0, (int) FxTestSupport.callOnFx(t::activeRuns));
        assertEquals(
                "completed",
                FxTestSupport.callOnFx(() -> t.runCalls(b.id())).get(0).status());
        assertTrue(FxTestSupport.callOnFx(() -> t.runTexts(b.id()))
                .contains(new TranscriptEvent.AgentText("Tests pass.")));
    }

    @Test
    void aBackgroundSubagentsRequestOutlivesItsTurnUntilAnswered() throws Exception {
        AdeChat chat = start("Scan it #bgask"); // its request shown while the turn runs
        TranscriptModel t = FxTestSupport.callOnFx(chat::transcript);
        Files.createFile(dir.resolve("project").resolve(FakeAcpAgent.GATE)); // now the turn ends
        Await.until(() -> onFx(() -> !t.busy()), "the turn ends while the subagent's request waits");
        String g = FxTestSupport.callOnFx(() -> t.runs().get(0).id());
        assertEquals(1, (int) FxTestSupport.callOnFx(t::pendingPermissions), "its request still waits");
        assertEquals(1, (int) FxTestSupport.callOnFx(t::activeRuns));

        long card = FxTestSupport.callOnFx(() -> t.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Permission)
                .mapToLong(e -> ((TranscriptEvent.Permission) e).id())
                .max()
                .orElseThrow());
        FxTestSupport.runOnFx(() -> t.settlePermission(card, "once"));
        Await.until(
                () -> onFx(() -> t.runTexts(g).contains(new TranscriptEvent.AgentText("BG-ANSWER:once"))),
                "the subagent heard the answer");
        Await.until(() -> onFx(() -> t.activeRuns() == 0), "it ends");
    }

    @Test
    void stoppingASubagentEndsItAndAnswersItsRequestCancelled() throws Exception {
        AdeChat chat = startSubagents();
        TranscriptModel t = FxTestSupport.callOnFx(chat::transcript);
        String b = FxTestSupport.callOnFx(() -> t.runs().get(1).id());

        assertTrue(FxTestSupport.callOnFx(() -> chat.agentSession().cancelSubagent(b)));
        Await.until(
                () -> onFx(() -> chatText(t).stream().anyMatch(s -> s.equals("SUBAGENTS-DONE:"))),
                "the agent heard its request was cancelled");
        SubagentRun stopped = FxTestSupport.callOnFx(() -> t.run(b));
        assertEquals(SubagentRun.IDLE, stopped.state());
        assertEquals("cancelled", stopped.stopReason(), "ended as stopped");
        assertEquals(0, (int) FxTestSupport.callOnFx(t::pendingPermissions));
        assertEquals(0, (int) FxTestSupport.callOnFx(t::activeRuns));
        assertFalse(FxTestSupport.callOnFx(() -> chat.agentSession().cancelSubagent(b)), "nothing left to stop");
    }
}
