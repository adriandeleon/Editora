package com.editora.ui;

import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.event.ActionEvent;
import javafx.scene.control.TextField;

import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.dap.JsLaunch;
import com.editora.process.ProcessRegistry;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of the Debug console's structured output against vscode-js-debug, in a window: a Node.js program
 * attached to logs an object and a group, which arrive as an openable value and an indented group; and an object
 * evaluated in the console of a launched program paused at {@code debugger} opens its fields in place. Run with
 * {@code ./mvnw test -Dtest=DebugConsoleProbeFxTest -Dgroups=probe -Dlsp.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class DebugConsoleProbeFxTest {

    private static final Path HOME = Path.of(System.getProperty("user.home"));

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ProcessRegistry.installShutdownHook();
    }

    @Test
    void anAttachedNodesLoggedObjectAndGroupAreStructured(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateJsDebugServer("", HOME).isPresent(), "needs vscode-js-debug");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("js")).toRealPath().resolve("m.js"), """
                const o = { a: 1, nested: { b: [1, 2, 3] } };
                setTimeout(() => {
                  console.log('object', o);
                  console.group('Group A');
                  console.log('inside A');
                  console.groupEnd();
                  console.log('done');
                }, 4000);
                setTimeout(() => {}, 30000);
                """);
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Process node = new ProcessBuilder("node", "--inspect=127.0.0.1:" + port, file.toString())
                .redirectErrorStream(true)
                .redirectOutput(dir.resolve("node.log").toFile())
                .start();
        try {
            await("node listening", 30, () -> {
                try {
                    return Files.readString(dir.resolve("node.log")).contains("Debugger listening");
                } catch (java.io.IOException e) {
                    return false;
                }
            });
            window(dir, file, st -> {}, (c, debug, dap) -> {
                FxTestSupport.runOnFx(
                        () -> dap.startJsAttach(port, "probe", file.getParent(), List.of(JsLaunch.NODE_INTERNALS)));
                await("the logged lines", 60, () -> text(debug).contains("done"));
                String shown = text(debug);
                assertTrue(shown.contains("▸ object {a: 1, nested: {…}}  m.js:3"), shown);
                assertTrue(shown.contains("▾ Group A  m.js:4\n  inside A  m.js:5\ndone  m.js:7"), shown);
                assertTrue(!shown.contains("Group A  m.js:4\n  Group A"), "Node's repeat of the label is dropped");
                open(debug, "▸ object {a: 1, nested: {…}}  m.js:3");
                await("its fields", 30, () -> text(debug).contains("    a: 1\n  ▸ nested: {b: Array(3)}"));
                open(debug, "  ▸ nested: {b: Array(3)}");
                await("a field's fields", 30, () -> text(debug).contains("    ▸ b: (3) [1, 2, 3]"));
            });
        } finally {
            node.destroyForcibly();
        }
    }

    @Test
    void anObjectEvaluatedInTheConsoleOpensInPlace(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(DebugAdapterLocator.locateJsDebugServer("", HOME).isPresent(), "needs vscode-js-debug");
        Path file = Files.writeString(
                Files.createDirectory(dir.resolve("js")).toRealPath().resolve("m.js"), """
                const point = { x: 1, y: { z: 2 } };
                debugger;
                console.log("done");
                """);
        window(dir, file, st -> {}, (c, debug, dap) -> {
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(c, "registry")).run("debug.start"));
            await(
                    "paused at debugger",
                    120,
                    () -> call(() -> dap.state() == DapManager.State.SUSPENDED
                            && !debug.panel().callStack().isEmpty()));
            FxTestSupport.runOnFx(() -> {
                TextField input = FxTestSupport.field(debug.panel(), "evalInput");
                input.setText("point");
                input.fireEvent(new ActionEvent());
            });
            await("the value", 30, () -> text(debug).contains("▸ {x: 1, y: {…}}"));
            open(debug, "▸ {x: 1, y: {…}}");
            await("its fields", 30, () -> text(debug).contains("    x: 1\n  ▸ y: {z: 2}"));
            FxTestSupport.runOnFx(dap::resume);
            await("ended", 60, () -> !call(dap::isActive));
        });
    }

    private interface Body {
        void run(MainController c, DebugCoordinator debug, DapManager dap) throws Exception;
    }

    private static void window(Path dir, Path file, java.util.function.Consumer<Settings> settings, Body body)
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
            await("javascript debugging available", 120, () -> call(() -> debug.debugEffectiveFor("javascript")));
            body.run(c, debug, dap);
        } finally {
            fx.dispose();
        }
    }

    private static String text(DebugCoordinator debug) {
        return call(
                () -> FxTestSupport.<CodeArea>field(debug.panel(), "console").getText());
    }

    /** Opens the value or group on the console line that reads {@code line}. */
    private static void open(DebugCoordinator debug, String line) {
        assertTrue(
                call(() -> {
                    CodeArea area = FxTestSupport.field(debug.panel(), "console");
                    int par = List.of(area.getText().split("\n", -1)).indexOf(line);
                    DebugConsoleTree tree = FxTestSupport.field(debug.panel(), "consoleTree");
                    return par >= 0 && tree.activateLine(par);
                }),
                "no line '" + line + "' to open in:\n" + text(debug));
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
