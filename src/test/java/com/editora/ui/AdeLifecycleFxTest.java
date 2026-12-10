package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's open and close paths (ADE full review 2026-12-10, batch B4): a window closed while a worktree is made
 * starts no chat (L4); a close step that throws still stops the agents and tells the window manager (round 2, K4); a
 * dead chat an IDE window took over is shown from there on the split view's other side too (L10).
 */
@Tag("fx")
class AdeLifecycleFxTest {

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
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    try {
                        ade.saveForQuit();
                    } catch (RuntimeException e) {
                        // a test's throwing pane
                    }
                    ade.stage().close();
                }
                fx.controller.agentCoordinator.shutdown();
            });
            fx.dispose();
        }
    }

    private void start(boolean gitProject) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        if (gitProject) {
            git(project, "init", "-q", "-b", "main");
            git(project, "config", "user.email", "editora-test@example.invalid");
            git(project, "config", "user.name", "Editora Test");
            git(project, "config", "commit.gpgsign", "false");
            Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
            git(project, "add", "a.txt");
            git(project, "commit", "-q", "-m", "first");
        }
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
                    AdeController ade = fx.windowManager.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    private static void awaitDone(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                id + " ran its turn");
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * L4: New session with a worktree, then the ADE closed while {@code git worktree add} runs. The chat started
     * anyway: a record stuck on Working, and its agent submitted to the closed window's executor.
     */
    @Test
    void closingTheAdeWhileItsWorktreeIsMadeStartsNoChat() throws Exception {
        start(true);
        AdeSessions sessions = openAde();
        CountDownLatch adding = new CountDownLatch(1);
        CountDownLatch hold = new CountDownLatch(1);
        CountDownLatch added = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> {
            sessions.worktrees.git = (at, slow, env, args) -> {
                boolean add =
                        List.of(args).contains("worktree") && List.of(args).contains("add");
                if (add) {
                    adding.countDown();
                    try {
                        hold.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                try {
                    return AdeWorktrees.SYSTEM.run(at, slow, env, args);
                } finally {
                    if (add) {
                        added.countDown();
                    }
                }
            };
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    project, AcpAgentRegistry.AgentDef.CLAUDE, "Fix the parser #echo", true, ""));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        assertTrue(adding.await(30, TimeUnit.SECONDS), "the worktree is being made");
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().close());
        Await.until(() -> onFx(() -> fx.windowManager.ade() == null), "the ADE closed");
        hold.countDown();
        assertTrue(added.await(30, TimeUnit.SECONDS), "the worktree was made");
        // The answer reaches the FX thread after the command: a few pulses for it to land.
        for (int i = 0; i < 5; i++) {
            Thread.sleep(50);
            FxTestSupport.drainFx();
        }
        assertEquals(List.of(), catalog.list(), "no chat recorded for the closed window");
        FxTestSupport.runOnFx(() -> assertNull(sessions.shownId(), "nothing started"));
    }

    /** A pane whose dispose throws, for the K4 close paths. */
    private static final class ThrowingPane implements AdePane {
        @Override
        public Region view() {
            return new Region();
        }

        @Override
        public void follow(@Nullable TranscriptModel model) {}

        @Override
        public void focus() {}

        @Override
        public void dispose() {
            throw new IllegalStateException("pane dispose failed");
        }
    }

    /** A pane that counts its disposes. */
    private static final class CountingPane implements AdePane {
        int disposed;

        @Override
        public Region view() {
            return new Region();
        }

        @Override
        public void follow(@Nullable TranscriptModel model) {}

        @Override
        public void focus() {}

        @Override
        public void dispose() {
            disposed++;
        }
    }

    /** Round 2, K4 (the panes' half): one pane that throws on dispose left the panes after it running. */
    @Test
    void everyPaneIsDisposedWhenOneThrows() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new com.editora.command.KeymapManager());
            Map<String, AdePane> built = FxTestSupport.field(panes, "built");
            CountingPane after = new CountingPane();
            built.put("throws", new ThrowingPane());
            built.put("after", after);
            try {
                panes.dispose();
                throw new AssertionError("the failure is not swallowed");
            } catch (IllegalStateException expected) {
                assertEquals("pane dispose failed", expected.getMessage());
            }
            assertEquals(1, after.disposed, "the pane after the one that threw is disposed too");
        });
    }

    /**
     * Round 2, K4: one close step that threw left the agents running and never told the window manager the window
     * was gone, so an app with only the ADE open did not quit.
     */
    @Test
    void aCloseStepThatThrowsStillStopsTheAgentsAndTellsTheWindowManager() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        AgentSession agent = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        assertNotNull(agent);
        FxTestSupport.runOnFx(() -> {
            assertTrue(agent.isLive());
            Map<String, AdePane> built = FxTestSupport.field(sessions.sidePanes(), "built");
            built.put("throws", new ThrowingPane());
            AdeController ade = fx.windowManager.ade();
            try {
                ade.close();
                throw new AssertionError("the failure is not swallowed");
            } catch (IllegalStateException expected) {
                assertEquals("pane dispose failed", expected.getMessage());
            }
            assertFalse(agent.isLive(), "the chat's agent stopped");
            assertNull(fx.windowManager.ade(), "the window manager was told");
            assertFalse(ade.stage().isShowing(), "the window closed");
        });
    }

    /**
     * L10: a chat whose agent here died, then resumed by an IDE window, was shown from there on the focused side, but
     * the split view's other side kept the dead session's transcript.
     */
    @Test
    void aDeadChatAnIdeWindowTookOverIsShownFromThereOnTheOtherSideToo() throws Exception {
        start(false);
        AdeSessions first = openAde();
        String id = startChat(first, "remember this #echo");
        awaitDone(first, id);
        String acp = recordOf(first, id).acpSessionId();
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().close());
        Await.until(() -> onFx(() -> fx.windowManager.ade() == null), "the first ADE window closed");

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail"));
        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> second.open(recordOf(second, id)));
        Await.until(() -> recordOf(second, id).status() == SessionRecord.Status.FAILED, "the resume failed");
        Await.until(() -> onFx(() -> !second.chat(id).session.transcript().busy()), "the failed resume settled");
        AdeChat dead = FxTestSupport.callOnFx(() -> second.chat(id));

        FxTestSupport.runOnFx(() -> {
            fx.windowManager.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // the dead chat on the left
            assertEquals(id, second.otherShownId());
            assertSame(dead, second.otherShownChat());
        });
        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("ok"));
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> ide.resumeLatest(project, null));
        Await.until(
                () -> onFx(
                        () -> ide.session().isLive() && acp.equals(ide.session().sessionId())),
                "the IDE window resumed the chat");

        FxTestSupport.runOnFx(() -> {
            assertTrue(second.list().select(id)); // asked for on the right: it shows on the left, as it is now
            AdeChat now = second.chat(id);
            assertNotNull(now);
            assertSame(ide, now.ide, "shown from the IDE window that runs it");
            second.focusSide(second.split().right());
            assertEquals(id, second.otherShownId());
            assertSame(now, second.otherShownChat(), "the other side shows the IDE window's chat, not the dead one");
        });
    }

    private static String git(Path at, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(at.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
