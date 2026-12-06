package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/**
 * The Editora Agent's tools that answer in the editor rather than in the chat: review comments on lines (the user
 * resolves them like any other), an edit proposed as a diff the user accepts or rejects, and a tour of the places an
 * answer is about, played on the Project Map. None changes a file by itself, so Plan mode keeps them. Milestone 7 of
 * {@code docs/agent-harness-plan.md}.
 */
final class AnswerTools {

    private AnswerTools() {}

    /** The name the agent's comments and proposals carry. */
    static final String AGENT = "Editora Agent";

    static List<Tool> all() {
        return List.of(
                addReviewComment(),
                listReviewComments(),
                replyReviewComment(),
                resolveReviewComment(),
                proposeEdit(),
                showOnMap());
    }

    static final Set<String> SEVERITIES = Set.of("blocker", "important", "minor", "nit");

    /** Most stops a tour has. */
    static final int MAX_STOPS = 30;

    static Tool addReviewComment() {
        return ReadTools.tool(
                "add_review_comment",
                "other",
                "Leave a review comment on lines of a file, shown in the editor's gutter and the Reviews window, for"
                        + " the user to read, answer and resolve. For a code review, or a finding the user should"
                        + " decide on. A suggestion is replacement text for those lines that the user can apply.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("start_line", true, "The first line (1-based)."),
                        Tool.Param.integer("end_line", false, "The last line (default: start_line)."),
                        Tool.Param.string("body", true, "The comment, in Markdown."),
                        Tool.Param.string("suggestion", false, "Replacement text for those lines."),
                        Tool.Param.string("severity", false, "blocker, important, minor or nit."),
                        Tool.Param.string("category", false, "What kind of finding: bug, security, style, …")),
                a -> "Review comment on " + a.path("path").asText() + ":"
                        + a.path("start_line").asText(),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    Path file = ReadTools.path(ctx, a, "path");
                    int start = a.path("start_line").asInt(0);
                    int end = a.path("end_line").asInt(start);
                    String body = a.path("body").asText("").strip();
                    if (start < 1 || end < start) {
                        throw new Tool.Failure("start_line must be 1 or more, and end_line not before it.");
                    }
                    if (body.isEmpty()) {
                        throw new Tool.Failure("\"body\" is empty.");
                    }
                    String severity = a.path("severity").asText("").strip().toLowerCase(Locale.ROOT);
                    if (!severity.isEmpty() && !SEVERITIES.contains(severity)) {
                        throw new Tool.Failure("\"severity\" is blocker, important, minor or nit.");
                    }
                    McpBridge.ReviewAdded added = b.addReview(
                            file.toString(),
                            start,
                            end,
                            body,
                            text(a, "suggestion"),
                            severity.isEmpty() ? null : severity,
                            text(a, "category"),
                            AGENT);
                    if (added.id() == null) {
                        throw new Tool.Failure(added.error() == null ? "The comment was refused." : added.error());
                    }
                    return "Comment " + added.id() + " added on " + ReadTools.rel(ctx, file) + ":" + added.startLine()
                            + (added.endLine() > added.startLine() ? "-" + added.endLine() : "") + ".";
                });
    }

    static Tool listReviewComments() {
        return ReadTools.tool(
                "list_review_comments",
                "read",
                "The review comment threads (the user's, yours, a pull request's): their ids, lines, state and"
                        + " comments. Open ones only unless all.",
                List.of(
                        Tool.Param.string("path", false, "Only this file's, relative to the project folder."),
                        Tool.Param.bool("all", "Resolved and dismissed threads too.")),
                a -> "Review comments"
                        + (a.hasNonNull("path") ? ": " + a.path("path").asText() : ""),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    String path =
                            a.hasNonNull("path") && !a.path("path").asText("").isBlank()
                                    ? ReadTools.path(ctx, a, "path").toString()
                                    : null;
                    List<McpBridge.ReviewThreadInfo> threads =
                            b.listReviews(path, a.path("all").asBoolean(false));
                    if (threads.isEmpty()) {
                        return "No review comments.";
                    }
                    StringBuilder sb = new StringBuilder();
                    for (McpBridge.ReviewThreadInfo t : threads) {
                        sb.append(t.id())
                                .append(": ")
                                .append(ReadTools.relString(ctx, t.path()))
                                .append(':')
                                .append(t.startLine());
                        if (t.endLine() > t.startLine()) {
                            sb.append('-').append(t.endLine());
                        }
                        sb.append(" [")
                                .append(t.state())
                                .append(t.outdated() ? ", outdated" : "")
                                .append(']');
                        if (t.severity() != null) {
                            sb.append(' ').append(t.severity());
                        }
                        sb.append('\n');
                        for (McpBridge.ReviewCommentInfo c : t.comments()) {
                            sb.append("  ")
                                    .append(c.author())
                                    .append(": ")
                                    .append(c.body().strip().replace("\n", "\n    "))
                                    .append('\n');
                        }
                    }
                    return sb.toString().strip();
                });
    }

    static Tool replyReviewComment() {
        return ReadTools.tool(
                "reply_review_comment",
                "other",
                "Answer a review comment thread (an id from list_review_comments).",
                List.of(
                        Tool.Param.string("thread_id", true, "The thread."),
                        Tool.Param.string("body", true, "The reply, in Markdown."),
                        Tool.Param.string("suggestion", false, "Replacement text for the thread's lines.")),
                a -> "Reply to review comment " + a.path("thread_id").asText(),
                (a, ctx) -> {
                    String why = bridge(ctx)
                            .replyReview(
                                    a.path("thread_id").asText(""),
                                    a.path("body").asText(""),
                                    text(a, "suggestion"),
                                    AGENT);
                    if (why != null) {
                        throw new Tool.Failure(why);
                    }
                    return "Replied.";
                });
    }

    static Tool resolveReviewComment() {
        return ReadTools.tool(
                "resolve_review_comment",
                "other",
                "Mark a review comment thread resolved once what it asked for is done, saying what fixed it.",
                List.of(
                        Tool.Param.string("thread_id", true, "The thread."),
                        Tool.Param.string("note", true, "What fixed it.")),
                a -> "Resolve review comment " + a.path("thread_id").asText(),
                (a, ctx) -> {
                    String why = bridge(ctx)
                            .resolveReview(
                                    a.path("thread_id").asText(""),
                                    a.path("note").asText(""),
                                    AGENT);
                    if (why != null) {
                        throw new Tool.Failure(why);
                    }
                    return "Resolved.";
                });
    }

    static Tool proposeEdit() {
        return ReadTools.tool(
                "propose_edit",
                "other",
                "Show the user a change as a diff in the editor, to accept or reject, and wait for the answer."
                        + " Nothing changes unless they accept. Use it in Plan mode, or when the user asked you to"
                        + " suggest rather than change. old_text must match the file once.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.string("old_text", true, "The exact text to replace."),
                        Tool.Param.string("new_text", true, "What replaces it."),
                        Tool.Param.string("why", false, "One or two sentences shown with the diff.")),
                a -> "Propose an edit to " + a.path("path").asText(),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    Path file = ReadTools.path(ctx, a, "path");
                    String opened = b.openFile(file.toString(), 0, 0);
                    if (opened != null) {
                        throw new Tool.Failure(opened);
                    }
                    CompletableFuture<McpBridge.ProposalOutcome> answer = new CompletableFuture<>();
                    Thread waiting = Thread.ofVirtual()
                            .name("editora-agent-proposal")
                            .start(() -> {
                                try {
                                    answer.complete(b.proposeEdit(
                                            file.toString(),
                                            a.path("old_text").asText(""),
                                            a.path("new_text").asText(""),
                                            false,
                                            false,
                                            text(a, "why"),
                                            AGENT));
                                } catch (RuntimeException e) {
                                    answer.completeExceptionally(e);
                                }
                            });
                    McpBridge.ProposalOutcome outcome = waitFor(answer, waiting, ctx);
                    return switch (outcome.outcome()) {
                        case "accepted" ->
                            "The user accepted the edit: it is applied, unsaved, in " + ReadTools.rel(ctx, file) + ".";
                        case "accepted_with_changes" ->
                            "The user changed the edit, then accepted it; read " + ReadTools.rel(ctx, file)
                                    + " again before you go on.";
                        case "rejected" ->
                            "The user rejected the edit" + (outcome.reason().isBlank() ? "." : ": " + outcome.reason());
                        case "timeout" -> "The user did not answer in time; nothing changed.";
                        case "closed" -> "The proposal was closed; nothing changed.";
                        default ->
                            throw new Tool.Failure(
                                    outcome.reason().isBlank() ? "The edit could not be proposed." : outcome.reason());
                    };
                });
    }

    static Tool showOnMap() {
        return ReadTools.tool(
                "show_on_map",
                "other",
                "Walk the user through the places an answer is about on the Project Map: each stop opens that"
                        + " code as a card, with your note beside it, and the user steps through them. For \"how does"
                        + " this flow\", \"where is X handled\" or a tour of a change. Nothing is saved.",
                List.of(
                        Tool.Param.string("title", true, "What the tour is about."),
                        Tool.Param.string(
                                "stops",
                                true,
                                "One stop per line, in order: path:start-end | title | note (the title and note"
                                        + " are optional; path:line is one line, a bare path the whole file).")),
                a -> "Show on the Map: " + RunTools.shorten(a.path("title").asText(""), 60),
                (a, ctx) -> {
                    McpBridge b = bridge(ctx);
                    String title = a.path("title").asText("").strip();
                    List<McpBridge.MapStop> stops = stops(ctx, a.path("stops").asText(""));
                    if (stops.isEmpty()) {
                        throw new Tool.Failure("\"stops\" names no stop.");
                    }
                    String why = b.showOnMap(title.isEmpty() ? "Tour" : title, stops);
                    if (why != null) {
                        throw new Tool.Failure(why);
                    }
                    return "Showing " + stops.size() + (stops.size() == 1 ? " stop" : " stops")
                            + " on the Project Map; the user steps through them with the trail bar.";
                });
    }

    // --- pure parts ---------------------------------------------------------------------------------------

    /** Parses {@link #showOnMap}'s stops: {@code path:start-end | title | note} per line, paths inside the project. */
    static List<McpBridge.MapStop> stops(Tool.Context ctx, String spec) throws Tool.Failure {
        List<McpBridge.MapStop> out = new ArrayList<>();
        for (String raw : spec.split("\n")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            if (out.size() >= MAX_STOPS) {
                throw new Tool.Failure("At most " + MAX_STOPS + " stops.");
            }
            String[] parts = line.split("\\|", 3);
            String where = parts[0].strip();
            int start = 0;
            int end = 0;
            int colon = where.lastIndexOf(':');
            if (colon > 0 && where.substring(colon + 1).matches("\\d+(\\s*-\\s*\\d+)?")) {
                String[] range = where.substring(colon + 1).split("-");
                start = Integer.parseInt(range[0].strip());
                end = range.length > 1 ? Integer.parseInt(range[1].strip()) : start;
                where = where.substring(0, colon);
                if (start < 1 || end < start) {
                    throw new Tool.Failure("Stop \"" + line + "\": lines are 1-based, the end not before the start.");
                }
            }
            Path file =
                    ReadTools.path(ctx, JsonNodeFactory.instance.objectNode().put("path", where), "path");
            String stopTitle = parts.length > 1 ? parts[1].strip() : "";
            String note = parts.length > 2 ? parts[2].strip() : "";
            out.add(new McpBridge.MapStop(file.toString(), start, end, stopTitle, note));
        }
        return out;
    }

    private static McpBridge.ProposalOutcome waitFor(
            CompletableFuture<McpBridge.ProposalOutcome> answer, Thread waiting, Tool.Context ctx) throws Tool.Failure {
        while (true) {
            try {
                return answer.get(250, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                if (ctx.stopped()) {
                    waiting.interrupt(); // the proposal tab closes
                    throw new Tool.Failure("Stopped by the user; the proposal was closed.");
                }
            } catch (ExecutionException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                throw new Tool.Failure(String.valueOf(cause.getMessage()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                waiting.interrupt();
                throw new Tool.Failure("Stopped by the user.");
            }
        }
    }

    private static @org.jspecify.annotations.Nullable String text(
            com.fasterxml.jackson.databind.JsonNode a, String field) {
        String v = a.path(field).asText("").strip();
        return v.isEmpty() ? null : v;
    }

    private static McpBridge bridge(Tool.Context ctx) throws Tool.Failure {
        McpBridge b = ctx.bridge();
        if (b == null) {
            throw new Tool.Failure("The editor is not reachable from here.");
        }
        return b;
    }
}
