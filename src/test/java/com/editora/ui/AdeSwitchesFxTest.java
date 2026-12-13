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
import static org.junit.jupiter.api.Assertions.assertSame;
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
    void theToolsSwitchAsksTheNoticeOverTheAdeAndNewChatsGetTheTools() throws Exception {
        AdeSessions sessions = adeAlone(false);
        FxTestSupport.runOnFx(() -> assertTrue(
                fx.ade().registry().get(AdeSwitches.TOGGLE_TOOLS).isPresent(), "the IDE's id, in the ADE's palette"));

        // Cancel on the security notice: nothing changes, nothing is said.
        List<Dialogs.Asked> declined = answerNotice(false);
        FxTestSupport.runOnFx(() -> {
            String before = fx.ade().echoText();
            fx.ade().registry().run(AdeSwitches.TOGGLE_TOOLS);
            assertEquals(1, declined.size(), "the IDE's security notice was asked");
            assertEquals(tr("dialog.mcp.enableTitle"), declined.getFirst().title());
            assertSame(fx.ade().stage(), declined.getFirst().dialog().getOwner(), "over the ADE window");
            assertFalse(settings().isMcpSupport(), "declined: still off");
            assertEquals(before, fx.ade().echoText());
        });

        // Enable: on, saved, said; a new chat's agent is offered the editora server, which starts for it.
        answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSwitches.TOGGLE_TOOLS);
            assertTrue(settings().isMcpSupport());
            assertEquals(tr("ade.switch.tools.on"), fx.ade().echoText());
        });
        Await.until(() -> savedOn("mcpSupport"), "saved in settings.json");
        String id = startChat(sessions, "#mcp");
        assertTrue(offeredServers(sessions, id).contains("\"editora\""), "a new chat gets Editora's tools");
        Await.until(AdeSwitchesFxTest::serverRunning, "the server runs for the ADE");

        // Off: no notice, said, and the server no window owns stops, so running chats lose the tools too.
        List<Dialogs.Asked> none = answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSwitches.TOGGLE_TOOLS);
            assertTrue(none.isEmpty(), "turning off asks nothing");
            assertFalse(settings().isMcpSupport());
            assertEquals(tr("ade.switch.tools.off"), fx.ade().echoText());
            assertNull(MainController.mcpServer, "the server stopped");
        });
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
    void theFirstRunCardOffersEditorasToolsUntickedAndAsksTheNoticeWhenTicked() throws Exception {
        AdeSessions sessions = adeAlone(true);
        List<Dialogs.Asked> asked = answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            CheckBox tools = (CheckBox) find(sessions.center(), "ade-ai-tools");
            assertNotNull(tools, "the card's line offering Editora's tools");
            assertTrue(tools.isVisible());
            assertFalse(tools.isSelected(), "unticked: the server is off by default, behind its notice");
            assertEquals(tr("ade.ai.tools"), tools.getText());
            assertEquals(tr("ade.ai.tools.help"), tools.getAccessibleHelp());
            tools.setSelected(true);
            ((Button) find(sessions.center(), "ade-ai-turn-on")).fire();
            assertTrue(settings().isAiEnabled());
            assertEquals(1, asked.size(), "ticked: the security notice is asked");
            assertSame(fx.ade().stage(), asked.getFirst().dialog().getOwner());
            assertTrue(settings().isMcpSupport());
            assertEquals(tr("ade.ai.turnedOnWithTools"), fx.ade().echoText());
        });
    }

    @Test
    void theFirstRunCardLeftUntickedTurnsOnAiOnlyAndAsksNothing() throws Exception {
        AdeSessions sessions = adeAlone(true);
        List<Dialogs.Asked> asked = answerNotice(true);
        FxTestSupport.runOnFx(() -> {
            ((Button) find(sessions.center(), "ade-ai-turn-on")).fire();
            assertTrue(settings().isAiEnabled());
            assertTrue(asked.isEmpty());
            assertFalse(settings().isMcpSupport(), "Editora's tools stay off");
            assertEquals(tr("ade.ai.turnedOn"), fx.ade().echoText());
        });
    }

    @Test
    void theFirstRunCardDeclinedNoticeLeavesAiOnAndTheToolsOff() throws Exception {
        AdeSessions sessions = adeAlone(true);
        List<Dialogs.Asked> asked = answerNotice(false);
        FxTestSupport.runOnFx(() -> {
            ((CheckBox) find(sessions.center(), "ade-ai-tools")).setSelected(true);
            ((Button) find(sessions.center(), "ade-ai-turn-on")).fire();
            assertEquals(1, asked.size());
            assertTrue(settings().isAiEnabled(), "AI on all the same");
            assertFalse(settings().isMcpSupport(), "No to the notice: the tools stay off");
            assertEquals(tr("ade.ai.turnedOn"), fx.ade().echoText());
        });
    }
}
