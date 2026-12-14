package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A worktree session's turn baseline against a real repository (docs/ade-acp-v2.md §2, layer 4): the files a turn
 * changed with nothing announced, each with its text from when the turn started; the worktree's own index left alone;
 * and none at all in your own checkout (decision D4).
 */
class AgentTurnBaselineTest {

    @TempDir
    Path dir;

    private Path repo;

    /** A repository with two committed files and an ignore rule, and a session worktree of it. */
    private Path worktree() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n");
        Files.writeString(repo.resolve("b.txt"), "b\n");
        Files.writeString(repo.resolve(".gitignore"), "*.log\n");
        git(repo, "add", ".");
        git(repo, "commit", "-q", "-m", "first");
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, "s1", "s1", null).made();
        assertNotNull(made);
        return made.folder().toRealPath();
    }

    @Test
    void yourOwnCheckoutHasNoBaseline() throws Exception {
        Path tree = worktree();
        assertNull(AgentTurnBaseline.of(AdeWorktrees.SYSTEM, repo), "your edits would pass for the agent's");
        AgentTurnBaseline baseline = AgentTurnBaseline.of(AdeWorktrees.SYSTEM, tree);
        assertNotNull(baseline);
        baseline.close();
        assertNull(AgentTurnBaseline.of(AdeWorktrees.SYSTEM, dir), "no repository");
    }

    @Test
    void filesChangedWithNothingAnnouncedComeBackWithTheirTextFromTheTurnStart() throws Exception {
        Path tree = worktree();
        Files.writeString(tree.resolve("a.txt"), "a, edited before the turn\n"); // the turn starts from this
        AgentTurnBaseline baseline = AgentTurnBaseline.of(AdeWorktrees.SYSTEM, tree);
        assertNotNull(baseline);
        try {
            String start = baseline.tree();
            assertNotNull(start);
            // What a shell command does during the turn: change, delete, create; an ignored file does not count.
            Files.writeString(tree.resolve("a.txt"), "a, by sed\n");
            Files.delete(tree.resolve("b.txt"));
            Files.writeString(tree.resolve("new.txt"), "new\n");
            Files.writeString(tree.resolve("build.log"), "ignored\n");

            Map<Path, String> expected = new HashMap<>();
            expected.put(tree.resolve("a.txt"), "a, edited before the turn\n");
            expected.put(tree.resolve("b.txt"), "b\n");
            expected.put(tree.resolve("new.txt"), null);
            assertEquals(expected, baseline.changedSince(start));
            assertEquals(Map.of(), baseline.changedSince(baseline.tree()), "nothing since a tree of now");
        } finally {
            baseline.close();
        }
        assertEquals(
                " M a.txt\n D b.txt\n?? new.txt\n",
                git(tree, "status", "--porcelain"),
                "the worktree's own index is untouched: nothing was staged");
    }

    @Test
    void aBinaryFileIsLeftOut() throws Exception {
        Path tree = worktree();
        Files.write(tree.resolve("pic.bin"), new byte[] {1, 0, 2, 0});
        git(tree, "add", "pic.bin");
        git(tree, "commit", "-q", "-m", "picture");
        AgentTurnBaseline baseline = AgentTurnBaseline.of(AdeWorktrees.SYSTEM, tree);
        assertNotNull(baseline);
        try {
            String start = baseline.tree();
            assertNotNull(start);
            Files.write(tree.resolve("pic.bin"), new byte[] {3, 0, 4, 0});
            assertEquals(Map.of(), baseline.changedSince(start));
        } finally {
            baseline.close();
        }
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
