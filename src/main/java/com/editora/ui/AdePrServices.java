package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.config.Settings;
import com.editora.git.GitSafety;
import com.editora.git.GitService;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.GhInvocation;
import com.editora.github.GitHubRemote;
import com.editora.github.GitHubService;
import com.editora.github.PrCreateArgs;
import com.editora.github.PrViewParser;
import com.editora.process.ProcessRunner;
import com.editora.project.ProjectServicesRegistry;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The app's {@link AdePrHost}: git as the ADE's worktrees run it ({@link AdeWorktrees.Git}, off the FX thread), the
 * push through the folder's own {@code GitService} (its credential prompts and push rules, as the IDE's Push), and the
 * Forge layer through one {@link GitHubService} per forge, which this window keeps and stops when it closes. No
 * second client: the same calls the IDE's GitHub and GitLab tool windows make.
 */
final class AdePrServices implements AdePrHost {

    private final WindowManager windows;
    private final Supplier<Settings> settings;
    private final AdeWorktrees.Git git;
    private final Map<Forge, GitHubService> services = new EnumMap<>(Forge.class);
    private @Nullable ExecutorService reads;

    AdePrServices(WindowManager windows, Supplier<Settings> settings) {
        this(windows, settings, AdeWorktrees.SYSTEM);
    }

    AdePrServices(WindowManager windows, Supplier<Settings> settings, AdeWorktrees.Git git) {
        this.windows = windows;
        this.settings = settings;
        this.git = git;
    }

    // --- git -----------------------------------------------------------------------------------------------------

    @Override
    public void branch(Path folder, @Nullable String branch, @Nullable String base, Consumer<AdePr.Branch> done) {
        off(() -> readBranch(git, folder, branch, base), done);
    }

    /** Reads {@link AdePr.Branch} with git, blocking. */
    static AdePr.Branch readBranch(AdeWorktrees.Git git, Path folder, @Nullable String branch, @Nullable String base) {
        ProcessRunner.Result top = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank()) {
            return AdePr.Branch.failed(tr("ade.pr.problem.noRepo"));
        }
        Path repo = Path.of(top.out().strip());
        String name = branch == null || branch.isBlank() ? "" : branch.strip();
        if (name.isEmpty()) {
            ProcessRunner.Result head = git.run(folder, false, "rev-parse", "--abbrev-ref", "HEAD");
            name = head.ok() ? head.out().strip() : "";
            if (name.equals("HEAD")) {
                name = ""; // detached
            }
        }
        if (!name.isEmpty() && !GitSafety.isSafeRevision(name)) {
            name = "";
        }
        String remote = remoteOf(git, folder, name);
        String upstream = "";
        int unpushed = 0;
        if (!name.isEmpty()) {
            ProcessRunner.Result up =
                    git.run(folder, false, "rev-parse", "--abbrev-ref", "--symbolic-full-name", name + "@{upstream}");
            if (up.ok() && !up.out().isBlank()) {
                upstream = up.out().strip();
                unpushed = count(git.run(folder, false, "rev-list", "--count", upstream + ".." + name));
            }
        }
        String baseName = base == null ? "" : base.strip();
        if (baseName.isEmpty() && !remote.isEmpty()) {
            ProcessRunner.Result head =
                    git.run(folder, false, "symbolic-ref", "--quiet", "--short", "refs/remotes/" + remote + "/HEAD");
            String ref = head.ok() ? head.out().strip() : "";
            baseName = ref.startsWith(remote + "/") ? ref.substring(remote.length() + 1) : "";
        }
        int ahead = 0;
        int behind = 0;
        String baseRef = "";
        if (!name.isEmpty() && !baseName.isEmpty() && GitSafety.isSafeRevision(baseName)) {
            baseRef = baseName;
            if (!git.run(folder, false, "rev-parse", "--verify", "--quiet", baseName + "^{commit}")
                            .ok()
                    && !remote.isEmpty()) {
                baseRef = remote + "/" + baseName;
            }
            ProcessRunner.Result lr =
                    git.run(folder, false, "rev-list", "--left-right", "--count", baseRef + "..." + name);
            String[] parts = lr.ok() ? lr.out().strip().split("\\s+") : new String[0];
            if (parts.length == 2) {
                behind = parse(parts[0]);
                ahead = parse(parts[1]);
            }
        }
        String head = "";
        if (!name.isEmpty()) {
            ProcessRunner.Result h = git.run(folder, false, "rev-parse", "--verify", "--quiet", name + "^{commit}");
            head = h.ok() ? h.out().strip() : "";
        }
        return new AdePr.Branch(repo, name, baseName, ahead, behind, upstream, unpushed, remote, "", head, baseRef);
    }

    @Override
    public void commits(Path folder, AdePr.Branch branch, int max, Consumer<AdePrCommits.Read> done) {
        off(() -> readCommits(git, folder, branch, max), done);
    }

    /**
     * The commits {@code branch} has that its base does not, newest first, at most {@code max} (T10 of
     * docs/ade-ide-tools.md): one {@code git log <baseRef>..<branch> -n max+1}, blocking. None for a branch with no
     * base, or none ahead of it.
     */
    static AdePrCommits.Read readCommits(AdeWorktrees.Git git, Path folder, AdePr.Branch branch, int max) {
        String name = branch.name();
        String baseRef = branch.baseRef();
        if (name.isEmpty()
                || baseRef.isEmpty()
                || branch.ahead() == 0
                || !GitSafety.isSafeRevision(name)
                || !GitSafety.isSafeRevision(baseRef)) {
            return AdePrCommits.Read.NONE;
        }
        ProcessRunner.Result r = git.run(
                folder,
                false,
                "log",
                "--no-color",
                AdePrCommits.FORMAT,
                "-n",
                String.valueOf(max + 1),
                baseRef + ".." + name,
                "--");
        return r.ok() ? AdePrCommits.parse(r.out(), max) : AdePrCommits.Read.failed(r.message());
    }

    /** The remote {@code branch} pushes to: its configured one, else {@code origin}, else the first; "" with none. */
    private static String remoteOf(AdeWorktrees.Git git, Path folder, String branch) {
        ProcessRunner.Result all = git.run(folder, false, "remote");
        List<String> remotes = all.ok()
                ? all.out().lines().map(String::strip).filter(s -> !s.isEmpty()).toList()
                : List.of();
        if (remotes.isEmpty()) {
            return "";
        }
        if (!branch.isEmpty()) {
            ProcessRunner.Result own = git.run(folder, false, "config", "--get", "branch." + branch + ".remote");
            String r = own.ok() ? own.out().strip() : "";
            if (remotes.contains(r)) {
                return r;
            }
        }
        return remotes.contains("origin") ? "origin" : remotes.get(0);
    }

    private static int count(ProcessRunner.Result r) {
        return r.ok() ? parse(r.out().strip()) : 0;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public void push(Path folder, String branch, Consumer<ProcessRunner.Result> done) {
        off(() -> readBranch(git, folder, branch, null), b -> {
            Path top = b.top();
            if (top == null || !b.error().isEmpty()) {
                done.accept(new ProcessRunner.Result(1, "", b.error()));
                return;
            }
            if (b.remote().isEmpty()) {
                done.accept(new ProcessRunner.Result(1, "", tr("ade.pr.problem.noRemote")));
                return;
            }
            ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(top, "ade-pr:" + top);
            String[] args = GitService.pushArgs(b.name(), b.upstream(), b.remote());
            lease.services()
                    .git()
                    .runNetwork(
                            top,
                            r -> {
                                lease.close();
                                done.accept(r);
                            },
                            args);
        });
    }

    // --- the forge -----------------------------------------------------------------------------------------------

    /** The window's service for {@code forge}, pointed at its configured client. FX thread. */
    private GitHubService service(Forge forge) {
        GitHubService s = services.computeIfAbsent(forge, GitHubService::new);
        s.setCommand(forge.configuredPath(settings.get()));
        return s;
    }

    @Override
    public void issues(
            Path folder,
            Forge forge,
            com.editora.github.GitHubListQuery query,
            Consumer<com.editora.github.GitHubService.IssueListResult> done) {
        GitHubService s = service(forge);
        s.setLocation(folder);
        s.listIssues(folder, query, done);
    }

    @Override
    public void issue(
            Path folder, Forge forge, int number, Consumer<com.editora.github.GitHubService.IssueViewResult> done) {
        GitHubService s = service(forge);
        s.setLocation(folder);
        s.viewIssue(folder, number, done);
    }

    @Override
    public void worktree(Path folder, Consumer<AdePrHost.Worktree> done) {
        off(() -> readWorktree(git, folder), done);
    }

    /** Reads {@link AdePrHost.Worktree} with git, blocking. */
    static AdePrHost.Worktree readWorktree(AdeWorktrees.Git git, Path folder) {
        ProcessRunner.Result head = git.run(folder, false, "rev-parse", "--abbrev-ref", "HEAD");
        if (!head.ok()) {
            return new AdePrHost.Worktree("", java.util.List.of(), head.message());
        }
        String branch = head.out().strip();
        ProcessRunner.Result status = git.run(folder, false, "status", "--porcelain", "--untracked-files=normal");
        if (!status.ok()) {
            return new AdePrHost.Worktree(branch.equals("HEAD") ? "" : branch, java.util.List.of(), status.message());
        }
        java.util.List<String> dirty = new java.util.ArrayList<>();
        for (String line : status.out().split("\\R")) {
            if (line.length() > 3) {
                dirty.add(line.substring(3).strip());
            }
        }
        return new AdePrHost.Worktree(branch.equals("HEAD") ? "" : branch, dirty, "");
    }

    @Override
    public void conflictFiles(Path folder, String base, Consumer<java.util.List<String>> done) {
        off(() -> readConflictFiles(git, folder, base), done);
    }

    /** The conflicted paths of a merge of {@code origin/<base>} into HEAD, without touching the worktree; blocking. */
    static java.util.List<String> readConflictFiles(AdeWorktrees.Git git, Path folder, String base) {
        String b = base.strip();
        if (b.isEmpty() || !com.editora.git.GitSafety.isSafeRevision(b)) {
            return java.util.List.of();
        }
        git.run(folder, true, "fetch", "--quiet", "origin", b);
        ProcessRunner.Result r = git.run(
                folder, true, "merge-tree", "--write-tree", "--name-only", "--no-messages", "HEAD", "origin/" + b);
        // Exit 1 is "conflicts": the tree's id, then the conflicted paths. Anything else (an older git) tells nothing.
        if (r.exit() != 1) {
            return java.util.List.of();
        }
        java.util.List<String> files = new java.util.ArrayList<>();
        String[] lines = r.out().split("\\R");
        for (int i = 1; i < lines.length; i++) {
            String l = lines[i].strip();
            if (l.isEmpty()) {
                break; // the informational messages follow a blank line
            }
            files.add(l);
        }
        return files;
    }

    @Override
    public void isAncestor(Path folder, String branch, String older, String newer, Consumer<@Nullable Boolean> done) {
        this.<@Nullable Boolean>off(() -> readIsAncestor(git, folder, branch, older, newer), done);
    }

    /** {@code git merge-base --is-ancestor older newer} after fetching {@code branch}: null when git cannot tell. */
    static @Nullable Boolean readIsAncestor(
            AdeWorktrees.Git git, Path folder, String branch, String older, String newer) {
        if (!com.editora.git.GitSafety.isSafeRevision(older) || !com.editora.git.GitSafety.isSafeRevision(newer)) {
            return null;
        }
        if (!branch.isBlank() && com.editora.git.GitSafety.isSafeRevision(branch)) {
            git.run(folder, true, "fetch", "--quiet", "origin", branch.strip());
        }
        ProcessRunner.Result r = git.run(folder, false, "merge-base", "--is-ancestor", older, newer);
        return switch (r.exit()) {
            case 0 -> Boolean.TRUE;
            case 1 -> Boolean.FALSE;
            default -> null; // a commit git does not have
        };
    }

    @Override
    public void watch(
            Path folder,
            Forge forge,
            @Nullable String url,
            int number,
            com.editora.github.PrWatchMemo memo,
            Consumer<com.editora.github.PrWatchAnswer> done) {
        service(forge).prWatch(folder, url, number, memo, done);
    }

    @Override
    public void where(Path folder, Consumer<AdePr.Where> done) {
        off(
                () -> {
                    ProcessRunner.Result top = git.run(folder, false, "rev-parse", "--show-toplevel");
                    if (!top.ok()) {
                        return java.util.Optional.<List<String>>empty();
                    }
                    ProcessRunner.Result urls = git.run(folder, false, "config", "--get-regexp", "^remote\\..*\\.url$");
                    List<String> out = new ArrayList<>();
                    if (urls.ok()) {
                        for (String line : urls.out().lines().toList()) {
                            int sp = line.indexOf(' ');
                            if (sp > 0) {
                                out.add(line.substring(sp + 1).strip());
                            }
                        }
                    }
                    return java.util.Optional.of(out);
                },
                found -> {
                    List<String> urls = found.orElse(null);
                    if (urls == null) {
                        done.accept(new AdePr.Where(null, AdePr.Problem.NO_REPO, ""));
                    } else if (urls.isEmpty()) {
                        done.accept(new AdePr.Where(null, AdePr.Problem.NO_REMOTE, ""));
                    } else {
                        whereAmong(folder, urls, List.of(Forge.values()), done);
                    }
                });
    }

    /** Tries each of {@code forges} in turn: the first whose client has an account on a remote's host, or by name. */
    private void whereAmong(Path folder, List<String> urls, List<Forge> forges, Consumer<AdePr.Where> done) {
        if (forges.isEmpty()) {
            for (Forge f : Forge.values()) {
                if (!f.enabled(settings.get()) && GitHubRemote.anyOn(f, urls, List.of())) {
                    done.accept(
                            new AdePr.Where(f, AdePr.Problem.NO_FORGE, tr("ade.pr.problem.forgeOff", f.displayName())));
                    return;
                }
            }
            done.accept(new AdePr.Where(null, AdePr.Problem.NO_FORGE, ""));
            return;
        }
        Forge f = forges.get(0);
        List<Forge> rest = forges.subList(1, forges.size());
        if (!f.enabled(settings.get())) {
            whereAmong(folder, urls, rest, done);
            return;
        }
        GitHubService s = service(f);
        s.setLocation(folder);
        s.detect(a -> {
            if (!GitHubRemote.anyOn(f, urls, a.hosts())) {
                whereAmong(folder, urls, rest, done);
            } else if (!a.found()) {
                done.accept(new AdePr.Where(f, AdePr.Problem.NO_CLIENT, ""));
            } else if (!a.ready()) {
                done.accept(new AdePr.Where(f, AdePr.Problem.NO_AUTH, a.detail()));
            } else {
                done.accept(AdePr.Where.on(f));
            }
        });
    }

    @Override
    public void status(Path folder, Forge forge, int number, boolean threads, Consumer<AdePr.Status> done) {
        GitHubService s = service(forge);
        s.setLocation(folder);
        s.branchChecks(
                folder,
                true,
                res -> { // with PrFacts: the pane shows them
                    PrViewParser.PrDetail pr = res.pr();
                    if (number > 0 && (pr == null || pr.number() != number)) {
                        // Not the branch's open pull request (merged on GitLab, or another branch): read it by number.
                        s.prView(folder, number, true, view -> {
                            PrViewParser.PrDetail d = view.detail();
                            if (d == null) {
                                done.accept(AdePr.Status.failed(view.error()));
                            } else {
                                withThreads(
                                        s, folder, forge, new AdePr.Status(d, List.of(), List.of(), ""), threads, done);
                            }
                        });
                    } else if (res.failed()) {
                        done.accept(AdePr.Status.failed(res.error()));
                    } else if (pr == null) {
                        done.accept(AdePr.Status.NONE);
                    } else {
                        withThreads(s, folder, forge, new AdePr.Status(pr, res.runs(), List.of(), ""), threads, done);
                    }
                });
    }

    private static void withThreads(
            GitHubService s,
            Path folder,
            Forge forge,
            AdePr.Status status,
            boolean threads,
            Consumer<AdePr.Status> done) {
        PrViewParser.PrDetail pr = status.pr();
        GhInvocation read = pr == null || !threads ? null : forge.review().read(pr.url(), pr.number());
        if (read == null || pr == null) {
            done.accept(status);
            return;
        }
        s.prThreads(
                folder,
                read,
                r -> done.accept(new AdePr.Status(
                        pr,
                        status.runs(),
                        r.ok() ? forge.review().parse(r.out(), pr.headRefOid(), pr.url()) : List.of(),
                        "")));
    }

    @Override
    public void create(Path folder, Forge forge, PrCreateArgs.Request request, Consumer<ProcessRunner.Result> done) {
        GitHubService s = service(forge);
        s.setLocation(folder);
        s.prCreate(folder, request, done);
    }

    @Override
    public void failedLog(Path folder, Forge forge, List<ChecksParser.CheckRun> failing, Consumer<String> done) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ChecksParser.CheckRun r : failing) {
            long id = forge.cli().logIdOfCheck(r.link());
            if (id > 0 && ids.size() < AdePr.MAX_LOGS) {
                ids.add(id);
            }
        }
        GitHubService s = service(forge);
        s.setLocation(folder);
        nextLog(s, folder, new ArrayList<>(ids), new StringBuilder(), done);
    }

    private static void nextLog(
            GitHubService s, Path folder, List<Long> ids, StringBuilder out, Consumer<String> done) {
        if (ids.isEmpty()) {
            done.accept(out.toString().strip());
            return;
        }
        long id = ids.remove(0);
        s.runFailedLog(folder, id, r -> {
            if (r.ok()) {
                out.append(AdePr.tail(r.lines(), AdePr.EXCERPT_LINES)).append("\n\n");
            }
            nextLog(s, folder, ids, out, done);
        });
    }

    // --- the IDE -------------------------------------------------------------------------------------------------

    @Override
    public void openPrInIde(Path folder, Forge forge, int number) {
        windows.inIdeOn(folder, c -> c.forge(forge).reviewPrIn(folder, number));
    }

    @Override
    public void openInIde(Path folder, Path file, int line) {
        windows.inIdeOn(folder, c -> c.openAndNavigate(file, Math.max(1, line)));
    }

    @Override
    public void dispose() {
        for (GitHubService s : services.values()) {
            s.shutdown();
        }
        services.clear();
        ExecutorService pool = reads;
        reads = null;
        if (pool != null) {
            pool.shutdownNow();
        }
    }

    /** Runs {@code read} on the window's git thread and hands its answer to {@code done} on the FX thread. */
    private <T extends @Nullable Object> void off(Supplier<T> read, Consumer<T> done) {
        ExecutorService pool = reads;
        if (pool == null) {
            pool = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "ade-pr-git");
                t.setDaemon(true);
                return t;
            });
            reads = pool;
        }
        pool.execute(() -> {
            T value = read.get();
            Platform.runLater(() -> done.accept(value));
        });
    }
}
