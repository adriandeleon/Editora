package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * Puts a folder's files back to a point of an objective's timeline (C10, docs/design/ade/objectives.md), and reads them
 * as they are now. The files there before are kept as a Git tree under a ref of the objective's first, so nothing is
 * lost. The folder's own index, branch, commits and stash are never touched, nor are ignored files; of a folder below
 * its repository's top only that folder is written. A file that changes between being read and being written stops it
 * before anything is written.
 *
 * <p>Blocks on Git: off the FX thread.
 */
final class AdeTimelineTrees {

    /** The failure of a tree Git no longer has. */
    static final String GONE = "gone";

    /**
     * What a restore did.
     *
     * @param before the files there before it, as a tree; empty when it failed
     * @param files how many files it wrote or removed
     * @param failure why nothing was written, {@link #GONE} for files no longer kept; null when done
     */
    record Outcome(String before, int files, @Nullable String failure) {}

    private final AdeWorktrees.Git git;

    AdeTimelineTrees(AdeWorktrees.Git git) {
        this.git = git;
    }

    /** Where the files there before objective {@code id}'s restores are kept, each under its tree's name. */
    static String refs(String id) {
        return "refs/editora/objectives/" + AdeTurnCheckpoints.safe(id) + "/kept/";
    }

    private interface Work<T> {
        T in(Path scratch) throws IOException;
    }

    private static <T> T in(Work<T> work) throws IOException {
        Path scratch = Files.createTempDirectory("editora-timeline");
        try {
            return work.in(scratch);
        } finally {
            AdeWaysBack.deleteQuietly(scratch);
        }
    }

    /** {@code folder}'s repository's files now, as a tree. */
    String now(Path folder) throws IOException {
        return in(scratch ->
                AdeRoleTrees.read(git, folder, scratch.resolve("index")).tree());
    }

    /** Whether {@code folder}'s repository still has tree {@code tree}. */
    boolean has(Path folder, String tree) {
        return tree.matches("[0-9a-f]{40,64}")
                && git.run(folder, false, "cat-file", "-e", tree + "^{tree}").ok();
    }

    /** The files a restore of {@code folder} to {@code tree} would change, relative to its repository's top. */
    List<String> changes(Path folder, String tree) throws IOException {
        if (!has(folder, tree)) {
            throw new IOException(GONE);
        }
        return in(scratch -> {
            AdeRoleTrees.Read now = AdeRoleTrees.read(git, folder, scratch.resolve("index"));
            String names = AdeRoleTrees.ok(git.run(
                    now.top(),
                    false,
                    "-c",
                    "core.quotePath=false",
                    "diff-tree",
                    "-r",
                    "--name-only",
                    "--no-renames",
                    now.tree(),
                    within(now, folder, tree, scratch.resolve("to"))));
            return names.lines().filter(l -> !l.isBlank()).toList();
        });
    }

    /**
     * Makes {@code folder}'s files those of {@code tree}, the files there before kept under {@link #refs} of objective
     * {@code id}.
     */
    Outcome restore(Path folder, String tree, String id) {
        if (!has(folder, tree)) {
            return new Outcome("", 0, GONE);
        }
        try {
            return in(scratch -> {
                AdeRoleTrees.Read now = AdeRoleTrees.read(git, folder, scratch.resolve("index"));
                String to = within(now, folder, tree, scratch.resolve("to"));
                AdeRoleTrees.ok(git.run(now.top(), false, "update-ref", refs(id) + now.tree(), now.tree()));
                int files = AdeRoleTrees.write(git, now.top(), now.index(), now.tree(), to);
                return new Outcome(now.tree(), files, null);
            });
        } catch (IOException e) {
            return new Outcome("", 0, String.valueOf(e.getMessage()));
        }
    }

    /** Where the files there as the developer took objective {@code id} over are kept (C12). */
    private static String taken(String id) {
        return "refs/editora/objectives/" + AdeTurnCheckpoints.safe(id) + "/taken";
    }

    /** Keeps {@code folder}'s repository's files now for objective {@code id}, taken over (C12): their tree. */
    String keepTaken(Path folder, String id) throws IOException {
        String tree = now(folder);
        AdeRoleTrees.ok(git.run(folder, false, "update-ref", taken(id), tree));
        return tree;
    }

    /** Lets go of what {@link #keepTaken} kept: the files were given back. */
    void forgetTaken(Path folder, String id) {
        git.run(folder, false, "update-ref", "-d", taken(id));
    }

    /** The files of {@code folder} that differ from {@code tree}, relative to {@code folder} (C12). */
    List<String> changedIn(Path folder, String tree) throws IOException {
        Path top = Path.of(AdeRoleTrees.ok(git.run(folder, false, "rev-parse", "--show-toplevel")))
                .toRealPath();
        String below = top.relativize(folder.toRealPath()).toString().replace('\\', '/');
        return changes(folder, tree).stream()
                .map(f -> below.isEmpty() ? f : f.substring(below.length() + 1))
                .toList();
    }

    /** Forgets the files kept before objective {@code id}'s restores but for {@code trees}. */
    void keepOnly(Path folder, String id, List<String> trees) {
        ProcessRunner.Result all = git.run(folder, false, "for-each-ref", "--format=%(refname)", refs(id));
        if (!all.ok()) {
            return;
        }
        for (String ref : all.out().lines().map(String::strip).toList()) {
            if (ref.startsWith(refs(id)) && !trees.contains(ref.substring(refs(id).length()))) {
                git.run(folder, false, "update-ref", "-d", ref);
            }
        }
    }

    /** {@code tree} itself at the repository's top; below it, the files now with those of {@code folder} from it. */
    private String within(AdeRoleTrees.Read now, Path folder, String tree, Path index) throws IOException {
        String rel = now.top()
                .toRealPath()
                .relativize(folder.toRealPath())
                .toString()
                .replace('\\', '/');
        if (rel.isEmpty()) {
            return tree;
        }
        Path top = now.top();
        AdeRoleTrees.ok(git.run(top, false, AdeRoleTrees.env(index), "read-tree", now.tree()));
        AdeRoleTrees.ok(git.run(
                top,
                false,
                AdeRoleTrees.env(index),
                "--literal-pathspecs",
                "rm",
                "-r",
                "-q",
                "--cached",
                "--ignore-unmatch",
                "--",
                rel));
        if (git.run(top, false, "cat-file", "-e", tree + ":" + rel).ok()) {
            AdeRoleTrees.ok(git.run(
                    top, false, AdeRoleTrees.env(index), "read-tree", "--prefix=" + rel + "/", tree + ":" + rel));
        }
        return AdeRoleTrees.ok(git.run(top, false, AdeRoleTrees.env(index), "write-tree"));
    }
}
