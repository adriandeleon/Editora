package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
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
 * work, and removes a clean one with its branch; a removed worktree is kept in a snapshot and made again when its
 * session is opened; a session over the cap asks before removing the oldest worktrees that are done with.
 */
@Tag("fx")
@Tag("windows-fx")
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
                AdeController ade = fx.ade();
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
        git(project, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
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

    /**
     * Asks for a chat in the project with a worktree ({@code name} "" picks one); returns its record once made.
     *
     * <p>It waits for a chat other than the one shown before it asked: with a chat already shown, waiting for "a chat
     * shown" returned that one at once, while the new worktree was still being made. The test went on (and ended)
     * with {@code git worktree add} still writing the new worktree's {@code .git/worktrees/} folder, which the
     * {@code @TempDir} deletion then failed on.
     */
    private SessionRecord startInWorktree(AdeSessions sessions, String prompt, String name) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, true, name));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> {
                    String shown = sessions.shownId();
                    return shown != null && !shown.equals(before);
                }),
                "the chat started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        // Its first turn ended: archiving a working chat asks first (L6), which is not what these tests ask about.
        Await.until(
                () -> onFx(() -> sessions.chat(id) == null
                        || !sessions.chat(id).transcript().busy()),
                "the chat's first turn ended");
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
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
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
            tree.base.getEditor().setText(" release ");
            assertEquals("my-fix", form.request().branchName());
            assertEquals("release", form.request().baseBranch());

            tree.worktree.setSelected(false);
            assertTrue(tree.branch.isDisabled() && tree.base.isDisabled(), "no name or base without a worktree");
            assertFalse(form.request().worktree());

            tree.worktree.setSelected(true);
            form.pick(plain);
            assertFalse(tree.row.isVisible(), "a folder with no Git: no switch");
            assertFalse(form.request().worktree(), "and no worktree, whatever the switch says");
        });
    }

    @Test
    void theDialogIsSetAsTheProjectsLastSessionChose() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        Path other = Files.createDirectories(dir.resolve("other"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(other, "init", "-q", "-b", "main");
        git(other, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    List.of(repo, other),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    folder -> folder.equals(repo)
                            ? new AdeWorktreeChoice.Remembered(true, "develop")
                            : new AdeWorktreeChoice.Remembered(false, null),
                    () -> null);
            assertTrue(form.tree.worktree.isSelected());
            assertEquals("develop", form.tree.base.getEditor().getText(), "the base the project's last session used");
            form.pick(other);
            assertFalse(form.tree.worktree.isSelected(), "that project's last session ran in the folder");
            assertEquals("", form.tree.base.getEditor().getText());
        });
    }

    @Test
    void aChatWithAWorktreeWorksInItsOwnBranchAndIsRecorded() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "Fix the parser #echo", "");
        Path tree = dir.resolve("project-agent-fix-the-parser");
        assertEquals(project.toString(), r.projectFolder());
        assertEquals("agent/fix-the-parser", r.branch());
        assertEquals("main", r.baseBranch());
        // Regression (ADE review round 2, W5): the base left blank resolves to the branch checked out, which the
        // record keeps; the next dialog pre-filled it, so a session cut after a branch switch came from the old one.
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, null),
                AdeWorktreeChoice.remembered(List.of(r), project),
                "a base left blank is not remembered: the next one is the branch checked out then");
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    project, AcpAgentRegistry.AgentDef.CLAUDE, "Typed base #echo", true, "typed", "main"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> onFx(() -> !r.id().equals(sessions.shownId())), "the second chat started");
        SessionRecord typed = recordOf(sessions, FxTestSupport.callOnFx(sessions::shownId));
        assertTrue(typed.baseTyped());
        assertEquals(
                new AdeWorktreeChoice.Remembered(true, "main"),
                AdeWorktreeChoice.remembered(List.of(r, typed), project),
                "a base the user typed is offered again");
        assertNotNull(r.worktreeFolder());
        assertEquals(tree.toRealPath(), Path.of(r.worktreeFolder()).toRealPath());
        assertEquals(
                "agent/fix-the-parser", git(tree, "branch", "--show-current").strip());
        FxTestSupport.runOnFx(() -> {
            AdeChat chat = sessions.chat(r.id());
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
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> tr("ade.worktree.startWithout").equals(fx.ade().echoActionText())),
                "the echo area offers to start without a worktree");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.worktree.branchExists", "agent/taken"), fx.ade().echoText());
            assertNull(sessions.shownId(), "nothing started");
            fx.ade().fireEchoAction();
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
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> onFx(() -> !asked.isEmpty()), "archiving asks about the worktree");
        Confirm.Question q = asked.get(0);
        assertEquals(tr("ade.worktree.remove.delete"), q.action(), "the red button names the loss");
        assertEquals(tr("ade.worktree.remove.uncommitted", tree.toString(), "agent/dirty", 1), q.message());
        Await.until(
                () -> onFx(() -> tr("ade.session.archivedKept", AdeSessionList.titleOf(r))
                        .equals(fx.ade().echoText())),
                "no: the worktree is kept, and the message says the Undo is the archive's (V7)");
        assertEquals("edited by the agent\n", Files.readString(tree.resolve("a.txt")), "nothing lost");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.undo"), fx.ade().echoActionText(), "the archive's Undo still offered");
            fx.ade().fireEchoAction();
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
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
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
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(
                () -> onFx(() -> tr("ade.worktree.removeFailed", "agent/hooked", "no snapshot")
                        .equals(fx.ade().echoText())),
                "the echo area says why it was not removed");
        assertEquals(List.of(r.id() + " true true"), ran, "the hook ran once, with the worktree still there");
        assertTrue(Files.isDirectory(tree), "kept");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
    }

    @Test
    void archivingKeepsTheWorktreeInASnapshotAndOpeningTheSessionMakesItAgain() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "snapshot work #echo", "back");
        Path tree = Path.of(r.worktreeFolder());
        Files.writeString(tree.resolve("a.txt"), "edited by the agent\n", StandardCharsets.UTF_8);
        Files.writeString(tree.resolve("new.txt"), "new\n", StandardCharsets.UTF_8);
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> !Files.exists(tree), "the worktree removed");
        assertEquals(
                tr("ade.worktree.remove.uncommitted", tree.toString(), "agent/back", 2),
                asked.get(0).message());
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeSnapshot() != null), "the snapshot recorded");
        SessionRecord archived = recordOf(sessions, r.id());
        assertNull(archived.worktreeFolder());
        assertEquals(AdeWorktreeSnapshots.ref(r.id()), archived.worktreeSnapshot());

        FxTestSupport.runOnFx(() -> sessions.open(archived));
        Await.until(
                () -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null
                        && recordOf(sessions, r.id()).worktreeSnapshot() == null),
                "reopened: the worktree is made again and recorded");
        assertEquals("edited by the agent\n", Files.readString(tree.resolve("a.txt")), "its uncommitted work back");
        assertEquals("new\n", Files.readString(tree.resolve("new.txt")), "and its new file");
        Await.until(() -> onFx(() -> r.id().equals(sessions.shownId())), "the session shown");
        FxTestSupport.runOnFx(() -> {
            AdeChat chat = sessions.chat(r.id());
            assertNotNull(chat);
            assertEquals(tree, chat.place.folder(), "the chat runs in its worktree again");
        });
    }

    /**
     * Full review W10: a session whose branch moved on while its worktree was away came back on a detached HEAD
     * without a word, and every way back then refused. The echo now says so and its action checks the branch out.
     */
    @Test
    void aWorktreeMadeAgainOnADetachedHeadSaysSoAndChecksTheBranchOut() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "detached #echo", "moved");
        Path tree = Path.of(r.worktreeFolder());
        Files.writeString(tree.resolve("a.txt"), "edited by the agent\n", StandardCharsets.UTF_8);
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeSnapshot() != null), "the snapshot recorded");
        git(project, "branch", "-f", "agent/moved", "main");
        git(project, "commit", "-q", "--allow-empty", "-m", "main moves on");
        git(project, "branch", "-f", "agent/moved", "main"); // the branch moved on while the worktree was away

        SessionRecord archived = recordOf(sessions, r.id());
        FxTestSupport.runOnFx(() -> sessions.open(archived));
        Await.until(
                () -> onFx(() -> tr("ade.worktree.checkOut", "agent/moved")
                        .equals(fx.ade().echoActionText())),
                "the echo offers to check the branch out");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.worktree.restoredDetached", "agent/moved"), fx.ade().echoText());
            assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder(), "made again all the same");
        });
        assertEquals("", git(tree, "branch", "--show-current").strip(), "detached where it was");
        assertEquals("edited by the agent\n", Files.readString(tree.resolve("a.txt")));

        git(tree, "checkout", "-q", "--", "a.txt"); // a switch carrying no change of its own
        FxTestSupport.runOnFx(() -> fx.ade().fireEchoAction());
        Await.until(
                () -> onFx(() -> tr("ade.worktree.checkedOut", "agent/moved")
                        .equals(fx.ade().echoText())),
                "checked out");
        assertEquals("agent/moved", git(tree, "branch", "--show-current").strip());
    }

    @Test
    void aSnapshotThatCannotBeRestoredOffersToOpenInTheProjectFolder() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord lost = SessionRecord.create("claude", project.toString(), "lost", 1L)
                .withWorktree(null, "agent/lost", "main")
                .withWorktreeSnapshot(AdeWorktreeSnapshots.ref("lost"));
        SessionCatalogs.of(fx.shared).run(c -> c.add(lost)).get();
        FxTestSupport.runOnFx(() -> sessions.open(lost));
        Await.until(
                () -> onFx(() -> tr("ade.worktree.openWithout").equals(fx.ade().echoActionText())),
                "the echo area offers the project folder");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.worktree.restore.noSnapshot"), fx.ade().echoText());
            assertNull(sessions.chat(lost.id()), "nothing opened yet");
            fx.ade().fireEchoAction();
            AdeChat chat = sessions.chat(lost.id());
            assertNotNull(chat, "opened");
            assertEquals(project, chat.place.folder(), "in the project folder");
        });
    }

    /**
     * Round-2 review W3: a session whose worktree was removed with no snapshot (outside Editora, or before snapshots)
     * resumed silently in the project folder, so its agent edited your own checkout. It now asks to make the worktree
     * again from the branch, and opens in the project folder only by the echo's explicit choice.
     */
    @Test
    void aWorktreeRemovedWithNoSnapshotIsMadeAgainFromItsBranchAfterAskingNeverSilentlyInTheProject() throws Exception {
        AdeSessions sessions = openAde();
        git(project, "branch", "agent/w3");
        SessionRecord removed =
                SessionRecord.create("claude", project.toString(), "w3", 1L).withWorktree(null, "agent/w3", "main");
        SessionCatalogs.of(fx.shared).run(c -> c.add(removed)).get();
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });

        FxTestSupport.runOnFx(() -> sessions.open(removed));
        FxTestSupport.runOnFx(() -> {
            assertEquals(List.of(AdeWorktreeFlow.remakeQuestion("agent/w3")), asked);
            assertEquals(tr("ade.worktree.remake.declined"), fx.ade().echoText());
            assertEquals(tr("ade.worktree.openWithout"), fx.ade().echoActionText());
            assertNull(sessions.chat(removed.id()), "No: not opened anywhere");
        });

        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> sessions.open(removed));
        Await.until(
                () -> onFx(() -> recordOf(sessions, removed.id()).worktreeFolder() != null),
                "Yes: the worktree is made again from the branch and recorded");
        Path tree = Path.of(recordOf(sessions, removed.id()).worktreeFolder());
        assertEquals("agent/w3", git(tree, "branch", "--show-current").strip());
        Await.until(() -> onFx(() -> removed.id().equals(sessions.shownId())), "the session shown");
        FxTestSupport.runOnFx(
                () -> assertEquals(tree, sessions.chat(removed.id()).place.folder()));

        // Its branch gone too: nothing to make it from; the project folder only by choice.
        SessionRecord lost = SessionRecord.create("claude", project.toString(), "gone", 1L)
                .withWorktree(null, "agent/nowhere", "main");
        SessionCatalogs.of(fx.shared).run(c -> c.add(lost)).get();
        FxTestSupport.runOnFx(() -> sessions.open(lost));
        Await.until(
                () -> onFx(() -> tr("ade.worktree.remake.branchGone", "agent/nowhere")
                        .equals(fx.ade().echoText())),
                "the echo says the branch is gone");
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.chat(lost.id()));
            fx.ade().fireEchoAction();
            assertEquals(project, sessions.chat(lost.id()).place.folder(), "chosen: in the project folder");
        });
    }

    /**
     * Round-2 review W2: archive, then the chat comes back (Undo, open) while the removal question is up. Yes then
     * removed the worktree under its running agent. The flow checks again after the question and keeps it.
     */
    @Test
    void aChatThatCameBackWhileTheQuestionWasUpKeepsItsWorktree() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "comes back #echo", "w2");
        Path tree = Path.of(r.worktreeFolder());
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            sessions.open(r); // Undo and open, while the modal was up: its agent runs in the worktree again
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(
                () -> onFx(() ->
                        tr("ade.worktree.back", "agent/w2").equals(fx.ade().echoText())),
                "the echo says the worktree is kept for the chat that came back");
        assertEquals(1, asked.size());
        assertTrue(Files.isDirectory(tree), "not removed under its agent");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
        assertFalse(
                git(project, "for-each-ref", "refs/editora/").contains(AdeWorktreeSnapshots.ref(r.id())),
                "no snapshot made");
    }

    /**
     * Round-2 review W2, the part left open: archive, then Undo before the chat is opened again. The chat was not
     * running, so "came back" did not see it, and the removal question still came and removed the worktree of a chat
     * in the list. The Undo now drops the removal.
     */
    @Test
    void anArchiveUndoneBeforeTheRemovalQuestionKeepsTheWorktree() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "undone #echo", "undone");
        Path tree = Path.of(r.worktreeFolder());
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            // Undo, in the echo area, while the question is up: not opened, only back in the list.
            assertEquals(tr("ade.undo"), fx.ade().echoActionText());
            fx.ade().fireEchoAction();
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(
                () -> onFx(() ->
                        tr("ade.worktree.back", "agent/undone").equals(fx.ade().echoText())),
                "the echo says the worktree is kept");
        assertEquals(1, asked.size());
        assertTrue(Files.isDirectory(tree), "not removed");
        Await.until(() -> onFx(() -> !recordOf(sessions, r.id()).archived()), "back in the list");
        assertEquals(tree.toString(), recordOf(sessions, r.id()).worktreeFolder());
    }

    /**
     * ADE full review 2026-12-10, W7: a chat is not opened while its worktree is being removed (its agent would start
     * in a folder that is going), and a worktree is not made again twice.
     */
    @Test
    void aChatIsNotOpenedWhileItsWorktreeIsBeingRemoved() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "busy #echo", "busy");
        Path tree = Path.of(r.worktreeFolder());
        java.util.concurrent.CountDownLatch removing = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        FxTestSupport.runOnFx(() -> sessions.worktrees.beforeRemoval = (record, state) -> {
            removing.countDown();
            assertTrue(release.await(30, java.util.concurrent.TimeUnit.SECONDS));
        });
        Confirm.answerWith(q -> true);
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        assertTrue(removing.await(30, java.util.concurrent.TimeUnit.SECONDS), "the removal started");
        SessionRecord during = recordOf(sessions, r.id());
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.worktrees.working(r.id()));
            sessions.open(during);
            assertEquals(tr("ade.worktree.busy"), fx.ade().echoText());
            assertNull(sessions.chat(r.id()), "not opened in a folder that is going");
        });
        release.countDown();
        Await.until(() -> !Files.exists(tree), "removed");
        Await.until(() -> onFx(() -> !sessions.worktrees.working(r.id())), "free again");
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeSnapshot() != null), "the snapshot recorded");

        // Opened twice while it is made again: the second waits.
        SessionRecord archived = recordOf(sessions, r.id());
        FxTestSupport.runOnFx(() -> {
            sessions.open(archived);
            assertTrue(sessions.worktrees.working(r.id()), "made again now");
            sessions.open(archived);
            assertEquals(tr("ade.worktree.busy"), fx.ade().echoText());
        });
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null), "made again once");
        assertEquals("agent/busy", git(tree, "branch", "--show-current").strip());
    }

    /**
     * U6 (ADE full review 2026-12-10): in an untrusted project each new worktree asked "Trust the folder
     * calc-agent-…?" again. It asks once, about the project, and every agent worktree of it is trusted with it.
     */
    @Test
    void aWorktreeOfAnUntrustedProjectAsksOnceAboutTheProject() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> fx.shared.getTrustStore().revoke(project));
        List<String> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
        try {
            Dialogs.answerWith(a -> {
                asked.add(String.valueOf(a.header()));
                return a.answer(tr("dialog.projectTrust.accept"));
            });
            SessionRecord first = startInWorktree(sessions, "first #echo", "first");
            Path one = Path.of(first.worktreeFolder());
            Await.until(() -> onFx(() -> fx.shared.getTrustStore().isTrusted(project)), "the project trusted");
            assertEquals(
                    List.of(tr(
                            "dialog.projectTrust.header", project.getFileName().toString())),
                    asked);
            assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getTrustStore().isTrusted(one)));

            SessionRecord second = startInWorktree(sessions, "second #echo", "second");
            Path two = Path.of(second.worktreeFolder());
            Await.until(
                    () -> onFx(() -> {
                        AdeChat chat = sessions.chat(second.id());
                        return chat != null && chat.session != null && chat.session.isLive();
                    }),
                    "the second worktree's agent started");
            assertEquals(1, asked.size(), "asked once for the project, not again for its next worktree");
            assertTrue(FxTestSupport.callOnFx(() -> fx.shared.getTrustStore().isTrusted(two)));
        } finally {
            Dialogs.answerWith(null);
        }
    }

    /**
     * Regression (a flaky teardown, 2026-12-11): a second {@link #startInWorktree} returned the first chat's record
     * at once, while the second worktree was still being made, so the test ended with {@code git worktree add} still
     * writing {@code project/.git/worktrees/project-agent-second} and the temp folder could not be deleted. It returns
     * the chat it asked for, once that worktree's git has ended.
     */
    @Test
    void aSecondWorktreeChatIsWaitedForUntilItsWorktreeIsMade() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord first = startInWorktree(sessions, "first #echo", "first");
        CountDownLatch added = new CountDownLatch(1);
        FxTestSupport.runOnFx(() -> {
            AdeWorktrees.Git system = sessions.worktrees.git;
            sessions.worktrees.git = (at, slow, env, args) -> {
                try {
                    return system.run(at, slow, env, args);
                } finally {
                    if (List.of(args).contains("add") && List.of(args).contains("agent/second")) {
                        added.countDown();
                    }
                }
            };
        });

        SessionRecord second = startInWorktree(sessions, "second #echo", "second");

        assertEquals(0, added.getCount(), "the second worktree's git add has ended");
        assertEquals("agent/second", second.branch(), "the chat asked for, not the one shown before");
        assertFalse(first.id().equals(second.id()));
        assertTrue(Files.isDirectory(Path.of(second.worktreeFolder())));
    }

    /**
     * Round-2 review K5: Open in IDE from a worktree chat added the worktree to the Projects list for good (a side
     * pane's "open in the IDE" and Show IDE still did after the first fix). A worktree now opens as a temporary
     * project: never listed, and gone when its IDE window closes. A project you had for the folder is used and stays.
     */
    @Test
    void openInIdeFromAWorktreeChatNeverListsTheWorktree() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "ide #echo", "k5");
        Path tree = Path.of(r.worktreeFolder());
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.SESSION_OPEN_IN_IDE));
        Await.until(() -> onFx(() -> fx.windowManager.ideWindowOn(tree)), "an IDE window on the worktree");
        com.editora.config.Project temp =
                FxTestSupport.callOnFx(() -> fx.shared.projects().find(tree));
        assertNotNull(temp, "the window's project, found by its folder");
        assertFalse(listed(tree), "the worktree is not in your Projects list");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.SESSION_OPEN_IN_IDE));
        FxTestSupport.runOnFx(() -> fx.windowManager.inIdeOn(tree, c -> {}));
        assertFalse(listed(tree), "nor once it is opened again while its window is open");
        assertFalse(
                FxTestSupport.callOnFx(() -> fx.shared.projects().openProjectIds())
                        .contains(temp.id()),
                "nor in the windows a launch restores");
        // W13: a window on a folder inside the worktree counts as one on it.
        assertTrue(FxTestSupport.callOnFx(() -> fx.windowManager.ideWindowIn(tree.getParent())));
        assertFalse(FxTestSupport.callOnFx(() -> fx.windowManager.ideWindowOn(tree.getParent())));
        FxTestSupport.runOnFx(() -> fx.windowManager.closeWindowFor(tree));
        Await.until(() -> onFx(() -> !fx.windowManager.ideWindowOn(tree)), "the IDE window closed");
        assertNull(FxTestSupport.callOnFx(() -> fx.shared.projects().find(tree)), "it went with its window");

        // A side pane's "open in the IDE" and Show IDE take the same way.
        FxTestSupport.runOnFx(() -> fx.windowManager.inIdeOn(tree, c -> {}));
        Await.until(() -> onFx(() -> fx.windowManager.ideWindowOn(tree)), "the pane's IDE window on the worktree");
        assertFalse(listed(tree));
        FxTestSupport.runOnFx(() -> fx.windowManager.closeWindowFor(tree));
        Await.until(() -> onFx(() -> !fx.windowManager.ideWindowOn(tree)), "the pane's IDE window closed");
        FxTestSupport.runOnFx(() -> fx.windowManager.showIde(tree));
        Await.until(() -> onFx(() -> fx.windowManager.ideWindowOn(tree)), "Show IDE's window on the worktree");
        assertFalse(listed(tree));
        FxTestSupport.runOnFx(() -> fx.windowManager.closeWindowFor(tree));
        Await.until(() -> onFx(() -> !fx.windowManager.ideWindowOn(tree)), "Show IDE's window closed");

        // A project you made for the worktree yourself is the one opened, and it stays.
        com.editora.config.Project mine =
                FxTestSupport.callOnFx(() -> fx.shared.projects().createOrGet("mine", tree));
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.SESSION_OPEN_IN_IDE));
        Await.until(() -> onFx(() -> fx.windowManager.ideWindowOn(tree)), "an IDE window on your project");
        FxTestSupport.runOnFx(() -> fx.windowManager.closeWindowFor(tree));
        Await.until(() -> onFx(() -> !fx.windowManager.ideWindowOn(tree)), "your project's window closed");
        assertEquals(mine, FxTestSupport.callOnFx(() -> fx.shared.projects().find(tree)));
        assertTrue(listed(tree));
    }

    /** Whether the Projects list has an entry for {@code folder}. */
    private boolean listed(Path folder) throws Exception {
        String root = folder.toAbsolutePath().normalize().toString();
        return FxTestSupport.callOnFx(() ->
                fx.shared.projects().list().stream().anyMatch(p -> p.root().equals(root)));
    }

    /**
     * Round-2 review W4: unsaved edits an IDE window holds in a worktree file are not git's to see, so "Clean: nothing
     * is lost" was asked and the worktree removed under them. The question now names those files and is the red one.
     */
    @Test
    void unsavedIdeEditsInTheWorktreeAreNamedInTheQuestion() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "unsaved #echo", "w4");
        Path tree = Path.of(r.worktreeFolder());
        Path file = tree.resolve("a.txt");
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(() -> onFx(() -> fx.windowManager.bufferAnywhere(file) != null), "the file open in the IDE window");
        FxTestSupport.runOnFx(
                () -> fx.windowManager.bufferAnywhere(file).getArea().appendText("typed\n"));
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> {
            sessions.list().select(r.id());
            fx.ade().registry().run(AdeSessions.ARCHIVE_SESSION);
        });
        Await.until(() -> onFx(() -> !asked.isEmpty()), "archiving asks about the worktree");
        Confirm.Question q = asked.get(0);
        assertEquals(tr("ade.worktree.remove.delete"), q.action(), "the red button, not the plain clean one");
        assertTrue(q.message().contains(tr("ade.worktree.remove.unsaved", 1, "a.txt")), q.message());
        assertEquals(
                q,
                AdeWorktreeFlow.removalQuestion(
                        tree.toString(),
                        "agent/w4",
                        new AdeWorktrees.State(true, false, 0, 0),
                        new AdeWorktreeFlow.Held(List.of(file), fx.windowManager.ideWindowOn(tree))));
    }

    /** A session of the project that holds a worktree (a folder that is not there: the cap only counts records). */
    private SessionRecord holding(String name, long updated, SessionRecord.Status status) {
        return SessionRecord.create("claude", project.toString(), name, updated)
                .withWorktree(dir.resolve("gone-" + name).toString(), "agent/" + name, "main")
                .withStatus(status);
    }

    @Test
    void aSessionOverTheCapAsksToRemoveTheOldestDoneWorktreesNeverPinnedOrRunningOnes() throws Exception {
        AdeSessions sessions = openAde();
        List<SessionRecord> fifteen = new ArrayList<>();
        fifteen.add(holding("pinned", 1, SessionRecord.Status.DONE).withPinned(true));
        fifteen.add(holding("working", 2, SessionRecord.Status.WORKING));
        fifteen.add(holding("archived", 3, SessionRecord.Status.FAILED).withArchived(true));
        fifteen.add(holding("done", 4, SessionRecord.Status.DONE));
        for (int i = 0; i < 11; i++) {
            fifteen.add(holding("later" + i, 100 + i, SessionRecord.Status.IDLE));
        }
        for (SessionRecord r : fifteen) {
            SessionCatalogs.of(fx.shared).run(c -> c.add(r)).get();
        }
        Await.until(() -> onFx(() -> sessions.records().size() == 15), "the window heard them");
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return q.title().equals(tr("ade.worktree.cap.title"));
        });

        SessionRecord made = startInWorktree(sessions, "one more #echo", "more");

        assertEquals(1, asked.size(), "asked once");
        AdeWorktreeCap.Over over = new AdeWorktreeCap.Over(16, List.of(fifteen.get(2)));
        assertEquals(AdeWorktreeFlow.capQuestion(over).message(), asked.get(0).message(), "the oldest done with");
        assertNotNull(made.worktreeFolder(), "the new session still gets its worktree");
        Await.until(
                () -> onFx(() -> recordOf(sessions, fifteen.get(2).id()).worktreeFolder() == null),
                "the oldest session done with lost its worktree");
        assertNotNull(recordOf(sessions, fifteen.get(0).id()).worktreeFolder(), "pinned: never, though older");
        assertNotNull(recordOf(sessions, fifteen.get(1).id()).worktreeFolder(), "running: never, though older");
        assertNotNull(recordOf(sessions, fifteen.get(3).id()).worktreeFolder(), "only as many as the cap needs");
    }

    @Test
    void sayingNoToTheCapRemovesNothingAndStillStartsTheSession() throws Exception {
        AdeSessions sessions = openAde();
        List<SessionRecord> fifteen = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            fifteen.add(holding("s" + i, 10 + i, SessionRecord.Status.DONE));
        }
        for (SessionRecord r : fifteen) {
            SessionCatalogs.of(fx.shared).run(c -> c.add(r)).get();
        }
        Await.until(() -> onFx(() -> sessions.records().size() == 15), "the window heard them");
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });

        SessionRecord made = startInWorktree(sessions, "over anyway #echo", "anyway");

        assertEquals(1, asked.size());
        assertEquals(tr("ade.worktree.cap.action"), asked.get(0).action());
        assertNotNull(made.worktreeFolder(), "the cap asks; it does not refuse a session");
        for (SessionRecord r : fifteen) {
            assertNotNull(recordOf(sessions, r.id()).worktreeFolder(), "nothing removed without a yes");
        }
    }

    /**
     * M6 Windows smoke W4: beside an unopened chat's preview, which names its folder, Files, Run / Test and Problems
     * said no session was open. They show that folder now; the Terminal pane starts no shell for a preview (one would
     * end once another chat shows) and says no session is open.
     */
    @Test
    void anUnopenedChatsPreviewGivesTheFolderPanesItsFolder() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = SessionRecord.create("claude", project.toString(), "preview", System.currentTimeMillis());
        FxTestSupport.runOnFx(() -> {
            sessions.catalog().add(r);
            sessions.show(r);
            assertNull(sessions.chat(r.id()), "a preview: nothing runs");
            Path expected = project.toAbsolutePath().normalize();
            for (String id : List.of("files", "runTest", "problems")) {
                sessions.sidePanes().show(id);
                AdePane pane = sessions.sidePanes().pane(id);
                assertNotNull(pane, id);
                Path folder = FxTestSupport.field(pane, "folder");
                assertEquals(expected, folder, id + " shows the preview's folder");
            }
            sessions.sidePanes().show("terminal");
            AdePane terminal = sessions.sidePanes().pane("terminal");
            assertNotNull(terminal);
            assertNull(FxTestSupport.field(terminal, "folder"), "no terminal for a preview");
            assertEquals(tr("ade.folderPane.noSession"), ((AdeFolderPane) terminal).emptyText());
        });
    }

    /**
     * M6 Windows smoke W3: the header showed the turn's {@code +1} while the Diff pane still said the worktree had no
     * change, for seconds. The pane read again only on transcript events; a write that lands after the turn's last one
     * (or comes with none: a terminal agent's, an MCP edit) reached the header only. Now the pane hears the chat's
     * writes too.
     */
    @Test
    void aWriteThatComesAfterTheTurnsEventsStillReachesTheDiffPane() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "#echo", "late");
        Path tree = Path.of(r.worktreeFolder());
        AdeChat chat = FxTestSupport.callOnFx(() -> sessions.chat(r.id()));
        assertNotNull(chat);
        Await.until(() -> onFx(() -> !chat.transcript().busy()), "the turn ended");
        FxTestSupport.runOnFx(() -> sessions.sidePanes().show("diff"));
        AdeDiffPane pane =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        assertNotNull(pane);
        Await.until(
                () -> onFx(() -> !pane.busy().get()
                        && !pane.settling()
                        && pane.placeholderText().equals(tr("ade.diff.branchClean"))),
                "the branch read as clean");

        Path late = tree.resolve("late.txt");
        AgentSession session = chat.session;
        assertNotNull(session);
        AgentChangeSets changes = session.changes();
        assertNotNull(changes);
        changes.beforeTerminalWrite("Claude Code", "terminal-1", late, null); // no transcript event comes with it
        Files.writeString(late, "late\n", StandardCharsets.UTF_8);
        Await.until(
                () -> onFx(() -> pane.rows().stream()
                        .anyMatch(row -> row instanceof AdeDiffPane.FileRow f
                                && f.file().getFileName().toString().equals("late.txt"))),
                "late.txt listed without a click");
    }

    @Test
    void theDiffPaneSendsReviewCommentsThroughTheComposerAndKeepsReviewedFilesInTheCatalog() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = startInWorktree(sessions, "review me #echo", "review");
        Path tree = Path.of(r.worktreeFolder());
        AdeChat chat = FxTestSupport.callOnFx(() -> sessions.chat(r.id()));
        assertNotNull(chat);
        Await.until(() -> onFx(() -> !chat.transcript().busy()), "the first turn ended");
        Files.writeString(tree.resolve("a.txt"), "a\nb\n", StandardCharsets.UTF_8);
        String text = Files.readString(tree.resolve("a.txt"));
        fx.shared.setReviewThreads(
                com.editora.review.ReviewKeys.repoKey(tree),
                com.editora.review.ReviewThreads.now()
                        .start(
                                List.of(),
                                com.editora.review.ReviewThreads.Start.onFile(
                                        "a.txt", com.editora.review.ReviewAnchors.capture(text, 1, 1)),
                                com.editora.config.ReviewAuthor.user(),
                                "b needs a test",
                                null));
        FxTestSupport.runOnFx(() -> sessions.sidePanes().show("diff"));
        AdeDiffPane pane =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        assertNotNull(pane);
        Await.until(() -> onFx(() -> pane.waitingComments() == 1), "the comment counted");

        // With the agent off, nothing is sent: the prompt waits in the composer, and nothing is marked sent.
        fx.shared.getSettings().setAgentSupport(false);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeDiffPane.SEND_COMMENTS));
        Await.until(() -> onFx(() -> sessions.composer().text().contains("b needs a test")), "held in the composer");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.diff.sendInComposer"), fx.ade().echoText());
            assertEquals(1, pane.waitingComments(), "not marked sent");
            sessions.composer().setText("my draft");
            fx.ade().registry().run(AdeDiffPane.SEND_COMMENTS);
        });
        Await.until(() -> onFx(() -> "my draft".equals(sessions.composer().text())), "a draft is kept, not replaced");

        fx.shared.getSettings().setAgentSupport(true);
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText("");
            fx.ade().registry().run(AdeDiffPane.SEND_COMMENTS);
        });
        Await.until(
                () -> onFx(() -> chat.transcript().entries().stream()
                        .anyMatch(e -> e instanceof com.editora.session.TranscriptEvent.UserPrompt p
                                && p.text().contains("b needs a test"))),
                "sent as the chat's prompt, shown in its transcript");
        Await.until(() -> onFx(() -> pane.waitingComments() == 0), "marked sent");
        assertTrue(
                fx.shared
                        .reviewThreads(com.editora.review.ReviewKeys.repoKey(tree))
                        .get(0)
                        .open(),
                "not resolved");

        // R on the branch's file: the mark reaches the catalog.
        Await.until(() -> onFx(() -> !chat.transcript().busy()), "the turn ended");
        FxTestSupport.runOnFx(pane::load);
        Await.until(
                () -> onFx(() -> pane.rows().stream().anyMatch(row -> row instanceof AdeDiffPane.FileRow)),
                "a.txt listed against the base");
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            fx.ade().registry().run(AdeDiffPane.MARK_REVIEWED);
        });
        Await.until(
                () -> onFx(() -> recordOf(sessions, r.id()).reviewedFiles().containsKey("a.txt")),
                "Mark as reviewed is kept in the session's record");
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
