package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrThreads;
import com.editora.github.PrViewParser;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * A fake forge and git for the ADE's PR pane, banner and Open PR: it answers what a test set, at once, and records
 * every call. Nothing reaches a remote. FX thread.
 */
class FakePrHost implements AdePrHost {

    volatile AdePr.Branch branch =
            new AdePr.Branch(null, "agent/fix", "main", 2, 1, "origin/agent/fix", 0, "origin", "");
    volatile AdePr.Where where = AdePr.Where.on(Forge.GITHUB);
    volatile AdePr.Status status = AdePr.Status.NONE;
    volatile ProcessRunner.Result push = new ProcessRunner.Result(0, "", "");
    volatile ProcessRunner.Result create = new ProcessRunner.Result(0, "https://github.com/o/r/pull/42\n", "");
    volatile String log = "error: expected 1 but was 2\nBUILD FAILURE";

    /** Every call, in order: {@code branch}, {@code where}, {@code status 12 threads}, {@code push agent/fix}, … */
    final List<String> calls = new CopyOnWriteArrayList<>();

    final List<PrCreateArgs.Request> created = new CopyOnWriteArrayList<>();
    final List<String> opened = new CopyOnWriteArrayList<>();

    /** The base each {@link #branch} read was asked against, in order ({@code ""}: none). */
    final List<String> branchBases = new CopyOnWriteArrayList<>();

    @Override
    public void branch(Path folder, String b, String base, Consumer<AdePr.Branch> done) {
        calls.add("branch");
        branchBases.add(base == null ? "" : base);
        done.accept(branch);
    }

    /** What {@link #commits} answers: the branch's commits ahead of its base (the PR pane's commits, T10). */
    volatile AdePrCommits.Read commits = AdePrCommits.Read.NONE;

    @Override
    public void commits(Path folder, AdePr.Branch b, int max, Consumer<AdePrCommits.Read> done) {
        calls.add("commits " + b.head());
        done.accept(commits);
    }

    @Override
    public void where(Path folder, Consumer<AdePr.Where> done) {
        calls.add("where");
        done.accept(where);
    }

    /** The issues {@link #issues} answers (Start from an issue); a search keeps those whose title has its words. */
    volatile List<com.editora.github.IssueListParser.Issue> issues = List.of();

    /** Why {@link #issues} could not list them ({@code null}: it could), as a client with no network says. */
    volatile @Nullable String issuesError;

    /** The issues {@link #issue} reads, with their text; one not here could not be read. */
    final java.util.Map<Integer, com.editora.github.IssueViewParser.IssueDetail> details =
            new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void issues(
            Path folder,
            Forge forge,
            com.editora.github.GitHubListQuery query,
            Consumer<com.editora.github.GitHubService.IssueListResult> done) {
        calls.add("issues " + forge.id() + (query.search().isEmpty() ? "" : " " + query.search()));
        String error = issuesError;
        if (error != null) {
            done.accept(new com.editora.github.GitHubService.IssueListResult(false, List.of(), error));
            return;
        }
        String q = query.search().toLowerCase(java.util.Locale.ROOT);
        done.accept(new com.editora.github.GitHubService.IssueListResult(
                true,
                issues.stream()
                        .filter(i ->
                                i.title().toLowerCase(java.util.Locale.ROOT).contains(q))
                        .toList(),
                ""));
    }

    @Override
    public void issue(
            Path folder, Forge forge, int number, Consumer<com.editora.github.GitHubService.IssueViewResult> done) {
        calls.add("issue " + number);
        com.editora.github.IssueViewParser.IssueDetail d = details.get(number);
        done.accept(new com.editora.github.GitHubService.IssueViewResult(d, d == null ? "HTTP 404: Not Found" : ""));
    }

    @Override
    public void status(Path folder, Forge forge, int number, boolean threads, Consumer<AdePr.Status> done) {
        calls.add("status " + number + (threads ? " threads" : ""));
        done.accept(status);
    }

    /** What an Auto-fix poll answers; a queue when set, else {@link #watchAnswer}. */
    volatile com.editora.github.PrWatchAnswer watchAnswer = com.editora.github.PrWatchAnswer.failed("no answer set");

    /** Answers queued for the next polls, first first. */
    final java.util.Deque<com.editora.github.PrWatchAnswer> watchAnswers =
            new java.util.concurrent.ConcurrentLinkedDeque<>();

    /** Holds each Auto-fix poll's answer until the test runs it. */
    boolean holdWatch;

    final List<Runnable> heldWatches = new CopyOnWriteArrayList<>();

    @Override
    public void watch(
            Path folder,
            Forge forge,
            @Nullable String url,
            int number,
            com.editora.github.PrWatchMemo memo,
            Consumer<com.editora.github.PrWatchAnswer> done) {
        calls.add("watch " + number);
        com.editora.github.PrWatchAnswer a = watchAnswers.isEmpty() ? watchAnswer : watchAnswers.poll();
        if (holdWatch) {
            heldWatches.add(() -> done.accept(a));
            return;
        }
        done.accept(a);
    }

    /** What {@link #worktree} answers. */
    volatile AdePrHost.Worktree worktree = new AdePrHost.Worktree("agent/fix", List.of(), "");

    /** What {@link #conflictFiles} answers. */
    volatile List<String> conflicts = List.of();

    /** What {@link #isAncestor} answers. */
    volatile @Nullable Boolean ancestor = Boolean.TRUE;

    /** Whether {@link #worktree} holds its answer until the test runs {@link #heldWorktree}. */
    volatile boolean holdWorktree;

    /** The held worktree answer's delivery; null when none is held. */
    @Nullable
    Runnable heldWorktree;

    @Override
    public void worktree(Path folder, Consumer<AdePrHost.Worktree> done) {
        calls.add("worktree");
        if (holdWorktree) {
            AdePrHost.Worktree w = worktree;
            heldWorktree = () -> done.accept(w);
            return;
        }
        done.accept(worktree);
    }

    @Override
    public void conflictFiles(Path folder, String base, Consumer<List<String>> done) {
        calls.add("conflicts " + base);
        done.accept(conflicts);
    }

    @Override
    public void isAncestor(Path folder, String branch, String older, String newer, Consumer<@Nullable Boolean> done) {
        calls.add("ancestor " + older + " " + newer);
        done.accept(ancestor);
    }

    long watchCalls() {
        return calls.stream().filter(c -> c.startsWith("watch")).count();
    }

    @Override
    public void push(Path folder, String b, Consumer<ProcessRunner.Result> done) {
        calls.add("push " + b);
        done.accept(push);
    }

    @Override
    public void create(Path folder, Forge forge, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> done) {
        calls.add("create " + request.base());
        created.add(request);
        done.accept(create);
    }

    /** Holds the failing log until the test runs {@link #heldLog}. */
    boolean holdLog;

    /** The held log's delivery; null when none is held. */
    @Nullable
    Runnable heldLog;

    @Override
    public void failedLog(Path folder, Forge forge, List<ChecksParser.CheckRun> failing, Consumer<String> done) {
        calls.add("log " + failing.size());
        if (holdLog) {
            heldLog = () -> done.accept(log); // the test lets it arrive, as a slow forge would
            return;
        }
        done.accept(log);
    }

    @Override
    public void openPrInIde(Path folder, Forge forge, int number) {
        opened.add("pr " + forge.id() + " " + number);
    }

    @Override
    public void openInIde(Path folder, Path file, int line) {
        opened.add(file + ":" + line);
    }

    long statusCalls() {
        return calls.stream().filter(c -> c.startsWith("status")).count();
    }

    /** An open pull request {@code number} with {@code runs} and one review thread on {@code src/A.java} line 7. */
    static AdePr.Status open(int number, ChecksParser.CheckRun... runs) {
        return withState(number, "OPEN", runs);
    }

    static AdePr.Status withState(int number, String state, ChecksParser.CheckRun... runs) {
        PrViewParser.PrDetail pr = new PrViewParser.PrDetail(
                number,
                "Fix the parser",
                "",
                "me",
                "main",
                "agent/fix",
                state,
                "https://github.com/o/r/pull/" + number,
                3,
                1,
                "abc");
        PrThreads.Thread thread = new PrThreads.Thread(
                "T1",
                "src/A.java",
                false,
                7,
                7,
                false,
                false,
                List.of(new PrThreads.Comment("rev", "Rename this\nplease", "", "")),
                7);
        return new AdePr.Status(pr, List.of(runs), List.of(thread), "");
    }

    static ChecksParser.CheckRun check(String name, String bucket) {
        return new ChecksParser.CheckRun(name, "CI", bucket, "https://github.com/o/r/actions/runs/99/job/1");
    }
}
