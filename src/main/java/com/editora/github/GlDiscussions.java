package com.editora.github;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A GitLab merge request's diff discussions as review threads: read ({@code GET …/discussions}, every page), replied
 * to ({@code POST …/discussions/:id/notes}, the body on standard input through {@code -F body=@-}) and resolved
 * ({@code PUT …/discussions/:id} with {@code resolved}), through {@code glab api --hostname <host>} on the merge
 * request's own project ({@link GlabTarget}). Only discussions placed on the diff (a {@code DiffNote}) are threads; a
 * general comment is not, as on GitHub. Pure.
 */
final class GlDiscussions implements ForgeReview {

    static final GlDiscussions INSTANCE = new GlDiscussions();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GlDiscussions() {}

    @Override
    public @Nullable GhInvocation read(@Nullable String prUrl, int number) {
        GlabTarget t = GlabTarget.of(prUrl, number);
        if (t == null) {
            return null;
        }
        return new GhInvocation(
                List.of(
                        "api",
                        "--hostname",
                        t.host(),
                        "--paginate",
                        t.mergeRequest(number) + "/discussions?per_page=100"),
                null);
    }

    @Override
    public @Nullable GhInvocation reply(@Nullable String prUrl, int number, String threadId, String body) {
        GlabTarget t = GlabTarget.of(prUrl, number);
        if (t == null || !safeId(threadId)) {
            return null;
        }
        return new GhInvocation(
                List.of(
                        "api",
                        "--hostname",
                        t.host(),
                        "--method",
                        "POST",
                        t.mergeRequest(number) + "/discussions/" + threadId + "/notes",
                        "-F",
                        "body=@-"),
                body == null ? "" : body);
    }

    @Override
    public @Nullable GhInvocation resolve(@Nullable String prUrl, int number, String threadId, boolean resolve) {
        GlabTarget t = GlabTarget.of(prUrl, number);
        if (t == null || !safeId(threadId)) {
            return null;
        }
        return new GhInvocation(
                List.of(
                        "api",
                        "--hostname",
                        t.host(),
                        "--method",
                        "PUT",
                        t.mergeRequest(number) + "/discussions/" + threadId,
                        "-F",
                        "resolved=" + resolve),
                null);
    }

    /** A discussion id is a hex string: anything else is not put in a path. */
    static boolean safeId(@Nullable String id) {
        return id != null && id.matches("[A-Za-z0-9]{1,64}");
    }

    @Override
    public List<PrThreads.Thread> parse(@Nullable String out) {
        return parse(out, "", "");
    }

    /**
     * The diff discussions in a read answer. A thread is on the new file's line ({@code new_line}) when it has one,
     * else the old file's; one placed on another head than {@code head} is outdated (GitLab keeps its position on the
     * diff it was written on): it is listed with its original line and not marked on the diff.
     */
    @Override
    public List<PrThreads.Thread> parse(@Nullable String out, String head, String prUrl) {
        List<PrThreads.Thread> threads = new ArrayList<>();
        if (out == null || out.isBlank()) {
            return threads;
        }
        try (JsonParser parser = MAPPER.getFactory().createParser(out)) {
            while (parser.nextToken() != null) {
                JsonNode page = MAPPER.readTree(parser);
                if (page != null && page.isArray()) {
                    for (JsonNode d : page) {
                        PrThreads.Thread t = thread(d, head == null ? "" : head.strip(), prUrl);
                        if (t != null) {
                            threads.add(t);
                        }
                    }
                }
            }
        } catch (Exception cutShort) {
            // keep the threads read before the cut
        }
        return threads;
    }

    private static PrThreads.@Nullable Thread thread(JsonNode d, String head, String prUrl) {
        JsonNode notes = d.path("notes");
        if (!notes.isArray() || notes.isEmpty()) {
            return null;
        }
        JsonNode first = notes.get(0);
        JsonNode pos = first.path("position");
        if (!"DiffNote".equals(first.path("type").asText("")) || !pos.isObject()) {
            return null;
        }
        String id = d.path("id").asText("");
        if (id.isEmpty()) {
            return null;
        }
        int newLine = pos.path("new_line").asInt(0);
        int oldLine = pos.path("old_line").asInt(0);
        boolean left = newLine <= 0;
        int line = left ? oldLine : newLine;
        JsonNode rangeStart = pos.path("line_range").path("start");
        int start = left
                ? rangeStart.path("old_line").asInt(0)
                : rangeStart.path("new_line").asInt(0);
        String path =
                left ? pos.path("old_path").asText("") : pos.path("new_path").asText("");
        if (path.isEmpty()) {
            path = pos.path("new_path").asText(pos.path("old_path").asText(""));
        }
        String placedOn = pos.path("head_sha").asText("");
        boolean outdated = line <= 0 || (!head.isEmpty() && !placedOn.isEmpty() && !placedOn.equalsIgnoreCase(head));
        boolean resolved = true;
        boolean resolvable = false;
        List<PrThreads.Comment> comments = new ArrayList<>();
        for (JsonNode n : notes) {
            if (n.path("system").asBoolean(false)) {
                continue;
            }
            if (n.path("resolvable").asBoolean(false)) {
                resolvable = true;
                resolved &= n.path("resolved").asBoolean(false);
            }
            long noteId = n.path("id").asLong(0);
            String base = prUrl == null ? "" : prUrl.strip();
            comments.add(new PrThreads.Comment(
                    n.path("author").path("username").asText("ghost"),
                    n.path("body").asText(""),
                    n.path("created_at").asText(""),
                    base.isEmpty() || noteId <= 0 ? "" : base + "#note_" + noteId));
        }
        if (comments.isEmpty()) {
            return null;
        }
        return new PrThreads.Thread(
                id,
                path,
                left,
                outdated ? 0 : (start > 0 && start <= line ? start : line),
                outdated ? 0 : line,
                resolvable && resolved,
                outdated,
                comments,
                line);
    }

    /** A reply's or a resolve's answer is the note or the discussion; an error document is a failure. */
    @Override
    public boolean failed(@Nullable String out) {
        return GlabJson.isError(out);
    }

    @Override
    public boolean canCarryDrafts(@Nullable String commitId, @Nullable String prUrl, int number) {
        return commitId != null && !commitId.isBlank() && prUrl != null && GlabTarget.of(prUrl, number) != null;
    }
}
