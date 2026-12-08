package com.editora.github;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** GitLab's To-Dos as the Notifications segment's rows: how glab is asked for them and to mark them done. */
public class GlabCliTodosTest {

    /**
     * A project's To-Dos: a pending merge request review, a done issue mention, a pending failed-pipeline commit
     * To-Do, and a pending design one (a namespaced target type).
     */
    public static final String FOUR = """
            [{"id":101,"project":{"id":42,"path_with_namespace":"g/p"},"action_name":"review_requested",
              "target_type":"MergeRequest","target":{"id":9001,"iid":7,"title":"Add the thing"},
              "target_url":"https://gitlab.example.com/g/p/-/merge_requests/7","body":"Add the thing",
              "state":"pending","created_at":"2026-01-01T10:00:00.000Z","updated_at":"2026-01-02T10:00:00.000Z"},
             {"id":102,"project":{"id":42},"action_name":"mentioned","target_type":"Issue",
              "target":{"iid":12,"title":"It breaks"},"target_url":"https://gitlab.example.com/g/p/-/issues/12",
              "state":"done","created_at":"2026-01-01T09:00:00.000Z","updated_at":"2026-01-01T09:00:00.000Z"},
             {"id":103,"project":{"id":42},"action_name":"build_failed","target_type":"Commit",
              "target":{"id":"abc123","title":"Fix the build"},
              "target_url":"https://gitlab.example.com/g/p/-/commit/abc123",
              "state":"pending","created_at":"2026-01-01T08:00:00.000Z"},
             {"id":104,"project":{"id":42},"action_name":"directly_addressed",
              "target_type":"DesignManagement::Design","target":{},"body":"Look at the logo",
              "target_url":"https://gitlab.example.com/g/p/-/issues/12/designs/logo.png",
              "state":"pending","created_at":"2026-01-01T07:00:00.000Z"}]
            """;

    /** Answers calls by the first rule their joined arguments contain; records every call. */
    private static final class Script implements ForgeCli.Calls {
        final Map<String, ProcessRunner.Result> rules = new LinkedHashMap<>();
        final List<String> calls = new ArrayList<>();

        Script on(String needle, int exit, String out) {
            rules.put(needle, new ProcessRunner.Result(exit, out, exit == 0 ? "" : out));
            return this;
        }

        @Override
        public @Nullable Path dir() {
            return null;
        }

        @Override
        public ProcessRunner.Result logged(Duration timeout, String... args) {
            String joined = String.join(" ", args);
            calls.add(joined);
            for (Map.Entry<String, ProcessRunner.Result> e : rules.entrySet()) {
                if (joined.contains(e.getKey())) {
                    return e.getValue();
                }
            }
            return new ProcessRunner.Result(0, "", "");
        }

        @Override
        public ProcessRunner.Result silent(Duration timeout, String... args) {
            return logged(timeout, args);
        }

        @Override
        public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
            throw new AssertionError("not asked");
        }

        @Override
        public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
            throw new AssertionError("not asked");
        }

        @Override
        public boolean cancelled() {
            return false;
        }
    }

    private static String page(int from, int n) {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < n; i++) {
            s.append(i > 0 ? "," : "")
                    .append("{\"id\":")
                    .append(from + i)
                    .append(",\"state\":\"pending\",\"target_type\":\"Issue\",\"action_name\":\"assigned\","
                            + "\"created_at\":\"2026-01-01T00:00:00Z\"}");
        }
        return s.append(']').toString();
    }

    @Test
    void aToDoIsReadAsANotificationRow() {
        List<NotificationListParser.Notification> rows = GlabJson.todos(FOUR);
        assertEquals(4, rows.size());
        NotificationListParser.Notification mr = rows.get(0);
        assertEquals("101", mr.id());
        assertTrue(mr.unread(), "pending is unread");
        assertEquals("Add the thing", mr.title());
        assertEquals("MergeRequest", mr.type());
        assertTrue(mr.isPullRequest(), "a merge request opens as a pull request's row does");
        assertEquals(7, mr.number());
        assertEquals("review_requested", mr.reason());
        assertEquals("2026-01-02T10:00:00.000Z", mr.updatedAt());
        assertEquals("https://gitlab.example.com/g/p/-/merge_requests/7", mr.htmlUrl());

        NotificationListParser.Notification issue = rows.get(1);
        assertFalse(issue.unread(), "done is read");
        assertTrue(issue.isIssue());
        assertEquals(12, issue.number());

        NotificationListParser.Notification commit = rows.get(2);
        assertEquals("Commit", commit.type());
        assertEquals(0, commit.number(), "a commit has no number");
        assertEquals("2026-01-01T08:00:00.000Z", commit.updatedAt(), "no updated_at: when it was made");

        NotificationListParser.Notification design = rows.get(3);
        assertEquals("Design", design.type());
        assertEquals("Look at the logo", design.title(), "no target title: the To-Do's own text");

        NotificationListParser.Notification done = mr.read();
        assertFalse(done.unread());
        assertEquals(mr.htmlUrl(), done.htmlUrl());
        assertEquals(7, done.number());
        assertEquals(List.of(), GlabJson.todos("<html>"));
    }

    @Test
    void aTargetTypeIsOneWord() {
        assertEquals("MergeRequest", GlabJson.todoType("MergeRequest"));
        assertEquals("Design", GlabJson.todoType("DesignManagement::Design"));
        assertEquals("Alert", GlabJson.todoType("AlertManagement::Alert"));
        assertEquals("WikiPage", GlabJson.todoType("WikiPage::Meta"));
        assertEquals("ComplianceViolation", GlabJson.todoType("ComplianceManagement::Projects::ComplianceViolation"));
        assertEquals("DuoWorkflow", GlabJson.todoType("Ai::DuoWorkflows::Workflow"));
    }

    @Test
    void theProjectsToDosAreListedAPageAtATime() {
        assertTrue(GlabCli.INSTANCE.supportsNotifications());
        Script s = new Script().on("todos?", 0, FOUR);
        GitHubService.NotificationListResult r = GlabCli.INSTANCE.listNotifications(s, false, 50);
        assertTrue(r.ok());
        assertEquals(4, r.notifications().size());
        assertFalse(r.more(), "a short page is the last");
        assertEquals(List.of("api todos?project_id=:id&state=pending&per_page=50&page=1"), s.calls);

        Script all = new Script().on("page=1", 0, page(1, 50)).on("page=2", 0, page(51, 50));
        GitHubService.NotificationListResult full = GlabCli.INSTANCE.listNotifications(all, true, 100);
        assertEquals(100, full.notifications().size());
        assertTrue(full.more(), "a full last page may have more after it");
        assertEquals(
                List.of("api todos?project_id=:id&per_page=50&page=1", "api todos?project_id=:id&per_page=50&page=2"),
                all.calls,
                "All lists pending and done");

        Script refused = new Script().on("todos?", 1, "glab: 403 insufficient_scope");
        GitHubService.NotificationListResult no = GlabCli.INSTANCE.listNotifications(refused, false, 50);
        assertFalse(no.ok());
        assertTrue(GlabCli.INSTANCE.notificationScopeMissing(no.error()));
        assertFalse(GlabCli.INSTANCE.notificationScopeMissing("glab: 404 Project Not Found"));
        // Regression (GIT-8): any other 403 is not a missing scope, and signing in again would not help.
        assertFalse(GlabCli.INSTANCE.notificationScopeMissing("glab: 403 Forbidden"));
        assertFalse(GlabCli.INSTANCE.notificationScopeMissing(
                "glab: 403 {message: 403 Forbidden - Your account has been blocked.}"));
        assertEquals("glab auth login", GlabCli.INSTANCE.notificationScopeCommand());
    }

    @Test
    void oneToDoIsMarkedDoneAndAnIdIsNeverAPathOrAnOption() {
        Script s = new Script();
        assertTrue(GlabCli.INSTANCE.markNotificationRead(s, "101").ok());
        assertEquals(List.of("api --method POST todos/101/mark_as_done"), s.calls);

        Script never = new Script();
        assertFalse(GlabCli.INSTANCE.markNotificationRead(never, "../user").ok());
        assertFalse(
                GlabCli.INSTANCE.markNotificationRead(never, "--hostname=evil").ok());
        assertEquals(List.of(), never.calls, "glab was not run");
    }

    @Test
    void markAllMarksThisProjectsPendingToDosOneByOneNeverTheUsersAll() {
        Script s = new Script().on("todos?", 0, FOUR);
        ProcessRunner.Result r = GlabCli.INSTANCE.markAllNotificationsRead(s, "2026-01-01T09:30:00Z");
        assertTrue(r.ok(), r.message());
        assertEquals(
                List.of(
                        "api todos?project_id=:id&state=pending&per_page=100&page=1",
                        "api --method POST todos/103/mark_as_done",
                        "api --method POST todos/104/mark_as_done"),
                s.calls,
                "the done one is skipped, and one made after Mark All was asked for is left");
        assertFalse(s.calls.contains("api --method POST todos/mark_as_done"));

        Script stops = new Script().on("todos?", 0, FOUR).on("todos/103/", 1, "glab: 500");
        ProcessRunner.Result failed = GlabCli.INSTANCE.markAllNotificationsRead(stops, "2026-06-01T00:00:00Z");
        assertFalse(failed.ok());
        assertEquals(3, stops.calls.size(), "stopped at the first refusal: " + stops.calls);

        assertEquals(
                List.of("104"),
                GlabJson.pendingTodoIds(FOUR, Instant.parse("2026-01-01T07:30:00Z")),
                "made at or before the time only");
    }
}
