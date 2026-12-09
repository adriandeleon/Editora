package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;

import com.editora.config.ProjectReviewFile;
import com.editora.config.ReviewThread;
import com.editora.config.SharedConfig;
import com.editora.perf.OffFx;
import com.editora.review.ReviewKeys;
import org.jspecify.annotations.Nullable;

/**
 * The review threads an ADE window reads, as the IDE keeps them ({@link ReviewStorage}: {@code reviews.json}, or each
 * repository's {@code .editora/reviews.json}). The Diff pane's Send comments reads them here. FX thread; a project
 * file not loaded yet, and the repository's root, are looked up off it.
 */
final class AdeReviewThreads {

    /** Where the repository and its project file are looked up, off the FX thread. */
    static final String SITE = "AdeReviewThreads.load";

    private final SharedConfig shared;
    private @Nullable ReviewStorage storage;

    AdeReviewThreads(SharedConfig shared) {
        this.shared = shared;
    }

    private ReviewStorage storage() {
        ReviewStorage s = storage;
        if (s == null) {
            s = new ReviewStorage(shared, () -> shared.getSettings().isReviewsInProject(), new ReviewStorage.Changes() {
                @Override
                public void changed(String repoKey) {} // read again at each use

                @Override
                public void unsaved(Path file, String problem) {} // nothing is written here
            });
            storage = s;
        }
        return s;
    }

    /**
     * Hands {@code done}, on the FX thread, the repository that holds {@code folder} (a worktree is a repository of
     * its own) and its threads; a null root and none when the folder is in no repository.
     */
    void threads(Path folder, BiConsumer<@Nullable Path, List<ReviewThread>> done) {
        ReviewStorage s = storage();
        boolean inProject = s.inProject();
        OffFx.then(
                SITE,
                () -> {
                    Path root =
                            McpAccess.nearestRepository(folder.toAbsolutePath().normalize());
                    if (root == null) {
                        return new Found(null, "", null);
                    }
                    // A project file is read here only when it may be needed; loaded() keeps the first read.
                    return new Found(root, ReviewKeys.repoKey(root), inProject ? s.read(root) : null);
                },
                answer -> {
                    Found found = answer.value();
                    Path root = found == null ? null : found.root();
                    if (found == null || root == null) {
                        done.accept(null, List.of());
                        return;
                    }
                    String key = found.key();
                    ProjectReviewFile.Read read = found.read();
                    if (read != null && !s.isLoaded(key)) {
                        s.loaded(key, root, read, -1L);
                    }
                    done.accept(root, s.threads(key));
                });
    }

    private record Found(@Nullable Path root, String key, ProjectReviewFile.@Nullable Read read) {}
}
