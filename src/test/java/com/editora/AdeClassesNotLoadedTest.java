package com.editora;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An IDE-only launch does not load the ADE window's classes, nor its browser's: the ADE costs nothing at startup until
 * it is asked for. The editor starts in a child JVM on the Headless Glass platform with {@code -Xlog:class+load}, shows its
 * first window, and leaves through the AOT training hook ({@code -Deditora.aotTrainExit}); the log then names
 * every class that loaded.
 *
 * <p>The check is on the class-load log rather than on a stub because the risk is the verifier: a method that
 * hands an {@code AdeWindows.Host} to {@code AdeWindowOpener.open} makes HotSpot load both while it verifies the
 * caller, even if the method never runs. {@code ui/AdeWindows} keeps every such reference out of the classes an
 * IDE launch loads. {@code ui.AdeWindow} and {@code ui.AdeWindowOpener}, the types {@code ui} holds the window
 * through instead of naming {@code com.editora.ade}, are held to the same rule; so is the session catalog's holder,
 * which nothing on an IDE-only start asks for. Auto-fix's classes, its pure decisions and the forge's poll of a watched
 * pull request, load only when a switch is on (docs/ade-autofix.md, "Performance").
 */
@Tag("fx")
class AdeClassesNotLoadedTest {

    @Test
    void anIdeOnlyLaunchLoadsNoAdeClasses(@TempDir Path dir) throws Exception {
        Path log = dir.resolve("class-load.log");
        Path config = dir.resolve("config");
        Files.createDirectories(config);
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp",
                System.getProperty("java.class.path"),
                "-Dglass.platform=Headless",
                "-Dprism.order=sw",
                "-Djava.awt.headless=true",
                "-Deditora.updateCheck=off",
                "-Deditora.desktopNotifications=off",
                "-Deditora.secretStore=none",
                "-Deditora.aotTrainExit=1",
                "-Xlog:class+load=info:file=" + log,
                "--enable-native-access=ALL-UNNAMED",
                "com.editora.Launcher",
                "--config-dir",
                config.toString(),
                "--new-instance"));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(dir.resolve("out.log").toFile())
                .start();
        boolean exited = process.waitFor(90, TimeUnit.SECONDS);
        if (!exited) {
            process.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
        }
        assertTrue(exited, () -> "the editor exits after its first window\n" + tail(dir.resolve("out.log")));
        assertEquals(0, process.exitValue(), () -> tail(dir.resolve("out.log")));

        List<String> loaded = Files.readAllLines(log, StandardCharsets.UTF_8);
        assertTrue(
                loaded.stream().anyMatch(line -> line.contains(" com.editora.ui.MainController ")),
                "the IDE window was built");
        List<String> ade = loaded.stream()
                .filter(line -> line.contains(" com.editora.ade.")
                        || line.contains(" com.editora.ui.AdeWindow") // AdeWindow, AdeWindowOpener, AdeWindows
                        || line.contains(" com.editora.session.SessionCatalogs")
                        || line.contains(" com.editora.browser.") // the ADE's browser (docs/ade-browser.md)
                        || line.contains(" com.editora.autofix.") // Auto-fix's decisions (docs/ade-autofix.md)
                        || line.contains(" com.editora.objective.") // objectives (docs/design/ade/gap-analysis.md)
                        || line.contains(" com.editora.ui.AdeObjective") // AdeObjectives, AdeObjectiveCard
                        || line.contains(" com.editora.github.PrWatch")
                        || line.contains(" com.editora.github.GhPrWatch")
                        || line.contains(" com.editora.github.GlPrWatch"))
                .toList();
        assertTrue(ade.isEmpty(), () -> "ADE classes loaded on an IDE-only launch:\n" + String.join("\n", ade));
        // The Run pane's Running section scans the process table: nothing of it loads, so nothing of it scans.
        List<String> running = loaded.stream()
                .filter(line -> line.contains(" com.editora.ui.AdeRunning")
                        || line.contains(" com.editora.ui.AdeAppLabels")
                        || line.contains("ListeningScan")
                        || line.contains(" com.editora.process.ListeningParsers"))
                .toList();
        assertTrue(running.isEmpty(), () -> "Running-section classes loaded on an IDE-only launch:\n" + running);
        assertFalse(Files.exists(config.resolve("ade-state.json")), "the ADE's state file is not read or written");
    }

    private static String tail(Path file) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return String.join("\n", lines.subList(Math.max(0, lines.size() - 40), lines.size()));
        } catch (IOException e) {
            return "(no output: " + e.getMessage() + ")";
        }
    }
}
