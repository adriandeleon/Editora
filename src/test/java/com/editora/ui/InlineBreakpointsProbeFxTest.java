package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.command.CommandRegistry;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in probe against the installed vscode-js-debug, in a real window: paused at {@code debugger}, Debug: Toggle
 * Inline Breakpoint on the second call of a line asks js-debug where the line can stop ({@code breakpointLocations})
 * and puts the breakpoint there; the program then stops at that call, after the first one ran, not where the line
 * starts. Run it with {@code ./mvnw test -Dtest=InlineBreakpointsProbeFxTest -Dgroups=probe -Dlsp.probe=true
 * -Dnode.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class InlineBreakpointsProbeFxTest {

    private static final String SOURCE = """
            const seen = [];
            function first() { seen.push('first'); }
            function second() { seen.push('second'); }
            debugger;
            first(); second();
            console.log('done', seen.join());
            setTimeout(() => {}, 20000);
            """;

    private static final int LINE = 4; // first(); second();

    private static final Path HOME = Path.of(System.getProperty("user.home"));

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void anInlineBreakpointOnTheSecondCallStopsThereAfterTheFirstRan(@TempDir Path dir) throws Exception {
        assumeOptIn();
        Path file = Files.createDirectory(dir.resolve("app")).toRealPath().resolve("calls.js");
        Files.writeString(file, SOURCE);
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setDebugSupport(true);
        assertTrue(seed.saveSettings());
        seed.shutdown();
        FxWindowFixture fx = FxWindowFixture.create(
                configDir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            MainController c = fx.controller;
            DebugCoordinator debug = FxTestSupport.field(c, "debugCoordinator");
            DapManager dap = FxTestSupport.field(c, "dapManager");
            await("JavaScript debugging available", 60, () -> call(() -> debug.debugEffectiveFor("javascript")));
            EditorBuffer b = FxTestSupport.callOnFx(c::activeBuffer);
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start"));
            await(
                    "paused at debugger",
                    90,
                    () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                            && !debug.panel().callStack().isEmpty()
                            && debug.panel().callStack().get(0).line() == 3));

            int second = SOURCE.lines().toList().get(LINE).indexOf("second");
            FxTestSupport.runOnFx(() -> {
                b.getFocusedArea().moveTo(LINE, second + 2); // within "second"
                debug.breakpointMenus.toggleInlineBreakpointAtCaret();
            });
            await(
                    "the inline breakpoint",
                    20,
                    () -> call(() -> b.getBreakpointManager().get(LINE) != null));
            assertEquals(
                    List.of(second),
                    call(() -> b.getBreakpointManager().get(LINE).columns()),
                    "js-debug's own");
            await("js-debug to answer the new breakpoints", 20, () -> call(dap::unansweredBreakpointsForTest) == 0);

            FxTestSupport.runOnFx(dap::resume);
            await(
                    "a stop on the second call",
                    60,
                    () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                            && !debug.panel().callStack().isEmpty()
                            && debug.panel().callStack().get(0).line() == LINE));
            assertEquals(
                    second + 1,
                    call(() -> debug.panel().callStack().get(0).column()),
                    "at the call (1-based), not the line");

            FxTestSupport.runOnFx(dap::resume);
            await(
                    "the program to go on",
                    30,
                    () -> call(() -> FxTestSupport.<CodeArea>field(debug.panel(), "console")
                            .getText()
                            .contains("done first,second")));
            FxTestSupport.runOnFx(dap::stop);
            await("stopped", 20, () -> !call(dap::isActive));
        } finally {
            fx.dispose();
        }
    }

    private static void assumeOptIn() {
        org.junit.jupiter.api.Assumptions.assumeTrue(
                Boolean.getBoolean("lsp.probe") && Boolean.getBoolean("node.probe"), "opt-in: Node probes");
        org.junit.jupiter.api.Assumptions.assumeTrue(
                DebugAdapterLocator.locateJsDebugServer("", HOME).isPresent(), "needs js-debug");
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
