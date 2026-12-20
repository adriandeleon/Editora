package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.git.GitService;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * The files of a role that works in its own worktree and those of its lead, brought together (C8,
 * docs/design/ade/objectives.md): uncommitted files included, as neither run has to commit. Blocking Git: call every
 * method off the FX thread.
 *
 * <p>Each folder's files are first kept as a commit in the object store that both worktrees share ({@link #state}); the
 * two are merged there, over the files both had of each other last time, so a conflict is found before a file moves.
 * The result is then written with a two-way {@code read-tree}, which checks every file it would write against what was
 * kept and, when one changed meanwhile, writes none. An index of its own does it: what the developer staged, the
 * branch and the commits of both folders stay as they were.
 */
final class AdeRoleTrees {

    /**
     * What bringing two folders together did.
     *
     * @param base the commit of the files both folders have of each other now; empty when nothing was written
     * @param files how many files were written in the folder it was for
     * @param conflicts the files changed on both sides that do not merge; nothing was written then
     * @param failure why it could not be done, else null; nothing was written then
     */
    record Outcome(
            String base,
            int files,
            List<String> conflicts,
            @Nullable String failure) {
        Outcome {
            conflicts = List.copyOf(conflicts);
        }

        static Outcome failed(String why) {
            return new Outcome("", 0, List.of(), why);
        }

        boolean done() {
            return !base.isEmpty();
        }
    }

    /** A folder's files, kept: its repository's top, the commit that holds them, and the index they were read with. */
    private record State(Path top, String commit, Path index) {}

    private final AdeWorktrees.Git git;

    AdeRoleTrees(AdeWorktrees.Git git) {
        this.git = git;
    }

    /** The ref that keeps the files role {@code runId} of objective {@code id} and its lead have of each other. */
    static String ref(String id, String runId) {
        return "refs/editora/objectives/" + AdeTurnCheckpoints.safe(id) + "/role-" + AdeTurnCheckpoints.safe(runId);
    }

    /**
     * Makes the files of {@code role}, a worktree just made, those {@code lead} has now; what both have is kept under
     * {@code ref}.
     */
    Outcome begin(Path lead, Path role, String ref) {
        return in(scratch -> {
            State of = state(lead, scratch.resolve("lead"));
            State to = state(role, scratch.resolve("role"));
            int files = write(to, of.commit());
            return kept(to.top(), ref, of.commit(), files);
        });
    }

    /** Keeps {@code base} under {@code to} in place of {@code from}: the role has its run now, or never will (blank). */
    void rename(Path role, String from, String to, String base) {
        if (!to.isBlank() && !git.run(role, false, "update-ref", to, base).ok()) {
            return; // still kept under the first name
        }
        git.run(role, false, "update-ref", "-d", from, base);
    }

    /**
     * Merges what {@code role} changed since {@code base} into the files of {@code lead}, uncommitted there, and makes
     * {@code role}'s files the same. When {@code role}'s cannot be written (one changed meanwhile), the lead's are, and
     * the next merge starts from what was merged.
     */
    Outcome merge(Path lead, Path role, String base, String ref) {
        return in(scratch -> {
            State into = state(lead, scratch.resolve("lead"));
            State from = state(role, scratch.resolve("role"));
            AdeWaysBack.Merged merged = AdeWaysBack.mergeTree(git, into.top(), base, into.commit(), from.commit());
            if (merged.error() != null || !merged.conflicts().isEmpty()) {
                return new Outcome("", 0, merged.conflicts(), merged.error());
            }
            String both = commit(into.top(), merged.tree(), into.commit());
            int files = write(into, both);
            String now;
            try {
                write(from, both);
                now = both;
            } catch (IOException changedMeanwhile) {
                now = from.commit(); // what the lead has of it: the next merge takes what came after
            }
            return kept(into.top(), ref, now, files);
        });
    }

    /**
     * Brings the files of {@code lead} into {@code role}, whose own changes since {@code base} stay. With {@code
     * marked}, files that do not merge are written with both sides between conflict markers, for the role to resolve,
     * and are still named.
     */
    Outcome update(Path lead, Path role, String base, String ref, boolean marked) {
        return in(scratch -> {
            State from = state(lead, scratch.resolve("lead"));
            State into = state(role, scratch.resolve("role"));
            AdeWaysBack.Merged merged = AdeWaysBack.mergeTree(git, into.top(), base, into.commit(), from.commit());
            if (merged.error() != null || (!merged.conflicts().isEmpty() && !marked)) {
                return new Outcome("", 0, merged.conflicts(), merged.error());
            }
            int files = write(into, commit(into.top(), merged.tree(), into.commit()));
            Outcome done = kept(into.top(), ref, from.commit(), files);
            return new Outcome(done.base(), files, merged.conflicts(), null);
        });
    }

    private interface Work {
        Outcome in(Path scratch) throws IOException;
    }

    private static Outcome in(Work work) {
        Path scratch = null;
        try {
            scratch = Files.createTempDirectory("editora-role");
            return work.in(scratch);
        } catch (IOException e) {
            return Outcome.failed(String.valueOf(e.getMessage()));
        } finally {
            if (scratch != null) {
                AdeWaysBack.deleteQuietly(scratch);
            }
        }
    }

    /** {@code folder}'s files now, all but the ignored, read with an index of their own at {@code index}. */
    private State state(Path folder, Path index) throws IOException {
        Read read = read(git, folder, index);
        String head = AdeWaysBack.commit(git, read.top(), "HEAD");
        if (head == null) {
            throw new IOException(read.top() + " has no commit");
        }
        return new State(read.top(), commit(read.top(), read.tree(), head), index);
    }

    /** A folder's files as read: its repository's top, the tree that holds them, and the index they were read with. */
    record Read(Path top, String tree, Path index) {}

    /** {@code folder}'s repository's files now, all but the ignored, read with an index of their own at {@code index}. */
    static Read read(AdeWorktrees.Git git, Path folder, Path index) throws IOException {
        Path top = AdeWaysBack.top(git, folder);
        if (top == null) {
            throw new IOException(folder + " is not in a Git repository");
        }
        // Started from the folder's own index, so that only files that moved are read, and a sparse checkout stays one.
        ProcessRunner.Result theirs = git.run(top, false, "rev-parse", "--git-path", "index");
        Path own = theirs.ok() ? top.resolve(theirs.out().strip()) : null;
        if (own != null && Files.isRegularFile(own)) {
            Files.copy(own, index, StandardCopyOption.REPLACE_EXISTING);
        } else {
            ok(git.run(top, false, env(index), "read-tree", "--empty"));
        }
        ok(git.run(top, true, env(index), GitService.guarded(List.of("add", "-A"), ".")));
        return new Read(top, ok(git.run(top, false, env(index), "write-tree")), index);
    }

    private String commit(Path top, String tree, String parent) throws IOException {
        return ok(git.run(
                top, false, AdeWaysBack.SCRATCH_IDENTITY, "commit-tree", tree, "-p", parent, "-m", "Editora role"));
    }

    /**
     * Makes the files {@code state} was read from those of {@code to}: how many were written. Nothing is written when
     * one of them is no longer as it was read.
     */
    private int write(State state, String to) throws IOException {
        return write(git, state.top(), state.index(), state.commit(), to);
    }

    /**
     * Makes the files at {@code top}, read with {@code index} as {@code from}, those of {@code to}: how many were
     * written. Nothing is written when one of them is no longer as it was read; the folder's own index is left.
     */
    static int write(AdeWorktrees.Git git, Path top, Path index, String from, String to) throws IOException {
        String names = ok(git.run(top, false, "diff-tree", "-r", "--name-only", "--no-renames", from, to));
        int files = (int) names.lines().filter(l -> !l.isBlank()).count();
        if (files > 0) {
            ok(git.run(top, true, env(index), "read-tree", "-m", "-u", from, to));
        }
        return files;
    }

    /** {@code commit} is what both have now, kept under {@code ref} so that Git never collects it. */
    private Outcome kept(Path top, String ref, String commit, int files) throws IOException {
        ok(git.run(top, false, "update-ref", ref, commit));
        return new Outcome(commit, files, List.of(), null);
    }

    static Map<String, String> env(Path index) {
        Map<String, String> env = new LinkedHashMap<>(AdeWaysBack.SCRATCH_IDENTITY);
        env.put("GIT_INDEX_FILE", index.toAbsolutePath().toString());
        return env;
    }

    static String ok(ProcessRunner.Result r) throws IOException {
        if (!r.ok()) {
            throw new IOException(AdeWaysBack.why(r));
        }
        return r.out().strip();
    }
}
