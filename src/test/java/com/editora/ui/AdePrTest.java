package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.github.ChecksPoll;
import com.editora.github.Forge;
import com.editora.github.PrDraft;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ADE's pull-request decisions (docs/ade-side-panes.md, "The PR pane"): pure, without git or a forge. */
class AdePrTest {

    private static SessionRecord record(String title, String recap) {
        return SessionRecord.create("claude", "/p", title, 1L).withLastRecap(recap);
    }

    @Test
    void theDraftIsTheChatsTitleAndItsLastRecap() {
        AdePr.Branch b = new AdePr.Branch(null, "agent/fix-parser", "main", 1, 0, "", 0, "origin", "");
        PrDraft.Draft d = AdePr.draft(record("Fix the parser\nand more", "  Fixed it; tests pass.  "), b);
        assertEquals("Fix the parser", d.title(), "the first line of the title");
        assertEquals("Fixed it; tests pass.", d.body());
        PrDraft.Draft untitled = AdePr.draft(SessionRecord.create("claude", "/p", "", 1L), b);
        assertEquals(PrDraft.humanise("agent/fix-parser"), untitled.title(), "no title: the branch, humanised");
        assertEquals("", untitled.body(), "no recap: an empty description");
    }

    @Test
    void theFixChecksPromptNamesTheFailingChecksAndFencesTheLog() {
        var failing = List.of(FakePrHost.check("build", "fail"), FakePrHost.check("lint", "fail"));
        String p = AdePr.fixChecksPrompt(Forge.GITHUB, 12, failing, "boom\n");
        assertTrue(p.startsWith(tr("ade.pr.fix.prompt", "#12", "build, lint")), p);
        assertTrue(p.contains("```\nboom\n```"), p);
        String withFence = AdePr.fixChecksPrompt(Forge.GITLAB, 3, failing, "a ``` b");
        assertTrue(withFence.contains("````\na ``` b\n````"), "a log with a fence gets a longer one: " + withFence);
        assertTrue(withFence.contains("!3"), "GitLab's mark");
        assertFalse(AdePr.fixChecksPrompt(Forge.GITHUB, 1, failing, "  ").contains("```"), "no log, no fence");
    }

    @Test
    void theTailKeepsTheLastNonBlankLines() {
        assertEquals("b\nc", AdePr.tail(List.of("a", "b", "", "c", "  "), 2));
    }

    @Test
    void theNumberIsReadFromTheCreatedAddress() {
        assertEquals(42, AdePr.numberFrom("Creating pull request\nhttps://github.com/o/r/pull/42\n"));
        assertEquals(7, AdePr.numberFrom("https://gitlab.com/g/p/-/merge_requests/7"));
        assertEquals(0, AdePr.numberFrom("warning: something\n"));
        assertEquals(0, AdePr.numberFrom(null));
    }

    @Test
    void anOpenPullRequestIsAskedAgainOnTheIdesScheduleAndAMergedOneIsNot() {
        AdePr.Status open = FakePrHost.open(5, FakePrHost.check("build", "pending"));
        assertEquals(ChecksPoll.delaySeconds(0) * 1000L, AdePr.nextPollMillis(open, 0));
        assertEquals(ChecksPoll.delaySeconds(9) * 1000L, AdePr.nextPollMillis(open, 9));
        assertEquals(-1, AdePr.nextPollMillis(open, ChecksPoll.MAX_ATTEMPTS), "nothing new for two hours: stop");
        assertEquals(-1, AdePr.nextPollMillis(FakePrHost.withState(5, "MERGED"), 0));
        assertEquals(-1, AdePr.nextPollMillis(FakePrHost.withState(5, "CLOSED"), 0));
        assertEquals(-1, AdePr.nextPollMillis(AdePr.Status.NONE, 0));
    }

    @Test
    void failingIsFailedAndCancelledChecks() {
        AdePr.Status s = FakePrHost.open(
                1,
                FakePrHost.check("a", "pass"),
                FakePrHost.check("b", "fail"),
                FakePrHost.check("c", "cancel"),
                FakePrHost.check("d", "pending"));
        assertEquals(List.of("b", "c"), s.failing().stream().map(r -> r.name()).toList());
    }

    @Test
    void eachProblemSaysWhatIsMissing() {
        assertEquals(
                tr("ade.pr.problem.noRemote"), AdePr.problemText(new AdePr.Where(null, AdePr.Problem.NO_REMOTE, "")));
        assertEquals(
                tr("ade.pr.problem.noForge"), AdePr.problemText(new AdePr.Where(null, AdePr.Problem.NO_FORGE, "")));
        assertEquals(
                tr("ade.pr.problem.noClient", "glab"),
                AdePr.problemText(new AdePr.Where(Forge.GITLAB, AdePr.Problem.NO_CLIENT, "")));
        String auth = AdePr.problemText(new AdePr.Where(Forge.GITHUB, AdePr.Problem.NO_AUTH, "token expired"));
        assertTrue(auth.startsWith(tr("ade.pr.problem.noAuth", "gh", "gh auth login")), auth);
        assertTrue(auth.endsWith("token expired"), "the client's own words follow");
        assertEquals("", AdePr.problemText(AdePr.Where.on(Forge.GITHUB)));
    }

    /** A git that answers from a table of argv → output; anything else fails. */
    private static AdeWorktrees.Git git(Map<String, String> answers, List<String> asked) {
        return (dir, slow, env, args) -> {
            String key = String.join(" ", args);
            asked.add(key);
            String out = answers.get(key);
            return out == null ? new ProcessRunner.Result(1, "", "fatal: no") : new ProcessRunner.Result(0, out, "");
        };
    }

    /** A git that answers {@code exit} and {@code out} for argv starting with {@code prefix}; else exit 0, "". */
    private static AdeWorktrees.Git exits(Map<String, ProcessRunner.Result> answers, List<String> asked) {
        return (dir, slow, env, args) -> {
            String key = String.join(" ", args);
            asked.add(key);
            for (Map.Entry<String, ProcessRunner.Result> e : answers.entrySet()) {
                if (key.startsWith(e.getKey())) {
                    return e.getValue();
                }
            }
            return new ProcessRunner.Result(0, "", "");
        };
    }

    @Test
    void autofixReadsTheWorktreesBranchAndUncommittedFiles() {
        List<String> asked = new ArrayList<>();
        AdePrHost.Worktree w = AdePrServices.readWorktree(
                exits(
                        Map.of(
                                "rev-parse --abbrev-ref HEAD", new ProcessRunner.Result(0, "agent/fix\n", ""),
                                "status --porcelain",
                                        new ProcessRunner.Result(0, " M src/A.java\n?? notes.txt\n\n", "")),
                        asked),
                Path.of("/repo"));
        assertEquals("agent/fix", w.branch());
        assertEquals(List.of("src/A.java", "notes.txt"), w.dirty());
        assertEquals("", w.error());

        AdePrHost.Worktree detached = AdePrServices.readWorktree(
                exits(
                        Map.of(
                                "rev-parse", new ProcessRunner.Result(0, "HEAD\n", ""),
                                "status", new ProcessRunner.Result(128, "", "fatal: bad")),
                        new ArrayList<>()),
                Path.of("/repo"));
        assertEquals("", detached.branch());
        assertTrue(detached.dirty().isEmpty());
        assertFalse(detached.error().isEmpty());

        AdePrHost.Worktree none = AdePrServices.readWorktree(
                exits(Map.of("rev-parse", new ProcessRunner.Result(128, "", "not a repo")), new ArrayList<>()),
                Path.of("/x"));
        assertFalse(none.error().isEmpty());
    }

    @Test
    void conflictFilesComeFromMergeTreeWithoutTouchingTheWorktree() {
        List<String> asked = new ArrayList<>();
        List<String> files = AdePrServices.readConflictFiles(
                exits(
                        Map.of(
                                "merge-tree",
                                new ProcessRunner.Result(
                                        1, "4b825dc\nsrc/Foo.java\nCHANGELOG.md\n\nAuto-merging src/Foo.java\n", "")),
                        asked),
                Path.of("/repo"),
                "main");
        assertEquals(List.of("src/Foo.java", "CHANGELOG.md"), files);
        assertEquals("fetch --quiet origin main", asked.get(0));
        assertEquals("merge-tree --write-tree --name-only --no-messages HEAD origin/main", asked.get(1));
        assertTrue(
                AdePrServices.readConflictFiles(
                                exits(Map.of("merge-tree", new ProcessRunner.Result(129, "", "usage")), asked),
                                Path.of("/repo"),
                                "main")
                        .isEmpty(),
                "an older git: no files named");
        assertTrue(
                AdePrServices.readConflictFiles(exits(Map.of(), asked), Path.of("/repo"), "main")
                        .isEmpty(),
                "no conflict");
        assertTrue(
                AdePrServices.readConflictFiles(exits(Map.of(), asked), Path.of("/repo"), "-x")
                        .isEmpty(),
                "not a revision");
    }

    @Test
    void whetherTheOldHeadIsAnAncestorOfTheNew() {
        List<String> asked = new ArrayList<>();
        assertEquals(
                Boolean.TRUE,
                AdePrServices.readIsAncestor(exits(Map.of(), asked), Path.of("/r"), "agent/fix", "aaa", "bbb"));
        assertEquals("fetch --quiet origin agent/fix", asked.get(0));
        assertEquals("merge-base --is-ancestor aaa bbb", asked.get(1));
        assertEquals(
                Boolean.FALSE,
                AdePrServices.readIsAncestor(
                        exits(Map.of("merge-base", new ProcessRunner.Result(1, "", "")), asked),
                        Path.of("/r"),
                        "",
                        "aaa",
                        "bbb"));
        assertNull(AdePrServices.readIsAncestor(
                exits(Map.of("merge-base", new ProcessRunner.Result(128, "", "no such commit")), asked),
                Path.of("/r"),
                "agent/fix",
                "aaa",
                "bbb"));
        assertNull(AdePrServices.readIsAncestor(exits(Map.of(), asked), Path.of("/r"), "x", "-bad", "bbb"));
    }

    @Test
    void theBranchIsReadAgainstItsBaseWithItsUpstream() {
        List<String> asked = new ArrayList<>();
        AdePr.Branch b = AdePrServices.readBranch(
                git(
                        Map.of(
                                "rev-parse --show-toplevel", "/repo\n",
                                "remote", "origin\nfork\n",
                                "config --get branch.agent/x.remote", "fork\n",
                                "rev-parse --abbrev-ref --symbolic-full-name agent/x@{upstream}", "fork/agent/x\n",
                                "rev-list --count fork/agent/x..agent/x", "2\n",
                                "rev-parse --verify --quiet main^{commit}", "abc\n",
                                "rev-list --left-right --count main...agent/x", "1\t3\n"),
                        asked),
                Path.of("/repo/sub"),
                "agent/x",
                "main");
        assertEquals(Path.of("/repo"), b.top());
        assertEquals("fork", b.remote(), "the branch's own remote");
        assertEquals(3, b.ahead());
        assertEquals(1, b.behind());
        assertEquals("fork/agent/x", b.upstream());
        assertEquals(2, b.unpushed());
        assertFalse(b.pushed());
        assertTrue(b.named());
    }

    @Test
    void aBranchWithNoUpstreamAndNoBaseTakesTheRemotesDefault() {
        AdePr.Branch b = AdePrServices.readBranch(
                git(
                        Map.of(
                                "rev-parse --show-toplevel", "/repo\n",
                                "rev-parse --abbrev-ref HEAD", "feature\n",
                                "remote", "origin\n",
                                "symbolic-ref --quiet --short refs/remotes/origin/HEAD", "origin/trunk\n",
                                "rev-list --left-right --count origin/trunk...feature", "0\t4\n"),
                        new ArrayList<>()),
                Path.of("/repo"),
                null,
                null);
        assertEquals("feature", b.name());
        assertEquals("trunk", b.base());
        assertEquals(4, b.ahead(), "counted against origin/trunk when there is no local trunk");
        assertEquals("", b.upstream());
        assertFalse(b.pushed(), "never pushed");
    }

    @Test
    void aDetachedHeadOrAFolderOutsideARepositoryHasNoBranch() {
        AdePr.Branch detached = AdePrServices.readBranch(
                git(
                        Map.of("rev-parse --show-toplevel", "/r\n", "rev-parse --abbrev-ref HEAD", "HEAD\n"),
                        new ArrayList<>()),
                Path.of("/r"),
                null,
                null);
        assertFalse(detached.named());
        assertEquals("", detached.remote());
        AdePr.Branch none = AdePrServices.readBranch(git(Map.of(), new ArrayList<>()), Path.of("/x"), null, null);
        assertEquals(tr("ade.pr.problem.noRepo"), none.error());
    }

    @Test
    void aBranchNameThatIsNoSafeRevisionIsNotPassedToGit() {
        List<String> asked = new ArrayList<>();
        AdePrServices.readBranch(
                git(Map.of("rev-parse --show-toplevel", "/r\n", "remote", "origin\n"), asked),
                Path.of("/r"),
                "--upload-pack=evil",
                "main");
        assertTrue(asked.stream().noneMatch(a -> a.contains("--upload-pack")), asked.toString());
    }

    @Test
    void theEdgeCasesOfTheWordsAndLinesShown() {
        assertEquals("git failed", AdePr.Branch.failed(" ").error(), "a failure with no message still says one");
        assertFalse(new AdePr.Branch(null, "(HEAD detached)", "main", 0, 0, "", 0, "", "").named());
        assertFalse(
                new AdePr.Branch(null, "main", "main", 0, 0, "", 0, "", "").named(),
                "the base is not a branch to offer");

        assertEquals("failed", AdePr.Status.failed(null).error());
        AdePr.Status s = FakePrHost.open(
                3, FakePrHost.check("a", "CANCEL"), new com.editora.github.ChecksParser.CheckRun("b", "CI", null, ""));
        assertEquals(
                List.of("a"),
                s.failing().stream()
                        .map(com.editora.github.ChecksParser.CheckRun::name)
                        .toList());
        assertEquals("", AdePr.bannerLine(Forge.GITHUB, AdePr.Status.NONE), "no pull request: no banner line");

        assertEquals("Draft", AdePr.stateWord(FakePrHost.withState(3, "draft").pr()), "an unknown state, capitalised");
        assertEquals(
                tr("ade.pr.state.closed"),
                AdePr.stateWord(FakePrHost.withState(3, "CLOSED").pr()));
        assertEquals("", AdePr.stateWord(FakePrHost.withState(3, "").pr()));

        String noLog = AdePr.fixChecksPrompt(null, 3, s.failing(), "");
        assertFalse(noLog.contains("```"), "no log: no fence");
        assertEquals("b\nc", AdePr.tail(java.util.Arrays.asList("a", null, " ", "b", "c  "), 2));

        assertEquals("", AdePr.problemText(AdePr.Where.on(Forge.GITHUB)));
        assertEquals(tr("ade.pr.problem.noRepo"), AdePr.problemText(new AdePr.Where(null, AdePr.Problem.NO_REPO, "")));
        assertEquals(
                tr("ade.pr.problem.noClient", "gh"),
                AdePr.problemText(new AdePr.Where(null, AdePr.Problem.NO_CLIENT, "")));
        assertEquals(
                tr("ade.pr.problem.noAuth", "gh", "gh auth login") + " token expired",
                AdePr.problemText(new AdePr.Where(null, AdePr.Problem.NO_AUTH, " token expired ")),
                "the client's own reason follows");
        assertTrue(
                AdePr.problemText(new AdePr.Where(Forge.GITLAB, AdePr.Problem.NO_AUTH, ""))
                        .contains(String.join(" ", Forge.GITLAB.cli().loginCommand())),
                "GitLab's own sign-in command");
    }
}
