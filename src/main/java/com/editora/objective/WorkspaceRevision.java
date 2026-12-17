package com.editora.objective;

import java.util.Objects;

/**
 * The files of a folder at one moment, as Git names them (O4): the commit checked out and the tree hash of the folder's
 * files as they are on disk, edits not yet committed included, ignored files not. Two revisions whose {@code tree}s
 * are equal saw the same files in that folder, whatever was committed in between.
 *
 * @param head the commit checked out; empty when the repository has none yet, or it could not be read
 * @param tree the Git tree hash of the folder's files; empty when it could not be read (no Git, an error)
 */
public record WorkspaceRevision(String head, String tree) {

    /** A revision that could not be read: it matches nothing, not even itself. */
    public static final WorkspaceRevision UNKNOWN = new WorkspaceRevision("", "");

    public WorkspaceRevision {
        head = Objects.requireNonNull(head, "head").strip();
        tree = Objects.requireNonNull(tree, "tree").strip();
    }

    /** Whether the files were read: only then can evidence be at this revision. */
    public boolean known() {
        return !tree.isEmpty();
    }

    /** Whether {@code other} saw the same files: both known and with the same tree. */
    public boolean sameFiles(WorkspaceRevision other) {
        return known() && tree.equals(other.tree);
    }

    /** The tree hash's first seven characters, as Git shortens it; empty when unknown. */
    public String shortTree() {
        return tree.length() > 7 ? tree.substring(0, 7) : tree;
    }
}
