package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.git.GitService;
import com.editora.git.GitServiceRecentChangesTest;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GitService#branchDiff}, what AI: Write Pull Request Description describes: the branch's commits since it
 * forked from the base, not the base's own later commits nor the uncommitted work.
 */
@Tag("fx")
class GitBranchDiffFxTest {

    @TempDir
    Path temp;

    private final GitService service = new GitService();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void stop() {
        service.shutdown();
    }

    private @Nullable String diff(Path repo, String base) throws Exception {
        CompletableFuture<@Nullable String> result = new CompletableFuture<>();
        service.branchDiff(repo, base, result::complete);
        return result.get(30, TimeUnit.SECONDS);
    }

    @Test
    void theBranchsOwnCommittedChangesSinceItForked() throws Exception {
        Path repo = Files.createDirectories(temp.resolve("repo"));
        GitServiceRecentChangesTest.git(repo, null, "init", "-q", "-b", "main");
        Files.writeString(repo.resolve("A.java"), "class A {}\n");
        GitServiceRecentChangesTest.commit(repo, 3, "Ada", "start");
        GitServiceRecentChangesTest.git(repo, null, "checkout", "-q", "-b", "feature");
        Files.writeString(repo.resolve("B.java"), "class B {}\n");
        GitServiceRecentChangesTest.commit(repo, 2, "Ada", "add B");
        GitServiceRecentChangesTest.git(repo, null, "checkout", "-q", "main");
        Files.writeString(repo.resolve("C.java"), "class C {}\n");
        GitServiceRecentChangesTest.commit(repo, 1, "Ada", "add C on main");
        GitServiceRecentChangesTest.git(repo, null, "checkout", "-q", "feature");
        Files.writeString(repo.resolve("A.java"), "class A { int uncommitted; }\n");

        String diff = diff(repo, "main");
        assertNotNull(diff);
        assertTrue(diff.contains("+class B {}"), diff);
        assertFalse(diff.contains("C.java"), "the base's later commit is not the branch's: " + diff);
        assertFalse(diff.contains("uncommitted"), "work not committed is not in the pull request: " + diff);

        assertNull(diff(repo, "-p"), "an option is no revision");
        assertNull(diff(repo, " "), "nor is a blank");
    }
}
