package com.editora.github;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arguments {@code glab} is given, and the GitLab addresses and ids read without running it. */
class GlabCliTest {

    @Test
    void listEndpointsFollowTheQuery() {
        GitHubListQuery open = GitHubListQuery.open(50);
        assertEquals(
                "projects/:fullpath/merge_requests?state=opened&order_by=created_at&sort=desc&per_page=51&page=1",
                GlabCli.listEndpoint("merge_requests", new GitHubListQuery(open.state(), false, 50), 51, 1));
        GitHubListQuery mineMerged = new GitHubListQuery(GitHubListQuery.State.MERGED, true, 10, "fix crash");
        assertEquals(
                "projects/:fullpath/merge_requests?state=merged&scope=created_by_me&search=fix+crash"
                        + "&order_by=created_at&sort=desc&per_page=11&page=2",
                GlabCli.listEndpoint("merge_requests", mineMerged, 11, 2));
        assertTrue(
                GlabCli.listEndpoint("issues", mineMerged, 11, 1).contains("state=closed"),
                "an issue is never merged: that lists the closed ones");
        assertFalse(
                GlabCli.listEndpoint("issues", new GitHubListQuery(GitHubListQuery.State.ALL, false, 5), 6, 1)
                        .contains("state="),
                "all is no state filter");
        assertEquals(
                "projects/:fullpath/pipelines?order_by=id&sort=desc&per_page=31&page=1",
                GlabCli.pipelinesEndpoint(31, 1));
    }

    @Test
    void createPutsTheDescriptionOnStandardInput() {
        GhInvocation call = GlabCli.createInvocation(new PrCreateArgs.Request(
                "Fix it", "Long\ndescription", "develop", true, "@alice, bob", "carol", "bug, p1"));
        assertEquals(
                List.of(
                        "mr",
                        "create",
                        "--title",
                        "Fix it",
                        "--description-file",
                        "-",
                        "--yes",
                        "--push=false",
                        "--target-branch",
                        "develop",
                        "--draft",
                        "--reviewer=alice",
                        "--reviewer=bob",
                        "--assignee=carol",
                        "--label=bug",
                        "--label=p1"),
                call.args());
        assertEquals("Long\ndescription", call.stdin(), "never an argument");
        GhInvocation bare = GlabCli.createInvocation(new PrCreateArgs.Request("T", "", "", false, "", "", ""));
        assertFalse(bare.args().contains("--target-branch"), "blank: the project's default branch");
        assertEquals("", bare.stdin(), "a blank description still goes on standard input: glab never opens an editor");
    }

    @Test
    void blobUrlsNameTheBranchAndLine() {
        RepoViewParser.RepoInfo p = new RepoViewParser.RepoInfo("g/sub/p", "main", "https://gitlab.com/g/sub/p");
        assertEquals(
                "https://gitlab.com/g/sub/p/-/blob/feat/x/src/a%20b.java#L42",
                GlabCli.blobUrl(p, "src/a b.java:42", "feat/x").replace("feat%2Fx", "feat%2Fx"));
        assertEquals("https://gitlab.com/g/sub/p/-/blob/main/README.md#L1", GlabCli.blobUrl(p, "README.md:1", ""));
        assertEquals("https://gitlab.com/g/sub/p/-/blob/main/notes%3Adraft", GlabCli.blobUrl(p, "notes:draft", null));
    }

    @Test
    void aCheckLinkNamesItsJobsLog() {
        long id = GlabCli.INSTANCE.logIdOfCheck("https://gitlab.com/g/p/-/jobs/12345");
        assertTrue(id > 0);
        assertTrue((id & GlabCli.JOB_FLAG) != 0, "a job's log, not a pipeline's");
        assertEquals(12345, GlabCli.INSTANCE.displayId(id));
        assertEquals(-1, GlabCli.INSTANCE.logIdOfCheck("https://gitlab.com/g/p/-/pipelines/9"));
        assertEquals(-1, GlabCli.INSTANCE.logIdOfCheck(null));
        assertEquals(77, GhCli.INSTANCE.logIdOfCheck("https://github.com/o/r/actions/runs/77/job/5"));
    }

    @Test
    void recognisesGlabsVersionLine() {
        assertTrue(GlabCli.isGlab("glab 1.134.0 (589b73a5b)"));
        assertFalse(GlabCli.isGlab("gh version 2.96.0 (2026-07-02)"));
        assertTrue(
                GitHubService.Availability.found("glab 1.10.0", GitHubService.AuthState.SIGNED_IN, List.of(), "")
                        .supportsChecks(),
                "glab reads checks from the REST API: no gh-style minimum");
    }

    @Test
    void targetsAreReadFromTheMergeRequestAddress() {
        GlabTarget t = GlabTarget.of("https://GitLab.example.com/group/sub/proj/-/merge_requests/12", 12);
        assertNotNull(t);
        assertEquals("gitlab.example.com", t.host());
        assertEquals("group/sub/proj", t.project());
        assertEquals("projects/group%2Fsub%2Fproj/merge_requests/12", t.mergeRequest(12));
        assertNull(GlabTarget.of("https://gitlab.com/g/p/-/merge_requests/12", 13), "another number");
        assertNull(GlabTarget.of("https://gitlab.com/p/-/merge_requests/12", 12), "a project is in a namespace");
        assertNull(GlabTarget.of("https://gitlab.com:8443/g/p/-/merge_requests/12", 12), "glab takes no port");
        assertNull(GlabTarget.of("https://gitlab.com/g/p/-/issues/12", 12));
        assertNull(GlabTarget.of("https://gitlab.com/g/-bad/-/merge_requests/12", 12));
        assertNull(GlabTarget.of("", 1));
    }
}
