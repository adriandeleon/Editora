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
 * Tests do not sleep (QUAL-07, Pauta 6.2.0). A test waits on the thing it is waiting for: a latch or a future the
 * code completes, {@code drainFx} after the work landed, a listener, {@code AsyncTestScope}'s barriers, or, for
 * state nothing announces, {@link com.editora.testkit.Await}, which re-checks after each FX pulse or each change a
 * fake signals. A fake that has to be slow holds on a latch the test releases; a file time that has to differ is
 * set with {@code Files.setLastModifiedTime}.
 *
 * <p>This fails on a sleep on {@code Thread} or a {@code TimeUnit}, or a {@code LockSupport} park with a time
 * anywhere in the test sources. A static import of {@code Thread.sleep} or of {@code LockSupport}'s parks (or
 * of either class's {@code *}) fails too: the call it allows, a bare {@code sleep(10)}, cannot be told from a
 * method of the test's own, so the import is where the guard catches it. A sleep inside a script a test runs (Python's {@code time.sleep}, a shell
 * {@code sleep 30}) is not Java and is not matched.
 */
@Tag("guard")
class NoSleepInTestsTest {

    private static final Pattern SLEEP = Pattern.compile(
            "\\bThread\\s*\\.\\s*sleep\\s*\\("
                    + "|\\b(?:TimeUnit\\s*\\.\\s*)?(?:NANOSECONDS|MICROSECONDS|MILLISECONDS|SECONDS|MINUTES|HOURS|DAYS)"
                    + "\\s*\\.\\s*sleep\\s*\\("
                    + "|\\bpark(?:Nanos|Until)\\s*\\("
                    + "|^\\s*import\\s+static\\s+java\\.lang\\.Thread\\s*\\.\\s*(?:sleep|\\*)\\s*;"
                    + "|^\\s*import\\s+static\\s+java\\.util\\.concurrent\\.locks\\.LockSupport\\s*\\.\\s*(?:park\\w*|\\*)\\s*;");

    /** The lines of {@code lines} that sleep, as {@code name:line: text}. */
    static List<String> sleepsIn(String name, List<String> lines) {
        List<String> found = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (SLEEP.matcher(lines.get(i)).find()) {
                found.add(name + ":" + (i + 1) + ": " + lines.get(i).strip());
            }
        }
        return found;
    }

    @Test
    void theGuardSeesEverySleepForm() {
        List<String> sleeps = List.of(
                "        Thread.sleep(10);",
                "        TimeUnit.MILLISECONDS.sleep(10);",
                "        SECONDS.sleep(1);",
                "        LockSupport.parkNanos(1_000);",
                "import static java.lang.Thread.sleep;",
                "import static java.lang.Thread.*;",
                "import static java.util.concurrent.locks.LockSupport.parkNanos;",
                "import static java.util.concurrent.locks.LockSupport.*;");
        for (String line : sleeps) {
            assertEquals(1, sleepsIn("T.java", List.of(line)).size(), () -> "not caught: " + line);
        }
        List<String> fine = List.of(
                "import static java.util.concurrent.TimeUnit.SECONDS;",
                "import static java.lang.Thread.currentThread;",
                "        latch.await(5, SECONDS);",
                "        void sleepLess() {}");
        for (String line : fine) {
            assertTrue(sleepsIn("T.java", List.of(line)).isEmpty(), () -> "caught by mistake: " + line);
        }
    }

    @Test
    void noTestSleeps() throws Exception {
        Path root = Path.of("src/test/java");
        assertTrue(Files.isDirectory(root), "Run from the Maven project root");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file :
                    files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                if (file.endsWith("NoSleepInTestsTest.java")) {
                    continue; // names what it looks for
                }
                found.addAll(sleepsIn(root.relativize(file).toString().replace('\\', '/'), Files.readAllLines(file)));
            }
        }
        assertTrue(
                found.isEmpty(),
                () -> found.size() + " sleeps in the tests; wait on the thing itself (docs/testing.md, \"Waiting\"):\n"
                        + String.join("\n", found));
    }
}
