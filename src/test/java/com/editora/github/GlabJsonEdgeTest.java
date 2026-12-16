package com.editora.github;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.editora.diff.PatchParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The GitLab answers {@link GlabJsonTest} does not cover: empty, cut short or odd in shape, and every status GitLab
 * spells. Each reader takes what it can and leaves out the rest, and never throws.
 */
class GlabJsonEdgeTest {

    @Test
    void anEmptyOrCutShortAnswerKeepsWhatWasRead() {
        assertEquals(List.of(), GlabJson.issues(null));
        assertEquals(List.of(), GlabJson.issues("  "));
        // the second page is cut short: the first is kept
        assertEquals(
                1, GlabJson.issues("[{\"iid\":1,\"title\":\"a\"}][{\"iid\":").size());
        // an array's scalars and a scalar root are not items; an object root is one
        assertEquals(1, GlabJson.issues("[1, \"x\", {\"iid\":2}] 7").size());
        assertEquals(3, GlabJson.issues("{\"iid\":3}").get(0).number());
    }

    @Test
    void aFieldThatIsNullOrAnObjectReadsAsEmpty() {
        IssueListParser.Issue i = GlabJson.issues("[{\"iid\":4,\"title\":null,\"web_url\":{\"x\":1}}]")
                .get(0);
        assertEquals("", i.title());
        assertEquals("", i.url());
        assertEquals("", i.authorLogin());
    }

    @Test
    void statesAreSpelledAsGitHubDoes() {
        assertEquals("OPEN", GlabJson.state("Opened"));
        assertEquals("MERGED", GlabJson.state("merged"));
        assertEquals("CLOSED", GlabJson.state("locked"));
        assertEquals("CLOSED", GlabJson.state("closed"));
        assertEquals("ODD", GlabJson.state("odd"));
        assertEquals("", GlabJson.state(null));
    }

    @Test
    void aMergeRequestWithoutHeadRefsOrPipelineGivesNone() {
        assertNull(GlabJson.mergeRequestHead(""));
        assertNull(GlabJson.mergeRequestHead("{\"iid\":1}"));
        assertNull(GlabJson.diffRefs(null));
        assertNull(GlabJson.diffRefs("{\"diff_refs\":{\"base_sha\":\"a\",\"head_sha\":\"b\"}}"));
        GlabJson.DiffRefs refs =
                GlabJson.diffRefs("{\"diff_refs\":{\"base_sha\":\"a\",\"start_sha\":\"s\",\"head_sha\":\"b\"}}");
        assertNotNull(refs);
        assertTrue(refs.complete());
        assertFalse(new GlabJson.DiffRefs("a", "", "b").complete());
        assertFalse(new GlabJson.DiffRefs("", "s", "b").complete());
        assertEquals(0, GlabJson.headPipeline(null));
        assertEquals(0, GlabJson.headPipeline("{\"iid\":1}"));
    }

    @Test
    void issuesWithoutAnIidAreLeftOutAndLabelsMayBeObjects() {
        assertNull(GlabJson.issueDetail(""));
        assertNull(GlabJson.issueDetail("{\"title\":\"no iid\"}"));
        List<IssueListParser.Issue> all = GlabJson.issues("""
                [{"iid":0,"title":"left out"},
                 {"iid":9,"title":"kept","state":"opened",
                  "labels":["bug",{"name":"ui"},{"name":""},{"color":"red"}]}]
                """);
        assertEquals(1, all.size());
        assertEquals(List.of("bug", "ui"), all.get(0).labels());
        assertEquals("OPEN", all.get(0).state());
    }

    @Test
    void everyPipelineStatusHasItsPair() {
        assertArrayEquals(new String[] {"in_progress", ""}, GlabJson.statusPair("canceling"));
        assertArrayEquals(new String[] {"queued", ""}, GlabJson.statusPair("waiting_for_callback"));
        assertArrayEquals(new String[] {"queued", ""}, GlabJson.statusPair("created"));
        assertArrayEquals(new String[] {"completed", "success"}, GlabJson.statusPair("SUCCESS"));
        assertArrayEquals(new String[] {"completed", "failure"}, GlabJson.statusPair("failed"));
        assertArrayEquals(new String[] {"completed", "cancelled"}, GlabJson.statusPair("canceled"));
        assertArrayEquals(new String[] {"completed", "skipped"}, GlabJson.statusPair("skipped"));
        assertArrayEquals(new String[] {"completed", "action_required"}, GlabJson.statusPair("manual"));
        assertArrayEquals(new String[] {"completed", ""}, GlabJson.statusPair("odd"));
        assertArrayEquals(new String[] {"completed", ""}, GlabJson.statusPair(null));
    }

    @Test
    void aPipelineWithoutANameIsCalledByItsNumber() {
        List<RunListParser.WorkflowRun> runs = GlabJson.pipelines("""
                [{"id":0,"name":"left out"},
                 {"id":11,"iid":5,"ref":"main","status":"running"},
                 {"id":12,"ref":"dev","status":"success"},
                 {"id":13,"name":"Nightly","iid":6,"status":"failed"}]
                """);
        assertEquals(3, runs.size());
        assertEquals("#5", runs.get(0).workflowName());
        assertEquals("main", runs.get(0).headBranch());
        assertEquals("#12", runs.get(1).workflowName());
        assertEquals("Nightly", runs.get(2).workflowName());
        assertEquals("failure", runs.get(2).conclusion());
    }

    @Test
    void everyJobStatusHasItsBucket() {
        assertEquals("pass", GlabJson.bucket("success", false));
        assertEquals("fail", GlabJson.bucket("failed", false));
        assertEquals("skipping", GlabJson.bucket("failed", true));
        assertEquals("cancel", GlabJson.bucket("canceling", false));
        assertEquals("skipping", GlabJson.bucket("manual", false));
        assertEquals("pending", GlabJson.bucket("waiting_for_resource", false));
        assertEquals("", GlabJson.bucket("odd", false));
        assertEquals("", GlabJson.bucket(null, false));
    }

    @Test
    void jobsWithoutANameAreNotChecksAndOnlyRealFailuresAreFailed() {
        String json = """
                [{"id":1,"name":"","status":"failed"},
                 {"id":2,"name":"lint","stage":"test","status":"failed","allow_failure":true},
                 {"id":3,"name":"unit","stage":"test","status":"failed"},
                 {"id":4,"name":"build","stage":"","status":"success"},
                 {"id":0,"name":"ghost","status":"failed"}]
                """;
        assertEquals(4, GlabJson.jobs(json).size());
        assertEquals("skipping", GlabJson.jobs(json).get(0).bucket());
        // a failed job is listed by its id even without a name; one allowed to fail, or with no id, is not
        assertEquals(
                List.of(new GlabJson.Job(1, "", ""), new GlabJson.Job(3, "unit", "test")), GlabJson.failedJobs(json));
        List<RunJobsParser.Job> run = GlabJson.runJobs(json);
        assertEquals(4, run.size());
        assertEquals("lint (test)", run.get(1).name());
        assertEquals("build", run.get(3).name());
    }

    @Test
    void artifactsAreTheJobsArchivesAndExpireByTheirTime() {
        Instant now = Instant.parse("2026-12-16T00:00:00Z");
        List<RunJobsParser.Artifact> all = GlabJson.pipelineArtifacts("""
                [{"id":1,"name":"build","artifacts_file":{"size":10},"artifacts_expire_at":"2026-12-01T00:00:00Z"},
                 {"id":2,"name":"docs","artifacts":[{"file_type":"trace","size":5},{"file_type":"archive","size":7}],
                  "artifacts_expire_at":"2027-01-01T00:00:00Z"},
                 {"id":3,"name":"lint","artifacts":[{"file_type":"trace","size":5}]},
                 {"id":4,"name":"odd time","artifacts_file":{"size":1},"artifacts_expire_at":"soon"},
                 {"id":0,"name":"ghost","artifacts_file":{"size":1}},
                 {"id":5,"name":" ","artifacts_file":{"size":1}}]
                """, now);
        assertEquals(3, all.size());
        assertEquals(new RunJobsParser.Artifact(1, "build", 10, true), all.get(0));
        assertEquals(new RunJobsParser.Artifact(2, "docs", 7, false), all.get(1));
        assertFalse(all.get(2).expired());
        assertEquals("", GlabJson.pipelineRef(null));
        assertEquals("main", GlabJson.pipelineRef("{\"ref\":\"main\"}"));
    }

    @Test
    void toDosTakeTheirTargetsTitleKindAndNumber() {
        List<NotificationListParser.Notification> all = GlabJson.todos("""
                [{"id":0,"state":"pending"},
                 {"id":1,"state":"pending","target_type":"MergeRequest","target":{"title":"Fix","iid":7},
                  "action_name":"review_requested","updated_at":"2026-12-02T00:00:00Z"},
                 {"id":2,"state":"done","target_type":"DesignManagement::Design","target":{"title":" "},
                  "body":"A design","created_at":"2026-12-01T00:00:00Z"},
                 {"id":3,"state":"pending","target_type":"Issue","target":{"title":"Bug","iid":8}}]
                """);
        assertEquals(3, all.size());
        assertTrue(all.get(0).unread());
        assertEquals(7, all.get(0).iid());
        assertEquals("2026-12-02T00:00:00Z", all.get(0).updatedAt());
        assertFalse(all.get(1).unread());
        assertEquals("A design", all.get(1).title());
        assertEquals("Design", all.get(1).type());
        assertEquals(0, all.get(1).iid());
        assertEquals("2026-12-01T00:00:00Z", all.get(1).updatedAt());
        assertEquals(8, all.get(2).iid());
        assertEquals("WikiPage", GlabJson.todoType("WikiPage::Meta"));
        assertEquals("DuoWorkflow", GlabJson.todoType("Ai::DuoWorkflows::Workflow"));
        assertEquals("Commit", GlabJson.todoType("Commit"));
    }

    @Test
    void markAllTakesThePendingToDosMadeBeforeItStarted() {
        Instant until = Instant.parse("2026-12-10T00:00:00Z");
        assertEquals(List.of("2", "4"), GlabJson.pendingTodoIds("""
                [{"id":0,"state":"pending"},
                 {"id":1,"state":"done","created_at":"2026-12-01T00:00:00Z"},
                 {"id":2,"state":"pending","created_at":"2026-12-01T00:00:00Z"},
                 {"id":3,"state":"pending","created_at":"2026-12-11T00:00:00Z"},
                 {"id":4,"state":"pending","created_at":"unreadable"}]
                """, until));
    }

    @Test
    void aProjectNeedsItsPath() {
        assertNull(GlabJson.project(null));
        assertNull(GlabJson.project("{\"default_branch\":\"main\"}"));
        RepoViewParser.RepoInfo p = GlabJson.project("{\"path_with_namespace\":\"g/p\",\"default_branch\":\"main\"}");
        assertNotNull(p);
        assertEquals("g/p", p.nameWithOwner());
    }

    @Test
    void diffsReadTheOlderChangesShapeAndCountFilesWithoutHunks() {
        String json = """
                {"changes":[
                  {"old_path":"","new_path":""},
                  {"old_path":"a.txt","new_path":"a.txt","new_file":true,"diff":"@@ -0,0 +1 @@\\n+hi\\n"},
                  {"old_path":"b.txt","new_path":"b.txt","deleted_file":true,"diff":"@@ -1 +0,0 @@\\n-bye\\n"},
                  {"old_path":"big.bin","new_path":"big.bin","too_large":true,"diff":""},
                  {"old_path":"c.txt","new_path":"c.txt","collapsed":true},
                  {"old_path":"d.png","new_path":"d.png","diff":""}]}
                "not a list"
                """;
        PrFilesParser.Result r = GlabJson.diffs(json);
        assertEquals(5, r.files().size());
        assertEquals(2, r.withoutPatch());
        PatchParser.FilePatch added = r.files().get(0);
        assertEquals("/dev/null", added.oldPath());
        assertEquals(1, added.additions());
        assertEquals("/dev/null", r.files().get(1).newPath());
        assertTrue(r.files().get(4).oldLines().isEmpty());
    }

    @Test
    void rawDiffsAreFoundByEitherPathOfARename() {
        Map<String, GlabJson.RawDiff> all = GlabJson.rawDiffs("""
                {"changes":[{"old_path":"old.txt","new_path":"new.txt","diff":"@@"},
                            {"old_path":"","new_path":"only.txt","diff":""},
                            {"old_path":"gone.txt","new_path":"","diff":""}]}
                7
                """);
        assertEquals(List.of("new.txt", "old.txt", "only.txt", "gone.txt"), List.copyOf(all.keySet()));
        assertEquals(all.get("new.txt"), all.get("old.txt"));
    }

    @Test
    void signInStatesFromEveryKindOfInstance() {
        assertNull(GlabJson.authStatus(null));
        assertNull(GlabJson.authStatus("[1]"));
        assertNull(GlabJson.authStatus("{\"other\":1}"));

        GhAuthStatus.Parsed none = GlabJson.authStatus("""
                {"hosts":[{"host":"","state":"success"},
                          {"host":"gitlab.com","state":"error","error":"no token","token_source":"none"}]}
                """);
        assertNotNull(none);
        assertEquals(GhAuthStatus.State.SIGNED_OUT, none.state());
        assertEquals("no token", none.detail());

        GhAuthStatus.Parsed rejected = GlabJson.authStatus("""
                {"hosts":[{"host":"gitlab.com","state":"error","error":"401 Unauthorized","token_source":"keyring"}]}
                """);
        assertNotNull(rejected);
        assertEquals(GhAuthStatus.State.REJECTED, rejected.state());
        assertEquals(List.of("gitlab.com"), rejected.rejected());

        GhAuthStatus.Parsed unverified = GlabJson.authStatus("""
                {"hosts":[{"host":"Git.Example.ORG","state":"error","error":"timeout","token_source":"env"},
                          {"host":"gitlab.com","state":"error","error":"401","token_source":"keyring"}]}
                """);
        assertNotNull(unverified);
        assertEquals(GhAuthStatus.State.UNVERIFIED, unverified.state());
        assertEquals(List.of("git.example.org"), unverified.hosts());
        assertEquals("timeout", unverified.detail());

        GhAuthStatus.Parsed noUser =
                GlabJson.authStatus("{\"hosts\":[{\"host\":\"gitlab.com\",\"state\":\"SUCCESS\"}]}");
        assertNotNull(noUser);
        assertEquals(GhAuthStatus.State.SIGNED_IN, noUser.state());
        assertTrue(noUser.accounts().isEmpty());
    }

    @Test
    void onlyAnObjectWithAnErrorAndNoIdIsAnError() {
        assertTrue(GlabJson.isError(null));
        assertTrue(GlabJson.isError("{\"message\":\"404 Not found\"}"));
        assertTrue(GlabJson.isError("{\"error\":\"insufficient_scope\"}"));
        assertFalse(GlabJson.isError("[]"));
        assertFalse(GlabJson.isError("{\"id\":1,\"message\":\"a commit message\"}"));
        assertFalse(GlabJson.isError("{\"iid\":1}"));
    }
}
