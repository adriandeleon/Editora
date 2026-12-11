package com.editora.github;

import java.util.List;

import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GlPrWatch} through scripted {@code glab api} calls. The merge requests and the failed pipeline's jobs are
 * answers recorded from gitlab.com's API for gitlab-org/cli (2026-12-11, fields Auto-fix does not read left out). Notes
 * need a signed-in client, so {@code gl-notes.json} follows GitLab's documented note shape and the one
 * {@link GlDiscussionsTest} uses.
 */
class GlPrWatchTest {

    private static final String MR = "merge_requests/4718";
    private static final String NOTES = "merge_requests/4718/notes";
    private static final String USER = "{\"id\":7,\"username\":\"me\"}";

    private static ScriptedCalls quiet() {
        return new ScriptedCalls()
                .ok(NOTES, ScriptedCalls.fixture("gl-notes.json"))
                .ok("members/all/11", "{\"id\":11,\"username\":\"maintainer\",\"access_level\":40}")
                .ok("members/all/99", "{\"id\":99,\"access_level\":30}")
                .fail("members/all/55", "glab: 404 Not Found (HTTP 404)")
                .ok(MR, ScriptedCalls.fixture("gl-mr-conflicting.json"))
                .ok("api user", USER);
    }

    private static PrWatchAnswer.Comment comment(PrWatchAnswer.Pr pr, String id) {
        return pr.comments().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aConflictingMergeRequestWithAFinishedPipeline() {
        ScriptedCalls s = quiet();
        PrWatchMemo memo = new PrWatchMemo();
        PrWatchAnswer a = GlabCli.INSTANCE.prWatch(s, null, 4718, memo);
        assertEquals(PrWatchAnswer.Outcome.OK, a.outcome(), a.error());
        PrWatchAnswer.Pr pr = a.pr();
        assertNotNull(pr);
        assertEquals(Forge.GITLAB, pr.forge());
        assertEquals(4718, pr.number());
        assertTrue(pr.title().startsWith("fix(dependency-firewall)"), pr.title());
        assertEquals("ryaanwells", pr.author());
        assertTrue(pr.open());
        assertEquals(PrWatchAnswer.Mergeable.CONFLICTING, pr.mergeable());
        assertEquals("4b448bb9ecaf2a0a46aa9e71c47cc05f0d2d0050", pr.head());
        assertEquals("e10a8fa321315a6bf394cfd10a006603c5f2ec6f", pr.base());
        assertFalse(pr.autoMerge());
        assertEquals("me", pr.viewer());
        assertEquals(
                List.of(new PrWatchAnswer.Check(
                        "pipeline",
                        "",
                        PrWatchAnswer.CheckState.PASS,
                        pr.checks().getFirst().link())),
                pr.checks());
        assertEquals(0, s.count("/jobs"), "a pipeline that succeeded costs no jobs call");
        assertEquals(s.calls.size(), s.silent.size(), "nothing written to the transcript");

        PrWatchAnswer.Comment inline = comment(pr, "n301");
        assertEquals(PrWatchAnswer.Kind.THREAD, inline.kind());
        assertEquals("cmd/a.go", inline.path());
        assertEquals(42, inline.line());
        assertEquals("n301", inline.threadId());
        assertEquals("", comment(pr, "n298").threadId(), "a conversation note is in no thread");
        assertEquals(PrWatchAnswer.Access.WRITE, inline.access(), "a Maintainer writes");
        assertEquals("2026-12-11T09:05:00Z", inline.at());
        assertTrue(inline.url().endsWith("/merge_requests/4718#note_301"), inline.url());
        assertTrue(comment(pr, "n300").resolved());
        assertEquals(7, comment(pr, "n300").line(), "a removed line keeps its old number");
        assertTrue(pr.comments().stream().noneMatch(c -> c.id().equals("n299")), "system notes are not comments");
        assertEquals(PrWatchAnswer.Kind.CONVERSATION, comment(pr, "n298").kind());
        assertTrue(comment(pr, "n297").app(), "a project bot is an app");
        assertEquals(PrWatchAnswer.Access.NONE, comment(pr, "n296").access(), "not a member");
    }

    @Test
    void theViewerAndAuthorsAreAskedOnce() {
        PrWatchMemo memo = new PrWatchMemo();
        GlabCli.INSTANCE.prWatch(quiet(), null, 4718, memo);
        assertEquals("me", memo.viewer());
        assertEquals(3, memo.knownAuthors(), "the viewer's own notes need no lookup");

        ScriptedCalls again = quiet();
        PrWatchAnswer a = GlabCli.INSTANCE.prWatch(again, null, 4718, memo);
        assertEquals(PrWatchAnswer.Outcome.OK, a.outcome());
        assertEquals(0, again.count("api user"));
        assertEquals(0, again.count("members/all"));
        assertEquals(2, again.calls.size(), "a quiet merge request is two calls");
    }

    @Test
    void aFailedLookupIsAskedAgain() {
        PrWatchMemo memo = new PrWatchMemo();
        ScriptedCalls s = new ScriptedCalls()
                .ok(NOTES, ScriptedCalls.fixture("gl-notes.json"))
                .fail("members/all", "dial tcp: timeout")
                .ok(MR, ScriptedCalls.fixture("gl-mr-conflicting.json"))
                .ok("api user", USER);
        PrWatchAnswer.Pr pr = GlabCli.INSTANCE.prWatch(s, null, 4718, memo).pr();
        assertNotNull(pr);
        assertEquals(PrWatchAnswer.Access.UNKNOWN, comment(pr, "n301").access());
        assertEquals(0, memo.knownAuthors());
    }

    @Test
    void aRunningOrFailedPipelineIsReadJobByJob() {
        String failed = ScriptedCalls.fixture("gl-mr-conflicting.json")
                .replace("\"status\": \"success\"", "\"status\": \"failed\"");
        ScriptedCalls s = quiet().ok("pipelines/3186204412/jobs", ScriptedCalls.fixture("gl-jobs-failed.json"));
        s.rules.remove(MR);
        s.ok(MR, failed);
        PrWatchAnswer.Pr pr =
                GlabCli.INSTANCE.prWatch(s, null, 4718, new PrWatchMemo()).pr();
        assertNotNull(pr);
        assertEquals(1, s.count("/jobs"));
        PrWatchAnswer.Check docs = pr.checks().stream()
                .filter(c -> c.name().equals("check_docs_markdown"))
                .findFirst()
                .orElseThrow();
        assertEquals(PrWatchAnswer.CheckState.FAIL, docs.state());
        assertEquals("documentation", docs.workflow());
        assertTrue(
                pr.checks().stream()
                        .filter(c -> c.name().equals("review-docs-deploy"))
                        .allMatch(c -> c.state() == PrWatchAnswer.CheckState.SKIPPED),
                "a manual job is not a failure");
    }

    @Test
    void aMergedResultsPipelineCountsForTheHead() {
        // Recorded: the head pipeline ran on a merge commit of the head and the target, not on the head itself.
        String mr = ScriptedCalls.fixture("gl-mr-conflicting.json");
        assertTrue(mr.contains("\"sha\": \"5ff180b2"), "the pipeline's commit");
        assertTrue(mr.contains("\"sha\": \"4b448bb9"), "the head");
        PrWatchAnswer.Pr pr =
                GlabCli.INSTANCE.prWatch(quiet(), null, 4718, new PrWatchMemo()).pr();
        assertNotNull(pr);
        assertEquals(1, pr.checks().size());
    }

    @Test
    void anUncheckedMergeRequestIsUnknown() {
        ScriptedCalls s = new ScriptedCalls()
                .ok("merge_requests/4729/notes", "[]")
                .ok("merge_requests/4729", ScriptedCalls.fixture("gl-mr-unchecked.json"))
                .ok("api user", USER);
        PrWatchAnswer.Pr pr =
                GlabCli.INSTANCE.prWatch(s, null, 4729, new PrWatchMemo()).pr();
        assertNotNull(pr);
        assertEquals(PrWatchAnswer.Mergeable.UNKNOWN, pr.mergeable());
        assertTrue(pr.comments().isEmpty());
    }

    @Test
    void failuresAtEachStep() {
        assertEquals(
                PrWatchAnswer.Outcome.GONE,
                GlabCli.INSTANCE
                        .prWatch(
                                new ScriptedCalls().fail(MR, "glab: 404 Not Found (HTTP 404)"),
                                null,
                                4718,
                                new PrWatchMemo())
                        .outcome());
        assertEquals(
                PrWatchAnswer.Outcome.SECONDARY_LIMIT,
                GlabCli.INSTANCE
                        .prWatch(
                                new ScriptedCalls().fail(MR, "glab: 429 Too Many Requests (HTTP 429)"),
                                null,
                                4718,
                                new PrWatchMemo())
                        .outcome());
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GlabCli.INSTANCE
                        .prWatch(new ScriptedCalls().ok(MR, "{}"), null, 4718, new PrWatchMemo())
                        .outcome());
        ScriptedCalls noUser = new ScriptedCalls()
                .ok(MR, ScriptedCalls.fixture("gl-mr-conflicting.json"))
                .fail("api user", "401 Unauthorized");
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GlabCli.INSTANCE.prWatch(noUser, null, 4718, new PrWatchMemo()).outcome());
        ScriptedCalls noNotes = new ScriptedCalls()
                .fail(NOTES, "dial tcp: offline")
                .ok(MR, ScriptedCalls.fixture("gl-mr-conflicting.json"))
                .ok("api user", USER);
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GlabCli.INSTANCE.prWatch(noNotes, null, 4718, new PrWatchMemo()).outcome());
        String failed = ScriptedCalls.fixture("gl-mr-conflicting.json")
                .replace("\"status\": \"success\"", "\"status\": \"running\"");
        ScriptedCalls noJobs = new ScriptedCalls()
                .fail("/jobs", "dial tcp: offline")
                .ok(NOTES, "[]")
                .ok(MR, failed)
                .ok("api user", USER);
        assertEquals(
                PrWatchAnswer.Outcome.FAILED,
                GlabCli.INSTANCE.prWatch(noJobs, null, 4718, new PrWatchMemo()).outcome());
    }

    @Test
    void mergeabilityAndAccessReadings() {
        assertEquals(
                PrWatchAnswer.Mergeable.CONFLICTING,
                GlPrWatch.mergeable(GlPrWatch.tree("{\"detailed_merge_status\":\"conflict\"}")));
        assertEquals(
                PrWatchAnswer.Mergeable.CONFLICTING,
                GlPrWatch.mergeable(GlPrWatch.tree("{\"merge_status\":\"cannot_be_merged\"}")));
        assertEquals(
                PrWatchAnswer.Mergeable.UNKNOWN,
                GlPrWatch.mergeable(GlPrWatch.tree("{\"merge_status\":\"checking\"}")));
        assertEquals(
                PrWatchAnswer.Mergeable.MERGEABLE,
                GlPrWatch.mergeable(GlPrWatch.tree("{\"detailed_merge_status\":\"not_approved\"}")));
        assertEquals(
                PrWatchAnswer.Access.NONE,
                GlPrWatch.memberAccess(new ProcessRunner.Result(0, "{\"access_level\":20}", "")));
        assertEquals(
                PrWatchAnswer.Access.WRITE,
                GlPrWatch.memberAccess(new ProcessRunner.Result(0, "{\"access_level\":30}", "")));
        assertEquals(PrWatchAnswer.Access.UNKNOWN, GlPrWatch.memberAccess(new ProcessRunner.Result(0, "nope", "")));
        assertEquals(PrWatchAnswer.CheckState.NEUTRAL, GlPrWatch.bucketState(""));
        assertEquals(PrWatchAnswer.CheckState.CANCELLED, GlPrWatch.bucketState("cancel"));
        assertEquals(PrWatchAnswer.CheckState.PENDING, GlPrWatch.bucketState("pending"));
        assertTrue(GlPrWatch.notes("garbage", new PrWatchMemo(), "").isEmpty());
        assertTrue(GlPrWatch.notes("{}", new PrWatchMemo(), "").isEmpty());
        assertTrue(GlPrWatch.jobs(null).isEmpty());
    }

    @Test
    void aRunningPipelineIsOnePendingCheckUntilItsJobsAreRead() {
        assertEquals(
                PrWatchAnswer.CheckState.PENDING,
                GlPrWatch.pipelineChecks(GlPrWatch.tree(
                                "{\"sha\":\"h\",\"head_pipeline\":{\"id\":1,\"sha\":\"h\",\"status\":\"pending\"}}"))
                        .getFirst()
                        .state());
        assertTrue(GlPrWatch.pipelineChecks(GlPrWatch.tree("{\"sha\":\"h\"}")).isEmpty());
        assertTrue(GlPrWatch.readJobs(
                GlPrWatch.tree("{\"sha\":\"h\",\"head_pipeline\":{\"id\":1,\"sha\":\"h\",\"status\":\"running\"}}")));
        assertFalse(GlPrWatch.readJobs(
                GlPrWatch.tree("{\"sha\":\"h\",\"head_pipeline\":{\"id\":1,\"sha\":\"h\",\"status\":\"canceled\"}}")));
    }
}
