package com.editora.github;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GlabCli} driven through a scripted {@link ForgeCli.Calls}: each call is answered by the first rule whose text
 * its arguments contain, so every branch is reached without starting a process.
 */
class GlabCliCallsTest {

    /** Answers calls by the first rule their joined arguments contain; records every call. */
    private static final class Script implements ForgeCli.Calls {
        final Map<String, ProcessRunner.Result> rules = new LinkedHashMap<>();
        final List<String> calls = new ArrayList<>();
        final List<String> stdin = new ArrayList<>();

        Script on(String needle, int exit, String out) {
            rules.put(needle, new ProcessRunner.Result(exit, out, exit == 0 ? "" : out));
            return this;
        }

        Script ok(String needle, String out) {
            return on(needle, 0, out);
        }

        @Override
        public @Nullable Path dir() {
            return null;
        }

        @Override
        public ProcessRunner.Result logged(Duration timeout, String... args) {
            return answer(String.join(" ", args));
        }

        @Override
        public ProcessRunner.Result silent(Duration timeout, String... args) {
            return answer(String.join(" ", args));
        }

        @Override
        public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
            ProcessRunner.Result r = answer(String.join(" ", args));
            r.out().lines().forEach(tail::add);
            return r;
        }

        @Override
        public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
            stdin.add(invocation.stdin() == null ? "" : invocation.stdin());
            return answer(String.join(" ", invocation.args()));
        }

        @Override
        public boolean cancelled() {
            return false;
        }

        private ProcessRunner.Result answer(String args) {
            calls.add(args);
            for (Map.Entry<String, ProcessRunner.Result> e : rules.entrySet()) {
                if (args.contains(e.getKey())) {
                    return e.getValue();
                }
            }
            return new ProcessRunner.Result(1, "", "unscripted: " + args);
        }
    }

    private static final GlabCli CLI = GlabCli.INSTANCE;

    private static final String MR = "{\"iid\":9,\"title\":\"Fix\",\"state\":\"opened\",\"source_branch\":\"fix\","
            + "\"target_branch\":\"main\",\"author\":{\"username\":\"a\"},"
            + "\"web_url\":\"https://gitlab.com/g/p/-/merge_requests/9\","
            + "\"diff_refs\":{\"base_sha\":\"b\",\"start_sha\":\"s\",\"head_sha\":\"h\"}}";

    @Test
    void probeReadsVersionAndSignIn() {
        Script s = new Script()
                .ok("--version", "glab 1.134.0 (x)\n")
                .on(
                        "auth status --all",
                        1,
                        "{\"hosts\":[{\"host\":\"gitlab.com\",\"state\":\"success\",\"user\":\"u\"}]}");
        GitHubService.Availability a = CLI.probe(s, Duration.ofSeconds(1));
        assertNotNull(a);
        assertEquals(GitHubService.AuthState.SIGNED_IN, a.auth());
        assertEquals("glab 1.134.0 (x)", a.version());
        assertEquals(Forge.GITLAB, CLI.forge());
    }

    @Test
    void probeFallsBackToThePlainExitCode() {
        Script none = new Script()
                .ok("--version", "glab 1.0")
                .on("auth status --all", 1, "no GitLab instances have been authenticated with glab");
        assertEquals(
                GitHubService.AuthState.SIGNED_OUT,
                CLI.probe(none, Duration.ofSeconds(1)).auth());

        Script plainOk = new Script()
                .ok("--version", "glab 1.0")
                .on("--all", 1, "unknown flag: --output")
                .ok("auth status", "Logged in");
        assertEquals(
                GitHubService.AuthState.SIGNED_IN,
                CLI.probe(plainOk, Duration.ofSeconds(1)).auth());

        Script refused = new Script()
                .ok("--version", "glab 1.0")
                .on("--all", 1, "unknown flag")
                .on("auth status", 1, "API call failed: 401 Unauthorized");
        assertEquals(
                GitHubService.AuthState.REJECTED,
                CLI.probe(refused, Duration.ofSeconds(1)).auth());

        Script offline = new Script()
                .ok("--version", "glab 1.0")
                .on("--all", 1, "unknown flag")
                .on("auth status", 1, "dial tcp: timeout");
        assertEquals(
                GitHubService.AuthState.UNVERIFIED,
                CLI.probe(offline, Duration.ofSeconds(1)).auth());

        Script missing = new Script().on("--version", 127, "not found");
        assertFalse(CLI.probe(missing, Duration.ofSeconds(1)).found());
    }

    @Test
    void oneMergeRequestItsHeadAndItsFiles() {
        Script s = new Script()
                .ok(
                        "merge_requests/9/diffs",
                        "[{\"old_path\":\"a\",\"new_path\":\"a\",\"diff\":\"@@ -1 +1 @@\\n-x\\n+y\\n\"}]")
                .ok("merge_requests/9", MR);
        assertEquals(9, CLI.prView(s, 9).detail().number());
        assertEquals("h", CLI.prHead(s, 9));
        assertEquals(1, CLI.prDiff(s, 9).files().size());
        GitHubService.PrFilesResult files = CLI.prFiles(s, 9);
        assertTrue(files.ok());
        assertEquals(1, files.files().files().size());

        Script gone = new Script().on("merge_requests/9", 1, "404 Not Found");
        assertNull(CLI.prView(gone, 9).detail());
        assertNull(CLI.prHead(gone, 9));
        assertFalse(CLI.prDiff(gone, 9).ok());
        assertTrue(gone.calls.stream().anyMatch(c -> c.endsWith("/changes")), "the older endpoint is tried on a 404");
    }

    @Test
    void checkoutCreateAndTheCurrentBranchsMergeRequest() {
        Script s = new Script()
                .ok("mr checkout 9", "ok")
                .ok("mr create", "https://gitlab.com/g/p/-/merge_requests/10")
                .ok("source_branch=:branch", "[" + MR + "]");
        assertTrue(CLI.prCheckout(s, 9).ok());
        assertTrue(CLI.prCreate(s, new PrCreateArgs.Request("T", "body", "", false, "", "", ""))
                .ok());
        assertEquals("body", s.stdin.get(0));
        PrViewParser.PrDetail current = CLI.currentBranchPr(s, true);
        assertNotNull(current);
        assertEquals(9, current.number());
        assertNull(CLI.currentBranchPr(new Script().ok("source_branch", "[]"), false));
        assertNull(CLI.currentBranchPr(new Script(), false));
    }

    @Test
    void checksWithoutAMergeRequestOrAPipeline() {
        assertEquals(GitHubService.BranchChecks.NONE, CLI.branchChecks(new Script().ok("source_branch", "[]")));
        assertTrue(CLI.branchChecks(new Script()).failed(), "a failed lookup is not \"no merge request\"");
        GitHubService.BranchChecks noPipeline = CLI.branchChecks(
                new Script().ok("source_branch", "[" + MR + "]").ok("merge_requests/9", MR));
        assertTrue(noPipeline.ok());
        assertTrue(noPipeline.runs().isEmpty());
        GitHubService.BranchChecks jobsFailed = CLI.branchChecks(new Script()
                .ok("source_branch", "[" + MR + "]")
                .ok("merge_requests/9", MR.replace("}}", "},\"head_pipeline\":{\"id\":5}}"))
                .on("pipelines/5/jobs", 1, "403 Forbidden"));
        assertTrue(jobsFailed.failed());
    }

    @Test
    void reviewWithoutDraftsIsTheNoteThenTheApproval() {
        Script s = new Script().ok("/notes", "{\"id\":1}").ok("/approve", "{\"id\":2}");
        ProcessRunner.Result r = CLI.prReview(
                s,
                new PrReviewArgs.Request(
                        9,
                        PrReviewArgs.ReviewAction.APPROVE,
                        "LGTM",
                        "h",
                        "https://gitlab.com/g/p/-/merge_requests/9",
                        List.of()));
        assertTrue(r.ok(), r.message());
        assertTrue(s.calls.get(0).contains("--hostname gitlab.com"));
        assertTrue(s.calls.get(1).contains("sha=h"));

        Script unpinned = new Script().ok("/notes", "{}");
        assertTrue(CLI.prReview(
                        unpinned,
                        new PrReviewArgs.Request(9, PrReviewArgs.ReviewAction.COMMENT, "Hm", "", "", List.of()))
                .ok());
        assertTrue(
                unpinned.calls.get(0).contains("projects/:fullpath/merge_requests/9/notes"),
                "without an address: the remote glab picks");

        Script refused = new Script().on("/approve", 1, "401 Unauthorized");
        assertFalse(CLI.prReview(
                        refused, new PrReviewArgs.Request(9, PrReviewArgs.ReviewAction.APPROVE, "", "h", "", List.of()))
                .ok());
    }

    @Test
    void pipelinesRunAgainRetryAndCancel() {
        Script s = new Script()
                .ok("/retry", "{}")
                .ok("/cancel", "{}")
                .ok("pipeline -f ref=main", "{}")
                .ok("pipelines/7", "{\"id\":7,\"ref\":\"main\"}");
        assertTrue(CLI.runRerun(s, 7, true).ok());
        assertTrue(CLI.runRerun(s, 7, false).ok());
        assertTrue(s.calls.stream().anyMatch(c -> c.contains("ref=main")), "a new pipeline on the same ref");
        assertTrue(CLI.runCancel(s, 7).ok());
        assertFalse(
                CLI.runRerun(new Script().ok("pipelines/7", "{\"id\":7}"), 7, false)
                        .ok(),
                "no ref: nothing run");
        assertFalse(CLI.runRerun(new Script(), 7, false).ok());
    }

    @Test
    void failureLogsOfAPipelineWithoutFailedJobsOrAFailingTrace() {
        assertFalse(CLI.runFailedLog(new Script().ok("scope[]=failed", "[]"), 7, new TailLines(10))
                .ok());
        assertFalse(CLI.runFailedLog(new Script(), 7, new TailLines(10)).ok());
        Script trace = new Script()
                .ok("scope[]=failed", "[{\"id\":1,\"name\":\"t\",\"stage\":\"s\",\"status\":\"failed\"}]")
                .on("jobs/1/trace", 1, "403");
        assertFalse(CLI.runFailedLog(trace, 7, new TailLines(10)).ok());
    }

    @Test
    void activityProjectAndBrowse() {
        assertEquals(GitHubService.Activity.UNKNOWN, CLI.activity(new Script()));
        assertEquals(GitHubService.Activity.YES, CLI.activity(new Script().ok("merge_requests", "[" + MR + "]")));
        assertEquals(
                GitHubService.Activity.YES,
                CLI.activity(new Script().ok("merge_requests", "[]").ok("issues", "[{\"iid\":1,\"title\":\"x\"}]")));
        assertEquals(
                GitHubService.Activity.YES,
                CLI.activity(new Script()
                        .ok("merge_requests", "[]")
                        .ok("issues", "[]")
                        .ok("pipelines", "[{\"id\":3,\"status\":\"success\"}]")));
        assertEquals(
                GitHubService.Activity.NONE,
                CLI.activity(new Script()
                        .ok("merge_requests", "[]")
                        .on("issues", 1, "403")
                        .ok("pipelines", "[]")));

        String project =
                "{\"path_with_namespace\":\"g/p\",\"default_branch\":\"main\",\"web_url\":\"https://gitlab.com/g/p\"}";
        assertEquals(
                "g/p",
                CLI.repoInfo(new Script().ok("projects/:fullpath", project), false)
                        .nameWithOwner());
        assertNull(CLI.repoInfo(new Script(), true));
        ProcessRunner.Result url = CLI.browse(new Script().ok("projects/:fullpath", project), "a.txt:3", "dev");
        assertEquals("https://gitlab.com/g/p/-/blob/dev/a.txt#L3", url.out());
        assertFalse(CLI.browse(new Script(), "a.txt:3", "dev").ok());
    }

    @Test
    void listsFailOnTheirFirstPageAndKeepEarlierPages() {
        GitHubListQuery q = GitHubListQuery.open(5);
        assertFalse(CLI.listPrs(new Script(), q).ok());
        assertFalse(CLI.listIssues(new Script(), q).ok());
        assertFalse(CLI.listRuns(new Script(), q).ok());
        assertTrue(CLI.listIssues(new Script().ok("issues", "[{\"iid\":1,\"title\":\"x\"}]"), q)
                .ok());
        assertEquals(
                1,
                CLI.listRuns(new Script().ok("pipelines", "[{\"id\":3,\"status\":\"failed\"}]"), q)
                        .runs()
                        .size());
    }
}
