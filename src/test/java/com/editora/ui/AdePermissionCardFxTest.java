package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The permission card in the ADE (full review 2026-12-10, U9): Reject is not the loudest button, a command shows
 * once, the hint names the keys, a reject can carry a reason that reaches the agent, and an answered card folds to
 * one line.
 */
@Tag("fx")
class AdePermissionCardFxTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow once", "allow_once"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    private final List<Stage> stages = new ArrayList<>();
    private final AtomicLong clock = new AtomicLong(1_000_000_000L);

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private static AcpJson.PermissionRequest run(String title, String command) {
        return new AcpJson.PermissionRequest(
                title, OPTIONS, new AcpJson.ToolCall("call-1", title, "execute", "pending", List.of(), "", command));
    }

    private AdeTranscript shown(TranscriptModel model, AdeTurnCardsFxTest.Host host) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setPermissionClock(clock::get);
            t.setPlanHost(host);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static AgentPermissionCard cardOf(AdeTranscript view) {
        for (AdeTranscriptEntry e : view.entries()) {
            if (e instanceof AdeTranscriptEntry.Permission) {
                return assertInstanceOf(AgentPermissionCard.class, view.nodeFor(e));
            }
        }
        throw new AssertionError("no permission card");
    }

    @Test
    void aRejectWithAReasonReachesTheAgentAndTheCardFoldsToOneLine() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        AdeTranscript view = shown(model, host);
        AtomicReference<@Nullable String> answered = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> {
            model.askPermission(run("Run mvn test", "mvn test"), answered::set);
            AgentPermissionCard card = cardOf(view);
            assertTrue(card.getStyleClass().contains("ade-permission-card"));
            for (Button b : card.buttons()) {
                assertFalse(b.getStyleClass().contains("danger"), "Reject is not the loudest button: " + b.getText());
            }
            assertTrue(card.buttons().getLast().getStyleClass().contains("ade-permission-reject"));
            assertFalse(card.titleShown(), "the command is the title: shown once");
            assertNotNull(card.reasonField());

            // The link opens the field; Esc in it closes the field and leaves the request waiting.
            com.editora.editor.PressableLabel link =
                    (com.editora.editor.PressableLabel) card.lookup(".ade-permission-reason-link");
            javafx.scene.control.TextField field = card.reasonField();
            assertFalse(field.getParent().isVisible(), "closed until asked for");
            link.fire();
            assertTrue(field.getParent().isVisible() && !link.isVisible());
            field.fireEvent(new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "",
                    "",
                    javafx.scene.input.KeyCode.ESCAPE,
                    false,
                    false,
                    false,
                    false));
            assertFalse(field.getParent().isVisible());
            assertTrue(link.isVisible());
            assertFalse(card.answered(), "Esc in the field is not an answer");

            assertFalse(card.rejectWithReason("Use Gradle"), "the grace period holds for a reason too");
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertTrue(card.rejectWithReason("  Use Gradle "));
            assertEquals("reject", answered.get());
            assertEquals(List.of("send " + tr("ade.permission.reasonPrompt", "Use Gradle")), host.did);
            assertEquals(
                    tr("ade.permission.folded", "✗", tr("agent.permission.rejected"), "Run mvn test"),
                    card.foldedText());
            assertNull(card.reasonField(), "nothing left to type into");
            assertTrue(card.buttons().isEmpty());
        });
    }

    @Test
    void aCardAllowedOnceSaysSoOnOneLineAndATitleThatIsNotTheCommandStays() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTurnCardsFxTest.Host host = new AdeTurnCardsFxTest.Host();
        AdeTranscript view = shown(model, host);
        FxTestSupport.runOnFx(() -> {
            model.askPermission(run("Clean the build output", "rm -rf build"), id -> {});
            AgentPermissionCard card = cardOf(view);
            assertTrue(card.titleShown());
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertTrue(card.answer("allow_once"));
            assertEquals(
                    tr("ade.permission.folded", "✓", tr("ade.permission.allowedOnce"), "Clean the build output"),
                    card.foldedText());
            assertEquals(List.of(), host.did, "a plain answer sends nothing");
        });
    }

    @Test
    void theHintNamesTheKeysWhenBothAreBound() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard bound = new AgentPermissionCard(run("Run ls", "ls"), clock::get, l -> {}, a -> {})
                    .forAde("Ctrl+Alt+Y", "Ctrl+Alt+N", null);
            assertEquals(tr("ade.permission.hint", "Ctrl+Alt+Y", "Ctrl+Alt+N"), bound.hintText());
            assertNull(bound.reasonField(), "no reason without somewhere to send it");
            AgentPermissionCard unbound = new AgentPermissionCard(run("Run ls", "ls"), clock::get, l -> {}, a -> {})
                    .forAde(null, "Ctrl+Alt+N", null);
            assertEquals(tr("agent.permission.hint"), unbound.hintText());
            AgentPermissionCard plain = new AgentPermissionCard(run("Run ls", "ls"), clock::get, l -> {}, a -> {});
            assertEquals("", plain.foldedText(), "the IDE's card is unchanged");
            assertTrue(plain.titleShown());
        });
    }

    @Test
    void aTitleIsTheCommandWhenItSaysNoMore() {
        assertTrue(AgentPermissionCard.sameText("mvn test", "mvn test"));
        assertTrue(AgentPermissionCard.sameText("Run `mvn test`", "mvn test"));
        assertFalse(AgentPermissionCard.sameText("Run the whole test suite with Maven", "mvn test"));
        assertFalse(AgentPermissionCard.sameText("mvn test", null));
        assertFalse(AgentPermissionCard.sameText("anything", " "));
    }
}
