package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionRecord;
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
 * G16 and G17 in a real ADE window: the commands are registered with Session menu rows, grayed with the ACP reason
 * for an ACP agent; the window's side of the folders (the shown record, its update, the dialogs' seams, a live idle
 * agent released to take its folders) and of the Tools popover (the shown agent, Editora's line, an ACP agent's
 * "not reported").
 */
@Tag("fx")
class AdeSessionFoldersFxTest {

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
        AdeSessionFoldersHost.chooseForTest = null;
        AdeSessionFoldersHost.removeForTest = null;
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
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

    @Test
    void theWindowsSideOfFoldersAndTools() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            for (String id : List.of(AdeSessionFolders.ADD, AdeSessionFolders.REMOVE, AdeMcpServers.COMMAND)) {
                assertTrue(fx.ade().registry().get(id).isPresent(), id);
                assertTrue(sessions.allMenuCommands().contains(id), id + " has a Session menu row");
            }
            assertEquals(tr("ade.session.noneOpen"), sessions.unavailable(AdeSessionFolders.ADD));
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hi"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> {
                    AdeChat c = sessions.chat(id);
                    AgentSession s = c == null ? null : c.session;
                    return s != null && s.isLive() && !s.transcript().busy();
                }),
                "the turn ran and the agent is idle");

        FxTestSupport.runOnFx(() -> {
            // An ACP agent: grayed, saying ACP has no such option.
            String why = sessions.unavailable(AdeSessionFolders.ADD);
            assertEquals(AdeSessionFolders.whyNot(AcpAgentRegistry.AgentDef.CLAUDE), why);

            AdeSessionFoldersHost host = new AdeSessionFoldersHost(sessions);
            SessionRecord shown = host.shown();
            assertNotNull(shown);
            assertEquals(id, shown.id());
            assertFalse(host.inIde(id));
            Path lib = dir.resolve("lib");
            AdeSessionFoldersHost.chooseForTest = from -> lib;
            assertEquals(lib, host.chooseFolder(project));
            AdeSessionFoldersHost.removeForTest = List::getFirst;
            List<String> removed = new java.util.ArrayList<>();
            host.chooseRemoval(List.of("a", "b"), removed::add);
            assertEquals(List.of("a"), removed);
            AdeSessionFoldersHost.removeForTest = folders -> null;
            host.chooseRemoval(List.of("a"), removed::add);
            assertEquals(List.of("a"), removed, "cancelled: nothing removed");
            host.update(id, r -> r.withExtraFolders(List.of(lib.toString())));
            assertTrue(host.trust(project), "a trusted folder asks nothing");
        });
        // The catalog writes off the FX thread.
        String libPath = dir.resolve("lib").toString();
        Await.until(() -> onFx(() -> sessions.extraFolders(id).equals(List.of(libPath))), "kept in the record");

        FxTestSupport.runOnFx(() -> {
            AdeSessionFoldersHost host = new AdeSessionFoldersHost(sessions);

            assertFalse(host.restart(id), "an idle agent is released at once");
            AdeChat chat = sessions.chat(id);
            assertNotNull(chat);
            AgentSession agent = chat.session;
            assertNotNull(agent);
            assertFalse(agent.isLive(), "released: it resumes with --add-dir on the next prompt");
            host.say("said");

            AdeSessionFoldersHost.Tools tools = new AdeSessionFoldersHost.Tools(sessions);
            AdeMcpServers.Target target = tools.shown();
            assertNotNull(target);
            assertEquals(AcpAgentRegistry.AgentDef.CLAUDE, target.agent());
            assertFalse(target.live());
            assertFalse(tools.editoraLine(target).isEmpty());
            assertNotNull(tools.anchor(), "the session header");
            sessions.mcpServers.open(); // not running: says so, asks nothing
            tools.say("said");
        });
    }
}
