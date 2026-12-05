package com.editora.github;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What glab is asked for a pipeline's jobs, one job's log and the jobs' artifacts, how GitLab's jobs answer is read,
 * and that a downloaded archive is unpacked only inside its folder.
 */
public class GlabCliRunJobsTest {

    /** A pipeline's jobs answer: a failed job with an archive, a passed one whose archive expired, one still queued. */
    public static final String JOBS = """
            [{"id":501,"name":"test","stage":"test","status":"failed",
              "started_at":"2026-01-01T10:00:00.000Z","finished_at":"2026-01-01T10:03:07.000Z",
              "web_url":"https://gitlab.example.com/g/p/-/jobs/501",
              "artifacts_file":{"filename":"artifacts.zip","size":2048},
              "artifacts":[{"file_type":"archive","size":2048,"filename":"artifacts.zip"},
                           {"file_type":"trace","size":99,"filename":"job.log"}],
              "artifacts_expire_at":"2999-01-01T00:00:00.000Z"},
             {"id":500,"name":"build","stage":"build","status":"success",
              "started_at":"2026-01-01T09:58:00.000Z","finished_at":"2026-01-01T09:59:00.000Z",
              "artifacts_file":{"filename":"artifacts.zip","size":9},
              "artifacts_expire_at":"2020-01-01T00:00:00.000Z"},
             {"id":502,"name":"deploy","stage":"deploy","status":"created",
              "artifacts":[{"file_type":"trace","size":1}]}]
            """;

    /** Answers every call with {@code out}; writes {@code bytes} for a download; records the calls. */
    private static final class Script implements ForgeCli.Calls {
        final List<String> calls = new ArrayList<>();
        final String out;
        byte[] bytes = new byte[0];
        int exit;

        Script(String out) {
            this.out = out;
        }

        @Override
        public @Nullable Path dir() {
            return null;
        }

        @Override
        public ProcessRunner.Result logged(Duration timeout, String... args) {
            calls.add(String.join(" ", args));
            return new ProcessRunner.Result(exit, out, exit == 0 ? "" : out);
        }

        @Override
        public ProcessRunner.Result silent(Duration timeout, String... args) {
            return logged(timeout, args);
        }

        @Override
        public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
            calls.add(String.join(" ", args));
            out.lines().forEach(tail::add);
            return new ProcessRunner.Result(exit, "", "");
        }

        @Override
        public ProcessRunner.Result invoke(Duration timeout, GhInvocation invocation) {
            throw new AssertionError("not asked");
        }

        @Override
        public ProcessRunner.Result toFile(Duration timeout, Path to, String... args) {
            calls.add(String.join(" ", args));
            try {
                Files.write(to, bytes);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            return new ProcessRunner.Result(exit, "", exit == 0 ? "" : "glab: 404 Not Found");
        }

        @Override
        public boolean cancelled() {
            return false;
        }
    }

    @Test
    void theJobsAnswerIsReadAsARunsJobs() {
        List<RunJobsParser.Job> jobs = GlabJson.runJobs(JOBS);
        assertEquals(3, jobs.size());
        RunJobsParser.Job test = jobs.get(0);
        assertEquals(501, test.id());
        assertEquals("test (test)", test.name());
        assertTrue(test.state().failed());
        assertEquals(Duration.ofSeconds(187), test.duration());
        assertEquals("https://gitlab.example.com/g/p/-/jobs/501", test.url());
        assertEquals(RunListParser.RunState.SUCCESS, jobs.get(1).state());
        assertNull(jobs.get(2).duration(), "not started");
        assertTrue(jobs.get(2).state().active(), "created is queued");
        assertEquals(List.of(), GlabJson.runJobs("not json"));
    }

    @Test
    void theArtifactsAreTheJobsArchivesAndAnExpiredOneIsMarked() {
        List<RunJobsParser.Artifact> artifacts =
                GlabJson.pipelineArtifacts(JOBS, Instant.parse("2026-06-01T00:00:00Z"));
        assertEquals(
                List.of(
                        new RunJobsParser.Artifact(501, "test", 2048, false),
                        new RunJobsParser.Artifact(500, "build", 9, true)),
                artifacts,
                "a job with only its log kept has no archive to download");
        // An archive listed only among `artifacts`, with no expiry, never expires.
        assertEquals(
                List.of(new RunJobsParser.Artifact(7, "pkg", 5, false)),
                GlabJson.pipelineArtifacts(
                        "[{\"id\":7,\"name\":\"pkg\",\"artifacts\":[{\"file_type\":\"archive\",\"size\":5}]}]",
                        Instant.now()));
    }

    @Test
    void glabIsAskedForThePipelinesJobsAJobsLogAndItsArchive(@TempDir Path tmp) throws IOException {
        GlabCli cli = GlabCli.INSTANCE;
        assertTrue(cli.supportsRunJobs());

        Script jobs = new Script(JOBS);
        GitHubService.JobsResult j = cli.runJobs(jobs, 77);
        assertTrue(j.ok());
        assertEquals(3, j.jobs().size());
        assertEquals(List.of("api projects/:fullpath/pipelines/77/jobs?per_page=100&page=1"), jobs.calls);

        Script log = new Script("line 1\nline 2\n");
        GitHubService.RunLogResult l = cli.jobLog(log, 501, new TailLines(10));
        assertTrue(l.ok());
        assertEquals(List.of("line 1", "line 2"), l.lines());
        assertEquals(List.of("api projects/:fullpath/jobs/501/trace"), log.calls);

        Script artifacts = new Script(JOBS);
        assertEquals(2, cli.runArtifacts(artifacts, 77).artifacts().size());
        assertEquals(List.of("api projects/:fullpath/pipelines/77/jobs?per_page=100&page=1"), artifacts.calls);

        Script download = new Script("");
        download.bytes = Files.readAllBytes(
                ArtifactZipTest.zip(tmp.resolve("src.zip"), Map.of("reports/junit.xml", "<testsuite/>")));
        Path into = tmp.resolve("chosen/test");
        ProcessRunner.Result r =
                cli.downloadArtifact(download, 77, new RunJobsParser.Artifact(501, "test", 9, false), into);
        assertTrue(r.ok(), r.message());
        assertEquals(List.of("api projects/:fullpath/jobs/501/artifacts"), download.calls, "by job id, never by name");
        assertEquals("<testsuite/>", Files.readString(into.resolve("reports/junit.xml")));
        try (var left = Files.list(tmp.resolve("chosen"))) {
            assertEquals(List.of(into), left.toList(), "the downloaded archive is deleted");
        }
    }

    @Test
    void aJobsListLongerThanAPageIsReadToItsEnd() {
        StringBuilder page = new StringBuilder("[");
        for (int i = 1; i <= 100; i++) {
            page.append(i > 1 ? "," : "")
                    .append("{\"id\":")
                    .append(i)
                    .append(",\"name\":\"j")
                    .append(i)
                    .append("\"}");
        }
        Script full = new Script(page.append(']').toString());
        GitHubService.JobsResult j = GlabCli.INSTANCE.runJobs(full, 5);
        assertEquals(1000, j.jobs().size(), "every page full: read up to the cap");
        assertEquals(10, full.calls.size());
        assertEquals("api projects/:fullpath/pipelines/5/jobs?per_page=100&page=10", full.calls.get(9));
    }

    @Test
    void anArchiveThatWouldLeaveItsFolderIsRefusedAndNothingIsWritten(@TempDir Path tmp) throws IOException {
        Script download = new Script("");
        download.bytes = Files.readAllBytes(ArtifactZipTest.zip(
                tmp.resolve("evil.zip"), new java.util.LinkedHashMap<>(Map.of("../../escaped.txt", "pwned"))));
        Path into = tmp.resolve("chosen/test");
        ProcessRunner.Result r = GlabCli.INSTANCE.downloadArtifact(
                download, 77, new RunJobsParser.Artifact(501, "test", 9, false), into);
        assertFalse(r.ok());
        assertTrue(r.message().contains("outside the folder"), r.message());
        assertFalse(Files.exists(tmp.resolve("escaped.txt")));
        assertFalse(Files.exists(into), "nothing unpacked");
        try (var left = Files.list(tmp.resolve("chosen"))) {
            assertEquals(List.of(), left.toList(), "the downloaded archive is deleted");
        }
    }

    @Test
    void aFailedDownloadIsReportedAndAJobNameIsNeverAnArgument(@TempDir Path tmp) {
        Script refused = new Script("");
        refused.exit = 1;
        ProcessRunner.Result r = GlabCli.INSTANCE.downloadArtifact(
                refused, 77, new RunJobsParser.Artifact(501, "--repo=evil/x", 9, false), tmp.resolve("x"));
        assertFalse(r.ok());
        assertTrue(r.message().contains("404"), r.message());
        assertEquals(List.of("api projects/:fullpath/jobs/501/artifacts"), refused.calls);

        Script none = new Script("");
        assertFalse(GlabCli.INSTANCE
                .downloadArtifact(none, 77, new RunJobsParser.Artifact(0, "test", 9, false), tmp.resolve("x"))
                .ok());
        assertFalse(
                GlabCli.INSTANCE
                        .downloadArtifact(none, 77, "test", tmp.resolve("x"))
                        .ok(),
                "never by name");
        assertEquals(List.of(), none.calls, "glab was not run");
    }
}
