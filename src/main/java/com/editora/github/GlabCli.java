package com.editora.github;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.github.GitHubService.CHECKOUT;
import static com.editora.github.GitHubService.LOG;
import static com.editora.github.GitHubService.LOOKUP;
import static com.editora.github.GitHubService.NETWORK;
import static com.editora.github.GitHubService.PROBE;

/**
 * {@code glab}, the GitLab CLI. Reads go through {@code glab api} and the GitLab REST API, whose JSON is stable across
 * glab releases ({@link GlabJson} reads it); {@code glab} fills {@code :fullpath} and the instance in from the working
 * directory's remote, as {@code gh} does {@code {owner}/{repo}}. What glab does better than the API is left to glab:
 * {@code glab mr checkout} (fetch and track the merge request's branch) and {@code glab mr create}.
 *
 * <p>A merge request is the pull request, its {@code iid} the number; a pipeline is the workflow run, its {@code id}
 * the run id; the head pipeline's jobs are the checks. A failed job's log has the id {@link #JOB_FLAG}{@code | job}
 * so the checks card can ask for one job's log where a run row asks for a pipeline's.
 */
final class GlabCli implements ForgeCli {

    static final GlabCli INSTANCE = new GlabCli();

    /** Most items one page of the REST API holds. */
    static final int MAX_PER_PAGE = 100;

    /**
     * Set in a log id that names a job rather than a pipeline (the checks card's failed job). GitLab ids are far below
     * 2^62, so the flag cannot collide with one.
     */
    static final long JOB_FLAG = 1L << 62;

    private GlabCli() {}

    @Override
    public Forge forge() {
        return Forge.GITLAB;
    }

    /** Whether a version line is glab's ({@code glab 1.134.0 (589b73a5b)}). Pure. */
    static boolean isGlab(@Nullable String versionLine) {
        return versionLine != null
                && versionLine.strip().toLowerCase(Locale.ROOT).startsWith("glab");
    }

    /** A check's link is a job's page ({@code …/-/jobs/<id>}): its log is that job's ({@link #JOB_FLAG}). */
    @Override
    public long logIdOfCheck(@Nullable String link) {
        if (link == null) {
            return -1;
        }
        int at = link.indexOf("/-/jobs/");
        if (at < 0) {
            return -1;
        }
        int start = at + "/-/jobs/".length();
        int end = start;
        while (end < link.length() && Character.isDigit(link.charAt(end))) {
            end++;
        }
        if (end == start || end - start > 18) {
            return -1;
        }
        return JOB_FLAG | Long.parseLong(link.substring(start, end));
    }

    /** A job's log id carries {@link #JOB_FLAG}: the header shows the job's own id. */
    @Override
    public long displayId(long id) {
        return id & ~JOB_FLAG;
    }

    @Override
    public boolean supportsChecks(String versionLine) {
        return true; // the checks are read from the REST API, which every glab has
    }

    // --- sign-in ---------------------------------------------------------------------------------

    /**
     * {@code glab --version}, then {@code glab auth status --all --output json} ({@link GlabJson#authStatus}). It exits
     * 1 when any instance failed its check, with the JSON still on stdout, so the JSON is read whatever the exit code.
     * A glab that prints no JSON there (older) falls back to the exit code of plain {@code glab auth status}, and its
     * "no GitLab instances have been authenticated" when it says so.
     */
    @Override
    public GitHubService.@Nullable Availability probe(Calls c, Duration timeout) {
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
            ProcessRunner.Result json = c.silent(timeout, "auth", "status", "--all", "--output", "json");
            if (json.timedOut()) {
                return GitHubService.Availability.found(version, GitHubService.AuthState.UNVERIFIED, List.of(), "");
            }
            GhAuthStatus.Parsed parsed = GlabJson.authStatus(json.out());
            if (parsed != null) {
                return GitHubService.Availability.found(
                        version,
                        GitHubService.authState(parsed.state()),
                        parsed.hosts(),
                        parsed.detail(),
                        parsed.accounts(),
                        parsed.rejected());
            }
            String said = (json.err() + "\n" + json.out()).toLowerCase(Locale.ROOT);
            if (said.contains("no gitlab instances have been authenticated")
                    || said.contains("has not been authenticated")) {
                return GitHubService.Availability.found(version, GitHubService.AuthState.SIGNED_OUT, List.of(), "");
            }
            ProcessRunner.Result plain = c.silent(timeout, "auth", "status");
            if (plain.ok()) {
                return GitHubService.Availability.found(version, GitHubService.AuthState.SIGNED_IN, List.of(), "");
            }
            String plainSaid = (plain.err() + "\n" + plain.out()).toLowerCase(Locale.ROOT);
            GitHubService.AuthState state = plainSaid.contains("401")
                    ? GitHubService.AuthState.REJECTED
                    : plainSaid.contains("no gitlab instances") || plainSaid.contains("not authenticated")
                            ? GitHubService.AuthState.SIGNED_OUT
                            : GitHubService.AuthState.UNVERIFIED;
            return GitHubService.Availability.found(version, state, List.of(), "");
        } catch (RuntimeException failed) {
            return GitHubService.Availability.found(version, GitHubService.AuthState.UNVERIFIED, List.of(), "");
        }
    }

    // --- lists -----------------------------------------------------------------------------------

    /** A query parameter, URL-encoded. */
    private static String param(String key, String value) {
        return key + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * The REST endpoint of one page of a merge-request or issue list for {@code query}: its state ({@code opened},
     * {@code closed}, {@code merged}; none for all — an issue is never merged, so that lists the closed ones), "mine"
     * as {@code scope=created_by_me}, the search, newest first. Pure.
     */
    static String listEndpoint(String kind, GitHubListQuery query, int perPage, int page) {
        List<String> params = new ArrayList<>();
        GitHubListQuery.State state = "issues".equals(kind) && query.state() == GitHubListQuery.State.MERGED
                ? GitHubListQuery.State.CLOSED
                : query.state();
        switch (state) {
            case OPEN -> params.add("state=opened");
            case CLOSED -> params.add("state=closed");
            case MERGED -> params.add("state=merged");
            case ALL -> {}
        }
        if (query.mine()) {
            params.add("scope=created_by_me");
        }
        if (!query.search().isEmpty()) {
            params.add(param("search", query.search()));
        }
        params.add("order_by=created_at");
        params.add("sort=desc");
        params.add("per_page=" + perPage);
        params.add("page=" + page);
        return "projects/:fullpath/" + kind + "?" + String.join("&", params);
    }

    /** The endpoint of one page of the pipeline list (newest first; "mine" is not applied, as for gh's runs). Pure. */
    static String pipelinesEndpoint(int perPage, int page) {
        return "projects/:fullpath/pipelines?order_by=id&sort=desc&per_page=" + perPage + "&page=" + page;
    }

    /** What one paged read brings: its rows, or why the first page failed. */
    private record Paged(boolean ok, String out, String error) {}

    /**
     * Reads {@code limit} rows a page at a time ({@link #MAX_PER_PAGE} at most per page) until there are enough or a
     * page comes back short; the pages are concatenated as {@code --paginate} would print them. A later page that
     * fails keeps the rows read before it.
     */
    private static Paged pages(
            Calls c,
            int limit,
            java.util.function.BiFunction<Integer, Integer, String> endpoint,
            java.util.function.Function<String, Integer> count) {
        int perPage = Math.max(1, Math.min(MAX_PER_PAGE, limit));
        StringBuilder all = new StringBuilder();
        int read = 0;
        for (int page = 1; read < limit && !c.cancelled(); page++) {
            ProcessRunner.Result r = c.logged(NETWORK, "api", endpoint.apply(perPage, page));
            if (!r.ok()) {
                return page == 1 ? new Paged(false, "", r.message()) : new Paged(true, all.toString(), "");
            }
            int n = count.apply(r.out());
            all.append(r.out()).append('\n');
            read += n;
            if (n < perPage) {
                break;
            }
        }
        return new Paged(true, all.toString(), "");
    }

    @Override
    public GitHubService.PrListResult listPrs(Calls c, GitHubListQuery query) {
        Paged p = pages(
                c,
                query.fetchLimit(),
                (per, page) -> listEndpoint("merge_requests", query, per, page),
                out -> GlabJson.mergeRequests(out).size());
        if (!p.ok()) {
            return new GitHubService.PrListResult(false, List.of(), p.error());
        }
        List<PrListParser.PullRequest> all = GlabJson.mergeRequests(p.out());
        return new GitHubService.PrListResult(true, limit(all, query.fetchLimit()), "");
    }

    @Override
    public GitHubService.IssueListResult listIssues(Calls c, GitHubListQuery query) {
        Paged p = pages(
                c,
                query.fetchLimit(),
                (per, page) -> listEndpoint("issues", query, per, page),
                out -> GlabJson.issues(out).size());
        if (!p.ok()) {
            return new GitHubService.IssueListResult(false, List.of(), p.error());
        }
        return new GitHubService.IssueListResult(true, limit(GlabJson.issues(p.out()), query.fetchLimit()), "");
    }

    @Override
    public GitHubService.IssueViewResult issueView(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "api", "projects/:fullpath/issues/" + number);
        if (!r.ok()) {
            return new GitHubService.IssueViewResult(null, r.message());
        }
        IssueViewParser.IssueDetail issue = GlabJson.issueDetail(r.out());
        return new GitHubService.IssueViewResult(issue, issue == null ? "glab: no issue #" + number : "");
    }

    @Override
    public GitHubService.RunListResult listRuns(Calls c, GitHubListQuery query) {
        Paged p = pages(
                c,
                query.fetchLimit(),
                GlabCli::pipelinesEndpoint,
                out -> GlabJson.pipelines(out).size());
        if (!p.ok()) {
            return new GitHubService.RunListResult(false, List.of(), p.error());
        }
        return new GitHubService.RunListResult(true, limit(GlabJson.pipelines(p.out()), query.fetchLimit()), "");
    }

    private static <T> List<T> limit(List<T> all, int n) {
        return all.size() > n ? List.copyOf(all.subList(0, n)) : all;
    }

    // --- one merge request -----------------------------------------------------------------------

    private static String mr(int number) {
        return "projects/:fullpath/merge_requests/" + number;
    }

    @Override
    public GitHubService.PrViewResult prView(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "api", mr(number));
        PrViewParser.PrDetail d = r.ok() ? GlabJson.mergeRequest(r.out()) : null;
        return new GitHubService.PrViewResult(d, d != null ? "" : r.message());
    }

    @Override
    public @Nullable String prHead(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "api", mr(number));
        return r.ok() ? GlabJson.mergeRequestHead(r.out()) : null;
    }

    /**
     * The merge request's files with their hunks ({@code …/diffs}, every page; GitLab 15.7+), falling back to the
     * older {@code …/changes} where that endpoint does not exist. GitLab sends every file's own hunks, so there is no
     * "whole diff too large" refusal to fall back from: {@link #prFiles} is not needed.
     */
    @Override
    public GitHubService.DiffResult prDiff(Calls c, int number) {
        ProcessRunner.Result r = c.logged(NETWORK, "api", "--paginate", mr(number) + "/diffs?per_page=100");
        if (!r.ok() && r.message().contains("404")) {
            r = c.logged(NETWORK, "api", mr(number) + "/changes");
        }
        if (!r.ok()) {
            return new GitHubService.DiffResult(false, List.of(), r.message());
        }
        PrFilesParser.Result files = GlabJson.diffs(r.out());
        return new GitHubService.DiffResult(true, files.files(), "", r.outTruncated());
    }

    @Override
    public GitHubService.PrFilesResult prFiles(Calls c, int number) {
        GitHubService.DiffResult d = prDiff(c, number);
        return new GitHubService.PrFilesResult(
                d.ok(), new PrFilesParser.Result(d.files(), 0), d.error(), d.truncated());
    }

    @Override
    public ProcessRunner.Result prCheckout(Calls c, int number) {
        return c.logged(CHECKOUT, "mr", "checkout", String.valueOf(number));
    }

    /**
     * {@code glab mr create} with the description on standard input ({@code --description-file -}), the target branch,
     * draft, reviewers, assignees and labels, and {@code --yes} so it never stops to ask. The branch is already pushed
     * (the form offers that), so glab is told not to push.
     */
    @Override
    public ProcessRunner.Result prCreate(Calls c, PrCreateArgs.Request request) {
        return c.invoke(NETWORK, createInvocation(request));
    }

    /** The {@code glab mr create} call for {@code request}. Pure. */
    static GhInvocation createInvocation(PrCreateArgs.Request request) {
        List<String> args = new ArrayList<>(List.of(
                "mr", "create", "--title", request.title(), "--description-file", "-", "--yes", "--push=false"));
        if (!request.base().isBlank()) {
            args.add("--target-branch");
            args.add(request.base());
        }
        if (request.draft()) {
            args.add("--draft");
        }
        addJoined(args, "--reviewer", PrCreateArgs.handles(request.reviewers()));
        addJoined(args, "--assignee", PrCreateArgs.handles(request.assignees()));
        addJoined(args, "--label", PrCreateArgs.split(request.labels()));
        return new GhInvocation(args, request.body());
    }

    private static void addJoined(List<String> args, String flag, List<String> values) {
        for (String v : values) {
            args.add(flag + "=" + v);
        }
    }

    /**
     * A review on GitLab is several calls, in order, stopping at the first that fails: each line comment drafted in
     * the tab as a discussion on its line of the diff ({@link GlPositions}), the body as a comment on the merge
     * request, then — for Approve — the approval, pinned to the commit the tab loaded ({@code sha}: GitLab refuses it
     * when the head has moved). Drafts and a pinned approval first read the merge request's {@code diff_refs}; when the
     * head is no longer the one the tab loaded, nothing is sent. GitLab has no "request changes" review here: the form
     * does not offer it.
     */
    @Override
    public ProcessRunner.Result prReview(Calls c, PrReviewArgs.Request request) {
        GlabTarget target = GlabTarget.of(request.prUrl(), request.number());
        List<String> host = target == null ? List.of() : List.of("--hostname", target.host());
        String base = target == null ? mr(request.number()) : target.mergeRequest(request.number());
        List<PrLineDraft> drafts =
                request.drafts().stream().filter(d -> !d.body().isBlank()).toList();
        GlabJson.DiffRefs refs = null;
        Map<String, GlabJson.RawDiff> raw = Map.of();
        if (!drafts.isEmpty()) {
            ProcessRunner.Result view = c.logged(NETWORK, api(host, base));
            if (!view.ok()) {
                return view;
            }
            refs = GlabJson.diffRefs(view.out());
            if (refs == null) {
                return failure("glab: the merge request has no diff to place the comments on");
            }
            if (!request.commitId().isEmpty() && !refs.headSha().equalsIgnoreCase(request.commitId())) {
                return failure("glab: the merge request has new commits since the review was loaded (head "
                        + refs.headSha() + "); refresh the review and send it again");
            }
            ProcessRunner.Result diffs = c.logged(NETWORK, api(host, "--paginate", base + "/diffs?per_page=100"));
            if (!diffs.ok() && diffs.message().contains("404")) {
                diffs = c.logged(NETWORK, api(host, base + "/changes"));
            }
            if (!diffs.ok()) {
                return diffs;
            }
            raw = GlabJson.rawDiffs(diffs.out());
        }
        StringBuilder out = new StringBuilder();
        for (PrLineDraft d : drafts) {
            if (refs == null) {
                break; // drafts always read the refs first; unreachable
            }
            if (c.cancelled()) {
                return new ProcessRunner.Result(-1, out.toString(), ProcessRunner.CANCELLED);
            }
            GlabJson.RawDiff file = raw.get(d.path());
            String oldPath = file == null ? d.path() : file.oldPath();
            String newPath = file == null ? d.path() : file.newPath();
            String body = GlPositions.discussion(d, refs, oldPath, newPath, file == null ? "" : file.diff());
            ProcessRunner.Result r = c.invoke(
                    NETWORK,
                    new GhInvocation(
                            List.of(api(host, "--method", "POST", base + "/discussions", "--input", "-")), body));
            if (!r.ok()) {
                return r;
            }
            out.append(r.out()).append('\n');
        }
        if (!request.body().isBlank()) {
            ProcessRunner.Result r = c.invoke(
                    NETWORK,
                    new GhInvocation(
                            List.of(api(host, "--method", "POST", base + "/notes", "-F", "body=@-")), request.body()));
            if (!r.ok()) {
                return r;
            }
            out.append(r.out()).append('\n');
        }
        if (request.action() == PrReviewArgs.ReviewAction.APPROVE) {
            List<String> args = new ArrayList<>(List.of("--method", "POST", base + "/approve"));
            if (!request.commitId().isEmpty()) {
                args.add("-f");
                args.add("sha=" + request.commitId());
            }
            ProcessRunner.Result r = c.logged(NETWORK, api(host, args.toArray(new String[0])));
            if (!r.ok()) {
                return r;
            }
            out.append(r.out());
        }
        return new ProcessRunner.Result(0, out.toString(), "");
    }

    /** {@code api}, the {@code --hostname} pair (when known), then {@code rest}. */
    private static String[] api(List<String> host, String... rest) {
        List<String> args = new ArrayList<>();
        args.add("api");
        args.addAll(host);
        args.addAll(List.of(rest));
        return args.toArray(new String[0]);
    }

    private static ProcessRunner.Result failure(String message) {
        return new ProcessRunner.Result(1, "", message);
    }

    // --- checks ----------------------------------------------------------------------------------

    /**
     * The checked-out branch's open merge request ({@code :branch}, which glab fills in), then that merge request (its
     * head pipeline), then the head pipeline's jobs, as checks. A branch without a merge request costs one call.
     */
    @Override
    public GitHubService.BranchChecks branchChecks(Calls c) {
        ProcessRunner.Result list = c.silent(
                LOOKUP,
                "api",
                "projects/:fullpath/merge_requests",
                "--method",
                "GET",
                "-F",
                "source_branch=:branch",
                "-f",
                "state=opened");
        if (!list.ok()) {
            return GitHubService.BranchChecks.failed(list.message());
        }
        List<PrListParser.PullRequest> mrs = GlabJson.mergeRequests(list.out());
        if (mrs.isEmpty()) {
            return GitHubService.BranchChecks.NONE;
        }
        ProcessRunner.Result view = c.silent(LOOKUP, "api", mr(mrs.get(0).number()));
        if (!view.ok()) {
            return GitHubService.BranchChecks.failed(view.message());
        }
        PrViewParser.PrDetail pr = GlabJson.mergeRequest(view.out());
        if (pr == null) {
            return GitHubService.BranchChecks.NONE;
        }
        long pipeline = GlabJson.headPipeline(view.out());
        if (pipeline <= 0) {
            return new GitHubService.BranchChecks(true, pr, List.of());
        }
        ProcessRunner.Result jobs =
                c.silent(LOOKUP, "api", "projects/:fullpath/pipelines/" + pipeline + "/jobs?per_page=100");
        if (!jobs.ok()) {
            return GitHubService.BranchChecks.failed(jobs.message());
        }
        return new GitHubService.BranchChecks(true, pr, GlabJson.jobs(jobs.out()));
    }

    /** {@link GlPrWatch#poll}: the merge request, its notes, and its jobs while the pipeline runs or has failed. */
    @Override
    public PrWatchAnswer prWatch(Calls c, @Nullable String prUrl, int number, PrWatchMemo memo) {
        return GlPrWatch.poll(c, number, memo);
    }

    @Override
    public PrViewParser.@Nullable PrDetail currentBranchPr(Calls c, boolean logged) {
        String[] args = {
            "api",
            "projects/:fullpath/merge_requests",
            "--method",
            "GET",
            "-F",
            "source_branch=:branch",
            "-f",
            "state=opened"
        };
        ProcessRunner.Result r = logged ? c.logged(LOOKUP, args) : c.silent(LOOKUP, args);
        if (!r.ok()) {
            return null;
        }
        List<PrListParser.PullRequest> mrs = GlabJson.mergeRequests(r.out());
        if (mrs.isEmpty()) {
            return null;
        }
        PrListParser.PullRequest m = mrs.get(0);
        return new PrViewParser.PrDetail(
                m.number(),
                m.title(),
                "",
                m.authorLogin(),
                m.baseRefName(),
                m.headRefName(),
                m.state(),
                m.url(),
                0,
                0,
                "",
                m.draft(),
                GlabJson.mergeRequestFacts(r.out()));
    }

    // --- pipelines -------------------------------------------------------------------------------

    /**
     * The log of the failed jobs of pipeline {@code id} — each job's trace ({@code jobs/:id/trace}) after a line naming
     * it — or of the one job {@code id} names when it carries {@link #JOB_FLAG}. The last lines are kept, whatever the
     * size: the failure is at the end.
     */
    @Override
    public GitHubService.RunLogResult runFailedLog(Calls c, long id, TailLines tail) {
        List<GlabJson.Job> jobs;
        if ((id & JOB_FLAG) != 0) {
            jobs = List.of(new GlabJson.Job(id & ~JOB_FLAG, "", ""));
        } else {
            ProcessRunner.Result r = c.logged(
                    NETWORK, "api", "projects/:fullpath/pipelines/" + id + "/jobs?per_page=100&scope[]=failed");
            if (!r.ok()) {
                return new GitHubService.RunLogResult(false, List.of(), false, r.message());
            }
            jobs = GlabJson.failedJobs(r.out());
            if (jobs.isEmpty()) {
                return new GitHubService.RunLogResult(
                        false, List.of(), false, "glab: pipeline " + id + " has no failed jobs");
            }
        }
        for (GlabJson.Job job : jobs) {
            if (c.cancelled()) {
                break;
            }
            if (jobs.size() > 1 || !job.name().isEmpty()) {
                tail.add("── " + job.name() + (job.stage().isEmpty() ? "" : " (" + job.stage() + ")") + " ──");
            }
            ProcessRunner.Result r = c.tail(LOG, tail, "api", "projects/:fullpath/jobs/" + job.id() + "/trace");
            if (!r.ok()) {
                return new GitHubService.RunLogResult(false, List.of(), false, r.message());
            }
        }
        return new GitHubService.RunLogResult(true, tail.lines(), tail.truncated(), "");
    }

    /**
     * {@code failedOnly}: GitLab's retry, which runs a pipeline's failed and cancelled jobs again
     * ({@code POST pipelines/:id/retry}). Otherwise a new pipeline on the same ref ({@code POST pipeline} with the
     * ref read from the pipeline).
     */
    @Override
    public ProcessRunner.Result runRerun(Calls c, long id, boolean failedOnly) {
        if (failedOnly) {
            return c.logged(NETWORK, "api", "--method", "POST", "projects/:fullpath/pipelines/" + id + "/retry");
        }
        ProcessRunner.Result view = c.logged(NETWORK, "api", "projects/:fullpath/pipelines/" + id);
        if (!view.ok()) {
            return view;
        }
        String ref = GlabJson.pipelineRef(view.out());
        if (ref.isEmpty()) {
            return failure("glab: pipeline " + id + " names no ref to run again");
        }
        return c.logged(NETWORK, "api", "--method", "POST", "projects/:fullpath/pipeline", "-f", "ref=" + ref);
    }

    @Override
    public ProcessRunner.Result runCancel(Calls c, long id) {
        return c.logged(NETWORK, "api", "--method", "POST", "projects/:fullpath/pipelines/" + id + "/cancel");
    }

    // --- To-Dos (the Notifications segment) ------------------------------------------------------

    /** Most pending To-Dos Mark All reads before marking them done, a page of {@link #MAX_PER_PAGE} at a time. */
    static final int MAX_MARK_ALL = 1000;

    @Override
    public boolean supportsNotifications() {
        return true;
    }

    /**
     * The endpoint of page {@code page} ({@code perPage} each) of this project's To-Dos: the pending ones, or all of
     * them (pending and done). {@code :id} is the project's numeric id, which glab fills in from the working
     * directory's remote; GitLab's {@code project_id} filter takes only that. Pure.
     */
    static String todosEndpoint(boolean all, int perPage, int page) {
        return "todos?project_id=:id" + (all ? "" : "&state=pending") + "&per_page=" + perPage + "&page=" + page;
    }

    /**
     * {@code glab api todos?project_id=:id[&state=pending]&per_page=50&page=n}, page after page until {@code limit}
     * rows are in or a page comes back short, as GitHub's notifications are read.
     */
    @Override
    public GitHubService.NotificationListResult listNotifications(Calls c, boolean all, int limit) {
        List<NotificationListParser.Notification> out = new ArrayList<>();
        int perPage = NotificationListParser.PAGE_SIZE;
        for (int page = 1; ; page++) {
            ProcessRunner.Result r = c.logged(NETWORK, "api", todosEndpoint(all, perPage, page));
            if (!r.ok()) {
                return page == 1
                        ? new GitHubService.NotificationListResult(false, List.of(), false, r.message())
                        : new GitHubService.NotificationListResult(true, out, true, "");
            }
            List<NotificationListParser.Notification> got = GlabJson.todos(r.out());
            out.addAll(got);
            if (got.size() < perPage) {
                return new GitHubService.NotificationListResult(true, out, false, "");
            }
            if (out.size() >= limit || c.cancelled()) {
                return new GitHubService.NotificationListResult(true, out, true, "");
            }
        }
    }

    /** {@code glab api --method POST todos/<id>/mark_as_done}. */
    @Override
    public ProcessRunner.Result markNotificationRead(Calls c, String threadId) {
        if (!threadId.matches("\\d{1,19}")) {
            return failure("glab: not a To-Do: " + threadId); // never a path or an option
        }
        return c.logged(NETWORK, "api", "--method", "POST", "todos/" + threadId + "/mark_as_done");
    }

    /**
     * Marks this project's pending To-Dos made up to {@code lastReadAt} done, one by one ({@code POST
     * todos/<id>/mark_as_done}), stopping at the first refusal. GitLab's {@code POST todos/mark_as_done} marks every
     * To-Do of the user, in every project, and takes no project, so it is not used: the ids are read first
     * ({@link #MAX_MARK_ALL} at most), then marked.
     */
    @Override
    public ProcessRunner.Result markAllNotificationsRead(Calls c, String lastReadAt) {
        java.time.Instant until;
        try {
            until = java.time.Instant.parse(lastReadAt);
        } catch (java.time.format.DateTimeParseException e) {
            until = java.time.Instant.now();
        }
        List<String> ids = new ArrayList<>();
        for (int page = 1; ids.size() < MAX_MARK_ALL && !c.cancelled(); page++) {
            ProcessRunner.Result r = c.logged(NETWORK, "api", todosEndpoint(false, MAX_PER_PAGE, page));
            if (!r.ok()) {
                return r;
            }
            ids.addAll(GlabJson.pendingTodoIds(r.out(), until));
            if (GlabJson.todos(r.out()).size() < MAX_PER_PAGE) {
                break;
            }
        }
        int marked = 0;
        for (String id : ids) {
            if (c.cancelled()) {
                return new ProcessRunner.Result(-1, "", ProcessRunner.CANCELLED);
            }
            ProcessRunner.Result r = markNotificationRead(c, id);
            if (!r.ok()) {
                return r;
            }
            marked++;
        }
        return new ProcessRunner.Result(0, marked + " marked done", "");
    }

    /**
     * GitLab refuses a token without the {@code api} (or, to read, {@code read_api}) scope with 403 and
     * {@code insufficient_scope}. Any other 403 (a project the user cannot see, a blocked account) is not a missing
     * scope: signing in again would not help.
     */
    @Override
    public boolean notificationScopeMissing(@Nullable String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        return e.contains("insufficient_scope") || e.contains("insufficient scope");
    }

    /** A glab token is given its scopes when it is made: signing in again is how to change them. */
    @Override
    public String notificationScopeCommand() {
        return "glab auth login";
    }

    // --- a pipeline's jobs and artifacts ---------------------------------------------------------

    /** Most jobs of one pipeline read (ten pages): far more than a pipeline has. */
    static final int MAX_JOBS = 1000;

    @Override
    public boolean supportsRunJobs() {
        return true;
    }

    /** The endpoint of one page of pipeline {@code id}'s jobs (the latest try of each; GitLab's order). Pure. */
    static String jobsEndpoint(long id, int perPage, int page) {
        return "projects/:fullpath/pipelines/" + id + "/jobs?per_page=" + perPage + "&page=" + page;
    }

    /** Every page of pipeline {@code id}'s jobs, or why the first could not be read. */
    private static Paged pipelineJobs(Calls c, long id) {
        return pages(
                c,
                MAX_JOBS,
                (per, page) -> jobsEndpoint(id, per, page),
                out -> GlabJson.runJobs(out).size());
    }

    /** {@code glab api projects/:fullpath/pipelines/<id>/jobs}, page after page. */
    @Override
    public GitHubService.JobsResult runJobs(Calls c, long id) {
        Paged p = pipelineJobs(c, id);
        return p.ok()
                ? new GitHubService.JobsResult(true, GlabJson.runJobs(p.out()), "")
                : new GitHubService.JobsResult(false, List.of(), p.error());
    }

    /**
     * {@code glab api projects/:fullpath/jobs/<id>/trace}: the job's log as it is now, its last lines kept. Not
     * {@code glab ci trace}, which follows a running job until it ends.
     */
    @Override
    public GitHubService.RunLogResult jobLog(Calls c, long jobId, TailLines tail) {
        ProcessRunner.Result r = c.tail(LOG, tail, "api", "projects/:fullpath/jobs/" + jobId + "/trace");
        return r.ok()
                ? new GitHubService.RunLogResult(true, tail.lines(), tail.truncated(), "")
                : new GitHubService.RunLogResult(false, List.of(), false, r.message());
    }

    /**
     * A pipeline's artifacts are its jobs' archives: the jobs answer lists each one's ({@link
     * GlabJson#pipelineArtifacts}), named by its job.
     */
    @Override
    public GitHubService.ArtifactsResult runArtifacts(Calls c, long id) {
        Paged p = pipelineJobs(c, id);
        return p.ok()
                ? new GitHubService.ArtifactsResult(
                        true, GlabJson.pipelineArtifacts(p.out(), java.time.Instant.now()), "")
                : new GitHubService.ArtifactsResult(false, List.of(), p.error());
    }

    /** A GitLab artifact is named by its job's id: see the {@link RunJobsParser.Artifact} overload. */
    @Override
    public ProcessRunner.Result downloadArtifact(Calls c, long id, String name, java.nio.file.Path into) {
        return failure("glab: an artifact is downloaded by its job's id");
    }

    /**
     * {@code glab api projects/:fullpath/jobs/<job id>/artifacts}, its output (the job's {@code artifacts.zip}) written
     * to a file beside {@code into}, then unpacked into {@code into} by {@link ArtifactZip}, which refuses an archive
     * with an entry that would land outside it. The archive is fetched by job id, never by name, so a job name is
     * never an argument (it cannot be read as an option), and it is this pipeline's job, not the latest on its branch
     * ({@code glab job artifact <ref> <job>} would be). The downloaded file is deleted whatever happens.
     */
    @Override
    public ProcessRunner.Result downloadArtifact(
            Calls c, long id, RunJobsParser.Artifact artifact, java.nio.file.Path into) {
        if (artifact.id() <= 0) {
            return failure("glab: the artifact names no job");
        }
        java.nio.file.Path parent = into.toAbsolutePath().getParent();
        java.nio.file.Path zip = null;
        try {
            if (parent != null) {
                java.nio.file.Files.createDirectories(parent);
            }
            zip = parent != null
                    ? java.nio.file.Files.createTempFile(parent, ".editora-artifact-", ".zip")
                    : java.nio.file.Files.createTempFile("editora-artifact-", ".zip");
            ProcessRunner.Result r =
                    c.toFile(CHECKOUT, zip, "api", "projects/:fullpath/jobs/" + artifact.id() + "/artifacts");
            if (!r.ok()) {
                return r;
            }
            if (r.outTruncated()) {
                return failure("glab: the download of " + artifact.name() + " was cut short");
            }
            int files = ArtifactZip.extract(zip, into);
            return new ProcessRunner.Result(0, files + " files", "");
        } catch (java.io.IOException e) {
            return failure("glab: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } finally {
            if (zip != null) {
                try {
                    java.nio.file.Files.deleteIfExists(zip);
                } catch (java.io.IOException ignored) {
                    // a temporary file left behind; nothing else to do
                }
            }
        }
    }

    // --- the repository --------------------------------------------------------------------------

    /**
     * One-item probes of the open merge requests, the open issues, then the pipelines. A failed merge-request probe is
     * {@link GitHubService.Activity#UNKNOWN} (glab could not reach or resolve the project); issues can be switched off
     * per project, so their probe failing only means none.
     */
    @Override
    public GitHubService.Activity activity(Calls c) {
        ProcessRunner.Result mrs = c.silent(PROBE, "api", "projects/:fullpath/merge_requests?state=opened&per_page=1");
        if (!mrs.ok()) {
            return GitHubService.Activity.UNKNOWN;
        }
        if (!GlabJson.mergeRequests(mrs.out()).isEmpty()) {
            return GitHubService.Activity.YES;
        }
        ProcessRunner.Result issues = c.silent(PROBE, "api", "projects/:fullpath/issues?state=opened&per_page=1");
        if (issues.ok() && !GlabJson.issues(issues.out()).isEmpty()) {
            return GitHubService.Activity.YES;
        }
        ProcessRunner.Result pipes = c.silent(PROBE, "api", "projects/:fullpath/pipelines?per_page=1");
        return pipes.ok() && !GlabJson.pipelines(pipes.out()).isEmpty()
                ? GitHubService.Activity.YES
                : GitHubService.Activity.NONE;
    }

    @Override
    public RepoViewParser.@Nullable RepoInfo repoInfo(Calls c, boolean logged) {
        String[] args = {"api", "projects/:fullpath"};
        ProcessRunner.Result r = logged ? c.logged(LOOKUP, args) : c.silent(LOOKUP, args);
        return r.ok() ? GlabJson.project(r.out()) : null;
    }

    /**
     * The file's page on GitLab: the project's address ({@code projects/:fullpath}) followed by
     * {@code /-/blob/<branch>/<path>#L<line>} — glab has no {@code browse} that prints one. The branch is the
     * project's default when none is given.
     */
    @Override
    public ProcessRunner.Result browse(Calls c, String repoRelWithLine, String branch) {
        RepoViewParser.RepoInfo info = repoInfo(c, true);
        if (info == null || info.url().isBlank()) {
            return failure("glab: could not resolve the GitLab project of this repository");
        }
        return new ProcessRunner.Result(0, blobUrl(info, repoRelWithLine, branch), "");
    }

    /** {@code <project url>/-/blob/<branch>/<path>#L<line>} for {@code path:line}. Pure. */
    static String blobUrl(RepoViewParser.RepoInfo project, String repoRelWithLine, @Nullable String branch) {
        String rel = repoRelWithLine == null ? "" : repoRelWithLine;
        String line = "";
        int colon = rel.lastIndexOf(':');
        if (colon > 0 && rel.substring(colon + 1).chars().allMatch(Character::isDigit) && colon < rel.length() - 1) {
            line = rel.substring(colon + 1);
            rel = rel.substring(0, colon);
        }
        String ref = branch == null || branch.isBlank() ? project.defaultBranch() : branch.strip();
        StringBuilder url = new StringBuilder(project.url().replaceAll("/+$", ""));
        url.append("/-/blob/").append(pathSegments(ref)).append('/').append(pathSegments(rel));
        if (!line.isEmpty()) {
            url.append("#L").append(line);
        }
        return url.toString();
    }

    /** Each {@code /}-separated segment of {@code path} URL-encoded, the slashes kept. */
    private static String pathSegments(String path) {
        List<String> parts = new ArrayList<>();
        for (String s : path.split("/", -1)) {
            parts.add(GlabTarget.encode(s));
        }
        return String.join("/", parts);
    }
}
