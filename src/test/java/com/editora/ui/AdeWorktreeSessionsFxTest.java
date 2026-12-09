package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE session's worktree (docs/ade-worktrees.md, decision 3): the New session dialog offers it for a Git project
 * only, on by default; a chat started with it works in its own worktree on {@code agent/<name>}, recorded in the
 * catalog; a name that is taken offers to start without one; archiving asks before removing a worktree that holds
 * work, and removes a clean one with its branch.
 */
@Tag("fx")
class AdeWorktreeSessionsFxTest {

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
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    /** A trusted Git project with one commit, and the ADE open on it. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(project, "add", "a.txt");
        git(project, "commit", "-q", "-m", "first");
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
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.windowManager.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Asks for a chat in the project with a worktree ({@code name} "" picks one); returns its record once made. */
    private SessionRecord startInWorktree(AdeSessions sessions, String prompt, String name) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, true, name));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the chat started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    @Test
    void theDialogOffersAWorktreeForAGitProjectOnlyOnByDefault() throws Exception {
        Path plain = Files.createDirectories(dir.resolve("plain"));
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo, plain),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            AdeWorktreeChoice tree = form.tree;
            assertTrue(tree.row.isVisible(), "a Git project: the switch shows");
            assertTrue(tree.worktree.isSelected(), "on by default");
            form.prompt.setText("Fix the parser");
            AdeNewSessionDialog.Request asked = form.request();
            assertTrue(asked.worktree());
            assertEquals("", asked.branchName());
            assertEquals("", asked.baseBranch(), "the branch checked out");
            tree.branch.setText("my-fix");
            tree.base.setText(" release ");
            assertEquals("my-fix", form.request().branchName());
            assertEquals("release", form.request().baseBranch());

            tree.worktree.setSelected(false);
            assertTrue(tree.branch.isDisabled() && tree.base.isDisabled(), "no name or base without a worktree");
            assertFalse(form.request().worktree());

            tree.worktree.setSelected(true);
            form.folder.getEditor().setText(plain.toString());
            assertFalse(tree.row.isVisible(), "a folder with no Git: no switch");
            assertFalse(form.request().worktree(), "and no worktree, whatever the switch says");
        });
    }

    @Test
    void theDialogIsSetAsTheProjectsLastSessionChose() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        Path other = Files.createDirectories(dir.resolve("other"));
        git(repo, "init", "-q", "-b", "main");
        git(other, "init", "-q", "-b", "main");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo, other),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> folder.equals(repo)
                            ? new AdeWorktreeChoice.Remembered(true, "develop")
                            : new AdeWorktreeChoice.Remembered(false, null),
                    () -> null);
            assertTrue(form.tree.worktree.isSelected());
            assertEquals("develop", form.tree.base.getText(), "the base the project's last session used");
            form.folder.getEditor().setText(other.toString());
            assertFalse(form.tree.worktree.isSelected(), "that project's last session ran in the folder");
            assertEquals("", form.tree.base.getText());
        });
    }

    @Test
    void aChatWithAWorktreeWorksInItsOwnBranchAndIsRecorded() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "Fix the parser #echo", "");
        Path tree = dir.resolve("project-agent-fix-the-parser-echo");
        assertEquals(project.toString(), r.projectFolder());
        assertEquals("agent/fix-the-parser-echo", r.branch());
        assertEquals("main", r.baseBranch());
        assertNotNull(r.worktreeFolder());
        assertEquals(tree.toRealPath(), Path.of(r.worktreeFolder()).toRealPath());
        assertEquals(
                "agent/fix-the-parser-echo",
                git(tree, "branch", "--show-current").strip());
        FxTestSupport.runOnFx(() -> {
            AdeSessions.Chat chat = sessions.chat(r.id());
            assertNotNull(chat);
            assertEquals(Path.of(r.worktreeFolder()), chat.place.folder(), "the chat runs in its worktree");
        });
        Await.until(
                () -> onFx(() -> fx.shared.getTrustStore().isTrusted(Path.of(r.worktreeFolder()))),
                "a trusted project's worktree is trusted with it");
    }

    @Test
    void aBranchNameThatIsTakenOffersToStartWithoutAWorktree() throws Exception {
        AdeSessions sessions = openAde();
        git(project, "branch", "agent/taken");
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    project, AcpAgentRegistry.AgentDef.CLAUDE, "hello #echo", true, "taken"));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> tr("ade.worktree.startWithout")
                        .equals(fx.windowManager.ade().echoActionText())),
                "the echo area offers to start without a worktree");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.worktree.branchExists", "agent/taken"),
                    fx.windowManager.ade().echoText());
            assertNull(sessions.shownId(), "nothing started");
            fx.windowManager.ade().fireEchoAction();
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "started without one");
        SessionRecord r = recordOf(sessions, FxTestSupport.callOnFx(sessions::shownId));
        assertNull(r.worktreeFolder());
        assertFalse(Files.exists(dir.resolve("project-agent-taken")));
    }

    @Test
    void archivingAChatWhoseWorktreeHoldsWorkAsksFirstAndKeepsItOnNo() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "dirty work #echo", "dirty");
        Path tree = Path.of(r.worktreeFolder());
        Files.writeString(tree.resolve("a.txt"), "edited by the agent\n", StandardCharsets.UTF_8);
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.windowManager.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> onFx(() -> !asked.isEmpty()), "archiving asks about the worktree");
        Confirm.Question q = asked.get(0);
        assertEquals(tr("ade.worktree.remove.delete"), q.action(), "the red button names the loss");
        assertEquals(tr("ade.worktree.remove.uncommitted", tree.toString(), "agent/dirty", 1), q.message());
        Await.until(
                () -> onFx(() -> tr("ade.worktree.kept", "agent/dirty")
                        .equals(fx.windowManager.ade().echoText())),
                "no: the worktree is kept");
        assertEquals("edited by the agent\n", Files.readString(tree.resolve("a.txt")), "nothing lost");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.undo"), fx.windowManager.ade().echoActionText(), "the archive's Undo still offered");
            fx.windowManager.ade().fireEchoAction();
        });
        Await.until(() -> onFx(() -> !recordOf(sessions, r.id()).archived()), "Undo brings the chat back");
    }

    @Test
    void archivingAChatWithACleanWorktreeRemovesItAndItsBranchOnYes() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "clean work #echo", "clean");
        Path tree = Path.of(r.worktreeFolder());
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.windowManager.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> !Files.exists(tree), "the worktree removed");
        assertEquals(tr("ade.worktree.remove.action"), asked.get(0).action(), "a plain question for a clean one");
        Await.until(
                () -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() == null), "the record no longer names it");
        assertEquals("", git(project, "branch", "--list", "agent/clean").strip(), "its branch went too");
        assertTrue(recordOf(sessions, r.id()).archived());
    }

    @Test
    void theHookBeforeARemovalRunsFirstAndAThrowStopsIt() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "hooked #echo", "hooked");
        Path tree = Path.of(r.worktreeFolder());
        List<String> ran = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.worktrees.beforeRemoval = (record, state) -> {
            ran.add(record.id() + " " + state.clean() + " " + Files.isDirectory(tree));
            throw new java.io.IOException("no snapshot");
        });
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.windowManager.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(
                () -> onFx(() -> tr("ade.worktree.removeFailed", "agent/hooked", "no snapshot")
                        .equals(fx.windowManager.ade().echoText())),
                "the echo area says why it was not removed");
        assertEquals(List.of(r.id() + " true true"), ran, "the hook ran once, with the worktree still there");
        assertTrue(Files.isDirectory(tree), "kept");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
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
