package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.control.Button;
import javafx.scene.control.MenuItem;

import com.editora.agent.AcpJson;
import com.editora.agent.PermissionScopes;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The permission card's two presentations: the decision dock's row in the ADE (P3: Allow once, an Allow… menu with
 * the other answers, Reject) and the IDE's AI Agent panel card, which stays as it was.
 */
@Tag("fx")
class AdePermissionCardFxTest {

    private static final List<AcpJson.PermissionOption> OPTIONS = List.of(
            new AcpJson.PermissionOption("allow", "Allow once", "allow_once"),
            new AcpJson.PermissionOption("always", "Always allow", "allow_always"),
            new AcpJson.PermissionOption("reject", "Reject", "reject_once"));

    private final AtomicLong clock = new AtomicLong(1_000_000_000L);

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AcpJson.PermissionRequest run(String command) {
        return new AcpJson.PermissionRequest(
                command,
                OPTIONS,
                new AcpJson.ToolCall("call-1", command, "execute", "pending", List.of(), "", command));
    }

    /** {@code git status} with the scope menu, as the session shows it in a trusted project. */
    private static AcpJson.PermissionRequest scoped() {
        AcpJson.PermissionRequest asked = run("git status");
        Path project = Path.of("/tmp/project");
        PermissionScopes.Rule rule = PermissionScopes.ruleFor(asked, project, null);
        assertNotNull(rule, "git status may be kept");
        return PermissionScopes.withScopes(asked, rule, true);
    }

    @Test
    void theDockRowOffersAllowOnceTheOtherAllowsUnderAllowAndReject() throws Exception {
        List<@Nullable String> heard = new ArrayList<>();
        List<@Nullable String> panelHeard = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AcpJson.PermissionRequest request = scoped();
            AgentPermissionCard dock =
                    new AgentPermissionCard(request, clock::get, l -> {}, heard::add).forDock("Ctrl+Alt+Y", null);
            AgentPermissionCard panel = new AgentPermissionCard(request, clock::get, l -> {}, panelHeard::add);
            assertTrue(dock.docked());
            assertEquals(tr("ade.dock.allowCommand", "git status"), dock.dockQuestionText());
            Button allow = dock.dockAllow();
            assertNotNull(allow);
            assertTrue(allow.getStyleClass().contains("accent"), "Allow once is the one accent");
            assertNotNull(dock.dockReject());
            assertNotNull(dock.dockMore());
            List<String> items =
                    dock.dockMore().getItems().stream().map(MenuItem::getText).toList();
            assertEquals(List.of(tr("agent.scope.session"), tr("agent.scope.always")), items);
            assertEquals(
                    tr("agent.scope.covers", PermissionScopes.describe(request)),
                    dock.dockMore().getAccessibleHelp(),
                    "what a remembered answer covers is read with the menu");
            assertTrue(dock.lookupAll(".ade-chord-chip").stream()
                    .anyMatch(n -> "Ctrl+Alt+Y".equals(((javafx.scene.control.Label) n).getText())));

            // "Allow for this session" answers with the option the panel's own button sends: the rule is the same.
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            dock.dockMore().getItems().getFirst().fire();
            Button panelSession = panel.buttons().stream()
                    .filter(b -> b.getText().equals(tr("agent.scope.session")))
                    .findFirst()
                    .orElseThrow();
            panelSession.fire();
            assertEquals(List.of(PermissionScopes.SESSION_OPTION), heard);
            assertEquals(heard, panelHeard);
        });
    }

    @Test
    void alwaysAllowInThisProjectSendsTheSameOptionAsThePanelsButton() throws Exception {
        AtomicReference<@Nullable String> heard = new AtomicReference<>("none");
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard dock =
                    new AgentPermissionCard(scoped(), clock::get, l -> {}, heard::set).forDock(null, null);
            clock.addAndGet(AgentCoordinator.PERMISSION_GRACE_NANOS + 1);
            assertNotNull(dock.dockMore());
            dock.dockMore().getItems().getLast().fire();
            assertEquals(PermissionScopes.ALWAYS_OPTION, heard.get());
            assertEquals(
                    tr("ade.permission.folded", "✓", tr("agent.permission.allowedAlways"), "git status"),
                    ((javafx.scene.control.Label) dock.getChildren().getFirst()).getText());
        });
    }

    @Test
    void theIdePanelsCardIsTheCardItWas() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard plain = new AgentPermissionCard(run("ls"), clock::get, l -> {}, a -> {});
            assertFalse(plain.docked());
            assertEquals(
                    List.of("Allow once", "Always allow", "Reject"),
                    plain.buttons().stream().map(Button::getText).toList());
            assertTrue(plain.dockButtons().isEmpty());
            assertNull(plain.dockAllow());
            assertEquals("", plain.dockQuestionText());
            assertFalse(plain.getStyleClass().contains("ade-dock-card"));
            assertTrue(plain.buttons().getLast().getStyleClass().contains("danger"), "the panel's Reject stays red");
            assertNotNull(plain.lookup(".agent-permission-hint"), "the panel's hint stays");
        });
    }

    @Test
    void aLongCommandIsCutShortInTheRowAndShownWholeUnderIt() throws Exception {
        String longCommand = "mvn -q -Dtest=" + "A".repeat(100) + " test";
        assertEquals("git status", AgentPermissionCard.shortCommand("git status"));
        assertEquals(
                AgentPermissionCard.DOCK_COMMAND + 1,
                AgentPermissionCard.shortCommand(longCommand).length());
        assertEquals("cd build…", AgentPermissionCard.shortCommand("cd build\nmake"));
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard dock =
                    new AgentPermissionCard(run(longCommand), clock::get, l -> {}, a -> {}).forDock(null, null);
            assertTrue(dock.dockQuestionText().endsWith("…?")
                    || dock.dockQuestionText().contains("…"));
            assertTrue(
                    dock.lookupAll(".agent-tool-output").stream()
                            .anyMatch(n -> longCommand.equals(((javafx.scene.control.Label) n).getText())),
                    "the whole command is read under the row");
        });
    }

    /**
     * In a narrow column (the side pane open) the buttons go under the question; before, the row kept them beside it,
     * squeezed the question to a word a line, and the dock's scroll showed the question's first lines alone.
     */
    @Test
    void inANarrowColumnTheButtonsGoUnderTheQuestion() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AgentPermissionCard dock = new AgentPermissionCard(
                            run("./mvnw -q test -Dtest=AdeFilesPane*"), clock::get, l -> {}, a -> {})
                    .forDock("Ctrl+Alt+Y", null);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            javafx.scene.layout.VBox column = new javafx.scene.layout.VBox(dock);
            column.setMaxWidth(880);
            javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane(column);
            stage.setScene(new javafx.scene.Scene(root, 900, 200));
            stage.show();
            try {
                AgentPermissionCard.DockRow row = (AgentPermissionCard.DockRow) dock.lookup(".ade-dock-head");
                Button allow = dock.dockAllow();
                assertNotNull(allow);
                javafx.scene.Node question = dock.lookup(".ade-dock-question");
                root.applyCss();
                root.layout();
                assertTrue(row.oneRow(row.getWidth()), "wide: one row");
                assertTrue(sameRow(question, allow), "the buttons beside the question");

                column.setMaxWidth(420); // the column beside an open side pane
                root.applyCss();
                root.layout();
                assertFalse(row.oneRow(row.getWidth()), "narrow: two rows");
                assertTrue(
                        allow.localToScene(0, 0).getY()
                                >= question.localToScene(
                                                0, question.getLayoutBounds().getHeight())
                                        .getY(),
                        "the buttons under the question");
                assertTrue(
                        question.getLayoutBounds().getWidth() > AgentPermissionCard.DockRow.MIN_TEXT,
                        "the question keeps the column's width: " + question.getLayoutBounds());
                assertTrue(
                        dock.prefHeight(row.getWidth())
                                >= allow.getHeight()
                                        + question.getLayoutBounds().getHeight(),
                        "the card is as tall as both rows at its width");
            } finally {
                stage.close();
            }
        });
    }

    private static boolean sameRow(javafx.scene.Node a, javafx.scene.Node b) {
        double ay = a.localToScene(a.getLayoutBounds()).getCenterY();
        javafx.geometry.Bounds bb = b.localToScene(b.getLayoutBounds());
        return ay >= bb.getMinY() && ay <= bb.getMaxY();
    }
}
