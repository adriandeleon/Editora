package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import com.editora.agent.AcpJson;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Agent events reach the FX thread in batches. A reply streams as hundreds of small chunks from the reader
 * thread; each used to be queued as its own FX task. The order they arrive in must survive the batching.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class) // the reply parses land in place
class AgentInboxFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();

        @Override
        public Settings settings() {
            return settings;
        }
    }

    private static final class Ops implements AgentCoordinator.Ops {
        /** The project, and whether the user trusts it when asked. */
        Path root;

        boolean trusted = true;

        /** Every activity the session reported, in order: its text, or "" for none. */
        final List<String> activity = new ArrayList<>();

        @Override
        public void agentActivity(String text, boolean needsYou) {
            activity.add(text == null ? "" : text);
        }

        @Override
        public boolean trustForAgent(Path root) {
            return trusted;
        }

        @Override
        public Path projectRoot() {
            return root;
        }

        @Override
        public EditorBuffer bufferForPath(String path) {
            return null;
        }

        @Override
        public void toggleToolWindow() {}

        @Override
        public void openToolWindow(boolean focus) {}

        @Override
        public void closeToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public void refreshProjectTree() {}

        @Override
        public void openBackgroundBuffer(Path target) {}

        @Override
        public void openPath(Path file) {}

        @Override
        public void rememberSession(
                String sessionId, String cwd, String candidateLabel, long updatedAt, String agentId) {}

        @Override
        public ObservableList<AgentSessionHistory.Entry> sessionHistory() {
            return FXCollections.observableArrayList();
        }
    }

    private static AcpJson.Update update(AcpJson.UpdateKind kind, String text) {
        return new AcpJson.Update("s", kind, text, List.of());
    }

    private static String textOf(Node node) {
        if (node instanceof Text text) {
            return text.getText();
        }
        if (node instanceof Labeled labeled) {
            return labeled.getText();
        }
        StringBuilder out = new StringBuilder();
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                out.append(textOf(child));
            }
        }
        return out.toString();
    }

    @Test
    void aNewSessionNeverShowsTheOldReplysTailThatWasStillQueued() throws Exception {
        // ADE review 2026-12, L10: dispose left the inbox as it was, so a drain already scheduled added the old
        // agent's last chunks to the transcript New Session had just cleared.
        Host host = new Host();
        host.settings.setAiEnabled(true);
        host.settings.setAgentSupport(true);
        try (AsyncTestScope async = new AsyncTestScope()) {
            AgentCoordinator coordinator = new AgentCoordinator(host, new Ops());
            async.onClose(coordinator::shutdown);
            FxTestSupport.runOnFx(() -> {
                coordinator.panel();
                coordinator.onUpdate(update(AcpJson.UpdateKind.AGENT_MESSAGE, "the old reply's tail"));
                coordinator.newSession(); // before the drain the update asked for runs
            });
            async.awaitFx();
            FxTestSupport.runOnFx(() -> assertTrue(
                    coordinator.transcript().entries().stream()
                            .noneMatch(e -> e instanceof com.editora.session.TranscriptEvent.AgentText),
                    "the new chat is empty: " + coordinator.transcript().entries()));
        }
    }

    @Test
    void whatARunDroppedByTheBoundsStillSendsIsLetGo() throws Exception {
        // Review of #2288: once the bounds dropped a run, what its child session still sent was the chat's own reply,
        // and its next subagent_update made a new run.
        try (AsyncTestScope async = new AsyncTestScope()) {
            AgentCoordinator coordinator = new AgentCoordinator(new Host(), new Ops());
            async.onClose(coordinator::shutdown);
            AcpJson.SubagentPatch running =
                    new AcpJson.SubagentPatch("s/a", "Scan", "", true, "running", null, null, true, null);
            FxTestSupport.runOnFx(() -> {
                coordinator.panel();
                coordinator.onUpdate(
                        new AcpJson.Update("s", AcpJson.UpdateKind.SUBAGENT, "", List.of(), null, running, null));
            });
            async.awaitFx();
            FxTestSupport.runOnFx(() -> {
                com.editora.session.TranscriptModel t = coordinator.transcript();
                assertTrue(t.hasRun("s/a"));
                for (int i = 0; i < com.editora.session.TranscriptModel.MAX_ENTRIES; i++) {
                    t.add(new com.editora.session.TranscriptEvent.Line("line " + i));
                }
                assertFalse(t.hasRun("s/a"), "the bounds dropped it");
                coordinator.onUpdate(new AcpJson.Update("s/a", AcpJson.UpdateKind.AGENT_MESSAGE, "LATE", List.of()));
                coordinator.onUpdate(new AcpJson.Update(
                        "s",
                        AcpJson.UpdateKind.SUBAGENT,
                        "",
                        List.of(),
                        null,
                        new AcpJson.SubagentPatch("s/a", null, null, true, "idle", "end_turn", null, null, null),
                        null));
            });
            async.awaitFx();
            FxTestSupport.runOnFx(() -> {
                com.editora.session.TranscriptModel t = coordinator.transcript();
                assertTrue(
                        t.entries().stream()
                                .noneMatch(e -> e instanceof com.editora.session.TranscriptEvent.AgentText a
                                        && a.text().contains("LATE")),
                        "not the chat's own reply");
                assertFalse(t.hasRun("s/a"), "not a new run");
            });
        }
    }

    @Test
    void aPermissionCancelledAsTheTurnEndsReportsNoWorkAfterIt() throws Exception {
        // ADE review 2026-12, L11: busy(false) cancelled the waiting permission before the transcript said the turn
        // was over, so the answer's callback still read it busy and reported "working" after the turn.
        Ops ops = new Ops();
        try (AsyncTestScope async = new AsyncTestScope()) {
            AgentCoordinator coordinator = new AgentCoordinator(new Host(), ops);
            async.onClose(coordinator::shutdown);
            FxTestSupport.runOnFx(() -> {
                coordinator.panel();
                coordinator.session().busy(true);
            });
            var answer = coordinator
                    .session()
                    .requestPermission(new AcpJson.PermissionRequest(
                            "Edit", List.of(new AcpJson.PermissionOption("a", "Allow", "allow_once")), null));
            async.awaitFx();
            int before = FxTestSupport.callOnFx(() -> {
                assertEquals(1, coordinator.transcript().pendingPermissions());
                int at = ops.activity.size();
                coordinator.session().busy(false);
                return at;
            });
            assertTrue(answer.isDone(), "the turn's end cancelled the request");
            List<String> after =
                    FxTestSupport.callOnFx(() -> List.copyOf(ops.activity.subList(before, ops.activity.size())));
            assertTrue(
                    after.stream().noneMatch(a -> a.equals(com.editora.i18n.Messages.tr("statusbar.agent.working"))),
                    "nothing says working once the turn ended: " + after);
        }
    }

    @Test
    void aBurstOfThoughtChunksIsAddedToTheThoughtOnce() throws Exception {
        // AGENTUI-12: only reply chunks were joined; an open thought re-set its whole text once per chunk.
        try (AsyncTestScope async = new AsyncTestScope()) {
            AgentCoordinator coordinator = new AgentCoordinator(new Host(), new Ops());
            async.onClose(coordinator::shutdown);
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            FxTestSupport.runOnFx(() -> panel.setStepDetail(true)); // Show Every Step: the thought is open
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            Platform.runLater(() -> {
                entered.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            async.await(entered, "the FX thread to be held");
            try {
                for (int i = 0; i < 300; i++) {
                    coordinator.onUpdate(update(AcpJson.UpdateKind.AGENT_THOUGHT, "t" + i + " "));
                }
                coordinator.onUpdate(update(AcpJson.UpdateKind.AGENT_MESSAGE, "the answer"));
            } finally {
                release.countDown();
            }
            async.awaitFx();
            AgentThoughtBlock thought = FxTestSupport.callOnFx(() -> {
                VBox transcript = FxTestSupport.field(panel, "transcriptBox");
                return (AgentThoughtBlock) transcript.getChildren().get(0);
            });
            assertEquals(1, (int) FxTestSupport.callOnFx(thought::appends), "300 chunks in one drain: one append");
            String text = FxTestSupport.callOnFx(thought::text);
            assertTrue(text.startsWith("t0 t1 ") && text.endsWith("t299 "), text);
            assertTrue(FxTestSupport.callOnFx(thought::shown));
        }
    }

    @Test
    void aPromptTheFolderTrustRefusesComesBackToTheComposer() throws Exception {
        // AGENTUI-4: the prompt and its attachments were cleared before the trust question, and lost when it said no.
        Host host = new Host();
        host.settings.setAiEnabled(true);
        host.settings.setAgentSupport(true);
        Ops ops = new Ops();
        ops.root = Path.of("/untrusted/project");
        ops.trusted = false;
        AgentCoordinator coordinator = new AgentCoordinator(host, ops);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            AgentMention foo = new AgentMention(
                    AgentMention.Kind.FILE, "Foo.java", "src", Path.of("/untrusted/project/src/Foo.java"), 0, null);
            FxTestSupport.runOnFx(() -> {
                javafx.scene.control.TextArea input = FxTestSupport.field(panel, "input");
                panel.addMention(foo);
                input.setText("fix the build");
                javafx.scene.control.Button send = FxTestSupport.field(panel, "sendButton");
                send.fire();
            });
            FxTestSupport.runOnFx(() -> {
                javafx.scene.control.TextArea input = FxTestSupport.field(panel, "input");
                assertEquals("fix the build", input.getText(), "the prompt is back");
                assertEquals(List.of(foo), panel.mentions(), "with what was attached");
            });
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void aBurstOfChunksIsAppliedByOneFxTaskInArrivalOrder() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            AgentCoordinator coordinator = new AgentCoordinator(new Host(), new Ops());
            async.onClose(coordinator::shutdown);
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);

            // Hold the FX thread, as a busy editor would, while the reader thread delivers a reply.
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            Platform.runLater(() -> {
                entered.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            async.await(entered, "the FX thread to be held");
            try {
                for (int i = 0; i < 300; i++) {
                    coordinator.onUpdate(update(AcpJson.UpdateKind.AGENT_MESSAGE, "a" + i + " "));
                }
                coordinator.onUpdate(update(AcpJson.UpdateKind.TOOL_CALL, "ls -la"));
                for (int i = 0; i < 300; i++) {
                    coordinator.onUpdate(update(AcpJson.UpdateKind.AGENT_MESSAGE, "b" + i + " "));
                }
            } finally {
                release.countDown();
            }
            async.awaitFx();

            int drains = FxTestSupport.callOnFx(coordinator::inboxDrains);
            List<String> entries = FxTestSupport.callOnFx(() -> {
                panel.setBusy(false); // finish the streaming message so all of it is rendered
                VBox transcript = FxTestSupport.field(panel, "transcriptBox");
                List<String> texts = new ArrayList<>();
                for (Node entry : transcript.getChildren()) {
                    texts.add(textOf(entry));
                }
                return texts;
            });

            assertEquals(1, drains, "601 updates that arrived while the FX thread was busy share one task");
            assertEquals(3, entries.size(), "reply text, the tool call, reply text: " + entries);
            assertTrue(entries.get(0).startsWith("a0 a1 ") && entries.get(0).contains("a299"), entries.get(0));
            assertTrue(entries.get(1).contains("ls -la"), entries.get(1));
            assertTrue(entries.get(2).startsWith("b0 b1 ") && entries.get(2).contains("b299"), entries.get(2));
        }
    }
}
