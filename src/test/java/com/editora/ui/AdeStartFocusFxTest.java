package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Starting a session (ADE UI/UX review 2026-12-11): after Start with a first prompt the keyboard is in the composer,
 * with or without a worktree (V1: it stayed on the sidebar's New session button, so the next space opened the dialog
 * again and Enter started a second session); a session started while the sidebar's filter hid it is listed and
 * selected (V4); a first launch has the side pane closed until a session shows (V5).
 */
@Tag("fx")
class AdeStartFocusFxTest {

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

    /** A trusted project ({@code git}: a repository with one commit), and the ADE open on it. */
    private AdeSessions openAde(boolean gitProject) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        if (gitProject) {
            git(project, "init", "-q", "-b", "main");
            git(project, "config", "core.autocrlf", "false");
            git(project, "config", "user.email", "editora-test@example.invalid");
            git(project, "config", "user.name", "Editora Test");
            git(project, "config", "commit.gpgsign", "false");
            Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
            git(project, "add", "a.txt");
            git(project, "commit", "-q", "-m", "first");
        }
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private @Nullable Node focusOwner() {
        return fx.ade().stage().getScene().getFocusOwner();
    }

    /** Whether the keyboard is in the focused side's composer, in its prompt field. */
    private boolean inComposer(AdeSessions sessions) {
        Node owner = focusOwner();
        if (!(owner instanceof TextArea)) {
            return false;
        }
        for (Node n = owner; n != null; n = n.getParent()) {
            if (n == sessions.composer()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Puts the keyboard on the sidebar's New session button, as a click on it does, then starts a session in the
     * project with {@code prompt} ({@code worktree}: in a worktree of its own), as the dialog's Start does.
     */
    private void startFromTheButton(AdeSessions sessions, String prompt, boolean worktree) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Button add = FxTestSupport.field(sessions.list(), "add");
            add.requestFocus();
            assertEquals(add, focusOwner(), "the keyboard on New session, as after the click that opened the dialog");
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, worktree, "", ""));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
    }

    @Test
    void afterStartWithAFirstPromptTheKeyboardIsInTheComposer() throws Exception {
        AdeSessions sessions = openAde(false);
        startFromTheButton(sessions, "Trim the spaces #echo", false);
        FxTestSupport.runOnFx(() -> {
            assertNotNull(sessions.shownId(), "the session shows");
            assertTrue(inComposer(sessions), "the composer has the keyboard, not " + focusOwner());
        });
        awaitTurnEnded(sessions);
    }

    @Test
    void afterStartInAWorktreeTheKeyboardIsInTheComposerOnceItIsMade() throws Exception {
        AdeSessions sessions = openAde(true);
        startFromTheButton(sessions, "Trim the spaces #echo", true);
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the worktree made and the session shown");
        FxTestSupport.runOnFx(
                () -> assertTrue(inComposer(sessions), "the composer has the keyboard, not " + focusOwner()));
        awaitTurnEnded(sessions);
    }

    @Test
    void aSessionStartedWhileTheFilterHidItIsListedAndSelected() throws Exception {
        AdeSessions sessions = openAde(false);
        startFromTheButton(sessions, "Parse the totals #echo", false);
        String first = FxTestSupport.callOnFx(sessions::shownId);
        awaitTurnEnded(sessions);
        FxTestSupport.runOnFx(() -> {
            TextField filter = FxTestSupport.field(sessions.list(), "filter");
            filter.setText("parse");
        });
        startFromTheButton(sessions, "Trim the spaces #echo", false);
        FxTestSupport.runOnFx(() -> {
            String second = sessions.shownId();
            assertNotNull(second);
            assertTrue(!second.equals(first), "a second session shows");
            TextField filter = FxTestSupport.field(sessions.list(), "filter");
            assertEquals("", filter.getText(), "the filter that hid it is cleared");
            assertNotNull(sessions.list().selected(), "it is listed and selected");
            assertEquals(second, sessions.list().selected().id());
        });
        awaitTurnEnded(sessions);
    }

    /**
     * A first launch has the side pane closed, and since P7 of docs/ade-redesign-proposals-2026-12-12.md (decision D3)
     * the first session no longer opens it (the ADE UI/UX review's V5 did): the keyboard stays in the composer.
     */
    @Test
    void aFirstLaunchHasTheSidePaneClosedAndTheFirstSessionLeavesItClosed() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> assertNull(fx.ade().paneShown(), "nothing to show in it yet"));
        startFromTheButton(sessions, "Trim the spaces #echo", false);
        FxTestSupport.runOnFx(() -> {
            assertNull(fx.ade().paneShown(), "the first session leaves it closed (D3)");
            assertTrue(inComposer(sessions), "the keyboard stays in the composer: " + focusOwner());
        });
        awaitTurnEnded(sessions);
    }

    private void awaitTurnEnded(AdeSessions sessions) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    String id = sessions.shownId();
                    return id == null
                            || sessions.chat(id) == null
                            || !sessions.chat(id).transcript().busy();
                }),
                "the session's first turn ended");
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
