package com.editora;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code scripts/perf-ab.sh} gives the find mode a pre-sized heap and every other mode the packaged app's 64 MB. From
 * 64 MB the find probe's ' ' query (a ~250 MB result) took ~375 or ~560 ms at random on the same code, depending on
 * when G1 grew the heap, and the nightly A/B flagged an unchanged SearchMatcher (issue #1860).
 */
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "perf-ab.sh is a bash script; it runs on Linux and macOS")
class PerfAbScriptTest {

    @Test
    void findRunsWithAPreSizedHeapAndTheRestAsThePackagedApp() throws Exception {
        assertEquals("-Xms2g", probeHeap("find"));
        for (String mode : new String[] {"typing", "scroll", "idle", "hl", "open", "memory", "save", "bare"}) {
            assertEquals("-Xms64m", probeHeap(mode), mode);
        }
    }

    /** Runs the script's {@code probe_heap} function alone: the script itself builds two trees. */
    private static String probeHeap(String mode) throws Exception {
        Path script = Path.of("scripts/perf-ab.sh");
        assertTrue(Files.isRegularFile(script), "Run from the Maven project root");
        Process p = new ProcessBuilder(
                        "bash",
                        "-c",
                        "eval \"$(sed -n '/^probe_heap() {/,/^}/p' \"$0\")\" && probe_heap \"$1\"",
                        script.toString(),
                        mode)
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        assertTrue(p.waitFor(30, TimeUnit.SECONDS), "bash did not finish");
        assertEquals(0, p.exitValue(), "probe_heap " + mode + ": " + out);
        return out;
    }
}
