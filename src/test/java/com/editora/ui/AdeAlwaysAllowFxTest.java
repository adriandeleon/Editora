package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.agent.PermissionScopes;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An "Always allow in this project" answered in the ADE is saved to {@code settings.json} (ADE review round 2, P7).
 * The ADE's chat place had an empty {@code save()}: the rule lived in memory only, and with only the ADE open nothing
 * else saved the settings, so it was gone after a restart.
 */
@Tag("fx")
class AdeAlwaysAllowFxTest {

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
                AdeController ade = fx.windowManager.ade();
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

    @Test
    void anAlwaysAnswerInTheAdeIsWrittenToTheSettingsFile() throws Exception {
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
                    AdeController ade = fx.windowManager.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        AdeSessions sessions = FxTestSupport.callOnFx(
                () -> (AdeSessions) fx.windowManager.ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Check it #runask"));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && sessions.chat(id).transcript().pendingPermissions() > 0),
                "the agent asks to run git status");

        // "Always allow in this project", pressed until the card's grace period (on the real clock) is over.
        Await.until(
                () -> onFx(() -> {
                    TranscriptModel transcript = sessions.chat(id).transcript();
                    AdeTranscript view = sessions.view();
                    if (transcript.pendingPermissions() > 0 && view != null) {
                        view.answerPermission(PermissionScopes.ALWAYS_KIND);
                    }
                    return transcript.pendingPermissions() == 0;
                }),
                "the request answered Always");
        String kept = FxTestSupport.callOnFx(
                () -> fx.shared.getSettings().getAgentAllowRules().toString());
        assertTrue(kept.contains("git status"), "kept in memory: " + kept);

        // On disk too, with nothing else in the app having saved the settings.
        assertTrue(fx.shared.flushWrites(), "the settings writes finished");
        String written = Files.readString(fx.configDir.resolve("settings.json"));
        assertTrue(written.contains("git status"), "the rule is in settings.json:\n" + written);
    }
}
