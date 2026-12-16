package com.editora.github;

import java.util.List;
import java.util.Locale;

import com.editora.diff.PatchParser;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.github.GitHubService.CHECKOUT;
import static com.editora.github.GitHubService.LOG;
import static com.editora.github.GitHubService.LOOKUP;
import static com.editora.github.GitHubService.NETWORK;
import static com.editora.github.GitHubService.PROBE;
import static com.editora.github.GitHubService.QUICK;

/**
 * {@code gh}, the GitHub CLI: the arguments of every call the GitHub integration makes, and how each answer is read.
 * The minimum is gh {@value GhVersion#MINIMUM} ({@link GhVersion}); {@code gh} resolves the host and
 * {@code owner/repo} from the working directory's remotes, so nothing about the repository lives in Editora.
 */
final class GhCli implements ForgeCli {

    static final GhCli INSTANCE = new GhCli();

    private GhCli() {}

    /** The fields asked of {@code gh pr view} ({@link PrViewParser}). */
    static final String PR_VIEW_FIELDS =
            "number,title,body,author,baseRefName,headRefName,headRefOid,state,url,additions,deletions,isDraft";

    /**
     * The fields of {@link PrFacts}, asked only by a read that shows them (the ADE's PR pane): GitHub works the merge
     * state out on request, which made each {@code gh pr view} about 200 ms slower, so the IDE's status-bar poll and
     * review view do not ask.
     */
    static final String PR_FACT_FIELDS = "createdAt,updatedAt,changedFiles,mergeable,mergeStateStatus,reviewDecision"
            + ",latestReviews,reviewRequests,labels,assignees,milestone,autoMergeRequest";

    /** The fields of a {@code gh pr view}: with {@code facts}, {@link #PR_FACT_FIELDS} too. */
    static String viewFields(boolean facts) {
        return facts ? PR_VIEW_FIELDS + "," + PR_FACT_FIELDS : PR_VIEW_FIELDS;
    }

    @Override
    public Forge forge() {
        return Forge.GITHUB;
    }

    /**
     * {@code gh --version}, then {@code gh auth status --json hosts} ({@link GhAuthStatus}), which — unlike the exit
     * code of plain {@code gh auth status} — tells "signed out" from "offline". A gh without {@code --json} there
     * (before 2.81) falls back to that exit code, where a failure can only be read as
     * {@link GitHubService.AuthState#UNVERIFIED} unless gh says outright that there is no login.
     */
    @Override
    public GitHubService.@Nullable Availability probe(Calls c, java.time.Duration timeout) {
        ProcessRunner.Result v;
        try {
            v = c.silent(timeout, "--version");
        } catch (RuntimeException notLaunchable) {
            return GitHubService.Availability.UNKNOWN;
        }
        if (v.timedOut()) {
            return null;
        }
        if (!v.ok()) {
            return GitHubService.Availability.UNKNOWN;
        }
        String version = GitHubService.firstLine(v.out());
        try {
            ProcessRunner.Result json = c.silent(timeout, "auth", "status", "--json", "hosts");
            if (json.timedOut()) {
                return GitHubService.Availability.found(version, GitHubService.AuthState.UNVERIFIED, List.of(), "");
            }
            GhAuthStatus.Parsed parsed = json.ok() ? GhAuthStatus.parse(json.out()) : null;
            if (parsed != null) {
                return GitHubService.Availability.found(
                        version,
                        GitHubService.authState(parsed.state()),
                        parsed.hosts(),
                        parsed.detail(),
                        parsed.accounts(),
                        parsed.rejected());
            }
            ProcessRunner.Result plain = c.silent(timeout, "auth", "status");
            if (plain.ok()) {
                return GitHubService.Availability.found(version, GitHubService.AuthState.SIGNED_IN, List.of(), "");
            }
            String said = (plain.err() + "\n" + plain.out()).toLowerCase(Locale.ROOT);
            boolean noLogin = !plain.timedOut() && said.contains("not logged in");
            return GitHubService.Availability.found(
                    version,
                    noLogin ? GitHubService.AuthState.SIGNED_OUT : GitHubService.AuthState.UNVERIFIED,
                    List.of(),
                    "");
        } catch (RuntimeException failed) {
            return GitHubService.Availability.found(version, GitHubService.AuthState.UNVERIFIED, List.of(), "");
        }
    }

    @Override
    public GitHubService.PrListResult listPrs(Calls c, GitHubListQuery query) {
        ProcessRunner.Result r = c.logged(NETWORK, query.prArgs().toArray(new String[0]));
        return r.ok()
                ? new GitHubService.PrListResult(true, PrListParser.parse(r.out()), "")
                : new GitHubService.PrListResult(false, List.of(), r.message());
    }

    @Override
    public GitHubService.PrViewResult prView(Calls c, int number) {
        return prView(c, number, false);
    }

    @Override
    public GitHubService.PrViewResult prView(Calls c, int number, boolean facts) {
        ProcessRunner.Result r = c.logged(NETWORK, "pr", "view", String.valueOf(number), "--json", viewFields(facts));
        PrViewParser.PrDetail d = r.ok() ? PrViewParser.parse(r.out()) : null;
        return new GitHubService.PrViewResult(d, d != null ? "" : r.message());
    }

    @Override
    public @Nullable String prHead(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "pr", "view", String.valueOf(number), "--json", "headRefOid");
        return r.ok() ? PrViewParser.headRefOid(r.out()) : null;
    }

    @Override
    public GitHubService.DiffResult prDiff(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "pr", "diff", String.valueOf(number));
        if (!r.ok()) {
            return new GitHubService.DiffResult(false, List.of(), r.message());
        }
        String text = r.outTruncated() ? GitHubService.wholeFileSections(r.out()) : r.out();
        return new GitHubService.DiffResult(true, PatchParser.parseAllSections(text), "", r.outTruncated());
    }

    /**
     * {@code gh api repos/{owner}/{repo}/pulls/<n>/files --paginate}: {@code gh} fills {@code {owner}/{repo}} and the
     * host in from the working directory's repository, as it does for {@code gh pr diff}.
     */
    @Override
    public GitHubService.PrFilesResult prFiles(Calls c, int number) {
        ProcessRunner.Result r =
                c.logged(NETWORK, "api", "repos/{owner}/{repo}/pulls/" + number + "/files?per_page=100", "--paginate");
        return r.ok()
                ? new GitHubService.PrFilesResult(true, PrFilesParser.parse(r.out()), "", r.outTruncated())
                : new GitHubService.PrFilesResult(false, new PrFilesParser.Result(List.of(), 0), r.message());
    }

    @Override
    public ProcessRunner.Result prCheckout(Calls c, int number) {
        return c.logged(CHECKOUT, "pr", "checkout", String.valueOf(number));
    }

    @Override
    public ProcessRunner.Result prCreate(Calls c, PrCreateArgs.Request request) {
        return c.invoke(NETWORK, request.ghInvocation());
    }

    @Override
    public ProcessRunner.Result prReview(Calls c, PrReviewArgs.Request request) {
        return c.invoke(NETWORK, request.ghInvocation());
    }

    /**
     * {@code gh pr view} (no number: the branch's pull request), then {@code gh pr checks <n> --json …} (gh 2.50+).
     * The JSON is parsed whatever the exit code: {@code gh pr checks} exits 1 (failing) / 8 (pending) with it still on
     * stdout.
     */
    @Override
    public GitHubService.BranchChecks branchChecks(Calls c) {
        return branchChecks(c, false);
    }

    @Override
    public GitHubService.BranchChecks branchChecks(Calls c, boolean facts) {
        ProcessRunner.Result view = c.silent(LOOKUP, "pr", "view", "--json", viewFields(facts));
        if (!view.ok()) {
            return GitHubService.noPullRequest(view.message())
                    ? GitHubService.BranchChecks.NONE
                    : GitHubService.BranchChecks.failed(view.message());
        }
        PrViewParser.PrDetail pr = PrViewParser.parse(view.out());
        if (pr == null || pr.number() <= 0) {
            return GitHubService.BranchChecks.NONE;
        }
        ProcessRunner.Result r = c.silent(
                LOOKUP, "pr", "checks", String.valueOf(pr.number()), "--json", "name,state,bucket,link,workflow");
        List<ChecksParser.CheckRun> runs = ChecksParser.parse(r.out());
        if (runs.isEmpty() && !r.ok() && !GitHubService.noChecks(r.message())) {
            return GitHubService.BranchChecks.failed(r.message()); // exit 1 / 8 still print the JSON
        }
        return new GitHubService.BranchChecks(true, pr, runs);
    }

    /**
     * {@code gh api graphql} with {@link GhPrWatch#QUERY}: one request, silent (a poll every few minutes would bury
     * the user's commands in the transcript). GraphQL errors exit 1 with the JSON still on stdout, so it is read
     * whatever the exit code.
     */
    @Override
    public PrWatchAnswer prWatch(Calls c, @Nullable String prUrl, int number, PrWatchMemo memo) {
        ProcessRunner.Result r = c.silent(LOOKUP, GhPrWatch.args(prUrl, number).toArray(new String[0]));
        if (r.timedOut()) {
            return PrWatchAnswer.failed(r.message());
        }
        return GhPrWatch.parse(r.out(), r.ok() ? "" : r.message());
    }

    /** {@code gh api rate_limit}, which GitHub does not count against the limit; the GraphQL budget's reset. */
    @Override
    public long rateLimitReset(Calls c, @Nullable String prUrl) {
        PrReviewArgs.Target t = PrReviewArgs.target(prUrl, 1);
        ProcessRunner.Result r = t == null
                ? c.silent(QUICK, "api", "rate_limit")
                : c.silent(QUICK, "api", "--hostname", t.host(), "rate_limit");
        return r.ok() ? GhPrWatch.graphqlReset(r.out()) : 0;
    }

    @Override
    public PrViewParser.@Nullable PrDetail currentBranchPr(Calls c, boolean logged) {
        String[] args = {"pr", "view", "--json", PR_VIEW_FIELDS};
        ProcessRunner.Result r = logged ? c.logged(LOOKUP, args) : c.silent(LOOKUP, args);
        return r.ok() ? PrViewParser.parse(r.out()) : null;
    }

    @Override
    public GitHubService.IssueListResult listIssues(Calls c, GitHubListQuery query) {
        ProcessRunner.Result r = c.logged(NETWORK, query.issueArgs().toArray(new String[0]));
        return r.ok()
                ? new GitHubService.IssueListResult(true, IssueListParser.parse(r.out()), "")
                : new GitHubService.IssueListResult(false, List.of(), r.message());
    }

    @Override
    public GitHubService.IssueViewResult issueView(Calls c, int number) {
        ProcessRunner.Result r =
                c.logged(NETWORK, "issue", "view", String.valueOf(number), "--json", IssueViewParser.FIELDS);
        if (!r.ok()) {
            return new GitHubService.IssueViewResult(null, r.message());
        }
        IssueViewParser.IssueDetail issue = IssueViewParser.parse(r.out());
        return new GitHubService.IssueViewResult(issue, issue == null ? "gh: no issue #" + number : "");
    }

    @Override
    public GitHubService.RunListResult listRuns(Calls c, GitHubListQuery query) {
        ProcessRunner.Result r = c.logged(NETWORK, query.runArgs().toArray(new String[0]));
        return r.ok()
                ? new GitHubService.RunListResult(true, RunListParser.parse(r.out()), "")
                : new GitHubService.RunListResult(false, List.of(), r.message());
    }

    /** {@code gh run view <id> --log-failed}: gh downloads the completed run's log archive and prints it. */
    @Override
    public GitHubService.RunLogResult runFailedLog(Calls c, long id, TailLines tail) {
        ProcessRunner.Result r = c.tail(LOG, tail, "run", "view", String.valueOf(id), "--log-failed");
        return r.ok()
                ? new GitHubService.RunLogResult(true, tail.lines(), tail.truncated(), "")
                : new GitHubService.RunLogResult(false, List.of(), false, r.message());
    }

    @Override
    public ProcessRunner.Result runRerun(Calls c, long id, boolean failedOnly) {
        return failedOnly
                ? c.logged(NETWORK, "run", "rerun", String.valueOf(id), "--failed")
                : c.logged(NETWORK, "run", "rerun", String.valueOf(id));
    }

    @Override
    public ProcessRunner.Result runCancel(Calls c, long id) {
        return c.logged(NETWORK, "run", "cancel", String.valueOf(id));
    }

    @Override
    public boolean supportsNotifications() {
        return true;
    }

    /**
     * {@code gh api repos/{owner}/{repo}/notifications?per_page=50[&all=true][&page=n]}, page after page until
     * {@code limit} rows are in or a page comes back short: gh has no command for notifications, and
     * {@code --paginate} would read every page there is.
     */
    @Override
    public GitHubService.NotificationListResult listNotifications(Calls c, boolean all, int limit) {
        List<NotificationListParser.Notification> out = new java.util.ArrayList<>();
        for (int page = 1; ; page++) {
            ProcessRunner.Result r = c.logged(NETWORK, "api", NotificationListParser.endpoint(all, page));
            if (!r.ok()) {
                return new GitHubService.NotificationListResult(false, List.of(), false, r.message());
            }
            List<NotificationListParser.Notification> got = NotificationListParser.parse(r.out());
            out.addAll(got);
            if (got.size() < NotificationListParser.PAGE_SIZE) {
                return new GitHubService.NotificationListResult(true, out, false, "");
            }
            if (out.size() >= limit || c.cancelled()) {
                return new GitHubService.NotificationListResult(true, out, true, "");
            }
        }
    }

    /** {@code gh api -X PATCH notifications/threads/<id>}: GitHub answers 205 and nothing else. */
    @Override
    public ProcessRunner.Result markNotificationRead(Calls c, String threadId) {
        if (!threadId.matches("\\d{1,20}")) {
            return new ProcessRunner.Result(1, "", "not a notification thread: " + threadId); // never a path or option
        }
        return c.logged(NETWORK, "api", "-X", "PATCH", "notifications/threads/" + threadId);
    }

    /** {@code gh api -X PUT repos/{owner}/{repo}/notifications -f last_read_at=<time>}: this repository's only. */
    @Override
    public ProcessRunner.Result markAllNotificationsRead(Calls c, String lastReadAt) {
        return c.logged(
                NETWORK, "api", "-X", "PUT", "repos/{owner}/{repo}/notifications", "-f", "last_read_at=" + lastReadAt);
    }

    @Override
    public boolean supportsRunJobs() {
        return true;
    }

    /** {@code gh run view <id> --json jobs}. */
    @Override
    public GitHubService.JobsResult runJobs(Calls c, long id) {
        ProcessRunner.Result r = c.logged(NETWORK, "run", "view", String.valueOf(id), "--json", "jobs");
        return r.ok()
                ? new GitHubService.JobsResult(true, RunJobsParser.jobs(r.out()), "")
                : new GitHubService.JobsResult(false, List.of(), r.message());
    }

    /** {@code gh run download -D} writes the artifact's files where gh runs. */
    @Override
    public boolean artifactSavedWhereClientRuns() {
        return true;
    }

    /** gh's {@code run view --log} refuses until the job and its whole run have completed. */
    @Override
    public boolean jobLogOnlyOnceRunEnds() {
        return true;
    }

    /** {@code gh run view --job <id> --log}: the whole job's log, its last lines kept. */
    @Override
    public GitHubService.RunLogResult jobLog(Calls c, long jobId, TailLines tail) {
        ProcessRunner.Result r = c.tail(LOG, tail, "run", "view", "--job", String.valueOf(jobId), "--log");
        return r.ok()
                ? new GitHubService.RunLogResult(true, tail.lines(), tail.truncated(), "")
                : new GitHubService.RunLogResult(false, List.of(), false, r.message());
    }

    /** {@code gh api repos/{owner}/{repo}/actions/runs/<id>/artifacts}: gh has no command that lists them. */
    @Override
    public GitHubService.ArtifactsResult runArtifacts(Calls c, long id) {
        ProcessRunner.Result r =
                c.logged(NETWORK, "api", "repos/{owner}/{repo}/actions/runs/" + id + "/artifacts?per_page=100");
        return r.ok()
                ? new GitHubService.ArtifactsResult(true, RunJobsParser.artifacts(r.out()), "")
                : new GitHubService.ArtifactsResult(false, List.of(), r.message());
    }

    /** {@code gh run download <id> -n <name> -D <folder>}: gh fetches the artifact's zip and unpacks it there. */
    @Override
    public ProcessRunner.Result downloadArtifact(Calls c, long id, String name, java.nio.file.Path into) {
        if (name.isBlank() || name.startsWith("-")) {
            return new ProcessRunner.Result(1, "", "not an artifact name: " + name); // never read as an option
        }
        return c.logged(LOG, "run", "download", String.valueOf(id), "-n", name, "-D", into.toString());
    }

    /**
     * A one-item probe of the open pull requests, then the open issues, then the workflow runs (last, so most
     * repositories never pay for it). A failed pull-request probe is {@link GitHubService.Activity#UNKNOWN}: every
     * GitHub repository can list its pull requests, so that failing means gh could not reach the repository.
     */
    @Override
    public GitHubService.Activity activity(Calls c) {
        ProcessRunner.Result prs = c.silent(PROBE, "pr", "list", "--limit", "1", "--json", "number");
        if (!prs.ok()) {
            return GitHubService.ssoRefused(prs.message())
                    ? GitHubService.Activity.DENIED
                    : GitHubService.Activity.UNKNOWN;
        }
        if (!PrListParser.parse(prs.out()).isEmpty()) {
            return GitHubService.Activity.YES;
        }
        ProcessRunner.Result issues = c.silent(PROBE, "issue", "list", "--limit", "1", "--json", "number");
        if (issues.ok() && !IssueListParser.parse(issues.out()).isEmpty()) {
            return GitHubService.Activity.YES;
        }
        ProcessRunner.Result runs = c.silent(PROBE, "run", "list", "--limit", "1", "--json", "databaseId");
        return runs.ok() && !RunListParser.parse(runs.out()).isEmpty()
                ? GitHubService.Activity.YES
                : GitHubService.Activity.NONE;
    }

    @Override
    public RepoViewParser.@Nullable RepoInfo repoInfo(Calls c, boolean logged) {
        String[] args = {"repo", "view", "--json", "nameWithOwner,defaultBranchRef,url"};
        ProcessRunner.Result r = logged ? c.logged(LOOKUP, args) : c.silent(LOOKUP, args);
        return r.ok() ? RepoViewParser.parse(r.out()) : null;
    }

    /** {@code gh browse --no-browser --branch <branch> -- <rel>:<line>}, which prints the URL. */
    @Override
    public ProcessRunner.Result browse(Calls c, String repoRelWithLine, String branch) {
        List<String> args = GitHubService.browseArgs(repoRelWithLine, branch);
        return c.logged(QUICK, args.toArray(new String[0]));
    }

    @Override
    public boolean supportsChecks(String versionLine) {
        return GhVersion.supportsChecksJson(versionLine);
    }
}
