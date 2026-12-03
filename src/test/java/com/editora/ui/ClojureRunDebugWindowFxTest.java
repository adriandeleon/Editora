package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.BooleanSupplier;

import javafx.scene.control.Label;

import com.editora.command.CommandRegistry;
import com.editora.dap.DapManager;
import com.editora.dap.DapTestSettings;
import com.editora.editor.EditorBuffer;
import com.editora.run.ClojureLauncher;
import com.editora.run.JvmTools;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Clojure namespace in a {@code deps.edn} project, in a real window: Run File runs its {@code -main} with
 * {@code clojure -M -m} in the project folder, and Debug stops at a breakpoint in one of its functions (Editora's
 * own JVM adapter). Where {@code clojure} is a plain launcher (Debian's {@code clojure} package) the same file runs
 * on {@code java … clojure.main -m} instead. Needs a {@code clojure}, so it is skipped where there is none, or where
 * it is a plain launcher whose Clojure jar cannot be found.
 */
@Tag("fx")
class ClojureRunDebugWindowFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        String clojure = JvmTools.locate("clojure");
        Assumptions.assumeTrue(clojure != null, "the Clojure CLI is not installed here");
        ClojureLauncher.Plain plain = ClojureLauncher.inspect(clojure);
        Assumptions.assumeTrue(
                plain == null || plain.jar() != null,
                clojure + " is a plain clojure.main launcher, and its Clojure jar is not here");
    }

    @TempDir
    Path dir;

    private static void await(String what, BooleanSupplier condition) throws Exception {
        EventuallyFx.untilOnFx(what + " never happened", Duration.ofSeconds(120), condition::getAsBoolean);
    }

    /** The status bar's message: a launch refused or redirected says so there. */
    private static String statusOf(MainController c) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar bar = FxTestSupport.field(c, "statusBar");
            Label echo = FxTestSupport.field(bar, "echo");
            return echo.getText();
        });
    }

    private static EditorBuffer open(MainController c, Path file) throws Exception {
        FxTestSupport.runOnFx(() -> c.openAndNavigate(file, 1));
        await(
                "the file to open",
                () -> c.activeBuffer() != null && file.equals(c.activeBuffer().getPath()));
        EditorBuffer b = FxTestSupport.callOnFx(c::activeBuffer);
        FxTestSupport.runOnFx(b::settleRunScanForTest);
        return b;
    }

    private Path core() throws Exception {
        Files.writeString(dir.resolve("deps.edn"), "{:paths [\"src\"]}\n");
        Path core = Files.createDirectories(dir.resolve("src/my_app")).resolve("core.clj");
        Files.writeString(core, """
                (ns my-app.core)

                (defn greet [who]
                  (let [msg (str "Hello, " who)]
                    (println msg)))

                (defn -main [& args]
                  (greet (or (first args) "world"))
                  (println "cwd" (System/getProperty "user.dir")))
                """);
        return core;
    }

    @Test
    void runFileRunsTheNamespacesMainInTheProject() throws Exception {
        Path core = core();
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            MainController c = fx.controller;
            fx.shared.getTrustStore().trust(dir); // the trust question (the CLI reads deps.edn), answered
            EditorBuffer b = open(c, core);
            assertEquals("clojure", FxTestSupport.callOnFx(b::getLanguage));
            assertTrue(FxTestSupport.callOnFx(b::isRunnable), "the gutter ▶ and Run File are there");
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("file.run"));
            CodeArea output = FxTestSupport.field(c.runCoordinator.panel(), "output");
            try {
                await(
                        "the program's output",
                        () -> output.getText().contains("Hello, world")
                                && output.getText().contains("cwd "));
            } catch (AssertionError e) {
                // What ran and what it said: a launcher that rejected its options names the cause here.
                throw new AssertionError(
                        e.getMessage() + "\nconsole:\n" + FxTestSupport.callOnFx(output::getText) + "\nstatus: "
                                + statusOf(c),
                        e);
            }
            String text = FxTestSupport.callOnFx(output::getText);
            assertTrue(
                    text.contains("-M -m my-app.core") || text.contains("clojure.main -m my-app.core"),
                    "the CLI's -M, or java and clojure.main under a plain launcher: " + text);
            assertTrue(text.contains("cwd " + dir.toRealPath()) || text.contains("cwd " + dir), text);
        }
    }

    @Test
    void debugStopsAtABreakpointInAFunctionAndRunsOnToTheEnd() throws Exception {
        Path core = core();
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            MainController c = fx.controller;
            DapManager manager = FxTestSupport.field(c, "dapManager");
            fx.shared.getTrustStore().trust(dir); // the trust question (the CLI reads deps.edn), answered
            FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugSupport(true));
            FxTestSupport.runOnFx(() -> DapTestSettings.set(manager, "enabled", true));
            EditorBuffer b = open(c, core);
            FxTestSupport.runOnFx(() -> b.toggleBreakpoint(4)); // (println msg), inside greet
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("debug.start"));
            await("the breakpoint to stop the program", () -> manager.state() == DapManager.State.SUSPENDED);
            assertTrue(FxTestSupport.callOnFx(manager::currentThreadId) > 0);

            FxTestSupport.runOnFx(() -> b.toggleBreakpoint(4));
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(manager::resume);
            await(
                    "the program to finish",
                    () -> manager.state() == DapManager.State.TERMINATED
                            || manager.state() == DapManager.State.INACTIVE);
        }
    }
}
