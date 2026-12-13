package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.stage.Window;

import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AdeWaysBackTest.git;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AdeWaysBackFlow} on its own, with a host that records what it says: a refusal, Cancel, a land that fails
 * after the worktree's files were committed, a git that throws, a push that fails or whose commit fails, a second
 * way back while one runs, and the Hand off flows' refusals, Cancel and failures. Each ends with the flow free again
 * and its {@code finished} run once.
 */
@Tag("fx")
@Tag("windows-fx")
class AdeWaysBackFlowFxTest {

    @TempDir
    Path dir;

    /** What the flow said, as {@code say:…} and {@code error:…}. */
    private final List<String> said = new CopyOnWriteArrayList<>();
    /** What the host's push answers. */
    private ProcessRunner.Result pushAnswer = new ProcessRunner.Result(0, "", "");

    private final List<String> pushes = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private AdeWaysBackFlow flow(AdeWorktrees.Git git, @Nullable Optional<SessionRecord.WayBack> answer) {
        AdeWindow.Echo echo = new AdeWindow.Echo() {
            @Override
            public void say(@Nullable String text) {
                said.add("say:" + text);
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
        AdeWaysBackFlow flow = new AdeWaysBackFlow(new AdeWaysBackFlow.Host() {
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
                pushes.add(branch + "→" + remote);
                done.accept(pushAnswer);
            }

            @Override
            public void mutate(Path top, String[] args, Consumer<ProcessRunner.Result> done) {
                throw new AssertionError("no way back runs a user's git command");
            }
        });
        flow.git = git;
        flow.answer = answer == null ? null : words -> answer;
        return flow;
    }

    /** The system's git, except that a command {@code failing} matches fails without running. */
    private static AdeWorktrees.Git failing(Predicate<String> failing) {
        return (at, slow, env, args) -> failing.test(String.join(" ", args))
                ? new ProcessRunner.Result(128, "", "fatal: injected failure")
                : AdeWorktrees.SYSTEM.run(at, slow, env, args);
    }

    private static SessionRecord record(AdeWaysBackGitFailureTest.Setup s) {
        return SessionRecord.create("claude", s.repo().toString(), "Task", 1L)
                .withWorktree(s.tree().toString(), "agent/task", "main");
    }

    /** Runs a way back on the FX thread and waits until the flow is free again; answers what landed. */
    private AdeWaysBack.@Nullable Done wayBack(
            AdeWaysBackFlow flow, AdeWaysBackGitFailureTest.Setup s, AdeWaysBack.Kind kind) throws Exception {
        AtomicReference<AdeWaysBack.Done> landed = new AtomicReference<>();
        FxTestSupport.runOnFx(() ->
                flow.wayBack(record(s), kind, s.tree(), SessionRecord.WayBack.MERGE, went -> landed.set(went.done())));
        Await.until(() -> onFx(() -> !flow.busy()), "the way back ended");
        return landed.get();
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String last() {
        return said.isEmpty() ? "" : said.get(said.size() - 1);
    }

    @Test
    void aRefusedPlanSaysWhyInRedAndAsksNothing(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null); // a question would fail the test: it has no window
        git(s.tree(), "switch", "-q", "--detach");
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.MERGE));
        assertEquals("error:" + tr("ade.back.notOnBranch", s.tree().toRealPath().toString(), "agent/task"), last());
    }

    @Test
    void cancelChangesNothing(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        String main = git(s.repo(), "rev-parse", "main");
        assertNull(wayBack(flow(AdeWorktrees.SYSTEM, Optional.empty()), s, AdeWaysBack.Kind.CHERRY_PICK));
        assertEquals("say:" + tr("ade.back.cancelled"), last());
        assertEquals(main, git(s.repo(), "rev-parse", "main"));
    }

    @Test
    void aLandThatFailsAfterCommittingTheWorktreesFilesSaysTheyStayCommitted(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        String main = git(s.repo(), "rev-parse", "main");
        AdeWaysBackFlow flow = flow(failing(a -> a.contains("--ff-only")), Optional.of(SessionRecord.WayBack.SQUASH));
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.MERGE));
        assertTrue(last().startsWith("error:"), last());
        assertTrue(last().contains("agent/task"), "names the branch the files stay on: " + last());
        assertEquals(main, git(s.repo(), "rev-parse", "main"), "the base did not move");
        assertEquals("", git(s.tree(), "status", "--porcelain").strip(), "the worktree's files were committed");
    }

    @Test
    void aGitThatThrowsIsSaidAndFreesTheFlow(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        AdeWorktrees.Git broken = (at, slow, env, args) -> {
            throw new IllegalStateException("git went away");
        };
        assertNull(wayBack(flow(broken, null), s, AdeWaysBack.Kind.MERGE));
        assertTrue(last().startsWith("error:") && last().contains("git went away"), last());
    }

    @Test
    void aPushCommitsTheWorktreesFilesFirstAndSaysWhenItFails(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        Path remote = Files.createDirectories(d.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(s.repo(), "remote", "add", "origin", remote.toString());
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, Optional.of(SessionRecord.WayBack.MERGE));

        pushAnswer = new ProcessRunner.Result(1, "", "rejected");
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.PUSH));
        assertEquals(List.of("agent/task→origin"), pushes);
        assertEquals("", git(s.tree(), "status", "--porcelain").strip(), "committed before the push");
        assertEquals("error:" + tr("ade.back.pushFailed", "agent/task", "rejected"), last());

        pushAnswer = new ProcessRunner.Result(0, "", "");
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.PUSH));
        assertEquals("say:" + tr("ade.back.pushed", "agent/task", "origin"), last());
    }

    @Test
    void aTurnThatStartsWhileTheQuestionIsOpenRefusesAndMovesNothing(@TempDir Path d) throws Exception {
        // ADE full review 2026-12-10, W1: the busy check is made again after the question.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        String main = git(s.repo(), "rev-parse", "main");
        String head = git(s.tree(), "rev-parse", "HEAD");
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, Optional.of(SessionRecord.WayBack.MERGE));
        AtomicReference<AdeWaysBack.Done> landed = new AtomicReference<>();
        List<String> ended = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> flow.wayBack(
                record(s),
                AdeWaysBack.Kind.MERGE,
                s.tree(),
                SessionRecord.WayBack.MERGE,
                () -> tr("ade.back.turnRunning"),
                went -> landed.set(went.done()),
                () -> ended.add("ended")));
        Await.until(() -> onFx(() -> !flow.busy()), "the way back ended");
        assertNull(landed.get());
        assertEquals("error:" + tr("ade.back.turnRunning"), last());
        assertEquals(List.of("ended"), ended, "finished runs once");
        assertEquals(main, git(s.repo(), "rev-parse", "main"), "the base did not move");
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"), "nothing was committed");
    }

    @Test
    void filesWrittenWhileTheQuestionIsOpenRefuseTheLanding(@TempDir Path d) throws Exception {
        // W1, scenario B: what lands is what the question showed, or nothing.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        String main = git(s.repo(), "rev-parse", "main");
        String head = git(s.tree(), "rev-parse", "HEAD");
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        flow.answer = words -> {
            try {
                Files.writeString(s.tree().resolve("half.txt"), "a turn wrote this\n");
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return Optional.of(SessionRecord.WayBack.MERGE);
        };
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.MERGE));
        assertEquals("error:" + tr("ade.back.changedSinceAsked", "agent/task"), last());
        assertEquals(main, git(s.repo(), "rev-parse", "main"), "the base did not move");
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"), "nothing was committed");
    }

    @Test
    void anUncommittedFileEditedWhileAskedRefusesThePush(@TempDir Path d) throws Exception {
        // W1, scenario A: the same paths with other text are a change too.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        Path remote = Files.createDirectories(d.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(s.repo(), "remote", "add", "origin", remote.toString());
        String head = git(s.tree(), "rev-parse", "HEAD");
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        flow.answer = words -> {
            try {
                Files.writeString(s.tree().resolve("a.txt"), "one\nTWO, and more\nthree\n");
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return Optional.of(SessionRecord.WayBack.MERGE);
        };
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.PUSH));
        assertEquals("error:" + tr("ade.back.changedSinceAsked", "agent/task"), last());
        assertEquals(List.of(), pushes, "nothing was pushed");
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"), "nothing was committed");
    }

    @Test
    void theCommitMessageEditedInTheQuestionIsTheOneCommitted(@TempDir Path d) throws Exception {
        // ADE UI/UX review 2026-12-11, W16: the session's title ("Task", the first prompt as typed) was the message
        // of the commit made first and of a squash, with no way to change it.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        flow.answerEdited = words -> {
            asked.add(words);
            return Optional.of(new AdeWaysBackFlow.Answer(SessionRecord.WayBack.SQUASH, "Uppercase the second line"));
        };
        AdeWaysBack.Done done = wayBack(flow, s, AdeWaysBack.Kind.MERGE);
        assertTrue(done != null && done.ok(), last());
        assertEquals("Task", asked.getFirst().message(), "prefilled with the session's title");
        assertEquals(
                "Uppercase the second line",
                git(s.tree(), "log", "-1", "--format=%s").strip(),
                "the worktree's uncommitted files, committed with it");
        assertEquals(
                "Uppercase the second line",
                git(s.repo(), "log", "-1", "--format=%s", "main").strip(),
                "the squash's commit starts with it");
    }

    @Test
    void aPushCommitsWithTheEditedMessageAndAMessageLeftBlankIsTheDefault(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        Path remote = Files.createDirectories(d.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(s.repo(), "remote", "add", "origin", remote.toString());
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        flow.answerEdited = words -> Optional.of(new AdeWaysBackFlow.Answer(words.style(), "  "));
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.PUSH));
        assertEquals(List.of("agent/task→origin"), pushes);
        assertEquals(
                tr("ade.back.commitMessage"),
                git(s.tree(), "log", "-1", "--format=%s").strip());
    }

    @Test
    void anEditedMessageStillRefusesWhenTheWorktreeChangedWhileAsked(@TempDir Path d) throws Exception {
        // W1 holds with W16: what is committed is what the question showed, or nothing.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        String main = git(s.repo(), "rev-parse", "main");
        String head = git(s.tree(), "rev-parse", "HEAD");
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        flow.answerEdited = words -> {
            try {
                Files.writeString(s.tree().resolve("late.txt"), "a turn wrote this\n");
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return Optional.of(new AdeWaysBackFlow.Answer(SessionRecord.WayBack.MERGE, "Edited"));
        };
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.MERGE));
        assertEquals("error:" + tr("ade.back.changedSinceAsked", "agent/task"), last());
        assertEquals(main, git(s.repo(), "rev-parse", "main"), "the base did not move");
        assertEquals(head, git(s.tree(), "rev-parse", "HEAD"), "nothing was committed");
    }

    @Test
    void theQuestionsMessageFieldIsWhatIsCommittedAndWaitsForTheSquashOnAMergeCommit(@TempDir Path d) throws Exception {
        // W16 through the real question: its field, filled in with the title, edited, and the style picked.
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        git(s.tree(), "add", ".");
        git(s.tree(), "commit", "-q", "-m", "the agent's own commit"); // nothing uncommitted: the field is a squash's
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, null);
        List<Boolean> disabledOnMergeCommit = new ArrayList<>();
        try {
            Dialogs.answerWith(asked -> {
                javafx.scene.Node content = asked.dialog().getDialogPane().getContent();
                javafx.scene.control.TextArea field = (javafx.scene.control.TextArea) content.lookup(".text-area");
                assertEquals("Task", field.getText(), "prefilled with the session's title");
                disabledOnMergeCommit.add(field.isDisabled());
                javafx.scene.control.RadioButton squash =
                        (javafx.scene.control.RadioButton) content.lookupAll(".radio-button").stream()
                                .filter(n -> n instanceof javafx.scene.control.RadioButton r
                                        && r.getText().equals(tr("ade.back.style.squash")))
                                .findFirst()
                                .orElseThrow();
                squash.setSelected(true);
                assertFalse(field.isDisabled(), "a squash uses the message");
                field.setText("Bring the task back");
                return asked.answer(tr("ade.back.merge.action"));
            });
            AdeWaysBack.Done done = wayBack(flow, s, AdeWaysBack.Kind.MERGE);
            assertTrue(done != null && done.ok(), last());
        } finally {
            Dialogs.answerWith(null);
        }
        assertEquals(List.of(true), disabledOnMergeCommit, "a merge commit has its own message: the field waits");
        assertEquals(
                "Bring the task back",
                git(s.repo(), "log", "-1", "--format=%s", "main").strip());
    }

    @Test
    void theQuestionAsksForAMessageOnlyWhenOneIsUsed() {
        Path top = Path.of("/r/tree");
        List<AdeWaysBack.Commit> one = List.of(new AdeWaysBack.Commit("s", "change"));
        AdeWaysBack.Plan clean = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.MERGE,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                one,
                List.of("a.txt"),
                List.of(),
                null,
                List.of(),
                "",
                "",
                0,
                null);
        AdeWaysBackFlow.Words merge = AdeWaysBackFlow.words(clean, SessionRecord.WayBack.MERGE, "Fix it");
        assertEquals("Fix it", merge.message());
        assertTrue(merge.messageOnSquash(), "nothing uncommitted: only a squash uses the message");
        AdeWaysBack.Plan pick = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.CHERRY_PICK,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                one,
                List.of("a.txt"),
                List.of(),
                null,
                List.of(),
                "",
                "",
                0,
                null);
        assertNull(
                AdeWaysBackFlow.words(pick, SessionRecord.WayBack.MERGE, "Fix it")
                        .message(),
                "nothing to commit");
        AdeWaysBack.Plan push = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                one,
                List.of(),
                List.of(),
                null,
                List.of(),
                "origin",
                "",
                1,
                null);
        assertNull(
                AdeWaysBackFlow.words(push, SessionRecord.WayBack.MERGE, "Fix it")
                        .message(),
                "nothing to commit");
    }

    @Test
    void aPushNamesTheFilesItCommitsFirst() {
        // W11: named one per line (at most LISTED_FILES), not only counted.
        List<String> files = new ArrayList<>();
        for (int i = 0; i < AdeWaysBackFlow.LISTED_FILES + 3; i++) {
            files.add("f" + i + ".txt");
        }
        files.set(7, "credentials.json");
        AdeWaysBack.Plan push = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                Path.of("/r"),
                "agent/t",
                "main",
                "b",
                "m",
                List.of(),
                List.of(),
                files,
                null,
                List.of(),
                "origin",
                "",
                0,
                null);
        List<String> lines =
                AdeWaysBackFlow.words(push, SessionRecord.WayBack.MERGE, "T").lines();
        assertTrue(lines.contains("  • credentials.json"), lines.toString());
        assertTrue(lines.contains("  " + tr("ade.back.ask.moreCommits", 3)), lines.toString());
        assertEquals(
                AdeWaysBackFlow.LISTED_FILES,
                lines.stream().filter(l -> l.startsWith("  • ")).count());
    }

    @Test
    void aPushWhoseCommitFailsPushesNothing(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        Path remote = Files.createDirectories(d.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(s.repo(), "remote", "add", "origin", remote.toString());
        AdeWaysBackFlow flow = flow(failing(a -> a.startsWith("commit -q")), Optional.of(SessionRecord.WayBack.MERGE));
        assertNull(wayBack(flow, s, AdeWaysBack.Kind.PUSH));
        assertEquals(List.of(), pushes);
        assertEquals("error:" + tr("ade.back.commitFailed", "agent/task"), last());
    }

    @Test
    void aSecondWayBackWhileOneRunsIsRefusedAndItsFinishedStillRuns(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        AdeWaysBackFlow flow = flow(AdeWorktrees.SYSTEM, Optional.empty());
        List<String> finished = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            flow.wayBack(record(s), AdeWaysBack.Kind.MERGE, s.tree(), SessionRecord.WayBack.MERGE, went -> {});
            flow.handOffToProject(s.tree(), "agent/task", s.repo(), m -> {}, () -> finished.add("second"));
            assertEquals("say:" + tr("ade.back.underWay"), last());
            assertEquals(List.of("second"), finished);
        });
        Await.until(() -> onFx(() -> !flow.busy()), "the first ended");
    }

    /** Runs a hand off on the FX thread and waits until its {@code finished} ran; answers where it moved. */
    private @Nullable Path handOff(AdeWaysBackFlow flow, boolean toWorktree, AdeWaysBackGitFailureTest.Setup s)
            throws Exception {
        AtomicReference<Path> moved = new AtomicReference<>();
        List<String> finished = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> {
            if (toWorktree) {
                flow.handOffToWorktree(s.repo(), "Move me", m -> moved.set(m.folder()), () -> finished.add("done"));
            } else {
                flow.handOffToProject(
                        s.tree(), "agent/task", s.repo(), m -> moved.set(m.folder()), () -> finished.add("done"));
            }
        });
        Await.until(() -> onFx(() -> !flow.busy()), "the hand off ended");
        assertEquals(List.of("done"), finished, "finished runs once, however it ends");
        return moved.get();
    }

    @Test
    void handOffToAWorktreeRefusedCancelledFailedAndDone(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        Path plain = Files.createDirectories(d.resolve("plain"));
        AdeWaysBackFlow refused = flow(AdeWorktrees.SYSTEM, null);
        FxTestSupport.runOnFx(() -> refused.handOffToWorktree(plain, "Move me", m -> {}, () -> {}));
        Await.until(() -> onFx(() -> !refused.busy()), "refused");
        assertTrue(last().startsWith("error:"), last());

        assertNull(handOff(flow(AdeWorktrees.SYSTEM, Optional.empty()), true, s));
        assertEquals("say:" + tr("ade.back.cancelled"), last());

        assertNull(handOff(
                flow(failing(a -> a.startsWith("worktree add")), Optional.of(SessionRecord.WayBack.MERGE)), true, s));
        assertTrue(last().startsWith("error:"), last());
        assertEquals("keep, edited\n", Files.readString(s.repo().resolve("keep.txt")), "the change stayed");

        Path moved = handOff(flow(AdeWorktrees.SYSTEM, Optional.of(SessionRecord.WayBack.MERGE)), true, s);
        assertTrue(moved != null && "keep, edited\n".equals(Files.readString(moved.resolve("keep.txt"))));
    }

    @Test
    void handOffToTheProjectRefusedCancelledFailedAndDone(@TempDir Path d) throws Exception {
        var s = AdeWaysBackGitFailureTest.setup(d, true);
        assertNull(handOff(flow(AdeWorktrees.SYSTEM, null), false, s), "the project folder is not clean");
        assertTrue(last().startsWith("error:"), last());
        git(s.repo(), "checkout", "-q", "--", "keep.txt");

        assertNull(handOff(flow(AdeWorktrees.SYSTEM, Optional.empty()), false, s));
        assertEquals("say:" + tr("ade.back.cancelled"), last());

        assertNull(handOff(
                flow(failing(a -> a.startsWith("read-tree")), Optional.of(SessionRecord.WayBack.MERGE)), false, s));
        assertTrue(last().startsWith("error:"), last());
        assertEquals("", git(s.repo(), "status", "--porcelain").strip(), "the project is as it was");

        assertEquals(s.repo(), handOff(flow(AdeWorktrees.SYSTEM, Optional.of(SessionRecord.WayBack.MERGE)), false, s));
        assertEquals("c\n", Files.readString(s.repo().resolve("c.txt")));
    }

    @Test
    void theQuestionsWordsForEachCase() {
        Path top = Path.of("/r/tree");
        List<AdeWaysBack.Commit> ten = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(new AdeWaysBack.Commit("sha" + i, "change " + i));
        }
        AdeWaysBack.Plan merge = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.MERGE,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                ten,
                List.of("a.txt"),
                List.of("x.txt"),
                Path.of("/r"),
                List.of("y.txt"),
                "",
                "",
                0,
                null);
        AdeWaysBackFlow.Words words = AdeWaysBackFlow.words(merge, SessionRecord.WayBack.SQUASH, " ");
        assertTrue(words.styles());
        assertEquals(SessionRecord.WayBack.SQUASH, words.style());
        assertEquals(tr("ade.back.ask.commits", 10), words.lines().get(0));
        assertTrue(words.lines().contains("  " + tr("ade.back.ask.moreCommits", 2)));
        assertTrue(words.lines().contains(tr("ade.back.ask.uncommitted", 1)));
        assertEquals(tr("ade.back.commitMessage"), words.message(), "a blank title: the default message, editable");
        assertFalse(words.messageOnSquash(), "uncommitted files are committed with it, whatever the style");
        assertTrue(words.lines()
                .contains(
                        tr("ade.back.ask.checkedOutDirty", "main", Path.of("/r").toString(), 1)));

        AdeWaysBack.Plan pick = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.CHERRY_PICK,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                ten.subList(0, 1),
                List.of(),
                List.of(),
                Path.of("/r"),
                List.of(),
                "",
                "",
                0,
                null);
        AdeWaysBackFlow.Words picked = AdeWaysBackFlow.words(pick, SessionRecord.WayBack.CHERRY_PICK, "T");
        assertFalse(picked.styles());
        assertTrue(picked.lines()
                .contains(
                        tr("ade.back.ask.checkedOutClean", "main", Path.of("/r").toString())));

        AdeWaysBack.Plan pushNew = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of(),
                "origin",
                "",
                1,
                null);
        assertTrue(AdeWaysBackFlow.words(pushNew, SessionRecord.WayBack.MERGE, "T")
                .lines()
                .contains(tr("ade.back.ask.pushNew", "agent/t", "origin")));
        AdeWaysBack.Plan pushTo = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                top,
                "agent/t",
                "main",
                "b",
                "m",
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of(),
                "origin",
                "origin/agent/t",
                1,
                null);
        assertTrue(AdeWaysBackFlow.words(pushTo, SessionRecord.WayBack.MERGE, "T")
                .lines()
                .contains(tr("ade.back.ask.pushTo", "origin/agent/t")));

        AgentWorktrees.Place place = new AgentWorktrees.Place("t", "agent/t", Path.of("/r-agent-t"));
        assertEquals(
                tr("ade.handoff.ask.nothingMoves", Path.of("/r").toString()),
                AdeWaysBackFlow.toWorktreeWords(
                                new AdeHandOff.ToWorktree(place, "main", List.of(), null), Path.of("/r"))
                        .lines()
                        .get(1));
        assertEquals(
                tr("ade.handoff.ask.files", 1, "a.txt"),
                AdeWaysBackFlow.toProjectWords(
                                new AdeHandOff.ToProject(List.of("a.txt"), null), "agent/t", Path.of("/r"))
                        .lines()
                        .get(0));
    }

    @Test
    void theMergeStyleRememberedIsTheNewestOfTheProject() {
        SessionRecord older =
                SessionRecord.create("claude", "/p", "a", 1L).withMerged(SessionRecord.WayBack.SQUASH, "x");
        SessionRecord newer =
                SessionRecord.create("claude", "/p", "b", 5L).withMerged(SessionRecord.WayBack.MERGE, "y");
        SessionRecord picked =
                SessionRecord.create("claude", "/p", "c", 9L).withMerged(SessionRecord.WayBack.CHERRY_PICK, "z");
        SessionRecord elsewhere =
                SessionRecord.create("claude", "/q", "d", 9L).withMerged(SessionRecord.WayBack.SQUASH, "w");
        assertEquals(
                SessionRecord.WayBack.MERGE,
                AdeWaysBackFlow.remembered(List.of(older, newer, picked, elsewhere), "/p"));
        assertEquals(SessionRecord.WayBack.SQUASH, AdeWaysBackFlow.remembered(List.of(newer, older, elsewhere), "/q"));
        assertEquals(SessionRecord.WayBack.MERGE, AdeWaysBackFlow.remembered(List.of(), "/p"));
    }
}
