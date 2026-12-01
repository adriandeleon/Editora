package com.editora.dap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javafx.application.Platform;

import com.editora.lsp.LspManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ElixirLS's debug adapter dying of its boot race ({@link ElixirLaunch#diedBooting}) is started again, up to {@link
 * ElixirLaunch#BOOT_RETRIES} times: on CI (ElixirLS 0.31.1, OTP 27.3) about one Debug in ten failed with "The Elixir
 * debugger exited before the program started" and a "Runtime terminating during boot" line, nothing of the program
 * run, and a start again once died the same way. A stand-in {@code
 * debug_adapter.sh} writes what ElixirLS wrote, as the VM writes it, and counts its starts.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the stand-in adapter is a shell script
class ElixirBootRaceFxTest {

    /** What the VM said on CI, its reason's binary as its bytes and cut where the VM cut it. */
    private static final String REASON = "** (EXIT from #PID<0.95.0>) exited in: GenServer.call(ElixirLS.DebugAdapter"
            + ".Output, {:send_event, %GenDAP.Events.OutputEvent{body: %{output: \"** (ArgumentError) argument error\\n"
            + "    (erts 15.2.7.4) :erlang.group_leader(#PID<0.224.0>, #PID<0.223.0>)\\n    (elixir_ls_utils 0.31.1) lib/";

    @BeforeAll
    static void bootToolkit() throws Exception {
        com.editora.i18n.Messages.init("en");
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager lsp;
    private DapManager dap;
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private final List<String> output = new CopyOnWriteArrayList<>();
    private final List<DapManager.State> states = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        dap = new DapManager(lsp);
        onFx(() -> {
            dap.configure(true, dir.resolve("no-plugin-here").toString());
            dap.setBreakpointsSupplier(List::of);
            dap.setListener(new DapManager.Listener() {
                @Override
                public void onState(DapManager.State state) {
                    states.add(state);
                }

                @Override
                public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {}

                @Override
                public void onOutput(String text, String category) {
                    output.add(text);
                }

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

    /** Erlang's way of writing {@code text} in a term: its bytes, {@code 42,42,32,…}. */
    private static String bytes(String text) {
        StringBuilder out = new StringBuilder();
        for (byte b : text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            out.append(out.isEmpty() ? "" : ",").append(b & 0xff);
        }
        return out.toString();
    }

    /** A stand-in ElixirLS adapter that writes the launcher's lines and then {@code last}, counting its starts. */
    private Path adapter(String last) throws Exception {
        Path said = Files.writeString(dir.resolve("said.txt"), "running launch.sh\nInstall complete\n" + last + "\n");
        Path script = dir.resolve("debug_adapter.sh");
        Files.writeString(
                script,
                "#!/bin/sh\necho started >> '" + dir.resolve("starts.txt") + "'\ncat '" + said + "' >&2\nexit 1\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        CompletableFuture<Boolean> found = new CompletableFuture<>();
        onFx(() -> dap.configureExternal(DebugLanguages.ELIXIR, true, script.toString(), found::complete));
        assertTrue(found.get(30, TimeUnit.SECONDS), "the stand-in adapter is found");
        return script;
    }

    private int starts() throws Exception {
        Path f = dir.resolve("starts.txt");
        return Files.exists(f) ? Files.readAllLines(f).size() : 0;
    }

    private void debug() throws Exception {
        Path file =
                Files.writeString(Files.createDirectories(dir.resolve("lib")).resolve("calc.ex"), "x = 1\n");
        Map<String, Object> launch =
                Map.of("type", ElixirLaunch.TYPE, "request", "launch", "task", "test", "projectDir", dir.toString());
        onFx(() -> dap.startExternal(file, DebugLanguages.ELIXIR, launch));
    }

    @Test
    void anAdapterThatDiesOfElixirLsBootRaceIsStartedAgainUpToItsLimit() throws Exception {
        adapter("Runtime terminating during boot ({badarg,[{io,put_chars,[standard_error,[<<" + bytes(REASON));

        debug();

        await("the failure", () -> !errors.isEmpty());
        await("the session to end", () -> !states.isEmpty() && states.getLast() == DapManager.State.INACTIVE);
        assertEquals(
                1 + ElixirLaunch.BOOT_RETRIES,
                starts(),
                "started again after each race, up to its limit: a start again can die of it too");
        assertTrue(ElixirLaunch.BOOT_RETRIES > 1, "one start again was not enough on CI");
        assertEquals(1, errors.size(), "the last death is reported, once: " + errors);
        String error = errors.getFirst();
        assertTrue(error.startsWith(tr("debug.error.adapterDied", "Elixir")), error);
        assertTrue(error.contains(":erlang.group_leader(#PID<0.224.0>, #PID<0.223.0>)"), "said as text: " + error);
        assertTrue(
                output.stream().anyMatch(o -> o.contains(tr("debug.console.bootRetry"))),
                "the console says why it starts again: " + output);
    }

    @Test
    void anAdapterThatDiesOfSomethingElseIsNotStartedAgain() throws Exception {
        adapter("Runtime terminating during boot ({'cannot load',elixir,get_files})");

        debug();

        await("the failure", () -> !errors.isEmpty());
        await("the session to end", () -> !states.isEmpty() && states.getLast() == DapManager.State.INACTIVE);
        assertEquals(1, starts(), "a start again would die the same way");
        assertTrue(errors.getFirst().contains("cannot load"), errors.toString());
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        com.editora.testkit.Await.until(condition, what, java.time.Duration.ofSeconds(30));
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
