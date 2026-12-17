package com.editora.github;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.editora.diff.PatchParser;
import com.editora.diff.PatchParser.FilePatch;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Reads what {@code glab} prints — the GitLab REST API's JSON, through {@code glab api} — into the records the GitHub
 * integration already shows: a merge request is a {@link PrListParser.PullRequest} / {@link PrViewParser.PrDetail}
 * (its {@code iid} the number), a pipeline is a {@link RunListParser.WorkflowRun}, a pipeline's job is a
 * {@link ChecksParser.CheckRun}, a project is a {@link RepoViewParser.RepoInfo}, and {@code glab auth status --output
 * json} is a {@link GhAuthStatus.Parsed}. Never throws; bad input reads as nothing. Pure — unit-tested.
 */
public final class GlabJson {

    private GlabJson() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Every root value of {@code json}: {@code glab api --paginate} prints one array per page, back to back. */
    private static List<JsonNode> roots(@Nullable String json) {
        List<JsonNode> out = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return out;
        }
        try (JsonParser parser = MAPPER.getFactory().createParser(json)) {
            while (parser.nextToken() != null) {
                JsonNode root = MAPPER.readTree(parser);
                if (root != null) {
                    out.add(root);
                }
            }
        } catch (Exception cutShort) {
            // a page cut short: keep what was read before it
        }
        return out;
    }

    /** The objects of every array root (one per page), and an object root itself. */
    private static List<JsonNode> items(@Nullable String json) {
        List<JsonNode> out = new ArrayList<>();
        for (JsonNode root : roots(json)) {
            if (root.isArray()) {
                root.forEach(n -> {
                    if (n.isObject()) {
                        out.add(n);
                    }
                });
            } else if (root.isObject()) {
                out.add(root);
            }
        }
        return out;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v != null && v.isValueNode() && !v.isNull() ? v.asText() : "";
    }

    /** A merge request's or an issue's state as GitHub spells it: {@code opened} → {@code OPEN}. */
    static String state(String gitlab) {
        return switch (gitlab == null ? "" : gitlab.toLowerCase(Locale.ROOT)) {
            case "opened" -> "OPEN";
            case "merged" -> "MERGED";
            case "closed", "locked" -> "CLOSED";
            default -> gitlab == null ? "" : gitlab.toUpperCase(Locale.ROOT);
        };
    }

    // --- merge requests --------------------------------------------------------------------------

    /** The merge requests of a {@code GET projects/:id/merge_requests} answer (every page). */
    public static List<PrListParser.PullRequest> mergeRequests(@Nullable String json) {
        List<PrListParser.PullRequest> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            int iid = n.path("iid").asInt(0);
            if (iid <= 0) {
                continue;
            }
            out.add(new PrListParser.PullRequest(
                    iid,
                    text(n, "title"),
                    text(n.path("author"), "username"),
                    text(n, "source_branch"),
                    text(n, "target_branch"),
                    state(text(n, "state")),
                    n.path("draft").asBoolean(false)
                            || n.path("work_in_progress").asBoolean(false),
                    text(n, "updated_at"),
                    text(n, "web_url")));
        }
        return out;
    }

    /**
     * One merge request ({@code GET projects/:id/merge_requests/:iid}); {@code null} when unreadable. Its head commit
     * is {@code diff_refs.head_sha} (what a review is pinned to), else {@code sha}. GitLab does not count added and
     * removed lines for a merge request, so those are 0 (the review tab counts them from the diff).
     */
    public static PrViewParser.@Nullable PrDetail mergeRequest(@Nullable String json) {
        List<JsonNode> all = items(json);
        if (all.isEmpty()) {
            return null;
        }
        JsonNode n = all.get(0);
        int iid = n.path("iid").asInt(0);
        if (iid <= 0) {
            return null;
        }
        return new PrViewParser.PrDetail(
                iid,
                text(n, "title"),
                text(n, "description"),
                text(n.path("author"), "username"),
                text(n, "target_branch"),
                text(n, "source_branch"),
                state(text(n, "state")),
                text(n, "web_url"),
                0,
                0,
                headSha(n),
                n.path("draft").asBoolean(false) || n.path("work_in_progress").asBoolean(false),
                PrFacts.fromGitLab(n));
    }

    /** The {@link PrFacts} of the first merge request of an answer (an object, or a list's first). */
    public static PrFacts mergeRequestFacts(@Nullable String json) {
        List<JsonNode> all = items(json);
        return all.isEmpty() ? PrFacts.NONE : PrFacts.fromGitLab(all.get(0));
    }

    /** The head commit of a merge request's JSON ({@code ""} when it names none). */
    static String headSha(JsonNode mr) {
        String head = text(mr.path("diff_refs"), "head_sha");
        return head.isEmpty() ? text(mr, "sha") : head;
    }

    /** The head commit of a merge request answer; {@code null} when unreadable. */
    public static @Nullable String mergeRequestHead(@Nullable String json) {
        List<JsonNode> all = items(json);
        if (all.isEmpty()) {
            return null;
        }
        String head = headSha(all.get(0));
        return head.isEmpty() ? null : head;
    }

    /** The commits a position on a merge request's diff names: base, start and head. */
    public record DiffRefs(String baseSha, String startSha, String headSha) {
        public boolean complete() {
            return !baseSha.isEmpty() && !startSha.isEmpty() && !headSha.isEmpty();
        }
    }

    /** A merge request's {@code diff_refs}; {@code null} when it has none. */
    public static @Nullable DiffRefs diffRefs(@Nullable String json) {
        List<JsonNode> all = items(json);
        if (all.isEmpty()) {
            return null;
        }
        JsonNode r = all.get(0).path("diff_refs");
        DiffRefs refs = new DiffRefs(text(r, "base_sha"), text(r, "start_sha"), text(r, "head_sha"));
        return refs.complete() ? refs : null;
    }

    /** The id of a merge request's head pipeline ({@code head_pipeline.id}), 0 when it has none. */
    public static long headPipeline(@Nullable String json) {
        List<JsonNode> all = items(json);
        return all.isEmpty() ? 0 : all.get(0).path("head_pipeline").path("id").asLong(0);
    }

    // --- issues ----------------------------------------------------------------------------------

    /**
     * One issue of a {@code GET projects/:id/issues/:iid} answer, its description as the body; {@code null} when the
     * answer holds none.
     */
    public static IssueViewParser.@Nullable IssueDetail issueDetail(@Nullable String json) {
        for (JsonNode n : items(json)) {
            IssueListParser.Issue i = issue(n);
            if (i != null) {
                return new IssueViewParser.IssueDetail(
                        i.number(), i.title(), text(n, "description"), i.authorLogin(), i.state(), i.labels(), i.url());
            }
        }
        return null;
    }

    /** The issues of a {@code GET projects/:id/issues} answer. */
    public static List<IssueListParser.Issue> issues(@Nullable String json) {
        List<IssueListParser.Issue> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            IssueListParser.Issue i = issue(n);
            if (i != null) {
                out.add(i);
            }
        }
        return out;
    }

    /** One issue object as a list row; {@code null} for one with no {@code iid}. */
    private static IssueListParser.@Nullable Issue issue(JsonNode n) {
        int iid = n.path("iid").asInt(0);
        if (iid <= 0) {
            return null;
        }
        List<String> labels = new ArrayList<>();
        for (JsonNode l : n.path("labels")) {
            String name = l.isTextual() ? l.asText() : text(l, "name");
            if (!name.isEmpty()) {
                labels.add(name);
            }
        }
        return new IssueListParser.Issue(
                iid,
                text(n, "title"),
                text(n.path("author"), "username"),
                state(text(n, "state")),
                List.copyOf(labels),
                text(n, "updated_at"),
                text(n, "web_url"));
    }

    // --- pipelines and jobs ----------------------------------------------------------------------

    /**
     * A pipeline's (or a job's) GitLab status as the {@code status}/{@code conclusion} pair
     * {@link RunListParser.RunState#of} reads: {@code running} is in progress; {@code created}, {@code pending},
     * {@code preparing}, {@code waiting_for_resource}, {@code scheduled} and {@code waiting_for_callback} are queued;
     * {@code manual} waits for someone to start it on GitLab (like a run awaiting approval); the rest are finished.
     */
    static String[] statusPair(String gitlab) {
        return switch (gitlab == null ? "" : gitlab.toLowerCase(Locale.ROOT)) {
            case "running", "canceling" -> new String[] {"in_progress", ""};
            case "created", "pending", "preparing", "waiting_for_resource", "scheduled", "waiting_for_callback" ->
                new String[] {"queued", ""};
            case "success" -> new String[] {"completed", "success"};
            case "failed" -> new String[] {"completed", "failure"};
            case "canceled" -> new String[] {"completed", "cancelled"};
            case "skipped" -> new String[] {"completed", "skipped"};
            case "manual" -> new String[] {"completed", "action_required"};
            default -> new String[] {"completed", ""};
        };
    }

    /**
     * The pipelines of a {@code GET projects/:id/pipelines} answer. A pipeline is shown as a run: its name (or
     * "#iid" when it has none) is the workflow, its branch or tag the title, what started it ({@code source}) the
     * event.
     */
    public static List<RunListParser.WorkflowRun> pipelines(@Nullable String json) {
        List<RunListParser.WorkflowRun> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            if (id <= 0) {
                continue;
            }
            String[] pair = statusPair(text(n, "status"));
            String name = text(n, "name");
            int iid = n.path("iid").asInt(0);
            String ref = text(n, "ref");
            out.add(new RunListParser.WorkflowRun(
                    id,
                    ref,
                    !name.isEmpty() ? name : iid > 0 ? "#" + iid : "#" + id,
                    ref,
                    pair[0],
                    pair[1],
                    text(n, "source"),
                    text(n, "created_at"),
                    text(n, "web_url")));
        }
        return out;
    }

    /** A job's GitLab status as the checks roll-up's bucket ({@code pass}, {@code fail}, {@code pending}, …). */
    static String bucket(String status, boolean allowFailure) {
        return switch (status == null ? "" : status.toLowerCase(Locale.ROOT)) {
            case "success" -> "pass";
            // A job allowed to fail does not fail its pipeline: shown, but not as a failure.
            case "failed" -> allowFailure ? "skipping" : "fail";
            case "canceled", "canceling" -> "cancel";
            case "skipped", "manual" -> "skipping";
            case "running", "created", "pending", "preparing", "waiting_for_resource", "scheduled" -> "pending";
            default -> "";
        };
    }

    /** The jobs of a {@code GET projects/:id/pipelines/:pid/jobs} answer, as check runs: name, stage, state, page. */
    public static List<ChecksParser.CheckRun> jobs(@Nullable String json) {
        List<ChecksParser.CheckRun> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            String name = text(n, "name");
            if (name.isEmpty()) {
                continue;
            }
            out.add(new ChecksParser.CheckRun(
                    name,
                    text(n, "stage"),
                    bucket(text(n, "status"), n.path("allow_failure").asBoolean(false)),
                    text(n, "web_url")));
        }
        return out;
    }

    /** A failed job: its id, name and stage. */
    public record Job(long id, String name, String stage) {}

    /** The jobs of a jobs answer that failed (not those allowed to), in the order listed. */
    public static List<Job> failedJobs(@Nullable String json) {
        List<Job> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            if (id > 0
                    && "failed".equalsIgnoreCase(text(n, "status"))
                    && !n.path("allow_failure").asBoolean(false)) {
                out.add(new Job(id, text(n, "name"), text(n, "stage")));
            }
        }
        return out;
    }

    /**
     * The jobs of a {@code GET projects/:id/pipelines/:pid/jobs} answer (every page) as a run's jobs: the job's id (for
     * its log), its name with its stage, its state ({@link #statusPair}), when it started and finished, and its page.
     */
    public static List<RunJobsParser.Job> runJobs(@Nullable String json) {
        List<RunJobsParser.Job> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            if (id <= 0) {
                continue;
            }
            String[] pair = statusPair(text(n, "status"));
            String name = text(n, "name");
            String stage = text(n, "stage");
            out.add(new RunJobsParser.Job(
                    id,
                    stage.isEmpty() ? name : name + " (" + stage + ")",
                    pair[0],
                    pair[1],
                    text(n, "started_at"),
                    text(n, "finished_at"),
                    text(n, "web_url")));
        }
        return out;
    }

    /**
     * The artifacts of a pipeline's jobs answer: one per job that kept an archive ({@code artifacts_file}, or an
     * {@code archive} entry of {@code artifacts}), named by the job, its id the job's (the archive is downloaded by
     * job), its size the archive's. Expired when {@code artifacts_expire_at} is before {@code now}: GitLab has deleted
     * the files. A job's other artifacts (its log, its metadata, its reports) are not archives to download.
     */
    public static List<RunJobsParser.Artifact> pipelineArtifacts(@Nullable String json, java.time.Instant now) {
        List<RunJobsParser.Artifact> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            String name = text(n, "name");
            if (id <= 0 || name.isBlank()) {
                continue;
            }
            long size = -1;
            JsonNode file = n.get("artifacts_file");
            if (file != null && file.isObject()) {
                size = file.path("size").asLong(0);
            } else {
                for (JsonNode a : n.path("artifacts")) {
                    if ("archive".equals(text(a, "file_type"))) {
                        size = a.path("size").asLong(0);
                    }
                }
            }
            if (size < 0) {
                continue; // no archive
            }
            out.add(new RunJobsParser.Artifact(id, name, size, expired(text(n, "artifacts_expire_at"), now)));
        }
        return out;
    }

    /** Whether ISO-8601 time {@code at} is before {@code now}; a blank or unreadable one never expires. */
    private static boolean expired(String at, java.time.Instant now) {
        try {
            return !at.isBlank()
                    && java.time.OffsetDateTime.parse(at).toInstant().isBefore(now);
        } catch (java.time.format.DateTimeParseException e) {
            return false;
        }
    }

    /** The {@code ref} a pipeline ran on ({@code ""} when unreadable). */
    public static String pipelineRef(@Nullable String json) {
        List<JsonNode> all = items(json);
        return all.isEmpty() ? "" : text(all.get(0), "ref");
    }

    // --- To-Dos ----------------------------------------------------------------------------------

    /**
     * The To-Dos of a {@code GET todos} answer (every page), as the Notifications segment's rows: the To-Do's id (for
     * {@code todos/:id/mark_as_done}), pending as unread, its target's title (or the To-Do's text), the target's kind
     * ({@link #todoType}), why it was made ({@code action_name}), when it last changed, the target's page
     * ({@code target_url}) and, for a merge request or an issue, its {@code iid}.
     */
    public static List<NotificationListParser.Notification> todos(@Nullable String json) {
        List<NotificationListParser.Notification> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            if (id <= 0) {
                continue;
            }
            JsonNode target = n.path("target");
            String title = text(target, "title");
            if (title.isBlank()) {
                title = text(n, "body");
            }
            String type = todoType(text(n, "target_type"));
            int iid = "MergeRequest".equals(type) || "Issue".equals(type)
                    ? target.path("iid").asInt(0)
                    : 0;
            String updated = text(n, "updated_at");
            out.add(new NotificationListParser.Notification(
                    String.valueOf(id),
                    "pending".equals(text(n, "state")),
                    title,
                    type,
                    "",
                    text(n, "action_name"),
                    updated.isEmpty() ? text(n, "created_at") : updated,
                    "",
                    text(n, "target_url"),
                    iid));
        }
        return out;
    }

    /**
     * A To-Do's {@code target_type} as one word a catalog key can be made from: GitLab's namespaced names lose their
     * namespace ({@code DesignManagement::Design} → {@code Design}, {@code WikiPage::Meta} → {@code WikiPage}); the
     * others are as GitLab writes them ({@code MergeRequest}, {@code Issue}, {@code Commit}, {@code Epic}, …).
     */
    static String todoType(String targetType) {
        return switch (targetType) {
            case "WikiPage::Meta" -> "WikiPage";
            case "Ai::DuoWorkflows::Workflow" -> "DuoWorkflow";
            default -> {
                int at = targetType.lastIndexOf("::");
                yield at >= 0 ? targetType.substring(at + 2) : targetType;
            }
        };
    }

    /** When To-Do JSON item {@code n} was made, as an instant; {@code null} when unreadable. */
    static java.time.@Nullable Instant todoCreated(JsonNode n) {
        try {
            return java.time.OffsetDateTime.parse(text(n, "created_at")).toInstant();
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /**
     * The ids of the pending To-Dos of a {@code GET todos} answer made at or before {@code until}: what Mark All marks
     * done, so a To-Do that arrives while it runs is left for the next look. One whose time cannot be read is
     * included.
     */
    public static List<String> pendingTodoIds(@Nullable String json, java.time.Instant until) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : items(json)) {
            long id = n.path("id").asLong(0);
            if (id <= 0 || !"pending".equals(text(n, "state"))) {
                continue;
            }
            java.time.Instant made = todoCreated(n);
            if (made == null || !made.isAfter(until)) {
                out.add(String.valueOf(id));
            }
        }
        return out;
    }

    // --- projects --------------------------------------------------------------------------------

    /** A project ({@code GET projects/:id}): its path, default branch and page; {@code null} when unreadable. */
    public static RepoViewParser.@Nullable RepoInfo project(@Nullable String json) {
        List<JsonNode> all = items(json);
        if (all.isEmpty()) {
            return null;
        }
        JsonNode n = all.get(0);
        String path = text(n, "path_with_namespace");
        if (path.isEmpty()) {
            return null;
        }
        return new RepoViewParser.RepoInfo(path, text(n, "default_branch"), text(n, "web_url"));
    }

    // --- diffs -----------------------------------------------------------------------------------

    /**
     * The files of a merge request ({@code GET projects/:id/merge_requests/:iid/diffs}, every page; or the older
     * {@code …/changes}, whose {@code changes} array has the same entries). Each entry's {@code diff} holds only its
     * hunks, so a header is put in front of it for {@link PatchParser}. A file GitLab sends no hunks for (too large,
     * collapsed, binary) is listed without lines and counted in {@code withoutPatch}.
     */
    public static PrFilesParser.Result diffs(@Nullable String json) {
        List<FilePatch> out = new ArrayList<>();
        int withoutPatch = 0;
        for (JsonNode root : roots(json)) {
            JsonNode list = root.isObject() && root.has("changes") ? root.get("changes") : root;
            if (!list.isArray()) {
                continue;
            }
            for (JsonNode n : list) {
                String newName = text(n, "new_path");
                String oldName = text(n, "old_path");
                if (newName.isEmpty() && oldName.isEmpty()) {
                    continue;
                }
                String oldPath = n.path("new_file").asBoolean(false) ? "/dev/null" : oldName;
                String newPath = n.path("deleted_file").asBoolean(false) ? "/dev/null" : newName;
                String diff = text(n, "diff");
                List<FilePatch> parsed = diff.isBlank() ? List.of() : PatchParser.parse("--- a/x\n+++ b/x\n" + diff);
                if (parsed.isEmpty()) {
                    if (n.path("too_large").asBoolean(false)
                            || n.path("collapsed").asBoolean(false)) {
                        withoutPatch++;
                    }
                    out.add(new FilePatch(oldPath, newPath, List.of(), List.of(), 0, 0, true, true));
                    continue;
                }
                FilePatch p = parsed.get(0);
                out.add(new FilePatch(
                        oldPath,
                        newPath,
                        p.oldLines(),
                        p.newLines(),
                        p.additions(),
                        p.deletions(),
                        p.oldFinalNewline(),
                        p.newFinalNewline(),
                        p.oldLineNumbers(),
                        p.newLineNumbers()));
            }
        }
        return new PrFilesParser.Result(List.copyOf(out), withoutPatch);
    }

    /** One file's entry of a merge request's diffs: its two paths and its hunks as GitLab sent them. */
    public record RawDiff(String oldPath, String newPath, String diff) {}

    /** A merge request's diffs by path: each file under its new path and, when renamed, its old one too. */
    public static Map<String, RawDiff> rawDiffs(@Nullable String json) {
        Map<String, RawDiff> out = new LinkedHashMap<>();
        for (JsonNode root : roots(json)) {
            JsonNode list = root.isObject() && root.has("changes") ? root.get("changes") : root;
            if (!list.isArray()) {
                continue;
            }
            for (JsonNode n : list) {
                RawDiff d = new RawDiff(text(n, "old_path"), text(n, "new_path"), text(n, "diff"));
                if (!d.newPath().isEmpty()) {
                    out.putIfAbsent(d.newPath(), d);
                }
                if (!d.oldPath().isEmpty()) {
                    out.putIfAbsent(d.oldPath(), d);
                }
            }
        }
        return out;
    }

    // --- sign-in ---------------------------------------------------------------------------------

    /**
     * Reads {@code glab auth status --all --output json}: one entry per GitLab instance glab knows, {@code state}
     * {@code success} (with the {@code user}) or {@code error} (with glab's reason). An error is a rejected token when
     * the instance answered 401, signed out when glab holds no token for it ({@code token_source} {@code none}), and
     * unverified otherwise (the instance could not be reached). Overall: signed in when one instance accepted its
     * token, else unverified when one could not be reached, else rejected when one refused, else signed out.
     * {@code null} when {@code json} is not that document (an older glab).
     */
    public static GhAuthStatus.@Nullable Parsed authStatus(@Nullable String json) {
        List<JsonNode> all = roots(json);
        if (all.isEmpty() || !all.get(0).isObject() || !all.get(0).has("hosts")) {
            return null;
        }
        List<String> hosts = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        Map<String, String> accounts = new LinkedHashMap<>();
        boolean signedIn = false;
        boolean unverified = false;
        String detail = "";
        for (JsonNode h : all.get(0).path("hosts")) {
            String host = text(h, "host").strip().toLowerCase(Locale.ROOT);
            if (host.isEmpty()) {
                continue;
            }
            String state = text(h, "state");
            String error = text(h, "error");
            String source = text(h, "token_source");
            if ("success".equalsIgnoreCase(state)) {
                signedIn = true;
                hosts.add(host);
                String user = text(h, "user");
                if (!user.isEmpty()) {
                    accounts.put(host, user);
                }
                continue;
            }
            if (detail.isEmpty()) {
                detail = error;
            }
            if ("none".equalsIgnoreCase(source)) {
                continue; // no token for this instance: not an account
            }
            if (error.contains("401")) {
                rejected.add(host);
            } else {
                unverified = true;
                hosts.add(host);
            }
        }
        GhAuthStatus.State overall = signedIn
                ? GhAuthStatus.State.SIGNED_IN
                : unverified
                        ? GhAuthStatus.State.UNVERIFIED
                        : !rejected.isEmpty() ? GhAuthStatus.State.REJECTED : GhAuthStatus.State.SIGNED_OUT;
        return new GhAuthStatus.Parsed(overall, List.copyOf(hosts), detail, accounts, List.copyOf(rejected));
    }

    /** Whether a REST answer is an error document ({@code {"message": …}} or {@code {"error": …}}) and not data. */
    public static boolean isError(@Nullable String json) {
        List<JsonNode> all = roots(json);
        if (all.isEmpty()) {
            return true;
        }
        JsonNode n = all.get(0);
        return n.isObject() && !n.has("id") && (n.has("error") || n.has("message"));
    }
}
