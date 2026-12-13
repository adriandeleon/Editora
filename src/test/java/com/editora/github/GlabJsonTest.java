package com.editora.github;

import java.util.List;

import com.editora.diff.PatchParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The GitLab REST answers (shapes taken from gitlab.com's API) read into the GitHub integration's records. */
class GlabJsonTest {

    private static final String MR = """
            {"id":578728798,"iid":4616,"project_id":34675721,"title":"feat(repo): support n","description":"Body\\ntext",
             "state":"opened","created_at":"2026-11-30T10:00:00Z","updated_at":"2026-12-01T09:00:00Z",
             "target_branch":"main","source_branch":"feat-n","author":{"id":1,"username":"alice","name":"Alice"},
             "draft":false,"work_in_progress":false,"sha":"e74350f95c86f6c0dc2b32333db490209601dcd1",
             "web_url":"https://gitlab.com/gitlab-org/cli/-/merge_requests/4616",
             "diff_refs":{"base_sha":"07c80cf7","head_sha":"e74350f9","start_sha":"07c80cf7"},
             "head_pipeline":{"id":3137851820,"iid":19684,"status":"running"}}
            """;

    @Test
    void readsMergeRequestListsAcrossPages() {
        String page1 = "[" + MR + "]";
        String page2 = """
                [{"iid":12,"title":"WIP","state":"merged","author":{"username":"bob"},"draft":false,
                  "work_in_progress":true,"source_branch":"x","target_branch":"main","updated_at":"u",
                  "web_url":"https://gitlab.example.com/g/sub/p/-/merge_requests/12"}]
                """;
        List<PrListParser.PullRequest> mrs = GlabJson.mergeRequests(page1 + "\n" + page2);
        assertEquals(2, mrs.size());
        PrListParser.PullRequest m = mrs.get(0);
        assertEquals(4616, m.number(), "the iid is the number");
        assertEquals("alice", m.authorLogin());
        assertEquals("feat-n", m.headRefName());
        assertEquals("main", m.baseRefName());
        assertEquals("OPEN", m.state(), "GitLab's opened is GitHub's OPEN");
        assertFalse(m.draft());
        assertEquals("MERGED", mrs.get(1).state());
        assertTrue(mrs.get(1).draft(), "work_in_progress is a draft");
    }

    @Test
    void readsOneMergeRequestWithItsHeadAndPipeline() {
        PrViewParser.PrDetail d = GlabJson.mergeRequest(MR);
        assertNotNull(d);
        assertEquals(4616, d.number());
        assertEquals("Body\ntext", d.body());
        assertEquals("main", d.baseRefName());
        assertEquals("feat-n", d.headRefName());
        assertEquals("e74350f9", d.headRefOid(), "the diff's head, what a review is pinned to");
        assertEquals("e74350f9", GlabJson.mergeRequestHead(MR));
        assertEquals(3137851820L, GlabJson.headPipeline(MR));
        GlabJson.DiffRefs refs = GlabJson.diffRefs(MR);
        assertNotNull(refs);
        assertEquals("07c80cf7", refs.baseSha());
        assertNull(GlabJson.mergeRequest("{\"message\":\"404 Not found\"}"));
        assertNull(GlabJson.mergeRequest("not json"));
        assertFalse(d.draft());
        assertTrue(
                GlabJson.mergeRequest(MR.replace("\"draft\":false", "\"draft\":true"))
                        .draft(),
                "a draft MR");
        assertTrue(
                GlabJson.mergeRequest(MR.replace("\"work_in_progress\":false", "\"work_in_progress\":true"))
                        .draft(),
                "work_in_progress is a draft");
    }

    @Test
    void headFallsBackToShaWithoutDiffRefs() {
        assertEquals("abc", GlabJson.mergeRequestHead("{\"iid\":1,\"sha\":\"abc\"}"));
        assertNull(GlabJson.diffRefs("{\"iid\":1,\"sha\":\"abc\"}"));
    }

    @Test
    void readsIssuesWithLabels() {
        List<IssueListParser.Issue> issues = GlabJson.issues("""
                [{"iid":7,"title":"Crash","state":"closed","author":{"username":"carol"},"labels":["bug","p1"],
                  "updated_at":"2026-12-01","web_url":"https://gitlab.com/g/p/-/issues/7"}]
                """);
        assertEquals(1, issues.size());
        assertEquals(7, issues.get(0).number());
        assertEquals("CLOSED", issues.get(0).state());
        assertEquals(List.of("bug", "p1"), issues.get(0).labels());
    }

    @Test
    void readsPipelinesAsRuns() {
        List<RunListParser.WorkflowRun> runs = GlabJson.pipelines("""
                [{"id":3137851820,"iid":19684,"status":"failed","source":"push","ref":"main","name":null,
                  "created_at":"2026-12-01T13:14:01Z","web_url":"https://gitlab.com/g/p/-/pipelines/3137851820"},
                 {"id":5,"iid":3,"status":"running","source":"merge_request_event","ref":"feat","name":"Nightly"},
                 {"id":6,"iid":4,"status":"manual","ref":"main"},
                 {"id":7,"iid":5,"status":"canceled","ref":"main"},
                 {"id":8,"iid":6,"status":"pending","ref":"main"}]
                """);
        assertEquals(5, runs.size());
        RunListParser.WorkflowRun r = runs.get(0);
        assertEquals(3137851820L, r.databaseId(), "the pipeline id is the run id");
        assertEquals("#19684", r.workflowName(), "a pipeline without a name is its iid");
        assertEquals("main", r.headBranch());
        assertEquals("push", r.event());
        assertEquals(RunListParser.RunState.FAILURE, r.state());
        assertEquals("Nightly", runs.get(1).workflowName());
        assertEquals(RunListParser.RunState.RUNNING, runs.get(1).state());
        assertEquals(RunListParser.RunState.AWAITING_APPROVAL, runs.get(2).state(), "a manual job waits for a person");
        assertEquals(RunListParser.RunState.CANCELLED, runs.get(3).state());
        assertEquals(RunListParser.RunState.QUEUED, runs.get(4).state());
    }

    @Test
    void readsJobsAsChecks() {
        String jobs = """
                [{"id":1,"name":"build","stage":"build","status":"success","web_url":"https://gitlab.com/g/p/-/jobs/1"},
                 {"id":2,"name":"test","stage":"test","status":"failed","allow_failure":false,
                  "web_url":"https://gitlab.com/g/p/-/jobs/2"},
                 {"id":3,"name":"lint","stage":"test","status":"failed","allow_failure":true},
                 {"id":4,"name":"deploy","stage":"deploy","status":"manual"},
                 {"id":5,"name":"e2e","stage":"test","status":"running"}]
                """;
        List<ChecksParser.CheckRun> checks = GlabJson.jobs(jobs);
        assertEquals(5, checks.size());
        assertEquals("pass", checks.get(0).bucket());
        assertEquals("test", checks.get(1).workflow(), "the stage is the group");
        assertEquals("fail", checks.get(1).bucket());
        assertEquals("skipping", checks.get(2).bucket(), "a job allowed to fail does not fail the pipeline");
        assertEquals("skipping", checks.get(3).bucket());
        assertEquals("pending", checks.get(4).bucket());
        ChecksParser.ChecksSummary sum = ChecksParser.ChecksSummary.of(checks);
        assertEquals(ChecksParser.Overall.FAIL, sum.overall());

        List<GlabJson.Job> failed = GlabJson.failedJobs(jobs);
        assertEquals(1, failed.size(), "only the job that fails the pipeline has a failure log");
        assertEquals(2, failed.get(0).id());
    }

    @Test
    void readsAProject() {
        RepoViewParser.RepoInfo info = GlabJson.project("""
                {"id":34675721,"path_with_namespace":"gitlab-org/cli","default_branch":"main",
                 "web_url":"https://gitlab.com/gitlab-org/cli"}
                """);
        assertNotNull(info);
        assertEquals("gitlab-org/cli", info.nameWithOwner());
        assertEquals("main", info.defaultBranch());
        assertEquals("https://gitlab.com/gitlab-org/cli", info.url());
        assertNull(GlabJson.project("{\"message\":\"404 Project Not Found\"}"));
    }

    @Test
    void readsDiffsWithTheirLineNumbers() {
        String diffs = """
                [{"old_path":"a.txt","new_path":"a.txt","new_file":false,"deleted_file":false,"renamed_file":false,
                  "diff":"@@ -10,3 +10,3 @@ ctx\\n line10\\n-old\\n+new\\n line12\\n"},
                 {"old_path":"gone.txt","new_path":"gone.txt","deleted_file":true,"diff":"@@ -1 +0,0 @@\\n-x\\n"},
                 {"old_path":"big.bin","new_path":"big.bin","too_large":true,"diff":""}]
                """;
        PrFilesParser.Result r = GlabJson.diffs(diffs);
        assertEquals(3, r.files().size());
        PatchParser.FilePatch a = r.files().get(0);
        assertEquals(1, a.additions());
        assertEquals(1, a.deletions());
        assertEquals(List.of(10, 11, 12), a.newLineNumbers(), "lines keep the numbers their hunk states");
        assertEquals("/dev/null", r.files().get(1).newPath());
        assertEquals(1, r.withoutPatch(), "a file GitLab sent no hunks for");
        assertEquals(3, GlabJson.diffs("{\"changes\":" + diffs + "}").files().size(), "the older /changes shape");
        assertEquals(
                "@@ -10,3 +10,3 @@ ctx\n line10\n-old\n+new\n line12\n",
                GlabJson.rawDiffs(diffs).get("a.txt").diff());
    }

    @Test
    void readsSignInStates() {
        GhAuthStatus.Parsed in = GlabJson.authStatus("""
                {"hosts":[{"host":"gitlab.com","state":"success","user":"alice","token_source":"keyring"},
                          {"host":"git.corp.example","state":"error","error":"GET https://git.corp.example/api/v4/user: 401 {message: 401 Unauthorized}","token_source":"config"}]}
                """);
        assertNotNull(in);
        assertEquals(GhAuthStatus.State.SIGNED_IN, in.state());
        assertEquals(List.of("gitlab.com"), in.hosts());
        assertEquals("alice", in.accounts().get("gitlab.com"));
        assertEquals(List.of("git.corp.example"), in.rejected(), "told to sign in again there");

        GhAuthStatus.Parsed noToken = GlabJson.authStatus("""
                {"hosts":[{"host":"gitlab.com","state":"error","error":"GET https://gitlab.com/api/v4/user: 401 {message: 401 Unauthorized}","token_source":"none"}]}
                """);
        assertNotNull(noToken);
        assertEquals(GhAuthStatus.State.SIGNED_OUT, noToken.state(), "no token is no account, not a refused one");

        GhAuthStatus.Parsed offline = GlabJson.authStatus("""
                {"hosts":[{"host":"gitlab.com","state":"error","error":"dial tcp: lookup gitlab.com: no such host","token_source":"keyring"}]}
                """);
        assertNotNull(offline);
        assertEquals(GhAuthStatus.State.UNVERIFIED, offline.state(), "offline is not signed out");
        assertEquals(List.of("gitlab.com"), offline.hosts());

        assertNull(GlabJson.authStatus("no GitLab instances have been authenticated with glab"));
    }

    @Test
    void anErrorDocumentIsNotData() {
        assertTrue(GlabJson.isError("{\"message\":\"403 Forbidden\"}"));
        assertTrue(GlabJson.isError(""));
        assertFalse(GlabJson.isError("{\"id\":5,\"body\":\"x\"}"));
        assertFalse(GlabJson.isError("{\"id\":\"6a9c\",\"notes\":[]}"));
    }
}
