package com.editora.ui;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.build.BuildService;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.lsp.LspManager;
import com.editora.project.TestRunTracker;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The windowless Java attach (docs/ade-debugger.md §2f): a debug run that is refused, or never starts, is said at once;
 * a run that ends before its test JVM listens is said; a Gradle JVM's banner names the port it waits on, and a stop
 * ends the wait. The build is a fake; nothing attaches.
 */
@Tag("fx")
class WindowlessDebugAttachFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path root;

    private final List<List<String>> runs = new CopyOnWriteArrayList<>();
    private volatile BuildService.@Nullable Listener listener;
    private final Settings settings = new Settings();
    private LspManager lsp;
    private DapManager dap;

    @BeforeEach
    void setUp() {
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        dap = new DapManager(lsp);
    }

    @AfterEach
    void tearDown() {
        lsp.shutdownAll();
    }

    private TestRunTracker tracker() {
        return new TestRunTracker(
                root,
                new TestRunTracker.Builds() {
                    @Override
                    public void run(Path dir, List<String> argv, BuildService.Listener l) {
                        runs.add(argv);
                        listener = l;
                        l.onStart(String.join(" ", argv));
                    }

                    @Override
                    public void stop() {
                        BuildService.Listener l = listener;
                        if (l != null) {
                            l.onExit(143);
                        }
                    }

                    @Override
                    public void shutdown() {}
                },
                () -> settings);
    }

    /** Runs the attach on its own thread, as the launch does; the future has what it failed with, or "" once done. */
    private CompletableFuture<String> attach(
            TestRunTracker tests,
            Path file,
            java.util.function.BiFunction<Integer, java.util.function.Consumer<String>, TestRunTracker.DebugRun> run,
            AtomicBoolean stopped) {
        CompletableFuture<String> failed = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            WindowlessDebugLaunches.attachJava(tests, lsp, dap, file, run, stopped, failed::complete);
            failed.complete("");
        });
        return failed;
    }

    @Test
    void aRefusedOrUnstartedRunIsSaidAtOnce() throws Exception {
        TestRunTracker tests = tracker();
        Path file = root.resolve("ATest.java");
        assertEquals(
                "busy",
                attach(tests, file, (p, out) -> new TestRunTracker.DebugRun(null, "busy"), new AtomicBoolean())
                        .get(10, TimeUnit.SECONDS));
        assertEquals(
                "The test run did not start.",
                attach(tests, file, (p, out) -> new TestRunTracker.DebugRun(null, null), new AtomicBoolean())
                        .get(10, TimeUnit.SECONDS));
    }

    @Test
    void aRunThatEndsBeforeItsJvmListensIsSaidAndAStopEndsTheWait() throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path file = Files.createDirectories(root.resolve("src/test/java")).resolve("ATest.java");
        Files.writeString(file, "class ATest {}\n");
        TestRunTracker tests = tracker();
        CompletableFuture<String> ended =
                attach(tests, file, (port, out) -> tests.runDebugSuite(port, out), new AtomicBoolean());
        Await.until(() -> listener != null, "the debug run started", Duration.ofSeconds(10));
        List<String> argv = runs.get(0);
        assertTrue(argv.contains("test"), argv.toString());
        BuildService.Listener l = listener;
        FxTestSupport.runOnFx(() -> {
            l.onOutput("[INFO]  T E S T S", false); // the wait for the JVM starts again here
            l.onExit(1);
        });
        assertTrue(ended.get(20, TimeUnit.SECONDS).startsWith("The test run ended before its JVM waited"));

        // Gradle: the JVM's banner names its port; a listener there that jdtls does not serve yet waits, until stopped.
        Files.delete(root.resolve("pom.xml"));
        Files.writeString(root.resolve("build.gradle"), "");
        listener = null;
        TestRunTracker gradle = tracker();
        AtomicBoolean stopped = new AtomicBoolean();
        List<String> heard = new ArrayList<>();
        try (ServerSocket jvm = new ServerSocket(0)) {
            CompletableFuture<String> waiting = attach(
                    gradle,
                    file,
                    (port, out) -> {
                        TestRunTracker.DebugRun run = gradle.runDebugSuite(port, out);
                        out.accept("Listening for transport dt_socket at address: " + jvm.getLocalPort());
                        heard.add("banner");
                        return run;
                    },
                    stopped);
            Await.until(() -> !heard.isEmpty(), "the banner was heard", Duration.ofSeconds(10));
            stopped.set(true);
            assertEquals("", waiting.get(20, TimeUnit.SECONDS), "stopped: the wait ends saying nothing");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
