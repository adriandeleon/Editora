package com.editora;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The perf budgets and the A/B probe repeat a frozen Java file, not a live source file: they read
 * {@code EditorBuffer.java}, and splitting it into helpers halved it, which moved every typing, open, find and
 * highlight number in the nightly trend with no change to the code measured (core editor review 2026-11-29, finding
 * 27).
 */
@Tag("guard")
class PerfFixtureTest {

    private static final Path FIXTURE = Path.of("src/perf/fixtures/EditorBuffer-v0.29.0.java.txt");

    @Test
    void thePerfInputIsAFrozenFileTheProbeAndTheBudgetsShare() throws Exception {
        assertTrue(Files.isRegularFile(FIXTURE), FIXTURE + " is the probe's input");
        assertTrue(Files.readAllLines(FIXTURE).size() > 6000, "v0.29.0's EditorBuffer.java, whole");
        assertNotEquals(
                Files.readString(Path.of("src/main/java/com/editora/editor/EditorBuffer.java")),
                Files.readString(FIXTURE),
                "a copy, so the live file can change");
        String probe = Files.readString(Path.of("src/perf/java/com/editora/ui/PerfProbe.java"));
        String budgets = Files.readString(Path.of("src/test/java/com/editora/ui/PerfBudgetFxTest.java"));
        assertTrue(!probe.contains("\"editor/EditorBuffer.java\""), "the probe reads the fixture");
        assertTrue(!budgets.contains("\"editor/EditorBuffer.java\""), "and so do the budgets");
        assertTrue(Files.readString(Path.of("scripts/perf-ab.sh")).contains("-Dprobe.fixture="));
    }
}
