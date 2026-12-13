package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's mode and model pickers (docs/ade-sessions.md, "Mode and model") against a real ACP agent
 * ({@link FakeAcpAgent}): the composer's chips list the agent's own modes and models and follow them live, per chat and
 * per side of the split view; they are disabled with a reason when there is nothing to pick; a pick for an agent that
 * was released while idle applies as it resumes; {@code agent.selectMode} and {@code ade.cycleMode} work on the
 * focused chat; the New session dialog's mode and model are in force before the first prompt, remembered per agent,
 * and fall back to the agent's default with a word when it does not offer them; a chat's mode survives the window
 * closing and opening again.
 */
@Tag("fx")
class AdeModePickerFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    private static final long DELAY = 1_000_000_000L;
    private final AtomicLong now = new AtomicLong(1);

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
        return showAde();
    }

    /** Opens the ADE window on the project and waits for its session list. */
    private AdeSessions showAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> sessions.idleForTest(now::get, DELAY, 6));
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String start(AdeSessions sessions, AdeNewSessionDialog.Request request) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(request);
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        String id = start(sessions, new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
        awaitDone(sessions, id);
        return id;
    }

    private static AdeNewSessionDialog.Request request(
            Path folder, String prompt, @Nullable String model, @Nullable String mode) {
        return new AdeNewSessionDialog.Request(
                folder, AcpAgentRegistry.AgentDef.CLAUDE, prompt, false, "", "", model, mode);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        return ListedChats.recordOf(sessions, id);
    }

    private static void awaitDone(AdeSessions sessions, String id) throws InterruptedException {
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat's turn is done");
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "and no longer busy");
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

    private static AdeAgentChoices.State modeOf(AdeComposer composer) {
        AdeAgentChoices.State s = composer.modeChip().state();
        assertNotNull(s, "the mode chip shows");
        return s;
    }

    private static AdeAgentChoices.State modelOf(AdeComposer composer) {
        AdeAgentChoices.State s = composer.modelChip().state();
        assertNotNull(s, "the model chip shows");
        return s;
    }

    /** Picks the chip's row named {@code name} (after it, what the agent says of it), as a click on it does. */
    private static void pickRow(AdeChoiceChip chip, String name) {
        for (MenuItem item : chip.button.getItems()) {
            if (name.equals(item.getText()) || item.getText().startsWith(name + " — ")) {
                item.fire();
                return;
            }
        }
        throw new AssertionError("no row " + name + " in " + chip.button.getItems());
    }

    private boolean echoed(String text) {
        return fx.ade().messages().stream().anyMatch(m -> m.text().equals(text));
    }

    /**
     * CI run 48844978450, shard 3: this class's first-turn wait read the new chat's record before the catalog listed it
     * (the catalog adds it on its own thread) and failed with "No value present" instead of looking again. With the
     * catalog held, the read must wait, not fail: the reader is seen parked, not ended, then gets the record.
     */
    @Test
    void aChatTheCatalogListsLateIsWaitedForNotFailedOn() throws Exception {
        AdeSessions sessions = openAde("ok");
        CountDownLatch release = new CountDownLatch(1);
        SessionCatalogs.of(fx.shared).run(c -> {
            try {
                release.await(); // the catalog's queue waits here: the new chat's add comes after
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            String id = start(sessions, request(project, "hi #echo", null, null));
            assertTrue(sessions.catalog().find(id).isEmpty(), "held: the catalog has not listed the shown chat");
            CompletableFuture<SessionRecord> read = new CompletableFuture<>();
            Thread reader = Thread.ofPlatform().name("listed-chat-reader").start(() -> {
                try {
                    read.complete(recordOf(sessions, id));
                } catch (Throwable t) {
                    read.completeExceptionally(t);
                }
            });
            Await.until(
                    () -> reader.getState() == Thread.State.TIMED_WAITING || read.isDone(),
                    "the reader to wait for the listing");
            assertFalse(read.isDone(), "the read gave up on a chat the catalog had not listed yet: " + read);
            release.countDown();
            assertEquals(id, read.get(30, TimeUnit.SECONDS).id());
            awaitDone(sessions, id);
        } finally {
            release.countDown();
        }
    }

    @Test
    void theChipsListTheAgentsOwnChoicesAndFollowEveryChange() throws Exception {
        AdeSessions sessions = openAde("ok");
        String id = startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = sessions.composer();
            AdeAgentChoices.State mode = modeOf(composer);
            assertTrue(mode.enabled());
            assertEquals("Ask", mode.name());
            assertEquals(
                    List.of("ask", "code", "locked"),
                    mode.options().stream().map(AdeAgentChoices.Option::id).toList(),
                    "the agent's own list, not a fixed one");
            assertTrue(composer.modeChip().button.getText().contains("Ask"));
            assertEquals("Model One", modelOf(composer).name());
            assertEquals(3, composer.modelChip().button.getItems().size());
            assertFalse(composer.modeChip().button.isDisable());
        });

        // The agent switches mode itself (Claude Code after a plan, the CLI falling back): the chip and record follow.
        FxTestSupport.runOnFx(() -> sessions.send("go #stream"));
        Await.until(() -> onFx(() -> "Code".equals(modeOf(sessions.composer()).name())), "the chip shows Code");
        Await.until(() -> "code".equals(recordOf(sessions, id).mode()), "the record keeps the agent's switch");
        awaitDone(sessions, id);

        // A pick from the chip's menu switches the agent.
        FxTestSupport.runOnFx(() -> pickRow(sessions.composer().modeChip(), "Ask"));
        Await.until(() -> onFx(() -> "Ask".equals(modeOf(sessions.composer()).name())), "back to Ask");
        Await.until(() -> "ask".equals(recordOf(sessions, id).mode()), "kept for a relaunch");
        FxTestSupport.runOnFx(() -> pickRow(sessions.composer().modelChip(), "Model Two"));
        Await.until(
                () -> onFx(() -> "Model Two".equals(modelOf(sessions.composer()).name())), "the model chip follows");
        Await.until(() -> "m2".equals(recordOf(sessions, id).model()), "the record keeps the model");
        FxTestSupport.runOnFx(() -> assertEquals("m2", sessions.chat(id).session.modelId()));
    }

    @Test
    void eachChatAndEachSideOfTheSplitViewShowsItsOwnMode() throws Exception {
        AdeSessions sessions = openAde("ok");
        String first = startDone(sessions, "one #echo");
        FxTestSupport.runOnFx(() -> pickRow(sessions.composer().modeChip(), "Code"));
        Await.until(() -> "code".equals(recordOf(sessions, first).mode()), "the first chat is in Code");
        String second = startDone(sessions, "two #echo");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Ask", modeOf(sessions.composer()).name(), "the second chat is in its own mode");
            assertTrue(sessions.list().select(first));
            assertEquals("Code", modeOf(sessions.composer()).name(), "switching chats shows each one's");
            assertTrue(sessions.list().select(second));
            assertEquals("Ask", modeOf(sessions.composer()).name());

            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertTrue(sessions.list().select(first)); // the second side
            AdeComposer left = sessions.composerShowing(second);
            AdeComposer right = sessions.composerShowing(first);
            assertNotNull(left);
            assertNotNull(right);
            assertTrue(left != right, "two sides");
            assertEquals("Ask", modeOf(left).name());
            assertEquals("Code", modeOf(right).name(), "each side shows its own chat's mode");
        });
        // A pick on one side changes that chat only.
        FxTestSupport.runOnFx(() -> pickRow(sessions.composerShowing(second).modeChip(), "Code"));
        Await.until(() -> "code".equals(recordOf(sessions, second).mode()), "the other side's chat switched");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Code", modeOf(sessions.composerShowing(second)).name());
            fx.ade().registry().run(AdeSessions.TOGGLE_SPLIT);
        });
    }

    @Test
    void aChipWithNothingToPickIsDisabledAndSaysWhy() throws Exception {
        AdeSessions sessions = openAde("bare");
        String id = startDone(sessions, "hi #echo");
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = sessions.composer();
            String agent = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
            assertTrue(composer.modeChip().button.isDisable(), "an agent with no modes");
            assertEquals(tr("ade.choice.noModes", agent), modeOf(composer).why());
            assertEquals(tr("ade.choice.noModels", agent), modelOf(composer).why());
            assertEquals(
                    tr("ade.choice.noModes", agent),
                    com.editora.editor.ControlNames.tipText(composer.modeChip().button));
            assertTrue(
                    composer.modeChip().getProperties().values().stream().anyMatch(v -> v instanceof Tooltip),
                    "the reason is a tooltip on the chip's holder, which a disabled control cannot show");
            fx.ade().registry().run(AdeSessions.SELECT_MODE);
            assertEquals(tr("ade.choice.noModes", agent), fx.ade().echoText(), "the command says why");
            fx.ade().registry().run(AdeSessions.CYCLE_MODE);
            assertEquals(tr("ade.choice.noModes", agent), fx.ade().echoText());
        });

        // A chat that has not started, for an agent nothing is known of yet.
        start(sessions, request(project, "", null, null));
        FxTestSupport.runOnFx(() -> {
            AdeAgentChoices.State mode = modeOf(sessions.composer());
            assertFalse(mode.enabled());
            assertEquals(tr("ade.choice.noAgentModes", AcpAgentRegistry.AgentDef.CLAUDE.displayName()), mode.why());
            assertFalse(id.equals(sessions.shownId()), "the new chat is shown");
        });
    }

    @Test
    void aPickWhileTheAgentIsReleasedAppliesAsItResumesBeforeThePrompt() throws Exception {
        AdeSessions sessions = openAde("plan");
        String first = startDone(sessions, "one");
        FxTestSupport.runOnFx(
                () -> assertTrue(replies(sessions.chat(first).transcript()).contains("MODE[plan] PROMPT[[one]]")));
        String second = startDone(sessions, "two");
        FxTestSupport.runOnFx(() -> {
            // The turn ended in plan mode: its plan waits, and a waiting plan keeps its agent (ADE full review
            // 2026-12-10, L3). Answered, the chat is idle like any other.
            com.editora.session.TranscriptModel firstModel =
                    sessions.chat(first).transcript();
            assertTrue(firstModel.planWaits());
            firstModel.answerPlan(firstModel.waitingPlan(), com.editora.session.TranscriptEvent.PlanOutcome.REJECT);
            now.addAndGet(DELAY);
            sessions.releaseIdle();
            assertTrue(sessions.releasedIdle(first));
            assertTrue(sessions.list().select(first));
            AdeAgentChoices.State mode = modeOf(sessions.composer());
            assertTrue(mode.enabled(), "what the agent last offered: " + mode);
            assertTrue(mode.later(), "the pick waits for the agent");
            assertTrue(
                    com.editora.editor.ControlNames.tipText(sessions.composer().modeChip().button)
                            .contains(tr("ade.choice.later")));
            pickRow(sessions.composer().modeChip(), "Code");
            assertEquals(tr("ade.choice.mode.later", "Code"), fx.ade().echoText());
            assertEquals("Code", modeOf(sessions.composer()).name());
            sessions.send("three");
        });
        Await.until(() -> "code".equals(recordOf(sessions, first).mode()), "kept in the record at once");
        Await.until(
                () -> onFx(() -> replies(sessions.chat(first).transcript()).contains("MODE[code] PROMPT[[three]]")),
                "the resumed agent was in Code before the prompt reached it");
        FxTestSupport.runOnFx(() -> assertFalse(sessions.releasedIdle(second), "the shown chat was never released"));
    }

    @Test
    void selectModeAndNextModeActOnTheFocusedChat() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startDone(sessions, "one");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Plan", modeOf(sessions.composer()).name());
            fx.ade().registry().run(AdeSessions.CYCLE_MODE); // plan is last: it wraps to the first
        });
        Await.until(() -> onFx(() -> "Ask".equals(modeOf(sessions.composer()).name())), "Next Mode wrapped to Ask");
        FxTestSupport.runOnFx(() -> {
            assertTrue(echoed(tr("ade.choice.modeNow", "Ask")));
            sessions.choices.answerPicker = (kind, options) -> {
                assertEquals(AdeAgentChoices.Kind.MODE, kind);
                return options.stream()
                        .filter(o -> o.id().equals("code"))
                        .findFirst()
                        .orElseThrow();
            };
            fx.ade().registry().run(AdeSessions.SELECT_MODE);
        });
        Await.until(() -> onFx(() -> "Code".equals(modeOf(sessions.composer()).name())), "Choose Mode picked Code");
        FxTestSupport.runOnFx(() -> {
            sessions.choices.answerPicker = (kind, options) -> {
                assertEquals(AdeAgentChoices.Kind.MODEL, kind);
                return options.stream()
                        .filter(o -> o.id().equals("m2"))
                        .findFirst()
                        .orElseThrow();
            };
            fx.ade().registry().run(AdeSessions.SELECT_MODEL);
        });
        Await.until(() -> "m2".equals(recordOf(sessions, id).model()), "Choose Model picked Model Two");
        FxTestSupport.runOnFx(() -> sessions.send("two"));
        Await.until(
                () -> onFx(() -> replies(sessions.chat(id).transcript()).contains("MODE[code] PROMPT[[two]]")),
                "the agent is in the mode picked");
        FxTestSupport.runOnFx(() -> {
            List<String> rows = sessions.allMenuCommands();
            assertTrue(rows.containsAll(
                    List.of(AdeSessions.SELECT_MODE, AdeSessions.CYCLE_MODE, AdeSessions.SELECT_MODEL)));
        });
    }

    @Test
    void newSessionStartsInTheChosenModeAndModelBeforeTheFirstPromptAndRemembersThem() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = start(sessions, request(project, "first", "m2", "code"));
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    replies(sessions.chat(id).transcript()).contains("MODE[code] PROMPT[[first]]"),
                    "the first prompt reached an agent already in Code: "
                            + replies(sessions.chat(id).transcript()));
            assertEquals("m2", sessions.chat(id).session.modelId());
            assertEquals("Code", modeOf(sessions.composer()).name());
            assertEquals("Model Two", modelOf(sessions.composer()).name());
            var settings = fx.shared.getSettings();
            assertEquals("code", settings.getAdeStartModes().get("claude"), "remembered for the agent");
            assertEquals("m2", settings.getAdeStartModels().get("claude"));
            AdeNewSessionDialog.Offer offer = AdeAgentChoices.offer(settings, AcpAgentRegistry.AgentDef.CLAUDE);
            assertEquals("code", offer.mode(), "the next New session starts there");
            assertEquals(
                    List.of("ask", "code", "locked", "plan"),
                    offer.modes().stream().map(AdeAgentChoices.Option::id).toList(),
                    "what the agent offered when it ran");
        });
        SessionRecord record = recordOf(sessions, id);
        assertEquals("code", record.mode());
        assertEquals("m2", record.model());

        // The agent's default forgets the remembered choice.
        String plain = start(sessions, request(project, "again", null, null));
        awaitDone(sessions, plain);
        FxTestSupport.runOnFx(() -> {
            assertTrue(replies(sessions.chat(plain).transcript()).contains("MODE[plan] PROMPT[[again]]"));
            assertFalse(fx.shared.getSettings().getAdeStartModes().containsKey("claude"));
        });
    }

    @Test
    void aModeOrModelTheAgentDoesNotOfferFallsBackToItsDefaultAndSaysSo() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = start(sessions, request(project, "first", "m-gone", "gone"));
        awaitDone(sessions, id);
        String agent = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
        FxTestSupport.runOnFx(() -> {
            assertTrue(replies(sessions.chat(id).transcript()).contains("MODE[plan] PROMPT[[first]]"));
            assertTrue(echoed(tr("ade.choice.modeNotOffered", agent, "gone")), "the status line said so");
            assertTrue(echoed(tr("ade.choice.modelNotOffered", agent, "m-gone")));
            assertEquals("Plan", modeOf(sessions.composer()).name());
        });
        Await.until(() -> "plan".equals(recordOf(sessions, id).mode()), "the chat follows the agent's default");
        assertEquals("m1", recordOf(sessions, id).model());
    }

    /**
     * ADE re-check 2026-12-11, observations 2 and 5: a mode the agent refused read "Agent failed: mode is locked", and
     * the New session dialog offered it again as the last mode used. The status line says which mode the agent kept;
     * the refused mode is not remembered, and the chat's record follows the mode in force.
     */
    @Test
    void aStartModeTheAgentRefusesSaysWhichModeItKeptAndIsNotRemembered() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = start(sessions, request(project, "first", null, "locked"));
        awaitDone(sessions, id);
        String agent = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
        Await.until(
                () -> onFx(() -> echoed(tr("status.agent.modeKept", agent, "Plan", "mode is locked"))),
                "the status line says which mode the agent kept");
        FxTestSupport.runOnFx(() -> {
            assertTrue(replies(sessions.chat(id).transcript()).contains("MODE[plan] PROMPT[[first]]"));
            assertFalse(echoed(tr("status.agent.failed", "mode is locked")), "not as a failure");
            assertEquals("Plan", modeOf(sessions.composer()).name());
            assertFalse(
                    fx.shared.getSettings().getAdeStartModes().containsKey("claude"),
                    "the refused mode is not the next New session's");
            assertEquals(
                    null,
                    AdeAgentChoices.offer(fx.shared.getSettings(), AcpAgentRegistry.AgentDef.CLAUDE)
                            .mode());
        });
        Await.until(() -> "plan".equals(recordOf(sessions, id).mode()), "the chat follows the mode in force");
    }

    @Test
    void aChatsModeSurvivesTheWindowClosingAndIsPutBackAsItsAgentResumes() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = startDone(sessions, "one");
        FxTestSupport.runOnFx(() -> pickRow(sessions.composer().modeChip(), "Code"));
        Await.until(() -> "code".equals(recordOf(sessions, id).mode()), "the pick is in the record");
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the window closed");

        AdeSessions again = showAde();
        SessionRecord kept = recordOf(again, id);
        assertEquals("code", kept.mode(), "read back from the catalog");
        // The agent holds its answer to session/set_mode: the session is live, the resume not over. A prompt sent
        // then waits in the queue and goes once the mode is back; sent straight away it would run in Plan, and the
        // window refuses one while the resume runs. Waiting only for isLive() was a race (flaky under load).
        Path hold = Files.createFile(project.resolve(FakeAcpAgent.HOLD_MODE));
        FxTestSupport.runOnFx(() -> again.open(kept));
        Await.until(
                () -> onFx(
                        () -> again.chat(id) != null && again.chat(id).session.isLive()),
                "the agent is back, its mode not yet");
        FxTestSupport.runOnFx(() -> {
            assertTrue(again.chat(id).transcript().busy(), "the resume runs until the mode is put back");
            again.composer().setText("two");
            again.composer().submit(); // as Send: the user does not wait for the resume
            assertEquals(
                    List.of("two"),
                    again.chatActions.queued(id).stream()
                            .map(AgentPanel.Outgoing::text)
                            .toList(),
                    "queued while the mode is put back");
        });
        Files.delete(hold);
        Await.until(
                () -> onFx(() -> replies(again.chat(id).transcript()).contains("MODE[code] PROMPT[[two]]")),
                "the resumed agent was put back in Code before the prompt");
        FxTestSupport.runOnFx(() -> {
            assertFalse(replies(again.chat(id).transcript()).contains("MODE[plan] PROMPT[[two]]"), "never in Plan");
            assertTrue(again.chatActions.queued(id).isEmpty(), "the queue went");
        });
        FxTestSupport.runOnFx(
                () -> assertEquals("Code", modeOf(again.composer()).name()));
    }

    /**
     * ADE re-check 2026-12-11: a chat shown read-only from its log, before it is opened (often the first chat a window
     * shows), had no model or mode chip; the composer showed only the agent's name, Attach files and Send. The chips
     * show the model and mode the chat starts with, and a pick there is what a prompt resumes it with.
     */
    @Test
    void aChatShownFromItsLogShowsItsModelAndModeAndAPickThereAppliesAsItResumes() throws Exception {
        AdeSessions sessions = openAde("plan");
        String id = start(sessions, request(project, "one", "m2", "code"));
        awaitDone(sessions, id);
        FxTestSupport.runOnFx(() -> fx.ade().close());
        Await.until(() -> onFx(() -> fx.ade() == null), "the window closed");

        AdeSessions again = showAde();
        SessionRecord kept = recordOf(again, id);
        FxTestSupport.runOnFx(() -> {
            again.show(kept);
            assertEquals(null, again.chat(id), "shown from its log: no agent runs for it");
            AdeComposer composer = again.composer();
            assertTrue(composer.modeChip().isVisible(), "the mode chip shows");
            assertTrue(composer.modelChip().isVisible(), "the model chip shows");
            AdeAgentChoices.State mode = modeOf(composer);
            assertEquals("Code", mode.name(), "the chat's own mode, by the name its agent gave it");
            assertTrue(mode.enabled());
            assertTrue(mode.later(), "a pick waits for the agent to start");
            assertEquals("Model Two", modelOf(composer).name());
            assertFalse(composer.effortChip().isVisible(), "an effort level only while an agent runs");

            pickRow(composer.modeChip(), "Ask");
            assertEquals("Ask", modeOf(composer).name(), "the chip follows the pick");
            assertTrue(echoed(tr("ade.choice.mode.later", "Ask")));
        });
        Await.until(() -> "ask".equals(recordOf(again, id).mode()), "the pick is in the record");
        assertEquals("m2", recordOf(again, id).model(), "the model stays");

        FxTestSupport.runOnFx(() -> {
            again.composer().setText("two");
            again.composer().submit(); // a prompt to a chat shown from its log resumes it
        });
        Await.until(
                () -> onFx(() -> again.chat(id) != null
                        && replies(again.chat(id).transcript()).contains("MODE[ask] PROMPT[[two]]")),
                "the resumed agent runs the prompt in the mode picked on the preview");
        FxTestSupport.runOnFx(() -> assertEquals("Ask", modeOf(again.composer()).name()));
    }

    @Test
    void aModeThatSkipsApprovalPromptsIsMarkedNotOnlyColoured() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeComposer composer = new AdeComposer(prompt -> {}, () -> {});
            List<AdeAgentChoices.Option> modes = List.of(
                    new AdeAgentChoices.Option("ask", "Ask", ""), new AdeAgentChoices.Option("auto", "Auto", ""));
            AdeAgentChoices.State auto = AdeAgentChoices.state(
                    AdeAgentChoices.Kind.MODE, "Claude", true, modes, "auto", true, List.of(), null);
            String[] picked = {null};
            composer.setOnPick((kind, id) -> picked[0] = kind + ":" + id);
            composer.setChoices(null, auto);
            AdeChoiceChip chip = composer.modeChip();
            assertTrue(chip.button.getStyleClass().contains("ade-composer-chip-warn"), "amber");
            assertTrue(chip.button.getText().startsWith("⚠"), "and marked: " + chip.button.getText());
            assertTrue(
                    com.editora.editor.ControlNames.tipText(chip.button).contains(tr("ade.choice.mode.risky", "Auto")));
            assertEquals(
                    tr("ade.choice.riskyItem", "Auto"),
                    chip.button.getItems().get(1).getText());
            assertEquals(tr("ade.choice.mode.accessible", "Auto"), chip.button.getAccessibleText());
            assertFalse(composer.modelChip().isVisible(), "no model state: hidden");
            chip.button.getItems().get(0).fire();
            assertEquals("MODE:ask", picked[0]);
            composer.setChoices(
                    null,
                    AdeAgentChoices.state(
                            AdeAgentChoices.Kind.MODE, "Claude", true, modes, "ask", true, List.of(), null));
            assertFalse(chip.button.getStyleClass().contains("ade-composer-chip-warn"), "Ask is plain");
            assertEquals("Ask", chip.button.getText());
        });
    }
}
