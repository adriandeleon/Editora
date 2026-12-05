package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.github.Forge;
import com.editora.github.GitHubListQuery;
import com.editora.github.GitHubService;
import com.editora.github.GitHubService.AuthState;
import com.editora.github.GitHubService.Availability;
import com.editora.github.PrLineDraft;
import com.editora.github.PrReviewArgs;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GitHubService} for GitLab against an offline stand-in for {@code glab} (a shell script that logs every call
 * and answers the REST endpoints Editora asks for; nothing touches the network): the sign-in it reads, the lists it
 * pages, the checks of the branch's merge request, the calls of a review, and a pipeline's failure log. The argument
 * shapes were checked against glab 1.134 itself.
 */
@Tag("fx")
class GitLabServiceFxTest {

    private static final String MR = "{\"iid\":9,\"title\":\"Fix\",\"state\":\"opened\",\"source_branch\":\"fix\","
            + "\"target_branch\":\"main\",\"author\":{\"username\":\"alice\"},"
            + "\"web_url\":\"https://gitlab.example.com/g/p/-/merge_requests/9\","
            + "\"diff_refs\":{\"base_sha\":\"b1\",\"start_sha\":\"s1\",\"head_sha\":\"h1\"},"
            + "\"head_pipeline\":{\"id\":77}}";

    private static final String FAKE_GLAB = """
            #!/bin/sh
            D="$(dirname "$0")"
            printf '%s\\n' "$*" >> "$D/glab.log"
            if [ "$1" = "--version" ]; then echo "glab 1.134.0 (test stand-in)"; exit 0; fi
            if [ "$1 $2" = "auth status" ]; then cat "$D/auth.json"; if [ -f "$D/auth.fails" ]; then exit 1; fi; exit 0; fi
            if [ "$1 $2" = "mr checkout" ]; then echo "switched"; exit 0; fi
            if [ "$1" = "api" ]; then
              case "$*" in
                *body=@-*|*--input*) cat >> "$D/stdin.log"; printf '\\n---\\n' >> "$D/stdin.log";;
              esac
              case "$*" in
                *"/approve"*) echo '{"id":1}';;
                *"/discussions"*) echo '{"id":"d1","notes":[]}';;
                *"/notes"*) echo '{"id":2,"body":"x"}';;
                *"merge_requests/9/diffs"*) printf '%s\\n' '[{"old_path":"A.java","new_path":"A.java","diff":"@@ -1,2 +1,2 @@\\n a\\n-b\\n+c\\n"}]';;
                *"merge_requests/9"*) cat "$D/mr.json";;
                *"merge_requests"*"&page=1"*) cat "$D/page1.json";;
                *"merge_requests"*"&page=2"*) cat "$D/page2.json";;
                *"merge_requests"*) printf '[%s]' "$(cat "$D/mr.json")";;
                *"pipelines/78/jobs"*) cat "$D/jobs78.json";;
                *"jobs/501/artifacts"*) cat "$D/artifacts.zip";;
                *"pipelines/77/jobs?per_page=100&scope"*) printf '%s\\n' '[{"id":501,"name":"test","stage":"test","status":"failed"},{"id":502,"name":"lint","stage":"test","status":"failed","allow_failure":true}]';;
                *"pipelines/77/jobs"*) printf '%s\\n' '[{"id":501,"name":"test","stage":"test","status":"failed","web_url":"https://gitlab.example.com/g/p/-/jobs/501"},{"id":500,"name":"build","stage":"build","status":"success"}]';;
                *"jobs/"*"/trace"*) echo "log of $*"; echo "ERROR: boom";;
                *) echo '[]';;
              esac
              exit 0
            fi
            echo "unexpected: $*" >&2; exit 2
            """;

    private Path dir;
    private GitHubService service;

    @BeforeEach
    void setUp() throws Exception {
        Assumptions.assumeFalse(GitTestRepo.windows(), "the glab stand-in is a POSIX shell script");
        FxTestSupport.bootToolkit();
        dir = Files.createTempDirectory("editora-glab-service").toRealPath();
        Path glab = Files.writeString(dir.resolve("glab"), FAKE_GLAB);
        assertTrue(glab.toFile().setExecutable(true));
        Files.writeString(
                dir.resolve("auth.json"),
                "{\"hosts\":[{\"host\":\"gitlab.example.com\",\"state\":\"success\",\"user\":\"alice\","
                        + "\"token_source\":\"keyring\"}]}");
        Files.writeString(dir.resolve("mr.json"), MR);
        service = new GitHubService(Forge.GITLAB);
        assertTrue(service.setCommand(glab.toString()));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (service != null) {
            service.shutdown();
        }
        if (dir != null) {
            try (var paths = Files.walk(dir)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    @Test
    void readsTheSignInFromGlab() throws Exception {
        Availability a = detect();
        assertTrue(a.ready());
        assertEquals(AuthState.SIGNED_IN, a.auth());
        assertEquals(List.of("gitlab.example.com"), a.hosts());
        assertEquals("alice", a.account("gitlab.example.com"));
        assertTrue(logged("auth status --all --output json"));
    }

    @Test
    void anInstanceThatCannotBeReachedIsUnverifiedNotSignedOut() throws Exception {
        Files.writeString(
                dir.resolve("auth.json"),
                "{\"hosts\":[{\"host\":\"gitlab.com\",\"state\":\"error\",\"error\":\"dial tcp: i/o timeout\","
                        + "\"token_source\":\"keyring\"}]}");
        Files.writeString(dir.resolve("auth.fails"), "1"); // glab exits 1 when a check failed, the JSON still printed
        Availability a = detect();
        assertEquals(AuthState.UNVERIFIED, a.auth());
        assertTrue(a.ready(), "offline at startup must not disable the integration");
    }

    @Test
    void noInstancesIsSignedOut() throws Exception {
        Files.writeString(dir.resolve("auth.json"), "no GitLab instances have been authenticated with glab");
        Files.writeString(dir.resolve("auth.fails"), "1");
        assertEquals(AuthState.SIGNED_OUT, detect().auth());
    }

    @Test
    void listsPageUntilTheLimit() throws Exception {
        StringBuilder page1 = new StringBuilder("[");
        for (int i = 1; i <= 100; i++) {
            page1.append(i > 1 ? "," : "").append("{\"iid\":").append(i).append(",\"title\":\"t\"}");
        }
        Files.writeString(dir.resolve("page1.json"), page1.append(']').toString());
        Files.writeString(dir.resolve("page2.json"), "[{\"iid\":101,\"title\":\"t\"},{\"iid\":102,\"title\":\"t\"}]");
        CompletableFuture<GitHubService.PrListResult> got = new CompletableFuture<>();
        service.listPrs(dir, new GitHubListQuery(GitHubListQuery.State.OPEN, false, 150), got::complete);
        GitHubService.PrListResult res = got.get(20, TimeUnit.SECONDS);
        assertTrue(res.ok());
        assertEquals(102, res.prs().size(), "the second page was short: there is no third");
        assertTrue(logged("per_page=100&page=2"));
        assertFalse(logged("page=3"));
    }

    @Test
    void theBranchsChecksAreItsHeadPipelinesJobs() throws Exception {
        CompletableFuture<GitHubService.BranchChecks> got = new CompletableFuture<>();
        service.branchChecks(dir, got::complete);
        GitHubService.BranchChecks checks = got.get(20, TimeUnit.SECONDS);
        assertTrue(checks.ok(), checks.error());
        assertNotNull(checks.pr());
        assertEquals(9, checks.pr().number());
        assertEquals(2, checks.runs().size());
        assertEquals("fail", checks.runs().get(0).bucket());
        assertTrue(logged("-F source_branch=:branch"), "glab fills the checked-out branch in");
    }

    @Test
    void aReviewSendsItsDraftsThenItsBodyThenTheApproval() throws Exception {
        PrLineDraft draft = new PrLineDraft("d", "A.java", false, 1, 1, "Rename a");
        PrReviewArgs.Request request = new PrReviewArgs.Request(
                9,
                PrReviewArgs.ReviewAction.APPROVE,
                "Looks good",
                "h1",
                "https://gitlab.example.com/g/p/-/merge_requests/9",
                List.of(draft));
        CompletableFuture<ProcessRunner.Result> got = new CompletableFuture<>();
        service.prReview(dir, request, got::complete);
        ProcessRunner.Result r = got.get(20, TimeUnit.SECONDS);
        assertTrue(r.ok(), r.message());

        List<String> calls = Files.readAllLines(dir.resolve("glab.log"));
        int discussion = indexOf(calls, "/discussions --input -");
        int note = indexOf(calls, "/notes -F body=@-");
        int approve = indexOf(calls, "/approve -f sha=h1");
        assertTrue(discussion >= 0 && discussion < note && note < approve, String.join("\n", calls));
        assertTrue(calls.get(discussion).contains("--hostname gitlab.example.com"), "the merge request's own instance");
        assertTrue(calls.get(discussion).contains("projects/g%2Fp/merge_requests/9"));
        String stdin = Files.readString(dir.resolve("stdin.log"));
        assertTrue(
                stdin.contains("\"old_line\":1") && stdin.contains("\"new_line\":1"),
                "an unchanged line names both sides: " + stdin);
        assertTrue(stdin.contains("Looks good"));
    }

    @Test
    void aReviewOfAHeadThatMovedSendsNothing() throws Exception {
        PrReviewArgs.Request request = new PrReviewArgs.Request(
                9,
                PrReviewArgs.ReviewAction.COMMENT,
                "Hm",
                "old-head",
                "https://gitlab.example.com/g/p/-/merge_requests/9",
                List.of(new PrLineDraft("d", "A.java", false, 2, 2, "x")));
        CompletableFuture<ProcessRunner.Result> got = new CompletableFuture<>();
        service.prReview(dir, request, got::complete);
        ProcessRunner.Result r = got.get(20, TimeUnit.SECONDS);
        assertFalse(r.ok());
        assertTrue(r.message().contains("new commits"), r.message());
        assertFalse(logged("/discussions --input"), "no comment lands on lines of another head");
        assertFalse(logged("/notes"));
    }

    @Test
    void aPipelinesFailureLogIsItsFailedJobsTraces() throws Exception {
        CompletableFuture<GitHubService.RunLogResult> got = new CompletableFuture<>();
        service.runFailedLog(dir, 77, got::complete);
        GitHubService.RunLogResult log = got.get(20, TimeUnit.SECONDS);
        assertTrue(log.ok(), log.error());
        assertTrue(log.lines().stream().anyMatch(l -> l.contains("jobs/501/trace")));
        assertFalse(logged("jobs/502/trace"), "a job allowed to fail did not fail the pipeline");
    }

    @Test
    void aChecksJobLinkFetchesThatJobsLog() throws Exception {
        long id = Forge.GITLAB.cli().logIdOfCheck("https://gitlab.example.com/g/p/-/jobs/501");
        CompletableFuture<GitHubService.RunLogResult> got = new CompletableFuture<>();
        service.runFailedLog(dir, id, got::complete);
        GitHubService.RunLogResult log = got.get(20, TimeUnit.SECONDS);
        assertTrue(log.ok(), log.error());
        assertTrue(logged("jobs/501/trace"));
        assertFalse(logged("pipelines/"), "no pipeline was looked up for one job's log");
    }

    @Test
    void aJobsArchiveIsDownloadedByItsIdAndUnpackedIntoItsFolder() throws Exception {
        Files.writeString(dir.resolve("jobs78.json"), com.editora.github.GlabCliRunJobsTest.JOBS);
        byte[] binary = new byte[256];
        for (int i = 0; i < binary.length; i++) {
            binary[i] = (byte) i;
        }
        Path zip = dir.resolve("artifacts.zip");
        try (var z = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
            z.putNextEntry(new java.util.zip.ZipEntry("reports/junit.xml"));
            z.write("<testsuite/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            z.putNextEntry(new java.util.zip.ZipEntry("bin/all-bytes"));
            z.write(binary);
        }

        CompletableFuture<GitHubService.ArtifactsResult> listed = new CompletableFuture<>();
        service.runArtifacts(dir, 78, listed::complete);
        GitHubService.ArtifactsResult artifacts = listed.get(20, TimeUnit.SECONDS);
        assertTrue(artifacts.ok(), artifacts.error());
        assertEquals(2, artifacts.artifacts().size());
        assertTrue(logged("api projects/:fullpath/pipelines/78/jobs?per_page=100&page=1"));

        Path into = Files.createDirectories(dir.resolve("chosen")).resolve("test");
        CompletableFuture<ProcessRunner.Result> got = new CompletableFuture<>();
        service.downloadArtifact(dir, 78, artifacts.artifacts().get(0), into, got::complete);
        ProcessRunner.Result r = got.get(20, TimeUnit.SECONDS);
        assertTrue(r.ok(), r.message());
        assertTrue(logged("api projects/:fullpath/jobs/501/artifacts"));
        assertEquals("<testsuite/>", Files.readString(into.resolve("reports/junit.xml")));
        assertEquals(
                java.util.Arrays.toString(binary),
                java.util.Arrays.toString(Files.readAllBytes(into.resolve("bin/all-bytes"))),
                "the archive's bytes reached the file unchanged");
        try (var left = Files.list(dir.resolve("chosen"))) {
            assertEquals(List.of(into), left.toList(), "the downloaded archive is deleted");
        }
    }

    @Test
    void theDiffIsReadFromTheApi() throws Exception {
        CompletableFuture<GitHubService.DiffResult> got = new CompletableFuture<>();
        service.prDiff(dir, 9, got::complete);
        GitHubService.DiffResult diff = got.get(20, TimeUnit.SECONDS);
        assertTrue(diff.ok(), diff.error());
        assertEquals(1, diff.files().size());
        assertEquals(1, diff.files().get(0).additions());
    }

    private Availability detect() throws Exception {
        CompletableFuture<Availability> got = new CompletableFuture<>();
        service.detect(got::complete);
        return got.get(20, TimeUnit.SECONDS);
    }

    private boolean logged(String needle) throws Exception {
        Path log = dir.resolve("glab.log");
        return Files.exists(log) && Files.readAllLines(log).stream().anyMatch(l -> l.contains(needle));
    }

    private static int indexOf(List<String> lines, String needle) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(needle)) {
                return i;
            }
        }
        return -1;
    }
}
