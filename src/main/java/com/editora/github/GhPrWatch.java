package com.editora.github;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * GitHub's Auto-fix poll: one {@code gh api graphql} query that reads a pull request's state, its head and base, its
 * mergeability, whether auto-merge is armed, the head's checks, and its latest comments, with the signed-in login. One
 * request and one point of the GraphQL budget per poll, where the PR pane's {@code branchChecks} makes two. Pure: it
 * builds the arguments and reads the answer; {@link GhCli#prWatch} runs it.
 */
final class GhPrWatch {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** How many of each are read per poll: the latest, since only what is newer than the last handled one counts. */
    static final int THREADS = 50;

    static final int THREAD_COMMENTS = 5;

    static final int REVIEWS = 20;

    static final int COMMENTS = 30;

    static final int CHECKS = 100;

    /** At most this many labels, assignees, requested reviewers and latest reviews are read (PrFacts). */
    static final int FACTS = 20;

    private static final String AUTHOR = "author{__typename login} authorAssociation";

    static final String QUERY = "query($owner:String!,$name:String!,$number:Int!){viewer{login}"
            + " repository(owner:$owner,name:$name){pullRequest(number:$number){"
            + "number url title author{login} additions deletions state isDraft headRefName baseRefName headRefOid baseRefOid headRef{id} mergeable updatedAt"
            + " autoMergeRequest{enabledAt}"
            // PrFacts and the description, for the ADE's PR pane while Auto-fix feeds it. Not mergeStateStatus:
            // GitHub works it out on request, about 110 ms of each poll; mergeable above says the conflicts.
            + " body createdAt changedFiles reviewDecision milestone{title}"
            + " labels(first:" + FACTS + "){nodes{name}} assignees(first:" + FACTS + "){nodes{login}}"
            + " reviewRequests(first:" + FACTS + "){nodes{requestedReviewer{__typename"
            + " ... on User{login} ... on Bot{login} ... on Mannequin{login} ... on Team{name}}}}"
            + " latestReviews(first:" + FACTS + "){nodes{author{login} state}}"
            + " commits(last:1){nodes{commit{oid statusCheckRollup{contexts(first:" + CHECKS + "){nodes{__typename"
            + " ... on CheckRun{name status conclusion detailsUrl checkSuite{workflowRun{workflow{name}}}}"
            + " ... on StatusContext{context state targetUrl}}}}}}}"
            + " reviewThreads(last:" + THREADS + "){nodes{id isResolved isOutdated path line originalLine"
            + " comments(last:" + THREAD_COMMENTS + "){nodes{databaseId " + AUTHOR
            + " body createdAt publishedAt url replyTo{author{login}}}}}}"
            + " reviews(last:" + REVIEWS + "){nodes{databaseId " + AUTHOR + " body state submittedAt url}}"
            + " comments(last:" + COMMENTS + "){nodes{databaseId " + AUTHOR + " body createdAt url}}}}}";

    private GhPrWatch() {}

    /**
     * The arguments of the query for pull request {@code number}. With its web address, the host, owner and name
     * come from it; without one, {@code gh} fills {@code {owner}} and {@code {repo}} in from the working directory's
     * repository ({@code -F} placeholders) and asks its default host.
     */
    static List<String> args(@Nullable String prUrl, int number) {
        PrReviewArgs.Target t = PrReviewArgs.target(prUrl, number);
        List<String> args = new ArrayList<>(List.of("api", "graphql"));
        if (t != null) {
            String[] ownerName = t.repo().split("/", 2);
            args.addAll(List.of("--hostname", t.host(), "-f", "owner=" + ownerName[0], "-f", "name=" + ownerName[1]));
        } else {
            args.addAll(List.of("-F", "owner={owner}", "-F", "name={repo}"));
        }
        args.addAll(List.of("-F", "number=" + number, "-f", "query=" + QUERY));
        return List.copyOf(args);
    }

    /**
     * Reads an answer: the pull request, or {@link PrWatchAnswer.Outcome#GONE} when GitHub says there is none, or a
     * failure carrying {@code error} (what {@code gh} printed on stderr) when the answer holds neither. GraphQL
     * answers errors with exit 1 and the JSON still on stdout, so {@code out} is read whatever the exit code.
     */
    static PrWatchAnswer parse(@Nullable String out, String error) {
        JsonNode root = tree(out);
        if (root == null) {
            return PrWatchAnswer.failed(error);
        }
        for (JsonNode e : root.path("errors")) {
            String type = e.path("type").asText("");
            if ("NOT_FOUND".equals(type)) {
                return PrWatchAnswer.gone(e.path("message").asText("not found"));
            }
            if ("RATE_LIMITED".equals(type)) {
                return PrWatchAnswer.failed("RATE_LIMITED: " + e.path("message").asText(""));
            }
        }
        JsonNode pr = root.path("data").path("repository").path("pullRequest");
        if (!pr.isObject()) {
            return PrWatchAnswer.failed(error.isBlank() ? root.path("errors").toString() : error);
        }
        String viewer = root.path("data").path("viewer").path("login").asText("");
        return PrWatchAnswer.ok(pr(pr, viewer));
    }

    private static PrWatchAnswer.Pr pr(JsonNode pr, String viewer) {
        List<PrWatchAnswer.Comment> comments = new ArrayList<>();
        for (JsonNode thread : pr.path("reviewThreads").path("nodes")) {
            threadComments(thread, comments);
        }
        for (JsonNode r : pr.path("reviews").path("nodes")) {
            if (r.path("submittedAt").isTextual()) { // a pending review is the viewer's own draft
                comments.add(comment(r, "", PrWatchAnswer.Kind.REVIEW, "r", text(r, "submittedAt"), "", 0, false, false)
                        .withReviewState(text(r, "state")));
            }
        }
        for (JsonNode c : pr.path("comments").path("nodes")) {
            comments.add(comment(c, "", PrWatchAnswer.Kind.CONVERSATION, "c", text(c, "createdAt"), "", 0, false, false)
                    .done());
        }
        return new PrWatchAnswer.Pr(
                Forge.GITHUB,
                pr.path("number").asInt(0),
                text(pr, "url"),
                text(pr, "title"),
                pr.path("author").path("login").asText("ghost"),
                pr.path("additions").asInt(0),
                pr.path("deletions").asInt(0),
                state(text(pr, "state")),
                pr.path("isDraft").asBoolean(false),
                text(pr, "headRefName"),
                text(pr, "baseRefName"),
                text(pr, "headRefOid"),
                text(pr, "baseRefOid"),
                !pr.path("headRef").isObject(),
                mergeable(text(pr, "mergeable")),
                pr.path("autoMergeRequest").isObject(),
                checks(pr),
                comments,
                viewer,
                text(pr, "updatedAt"),
                text(pr, "body"),
                PrFacts.fromGh(pr));
    }

    private static void threadComments(JsonNode thread, List<PrWatchAnswer.Comment> out) {
        boolean resolved = thread.path("isResolved").asBoolean(false);
        boolean outdated = thread.path("isOutdated").asBoolean(false);
        int line = thread.path("line").asInt(0);
        if (line <= 0) {
            line = thread.path("originalLine").asInt(0);
            outdated = true;
        }
        String path = text(thread, "path");
        for (JsonNode c : thread.path("comments").path("nodes")) {
            String at = text(c, "publishedAt");
            Draft d = comment(
                    c,
                    text(thread, "id"),
                    PrWatchAnswer.Kind.THREAD,
                    "t",
                    at.isEmpty() ? text(c, "createdAt") : at,
                    path,
                    line,
                    resolved,
                    outdated);
            out.add(d.inReplyTo(c.path("replyTo").path("author").path("login").asText("")));
        }
    }

    /** A comment being read: the record's fields so far, finished by one of its methods. */
    private record Draft(
            String id,
            String threadId,
            String author,
            PrWatchAnswer.Access access,
            boolean app,
            PrWatchAnswer.Kind kind,
            String body,
            String at,
            String url,
            String path,
            int line,
            boolean resolved,
            boolean outdated) {

        PrWatchAnswer.Comment done() {
            return finish("", "");
        }

        PrWatchAnswer.Comment inReplyTo(String login) {
            return finish(login, "");
        }

        PrWatchAnswer.Comment withReviewState(String state) {
            return finish("", state);
        }

        private PrWatchAnswer.Comment finish(String inReplyTo, String reviewState) {
            return new PrWatchAnswer.Comment(
                    id,
                    threadId,
                    author,
                    access,
                    app,
                    kind,
                    body,
                    at,
                    url,
                    path,
                    line,
                    resolved,
                    outdated,
                    inReplyTo,
                    reviewState);
        }
    }

    private static Draft comment(
            JsonNode c,
            String threadId,
            PrWatchAnswer.Kind kind,
            String prefix,
            String at,
            String path,
            int line,
            boolean resolved,
            boolean outdated) {
        JsonNode author = c.path("author");
        return new Draft(
                prefix + c.path("databaseId").asLong(0),
                threadId,
                author.path("login").asText("ghost"),
                access(text(c, "authorAssociation")),
                "Bot".equals(author.path("__typename").asText("")),
                kind,
                PrWatchAnswer.cut(text(c, "body")),
                utc(at),
                text(c, "url"),
                path,
                line,
                resolved,
                outdated);
    }

    private static List<PrWatchAnswer.Check> checks(JsonNode pr) {
        List<PrWatchAnswer.Check> out = new ArrayList<>();
        JsonNode commits = pr.path("commits").path("nodes");
        if (commits.isEmpty()) {
            return out;
        }
        JsonNode contexts = commits.get(commits.size() - 1)
                .path("commit")
                .path("statusCheckRollup")
                .path("contexts")
                .path("nodes");
        for (JsonNode n : contexts) {
            if ("StatusContext".equals(n.path("__typename").asText(""))) {
                out.add(new PrWatchAnswer.Check(
                        text(n, "context"), "", statusState(text(n, "state")), text(n, "targetUrl")));
            } else {
                out.add(new PrWatchAnswer.Check(
                        text(n, "name"),
                        n.path("checkSuite")
                                .path("workflowRun")
                                .path("workflow")
                                .path("name")
                                .asText(""),
                        runState(text(n, "status"), text(n, "conclusion")),
                        text(n, "detailsUrl")));
            }
        }
        return out;
    }

    /** A check run's state: a run not {@code COMPLETED} is pending; otherwise its conclusion says. */
    static PrWatchAnswer.CheckState runState(String status, String conclusion) {
        if (!"COMPLETED".equalsIgnoreCase(status)) {
            return PrWatchAnswer.CheckState.PENDING;
        }
        return switch (conclusion.toUpperCase(Locale.ROOT)) {
            case "SUCCESS" -> PrWatchAnswer.CheckState.PASS;
            case "FAILURE", "TIMED_OUT", "STARTUP_FAILURE" -> PrWatchAnswer.CheckState.FAIL;
            case "CANCELLED" -> PrWatchAnswer.CheckState.CANCELLED;
            case "SKIPPED" -> PrWatchAnswer.CheckState.SKIPPED;
            default -> PrWatchAnswer.CheckState.NEUTRAL; // NEUTRAL, STALE, ACTION_REQUIRED
        };
    }

    /** A commit status's state. */
    static PrWatchAnswer.CheckState statusState(String state) {
        return switch (state.toUpperCase(Locale.ROOT)) {
            case "SUCCESS" -> PrWatchAnswer.CheckState.PASS;
            case "FAILURE", "ERROR" -> PrWatchAnswer.CheckState.FAIL;
            case "PENDING", "EXPECTED" -> PrWatchAnswer.CheckState.PENDING;
            default -> PrWatchAnswer.CheckState.NEUTRAL;
        };
    }

    /** An author association as access (D2): an owner, member or collaborator can write. */
    static PrWatchAnswer.Access access(String association) {
        return switch (association.toUpperCase(Locale.ROOT)) {
            case "OWNER", "MEMBER", "COLLABORATOR" -> PrWatchAnswer.Access.WRITE;
            case "" -> PrWatchAnswer.Access.UNKNOWN;
            default -> PrWatchAnswer.Access.NONE;
        };
    }

    static PrWatchAnswer.State state(String state) {
        return switch (state.toUpperCase(Locale.ROOT)) {
            case "MERGED" -> PrWatchAnswer.State.MERGED;
            case "CLOSED" -> PrWatchAnswer.State.CLOSED;
            default -> PrWatchAnswer.State.OPEN;
        };
    }

    static PrWatchAnswer.Mergeable mergeable(String mergeable) {
        return switch (mergeable.toUpperCase(Locale.ROOT)) {
            case "MERGEABLE" -> PrWatchAnswer.Mergeable.MERGEABLE;
            case "CONFLICTING" -> PrWatchAnswer.Mergeable.CONFLICTING;
            default -> PrWatchAnswer.Mergeable.UNKNOWN;
        };
    }

    /**
     * {@code /rate_limit}'s reset of the GraphQL budget in epoch milliseconds, {@code 0} when the answer has none.
     * Reading it does not count against the limit.
     */
    static long graphqlReset(@Nullable String json) {
        JsonNode root = tree(json);
        if (root == null) {
            return 0;
        }
        long seconds = root.path("resources").path("graphql").path("reset").asLong(0);
        return seconds > 0 ? seconds * 1000 : 0;
    }

    /** A time as ISO-8601 UTC, so two can be compared as text; {@code ""} as it is. */
    static String utc(String at) {
        if (at.isEmpty()) {
            return "";
        }
        try {
            return Instant.parse(at).toString();
        } catch (RuntimeException notIso) {
            try {
                return java.time.OffsetDateTime.parse(at).toInstant().toString();
            } catch (RuntimeException neither) {
                return at;
            }
        }
    }

    private static @Nullable JsonNode tree(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            return root != null && root.isObject() ? root : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isValueNode() && !v.isNull() ? v.asText() : "";
    }
}
