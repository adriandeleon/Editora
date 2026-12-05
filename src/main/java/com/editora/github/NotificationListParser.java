package com.editora.github;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A repository's GitHub notifications ({@code gh api repos/{owner}/{repo}/notifications}), read with the same tolerant,
 * throw-free {@code readTree} as {@link RunListParser}: bad input is an empty list. Also the REST endpoint asked for
 * a page, the web address a notification's API address stands for, and whether a refusal means the token lacks the
 * scope. Pure — unit-tested.
 */
public final class NotificationListParser {

    private NotificationListParser() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** How many notifications one page holds: GitHub's largest {@code per_page} for this endpoint. */
    public static final int PAGE_SIZE = 50;

    /** {@code …/pulls/123}, {@code …/issues/123}: the kind and number a subject's API address names. */
    private static final Pattern NUMBERED = Pattern.compile("/(pulls|issues)/(\\d{1,9})/?$");

    /** The part of an API address after {@code repos/<owner>/<repo>/}, and the host part before {@code repos/}. */
    private static final Pattern API_REPO = Pattern.compile("^(https?://[^/]+)(/api/v3)?/repos/([^/]+/[^/]+)(/.*)?$");

    /**
     * One notification thread.
     *
     * @param id the thread's id, for {@code PATCH notifications/threads/<id>}
     * @param type the subject's type as GitHub writes it ({@code PullRequest}, {@code Issue}, {@code CheckSuite}, …)
     * @param apiUrl the subject's API address, {@code ""} when GitHub gives none (a check suite, a discussion)
     * @param reason why it was sent, as GitHub writes it ({@code review_requested}, {@code mention}, …)
     * @param updatedAt when it last changed (ISO-8601)
     * @param repoUrl the repository's web address, {@code ""} when not given
     * @param webUrl the page it is about when the forge says so outright (a GitLab To-Do's {@code target_url});
     *     {@code ""} for a GitHub notification, whose page is worked out from its API address
     * @param iid the merge request's or issue's number when the forge gives it outright (a GitLab To-Do's target);
     *     0 for a GitHub notification, whose number is in its API address
     */
    public record Notification(
            String id,
            boolean unread,
            String title,
            String type,
            String apiUrl,
            String reason,
            String updatedAt,
            String repoUrl,
            String webUrl,
            int iid) {

        /** A GitHub notification: its page and number are read from its API address. */
        public Notification(
                String id,
                boolean unread,
                String title,
                String type,
                String apiUrl,
                String reason,
                String updatedAt,
                String repoUrl) {
            this(id, unread, title, type, apiUrl, reason, updatedAt, repoUrl, "", 0);
        }

        /** Whether the subject is a pull request (a GitLab merge request). */
        public boolean isPullRequest() {
            return "PullRequest".equals(type) || "MergeRequest".equals(type);
        }

        /** Whether the subject is an issue. */
        public boolean isIssue() {
            return "Issue".equals(type);
        }

        /** The pull request's or issue's number ({@link #iid}, else what its API address names), or 0 when none. */
        public int number() {
            if (iid > 0) {
                return iid;
            }
            Matcher m = NUMBERED.matcher(apiUrl);
            return m.find() ? Integer.parseInt(m.group(2)) : 0;
        }

        /** The page the notification is about, in the browser ({@link #htmlUrl(Notification)}). */
        public String htmlUrl() {
            return webUrl.isBlank() ? NotificationListParser.htmlUrl(this) : webUrl;
        }

        /** The same thread, read (a GitLab To-Do: done). */
        public Notification read() {
            return new Notification(id, false, title, type, apiUrl, reason, updatedAt, repoUrl, webUrl, iid);
        }
    }

    /**
     * The REST endpoint of page {@code page} of this repository's notifications: the unread ones, or all of them.
     * {@code gh} fills in {@code {owner}/{repo}} from the working directory's repository. Pure.
     */
    public static String endpoint(boolean all, int page) {
        String e = "repos/{owner}/{repo}/notifications?per_page=" + PAGE_SIZE;
        if (all) {
            e += "&all=true";
        }
        return page > 1 ? e + "&page=" + page : e;
    }

    /** The notifications of one page of the REST answer, in the order GitHub lists them (newest first). */
    public static List<Notification> parse(@Nullable String json) {
        List<Notification> out = new ArrayList<>();
        try {
            JsonNode root = json == null || json.isBlank() ? null : MAPPER.readTree(json);
            if (root == null || !root.isArray()) {
                return out;
            }
            for (JsonNode n : root) {
                String id = idOf(n.get("id"));
                if (id.isEmpty()) {
                    continue;
                }
                JsonNode subject = n.path("subject");
                out.add(new Notification(
                        id,
                        n.path("unread").asBoolean(false),
                        text(subject, "title"),
                        text(subject, "type"),
                        text(subject, "url"),
                        text(n, "reason"),
                        text(n, "updated_at"),
                        text(n.path("repository"), "html_url")));
            }
        } catch (Exception e) {
            return List.of();
        }
        return out;
    }

    /**
     * The page a notification is about: a pull request's or an issue's own page, a commit's, a discussion's; a
     * release's list (its API address names the release by id, not by tag); and for a check suite or a workflow run,
     * which have no address, the repository's Actions page. Built on the repository's web address, so a GitHub
     * Enterprise server's notifications open there; {@code ""} when nothing is known. Pure.
     */
    public static String htmlUrl(Notification n) {
        String repo = n.repoUrl().isBlank() ? repoUrlOf(n.apiUrl()) : stripSlash(n.repoUrl());
        if (repo.isEmpty()) {
            return "";
        }
        Matcher m = API_REPO.matcher(n.apiUrl());
        String tail = m.matches() && m.group(4) != null ? m.group(4) : "";
        String[] parts = tail.split("/");
        // parts[0] is "" (the tail starts with "/"), parts[1] the collection, parts[2] the item.
        String collection = parts.length > 1 ? parts[1] : "";
        String item = parts.length > 2 ? parts[2] : "";
        switch (collection) {
            case "pulls" -> {
                return item.isEmpty() ? repo + "/pulls" : repo + "/pull/" + item;
            }
            case "issues" -> {
                return item.isEmpty() ? repo + "/issues" : repo + "/issues/" + item;
            }
            case "commits" -> {
                return item.isEmpty() ? repo + "/commits" : repo + "/commit/" + item;
            }
            case "discussions" -> {
                return item.isEmpty() ? repo + "/discussions" : repo + "/discussions/" + item;
            }
            case "releases" -> {
                return repo + "/releases";
            }
            default -> {
                // no address, or one of a kind without its own page here: by the subject's type
            }
        }
        return switch (n.type()) {
            case "CheckSuite", "WorkflowRun" -> repo + "/actions";
            case "Release" -> repo + "/releases";
            case "Discussion" -> repo + "/discussions";
            case "RepositoryVulnerabilityAlert", "RepositoryDependabotAlertsThread" -> repo + "/security";
            default -> repo;
        };
    }

    /**
     * Whether {@code gh}'s refusal says the token may not read notifications: GitHub answers 403 (a token without
     * the {@code notifications} or {@code repo} scope, or a fine-grained token, which cannot have it) or 404, and
     * {@code gh} itself names a missing scope. A single sign-on refusal is not this: another scope would not help.
     * Pure.
     */
    public static boolean scopeMissing(@Nullable String error) {
        String e = error == null ? "" : error.toLowerCase(Locale.ROOT);
        if (GitHubService.ssoRefused(e)) {
            return false;
        }
        return e.contains("http 403")
                || e.contains("http 404")
                || e.contains("\"notifications\" scope")
                || e.contains("resource not accessible");
    }

    /** {@code https://github.com/o/r} from an API address of that repository; {@code ""} when it is none. */
    static String repoUrlOf(String apiUrl) {
        Matcher m = API_REPO.matcher(apiUrl == null ? "" : apiUrl);
        if (!m.matches()) {
            return "";
        }
        String host = m.group(1);
        if (m.group(2) == null) {
            host = host.replaceFirst("://api\\.", "://"); // api.github.com → github.com
        }
        return host + "/" + m.group(3);
    }

    /** A thread id as text, whether GitHub writes it as a string or a number; {@code ""} when it is not one. */
    private static String idOf(@Nullable JsonNode v) {
        if (v == null) {
            return "";
        }
        String s = v.isTextual() ? v.asText() : v.isIntegralNumber() ? v.asText() : "";
        return s.matches("\\d{1,20}") ? s : "";
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isTextual() ? v.asText() : "";
    }
}
