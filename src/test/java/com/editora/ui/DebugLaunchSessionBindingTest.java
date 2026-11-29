package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A debug launch that hands its next step to the FX thread later hands it to its own session. Run unbound, the step
 * reads {@code DebugCoordinator.s()} as whichever session is focused by then. A Debug Both whose browser lookup or
 * language-server wait outlasted another session's stop then launched into that session, and a Stop during the
 * wait did not cancel it.
 *
 * <p>In the launch classes ({@code *DebugLaunch}, {@code DebugAttach}, {@code DebugFileLaunch},
 * {@code LaunchJsonSessions}, {@code LaunchFollowUps}), this fails on a bare {@code Platform.runLater(} or
 * {@code new PauseTransition(}. Hand back through {@code d.laterUntilStopped()}, {@code d.untilStopped(…)},
 * {@code d.laterIn(session, …)} or {@code d.bound(…)}. A hop that is meant for whichever session is shown says so
 * with an {@code // any session:} comment on the line or the one above, and one already bound says
 * {@code // bound:}.
 */
@Tag("guard")
class DebugLaunchSessionBindingTest {

    private static final Pattern HOP =
            Pattern.compile("\\bPlatform\\s*\\.\\s*runLater\\s*\\(|\\bnew\\s+PauseTransition\\s*\\(");

    private static boolean launchClass(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith("DebugLaunch.java")
                || List.of(
                                "DebugAttach.java",
                                "DebugFileLaunch.java",
                                "LaunchJsonSessions.java",
                                "LaunchFollowUps.java")
                        .contains(name);
    }

    @Test
    void debugLaunchesHandTheirNextStepToTheirOwnSession() throws Exception {
        Path root = Path.of("src/main/java/com/editora/ui");
        assertTrue(Files.isDirectory(root), "Run from the Maven project root");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(root)) {
            for (Path file : files.filter(DebugLaunchSessionBindingTest::launchClass)
                    .sorted()
                    .toList()) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String above = i > 0 ? lines.get(i - 1) : "";
                    boolean said = line.contains("// any session:")
                            || line.contains("// bound:")
                            || above.contains("// any session:")
                            || above.contains("// bound:");
                    if (HOP.matcher(line).find() && !said) {
                        found.add(file.getFileName() + ":" + (i + 1) + ": " + line.strip());
                    }
                }
            }
        }
        assertTrue(
                found.isEmpty(),
                () -> found.size() + " unbound hops to the FX thread in debug launches; hand back through"
                        + " d.laterUntilStopped(), d.untilStopped(…) or d.bound(…), or say \"// any session:\":\n"
                        + String.join("\n", found));
    }
}
