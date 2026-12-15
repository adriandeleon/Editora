package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.AttentionStats;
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
 * H12 of docs/ade-harness-wants.md in a real ADE window: a session shown again after it worked unseen says so in one
 * line over its transcript, and × takes the line away; a turn that looks stuck posts a notification and is counted with
 * the Stop that ends it; a finished turn posts one, while you are not looking, only when its reply asks you something.
 */
@Tag("fx")
class AdeSinceYouLeftFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final AdeAttention.Poster realPoster = AdeAttention.poster;
    private final List<String> posted = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeAttention.poster = realPoster;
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

    /** An ADE window whose agent is the fake one in {@code scenario}; its notifications go to {@link #posted}. */
    private AdeSessions openAde(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            s.setMcpSupport(false);
            shared.getTrustStore().trust(project);
        });
        AdeAttention.poster = (title, body, action, clicked) -> {
            synchronized (posted) {
                posted.add(body);
            }
        };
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
        FxTestSupport.runOnFx(() -> sessions.attention.windowFocused = () -> false); // you are elsewhere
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

    private static void awaitIdle(AdeSessions sessions, String id, int turn) throws InterruptedException {
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().turn() == turn
                        && !sessions.chat(id).transcript().busy()),
                "turn " + turn + " ended");
    }

    private @org.jspecify.annotations.Nullable Node strip() throws Exception {
        return FxTestSupport.callOnFx(
                () -> fx.ade().stage().getScene().getRoot().lookup("." + AdeSinceYouLeft.STYLE));
    }

    private AttentionStats.Week week() {
        return AttentionStats.in(dir.resolve("config")).thisWeek();
    }

    private List<String> posted() {
        synchronized (posted) {
            return List.copyOf(posted);
        }
    }

    @Test
    void aSessionShownAgainSaysWhatChangedWhileItWasNot() throws Exception {
        AdeSessions sessions = openAde("ok");
        String first = startChat(sessions, "hello");
        awaitIdle(sessions, first, 1);
        String second = startChat(sessions, "other"); // the first is left, its turn over
        awaitIdle(sessions, second, 1);
        assertNull(strip(), "a new session has nothing to say");
        Path file = project.resolve("made.txt");
        FxTestSupport.runOnFx(() -> sessions.lifecycle().sendTo(sessions.chat(first), "#write " + file));
        awaitIdle(sessions, first, 2);
        Await.until(() -> Files.exists(file), "the agent wrote its file");

        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(first)));
        Await.until(() -> onFx(() -> first.equals(sessions.shownId())), "the first session shown again");
        Node line = strip();
        assertNotNull(line, "the Since you left line");
        String said = FxTestSupport.callOnFx(line::getAccessibleText);
        assertTrue(said.startsWith(tr("ade.since.line", "").strip()), said);
        assertTrue(said.contains(tr("ade.since.turns", 1)), said);
        assertTrue(said.contains(tr("ade.since.files", 1)), said);

        FxTestSupport.runOnFx(() -> ((Button) line.lookup(".ade-since-close")).fire());
        assertNull(strip(), "× takes it away");

        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(second)));
        Await.until(() -> onFx(() -> second.equals(sessions.shownId())), "the second shown");
        assertNull(strip(), "nothing happened to the second while it was not shown");
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(first)));
        Await.until(() -> onFx(() -> first.equals(sessions.shownId())), "the first shown again");
        assertNull(strip(), "its news was read: nothing new since");
    }

    @Test
    void aTurnThatLooksStuckNotifiesAndItsStopIsCounted() throws Exception {
        AdeSessions sessions = openAde("ok");
        String id = startChat(sessions, "work #loop");
        Await.until(() -> onFx(() -> sessions.list().looksStuck(id)), "the chat looks stuck");
        Await.until(() -> posted().contains(tr("ade.notify.stuck")), "the Looks stuck notification");
        assertEquals(1, week().get(AttentionStats.Kind.LOOKS_STUCK));
        FxTestSupport.runOnFx(() -> sessions.lifecycle().stop(sessions.chat(id)));
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the turn stopped");
        assertEquals(1, week().get(AttentionStats.Kind.STOPPED));
    }

    @Test
    void aFinishedTurnNotifiesOnlyWhenItsReplyAsksSomething() throws Exception {
        AdeSessions sessions = openAde("ok");
        String id = startChat(sessions, "plain work");
        awaitIdle(sessions, id, 1);
        FxTestSupport.runOnFx(() -> {}); // the turn's end has run
        assertFalse(posted().contains(tr("agent.notify.done")), "a turn that asks nothing posts nothing");
        assertFalse(posted().contains(tr("ade.notify.question")));
        FxTestSupport.runOnFx(() -> sessions.lifecycle().sendTo(sessions.chat(id), "#echo should I go on?"));
        awaitIdle(sessions, id, 2);
        Await.until(() -> posted().contains(tr("ade.notify.question")), "the question's notification");
    }
}
