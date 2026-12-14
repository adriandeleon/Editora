package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.process.ProcessRunner;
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
 * Commit… and the recap's action buttons (gap G3 of docs/ade-ccd-gaps-2026-12-11.md; docs/ade-worktrees.md,
 * "Commit"). The flow on its own, with a host that runs git with the repository's hooks: the drafted message, a file
 * unticked, the commit landing with the edited message on the worktree's branch, Cancel, nothing to commit, a turn
 * that started while the question was up, a file that changed meanwhile and a failing pre-commit hook. Then the real
 * window: Commit… in the header's Branch menu and the Session menu, in a worktree session and a project-folder session,
 * grayed while a turn runs; and the recap's buttons running their commands, each through its own question.
 */
@Tag("fx")
class AdeCommitFxTest {

    @TempDir
    Path dir;

    private final List<String> said = new CopyOnWriteArrayList<>();
    private final List<String> mutations = new CopyOnWriteArrayList<>();
    private @Nullable FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Dialogs.answerWith(null);
        Confirm.answerWith(null);
        List<String> left = FxTestSupport.callOnFx(() -> javafx.stage.Window.getWindows().stream()
                .filter(w -> w.isShowing()
                        && w.getScene() != null
                        && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                .map(w -> String.valueOf(
                        ((javafx.scene.control.DialogPane) w.getScene().getRoot()).getHeaderText()))
                .toList());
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
        assertEquals(List.of(), left, "no dialog left showing for the next test to find");
    }

    // --- the flow ---------------------------------------------------------------------------------------------------

    /** A flow whose host runs git as a user's commit does: the repository's hooks on. */
    private AdeWaysBackFlow flow() {
        AdeWindow.Echo echo = new AdeWindow.Echo() {
            @Override
            public void say(@Nullable String text) {
                if (text != null) {
                    said.add("say:" + text);
                }
            }

            @Override
            public void sayWithAction(String text, String action, Runnable run) {
                said.add("say:" + text);
            }

            @Override
            public void error(String text) {
                said.add("error:" + text);
            }
        };
        return new AdeWaysBackFlow(new AdeWaysBackFlow.Host() {
            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return null;
            }

            @Override
            public void push(
                    Path top, String branch, String upstream, String remote, Consumer<ProcessRunner.Result> done) {
                throw new AssertionError("a commit never pushes");
            }

            @Override
            public void mutate(Path top, String[] args, Consumer<ProcessRunner.Result> done) {
                mutations.add(String.join(" ", args));
                List<String> argv = new ArrayList<>(List.of("git"));
                argv.addAll(List.of(args));
                Thread.ofVirtual().start(() -> {
                    ProcessRunner.Result r = ProcessRunner.run(top, Duration.ofSeconds(60), argv);
                    javafx.application.Platform.runLater(() -> done.accept(r));
                });
            }
        });
    }

    /** A repository on {@code main} with a worktree on {@code agent/task}, three files changed in it. */
    private record Setup(Path repo, Path tree) {}

    private Setup setup() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        write(repo, "a.txt", "one\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        Path tree = dir.resolve("tree");
        git(repo, "worktree", "add", "-q", "-b", "agent/task", tree.toString(), "main");
        write(tree, "a.txt", "one, fixed\n");
        write(tree, "keep.txt", "keep\n");
        write(tree, "left.txt", "left out\n");
        return new Setup(repo, tree);
    }

    /** Runs a commit on the FX thread and waits until the flow is free again; answers what was committed. */
    private AdeWaysBackFlow.@Nullable Committed commit(
            AdeWaysBackFlow flow, Path folder, String title, @Nullable String summary, @Nullable String stillBusy)
            throws Exception {
        AtomicReference<AdeWaysBackFlow.Committed> done = new AtomicReference<>();
        List<String> finished = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(
                () -> flow.commit(folder, title, summary, 0, () -> stillBusy, done::set, () -> finished.add("x")));
        Await.until(() -> onFx(() -> !flow.busy()), "the commit ended");
        assertEquals(List.of("x"), finished, "finished runs once");
        return done.get();
    }

    /** Answers the next question: the draft read, {@code untick} unticked, the message set to {@code message}. */
    private static AtomicReference<String> answerCommit(@Nullable String untick, @Nullable String message) {
        AtomicReference<String> draft = new AtomicReference<>();
        Dialogs.answerWith(asked -> {
            TextArea field = find(asked.dialog().getDialogPane().getContent(), TextArea.class)
                    .get(0);
            draft.set(field.getText());
            for (CheckBox box : find(asked.dialog().getDialogPane().getContent(), CheckBox.class)) {
                assertTrue(box.isSelected(), "every file ticked to start with: " + box.getText());
                if (box.getUserData().equals(untick)) {
                    box.setSelected(false);
                }
            }
            if (message != null) {
                field.setText(message);
            }
            return asked.answer(tr("ade.commit.action"));
        });
        return draft;
    }

    private static <T> List<T> find(@Nullable Node node, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (type.isInstance(node)) {
            out.add(type.cast(node));
        }
        if (node instanceof ScrollPane scroll) {
            out.addAll(find(scroll.getContent(), type));
        } else if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                out.addAll(find(child, type));
            }
        }
        return out;
    }

    @Test
    void theCommitTakesTheTickedFilesWithTheEditedMessageOnTheWorktreesBranch() throws Exception {
        Setup s = setup();
        String main = git(s.repo(), "rev-parse", "main").strip();
        AtomicReference<String> draft = answerCommit("left.txt", "Fix a and keep\n\nEdited by hand.");
        AdeWaysBackFlow.Committed done = commit(
                flow(),
                s.tree(),
                "Fix the first file",
                "I fixed a.txt and added keep.txt. <!-- editora:ask {\"buttons\": []} -->",
                null);
        assertNotNull(done, String.valueOf(said));
        assertEquals("Fix the first file\n\nI fixed a.txt and added keep.txt.", draft.get(), "the draft");
        assertEquals(List.of("a.txt", "keep.txt"), done.answer().files());
        assertEquals(
                "Fix a and keep\n\nEdited by hand.",
                git(s.tree(), "log", "-1", "--format=%B", "agent/task").strip());
        assertEquals(
                "a.txt\nkeep.txt",
                git(s.tree(), "show", "--name-only", "--format=", "agent/task").strip());
        assertEquals("?? left.txt", git(s.tree(), "status", "--porcelain").strip(), "the unticked file stays");
        assertEquals(main, git(s.repo(), "rev-parse", "main").strip(), "the base did not move");
        assertEquals("say:" + tr("ade.commit.done", 2, "agent/task", "Fix a and keep"), said.get(said.size() - 1));
        for (String m : mutations) {
            assertFalse(m.contains("--amend") || m.contains("--no-verify") || m.contains("push"), m);
        }
    }

    /** Commits {@code tree} with Left behind counted by {@code leftBehind}; answers the question's warning, or null. */
    private @Nullable String leftBehindSaid(Path tree, java.util.function.IntSupplier leftBehind) throws Exception {
        AtomicReference<String> warning = new AtomicReference<>();
        AtomicReference<Boolean> commitOn = new AtomicReference<>();
        Dialogs.answerWith(asked -> {
            for (javafx.scene.control.Label l :
                    find(asked.dialog().getDialogPane().getContent(), javafx.scene.control.Label.class)) {
                if (l.getStyleClass().contains("ade-commit-warn")) {
                    warning.set(l.getText());
                }
            }
            javafx.scene.control.ButtonType commit =
                    asked.dialog().getDialogPane().getButtonTypes().get(0);
            commitOn.set(!asked.dialog().getDialogPane().lookupButton(commit).isDisable());
            return asked.answer(tr("ade.commit.action"));
        });
        AtomicReference<AdeWaysBackFlow.Committed> done = new AtomicReference<>();
        AdeWaysBackFlow flow = flow();
        FxTestSupport.runOnFx(() -> flow.commit(tree, "Task", 0, leftBehind, () -> null, done::set, () -> {}));
        Await.until(() -> onFx(() -> !flow.busy()), "the commit ended");
        assertNotNull(done.get(), "Left behind never stops a commit (D6): " + said);
        assertEquals(Boolean.TRUE, commitOn.get(), "Commit is enabled whatever was left behind");
        return warning.get();
    }

    /**
     * T8 of docs/ade-ide-tools.md: the Commit question says how many lines the session's change left behind, as the
     * ship track's Left behind does, counted off the FX thread with the plan. A warning only (D6): Commit stays enabled
     * and commits; none, or a count that fails, says nothing.
     */
    @Test
    void theCommitQuestionSaysWhatTheSessionLeftBehindAndStillCommits() throws Exception {
        Setup s = setup();
        AtomicReference<Thread> countedOn = new AtomicReference<>();
        assertEquals(tr("ade.commit.leftBehind", 3), leftBehindSaid(s.tree(), () -> {
            countedOn.set(Thread.currentThread());
            return 3;
        }));
        Thread fx = FxTestSupport.callOnFx(Thread::currentThread);
        assertFalse(fx == countedOn.get(), "counted off the FX thread");

        write(s.tree(), "more.txt", "more\n");
        assertNull(leftBehindSaid(s.tree(), () -> 0), "nothing left behind: no line");

        write(s.tree(), "again.txt", "again\n");
        assertNull(
                leftBehindSaid(s.tree(), () -> {
                    throw new IllegalStateException("unreadable");
                }),
                "a count that fails is none");
    }

    @Test
    void cancelCommitsNothing() throws Exception {
        Setup s = setup();
        String head = git(s.tree(), "rev-parse", "HEAD");
        Dialogs.answerWith(asked -> null); // closed: Cancel
        assertNull(commit(flow(), s.tree(), "Task", null, null));
        assertEquals("say:" + tr("ade.commit.cancelled"), said.get(said.size() - 1));
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"));
        assertTrue(mutations.isEmpty());
    }

    @Test
    void nothingToCommitIsRefusedWithoutAsking() throws Exception {
        Setup s = setup();
        git(s.tree(), "add", ".");
        git(s.tree(), "commit", "-q", "-m", "all");
        Dialogs.answerWith(asked -> {
            throw new AssertionError("asked with nothing to commit");
        });
        assertNull(commit(flow(), s.tree(), "Task", null, null));
        assertEquals("error:" + tr("ade.commit.nothing", "agent/task"), said.get(said.size() - 1));
    }

    @Test
    void aTurnThatStartedWhileAskingRefusesAndCommitsNothing() throws Exception {
        Setup s = setup();
        String head = git(s.tree(), "rev-parse", "HEAD");
        answerCommit(null, null);
        assertNull(commit(flow(), s.tree(), "Task", null, tr("ade.back.turnRunning")));
        assertEquals("error:" + tr("ade.back.turnRunning"), said.get(said.size() - 1));
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"));
    }

    @Test
    void aFileThatIsNoLongerChangedRefusesTheWholeCommit() throws Exception {
        Setup s = setup();
        String head = git(s.tree(), "rev-parse", "HEAD");
        Dialogs.answerWith(asked -> {
            try {
                git(s.tree(), "checkout", "-q", "--", "a.txt"); // undone while the question was up
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return asked.answer(tr("ade.commit.action"));
        });
        assertNull(commit(flow(), s.tree(), "Task", null, null));
        assertEquals("error:" + tr("ade.commit.changedSinceAsked", "agent/task"), said.get(said.size() - 1));
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"));
        assertTrue(mutations.isEmpty(), "nothing added either");
    }

    @Test
    void aFailingPreCommitHookStopsTheCommitAndItsOutputIsShown() throws Exception {
        Setup s = setup();
        Path hook = s.repo().resolve(".git/hooks/pre-commit");
        Files.createDirectories(hook.getParent());
        Files.writeString(hook, "#!/bin/sh\necho 'lint: a.txt is not formatted' >&2\nexit 1\n", StandardCharsets.UTF_8);
        try {
            Files.setPosixFilePermissions(hook, PosixFilePermissions.fromString("rwxr-xr-x"));
        } catch (UnsupportedOperationException windows) {
            // Git for Windows runs a hook through its sh whatever the file's mode
        }
        String head = git(s.tree(), "rev-parse", "HEAD");
        AdeWaysBackFlow flow = flow();
        List<String> shown = new CopyOnWriteArrayList<>();
        flow.commitFailureShown = shown::add;
        answerCommit(null, null);
        assertNull(commit(flow, s.tree(), "Task", null, null));
        assertEquals(1, shown.size());
        assertTrue(shown.get(0).contains("lint: a.txt is not formatted"), shown.get(0));
        assertEquals("error:" + tr("ade.commit.failed", "agent/task"), said.get(said.size() - 1));
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"), "the hook ran and stopped it: no --no-verify");
    }

    /** The window that shows a failed commit's output: its header names the branch, its text is git's words. */
    @Test
    void theFailureWindowShowsWhatGitAndTheHooksSaid() throws Exception {
        List<Dialogs.Asked> shown = new CopyOnWriteArrayList<>();
        Dialogs.answerWith(asked -> {
            shown.add(asked);
            return null;
        });
        FxTestSupport.runOnFx(() -> AdeCommit.showFailure(null, "agent/task", "lint: a.txt is not formatted"));
        Await.until(() -> !shown.isEmpty(), "shown");
        assertEquals(tr("ade.commit.failed", "agent/task"), shown.get(0).header());
        assertTrue(String.valueOf(shown.get(0).content()).contains("lint: a.txt is not formatted"));
    }

    @Test
    void aSecondCommitWhileOneIsAskedWaits() throws Exception {
        Setup s = setup();
        AdeWaysBackFlow flow = flow();
        List<String> second = new CopyOnWriteArrayList<>();
        Dialogs.answerWith(asked -> {
            flow.commit(s.tree(), "Again", null, 0, () -> null, c -> second.add("committed"), () -> second.add("end"));
            return null;
        });
        assertNull(commit(flow, s.tree(), "Task", null, null));
        assertEquals(List.of("end"), second, "refused, and its finished ran");
        assertTrue(said.contains("say:" + tr("ade.back.underWay")), String.valueOf(said));
    }

    // --- the window
    // ---------------------------------------------------------------------------------------------------

    private Path project;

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

    private SessionRecord start(AdeSessions sessions, String name, boolean worktree) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "", worktree, name));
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

    private FxWindowFixture fx() {
        return java.util.Objects.requireNonNull(fx);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> fx().ade().registry().run(command));
    }

    private String echo() throws Exception {
        return FxTestSupport.callOnFx(() -> fx().ade().echoText());
    }

    /** The subject of {@code rev}'s commit, or "" while git cannot say. */
    private static String subject(Path at, @Nullable String rev) {
        try {
            return git(at, "log", "-1", "--format=%s", String.valueOf(rev)).strip();
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The header's Branch menu row for {@code command} (the breadcrumb chip's menu), gated as it opens. */
    private static MenuItem headerRow(AdeSessions sessions, String command) {
        sessions.header().crumb().getOnShowing().handle(new Event(Menu.ON_SHOWING));
        return sessions.header().crumb().getItems().stream()
                .filter(i -> command.equals(i.getUserData()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no Branch row " + command));
    }

    /** The ADE menu bar's Session row for {@code command}, in its Branch submenu or not. */
    private MenuItem sessionRow(String command) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            MenuBar bar = (MenuBar) fx().ade().stage().getScene().lookup(".ade-menu-bar");
            Menu session = bar.getMenus().stream()
                    .filter(m -> m.getText()
                            .replace("_", "")
                            .equals(tr("ade.menu.session").replace("_", "")))
                    .findFirst()
                    .orElseThrow();
            session.getOnShowing().handle(new Event(Menu.ON_SHOWING));
            String own = AdeChrome.ownTitle(command); // the ADE's own title wins, as in the menu
            String title =
                    own != null ? own : com.editora.editor.MenuTitles.forCommand(command, tr("command." + command));
            List<MenuItem> rows = new ArrayList<>(session.getItems());
            for (MenuItem item : session.getItems()) {
                if (item instanceof Menu sub) {
                    rows.addAll(sub.getItems());
                }
            }
            return rows.stream()
                    .filter(i -> i instanceof CustomMenuItem c
                            && c.getContent().getAccessibleText() != null
                            && c.getContent().getAccessibleText().startsWith(title))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no Session row " + title));
        });
    }

    @Test
    void commitFromTheBranchMenuInAWorktreeSessionLandsOnItsBranchAndReadsTheHeaderAgain() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "commit-me", true);
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "a.txt", "one, fixed\n");
        write(tree, "left.txt", "left\n");
        int reads = FxTestSupport.callOnFx(() -> sessions.header().reads());
        AtomicReference<String> draft = answerCommit("left.txt", "Fix a");
        FxTestSupport.runOnFx(() -> headerRow(sessions, AdeSessions.COMMIT).fire());
        Await.until(() -> subject(tree, r.branch()).equals("Fix a"), "the commit landed");
        assertEquals(AdeSessionList.titleOf(r), draft.get().lines().findFirst().orElse(""), "drafted from the title");
        assertEquals("?? left.txt", git(tree, "status", "--porcelain").strip());
        Await.until(() -> onFx(() -> sessions.header().reads() > reads), "the header read its counts again");
        Await.until(
                () -> onFx(() -> fx().ade().echoText().equals(tr("ade.commit.done", 1, r.branch(), "Fix a"))),
                "it says so");
        assertEquals("first", git(project, "log", "-1", "--format=%s", "main").strip(), "the base did not move");
    }

    /**
     * T8: the window's Commit… says what the branch left behind, read from Git against where the branch left its base
     * (committed lines too), not from what an agent wrote while Editora ran: a session opened again after a restart
     * says the same. A TODO the base already had is not counted.
     */
    @Test
    void commitFromTheWindowSaysWhatTheBranchLeftBehindReadFromGit() throws Exception {
        AdeSessions sessions = openAde();
        write(project, "old.txt", "// TODO already on main\n");
        git(project, "add", ".");
        git(project, "commit", "-q", "-m", "an old TODO");
        SessionRecord r = start(sessions, "left-behind", true);
        Path tree = Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        write(tree, "done.txt", "// FIXME committed on the branch\n");
        git(tree, "add", ".");
        git(tree, "commit", "-q", "-m", "on the branch");
        write(tree, "a.txt", "one\n// TODO uncommitted\n");
        AtomicReference<String> warning = new AtomicReference<>();
        Dialogs.answerWith(asked -> {
            for (javafx.scene.control.Label l :
                    find(asked.dialog().getDialogPane().getContent(), javafx.scene.control.Label.class)) {
                if (l.getStyleClass().contains("ade-commit-warn")) {
                    warning.set(l.getText());
                }
            }
            return null; // Cancel
        });
        FxTestSupport.runOnFx(() -> headerRow(sessions, AdeSessions.COMMIT).fire());
        Await.until(() -> onFx(() -> fx().ade().echoText().equals(tr("ade.commit.cancelled"))), "asked and cancelled");
        assertEquals(tr("ade.commit.leftBehind", 2), warning.get(), "the branch's FIXME and TODO, not main's");
    }

    @Test
    void commitInAProjectFolderSessionCommitsOnTheProjectsBranch() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "", false);
        write(project, "b.txt", "b\n");
        answerCommit(null, "Add b");
        FxTestSupport.runOnFx(() -> {
            MenuItem row = headerRow(sessions, AdeSessions.COMMIT);
            assertFalse(row.isDisable(), "Commit acts in a project-folder session");
        });
        run(AdeSessions.COMMIT);
        Await.until(() -> subject(project, "main").equals("Add b"), "committed");
        assertEquals("", git(project, "status", "--porcelain").strip());
    }

    @Test
    void commitIsGrayedWhileATurnRunsAndSaysWhy() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                com.editora.command.KeymapManager.isMac(), "the macOS system menu bar can only disable a row");
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "busy", true);
        write(Path.of(r.worktreeFolder()), "a.txt", "changed\n");
        FxTestSupport.runOnFx(() -> sessions.chat(r.id()).transcript().add(new TranscriptEvent.Busy(true)));
        MenuItem row = sessionRow(AdeSessions.COMMIT);
        FxTestSupport.runOnFx(() -> {
            assertTrue(row.getStyleClass().contains(MainMenuBar.UNAVAILABLE));
            assertEquals(
                    tr("ade.back.turnRunning"),
                    ((CustomMenuItem) row).getContent().getAccessibleHelp());
            assertTrue(headerRow(sessions, AdeSessions.COMMIT).isDisable(), "the Branch menu's row too");
        });
        Dialogs.answerWith(asked -> {
            throw new AssertionError("asked while the turn runs");
        });
        run(AdeSessions.COMMIT);
        assertEquals(tr("ade.back.turnRunning"), echo());
        FxTestSupport.runOnFx(() -> sessions.chat(r.id()).transcript().add(new TranscriptEvent.Busy(false)));
    }

    /** Ends the shown session's turn with an offer of {@code commands} as its two buttons; answers the buttons. */
    private List<Button> offer(AdeSessions sessions, String id, String first, String second) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            var model = sessions.chat(id).transcript();
            model.add(new TranscriptEvent.UserPrompt("Do it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText("Done. <!-- editora:ask {\"question\": \"Next?\", \"buttons\": ["
                    + "{\"label\": \"A\", \"command\": \"" + first + "\"},"
                    + "{\"label\": \"B\", \"command\": \"" + second + "\"}]} -->"));
            model.add(new TranscriptEvent.Busy(false));
            return sessions.view().turnCards().askButtons();
        });
    }

    @Test
    void theRecapsButtonsRunTheirCommandsEachThroughItsOwnQuestion() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "recap", true);
        write(Path.of(r.worktreeFolder()), "a.txt", "changed\n");
        List<String> asked = new CopyOnWriteArrayList<>();
        Dialogs.answerWith(q -> {
            asked.add(q.title());
            return null; // Cancel
        });
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words.title());
            return Optional.empty();
        });
        List<Button> buttons = offer(sessions, r.id(), AdeSessions.COMMIT, AdeSessions.MERGE);
        assertEquals(
                List.of(tr("ade.header.commit"), tr("ade.recap.action.merge")),
                buttons.stream().map(Button::getText).toList());
        FxTestSupport.runOnFx(() -> buttons.get(0).fire());
        Await.until(() -> asked.contains(tr("ade.commit.title")), "Commit… asked");
        Await.until(() -> onFx(() -> !sessions.waysBack.busy()), "and was cancelled");
        FxTestSupport.runOnFx(() -> buttons.get(1).fire());
        Await.until(() -> asked.contains(tr("ade.back.merge.title")), "Merge into Base… asked");
        Await.until(() -> onFx(() -> !sessions.waysBack.busy()), "and was cancelled");
        assertEquals("", git(project, "status", "--porcelain").strip());
        assertEquals("first", git(project, "log", "-1", "--format=%s", "main").strip(), "nothing moved");

        List<AdeSideSessions.Offer> sideAsked = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.askSideSession = o -> {
            sideAsked.add(o);
            return Optional.empty();
        });
        List<Button> more = offer(sessions, r.id(), AdeSessions.NEW_SIDE_SESSION, AdeSessions.FIX_CHECKS);
        FxTestSupport.runOnFx(() -> more.get(0).fire());
        assertEquals(1, sideAsked.size(), "New Side Session… asked for its brief");
        String noPr = tr("ade.pr.fix.noPr");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.recap.blocked", tr("ade.header.fixChecks"), noPr),
                    more.get(1).getAccessibleHelp());
            more.get(1).fire();
        });
        assertEquals(noPr, echo(), "Fix Checks with no pull request says why");

        // Archive then asks, after counting the worktree off the FX thread, whether to remove it: kept here, and
        // waited for, so its question never opens as a real dialog after this test (one the next test would find).
        List<Confirm.Question> removal = new CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            removal.add(q);
            return false;
        });
        List<Button> last = offer(sessions, r.id(), AdeSessions.ARCHIVE_SESSION, AdeSessions.OPEN_PR);
        FxTestSupport.runOnFx(() -> last.get(0).fire());
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).archived()), "archived, as the menu's Archive");
        Await.until(() -> !removal.isEmpty(), "the worktree's removal asked, as the menu's Archive asks");
        assertEquals(tr("ade.worktree.remove.title"), removal.get(0).title());
    }

    @Test
    void aProjectFolderSessionsMergeButtonIsGrayedWithWhy() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false);
        List<Button> buttons = offer(sessions, r.id(), AdeSessions.MERGE, AdeSessions.COMMIT);
        String why = tr("ade.back.noWorktree");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.recap.blocked", tr("ade.recap.action.merge"), why),
                    buttons.get(0).getAccessibleHelp());
            assertEquals(tr("ade.recap.help.ade.commit"), buttons.get(1).getAccessibleHelp(), "Commit can act");
            assertEquals(why, sessions.unavailable(AdeSessions.RECAP_FIRST), "the recap command grays too");
            buttons.get(0).fire();
        });
        assertEquals(why, echo());
    }
}
