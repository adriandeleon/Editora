package com.editora.github;

import java.time.Duration;
import java.util.List;

import com.editora.github.RunJobsParser.Artifact;
import com.editora.github.RunJobsParser.Job;
import com.editora.github.RunListParser.RunState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A run's jobs and artifacts read from what gh prints, tolerant of what it leaves out. */
public class RunJobsParserTest {

    public static final String JOBS = """
            {"jobs":[
              {"completedAt":"2026-12-03T10:03:07Z","conclusion":"failure","databaseId":144731905311,"name":"Build & Test (JDK 25)",
               "startedAt":"2026-12-03T10:00:00Z","status":"completed","steps":[],"url":"https://github.com/o/r/actions/runs/1/job/144731905311"},
              {"completedAt":"","conclusion":"","databaseId":144731905312,"name":"Lint","startedAt":"2026-12-03T10:00:05Z",
               "status":"in_progress","steps":[],"url":"https://github.com/o/r/actions/runs/1/job/144731905312"},
              {"completedAt":"","conclusion":"","databaseId":0,"name":"no id","status":"queued"},
              {"conclusion":"","databaseId":7,"name":"Package","status":"queued"}
            ]}""";

    @Test
    void jobs() {
        List<Job> jobs = RunJobsParser.jobs(JOBS);
        assertEquals(
                List.of("Build & Test (JDK 25)", "Lint", "Package"),
                jobs.stream().map(Job::name).toList(),
                "no id: left out");
        Job build = jobs.get(0);
        assertEquals(144731905311L, build.id(), "a long: job ids pass Integer.MAX_VALUE");
        assertEquals(RunState.FAILURE, build.state());
        assertEquals(Duration.ofSeconds(187), build.duration());
        assertEquals(RunState.RUNNING, jobs.get(1).state());
        assertNull(jobs.get(1).duration(), "still running");
        assertNull(jobs.get(2).duration(), "never started");
        assertEquals(List.of(), RunJobsParser.jobs("not json"));
        assertEquals(List.of(), RunJobsParser.jobs(null));
    }

    @Test
    void artifacts() {
        List<Artifact> artifacts = RunJobsParser.artifacts("""
                {"total_count":3,"artifacts":[
                  {"id":11,"name":"test-reports","size_in_bytes":2310239,"expired":false},
                  {"id":12,"name":"old-dist","size_in_bytes":99,"expired":true},
                  {"id":13,"name":"","size_in_bytes":1}
                ]}""");
        assertEquals(
                List.of(new Artifact(11, "test-reports", 2310239, false), new Artifact(12, "old-dist", 99, true)),
                artifacts,
                "a nameless one: left out");
        assertEquals(List.of(), RunJobsParser.artifacts("{\"total_count\":0,\"artifacts\":[]}"));
        assertEquals(List.of(), RunJobsParser.artifacts("<html>"));
    }

    @Test
    void shortDurations() {
        assertEquals("45s", RunJobsParser.shortDuration(Duration.ofSeconds(45)));
        assertEquals("3m 07s", RunJobsParser.shortDuration(Duration.ofSeconds(187)));
        assertEquals("1h 02m", RunJobsParser.shortDuration(Duration.ofMinutes(62)));
    }
}
