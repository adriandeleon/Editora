package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.command.CommandRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transcript cards' buttons as commands (KBD-01, Pauta 6.2.0; the M6 audit's P1): Implement, Approve only, Reject
 * and Open plan on the task list, Review, Undo and the recap's buttons on the wrap-up card, and a failed turn's Retry.
 * Each is registered in the ADE window, has a Session menu row (the recap buttons the palette only), runs what its
 * button runs, and is grayed with its reason while its card does not show.
 */
@Tag("fx")
class AdeCardCommandsFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    /** The cards' commands, all of them. */
    private static final List<String> COMMANDS = List.of(
            AdeSessions.IMPLEMENT_PLAN,
            AdeSessions.APPROVE_PLAN,
            AdeSessions.REJECT_PLAN,
            AdeSessions.OPEN_PLAN,
            AdeSessions.REVIEW_TURN,
            AdeSessions.UNDO_TURN,
            AdeSessions.RETRY_TURN,
            AdeSessions.RECAP_FIRST,
            AdeSessions.RECAP_SECOND);

    /** The ones with a row in the Session menu. */
    private static final List<String> MENU_ROWS = COMMANDS.subList(0, 7);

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

    private AdeSessions openAde(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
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
            registry().run(AdeSessions.NEW_SESSION);
        });
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    private CommandRegistry registry() {
        return fx.ade().registry();
    }

    /** Why the menu bar's row for {@code id} cannot run now; null when it can. */
    private @Nullable String menuReason(String id) {
        try {
            AdeChrome.Menus menus = FxTestSupport.field(fx.ade(), "menus");
            return menus.unavailableSentence(id);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The shown chat's plan made ripe: its grace period over, so an action on it counts at once. */
    private static void pastGrace(AdeSessions sessions) {
        AdeTranscript view = sessions.view();
        assertNotNull(view);
        long ahead = 2 * AgentCoordinator.PERMISSION_GRACE_NANOS;
        view.setPermissionClock(() -> System.nanoTime() + ahead);
    }

    private static void awaitState(AdeSessions sessions, AdeTurnCards.State state) throws InterruptedException {
        Await.until(
                () -> onFx(() -> sessions.view() != null
                        && sessions.view().turnCards().state() == state
                        && !sessions.view().busy()),
                "the cards show " + state);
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

    private static long prompts(TranscriptModel transcript, String text) {
        return transcript.entries().stream()
                .filter(e ->
                        e instanceof TranscriptEvent.UserPrompt p && p.text().equals(text))
                .count();
    }

    @Test
    void everyCardButtonIsACommandWithItsMenuRowGrayedWhileItsCardDoesNotShow() throws Exception {
        AdeSessions sessions = openAde("plan");
        FxTestSupport.runOnFx(() -> {
            for (String id : COMMANDS) {
                assertTrue(registry().get(id).isPresent(), id + " is a command of the ADE window");
            }
            assertTrue(sessions.allMenuCommands().containsAll(MENU_ROWS), "the Session menu has a row for each");
        });
        // No chat yet: every one is grayed, saying why.
        for (String id : COMMANDS.subList(0, 4)) {
            assertEquals(tr("ade.cards.why.noPlan"), FxTestSupport.callOnFx(() -> menuReason(id)), id);
        }
        assertEquals(tr("ade.cards.why.noRetry"), FxTestSupport.callOnFx(() -> menuReason(AdeSessions.RETRY_TURN)));

        String id = startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            for (String plan : COMMANDS.subList(0, 4)) {
                assertNull(menuReason(plan), plan + " runs while the plan waits");
            }
            assertEquals(tr("ade.cards.why.noFiles"), menuReason(AdeSessions.REVIEW_TURN));
            assertEquals(tr("ade.cards.why.noButton"), menuReason(AdeSessions.RECAP_FIRST));
            pastGrace(sessions);
            registry().run(AdeSessions.IMPLEMENT_PLAN); // what the Session menu's row and the palette run
        });
        String implement = "MODE[code] PROMPT[[" + tr("ade.plan.implementPrompt") + "]]";
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains(implement)),
                "Implement, run as a command, switched the agent to Code and asked it to carry the plan out");
        awaitState(sessions, AdeTurnCards.State.DONE);
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.cards.why.noPlan"), menuReason(AdeSessions.IMPLEMENT_PLAN), "no plan waits now");
            registry().run(AdeSessions.IMPLEMENT_PLAN);
            assertEquals(tr("ade.cards.why.noPlan"), fx.ade().echoText(), "and it says so when run");
        });
    }

    @Test
    void approveOnlyRunsFromItsCommand() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startChat(sessions, "Plan a fix #plan");
        awaitState(sessions, AdeTurnCards.State.PLAN);
        FxTestSupport.runOnFx(() -> {
            pastGrace(sessions);
            registry().run(AdeSessions.APPROVE_PLAN);
        });
        Await.until(
                () -> onFx(() -> "code".equals(sessions.chat(id).session.modeId())),
                "Approve only, run as a command, left the plan mode");
        FxTestSupport.runOnFx(() -> assertEquals(
                0L, prompts(sessions.chat(id).transcript(), tr("ade.plan.implementPrompt")), "and asked for no work"));
    }

    @Test
    void openPlanAndRejectRunFromTheirCommands() throws Exception {
        AdeSessions sessions = openAde("ok");
        startChat(sessions, "Plan it #planask");
        Await.until(
                () -> onFx(() ->
                        sessions.view() != null && sessions.view().turnCards().state() == AdeTurnCards.State.PLAN),
                "the plan request waits on the task list");
        FxTestSupport.runOnFx(() -> {
            registry().run(AdeSessions.OPEN_PLAN);
            assertEquals("plan", fx.ade().paneShown(), "Open plan shows the Plan pane");

            AdeTurnCards cards = sessions.view().turnCards();
            registry().run(AdeSessions.REJECT_PLAN);
            assertTrue(cards.rejecting(), "Reject shows the comment field");
            assertTrue(cards.commentField().isVisible());
        });
        Await.until(
                () -> onFx(() -> sessions.view().turnCards().commentField().isFocused()),
                "the comment field has the focus");
    }

    @Test
    void reviewAndTheRecapButtonsRunFromTheirCommandsOnceATurnChangedFiles() throws Exception {
        AdeSessions sessions = openAde("ok");
        Path file = Files.createDirectories(project).resolve("notes.txt");
        Files.writeString(file, "before\n", StandardCharsets.UTF_8);
        startChat(sessions, "#write " + file);
        Await.until(
                () -> onFx(() ->
                        sessions.view() != null && sessions.view().turnCards().turnActions() != null),
                "the wrap-up card offers Review and Undo");
        FxTestSupport.runOnFx(() -> {
            for (String id : List.of(
                    AdeSessions.REVIEW_TURN,
                    AdeSessions.UNDO_TURN,
                    AdeSessions.RECAP_FIRST,
                    AdeSessions.RECAP_SECOND)) {
                assertNull(menuReason(id), id + " runs while the wrap-up card shows");
            }
            assertEquals(tr("ade.cards.why.noPlan"), menuReason(AdeSessions.IMPLEMENT_PLAN));
            registry().run(AdeSessions.REVIEW_TURN);
            // P8 (decision D4): a turn's Review opens review mode on that turn, the side pane closed meanwhile.
            assertNotNull(sessions.reviewShown(), "Review opens review mode on the turn");
            assertTrue(fx.ade().reviewing(), "the window knows review mode shows");
            assertNull(fx.ade().paneShown(), "no side pane beside review mode");
        });
    }

    @Test
    void retryRunsFromItsCommandForTheLastTurnOnly() throws Exception {
        AdeSessions sessions = openAde("ok");
        String id = startChat(sessions, "now #fail");
        Await.until(
                () -> onFx(() -> sessions.view() != null && sessions.view().canRetry()),
                "the failed turn offers Retry");
        FxTestSupport.runOnFx(() -> {
            assertNull(menuReason(AdeSessions.RETRY_TURN));
            registry().run(AdeSessions.RETRY_TURN);
        });
        Await.until(
                () -> onFx(() -> prompts(sessions.chat(id).transcript(), "now #fail") == 2),
                "Retry, run as a command, sent the prompt again");
        Await.until(() -> onFx(() -> !sessions.view().busy()), "the retried turn ended");
        FxTestSupport.runOnFx(() -> sessions.send("fine #echo"));
        Await.until(
                () -> onFx(() -> prompts(sessions.chat(id).transcript(), "fine #echo") == 1
                        && !sessions.view().busy()),
                "a turn that worked");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.cards.why.noRetry"), menuReason(AdeSessions.RETRY_TURN), "no Retry once it worked");
            registry().run(AdeSessions.RETRY_TURN);
            assertEquals(1L, prompts(sessions.chat(id).transcript(), "fine #echo"));
            assertEquals(2L, prompts(sessions.chat(id).transcript(), "now #fail"), "nothing is sent again");
        });
    }
}
