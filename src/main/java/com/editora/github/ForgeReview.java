package com.editora.github;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * How one forge's review threads are read, replied to and resolved, and whether line comments can go with a review:
 * GitHub's GraphQL review threads ({@link PrThreads#REVIEW}) or GitLab's merge-request discussions
 * ({@link GlDiscussions}). Pure: it builds {@link GhInvocation}s, which {@link GitHubService#prThreads} runs, and
 * reads their answers into {@link PrThreads.Thread}s. A call that cannot be built (the pull request's address names
 * no repository) is {@code null}.
 */
public interface ForgeReview {

    /** The call that reads pull request {@code number}'s threads. */
    @Nullable
    GhInvocation read(@Nullable String prUrl, int number);

    /** The call that adds {@code body} as a reply to thread {@code threadId}; the body goes on standard input. */
    @Nullable
    GhInvocation reply(@Nullable String prUrl, int number, String threadId, String body);

    /** The call that resolves ({@code resolve}) or unresolves thread {@code threadId}. */
    @Nullable
    GhInvocation resolve(@Nullable String prUrl, int number, String threadId, boolean resolve);

    /** The threads in a {@link #read} answer; none when it cannot be read. */
    List<PrThreads.Thread> parse(@Nullable String out);

    /**
     * {@link #parse(String)} for a review pinned to {@code head} (the commit the tab shows, {@code ""} unknown) of the
     * pull request at {@code prUrl}: a forge that does not say which threads are outdated is told by the commit they
     * were placed on, and a comment's link is built from the address.
     */
    default List<PrThreads.Thread> parse(@Nullable String out, String head, String prUrl) {
        return parse(out);
    }

    /** Whether a reply's or a resolve's answer reports a failure the exit code did not. */
    boolean failed(@Nullable String out);

    /**
     * Whether a review with line comments can be sent for this pull request: the commit the tab loaded and the pull
     * request's address are both known.
     */
    boolean canCarryDrafts(@Nullable String commitId, @Nullable String prUrl, int number);
}
