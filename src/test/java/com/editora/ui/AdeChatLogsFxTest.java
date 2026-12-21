package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE chat's transcript log end to end (ADE review 2026-12-10, U17 and U16): a chat writes what it shows to {@code
 * sessions/<id>.jsonl}; in the next ADE window it is shown read-only from that log, with no agent started; a first
 * prompt resumes it with what the log showed and is sent, and the log is not written twice; Search Sessions finds its
 * words and shows the place.
 */
@Tag("fx")
class AdeChatLogsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ConsoleFindBar.typingPauseForTest(0);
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

    /**
     * {@code scenario}: the fake agent's; "ok" only resumes, "load" replays a chat it loads, "resumereplay" replays a
     * resume unannounced.
     */
    private void start(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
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

    /**
     * Closes the ADE window and waits until what it handed over is in the logs. Closing hands each chat's last lines to
     * the catalog's write chain ({@link AdeChatLogs#flushAll}), which writes them off the FX thread after the window is
     * gone: a log read before that chain ran misses them.
     */
    private void closeAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE window closed");
        awaitWrites();
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat is done");
        return id;
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    /** Waits until every catalog write queued so far has run: the transcript logs' lines among them. */
    private void awaitWrites() throws Exception {
        SessionCatalogs.of(fx.shared).run(c -> {}).get(10, TimeUnit.SECONDS);
    }

    private Path logOf(String id) {
        return dir.resolve("config").resolve("sessions").resolve(id + ".jsonl");
    }

    /** The prompts a log or a transcript shows, in order. */
    private static List<String> prompts(List<?> shown) {
        List<String> out = new ArrayList<>();
        for (Object o : shown) {
            if (o instanceof TranscriptEvent.UserPrompt p) {
                out.add(p.text());
            }
        }
        return out;
    }

    /** What the focused side shows in the middle: a chat's transcript, or a closed chat's read-only view. */
    private @Nullable Node center() {
        Node root = fx.ade().stage().getScene().getRoot();
        Node past = root.lookup(".ade-past-chat");
        return past != null ? past : root.lookup(".ade-transcript");
    }

    /**
     * {@code replayed}: the first prompt the resumed chat shows, the log's when the agent does not replay the chat,
     * else the agent's replay of it, which replaces what the log showed.
     */
    private void aClosedChatIsShownFromItsLogAndAPromptResumesIt(String scenario, String replayed) throws Exception {
        start(scenario);
        AdeSessions first = openAde();
        String id = startDone(first, "remember the walrus #echo");
        awaitWrites();
        Await.until(
                () -> {
                    try {
                        return prompts(TranscriptLog.read(logOf(id))).equals(List.of("remember the walrus #echo"));
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the turn is in the chat's log");
        closeAde();

        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        Await.until(
                () -> onFx(() -> center() instanceof AdePastChat past && past.transcript() != null),
                "the closed chat is shown read-only from its log");
        FxTestSupport.runOnFx(() -> {
            assertNull(second.chat(id), "showing it starts no agent");
            AdePastChat past = (AdePastChat) center();
            TranscriptModel shown =
                    java.util.Objects.requireNonNull(past.transcript()).model();
            assertEquals(List.of("remember the walrus #echo"), prompts(shown.entries()));
            second.send("and the carpenter #echo"); // the composer under it: resumes it, then sends
        });
        Await.until(
                () -> onFx(() -> {
                    AdeChat chat = second.chat(id);
                    return chat != null
                            && chat.transcript().entries().stream()
                                    .anyMatch(e -> e instanceof TranscriptEvent.AgentText t
                                            && t.text().contains("PROMPT[[and the carpenter #echo]]"))
                            && !chat.transcript().busy();
                }),
                "the prompt resumed the chat and was answered");
        FxTestSupport.runOnFx(() -> assertEquals(
                List.of(replayed, "and the carpenter #echo"),
                prompts(second.chat(id).transcript().entries()),
                "the chat shows its first turn once, then the new one"));
        Await.until(
                () -> onFx(() -> recordOf(second, id).status() == SessionRecord.Status.DONE),
                "the second turn is done");
        closeAde(); // the writers hand over what they hold
        assertEquals(
                List.of("remember the walrus #echo", "and the carpenter #echo"),
                prompts(TranscriptLog.read(logOf(id))),
                "the log has each turn once: neither the fill nor the agent's replay is written again");
    }

    @Test
    void aClosedChatOfAnAgentThatOnlyResumesKeepsWhatItsLogShows() throws Exception {
        aClosedChatIsShownFromItsLogAndAPromptResumesIt("ok", "remember the walrus #echo");
    }

    @Test
    void aClosedChatOfAnAgentThatLoadsChatsShowsTheAgentsReplayInstead() throws Exception {
        aClosedChatIsShownFromItsLogAndAPromptResumesIt("load", "replayed prompt");
    }

    @Test
    void aClosedChatOfAnAgentThatReplaysUnannouncedShowsTheReplayOnce() throws Exception {
        aClosedChatIsShownFromItsLogAndAPromptResumesIt("resumereplay", "replayed prompt");
    }

    @Test
    void searchSessionsFindsWordsInEveryLogAndShowsThePlace() throws Exception {
        start("ok");
        AdeSessions first = openAde();
        String walrus = startDone(first, "the walrus said #echo");
        startDone(first, "something else #echo");
        closeAde();

        AdeSessions second = openAde();
        List<AdeChatLogs.Found> found = new ArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> second.logs.search("WALRUS", f -> {
            found.addAll(f);
            done.countDown();
        }));
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertTrue(found.size() >= 1, "found: " + found);
        assertTrue(found.stream().allMatch(f -> f.record().id().equals(walrus)), "only the walrus chat: " + found);
        assertEquals("prompt", found.getFirst().hit().kind());

        FxTestSupport.runOnFx(() -> {
            QuickOpen<AdeChatLogs.Found> picker = second.logs.showFound("walrus", found);
            assertNotNull(picker, "the places are listed");
            assertTrue(picker.isShown());
            picker.hide();
            second.logs.go(found.getFirst(), "walrus"); // the place chosen
        });
        Await.until(
                () -> onFx(() -> center() instanceof AdePastChat past
                        && past.transcript() != null
                        && past.transcript().findHit() != null),
                "the chat is shown and the words found in it");
        FxTestSupport.runOnFx(() -> {
            AdePastChat past = (AdePastChat) center();
            assertEquals(walrus, second.shownId());
            assertTrue(java.util.Objects.requireNonNull(past.transcript())
                    .findBar()
                    .isShowing());
            past.transcript().findBar().close();
            fx.ade().registry().run(AdeSessions.FIND_IN_TRANSCRIPT);
            assertTrue(past.transcript().findBar().isShowing(), "Find in Transcript opens the bar on a closed chat");
        });
    }
}
