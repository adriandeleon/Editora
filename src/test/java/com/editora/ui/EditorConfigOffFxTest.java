package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.editorconfig.EditorConfig;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code .editorconfig} rules on the JavaFX thread come from what a look off it found (PERF-01, Pauta 6.2.0):
 * the FX thread never stats, reads or parses a config, a file never looked at answers from the folders' configs
 * in memory (or as having no rules), and a changed config reaches the listeners when the look behind lands.
 */
@Tag("fx")
class EditorConfigOffFxTest {

    private final List<String> heardOnFx = Collections.synchronizedList(new ArrayList<>());
    private final List<Path> told = Collections.synchronizedList(new ArrayList<>());
    private final Consumer<Path> listener = told::add;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private void listen() {
        EditorConfig.clearCache();
        EditorConfig.addListener(listener);
        BlockingSites.listenForTest((site, thread) -> {
            if (site.startsWith("EditorConfig.") && Platform.isFxApplicationThread()) {
                heardOnFx.add(site);
            }
        });
    }

    @AfterEach
    void stop() {
        BlockingSites.listenForTest(null);
        EditorConfig.lookerForTest(null);
        EditorConfig.clearCache();
    }

    private void waitUntil(Callable<Boolean> condition, String what) throws Exception {
        EventuallyFx.until("timed out: " + what, Duration.ofSeconds(5), condition::call);
    }

    @Test
    void aFileLookedAtOffTheThreadIsAnsweredFromMemoryOnIt(@TempDir Path dir) throws Exception {
        listen();
        Files.writeString(dir.resolve(".editorconfig"), "root = true\n[*]\nend_of_line = crlf\n");
        Path file = Files.writeString(dir.resolve("a.txt"), "x\n");
        EditorConfig.warm(file); // as a file's load does, on its own thread

        Map<String, String> onFx = FxTestSupport.callOnFx(() -> EditorConfig.rawFor(file));
        assertEquals("crlf", onFx.get("end_of_line"));
        assertEquals(List.of(), heardOnFx, "no stat, read or parse on the FX thread");
    }

    /**
     * {@link OffFx} work a test runs in place on the FX thread ({@link OffFxInPlace}) looks for real, as it does on
     * the app's own thread. It was answered as an FX ask, "no rules", until some look behind had landed.
     */
    @Test
    void offFxWorkRunInPlaceLooksAtAColdFile(@TempDir Path dir) throws Exception {
        EditorConfig.clearCache();
        Files.writeString(dir.resolve(".editorconfig"), "root = true\n[*]\nend_of_line = crlf\n");
        Path file = Files.writeString(dir.resolve("a.txt"), "x\n");
        List<Runnable> held = new ArrayList<>();
        EditorConfig.lookerForTest(held::add); // a look behind, were one started, lands too late
        OffFx.runnerForTest((name, task) -> task.run());
        try {
            Map<String, String> rules = FxTestSupport.callOnFx(() -> {
                AtomicReference<Map<String, String>> answer = new AtomicReference<>();
                OffFx.then("editorconfig-test", () -> EditorConfig.rawFor(file), a -> answer.set(a.value()));
                return answer.get();
            });
            assertEquals(Map.of("end_of_line", "crlf"), rules);
            assertEquals(List.of(), held, "looked at in place, not behind");
        } finally {
            OffFx.runnerForTest(null);
        }
    }

    @Test
    void aFileNeverLookedAtIsAnsweredFromItsFoldersAndToldWhenItsLookLands(@TempDir Path dir) throws Exception {
        listen();
        Files.writeString(dir.resolve(".editorconfig"), "root = true\n[*.md]\nindent_size = 3\n");
        Path sibling = Files.writeString(dir.resolve("a.md"), "x\n");
        Path fresh = Files.writeString(dir.resolve("b.md"), "y\n");
        EditorConfig.warm(sibling); // the folder and its config are known now

        // b.md was never looked at: its rules come from the folder's config already in memory.
        assertEquals(
                "3", FxTestSupport.callOnFx(() -> EditorConfig.rawFor(fresh)).get("indent_size"));

        Path elsewhere = Files.createDirectories(dir.resolve("deeper/still"));
        Path cold = Files.writeString(elsewhere.resolve("c.md"), "z\n");
        // Folders nobody looked at: no rules for now (never a read on FX), the look behind tells the listener.
        assertEquals(Map.of(), FxTestSupport.callOnFx(() -> EditorConfig.rawFor(cold)));
        waitUntil(() -> told.contains(cold.toAbsolutePath().normalize()), "the look behind lands");
        assertEquals(
                "3", FxTestSupport.callOnFx(() -> EditorConfig.rawFor(cold)).get("indent_size"));
        assertEquals(List.of(), heardOnFx);
    }

    /**
     * Regression: the look behind a cold file's answer was started before the answer was worked out from memory, and
     * when it landed first the FX thread answered with the look's rules — {@code {indent_size=3}}, not "none for
     * now" — depending on which thread won (CI flake). Here the look always lands first.
     */
    @Test
    void aColdFilesAnswerIsWhatMemoryHeldBeforeItsLookStarted(@TempDir Path dir) throws Exception {
        listen();
        EditorConfig.lookerForTest(r -> {
            Thread look = Thread.ofVirtual().name("editorconfig-look").start(r);
            try {
                look.join(); // the look lands before the ask goes on
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Files.writeString(dir.resolve(".editorconfig"), "root = true\n[*.md]\nindent_size = 3\n");
        Path cold =
                Files.writeString(Files.createDirectories(dir.resolve("deeper")).resolve("c.md"), "z\n");

        assertEquals(Map.of(), FxTestSupport.callOnFx(() -> EditorConfig.rawFor(cold)), "none for now");
        waitUntil(() -> told.contains(cold.toAbsolutePath().normalize()), "the look behind is told");
        assertEquals(
                "3", FxTestSupport.callOnFx(() -> EditorConfig.rawFor(cold)).get("indent_size"));
        assertEquals(List.of(), heardOnFx);
    }

    @Test
    void aConfigChangedOnDiskReachesTheFileWhenItIsLookedAtAgain(@TempDir Path dir) throws Exception {
        listen();
        Path config = Files.writeString(dir.resolve(".editorconfig"), "root = true\n");
        Path file = Files.writeString(dir.resolve("f.txt"), "x\n");
        EditorConfig.warm(file);
        assertEquals(Map.of(), FxTestSupport.callOnFx(() -> EditorConfig.rawFor(file)));

        Files.writeString(config, "root = true\n[*]\nend_of_line = crlf\n");
        Files.setLastModifiedTime(
                config, FileTime.fromMillis(Files.getLastModifiedTime(config).toMillis() + 5_000));
        FxTestSupport.runOnFx(() -> EditorConfig.refresh(file)); // a save asks for a fresh look
        waitUntil(() -> told.contains(file.toAbsolutePath().normalize()), "the change is told");
        assertEquals(
                "crlf", FxTestSupport.callOnFx(() -> EditorConfig.rawFor(file)).get("end_of_line"));
        assertTrue(heardOnFx.isEmpty(), String.valueOf(heardOnFx));
    }
}
