package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.agent.AcpJson;
import com.editora.session.SubagentRun;
import com.editora.session.TranscriptEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The PR pane's commits (T10 of docs/ade-ide-tools.md): {@code git log} parsed and capped, git's commit line read from a
 * tool call's output, and each commit matched to the turn of the session that made it, or to none.
 */
class AdePrCommitsTest {

    private static final char US = '\u001f';

    private static String line(String hash, String shortHash, long time, String subject) {
        return hash + US + shortHash + US + time + US + subject;
    }

    private static AdePrCommits.Commit commit(String hash, String subject) {
        return new AdePrCommits.Commit(hash, hash.substring(0, 7), 1_700_000_000L, subject);
    }

    private static TranscriptEvent prompt(int turn) {
        return new TranscriptEvent.UserPrompt("turn " + turn, null, false, turn);
    }

    private static TranscriptEvent shell(String id, String command, String output) {
        return new TranscriptEvent.ToolCall(
                new AcpJson.ToolCall(id, command, "execute", "completed", List.of(), output, command));
    }

    @Test
    void gitLogIsParsedNewestFirstAndAMalformedLineIsSkipped() {
        String out = String.join(
                "\n",
                line("aaaa1111aaaa1111", "aaaa111", 1_700_000_100L, "Second: with a | pipe"),
                "garbage",
                line("bbbb2222bbbb2222", "bbbb222", 0, "First"),
                "");
        AdePrCommits.Read read = AdePrCommits.parse(out, 200);
        assertEquals(2, read.commits().size());
        assertEquals("Second: with a | pipe", read.commits().get(0).subject());
        assertEquals(1_700_000_100L, read.commits().get(0).time());
        assertEquals("bbbb222", read.commits().get(1).shortHash());
        assertFalse(read.more());
        assertEquals("", read.error());
    }

    @Test
    void aReadIsCappedAndSaysThereAreMore() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < AdePrCommits.MAX + 1; i++) {
            out.append(line(String.format("%040x", i), String.format("%07x", i), i, "c" + i))
                    .append('\n');
        }
        AdePrCommits.Read read = AdePrCommits.parse(out.toString(), AdePrCommits.MAX);
        assertEquals(AdePrCommits.MAX, read.commits().size());
        assertTrue(read.more(), "git gave one more than the cap: there are more");
        assertFalse(AdePrCommits.parse(out.toString(), AdePrCommits.MAX + 1).more());
    }

    @Test
    void gitsCommitLineIsReadInEachOfItsShapes() {
        assertEquals(List.of("1a2b3c4"), AdePrCommits.committed("[agent/fix 1a2b3c4] Fix the parser\n 1 file changed"));
        assertEquals(List.of("9f9f9f9"), AdePrCommits.committed("[main (root-commit) 9f9f9f9] Start"));
        assertEquals(List.of("abcdef0"), AdePrCommits.committed("[detached HEAD abcdef0] Try"));
        assertEquals(List.of(), AdePrCommits.committed("nothing to commit, working tree clean"));
        assertEquals(List.of(), AdePrCommits.committed("see [the docs] for 1a2b3c4"), "not git's line");
        assertTrue(AdePrCommits.runsGit("cd app && git commit -m 'x'"));
        assertTrue(AdePrCommits.runsGit("/usr/bin/git commit -am x"));
        assertFalse(AdePrCommits.runsGit("legit commit"), "the word git on its own only");
        assertFalse(AdePrCommits.runsGit(null));
    }

    @Test
    void aCommitIsMatchedToTheTurnWhoseGitCommitPrintedIt() {
        AdePrCommits.Commit made = commit("1a2b3c4d5e6f7a8b9c0d1a2b3c4d5e6f7a8b9c0d", "Fix the parser");
        AdePrCommits.Commit outside = commit("ffffeeee0000111122223333444455556666aaaa", "Bump the version");
        AdePrCommits.Commit picked = commit("0123456789abcdef0123456789abcdef01234567", "Picked");
        List<TranscriptEvent> events = List.of(
                prompt(1),
                shell("a", "git status", "[not a commit 1a2b3c4] but not a commit tool"),
                prompt(2),
                shell("b", "git commit -m 'Fix the parser'", "[agent/fix 1a2b3c4] Fix the parser\n 1 file changed"),
                prompt(3),
                shell("c", "git log --oneline", "ffffeee Bump the version"),
                shell("d", "echo '[agent/fix 0123456] Picked'", "[agent/fix 0123456] Picked"));
        Map<String, Integer> turns = AdePrCommits.turns(events, id -> List.of(), List.of(made, outside, picked));
        assertEquals(1, turns.get(made.hash()), "the first turn that printed it (git status printed it too, turn 1)");
        assertFalse(turns.containsKey(outside.hash()), "git log lists a commit, it does not make one");
        assertFalse(turns.containsKey(picked.hash()), "a command that does not run git");
    }

    @Test
    void aSubagentsCommitAndTheAdesOwnCommitLineMatchToo() {
        AdePrCommits.Commit bySubagent = commit("abcabcabcabcabcabcabcabcabcabcabcabcabca", "From a subagent");
        AdePrCommits.Commit byAde = commit("dededededededededededededededededededede0", "From Commit…");
        AdePrCommits.Commit beforeAnyTurn = commit("7777777777777777777777777777777777777777", "Early");
        SubagentRun run = new SubagentRun(
                "run-1",
                null,
                "Explore",
                "",
                SubagentRun.RUNNING,
                null,
                null,
                false,
                java.time.Instant.EPOCH,
                null,
                1,
                0,
                0,
                null,
                0,
                0);
        List<TranscriptEvent> events = List.of(
                new TranscriptEvent.Line("Committed 7777777 on agent/fix: Early"),
                prompt(1),
                new TranscriptEvent.Subagent(run),
                prompt(2),
                new TranscriptEvent.Line("Committed dededed on agent/fix: From Commit…"));
        Map<String, Integer> turns = AdePrCommits.turns(
                events,
                id -> id.equals("run-1")
                        ? List.of(new AcpJson.ToolCall(
                                "s1",
                                "git commit",
                                "execute",
                                "completed",
                                List.of(),
                                "[x abcabca] From",
                                "git commit"))
                        : List.of(),
                List.of(bySubagent, byAde, beforeAnyTurn));
        assertEquals(1, turns.get(bySubagent.hash()), "the turn that ran the subagent");
        assertEquals(2, turns.get(byAde.hash()), "Commit… after turn 2");
        assertEquals(0, turns.get(beforeAnyTurn.hash()), "before the first prompt: the session's, with no turn");
    }

    @Test
    void noCommitsMatchNothingAndCostNothing() {
        assertEquals(Map.of(), AdePrCommits.turns(List.of(prompt(1)), id -> List.of(), List.of()));
    }

    /** One real {@code git log base..branch}: the branch's own commits, newest first, none of the base's. */
    @Test
    void theBranchsCommitsAreReadWithGit(@TempDir Path temp) throws Exception {
        Path repo = Files.createDirectories(temp.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "On main");
        git(repo, "checkout", "-q", "-b", "agent/fix");
        Files.writeString(repo.resolve("a.txt"), "b\n");
        git(repo, "commit", "-q", "-am", "First on the branch");
        Files.writeString(repo.resolve("a.txt"), "c\n");
        git(repo, "commit", "-q", "-am", "Second on the branch");

        AdePr.Branch b = AdePrServices.readBranch(AdeWorktrees.SYSTEM, repo, "agent/fix", "main");
        assertEquals(2, b.ahead());
        assertEquals("main", b.baseRef());
        assertEquals(40, b.head().length(), b.head());
        AdePrCommits.Read read = AdePrServices.readCommits(AdeWorktrees.SYSTEM, repo, b, AdePrCommits.MAX);
        assertEquals("", read.error());
        assertEquals(
                List.of("Second on the branch", "First on the branch"),
                read.commits().stream().map(AdePrCommits.Commit::subject).toList());
        assertEquals(b.head(), read.commits().get(0).hash());
        assertTrue(read.commits().get(0).time() > 0);
        AdePrCommits.Read one = AdePrServices.readCommits(AdeWorktrees.SYSTEM, repo, b, 1);
        assertEquals(1, one.commits().size());
        assertTrue(one.more());
    }

    private static void git(Path dir, String... args) throws Exception {
        List<String> cmd = new java.util.ArrayList<>(List.of(
                "git", "-c", "user.name=Ada", "-c", "user.email=ada@example.com", "-c", "commit.gpgsign=false"));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(0, p.waitFor(), out);
    }
}
