package com.editora;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A test does not throw away the answer of a bounded wait. {@code Await.holdsWithin(cond, 2 s);} followed by an
 * assert of {@code cond} is a guessed sleep: on a loaded runner the work lands after the deadline, the wait gives up
 * quietly and the assert fails as a flake. That pattern was behind most of the flakes found in the December 2026
 * sweep. Wait for something that must happen with the throwing form ({@code Await.until}, {@code OnFx.until},
 * {@code PulseChecks.until}/{@code untilOnFx}, {@code EventuallyFx.until}/{@code untilOnFx}), which waits the default
 * timeout and names what never came. Check that something does not happen with a witness that the work finished,
 * or, failing one, {@code assertFalse(holdsWithin(...))}.
 *
 * <p>This fails on a statement that starts with a call to any {@code holds…Within} helper, so its boolean is unused.
 */
@Tag("guard")
class NoDiscardedWaitInTestsTest {

    private static final Pattern DISCARDED = Pattern.compile("^\\s*(?:\\w+\\s*\\.\\s*)?holds\\w*Within\\s*\\(");

    /**
     * The lines of {@code lines} that start a statement with a bounded wait, as {@code name:line: text}. A line
     * that starts with the call continues the statement above it (an {@code assertTrue(} argument, a
     * {@code return}) unless the code line before it ends a statement or opens a block.
     */
    static List<String> discardedWaitsIn(String name, List<String> lines) {
        List<String> found = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (DISCARDED.matcher(lines.get(i)).find() && startsAStatement(lines, i)) {
                found.add(name + ":" + (i + 1) + ": " + lines.get(i).strip());
            }
        }
        return found;
    }

    private static boolean startsAStatement(List<String> lines, int index) {
        for (int i = index - 1; i >= 0; i--) {
            String code = lines.get(i).strip();
            if (code.isEmpty() || code.startsWith("//") || code.startsWith("*") || code.startsWith("/*")) {
                continue;
            }
            return code.endsWith(";") || code.endsWith("{") || code.endsWith("}");
        }
        return true;
    }

    @Test
    void theGuardSeesEveryDiscardedWait() {
        List<String> discarded = List.of(
                "        Await.holdsWithin(() -> done, Duration.ofSeconds(2));",
                "        holdsWithin(() -> done, Duration.ofSeconds(2));",
                "        OnFx.holdsWithin(() -> done, SHORT);",
                "        PulseChecks.holdsOnFxWithin(() -> done, SHORT);",
                "        EventuallyFx.holdsWithin(SHORT, () -> done);",
                "        Await.holdsWithin(");
        for (String line : discarded) {
            assertEquals(1, discardedWaitsIn("T.java", List.of(line)).size(), () -> "not caught: " + line);
        }
        List<String> fine = List.of(
                "        assertTrue(Await.holdsWithin(() -> done, SHORT));",
                "        assertFalse(holdsWithin(() -> done, QUIET), \"no second run\");",
                "        boolean ok = Await.holdsWithin(() -> done, SHORT);",
                "        return holdsWithin(() -> done, SHORT);",
                "    static boolean holdsWithin(BooleanSupplier condition, Duration timeout) {",
                "        Await.until(() -> done, \"the work\");");
        for (String line : fine) {
            assertTrue(discardedWaitsIn("T.java", List.of(line)).isEmpty(), () -> "caught by mistake: " + line);
        }
        assertTrue(
                discardedWaitsIn(
                                "T.java",
                                List.of("        assertTrue(", "                Await.holdsWithin(() -> done, SHORT),"))
                        .isEmpty(),
                "an argument on its own line is used");
        assertEquals(
                1,
                discardedWaitsIn(
                                "T.java",
                                List.of("        start();", "        // settle", "        Await.holdsWithin("))
                        .size(),
                "a statement after a statement is caught");
    }

    @Test
    void noTestDiscardsAWait() throws Exception {
        Path root = Path.of("src/test/java");
        assertTrue(Files.isDirectory(root), "Run from the Maven project root");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file :
                    files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                if (file.endsWith("NoDiscardedWaitInTestsTest.java")) {
                    continue; // names what it looks for
                }
                found.addAll(discardedWaitsIn(
                        root.relativize(file).toString().replace('\\', '/'), Files.readAllLines(file)));
            }
        }
        assertTrue(
                found.isEmpty(),
                () -> found.size() + " bounded waits whose answer is thrown away; wait with until(...) or assert the"
                        + " answer (docs/testing.md, \"Waiting\"):\n" + String.join("\n", found));
    }
}
