package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
import com.editora.mcp.McpServer;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The IDE switches in the ADE's palette, with no IDE window open (adl's answer to observation 3 of the 2026-12-11
 * re-check): Editora's tools (the MCP server, behind the IDE's security notice), Prefer Editora's tools, and the theme
 * commands, each under the IDE's own id; and the first-run card's line offering Editora's tools.
 */
@Tag("fx")
class AdeSwitchesFxTest {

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
        Dialogs.answerWith(null);
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
                WindowMcpSupport.stopUnowned(fx.shared.getSettings(), true);
            });
            fx.dispose();
        }
        Await.until(() -> MainController.mcpServer == null, "no MCP server outlives the test");
    }

    /** The ADE alone: an IDE window is made, opens the ADE, then closes. AI on unless {@code aiOff}; MCP off. */
    private AdeSessions adeAlone(boolean aiOff) throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            s.setAiEnabled(!aiOff);
            s.setAgentSupport(!aiOff);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setMcpSupport(false);
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = () -> {});
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        FxTestSupport.runOnFx(() -> {
            assertTrue(fx.windowManager.requestClose(fx.controller), "only the ADE now");
            assertTrue(fx.windowManager.liveControllers().isEmpty());
        });
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static String textOnFx(Callable<String> read) {
        try {
            return FxTestSupport.callOnFx(read);
        } catch (Exception e) {
            return "";
        }
    }

    private Settings settings() {
        return fx.shared.getSettings();
    }

    /** Answers the MCP security notice with Enable ({@code enable}) or Cancel, and records each one asked. */
    private List<Dialogs.Asked> answerNotice(boolean enable) {
        List<Dialogs.Asked> asked = new CopyOnWriteArrayList<>();
        Dialogs.answerWith(q -> {
            asked.add(q);
            return enable
                    ? q.answer(tr("confirm.action.enable"))
                    : q.answer(javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        });
        return asked;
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

    /** The chat's first {@code MCP[[…]]} answer: the MCP servers its agent was offered, as JSON text. */
    private static String offeredServers(AdeSessions sessions, String id) throws InterruptedException {
        Pattern answer = Pattern.compile("MCP\\[\\[(.*?)]](?!])");
        String[] found = {null};
        Await.until(
                () -> {
                    String text = textOnFx(() -> {
                        StringBuilder out = new StringBuilder();
                        for (TranscriptEvent e : sessions.chat(id).transcript().entries()) {
                            if (e instanceof TranscriptEvent.AgentText t) {
                                out.append(t.text());
                            }
                        }
                        return out.toString();
                    });
                    Matcher m = answer.matcher(text);
                    if (m.find()) {
                        found[0] = m.group(1);
                        return true;
                    }
                    return false;
                },
                "the agent says which MCP servers it was offered");
        return found[0];
    }

    /** Whether settings.json, as saved, has {@code key} on. */
    private boolean savedOn(String key) {
        try {
            return Files.readString(fx.shared.getSettingsFile()).matches("(?s).*\"" + key + "\"\\s*:\\s*true.*");
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static boolean serverRunning() {
        McpServer s = MainController.mcpServer;
        return s != null && s.isRunning();
    }

    @Test
    void theToolsSwitchFlipsTheChatsToolsWithNoNoticeAndNewChatsFollowIt() throws Exception {
        AdeSessions sessions = adeAlone(false);
        FxTestSupport.runOnFx(() -> assertTrue(
                fx.ade().registry().get(AdeSwitches.TOGGLE_TOOLS).isPresent(), "the IDE's id, in the ADE's palette"));
        List<Dialogs.Asked> asked = answerNotice(true);

        // On by default, MCP off: a new chat's agent is offered the editora server, which starts for the chats alone.
        String id = startChat(sessions, "#mcp");
        assertTrue(offeredServers(sessions, id).contains("\"editora\""), "a new chat gets Editora's tools");
        Await.until(AdeSwitchesFxTest::serverRunning, "the server runs for the ADE, MCP off (H1)");

        // Off: no notice, saved, said; with MCP off the server no window owns stops, and a new chat gets none.
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSwitches.TOGGLE_TOOLS);
            assertFalse(settings().isAgentEditoraTools());
            assertFalse(settings().isMcpSupport(), "the MCP setting for other programs is not touched");
            assertEquals(tr("ade.switch.tools.off"), fx.ade().echoText());
            assertNull(MainController.mcpServer, "the server stopped");
        });
        String off = startChat(sessions, "#mcp");
        assertFalse(offeredServers(sessions, off).contains("\"editora\""), "off: a new chat gets none");

        // On again: no notice either.
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSwitches.TOGGLE_TOOLS);
            assertTrue(settings().isAgentEditoraTools());
            assertEquals(tr("ade.switch.tools.on"), fx.ade().echoText());
        });
        assertTrue(asked.isEmpty(), "no security notice either way");
    }

    @Test
    void thePreferToolsSwitchFlipsTheSettingAndSaysWhenItApplies() throws Exception {
        adeAlone(false);
        FxTestSupport.runOnFx(() -> {
            assertTrue(settings().isAgentPreferEditoraTools(), "on by default");
            fx.ade().registry().run(AdeSwitches.TOGGLE_PREFER_TOOLS);
            assertFalse(settings().isAgentPreferEditoraTools());
            assertEquals(tr("ade.switch.prefer.off"), fx.ade().echoText());
            fx.ade().registry().run(AdeSwitches.TOGGLE_PREFER_TOOLS);
            assertTrue(settings().isAgentPreferEditoraTools());
            assertEquals(tr("ade.switch.prefer.on"), fx.ade().echoText());
        });
        Await.until(() -> savedOn("agentPreferEditoraTools"), "saved in settings.json");
    }

    @Test
    void theThemeCommandsSetTheAppAndEditorThemesFromTheAde() throws Exception {
        AdeSessions sessions = adeAlone(false);
        String app = FxTestSupport.callOnFx(() -> {
            String now = settings().getTheme();
            String other = Themes.names().stream()
                    .filter(n -> !n.equals(now))
                    .findFirst()
                    .orElseThrow();
            sessions.switches.pickTheme = names -> {
                assertEquals(Themes.names(), names, "the app themes are offered");
                return other;
            };
            fx.ade().registry().run(AdeSwitches.SET_APP_THEME);
            assertEquals(other, settings().getTheme());
            assertEquals(EditorThemes.defaultFor(other), settings().getEditorTheme(), "its editor theme with it");
            assertFalse(settings().isEditorThemeUserSet());
            assertEquals(tr("status.appTheme", Themes.label(other)), fx.ade().echoText());
            return other;
        });
        FxTestSupport.runOnFx(() -> {
            String editor = EditorThemes.names().stream()
                    .filter(n -> !n.equals(EditorThemes.defaultFor(app)))
                    .findFirst()
                    .orElseThrow();
            sessions.switches.pickTheme = names -> editor;
            fx.ade().registry().run(AdeSwitches.SET_EDITOR_THEME);
            assertEquals(editor, settings().getEditorTheme());
            assertTrue(settings().isEditorThemeUserSet());
            assertEquals(app, settings().getTheme(), "the app theme stays");
            assertEquals(
                    tr("status.editorTheme", Themes.label(editor)), fx.ade().echoText());

            sessions.switches.pickTheme = names -> null; // Escape on the picker
            fx.ade().registry().run(AdeSwitches.SET_EDITOR_THEME);
            assertEquals(editor, settings().getEditorTheme(), "nothing picked: nothing changes");

            fx.ade().registry().run(AdeSwitches.RELOAD_USER_THEMES);
        });
        Await.until(
                () -> onFx(() -> tr("status.userThemesReloaded").equals(fx.ade().echoText())),
                "the user themes were read again");
        assertNotEquals("", app);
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

    @Test
    void theFirstRunCardOffersEditorasToolsTickedAndAsksNoNotice() throws Exception {
        AdeSessions sessions = adeAlone(true);
        List<Dialogs.Asked> asked = answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            CheckBox tools = (CheckBox) find(sessions.center(), "ade-ai-tools");
            assertNotNull(tools, "the card's line about Editora's tools");
            assertTrue(tools.isVisible());
            assertTrue(tools.isSelected(), "ticked: the sessions get Editora's tools by default (H1), an opt-out");
            assertEquals(tr("ade.ai.tools"), tools.getText());
            assertEquals(tr("ade.ai.tools.help"), tools.getAccessibleHelp());
            ((Button) find(sessions.center(), "ade-ai-turn-on")).fire();
            assertTrue(settings().isAiEnabled());
            assertTrue(asked.isEmpty(), "no security notice: the server is open to the ADE's sessions alone");
            assertFalse(settings().isMcpSupport(), "the MCP setting for other programs is left as it was");
            assertTrue(settings().isAgentEditoraTools());
            assertEquals(tr("ade.ai.turnedOnWithTools"), fx.ade().echoText());
        });
    }

    @Test
    void theFirstRunCardUntickedTurnsOnAiAndOptsOutOfTheTools() throws Exception {
        AdeSessions sessions = adeAlone(true);
        List<Dialogs.Asked> asked = answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            ((CheckBox) find(sessions.center(), "ade-ai-tools")).setSelected(false);
            ((Button) find(sessions.center(), "ade-ai-turn-on")).fire();
            assertTrue(settings().isAiEnabled());
            assertTrue(asked.isEmpty());
            assertFalse(settings().isAgentEditoraTools(), "unticked: saved as an opt-out");
            assertFalse(settings().isMcpSupport());
            assertEquals(tr("ade.ai.turnedOn"), fx.ade().echoText());
        });
    }

    @Test
    void theFirstRunCardShowsTheLineTickedAsTheSettingIs() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Settings s = new Settings();
            s.setAgentEditoraTools(false); // an earlier opt-out
            s.setMcpSupport(true); // on for other programs: the line is still about the sessions
            List<Boolean> saved = new java.util.ArrayList<>();
            AdeFirstRun ai = new AdeFirstRun(
                    () -> s,
                    () -> {
                        s.setAiEnabled(true);
                        s.setAgentSupport(true);
                    },
                    saved::add);
            boolean[] told = {true};
            javafx.scene.layout.Region card = ai.card(true, tools -> told[0] = tools);
            CheckBox tools = (CheckBox) find(card, "ade-ai-tools");
            assertTrue(tools.isVisible());
            assertFalse(tools.isSelected(), "an earlier opt-out shows unticked");
            ((Button) find(card, "ade-ai-turn-on")).fire();
            assertTrue(saved.isEmpty(), "left as it was: nothing saved");
            assertFalse(told[0]);
            // The New session dialog's card has no line: the setting is told as it is, and never changed.
            Settings t = new Settings();
            List<Boolean> savedT = new java.util.ArrayList<>();
            AdeFirstRun ai2 = new AdeFirstRun(
                    () -> t,
                    () -> {
                        t.setAiEnabled(true);
                        t.setAgentSupport(true);
                    },
                    savedT::add);
            boolean[] told2 = {false};
            javafx.scene.layout.Region card2 = ai2.card(false, on -> told2[0] = on);
            assertFalse(find(card2, "ade-ai-tools").isVisible());
            ((Button) find(card2, "ade-ai-turn-on")).fire();
            assertTrue(savedT.isEmpty());
            assertTrue(told2[0], "on by default");
        });
    }
}
