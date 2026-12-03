package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.editora.command.CommandRegistry;
import com.editora.config.ExceptionBreakpoint;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.process.ProcessRegistry;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of exception breakpoints against debugpy and java-debug with JDT LS, in a window. Each program throws
 * three exceptions, each caught: two of one type (the first and the third) and one of another. With the Caught
 * choice off and one exception breakpoint on the first type whose condition holds only the third time, the program
 * stops once — at the third throw — and runs to its end. Run with {@code ./mvnw test
 * -Dtest=ExceptionBreakpointsProbeFxTest -Dgroups=probe -Dlsp.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class ExceptionBreakpointsProbeFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ProcessRegistry.installShutdownHook();
    }

    private static final Path HOME = Path.of(System.getProperty("user.home"));

    @Test
    void python(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateDebugpy("", HOME).isPresent(), "needs debugpy");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("app")).toRealPath().resolve("m.py"), """
                def risky(n):
                    if n == 1:
                        raise KeyError("one")
                    if n == 2:
                        raise ValueError("two")
                    raise KeyError("three")
                for n in (1, 2, 3):
                    try:
                        risky(n)
                    except Exception:
                        pass
                print("done")
                """);
        probe(dir, file, "python", new ExceptionBreakpoint("python", "KeyError", "n == 3", true), 5, st -> {});
    }

    @Test
    void java(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        Path jdtls = HOME.resolve(".editora/plugins/lsp/java/bin/jdtls");
        Path plugin = DebugAdapterLocator.locate("", HOME).orElse(null);
        assumeTrue(Files.isExecutable(jdtls) && plugin != null, "needs JDT LS and java-debug");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("loose")).toRealPath().resolve("Main.java"), """
                public class Main {
                    static void risky(int n) {
                        if (n == 1) throw new IllegalStateException("one");
                        if (n == 2) throw new IllegalArgumentException("two");
                        throw new IllegalStateException("three");
                    }
                    public static void main(String[] args) {
                        for (int n = 1; n <= 3; n++) {
                            try { risky(n); } catch (RuntimeException e) { }
                        }
                        System.out.println("done");
                    }
                }
                """);
        probe(dir, file, "java", new ExceptionBreakpoint("java", "IllegalStateException", "n == 3", true), 4, st -> {
            st.setLspSupport(true);
            st.setJavaLspEnabled(true);
            st.setJavaLspCommand(jdtls.toString());
            st.setJavaDebugPluginPath(plugin.toString());
        });
    }

    /**
     * The JavaScript debugger's own Caught Exceptions filter ({@code all}) with a condition, evaluated by js-debug
     * ({@code filterOptions}): of a TypeError and a RangeError, both caught, only the RangeError stops.
     */
    @Test
    void javascriptFilterCondition(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateJsDebugServer("", HOME).isPresent(), "needs vscode-js-debug");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("js")).toRealPath().resolve("m.js"), """
                function risky(n) {
                  if (n === 1) throw new TypeError("one");
                  throw new RangeError("two");
                }
                for (const n of [1, 2]) {
                  try { risky(n); } catch (e) { }
                }
                console.log("done");
                """);
        probe(
                dir,
                file,
                "javascript",
                null,
                2,
                st -> {},
                dap -> {
                    dap.setExceptionFilters("javascript", List.of("all"));
                    dap.setExceptionCondition("javascript", "all", "error.name === 'RangeError'");
                },
                "RangeError");
    }

    private static void probe(
            Path dir, Path file, String language, ExceptionBreakpoint breakpoint, int line, Consumer<Settings> settings)
            throws Exception {
        probe(dir, file, language, breakpoint, line, settings, dap -> {}, breakpoint.type());
    }

    /**
     * Debugs {@code file} with {@code breakpoint} the project's one exception breakpoint (null: none, {@code prepare}
     * sets the filters), resuming every stop shown; the program is expected to stop once, on 0-based {@code line}, at
     * an exception whose type ends with {@code type}, and end.
     */
    private static void probe(
            Path dir,
            Path file,
            String language,
            @org.jspecify.annotations.Nullable ExceptionBreakpoint breakpoint,
            int line,
            Consumer<Settings> settings,
            Consumer<DapManager> prepare,
            String type)
            throws Exception {
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setDebugSupport(true);
        settings.accept(seed.getSettings());
        assertTrue(seed.saveSettings());
        seed.shutdown();
        FxWindowFixture fx = FxWindowFixture.create(
                configDir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            MainController c = fx.controller;
            DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
            DapManager dap = FxTestSupport.field(c, "dapManager");
            await(language + " debugging available", 120, () -> call(() -> debug.debugEffectiveFor(language)));
            if (breakpoint != null) {
                FxTestSupport.runOnFx(() -> {
                    c.config.getExceptionBreakpoints().add(breakpoint);
                    debug.pushExceptionBreakpoints();
                });
                assertTrue(!call(() -> debug.exceptionToggleOn(true)), "Caught is off: the breakpoint decides");
            }
            FxTestSupport.runOnFx(() -> {
                debug.restoreExceptionFilters(); // the project's saved choices first, as any exception command does
                prepare.accept(dap);
            });
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start"));
            await("started", 120, () -> call(dap::isActive));

            // Every stop shown is noted and resumed, until the program ends.
            List<Integer> shown = new ArrayList<>();
            List<String> types = new ArrayList<>();
            int[] seen = {call(() -> debug.s().stopSerial)};
            long end = System.nanoTime() + 180_000_000_000L;
            BooleanSupplier newStop = () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                    && debug.s().stopSerial > seen[0]
                    && debug.s().quietStop != debug.s().stopSerial
                    && !debug.panel().callStack().isEmpty());
            while (call(dap::isActive) && System.nanoTime() < end) {
                // the next stop shown, or the end of the program; the deadline passing ends the loop as well
                if (!Await.holdsWithin(
                        () -> newStop.getAsBoolean() || !call(dap::isActive),
                        Duration.ofNanos(Math.max(0, end - System.nanoTime())))) {
                    break;
                }
                if (newStop.getAsBoolean()) {
                    seen[0] = call(() -> debug.s().stopSerial);
                    shown.add(call(() -> debug.panel().callStack().getFirst().line()));
                    await("the exception named", 30, () -> call(() -> debug.s().stopException != null));
                    types.add(call(() -> debug.s().stopException.type()));
                    await("resumed", 30, () -> {
                        if (call(dap::state) == DapManager.State.SUSPENDED) {
                            call(() -> {
                                dap.resume();
                                return true;
                            });
                        }
                        return call(dap::state) != DapManager.State.SUSPENDED || !call(dap::isActive);
                    });
                }
            }
            assertTrue(!call(dap::isActive), "the program ended");
            assertEquals(List.of(line), shown, "one stop, the third throw: " + types);
            assertTrue(types.getFirst().contains(type), types.toString()); // js-debug adds the message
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
}
