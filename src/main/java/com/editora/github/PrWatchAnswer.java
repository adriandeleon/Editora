package com.editora.github;

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * One Auto-fix poll of a pull request ({@link ForgeCli#prWatch}): what the forge said, or why it said nothing. GitHub
 * answers it in one GraphQL query ({@link GhPrWatch}), GitLab in a merge request read plus its notes, and its jobs
 * while the head pipeline runs or has failed ({@link GlPrWatch}). Both fill the same {@link Pr}, so Auto-fix does not
 * know which forge it watches. Immutable; comment bodies are cut to {@link #MAX_BODY} characters.
 *
 * @param outcome whether the poll answered, and if not, why
 * @param pr the pull request as it is now; {@code null} unless {@link Outcome#OK}
 * @param error what the client said when it did not answer ({@code ""} when it did)
 * @param resetAtMillis on {@link Outcome#PRIMARY_LIMIT}: when the forge's budget comes back (epoch milliseconds),
 *     {@code 0} when it could not be read
 */
public record PrWatchAnswer(Outcome outcome, @Nullable Pr pr, String error, long resetAtMillis) {

    /** The longest comment body kept in a snapshot: the prompt shows at most this much of one comment. */
    public static final int MAX_BODY = 2_000;

    /** How a poll ended. */
    public enum Outcome {
        /** The forge answered: {@link #pr()} is set. */
        OK,
        /** The pull request is not there (deleted, or the number names none): treated as closed. */
        GONE,
        /** GitHub's primary rate limit: every watch on the host waits for {@link #resetAtMillis()}. */
        PRIMARY_LIMIT,
        /** A secondary limit or an HTTP 429: every watch on the host backs off. */
        SECONDARY_LIMIT,
        /** Anything else (offline, a refused token, a timeout): every watch on the host backs off. */
        FAILED
    }

    /** A pull request's state. */
    public enum State {
        OPEN,
        MERGED,
        CLOSED
    }

    /** Whether the head merges cleanly into the base, as the forge has worked it out. */
    public enum Mergeable {
        MERGEABLE,
        CONFLICTING,
        /** Not worked out yet: GitHub computes it lazily, and asking starts it. */
        UNKNOWN
    }

    /** A check's state, one word for GitHub's check runs and commit statuses and GitLab's jobs. */
    public enum CheckState {
        PASS,
        /** Failed: a run ended {@code FAILURE}, {@code TIMED_OUT} or {@code STARTUP_FAILURE}, a status is an error. */
        FAIL,
        PENDING,
        CANCELLED,
        SKIPPED,
        /** Neutral, stale, or waiting for someone's action: never an Auto-fix event. */
        NEUTRAL
    }

    /** What the forge knows of a comment's author's access to the repository (D2). */
    public enum Access {
        /** Can write: GitHub's owner, member or collaborator; GitLab's Developer or above. */
        WRITE,
        /** Anyone else, a GitLab member below Developer included. */
        NONE,
        /** Not known (a GitLab member lookup that failed): never counted as write access. */
        UNKNOWN
    }

    /** Where a comment was made. */
    public enum Kind {
        /** On a line of the diff, in a review thread (GitHub) or a diff discussion (GitLab). */
        THREAD,
        /** A submitted review's own body (GitHub). */
        REVIEW,
        /** On the conversation, not on a line. */
        CONVERSATION
    }

    /**
     * One check of the head commit.
     *
     * @param name the check's name ({@code build (ubuntu-latest)}; a GitLab job's name)
     * @param workflow its workflow or stage, {@code ""} when none
     * @param state its state
     * @param link its page ({@code …/actions/runs/<run>/job/<job>}, a status's target, a job's page)
     */
    public record Check(String name, String workflow, CheckState state, String link) {}

    /**
     * One comment.
     *
     * @param id an id unique within the pull request: a kind letter, then the forge's id ({@code t123}, {@code r9},
     *     {@code c5}, GitLab {@code n77})
     * @param threadId the review thread a {@link Kind#THREAD} comment is in (GitHub's node id; GitLab: the note's
     *     own), {@code ""} otherwise
     * @param author the author's login
     * @param access what the forge says of the author's access
     * @param app whether the author is an app (GitHub {@code Bot}, a GitLab project or group bot)
     * @param kind where it was made
     * @param body its text, cut to {@link #MAX_BODY}; may be empty (a review with no body)
     * @param at when it was published (ISO-8601, UTC): a review's submission, a thread comment's publication
     * @param url its page, {@code ""} when the forge gives none
     * @param path the file of a {@link Kind#THREAD} comment, {@code ""} otherwise
     * @param line its line (in the new file, else the old), {@code 0} when none
     * @param resolved whether its thread is resolved
     * @param outdated whether its thread no longer sits on the diff
     * @param inReplyTo the login it replies to in its thread, {@code ""} when it opens one
     * @param reviewState a {@link Kind#REVIEW}'s state ({@code CHANGES_REQUESTED}, {@code COMMENTED}, …), else
     *     {@code ""}
     */
    public record Comment(
            String id,
            String threadId,
            String author,
            Access access,
            boolean app,
            Kind kind,
            String body,
            String at,
            String url,
            String path,
            int line,
            boolean resolved,
            boolean outdated,
            String inReplyTo,
            String reviewState) {}

    /**
     * A pull request as one poll saw it.
     *
     * @param forge the forge
     * @param number its number (GitLab's iid)
     * @param url its page
     * @param title its title
     * @param author its author's login
     * @param additions lines it adds (GitHub; 0 on GitLab)
     * @param deletions lines it removes (GitHub; 0 on GitLab)
     * @param state open, merged or closed
     * @param draft whether it is a draft
     * @param headBranch the branch it merges from
     * @param baseBranch the branch it merges into
     * @param head the head commit
     * @param base the base branch's commit
     * @param headGone whether the head branch was deleted (then it is treated as closed)
     * @param mergeable whether it merges cleanly
     * @param autoMerge whether auto-merge (GitLab: merge when the pipeline succeeds) is armed
     * @param checks the head's checks
     * @param comments the comments read, in no promised order
     * @param viewer the signed-in account's login: its own comments are never events (the agent posts as it)
     * @param updatedAt when the forge last changed it (ISO-8601)
     * @param body its description ({@code ""} when not read)
     * @param facts the rest of what its page says, for the ADE's PR pane ({@link PrFacts#NONE} when not read)
     */
    public record Pr(
            Forge forge,
            int number,
            String url,
            String title,
            String author,
            int additions,
            int deletions,
            State state,
            boolean draft,
            String headBranch,
            String baseBranch,
            String head,
            String base,
            boolean headGone,
            Mergeable mergeable,
            boolean autoMerge,
            List<Check> checks,
            List<Comment> comments,
            String viewer,
            String updatedAt,
            String body,
            PrFacts facts) {

        public Pr {
            checks = List.copyOf(checks);
            comments = List.copyOf(comments);
        }

        /** A pull request read without its description and page facts. */
        public Pr(
                Forge forge,
                int number,
                String url,
                String title,
                String author,
                int additions,
                int deletions,
                State state,
                boolean draft,
                String headBranch,
                String baseBranch,
                String head,
                String base,
                boolean headGone,
                Mergeable mergeable,
                boolean autoMerge,
                List<Check> checks,
                List<Comment> comments,
                String viewer,
                String updatedAt) {
            this(
                    forge,
                    number,
                    url,
                    title,
                    author,
                    additions,
                    deletions,
                    state,
                    draft,
                    headBranch,
                    baseBranch,
                    head,
                    base,
                    headGone,
                    mergeable,
                    autoMerge,
                    checks,
                    comments,
                    viewer,
                    updatedAt,
                    "",
                    PrFacts.NONE);
        }

        /** Whether it is open and its head branch is still there: the only state Auto-fix acts in. */
        public boolean open() {
            return state == State.OPEN && !headGone;
        }

        /** Whether a check of the head has not finished. */
        public boolean pending() {
            return checks.stream().anyMatch(c -> c.state() == CheckState.PENDING);
        }
    }

    /** An answer with the pull request. */
    public static PrWatchAnswer ok(Pr pr) {
        return new PrWatchAnswer(Outcome.OK, pr, "", 0);
    }

    /** An answer that the pull request is not there. */
    public static PrWatchAnswer gone(String error) {
        return new PrWatchAnswer(Outcome.GONE, null, error, 0);
    }

    /** A poll the client refused or could not make: {@link #classify} says which. */
    public static PrWatchAnswer failed(@Nullable String error) {
        String e = error == null || error.isBlank() ? "no answer" : error.strip();
        return new PrWatchAnswer(classify(e), null, e, 0);
    }

    /** This answer with the reset time of a primary limit. */
    public PrWatchAnswer withReset(long resetAt) {
        return new PrWatchAnswer(outcome, pr, error, resetAt);
    }

    /**
     * What a client's error says: GitHub's primary rate limit ({@code API rate limit exceeded}, a GraphQL
     * {@code RATE_LIMITED}), a secondary limit or an HTTP 429 (GitLab's too), else a plain failure. Pure.
     */
    public static Outcome classify(@Nullable String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        if (e.contains("secondary rate limit")
                || e.contains("abuse detection")
                || e.contains("http 429")
                || e.contains("too many requests")) {
            return Outcome.SECONDARY_LIMIT;
        }
        if (e.contains("api rate limit exceeded") || e.contains("rate_limited") || e.contains("rate limit exceeded")) {
            return Outcome.PRIMARY_LIMIT;
        }
        if (e.contains("could not resolve to a pullrequest") || e.contains("404 not found")) {
            return Outcome.GONE;
        }
        return Outcome.FAILED;
    }

    /** {@code body} cut to {@link #MAX_BODY} characters, with an ellipsis when cut. */
    public static String cut(@Nullable String body) {
        if (body == null) {
            return "";
        }
        return body.length() <= MAX_BODY ? body : body.substring(0, MAX_BODY - 1) + "…";
    }
}
