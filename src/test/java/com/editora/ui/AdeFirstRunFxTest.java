package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
import com.editora.session.SessionCatalog;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's first run (ADE review 2026-12-10, U1, U11 and U12): with AI off, the default, the empty state and New
 * session show a Turn on AI card and Start makes no chat that cannot run; Turn on AI turns AI and the AI Agent on in
 * place; the empty state lists the agents found here; and the window's title and Show IDE window follow the chat shown,
 * not the project the window was opened on.
 */
@Tag("fx")
class AdeFirstRunFxTest {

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

    /** A fresh config: AI and the AI Agent off unless {@code aiOn}. */
    private void start(boolean aiOn) throws Exception {
        project = Files.createDirectories(dir.resolve("calc"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            s.setAiEnabled(aiOn);
            s.setAgentSupport(aiOn);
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static @Nullable Node find(Node root, String styleClass) {
        if (root.getStyleClass().contains(styleClass)) {
            return root;
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Node hit = find(child, styleClass);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static int chats(AdeSessions sessions) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.list().size();
    }

    /**
     * C30 (ADE UI/UX review 2026-12-11): only the first step still needed is the main button, no agent found says how
     * to install one with a link to the guide, and the column scrolls on a short window.
     */
    @Test
    void theMainButtonIsTheFirstStepStillNeededAndNoAgentSaysHowToInstallOne() throws Exception {
        List<String> opened = new java.util.ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            Region aiCard = new Region();
            javafx.scene.layout.VBox withAiOff =
                    AdeEmptyStates.empty(null, () -> {}, null, aiCard, new AdeFirstRun.AgentsLine(opened::add));
            javafx.scene.layout.VBox column = AdeEmptyStates.column(withAiOff);
            assertNotNull(column, "the column is in a scroll pane");
            Button add = (Button) find(column, "ade-new-session");
            assertNotNull(add);
            assertFalse(add.getStyleClass().contains("accent"), "AI off: Turn on AI is the step, not New session");

            AdeFirstRun.AgentsLine agents = new AdeFirstRun.AgentsLine(opened::add);
            javafx.scene.layout.VBox aiOn = AdeEmptyStates.empty(null, () -> {}, null, null, agents);
            Button add2 =
                    (Button) find(java.util.Objects.requireNonNull(AdeEmptyStates.column(aiOn)), "ade-new-session");
            assertNotNull(add2);
            assertTrue(add2.getStyleClass().contains("accent"), "AI on, agents not yet looked for: New session");
            agents.show(List.of());
            assertTrue(agents.noneFound());
            assertFalse(add2.getStyleClass().contains("accent"), "no agent: installing one is the step");
            assertTrue(agents.installHint().isVisible());
            javafx.scene.control.Hyperlink guide =
                    (javafx.scene.control.Hyperlink) find(agents.installHint(), "ade-agents-guide");
            assertNotNull(guide);
            guide.fire();
            assertEquals(List.of(AdeFirstRun.agentGuideUrl()), opened);
            agents.show(List.of("Claude Code"));
            assertTrue(add2.getStyleClass().contains("accent"), "an agent found: New session again");
            assertFalse(agents.installHint().isVisible());
            assertEquals(tr("ade.agents.found", "Claude Code"), agents.line().getText());
        });
    }

    @Test
    void withAiOffTheEmptyStateOffersTurnOnAiAndStartMakesNoChat() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            assertFalse(sessions.firstRun.isOn());
            Node card = find(sessions.center(), "ade-ai-card");
            assertNotNull(card, "the empty state says AI is off, with Turn on AI");
            assertNotNull(find(card, "ade-ai-turn-on"));
            // Start, as the New session dialog's Start would run it (the dialog keeps its Start disabled too).
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hello"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            assertEquals(0, chats(sessions), "no chat that cannot run");
            assertNull(sessions.shownId());
            assertEquals(tr("ade.ai.off.echo"), fx.ade().echoText());
            assertEquals(tr("ade.ai.turnOn"), fx.ade().echoActionText());
        });
    }

    @Test
    void turnOnAiTurnsOnAiAndTheAgentSavesThemAndTheCardGoes() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            Button turnOn = (Button) find(sessions.center(), "ade-ai-turn-on");
            assertNotNull(turnOn);
            turnOn.fire();
            Settings s = fx.shared.getSettings();
            assertTrue(s.isAiEnabled(), "AI on");
            assertTrue(s.isAgentSupport(), "the AI Agent on");
            assertTrue(sessions.firstRun.isOn());
            assertNull(find(sessions.center(), "ade-ai-card"), "the empty state is shown again without the card");
            assertEquals(tr("ade.ai.turnedOn"), fx.ade().echoText());
        });
        // Saved as the IDE's switches save them: a new read of settings.json has both on.
        Await.until(
                () -> {
                    try {
                        String json = Files.readString(fx.shared.getSettingsFile());
                        return json.contains("\"aiEnabled\" : true") || json.contains("\"aiEnabled\":true");
                    } catch (java.io.IOException e) {
                        return false;
                    }
                },
                "AI saved on in settings.json");
        // Now Start makes the chat.
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hello #echo"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            assertEquals(1, chats(sessions));
        });
    }

    @Test
    void theEchoAreasTurnOnAiTurnsItOnWhenAPromptCannotGo() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hello"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            fx.ade().fireEchoAction();
            assertTrue(fx.shared.getSettings().isAiEnabled());
            assertTrue(fx.shared.getSettings().isAgentSupport());
            assertTrue(sessions.firstRun.isOn());
        });
    }

    @Test
    void aiTurnedOnInAnIdeWindowTakesTheCardAway() throws Exception {
        start(false);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            assertNotNull(find(sessions.center(), "ade-ai-card"));
            fx.shared.getSettings().setAiEnabled(true);
            fx.shared.getSettings().setAgentSupport(true);
            fx.windowManager.broadcastSettingsApplied();
            assertTrue(sessions.firstRun.isOn());
            assertNull(find(sessions.center(), "ade-ai-card"));
        });
    }

    @Test
    void theNewSessionDialogShowsTheCardAndItsStartWaitsForAi() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Settings settings = new Settings();
            int[] turnedOn = {0};
            AdeFirstRun ai = new AdeFirstRun(
                    () -> settings,
                    () -> {
                        turnedOn[0]++;
                        settings.setAiEnabled(true);
                        settings.setAgentSupport(true);
                    },
                    () -> false);
            Label fields = new Label("fields");
            Parent content = (Parent) AdeNewSessionDialog.withAiCard(fields, ai);
            Node card = find(content, "ade-ai-card");
            assertNotNull(card, "AI off: the card over the fields");
            assertFalse(ai.onProperty().get(), "Start is bound to this: disabled");
            ((Button) find(card, "ade-ai-turn-on")).fire();
            assertEquals(1, turnedOn[0]);
            assertTrue(ai.onProperty().get(), "Start comes on");
            assertNull(find(content, "ade-ai-card"), "the card goes once AI is on");
            assertTrue(content.getChildrenUnmodifiable().contains(fields));
        });
    }

    @Test
    void theNewSessionWindowFitsTheFieldsOnceTheCardGoes() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Settings settings = new Settings();
            AdeFirstRun ai = new AdeFirstRun(
                    () -> settings,
                    () -> {
                        settings.setAiEnabled(true);
                        settings.setAgentSupport(true);
                    },
                    () -> false);
            Label fields = new Label("fields");
            Parent content = (Parent) AdeNewSessionDialog.withAiCard(fields, ai);
            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(content));
                stage.show();
                double withCard = stage.getHeight();
                ((Button) find(content, "ade-ai-turn-on")).fire();
                assertTrue(
                        stage.getHeight() < withCard,
                        "no empty band where the card was: " + stage.getHeight() + " vs " + withCard);
            } finally {
                stage.close();
            }
            // AI on now: a new dialog has no card at all.
            assertNull(find(AdeNewSessionDialog.withAiCard(new Label("x"), ai), "ade-ai-card"));
        });
    }

    @Test
    void theEmptyStateListsTheAgentsFoundOnThisComputer() throws Exception {
        assertEquals(
                List.of(AcpAgentRegistry.AgentDef.CLAUDE.displayName(), AcpAgentRegistry.AgentDef.CODEX.displayName()),
                AdeFirstRun.find(
                        List.of(
                                AcpAgentRegistry.AgentDef.CLAUDE,
                                AcpAgentRegistry.AgentDef.GEMINI,
                                AcpAgentRegistry.AgentDef.CODEX,
                                AcpAgentRegistry.AgentDef.EDITORA),
                        a -> a != AcpAgentRegistry.AgentDef.GEMINI),
                "found agents by name; Editora's own agent is left out");
        assertEquals(tr("ade.agents.noneFound"), AdeFirstRun.agentsText(List.of()));
        assertEquals(tr("ade.agents.found", "A, B"), AdeFirstRun.agentsText(List.of("A", "B")));
        start(true);
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(() -> onFx(() -> fx.ade() != null && fx.ade().isBuilt()), "the ADE built");
        Await.until(
                () -> onFx(() -> {
                    AdeSessions s = (AdeSessions) fx.ade().content();
                    Label line = (Label) find(s.center(), "ade-agents-found");
                    return line != null && !line.getText().isEmpty() && s.firstRun.found() != null;
                }),
                "the empty state lists the agents found, once they are looked for");
        FxTestSupport.runOnFx(() -> {
            AdeSessions s = (AdeSessions) fx.ade().content();
            Label line = (Label) find(s.center(), "ade-agents-found");
            assertEquals(AdeFirstRun.agentsText(s.firstRun.found()), line.getText());
        });
    }

    @Test
    void theTitleAndShowIdeWindowFollowTheChatShownNotTheLaunchProject() throws Exception {
        start(true);
        Path other = Files.createDirectories(dir.resolve("other"));
        FxTestSupport.runOnFx(() -> fx.shared.getTrustStore().trust(other));
        AdeSessions sessions = openAde();
        AdeController ade = FxTestSupport.callOnFx(() -> fx.ade());
        FxTestSupport.runOnFx(() -> {
            assertEquals(project, ade.ideFolder(), "no chat: the window's project");
            assertTrue(ade.stage().getTitle().contains("calc"), ade.stage().getTitle());
            // A chat in another folder: the title names it and its folder, and Show IDE window goes there.
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(other, AcpAgentRegistry.AgentDef.CLAUDE, "hello"));
            ade.registry().run(AdeSessions.NEW_SESSION);
            assertEquals(
                    tr("ade.windowTitle.chat", "hello", "other"), ade.stage().getTitle());
            assertEquals(other, ade.ideFolder());
            assertEquals(other, ade.ideProject());
            // A chat with no project: "hello — No project" (the window was opened on calc).
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(null, AcpAgentRegistry.AgentDef.CLAUDE, "scratch"));
            ade.registry().run(AdeSessions.NEW_SESSION);
            assertEquals(
                    tr("ade.windowTitle.chat", "scratch", tr("ade.sessions.noProject")),
                    ade.stage().getTitle());
            assertEquals(project, ade.ideFolder(), "a chat with no folder: the window's project");
        });
    }

    @Test
    void aWorktreeChatsPlaceIsItsWorktreeAndItsProjectIsOneRowAway() {
        var r = com.editora.session.SessionRecord.create("claude", "/src/calc", "fix", 1L)
                .withWorktree("/src/calc-agent-fix", "agent/fix", "main");
        assertEquals(Path.of("/src/calc"), AdeSessions.projectOf(r));
        assertEquals(Path.of("/src/calc-agent-fix"), AdeChat.folderOf(r));
        assertNull(AdeSessions.projectOf(com.editora.session.SessionRecord.create("claude", "", "x", 1L)));
        assertEquals(tr("ade.windowTitle"), AdeController.windowTitle("", null));
        assertEquals(tr("ade.windowTitle.project", "calc"), AdeController.windowTitle("", "calc"));
        assertEquals(tr("ade.windowTitle.chat", "fix", "calc"), AdeController.windowTitle("fix", "calc"));
    }

    @Test
    void theEmptyStateWithAiOnHasNoCard() throws Exception {
        start(true);
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            Region center = sessions.center();
            assertNull(find(center, "ade-ai-card"));
            assertNotNull(find(center, "ade-agents-found"));
        });
    }
}
