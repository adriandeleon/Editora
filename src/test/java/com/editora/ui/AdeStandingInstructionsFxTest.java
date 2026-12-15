package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.agent.StandingInstructions;
import com.editora.config.Settings;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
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
 * Standing instructions in the ADE (docs/ade-harness-wants.md, H2): the user's {@code agent.md} and the project's
 * {@code .editora/agent.md} reach every session's agent, with its session when the agent takes them there, else ahead
 * of its first prompt alone; and the palette's Edit Standing Instructions makes the user's file from the template.
 */
@Tag("fx")
class AdeStandingInstructionsFxTest {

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
                WindowMcpSupport.stopUnowned(fx.shared.getSettings(), true);
            });
            fx.dispose();
        }
        Await.until(() -> MainController.mcpServer == null, "no MCP server outlives the test");
    }

    /** An agent with no place for them in its session gets them once, ahead of its first prompt. */
    @Test
    void anAgentThatTakesNoneWithItsSessionGetsThemBeforeItsFirstPromptOnly() throws Exception {
        AdeSessions sessions = ade("ok");
        String id = startChat(sessions, "first #rules");
        String first = answer(sessions, id, 1);
        assertTrue(first.contains("RULES[[]]"), "nothing with the session: " + first);
        assertTrue(first.contains("<standing_instructions>⏎"), first);
        assertTrue(first.contains("Run the tests first."), first);
        assertTrue(first.contains("Use the worktree script."), "the project's file too: " + first);
        assertFalse(first.contains("template's note"), "HTML comments are not sent: " + first);
        assertTrue(first.indexOf("</standing_instructions>") < first.indexOf("first #rules"), first);

        FxTestSupport.runOnFx(() -> sessions.send("second #rules"));
        String second = answer(sessions, id, 2);
        assertFalse(second.contains("standing_instructions"), "sent once: " + second);
    }

    /** An agent that takes them with its session (as the Claude Code CLI does) gets them there, not in a prompt. */
    @Test
    void anAgentThatTakesThemGetsThemWithItsSession() throws Exception {
        AdeSessions sessions = ade("rules");
        String id = startChat(sessions, "first #rules");
        String first = answer(sessions, id, 1);
        assertTrue(first.contains("RULES[[") && first.contains("Run the tests first."), first);
        assertFalse(first.contains("standing_instructions"), "not in the prompt: " + first);
    }

    /** The palette command makes the user's file from the template once, and keeps what is written in it. */
    @Test
    void editStandingInstructionsMakesTheFileFromTheTemplateOnce() throws Exception {
        Path file = dir.resolve("config").resolve(StandingInstructions.FILE);
        Files.createDirectories(file.getParent());
        WindowManager.createIfMissing(file, tr("ade.instructions.template"));
        String made = Files.readString(file);
        assertTrue(made.startsWith("<!--"), made);
        assertEquals(null, StandingInstructions.read(file.getParent(), null, false), "the template alone says nothing");
        Files.writeString(file, "Mine.");
        WindowManager.createIfMissing(file, tr("ade.instructions.template"));
        assertEquals("Mine.", Files.readString(file), "an existing file is kept");
        assertTrue(AdeSwitches.IDS.contains(AdeSwitches.EDIT_INSTRUCTIONS));
    }

    private AdeSessions ade(String scenario) throws Exception {
        project = Files.createDirectories(dir.resolve("project")).toRealPath();
        Path config = Files.createDirectories(dir.resolve("config"));
        Files.writeString(
                config.resolve(StandingInstructions.FILE), "<!-- the template's note -->\nRun the tests first.\n");
        Files.createDirectories(project.resolve(".editora"));
        Files.writeString(project.resolve(StandingInstructions.PROJECT_FILE), "Use the worktree script.\n");
        fx = FxWindowFixture.create(config, shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(true);
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine(scenario));
            s.setMcpSupport(false);
            s.setAgentEditoraTools(false);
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
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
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

    /** The agent's {@code n}th {@code RULES[[…]] PROMPT[[…]]} answer in chat {@code id}. */
    private static String answer(AdeSessions sessions, String id, int n) throws InterruptedException {
        Pattern p = Pattern.compile("RULES\\[\\[.*?]] PROMPT\\[\\[.*?]]");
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
                    Matcher m = p.matcher(text);
                    int seen = 0;
                    while (m.find()) {
                        if (++seen == n) {
                            found[0] = m.group();
                            return true;
                        }
                    }
                    return false;
                },
                "the agent's answer " + n);
        return found[0];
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
}
