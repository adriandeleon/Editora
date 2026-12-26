package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.objective.WorkspaceRevision;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A folder's files as Git names them (O4): the same files give the same tree, any edit another, a change outside a
 * subfolder leaves the subfolder's as it was, and the repository's index, branch and working tree are never touched.
 * Real Git.
 */
class AdeWorkspaceRevisionsTest {

    @TempDir
    Path dir;

    private Path repo;
    private final AdeWorkspaceRevisions revisions = new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM);

    @BeforeEach
    void repository() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q");
        git(repo, "config", "user.email", "t@example.com");
        git(repo, "config", "user.name", "T");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve(".gitignore"), "target/\n");
        Files.createDirectories(repo.resolve("core/src"));
        Files.writeString(repo.resolve("core/src/A.java"), "class A {}\n");
        Files.writeString(repo.resolve("README.md"), "# r\n");
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "init");
    }

    @Test
    void theSameFilesGiveTheSameTreeAndAnEditAnother() throws Exception {
        WorkspaceRevision first = revisions.read(repo);
        assertTrue(first.known());
        assertEquals(git(repo, "rev-parse", "HEAD").strip(), first.head());
        assertEquals(first, revisions.read(repo), "nothing changed");
        Files.writeString(repo.resolve("core/src/A.java"), "class A { int x; }\n");
        WorkspaceRevision edited = revisions.read(repo);
        assertNotEquals(first.tree(), edited.tree(), "an edit not committed counts");
        assertEquals(first.head(), edited.head());
        Files.writeString(repo.resolve("core/src/A.java"), "class A {}\n");
        assertEquals(first.tree(), revisions.read(repo).tree(), "put back: the same files again");
    }

    @Test
    void aNewFileCountsAndAnIgnoredOneDoesNot() throws Exception {
        WorkspaceRevision first = revisions.read(repo);
        Files.createDirectories(repo.resolve("target"));
        Files.writeString(repo.resolve("target/out.class"), "x");
        assertEquals(first.tree(), revisions.read(repo).tree(), "ignored");
        Files.writeString(repo.resolve("core/src/B.java"), "class B {}\n");
        assertNotEquals(first.tree(), revisions.read(repo).tree(), "a file Git does not track yet counts");
    }

    @Test
    void aSubfolderHasItsOwnTreeThatAChangeElsewhereLeaves() throws Exception {
        WorkspaceRevision core = revisions.read(repo.resolve("core"));
        assertTrue(core.known());
        assertNotEquals(revisions.read(repo).tree(), core.tree(), "the folder's own tree, not the repository's");
        Files.writeString(repo.resolve("README.md"), "# changed\n");
        assertEquals(core.tree(), revisions.read(repo.resolve("core")).tree(), "a change outside it");
        Files.writeString(repo.resolve("core/src/A.java"), "class A { int y; }\n");
        assertNotEquals(core.tree(), revisions.read(repo.resolve("core")).tree(), "a change in it");
    }

    @Test
    void theRepositorysIndexAndWorkingTreeAreNeverTouched() throws Exception {
        Files.writeString(repo.resolve("core/src/A.java"), "class A { int z; }\n");
        Files.writeString(repo.resolve("new.txt"), "n\n");
        byte[] index = Files.readAllBytes(repo.resolve(".git/index"));
        String status = git(repo, "status", "--porcelain");
        revisions.read(repo);
        revisions.read(repo.resolve("core"));
        assertArrayEquals(index, Files.readAllBytes(repo.resolve(".git/index")), "the index is as it was");
        assertEquals(status, git(repo, "status", "--porcelain"), "nothing staged, nothing lost");
        assertEquals("", git(repo, "stash", "list"));
        assertTrue(Files.isRegularFile(repo.resolve(".git").resolve(AdeWorkspaceRevisions.INDEX)), "its own index");
    }

    @Test
    void noRepositoryOrNoFolderIsUnknown() throws Exception {
        Path plain = Files.createDirectories(dir.resolve("plain"));
        assertFalse(revisions.read(plain).known());
        assertFalse(revisions.read(dir.resolve("gone")).known());
        assertFalse(WorkspaceRevision.UNKNOWN.sameFiles(WorkspaceRevision.UNKNOWN), "unknown matches nothing");
    }

    @Test
    void aFolderWithNoTrackedFileIsTheEmptyTree() throws Exception {
        Path empty = Files.createDirectories(repo.resolve("empty"));
        assertEquals(AdeWorkspaceRevisions.EMPTY_TREE, revisions.read(empty).tree());
        Files.writeString(empty.resolve("x.txt"), "x");
        assertNotEquals(AdeWorkspaceRevisions.EMPTY_TREE, revisions.read(empty).tree());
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
