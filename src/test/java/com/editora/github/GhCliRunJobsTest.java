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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What gh is asked for a run's jobs, a job's log and a run's artifacts, and that GitLab's client has none yet. */
class GhCliRunJobsTest {

    /** Answers every call with {@code out}; records the calls. */
    private static final class Script implements ForgeCli.Calls {
        final List<String> calls = new ArrayList<>();
        final String out;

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
            return new ProcessRunner.Result(0, out, "");
        }

        @Override
        public ProcessRunner.Result silent(Duration timeout, String... args) {
            return logged(timeout, args);
        }

        @Override
        public ProcessRunner.Result tail(Duration timeout, TailLines tail, String... args) {
            calls.add(String.join(" ", args));
            out.lines().forEach(tail::add);
            return new ProcessRunner.Result(0, "", "");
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

    @Test
    void ghIsAskedForJobsALogAndArtifacts() {
        assertTrue(GhCli.INSTANCE.supportsRunJobs());
        Script jobs = new Script(RunJobsParserTest.JOBS);
        GitHubService.JobsResult j = GhCli.INSTANCE.runJobs(jobs, 47242704969L);
        assertTrue(j.ok());
        assertEquals(3, j.jobs().size());
        assertEquals(List.of("run view 47242704969 --json jobs"), jobs.calls);

        Script log = new Script("line 1\nline 2\n");
        GitHubService.RunLogResult l = GhCli.INSTANCE.jobLog(log, 144731905311L, new TailLines(10));
        assertEquals(List.of("line 1", "line 2"), l.lines());
        assertEquals(List.of("run view --job 144731905311 --log"), log.calls);

        Script artifacts = new Script("{\"artifacts\":[{\"id\":1,\"name\":\"reports\",\"size_in_bytes\":5}]}");
        assertEquals(1, GhCli.INSTANCE.runArtifacts(artifacts, 9).artifacts().size());
        assertEquals(List.of("api repos/{owner}/{repo}/actions/runs/9/artifacts?per_page=100"), artifacts.calls);

        Script download = new Script("");
        assertTrue(GhCli.INSTANCE
                .downloadArtifact(download, 9, "reports", Path.of("/tmp/x/reports"))
                .ok());
        assertEquals(List.of("run download 9 -n reports -D " + Path.of("/tmp/x/reports")), download.calls);
    }

    @Test
    void anArtifactNameIsNeverReadAsAnOption() {
        Script s = new Script("");
        assertFalse(GhCli.INSTANCE
                .downloadArtifact(s, 9, "--repo=evil/x", Path.of("/tmp/x"))
                .ok());
        assertEquals(List.of(), s.calls, "gh was not run");
    }

    @Test
    void gitLabHasNoJobsOrArtifactsYet() {
        assertFalse(GlabCli.INSTANCE.supportsRunJobs());
        assertFalse(GlabCli.INSTANCE.runJobs(new Script(""), 1).ok());
        assertFalse(GlabCli.INSTANCE.runArtifacts(new Script(""), 1).ok());
    }
}
