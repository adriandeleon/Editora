package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.agent.PermissionScopes;
import com.editora.editor.PressableLabel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The approval card's scope menu: Allow once, Allow for this session, Always allow in this project, then the rejects;
 * ↑ ↓ move between them, Enter answers, Esc denies; a change shows compactly; and "this session" answers the next
 * such request unasked, in that session only.
 */
@Tag("fx")
class AgentApprovalScopesFxTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
            new AcpJson.PermissionOption("always", "Always Allow", "allow_always"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AcpJson.PermissionRequest command(String command, List<AcpJson.PermissionOption> options) {
        AcpJson.ToolCall call = new AcpJson.ToolCall("t", "Run", "execute", null, List.of(), "", command);
        AcpJson.PermissionRequest request = new AcpJson.PermissionRequest("Run: " + command, options, call);
        return PermissionScopes.withScopes(request, PermissionScopes.ruleFor(request, null, null), true);
    }

    /** A card in a scene beside a text field (where the user types), and the answers it gave. */
    private record Shown(AgentPermissionCard card, TextField editor, List<String> answers) {}

    private static Shown show(AcpJson.PermissionRequest request, AtomicLong clock) throws Exception {
        List<String> answers = new ArrayList<>();
        return FxTestSupport.callOnFx(() -> {
            AgentPermissionCard card =
                    new AgentPermissionCard(request, clock::get, where -> {}, id -> answers.add(String.valueOf(id)));
            TextField editor = new TextField();
            new Scene(new VBox(editor, card), 500, 600);
            editor.requestFocus();
            return new Shown(card, editor, answers);
        });
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static Node focusOwner(Shown s) {
        return s.card().getScene().getFocusOwner();
    }

    @Test
    void theMenuIsOnceSessionAlwaysThenRejectAndSaysWhatItCovers() throws Exception {
        Shown s = show(command("git status --short", OPTIONS), new AtomicLong(1));
        List<String> labels = FxTestSupport.callOnFx(
                () -> s.card().buttons().stream().map(Button::getText).toList());
        assertEquals(
                List.of(tr("agent.scope.once"), tr("agent.scope.session"), tr("agent.scope.always"), "Reject"), labels);
        String covers = tr("agent.scope.covers", tr("agent.scope.rule.prefix", "git status"));
        assertTrue(FxTestSupport.callOnFx(() -> s.card().lookupAll(".agent-permission-rule").stream()
                .anyMatch(n -> ((Label) n).getText().equals(covers))));
        assertSame(s.editor(), FxTestSupport.callOnFx(() -> focusOwner(s)), "the card takes no focus");
    }

    @Test
    void everyAnswerHasAnAccessibleNameAndTheScopesSayWhatTheyCover() throws Exception {
        Shown s = show(command("mvn test", OPTIONS), new AtomicLong(1));
        FxTestSupport.runOnFx(() -> {
            for (Button b : s.card().buttons()) {
                assertFalse(b.getText().isBlank(), "a named answer");
            }
            List<Button> scoped = s.card().buttons().subList(1, 3);
            for (Button b : scoped) {
                assertNotNull(b.getAccessibleHelp());
                assertTrue(b.getAccessibleHelp().contains("mvn test"), b.getAccessibleHelp());
            }
            Node list = s.card().buttons().get(0).getParent();
            assertEquals(tr("agent.permission.answers"), list.getAccessibleText());
        });
    }

    @Test
    void upAndDownMoveBetweenTheAnswersAndEnterAnswersWithTheFocusedOne() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        Shown s = show(command("git status", OPTIONS), clock);
        FxTestSupport.runOnFx(() -> s.card().buttons().get(0).requestFocus()); // Tab reached the card
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.UP));
        assertSame(
                FxTestSupport.callOnFx(() -> s.card().buttons().get(0)), FxTestSupport.callOnFx(() -> focusOwner(s)));
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.DOWN));
        assertSame(
                FxTestSupport.callOnFx(() -> s.card().buttons().get(1)), FxTestSupport.callOnFx(() -> focusOwner(s)));

        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.ENTER));
        assertTrue(s.answers().isEmpty(), "Enter as the card appears answers nothing");

        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.ENTER));
        assertEquals(List.of(PermissionScopes.SESSION_OPTION), s.answers());
        assertTrue(FxTestSupport.callOnFx(() -> s.card().answered()));
        assertTrue(FxTestSupport.callOnFx(() -> textOf(s.card()).contains(tr("agent.permission.allowedSession"))));
    }

    @Test
    void downStopsAtTheLastAnswer() throws Exception {
        Shown s = show(command("git status", OPTIONS), new AtomicLong(1));
        FxTestSupport.runOnFx(() -> s.card().buttons().get(3).requestFocus());
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.DOWN));
        assertSame(
                FxTestSupport.callOnFx(() -> s.card().buttons().get(3)), FxTestSupport.callOnFx(() -> focusOwner(s)));
    }

    @Test
    void escDeniesOnce() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        Shown s = show(command("git push", OPTIONS), clock);
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> s.card().buttons().get(2).requestFocus()); // on "Always": Esc still denies
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.ESCAPE));
        assertEquals(List.of("reject"), s.answers());
        assertEquals("reject_once", FxTestSupport.callOnFx(() -> s.card().answeredKind()));
    }

    @Test
    void escNeverSendsTheAgentsStandingReject() throws Exception {
        // Regression: Reject fell back to "reject_always", so a deny from the keyboard was remembered by the agent.
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        List<AcpJson.PermissionOption> standingOnly = List.of(
                new AcpJson.PermissionOption("allow", "Allow", "allow_once"),
                new AcpJson.PermissionOption("never", "Never Allow", "reject_always"));
        Shown s = show(command("git push", standingOnly), clock);
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> s.card().buttons().get(0).requestFocus());
        FxTestSupport.runOnFx(() -> press(focusOwner(s), KeyCode.ESCAPE));
        assertEquals(List.of("null"), s.answers(), "ended unanswered, not \"never\"");
        assertTrue(FxTestSupport.callOnFx(() -> textOf(s.card()).contains(tr("agent.permission.rejected"))));
    }

    @Test
    void keysOutsideTheCardAreLeftAlone() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        Shown s = show(command("git status", OPTIONS), clock);
        clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
        FxTestSupport.runOnFx(() -> press(s.editor(), KeyCode.ESCAPE));
        FxTestSupport.runOnFx(() -> press(s.editor(), KeyCode.ENTER));
        assertTrue(s.answers().isEmpty(), "Esc and Enter where the user types are theirs");
    }

    @Test
    void aLongChangeShowsItsFirstLinesAndTheRestOnRequest() throws Exception {
        String before = IntStream.range(0, 40).mapToObj(i -> "line " + i).collect(Collectors.joining("\n", "", "\n"));
        String after = IntStream.range(0, 40).mapToObj(i -> "LINE " + i).collect(Collectors.joining("\n", "", "\n"));
        DiffPreview diff = DiffPreview.of("/p/Big.java", before, after);
        assertTrue(diff.lines().size() > AgentPermissionCard.PREVIEW_LINES);
        AcpJson.ToolCall call =
                new AcpJson.ToolCall("e", "Edit Big.java", "edit", null, List.of(), "", null, List.of(diff), null);
        Shown s = show(new AcpJson.PermissionRequest("Edit Big.java", OPTIONS, call), new AtomicLong(1));
        assertEquals(
                AgentPermissionCard.PREVIEW_LINES,
                FxTestSupport.callOnFx(
                        () -> s.card().lookupAll(".agent-diff-line").size()));
        PressableLabel whole =
                FxTestSupport.callOnFx(() -> (PressableLabel) s.card().lookup(".agent-permission-whole"));
        assertEquals(tr("agent.permission.showWholeChange"), FxTestSupport.callOnFx(whole::getAccessibleText));
        FxTestSupport.runOnFx(whole::fire);
        assertEquals(
                diff.lines().size(),
                FxTestSupport.callOnFx(
                        () -> s.card().lookupAll(".agent-diff-line").size()));
        assertNull(FxTestSupport.callOnFx(() -> s.card().lookup(".agent-permission-whole")));
    }

    @Test
    void aShortChangeIsShownWhole() throws Exception {
        DiffPreview diff = DiffPreview.of("/p/Foo.java", "a\nb\n", "a\nB\n");
        AcpJson.ToolCall call =
                new AcpJson.ToolCall("e", "Edit Foo.java", "edit", null, List.of(), "", null, List.of(diff), null);
        Shown s = show(new AcpJson.PermissionRequest("Edit Foo.java", OPTIONS, call), new AtomicLong(1));
        assertEquals(
                diff.lines().size(),
                FxTestSupport.callOnFx(
                        () -> s.card().lookupAll(".agent-diff-line").size()));
        assertNull(FxTestSupport.callOnFx(() -> s.card().lookup(".agent-permission-whole")));
    }

    @Test
    void thisSessionAnswersTheNextSuchRequestUnaskedInThatSessionOnly() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        AgentCoordinator one = new AgentCoordinator(new SettingsHost(), new AgentPermissionFxTest.Ops());
        AgentCoordinator other = new AgentCoordinator(new SettingsHost(), new AgentPermissionFxTest.Ops());
        one.permissionClock = clock::get;
        other.permissionClock = clock::get;
        try {
            AgentPanel panel = FxTestSupport.callOnFx(one::panel);
            AcpJson.ToolCall call = new AcpJson.ToolCall("t", "Run", "execute", null, List.of(), "", "mvn test");
            CompletableFuture<String> first =
                    one.requestPermission(new AcpJson.PermissionRequest("Run: mvn test", OPTIONS, call));
            FxTestSupport.drainFx();
            AgentPermissionCard card =
                    FxTestSupport.callOnFx(() -> panel.pendingPermissions().get(0));
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            FxTestSupport.runOnFx(() -> one.answerPermission("allow_always")); // the command: "this session"
            assertEquals("allow", first.get(10, TimeUnit.SECONDS), "the agent hears its one-time allow");
            assertTrue(FxTestSupport.callOnFx(card::answered));

            AcpJson.ToolCall again = new AcpJson.ToolCall("t2", "Run", "execute", null, List.of(), "", "mvn test -q");
            CompletableFuture<String> second =
                    one.requestPermission(new AcpJson.PermissionRequest("Run: mvn test -q", OPTIONS, again));
            assertEquals("allow", second.get(10, TimeUnit.SECONDS), "allowed unasked");
            assertTrue(FxTestSupport.callOnFx(() -> panel.pendingPermissions().isEmpty()), "no card");

            AgentPanel otherPanel = FxTestSupport.callOnFx(other::panel);
            CompletableFuture<String> elsewhere =
                    other.requestPermission(new AcpJson.PermissionRequest("Run: mvn test -q", OPTIONS, again));
            FxTestSupport.drainFx();
            assertFalse(elsewhere.isDone(), "another session asks");
            assertEquals(
                    1,
                    FxTestSupport.callOnFx(() -> otherPanel.pendingPermissions().size()));
        } finally {
            one.shutdown();
            other.shutdown();
        }
    }

    private static final class SettingsHost extends CoordinatorHostStub {
        private final com.editora.config.Settings settings = new com.editora.config.Settings();

        @Override
        public com.editora.config.Settings settings() {
            return settings;
        }
    }

    private static String textOf(Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, out);
        return out.toString();
    }

    private static void collect(Node node, StringBuilder out) {
        if (node instanceof javafx.scene.control.Labeled labeled) {
            out.append(labeled.getText()).append('\n');
        } else if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
