package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.git.RebasePlan;
import com.editora.git.RebasePlan.Action;
import com.editora.git.RebasePlan.Commit;
import com.editora.git.RebasePlan.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An interactive rebase plan run by the real git: reorder, reword, squash, fixup and drop, with {@code GIT_EDITOR} and
 * {@code EDITOR} set to {@code false} — an editor started anywhere would fail the rebase.
 */
class RebasePlanGitTest {

    private static String run(GitTestRepo repo, String... args) throws Exception {
        return run(repo, true, args);
    }

    /** Runs git as the rebase runs it; {@code mustSucceed} false for a step that stops on a conflict. */
    private static String run(GitTestRepo repo, boolean mustSucceed, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        ProcessBuilder pb =
                new ProcessBuilder(command).directory(repo.root.toFile()).redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        // Continue as Editora continues: ":" keeps the prepared message (GitSafety.userEnv). Elsewhere no editor may
        // run.
        env.put("GIT_EDITOR", List.of(args).contains("--continue") ? ":" : "false");
        env.put("EDITOR", "false");
        env.put("VISUAL", "false");
        env.remove("GIT_SEQUENCE_EDITOR");
        Process p = pb.start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = p.waitFor();
        if (mustSucceed) {
            assertEquals(0, exit, "git " + String.join(" ", args).replaceAll("sequence.editor=.*", "…") + ":\n" + out);
        }
        return out;
    }

    private static GitTestRepo repo(Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base");
        for (String name : List.of("a", "b", "c", "d", "e")) {
            repo.write(name + ".txt", name + "\n");
            repo.commitAll("add " + name + "\n\nBody of " + name + " with 'quotes', a \\ backslash and $HOME.");
        }
        return repo;
    }

    private static List<Commit> commits(GitTestRepo repo, String base) throws Exception {
        return RebasePlan.parseLog(
                repo.git(RebasePlan.logArgs(base).toArray(String[]::new)).text());
    }

    /**
     * Regression (GIT-5): the limit is the command line as passed, and Windows' is 32,767 chars for the whole of it: a
     * plan that runs on Linux is refused there before git is started (CreateProcess error 206 otherwise).
     */
    @Test
    void theLimitIsTheQuotedCommandLineAndWindowsIsShorter() {
        Commit a = new Commit("a".repeat(40), "add a", "add a");
        List<Step> plain = List.of(new Step(a, Action.REWORD, "x".repeat(40_000)));
        assertFalse(RebasePlan.tooLong(plain, "b".repeat(40), false), "fits on Linux");
        assertTrue(RebasePlan.tooLong(plain, "b".repeat(40), true), "too long for Windows");
        assertFalse(RebasePlan.tooLong(List.of(new Step(a, Action.REWORD, "short")), null, true));

        List<Step> quoted = List.of(new Step(a, Action.REWORD, "\\".repeat(45_000)));
        assertTrue(RebasePlan.todo(quoted).length() < RebasePlan.MAX_TODO, "the todo alone is under the limit");
        assertTrue(RebasePlan.tooLong(quoted, "b".repeat(40), false), "quoted twice, it is not");
    }

    @Test
    void everyActionAsTheUserArrangedIt(@TempDir Path dir) throws Exception {
        GitTestRepo repo = repo(dir);
        String base = repo.git("rev-parse", "HEAD~5").text().strip();
        List<Commit> c = commits(repo, base);
        assertEquals(
                List.of("add a", "add b", "add c", "add d", "add e"),
                c.stream().map(Commit::subject).toList());

        List<Step> plan = List.of(
                new Step(c.get(1), Action.PICK), // b first: reordered
                new Step(c.get(0), Action.REWORD, "A, reworded\n\nIt's \"new\": 100% \\o/ $PATH"),
                new Step(c.get(2), Action.SQUASH), // c into a: both messages kept
                new Step(c.get(3), Action.DROP),
                new Step(c.get(4), Action.FIXUP)); // e into a: its message dropped
        assertEquals(null, RebasePlan.problem(plan));
        run(repo, RebasePlan.args(plan, base));

        List<String> subjects = List.of(
                repo.git("log", "--format=%s", base + "..HEAD").text().strip().split("\n"));
        assertEquals(List.of("A, reworded", "add b"), subjects, "newest first: a (with c and e in it), then b");
        String message = repo.git("log", "-1", "--format=%B").text().strip();
        assertEquals(
                "A, reworded\n\nIt's \"new\": 100% \\o/ $PATH\n\nadd c\n\nBody of c with 'quotes', a \\ backslash and $HOME.",
                message);
        assertTrue(Files.exists(repo.root.resolve("c.txt")) && Files.exists(repo.root.resolve("e.txt")));
        assertTrue(Files.notExists(repo.root.resolve("d.txt")), "d was dropped");
        assertEquals("", repo.git("status", "--porcelain").text().strip());
    }

    /** A message written for a squash is the whole message of the commit, in place of the messages put together. */
    @Test
    void aSquashWithItsOwnMessageReplacesThemAll(@TempDir Path dir) throws Exception {
        GitTestRepo repo = repo(dir);
        String base = repo.git("rev-parse", "HEAD~5").text().strip();
        List<Commit> c = commits(repo, base);
        List<Step> plan = List.of(
                new Step(c.get(0), Action.PICK),
                new Step(c.get(1), Action.SQUASH),
                new Step(c.get(2), Action.SQUASH, "a, b and c\n\nIt's \"one\" change"),
                new Step(c.get(3), Action.FIXUP),
                new Step(c.get(4), Action.PICK));
        assertEquals(null, RebasePlan.problem(plan));
        run(repo, RebasePlan.args(plan, base));

        assertEquals(
                "2", repo.git("rev-list", "--count", base + "..HEAD").text().strip());
        assertEquals(
                "a, b and c\n\nIt's \"one\" change",
                repo.git("log", "-1", "--format=%B", "HEAD~1").text().strip());
        assertEquals("add e", repo.git("log", "-1", "--format=%s").text().strip(), "the next commit keeps its own");
    }

    @Test
    void fromTheRootAndWithChangesNotCommitted(@TempDir Path dir) throws Exception {
        GitTestRepo repo = repo(dir);
        repo.write("base.txt", "edited, not committed\n");
        List<Commit> c = commits(repo, null);
        List<Step> plan = new ArrayList<>();
        for (Commit commit : c) {
            plan.add(new Step(commit, commit.subject().equals("add b") ? Action.SQUASH : Action.PICK));
        }
        run(repo, RebasePlan.args(plan, null));

        assertEquals("5", repo.git("rev-list", "--count", "HEAD").text().strip(), "b squashed into a");
        assertEquals("edited, not committed\n", Files.readString(repo.root.resolve("base.txt")), "carried across");
    }

    /**
     * A branch {@code base, A, B, C} where B edits the line A wrote: dropping A makes B's pick stop on a conflict.
     */
    private static GitTestRepo conflicting(Path dir) throws Exception {
        GitTestRepo repo = GitTestRepo.init(dir);
        repo.write("base.txt", "base\n");
        repo.commitAll("base\n\nThe base's own message.");
        repo.write("f.txt", "from a\n");
        repo.commitAll("add a");
        repo.write("f.txt", "from b\n");
        repo.commitAll("edit b");
        repo.write("c.txt", "c\n");
        repo.commitAll("add c");
        return repo;
    }

    /**
     * Regression (GIT-1): a reword was a {@code pick} and an {@code exec} that amended HEAD. When the pick stopped on a
     * conflict and the user skipped it, git still ran the {@code exec}, and the commit before (here the base, outside
     * the range) took the skipped commit's new message.
     */
    @Test
    void skippingAConflictedRewordAmendsNoOtherCommit(@TempDir Path dir) throws Exception {
        GitTestRepo repo = conflicting(dir);
        String base = repo.git("rev-parse", "HEAD~3").text().strip();
        List<Commit> c = commits(repo, base);
        List<Step> plan = List.of(
                new Step(c.get(0), Action.DROP),
                new Step(c.get(1), Action.REWORD, "B reworded"),
                new Step(c.get(2), Action.PICK));
        run(repo, false, RebasePlan.args(plan, base));
        assertTrue(Files.exists(repo.root.resolve(".git/rebase-merge")), "B's pick stopped on the conflict");

        run(repo, "rebase", "--skip");

        assertEquals(
                List.of("add c", "base"),
                List.of(repo.git("log", "--format=%s").text().strip().split("\n")),
                "B is gone; nothing else was reworded");
        assertEquals(
                "base\n\nThe base's own message.",
                repo.git("log", "-1", "--format=%B", "HEAD~1").text().strip(),
                "the base keeps its own message");
        assertEquals("", repo.git("for-each-ref", "refs/rewritten/").text().strip(), "git removed the labels");
    }

    /** Regression (GIT-1): the same for a squash, whose kept commit is skipped: its message goes nowhere. */
    @Test
    void skippingAConflictedSquashTargetAmendsNoOtherCommit(@TempDir Path dir) throws Exception {
        GitTestRepo repo = conflicting(dir);
        String base = repo.git("rev-parse", "HEAD~3").text().strip();
        List<Commit> c = commits(repo, base);
        List<Step> plan = List.of(
                new Step(c.get(0), Action.DROP), new Step(c.get(1), Action.PICK), new Step(c.get(2), Action.SQUASH));
        run(repo, false, RebasePlan.args(plan, base));

        run(repo, "rebase", "--skip");

        assertEquals(
                "base\n\nThe base's own message.",
                repo.git("log", "-1", "--format=%B", "HEAD").text().strip(),
                "the base keeps its own message (git folds c into it, as git's own fixup after a skip does)");
    }

    /** A conflict resolved and continued still gets the reworded message: the guard lets the amend through. */
    @Test
    void aConflictResolvedAndContinuedIsStillReworded(@TempDir Path dir) throws Exception {
        GitTestRepo repo = conflicting(dir);
        String base = repo.git("rev-parse", "HEAD~3").text().strip();
        List<Commit> c = commits(repo, base);
        List<Step> plan = List.of(
                new Step(c.get(0), Action.DROP),
                new Step(c.get(1), Action.REWORD, "B reworded"),
                new Step(c.get(2), Action.PICK));
        run(repo, false, RebasePlan.args(plan, base));
        repo.write("f.txt", "from b\n");
        repo.git("add", "f.txt");

        run(repo, "rebase", "--continue");

        assertEquals(
                List.of("add c", "B reworded", "base"),
                List.of(repo.git("log", "--format=%s").text().strip().split("\n")));
    }

    /** The root commit of a {@code --root} rebase has no parent: its reword is still applied, and only to it. */
    @Test
    void theRootCommitIsReworded(@TempDir Path dir) throws Exception {
        GitTestRepo repo = repo(dir);
        List<Commit> c = commits(repo, null);
        List<Step> plan = new ArrayList<>();
        for (Commit commit : c) {
            plan.add(
                    switch (commit.subject()) {
                        case "base" -> new Step(commit, Action.REWORD, "the root, reworded");
                        case "add b" -> new Step(commit, Action.REWORD, "B, reworded");
                        default -> new Step(commit, Action.PICK);
                    });
        }
        run(repo, RebasePlan.args(plan, null));

        assertEquals(
                List.of("add e", "add d", "add c", "B, reworded", "add a", "the root, reworded"),
                List.of(repo.git("log", "--format=%s").text().strip().split("\n")));
    }

    /**
     * Regression: on Windows the JDK passes a double quote inside an argument unescaped and git.exe's parsing drops it,
     * so a reworded {@code It's "new"} became {@code It's new}. No argument git is given holds one.
     */
    @Test
    void noArgumentHoldsADoubleQuote() {
        Commit a = new Commit("a".repeat(40), "a", "say \"a\"");
        Commit b = new Commit("b".repeat(40), "b", "b \"squashed\" in");
        List<Step> plan = List.of(new Step(a, Action.REWORD, "It's \"new\""), new Step(b, Action.SQUASH));
        for (String arg : RebasePlan.args(plan, "c".repeat(40))) {
            assertTrue(arg.indexOf('"') < 0, arg);
        }
    }

    @Test
    void plansThatCannotRun() {
        Commit a = new Commit("aaa", "a", "a");
        Commit b = new Commit("bbb", "b", "b");
        assertEquals("nothingToSquashInto", RebasePlan.problem(List.of(new Step(a, Action.SQUASH))));
        assertEquals(
                "nothingToSquashInto",
                RebasePlan.problem(List.of(new Step(a, Action.DROP), new Step(b, Action.FIXUP))));
        assertEquals("nothingKept", RebasePlan.problem(List.of(new Step(a, Action.DROP))));
        assertEquals("emptyMessage", RebasePlan.problem(List.of(new Step(a, Action.REWORD, " "))));
        assertEquals(
                "emptyMessage", RebasePlan.problem(List.of(new Step(a, Action.PICK), new Step(b, Action.SQUASH, " "))));
        assertTrue(
                RebasePlan.changesNothing(List.of(new Step(a, Action.PICK), new Step(b, Action.PICK)), List.of(a, b)));
        assertEquals(
                false,
                RebasePlan.changesNothing(List.of(new Step(b, Action.PICK), new Step(a, Action.PICK)), List.of(a, b)));
        assertEquals(Action.SQUASH, Action.forKey('S'));
    }
}
