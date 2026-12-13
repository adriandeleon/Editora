package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.config.AgentSessionHistory;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The agent's permission request is asked in the transcript, while the user may be typing somewhere else. It must not
 * take the keyboard from them, a click or command already on its way as it appears must not answer it, and a request
 * the turn left behind must not stay answerable.
 */
@Tag("fx")
class AgentPermissionFxTest {

    private static final List<AcpJson.PermissionOption> ALLOW_FIRST = List.of(
            new AcpJson.PermissionOption("allow_always", "Always Allow", "allow_always"),
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentCoordinator coordinator(AtomicLong clock) {
        AgentCoordinator coordinator = new AgentCoordinator(new Host(), new Ops());
        coordinator.permissionClock = clock::get;
        return coordinator;
    }

    private static AgentPermissionCard awaitCard(AgentPanel panel) throws Exception {
        FxTestSupport.drainFx();
        return FxTestSupport.callOnFx(() -> panel.pendingPermissions().get(0));
    }

    @Test
    void theRequestIsACardThatLeavesTheFocusWhereTheUserIsTyping() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            TextField editor = new TextField();
            FxTestSupport.runOnFx(() -> {
                new Scene(new VBox(editor, panel), 500, 600);
                editor.requestFocus();
            });

            CompletableFuture<String> answer = coordinator.requestPermission("Run: rm -rf build/ src/", ALLOW_FIRST);
            AgentPermissionCard card = awaitCard(panel);

            assertSame(editor, FxTestSupport.callOnFx(() -> editor.getScene().getFocusOwner()), "no focus taken");
            assertEquals(
                    List.of(tr("agent.scope.once"), tr("agent.scope.session"), "Reject"),
                    FxTestSupport.callOnFx(
                            () -> card.buttons().stream().map(Button::getText).toList()),
                    "the scope menu; no Always without a project");
            assertFalse(
                    FxTestSupport.callOnFx(() -> card.buttons().stream().anyMatch(Button::isDefaultButton)),
                    "Enter from anywhere answers nothing");
            assertTrue(
                    FxTestSupport.callOnFx(() -> transcript(panel).getChildren().contains(card)));
            assertFalse(answer.isDone());
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void aClickOrCommandAsTheCardAppearsAnswersNothingAndOneAfterDoes() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            CompletableFuture<String> answer = coordinator.requestPermission("Edit a file", ALLOW_FIRST);
            AgentPermissionCard card = awaitCard(panel);

            FxTestSupport.runOnFx(() -> card.buttons().get(0).fire()); // "Allow once", a click already under way
            FxTestSupport.runOnFx(() -> coordinator.answerPermission("allow_once"));
            assertFalse(answer.isDone(), "nothing in the grace period may answer it");

            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            FxTestSupport.runOnFx(() -> coordinator.answerPermission("reject_once"));
            assertEquals("reject", answer.get(10, TimeUnit.SECONDS));
            assertTrue(FxTestSupport.callOnFx(card::answered));
            assertEquals("reject_once", FxTestSupport.callOnFx(card::answeredKind));
            assertTrue(FxTestSupport.callOnFx(() -> card.buttons().isEmpty()), "an answered card has no buttons");
            assertFalse(FxTestSupport.callOnFx(panel::permissionPending));
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void rejectNeverFallsBackToAStandingRejectAndAnAnswerNotOfferedIsRefused() throws Exception {
        // A deny is remembered only when the user picks it: Reject used to send the agent's "reject_always".
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            List<AcpJson.PermissionOption> options = List.of(
                    new AcpJson.PermissionOption("ok", "Allow", "allow_always"),
                    new AcpJson.PermissionOption("never", "Never Allow", "reject_always"));
            CompletableFuture<String> answer = coordinator.requestPermission("Edit a file", options);
            awaitCard(panel);
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertFalse(FxTestSupport.callOnFx(() -> panel.answerPermission("allow_once")), "not offered");
            assertFalse(answer.isDone());
            assertTrue(FxTestSupport.callOnFx(() -> panel.answerPermission("reject_once")));
            assertNull(answer.get(10, TimeUnit.SECONDS), "ended unanswered, not \"never\"");
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void theEndOfTheTurnClosesARequestUnanswered() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            CompletableFuture<String> answer = coordinator.requestPermission("Edit a file", ALLOW_FIRST);
            AgentPermissionCard card = awaitCard(panel);
            FxTestSupport.runOnFx(() -> panel.setBusy(false));
            assertNull(answer.get(10, TimeUnit.SECONDS), "cancelled");
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertFalse(FxTestSupport.callOnFx(() -> card.answer("allow_once")), "too late to answer");
            assertTrue(FxTestSupport.callOnFx(() -> textOf(card).contains(tr("agent.permission.unanswered"))));
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void aRequestForAChangeShowsTheChange() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            DiffPreview diff = DiffPreview.of("/p/Foo.java", "a\nb\nc\n", "a\nB\nc\n");
            AcpJson.ToolCall call = new AcpJson.ToolCall(
                    "ask-1", "Edit Foo.java", "edit", null, List.of(), "", null, List.of(diff), null);
            coordinator.requestPermission(new AcpJson.PermissionRequest("Edit Foo.java", ALLOW_FIRST, call));
            AgentPermissionCard card = awaitCard(panel);
            String shown = FxTestSupport.callOnFx(() -> textOf(card));
            assertTrue(shown.contains(tr("agent.permission.askEdit")), shown);
            assertTrue(shown.contains("- b") && shown.contains("+ B"), shown);
            assertTrue(shown.contains("Foo.java"), shown);
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void theStatusLineStopsAskingOnceTheRequestIsAnswered() throws Exception {
        // AGENTUI-11: "answer in the AI Agent panel" stayed on the status line after Allow and after the turn ended.
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        Host host = new Host();
        AgentCoordinator coordinator = new AgentCoordinator(host, new Ops());
        coordinator.permissionClock = clock::get;
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            CompletableFuture<String> answer = coordinator.requestPermission("Edit a file", ALLOW_FIRST);
            awaitCard(panel);
            assertEquals(tr("status.agent.permissionWaiting"), FxTestSupport.callOnFx(() -> host.status));
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            FxTestSupport.runOnFx(() -> coordinator.answerPermission("allow_once"));
            assertEquals("allow", answer.get(10, TimeUnit.SECONDS));
            assertNull(FxTestSupport.callOnFx(() -> host.status), "answered: the line is cleared");

            CompletableFuture<String> second = coordinator.requestPermission("Edit another", ALLOW_FIRST);
            awaitCard(panel);
            FxTestSupport.runOnFx(() -> panel.setBusy(false)); // the turn ends with it unanswered
            assertNull(second.get(10, TimeUnit.SECONDS));
            assertNull(FxTestSupport.callOnFx(() -> host.status));
        } finally {
            coordinator.shutdown();
        }
    }

    @Test
    void aRequestsChangeIsReadableInADockAndNotShownTwice() throws Exception {
        // AGENTUI-9: rows kept the file's indentation and ended in "…", so the change itself was cut off; the pending
        // edit's card opened the same diff right above the request.
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator coordinator = coordinator(clock);
        try {
            AgentPanel panel = FxTestSupport.callOnFx(coordinator::panel);
            DiffPreview diff = DiffPreview.of(
                    "/p/Pricing.java",
                    "class P {\n        double subtotal = price * qty;\n}\n",
                    "class P {\n        double subtotal = Math.round(price * qty);\n}\n");
            AcpJson.ToolCall call = new AcpJson.ToolCall(
                    "edit-1", "Edit Pricing.java", "edit", "pending", List.of(), "", null, List.of(diff), null);
            FxTestSupport.runOnFx(() -> panel.toolCall(call));
            assertTrue(FxTestSupport.callOnFx(() -> panel.toolCard("edit-1").expanded()), "a change opens its card");
            coordinator.requestPermission(new AcpJson.PermissionRequest("Edit Pricing.java", ALLOW_FIRST, call));
            AgentPermissionCard card = awaitCard(panel);
            assertFalse(
                    FxTestSupport.callOnFx(() -> panel.toolCard("edit-1").expanded()),
                    "the request shows the change: the card above it closes");
            List<CodeSnippets.CodeLine> rows = FxTestSupport.callOnFx(() -> card.lookupAll(".agent-diff-line").stream()
                    .filter(CodeSnippets.CodeLine.class::isInstance)
                    .map(CodeSnippets.CodeLine.class::cast)
                    .filter(l -> l.getStyleClass().contains("added"))
                    .toList());
            assertEquals(1, rows.size());
            assertEquals(
                    "+ double subtotal = Math.round(price * qty);", rows.get(0).lineText(), "no indentation");
            assertTrue(rows.get(0).wraps(), "wrapped, not cut");
        } finally {
            coordinator.shutdown();
        }
    }

    private static VBox transcript(AgentPanel panel) {
        return FxTestSupport.field(panel, "transcriptBox");
    }

    private static String textOf(javafx.scene.Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, out);
        return out.toString();
    }

    private static void collect(javafx.scene.Node node, StringBuilder out) {
        if (node instanceof javafx.scene.control.Labeled labeled) {
            out.append(labeled.getText()).append('\n');
        } else if (node instanceof CodeSnippets.CodeLine line) { // a change's line: its gutter and its runs
            out.append(line.lineText()).append('\n');
        } else if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }

    private static final class Host extends CoordinatorHostStub {
        final com.editora.config.Settings settings = new com.editora.config.Settings();
        String status;

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }

        @Override
        public void setStatus(String message) {
            status = message;
        }
    }

    static class Ops implements AgentCoordinator.Ops {
        @Override
        public boolean trustForAgent(Path root) {
            return true;
        }

        @Override
        public Path projectRoot() {
            return null;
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
}
