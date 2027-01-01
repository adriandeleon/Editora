package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.DebugLanguages;
import com.editora.dap.LaunchJson;
import com.editora.dap.RemoteNativeAttach;
import com.editora.editor.EditorBuffer;
import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of attaching to a C program under gdbserver, in a window: Debug: Attach to Remote Program… on GDB and on
 * CodeLLDB, and a launch.json {@code cppdbg} configuration with {@code miDebuggerServerAddress} — each passes over the
 * server's hold before the first instruction and stops at a breakpoint in the program's code, and Stop ends the
 * program and the server. Run with {@code ./mvnw test -Dtest=RemoteNativeAttachProbeFxTest -Dgroups=probe
 * -Dlsp.probe=true}; needs {@code cc}, {@code gdbserver}, and {@code gdb} (14 or later) or CodeLLDB.
 */
@Tag("probe")
@Tag("fx")
class RemoteNativeAttachProbeFxTest {

    private static final String SOURCE = """
            #include <stdio.h>
            int add(int a, int b) {
                int sum = a + b;
                return sum;
            }
            int main(void) {
                int total = 0;
                for (int i = 0; i < 3; i++) total = add(total, i);
                printf("total %d\\n", total);
                return 0;
            }
            """;

    /** {@code return sum;}, 0-based. */
    private static final int LINE = 3;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ProcessRegistry.installShutdownHook();
    }

    private static boolean onPath(String tool) {
        return Path.of(ProcessRunner.resolveExecutable(List.of(tool)).getFirst())
                .isAbsolute();
    }

    private record Program(Path source, Path binary) {}

    /** {@code tally.c} built with its debug symbols. */
    private static Program build(Path dir) throws Exception {
        return build(dir, "tally");
    }

    /** {@code tally.c} built with its debug symbols in {@code dir/folder}. */
    private static Program build(Path dir, String folderName) throws Exception {
        return build(dir, folderName, SOURCE);
    }

    /** {@code text} built as {@code tally.c} with its debug symbols in {@code dir/folder}. */
    private static Program build(Path dir, String folderName, String text) throws Exception {
        Path folder = Files.createDirectory(dir.resolve(folderName)).toRealPath();
        Path source = Files.writeString(folder.resolve("tally.c"), text);
        Path binary = folder.resolve("tally");
        Process cc = new ProcessBuilder(ProcessRunner.resolveExecutable(
                        List.of("cc", "-g", "-O0", "-o", binary.toString(), source.toString())))
                .redirectErrorStream(true)
                .start();
        assertTrue(cc.waitFor(120, TimeUnit.SECONDS) && cc.exitValue() == 0, "cc built it");
        return new Program(source, binary);
    }

    private record Server(Process process, int port) {}

    private static final Pattern LISTENING = Pattern.compile("Listening on port (\\d+)");

    /**
     * gdbserver holding {@code binary} before its first instruction, on a port it picks itself. One picked here and
     * closed for it was now and then another program's by the time it came to bind it: it ended, and the attach
     * had nothing to connect to.
     */
    private static Server gdbserver(Path dir, Path binary) throws Exception {
        Path out = dir.resolve("gdbserver.out");
        Process server = new ProcessBuilder(
                        ProcessRunner.resolveExecutable(List.of("gdbserver", "127.0.0.1:0", binary.toString())))
                .redirectErrorStream(true)
                .redirectOutput(out.toFile())
                .start();
        try {
            await("gdbserver to listen", 30, () -> !server.isAlive() || port(out) > 0);
            assertTrue(port(out) > 0, () -> "gdbserver listens: " + read(out));
            return new Server(server, port(out));
        } catch (Throwable t) {
            server.destroyForcibly();
            throw t;
        }
    }

    /** The port gdbserver says in {@code out} it listens on; 0 before it does. */
    private static int port(Path out) {
        Matcher m = LISTENING.matcher(read(out));
        return m.find() && m.end() < m.regionEnd() ? Integer.parseInt(m.group(1)) : 0; // the line whole
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void attachToRemoteProgramOnGdbStopsInTheProgramsCode(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(onPath("cc") && onPath("gdbserver") && onPath("gdb"), "needs cc, gdbserver and gdb");
        attachByCommand(dir, s -> s.setCppDebugger("gdb"));
    }

    @Test
    void attachToRemoteProgramOnCodelldbStopsInTheProgramsCode(@TempDir Path dir) throws Exception {
        String codelldb = NativeDebugProbeFxTest.assumeToolsAndCodelldb("cc", "gdbserver");
        attachByCommand(dir, s -> s.setRustDebugPath(codelldb));
    }

    @Test
    void aProgramBuiltInAnotherFolderStopsInItsSourcesHereOnGdb(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(onPath("cc") && onPath("gdbserver") && onPath("gdb"), "needs cc, gdbserver and gdb");
        attachByCommand(dir, s -> s.setCppDebugger("gdb"), true);
    }

    @Test
    void aProgramBuiltInAnotherFolderStopsInItsSourcesHereOnCodelldb(@TempDir Path dir) throws Exception {
        String codelldb = NativeDebugProbeFxTest.assumeToolsAndCodelldb("cc", "gdbserver");
        attachByCommand(dir, s -> s.setRustDebugPath(codelldb), true);
    }

    @Test
    void aCppdbgConfigurationWithAServerAddressAttaches(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(onPath("cc") && onPath("gdbserver") && onPath("gdb"), "needs cc, gdbserver and gdb");
        Program p = build(dir);
        Server server = gdbserver(dir, p.binary());
        Path launchJson = Files.createDirectories(p.source().getParent().resolve(".vscode"))
                .resolve("launch.json");
        Files.writeString(launchJson, """
                {"configurations": [{"name": "Board", "type": "cppdbg", "request": "launch",
                  "program": "${workspaceFolder}/tally", "miDebuggerServerAddress": "127.0.0.1:%d"}]}
                """.formatted(server.port()));
        FxWindowFixture fx = window(dir, p.source(), s -> s.setCppDebugger("gdb"));
        try {
            Window w = Window.of(fx);
            await("GDB found", 60, () -> call(() -> w.dap.isExternalLocated(DebugLanguages.GDB)));
            FxTestSupport.runOnFx(() -> w.b.toggleBreakpoint(LINE));
            LaunchJson.File parsed = LaunchJson.parse(Files.readString(launchJson));
            FxTestSupport.runOnFx(() -> w.debug.launchJson.runLaunchConfiguration(
                    launchJson,
                    p.source().getParent(),
                    parsed,
                    parsed.configurations().getFirst(),
                    w.b));
            awaitStop(w, LINE);
            stopAndAwaitEnd(w, server.process());
        } finally {
            server.process().destroyForcibly();
            fx.dispose();
        }
    }

    /** A launch.json's own connect commands, as CodeLLDB's manual has them. */
    @Test
    void anLldbConfigurationWithItsOwnConnectAttachesOnCodelldb(@TempDir Path dir) throws Exception {
        String codelldb = NativeDebugProbeFxTest.assumeToolsAndCodelldb("cc", "gdbserver");
        Program p = build(dir);
        Server server = gdbserver(dir, p.binary());
        Path launchJson = Files.createDirectories(p.source().getParent().resolve(".vscode"))
                .resolve("launch.json");
        Files.writeString(launchJson, """
                {"configurations": [{"name": "Board", "type": "lldb", "request": "launch",
                  "targetCreateCommands": ["target create ${workspaceFolder}/tally"],
                  "processCreateCommands": ["process connect --plugin gdb-remote connect://127.0.0.1:%d"]}]}
                """.formatted(server.port()));
        FxWindowFixture fx = window(dir, p.source(), s -> s.setRustDebugPath(codelldb));
        try {
            Window w = Window.of(fx);
            await("CodeLLDB found", 60, () -> call(() -> w.dap.isExternalLocated(DebugLanguages.CPP)));
            FxTestSupport.runOnFx(() -> w.b.toggleBreakpoint(LINE));
            LaunchJson.File parsed = LaunchJson.parse(Files.readString(launchJson));
            FxTestSupport.runOnFx(() -> w.debug.launchJson.runLaunchConfiguration(
                    launchJson,
                    p.source().getParent(),
                    parsed,
                    parsed.configurations().getFirst(),
                    w.b));
            awaitStop(w, LINE);
            stopAndAwaitEnd(w, server.process());
        } finally {
            server.process().destroyForcibly();
            fx.dispose();
        }
    }

    /** GDB cannot quit while the program runs: Stop then left it and gdbserver behind. */
    @Test
    void stopEndsAProgramThatIsRunningOnGdb(@TempDir Path dir) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        assumeTrue(onPath("cc") && onPath("gdbserver") && onPath("gdb"), "needs cc, gdbserver and gdb");
        Program p = build(dir, "tally", SOURCE.replace("return 0;", "for (;;) total++;"));
        Server server = gdbserver(dir, p.binary());
        FxWindowFixture fx = window(dir, p.source(), s -> s.setCppDebugger("gdb"));
        try {
            Window w = Window.of(fx);
            await("GDB found", 60, () -> call(() -> w.dap.isExternalLocated(DebugLanguages.GDB)));
            FxTestSupport.runOnFx(() -> w.b.toggleBreakpoint(LINE));
            FxTestSupport.runOnFx(() -> w.dap.startExternal(
                    p.source(),
                    DebugLanguages.GDB,
                    RemoteNativeAttach.gdb(p.binary().toString(), "127.0.0.1:" + server.port())));
            awaitStop(w, LINE);
            FxTestSupport.runOnFx(() -> w.b.toggleBreakpoint(LINE)); // cleared: it runs on for good
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(w.c, "registry")).run("debug.continue"));
            await("the program to run", 30, () -> call(w.dap::state) == DapManager.State.RUNNING);
            stopAndAwaitEnd(w, server.process());
        } finally {
            server.process().descendants().forEach(ProcessHandle::destroyForcibly);
            server.process().destroyForcibly();
            fx.dispose();
        }
    }

    private void attachByCommand(Path dir, Consumer<Settings> settings) throws Exception {
        attachByCommand(dir, settings, false);
    }

    /**
     * Attach to Remote Program… against gdbserver; {@code mapped}: the program built and run in one folder ("there")
     * and debugged from a copy of it and its source in another ("here"), the folder over there given at the third
     * prompt — the stop is in the copy here.
     */
    private void attachByCommand(Path dir, Consumer<Settings> settings, boolean mapped) throws Exception {
        Program built = build(dir, mapped ? "there" : "tally");
        Program p =
                mapped ? copy(built, Files.createDirectory(dir.resolve("here")).toRealPath()) : built;
        Server server = gdbserver(dir, built.binary());
        FxWindowFixture fx = window(dir, p.source(), settings);
        try {
            Window w = Window.of(fx);
            await(
                    "C debugging available",
                    60,
                    () -> call(() -> w.debug.debugEffectiveFor("cpp") || w.dap.isExternalLocated(DebugLanguages.GDB)));
            FxTestSupport.runOnFx(() -> w.b.toggleBreakpoint(LINE));
            FxTestSupport.runOnFx(
                    () -> ((CommandRegistry) FxTestSupport.field(w.c, "registry")).run("debug.attachRemote"));
            await("the address prompt", 30, () -> call(() -> OverlayDriver.showing(w.c)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(w.c, "127.0.0.1:" + server.port()));
            await("the program prompt", 30, () -> call(() -> OverlayDriver.showing(w.c)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(w.c, p.binary().toString()));
            await("the folder prompt", 30, () -> call(() -> OverlayDriver.showing(w.c)));
            String there = mapped ? built.source().getParent().toString() : "";
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(w.c, there));
            awaitStop(w, LINE);
            Path top = call(() -> w.debug.panel().callStack().get(0).file());
            Assertions.assertEquals(
                    p.source(), top == null ? null : top.toRealPath(), "the stop is in the source here");
            stopAndAwaitEnd(w, server.process());
        } finally {
            server.process().destroyForcibly();
            fx.dispose();
        }
    }

    /** {@code built}'s program and source copied into {@code here}: the same build, its sources elsewhere. */
    private static Program copy(Program built, Path here) throws Exception {
        Path source = Files.copy(built.source(), here.resolve(built.source().getFileName()));
        Path binary = Files.copy(
                built.binary(), here.resolve(built.binary().getFileName()), StandardCopyOption.COPY_ATTRIBUTES);
        return new Program(source, binary);
    }

    private static void stopAndAwaitEnd(Window w, Process server) throws Exception {
        FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(w.c, "registry")).run("debug.stop"));
        await("the session ended", 60, () -> !call(w.dap::isActive));
        await("the server ended with the program", 60, () -> !server.isAlive());
    }

    private record Window(MainController c, DebugCoordinator debug, DapManager dap, EditorBuffer b) {
        static Window of(FxWindowFixture fx) throws Exception {
            MainController c = fx.controller;
            return new Window(
                    c,
                    FxTestSupport.field(c, "debugCoordinator"),
                    FxTestSupport.field(c, "dapManager"),
                    FxTestSupport.callOnFx(c::activeBuffer));
        }
    }

    private static FxWindowFixture window(Path dir, Path open, Consumer<Settings> settings) throws Exception {
        Path configDir = Files.createDirectory(dir.resolve("config"));
        SharedConfig seed = new SharedConfig(configDir, false);
        seed.load();
        seed.getSettings().setDebugSupport(true);
        settings.accept(seed.getSettings());
        assertTrue(seed.saveSettings());
        seed.shutdown();
        return FxWindowFixture.create(
                configDir, false, false, false, List.of(new MainController.OpenTarget(open, 0, 0)), true, c -> {});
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

    /** A stop at {@code line} of the program's source; never one before it (the server's hold is passed over). */
    private static void awaitStop(Window w, int line) throws InterruptedException {
        try {
            await(
                    "a stop on line " + (line + 1),
                    120,
                    () -> call(() -> {
                        if (w.dap.state() != DapManager.State.SUSPENDED
                                || w.debug.panel().callStack().isEmpty()) {
                            return false;
                        }
                        var top = w.debug.panel().callStack().get(0);
                        if (top.line() != line || top.file() == null) {
                            throw new AssertionError("stopped elsewhere first: " + top.name() + " at " + top.file()
                                    + ":" + (top.line() + 1));
                        }
                        return true;
                    }));
        } catch (AssertionError e) {
            String console = call(() ->
                    FxTestSupport.<CodeArea>field(w.debug.panel(), "console").getText());
            throw new AssertionError(e.getMessage() + " (" + call(w.dap::state) + ")\n" + console, e);
        }
    }
}
