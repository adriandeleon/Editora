package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import com.editora.git.GitSafety;
import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The local ways back from an ADE session's worktree (docs/ade-worktrees.md, "Ways back"; item 4 of
 * docs/ade-ux-comparison-2026-12.md): Merge into base (a merge commit, or one squashed commit), Cherry-pick onto base,
 * and Push. Blocking git: call every method off the FX thread. {@link AdeWaysBackFlow} runs them for the window.
 *
 * <p>A merge or a cherry-pick never runs in a working tree. The new commits are made in the object store first
 * ({@code git merge-tree --write-tree}, then {@code git commit-tree}), so a conflict is found before anything moves, and
 * then the base is moved in one step: {@code git update-ref} with the old value when no folder has the base checked out
 * (it fails if the base moved meanwhile), or {@code git merge --ff-only} in the folder that has it (git refuses when
 * that would overwrite an uncommitted file there). Either way the base is either at its old commit or at the new one:
 * there is no half-made merge, no conflict markers, and nothing to abort.
 */
final class AdeWaysBack {

    /** Which way back. */
    enum Kind {
        /** Merge into base: a merge commit ({@link SessionRecord.WayBack#MERGE}) or a squash. */
        MERGE,
        /** Cherry-pick the branch's commits onto the base. */
        CHERRY_PICK,
        /** Push the branch to its remote. */
        PUSH
    }

    /** One commit of the branch the base lacks. */
    record Commit(String sha, String subject) {}

    /**
     * What a way back would do, worked out before it is asked: the worktree's top, the branch and the base and their
     * commits, the branch's commits the base lacks (oldest first), the files they and the worktree's uncommitted files
     * change, the uncommitted files (committed first, as the chat's title), where the base is checked out and what is
     * uncommitted there, and for a push the remote, the upstream and how many commits no remote has. {@code state} is
     * the tree of the worktree's uncommitted files as they were when worked out ("" with none): landing refuses when it
     * differs, so what lands is what the question showed (W1). {@code refusal} says why it cannot run (null: it can);
     * nothing was changed then.
     */
    record Plan(
            Kind kind,
            Path top,
            String branch,
            String base,
            String branchHead,
            String baseHead,
            List<Commit> commits,
            List<String> files,
            List<String> uncommitted,
            @Nullable Path baseCheckout,
            List<String> baseDirty,
            String remote,
            String upstream,
            int unpushed,
            String state,
            @Nullable String refusal) {

        Plan {
            commits = List.copyOf(commits);
            files = List.copyOf(files);
            uncommitted = List.copyOf(uncommitted);
            baseDirty = List.copyOf(baseDirty);
        }

        /** A plan with no uncommitted state recorded (tests, and plans with nothing uncommitted). */
        Plan(
                Kind kind,
                Path top,
                String branch,
                String base,
                String branchHead,
                String baseHead,
                List<Commit> commits,
                List<String> files,
                List<String> uncommitted,
                @Nullable Path baseCheckout,
                List<String> baseDirty,
                String remote,
                String upstream,
                int unpushed,
                @Nullable String refusal) {
            this(
                    kind,
                    top,
                    branch,
                    base,
                    branchHead,
                    baseHead,
                    commits,
                    files,
                    uncommitted,
                    baseCheckout,
                    baseDirty,
                    remote,
                    upstream,
                    unpushed,
                    "",
                    refusal);
        }

        boolean refused() {
            return refusal != null;
        }

        Plan refuse(String why) {
            return new Plan(
                    kind,
                    top,
                    branch,
                    base,
                    branchHead,
                    baseHead,
                    commits,
                    files,
                    uncommitted,
                    baseCheckout,
                    baseDirty,
                    remote,
                    upstream,
                    unpushed,
                    state,
                    why);
        }

        static Plan refused(Kind kind, Path folder, String branch, String base, String why) {
            return new Plan(
                    kind, folder, branch, base, "", "", List.of(), List.of(), List.of(), null, List.of(), "", "", 0,
                    why);
        }
    }

    /**
     * What a way back did: {@code ok}, the base's new commit ({@code baseHead}) and the branch's commit that went back
     * ({@code branchHead}), how many commits landed on the base, whether the worktree's uncommitted files were
     * committed first; or why not ({@code detail}), with nothing changed in the base.
     */
    record Done(boolean ok, String baseHead, String branchHead, int landed, boolean committedFirst, String detail) {
        static Done failed(String detail, boolean committedFirst) {
            return new Done(false, "", "", 0, committedFirst, detail);
        }
    }

    /** Who the scratch commits of a preview are by: they are never kept, and need no user identity. */
    static final Map<String, String> SCRATCH_IDENTITY = Map.of(
            "GIT_AUTHOR_NAME", "Editora",
            "GIT_AUTHOR_EMAIL", "editora@localhost",
            "GIT_COMMITTER_NAME", "Editora",
            "GIT_COMMITTER_EMAIL", "editora@localhost");

    /** The most file names a refusal lists. */
    static final int NAMED = 5;

    private AdeWaysBack() {}

    // --- the plan ------------------------------------------------------------------------------------------------

    /**
     * What {@code kind} would do for the worktree at {@code folder} on {@code branch}, cut from {@code base}. For a
     * merge or a cherry-pick it also makes the result in the object store, so a conflict, or an uncommitted file in
     * the base's checkout that the result changes, is a refusal now rather than a half-made merge later. A push with a
     * blank {@code branch} is a session in its project folder's: it pushes the branch that folder has checked out.
     * Blocking.
     */
    static Plan plan(AdeWorktrees.Git git, Kind kind, Path folder, String named, String base) {
        Path top = top(git, folder);
        if (top == null) {
            return Plan.refused(kind, folder, named, base, tr("ade.worktree.notRepo", folder.toString()));
        }
        String branch = named;
        if (kind == Kind.PUSH && branch.isBlank()) {
            ProcessRunner.Result checkedOut = git.run(top, false, "symbolic-ref", "--short", "-q", "HEAD");
            if (!checkedOut.ok() || checkedOut.out().isBlank()) {
                return Plan.refused(kind, top, branch, base, tr("ade.back.detached", top.toString()));
            }
            branch = checkedOut.out().strip();
        }
        if (!GitSafety.isSafeRevision(branch) || branch.isBlank()) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.noBranch"));
        }
        ProcessRunner.Result on = git.run(top, false, "symbolic-ref", "--short", "-q", "HEAD");
        if (!on.ok() || !branch.equals(on.out().strip())) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.notOnBranch", top.toString(), branch));
        }
        String branchHead = commit(git, top, "refs/heads/" + branch);
        if (branchHead == null) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.noBranch"));
        }
        List<String> uncommitted = changedPaths(git, top);
        if (uncommitted == null) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.gitFailed", "status"));
        }
        // The uncommitted files as they are now, one more commit in the object store: what landing commits, and what
        // it compares against before it does (W1).
        String tip = branchHead;
        String state = "";
        if (!uncommitted.isEmpty()) {
            try {
                tip = stateCommit(git, top, branchHead, "uncommitted");
            } catch (IOException e) {
                return Plan.refused(kind, top, branch, base, tr("ade.back.gitFailed", e.getMessage()));
            }
            state = treeOf(git, top, tip);
        }
        if (kind == Kind.PUSH) {
            return pushPlan(git, top, branch, base, branchHead, uncommitted, state);
        }
        boolean baseIsBranch = !base.isBlank()
                && GitSafety.isSafeRevision(base)
                && git.run(top, false, "show-ref", "--verify", "--quiet", "refs/heads/" + base)
                        .ok();
        String baseHead = baseIsBranch ? commit(git, top, "refs/heads/" + base) : null;
        if (baseHead == null) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.noBase", base));
        }
        List<Commit> commits = commits(git, top, baseHead, branchHead);
        Set files = new Set();
        ProcessRunner.Result names = git.run(
                top,
                false,
                GitSafety.LITERAL_PATHSPECS,
                "diff",
                "--name-only",
                "--no-renames",
                baseHead + "..." + branchHead);
        if (names.ok()) {
            files.addLines(names.out());
        }
        files.addAll(uncommitted);
        Checkout checkout = checkoutOf(git, top, base);
        List<String> baseDirty = checkout == null ? List.of() : changedPaths(git, checkout.folder());
        if (baseDirty == null) {
            return Plan.refused(kind, top, branch, base, tr("ade.back.gitFailed", "status"));
        }
        Plan plan = new Plan(
                kind,
                top,
                branch,
                base,
                branchHead,
                baseHead,
                commits,
                files.list(),
                uncommitted,
                checkout == null ? null : checkout.folder(),
                baseDirty,
                "",
                "",
                0,
                state,
                null);
        if (commits.isEmpty() && uncommitted.isEmpty()) {
            return plan.refuse(tr("ade.back.nothing", branch, base));
        }
        if (kind == Kind.CHERRY_PICK
                && count(git, top, "rev-list", "--merges", "--count", baseHead + ".." + branchHead) > 0) {
            return plan.refuse(tr("ade.back.cherryPickMerges", branch));
        }
        if (identity(git, top) == null) {
            return plan.refuse(tr("ade.back.noIdentity"));
        }
        // The result, made in the object store now with the uncommitted files as one more commit: what landing would
        // make, so a conflict is a refusal before anything moves.
        Built built = build(
                git, top, kind, SessionRecord.WayBack.MERGE, branch, base, baseHead, tip, "preview", SCRATCH_IDENTITY);
        if (built.refusal() != null) {
            return plan.refuse(built.refusal());
        }
        List<String> overlap = overlap(git, top, baseHead, built.commit(), baseDirty);
        if (checkout != null && !overlap.isEmpty()) {
            return plan.refuse(tr("ade.back.baseDirty", base, checkout.folder().toString(), named(overlap)));
        }
        return plan;
    }

    private static Plan pushPlan(
            AdeWorktrees.Git git,
            Path top,
            String branch,
            String base,
            String branchHead,
            List<String> uncommitted,
            String state) {
        String remote = remoteOf(git, top, branch);
        ProcessRunner.Result up =
                git.run(top, false, "rev-parse", "--abbrev-ref", "--symbolic-full-name", branch + "@{upstream}");
        String upstream = up.ok() ? up.out().strip() : "";
        int unpushed = count(git, top, "rev-list", "--count", branchHead, "--not", "--remotes");
        List<Commit> commits = List.of();
        String baseHead = "";
        if (!base.isBlank() && GitSafety.isSafeRevision(base)) {
            String b = commit(git, top, base);
            if (b != null) {
                baseHead = b;
                commits = commits(git, top, b, branchHead);
            }
        }
        Plan plan = new Plan(
                Kind.PUSH,
                top,
                branch,
                base,
                branchHead,
                baseHead,
                commits,
                List.of(),
                uncommitted,
                null,
                List.of(),
                remote,
                upstream,
                Math.max(0, unpushed),
                state,
                null);
        if (remote.isEmpty()) {
            return plan.refuse(tr("ade.back.noRemote", branch));
        }
        if (!uncommitted.isEmpty() && identity(git, top) == null) {
            return plan.refuse(tr("ade.back.noIdentity"));
        }
        if (uncommitted.isEmpty() && unpushed == 0 && !upstream.isEmpty()) {
            return plan.refuse(tr("ade.back.nothingToPush", branch, upstream));
        }
        return plan;
    }

    // --- running it ----------------------------------------------------------------------------------------------

    /**
     * Merges or cherry-picks as {@code planned} said, after working it out again (the branch, the base or the base's
     * checkout may have moved since): the worktree's uncommitted files are committed first as {@code title}, the result
     * is made in the object store, then the base moves to it in one step. {@code style} is the merge's (ignored for a
     * cherry-pick). On a refusal the base is where it was; a commit made first in the worktree stays there. Blocking.
     */
    static Done land(AdeWorktrees.Git git, Plan planned, SessionRecord.WayBack style, String title) {
        Plan plan = plan(git, planned.kind(), planned.top(), planned.branch(), planned.base());
        if (plan.refused()) {
            return Done.failed(java.util.Objects.requireNonNull(plan.refusal()), false);
        }
        String changed = changedSince(planned, plan);
        if (changed != null) {
            return Done.failed(changed, false);
        }
        boolean committed = false;
        String tip = plan.branchHead();
        if (!plan.uncommitted().isEmpty()) {
            String head = commitAll(git, plan.top(), title);
            if (head == null) {
                return Done.failed(tr("ade.back.commitFailed", plan.branch()), false);
            }
            committed = true;
            tip = head;
        }
        Built built = build(
                git, plan.top(), plan.kind(), style, plan.branch(), plan.base(), plan.baseHead(), tip, title, Map.of());
        if (built.refusal() != null) {
            return Done.failed(built.refusal(), committed);
        }
        String result = built.commit();
        Checkout checkout = checkoutOf(git, plan.top(), plan.base());
        ProcessRunner.Result moved;
        if (checkout != null) {
            // The folder that has the base checked out moves with it; git refuses to overwrite a change made there.
            moved = git.run(checkout.folder(), true, "merge", "--ff-only", "--no-edit", result);
            if (!moved.ok()) {
                return Done.failed(
                        tr(
                                "ade.back.checkoutRefused",
                                plan.base(),
                                checkout.folder().toString(),
                                why(moved)),
                        committed);
            }
        } else {
            moved = git.run(
                    plan.top(),
                    false,
                    "update-ref",
                    "-m",
                    "editora: " + plan.branch() + " back into " + plan.base(),
                    "refs/heads/" + plan.base(),
                    result,
                    plan.baseHead());
            if (!moved.ok()) {
                return Done.failed(tr("ade.back.baseMoved", plan.base(), why(moved)), committed);
            }
        }
        return new Done(true, result, tip, built.landed(), committed, "");
    }

    /**
     * Why the worktree is no longer what {@code asked} showed, now that it reads as {@code now}: its branch moved, or
     * its uncommitted files changed (others, or other text); null when it is the same. A turn that wrote while the
     * question was open must not be committed and landed unseen (W1). Pure.
     */
    static @Nullable String changedSince(Plan asked, Plan now) {
        if (!asked.branchHead().equals(now.branchHead()) || !asked.state().equals(now.state())) {
            return tr("ade.back.changedSinceAsked", asked.branch());
        }
        return null;
    }

    /**
     * {@link #changedSince(Plan, Plan)} for a push: reads the worktree's branch and uncommitted files again. Blocking.
     */
    static @Nullable String changedSince(AdeWorktrees.Git git, Plan asked) {
        Plan now = plan(git, asked.kind(), asked.top(), asked.branch(), asked.base());
        if (now.refused() && now.branchHead().isEmpty()) {
            return now.refusal();
        }
        return changedSince(asked, now);
    }

    /**
     * Commits everything changed in the worktree at {@code top}, new files too, as {@code title}, and answers the new
     * head; null when git would not. Blocking.
     */
    static @Nullable String commitAll(AdeWorktrees.Git git, Path top, String title) {
        ProcessRunner.Result added = git.run(top, true, GitService.guarded(List.of("add", "-A"), "."));
        if (!added.ok()) {
            return null;
        }
        String message = title.isBlank() ? tr("ade.back.commitMessage") : title.strip();
        ProcessRunner.Result made = git.run(top, true, "commit", "-q", "--no-verify", "-m", message);
        if (!made.ok()) {
            return null;
        }
        return commit(git, top, "HEAD");
    }

    /** The result of a merge or cherry-pick made in the object store: its commit and how many landed, or why not. */
    private record Built(
            String commit, int landed, @Nullable String refusal) {
        static Built refused(String why) {
            return new Built("", 0, why);
        }
    }

    /**
     * Makes, in the object store only, {@code kind} of {@code tip} onto {@code baseHead}: a merge commit (two
     * parents), a squashed commit (one), or a copy of each of the branch's commits in turn. A conflict is a refusal
     * naming the files. {@code env} names who the commits are by (empty: you).
     */
    private static Built build(
            AdeWorktrees.Git git,
            Path top,
            Kind kind,
            SessionRecord.WayBack style,
            String branch,
            String base,
            String baseHead,
            String tip,
            String title,
            Map<String, String> env) {
        if (kind == Kind.CHERRY_PICK) {
            return cherryPick(git, top, baseHead, tip, env);
        }
        if (git.run(top, false, "merge-base", "--is-ancestor", tip, baseHead).ok()) {
            return Built.refused(tr("ade.back.alreadyIn", baseHead.substring(0, Math.min(7, baseHead.length()))));
        }
        Merged merged = mergeTree(git, top, null, baseHead, tip);
        if (merged.error() != null) {
            return Built.refused(tr("ade.back.gitFailed", merged.error()));
        }
        if (!merged.conflicts().isEmpty()) {
            return Built.refused(tr("ade.back.conflicts", named(merged.conflicts())));
        }
        String message = style == SessionRecord.WayBack.SQUASH
                ? squashMessage(git, top, baseHead, tip, title)
                : "Merge branch '" + branch + "' into " + base;
        List<String> args = new ArrayList<>(List.of("commit-tree", merged.tree(), "-p", baseHead));
        if (style != SessionRecord.WayBack.SQUASH) {
            args.addAll(List.of("-p", tip));
        }
        args.addAll(List.of("-m", message));
        ProcessRunner.Result made = git.run(top, false, env, args.toArray(String[]::new));
        if (!made.ok() || made.out().isBlank()) {
            return Built.refused(tr("ade.back.gitFailed", why(made)));
        }
        int landed = style == SessionRecord.WayBack.SQUASH
                ? 1
                : commits(git, top, baseHead, tip).size() + 1;
        return new Built(made.out().strip(), landed, null);
    }

    /** Each of the branch's commits (oldest first) copied onto the base in turn, as {@code git cherry-pick} does. */
    private static Built cherryPick(
            AdeWorktrees.Git git, Path top, String baseHead, String tip, Map<String, String> env) {
        String at = baseHead;
        int landed = 0;
        for (Commit c : commits(git, top, baseHead, tip)) {
            Merged merged = mergeTree(git, top, c.sha() + "^", at, c.sha());
            if (merged.error() != null) {
                return Built.refused(tr("ade.back.gitFailed", merged.error()));
            }
            if (!merged.conflicts().isEmpty()) {
                return Built.refused(tr("ade.back.pickConflicts", c.subject(), named(merged.conflicts())));
            }
            if (merged.tree().equals(treeOf(git, top, at))) {
                continue; // the base has this change already: nothing to copy, as git skips an empty pick
            }
            Map<String, String> who = new LinkedHashMap<>(authorOf(git, top, c.sha()));
            who.putAll(env); // a preview's scratch identity wins; a real pick keeps the commit's author
            ProcessRunner.Result body = git.run(top, false, "log", "-1", "--format=%B", c.sha());
            String message = body.ok() && !body.out().isBlank() ? body.out().strip() : c.subject();
            ProcessRunner.Result made = git.run(top, false, who, "commit-tree", merged.tree(), "-p", at, "-m", message);
            if (!made.ok() || made.out().isBlank()) {
                return Built.refused(tr("ade.back.gitFailed", why(made)));
            }
            at = made.out().strip();
            landed++;
        }
        if (landed == 0) {
            return Built.refused(tr("ade.back.alreadyIn", baseHead.substring(0, Math.min(7, baseHead.length()))));
        }
        return new Built(at, landed, null);
    }

    /** What {@code git merge-tree --write-tree} answered: the tree, or the conflicting files, or git's error. */
    record Merged(
            String tree, List<String> conflicts, @Nullable String error) {}

    /** Merges {@code ours} and {@code theirs} (over {@code mergeBase}, or their own merge base) in the object store. */
    static Merged mergeTree(AdeWorktrees.Git git, Path top, @Nullable String mergeBase, String ours, String theirs) {
        List<String> args = new ArrayList<>(List.of("merge-tree", "--write-tree", "--name-only", "--no-messages"));
        if (mergeBase != null) {
            args.add("--merge-base=" + mergeBase);
        }
        args.add(ours);
        args.add(theirs);
        ProcessRunner.Result r = git.run(top, false, args.toArray(String[]::new));
        List<String> lines = r.out().lines().toList();
        if (lines.isEmpty() || lines.get(0).isBlank()) {
            return new Merged("", List.of(), why(r));
        }
        String tree = lines.get(0).strip();
        if (r.ok()) {
            return new Merged(tree, List.of(), null);
        }
        if (r.exit() != 1) {
            return new Merged("", List.of(), why(r));
        }
        Set conflicts = new Set();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                break; // the informational messages follow a blank line (none with --no-messages)
            }
            conflicts.add(line.strip());
        }
        return new Merged(tree, conflicts.list(), null);
    }

    /** The squash's message: the chat's title, then each of the branch's commits, as {@code git merge --squash} lists. */
    private static String squashMessage(AdeWorktrees.Git git, Path top, String baseHead, String tip, String title) {
        StringBuilder out = new StringBuilder(title.isBlank() ? tr("ade.back.commitMessage") : title.strip());
        List<Commit> commits = commits(git, top, baseHead, tip);
        if (!commits.isEmpty()) {
            out.append("\n\n");
            for (Commit c : commits) {
                out.append("* ").append(c.subject()).append('\n');
            }
        }
        return out.toString().strip();
    }

    // --- git readings ----------------------------------------------------------------------------------------------

    /** The top of the working tree that holds {@code folder}, or null when it is in none. */
    static @Nullable Path top(AdeWorktrees.Git git, Path folder) {
        if (!Files.isDirectory(folder)) {
            return null;
        }
        ProcessRunner.Result r = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!r.ok() || r.out().isBlank()) {
            return null;
        }
        return Path.of(r.out().strip()).toAbsolutePath().normalize();
    }

    /** The commit {@code rev} names, or null. */
    static @Nullable String commit(AdeWorktrees.Git git, Path top, String rev) {
        if (!GitSafety.isSafeRevision(rev)) {
            return null;
        }
        ProcessRunner.Result r = git.run(top, false, "rev-parse", "--verify", "--quiet", rev + "^{commit}");
        String sha = r.ok() ? r.out().strip() : "";
        return sha.isEmpty() || sha.contains("\n") ? null : sha;
    }

    /** The tree of commit {@code commit}, or "". */
    private static String treeOf(AdeWorktrees.Git git, Path top, String commit) {
        ProcessRunner.Result r = git.run(top, false, "rev-parse", "--verify", "--quiet", commit + "^{tree}");
        return r.ok() ? r.out().strip() : "";
    }

    /** The commits {@code tip} has and {@code base} lacks, oldest first. */
    static List<Commit> commits(AdeWorktrees.Git git, Path top, String base, String tip) {
        ProcessRunner.Result r = git.run(top, false, "log", "--reverse", "--format=%H%x09%s", base + ".." + tip);
        List<Commit> out = new ArrayList<>();
        if (r.ok()) {
            for (String line : r.out().split("\n")) {
                int tab = line.indexOf('\t');
                if (tab > 0) {
                    out.add(new Commit(
                            line.substring(0, tab).strip(),
                            line.substring(tab + 1).strip()));
                }
            }
        }
        return out;
    }

    /** The paths changed, staged or new (not ignored) in the working tree at {@code dir}; null when git cannot say. */
    static @Nullable List<String> changedPaths(AdeWorktrees.Git git, Path dir) {
        ProcessRunner.Result r = git.run(dir, false, "status", "--porcelain", "-z", "--untracked-files=all");
        if (!r.ok()) {
            return null;
        }
        Set out = new Set();
        String[] entries = r.out().split("\u0000");
        for (int i = 0; i < entries.length; i++) {
            String e = entries[i];
            if (e.length() > 3) {
                out.add(e.substring(3));
                if (e.charAt(0) == 'R' || e.charAt(0) == 'C') {
                    i++; // a rename's or copy's old path follows; the new one is what changed here
                }
            }
        }
        return out.list();
    }

    /** A folder that has a branch checked out. */
    record Checkout(Path folder) {}

    /** The working tree that has {@code branch} checked out (the main one or a linked one), or null when none has. */
    static @Nullable Checkout checkoutOf(AdeWorktrees.Git git, Path top, String branch) {
        ProcessRunner.Result r = git.run(top, false, "worktree", "list", "--porcelain");
        if (!r.ok()) {
            return null;
        }
        String folder = null;
        for (String line : r.out().split("\n")) {
            if (line.startsWith("worktree ")) {
                folder = line.substring("worktree ".length()).strip();
            } else if (line.equals("branch refs/heads/" + branch) && folder != null) {
                Path at = Path.of(folder);
                return Files.isDirectory(at) ? new Checkout(at.toAbsolutePath().normalize()) : null;
            }
        }
        return null;
    }

    /** Who you are to git (its committer identity), or null when git does not know. */
    static @Nullable String identity(AdeWorktrees.Git git, Path top) {
        ProcessRunner.Result r = git.run(top, false, "var", "GIT_COMMITTER_IDENT");
        return r.ok() && !r.out().isBlank() ? r.out().strip() : null;
    }

    /**
     * The remote {@code branch} pushes to: its configured one, else {@code origin}, else the only remote; "" for none.
     */
    static String remoteOf(AdeWorktrees.Git git, Path top, String branch) {
        ProcessRunner.Result configured = git.run(top, false, "config", "--get", "branch." + branch + ".remote");
        if (configured.ok()
                && !configured.out().isBlank()
                && !configured.out().strip().equals(".")) {
            return configured.out().strip();
        }
        ProcessRunner.Result remotes = git.run(top, false, "remote");
        List<String> all = remotes.ok()
                ? remotes.out()
                        .lines()
                        .map(String::strip)
                        .filter(l -> !l.isEmpty())
                        .toList()
                : List.of();
        if (all.contains("origin")) {
            return "origin";
        }
        return all.size() == 1 ? all.get(0) : "";
    }

    /** {@code GIT_AUTHOR_*} of commit {@code sha}, so a copy keeps who wrote it and when. */
    private static Map<String, String> authorOf(AdeWorktrees.Git git, Path top, String sha) {
        ProcessRunner.Result r = git.run(top, false, "log", "-1", "--date=raw", "--format=%an%x00%ae%x00%ad", sha);
        if (!r.ok()) {
            return Map.of();
        }
        String[] parts = r.out().strip().split("\u0000", -1);
        if (parts.length < 3) {
            return Map.of();
        }
        return Map.of("GIT_AUTHOR_NAME", parts[0], "GIT_AUTHOR_EMAIL", parts[1], "GIT_AUTHOR_DATE", parts[2]);
    }

    /**
     * Copies Git's index {@code from} to {@code to}, with its time: Git reads a file again when it is as new as the
     * index, for it may have changed since in the same second to a text as long. A copy newer than its original would
     * have it take the old text for the file's.
     */
    static void copyIndex(Path from, Path to) throws IOException {
        Files.copy(
                from,
                to,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
    }

    /**
     * A commit of the working tree at {@code top} as it is now, uncommitted and new files included (not ignored ones),
     * on {@code parent}: made through an index of its own, so the worktree, its index and the stash are untouched.
     * Answers its id. Throws, with git's words, when git cannot.
     */
    static String stateCommit(AdeWorktrees.Git git, Path top, String parent, String message) throws IOException {
        Path scratch = Files.createTempDirectory("editora-ways-back");
        try {
            Map<String, String> own = new LinkedHashMap<>(SCRATCH_IDENTITY);
            own.put("GIT_INDEX_FILE", scratch.resolve("index").toAbsolutePath().toString());
            ProcessRunner.Result read = git.run(top, false, own, "read-tree", parent);
            ProcessRunner.Result added =
                    read.ok() ? git.run(top, true, own, GitService.guarded(List.of("add", "-A"), ".")) : read;
            ProcessRunner.Result tree = added.ok() ? git.run(top, false, own, "write-tree") : added;
            if (!tree.ok() || tree.out().isBlank()) {
                throw new IOException(why(tree));
            }
            ProcessRunner.Result made =
                    git.run(top, false, own, "commit-tree", tree.out().strip(), "-p", parent, "-m", message);
            if (!made.ok() || made.out().isBlank()) {
                throw new IOException(why(made));
            }
            return made.out().strip();
        } finally {
            deleteQuietly(scratch);
        }
    }

    /** The files {@code to} changes from {@code from} that are also among {@code dirty}. */
    private static List<String> overlap(AdeWorktrees.Git git, Path top, String from, String to, List<String> dirty) {
        if (dirty.isEmpty()) {
            return List.of();
        }
        ProcessRunner.Result r = git.run(top, false, "diff", "--name-only", "--no-renames", from, to);
        Set changed = new Set();
        if (r.ok()) {
            changed.addLines(r.out());
        } else {
            return List.copyOf(dirty); // unknown: every dirty file may be touched
        }
        List<String> out = new ArrayList<>();
        for (String d : dirty) {
            if (changed.contains(d)) {
                out.add(d);
            }
        }
        return out;
    }

    private static int count(AdeWorktrees.Git git, Path top, String... args) {
        ProcessRunner.Result r = git.run(top, false, args);
        try {
            return r.ok() ? Integer.parseInt(r.out().strip()) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** At most {@link #NAMED} of {@code files}, with how many more. Pure. */
    static String named(List<String> files) {
        if (files.size() <= NAMED) {
            return String.join(", ", files);
        }
        return tr("ade.back.andMore", String.join(", ", files.subList(0, NAMED)), files.size() - NAMED);
    }

    /** Git's own words for a failure, or its exit code when it said nothing. */
    static String why(ProcessRunner.Result r) {
        String m = r.message().strip();
        return m.isEmpty() ? "git exit " + r.exit() : m;
    }

    static void deleteQuietly(Path dir) {
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) {
                Files.deleteIfExists(f);
            }
            Files.deleteIfExists(dir);
        } catch (IOException | RuntimeException e) {
            dir.toFile().deleteOnExit(); // a temp folder: the system cleans it up anyway
        }
    }

    /** A sorted set of paths. */
    private static final class Set {
        private final TreeSet<String> paths = new TreeSet<>();

        void add(String path) {
            if (!path.isBlank()) {
                paths.add(path);
            }
        }

        void addAll(List<String> more) {
            more.forEach(this::add);
        }

        void addLines(String text) {
            text.lines().map(String::strip).forEach(this::add);
        }

        boolean contains(String path) {
            return paths.contains(path);
        }

        List<String> list() {
            return List.copyOf(paths);
        }
    }
}
