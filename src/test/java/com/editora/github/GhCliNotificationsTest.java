package com.editora.github;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What gh is asked for a repository's notifications and to mark them read, and that GitLab's client has none. */
class GhCliNotificationsTest {

    /** Answers the calls in turn from {@code answers} (the last one again when they run out); records the calls. */
    private static final class Script implements ForgeCli.Calls {
        final List<String> calls = new ArrayList<>();
        final Deque<ProcessRunner.Result> answers = new ArrayDeque<>();

        Script(ProcessRunner.Result... answers) {
            this.answers.addAll(List.of(answers));
        }

        static Script out(String... outs) {
            Script s = new Script();
            for (String out : outs) {
                s.answers.add(new ProcessRunner.Result(0, out, ""));
            }
            return s;
        }

        @Override
        public @Nullable Path dir() {
            return null;
        }

        @Override
        public ProcessRunner.Result logged(Duration timeout, String... args) {
            calls.add(String.join(" ", args));
            return answers.size() > 1 ? answers.poll() : answers.getFirst();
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

    /** A JSON page of {@code count} unread threads, ids from {@code first}. */
    private static String page(int first, int count) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            b.append(i == 0 ? "" : ",")
                    .append("{\"id\":\"")
                    .append(first + i)
                    .append(
                            "\",\"unread\":true,\"reason\":\"mention\",\"subject\":{\"title\":\"t\",\"type\":\"Issue\"}}");
        }
        return b.append("]").toString();
    }

    @Test
    void aShortPageIsTheWholeList() {
        assertTrue(GhCli.INSTANCE.supportsNotifications());
        Script s = Script.out(NotificationListParserTest.FOUR);
        GitHubService.NotificationListResult r = GhCli.INSTANCE.listNotifications(s, false, 50);
        assertTrue(r.ok());
        assertEquals(4, r.notifications().size());
        assertFalse(r.more());
        assertEquals(List.of("api repos/{owner}/{repo}/notifications?per_page=50"), s.calls);
    }

    @Test
    void pagesAreFollowedUpToTheLimitAndAFullLastPageSaysThereMayBeMore() {
        Script first = Script.out(page(1, 50), page(51, 50));
        GitHubService.NotificationListResult one = GhCli.INSTANCE.listNotifications(first, true, 50);
        assertEquals(50, one.notifications().size());
        assertTrue(one.more(), "a full page: there may be more");
        assertEquals(List.of("api repos/{owner}/{repo}/notifications?per_page=50&all=true"), first.calls);

        // Load more: the limit is a page longer, and the second page is read too.
        Script both = Script.out(page(1, 50), page(51, 20));
        GitHubService.NotificationListResult two = GhCli.INSTANCE.listNotifications(both, true, 100);
        assertEquals(70, two.notifications().size());
        assertFalse(two.more());
        assertEquals(
                List.of(
                        "api repos/{owner}/{repo}/notifications?per_page=50&all=true",
                        "api repos/{owner}/{repo}/notifications?per_page=50&all=true&page=2"),
                both.calls);
    }

    @Test
    void aRefusalIsPassedOnWithGhsWords() {
        Script s = new Script(new ProcessRunner.Result(1, "", "gh: Resource not accessible by integration (HTTP 403)"));
        GitHubService.NotificationListResult r = GhCli.INSTANCE.listNotifications(s, false, 50);
        assertFalse(r.ok());
        assertEquals(List.of(), r.notifications());
        assertTrue(r.error().contains("HTTP 403"), r.error());
        assertTrue(NotificationListParser.scopeMissing(r.error()), "read as a token without the scope");
    }

    @Test
    void oneThreadOrAllOfTheRepositorysAreMarkedRead() {
        Script one = Script.out("");
        assertTrue(GhCli.INSTANCE.markNotificationRead(one, "101").ok());
        assertEquals(List.of("api -X PATCH notifications/threads/101"), one.calls);

        Script all = Script.out("");
        assertTrue(GhCli.INSTANCE
                .markAllNotificationsRead(all, "2026-12-04T10:00:00Z")
                .ok());
        assertEquals(
                List.of("api -X PUT repos/{owner}/{repo}/notifications -f last_read_at=2026-12-04T10:00:00Z"),
                all.calls);
    }

    @Test
    void aThreadIdIsNeverReadAsAPathOrAnOption() {
        Script s = Script.out("");
        assertFalse(GhCli.INSTANCE.markNotificationRead(s, "../../user").ok());
        assertFalse(GhCli.INSTANCE.markNotificationRead(s, "--method=DELETE").ok());
        assertEquals(List.of(), s.calls, "gh was not run");
    }

    @Test
    void gitLabHasNoNotificationsHere() {
        assertFalse(GlabCli.INSTANCE.supportsNotifications());
        assertFalse(
                GlabCli.INSTANCE.listNotifications(Script.out(""), false, 50).ok());
        assertFalse(GlabCli.INSTANCE.markNotificationRead(Script.out(""), "1").ok());
        assertFalse(
                GlabCli.INSTANCE.markAllNotificationsRead(Script.out(""), "x").ok());
    }
}
