package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The screenshot scripts the repo ships all parse (DOCS-18), and the parser says which line is wrong. */
class ShotScriptTest {

    @Test
    void everyShippedScriptParses() throws Exception {
        Path root = Path.of("scripts/screenshots");
        List<Path> scripts;
        try (Stream<Path> files = Files.walk(root)) {
            scripts = files.filter(p -> p.toString().endsWith(".txt")).sorted().toList();
        }
        assertTrue(scripts.size() >= 40, "the website's scripts are under " + root + ": " + scripts.size());
        int shots = 0;
        for (Path script : scripts) {
            List<ShotScript.Step> steps;
            try {
                steps = ShotScript.parse(Files.readAllLines(script), null);
            } catch (IllegalArgumentException e) {
                throw new AssertionError(script + ": " + e.getMessage(), e);
            }
            long pictures = steps.stream()
                    .filter(s -> s.op().startsWith("shot") || s.op().startsWith("winshot"))
                    .count();
            assertTrue(pictures > 0, script + " takes no picture");
            assertTrue(steps.stream().anyMatch(s -> s.op().equals("start")), script + " never starts the window");
            shots += (int) pictures;
        }
        assertTrue(shots >= 100, "pictures across the scripts: " + shots);
    }

    /**
     * A debugger picture waits for the session to stop: after {@code run debug.start} or {@code run debug.continue},
     * a {@code waittext} comes before the next picture. On the 2026-11-22 retake, fixed waits ran out first and six
     * guide pictures showed only the editor, with no error.
     */
    @Test
    void debuggerPicturesWaitForTheSessionToStop() throws Exception {
        Path root = Path.of("scripts/screenshots");
        List<Path> scripts;
        try (Stream<Path> files = Files.walk(root)) {
            scripts = files.filter(p -> p.toString().endsWith(".txt")).sorted().toList();
        }
        int checked = 0;
        for (Path script : scripts) {
            boolean pending = false;
            for (ShotScript.Step step : ShotScript.parse(Files.readAllLines(script), null)) {
                if (step.op().equals("run")
                        && (step.arg().equals("debug.start") || step.arg().equals("debug.continue"))) {
                    pending = true;
                    checked++;
                } else if (step.op().equals("waittext")) {
                    pending = false;
                } else if (pending && (step.op().startsWith("shot") || step.op().startsWith("winshot"))) {
                    throw new AssertionError(script + " line " + step.line()
                            + ": a picture after the debugger starts or continues, with no waittext before it");
                }
            }
        }
        assertTrue(checked >= 5, "debugger steps checked: " + checked);
    }

    @Test
    void variablesExpandAndCommentsAreSkipped() {
        List<ShotScript.Step> steps = ShotScript.parse(
                List.of("# a comment", "#@ trust none", "", "open ${workspace}/a.txt 3", "shot ${out}/a${suffix}.png"),
                Map.of("workspace", "/w", "out", "/o", "suffix", ".dark"));

        assertEquals(
                List.of(new ShotScript.Step(4, "open", "/w/a.txt 3"), new ShotScript.Step(5, "shot", "/o/a.dark.png")),
                steps);
    }

    @Test
    void aBadLineFailsWithItsNumber() {
        assertEquals("line 2: unknown op 'shoot'", message("start", "shoot x.png"));
        assertTrue(message("start", "key NOPE").startsWith("line 2: "), "a key that is no KeyCode");
        assertTrue(message("size 900", "start").startsWith("line 1: 'size' takes at least 2"));
        assertTrue(message("wait soon").startsWith("line 1: "), "a wait that is no number");
        assertEquals("line 1: unknown variable ${scratch}", message("open ${scratch}/a"));
        assertTrue(message("shot a.png 0 0 10").startsWith("line 1: "), "a crop needs all four numbers");
        assertTrue(message("waittext Suspended (in").startsWith("line 1: "), "a waittext that is no regex");
    }

    @Test
    void theAdeLinesAreCheckedBeforeTheWindowExists() {
        assertEquals(
                4,
                ShotScript.parse(
                                List.of(
                                        "adestart /w|yes|fix-it|Fix the test",
                                        "adewait NEEDS_YOU ^Fix",
                                        "adeopen ^Fix",
                                        "adepane diff"),
                                null)
                        .size());
        assertTrue(message("adestart /w|maybe||Fix").startsWith("line 1: "), "worktree is yes or no");
        assertTrue(message("adestart /w|yes|Fix").startsWith("line 1: "), "four fields");
        assertTrue(message("adewait BUSY ^Fix").startsWith("line 1: "), "a status the catalog has");
        assertTrue(message("adewait DONE").startsWith("line 1: 'adewait' takes at least 2"), "and a title");
        assertTrue(message("adepane nope").startsWith("line 1: "), "a pane the window has");
        assertEquals(
                5,
                ShotScript.parse(
                                List.of(
                                        "adefakepr",
                                        "adepr DRAFT 44 pending ^Fix",
                                        "adeprnumber 45 ^Fix",
                                        "adestatus WORKING unread ^Fix",
                                        "adeready ^Fix"),
                                null)
                        .size());
        assertTrue(message("adepr OPENED 4 pass ^Fix").startsWith("line 1: "), "a state the row draws");
        assertTrue(message("adepr OPEN four pass ^Fix").startsWith("line 1: "), "a number");
        assertTrue(message("adepr OPEN 4 green ^Fix").startsWith("line 1: "), "a check bucket");
        assertTrue(message("adestatus DONE seen ^Fix").startsWith("line 1: "), "read or unread");
    }

    private static String message(String... lines) {
        return assertThrows(IllegalArgumentException.class, () -> ShotScript.parse(List.of(lines), null))
                .getMessage();
    }
}
