package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.editora.objective.WorkspaceRevision;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A file changed to one of the same length within the second its repository's index was written in: Git reads it again
 * because it is as new as the index, and so must each reader that starts from a copy of that index. With a copy newer
 * than the index, the old text was taken for the file's (2026-12-20). Hunk staging's private index is in {@link
 * GitServiceHardeningFxTest}.
 */
class GitIndexCopyTest {

    @TempDir
    Path dir;

    private Path tree;

    /** A linked worktree whose file reads {@code v2}, its index {@code v1}, both of one second. */
    @BeforeEach
    void setUp() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo")).toRealPath();
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "core.trustctime", "false"); // a test sets no ctime: the second is the same but for it
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "v0\n");
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "first");
        tree = repo.resolveSibling("tree");
        git(repo, "worktree", "add", "-q", "-b", "agent/x", tree.toString());

        FileTime second = FileTime.from(Instant.parse("2026-01-02T03:04:05Z"));
        Path file = tree.resolve("a.txt");
        Files.writeString(file, "v1\n");
        Files.setLastModifiedTime(file, second);
        git(tree, "add", "-A");
        Files.setLastModifiedTime(
                Path.of(git(tree, "rev-parse", "--path-format=absolute", "--git-path", "index")), second);
        Files.writeString(file, "v2\n");
        Files.setLastModifiedTime(file, second);
    }

    private static String git(Path in, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command)
                .directory(in.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), out);
        return out.strip();
    }

    private void holdsTheFile(String made) throws Exception {
        assertNotNull(made);
        assertEquals("v2", git(tree, "show", made + ":a.txt"));
    }

    @Test
    void theTimelineKeepsTheFileAsItIs() throws Exception {
        holdsTheFile(new AdeTimelineTrees(AdeWorktrees.SYSTEM).now(tree));
    }

    @Test
    void evidenceIsOfTheFileAsItIs() throws Exception {
        WorkspaceRevision read = new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM).read(tree);
        holdsTheFile(read.tree());
    }

    @Test
    void aTurnsCheckpointHoldsTheFileAsItIs() throws Exception {
        holdsTheFile(new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, tree, "c1").snapshot(1, false));
    }

    @Test
    void aTurnsBaselineHoldsTheFileAsItIs() throws Exception {
        AgentTurnBaseline baseline = AgentTurnBaseline.of(AdeWorktrees.SYSTEM, tree);
        assertNotNull(baseline);
        try {
            holdsTheFile(baseline.tree());
        } finally {
            baseline.close();
        }
    }
}
