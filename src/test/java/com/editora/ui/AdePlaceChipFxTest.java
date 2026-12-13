package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.control.MenuItem;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a new session runs, chosen in its composer (ADE vs Claude Code Desktop, G18; docs/ade-worktrees.md, "Where a
 * new session runs, in the composer"): a session started with no first prompt in a Git project shows the place chip,
 * as the New session dialog left it, with the project's branches, the one checked out first; a pick is kept; the first
 * prompt makes the worktree, named from it, moves the session there and sends the prompt; Project folder sends in
 * place; a worktree the dialog named is made at Start, with no chip; a worktree that cannot be made gives the prompt and the chip back, with Start without a worktree; the chip is
 * gone after the first prompt and absent outside Git; a session left before its first prompt and opened again gets the
 * project's remembered choice, and does not count for that memory itself; Session: Where the Session Runs… opens the
 * chip, and after the first prompt says Hand Off moves it.
 */
@Tag("fx")
class AdePlaceChipFxTest {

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
        Confirm.answerWith(null);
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

    /** A trusted Git project on {@code main} with a {@code develop} branch, and the ADE open on it. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(project, "add", "a.txt");
        git(project, "commit", "-q", "-m", "first");
        git(project, "branch", "develop");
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

    /** Starts a session in {@code folder} with no first prompt, the dialog's worktree row as given; returns its id. */
    private String startBlank(AdeSessions sessions, Path folder, boolean worktree, String name, String base)
            throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    folder, AcpAgentRegistry.AgentDef.CLAUDE, "", worktree, name, base, null, null));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> {
                    String shown = sessions.shownId();
                    return shown != null && !shown.equals(before);
                }),
                "the session started");
        return FxTestSupport.callOnFx(sessions::shownId);
    }

    private static AdePlaceChip chip(AdeSessions sessions) {
        return sessions.composer().placeChip();
    }

    /** The chip once its project's branches are in. */
    private static void awaitBranches(AdeSessions sessions) throws InterruptedException {
        Await.until(
                () -> onFx(() -> chip(sessions).branches().local().contains("develop")),
                "the project's branches were read");
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    private static long prompts(AdeSessions sessions, String id) throws Exception {
        return FxTestSupport.callOnFx(() -> sessions.chat(id).transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .count());
    }

    private static void send(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
    }

    private static void pick(AdeSessions sessions, String row) throws Exception {
        FxTestSupport.runOnFx(() -> {
            MenuItem item = chip(sessions).getItems().stream()
                    .filter(i -> row.equals(i.getText()))
                    .findFirst()
                    .orElseThrow(() ->
                            new AssertionError(row + " not in " + chip(sessions).itemTexts()));
            item.fire();
        });
    }

    @Test
    void aBlankSessionPicksItsBaseInTheComposerAndItsFirstPromptMakesTheWorktree() throws Exception {
        AdeSessions sessions = openAde();
        String id = startBlank(sessions, project, true, "", "");
        awaitBranches(sessions);
        FxTestSupport.runOnFx(() -> {
            AdePlaceChip chip = chip(sessions);
            assertTrue(chip.isVisible(), "before its first prompt, in a Git project");
            assertEquals(tr("ade.place.worktreeFrom", "main"), chip.getText(), "as the dialog left it");
            assertEquals(tr("ade.place.accessible", chip.getText()), chip.getAccessibleText());
            assertEquals(
                    List.of(
                            tr("ade.place.project"),
                            tr("ade.place.worktree"),
                            tr("ade.place.baseHeading"),
                            tr("ade.newSession.baseCheckedOut", "main"),
                            "develop"),
                    chip.itemTexts(),
                    "the branch checked out first");
            assertNull(recordOf(sessions, id).worktreeFolder(), "nothing made yet");
        });
        pick(sessions, "develop");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.place.worktreeFrom", "develop"), chip(sessions).getText(), "the pick is kept");
            assertEquals("develop", sessions.chat(id).runsIn.base());
        });

        send(sessions, "Fix the parser #echo");
        Await.until(() -> recordOf(sessions, id).worktreeFolder() != null, "the worktree was made");
        SessionRecord r = recordOf(sessions, id);
        assertEquals("agent/fix-the-parser", r.branch(), "named from the first prompt");
        assertEquals("develop", r.baseBranch());
        assertTrue(r.baseTyped());
        Path tree = Path.of(r.worktreeFolder());
        assertEquals(
                "agent/fix-the-parser", git(tree, "branch", "--show-current").strip());
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && sessions.chat(id).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.AgentText t
                                        && t.text().contains("Fix the parser"))),
                "the prompt reached the agent, once");
        assertEquals(1, prompts(sessions, id));
        FxTestSupport.runOnFx(() -> {
            AdeChat chat = sessions.chat(id);
            assertEquals(tree, chat.place.folder(), "the session runs in its worktree");
            assertNull(chat.runsIn);
            assertFalse(chip(sessions).isVisible(), "gone after the first prompt");
            fx.ade().registry().run(AdeSessions.CHOOSE_PLACE);
            assertEquals(tr("ade.place.onlyFirst"), fx.ade().echoText(), "Hand Off moves it now");
        });
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, "develop"),
                AdeWorktreeChoice.remembered(sessions.catalog().list(), project),
                "remembered per project, as the dialog's choice");
    }

    @Test
    void projectFolderSendsInPlaceAndTheCommandOpensTheChip() throws Exception {
        AdeSessions sessions = openAde();
        String id = startBlank(sessions, project, true, "", "");
        awaitBranches(sessions);
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.CHOOSE_PLACE);
            assertTrue(chip(sessions).isShowing(), "the menu opens from the keyboard");
            chip(sessions).hide();
        });
        pick(sessions, tr("ade.place.project"));
        FxTestSupport.runOnFx(
                () -> assertEquals(tr("ade.place.project"), chip(sessions).getText()));
        send(sessions, "hello #echo");
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && !sessions.chat(id).transcript().busy()
                        && sessions.chat(id).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.AgentText)),
                "the turn ran");
        SessionRecord r = recordOf(sessions, id);
        assertNull(r.worktreeFolder());
        FxTestSupport.runOnFx(() -> {
            assertEquals(project, sessions.chat(id).place.folder());
            assertFalse(chip(sessions).isVisible());
        });
        assertEquals(
                new AdeWorktreeChoice.Remembered(false, null),
                AdeWorktreeChoice.remembered(sessions.catalog().list(), project));
    }

    @Test
    void aWorktreeThatCannotBeMadeGivesThePromptAndTheChipBack() throws Exception {
        AdeSessions sessions = openAde();
        String id = startBlank(sessions, project, true, "", "no-such-branch"); // a base typed that is not there
        awaitBranches(sessions);
        send(sessions, "hello #echo");
        Await.until(
                () -> onFx(() -> tr("ade.worktree.startWithout").equals(fx.ade().echoActionText())),
                "the echo area offers to start without a worktree");
        FxTestSupport.runOnFx(() -> {
            assertFalse(fx.ade().echoText().isBlank(), "says why");
            assertEquals("hello #echo", sessions.composer().text(), "the prompt is back");
            assertTrue(chip(sessions).isVisible(), "and the choice");
            assertNull(recordOf(sessions, id).worktreeFolder());
            fx.ade().fireEchoAction();
        });
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.AgentText)),
                "sent in the project folder");
        assertEquals(1, prompts(sessions, id));
        FxTestSupport.runOnFx(() -> {
            assertEquals("", sessions.composer().text());
            assertFalse(chip(sessions).isVisible());
            assertEquals(project, sessions.chat(id).place.folder());
        });
        assertFalse(Files.exists(dir.resolve("project-agent-hello")));
    }

    @Test
    void aWorktreeTheDialogNamedIsMadeAtStartWithNoChip() throws Exception {
        AdeSessions sessions = openAde();
        String id = startBlank(sessions, project, true, "named", "");
        Await.until(() -> recordOf(sessions, id).worktreeFolder() != null, "made at Start: nothing to wait for");
        assertEquals("agent/named", recordOf(sessions, id).branch());
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(id).runsIn);
            assertFalse(chip(sessions).isVisible());
        });
    }

    @Test
    void noChipOutsideGitNorForASessionStartedWithAPrompt() throws Exception {
        AdeSessions sessions = openAde();
        Path plain = Files.createDirectories(dir.resolve("plain"));
        FxTestSupport.runOnFx(() -> fx.shared.getTrustStore().trust(plain));
        String blank = startBlank(sessions, plain, false, "", ""); // the dialog has no worktree row there
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(blank).runsIn);
            assertFalse(chip(sessions).isVisible(), "a folder with no Git");
        });
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "hi #echo", false, ""));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> onFx(() -> !blank.equals(sessions.shownId())), "the second session started");
        FxTestSupport.runOnFx(() -> assertFalse(chip(sessions).isVisible(), "its first prompt went at Start"));
    }

    @Test
    void aSessionLeftBeforeItsFirstPromptGetsTheProjectsRememberedChoiceWhenOpenedAgain() throws Exception {
        AdeSessions sessions = openAde();
        SessionCatalog catalog = sessions.catalog();
        long now = System.currentTimeMillis();
        SessionRecord chose = SessionRecord.create("claude", project.toString(), "earlier", now - 10_000)
                .withWorktree(dir.resolve("gone").toString(), "agent/earlier", "develop")
                .withBaseTyped(true);
        SessionRecord left = SessionRecord.create("claude", project.toString(), "", now);
        FxTestSupport.runOnFx(() -> {
            catalog.add(chose);
            catalog.add(left);
        });
        Await.until(() -> catalog.find(left.id()).isPresent(), "both recorded");
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, "develop"),
                AdeWorktreeChoice.remembered(catalog.list(), project),
                "the newer session with no first prompt does not count");

        FxTestSupport.runOnFx(() -> sessions.open(catalog.find(left.id()).orElseThrow()));
        Await.until(() -> onFx(() -> left.id().equals(sessions.shownId())), "opened");
        awaitBranches(sessions);
        FxTestSupport.runOnFx(() -> {
            assertTrue(chip(sessions).isVisible());
            assertEquals(tr("ade.place.worktreeFrom", "develop"), chip(sessions).getText());
        });
    }

    private static String git(Path at, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(at.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
