package com.editora.github;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * What a pull request's page says about it beyond its title, state and size: when it was opened and last changed, how
 * many files it changes, whether it can merge and what blocks it, its reviews and the reviews it waits for, its labels,
 * assignees and milestone, and whether auto-merge is armed. The ADE's PR pane shows them.
 *
 * <p>Read from {@code gh pr view --json …} ({@link #fromGh}), from the GraphQL answer Auto-fix's watch reads
 * ({@link #fromGh} too: a list is a {@code nodes} object there), and from a GitLab merge request
 * ({@link #fromGitLab}). A field the forge did not answer is empty, {@code -1} for the file count. Pure.
 *
 * @param createdAt when it was opened (ISO-8601), or {@code ""}
 * @param updatedAt when it last changed (ISO-8601), or {@code ""}
 * @param changedFiles how many files it changes; {@code -1} when not known
 * @param mergeable whether it merges cleanly, as the forge last worked it out
 * @param mergeState what stands between it and a merge
 * @param reviewDecision what its reviews add up to; {@link ReviewDecision#NONE} when the forge says nothing
 * @param reviews each reviewer's latest review, in the forge's order
 * @param requested who is asked for a review and has not given one: logins, and teams by name
 * @param labels its labels' names
 * @param assignees its assignees' logins
 * @param milestone its milestone's title, or {@code ""}
 * @param autoMerge whether auto-merge (GitLab: merge when the pipeline succeeds) is armed
 */
public record PrFacts(
        String createdAt,
        String updatedAt,
        int changedFiles,
        PrWatchAnswer.Mergeable mergeable,
        MergeState mergeState,
        ReviewDecision reviewDecision,
        List<Review> reviews,
        List<String> requested,
        List<String> labels,
        List<String> assignees,
        String milestone,
        boolean autoMerge) {

    /** Nothing known: what a forge answer without these fields reads as. */
    public static final PrFacts NONE = new PrFacts(
            "",
            "",
            -1,
            PrWatchAnswer.Mergeable.UNKNOWN,
            MergeState.UNKNOWN,
            ReviewDecision.NONE,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            "",
            false);

    public PrFacts {
        reviews = List.copyOf(reviews);
        requested = List.copyOf(requested);
        labels = List.copyOf(labels);
        assignees = List.copyOf(assignees);
    }

    /** What stands between a pull request and a merge: GitHub's {@code mergeStateStatus}, GitLab's mapped to it. */
    public enum MergeState {
        /** Nothing: it can merge. */
        CLEAN,
        /** It can merge; the repository runs hooks first. */
        HAS_HOOKS,
        /** It can merge, but a check that is not required failed. */
        UNSTABLE,
        /** Its branch is behind the base and the base must be merged in (or rebased onto) first. */
        BEHIND,
        /** A required review or check is missing. */
        BLOCKED,
        /** It conflicts with the base. */
        DIRTY,
        /** It is a draft. */
        DRAFT,
        /** Not worked out yet, or not said. */
        UNKNOWN
    }

    /** What a pull request's reviews add up to, where the repository requires reviews. */
    public enum ReviewDecision {
        APPROVED,
        CHANGES_REQUESTED,
        REVIEW_REQUIRED,
        /** The forge says nothing: no review is required, or it does not tell. */
        NONE
    }

    /** One reviewer's latest review. */
    public record Review(String author, ReviewState state) {}

    /** A review's verdict. */
    public enum ReviewState {
        APPROVED,
        CHANGES_REQUESTED,
        COMMENTED,
        DISMISSED,
        PENDING
    }

    /** Whether anything here was read: a forge answer without these fields reads as {@link #NONE}. */
    public boolean known() {
        return !equals(NONE);
    }

    /**
     * The facts of a GitHub pull request: a {@code gh pr view --json} object, or the {@code pullRequest} object of a
     * GraphQL answer, whose lists are {@code {nodes: […]}} objects and whose review requests wrap the reviewer in
     * {@code requestedReviewer}.
     */
    public static PrFacts fromGh(@Nullable JsonNode pr) {
        if (pr == null || !pr.isObject()) {
            return NONE;
        }
        List<Review> reviews = new ArrayList<>();
        Map<String, Integer> at = new LinkedHashMap<>();
        for (JsonNode r : list(pr.path("latestReviews"))) {
            String author = text(r.path("author"), "login");
            ReviewState state = reviewState(text(r, "state"));
            if (author.isEmpty() || state == null) {
                continue;
            }
            Integer i = at.get(author);
            if (i == null) {
                at.put(author, reviews.size());
                reviews.add(new Review(author, state));
            } else {
                reviews.set(i, new Review(author, state)); // a later one of the same reviewer wins
            }
        }
        List<String> requested = new ArrayList<>();
        for (JsonNode r : list(pr.path("reviewRequests"))) {
            JsonNode who = r.has("requestedReviewer") ? r.path("requestedReviewer") : r;
            String name = text(who, "login");
            if (name.isEmpty()) {
                name = text(who, "name");
            }
            if (name.isEmpty()) {
                name = text(who, "slug");
            }
            if (!name.isEmpty() && !requested.contains(name)) {
                requested.add(name);
            }
        }
        JsonNode files = pr.path("changedFiles");
        return new PrFacts(
                text(pr, "createdAt"),
                text(pr, "updatedAt"),
                files.isNumber() ? files.asInt() : -1,
                mergeable(text(pr, "mergeable")),
                mergeState(text(pr, "mergeStateStatus")),
                reviewDecision(text(pr, "reviewDecision")),
                reviews,
                requested,
                names(pr.path("labels"), "name"),
                names(pr.path("assignees"), "login"),
                text(pr.path("milestone"), "title"),
                pr.path("autoMergeRequest").isObject());
    }

    /**
     * The facts of a GitLab merge request object ({@code glab api …/merge_requests/<iid>}). GitLab's answer has no
     * reviews (approvals are another call), so its reviewers are all "requested"; its mergeability is read from
     * {@code detailed_merge_status}, else {@code merge_status}.
     */
    public static PrFacts fromGitLab(@Nullable JsonNode mr) {
        if (mr == null || !mr.isObject()) {
            return NONE;
        }
        List<String> labels = new ArrayList<>();
        for (JsonNode l : list(mr.path("labels"))) {
            String name = l.isTextual() ? l.asText() : text(l, "name"); // with_labels_details answers objects
            if (!name.isEmpty()) {
                labels.add(name);
            }
        }
        String detailed = text(mr, "detailed_merge_status").toLowerCase(Locale.ROOT);
        String plain = text(mr, "merge_status").toLowerCase(Locale.ROOT);
        boolean conflicts = mr.path("has_conflicts").asBoolean(false)
                || detailed.equals("conflict")
                || plain.equals("cannot_be_merged");
        MergeState state = conflicts ? MergeState.DIRTY : gitLabMergeState(detailed, plain);
        PrWatchAnswer.Mergeable mergeable = conflicts
                ? PrWatchAnswer.Mergeable.CONFLICTING
                : state == MergeState.UNKNOWN ? PrWatchAnswer.Mergeable.UNKNOWN : PrWatchAnswer.Mergeable.MERGEABLE;
        return new PrFacts(
                text(mr, "created_at"),
                text(mr, "updated_at"),
                leadingNumber(mr.path("changes_count")),
                mergeable,
                state,
                ReviewDecision.NONE,
                List.of(),
                names(mr.path("reviewers"), "username"),
                labels,
                names(mr.path("assignees"), "username"),
                text(mr.path("milestone"), "title"),
                mr.path("merge_when_pipeline_succeeds").asBoolean(false));
    }

    /** GitLab's {@code detailed_merge_status} (else {@code merge_status}) as a {@link MergeState}. */
    static MergeState gitLabMergeState(String detailed, String plain) {
        if (detailed.isEmpty()) {
            return switch (plain) {
                case "can_be_merged" -> MergeState.CLEAN;
                case "cannot_be_merged" -> MergeState.DIRTY;
                default -> MergeState.UNKNOWN;
            };
        }
        return switch (detailed) {
            case "mergeable" -> MergeState.CLEAN;
            case "conflict" -> MergeState.DIRTY;
            case "need_rebase" -> MergeState.BEHIND;
            case "draft_status" -> MergeState.DRAFT;
            case "unchecked", "checking", "preparing", "approvals_syncing", "cannot_be_merged_recheck" ->
                MergeState.UNKNOWN;
            default -> MergeState.BLOCKED; // not_approved, ci_must_pass, discussions_not_resolved, blocked_status, …
        };
    }

    static PrWatchAnswer.Mergeable mergeable(String s) {
        return switch (s.toUpperCase(Locale.ROOT)) {
            case "MERGEABLE" -> PrWatchAnswer.Mergeable.MERGEABLE;
            case "CONFLICTING" -> PrWatchAnswer.Mergeable.CONFLICTING;
            default -> PrWatchAnswer.Mergeable.UNKNOWN;
        };
    }

    static MergeState mergeState(String s) {
        return switch (s.toUpperCase(Locale.ROOT)) {
            case "CLEAN" -> MergeState.CLEAN;
            case "HAS_HOOKS" -> MergeState.HAS_HOOKS;
            case "UNSTABLE" -> MergeState.UNSTABLE;
            case "BEHIND" -> MergeState.BEHIND;
            case "BLOCKED" -> MergeState.BLOCKED;
            case "DIRTY" -> MergeState.DIRTY;
            case "DRAFT" -> MergeState.DRAFT;
            default -> MergeState.UNKNOWN;
        };
    }

    static ReviewDecision reviewDecision(String s) {
        return switch (s.toUpperCase(Locale.ROOT)) {
            case "APPROVED" -> ReviewDecision.APPROVED;
            case "CHANGES_REQUESTED" -> ReviewDecision.CHANGES_REQUESTED;
            case "REVIEW_REQUIRED" -> ReviewDecision.REVIEW_REQUIRED;
            default -> ReviewDecision.NONE;
        };
    }

    static @Nullable ReviewState reviewState(String s) {
        return switch (s.toUpperCase(Locale.ROOT)) {
            case "APPROVED" -> ReviewState.APPROVED;
            case "CHANGES_REQUESTED" -> ReviewState.CHANGES_REQUESTED;
            case "COMMENTED" -> ReviewState.COMMENTED;
            case "DISMISSED" -> ReviewState.DISMISSED;
            case "PENDING" -> ReviewState.PENDING;
            default -> null;
        };
    }

    /** A list field: an array ({@code gh --json}, GitLab) or a GraphQL connection's {@code nodes}. */
    private static List<JsonNode> list(JsonNode field) {
        JsonNode items = field.isObject() ? field.path("nodes") : field;
        List<JsonNode> out = new ArrayList<>();
        if (items.isArray()) {
            items.forEach(out::add);
        }
        return out;
    }

    private static List<String> names(JsonNode field, String key) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : list(field)) {
            String name = text(n, key);
            if (!name.isEmpty() && !out.contains(name)) {
                out.add(name);
            }
        }
        return out;
    }

    /** GitLab's {@code changes_count} is a string, "1000+" past its cap: its leading number, else -1. */
    private static int leadingNumber(JsonNode n) {
        if (n.isNumber()) {
            return n.asInt();
        }
        String s = n.isTextual() ? n.asText().strip() : "";
        int end = 0;
        while (end < s.length() && end < 9 && Character.isDigit(s.charAt(end))) {
            end++;
        }
        return end == 0 ? -1 : Integer.parseInt(s.substring(0, end));
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v != null && v.isTextual() ? v.asText() : "";
    }
}
