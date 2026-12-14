package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run pane tells the agent (docs/ade-side-panes.md, "Run"): a configuration started from the Run pane in the chat's
 * folder goes, with its state, in front of the chat's next prompt and is shown under it; the prompt after says nothing
 * more until it changes, and its end is said with the prompt after that. The agent is the fake ACP agent, which echoes
 * the prompt it got.
 */
@Tag("fx")
class AdeRunNotesSessionsFxTest {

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

    private static TranscriptEvent.UserPrompt prompt(TranscriptModel model, int turn) {
        return model.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt p && p.turn() == turn)
                .map(e -> (TranscriptEvent.UserPrompt) e)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aConfigurationStartedFromTheRunPaneIsToldToTheAgentWithTheNextPrompt() throws Exception {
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
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "first #echo"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        awaitDone(sessions, id, 1);
        String first =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().lastReply());
        assertFalse(first.contains(tr("ade.runNotes.heading")), "nothing started yet: " + first);

        // The user starts "demo" from the Run pane in the chat's folder; another folder's run is not this chat's.
        Path folder = FxTestSupport.callOnFx(() -> {
            AdeChat chat = sessions.chat(id);
            SessionRecord record = sessions.catalog().find(id).orElseThrow();
            return chat.context(record).folder();
        });
        assertNotNull(folder);
        AtomicReference<AdeRunNotes.State> demo = new AtomicReference<>(AdeRunNotes.State.running(4242));
        FxTestSupport.runOnFx(() -> {
            sessions.runNotes()
                    .started(new AdeRunNotes.Entry(
                            "demo", "Spring Boot", folder, tr("ade.runNotes.whereIde", folder.toString()), demo::get));
            sessions.runNotes()
                    .started(new AdeRunNotes.Entry("unrelated-run", "Shell", dir.resolve("elsewhere"), "x", demo::get));
        });

        FxTestSupport.runOnFx(() -> sessions.send("second #echo"));
        awaitDone(sessions, id, 2);
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = sessions.chat(id).transcript();
            String sent = model.lastReply();
            assertTrue(sent.contains(tr("ade.runNotes.heading")), "sent before the prompt: " + sent);
            assertTrue(sent.contains("demo") && sent.contains("4242"), "its name and pid: " + sent);
            assertFalse(sent.contains("unrelated-run"), "another folder's run is not told here: " + sent);
            String shown = prompt(model, 2).context();
            assertNotNull(shown);
            assertTrue(shown.contains("demo"), "and shown under the prompt: " + shown);
        });

        FxTestSupport.runOnFx(() -> sessions.send("third #echo"));
        awaitDone(sessions, id, 3);
        String third =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().lastReply());
        assertFalse(third.contains(tr("ade.runNotes.heading")), "nothing changed: said once: " + third);

        demo.set(AdeRunNotes.State.ended(1));
        FxTestSupport.runOnFx(() -> sessions.send("fourth #echo"));
        awaitDone(sessions, id, 4);
        String fourth =
                FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().lastReply());
        assertTrue(
                fourth.contains(tr("ade.runNotes.endedCode", "demo", "Spring Boot", 1)), "its end is told: " + fourth);
    }
}
