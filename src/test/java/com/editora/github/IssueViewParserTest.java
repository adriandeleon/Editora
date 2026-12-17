package com.editora.github;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One issue read with its text (the ADE's Start from an issue): {@code gh issue view --json} and GitLab's
 * {@code issues/:iid} into the same {@link IssueViewParser.IssueDetail}, and what each client is asked. No network.
 */
class IssueViewParserTest {

    @Test
    void readsGhsIssueWithItsBodyAndLabels() {
        IssueViewParser.IssueDetail d = IssueViewParser.parse("""
                {"number":12,"title":"Fix the cart total","body":"Steps:\\n1. Add two items",
                 "author":{"login":"ada"},"state":"OPEN","labels":[{"name":"bug","color":"d73a4a"},{"name":""}],
                 "url":"https://github.com/o/r/issues/12"}""");
        assertNotNull(d);
        assertEquals(12, d.number());
        assertEquals("Fix the cart total", d.title());
        assertEquals("Steps:\n1. Add two items", d.body());
        assertEquals("ada", d.authorLogin());
        assertEquals("OPEN", d.state());
        assertEquals(List.of("bug"), d.labels(), "a nameless label is dropped");
        assertEquals("https://github.com/o/r/issues/12", d.url());
    }

    @Test
    void badOrNumberlessAnswersReadAsNone() {
        assertNull(IssueViewParser.parse(null));
        assertNull(IssueViewParser.parse(" "));
        assertNull(IssueViewParser.parse("not json"));
        assertNull(IssueViewParser.parse("[]"));
        assertNull(IssueViewParser.parse("{\"title\":\"no number\"}"));
        IssueViewParser.IssueDetail bare = IssueViewParser.parse("{\"number\":3,\"body\":null}");
        assertNotNull(bare);
        assertEquals("", bare.body(), "no body: empty, never null");
        assertEquals(List.of(), bare.labels());
    }

    @Test
    void missingFieldsReadAsEmpty() {
        assertEquals(
                new IssueViewParser.IssueDetail(5, "", "", "", "", List.of(), ""),
                new IssueViewParser.IssueDetail(5, null, null, null, null, null, null));
    }

    @Test
    void aListRowBecomesADetailWithNoBody() {
        IssueListParser.Issue row =
                new IssueListParser.Issue(4, "Crash", "bob", "OPEN", List.of("p1"), "2026-12-01", "https://x/4");
        IssueViewParser.IssueDetail d = IssueViewParser.IssueDetail.of(row);
        assertEquals(new IssueViewParser.IssueDetail(4, "Crash", "", "bob", "OPEN", List.of("p1"), "https://x/4"), d);
    }

    @Test
    void readsGitLabsIssueWithItsDescription() {
        IssueViewParser.IssueDetail d = GlabJson.issueDetail("""
                {"iid":7,"title":"Slow search","description":"It takes 9 s","state":"opened",
                 "author":{"username":"cy"},"labels":["perf","search"],"web_url":"https://gitlab.com/g/p/-/issues/7"}""");
        assertNotNull(d);
        assertEquals(7, d.number());
        assertEquals("It takes 9 s", d.body());
        assertEquals("OPEN", d.state());
        assertEquals("cy", d.authorLogin());
        assertEquals(List.of("perf", "search"), d.labels());
        assertEquals("https://gitlab.com/g/p/-/issues/7", d.url());
        assertNull(GlabJson.issueDetail("{\"title\":\"no iid\"}"));
        assertNull(GlabJson.issueDetail(null));
    }

    /** Answers every call with {@code result}; records the calls. */
    private static final class Script implements ForgeCli.Calls {
        final List<String> calls = new ArrayList<>();
        final ProcessRunner.Result result;

        Script(int exit, String out) {
            this.result = new ProcessRunner.Result(exit, exit == 0 ? out : "", exit == 0 ? "" : out);
        }

        @Override
        public @Nullable Path dir() {
            return null;
        }

        @Override
        public ProcessRunner.Result logged(Duration timeout, String... args) {
            calls.add(String.join(" ", args));
            return result;
        }

        @Override
        public ProcessRunner.Result silent(Duration timeout, String... args) {
            return logged(timeout, args);
        }

        @Override
        public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
            return logged(timeout, args);
        }

        @Override
        public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
            return logged(timeout, invocation.args().toArray(new String[0]));
        }

        @Override
        public boolean cancelled() {
            return false;
        }
    }

    @Test
    void ghAndGlabAreAskedForTheOneIssueAndSayWhyNot() {
        Script gh = new Script(0, "{\"number\":12,\"title\":\"T\",\"body\":\"B\"}");
        GitHubService.IssueViewResult r = GhCli.INSTANCE.issueView(gh, 12);
        assertTrue(r.ok());
        assertEquals(List.of("issue view 12 --json " + IssueViewParser.FIELDS), gh.calls);

        Script glab = new Script(0, "{\"iid\":12,\"title\":\"T\",\"description\":\"B\"}");
        assertEquals("B", GlabCli.INSTANCE.issueView(glab, 12).issue().body());
        assertEquals(List.of("api projects/:fullpath/issues/12"), glab.calls);

        GitHubService.IssueViewResult offline =
                GhCli.INSTANCE.issueView(new Script(1, "error connecting to api.github.com"), 3);
        assertFalse(offline.ok());
        assertTrue(offline.error().contains("error connecting"), offline.error());
        GitHubService.IssueViewResult garbled = GlabCli.INSTANCE.issueView(new Script(0, "<html>"), 3);
        assertFalse(garbled.ok());
        assertTrue(garbled.error().contains("#3"), garbled.error());
        assertFalse(GhCli.INSTANCE.issueView(new Script(0, "{}"), 3).ok());
    }
}
