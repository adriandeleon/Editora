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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An interactive rebase plan run by the real git: reorder, reword, squash, fixup and drop, with {@code GIT_EDITOR} and
 * {@code EDITOR} set to {@code false} — an editor started anywhere would fail the rebase.
 */
class RebasePlanGitTest {

    private static String run(GitTestRepo repo, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        ProcessBuilder pb =
                new ProcessBuilder(command).directory(repo.root.toFile()).redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("GIT_EDITOR", "false");
        env.put("EDITOR", "false");
        env.put("VISUAL", "false");
        env.remove("GIT_SEQUENCE_EDITOR");
        Process p = pb.start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(
                0, p.waitFor(), "git " + String.join(" ", args).replaceAll("sequence.editor=.*", "…") + ":\n" + out);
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
        assertTrue(
                RebasePlan.changesNothing(List.of(new Step(a, Action.PICK), new Step(b, Action.PICK)), List.of(a, b)));
        assertEquals(
                false,
                RebasePlan.changesNothing(List.of(new Step(b, Action.PICK), new Step(a, Action.PICK)), List.of(a, b)));
        assertEquals(Action.SQUASH, Action.forKey('S'));
    }
}
