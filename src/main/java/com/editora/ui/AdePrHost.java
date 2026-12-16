package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrWatchAnswer;
import com.editora.github.PrWatchMemo;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * What the ADE's PR pane, banner and Open PR need from git and the Forge layer (docs/ade-side-panes.md, "The PR
 * pane"). {@link AdePrServices} is the app's: git as the ADE's worktrees run it, the folder's {@code GitService} for
 * the push, and a {@link com.editora.github.GitHubService} per forge for the rest. Tests hand in a fake and never reach
 * a remote. Every answer arrives on the FX thread; every call is made on it.
 */
interface AdePrHost {

    /**
     * The branch checked out in {@code folder} against {@code base} (blank or null: the branch the repository's
     * default remote calls its default, else none). {@code branch} is the chat's own when it has a worktree; null
     * reads the one checked out.
     */
    void branch(Path folder, @Nullable String branch, @Nullable String base, Consumer<AdePr.Branch> done);

    /**
     * The commits {@code branch} (as {@link #branch} read it) has that its base does not, newest first, at most
     * {@code max} (the PR pane's commits, T10 of docs/ade-ide-tools.md). FX thread answer. A host that reads none
     * answers at once.
     */
    default void commits(Path folder, AdePr.Branch branch, int max, Consumer<AdePrCommits.Read> done) {
        done.accept(AdePrCommits.Read.NONE);
    }

    /** Which forge {@code folder}'s repository is on, and whether its client is installed and signed in. */
    void where(Path folder, Consumer<AdePr.Where> done);

    /**
     * Pull request {@code number} on {@code forge} (0: the one of the branch checked out in {@code folder}), its
     * checks, and with {@code threads} its review threads.
     */
    void status(Path folder, Forge forge, int number, boolean threads, Consumer<AdePr.Status> done);

    /**
     * A chat's folder as Auto-fix reads it before a turn: the branch checked out and the uncommitted files.
     *
     * @param branch the branch checked out ({@code ""}: detached, or git could not tell)
     * @param dirty the paths {@code git status --porcelain} lists
     * @param error why git could not tell ({@code ""} when it could)
     */
    record Worktree(String branch, java.util.List<String> dirty, String error) {
        public Worktree {
            dirty = java.util.List.copyOf(dirty);
        }
    }

    /** Reads {@code folder}'s branch and uncommitted files with git, answered on the FX thread. */
    void worktree(Path folder, Consumer<Worktree> done);

    /**
     * The files that conflict between {@code folder}'s HEAD and {@code origin/<base>} after a fetch, worked out without
     * touching the worktree ({@code git merge-tree --write-tree --name-only}, Git 2.38 or later); empty when git cannot
     * tell. FX thread answer.
     */
    void conflictFiles(Path folder, String base, Consumer<java.util.List<String>> done);

    /**
     * Whether commit {@code older} is an ancestor of {@code newer} in {@code folder}'s repository, after fetching
     * {@code branch}: null when git cannot tell (a commit it does not have). FX thread answer.
     */
    void isAncestor(Path folder, String branch, String older, String newer, Consumer<@Nullable Boolean> done);

    /**
     * One Auto-fix poll of pull request {@code number} on {@code forge} at {@code url} ({@link
     * com.editora.github.ForgeCli#prWatch}): read-only, silent, answered on the FX thread. {@code memo} is the watch's.
     */
    void watch(
            Path folder, Forge forge, @Nullable String url, int number, PrWatchMemo memo, Consumer<PrWatchAnswer> done);

    /** Pushes {@code branch} from {@code folder}, setting its upstream when it has none. */
    void push(Path folder, String branch, Consumer<ProcessRunner.Result> done);

    /** Opens a pull request on {@code forge} from the branch checked out in {@code folder}; its address on stdout. */
    void create(Path folder, Forge forge, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> done);

    /** The end of the failing checks' logs, as the forge gives them ({@code ""} when it gives none). */
    void failedLog(Path folder, Forge forge, List<ChecksParser.CheckRun> failing, Consumer<String> done);

    /** Opens pull request {@code number} in the IDE's review view, in the IDE window on {@code folder}. */
    void openPrInIde(Path folder, Forge forge, int number);

    /** Opens {@code file} at {@code line} (1-based) in the IDE window on {@code folder}. */
    void openInIde(Path folder, Path file, int line);

    /**
     * The issues of {@code folder}'s repository on {@code forge} that {@code query} asks for, as the forge's client lists
     * them (Start from an issue, round-2 idea 10); {@code ok} false with the client's words when it could not list them
     * (no network). FX thread answer. A host that lists none answers at once, with none.
     */
    default void issues(
            Path folder,
            Forge forge,
            com.editora.github.GitHubListQuery query,
            Consumer<com.editora.github.GitHubService.IssueListResult> done) {
        done.accept(new com.editora.github.GitHubService.IssueListResult(true, List.of(), ""));
    }

    /**
     * Issue {@code number} of {@code folder}'s repository on {@code forge}, with its text (Start from an issue). FX
     * thread answer. A host that reads none answers at once, with none.
     */
    default void issue(
            Path folder, Forge forge, int number, Consumer<com.editora.github.GitHubService.IssueViewResult> done) {
        done.accept(new com.editora.github.GitHubService.IssueViewResult(null, ""));
    }

    /** Stops what the host keeps (the forge services' threads). */
    default void dispose() {}
}
