package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.git.GitOperation;
import com.editora.git.GitRemotes;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.git.GitWorktrees;
import com.editora.git.StashParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE Git pane's reading of a repository ({@link AdeGitInfo}): the summary lines it draws and the rows of its
 * sections, from a status and lists given by hand.
 */
class AdeGitInfoTest {

    private static final Path ROOT = Path.of("/work/repo").toAbsolutePath();

    private static GitStatus.FileEntry file(String path, char index, char worktree) {
        return new GitStatus.FileEntry(path, index, worktree, null);
    }

    private static AdeGitInfo repo(GitStatus status) {
        return repo(status, GitOperation.NONE, List.of(), List.of(), List.of());
    }

    private static AdeGitInfo repo(
            GitStatus status,
            GitOperation operation,
            List<GitService.Commit> commits,
            List<GitService.BranchInfo> branches,
            List<GitWorktrees.Worktree> worktrees) {
        return new AdeGitInfo(
                AdeGitInfo.Kind.REPO,
                ROOT,
                "",
                status,
                operation,
                commits,
                branches,
                List.of(),
                List.of(),
                worktrees,
                List.of());
    }

    private static GitStatus onMain(String upstream, int ahead, int behind, List<GitStatus.FileEntry> files) {
        return new GitStatus(true, "main", upstream, ahead, behind, files);
    }

    private static GitService.Commit commit(String hash, String subject) {
        return new GitService.Commit(hash, hash.substring(0, 7), subject, "Ada", "2026-12-13");
    }

    @Test
    void theHeadLineNamesTheBranchOrTheCommitADetachedHeadIsAt() {
        assertEquals(
                "On branch main",
                repo(
                                onMain("", 0, 0, List.of()),
                                GitOperation.NONE,
                                List.of(commit("abcdef0123", "first")),
                                List.of(),
                                List.of())
                        .headLine());
        assertEquals(
                "On branch main, no commits yet",
                repo(onMain("", 0, 0, List.of())).headLine());
        GitStatus detached = new GitStatus(true, "(detached)", "", 0, 0, List.of());
        AdeGitInfo at = repo(detached, GitOperation.NONE, List.of(commit("abcdef0123", "x")), List.of(), List.of());
        assertEquals("Detached HEAD at abcdef0", at.headLine());
        assertEquals("", at.upstreamLine(), "a detached HEAD tracks nothing");
        assertEquals(
                "This folder is not in a Git repository.", AdeGitInfo.none().headLine());
        assertEquals(
                "Git will not work in this folder: unsafe owner",
                AdeGitInfo.refused("unsafe owner").headLine());
        assertTrue(AdeGitInfo.none().parts().isEmpty(), "no sections outside a repository");
        assertEquals("", AdeGitInfo.none().changesLine());
    }

    @Test
    void theUpstreamLineSaysHowFarTheBranchIsFromWhatItTracks() {
        assertEquals(
                "Tracks no remote branch: not pushed yet",
                repo(onMain("", 0, 0, List.of())).upstreamLine());
        assertEquals(
                "Up to date with origin/main",
                repo(onMain("origin/main", 0, 0, List.of())).upstreamLine());
        assertEquals(
                "1 commit to push to origin/main",
                repo(onMain("origin/main", 1, 0, List.of())).upstreamLine());
        assertEquals(
                "3 commits to pull from origin/main",
                repo(onMain("origin/main", 0, 3, List.of())).upstreamLine());
        assertEquals(
                "Diverged from origin/main: 2 to push, 1 to pull",
                repo(onMain("origin/main", 2, 1, List.of())).upstreamLine());
        AdeGitInfo gone = repo(
                onMain("origin/main", 0, 0, List.of()),
                GitOperation.NONE,
                List.of(),
                List.of(new GitService.BranchInfo("main", "origin/main", 0, 0, true)),
                List.of());
        assertEquals("Its remote branch origin/main is gone", gone.upstreamLine());
    }

    @Test
    void anOperationInProgressIsSaid() {
        AdeGitInfo rebase = repo(
                onMain("", 0, 0, List.of()),
                new GitOperation(GitOperation.Kind.REBASE, 2, 5, ""),
                List.of(),
                List.of(),
                List.of());
        assertEquals("Rebase in progress: commit 2 of 5", rebase.operationLine());
        AdeGitInfo merge = repo(
                onMain("", 0, 0, List.of()),
                new GitOperation(GitOperation.Kind.MERGE, 0, 0, "Merge"),
                List.of(),
                List.of(),
                List.of());
        assertEquals("Merge in progress", merge.operationLine());
        assertEquals("", repo(onMain("", 0, 0, List.of())).operationLine());
    }

    @Test
    void theChangesAreCountedByKindAndListedConflictsFirst() {
        AdeGitInfo info = repo(onMain(
                "",
                0,
                0,
                List.of(
                        file("src/A.java", 'M', '.'),
                        file("src/B.java", 'M', 'M'),
                        file("src/C.java", '.', 'D'),
                        file("notes.txt", '?', '?'),
                        file("pom.xml", 'U', 'U'))));
        AdeGitInfo.Counts c = info.counts();
        assertEquals(new AdeGitInfo.Counts(2, 2, 1, 1), c, "B is staged and changed again: it counts in both");
        assertEquals("Conflicts: 1 · Staged: 2 · Changed: 2 · Untracked: 1", info.changesLine());
        List<AdeGitInfo.Row> rows = info.changeRows();
        assertEquals("pom.xml", rows.getFirst().title(), "a conflict comes first");
        assertEquals("Conflict", rows.getFirst().detail(), "a file at the top has no folder to name");
        assertEquals("U", rows.getFirst().glyph());
        assertEquals("ade-git-conflict", rows.getFirst().mark());
        assertEquals(
                List.of("U", "M", "M", "D", "?"),
                rows.stream().map(AdeGitInfo.Row::glyph).toList());
        assertEquals("B.java", rows.get(2).title(), "the file's name first, so a cut row keeps it");
        assertEquals("src · Modified, staged and changed again", rows.get(2).detail());
        assertEquals("src · Deleted", rows.get(3).detail());
        assertEquals(ROOT.resolve("src/A.java"), rows.get(1).file(), "Open opens the file");
        assertEquals("src/A.java", rows.get(1).copy(), "Copy copies its path");
        assertEquals("Modified, staged: src/A.java", rows.get(1).said(), "in words, not by its letter alone");
        assertEquals("No uncommitted changes", repo(onMain("", 0, 0, List.of())).changesLine());
    }

    @Test
    void aRenameShowsBothNames() {
        AdeGitInfo info = repo(onMain("", 0, 0, List.of(new GitStatus.FileEntry("new.txt", 'R', '.', "old.txt"))));
        AdeGitInfo.Row row = info.changeRows().getFirst();
        assertEquals("old.txt → new.txt", row.title());
        assertEquals("Renamed, staged: old.txt → new.txt", row.said());
        assertEquals("R", row.glyph());
        assertEquals("new.txt", row.copy());
    }

    @Test
    void theCurrentBranchComesFirstAndSaysHowFarItIsFromItsUpstream() {
        AdeGitInfo info = repo(
                onMain("origin/main", 1, 0, List.of()),
                GitOperation.NONE,
                List.of(),
                List.of(
                        new GitService.BranchInfo("feature", "origin/feature", 0, 2, false),
                        new GitService.BranchInfo("main", "origin/main", 1, 0, false),
                        new GitService.BranchInfo("old", "origin/old", 0, 0, true),
                        new GitService.BranchInfo("local", "", 0, 0, false)),
                List.of());
        List<AdeGitInfo.Row> rows = info.branchRows();
        assertEquals(
                List.of("main", "feature", "old", "local"),
                rows.stream().map(AdeGitInfo.Row::title).toList());
        assertEquals("●", rows.getFirst().glyph());
        assertEquals("ade-git-current", rows.getFirst().mark());
        assertEquals("↑1 origin/main", rows.getFirst().detail());
        assertEquals("Current branch main, ↑1 origin/main", rows.getFirst().said());
        assertEquals("↓2 origin/feature", rows.get(1).detail());
        assertEquals("origin/old gone", rows.get(2).detail());
        assertEquals("", rows.get(3).detail());
        assertEquals("Branch local", rows.get(3).said(), "no detail, no dangling comma");
    }

    @Test
    void aSectionIsLeftOutWhenEmptyAndCutListsSayHowManyThereAre() {
        List<GitService.BranchInfo> branches = new ArrayList<>();
        for (int i = 0; i < AdeGitInfo.MAX_BRANCHES + 5; i++) {
            branches.add(new GitService.BranchInfo("b" + i, "", 0, 0, false));
        }
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            tags.add("v" + i);
        }
        AdeGitInfo info = new AdeGitInfo(
                AdeGitInfo.Kind.REPO,
                ROOT,
                "",
                onMain("", 0, 0, List.of()),
                GitOperation.NONE,
                List.of(commit("0123456789", "first")),
                branches,
                List.of(new GitRemotes.Remote("origin", "git@github.com:acme/app.git", "git@github.com:acme/app.git")),
                List.of(new StashParser.StashEntry(0, "stash@{0}", "main", "wip", "abc", 0L)),
                List.of(new GitWorktrees.Worktree(ROOT.toString(), "abc", "main", true, false, false, false, false)),
                tags);
        List<AdeGitInfo.Part> parts = info.parts();
        assertEquals(
                List.of(
                        AdeGitInfo.Section.COMMITS,
                        AdeGitInfo.Section.BRANCHES,
                        AdeGitInfo.Section.REMOTES,
                        AdeGitInfo.Section.STASHES,
                        AdeGitInfo.Section.TAGS),
                parts.stream().map(AdeGitInfo.Part::section).toList(),
                "no Uncommitted section for a clean tree, no Work Trees for one work tree");
        assertEquals("Branches (50 of 55)", parts.get(1).title());
        assertEquals("Tags (10 of 12)", parts.get(4).title());
        assertEquals("Recent Commits (1)", parts.getFirst().title());
        AdeGitInfo.Row remote = parts.get(2).rows().getFirst();
        assertEquals("https://github.com/acme/app", remote.url(), "Open opens the repository's web page");
        assertEquals("git@github.com:acme/app.git", remote.copy());
        AdeGitInfo.Row commit = parts.getFirst().rows().getFirst();
        assertEquals("0123456", commit.glyph(), "the short hash leads the row");
        assertEquals("2026-12-13", commit.detail());
        assertEquals("Commit first, 0123456 · Ada · 2026-12-13", commit.said(), "the author is in its words");
        assertEquals("0123456789", commit.copy(), "Copy copies the full hash");
        assertNull(commit.file());
    }

    @Test
    void theWorkTreesMarkThisOne() {
        Path other = Path.of("/work/repo-feature").toAbsolutePath();
        AdeGitInfo info = repo(
                onMain("", 0, 0, List.of()),
                GitOperation.NONE,
                List.of(),
                List.of(),
                List.of(
                        new GitWorktrees.Worktree(other.toString(), "abc", "feature", true, false, false, false, false),
                        new GitWorktrees.Worktree(
                                ROOT.toString(), "0123456789", "", false, false, true, false, false)));
        List<AdeGitInfo.Row> rows = info.worktreeRows();
        assertEquals("repo-feature", rows.getFirst().title());
        assertEquals("", rows.getFirst().glyph());
        assertEquals("●", rows.get(1).glyph(), "the work tree the pane reads");
        assertTrue(
                rows.get(1).detail().startsWith("detached at 0123456 · "),
                rows.get(1).detail());
        assertTrue(info.parts().stream().anyMatch(p -> p.section() == AdeGitInfo.Section.WORKTREES));
    }

    @Test
    void theRootLineShowsOnlyForAFolderInsideTheRepository() {
        AdeGitInfo info = repo(onMain("", 0, 0, List.of()));
        assertEquals("", info.rootLine(ROOT));
        assertEquals("Repository: " + ROOT, info.rootLine(ROOT.resolve("sub")));
    }
}
