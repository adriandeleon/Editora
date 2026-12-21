package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.FakeAcpAgent;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's "open in the IDE" (a chat's file link, an agent's location, a side pane's or the PR pane's Open in IDE):
 * the file opens in the IDE window on its project, also when that window is not open yet and is built for it, with the
 * caret on the line asked for. It went to the IDE window used last while the project's window was still being built,
 * and the callers' 1-based line went to {@link MainController#openAndNavigate}, which counts from 0: one line too low.
 */
@Tag("fx")
class AdeOpenInIdeFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Path file;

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

    /**
     * The ADE on {@code project}, which your Projects list has, with no IDE window on it: the fixture's window (no
     * project) is the IDE window used last.
     */
    private AdeSessions openAde() throws Exception {
        return openAde(false);
    }

    /**
     * As {@link #openAde()}; {@code offFxThread}: a window opened later has its session read off the FX thread, as the
     * app does, so it is on screen only some time after it is asked for.
     */
    private AdeSessions openAde(boolean offFxThread) throws Exception {
        project =
                Files.createDirectories(dir.resolve("project")).toAbsolutePath().normalize();
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= 20; i++) {
            text.append("line ").append(i).append('\n');
        }
        file = Files.writeString(project.resolve("notes.txt"), text);
        java.util.function.Consumer<com.editora.config.SharedConfig> prepare = shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setProjectSupport(true);
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        };
        fx = offFxThread
                ? FxWindowFixture.createWithFileWorkOffThread(dir.resolve("config"), prepare)
                : FxWindowFixture.create(dir.resolve("config"), prepare);
        FxTestSupport.runOnFx(() -> {
            fx.shared.projects().createOrGet("project", project);
            fx.windowManager.windowFocused(fx.controller); // the IDE window used last
            fx.windowManager.openAde(project);
        });
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        FxTestSupport.runOnFx(() -> {
            if (fx.windowManager.ideControllerOn(project) != null) {
                throw new AssertionError("no IDE window is open on the project yet");
            }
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

    /** The 0-based caret line of {@code file} in the IDE window on the project, or -1 when it does not show it. */
    private int caretLineInProjectWindow() {
        try {
            return FxTestSupport.callOnFx(() -> {
                MainController c = fx.windowManager.ideControllerOn(project);
                EditorBuffer b = c == null ? null : c.activeBuffer();
                @Nullable Path shown = b == null ? null : b.getPath();
                return shown != null && Files.isSameFile(shown, file)
                        ? b.getArea().getCurrentParagraph()
                        : -1;
            });
        } catch (Exception e) {
            return -1;
        }
    }

    private void awaitCaretLine(int zeroBased, String what) throws InterruptedException {
        try {
            Await.until(() -> caretLineInProjectWindow() == zeroBased, what);
        } catch (AssertionError e) {
            throw new AssertionError(
                    what + ": the project's IDE window shows the file with the caret on 0-based line " + zeroBased
                            + ", saw " + caretLineInProjectWindow(),
                    e);
        }
    }

    /**
     * A chat's file link at line 5, with no IDE window on the file's project: the window is built for it and shows the
     * file on line 5, not the IDE window used last.
     */
    @Test
    void aChatLinkOpensTheFileInItsProjectsNewWindowOnItsLine() throws Exception {
        AdeSessions sessions = openAde(true);
        FxTestSupport.runOnFx(() -> sessions.chatOwner().openInIde(file, 5));
        awaitCaretLine(4, "a chat's link to line 5");
        FxTestSupport.runOnFx(() -> {
            assertNotSame(fx.controller, fx.windowManager.ideControllerOn(project), "the project's own window");
            assertTrue(fx.controller.buffersAtOrUnderLocal(file).isEmpty(), "the IDE window used last did not take it");
        });
    }

    /**
     * A side pane's Open in IDE and the PR pane's, at a 1-based line, with no window on the folder yet: the caret is
     * on that line; an agent's location, which the chat hands on 0-based, lands on its line too, the first line
     * included.
     */
    @Test
    void thePanesAndAnAgentsLocationOpenTheFileOnTheirLine() throws Exception {
        AdeSessions sessions = openAde();
        AdePaneHost panes = FxTestSupport.callOnFx(() -> sessions.sidePanes().host());
        FxTestSupport.runOnFx(() -> panes.openInIde(project, file, 3));
        awaitCaretLine(2, "a side pane's Open in IDE at line 3");

        AdePrServices pr = new AdePrServices(fx.windowManager, fx.shared::getSettings);
        FxTestSupport.runOnFx(() -> pr.openInIde(project, file, 7));
        awaitCaretLine(6, "the PR pane's Open in IDE at line 7");

        FxTestSupport.runOnFx(() -> panes.openInIde(project, file, 0));
        awaitCaretLine(0, "no line: the top");

        AgentCoordinator.Ops ops = FxTestSupport.callOnFx(() -> new AdeChatPlace(sessions.chatOwner(), project).ops());
        FxTestSupport.runOnFx(() -> ops.openPathAt(file, 9));
        awaitCaretLine(9, "an agent's location on 0-based line 9");
        FxTestSupport.runOnFx(() -> ops.openPathAt(file, 0));
        awaitCaretLine(0, "an agent's location on the first line");
    }
}
