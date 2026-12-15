package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.activity.ProcSample;
import com.editora.activity.ProcessNode;
import com.editora.activity.ProcessTree;
import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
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
 * A session's Activity (T6 of docs/ade-ide-tools.md, D5): the header menu's popover lists the session's processes with
 * their CPU and memory, Release frees what it holds while idle, the window's list orders every session by memory, and
 * the sidebar row's tooltip says the total. The sampler runs only while a popover shows; the row's tooltip never starts
 * it.
 */
@Tag("fx")
class AdeSessionActivityFxTest {

    private static final long MB = 1024 * 1024;

    @TempDir
    Path dir;

    private @Nullable FxWindowFixture fx;
    private Path project;
    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            f.dispose();
        }
    }

    // --- in the window, with a real agent process ------------------------------------------------------------------

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        FxWindowFixture made = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        fx = made;
        FxTestSupport.runOnFx(() -> made.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> made.ade() != null
                        && made.ade().isBuilt()
                        && made.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) made.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private String startDone(AdeSessions sessions, String prompt) throws Exception {
        FxWindowFixture f = fx;
        assertNotNull(f);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            f.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    return r != null && r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat is done in the catalog");
        return id;
    }

    private static boolean live(AdeSessions sessions, String id) {
        AdeChat chat = sessions.chat(id);
        return chat != null && chat.session != null && chat.session.hasClient();
    }

    private static boolean samplerThreadAlive() {
        return Thread.getAllStackTraces().keySet().stream()
                .anyMatch(t -> t.isAlive() && AdeSessionCosts.THREAD_NAME.equals(t.getName()));
    }

    @Test
    void theHeaderMenusActivityListsTheSessionsAgentSamplesOnlyWhileShownAndReleaseFreesIt() throws Exception {
        AdeSessions sessions = openAde();
        String id = startDone(sessions, "hello #echo");

        // The agent's process says which session it runs for: two sessions on one folder are told apart by it.
        assertTrue(
                ProcessRegistry.tracked().stream()
                        .anyMatch(t -> t.label().kind() == ProcessKind.AGENT
                                && id.equals(t.label().sessionId())),
                "the agent process's label names its session");
        assertFalse(FxTestSupport.callOnFx(() -> sessions.costs.samplingForTest()), "nothing samples before");

        FxWindowFixture f = fx;
        assertNotNull(f);
        FxTestSupport.runOnFx(() -> f.ade().registry().run(AdeSessionCosts.SESSION));
        AdeActivityPopover popover = FxTestSupport.callOnFx(sessions::activityForTest);
        assertNotNull(popover);
        assertTrue(FxTestSupport.callOnFx(popover::isShowing));
        assertTrue(FxTestSupport.callOnFx(() -> sessions.costs.samplingForTest()), "it samples while it shows");
        String agentPrefix = tr("ade.activity.role.agent", "");
        Await.until(
                () -> onFx(() -> popover.rowsText().stream().anyMatch(r -> r.startsWith(agentPrefix))),
                "the popover lists the session's agent");
        FxTestSupport.runOnFx(() -> {
            assertNotEquals(tr("ade.activity.tip.measuring"), popover.summaryText());
            assertFalse(popover.releaseButton().isDisabled(), "an idle agent can be released");
        });

        // An agent whose debug session lives is kept, as the idle release keeps it: Release says why.
        AdeIdleRelease idle = FxTestSupport.field(sessions, "idle");
        FxTestSupport.runOnFx(() -> {
            idle.setDebugging(c -> c.id.equals(id));
            assertEquals(tr("ade.activity.release.debugging"), idle.whyNotRelease(id));
            assertEquals(tr("ade.activity.release.debugging"), idle.releaseNow(id));
            assertTrue(live(sessions, id), "a refused Release leaves the agent running");
            idle.setDebugging(c -> false);
        });
        FxTestSupport.runOnFx(() -> popover.releaseButton().fire());
        FxTestSupport.runOnFx(() -> {
            assertFalse(live(sessions, id), "Release ends the session's agent");
            assertTrue(sessions.releasedIdle(id), "and it resumes from the agent's log, as an idle release does");
            assertEquals(tr("ade.activity.released"), popover.noteText());
            assertTrue(sessions.chat(id).transcript().entries().stream()
                    .anyMatch(
                            e -> e instanceof TranscriptEvent.Line l && l.text().equals(tr("ade.session.released"))));
        });

        FxTestSupport.runOnFx(popover::hide);
        assertFalse(FxTestSupport.callOnFx(() -> sessions.costs.samplingForTest()), "hidden, it stops sampling");
        Await.until(() -> !samplerThreadAlive(), "the sampling thread ends");

        // The window's list, from Jump To…'s commands, samples while it shows too.
        FxTestSupport.runOnFx(() -> f.ade().registry().run(AdeSessionCosts.ALL));
        assertTrue(FxTestSupport.callOnFx(popover::isShowing));
        assertTrue(FxTestSupport.callOnFx(() -> sessions.costs.samplingForTest()));
        FxTestSupport.runOnFx(() -> f.ade().registry().run(AdeSessionCosts.ALL)); // again: it closes
        assertFalse(FxTestSupport.callOnFx(popover::isShowing));
        assertFalse(FxTestSupport.callOnFx(() -> sessions.costs.samplingForTest()));
    }

    private static void assertNotEquals(String unexpected, String actual) {
        assertFalse(unexpected.equals(actual), "not " + unexpected);
    }

    // --- with a fake sampler ---------------------------------------------------------------------------------------

    private static ProcessNode agentNode(long pid, String session, long rssMb) {
        ProcessLabel label =
                ProcessLabel.of(ProcessKind.AGENT, "claude", Path.of("/w")).withSession(session);
        ProcSample sample = new ProcSample(pid, 1, "claude", 0, 0, rssMb * MB);
        return new ProcessNode(sample, label, 1, List.of(), 1, rssMb * MB);
    }

    /** A host of sessions {@code ids} on one folder, which records what was shown and released. */
    private static final class FakeHost implements AdeSessionCosts.Host {
        final List<String> ids;
        final List<String> shown = new ArrayList<>();
        final List<String> released = new ArrayList<>();

        @Nullable
        String whyNot;

        FakeHost(String... ids) {
            this.ids = List.of(ids);
        }

        @Override
        public List<AdeSessionActivity.Session> sessions() {
            return ids.stream()
                    .map(id -> new AdeSessionActivity.Session(id, Path.of("/w")))
                    .toList();
        }

        @Override
        public Map<Long, Path> shellPids() {
            return Map.of();
        }

        @Override
        public String titleOf(String id) {
            return "Session " + id;
        }

        @Override
        public @Nullable String whyNotRelease(String id) {
            return whyNot;
        }

        @Override
        public @Nullable String release(String id) {
            released.add(id);
            whyNot = tr("ade.activity.release.nothing"); // its agent has gone
            return null;
        }

        @Override
        public void show(String id) {
            shown.add(id);
        }
    }

    private Button anchor() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Button b = new Button("⋯");
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(b), 600, 400));
            stage.show();
            stages.add(stage);
            return b;
        });
    }

    @Test
    void theRowTooltipAsksForOneSampleAtMostAndNeverStartsTheSampler() throws Exception {
        AtomicInteger sampled = new AtomicInteger();
        AtomicLong now = new AtomicLong(0);
        ProcessTree tree = new ProcessTree(List.of(agentNode(10, "a", 300)), List.of());
        AdeSessionCosts costs = FxTestSupport.callOnFx(() -> new AdeSessionCosts(
                new FakeHost("a"),
                () -> {
                    sampled.incrementAndGet();
                    return tree;
                },
                now::get,
                2_000));
        List<String> said = new CopyOnWriteArrayList<>();

        FxTestSupport.runOnFx(() -> costs.rowTip("a", said::add));
        assertEquals(tr("ade.activity.tip.measuring"), said.get(0), "no figure yet: it says it measures");
        String uses = AdeSessionCosts.tipWords(
                AdeSessionActivity.group(tree, new FakeHost("a").sessions(), Map.of(), java.util.Set.of())
                        .of("a"));
        Await.until(() -> said.contains(uses), "the one sample's figure reaches the tooltip");
        assertEquals(1, sampled.get(), "one sample");
        assertFalse(FxTestSupport.callOnFx(costs::samplingForTest), "the tooltip never starts the sampler");

        FxTestSupport.runOnFx(() -> {
            now.addAndGet(1_000_000_000L); // a second later: still fresh
            costs.rowTip("a", said::add);
        });
        FxTestSupport.drainFx();
        assertEquals(1, sampled.get(), "a fresh figure is said again, not sampled again");
        assertEquals(uses, said.get(said.size() - 1));

        FxTestSupport.runOnFx(() -> {
            now.addAndGet(5_000_000_000L); // stale now
            costs.rowTip("a", said::add);
        });
        Await.until(() -> sampled.get() == 2, "a stale figure asks for one more sample");
        assertFalse(FxTestSupport.callOnFx(costs::samplingForTest));
    }

    @Test
    void theWindowListOrdersTheSessionsByMemoryAndARowShowsItsSession() throws Exception {
        FakeHost host = new FakeHost("light", "heavy");
        ProcessTree tree =
                new ProcessTree(List.of(agentNode(10, "light", 100), agentNode(20, "heavy", 900)), List.of());
        AdeSessionCosts costs = FxTestSupport.callOnFx(() -> new AdeSessionCosts(host, () -> tree, () -> 0, 60_000));
        AdeActivityPopover popover = FxTestSupport.callOnFx(() -> new AdeActivityPopover(costs));
        Button anchor = anchor();

        FxTestSupport.runOnFx(() -> {
            popover.showAll(anchor);
            assertTrue(costs.samplingForTest(), "the list samples while it shows");
            costs.landed(tree);
            List<String> rows = popover.rowsText();
            assertEquals(2, rows.size(), String.valueOf(rows));
            assertTrue(rows.get(0).startsWith("Session heavy"), "heaviest first: " + rows);
            assertTrue(rows.get(1).startsWith("Session light"));
            assertFalse(popover.releaseButton().getParent().isVisible(), "the window's list releases nothing");
            ((com.editora.editor.PressableBox) popover.rowNodes().get(0)).fire();
            assertEquals(List.of("heavy"), host.shown, "a row shows its session");
            assertFalse(popover.isShowing(), "and the list closes");
            assertFalse(costs.samplingForTest(), "closed, it samples no more");
        });
    }

    @Test
    void aSessionsPopoverSaysWhyReleaseCannotActAndReleasesWhenItCan() throws Exception {
        FakeHost host = new FakeHost("a");
        ProcessTree tree = new ProcessTree(List.of(agentNode(10, "a", 300)), List.of());
        AdeSessionCosts costs = FxTestSupport.callOnFx(() -> new AdeSessionCosts(host, () -> tree, () -> 0, 60_000));
        AdeActivityPopover popover = FxTestSupport.callOnFx(() -> new AdeActivityPopover(costs));
        Button anchor = anchor();

        FxTestSupport.runOnFx(() -> {
            host.whyNot = tr("ade.activity.release.working");
            popover.showSession("a", anchor);
            costs.landed(tree);
            assertEquals(tr("ade.activity.tip.uses", "300 MB", "1.0 %"), popover.summaryText());
            assertTrue(popover.releaseButton().isDisabled(), "a working session is not released");
            host.whyNot = null;
            costs.landed(tree);
            assertFalse(popover.releaseButton().isDisabled());
            popover.releaseButton().fire();
            assertEquals(List.of("a"), host.released);
            assertEquals(tr("ade.activity.released"), popover.noteText());
            costs.landed(new ProcessTree(List.of(), List.of())); // the next sample: the agent has gone
            assertEquals(tr("ade.activity.released"), popover.noteText(), "what Release said stays");
            assertTrue(popover.releaseButton().isDisabled());
            popover.hide();
            assertFalse(costs.samplingForTest());
        });
    }
}
