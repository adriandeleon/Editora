package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.git.GitOperation;
import com.editora.git.GitRemotes;
import com.editora.git.GitService;
import com.editora.git.GitStatus;
import com.editora.git.GitWebLinks;
import com.editora.git.GitWorktrees;
import com.editora.git.StashParser;
import com.editora.io.PathKeys;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One reading of the repository the ADE's Git pane shows (docs/ade-side-panes.md, "Git"): its status, the operation in
 * progress, and its recent commits, branches, remotes, stashes, work trees and tags, all taken in one go so the pane
 * never mixes two readings. What the pane draws from it — the summary lines and the rows of each section — is worked
 * out here, pure, so it is tested without a window.
 *
 * @param kind      whether the folder is in a repository Git works in
 * @param root      the repository's top folder (its work tree's), null when none
 * @param refusal   Git's reason for {@link Kind#REFUSED}, else ""
 * @param status    {@code git status}: branch, upstream, ahead / behind, files
 * @param operation the merge, rebase, … the repository is in the middle of
 */
record AdeGitInfo(
        Kind kind,
        @Nullable Path root,
        String refusal,
        GitStatus status,
        GitOperation operation,
        List<GitService.Commit> commits,
        List<GitService.BranchInfo> branches,
        List<GitRemotes.Remote> remotes,
        List<StashParser.StashEntry> stashes,
        List<GitWorktrees.Worktree> worktrees,
        List<String> tags) {

    /** Most uncommitted files listed; the section's title still counts them all. */
    static final int MAX_FILES = 200;

    /** Most recent commits read. */
    static final int MAX_COMMITS = 20;

    /** Most local branches listed (the current one always first). */
    static final int MAX_BRANCHES = 50;

    /** Most tags listed, newest first. */
    static final int MAX_TAGS = 10;

    /** What kind of folder the reading found. */
    enum Kind {
        REPO,
        /** No repository here, or Git is not installed. */
        NOT_A_REPO,
        /** A repository Git refuses to work in (an unsafe owner, …): {@link #refusal} says why. */
        REFUSED
    }

    /** The pane's sections, in their order. */
    enum Section {
        CHANGES,
        COMMITS,
        BRANCHES,
        REMOTES,
        STASHES,
        WORKTREES,
        TAGS
    }

    AdeGitInfo {
        refusal = refusal == null ? "" : refusal;
        commits = List.copyOf(commits);
        branches = List.copyOf(branches);
        remotes = List.copyOf(remotes);
        stashes = List.copyOf(stashes);
        worktrees = List.copyOf(worktrees);
        tags = List.copyOf(tags);
    }

    /** A folder in no repository (or no Git here). */
    static AdeGitInfo none() {
        return new AdeGitInfo(
                Kind.NOT_A_REPO,
                null,
                "",
                GitStatus.NOT_A_REPO,
                GitOperation.NONE,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    /** A reading of the status alone ({@code operation} beside it), for the rail's Git badge. */
    static AdeGitInfo ofStatus(GitStatus status, GitOperation operation) {
        if (!status.isRepo()) {
            return none();
        }
        return new AdeGitInfo(
                Kind.REPO, null, "", status, operation, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of());
    }

    /** A repository Git will not work in, and why. */
    static AdeGitInfo refused(String why) {
        AdeGitInfo none = none();
        return new AdeGitInfo(
                Kind.REFUSED,
                null,
                why,
                none.status,
                none.operation,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    // --- the summary -------------------------------------------------------------------------------------------------

    /** Whether HEAD is on no branch. */
    boolean detached() {
        return GitService.isDetached(status.branch());
    }

    /**
     * The summary's first line: the branch checked out, or the commit a detached HEAD is at. A repository with no
     * commit yet names the branch its first commit will make.
     */
    String headLine() {
        if (kind == Kind.NOT_A_REPO) {
            return tr("ade.gitPane.notRepo");
        }
        if (kind == Kind.REFUSED) {
            return tr("ade.gitPane.refused", refusal);
        }
        if (detached()) {
            String at = commits.isEmpty() ? "" : commits.getFirst().shortHash();
            return at.isEmpty() ? tr("ade.gitPane.detached") : tr("ade.gitPane.detachedAt", at);
        }
        return commits.isEmpty()
                ? tr("ade.gitPane.branchNoCommits", status.branch())
                : tr("ade.gitPane.branch", status.branch());
    }

    /**
     * The summary's upstream line: how far the branch is from the branch it tracks, that the tracked branch is gone,
     * or that it tracks none (not pushed). Empty for a detached HEAD and outside a repository.
     */
    String upstreamLine() {
        if (kind != Kind.REPO || detached()) {
            return "";
        }
        String upstream = status.upstream();
        if (upstream == null || upstream.isBlank()) {
            return tr("ade.gitPane.noUpstream");
        }
        GitService.BranchInfo current = currentBranch();
        if (current != null && current.gone()) {
            return tr("ade.gitPane.upstreamGone", upstream);
        }
        int ahead = status.ahead();
        int behind = status.behind();
        if (ahead == 0 && behind == 0) {
            return tr("ade.gitPane.upToDate", upstream);
        }
        if (behind == 0) {
            return tr("ade.gitPane.ahead", upstream, ahead);
        }
        if (ahead == 0) {
            return tr("ade.gitPane.behind", upstream, behind);
        }
        return tr("ade.gitPane.aheadBehind", upstream, ahead, behind);
    }

    /** The summary's line for an operation in progress ("Rebase in progress: commit 2 of 5"), or "" for none. */
    String operationLine() {
        if (kind != Kind.REPO) {
            return "";
        }
        return switch (operation.kind()) {
            case NONE -> "";
            case MERGE -> tr("ade.gitPane.op.merge");
            case REBASE ->
                operation.total() > 0
                        ? tr("ade.gitPane.op.rebaseStep", operation.step(), operation.total())
                        : tr("ade.gitPane.op.rebase");
            case CHERRY_PICK -> tr("ade.gitPane.op.cherryPick");
            case REVERT -> tr("ade.gitPane.op.revert");
            case BISECT -> tr("ade.gitPane.op.bisect");
        };
    }

    /** How many uncommitted files there are of each kind. */
    record Counts(int staged, int changed, int untracked, int conflicts) {
        int total() {
            return staged + changed + untracked + conflicts;
        }
    }

    /** The uncommitted files, counted by kind: a file staged and changed again counts in both. */
    Counts counts() {
        int staged = 0;
        int changed = 0;
        int untracked = 0;
        int conflicts = 0;
        for (GitStatus.FileEntry e : status.files()) {
            if (e.unmerged()) {
                conflicts++;
                continue;
            }
            if (e.untracked()) {
                untracked++;
                continue;
            }
            if (e.staged()) {
                staged++;
            }
            if (e.unstaged()) {
                changed++;
            }
        }
        return new Counts(staged, changed, untracked, conflicts);
    }

    /** The summary's line for the work tree: what is uncommitted, by kind, or that nothing is. "" outside a repository. */
    String changesLine() {
        if (kind != Kind.REPO) {
            return "";
        }
        Counts c = counts();
        if (c.total() == 0) {
            return tr("ade.gitPane.clean");
        }
        List<String> parts = new ArrayList<>();
        if (c.conflicts() > 0) {
            parts.add(tr("ade.gitPane.count.conflicts", c.conflicts()));
        }
        if (c.staged() > 0) {
            parts.add(tr("ade.gitPane.count.staged", c.staged()));
        }
        if (c.changed() > 0) {
            parts.add(tr("ade.gitPane.count.changed", c.changed()));
        }
        if (c.untracked() > 0) {
            parts.add(tr("ade.gitPane.count.untracked", c.untracked()));
        }
        return String.join(" · ", parts);
    }

    /**
     * The summary's line naming the repository's top folder, when the pane's {@code folder} is not it (a folder deep in
     * a repository); "" otherwise.
     */
    String rootLine(@Nullable Path folder) {
        Path r = root;
        if (kind != Kind.REPO || r == null || folder == null || PathKeys.samePath(r, folder)) {
            return "";
        }
        return tr("ade.gitPane.root", r.toString());
    }

    /** The local branch checked out, from the branch list; null when detached or not listed. */
    GitService.@Nullable BranchInfo currentBranch() {
        if (detached()) {
            return null;
        }
        for (GitService.BranchInfo b : branches) {
            if (b.name().equals(status.branch())) {
                return b;
            }
        }
        return null;
    }

    // --- the sections' rows ------------------------------------------------------------------------------------------

    /**
     * One row of a section.
     *
     * @param glyph  a short mark of the row's kind or state (a status letter, ● for the current branch)
     * @param title  what the row names (a path, a subject, a branch)
     * @param detail a muted second part (a hash and date, a URL), or ""
     * @param said   the row in words, for a screen reader and Copy's neighbour
     * @param copy   what Copy puts on the clipboard (a path, a hash, a name, a URL)
     * @param file   a file Open opens in the IDE, or null
     * @param url    a web page Open opens, or null
     * @param mark   a style class of the row's state ("" for none): ade-git-current, ade-git-conflict, …
     */
    record Row(
            Section section,
            String glyph,
            String title,
            String detail,
            String said,
            String copy,
            @Nullable Path file,
            @Nullable String url,
            String mark) {}

    /** A section: its rows, and how many there are in all (more than the rows when the list was cut). */
    record Part(Section section, List<Row> rows, int total) {

        /** "Commits (20)", or "Changes (200 of 312)" when cut. */
        String title() {
            String name = tr("ade.gitPane.section." + section.name().toLowerCase(java.util.Locale.ROOT));
            return rows.size() < total
                    ? tr("ade.gitPane.sectionCut", name, rows.size(), total)
                    : tr("ade.gitPane.sectionCount", name, total);
        }
    }

    /**
     * The sections with something to show, in {@link Section} order: none outside a repository, no empty section,
     * and no Work Trees section for a repository with one work tree.
     */
    List<Part> parts() {
        List<Part> out = new ArrayList<>();
        if (kind != Kind.REPO) {
            return out;
        }
        add(out, Section.CHANGES, changeRows(), status.files().size());
        add(out, Section.COMMITS, commitRows(), commits.size());
        add(out, Section.BRANCHES, branchRows(), branches.size());
        add(out, Section.REMOTES, remoteRows(), remotes.size());
        add(out, Section.STASHES, stashRows(), stashes.size());
        if (worktrees.size() > 1) {
            add(out, Section.WORKTREES, worktreeRows(), worktrees.size());
        }
        add(out, Section.TAGS, tagRows(), tags.size());
        return out;
    }

    private static void add(List<Part> out, Section section, List<Row> rows, int total) {
        if (!rows.isEmpty()) {
            out.add(new Part(section, rows, Math.max(total, rows.size())));
        }
    }

    /** The uncommitted files, conflicts first, then as {@code git status} lists them. */
    List<Row> changeRows() {
        List<Row> conflicts = new ArrayList<>();
        List<Row> rest = new ArrayList<>();
        Path r = root;
        for (GitStatus.FileEntry e : status.files()) {
            String path = e.path();
            if (path == null || path.isEmpty()) {
                continue;
            }
            String glyph = changeGlyph(e);
            String word = changeWord(e);
            String full = e.origPath() == null ? path : tr("ade.gitPane.renamed", e.origPath(), path);
            // The file's name first, its folder muted after it: a long path cut at the column's edge kept the
            // folders and lost the name.
            String title =
                    e.origPath() == null ? nameOf(path) : tr("ade.gitPane.renamed", nameOf(e.origPath()), nameOf(path));
            String dir = folderOf(path);
            String detail = dir.isEmpty() ? word : tr("ade.gitPane.changeDetail", dir, word);
            Path file = r == null ? null : r.resolve(path);
            String mark = e.unmerged() ? "ade-git-conflict" : e.untracked() ? "ade-git-untracked" : "";
            Row row = new Row(
                    Section.CHANGES,
                    glyph,
                    title,
                    detail,
                    tr("ade.gitPane.said.change", word, full),
                    path,
                    file,
                    null,
                    mark);
            (e.unmerged() ? conflicts : rest).add(row);
            if (conflicts.size() + rest.size() >= MAX_FILES) {
                break;
            }
        }
        conflicts.addAll(rest);
        return conflicts;
    }

    /** The last part of a repository-relative path ({@code /}-separated; a folder's ends in {@code /}). */
    static String nameOf(String path) {
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int slash = p.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** The folder part of a repository-relative path, "" at the top. */
    static String folderOf(String path) {
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int slash = p.lastIndexOf('/');
        return slash < 0 ? "" : p.substring(0, slash);
    }

    /** A file's status as one letter: U conflict, ? untracked, else the staged letter, else the work tree's. */
    static String changeGlyph(GitStatus.FileEntry e) {
        if (e.unmerged()) {
            return "U";
        }
        if (e.untracked()) {
            return "?";
        }
        char c = e.index() != '.' ? e.index() : e.worktree();
        return String.valueOf(c == 'C' ? 'A' : c);
    }

    /** A file's status in words: "Conflict", "Untracked", "Staged, changed", "Deleted", …. */
    static String changeWord(GitStatus.FileEntry e) {
        if (e.unmerged()) {
            return tr("ade.gitPane.change.conflict");
        }
        if (e.untracked()) {
            return tr("ade.gitPane.change.untracked");
        }
        char c = e.index() != '.' ? e.index() : e.worktree();
        String what = switch (c) {
            case 'A', 'C' -> tr("ade.gitPane.change.added");
            case 'D' -> tr("ade.gitPane.change.deleted");
            case 'R' -> tr("ade.gitPane.change.renamed");
            case 'T' -> tr("ade.gitPane.change.typeChanged");
            default -> tr("ade.gitPane.change.modified");
        };
        if (e.staged() && e.unstaged()) {
            return tr("ade.gitPane.change.stagedAndChanged", what);
        }
        return e.staged() ? tr("ade.gitPane.change.staged", what) : what;
    }

    /**
     * The recent commits, newest first: the short hash in the glyph's place, the subject, then the date; the author is
     * in the row's words and tooltip (beside the subject it cut the subject short).
     */
    List<Row> commitRows() {
        List<Row> out = new ArrayList<>();
        for (GitService.Commit c : commits) {
            String full = tr("ade.gitPane.commitDetail", c.shortHash(), c.author(), c.date());
            out.add(new Row(
                    Section.COMMITS,
                    c.shortHash(),
                    c.subject(),
                    c.date(),
                    said(tr("ade.gitPane.said.commit", c.subject()), full),
                    c.hash(),
                    null,
                    null,
                    ""));
        }
        return out;
    }

    /** The local branches, the current one first, each with how far it is from the branch it tracks. */
    List<Row> branchRows() {
        List<GitService.BranchInfo> sorted = new ArrayList<>(branches);
        String head = detached() ? "" : status.branch();
        sorted.sort(java.util.Comparator.comparing(
                (GitService.BranchInfo b) -> !b.name().equals(head)));
        List<Row> out = new ArrayList<>();
        for (GitService.BranchInfo b : sorted) {
            if (out.size() >= MAX_BRANCHES) {
                break;
            }
            boolean current = b.name().equals(head);
            String detail = branchDetail(b);
            String said =
                    said(tr(current ? "ade.gitPane.said.currentBranch" : "ade.gitPane.said.branch", b.name()), detail);
            out.add(new Row(
                    Section.BRANCHES,
                    current ? "●" : "",
                    b.name(),
                    detail,
                    said,
                    b.name(),
                    null,
                    null,
                    current ? "ade-git-current" : ""));
        }
        return out;
    }

    /** "↑2 ↓1 origin/main", "origin/main gone", "origin/main", or "" for a branch that tracks none. */
    static String branchDetail(GitService.BranchInfo b) {
        String upstream = b.upstream() == null ? "" : b.upstream();
        if (upstream.isBlank()) {
            return "";
        }
        if (b.gone()) {
            return tr("ade.gitPane.branchGone", upstream);
        }
        StringBuilder out = new StringBuilder();
        if (b.ahead() > 0) {
            out.append('↑').append(b.ahead()).append(' ');
        }
        if (b.behind() > 0) {
            out.append('↓').append(b.behind()).append(' ');
        }
        return out.append(upstream).toString();
    }

    /** The remotes, each with its fetch URL; Open opens the repository's web page when the URL names one. */
    List<Row> remoteRows() {
        List<Row> out = new ArrayList<>();
        for (GitRemotes.Remote r : remotes) {
            String url = r.fetchUrl() == null || r.fetchUrl().isBlank() ? r.pushUrl() : r.fetchUrl();
            String shown = url == null ? "" : url;
            GitWebLinks.Repo web = shown.isEmpty() ? null : GitWebLinks.repo(shown);
            out.add(new Row(
                    Section.REMOTES,
                    "",
                    r.name(),
                    shown,
                    said(tr("ade.gitPane.said.remote", r.name()), shown),
                    shown,
                    null,
                    web == null ? null : web.base(),
                    ""));
        }
        return out;
    }

    /** The stashes, newest first: the message, then its {@code stash@{n}} and the branch it was made on. */
    List<Row> stashRows() {
        List<Row> out = new ArrayList<>();
        for (StashParser.StashEntry s : stashes) {
            String detail = tr("ade.gitPane.stashDetail", s.ref(), s.branch());
            out.add(new Row(
                    Section.STASHES,
                    "",
                    s.subject().isBlank() ? s.ref() : s.subject(),
                    detail,
                    said(tr("ade.gitPane.said.stash", s.subject().isBlank() ? s.ref() : s.subject()), detail),
                    s.ref(),
                    null,
                    null,
                    ""));
        }
        return out;
    }

    /**
     * The repository's work trees, this one (its top folder is {@link #root}) marked: each by its folder name, then its branch (or
     * the commit a detached one is at) and its path.
     */
    List<Row> worktreeRows() {
        Path here = root;
        List<Row> out = new ArrayList<>();
        for (GitWorktrees.Worktree w : worktrees) {
            if (w.bare()) {
                continue;
            }
            Path path = Path.of(w.path());
            boolean current = here != null && PathKeys.samePath(path, here);
            String name =
                    path.getFileName() == null ? w.path() : path.getFileName().toString();
            String on = w.detached() || w.branch().isBlank()
                    ? tr("ade.gitPane.worktreeDetached", shortHash(w.head()))
                    : w.branch();
            String detail = tr("ade.gitPane.worktreeDetail", on, w.path());
            out.add(new Row(
                    Section.WORKTREES,
                    current ? "●" : "",
                    name,
                    detail,
                    said(tr(current ? "ade.gitPane.said.currentWorktree" : "ade.gitPane.said.worktree", name), detail),
                    w.path(),
                    null,
                    null,
                    current ? "ade-git-current" : ""));
        }
        return out;
    }

    /** A row in words: what it names, then its detail when it has one. */
    static String said(String what, String detail) {
        return detail.isEmpty() ? what : tr("ade.gitPane.said.withDetail", what, detail);
    }

    private static String shortHash(@Nullable String hash) {
        return hash == null ? "" : hash.length() > 7 ? hash.substring(0, 7) : hash;
    }

    /** The newest tags. */
    List<Row> tagRows() {
        List<Row> out = new ArrayList<>();
        for (String t : tags) {
            if (out.size() >= MAX_TAGS) {
                break;
            }
            out.add(new Row(Section.TAGS, "", t, "", tr("ade.gitPane.said.tag", t), t, null, null, ""));
        }
        return out;
    }
}
