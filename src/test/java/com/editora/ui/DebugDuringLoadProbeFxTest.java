package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.command.CommandRegistry;
import com.editora.config.Breakpoint;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.dap.DebugLanguages;
import com.editora.editor.EditorBuffer;
import com.editora.process.ProcessRegistry;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe on Delve and debugpy: a session started while its file is still being read stops at that file's
 * breakpoint. The breakpoint is either set on the tab as it is read or stored before the open. The file is opened and
 * Debug started in one turn of the FX thread, and the read is held until the session has begun. A Go probe in a busy
 * test JVM met this about once in a few hundred runs: Delve was sent no breakpoint and the program ran to its end.
 * {@code DebugDuringLoadFxTest} covers it against the fake adapter. Run with {@code ./mvnw test
 * -Dtest=DebugDuringLoadProbeFxTest -Dgroups=probe -Dlsp.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class DebugDuringLoadProbeFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ProcessRegistry.installShutdownHook();
    }

    private static final Path HOME = Path.of(System.getProperty("user.home"));

    @Test
    void go(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DapManager.locateExternal(DebugLanguages.GO, "") != null, "needs Delve (dlv)");
        Path root = Files.createDirectory(dir.resolve("orders")).toRealPath();
        Files.writeString(root.resolve("go.mod"), "module example.com/orders\n\ngo 1.22\n");
        Path file = Files.writeString(root.resolve("main.go"), GO);
        probe(dir, file, "go", 5, false);
    }

    @Test
    void goStored(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DapManager.locateExternal(DebugLanguages.GO, "") != null, "needs Delve (dlv)");
        Path root = Files.createDirectory(dir.resolve("orders")).toRealPath();
        Files.writeString(root.resolve("go.mod"), "module example.com/orders\n\ngo 1.22\n");
        Path file = Files.writeString(root.resolve("main.go"), GO);
        probe(dir, file, "go", 5, true);
    }

    @Test
    void python(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateDebugpy("", HOME).isPresent(), "needs debugpy");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("app")).toRealPath().resolve("m.py"), PY);
        probe(dir, file, "python", 1, false);
    }

    @Test
    void pythonStored(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateDebugpy("", HOME).isPresent(), "needs debugpy");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("app")).toRealPath().resolve("m.py"), PY);
        probe(dir, file, "python", 1, true);
    }

    private static final String GO = """
            package main

            import "fmt"

            func main() {
            \tn := 2
            \tfmt.Println(n)
            }
            """;

    private static final String PY = """
            n = 2
            m = n + 1
            print(m)
            """;

    /**
     * Opens {@code file} and starts Debug in one FX turn, its read held until the session has begun; it stops on
     * 0-based {@code line}. Its breakpoint there is set on the tab as it is read, or ({@code stored}) was stored before
     * the open: the tab gets it only once its text lands.
     */
    private static void probe(Path dir, Path file, String language, int line, boolean stored) throws Exception {
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setDebugSupport(true);
        assertTrue(seed.saveSettings());
        seed.shutdown();
        FxWindowFixture fx = FxWindowFixture.create(configDir, false, false, false, List.of(), true, c -> {});
        try {
            MainController c = fx.controller;
            DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
            DapManager dap = FxTestSupport.field(c, "dapManager");
            Await.until(
                    () -> call(() -> debug.debugEffectiveFor(language)),
                    language + " debugging available",
                    Duration.ofSeconds(120));
            CountDownLatch read = new CountDownLatch(1);
            c.fileWorkflows.beforeOpenReadForTest = () -> {
                try {
                    read.await(60, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            boolean loading = FxTestSupport.callOnFx(() -> {
                if (stored) {
                    DebugCoordinator.Ops ops = FxTestSupport.field(debug, "ops");
                    String text = Files.readAllLines(file).get(line).strip();
                    ops.breakpointMap().put(DebugCoordinator.key(file), List.of(Breakpoint.plain(line, text)));
                }
                c.fileWorkflows.openPath(file);
                EditorBuffer b = c.activeBuffer();
                boolean shell = b != null && file.equals(b.getPath()) && b.isLoading();
                if (shell) {
                    if (!stored) {
                        b.toggleBreakpoint(line);
                    }
                    ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start");
                }
                return shell;
            });
            assertTrue(loading, "the file is still being read as Debug starts");
            // The read lands once the session has begun: it took the files' text as what its program runs then.
            Await.until(
                    () -> call(() -> dap.state() != DapManager.State.INACTIVE),
                    "the session started",
                    Duration.ofSeconds(120));
            c.fileWorkflows.beforeOpenReadForTest = null;
            read.countDown();
            DebugStopReport.awaitStop(c, debug, dap, line, 120);
            FxTestSupport.runOnFx(dap::stop);
            Await.until(() -> !call(dap::isActive), "stopped", Duration.ofSeconds(60));
        } finally {
            fx.dispose();
        }
    }

    private interface Check<T> {
        T get() throws Exception;
    }

    private static <T> T call(Check<T> check) {
        try {
            return FxTestSupport.callOnFx(check::get);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
