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
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's open and close paths (ADE full review 2026-12-10, batch B4): a window closed while a worktree is made
 * starts no chat (L4); a close step that throws still stops the agents and tells the window manager (round 2, K4); a
 * dead chat an IDE window took over is shown from there on the split view's other side too (L10); a call that comes
 * after the window closed acts on nothing (L11).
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
                AdeController ade = fx.ade();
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
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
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

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    private static void awaitDone(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> {
                    SessionCatalog catalog = sessions.catalog();
                    assertNotNull(catalog);
                    // Not written yet while a test holds the catalog's write chain.
                    return catalog.find(id)
                            .map(r -> r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null)
                            .orElse(false);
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
     * The AdeIdleReleaseFxTest flake (2026-12-10): a chat just started is in this window's records before the catalog
     * lists it. A listing written before its add, heard after it started, does not have it yet, and the chat was let
     * go as though deleted elsewhere (L1's {@code letGoVanished}): its agent stopped, and its first turn with it. Only
     * a chat the catalog listed and then no longer lists is let go.
     */
    @Test
    void aListingFromBeforeANewChatWasAddedDoesNotLetItGo() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "first #echo");
        awaitDone(sessions, first);
        // The catalog's write chain is held, so the new chat's add waits behind it...
        CountDownLatch gate = new CountDownLatch(1);
        SessionCatalogs.of(fx.shared).run(c -> {
            try {
                gate.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        String second;
        try {
            second = startChat(sessions, "second #echo");
            FxTestSupport.runOnFx(() -> assertNotNull(sessions.chat(second), "made, its add not written yet"));
            // ...while a change made before it is listed: the catalog does not have the new chat yet.
            SessionCatalog catalog = sessions.catalog();
            assertNotNull(catalog);
            assertTrue(catalog.rename(first, "First, renamed"));
            assertTrue(catalog.find(second).isEmpty());
            FxTestSupport.awaitFxCondition(
                    () -> sessions.records().stream()
                            .anyMatch(r -> r.id().equals(first) && "First, renamed".equals(r.title())),
                    "the listing without the new chat heard");
            FxTestSupport.runOnFx(() -> {
                AdeChat chat = sessions.chat(second);
                assertNotNull(chat, "a chat the catalog never listed is not let go");
                assertNotNull(chat.session);
                assertEquals(second, sessions.shownId(), "and still shown");
            });
        } finally {
            gate.countDown();
        }
        awaitDone(sessions, second); // its first turn ran: its agent was not stopped
        FxTestSupport.runOnFx(() -> assertTrue(
                sessions.chat(second).transcript().entries().stream()
                        .anyMatch(e -> String.valueOf(e).contains("PROMPT[[second #echo]]")),
                "the reply is there"));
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
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        assertTrue(adding.await(30, TimeUnit.SECONDS), "the worktree is being made");
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        AdeController ade = FxTestSupport.callOnFx(() -> fx.ade());
        FxTestSupport.runOnFx(ade::close);
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE closed");
        hold.countDown();
        assertTrue(added.await(30, TimeUnit.SECONDS), "the worktree was made");
        // The flow says the worktree was made and hands it on in one FX task: once said, the hand-on has run.
        String made = tr("ade.worktree.made", "\u0000", "\u0000");
        String start = made.substring(0, made.indexOf('\u0000'));
        Await.until(
                () -> onFx(() -> ade.messages().stream().anyMatch(e -> e.text().startsWith(start))),
                "the made worktree's answer landed");
        FxTestSupport.drainFx();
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
            AdeController ade = fx.ade();
            try {
                ade.close();
                throw new AssertionError("the failure is not swallowed");
            } catch (IllegalStateException expected) {
                assertEquals("pane dispose failed", expected.getMessage());
            }
            assertFalse(agent.isLive(), "the chat's agent stopped");
            assertNull(fx.ade(), "the window manager was told");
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
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the first ADE window closed");

        fx.shared.getSettings().setAgentCommand(FakeAcpAgent.commandLine("resumefail"));
        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(id)), "the new window lists the chat");
        FxTestSupport.runOnFx(() -> second.open(recordOf(second, id)));
        Await.until(() -> recordOf(second, id).status() == SessionRecord.Status.FAILED, "the resume failed");
        Await.until(() -> onFx(() -> !second.chat(id).session.transcript().busy()), "the failed resume settled");
        AdeChat dead = FxTestSupport.callOnFx(() -> second.chat(id));

        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT); // the dead chat on the left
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

    // --- B15: lifecycle lows and decisions ---------------------------------------------------------------------------

    private static void awaitWorking(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> onFx(() -> sessions.working() == 1
                        && sessions.chat(id).transcript().busy()),
                "the turn running");
    }

    /** L6: Archive (one key in the sidebar) ended a running turn without asking; closing the window asks. */
    @Test
    void archivingAWorkingChatAsksFirstAndNoKeepsItRunning() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "#hang");
        awaitWorking(sessions, id);
        String title = AdeSessionList.titleOf(recordOf(sessions, id));
        List<Confirm.Question> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(id));
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
            assertEquals(1, asked.size(), "asked once");
            assertEquals(
                    tr("ade.session.archiveWorking.title"), asked.getFirst().title());
            assertEquals(
                    tr("ade.session.archiveWorking.message", title),
                    asked.getFirst().message());
            assertEquals(
                    tr("ade.session.archiveWorking.action"), asked.getFirst().action());
            assertTrue(sessions.chat(id).transcript().busy(), "No: the turn runs on");
        });
        assertFalse(recordOf(sessions, id).archived());

        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION));
        Await.until(() -> recordOf(sessions, id).archived(), "Yes archives it");
        FxTestSupport.runOnFx(() -> assertNull(sessions.chat(id), "and its agent stops"));
    }

    /**
     * L7 and the review's note on Quit: a quit counted the ADE's running turns only with no IDE window open, and
     * "Quit Editora?" never said what it stops. Both quits count them now, and the question names them.
     */
    @Test
    void aQuitCountsTheAdesWorkingTurnsAndSaysItStopsThem() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "#hang");
        awaitWorking(sessions, id);
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, fx.windowManager.workingAgents(), "counted with an IDE window open");
            Confirm.Choice words =
                    CloseCoordinator.quitQuestion(fx.windowManager.busyTerminals(), fx.windowManager.workingAgents());
            assertEquals(tr("dialog.quit.agents.one", 1), words.message(), "the IDE's quit question says so");
            assertTrue(fx.windowManager.requestClose(fx.controller)); // only the ADE now
        });
        List<Confirm.Question> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> {
            assertFalse(fx.windowManager.adeWindows().mayQuit(), "No keeps the app running");
            assertEquals(1, asked.size());
            assertEquals(tr("dialog.quit.title"), asked.getFirst().title(), "the quit's own question");
            assertEquals(tr("dialog.quit.agents.one", 1), asked.getFirst().message());
            assertTrue(sessions.chat(id).transcript().busy());
        });
    }

    /**
     * ADE re-check 2026-12-11, F2: Quit from the ADE with an IDE window open ran that window's quit, whose question
     * was owned by, and centred on, the IDE window (behind the ADE, or minimized). It is asked from the ADE now.
     */
    @Test
    void aQuitFromTheAdeAsksFromTheAde() throws Exception {
        start(false);
        openAde();
        List<javafx.stage.Window> owners = new java.util.concurrent.CopyOnWriteArrayList<>();
        Dialogs.answerWith(asked -> {
            owners.add(asked.dialog().getOwner());
            return asked.answer(javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        });
        try {
            FxTestSupport.runOnFx(fx.windowManager::quitFromAde); // the fixture's IDE window is open
        } finally {
            Dialogs.answerWith(null);
        }
        assertEquals(1, owners.size(), "one question: " + owners);
        FxTestSupport.runOnFx(() -> {
            assertSame(fx.ade().stage(), owners.getFirst(), "owned by the ADE window, not the IDE's");
            assertTrue(fx.ade().stage().isShowing(), "Cancel keeps the app running");
        });
    }

    /**
     * ADE re-check 2026-12-11, observation 1: a chat's line ("Stopping the turn…") stayed in the window's echo area
     * after switching to another chat, as if about it. It goes once the chat that said it is not shown.
     */
    @Test
    void aChatsLineInTheEchoAreaGoesWhenAnotherChatIsShown() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String other = startChat(sessions, "other #echo");
        awaitDone(sessions, other);
        String busy = startChat(sessions, "#hang");
        awaitWorking(sessions, busy);
        Await.until(() -> onFx(() -> sessions.chat(busy).agentSession().isLive()), "its agent has the session");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.STOP));
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.session.stopping"), fx.ade().echoText(), "said for the chat shown");
            assertTrue(sessions.list().select(other));
        });
        Await.until(() -> onFx(() -> other.equals(sessions.shownId())), "the other chat shown");
        FxTestSupport.runOnFx(() -> {
            assertEquals("", fx.ade().echoText(), "gone with the chat that said it");
            assertTrue(sessions.list().select(busy));
        });
        Await.until(() -> onFx(() -> busy.equals(sessions.shownId())), "back on the first");
        FxTestSupport.runOnFx(() -> assertEquals("", fx.ade().echoText(), "not said again on the way back"));
    }

    /** L8: a failed write of the catalog reached only the log. The echo area says so, once. */
    @Test
    void aFailedCatalogWriteIsSaidOnce() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        // An index that cannot be replaced: a folder in its place, with something in it. Swapped while holding the
        // catalog, whose writes all hold it: a write the finished turn still had queued (its status, its title) put
        // the file back between the delete and the folder now and then ("in-the-way: Not a directory", locally).
        Path index = catalog.indexFile();
        synchronized (catalog) {
            Files.delete(index);
            Files.createDirectories(index.resolve("in-the-way"));
        }
        assertTrue(catalog.rename(id, "Renamed once"), "changed in memory, not on disk");
        assertTrue(catalog.rename(id, "Renamed twice"));
        String said = tr("ade.catalog.saveFailed", "\u0000");
        String start = said.substring(0, said.indexOf('\u0000'));
        Await.until(
                () -> onFx(() ->
                        fx.ade().messages().stream().anyMatch(e -> e.text().startsWith(start))),
                "the echo area says the write failed");
        FxTestSupport.drainFx();
        long times = FxTestSupport.callOnFx(() -> fx.ade().messages().stream()
                .filter(e -> e.text().startsWith(start))
                .count());
        assertEquals(1, times, "once, not per write");
    }

    /** L9: the New session dialog read the disk on the FX thread for each folder; a slow mount stalled it. */
    @Test
    void aSlowFolderCheckDoesNotHoldTheDialog() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        Files.createDirectories(repo.resolve(".git"));
        CountDownLatch release = new CountDownLatch(1);
        var real = AdeNewSessionDialog.check;
        AdeNewSessionDialog.check = f -> {
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return real.apply(f);
        };
        try {
            AdeNewSessionDialog.Form form = FxTestSupport.callOnFx(() -> {
                long t0 = System.nanoTime();
                AdeNewSessionDialog.Form f = new AdeNewSessionDialog.Form(
                        List.of(repo),
                        AcpAgentRegistry.AgentDef.CLAUDE,
                        folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                        () -> null);
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                assertTrue(ms < 2_000, "the dialog did not wait for the disk: " + ms + " ms");
                assertFalse(f.tree.row.isVisible(), "not known yet: no worktree switch");
                assertFalse(f.notAFolder.isVisible(), "and no \"gone\" line");
                return f;
            });
            release.countDown();
            Await.until(() -> onFx(() -> form.tree.row.isVisible()), "the late answer shows the switch");
            FxTestSupport.runOnFx(() -> {
                AdeNewSessionDialog.Request asked = form.request();
                assertEquals(repo.toAbsolutePath().normalize(), asked.folder());
                assertTrue(asked.worktree(), "a Git folder, the switch on by default");
            });
        } finally {
            AdeNewSessionDialog.check = real;
            release.countDown();
        }
    }

    // --- L11: behind one disposed guard ------------------------------------------------------------------------------

    /** An ADE window that ran a chat's turn and then closed: what a call that comes late finds. */
    private record Closed(AdeSessions sessions, AdeChatLifecycle lifecycle, String id, SessionRecord record) {}

    private Closed closedAfterAChat() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "hello #echo");
        awaitDone(sessions, id);
        SessionRecord record = recordOf(sessions, id);
        AdeChatLifecycle lifecycle = FxTestSupport.callOnFx(() -> FxTestSupport.field(sessions, "lifecycle"));
        closeAde();
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(id), "the close let the chat go");
            assertEquals(id, sessions.shownId(), "the closed window's side still names it");
        });
        return new Closed(sessions, lifecycle, id, record);
    }

    private void closeAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the ADE closed");
    }

    /** Waits until the catalog's ordered write chain has run what was put on it so far. */
    private void catalogWritten() throws InterruptedException {
        CountDownLatch written = new CountDownLatch(1);
        SessionCatalogs.of(fx.shared).run(c -> written.countDown());
        assertTrue(written.await(30, TimeUnit.SECONDS), "the catalog's writes ran");
    }

    /** A second ADE window, closed, and the chat it showed from the IDE window that runs it. */
    private record ClosedOnIdeChat(Closed closed, AdeChat shown) {}

    /**
     * An IDE window runs the chat the ADE ran (it resumed it after the ADE closed), and a second ADE window showed it
     * from there; then that window closed too.
     */
    private ClosedOnIdeChat ideRunsTheChatOfAClosedAde() throws Exception {
        Closed first = closedAfterAChat();
        String acp = first.record().acpSessionId();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> ide.resumeLatest(project, null));
        Await.until(
                () -> onFx(
                        () -> ide.session().isLive() && acp.equals(ide.session().sessionId())),
                "the IDE window resumed the chat");
        Await.until(() -> onFx(() -> !ide.session().transcript().busy()), "the IDE window's resume settled");
        AdeSessions second = openAde();
        Await.until(() -> onFx(() -> second.list().select(first.id())), "the second window lists the chat");
        AdeChat shown = FxTestSupport.callOnFx(() -> second.chat(first.id()));
        assertNotNull(shown);
        assertSame(ide, shown.ide, "shown from the IDE window that runs it");
        AdeChatLifecycle lifecycle = FxTestSupport.callOnFx(() -> FxTestSupport.field(second, "lifecycle"));
        closeAde();
        return new ClosedOnIdeChat(new Closed(second, lifecycle, first.id(), recordOf(second, first.id())), shown);
    }

    /** L11: a New session dialog answered after the window closed remembered its mode and model for the next one. */
    @Test
    void aNewSessionAnsweredAfterTheAdeClosedStartsAndRemembersNothing() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        closeAde();
        FxTestSupport.runOnFx(() -> {
            sessions.start(new AdeNewSessionDialog.Request(
                    project, AcpAgentRegistry.AgentDef.CLAUDE, "late #echo", false, "", "", "opus", "plan"));
            assertNull(sessions.shownId(), "nothing started");
            String agent = AcpAgentRegistry.AgentDef.CLAUDE.id();
            assertFalse(fx.shared.getSettings().getAdeStartModes().containsKey(agent), "its mode not remembered");
            assertFalse(fx.shared.getSettings().getAdeStartModels().containsKey(agent), "nor its model");
        });
        catalogWritten();
        assertEquals(List.of(), catalog.list(), "no chat recorded for the closed window");
    }

    /** L11: a Send (a Retry) after the window closed cleared its composer and dropped the prompt on a closed resume. */
    @Test
    void aSendAfterTheAdeClosedLeavesItsComposerAlone() throws Exception {
        Closed closed = closedAfterAChat();
        FxTestSupport.runOnFx(() -> {
            closed.sessions().composer().setText("a draft");
            closed.sessions().send("late #echo");
            assertEquals("a draft", closed.sessions().composer().text(), "the composer is not cleared");
            assertNull(closed.sessions().chat(closed.id()), "and nothing resumed");
        });
    }

    /**
     * L11: a plan card's action or a queued prompt that came after the window closed went on to the IDE window's
     * agent that ran the chat, a turn the closed window would never show.
     */
    @Test
    void aPromptSentAfterTheAdeClosedReachesNoIdeWindowsAgent() throws Exception {
        ClosedOnIdeChat late = ideRunsTheChatOfAClosedAde();
        AgentCoordinator ide = fx.controller.agentCoordinator;
        FxTestSupport.runOnFx(() -> {
            int before = ide.session().transcript().entries().size();
            late.closed().lifecycle().sendTo(late.shown(), "late #echo");
            assertFalse(ide.session().transcript().busy(), "no turn started in the IDE window");
            assertEquals(before, ide.session().transcript().entries().size(), "nor anything shown there");
        });
    }

    /** L11: asked for a chat after the window closed, it took the IDE window's chat on again, keeping it reachable. */
    @Test
    void aClosedAdeTakesNoIdeWindowsChatOn() throws Exception {
        Closed closed = ideRunsTheChatOfAClosedAde().closed();
        FxTestSupport.runOnFx(() -> {
            assertNull(closed.lifecycle().current(closed.record()), "no chat for a closed window");
            assertNull(closed.sessions().chat(closed.id()), "and none kept");
        });
    }

    /** L11: the catalog stays open after the window closes: an Archive that came late archived the chat. */
    @Test
    void anArchiveAfterTheAdeClosedArchivesNothing() throws Exception {
        Closed closed = closedAfterAChat();
        FxTestSupport.runOnFx(() -> closed.sessions().archive(closed.record(), true));
        catalogWritten();
        assertFalse(recordOf(closed.sessions(), closed.id()).archived(), "not archived");
    }

    /** L11: a Delete that came late asked its question over a closed window, and deleted the chat. */
    @Test
    void aDeleteAfterTheAdeClosedAsksNothingAndDeletesNothing() throws Exception {
        Closed closed = closedAfterAChat();
        List<Confirm.Question> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        FxTestSupport.runOnFx(() -> closed.sessions().delete(closed.record()));
        catalogWritten();
        assertEquals(List.of(), asked, "nothing asked");
        SessionCatalog catalog = closed.sessions().catalog();
        assertNotNull(catalog);
        assertTrue(catalog.find(closed.id()).isPresent(), "not deleted");
    }

    /** L11: a hand off or a way back that let its chat go after the window closed built the closed side again. */
    @Test
    void aLetGoAfterTheAdeClosedLeavesItsSidesAlone() throws Exception {
        Closed closed = closedAfterAChat();
        FxTestSupport.runOnFx(() -> {
            closed.lifecycle().letGo(closed.record());
            assertEquals(closed.id(), closed.sessions().shownId(), "the closed window's side is not shown again");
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
