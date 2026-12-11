package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
import com.editora.session.SessionRecord;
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
 * The ADE's attention follow-ups against a real ACP agent ({@link FakeAcpAgent}) (docs/ade-sessions.md, "Attention"):
 * the next session waiting on you, auto-advance after an answer (and with it off), Ctrl+1…9's
 * {@code ade.goToSession<n>}, and the desktop notifications each kind of notice is worth. No real notification is
 * posted: {@link AgentOpsHost#poster} is swapped for a list.
 */
@Tag("fx")
class AdeAttentionFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private final List<String> posted = new CopyOnWriteArrayList<>();
    private BiConsumer<String, String> realPoster;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (realPoster != null) {
            AgentOpsHost.poster = realPoster;
        }
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private AdeSessions openAde(java.util.function.Consumer<Settings> settings) throws Exception {
        realPoster = AgentOpsHost.poster;
        AgentOpsHost.poster = (title, body) -> posted.add(title + " | " + body);
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            settings.accept(s);
            shared.getTrustStore().trust(project);
        });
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
        AdeSessions sessions = FxTestSupport.callOnFx(
                () -> (AdeSessions) fx.windowManager.ade().content());
        FxTestSupport.runOnFx(() -> sessions.attention.windowFocused = () -> true); // you look at the ADE window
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
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    private static SessionRecord.Status status(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.list().shownChats().stream()
                .filter(r -> r.id().equals(id))
                .findFirst()
                .map(SessionRecord::status)
                .orElse(SessionRecord.Status.IDLE));
    }

    private static void awaitStatus(AdeSessions sessions, String id, SessionRecord.Status want) throws Exception {
        try {
            waitStatus(sessions, id, want);
        } catch (AssertionError e) {
            throw new AssertionError(e.getMessage() + ", is " + statusOrError(sessions, id), e);
        }
    }

    private static void waitStatus(AdeSessions sessions, String id, SessionRecord.Status want) throws Exception {
        Await.until(
                () -> {
                    try {
                        return status(sessions, id) == want;
                    } catch (Exception e) {
                        return false;
                    }
                },
                id + " listed as " + want);
    }

    private static String statusOrError(AdeSessions sessions, String id) {
        try {
            return String.valueOf(status(sessions, id));
        } catch (Exception e) {
            return e.toString();
        }
    }

    /**
     * Answers the question of the chat shown with Allow. A card on screen keeps its own grace period, on the real
     * clock (a click already on its way does not answer it), so Allow is pressed until the question settles.
     */
    private void answerShown(AdeSessions sessions) throws Exception {
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> {
                    TranscriptModel transcript = sessions.chat(id).transcript();
                    if (transcript.pendingPermissions() > 0 && id.equals(sessions.shownId())) {
                        fx.windowManager.ade().registry().run(AdeSessions.ALLOW);
                    }
                    return transcript.pendingPermissions() == 0;
                }),
                "the question of " + id + " answered");
    }

    private boolean said(String text) {
        return onFx(() -> fx.windowManager.ade().messages().stream()
                .anyMatch(e -> e.text().equals(text)));
    }

    @Test
    void theNextWaitingIsAfterTheOneSelectedRoundToTheStartNeverItself() {
        SessionRecord a = SessionRecord.create("claude", "/p", "a", 1).withStatus(SessionRecord.Status.NEEDS_YOU);
        SessionRecord b = SessionRecord.create("claude", "/p", "b", 2).withStatus(SessionRecord.Status.DONE);
        SessionRecord c = SessionRecord.create("claude", "/p", "c", 3).withStatus(SessionRecord.Status.NEEDS_YOU);
        java.util.function.Predicate<SessionRecord> waits = r -> r.status() == SessionRecord.Status.NEEDS_YOU;
        List<SessionRecord> shown = List.of(a, b, c);
        assertEquals(c, AdeAttention.nextWaiting(shown, b.id(), waits));
        assertEquals(a, AdeAttention.nextWaiting(shown, c.id(), waits), "round to the start");
        assertEquals(a, AdeAttention.nextWaiting(shown, null, waits), "nothing selected: the first");
        assertEquals(null, AdeAttention.nextWaiting(List.of(a, b), a.id(), waits), "never itself");
        assertEquals(null, AdeAttention.nextWaiting(List.of(), null, waits));
    }

    /**
     * M6 smoke S3: a permission question put "answer in the AI Agent panel" in the ADE's status line. The ADE has no
     * such panel; the question is the transcript's card, and the line says so.
     */
    @Test
    void aPermissionQuestionSaysToAnswerInTheTranscript() throws Exception {
        AdeSessions sessions = openAde(s -> {});
        String id = startChat(sessions, "Ask #planask");
        awaitStatus(sessions, id, SessionRecord.Status.NEEDS_YOU);
        Await.until(() -> said(tr("ade.status.permissionWaiting")), "the status line points to the transcript");
        assertFalse(said(tr("status.agent.permissionWaiting")), "not to the IDE's AI Agent panel");
    }

    @Test
    void answeringMovesOnToTheNextWaitingSessionAndTheJumpFindsIt() throws Exception {
        AdeSessions sessions = openAde(s -> {});
        String first = startChat(sessions, "First #planask");
        awaitStatus(sessions, first, SessionRecord.Status.NEEDS_YOU);
        String second = startChat(sessions, "Second #planask");
        awaitStatus(sessions, second, SessionRecord.Status.NEEDS_YOU);
        assertEquals(second, FxTestSupport.callOnFx(sessions::shownId));

        // The jump: from the second, the only other one waiting is the first.
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().registry().run(AdeSessions.NEXT_WAITING));
        assertEquals(first, FxTestSupport.callOnFx(sessions::shownId));
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().registry().run(AdeSessions.NEXT_WAITING));
        assertEquals(second, FxTestSupport.callOnFx(sessions::shownId), "round to the start");

        // Answered, the second asks nothing more: the first, still waiting, comes forward.
        answerShown(sessions);
        Await.until(() -> onFx(() -> first.equals(sessions.shownId())), "auto-advance to the first session");
        String title = FxTestSupport.callOnFx(() -> sessions.list().selected().title());
        Await.until(() -> said(tr("ade.session.advanced", title)), "the echo area says where it went");

        // Answered too: none waits, and the jump says so.
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        answerShown(sessions);
        awaitStatus(sessions, first, SessionRecord.Status.DONE);
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        assertEquals(first, FxTestSupport.callOnFx(sessions::shownId), "nothing to move on to");
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().registry().run(AdeSessions.NEXT_WAITING));
        assertTrue(said(tr("ade.session.noneWaiting")));
    }

    /**
     * ADE full review 2026-12-10, T1: showing a chat replays its kept history, answered requests too; a replayed
     * answer moved on to the chat that waits now, so a chat with an answered request could not be read.
     */
    @Test
    void showingAChatWithAnAnsweredRequestWhileAnotherWaitsStaysOnIt() throws Exception {
        AdeSessions sessions = openAde(s -> {});
        String answered = startChat(sessions, "Answered #planask");
        awaitStatus(sessions, answered, SessionRecord.Status.NEEDS_YOU);
        answerShown(sessions);
        awaitStatus(sessions, answered, SessionRecord.Status.DONE);
        String waiting = startChat(sessions, "Waiting #planask");
        awaitStatus(sessions, waiting, SessionRecord.Status.NEEDS_YOU);
        assertEquals(waiting, FxTestSupport.callOnFx(sessions::shownId));

        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(answered)));
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertEquals(answered, FxTestSupport.callOnFx(sessions::shownId), "no jump to the waiting chat");
        assertFalse(said(tr("ade.session.advanced", "Waiting #planask")));
    }

    /**
     * ADE full review 2026-12-10, T2: the replayed end of a turn read git for the chat being left; a switch now reads
     * once, for the chat shown.
     */
    @Test
    void aSwitchReadsTheHeaderOnceForTheChatShown() throws Exception {
        AdeSessions sessions = openAde(s -> {});
        String first = startChat(sessions, "First #echo");
        awaitStatus(sessions, first, SessionRecord.Status.DONE);
        String second = startChat(sessions, "Second #echo");
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        Await.until(() -> onFx(() -> sessions.header().idle()), "the header read");
        int before = FxTestSupport.callOnFx(() -> sessions.header().reads());

        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(first)));
        Await.until(() -> onFx(() -> sessions.header().idle()), "the header read again");
        FxTestSupport.drainFx();
        assertEquals(1, FxTestSupport.callOnFx(() -> sessions.header().reads()) - before, "one read, for the first");
    }

    @Test
    void withAutoAdvanceOffAnAnswerStaysOnTheSession() throws Exception {
        AdeSessions sessions = openAde(s -> s.setAdeAutoAdvance(false));
        String first = startChat(sessions, "First #planask");
        awaitStatus(sessions, first, SessionRecord.Status.NEEDS_YOU);
        String second = startChat(sessions, "Second #planask");
        awaitStatus(sessions, second, SessionRecord.Status.NEEDS_YOU);
        answerShown(sessions);
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        assertEquals(second, FxTestSupport.callOnFx(sessions::shownId));
    }

    @Test
    void controlDigitGoesToTheNthSessionAsListed() throws Exception {
        AdeSessions sessions = openAde(s -> {});
        String first = startChat(sessions, "First");
        awaitStatus(sessions, first, SessionRecord.Status.DONE);
        String second = startChat(sessions, "Second");
        awaitStatus(sessions, second, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> {
            List<SessionRecord> shown = sessions.list().shownChats();
            assertEquals(2, shown.size());
            AdeController ade = fx.windowManager.ade();
            assertTrue(ade.registry().run(AdeSessions.GO_TO_SESSION + 2));
            assertEquals(shown.get(1).id(), sessions.shownId());
            assertTrue(ade.registry().run(AdeSessions.GO_TO_SESSION + 1));
            assertEquals(shown.get(0).id(), sessions.shownId());
            assertTrue(ade.registry().run(AdeSessions.GO_TO_SESSION + 9));
            assertEquals(shown.get(0).id(), sessions.shownId(), "no ninth session: nothing moves");
        });
        assertTrue(said(tr("ade.session.noNth", 9)));
    }

    @Test
    void notificationsFollowEachKindsSetting() throws Exception {
        AdeSessions sessions = openAde(s -> {
            s.setAdeNotifyNeedsYou(Settings.ADE_NOTIFY_NOT_VIEWING);
            s.setAdeNotifyDone(Settings.ADE_NOTIFY_ALWAYS);
            s.setAdeNotifyFailed(Settings.ADE_NOTIFY_OFF);
        });
        // Looking at the session it asks in: no notice for its question. Its end is "always".
        String watched = startChat(sessions, "Watched #planask");
        awaitStatus(sessions, watched, SessionRecord.Status.NEEDS_YOU);
        assertTrue(posted.isEmpty(), "you were looking at it: " + posted);
        answerShown(sessions);
        awaitStatus(sessions, watched, SessionRecord.Status.DONE);
        Await.until(() -> posted.size() == 1, "the end of its turn posted");
        assertTrue(posted.getFirst().endsWith(tr("agent.notify.done")), posted.toString());

        // The window in the back: its question is posted, once.
        FxTestSupport.runOnFx(() -> sessions.attention.windowFocused = () -> false);
        String away = startChat(sessions, "Away #planask");
        awaitStatus(sessions, away, SessionRecord.Status.NEEDS_YOU);
        Await.until(() -> posted.size() == 2, "the question posted");
        assertTrue(posted.get(1).endsWith(tr("agent.notify.needsYou")), posted.toString());
        assertTrue(posted.get(1).contains("Away"), "titled by the session: " + posted);

        // Notifications off for that kind: nothing.
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setAdeNotifyNeedsYou(Settings.ADE_NOTIFY_OFF));
        String quiet = startChat(sessions, "Quiet #planask");
        awaitStatus(sessions, quiet, SessionRecord.Status.NEEDS_YOU);
        FxTestSupport.drainFx();
        assertEquals(2, posted.size(), posted.toString());
    }

    /** A chat on the split view's other side is one you look at too: no "not viewing" notice for it. */
    @Test
    void aSessionOnTheSplitViewsOtherSideIsLookedAt() throws Exception {
        AdeSessions sessions = openAde(s -> s.setAdeNotifyNeedsYou(Settings.ADE_NOTIFY_NOT_VIEWING));
        String asking = startChat(sessions, "Asking #echo");
        awaitStatus(sessions, asking, SessionRecord.Status.DONE);
        String other = startChat(sessions, "Other #echo");
        awaitStatus(sessions, other, SessionRecord.Status.DONE);
        FxTestSupport.runOnFx(() -> {
            fx.windowManager.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // other on the left, the right focused
            assertTrue(sessions.list().select(asking));
        });
        FxTestSupport.drainFx();
        posted.clear();
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("Ask #planask");
            sessions.composer().submit();
            sessions.focusSide(sessions.split().left()); // the asking chat stays on screen, on the other side
            assertEquals(asking, sessions.otherShownId());
        });
        awaitStatus(sessions, asking, SessionRecord.Status.NEEDS_YOU);
        FxTestSupport.drainFx();
        assertEquals(asking, FxTestSupport.callOnFx(sessions::otherShownId), "still on the other side");
        assertTrue(posted.isEmpty(), "it is on screen, on the other side: " + posted);
    }
}
