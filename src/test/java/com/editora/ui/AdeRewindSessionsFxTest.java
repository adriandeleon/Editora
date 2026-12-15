package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;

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
 * Rewind to here in the ADE window (docs/ade-transcript.md): an ADE chat's two turns that wrote files, rewound from
 * the first prompt's context menu after the question; the files back, the prompts marked, the composer refilled, and
 * the agent's next prompt carrying what was put back. The book is filled by the real {@link AgentSession}.
 */
@Tag("fx")
class AdeRewindSessionsFxTest {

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
        Confirm.answerWith(null);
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
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean holds(Path file, String text) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).equals(text);
        } catch (Exception e) {
            return false;
        }
    }

    private static void awaitDone(AdeSessions sessions, String id, int turns) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    AdeChat chat = sessions.chat(id);
                    return catalog != null
                            && chat != null
                            && catalog.find(id).orElseThrow().status() == SessionRecord.Status.DONE
                            && chat.transcript().turn() == turns
                            && !chat.transcript().busy();
                }),
                "turn " + turns + " done");
    }

    /**
     * Rewind to Here has a row in the Session menu, so it can be found there and not only in the palette: in its Plan
     * and Turn submenu, with the turn's other commands, since New Side Session took the last top-level row of 20.
     */
    @Test
    void rewindHasASessionMenuRow() throws Exception {
        AdeSessions sessions = openAde();
        assertTrue(FxTestSupport.callOnFx(() -> sessions.allMenuCommands().contains(AdeSessions.REWIND)));
    }

    @Test
    void twoTurnsAreRewoundFromTheFirstPromptsMenuAndTheAgentIsToldWithTheNextPrompt() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        Path b = project.resolve("b.txt");
        Files.writeString(a, "a before\n", StandardCharsets.UTF_8);
        Files.writeString(b, "b before\n", StandardCharsets.UTF_8);
        String first = "#write " + a;
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, first));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> holds(a, "written by the agent\n"), "turn 1 wrote a");
        awaitDone(sessions, id, 1);
        FxTestSupport.runOnFx(() -> sessions.send("#write " + b));
        Await.until(() -> holds(b, "written by the agent\n"), "turn 2 wrote b");
        awaitDone(sessions, id, 2);

        // The command asks which prompt in a picker card, newest first; declining the confirm changes nothing.
        List<Confirm.Question> declined = new ArrayList<>();
        Confirm.answerWith(q -> {
            declined.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> {
            OverlayHost overlay = fx.ade().overlay();
            fx.ade().registry().run(AdeSessions.REWIND);
            Node card = OverlayDriver.card(overlay);
            assertEquals(
                    List.of(
                            tr("ade.rewind.choice", 2, AgentCoordinator.sessionLabel("#write " + b)),
                            tr("ade.rewind.choice", 1, AgentCoordinator.sessionLabel(first))),
                    OverlayDriver.rowTexts(card));
            OverlayDriver.pick(card, 2);
        });
        Await.until(() -> declined.size() == 1, "the picked prompt's rewind asked to confirm");
        assertEquals(tr("ade.rewind.header.one", 2), declined.get(0).header());
        assertTrue(holds(b, "written by the agent\n"), "declined: nothing put back");

        List<Confirm.Question> asked = new ArrayList<>();
        List<String> whenAsked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            whenAsked.add(holds(a, "written by the agent\n") && holds(b, "written by the agent\n") ? "unchanged" : "");
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            ContextMenu menu = sessions.view().promptMenu(1);
            assertNotNull(menu);
            assertEquals(tr("ade.rewind.menu"), menu.getItems().get(0).getText());
            assertFalse(menu.getItems().get(0).isDisable());
            menu.getItems().get(0).fire();
        });
        Await.until(() -> holds(a, "a before\n") && holds(b, "b before\n"), "both files put back");
        Await.until(() -> onFx(() -> sessions.view().rewoundTurns().equals(List.of(1, 2))), "both prompts marked");
        assertEquals(
                1,
                com.editora.session.AttentionStats.in(dir.resolve("config"))
                        .thisWeek()
                        .get(com.editora.session.AttentionStats.Kind.REWOUND),
                "the rewind is counted once in the Attention stats (H12)");

        assertEquals(1, asked.size());
        assertEquals(List.of("unchanged"), whenAsked, "nothing changed before the answer");
        assertEquals(tr("ade.rewind.header.many", 1, 2), asked.get(0).header());
        // Named from the chat's folder (ADE full review 2026-12-10, U10).
        assertTrue(
                asked.get(0).message().contains("  a.txt — ")
                        && asked.get(0).message().contains("  b.txt — ")
                        && !asked.get(0).message().contains(a.toString()),
                asked.get(0).message());
        FxTestSupport.runOnFx(() -> {
            assertEquals(first, sessions.composer().text(), "the first prompt is back to edit and resend");
            assertTrue(sessions.view().promptMenu(1).getItems().get(0).isDisable(), "rewound: not offered again");
        });

        // The agent's context is not rewound: the next prompt tells it what was put back.
        FxTestSupport.runOnFx(() -> sessions.send("again #echo"));
        awaitDone(sessions, id, 3);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = sessions.chat(id).transcript();
            TranscriptEvent.UserPrompt third = model.entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p && p.turn() == 3)
                    .map(e -> (TranscriptEvent.UserPrompt) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals("again #echo", third.text());
            assertNotNull(third.context());
            assertTrue(third.context().contains(a.toString()), "shown under the prompt: " + third.context());
            assertTrue(model.lastReply().contains("Note from Editora"), "and sent: " + model.lastReply());
            assertTrue(sessions.chat(id).rewindNote == null, "said once");

            // The command offers what is left to rewind: the third prompt only.
            List<List<Integer>> offered = new ArrayList<>();
            sessions.chatActions.chooseRewind = turns -> {
                offered.add(turns);
                return null;
            };
            fx.ade().registry().run(AdeSessions.REWIND);
            assertEquals(List.of(List.of(3)), offered);
        });
    }

    /**
     * Smoke S1, the refill half (M6 checks): a rewound prompt put back in the composer belongs to its chat. Opening
     * another chat leaves it behind, so Send there cannot send it to the wrong chat, and it is back, as edited, when
     * its chat is shown again.
     */
    @Test
    void aRewoundPromptStaysWithItsChatWhenAnotherIsOpened() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        Files.writeString(a, "a before\n", StandardCharsets.UTF_8);
        String first = "#write " + a;
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, first));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String chatA = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> holds(a, "written by the agent\n"), "turn 1 wrote a");
        awaitDone(sessions, chatA, 1);
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> sessions.rewind(sessions.chat(chatA), 1));
        Await.until(() -> onFx(() -> sessions.composer().text().equals(first)), "the prompt is back in the composer");
        FxTestSupport.runOnFx(() -> sessions.composer().setText(first + " again"));

        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, ""));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> onFx(() -> !chatA.equals(sessions.shownId())), "chat B shown");
        String chatB = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> assertEquals("", sessions.composer().text(), "chat A's prompt is not in B's"));

        FxTestSupport.runOnFx(() -> sessions.show(sessions.catalog().find(chatA).orElseThrow()));
        Await.until(() -> onFx(() -> chatA.equals(sessions.shownId())), "chat A shown again");
        FxTestSupport.runOnFx(
                () -> assertEquals(first + " again", sessions.composer().text(), "back, as edited"));

        // Sent, it is the chat's no longer: opening B again finds an empty composer, and A one too.
        FxTestSupport.runOnFx(() -> sessions.send(sessions.composer().text()));
        awaitDone(sessions, chatA, 2);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("");
            sessions.show(sessions.catalog().find(chatB).orElseThrow());
        });
        Await.until(() -> onFx(() -> chatB.equals(sessions.shownId())), "chat B shown again");
        FxTestSupport.runOnFx(() -> {
            assertEquals("", sessions.composer().text());
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals("", sessions.composer().text(), "nothing kept once sent");
        });
    }

    /**
     * Smoke S1 (M6 checks): a draft belongs to its chat. Each chat keeps what was typed for it while another is shown,
     * and a side the split view closes leaves its draft with its chat.
     */
    @Test
    void aTypedDraftStaysWithItsChatAndAClosingSideKeepsItsOwn() throws Exception {
        AdeSessions sessions = openAde();
        String[] ids = new String[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            FxTestSupport.runOnFx(() -> {
                sessions.askNewSession = folders ->
                        Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, ""));
                fx.ade().registry().run(AdeSessions.NEW_SESSION);
                ids[n] = sessions.shownId();
            });
        }
        String chatA = ids[0];
        String chatB = ids[1];
        assertNotNull(chatA);
        assertNotNull(chatB);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("half a thought for B");
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals("", sessions.composer().text(), "B's draft does not go along to A");
            sessions.composer().setText("for A");
            sessions.show(sessions.catalog().find(chatB).orElseThrow());
            assertEquals("half a thought for B", sessions.composer().text(), "B's draft is back");
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals("for A", sessions.composer().text(), "A's too");

            sessions.show(sessions.catalog().find(chatB).orElseThrow());
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // left: B; right: empty, focused
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals("for A", sessions.composer().text(), "A's draft on the side that shows it");
            sessions.composer().setText("for A, edited on the right");
            sessions.focusSide(sessions.split().left()); // B's side
            assertEquals("half a thought for B", sessions.composer().text());
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // closes A's side
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals("for A, edited on the right", sessions.composer().text(), "the closed side's draft stayed");
        });
    }

    @Test
    void aChatRewoundOnTheSplitViewsOtherSideGetsItsPromptThereAndKeepsIt() throws Exception {
        AdeSessions sessions = openAde();
        Path a = project.resolve("a.txt");
        Files.writeString(a, "a before\n", StandardCharsets.UTF_8);
        String first = "#write " + a;
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, first));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String chatA = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> holds(a, "written by the agent\n"), "turn 1 wrote a");
        awaitDone(sessions, chatA, 1);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, ""));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> onFx(() -> !chatA.equals(sessions.shownId())), "chat B shown");
        String chatB = FxTestSupport.callOnFx(sessions::shownId);
        AdeComposer[] sideOfA = new AdeComposer[1];
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // left: B; right: empty, focused
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            sideOfA[0] = sessions.composer();
            sessions.focusSide(sessions.split().left()); // B's side focused, A on the other
            assertEquals(chatB, sessions.shownId());
        });
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> sessions.rewind(sessions.chat(chatA), 1));
        Await.until(
                () -> onFx(() -> first.equals(sideOfA[0].text())),
                "the prompt is back in the composer of A's side, not the focused one");
        FxTestSupport.runOnFx(() -> {
            assertEquals("", sessions.composer().text(), "B's composer has none of it");
            sessions.focusSide(sessions.split().right()); // A's side
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // closes B's side
            sessions.show(sessions.catalog().find(chatB).orElseThrow());
            assertEquals("", sessions.composer().text(), "A's rewound prompt does not go along to B");
            sessions.show(sessions.catalog().find(chatA).orElseThrow());
            assertEquals(first, sessions.composer().text(), "it stayed with A");
        });
    }

    @Test
    void aWorkingChatRefusesToRewind() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "wait #hang"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> sessions.chat(id).transcript().busy()), "the turn runs");
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> asked.add(q));
        FxTestSupport.runOnFx(() -> {
            sessions.rewind(sessions.chat(id), 1);
            assertEquals(tr("ade.rewind.busy"), fx.ade().echoText());
        });
        assertTrue(asked.isEmpty(), "refused before asking");
    }
}
