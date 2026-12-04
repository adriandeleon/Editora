package com.editora.ui;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Review A102: Debug ▶ (debug.start) in a JUnit test file debugs the test at the caret, or the whole class. */
@Tag("fx")
class DebugTestFileFxTest {

    private static final String TEST = """
            package demo;

            import org.junit.jupiter.api.Test;

            class CalculatorTest {

                @Test
                void addsNumbers() {
                    int x = 1 + 1;
                }

                @Test
                void subtractsNumbers() {
                    int y = 2 - 1;
                }
            }
            """;

    @BeforeAll
    static void initFx() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private final List<Boolean> debugged = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        fx = FxWindowFixture.create(
                Files.createDirectories(dir.resolve("config")),
                shared -> shared.getSettings().setDebugSupport(true)); // Debug ▶ runs only with debugging on
    }

    @AfterEach
    void tearDown() throws Exception {
        fx.dispose();
    }

    private EditorBuffer open(String name, String source) throws Exception {
        Path file = Files.createDirectories(dir.resolve("src/test/java/demo")).resolve(name);
        Files.writeString(file, source);
        MainController c = fx.controller;
        FxTestSupport.runOnFx(() -> c.openAndNavigate(file, 1));
        EditorBuffer b = FxTestSupport.callOnFx(c::activeBuffer);
        DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
        FxTestSupport.runOnFx(() -> {
            debug.fileLaunch.setTestDebugger(debugged::add);
            b.setTestGutterEnabled(true); // what a detected Maven/Gradle build turns on (applyTestGutter)
        });
        try {
            EventuallyFx.untilOnFx(
                    "the load's test scan never landed", Duration.ofSeconds(20), () -> b.testClassTarget() != null);
        } catch (AssertionError e) {
            throw new AssertionError(e.getMessage() + ": " + scanState(c, b), e);
        }
        return b;
    }

    /**
     * What decides whether the test scan lands, for a failure to name its cause. It failed twice on CI (20 s, never
     * landed), both times right after CommandSweepFxTest in the same JVM, and never locally, alone or after it.
     */
    private static String scanState(MainController c, EditorBuffer b) throws Exception {
        Object gutter = FxTestSupport.field(b, "runGutter");
        String pool;
        try {
            Field f = EditorBuffer.class.getDeclaredField("HIGHLIGHT_POOL");
            f.setAccessible(true);
            pool = String.valueOf(f.get(null)); // a ThreadPoolExecutor names its active, queued and done tasks
        } catch (ReflectiveOperationException unreadable) {
            pool = "unreadable: " + unreadable;
        }
        String highlighterPool = pool;
        return FxTestSupport.callOnFx(() -> "active=" + (c.activeBuffer() == b)
                + " loading=" + b.isLoading()
                + " language=" + b.getLanguage()
                + " length=" + b.getArea().getLength()
                + " large=" + b.isLargeFile()
                + " testGutter=" + FxTestSupport.field(gutter, "testGutterEnabled")
                + " scanInFlight=" + FxTestSupport.field(gutter, "runScanInFlight")
                + " pool=" + highlighterPool);
    }

    private void debugAt(EditorBuffer b, int paragraph) throws Exception {
        // The route is decided once the main class has been parsed off the FX thread (PERF-01): wait for that
        // parse to end, then for its answer to run on the FX thread.
        CountDownLatch parsed = new CountDownLatch(1);
        BiConsumer<String, Runnable> planner = DebugPlanning.planner;
        DebugPlanning.planner = (name, task) -> planner.accept(name, () -> {
            try {
                task.run();
            } finally {
                if (name.equals("debug-own-main")) {
                    parsed.countDown();
                }
            }
        });
        try {
            FxTestSupport.runOnFx(() -> {
                b.getArea().moveTo(paragraph, 0);
                CommandRegistry reg = FxTestSupport.field(fx.controller, "registry");
                reg.run("debug.start");
            });
            assertTrue(parsed.await(10, TimeUnit.SECONDS), "the main class was parsed");
        } finally {
            DebugPlanning.planner = planner;
        }
        FxTestSupport.drainFx();
    }

    @Test
    void debugInATestMethodDebugsThatTest() throws Exception {
        EditorBuffer b = open("CalculatorTest.java", TEST);
        debugAt(b, 13); // inside subtractsNumbers
        assertEquals(List.of(false), debugged, "the test at the caret, not the project's main class");
    }

    @Test
    void debugAboveTheClassDebugsTheWholeClass() throws Exception {
        EditorBuffer b = open("CalculatorTest.java", TEST);
        debugAt(b, 2); // the import line
        assertEquals(List.of(true), debugged);
    }

    @Test
    void aTestFileWithItsOwnMainIsStillLaunched() throws Exception {
        String withMain = TEST.replace(
                "class CalculatorTest {\n", "class CalculatorTest {\n    public static void main(String[] args) {}\n");
        EditorBuffer b = open("CalculatorTest.java", withMain);
        debugAt(b, 14);
        assertEquals(List.of(), debugged);
    }
}
