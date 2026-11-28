package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.scene.control.Label;

import com.editora.command.CommandRegistry;
import com.editora.config.RunConfiguration;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.dap.LocalProcesses;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.process.ProcessRunner;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * C and C++ debugging through the window, without a compiler or CodeLLDB: a Make project whose recipe writes a
 * stand-in program, and a stand-in {@code codelldb} (a script starting {@code RelayAdapterMain} on the port it is
 * given, relaying to a {@link FakeDebugAdapter}) receive what F5, Restart and Attach to Process ask.
 * {@code NativeDebugProbeFxTest} drives the real ones.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class NativeDebugWindowFxTest {

    private FxWindowFixture fx;
    private DapManager manager;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private Path root;
    private Path codelldb;

    @BeforeAll
    void setUp() throws Exception {
        // Debug's plans read in place: these tests read what a command said as soon as it returns.
        DebugPlanning.planner = (name, task) -> task.run();
        assumeFalse(File.pathSeparatorChar == ';', "the stand-ins are shell scripts");
        assumeTrue(
                Path.of(ProcessRunner.resolveExecutable(List.of("make")).getFirst())
                        .isAbsolute(),
                "needs make");
        FxTestSupport.bootToolkit();
        adapter = new FakeDebugAdapter(false);
        fx = FxWindowFixture.create();
        manager = FxTestSupport.field(fx.controller, "dapManager");
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        root = Files.createDirectories(fx.configDir.resolve("shelf")).toRealPath();
        Files.writeString(root.resolve("shelf.c"), "int main(void) {\n    return 0;\n}\n");
        // The recipe "builds" a program: a file that starts as an ELF program does.
        Files.writeString(root.resolve("Makefile"), "shelf: shelf.c\n\tprintf '\\177ELF' > shelf && chmod +x shelf\n");
        String jvm = ProcessHandle.current().info().command().orElse("java");
        codelldb = fx.configDir.resolve("codelldb");
        Files.writeString(
                codelldb,
                "#!/bin/sh\nexec '" + jvm + "' -cp '" + System.getProperty("java.class.path")
                        + "' com.editora.dap.RelayAdapterMain listen \"$2\" " + adapter.port() + "\n");
        assertTrue(codelldb.toFile().setExecutable(true));
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setDebugSupport(true);
            fx.shared.getSettings().setRustDebugPath(codelldb.toString());
            fx.shared.getTrustStore().trust(root);
            debug.applySupport();
        });
        await("C/C++ debugging available", () -> call(() -> debug.debugEffectiveFor("cpp")));
    }

    @AfterEach
    void endSession() throws Exception {
        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));
    }

    @AfterAll
    void tearDown() throws Exception {
        DebugPlanning.planner = (name, task) -> Thread.ofVirtual().name(name).start(task);
        if (fx != null) {
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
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

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        Await.until(condition, what, Duration.ofSeconds(30));
    }

    private EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        await(
                file.getFileName() + " in front",
                () -> call(() -> {
                    EditorBuffer b = fx.controller.activeBuffer();
                    return b != null && b.getPath() != null && Files.isSameFile(b.getPath(), file);
                }));
        return FxTestSupport.callOnFx(fx.controller::activeBuffer);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(fx.controller, "registry")).run(command));
    }

    private String status() {
        return call(() -> {
            StatusBar bar = FxTestSupport.field(fx.controller, "statusBar");
            return FxTestSupport.<Label>field(bar, "echo").getText();
        });
    }

    private FakeDebugAdapter.Session next(String request) throws Exception {
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest(request);
        return session;
    }

    /** The Debug console's text. */
    private String console() {
        return call(
                () -> FxTestSupport.<CodeArea>field(debug.panel(), "console").getText());
    }

    /**
     * A stand-in for CodeLLDB's launcher ({@code codelldb-launch}), which recent CodeLLDB (1.12) has the client start through
     * {@code runInTerminal}: it prints a line, waits for {@code release} to exist, then exits 143 as the real one
     * does when CodeLLDB ends it with SIGTERM after the program has exited.
     */
    private Path standInLauncher(Path release) throws Exception {
        Path dir = Files.createDirectories(fx.configDir.resolve("codelldb-bin"));
        Path launcher = dir.resolve("codelldb-launch");
        Files.writeString(
                launcher,
                "#!/bin/sh\necho 'tally: 5 items'\nwhile [ ! -f '" + release + "' ]; do sleep 0.05; done\nexit 143\n");
        assertTrue(launcher.toFile().setExecutable(true));
        return launcher;
    }

    /**
     * The line the launcher's SIGTERM would have put in the console. Not a bare "143": the console also shows the
     * temporary folder's path and the adapter's port, random numbers that hold "143" about one run in fifty.
     */
    private static String launchersSigterm() {
        return Messages.tr("run.exited", 143);
    }

    /**
     * adl's report: the console said "Process exited with code 0." (CodeLLDB) then "Process finished with exit code
     * 143", and the status bar 143. The 143 was CodeLLDB's launcher's, SIGTERMed once the program had ended; the
     * program's code is the adapter's exited event's, and the launcher's end still ends the session.
     */
    @Test
    void theProgramsExitCodeIsTheAdaptersNotItsLaunchersSigterm() throws Exception {
        open(root.resolve("shelf.c"));
        Path release = fx.configDir.resolve("release-1");
        Path launcher = standInLauncher(release);
        run("debug.start");
        FakeDebugAdapter.Session session = next("launch");
        session.runInTerminal(root.toString(), List.of(launcher.toString(), "--connect=127.0.0.1:1"), Map.of())
                .get(20, TimeUnit.SECONDS);
        await("the program's output", () -> console().contains("tally: 5 items"));
        session.exited(0);
        Files.createFile(release);
        await("the session's end", () -> !call(manager::isActive));
        assertTrue(console().contains(Messages.tr("run.exited", 0)), console());
        assertFalse(console().contains(launchersSigterm()), console());
        assertEquals(Messages.tr("run.exited", 0), status());
    }

    /** Without the adapter's exited event the launcher's end still ends the session, saying only that it ended. */
    @Test
    void aLaunchersEndWithoutTheAdaptersExitEndsTheSessionWithoutACode() throws Exception {
        open(root.resolve("shelf.c"));
        Path release = fx.configDir.resolve("release-2");
        Path launcher = standInLauncher(release);
        run("debug.start");
        FakeDebugAdapter.Session session = next("launch");
        session.runInTerminal(root.toString(), List.of(launcher.toString()), Map.of())
                .get(20, TimeUnit.SECONDS);
        await("the program's output", () -> console().contains("tally: 5 items"));
        Files.createFile(release);
        await("the session's end", () -> !call(manager::isActive));
        assertTrue(console().contains(Messages.tr("debug.console.programEnded")), console());
        assertFalse(console().contains(launchersSigterm()), console());
    }

    @Test
    void f5BuildsTheMakeProjectAndLaunchesTheProgramItMadeAndRestartDoesItAgain() throws Exception {
        EditorBuffer shelf = open(root.resolve("shelf.c"));
        assertTrue(call(shelf::isBreakpointsEnabled), "a C file has the breakpoint gutter");
        FxTestSupport.runOnFx(() -> {
            var area = shelf.getFocusedArea();
            area.replaceText(area.getLength(), area.getLength(), "// edited\n");
        });
        run("debug.start");
        FakeDebugAdapter.Session session = next("launch");
        Map<String, Object> launch = session.launchArgs;
        assertEquals(root.resolve("shelf").toString(), launch.get("program"), "the program make built");
        assertEquals(List.of("cpp"), launch.get("sourceLanguages"));
        assertEquals(root.toString(), launch.get("cwd"));
        assertEquals("shelf.c", call(() -> (String) FxTestSupport.field(debug.panel(), "sessionFile")));
        assertFalse(call(shelf::isDirty), "the project's C files are saved first: make builds from disk");
        await(
                "C++'s throw stop sent",
                () -> session.exceptionBreakpoints.stream()
                        .anyMatch(a -> Arrays.asList(a.getFilters()).contains("cpp_throw")));

        FxTestSupport.runOnFx(debug::restart);
        FakeDebugAdapter.Session again = next("launch");
        assertEquals(root.resolve("shelf").toString(), again.launchArgs.get("program"), "Restart builds and launches");
    }

    /**
     * A C run configuration debugs its source file as F5 does (the Make project built, the program it made on
     * CodeLLDB) after its own before-launch step, with its arguments and variables, in its own folder; the session
     * is the configuration's. A configuration whose file is gone starts nothing and says which.
     */
    @Test
    void aCConfigurationDebugsItsFileWithItsArgumentsVariablesAndFolder() throws Exception {
        Path data = Files.createDirectories(root.resolve("data"));
        Path stepRan = root.resolve("step.ran");
        var cfg = new RunConfiguration(
                "Shelf",
                "c",
                root.resolve("shelf.c").toString(),
                "",
                "",
                "3 'two words'",
                "",
                data.toString(),
                "MODE=dev",
                "touch " + stepRan,
                "");
        FxTestSupport.runOnFx(() -> debug.debugConfig(cfg));
        FakeDebugAdapter.Session session = next("launch");
        Map<String, Object> launch = session.launchArgs;
        assertEquals(root.resolve("shelf").toString(), launch.get("program"), "the program make built, as F5");
        assertEquals(List.of("3", "two words"), launch.get("args"));
        assertEquals(Map.of("MODE", "dev"), launch.get("env"));
        assertEquals(data.toString(), launch.get("cwd"), "the configuration's folder, not the project's");
        assertEquals(List.of("cpp"), launch.get("sourceLanguages"));
        assertTrue(Files.exists(stepRan), "its before-launch step ran first");
        assertEquals("Shelf", call(() -> (String) FxTestSupport.field(debug.panel(), "sessionFile")));
        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));

        var gone = new RunConfiguration(
                "Gone", "cpp", root.resolve("gone.cpp").toString(), "", "", "", "", "", "", "", "");
        int before = adapter.sessionCount();
        // The guard takes the user to the configuration. The real editor is a window that would stay open
        // behind the tests that follow, so the seam records the call instead.
        List<String> edited = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> fx.controller.setRunConfigEditorForTest(edited::add));
        try {
            FxTestSupport.runOnFx(() -> debug.debugConfig(gone));
            FxTestSupport.drainFx();
        } finally {
            FxTestSupport.runOnFx(() -> fx.controller.setRunConfigEditorForTest(null));
        }
        assertEquals(before, adapter.sessionCount(), "nothing is started for a file that is not there");
        assertEquals(List.of("Gone"), edited, "and the configuration is opened to be put right");
    }

    @Test
    void aLoneHeaderSaysToOpenItsSource() throws Exception {
        Path header = Files.writeString(fx.configDir.resolve("loose.h"), "int f(void);\n");
        open(header);
        run("debug.start");
        await(
                "the status",
                () -> tr("status.debug.nativeHeaderAlone", "loose.h").equals(status()));
        assertFalse(call(manager::isActive));
    }

    @Test
    void attachToProcessAttachesCodelldbToANativeOrRustProgram() throws Exception {
        open(root.resolve("shelf.c"));
        FxTestSupport.runOnFx(() -> debug.attach.attachToProcess(
                new LocalProcesses.Target(4242, LocalProcesses.Kind.NATIVE, "app", "", 0)));
        FakeDebugAdapter.Session session = next("attach");
        assertEquals(4242, ((Number) session.launchArgs.get("pid")).intValue());
        assertEquals(List.of("cpp"), session.launchArgs.get("sourceLanguages"));
        assertEquals("app (4242)", call(() -> (String) FxTestSupport.field(debug.panel(), "sessionFile")));
        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));

        FxTestSupport.runOnFx(() -> debug.attach.attachToProcess(
                new LocalProcesses.Target(4343, LocalProcesses.Kind.RUST, "shelf", "", 0)));
        FakeDebugAdapter.Session rust = next("attach");
        assertEquals(List.of("rust"), rust.launchArgs.get("sourceLanguages"));
    }

    @Test
    void whyCAndCppCannotBeDebuggedIsSaid() throws Exception {
        try {
            FxTestSupport.runOnFx(() -> fx.shared.getSettings().setCppDebugEnabled(false));
            assertEquals(tr("status.debug.cppOff"), call(() -> debug.unavailableMessage("c", null)));
            FxTestSupport.runOnFx(debug::applySupport);
            await("C/C++ debugging off", () -> !call(() -> debug.debugEffectiveFor("cpp")));
            FxTestSupport.runOnFx(() -> debug.attach.attachToProcess(
                    new LocalProcesses.Target(1, LocalProcesses.Kind.NATIVE, "app", "", 0)));
            assertEquals(tr("status.debug.cppOff"), status());
            assertFalse(call(manager::isActive), "nothing is attached");
        } finally {
            FxTestSupport.runOnFx(() -> {
                fx.shared.getSettings().setCppDebugEnabled(true);
                debug.applySupport();
            });
            await("C/C++ debugging available again", () -> call(() -> debug.debugEffectiveFor("cpp")));
        }
    }
}
