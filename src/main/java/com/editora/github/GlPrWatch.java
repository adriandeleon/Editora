package com.editora.github;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.editora.process.ProcessRunner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

import static com.editora.github.GitHubService.LOOKUP;

/**
 * GitLab's Auto-fix poll through {@code glab api}: the merge request, then its latest notes, then the head pipeline's
 * jobs while it runs or has failed (a finished pipeline is one check, so a quiet merge request costs two calls). The
 * signed-in username and each note author's access level are read once and kept in the watch's {@link PrWatchMemo}.
 * The parsing is pure; {@link #poll} makes the calls.
 */
final class GlPrWatch {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** How many notes one poll reads, newest first. */
    static final int NOTES = 50;

    /** How many unknown authors one poll looks up; the rest wait for the next poll. */
    static final int LOOKUPS_PER_POLL = 10;

    /** GitLab's Developer role: the first that can push (D2). */
    static final int DEVELOPER = 30;

    /** A project or group access token's user: an app, not a person. */
    private static final Pattern BOT = Pattern.compile("(project|group)_\\d+_bot(_[0-9a-f]+)?");

    private GlPrWatch() {}

    private static String mr(int number) {
        return "projects/:fullpath/merge_requests/" + number;
    }

    /** One poll of merge request {@code number}. */
    static PrWatchAnswer poll(ForgeCli.Calls c, int number, PrWatchMemo memo) {
        ProcessRunner.Result view = c.silent(LOOKUP, "api", mr(number));
        if (!view.ok()) {
            return PrWatchAnswer.failed(view.message());
        }
        JsonNode m = tree(view.out());
        if (m == null || m.path("iid").asInt(0) <= 0) {
            return PrWatchAnswer.failed("glab: no merge request in the answer");
        }
        if (memo.viewer() == null) {
            ProcessRunner.Result user = c.silent(LOOKUP, "api", "user");
            JsonNode u = user.ok() ? tree(user.out()) : null;
            if (u == null) {
                return PrWatchAnswer.failed(user.message());
            }
            memo.viewer(text(u, "username"));
        }
        ProcessRunner.Result notes =
                c.silent(LOOKUP, "api", mr(number) + "/notes?sort=desc&order_by=updated_at&per_page=" + NOTES);
        if (!notes.ok()) {
            return PrWatchAnswer.failed(notes.message());
        }
        List<PrWatchAnswer.Check> checks = pipelineChecks(m);
        JsonNode pipeline = m.path("head_pipeline");
        if (readJobs(m)) {
            ProcessRunner.Result jobs = c.silent(
                    LOOKUP,
                    "api",
                    "projects/:fullpath/pipelines/" + pipeline.path("id").asLong() + "/jobs?per_page=100");
            if (!jobs.ok()) {
                return PrWatchAnswer.failed(jobs.message());
            }
            checks = jobs(jobs.out());
        }
        lookUpAuthors(c, notes.out(), memo);
        return PrWatchAnswer.ok(
                pr(m, checks, notes(notes.out(), memo, text(m, "web_url")), String.valueOf(memo.viewer())));
    }

    /** Asks the access level of up to {@link #LOOKUPS_PER_POLL} note authors not known yet. */
    private static void lookUpAuthors(ForgeCli.Calls c, String notesJson, PrWatchMemo memo) {
        Map<Long, String> unknown = new LinkedHashMap<>();
        for (JsonNode n : items(notesJson)) {
            long id = n.path("author").path("id").asLong(0);
            String login = text(n.path("author"), "username");
            if (id > 0
                    && !n.path("system").asBoolean(false)
                    && memo.access(id) == null
                    && !login.equalsIgnoreCase(String.valueOf(memo.viewer()))) {
                unknown.putIfAbsent(id, login);
            }
        }
        int asked = 0;
        for (long id : unknown.keySet()) {
            if (asked++ >= LOOKUPS_PER_POLL || c.cancelled()) {
                return;
            }
            ProcessRunner.Result r = c.silent(LOOKUP, "api", "projects/:fullpath/members/all/" + id);
            memo.access(id, memberAccess(r));
        }
    }

    /** A member lookup's answer as access: Developer or above writes; a 404 is no member; another failure unknown. */
    static PrWatchAnswer.Access memberAccess(ProcessRunner.Result r) {
        if (!r.ok()) {
            return r.message().contains("404") ? PrWatchAnswer.Access.NONE : PrWatchAnswer.Access.UNKNOWN;
        }
        JsonNode n = tree(r.out());
        if (n == null) {
            return PrWatchAnswer.Access.UNKNOWN;
        }
        return n.path("access_level").asInt(0) >= DEVELOPER ? PrWatchAnswer.Access.WRITE : PrWatchAnswer.Access.NONE;
    }

    /**
     * Whether the head pipeline's jobs are read: it is running or has failed. Its commit is not compared with the
     * head's: a merged-results pipeline runs on a merge commit of the head and the target, not on the head.
     */
    static boolean readJobs(JsonNode m) {
        JsonNode p = m.path("head_pipeline");
        if (!p.isObject() || p.path("id").asLong(0) <= 0) {
            return false;
        }
        String status = text(p, "status").toLowerCase(Locale.ROOT);
        return status.equals("running") || status.equals("failed");
    }

    /** The head pipeline as one check when its jobs are not read; none when the merge request has no pipeline. */
    static List<PrWatchAnswer.Check> pipelineChecks(JsonNode m) {
        JsonNode p = m.path("head_pipeline");
        if (!p.isObject() || p.path("id").asLong(0) <= 0) {
            return List.of();
        }
        String[] pair = GlabJson.statusPair(text(p, "status"));
        PrWatchAnswer.CheckState state = "completed".equals(pair[0])
                ? bucketState(GlabJson.bucket(text(p, "status"), false))
                : PrWatchAnswer.CheckState.PENDING;
        return List.of(new PrWatchAnswer.Check("pipeline", "", state, text(p, "web_url")));
    }

    /** A jobs answer as checks. */
    static List<PrWatchAnswer.Check> jobs(@Nullable String json) {
        List<PrWatchAnswer.Check> out = new ArrayList<>();
        for (ChecksParser.CheckRun r : GlabJson.jobs(json)) {
            out.add(new PrWatchAnswer.Check(r.name(), r.workflow(), bucketState(r.bucket()), r.link()));
        }
        return out;
    }

    static PrWatchAnswer.CheckState bucketState(String bucket) {
        return switch (bucket) {
            case "pass" -> PrWatchAnswer.CheckState.PASS;
            case "fail" -> PrWatchAnswer.CheckState.FAIL;
            case "pending" -> PrWatchAnswer.CheckState.PENDING;
            case "cancel" -> PrWatchAnswer.CheckState.CANCELLED;
            case "skipping" -> PrWatchAnswer.CheckState.SKIPPED;
            default -> PrWatchAnswer.CheckState.NEUTRAL;
        };
    }

    /** The merge request's state, heads and mergeability, with its checks and comments. */
    static PrWatchAnswer.Pr pr(
            JsonNode m, List<PrWatchAnswer.Check> checks, List<PrWatchAnswer.Comment> comments, String viewer) {
        return new PrWatchAnswer.Pr(
                Forge.GITLAB,
                m.path("iid").asInt(0),
                text(m, "web_url"),
                text(m, "title"),
                text(m.path("author"), "username"),
                0,
                0,
                GhPrWatch.state(GlabJson.state(text(m, "state"))),
                m.path("draft").asBoolean(m.path("work_in_progress").asBoolean(false)),
                text(m, "source_branch"),
                text(m, "target_branch"),
                text(m, "sha"),
                text(m.path("diff_refs"), "base_sha"),
                false,
                mergeable(m),
                m.path("merge_when_pipeline_succeeds").asBoolean(false),
                checks,
                comments,
                viewer,
                GhPrWatch.utc(text(m, "updated_at")),
                text(m, "description"),
                PrFacts.fromGitLab(m));
    }

    /**
     * GitLab's mergeability: {@code has_conflicts} or a {@code conflict} status conflicts; a status still being
     * worked out ({@code unchecked}, {@code checking}, {@code preparing}, …) is unknown; anything else merges.
     */
    static PrWatchAnswer.Mergeable mergeable(JsonNode m) {
        if (m.path("has_conflicts").asBoolean(false)) {
            return PrWatchAnswer.Mergeable.CONFLICTING;
        }
        String detailed = text(m, "detailed_merge_status").toLowerCase(Locale.ROOT);
        String plain = text(m, "merge_status").toLowerCase(Locale.ROOT);
        if (detailed.equals("conflict") || plain.equals("cannot_be_merged")) {
            return PrWatchAnswer.Mergeable.CONFLICTING;
        }
        return switch (detailed.isEmpty() ? plain : detailed) {
            case "unchecked", "checking", "preparing", "approvals_syncing", "cannot_be_merged_recheck" ->
                PrWatchAnswer.Mergeable.UNKNOWN;
            default -> PrWatchAnswer.Mergeable.MERGEABLE;
        };
    }

    /**
     * The notes as comments: system notes left out, each author's access from {@code memo}, each linked as
     * {@code mrUrl#note_<id>}.
     */
    static List<PrWatchAnswer.Comment> notes(@Nullable String json, PrWatchMemo memo, String mrUrl) {
        List<PrWatchAnswer.Comment> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            if (n.path("system").asBoolean(false) || n.path("id").asLong(0) <= 0) {
                continue;
            }
            JsonNode author = n.path("author");
            String login = text(author, "username");
            PrWatchAnswer.Access access = memo.access(author.path("id").asLong(0));
            JsonNode pos = n.path("position");
            boolean diff = "DiffNote".equals(text(n, "type")) && pos.isObject();
            int line = pos.path("new_line").asInt(0);
            if (line <= 0) {
                line = pos.path("old_line").asInt(0);
            }
            String path = text(pos, "new_path");
            out.add(new PrWatchAnswer.Comment(
                    "n" + n.path("id").asLong(),
                    diff ? "n" + n.path("id").asLong() : "",
                    login,
                    access == null ? PrWatchAnswer.Access.UNKNOWN : access,
                    author.path("bot").asBoolean(false) || BOT.matcher(login).matches(),
                    diff ? PrWatchAnswer.Kind.THREAD : PrWatchAnswer.Kind.CONVERSATION,
                    PrWatchAnswer.cut(text(n, "body")),
                    GhPrWatch.utc(text(n, "created_at")),
                    mrUrl.isEmpty() ? "" : mrUrl + "#note_" + n.path("id").asLong(),
                    diff ? (path.isEmpty() ? text(pos, "old_path") : path) : "",
                    diff ? line : 0,
                    n.path("resolvable").asBoolean(false) && n.path("resolved").asBoolean(false),
                    false,
                    "",
                    ""));
        }
        return out;
    }

    private static List<JsonNode> items(@Nullable String json) {
        List<JsonNode> out = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return out;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root != null && root.isArray()) {
                root.forEach(n -> {
                    if (n.isObject()) {
                        out.add(n);
                    }
                });
            }
        } catch (IOException e) {
            return List.of();
        }
        return out;
    }

    static @Nullable JsonNode tree(@Nullable String json) {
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
