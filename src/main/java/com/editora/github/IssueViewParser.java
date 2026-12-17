package com.editora.github;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Parses one issue as {@code gh issue view <n> --json number,title,body,author,state,labels,url} gives it into a
 * neutral {@link IssueDetail} (labels flattened to their names); GitLab's {@code GET projects/:id/issues/:iid} is read
 * into the same record by {@link GlabJson#issueDetail}. What the ADE's Start from an issue attaches to a new session's
 * first prompt (round-2 idea 10, docs/ade-sessions.md, "Start from an issue"). Tolerant and throw-free, as
 * {@link IssueListParser}. Pure — unit-tested.
 */
public final class IssueViewParser {

    private IssueViewParser() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** The {@code --json} fields {@code gh issue view} is asked for. */
    public static final String FIELDS = "number,title,body,author,state,labels,url";

    /**
     * One issue, its text included: {@code body} is the description as its authors wrote it (Markdown), {@code ""} for
     * none; {@code state} as GitHub spells it ({@code OPEN}, {@code CLOSED}).
     */
    public record IssueDetail(
            int number, String title, String body, String authorLogin, String state, List<String> labels, String url) {

        public IssueDetail {
            title = title == null ? "" : title;
            body = body == null ? "" : body;
            authorLogin = authorLogin == null ? "" : authorLogin;
            state = state == null ? "" : state;
            labels = labels == null ? List.of() : List.copyOf(labels);
            url = url == null ? "" : url;
        }

        /** What a list row already knew of an issue, with no body: the fallback when the issue itself cannot be read. */
        public static IssueDetail of(IssueListParser.Issue row) {
            return new IssueDetail(
                    row.number(), row.title(), "", row.authorLogin(), row.state(), row.labels(), row.url());
        }
    }

    /** Parses the {@code gh issue view --json …} object; {@code null} on bad input or an issue with no number. */
    public static @Nullable IssueDetail parse(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode n = MAPPER.readTree(json);
            if (n == null || !n.isObject() || n.path("number").asInt(0) <= 0) {
                return null;
            }
            List<String> labels = new ArrayList<>();
            for (JsonNode l : n.path("labels")) {
                String name = text(l, "name");
                if (!name.isEmpty()) {
                    labels.add(name);
                }
            }
            return new IssueDetail(
                    n.path("number").asInt(0),
                    text(n, "title"),
                    text(n, "body"),
                    text(n.path("author"), "login"),
                    text(n, "state"),
                    labels,
                    text(n, "url"));
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v != null && v.isTextual() ? v.asText() : "";
    }
}
