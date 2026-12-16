package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.agent.AcpFsGuard;
import com.editora.config.ProjectReviewFile;
import com.editora.config.ReviewAuthor;
import com.editora.config.ReviewThread;
import com.editora.config.SharedConfig;
import com.editora.config.TextAnchor;
import com.editora.perf.OffFx;
import com.editora.review.AiReview;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewKeys;
import com.editora.review.ReviewThreads;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The review threads an ADE window reads, as the IDE keeps them ({@link ReviewStorage}: {@code reviews.json}, or each
 * repository's {@code .editora/reviews.json}). The Diff pane's Send comments reads them here, and review mode's line
 * comments are added here (P8): the store is the app's one copy, so an IDE window on the same repository shows them
 * and nothing is written twice. FX thread; a project file not loaded yet, the repository's root and a file's text are
 * read off it.
 */
final class AdeReviewThreads {

    /** Where the repository and its project file are looked up, off the FX thread. */
    static final String SITE = "AdeReviewThreads.load";

    private final SharedConfig shared;
    private @Nullable ReviewStorage storage;
    /** Says why a repository's project file of review threads could not be saved (the window's echo area). */
    private Consumer<String> problems = text -> {};

    AdeReviewThreads(SharedConfig shared) {
        this.shared = shared;
    }

    /** Sets who hears that a project file of review threads could not be saved. */
    void setProblems(Consumer<String> sink) {
        this.problems = sink;
    }

    private ReviewStorage storage() {
        ReviewStorage s = storage;
        if (s == null) {
            s = new ReviewStorage(shared, () -> shared.getSettings().isReviewsInProject(), new ReviewStorage.Changes() {
                @Override
                public void changed(String repoKey) {} // read again at each use

                @Override
                public void unsaved(Path file, String problem) {
                    problems.accept(tr("ade.review.comment.unsaved", file.toString(), problem));
                }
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

    /**
     * Starts a review thread of yours with {@code body} on line {@code line} (1-based) of {@code file}, in the
     * repository that holds {@code folder}, anchored on that line's text as {@code text} has it (null: read from the
     * disk, off the FX thread). {@code done} gets null once it is stored, else why not; on the FX thread. The project
     * file, when threads are kept in the project, is loaded first, so its other threads are kept.
     */
    void add(Path folder, Path file, int line, String body, @Nullable String text, Consumer<@Nullable String> done) {
        ReviewStorage s = storage();
        boolean inProject = s.inProject();
        OffFx.then(
                SITE,
                () -> {
                    Path root =
                            McpAccess.nearestRepository(folder.toAbsolutePath().normalize());
                    if (root == null) {
                        return new Adding(null, "", null, null, null);
                    }
                    String path =
                            ReviewKeys.relativePath(root, file.toAbsolutePath().normalize());
                    String now = text != null ? text : readText(file);
                    return new Adding(root, ReviewKeys.repoKey(root), path, now, inProject ? s.read(root) : null);
                },
                answer -> {
                    Adding found = answer.value();
                    Path root = found == null ? null : found.root();
                    String path = found == null ? null : found.path();
                    String now = found == null ? null : found.text();
                    if (found == null || root == null) {
                        done.accept(tr("ade.review.comment.noRepo"));
                        return;
                    }
                    if (path == null || now == null) {
                        done.accept(tr("ade.review.comment.unreadable", file.getFileName()));
                        return;
                    }
                    String key = found.key();
                    ProjectReviewFile.Read read = found.read();
                    if (read != null && !s.isLoaded(key)) {
                        s.loaded(key, root, read, -1L);
                    }
                    String[] lines = now.split("\n", -1);
                    int at = Math.max(0, Math.min(line - 1, lines.length - 1));
                    TextAnchor anchor = ReviewAnchors.capture(now, at, at);
                    List<ReviewThread> next = ReviewThreads.now()
                            .start(
                                    s.threads(key),
                                    ReviewThreads.Start.onFile(path, anchor),
                                    ReviewAuthor.user(),
                                    body,
                                    null);
                    s.set(key, root, next);
                    done.accept(null);
                });
    }

    /**
     * Stores an AI review's {@code findings} in {@code folder} as threads of agent {@code agent} (docs/ade-side-panes.md,
     * "AI review"): each on its lines of its file as it is now ({@link AiReview#place}), with its severity, category
     * and suggestion; one that repeats an agent's finding still open or one you dismissed on the same lines is left
     * out. The files are read off the FX thread; {@code done} hears what was stored, on it.
     */
    void addFindings(Path folder, List<AiReview.Finding> findings, String agent, Consumer<AdeAiReview.Stored> done) {
        ReviewStorage s = storage();
        boolean inProject = s.inProject();
        OffFx.then(
                SITE,
                () -> {
                    Path at = folder.toAbsolutePath().normalize();
                    Path root = McpAccess.nearestRepository(at);
                    if (root == null) {
                        return new Findings(null, "", List.of(), Map.of(), "", 0, null);
                    }
                    List<AiReview.Finding> inside = new ArrayList<>();
                    Map<String, String> texts = new HashMap<>();
                    int outside = 0;
                    for (AiReview.Finding f : findings) {
                        String rel = AiReview.relative(f.path(), at.toString());
                        if (rel == null) {
                            outside++;
                            continue;
                        }
                        inside.add(new AiReview.Finding(
                                rel, f.startLine(), f.endLine(), f.severity(), f.category(), f.body(), f.suggestion()));
                        if (!texts.containsKey(rel)) {
                            Path file = ReviewKeys.resolveWithin(at, rel);
                            String text = file == null ? null : readText(file);
                            if (text != null) {
                                texts.put(rel, text);
                            }
                        }
                    }
                    return new Findings(
                            root,
                            ReviewKeys.repoKey(root),
                            inside,
                            texts,
                            AdeAiReview.folderPrefix(root, at),
                            outside,
                            inProject ? s.read(root) : null);
                },
                answer -> {
                    Findings found = answer.value();
                    Path root = found == null ? null : found.root();
                    if (found == null || root == null) {
                        done.accept(AdeAiReview.Stored.failed(tr("ade.review.comment.noRepo")));
                        return;
                    }
                    String key = found.key();
                    ProjectReviewFile.Read read = found.read();
                    if (read != null && !s.isLoaded(key)) {
                        s.loaded(key, root, read, -1L);
                    }
                    List<ReviewThread> now = s.threads(key);
                    AiReview.Plan plan = AiReview.place(found.findings(), found.texts(), found.prefix(), now);
                    List<ReviewThread> next = now;
                    ReviewThreads threads = ReviewThreads.now();
                    for (AiReview.Placed p : plan.add()) {
                        AiReview.Finding f = p.finding();
                        next = threads.start(
                                next,
                                new ReviewThreads.Start(
                                        p.repoPath(),
                                        ReviewThread.Side.NEW,
                                        null,
                                        p.anchor(),
                                        f.severity(),
                                        f.category()),
                                ReviewAuthor.agent(agent),
                                f.body(),
                                f.suggestion());
                    }
                    if (!plan.add().isEmpty()) {
                        s.set(key, root, next);
                    }
                    done.accept(new AdeAiReview.Stored(
                            plan.add().size(), plan.duplicates(), plan.unplaced() + found.outside(), null));
                });
    }

    /**
     * Dismisses thread {@code threadId} of the repository that holds {@code folder}: not acted on, and not raised again
     * by a review. {@code done} gets null once it is stored, else why not; on the FX thread.
     */
    void dismiss(Path folder, String threadId, Consumer<@Nullable String> done) {
        ReviewStorage s = storage();
        boolean inProject = s.inProject();
        OffFx.then(
                SITE,
                () -> {
                    Path root =
                            McpAccess.nearestRepository(folder.toAbsolutePath().normalize());
                    return root == null
                            ? new Found(null, "", null)
                            : new Found(root, ReviewKeys.repoKey(root), inProject ? s.read(root) : null);
                },
                answer -> {
                    Found found = answer.value();
                    Path root = found == null ? null : found.root();
                    if (found == null || root == null) {
                        done.accept(tr("ade.review.comment.noRepo"));
                        return;
                    }
                    ProjectReviewFile.Read read = found.read();
                    if (read != null && !s.isLoaded(found.key())) {
                        s.loaded(found.key(), root, read, -1L);
                    }
                    s.set(found.key(), root, ReviewThreads.now().dismiss(s.threads(found.key()), threadId, ""));
                    done.accept(null);
                });
    }

    /** {@code file}'s text, or null when it is not a readable text file the agent tools would read. Blocking. */
    private static @Nullable String readText(Path file) {
        try {
            return Files.isRegularFile(file) && Files.size(file) <= AcpFsGuard.MAX_READ_BYTES
                    ? Files.readString(file)
                    : null;
        } catch (IOException | java.io.UncheckedIOException e) {
            return null;
        }
    }

    private record Findings(
            @Nullable Path root,
            String key,
            List<AiReview.Finding> findings,
            Map<String, String> texts,
            String prefix,
            int outside,
            ProjectReviewFile.@Nullable Read read) {}

    private record Found(@Nullable Path root, String key, ProjectReviewFile.@Nullable Read read) {}

    private record Adding(
            @Nullable Path root,
            String key,
            @Nullable String path,
            @Nullable String text,
            ProjectReviewFile.@Nullable Read read) {}
}
