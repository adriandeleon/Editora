package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeCommitTest.write;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review mode in the real window (P8 of docs/ade-redesign-proposals-2026-12-12.md, decision D4): Session: Review Changes
 * lays it over the middle column with the side pane closed and Esc brings the transcript and the pane back; the Diff
 * pane's Open review opens it too; a pane asked for closes it. Its Commit… goes through the session's own commit, its
 * question showing the column's message, and lands on the worktree's branch; Push… and Open PR… gray with the window's
 * reasons (a turn running, a pull request already open) and run the window's flows once they can.
 */
@Tag("fx")
class AdeReviewModeWindowFxTest {

    @TempDir
    Path dir;

    private @Nullable FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Dialogs.answerWith(null);
        FxWindowFixture f = fx;
        if (f != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = f.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            f.dispose();
        }
    }

    private FxWindowFixture fx() {
        return java.util.Objects.requireNonNull(fx);
    }

    /** A trusted Git project with one commit, and the ADE open on it. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        write(project, "a.txt", "one\n");
        git(project, "add", ".");
        git(project, "commit", "-q", "-m", "first");
        FxWindowFixture f = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var st = shared.getSettings();
            st.setKeymap("cua");
            st.setAiEnabled(true);
            st.setAgentSupport(true);
            st.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        fx = f;
        FxTestSupport.runOnFx(() -> f.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> f.ade() != null
                        && f.ade().isBuilt()
                        && f.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) f.ade().content());
    }

    private SessionRecord start(AdeSessions sessions, String name) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "", true, name));
            fx().ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the session started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the session recorded");
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(command));
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static String subject(Path at, @Nullable String rev) {
        try {
            return git(at, "log", "-1", "--format=%s", String.valueOf(rev)).strip();
        } catch (Exception e) {
            return "";
        }
    }

    /** Review mode as it shows, its file list read with {@code files} files. */
    private static AdeReviewMode awaitReview(AdeSessions sessions, int files) throws Exception {
        Await.until(
                () -> onFx(() -> sessions.reviewShown() != null
                        && sessions.reviewShown().files().getItems().size() == files),
                "review mode lists " + files + " file(s)");
        return FxTestSupport.callOnFx(sessions::reviewShown);
    }

    private static boolean inside(Node root, @Nullable Node n) {
        for (Node at = n; at != null; at = at.getParent()) {
            if (at == root) {
                return true;
            }
        }
        return false;
    }

    /** Esc where the keyboard is, through the window's key dispatcher, as a key press goes. FX thread. */
    private static void escAtFocus(Node anyInScene) {
        Node focus = anyInScene.getScene().getFocusOwner();
        javafx.event.Event.fireEvent(
                focus, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    /**
     * Review mode and the start screen over a session (P5) share the middle column, one at a time. New Session from
     * review mode closes it and the start screen shows (review mode hid the column the screen covers, so the screen was
     * there but unseen); Esc then goes back to the transcript. Review from the start screen puts the screen away first,
     * so Esc from review mode goes back to the transcript, not to a start screen left under it.
     */
    @Test
    void reviewModeAndTheStartScreenOverASessionTakeTheMiddleColumnInTurn() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "cover-me");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        FxTestSupport.runOnFx(() -> sessions.askNewSession = null); // New Session shows the start screen again

        // Review mode, then New Session: the start screen takes over.
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 1);
        run(AdeSessions.NEW_SESSION);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            assertNull(sessions.reviewShown(), "New Session closes review mode");
            assertFalse(fx().ade().reviewing());
            assertNull(mode.view().getParent());
            assertTrue(screen.covering(), "the start screen covers the session");
            assertTrue(
                    screen.isVisible()
                            && screen.getScene() != null
                            && screen.getParent().isVisible(),
                    "seen");
            assertTrue(inside(screen, screen.getScene().getFocusOwner()), "the keyboard in its field");
            escAtFocus(screen);
            assertFalse(screen.covering(), "Esc puts the start screen away");
            assertNull(screen.getScene(), "the transcript is back in its place");
            assertNull(sessions.reviewShown(), "and review mode stays closed");
        });

        // The start screen, then Review: review mode takes over, and Esc goes back to the transcript.
        run(AdeSessions.NEW_SESSION);
        FxTestSupport.runOnFx(() -> assertTrue(sessions.startScreen().covering()));
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode again = awaitReview(sessions, 1);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            assertFalse(screen.covering(), "Review puts the start screen away");
            assertNull(screen.getScene());
            assertTrue(inside(again.view(), again.view().getScene().getFocusOwner()), "the keyboard in review mode");
            escAtFocus(again.view());
            assertNull(sessions.reviewShown(), "Esc leaves review mode");
            assertFalse(screen.covering(), "to the transcript, not to the start screen");
            assertNull(screen.getScene());
        });
    }

    /**
     * A turn footer's file chip (P2) selects its file in the diff after the turn's Review. Since P8 that Review opens
     * review mode, not the Diff pane, and the chip selected nothing: it looked for a shown Diff pane only.
     */
    @Test
    void aFileChipSelectsItsFileInReviewModesDiff() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "chip-me");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        write(tree, "new.txt", "new\n");
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 2);
        Path wanted = tree.resolve("new.txt").toAbsolutePath().normalize();
        FxTestSupport.runOnFx(() -> sessions.sidePanes().selectFile(wanted));
        Await.until(
                () -> onFx(
                        () -> mode.diff().list().getSelectionModel().getSelectedItem() instanceof AdeDiffPane.FileRow f
                                && f.file().equals(wanted)),
                "the chip's file selected in review mode's diff");
    }

    /**
     * C opens the comment field focused, so what is typed next goes into it. It asked for the focus one runnable later,
     * before the list had laid the field into its cell and given it a skin, and the focus stayed on the list: the
     * typed comment went nowhere and Ctrl+Enter stored nothing (seen in the P8 screenshot run).
     */
    @Test
    void cOpensTheCommentFieldWithTheFocusInIt() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "comment-me");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 1);
        Await.until(
                () -> onFx(() -> mode.diff().rows().stream().anyMatch(row -> row instanceof AdeDiffPane.HunkRow)),
                "the hunk listed");
        FxTestSupport.runOnFx(() -> {
            var list = mode.diff().list();
            for (int i = 0; i < list.getItems().size(); i++) {
                if (list.getItems().get(i) instanceof AdeDiffPane.HunkRow) {
                    list.getSelectionModel().select(i);
                    break;
                }
            }
            list.requestFocus();
            javafx.event.Event.fireEvent(
                    list, new KeyEvent(KeyEvent.KEY_PRESSED, "c", "c", KeyCode.C, false, false, false, false));
            assertNotNull(mode.diff().commentField(), "C opens the comment field");
        });
        Await.until(
                () -> onFx(() -> {
                    TextArea field = mode.diff().commentField();
                    return field != null
                            && field.getScene() != null
                            && field.getScene().getFocusOwner() == field;
                }),
                "the comment field has the focus");
    }

    @Test
    void reviewLaysReviewModeOverTheMiddleColumnAndEscBringsTheTranscriptAndThePaneBack() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "review-me");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        write(tree, "new.txt", "new\n");
        run(AdeWindow.paneCommand("diff"));
        FxTestSupport.runOnFx(() -> assertEquals("diff", fx().ade().paneShown()));

        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 2);
        FxTestSupport.runOnFx(() -> {
            assertTrue(fx().ade().reviewing());
            assertNull(fx().ade().paneShown(), "the side pane closes while review mode shows");
            assertTrue(inside(sessions.center(), mode.view()), "in the middle column");
            assertEquals(mode.view(), sessions.focusedCenter(), "the region the focus cycle enters");
            assertTrue(inside(mode.view(), mode.view().getScene().getFocusOwner()), "the focus goes into review mode");
            // Esc where the focus is (the diff's list), through the window's key dispatcher, as a key press goes.
            Node focus = mode.view().getScene().getFocusOwner();
            javafx.event.Event.fireEvent(
                    focus, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(sessions.reviewShown(), "Esc goes back");
            assertFalse(fx().ade().reviewing());
            assertEquals("diff", fx().ade().paneShown(), "the Diff pane is back as it was");
            assertNull(mode.view().getParent(), "review mode left the middle column");
        });

        // The Diff pane's Open review opens it too; a pane asked for closes it and shows that pane.
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane diff = (AdeDiffPane) sessions.sidePanes().pane("diff");
            assertNotNull(diff);
            diff.openReviewButton().fire();
            assertNotNull(sessions.reviewShown(), "Open review opens review mode");
            fx().ade().registry().run(AdeWindow.paneCommand("files"));
            assertNull(sessions.reviewShown(), "a pane asked for closes review mode");
            assertEquals("files", fx().ade().paneShown());
        });

        // Session: Review Changes again toggles it: open, then back.
        run(AdeSessions.SESSION_REVIEW);
        FxTestSupport.runOnFx(() -> assertNotNull(sessions.reviewShown()));
        run(AdeSessions.SESSION_REVIEW);
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.reviewShown());
            assertEquals("files", fx().ade().paneShown());
        });
    }

    @Test
    void commitInReviewModeAsksWithTheColumnsMessageAndLandsOnTheBranch() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "commit-in-review");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 1);
        AtomicReference<String> asked = new AtomicReference<>();
        Dialogs.answerWith(question -> {
            TextArea field = (TextArea) question.dialog().getDialogPane().lookup(".text-area");
            asked.set(field == null ? null : field.getText());
            return question.answer(tr("ade.commit.action"));
        });
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    mode.message().getText().startsWith(AdeSessionList.titleOf(r)),
                    "drafted from the session's title: " + mode.message().getText());
            mode.message().setText("Fix a, from review mode");
            mode.commitButton().fire();
        });
        Await.until(() -> subject(tree, r.branch()).equals("Fix a, from review mode"), "the commit landed");
        assertEquals("Fix a, from review mode", asked.get(), "the question shows the column's message");
        assertEquals("", git(tree, "status", "--porcelain").strip());
        assertEquals("first", git(project, "log", "-1", "--format=%s", "main").strip(), "the base did not move");
        Await.until(
                () -> onFx(() -> sessions.header().track().step() == AdeShipTrack.Step.COMMITTED),
                "the ship track says Committed");
    }

    @Test
    void pushAndOpenPrGrayWithTheWindowsReasonsAndRunItsFlows() throws Exception {
        AdeSessions sessions = openAde();
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(project, "remote", "add", "origin", remote.toString());
        SessionRecord r = start(sessions, "pushed");
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "b.txt", "b\n");
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 1);
        // The header read its counts when the session was shown, maybe before b.txt was written, and reads again only
        // when the agent writes or a turn ends: read now, so the track is at Review on every machine.
        FxTestSupport.runOnFx(() -> sessions.header().refresh());
        Await.until(
                () -> onFx(() -> sessions.header().track().step() == AdeShipTrack.Step.REVIEW),
                "the header counted b.txt: the track says Review");

        // A turn starts as a prompt starts it (AdeChatLifecycle): the record says Working, the transcript is busy.
        // The track follows the record's status, as the state pill does; Push and Commit follow the transcript.
        FxTestSupport.runOnFx(() -> {
            sessions.update(r.id(), now -> now.withStatus(SessionRecord.Status.WORKING));
            sessions.chat(r.id()).transcript().add(new TranscriptEvent.Busy(true));
        });
        FxTestSupport.runOnFx(() -> {
            assertTrue(mode.pushButton().isDisabled(), "no push while a turn runs");
            assertTrue(mode.commitButton().isDisabled(), "no commit while a turn runs");
            assertEquals(tr("ade.back.turnRunning"), mode.whyShown());
        });
        Await.until(
                () -> onFx(() -> sessions.header().track().step() == AdeShipTrack.Step.WORKING),
                "the track says Working");
        FxTestSupport.runOnFx(() -> {
            sessions.chat(r.id()).transcript().add(new TranscriptEvent.Busy(false));
            sessions.update(r.id(), now -> now.withStatus(SessionRecord.Status.DONE));
        });
        FxTestSupport.runOnFx(() -> {
            assertFalse(mode.pushButton().isDisabled(), "the turn ended: Push can act");
            assertFalse(mode.openPrButton().isDisabled());
        });
        Await.until(
                () -> onFx(() -> sessions.header().track().step() == AdeShipTrack.Step.REVIEW),
                "the turn ended: the track is back at Review");

        FxTestSupport.runOnFx(() -> {
            sessions.waysBack.answer = words -> Optional.of(SessionRecord.WayBack.MERGE);
            mode.pushButton().fire();
        });
        String pushed = tr("ade.back.pushed", r.branch(), "origin");
        Await.until(() -> onFx(() -> pushed.equals(fx().ade().echoText())), "pushed through the session's flow");
        assertEquals(
                git(tree, "rev-parse", "HEAD").strip(),
                git(remote, "rev-parse", r.branch()).strip(),
                "the remote has the branch, the file committed first");

        FxTestSupport.runOnFx(() -> sessions.update(r.id(), now -> now.withPullRequest(12, "github")));
        Await.until(() -> onFx(() -> mode.openPrButton().isDisabled()), "Open PR grays once a PR is open");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.pr.open.exists", AdePr.mark(com.editora.github.Forge.GITHUB, 12)), mode.whyShown());
            List<String> before = List.copyOf(fx().ade().echoText().lines().toList());
            mode.openPrButton().fire();
            assertEquals(before, fx().ade().echoText().lines().toList(), "a grayed Open PR runs nothing");
        });
    }

    /**
     * A session in its project folder, on a branch its agent made: review mode's Push can act (it was grayed with "no
     * worktree branch to merge, cherry-pick or push", which read as if Commit and Open PR could not act either), and
     * pushes the branch the folder has checked out, the uncommitted files committed first.
     */
    @Test
    void pushInReviewModePushesAProjectFolderSessionsCheckedOutBranch() throws Exception {
        AdeSessions sessions = openAde();
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(project, "remote", "add", "origin", remote.toString());
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "", false, "here"));
            fx().ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the session started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the session recorded");
        assertNull(recordOf(sessions, id).worktreeFolder(), "it works in its project folder");
        git(project, "switch", "-q", "-c", "feature/places");
        write(project, "a.txt", "one, fixed\n");
        run(AdeSessions.SESSION_REVIEW);
        AdeReviewMode mode = awaitReview(sessions, 1);
        FxTestSupport.runOnFx(() -> {
            assertFalse(mode.pushButton().isDisabled(), "Push can act: " + mode.whyShown());
            assertFalse(mode.commitButton().isDisabled());
            assertFalse(mode.openPrButton().isDisabled());
            assertEquals("", mode.whyShown(), "no reason under the buttons");
        });
        FxTestSupport.runOnFx(() -> {
            sessions.waysBack.answer = words -> Optional.of(SessionRecord.WayBack.MERGE);
            mode.pushButton().fire();
        });
        String pushed = tr("ade.back.pushed", "feature/places", "origin");
        Await.until(() -> onFx(() -> pushed.equals(fx().ade().echoText())), "pushed through the session's flow");
        assertEquals(
                git(project, "rev-parse", "HEAD").strip(),
                git(remote, "rev-parse", "feature/places").strip(),
                "the remote has the branch, the file committed first");
        assertEquals("", git(project, "status", "--porcelain").strip());

        FxTestSupport.runOnFx(() -> {
            // Merge and Cherry-pick still need a worktree branch.
            assertEquals(tr("ade.back.noWorktree"), sessions.unavailable(AdeSessions.MERGE));
            assertNull(sessions.unavailable(AdeSessions.PUSH));
        });
    }
}
