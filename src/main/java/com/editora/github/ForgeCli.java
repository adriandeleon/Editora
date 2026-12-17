package com.editora.github;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * What one forge's command-line client is asked, and how its answers are read: the strategy {@link GitHubService}
 * runs on its lanes. {@link GhCli} speaks {@code gh}, {@link GlabCli} speaks {@code glab}; both answer in the same
 * records ({@link PrListParser.PullRequest}, {@link PrViewParser.PrDetail}, {@link RunListParser.WorkflowRun}, …),
 * so the tool window, the review tab and the status bar's checks do not know which forge they show.
 *
 * <p>Every method runs on a service lane, never the FX thread, through the {@link Calls} it is handed: those run
 * the client in the call's directory, on the right machine, with the forge's environment, killed when the call is
 * cancelled. Nothing here keeps state.
 */
public interface ForgeCli {

    /** One call's way of running the client — in its directory, logged or not, cancelled with it. */
    interface Calls {
        /** The working directory (the repository); {@code null} for a call that has none (creating a repository). */
        @Nullable
        Path dir();

        /** Runs the client and writes the command to the Output console's transcript. */
        ProcessRunner.Result logged(Duration timeout, String... args);

        /** Runs the client without writing to the transcript (polls, probes). */
        ProcessRunner.Result silent(Duration timeout, String... args);

        /** Runs the client with each output line handed to {@code tail} as it is written (a CI log of any size). */
        ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args);

        /** Runs {@code invocation}, its standard input fed from {@link GhInvocation#stdin()}; logged. */
        ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation);

        /**
         * Runs the client with its standard output written to file {@code to}, whatever its size and whether or not
         * it is text (a download); logged. The result's output is empty. A {@code Calls} that cannot write a file
         * answers {@link ForgeCli#UNSUPPORTED}.
         */
        default ProcessRunner.Result toFile(Duration timeout, Path to, String... args) {
            return new ProcessRunner.Result(1, "", UNSUPPORTED);
        }

        /** Whether the call was cancelled (a step of a sequence stops there). */
        boolean cancelled();
    }

    /** Which forge this client serves. */
    Forge forge();

    /**
     * Whether the client is installed and signed in: its version, then its sign-in state. {@code null} when it did
     * not answer in time — inconclusive, not evidence that it is missing.
     */
    GitHubService.@Nullable Availability probe(Calls c, Duration timeout);

    GitHubService.PrListResult listPrs(Calls c, GitHubListQuery query);

    GitHubService.PrViewResult prView(Calls c, int number);

    /** {@link #prView(Calls, int)}, its detail with {@link PrFacts} when {@code facts} (the ADE's PR pane). */
    default GitHubService.PrViewResult prView(Calls c, int number, boolean facts) {
        return prView(c, number);
    }

    /** The pull request's head commit as it is now, or {@code null} when it could not be read. */
    @Nullable
    String prHead(Calls c, int number);

    GitHubService.DiffResult prDiff(Calls c, int number);

    /** The files of a pull request whose whole diff the forge refused for its size. */
    GitHubService.PrFilesResult prFiles(Calls c, int number);

    ProcessRunner.Result prCheckout(Calls c, int number);

    ProcessRunner.Result prCreate(Calls c, PrCreateArgs.Request request);

    /**
     * Submits a review: the action, its body, and the line comments drafted in the review tab. Pinned to
     * {@code commitId} when it is known. May be several calls (GitLab); stops at the first that fails.
     */
    ProcessRunner.Result prReview(Calls c, PrReviewArgs.Request request);

    /** Runs a review-thread call that {@link ForgeReview} built (read, reply, resolve, the viewed marks). */
    default ProcessRunner.Result threads(Calls c, GhInvocation invocation) {
        return c.invoke(GitHubService.NETWORK, invocation);
    }

    /** The checked-out branch's pull request and its checks (the status bar's roll-up). */
    GitHubService.BranchChecks branchChecks(Calls c);

    /**
     * {@link #branchChecks(Calls)}, its detail with {@link PrFacts} when {@code facts} (the ADE's PR pane). A forge
     * whose answer has them anyway (GitLab) need not tell the two apart.
     */
    default GitHubService.BranchChecks branchChecks(Calls c, boolean facts) {
        return branchChecks(c);
    }

    /**
     * One Auto-fix poll of pull request {@code number} ({@code prUrl}, its web address, when known): its state, heads,
     * mergeability, auto-merge, the head's checks and its latest comments, with the signed-in login. Never writes to
     * the forge. {@code memo} keeps what a poll need not ask again (GitLab's viewer and authors' access).
     */
    default PrWatchAnswer prWatch(Calls c, @Nullable String prUrl, int number, PrWatchMemo memo) {
        return PrWatchAnswer.failed(UNSUPPORTED);
    }

    /**
     * When the forge's rate limit for {@link #prWatch} comes back (epoch milliseconds), read without spending any of
     * it; {@code 0} when this forge has no such call or it did not answer.
     */
    default long rateLimitReset(Calls c, @Nullable String prUrl) {
        return 0;
    }

    /** The checked-out branch's pull request, or {@code null} when it has none. */
    PrViewParser.@Nullable PrDetail currentBranchPr(Calls c, boolean logged);

    GitHubService.IssueListResult listIssues(Calls c, GitHubListQuery query);

    /**
     * Issue {@code number} with its text (the ADE's Start from an issue): its title, description, labels, state, author
     * and address. Never writes to the forge.
     */
    default GitHubService.IssueViewResult issueView(Calls c, int number) {
        return new GitHubService.IssueViewResult(null, UNSUPPORTED);
    }

    GitHubService.RunListResult listRuns(Calls c, GitHubListQuery query);

    /** A failed run's log, its last lines kept by {@code tail}. */
    GitHubService.RunLogResult runFailedLog(Calls c, long id, TailLines tail);

    ProcessRunner.Result runRerun(Calls c, long id, boolean failedOnly);

    ProcessRunner.Result runCancel(Calls c, long id);

    /**
     * Whether this forge's notifications of the repository can be listed and marked read here ({@link
     * #listNotifications}, {@link #markNotificationRead}, {@link #markAllNotificationsRead}): GitHub's notifications,
     * GitLab's To-Dos.
     */
    default boolean supportsNotifications() {
        return false;
    }

    /**
     * Whether the client's refusal of a notifications call says its token lacks the scope for them (then the message
     * names {@link #notificationScopeCommand}). GitHub's reading ({@link NotificationListParser#scopeMissing}).
     */
    default boolean notificationScopeMissing(@Nullable String error) {
        return NotificationListParser.scopeMissing(error);
    }

    /** The command a message names to give the client's token the scope notifications need. GitHub's. */
    default String notificationScopeCommand() {
        return "gh auth refresh -s notifications";
    }

    /**
     * The repository's notifications, unread ones or {@code all}, at least {@code limit} of them when there are that
     * many: whole pages, so a full last page says there may be more.
     */
    default GitHubService.NotificationListResult listNotifications(Calls c, boolean all, int limit) {
        return new GitHubService.NotificationListResult(false, List.of(), false, UNSUPPORTED);
    }

    /** Marks notification thread {@code threadId} read (a GitLab To-Do: done). */
    default ProcessRunner.Result markNotificationRead(Calls c, String threadId) {
        return new ProcessRunner.Result(1, "", UNSUPPORTED);
    }

    /** Marks the repository's notifications up to {@code lastReadAt} (ISO-8601) read (GitLab's To-Dos: done). */
    default ProcessRunner.Result markAllNotificationsRead(Calls c, String lastReadAt) {
        return new ProcessRunner.Result(1, "", UNSUPPORTED);
    }

    /**
     * Whether a run can be drilled into here: its jobs, one job's log, and the artifacts it uploaded ({@link #runJobs},
     * {@link #jobLog}, {@link #runArtifacts}, {@link #downloadArtifact}). GitHub's runs and GitLab's pipelines.
     */
    default boolean supportsRunJobs() {
        return false;
    }

    /**
     * Whether {@link #downloadArtifact} has the client write the files itself ({@code gh run download -D}): they land
     * where the client runs, which in a remote project is the remote host, not this machine. GitLab's archive is
     * streamed back and unpacked here.
     */
    default boolean artifactSavedWhereClientRuns() {
        return false;
    }

    /** The jobs of run {@code id}. */
    default GitHubService.JobsResult runJobs(Calls c, long id) {
        return new GitHubService.JobsResult(false, List.of(), UNSUPPORTED);
    }

    /**
     * Whether {@link #jobLog} gives a job's log only once the whole run has completed: {@code gh run view --job --log}
     * refuses a job still running and any job of a run still going. GitLab's trace is there while a job runs.
     */
    default boolean jobLogOnlyOnceRunEnds() {
        return false;
    }

    /** One job's whole log, its last lines kept by {@code tail}. */
    default GitHubService.RunLogResult jobLog(Calls c, long jobId, TailLines tail) {
        return new GitHubService.RunLogResult(false, List.of(), false, UNSUPPORTED);
    }

    /** The artifacts run {@code id} uploaded. */
    default GitHubService.ArtifactsResult runArtifacts(Calls c, long id) {
        return new GitHubService.ArtifactsResult(false, List.of(), UNSUPPORTED);
    }

    /** Downloads run {@code id}'s artifact {@code name} into folder {@code into}, unpacked. */
    default ProcessRunner.Result downloadArtifact(Calls c, long id, String name, java.nio.file.Path into) {
        return new ProcessRunner.Result(1, "", UNSUPPORTED);
    }

    /**
     * Downloads {@code artifact}, one that {@link #runArtifacts} listed for run {@code id}, into folder {@code into},
     * unpacked. By its name ({@link #downloadArtifact(Calls, long, String, Path)}) unless the forge names it by id.
     */
    default ProcessRunner.Result downloadArtifact(Calls c, long id, RunJobsParser.Artifact artifact, Path into) {
        return downloadArtifact(c, id, artifact.name(), into);
    }

    /** What a call this forge's client does not have answers. */
    String UNSUPPORTED = "not supported here";

    /** Whether the repository has anything for the tool window to show. */
    GitHubService.Activity activity(Calls c);

    /** The repository the client resolves for the call's directory, or {@code null} when it cannot tell. */
    RepoViewParser.@Nullable RepoInfo repoInfo(Calls c, boolean logged);

    /** The web address of {@code repoRelWithLine} ({@code path:line}) on {@code branch}, on stdout. */
    ProcessRunner.Result browse(Calls c, String repoRelWithLine, String branch);

    /**
     * The id {@link #runFailedLog} takes for the log behind a check's {@code link} (a failed check's "view log"), or
     * a value {@code <= 0} when the link names none.
     */
    default long logIdOfCheck(@Nullable String link) {
        return link == null ? -1 : ChecksPoll.runId(link);
    }

    /** The id a log header shows for log id {@code id} ({@link #runFailedLog}'s; a run's id as it is). */
    default long displayId(long id) {
        return id;
    }

    /** Whether the version line is a client recent enough for the checks roll-up. */
    boolean supportsChecks(String versionLine);

    /** The arguments of the client's sign-in command, for the messages that name it ({@code gh auth login}). */
    default List<String> loginCommand() {
        return List.of(forge().command(), "auth", "login");
    }
}
