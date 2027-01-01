package com.editora.dap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import com.editora.lsp.LspManager;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stop on a session attached to a debug server ends the program there, on GDB and on CodeLLDB. GDB does that by quitting, after it has
 * answered {@code disconnect}, and cannot quit while the program runs: Editora killed it first, and gdbserver and the
 * program were left running (the nightly's {@code RemoteNativeAttachProbeFxTest}, 2026-12-30). CodeLLDB
 * ends the program before it answers, and was killed when that took longer than a moment. On {@link
 * StandInRemoteDebugger}; the probe runs the real ones.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the stand-in debugger is started by a shell script
class RemoteNativeStopFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en");
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager lsp;
    private DapManager dap;
    private final List<String> stops = new CopyOnWriteArrayList<>();
    private final List<String> errors = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        dap = new DapManager(lsp);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString());
            dap.setBreakpointsSupplier(List::of);
            dap.setListener(new DapManager.Listener() {
                @Override
                public void onState(DapManager.State state) {}

                @Override
                public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {
                    stops.add(reason);
                }

                @Override
                public void onOutput(String text, String category) {}

                @Override
                public void onError(String message) {
                    errors.add(message);
                }
            });
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        onFx(dap::shutdown);
        lsp.shutdownAll();
    }

    @Test
    void stopLetsGdbEndAProgramPausedAtABreakpoint() throws Exception {
        Path ended = attach("paused");
        Await.until(() -> !stops.isEmpty(), "the stop at a breakpoint", Duration.ofSeconds(30));
        assertEquals(List.of("breakpoint"), stops, "the server's hold is passed over");

        stopAndAwaitExit();

        assertTrue(Files.exists(ended), "GDB was let end the remote program before it was killed");
    }

    @Test
    void stopPausesARunningProgramSoThatGdbCanEndIt() throws Exception {
        Path ended = attach("running");
        awaitRunning();

        stopAndAwaitExit();

        assertTrue(Files.exists(ended), "GDB could quit, and ended the remote program");
    }

    /** Before: CodeLLDB had a quarter of a second to end the program, then it was killed. */
    @Test
    void stopLetsCodelldbTakeItsTimeToEndTheProgram() throws Exception {
        Path ended = dir.resolve("ended.txt");
        Path source = Files.writeString(dir.resolve("tally.c"), "int main(void) { return 0; }\n");
        locate(DebugLanguages.CPP, "codelldb", "exec %s '%s' running '%s' \"$@\"".formatted(standIn(), source, ended));
        onFx(() -> dap.startExternal(
                source, DebugLanguages.CPP, RemoteNativeAttach.codelldb("/there/tally", "board:2345", false)));
        awaitRunning();

        stopAndAwaitExit();

        assertTrue(Files.exists(ended), "CodeLLDB was let end the remote program before it was killed");
    }

    private void awaitRunning() throws Exception {
        Await.until(
                () -> dap.remoteEntryPending
                        && dap.state() == DapManager.State.RUNNING
                        && dap.remoteEntryPasses < SessionEvents.REMOTE_ENTRY_PASSES,
                "the program to run on from the server's hold",
                Duration.ofSeconds(30));
    }

    /** The command that runs {@link StandInRemoteDebugger}, for a shell script. */
    private static String standIn() throws Exception {
        return "'%s' -XX:TieredStopAtLevel=1 -cp '%s' %s"
                .formatted(
                        Path.of(System.getProperty("java.home"), "bin", "java"),
                        Path.of(StandInRemoteDebugger.class
                                .getProtectionDomain()
                                .getCodeSource()
                                .getLocation()
                                .toURI()),
                        StandInRemoteDebugger.class.getName());
    }

    /** Has {@code language}'s debugger be a shell script {@code name} that runs {@code command}. */
    private void locate(DebugLanguage language, String name, String command) throws Exception {
        Path script = Files.writeString(dir.resolve(name), "#!/bin/sh\n" + command + "\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        CompletableFuture<Boolean> found = new CompletableFuture<>();
        onFx(() -> dap.configureExternal(language, true, script.toString(), found::complete));
        assertTrue(found.get(30, TimeUnit.SECONDS), "the stand-in debugger is found");
    }

    /** Attaches the stand-in GDB; the file it writes once it has ended the program. */
    private Path attach(String program) throws Exception {
        Path ended = dir.resolve("ended.txt");
        Path source = Files.writeString(dir.resolve("tally.c"), "int main(void) { return 0; }\n");
        // GDB has answered and quits: ending the remote program takes it a moment
        locate(
                DebugLanguages.GDB,
                "gdb",
                "%s '%s' %s && sleep 0.7 && echo ended > '%s'".formatted(standIn(), source, program, ended));
        onFx(() -> dap.startExternal(source, DebugLanguages.GDB, RemoteNativeAttach.gdb("/there/tally", "board:2345")));
        return ended;
    }

    private void stopAndAwaitExit() throws Exception {
        CompletableFuture<?>[] exited = new CompletableFuture<?>[1];
        onFx(() -> {
            exited[0] = dap.client.adapterExited();
            dap.stop();
        });
        exited[0].get(30, TimeUnit.SECONDS);
        assertEquals(List.of(), errors);
    }

    private static void onFx(Runnable action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                failure[0] = t;
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS), "FX action ran");
        if (failure[0] != null) {
            throw new AssertionError(failure[0]);
        }
    }
}
