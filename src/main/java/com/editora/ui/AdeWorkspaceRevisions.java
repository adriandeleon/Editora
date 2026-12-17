package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.git.GitService;
import com.editora.objective.WorkspaceRevision;
import com.editora.process.ProcessRunner;

/**
 * Reads a folder's {@link WorkspaceRevision} with Git (O4): the commit checked out, and the tree hash of the folder's
 * files as they are on disk, as {@link AdeTurnCheckpoints} writes a tree. The tree is written through an index of
 * Editora's own ({@code editora-evidence.index} in the repository's Git folder, started from a copy of the
 * repository's index, so that {@code git add -A} reads only files whose size or time moved). The repository's index,
 * branch and working tree are never touched; ignored files do not count. A folder below the repository's top gets the
 * tree of that folder only, so a change elsewhere in the repository leaves it as it was.
 *
 * <p>Blocks on Git: call it off the FX thread, one read at a time per instance.
 */
final class AdeWorkspaceRevisions {

    private static final Logger LOG = Logger.getLogger(AdeWorkspaceRevisions.class.getName());

    /** The index file's name in the repository's Git folder. */
    static final String INDEX = "editora-evidence.index";

    private final AdeWorktrees.Git git;

    AdeWorkspaceRevisions(AdeWorktrees.Git git) {
        this.git = git;
    }

    /** {@code folder}'s files now; {@link WorkspaceRevision#UNKNOWN} when Git cannot say (no repository, an error). */
    synchronized WorkspaceRevision read(Path folder) {
        Path dir = folder.toAbsolutePath().normalize();
        if (!Files.isDirectory(dir)) {
            return WorkspaceRevision.UNKNOWN;
        }
        ProcessRunner.Result top = git.run(dir, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank()) {
            return WorkspaceRevision.UNKNOWN;
        }
        Path t = real(Path.of(top.out().strip()));
        String rel = t.relativize(real(dir)).toString().replace('\\', '/');
        if (rel.startsWith("..")) {
            return WorkspaceRevision.UNKNOWN;
        }
        Path own = ownIndex(t);
        if (own == null) {
            return WorkspaceRevision.UNKNOWN;
        }
        Map<String, String> env = Map.of("GIT_INDEX_FILE", own.toString());
        ProcessRunner.Result added = git.run(t, true, env, GitService.guarded(List.of("add", "-A"), "."));
        ProcessRunner.Result tree = added.ok() ? git.run(t, false, env, "write-tree") : added;
        if (!tree.ok() || tree.out().isBlank()) {
            return WorkspaceRevision.UNKNOWN;
        }
        String hash = tree.out().strip();
        if (!rel.isEmpty()) {
            ProcessRunner.Result sub = git.run(t, false, "rev-parse", "--verify", "--quiet", hash + ":" + rel);
            // A folder with no file Git keeps has no tree of its own: its files are then the empty tree's.
            hash = sub.ok() && !sub.out().isBlank() ? sub.out().strip() : EMPTY_TREE;
        }
        ProcessRunner.Result head = git.run(t, false, "rev-parse", "--verify", "--quiet", "HEAD");
        return new WorkspaceRevision(head.ok() ? head.out().strip() : "", hash);
    }

    /** Where an objective's base is kept, so that Git never collects its tree (O5). */
    static String baseRef(String objectiveId) {
        return "refs/editora/objectives/" + AdeTurnCheckpoints.safe(objectiveId) + "/base";
    }

    /**
     * Keeps tree {@code tree} of {@code folder}'s repository as objective {@code objectiveId}'s base (O5), under {@link
     * #baseRef}: the revision kept, with the commit checked out now, or {@link WorkspaceRevision#UNKNOWN} when Git
     * failed. The tree is the whole repository's, as a turn checkpoint writes it. Blocking.
     */
    WorkspaceRevision keepBase(Path folder, String objectiveId, String tree) {
        Path dir = folder.toAbsolutePath().normalize();
        ProcessRunner.Result top = git.run(dir, false, "rev-parse", "--show-toplevel");
        if (!top.ok() || top.out().isBlank() || tree.isBlank()) {
            return WorkspaceRevision.UNKNOWN;
        }
        Path t = Path.of(top.out().strip());
        if (!git.run(t, false, "update-ref", baseRef(objectiveId), tree).ok()) {
            return WorkspaceRevision.UNKNOWN;
        }
        ProcessRunner.Result head = git.run(t, false, "rev-parse", "--verify", "--quiet", "HEAD");
        return new WorkspaceRevision(head.ok() ? head.out().strip() : "", tree);
    }

    /** Git's empty tree. */
    static final String EMPTY_TREE = "4b825dc642cb6eb9a060e54bf8d69288fbee4904";

    private static Path real(Path p) {
        try {
            return p.toRealPath();
        } catch (IOException e) {
            return p.toAbsolutePath().normalize();
        }
    }

    /** The evidence index of the repository at {@code top}, started from a copy of its index; null on failure. */
    private @org.jspecify.annotations.Nullable Path ownIndex(Path top) {
        ProcessRunner.Result where = git.run(top, false, "rev-parse", "--git-path", INDEX);
        if (!where.ok() || where.out().isBlank()) {
            return null;
        }
        Path own = top.resolve(where.out().strip()).toAbsolutePath().normalize();
        if (Files.isRegularFile(own)) {
            return own;
        }
        ProcessRunner.Result theirs = git.run(top, false, "rev-parse", "--git-path", "index");
        try {
            Files.createDirectories(own.getParent());
            Path source = theirs.ok() ? top.resolve(theirs.out().strip()) : null;
            if (source != null && Files.isRegularFile(source)) {
                Files.copy(source, own, StandardCopyOption.REPLACE_EXISTING);
            } else {
                ProcessRunner.Result read =
                        git.run(top, false, Map.of("GIT_INDEX_FILE", own.toString()), "read-tree", "--empty");
                if (!read.ok()) {
                    return null;
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not make the evidence index", e);
            return null;
        }
        return own;
    }
}
