package com.editora.github;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A pull request's review threads on GitHub: the GraphQL calls that read them, reply to one, and resolve or unresolve
 * one, through {@code gh api graphql}, and the parsing of the answer. Pure: it builds {@link GhInvocation}s and reads
 * JSON; {@link GitHubService} runs them. A reply's body goes on standard input ({@code -F body=@-}), never as an
 * argument.
 */
public final class PrThreads {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * How many threads one page brings (GitHub's page size limit is 100; {@code gh --paginate} reads every page), and
     * how many comments of each thread are read.
     */
    static final int MAX_THREADS = 100;

    static final int MAX_COMMENTS = 100;

    private PrThreads() {}

    /** GitHub's review threads as a {@link ForgeReview}. */
    static final ForgeReview REVIEW = new ForgeReview() {
        @Override
        public @Nullable GhInvocation read(@Nullable String prUrl, int number) {
            return PrThreads.read(prUrl, number);
        }

        @Override
        public @Nullable GhInvocation reply(@Nullable String prUrl, int number, String threadId, String body) {
            return PrThreads.reply(prUrl, number, threadId, body);
        }

        @Override
        public @Nullable GhInvocation resolve(@Nullable String prUrl, int number, String threadId, boolean resolve) {
            return PrThreads.resolve(prUrl, number, threadId, resolve);
        }

        @Override
        public List<Thread> parse(@Nullable String out) {
            return PrThreads.parse(out);
        }

        @Override
        public boolean failed(@Nullable String out) {
            return PrThreads.failed(out);
        }

        @Override
        public boolean canCarryDrafts(@Nullable String commitId, @Nullable String prUrl, int number) {
            return PrReviewArgs.canCarryDrafts(commitId, prUrl, number);
        }
    };

    /** One comment of a thread. */
    public record Comment(String author, String body, String createdAt, String url) {}

    /**
     * One review thread: its GraphQL id, file, side ({@code left}: the base), lines (1-based; {@code line} is 0 for a
     * thread GitHub no longer places on the diff, which is then {@code outdated}), whether it is resolved, and its
     * comments, oldest first.
     */
    public record Thread(
            String id,
            String path,
            boolean left,
            int startLine,
            int line,
            boolean resolved,
            boolean outdated,
            List<Comment> comments,
            int originalLine) {

        /** Whether GitHub places this thread on a line of the diff (an outdated one may have none). */
        public boolean placed() {
            return line > 0;
        }

        /** Whether this thread is marked on {@code line} of {@code path}'s {@code left} side. */
        public boolean on(String filePath, boolean leftSide, int fileLine) {
            return line > 0 && path.equals(filePath) && left == leftSide && line == fileLine;
        }
    }

    // The one pageInfo is the threads': gh --paginate follows the first it finds, so the comments carry none.
    private static final String QUERY = "query($owner:String!,$name:String!,$number:Int!,$endCursor:String){"
            + "repository(owner:$owner,name:$name){pullRequest(number:$number){reviewThreads(first:" + MAX_THREADS
            + ",after:$endCursor){pageInfo{hasNextPage endCursor} nodes{id isResolved"
            + " isOutdated path line startLine originalLine originalStartLine diffSide comments(first:" + MAX_COMMENTS
            + "){nodes{author{login} body createdAt url}}}}}}}";

    private static final String REPLY = "mutation($id:ID!,$body:String!){addPullRequestReviewThreadReply(input:"
            + "{pullRequestReviewThreadId:$id,body:$body}){comment{id}}}";

    private static final String RESOLVE = "mutation($id:ID!){resolveReviewThread(input:{threadId:$id}){thread{id}}}";

    private static final String UNRESOLVE =
            "mutation($id:ID!){unresolveReviewThread(input:{threadId:$id}){thread{id}}}";

    /** The call that reads pull request {@code number}'s threads, or null when {@code prUrl} names no repository. */
    public static @Nullable GhInvocation read(@Nullable String prUrl, int number) {
        PrReviewArgs.Target t = PrReviewArgs.target(prUrl, number);
        if (t == null) {
            return null;
        }
        String[] ownerName = t.repo().split("/", 2);
        return new GhInvocation(
                List.of(
                        "api",
                        "graphql",
                        "--paginate", // every page of threads, not the first 100
                        "--hostname",
                        t.host(),
                        // -f, not -F: -F types a value, so a repository named "2048" or "null" was no String
                        "-f",
                        "owner=" + ownerName[0],
                        "-f",
                        "name=" + ownerName[1],
                        "-F",
                        "number=" + number,
                        "-f",
                        "query=" + QUERY),
                null);
    }

    /** The call that adds {@code body} as a reply to thread {@code threadId}. */
    public static @Nullable GhInvocation reply(@Nullable String prUrl, int number, String threadId, String body) {
        PrReviewArgs.Target t = PrReviewArgs.target(prUrl, number);
        if (t == null) {
            return null;
        }
        return new GhInvocation(
                List.of(
                        "api",
                        "graphql",
                        "--hostname",
                        t.host(),
                        "-f",
                        "id=" + threadId,
                        "-F",
                        "body=@-",
                        "-f",
                        "query=" + REPLY),
                body);
    }

    /** The call that resolves ({@code resolve}) or unresolves thread {@code threadId}. */
    public static @Nullable GhInvocation resolve(@Nullable String prUrl, int number, String threadId, boolean resolve) {
        PrReviewArgs.Target t = PrReviewArgs.target(prUrl, number);
        if (t == null) {
            return null;
        }
        return new GhInvocation(
                List.of(
                        "api",
                        "graphql",
                        "--hostname",
                        t.host(),
                        "-f",
                        "id=" + threadId,
                        "-f",
                        "query=" + (resolve ? RESOLVE : UNRESOLVE)),
                null);
    }

    /** The threads in a {@link #read} answer; none when it cannot be read. */
    public static List<Thread> parse(@Nullable String json) {
        List<Thread> out = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return out;
        }
        // gh --paginate prints one answer per page, back to back; a page cut short keeps the threads read before it.
        try (JsonParser parser = MAPPER.getFactory().createParser(json)) {
            while (parser.nextToken() != null) {
                JsonNode root = MAPPER.readTree(parser);
                if (root != null) {
                    addThreads(
                            root.path("data")
                                    .path("repository")
                                    .path("pullRequest")
                                    .path("reviewThreads")
                                    .path("nodes"),
                            out);
                }
            }
        } catch (IOException | RuntimeException e) {
            return out;
        }
        return out;
    }

    private static void addThreads(JsonNode nodes, List<Thread> out) {
        for (JsonNode n : nodes) {
            List<Comment> comments = new ArrayList<>();
            for (JsonNode c : n.path("comments").path("nodes")) {
                comments.add(new Comment(
                        c.path("author").path("login").asText("ghost"),
                        c.path("body").asText(""),
                        c.path("createdAt").asText(""),
                        c.path("url").asText("")));
            }
            boolean outdated = n.path("isOutdated").asBoolean(false);
            int line = n.path("line").asInt(0);
            int start = n.path("startLine").asInt(0);
            if (line <= 0) {
                outdated = true; // GitHub no longer places it on the diff: kept, unmarked
            }
            out.add(new Thread(
                    n.path("id").asText(""),
                    n.path("path").asText(""),
                    "LEFT".equals(n.path("diffSide").asText("RIGHT")),
                    start > 0 ? start : line,
                    line,
                    n.path("isResolved").asBoolean(false),
                    outdated,
                    comments,
                    n.path("originalLine").asInt(0)));
        }
    }

    /** Whether a mutation's answer reports an error ({@code errors} in the body). */
    public static boolean failed(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return true;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            return root.has("errors") && root.get("errors").size() > 0;
        } catch (IOException e) {
            return true;
        }
    }
}
