package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.application.Platform;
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
 * The ADE session header, the local ways back and Hand off in the window (docs/ade-sessions.md, "The session header";
 * docs/ade-worktrees.md, "Ways back" and "Hand off"): what the header shows for a worktree chat and for a chat in its
 * project folder, its counts read once per quiet spell; Merge into base marking the chat merged and remembering its
 * style; a conflict refused with the base untouched; a push to a temporary bare remote; Hand off both ways with its
 * refusals; and no git command on the FX thread.
 */
@Tag("fx")
class AdeSessionHeaderFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    /** Git commands the flows ran on the FX thread: none may. */
    private final List<String> onFxThread = new CopyOnWriteArrayList<>();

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
        assertEquals(List.of(), onFxThread, "no git on the FX thread");
    }

    /** A trusted Git project with one commit, and the ADE open on it, its git watched for the FX thread. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "one\ntwo\n", StandardCharsets.UTF_8);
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
        AdeSessions sessions = FxTestSupport.callOnFx(
                () -> (AdeSessions) fx.windowManager.ade().content());
        AdeWorktrees.Git watched = (at, slow, env, args) -> {
            if (Platform.isFxApplicationThread()) {
                onFxThread.add(String.join(" ", args));
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        FxTestSupport.runOnFx(() -> {
            sessions.waysBack.git = watched;
            sessions.worktrees.git = watched;
        });
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat with no prompt (its agent does not start), in a worktree {@code agent/<name>} or not. */
    private SessionRecord start(AdeSessions sessions, String name, boolean worktree, String prompt) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, worktree, name));
            fx.windowManager.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the chat started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the chat recorded");
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.ade().registry().run(command));
    }

    private String echo() throws Exception {
        return FxTestSupport.callOnFx(() -> fx.windowManager.ade().echoText());
    }

    private static void commitIn(Path at, String file, String text, String message) throws Exception {
        Files.writeString(at.resolve(file), text, StandardCharsets.UTF_8);
        git(at, "add", ".");
        git(at, "commit", "-q", "-m", message);
    }

    @Test
    void aWorktreeChatsHeaderShowsItsBranchesAndCountsReadOncePerQuietSpell() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "counts", true, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "nothing changed yet");
        FxTestSupport.runOnFx(() -> {
            assertTrue(header.isVisible());
            assertEquals("project", header.projectText());
            assertEquals("main", header.baseText());
            assertEquals("agent/counts", header.branchText());
            assertTrue(header.reviewButton().isVisible());
            assertEquals(
                    List.of(
                            AdeSessions.MERGE,
                            AdeSessions.CHERRY_PICK,
                            AdeSessions.PUSH,
                            AdeSessions.HAND_OFF_TO_PROJECT,
                            AdeSessions.SESSION_OPEN_IN_IDE),
                    commands(header));
        });

        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b1\nb2\nb3\n", "add b");
        Files.writeString(tree.resolve("a.txt"), "one\nTWO\n"); // uncommitted: counted too
        int before = FxTestSupport.callOnFx(header::reads);
        FxTestSupport.runOnFx(() -> {
            for (int i = 0; i < 25; i++) {
                header.changedSoon(); // a burst of writes
            }
        });
        Await.until(() -> onFx(() -> "+4 −1".equals(header.countsText())), "the counts read again");
        Await.until(() -> onFx(header::idle), "no read left to come");
        assertEquals(before + 1, (int) FxTestSupport.callOnFx(header::reads), "one read for the whole burst");

        run(AdeSessions.SESSION_REVIEW);
        assertEquals("diff", FxTestSupport.callOnFx(() -> sessions.sidePanes().shown()), "Review shows the Diff pane");
    }

    @Test
    void aProjectFolderChatsHeaderShowsTheProjectAndItsBranchOnly() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "", false, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "main".equals(header.branchText())), "the branch read");
        FxTestSupport.runOnFx(() -> {
            assertEquals("project", header.projectText());
            assertEquals("", header.baseText(), "no base → branch");
            assertEquals("", header.countsText(), "no counts");
            assertFalse(header.reviewButton().isVisible());
            assertEquals(List.of(AdeSessions.HAND_OFF_TO_WORKTREE, AdeSessions.SESSION_OPEN_IN_IDE), commands(header));
        });
        run(AdeSessions.MERGE);
        assertEquals(tr("ade.back.noWorktree"), echo(), "no way back without a worktree");
    }

    @Test
    void mergeIntoBaseMarksTheChatMergedAndRemembersTheStyle() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "merge-me", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b\n", "add b");
        commitIn(tree, "c.txt", "c\n", "add c");
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.SQUASH);
        });
        run(AdeSessions.MERGE);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).merged() != null), "the chat marked as merged");
        SessionRecord merged = recordOf(sessions, r.id());
        assertEquals(SessionRecord.WayBack.SQUASH, merged.wayBack());
        assertEquals(git(tree, "rev-parse", "HEAD").strip(), merged.mergedHead());
        assertEquals("b\n", Files.readString(project.resolve("b.txt")), "main, checked out in the project, moved");
        assertEquals(1, asked.size());
        AdeWaysBackFlow.Words words = asked.get(0);
        assertTrue(words.styles());
        assertEquals(SessionRecord.WayBack.MERGE, words.style(), "a merge commit until a squash was chosen");
        assertEquals(tr("ade.back.merge.header", "agent/merge-me", "main"), words.header());
        assertTrue(
                words.lines().contains(tr("ade.back.ask.commits", 2)),
                words.lines().toString());
        assertTrue(
                words.lines()
                        .contains(tr(
                                "ade.back.ask.checkedOutClean",
                                "main",
                                project.toRealPath().toString())),
                words.lines().toString());
        Await.until(
                () -> onFx(() -> tr("ade.back.archiveAndRemove")
                        .equals(fx.windowManager.ade().echoActionText())),
                "the echo area offers to archive it and remove its worktree");
        assertEquals(tr("ade.back.squashed", "agent/merge-me", "main", 1), echo());
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(
                () -> onFx(() -> tr("ade.header.merged.squash", "main").equals(header.mergedText())),
                "the header says so");
        List<SessionRecord> all =
                FxTestSupport.callOnFx(() -> sessions.catalog().list());
        assertEquals(
                SessionRecord.WayBack.SQUASH,
                AdeWaysBackFlow.remembered(all, project.toString()),
                "the project's next merge offers a squash first");
    }

    @Test
    void aConflictIsRefusedBeforeAskingAndTheBaseIsUntouched() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "clash", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "a.txt", "one\nagent\n", "agent edits a");
        commitIn(project, "a.txt", "one\nbase\n", "base edits a");
        String mainBefore = git(project, "rev-parse", "main").strip();
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.MERGE);
        });
        run(AdeSessions.MERGE);
        String refusal = tr("ade.back.conflicts", "a.txt");
        Await.until(() -> onFx(() -> refusal.equals(fx.windowManager.ade().echoText())), "the conflict is said");
        run(AdeSessions.CHERRY_PICK);
        String picked = tr("ade.back.pickConflicts", "agent edits a", "a.txt");
        Await.until(() -> onFx(() -> picked.equals(fx.windowManager.ade().echoText())), "the cherry-pick refuses too");
        assertTrue(asked.isEmpty(), "nothing asked");
        assertEquals(mainBefore, git(project, "rev-parse", "main").strip());
        assertEquals("", git(project, "status", "--porcelain").strip());
        assertNull(recordOf(sessions, r.id()).merged());
    }

    @Test
    void aPushGoesToATemporaryBareRemote() throws Exception {
        AdeSessions sessions = openAde();
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(project, "remote", "add", "origin", remote.toString());
        SessionRecord r = start(sessions, "pushed", true, "");
        Path tree = Path.of(r.worktreeFolder());
        Files.writeString(tree.resolve("b.txt"), "b\n"); // uncommitted: committed first, as the title
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> Optional.of(SessionRecord.WayBack.MERGE));
        run(AdeSessions.PUSH);
        String pushed = tr("ade.back.pushed", "agent/pushed", "origin");
        Await.until(() -> onFx(() -> pushed.equals(fx.windowManager.ade().echoText())), "pushed");
        assertEquals(
                git(tree, "rev-parse", "HEAD").strip(),
                git(remote, "rev-parse", "agent/pushed").strip(),
                "the remote has the branch with the committed file");
        assertEquals("", git(tree, "status", "--porcelain").strip());
        assertNull(recordOf(sessions, r.id()).merged(), "a push is no merge");
    }

    @Test
    void handOffMovesTheChatToAWorktreeAndBackWithItsChanges() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "");
        Files.writeString(project.resolve("a.txt"), "one\nmine\n");
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.MERGE);
        });

        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        Await.until(
                () -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null), "the chat moved to a worktree");
        SessionRecord moved = recordOf(sessions, r.id());
        Path tree = Path.of(moved.worktreeFolder());
        String branch = AgentWorktrees.BRANCH_PREFIX + AgentWorktrees.name(tr("ade.session.untitled"));
        assertEquals(branch, moved.branch(), "named from the chat's title");
        assertEquals("main", moved.baseBranch());
        assertEquals(project.toString(), moved.projectFolder(), "it stays under its project");
        assertEquals("one\nmine\n", Files.readString(tree.resolve("a.txt")), "the change moved with it");
        assertEquals("", git(project, "status", "--porcelain").strip(), "and left the project folder");
        assertEquals("", git(project, "stash", "list").strip());
        Await.until(
                () -> onFx(() -> {
                    AdeSessions.Chat chat = sessions.chat(r.id());
                    return chat != null && chat.place != null && tree.equals(chat.place.folder());
                }),
                "the chat goes on in the worktree");
        assertEquals(tr("ade.handoff.toWorktree.header", branch), asked.get(0).header());
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> branch.equals(header.branchText())), "the header follows");
        assertTrue(Files.exists(tree), "made");
        Await.until(() -> onFx(() -> fx.shared.getTrustStore().isTrusted(tree)), "trusted with its trusted project");

        // Back: refused while the project folder has a change of its own.
        Files.writeString(tree.resolve("b.txt"), "b\n");
        Files.writeString(project.resolve("mine.txt"), "mine\n");
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        String dirty = tr("ade.handoff.projectDirty", project.toRealPath().toString(), 1, "mine.txt");
        Await.until(() -> onFx(() -> dirty.equals(fx.windowManager.ade().echoText())), "refused: the project is dirty");
        assertNotNull(recordOf(sessions, r.id()).worktreeFolder(), "still in the worktree");

        Files.delete(project.resolve("mine.txt"));
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() == null), "the chat moved back");
        SessionRecord back = recordOf(sessions, r.id());
        assertNull(back.branch());
        assertNull(back.baseBranch());
        assertEquals("one\nmine\n", Files.readString(project.resolve("a.txt")));
        assertEquals("b\n", Files.readString(project.resolve("b.txt")));
        Await.until(
                () -> onFx(() -> {
                    AdeSessions.Chat chat = sessions.chat(r.id());
                    return chat != null && chat.place != null && project.equals(chat.place.folder());
                }),
                "the chat goes on in the project folder");
        Await.until(
                () -> onFx(() -> tr("ade.handoff.removeWorktree")
                        .equals(fx.windowManager.ade().echoActionText())),
                "the worktree's removal is offered");
        assertTrue(Files.exists(tree), "and not done without asking");
    }

    /**
     * Merge rehearsal 2026-12-09 (#2204 × #2205): the hand off's "takes no prompt until it has moved" guard was in
     * send() only, so a recap reply or a plan card action (sendAfterTurn) reached the agent the hand off then ended.
     */
    @Test
    void aRecapReplyPressedDuringAHandOffWaitsInTheComposer() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "");
        Files.writeString(project.resolve("a.txt"), "one\nmine\n");
        List<Long> sentDuring = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            AdeSessions.Chat chat = sessions.chat(r.id());
            sessions.sendAfterTurn(chat, "too soon"); // a recap reply button, pressed while the hand off runs
            sentDuring.add(chat.transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p
                            && p.text().equals("too soon"))
                    .count());
            return Optional.of(SessionRecord.WayBack.MERGE);
        });
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null), "the chat moved");
        assertEquals(List.of(0L), sentDuring, "no prompt reached the agent the hand off ends");
        assertEquals(
                "too soon", FxTestSupport.callOnFx(() -> sessions.composer().text()), "it waits in the composer");
    }

    @Test
    void handOffIsRefusedForAChatWhoseAgentCannotReopenElsewhere() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "hello #echo");
        Await.until(
                () -> onFx(() -> {
                    SessionRecord now = recordOf(sessions, r.id());
                    return now.acpSessionId() != null && now.status() == SessionRecord.Status.DONE;
                }),
                "the agent answered");
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        assertEquals(tr("status.agent.moveOnlyEditora", AcpAgentRegistry.AgentDef.CLAUDE.displayName()), echo());
        assertNull(recordOf(sessions, r.id()).worktreeFolder());
    }

    @Test
    void eachCommandSaysWhyWhenItDoesNotApply() throws Exception {
        AdeSessions sessions = openAde();
        run(AdeSessions.SESSION_REVIEW);
        assertEquals(tr("ade.session.noneOpen"), echo(), "no chat shown");

        SessionRecord here = start(sessions, "", false, "");
        run(AdeSessions.MERGE);
        assertEquals(tr("ade.back.noWorktree"), echo());
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        assertEquals(tr("ade.handoff.notInWorktree"), echo());

        SessionRecord tree = start(sessions, "w", true, "");
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        assertEquals(tr("status.agent.moveAlready", tree.branch()), echo());
        FxTestSupport.runOnFx(() -> sessions.chat(tree.id()).transcript().add(new TranscriptEvent.Busy(true)));
        run(AdeSessions.CHERRY_PICK);
        assertEquals(tr("ade.back.turnRunning"), echo(), "never while its turn runs");
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        assertEquals(tr("status.agent.moveBusy"), echo());
        FxTestSupport.runOnFx(() -> sessions.chat(tree.id()).transcript().add(new TranscriptEvent.Busy(false)));
        assertNull(recordOf(sessions, here.id()).wayBack(), "nothing went back");
        assertEquals(tree.worktreeFolder(), recordOf(sessions, tree.id()).worktreeFolder(), "nothing moved");
    }

    @Test
    void wordsOfAPushAndAHandOffSayWhatHappens() {
        AdeWaysBack.Plan push = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                Path.of("/r"),
                "agent/x",
                "main",
                "h",
                "b",
                List.of(new AdeWaysBack.Commit("1", "one")),
                List.of(),
                List.of("u.txt"),
                null,
                List.of(),
                "origin",
                "",
                1,
                null);
        AdeWaysBackFlow.Words words = AdeWaysBackFlow.words(push, SessionRecord.WayBack.MERGE, "Fix it");
        assertFalse(words.styles());
        assertEquals(tr("ade.back.push.header", "agent/x", "origin"), words.header());
        assertEquals(
                List.of(
                        tr("ade.back.ask.commits", 1),
                        "  • one",
                        tr("ade.back.ask.uncommitted", 1, "Fix it"),
                        tr("ade.back.ask.pushNew", "agent/x", "origin")),
                words.lines());

        AdeHandOff.ToProject back = new AdeHandOff.ToProject(List.of(), null);
        assertEquals(
                List.of(tr("ade.handoff.ask.noFiles", "agent/x"), tr("ade.handoff.ask.keeps", "agent/x")),
                AdeWaysBackFlow.toProjectWords(back, "agent/x", Path.of("/p")).lines());
        assertEquals("+3 −1", AdeSessionHeader.counts(3, 1, false));
        assertEquals("+3+ −1+", AdeSessionHeader.counts(3, 1, true));
    }

    private static List<String> commands(AdeSessionHeader header) {
        List<String> out = new ArrayList<>();
        for (MenuItem item : header.menu().getItems()) {
            if (item.getUserData() instanceof String id) {
                out.add(id);
            }
        }
        return out;
    }

    static String git(Path dir, String... args) throws Exception {
        return AdeWaysBackTest.git(dir, args);
    }
}
