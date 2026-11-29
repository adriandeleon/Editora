package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.config.ProjectReviewFile;
import com.editora.config.ProjectReviews;
import com.editora.config.ReviewThread;
import com.editora.config.SharedConfig;

/**
 * Where a window's review threads are kept: {@code reviews.json} in the config folder (private, the default), or each
 * repository's own {@code .editora/reviews.json} when the {@code reviewsInProject} setting is on. Both are one copy
 * for the whole app ({@link SharedConfig#reviewThreads}, {@link SharedConfig#projectReviews}), so two windows never
 * write each other's threads away, and each is told when another changed them. Read on the FX thread from memory
 * only: a repository's project file is read off it first ({@link #read}, then {@link #loaded}).
 */
final class ReviewStorage implements ProjectReviews.Listener {

    /** What the window does when the threads changed elsewhere, or a project file cannot be saved. */
    interface Changes {
        void changed(String repoKey);

        void unsaved(Path file, String problem);
    }

    private final SharedConfig shared;
    private final BooleanSupplier inProject;
    private final Changes changes;

    ReviewStorage(SharedConfig shared, BooleanSupplier inProject, Changes changes) {
        this.shared = shared;
        this.inProject = inProject;
        this.changes = changes;
        shared.projectReviews().addListener(this); // held weakly: it goes with the window
    }

    boolean inProject() {
        return inProject.getAsBoolean();
    }

    private ProjectReviews project() {
        return shared.projectReviews();
    }

    /** The threads of the repository {@code repoKey}. */
    List<ReviewThread> threads(String repoKey) {
        return inProject() ? project().threads(repoKey) : shared.reviewThreads(repoKey);
    }

    /** Replaces the threads of {@code repoKey} (its root is {@code root}) and writes them where they are kept. */
    void set(String repoKey, Path root, List<ReviewThread> threads) {
        if (inProject()) {
            project().set(repoKey, root, threads, this);
        } else {
            shared.setReviewThreads(repoKey, threads);
            project().fire(repoKey, this); // the other windows draw them again
        }
    }

    /** The repositories that have threads, by key. */
    List<String> repoKeys() {
        return new ArrayList<>(
                inProject() ? project().repoKeys() : shared.allReviewThreads().keySet());
    }

    /** Whether {@code repoKey}'s project file has been loaded (always true when threads are kept privately). */
    boolean isLoaded(String repoKey) {
        return !inProject() || project().isLoaded(repoKey);
    }

    /** What a read of {@code repoKey}'s project file started now is stamped with. FX thread. */
    long version(String repoKey) {
        return project().version(repoKey);
    }

    /** {@code root}'s project file as it is now. Blocking: off the FX thread. */
    ProjectReviewFile.Read read(Path root) {
        return project().read(root);
    }

    /** {@code repoKey}'s project file as read off the FX thread, started at {@code version}. */
    void loaded(String repoKey, Path root, ProjectReviewFile.Read read, long version) {
        project().loaded(repoKey, root, read, version);
    }

    @Override
    public void reviewsChanged(String repoKey) {
        changes.changed(repoKey);
    }

    @Override
    public void problem(String repoKey, Path file, String problem) {
        if (inProject()) {
            changes.unsaved(file, problem);
        }
    }

    /** TEST SEAM — waits for the queued writes. */
    void awaitWritesForTest() throws Exception {
        if (!shared.awaitWrites()) {
            throw new IllegalStateException("a review write failed");
        }
    }
}
