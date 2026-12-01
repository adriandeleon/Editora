package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

import com.editora.command.CommandRegistry;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe against the installed JDT LS and java-debug adapter, in a real window: a lambda breakpoint set from
 * the caret stops inside the lambda each time its body runs, with the lambda's parameter in scope; made a plain line
 * breakpoint, it stops once, when the line runs, and never inside the lambda. Run it with
 * {@code ./mvnw test -Dtest=LambdaBreakpointsProbeFxTest -Dgroups=probe -Dlsp.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class LambdaBreakpointsProbeFxTest {

    private static final String SOURCE = """
            import java.util.List;

            public class Main {
                public static void main(String[] args) throws Exception {
                    List<Integer> items = List.of(1, 2, 3);
                    int[] sum = {0};
                    for (int round = 0; round < 2; round++) {
                        items.forEach(x -> sum[0] += x * 10);
                        new java.util.concurrent.CountDownLatch(1).await(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                    }
                    java.nio.file.Files.writeString(java.nio.file.Path.of("REACHED"), "past both rounds");
                    new java.util.concurrent.CountDownLatch(1).await(20, java.util.concurrent.TimeUnit.SECONDS);
                }
            }
            """;

    private static final int LINE = 7; // items.forEach(x -> sum[0] += x * 10);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aLambdaBreakpointStopsInTheBodyEachTimeAndALineBreakpointOnlyOnTheLine(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        Path jdtls = Path.of(System.getProperty("user.home"), ".editora/plugins/lsp/java/bin/jdtls");
        Path plugin = DebugAdapterLocator.locate("", Path.of(System.getProperty("user.home")))
                .orElse(null);
        assumeTrue(Files.isExecutable(jdtls) && plugin != null);
        Path file = Files.createDirectory(dir.resolve("loose")).resolve("Main.java");
        Path reached = dir.resolve("reached"); // the program writes it once both rounds have run
        Files.writeString(file, SOURCE.replace("REACHED", reached.toString().replace("\\", "\\\\")));
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setLspSupport(true);
        seed.getSettings().setJavaLspEnabled(true);
        seed.getSettings().setJavaLspCommand(jdtls.toString());
        seed.getSettings().setDebugSupport(true);
        seed.getSettings().setJavaDebugPluginPath(plugin.toString());
        assertTrue(seed.saveSettings());
        seed.shutdown();

        FxWindowFixture fx = FxWindowFixture.create(
                configDir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            MainController c = fx.controller;
            DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
            DapManager dap = FxTestSupport.field(c, "dapManager");
            await("Java debugging available", 60, () -> call(debug::debugEffective));
            EditorBuffer b = FxTestSupport.callOnFx(c::activeBuffer);
            FxTestSupport.runOnFx(() -> {
                b.getFocusedArea().moveTo(LINE, 30); // in the lambda's body
                debug.breakpointMenus.toggleLambdaBreakpointAtCaret();
            });
            // Whether the line has code is scanned off the FX thread (PERF-01): the breakpoint is set when it lands.
            await(
                    "the lambda breakpoint set",
                    10,
                    () -> call(() -> b.getBreakpointManager().get(LINE) != null));
            assertEquals(
                    List.of(1), call(() -> b.getBreakpointManager().get(LINE).lambdas()));
            assertTrue(call(() -> b.getBreakpointManager().get(LINE).lambdasOnly()));

            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start"));
            // Inside the lambda, once per item: not when the line itself runs.
            for (int x = 1; x <= 3; x++) {
                awaitStop(dap, debug, true);
                awaitRow(debug, "x", String.valueOf(x));
                if (x == 3) {
                    // Now a plain line breakpoint (the gutter menu's lambda unticked): it stops on the line once.
                    FxTestSupport.runOnFx(() -> b.getBreakpointManager().setLambdas(LINE, List.of(), false));
                }
                resume(dap, debug);
            }
            awaitStop(dap, debug, false);
            awaitRow(debug, "round", "1");
            resume(dap, debug);
            // The second round's lambdas run without stopping, on to the long wait: the program says it got there.
            await("the program past both rounds", 20, () -> Files.exists(reached));
            assertEquals(DapManager.State.RUNNING, call(dap::state), "a line breakpoint never stops in the lambda");

            FxTestSupport.runOnFx(dap::stop);
            await("stopped", 20, () -> !call(dap::isActive));
        } finally {
            fx.dispose();
        }
    }

    /**
     * Debug: Toggle Inline Breakpoint in the lambda's body, while paused: java-debug says where the line can stop
     * ({@code breakpointLocations}: the line and its lambda), and the breakpoint stops inside the lambda.
     */
    @Test
    void anInlineBreakpointFromJavaDebugsPositionsStopsInTheLambda(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        Path jdtls = Path.of(System.getProperty("user.home"), ".editora/plugins/lsp/java/bin/jdtls");
        Path plugin = DebugAdapterLocator.locate("", Path.of(System.getProperty("user.home")))
                .orElse(null);
        assumeTrue(Files.isExecutable(jdtls) && plugin != null);
        Path file = Files.createDirectory(dir.resolve("loose")).resolve("Main.java");
        Files.writeString(
                file,
                SOURCE.replace("REACHED", dir.resolve("reached").toString().replace("\\", "\\\\")));
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setLspSupport(true);
        seed.getSettings().setJavaLspEnabled(true);
        seed.getSettings().setJavaLspCommand(jdtls.toString());
        seed.getSettings().setDebugSupport(true);
        seed.getSettings().setJavaDebugPluginPath(plugin.toString());
        assertTrue(seed.saveSettings());
        seed.shutdown();
        FxWindowFixture fx = FxWindowFixture.create(
                configDir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            MainController c = fx.controller;
            DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
            DapManager dap = FxTestSupport.field(c, "dapManager");
            await("Java debugging available", 60, () -> call(debug::debugEffective));
            EditorBuffer b = FxTestSupport.callOnFx(c::activeBuffer);
            int before = 5; // int[] sum = {0};
            FxTestSupport.runOnFx(() -> {
                b.toggleBreakpoint(before);
                b.toggleBreakpoint(LINE); // java-debug says where only a line with a breakpoint can stop
            });
            await(
                    "the line breakpoints set",
                    10,
                    () -> call(() -> b.getBreakpointManager().get(before) != null
                            && b.getBreakpointManager().get(LINE) != null));
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start"));
            await(
                    "paused before the loop",
                    120,
                    () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                            && !debug.panel().callStack().isEmpty()
                            && debug.panel().callStack().get(0).line() == before));
            java.util.concurrent.CompletableFuture<List<Integer>> asked =
                    new java.util.concurrent.CompletableFuture<>();
            Path real = file.toRealPath();
            FxTestSupport.runOnFx(() -> dap.breakpointLocations(real, LINE, asked::complete));
            List<Integer> offered = asked.get(30, java.util.concurrent.TimeUnit.SECONDS);
            int lambda = SOURCE.lines().toList().get(LINE).indexOf("x ->");
            assertTrue(offered != null && offered.contains(lambda), "java-debug offers the lambda: " + offered);

            FxTestSupport.runOnFx(() -> {
                b.getFocusedArea().moveTo(LINE, 30); // in the lambda's body
                debug.breakpointMenus.toggleInlineBreakpointAtCaret();
            });
            await(
                    "the inline position",
                    30,
                    () -> call(() -> b.getBreakpointManager().get(LINE).hasColumns()));
            assertEquals(
                    List.of(lambda),
                    call(() -> b.getBreakpointManager().get(LINE).columns()));
            FxTestSupport.runOnFx(() -> b.getBreakpointManager().remove(before));
            await("java-debug to answer", 30, () -> call(dap::unansweredBreakpointsForTest) == 0);

            resume(dap, debug);
            awaitStop(dap, debug, false); // the line itself, as before
            resume(dap, debug);
            awaitStop(dap, debug, true); // and now inside the lambda too
            awaitRow(debug, "x", "1");
            FxTestSupport.runOnFx(dap::stop);
            await("stopped", 20, () -> !call(dap::isActive));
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

    private static void await(String what, int seconds, BooleanSupplier condition) throws InterruptedException {
        Await.until(condition, what, Duration.ofSeconds(seconds));
    }

    /** A stop on {@link #LINE}, in the lambda's body ({@code inLambda}) or in {@code main} running the line. */
    private static void awaitStop(DapManager dap, DebugCoordinator debug, boolean inLambda)
            throws InterruptedException {
        try {
            await(
                    "a stop on line " + (LINE + 1) + (inLambda ? " in the lambda" : " in main"),
                    90,
                    () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                            && !debug.panel().callStack().isEmpty()
                            && debug.panel().callStack().get(0).line() == LINE
                            && debug.panel().callStack().get(0).name().contains("lambda$") == inLambda));
        } catch (AssertionError e) {
            String top = call(() -> debug.panel().callStack().isEmpty()
                    ? "no frames"
                    : debug.panel().callStack().get(0).name() + " at "
                            + (debug.panel().callStack().get(0).line() + 1));
            throw new AssertionError(e.getMessage() + " (" + call(dap::state) + ", " + top + ")", e);
        }
    }

    /** Resumes, and forgets the tree shown so far: a row is looked for only in the next stop's tree. */
    private static void resume(DapManager dap, DebugCoordinator debug) throws Exception {
        FxTestSupport.runOnFx(() -> {
            TreeView<DebugPanel.VarRow> tree = FxTestSupport.field(debug.panel(), "variables");
            staleRoot = tree.getRoot();
            dap.resume();
        });
    }

    private static TreeItem<DebugPanel.VarRow> staleRoot;

    private static TreeItem<DebugPanel.VarRow> row(DebugPanel panel, String name) {
        TreeView<DebugPanel.VarRow> tree = FxTestSupport.field(panel, "variables");
        if (tree.getRoot() == staleRoot) {
            return null;
        }
        for (TreeItem<DebugPanel.VarRow> top : tree.getRoot().getChildren()) {
            for (TreeItem<DebugPanel.VarRow> child : top.getChildren()) {
                if (child.getValue() != null && child.getValue().name().equals(name)) {
                    return child;
                }
            }
        }
        return null;
    }

    private static void awaitRow(DebugCoordinator debug, String name, String value) throws InterruptedException {
        await(
                name + " = " + value,
                20,
                () -> call(() -> {
                    TreeItem<DebugPanel.VarRow> row = row(debug.panel(), name);
                    return row != null && value.equals(row.getValue().value());
                }));
    }
}
